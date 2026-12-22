package fr.atelier.postit

import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

enum class Link { NONE, SEARCHING, OK, UNREACHABLE, REFUSED }

/** Liaison avec le PC, partagée entre l'appli ouverte et la tâche de fond. */
object Sync {
    val link = MutableStateFlow(Link.NONE)
    /** Change quand des images arrivent : les écrans se redessinent. */
    val imagesVersion = MutableStateFlow(0)
    private val mutex = Mutex()

    private fun prefs(c: Context) = c.getSharedPreferences("liaison", Context.MODE_PRIVATE)
    fun pairing(c: Context): Pairing? = prefs(c).getString("pc", null)?.let(Pairing::parse)

    fun pair(c: Context, p: Pairing) {
        prefs(c).edit { putString("pc", p.toJson().toString()) }
        link.value = Link.SEARCHING
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(
            "liaison", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(wifi).build(),
        )
    }

    fun unpair(c: Context) {
        prefs(c).edit { remove("pc") }
        link.value = Link.NONE
        WorkManager.getInstance(c).cancelUniqueWork("liaison")
    }

    /** Une liaison dès que le Wi-Fi est là, même si l'appli est fermée entre-temps. */
    fun soon(c: Context) {
        if (pairing(c) == null) return
        WorkManager.getInstance(c).enqueueUniqueWork(
            "liaison-maintenant", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(wifi).build(),
        )
    }

    suspend fun run(context: Context) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val p = pairing(context) ?: run { link.value = Link.NONE; return@withContext }
            if (link.value == Link.NONE) link.value = Link.SEARCHING
            val store = NoteStore.get(context)
            val images = ImageStore.get(context)
            val before = images.list().size
            val r = SyncClient(Style.get(context)).sync(p, store.notes.value, images)
            // Relié à un autre PC, ou dissocié, pendant l'échange : on ignore le résultat.
            if (pairing(context)?.key?.contentEquals(p.key) != true) return@withContext
            when (r) {
                is SyncResult.Ok -> {
                    if (p.hosts.firstOrNull() != r.host) {
                        val known = p.copy(hosts = (listOf(r.host) + p.hosts).distinct().take(6))
                        prefs(context).edit { putString("pc", known.toJson().toString()) }
                    }
                    val changed = store.mergeIn(r.notes)
                    if (images.list().size != before) imagesVersion.value++
                    if (changed || images.list().size != before) NoteWidget.updateAll(context)
                    if (changed) Reminders.refresh(context)
                    link.value = Link.OK
                }
                SyncResult.Refused -> link.value = Link.REFUSED
                SyncResult.Unreachable -> link.value = Link.UNREACHABLE
            }
        }
    }

    private val wifi = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Sync.run(applicationContext)
        return Result.success() // PC éteint : la prochaine tâche périodique réessaiera
    }
}
