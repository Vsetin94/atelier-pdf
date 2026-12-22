package fr.atelier.postit

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Mêmes règles que pc/src/notes.js : toute modification doit être faite des deux côtés. */
data class Note(
    val id: String,
    val text: String,
    val paper: String,
    val shape: String,
    val font: String,
    val size: Int,
    val ink: String,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val bold: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val align: String = "auto",
    val pattern: String = "none",
    val pin: String = "none",
    val alpha: Int = 100,
    val photo: String = "",
    val drawing: String = "",
    val category: String = "",
    val remind: Long = 0,
    val locked: Boolean = false,
    val trashed: Boolean = false,
) {
    val visible get() = !deleted && !trashed
    /** Nouveau post-it du même style. */
    fun sameLook(id: String, now: Long) = copy(id = id, text = "", updatedAt = now, photo = "", drawing = "", remind = 0, locked = false, trashed = false, deleted = false)

    // Ordre fixe, identique dans notes.js : il départage deux versions de même date.
    private fun styleKey() = listOf(
        text, paper, shape, font, size, ink, bold, underline, strike, align, pattern, pin, alpha,
        photo, drawing, category, remind, locked, trashed,
    ).joinToString("|")

    /** Version modifiée, toujours plus récente que celle qu'elle remplace. */
    fun edited(now: Long = System.currentTimeMillis(), change: (Note) -> Note): Note =
        change(this).copy(id = id, updatedAt = maxOf(now, updatedAt + 1))

    fun removed(now: Long = System.currentTimeMillis()) = edited(now) { it.copy(deleted = true, text = "", photo = "", drawing = "", category = "", remind = 0) }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("text", text).put("paper", paper).put("shape", shape).put("font", font)
        .put("size", size).put("ink", ink).put("updatedAt", updatedAt).put("deleted", deleted)
        .put("bold", bold).put("underline", underline).put("strike", strike).put("align", align).put("pattern", pattern).put("pin", pin)
        .put("alpha", alpha).put("photo", photo).put("drawing", drawing).put("category", category).put("remind", remind)
        .put("locked", locked).put("trashed", trashed)

    companion object {
        const val MAX_TEXT = 20000
        private val HEX = Regex("#[0-9A-F]{6}")
        private val ID = Regex("[A-Za-z0-9_-]{1,64}")

        fun merge(a: Note, b: Note): Note = when {
            a.updatedAt != b.updatedAt -> if (a.updatedAt > b.updatedAt) a else b
            a.deleted != b.deleted -> if (a.deleted) a else b
            else -> if (a.styleKey() >= b.styleKey()) a else b
        }

        fun mergeAll(listA: List<Note>, listB: List<Note>): List<Note> {
            val byId = LinkedHashMap<String, Note>()
            for (n in listA + listB) byId[n.id] = byId[n.id]?.let { merge(it, n) } ?: n
            return byId.values.toList()
        }

        fun create(style: Style, now: Long = System.currentTimeMillis()) =
            style.defaults.copy(id = UUID.randomUUID().toString(), updatedAt = now)

        fun category(raw: String) = raw.replace(Regex("\\s+"), " ").trim().take(30)

        /** Note valide et réparée si besoin, ou null si elle est inutilisable. */
        fun clean(o: JSONObject?, style: Style): Note? {
            if (o == null) return null
            val id = o.opt("id") as? String ?: return null
            val text = o.opt("text") as? String ?: return null
            val at = (o.opt("updatedAt") as? Number)?.toLong() ?: return null
            if (!ID.matches(id) || at < 0) return null
            val d = style.defaults
            fun color(k: String, def: String) = (o.opt(k) as? String)?.uppercase()?.takeIf(HEX::matches) ?: def
            fun one(k: String, set: Set<String>, def: String) = (o.opt(k) as? String)?.takeIf { it in set } ?: def
            fun hash(k: String) = (o.opt(k) as? String)?.takeIf(ImageStore.HASH::matches) ?: ""
            return Note(
                id, text.take(MAX_TEXT), color("paper", d.paper),
                (o.opt("shape") as? String)?.takeIf { it in style.shapes } ?: d.shape,
                (o.opt("font") as? String)?.takeIf { f -> style.fonts.any { it.id == f } } ?: d.font,
                ((o.opt("size") as? Number)?.toInt() ?: d.size).coerceIn(style.sizes),
                color("ink", d.ink), at, o.opt("deleted") == true,
                bold = o.opt("bold") == true, underline = o.opt("underline") == true, strike = o.opt("strike") == true,
                align = one("align", style.aligns.keys, d.align), pattern = one("pattern", style.patterns.keys, d.pattern), pin = one("pin", style.pins.keys, d.pin),
                alpha = ((o.opt("alpha") as? Number)?.toInt() ?: d.alpha).coerceIn(style.alpha), photo = hash("photo"), drawing = hash("drawing"),
                category = category(o.opt("category") as? String ?: ""), remind = ((o.opt("remind") as? Number)?.toLong() ?: 0).coerceAtLeast(0),
                locked = o.opt("locked") == true, trashed = o.opt("trashed") == true,
            )
        }

        fun listFrom(a: JSONArray?, style: Style): List<Note> =
            if (a == null) emptyList() else (0 until a.length()).mapNotNull { clean(a.optJSONObject(it), style) }

        fun listToJson(notes: List<Note>) = JSONArray().apply { notes.forEach { put(it.toJson()) } }
    }
}
