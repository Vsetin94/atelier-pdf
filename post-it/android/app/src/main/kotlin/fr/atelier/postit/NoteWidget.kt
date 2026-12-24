package fr.atelier.postit

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.content.edit
import kotlin.concurrent.thread

/** Un post-it posé sur l'écran d'accueil. */
class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = async { ids.forEach { update(context, it) } }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = async { update(context, id) }

    override fun onDeleted(context: Context, ids: IntArray) = prefs(context).edit { ids.forEach { remove("$it") } }

    private fun async(work: () -> Unit) {
        val pending = goAsync()
        thread { try { work() } finally { pending?.finish() } }
    }

    companion object {
        const val NOTE_ID = "noteId"
        private const val MAX_PX = 900f // un widget trop lourd est refusé par le système

        private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)

        fun bind(context: Context, widgetId: Int, noteId: String) {
            synchronized(this) {
                val before = state(context)
                // La place venait d'être donnée à un autre post-it : il reprend son tour dans la file.
                val ousted = before.bound[widgetId]?.takeIf { it != noteId && it in visible(context) && it !in (before.bound - widgetId).values }
                save(context, before.copy(bound = before.bound + (widgetId to noteId), waiting = listOfNotNull(ousted) + before.waiting - noteId))
            }
            update(context, widgetId)
        }

        private fun visible(c: Context) = NoteStore.get(c).notes.value.filter { it.visible }.sortedBy { it.updatedAt }.map { it.id }
        private fun state(c: Context) = prefs(c).run {
            Slots.State(
                all.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v as String } }.toMap(),
                getStringSet("connus", null).orEmpty(), getString("attente", "")!!.split(' ').filter { it.isNotEmpty() },
            )
        }
        private fun save(c: Context, s: Slots.State) = prefs(c).edit(commit = true) {
            s.bound.forEach { (k, v) -> putString("$k", v) }
            putStringSet("connus", s.known); putString("attente", s.waiting.joinToString(" "))
        }
        private fun ids(c: Context) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, NoteWidget::class.java)).toList()

        enum class Place { SHOWN, FREE, DUPLICATE, NONE }
        /** Où mettre [noteId], et le widget concerné. */
        @Synchronized fun placeFor(context: Context, noteId: String): Pair<Place, Int?> {
            val ids = ids(context)
            val bound = state(context).bound
            val visible = visible(context)
            ids.firstOrNull { bound[it] == noteId }?.let { return Place.SHOWN to it }
            Slots.free(ids, bound, visible)?.let { return Place.FREE to it }
            return Slots.duplicate(ids, bound, visible)?.let { Place.DUPLICATE to it } ?: (Place.NONE to null)
        }

        /** À appeler hors du fil principal : donne les places libres aux nouveaux post-it et redessine tout. */
        @Synchronized fun updateAll(context: Context) {
            val ids = ids(context)
            val old = state(context)
            val next = Slots.fill(ids, old.bound, visible(context), if (prefs(context).contains("connus")) old.known else null, old.waiting)
            if (next != old || !prefs(context).contains("connus")) save(context, next)
            ids.forEach { update(context, it) }
        }

        /** Ouvre la fenêtre système « Ajouter à l'écran d'accueil », pour un post-it ou pour une place libre (null). Rend faux si le lanceur ne sait pas le faire. */
        fun requestPin(context: Context, noteId: String?): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val done = PendingIntent.getBroadcast(
                context, noteId.hashCode(), Intent(context, PinnedReceiver::class.java).putExtra(NOTE_ID, noteId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE, // le système y ajoute l'identifiant du widget
            )
            val preview = noteId?.let { NoteStore.get(context).find(it) }?.let {
                Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, picture(context, it, SizeF(150f, 150f))) }
            }
            return manager.requestPinAppWidget(ComponentName(context, NoteWidget::class.java), preview, done)
        }

        /** Une mise à jour à la fois : sinon un dessin lent, commencé avant une modification, pourrait s'afficher après elle. */
        @Synchronized fun update(context: Context, widgetId: Int) {
            val manager = AppWidgetManager.getInstance(context)
            val noteId = prefs(context).getString("$widgetId", null)
            val note = noteId?.let { NoteStore.get(context).find(it) }
            val views = if (note == null) empty(context, widgetId, noteId != null) else {
                val bySize = sizes(manager.getAppWidgetOptions(widgetId)).associateWith { size ->
                    picture(context, note, size).apply { setOnClickPendingIntent(R.id.root, openNote(context, widgetId, note.id)) }
                }
                if (bySize.size == 1) bySize.values.first() else RemoteViews(bySize)
            }
            manager.updateAppWidget(widgetId, views)
        }

        private fun picture(context: Context, note: Note, size: SizeF): RemoteViews {
            val scale = minOf(context.resources.displayMetrics.density, MAX_PX / maxOf(size.width, size.height))
            val bmp = NoteRenderer.render(context, note, (size.width * scale).toInt(), (size.height * scale).toInt(), scale)
            return RemoteViews(context.packageName, R.layout.note_widget).apply {
                setImageViewBitmap(R.id.image, bmp)
                setContentDescription(R.id.image, note.text.ifBlank { "Post-it vide" })
                // Le lanceur garde la vue précédente : après une place vide, l'image serait restée cachée.
                setViewVisibility(R.id.image, View.VISIBLE)
                setViewVisibility(R.id.message, View.GONE)
            }
        }

        @Suppress("DEPRECATION")
        private fun sizes(o: Bundle): List<SizeF> {
            val exact = o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
                .filter { it.width > 0 && it.height > 0 }.distinct().take(4)
            if (exact.isNotEmpty()) return exact
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 150
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 150
            return listOf(SizeF(w.toFloat(), h.toFloat()))
        }

        private fun empty(context: Context, widgetId: Int, deleted: Boolean) = RemoteViews(context.packageName, R.layout.note_widget).apply {
            setViewVisibility(R.id.image, View.GONE)
            setViewVisibility(R.id.message, View.VISIBLE)
            setTextViewText(R.id.message, if (deleted) "Post-it supprimé.\nPlace libre pour le prochain." else "Place libre pour un post-it")
            val pick = Intent(context, PickNoteActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(context, widgetId, pick, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }

        private fun openNote(context: Context, widgetId: Int, noteId: String): PendingIntent =
            PendingIntent.getActivity(
                context, widgetId, Intent(context, MainActivity::class.java).putExtra(NOTE_ID, noteId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

/** Appelé par le système quand l'utilisateur a accepté d'épingler un post-it. */
class PinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val noteId = intent.getStringExtra(NoteWidget.NOTE_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        Toast.makeText(context, "${if (noteId == null) "Place ajoutée" else "Post-it épinglé"}. Si tu ne vois rien, regarde les autres pages.", Toast.LENGTH_LONG).show()
        val pending = goAsync()
        thread { try { if (noteId == null) NoteWidget.updateAll(context) else NoteWidget.bind(context, widgetId, noteId) } finally { pending.finish() } }
    }
}
