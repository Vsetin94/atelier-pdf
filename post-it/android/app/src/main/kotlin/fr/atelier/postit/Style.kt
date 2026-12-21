package fr.atelier.postit

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Shape(val id: String, val label: String, val path: String, val fold: String?, val box: List<Float>) {
    val centered get() = id == "circle" || id == "heart" || id == "star"
}
class NoteFont(val id: String, val label: String, val file: String)

/** Contenu de partage/style.json, commun au téléphone et au PC. */
class Style(json: String) {
    private val o = JSONObject(json)
    val shapes: Map<String, Shape> = o.getJSONObject("shapes").let { s ->
        s.keys().asSequence().associateWith { k ->
            val v = s.getJSONObject(k)
            val box = v.getJSONArray("box")
            Shape(k, v.getString("label"), v.getString("path"), v.optString("fold").ifEmpty { null }, List(4) { box.getDouble(it).toFloat() })
        }
    }
    val fonts = o.getJSONArray("fonts").let { a ->
        List(a.length()) { i -> a.getJSONObject(i).run { NoteFont(getString("id"), getString("label"), getString("file")) } }
    }
    val papers = strings(o.getJSONArray("papers"))
    val inks = strings(o.getJSONArray("inks"))
    val sizes = o.getJSONObject("sizes").run { getInt("min")..getInt("max") }
    val defaults = o.getJSONObject("defaults").run {
        Note("", getString("text"), getString("paper"), getString("shape"), getString("font"), getInt("size"), getString("ink"), 0)
    }

    private fun strings(a: JSONArray) = List(a.length()) { a.getString(it) }

    companion object {
        @Volatile private var instance: Style? = null
        fun get(context: Context): Style = instance ?: synchronized(this) {
            instance ?: Style(context.assets.open("style.json").bufferedReader().use { it.readText() }).also { instance = it }
        }
    }
}
