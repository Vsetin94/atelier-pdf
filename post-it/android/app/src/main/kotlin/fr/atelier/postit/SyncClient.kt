package fr.atelier.postit

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URL
import java.util.Base64

/** Le PC relié, tel que lu dans le QR code. */
data class Pairing(val id: String, val key: ByteArray, val port: Int, val hosts: List<String>, val name: String) {
    fun toJson() = JSONObject().put("p", "postit").put("v", 1).put("id", id)
        .put("key", Base64.getUrlEncoder().withoutPadding().encodeToString(key))
        .put("port", port).put("hosts", org.json.JSONArray(hosts)).put("name", name)

    override fun equals(other: Any?) = other is Pairing && toJson().toString() == other.toJson().toString()
    override fun hashCode() = id.hashCode()

    companion object {
        private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

        fun parse(text: String): Pairing? = try {
            val o = JSONObject(text)
            val key = Base64.getUrlDecoder().decode(o.getString("key"))
            val hosts = o.getJSONArray("hosts").let { a -> List(a.length()) { a.getString(it) } }.filter(IPV4::matches)
            val port = o.getInt("port")
            if (o.getString("p") != "postit" || o.getInt("v") != 1 || key.size != 32 || port !in 1..65535) null
            else Pairing(o.getString("id"), key, port, hosts, o.optString("name", "PC"))
        } catch (_: JSONException) { null } catch (_: IllegalArgumentException) { null }
    }
}

sealed interface SyncResult {
    /** Réussi ; [host] est l'adresse qui a répondu. */
    data class Ok(val notes: List<Note>, val host: String) : SyncResult
    /** Un PC répond mais ne reconnaît plus la clé. */
    data object Refused : SyncResult
    data object Unreachable : SyncResult
}

class SyncClient(private val style: Style, private val broadcast: () -> List<InetAddress> = ::localBroadcasts) {
    /** Échange les notes, puis les images qui manquent d'un côté ou de l'autre. */
    fun sync(p: Pairing, notes: List<Note>, images: ImageStore? = null): SyncResult {
        need = null
        var r = exchange(p, notes, images)
        var rounds = 0
        while (images != null && r is SyncResult.Ok && rounds++ < 30 && ((need?.length() ?: 0) > 0 || received > 0)) {
            r = exchange(p.copy(hosts = listOf(r.host)), r.notes, images).takeIf { it is SyncResult.Ok } ?: return r
        }
        return r
    }
    private var need: JSONArray? = null
    private var received = 0

    private fun exchange(p: Pairing, notes: List<Note>, images: ImageStore?): SyncResult {
        var refused = false
        fun attempt(host: String): SyncResult.Ok? = when (val r = post(p, host, notes, images)) {
            is SyncResult.Ok -> r
            SyncResult.Refused -> { refused = true; null }
            SyncResult.Unreachable -> null
        }
        for (h in p.hosts) attempt(h)?.let { return it }
        discover(p)?.takeIf { it !in p.hosts }?.let { h -> attempt(h)?.let { return it } }
        return if (refused) SyncResult.Refused else SyncResult.Unreachable
    }

    private fun post(p: Pairing, host: String, notes: List<Note>, images: ImageStore?): SyncResult {
        var c: HttpURLConnection? = null
        return try {
            val body = SyncCrypto.seal(p.key, JSONObject().put("notes", Note.listToJson(notes)).apply {
                if (images != null) put("have", JSONArray(images.list())).put("blobs", images.pack(need))
            }, "postit-req").toByteArray()
            c = (URL("http://$host:${p.port}/sync").openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 1500; readTimeout = 10000
                doOutput = true; useCaches = false; setFixedLengthStreamingMode(body.size)
            }
            c.outputStream.use { it.write(body) }
            when (c.responseCode) {
                200 -> {
                    val o = SyncCrypto.open(p.key, c.inputStream.bufferedReader().use { it.readText() }, "postit-res")
                    received = images?.receive(o.optJSONObject("blobs")) ?: 0
                    need = o.optJSONArray("need")
                    SyncResult.Ok(Note.listFrom(o.optJSONArray("notes"), style), host)
                }
                403 -> SyncResult.Refused
                else -> SyncResult.Unreachable
            }
        } catch (_: IOException) { SyncResult.Unreachable
        } catch (_: java.security.GeneralSecurityException) { SyncResult.Unreachable // un autre appareil a répondu
        } catch (_: IllegalArgumentException) { SyncResult.Unreachable
        } catch (_: JSONException) { SyncResult.Unreachable
        } finally { c?.disconnect() }
    }

    /** Demande « où est ce PC ? » sur le réseau local. */
    fun discover(p: Pairing): String? = try {
        DatagramSocket().use { s ->
            s.broadcast = true
            s.soTimeout = 1200
            val ask = "POSTIT1?${p.id}".toByteArray()
            for (a in broadcast()) try { s.send(DatagramPacket(ask, ask.size, a, p.port)) } catch (_: IOException) { }
            val buf = DatagramPacket(ByteArray(256), 256)
            s.receive(buf)
            if (String(buf.data, 0, buf.length) == "POSTIT1!${p.id}") buf.address.hostAddress else null
        }
    } catch (_: IOException) { null }

    companion object {
        fun localBroadcasts(): List<InetAddress> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { i -> i.interfaceAddresses.mapNotNull { it.broadcast } }
    }
}
