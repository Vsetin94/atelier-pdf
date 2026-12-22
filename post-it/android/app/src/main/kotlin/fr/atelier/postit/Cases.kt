package fr.atelier.postit

/** Cases à cocher, écrites dans le texte lui-même. Mêmes règles que pc/src/ui/cases.js. */
object Cases {
    data class Edit(val text: String, val pos: Int)

    private fun lineStart(t: String, p: Int) = if (p == 0) 0 else t.lastIndexOf('\n', p - 1) + 1
    private fun lineEnd(t: String, p: Int) = t.indexOf('\n', p).let { if (it < 0) t.length else it }
    private fun boxed(t: String, at: Int = 0) = t.startsWith("☐ ", at) || t.startsWith("☑ ", at)

    /** Ajoute une case aux lignes choisies, ou les retire si elles en ont toutes une. */
    fun list(text: String, start: Int, end: Int): Edit {
        val a = lineStart(text, start)
        val b = lineEnd(text, end)
        val lines = text.substring(a, b).split('\n')
        val all = lines.all { boxed(it) }
        val next = lines.joinToString("\n") { if (all) it.drop(2) else if (boxed(it)) it else "☐ $it" }
        return Edit(text.substring(0, a) + next + text.substring(b), maxOf(a, end + next.length - (b - a)))
    }

    /** Entrée : continue la liste, ou la termine si la ligne est vide. null = Entrée ordinaire. */
    fun enter(text: String, pos: Int): Edit? {
        val a = lineStart(text, pos)
        if (!boxed(text, a) || pos < a + 2) return null
        if (lineEnd(text, pos) == a + 2) return Edit(text.removeRange(a, a + 2), a)
        return Edit(text.substring(0, pos) + "\n☐ " + text.substring(pos), pos + 3)
    }

    /** Coche ou décoche si la position touche une case. */
    fun tick(text: String, pos: Int): Edit? {
        val a = lineStart(text, pos)
        if (!boxed(text, a) || pos > a + 1) return null
        return Edit(text.substring(0, a) + (if (text[a] == '☐') '☑' else '☐') + text.substring(a + 1), pos)
    }
}
