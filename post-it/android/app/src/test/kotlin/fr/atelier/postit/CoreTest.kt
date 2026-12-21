package fr.atelier.postit

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import java.util.Base64

class CoreTest {
    private val partage = File(System.getProperty("partage")!!)
    private val style = Style(File(partage, "style.json").readText())
    private val vectors = JSONObject(File(partage, "vecteurs.json").readText())
    private fun tmp() = Files.createTempDirectory("postit").toFile()

    @Test fun `fusion selon les vecteurs partagés`() {
        val a = vectors.getJSONArray("merge")
        for (i in 0 until a.length()) a.getJSONObject(i).run {
            val x = Note.clean(getJSONObject("a"), style)!!
            val y = Note.clean(getJSONObject("b"), style)!!
            val win = if (getString("win") == "a") x else y
            assertEquals(getString("name"), win, Note.merge(x, y))
            assertEquals(getString("name"), win, Note.merge(y, x))
        }
    }

    @Test fun `déchiffre le message du PC, refuse une autre clé`() {
        val c = vectors.getJSONObject("crypto")
        val key = Base64.getUrlDecoder().decode(c.getString("key"))
        val o = SyncCrypto.open(key, c.getString("sealed"), "postit-req")
        assertEquals(JSONObject(c.getString("plain")).toString(), o.toString())
        assertThrows(Exception::class.java) { SyncCrypto.open(ByteArray(32), c.getString("sealed"), "postit-req") }
        assertThrows(Exception::class.java) { SyncCrypto.open(key, c.getString("sealed"), "postit-res") }
        assertEquals("é", SyncCrypto.open(key, SyncCrypto.seal(key, JSONObject().put("a", "é"), "x"), "x").getString("a"))
    }

    @Test fun `une édition bat la version remplacée même si l'horloge retarde`() {
        val n = Note.create(style, 9000)
        assertEquals(9001, n.edited(2000) { it.copy(text = "x") }.updatedAt)
    }

    @Test fun `une note supprimée ne revient pas`() {
        val s = NoteStore(tmp(), style)
        val n = s.create()
        s.remove(n.id)
        assertFalse(s.mergeIn(listOf(n)))
        assertNull(s.find(n.id))
    }

    @Test fun `notes invalides rejetées ou réparées`() {
        val ok = Note.create(style, 5)
        assertEquals(ok, Note.clean(ok.toJson(), style))
        assertNull(Note.clean(ok.toJson().put("id", "../x"), style))
        assertNull(Note.clean(ok.toJson().put("updatedAt", "x"), style))
        val r = Note.clean(ok.toJson().put("shape", "nope").put("size", 9999).put("paper", "url(x)"), style)!!
        assertEquals("square", r.shape); assertEquals(60, r.size); assertEquals("#FFE66D", r.paper)
    }

    @Test fun `relit ses données et reprend la sauvegarde si le fichier est abîmé`() {
        val d = tmp()
        val s = NoteStore(d, style)
        val n = s.create()
        s.edit(n.id) { it.copy(text = "garde é") }
        s.edit(n.id) { it.copy(size = 30) }
        assertEquals(s.notes.value, NoteStore(d, style).notes.value)
        File(d, "postit.json").writeText("{\"notes\":[{")
        assertEquals("garde é", NoteStore(d, style).notes.value.single().text)
    }

    @Test fun `QR code étranger refusé`() {
        assertNull(Pairing.parse("https://exemple.fr"))
        assertNull(Pairing.parse("""{"p":"postit","v":1,"id":"a","key":"AAAA","port":1,"hosts":[]}"""))
    }

    /** Le vrai serveur du PC, lancé avec Node. */
    private fun withPc(block: (Pairing) -> Unit) {
        val script = """
            const {startServer}=require('./src/server');const n=require('./src/notes');let l=[n.create({text:'du pc'})];
            startServer({port:0,getId:()=>'pc1',getKey:()=>Buffer.alloc(32,7).toString('base64url'),onSync:x=>(l=n.mergeAll(l,x))}).then(s=>console.log(s.port))"""
        val p = ProcessBuilder("node", "-e", script).directory(File(System.getProperty("pc")!!)).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        try {
            block(Pairing("pc1", ByteArray(32) { 7 }, p.inputStream.bufferedReader().readLine().trim().toInt(), listOf("127.0.0.1"), "PC"))
        } finally { p.destroy() }
    }

    @Test fun `échange avec le vrai serveur du PC`() = withPc { p ->
        assertEquals(p, Pairing.parse(p.toJson().toString()))
        val s = NoteStore(tmp(), style)
        val mine = s.create(); s.edit(mine.id) { it.copy(text = "du téléphone 🎉") }
        val client = SyncClient(style) { listOf(InetAddress.getByName("127.0.0.1")) }
        val r = client.sync(p, s.notes.value) as SyncResult.Ok
        assertTrue(s.mergeIn(r.notes))
        assertEquals(setOf("du pc", "du téléphone 🎉"), s.notes.value.map { it.text }.toSet())
        assertFalse(s.mergeIn((client.sync(p, s.notes.value) as SyncResult.Ok).notes))
        // Suppression ici : le PC la garde.
        s.remove(mine.id)
        val after = client.sync(p, s.notes.value) as SyncResult.Ok
        assertTrue(after.notes.first { it.id == mine.id }.deleted)
    }

    @Test fun `mauvaise clé, PC absent, adresse changée`() = withPc { p ->
        val client = SyncClient(style) { listOf(InetAddress.getByName("127.0.0.1")) }
        assertEquals(SyncResult.Refused, client.sync(p.copy(key = ByteArray(32)), emptyList()))
        val moved = client.sync(p.copy(hosts = emptyList()), emptyList())
        assertEquals("127.0.0.1", (moved as SyncResult.Ok).host)
        assertEquals(SyncResult.Unreachable, SyncClient(style) { emptyList() }.sync(p.copy(port = 1), emptyList()))
    }
}
