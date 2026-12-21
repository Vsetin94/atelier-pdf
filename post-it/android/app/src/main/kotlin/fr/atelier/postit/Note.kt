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
) {
    private fun styleKey() = listOf(text, paper, shape, font, size, ink).joinToString("|")

    /** Version modifiée, toujours plus récente que celle qu'elle remplace. */
    fun edited(now: Long = System.currentTimeMillis(), change: (Note) -> Note): Note =
        change(this).copy(id = id, updatedAt = maxOf(now, updatedAt + 1))

    fun removed(now: Long = System.currentTimeMillis()) = edited(now) { it.copy(deleted = true, text = "") }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("text", text).put("paper", paper).put("shape", shape).put("font", font)
        .put("size", size).put("ink", ink).put("updatedAt", updatedAt).put("deleted", deleted)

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

        /** Note valide et réparée si besoin, ou null si elle est inutilisable. */
        fun clean(o: JSONObject?, style: Style): Note? {
            if (o == null) return null
            val id = o.opt("id") as? String ?: return null
            val text = o.opt("text") as? String ?: return null
            val at = (o.opt("updatedAt") as? Number)?.toLong() ?: return null
            if (!ID.matches(id) || at < 0) return null
            val d = style.defaults
            fun color(k: String, def: String) = (o.opt(k) as? String)?.uppercase()?.takeIf(HEX::matches) ?: def
            return Note(
                id, text.take(MAX_TEXT), color("paper", d.paper),
                (o.opt("shape") as? String)?.takeIf { it in style.shapes } ?: d.shape,
                (o.opt("font") as? String)?.takeIf { f -> style.fonts.any { it.id == f } } ?: d.font,
                ((o.opt("size") as? Number)?.toInt() ?: d.size).coerceIn(style.sizes),
                color("ink", d.ink), at, o.opt("deleted") == true,
            )
        }

        fun listFrom(a: JSONArray?, style: Style): List<Note> =
            if (a == null) emptyList() else (0 until a.length()).mapNotNull { clean(a.optJSONObject(it), style) }

        fun listToJson(notes: List<Note>) = JSONArray().apply { notes.forEach { put(it.toJson()) } }
    }
}
