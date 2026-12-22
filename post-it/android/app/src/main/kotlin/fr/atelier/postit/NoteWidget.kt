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
            prefs(context).edit(commit = true) { putString("$widgetId", noteId) }
            update(context, widgetId)
        }

        /** À appeler hors du fil principal : redessine les widgets, tous ou ceux de [noteId]. */
        fun updateAll(context: Context) {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, NoteWidget::class.java)).forEach { update(context, it) }
        }

        /** Ouvre la fenêtre système « Ajouter à l'écran d'accueil ». Rend faux si le lanceur ne sait pas le faire. */
        fun requestPin(context: Context, noteId: String): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val done = PendingIntent.getBroadcast(
                context, noteId.hashCode(), Intent(context, PinnedReceiver::class.java).putExtra(NOTE_ID, noteId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE, // le système y ajoute l'identifiant du widget
            )
            val preview = NoteStore.get(context).find(noteId)?.let {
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
            setTextViewText(R.id.message, if (deleted) "Post-it supprimé.\nTouche pour en choisir un autre." else "Touche pour choisir un post-it.")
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
        val noteId = intent.getStringExtra(NoteWidget.NOTE_ID) ?: return
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        Toast.makeText(context, "Post-it épinglé. Si tu ne le vois pas, regarde les autres pages de l’écran d’accueil.", Toast.LENGTH_LONG).show()
        val pending = goAsync()
        thread { try { NoteWidget.bind(context, widgetId, noteId) } finally { pending.finish() } }
    }
}
