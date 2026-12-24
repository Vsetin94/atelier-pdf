package fr.atelier.postit

/**
 * Les places de l'écran d'accueil. Un nouveau post-it occupe la première place libre, sans rien demander au lanceur ;
 * s'il n'y en a pas, il attend. Un post-it affiché n'est jamais remplacé.
 */
object Slots {
    data class State(val bound: Map<Int, String>, val known: Set<String>, val waiting: List<String>)

    /** [known] : notes visibles la dernière fois, null au premier passage (les anciennes notes ne prennent alors pas de place). */
    fun fill(widgets: List<Int>, bound: Map<Int, String>, visible: List<String>, known: Set<String>?, waiting: List<String>): State {
        val shown = widgets.mapNotNull { bound[it] }.toSet()
        val queue = (waiting + visible.filter { known != null && it !in known }).distinct().filter { it in visible && it !in shown }
        val free = widgets.filter { bound[it] !in visible }
        return State(bound + free.zip(queue), visible.toSet(), queue.drop(free.size))
    }

    fun free(widgets: List<Int>, bound: Map<Int, String>, visible: List<String>): Int? = widgets.firstOrNull { bound[it] !in visible }

    /** Une place qui montre un post-it déjà affiché ailleurs. */
    fun duplicate(widgets: List<Int>, bound: Map<Int, String>, visible: List<String>): Int? {
        val seen = mutableSetOf<String>()
        return widgets.firstOrNull { w -> bound[w]?.let { it in visible && !seen.add(it) } ?: false }
    }
}
