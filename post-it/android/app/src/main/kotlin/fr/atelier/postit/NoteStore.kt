package fr.atelier.postit

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** Toutes les notes, y compris les traces de suppression. Chaque changement part aussitôt vers le disque, via [disk]. */
class NoteStore(private val dir: File, private val style: Style, private val disk: Executor = Executor { it.run() }) {
    private val file = File(dir, "postit.json")
    private val bak = File(dir, "postit.json.bak")
    private val state = MutableStateFlow(load())
    val notes: StateFlow<List<Note>> = state

    fun find(id: String) = state.value.firstOrNull { it.id == id && it.visible }

    @Synchronized fun create(from: Note? = null, now: Long = System.currentTimeMillis()): Note {
        val base = Note.create(style, now)
        val n = from?.sameLook(base.id, now) ?: base
        write(state.value + n)
        return n
    }

    @Synchronized fun edit(id: String, change: (Note) -> Note) {
        val old = find(id) ?: return
        val next = change(old)
        // Verrouillé : seul le déverrouillage est accepté.
        if (next != old && !(old.locked && next.locked)) replace(old.edited(change = change))
    }

    /** Met à la corbeille. Un post-it verrouillé reste en place. */
    @Synchronized fun trash(id: String) { find(id)?.takeIf { !it.locked }?.let { n -> replace(n.edited { it.copy(trashed = true) }) } }

    private fun inTrash(id: String) = state.value.firstOrNull { it.id == id && it.trashed && !it.deleted }
    @Synchronized fun restore(id: String) { inTrash(id)?.let { n -> replace(n.edited { it.copy(trashed = false) }) } }

    /** Effacement définitif, depuis la corbeille seulement. */
    @Synchronized fun purge(id: String) { inTrash(id)?.let { replace(it.removed()) } }

    /** Fusionne ce qui vient du PC. Rend vrai si quelque chose a changé ici. */
    @Synchronized fun mergeIn(incoming: List<Note>): Boolean {
        val merged = Note.mergeAll(state.value, incoming)
        if (merged == state.value) return false
        write(merged)
        return true
    }

    private fun replace(n: Note) = write(state.value.map { if (it.id == n.id) n else it })

    private fun write(list: List<Note>) {
        state.value = list
        // Si plusieurs écritures attendent, seule la dernière version compte.
        disk.execute { if (state.value === list) toDisk(list) }
    }

    private fun toDisk(list: List<Note>) {
        dir.mkdirs()
        val tmp = File(dir, "postit.json.tmp")
        FileOutputStream(tmp).use { it.write(JSONObject().put("notes", Note.listToJson(list)).toString().toByteArray()); it.fd.sync() }
        if (file.exists()) file.copyTo(bak, overwrite = true)
        check(tmp.renameTo(file)) { "enregistrement impossible" }
    }

    private fun load(): List<Note> = read(file) ?: read(bak) ?: emptyList()

    private fun read(f: File): List<Note>? {
        if (!f.exists()) return null
        return try {
            Note.listFrom(JSONObject(f.readText()).getJSONArray("notes"), style)
        } catch (_: org.json.JSONException) {
            f.renameTo(File(dir, "${f.name}.corrompu-${System.currentTimeMillis()}"))
            null
        }
    }

    companion object {
        @Volatile private var instance: NoteStore? = null
        fun get(context: Context): NoteStore = instance ?: synchronized(this) {
            instance ?: NoteStore(context.filesDir, Style.get(context), Executors.newSingleThreadExecutor()).also { instance = it }
        }
    }
}
