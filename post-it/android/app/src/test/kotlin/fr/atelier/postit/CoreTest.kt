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
        s.trash(n.id)
        assertFalse(s.mergeIn(listOf(n)))
        assertNull(s.find(n.id))
        s.restore(n.id); assertNotNull(s.find(n.id))
        s.trash(n.id); s.purge(n.id); s.restore(n.id)
        assertFalse(s.mergeIn(listOf(n)))
        assertNull(s.find(n.id))
    }

    @Test fun `places de l'accueil, remplies sans jamais remplacer un post-it affiché`() {
        val w = listOf(1, 2, 3)
        // Première fois : les anciennes notes ne prennent pas les places.
        val a = Slots.fill(w, mapOf(1 to "a"), listOf("a", "b"), null, emptyList())
        assertEquals(mapOf(1 to "a"), a.bound); assertTrue(a.waiting.isEmpty())
        // Trois nouvelles pour deux places : la dernière attend.
        val b = Slots.fill(w, a.bound, listOf("a", "b", "c", "d", "e"), a.known, a.waiting)
        assertEquals(mapOf(1 to "a", 2 to "c", 3 to "d"), b.bound); assertEquals(listOf("e"), b.waiting)
        assertEquals(b, Slots.fill(w, b.bound, listOf("a", "b", "c", "d", "e"), b.known, b.waiting))
        // « a » supprimé : sa place va à celle qui attendait.
        val c = Slots.fill(w, b.bound, listOf("b", "c", "d", "e"), b.known, b.waiting)
        assertEquals("e", c.bound[1]); assertTrue(c.waiting.isEmpty())
        // Restauré sans place : il attend, puis prend la place ajoutée.
        val d = Slots.fill(w, c.bound, listOf("a", "b", "c", "d", "e"), c.known, c.waiting)
        assertEquals(listOf("a"), d.waiting)
        assertEquals("a", Slots.fill(w + 4, d.bound, listOf("a", "b", "c", "d", "e"), d.known, d.waiting).bound[4])
        assertEquals(2, Slots.duplicate(w, mapOf(1 to "a", 2 to "a", 3 to "b"), listOf("a", "b")))
        assertNull(Slots.duplicate(w, mapOf(1 to "a", 2 to "b", 3 to "c"), listOf("a", "b", "c")))
        assertEquals(3, Slots.free(w, mapOf(1 to "a", 2 to "b", 3 to "x"), listOf("a", "b")))
    }

    @Test fun `verrou, ni modification ni corbeille`() {
        val s = NoteStore(tmp(), style)
        val n = s.create()
        s.edit(n.id) { it.copy(locked = true) }
        s.edit(n.id) { it.copy(text = "x") }; s.trash(n.id)
        assertEquals("", s.find(n.id)!!.text)
        s.edit(n.id) { it.copy(locked = false) }; s.edit(n.id) { it.copy(text = "x") }
        assertEquals("x", s.find(n.id)!!.text)
    }

    @Test fun `cases à cocher selon les vecteurs partagés`() {
        val a = vectors.getJSONArray("cases")
        for (i in 0 until a.length()) a.getJSONObject(i).run {
            val t = getString("text"); val p = getInt("start")
            val r = when (getString("op")) { "list" -> Cases.list(t, p, getInt("end")); "enter" -> Cases.enter(t, p); else -> Cases.tick(t, p) }
            assertEquals("cas $i", if (isNull("out")) null else Cases.Edit(getString("out"), getInt("outEnd")), r)
        }
    }

    @Test fun `rappels, une fois, même en retard`() {
        val t = 1_000_000_000_000
        val n = Note.create(style, 1).copy(remind = t)
        val done = mutableMapOf<String, Long>()
        assertTrue(Reminders.due(listOf(n), done, t - 1).isEmpty())
        assertEquals(1, Reminders.due(listOf(n), done, t + 3_600_000).size)
        assertTrue(Reminders.due(listOf(n), done, t + 3_600_001).isEmpty())
        assertTrue(Reminders.due(listOf(n.copy(trashed = true)), mutableMapOf(), t).isEmpty())
        assertTrue(Reminders.due(listOf(n), mutableMapOf(), t + 2 * 86_400_000L).isEmpty())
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
            const {startServer}=require('./src/server');const n=require('./src/notes');const {Images}=require('./src/images');
            const im=new Images(require('fs').mkdtempSync(require('os').tmpdir()+'/im-'));const png=k=>Buffer.concat([Buffer.from('\x89PNG','latin1'),Buffer.alloc(k,1)]);
            let l=[n.create({text:'du pc',photo:im.put(png(1500000)),drawing:im.put(png(1500001))})];
            startServer({port:0,getId:()=>'pc1',getKey:()=>Buffer.alloc(32,7).toString('base64url'),onSync:x=>{im.receive(x.blobs);l=n.mergeAll(l,x.notes);return {notes:l,...im.reply(l,x.have)}}}).then(s=>console.log(s.port))"""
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
        s.trash(mine.id); s.purge(mine.id)
        val after = client.sync(p, s.notes.value) as SyncResult.Ok
        assertTrue(after.notes.first { it.id == mine.id }.deleted)
    }

    @Test fun `les photos passent dans les deux sens`() = withPc { p ->
        val s = NoteStore(tmp(), style)
        val images = ImageStore(tmp())
        val mine = images.put(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()) + ByteArray(1_400_000) { 3 })!!
        val n = s.create(); s.edit(n.id) { it.copy(photo = mine) }
        val client = SyncClient(style) { emptyList() }
        s.mergeIn((client.sync(p, s.notes.value, images) as SyncResult.Ok).notes)
        assertEquals(3, images.list().size)
        assertEquals(ImageStore.refs(s.notes.value), images.list().toSet())
        // Le PC a bien la mienne : un téléphone neuf la reçoit.
        val other = ImageStore(tmp())
        client.sync(p, emptyList(), other)
        assertTrue(other.has(mine))
        images.gc(emptyList()); assertTrue(images.list().isEmpty())
    }

    @Test fun `mauvaise clé, PC absent, adresse changée`() = withPc { p ->
        val client = SyncClient(style) { listOf(InetAddress.getByName("127.0.0.1")) }
        assertEquals(SyncResult.Refused, client.sync(p.copy(key = ByteArray(32)), emptyList()))
        val moved = client.sync(p.copy(hosts = emptyList()), emptyList())
        assertEquals("127.0.0.1", (moved as SyncResult.Ok).host)
        assertEquals(SyncResult.Unreachable, SyncClient(style) { emptyList() }.sync(p.copy(port = 1), emptyList()))
    }
}
