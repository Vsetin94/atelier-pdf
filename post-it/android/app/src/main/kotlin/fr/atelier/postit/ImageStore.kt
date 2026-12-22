package fr.atelier.postit

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/** Photos et dessins, un fichier par image, nommé par son empreinte. Voir pc/src/images.js. */
class ImageStore(private val dir: File) {
    init { dir.mkdirs() }

    @Synchronized fun put(bytes: ByteArray): String? {
        val jpg = bytes.size > 4 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        val png = bytes.size > 4 && String(bytes, 1, 3, Charsets.ISO_8859_1) == "PNG"
        if (bytes.size > MAX || !(jpg || png)) return null
        val h = hash(bytes)
        if (!has(h)) {
            val tmp = File(dir, "$h.tmp")
            tmp.writeBytes(bytes)
            check(tmp.renameTo(File(dir, h))) { "image non enregistrée" }
        }
        return h
    }
    fun has(h: String) = HASH.matches(h) && File(dir, h).exists()
    fun file(h: String): File? = if (has(h)) File(dir, h) else null
    fun list(): List<String> = dir.list().orEmpty().filter(HASH::matches)

    /** Efface les images dont plus aucune note ne se sert. */
    @Synchronized fun gc(notes: List<Note>) {
        val used = refs(notes)
        dir.listFiles().orEmpty().filter { it.name !in used }.forEach { it.delete() }
    }

    fun receive(blobs: JSONObject?): Int = blobs?.keys()?.asSequence()?.count { h ->
        val bytes = try { Base64.getDecoder().decode(blobs.optString(h)) } catch (_: IllegalArgumentException) { return@count false }
        HASH.matches(h) && !has(h) && hash(bytes) == h && put(bytes) != null
    } ?: 0

    /** Les images demandées par le PC, dans la limite d'un message. */
    fun pack(need: JSONArray?): JSONObject {
        val out = JSONObject()
        var total = 0L
        for (i in 0 until (need?.length() ?: 0)) {
            val f = file(need!!.optString(i)) ?: continue
            if (total > 0 && total + f.length() > BUDGET) continue
            total += f.length()
            out.put(f.name, Base64.getEncoder().encodeToString(f.readBytes()))
        }
        return out
    }

    companion object {
        const val MAX = 2 * 1024 * 1024
        private const val BUDGET = 2_600_000
        val HASH = Regex("[0-9a-f]{64}")
        private fun hash(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
        fun refs(notes: List<Note>) = notes.filter { !it.deleted }.flatMap { listOf(it.photo, it.drawing) }.filter { it.isNotEmpty() }.toSet()

        @Volatile private var instance: ImageStore? = null
        fun get(context: Context): ImageStore = instance ?: synchronized(this) {
            instance ?: ImageStore(File(context.filesDir, "images")).also { instance = it }
        }
    }
}
