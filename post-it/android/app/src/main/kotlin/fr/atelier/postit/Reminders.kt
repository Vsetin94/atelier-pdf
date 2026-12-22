package fr.atelier.postit

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.edit
import kotlin.concurrent.thread

/** Rappels : une alarme pour le prochain, une notification pour chacun. Le post-it, lui, ne bouge pas. */
object Reminders {
    private const val CHANNEL = "rappels"
    private const val DAY = 86_400_000L
    private fun prefs(c: Context) = c.getSharedPreferences("rappels", Context.MODE_PRIVATE)

    /** Mêmes règles que pc/src/reminders.js. [done] : dernier rappel traité, par note. */
    fun due(notes: List<Note>, done: MutableMap<String, Long>, now: Long): List<Note> = notes.filter { n ->
        if (n.deleted || n.trashed || n.remind == 0L || n.remind > now || done[n.id] == n.remind) return@filter false
        done[n.id] = n.remind
        now - n.remind < DAY
    }

    /** Signale ce qui est dû et programme la suite. À rappeler après chaque changement. */
    @Synchronized fun refresh(context: Context) {
        val notes = NoteStore.get(context).notes.value
        val now = System.currentTimeMillis()
        val done = prefs(context).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap(mutableMapOf())
        val before = done.toMap()
        due(notes, done, now).forEach { show(context, it) }
        if (done != before) prefs(context).edit(commit = true) { done.forEach { (k, v) -> putLong(k, v) } }

        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(context, 0, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val next = notes.filter { !it.deleted && !it.trashed && it.remind > now }.minOfOrNull { it.remind }
        when {
            next == null -> alarms.cancel(ring)
            alarms.canScheduleExactAlarms() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, ring)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, ring)
        }
    }

    private fun show(context: Context, n: Note) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Rappels", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).setData(Uri.parse("postit:${n.id}")).putExtra(NoteWidget.NOTE_ID, n.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = n.text.ifBlank { "Post-it" }
        manager.notify(n.id, 1, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notif).setContentTitle("Rappel")
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

/** Alarme, redémarrage du téléphone, changement d'heure ou mise à jour de l'appli. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        thread { try { Reminders.refresh(context.applicationContext) } finally { pending.finish() } }
    }
}
