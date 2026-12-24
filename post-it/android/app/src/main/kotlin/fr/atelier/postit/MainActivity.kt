package fr.atelier.postit

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import kotlin.concurrent.thread

private val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)

class MainActivity : ComponentActivity() {
    private var openId by mutableStateOf<String?>(null)
    private val store by lazy { NoteStore.get(this) }

    private val scan = registerForActivityResult(ScanContract()) { r ->
        val text = r.contents ?: return@registerForActivityResult
        val pairing = Pairing.parse(text)
        if (pairing == null) toast("Ce QR code n’est pas celui de Post-it sur le PC.")
        else {
            Sync.pair(this, pairing)
            lifecycleScope.launch { Sync.run(applicationContext) }
        }
    }

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = openId
        if (uri == null || id == null) return@registerForActivityResult
        lifecycleScope.launch {
            val hash = withContext(Dispatchers.IO) { Photos.import(applicationContext, uri) }
            if (hash == null) toast("Cette photo ne peut pas être ouverte.") else store.edit(id) { it.copy(photo = hash) }
        }
    }
    private val dictation = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return@registerForActivityResult
        openId?.let { id -> store.edit(id) { it.copy(text = listOf(it.text, said).filter(String::isNotBlank).joinToString(if (it.text.endsWith(" ")) "" else " ").take(Note.MAX_TEXT)) } }
    }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) thread { Reminders.refresh(applicationContext) }
        else toast("Sans les notifications, le téléphone ne pourra pas te rappeler tes post-it.")
    }
    private var drawing by mutableStateOf(false)
    private var inTrash by mutableStateOf(false)
    private var asked = false

    private var pinAsk by mutableStateOf<Triple<NoteWidget.Companion.Place, Int, String>?>(null)

    /** Une place existante d'abord : le lanceur n'a alors rien à ajouter. */
    private fun pin(id: String) {
        val (place, widget) = NoteWidget.placeFor(this, id)
        when {
            widget == null -> requestPin(id)
            place == NoteWidget.Companion.Place.FREE -> fillPlace(widget, id)
            else -> pinAsk = Triple(place, widget, id)
        }
    }
    private fun fillPlace(widget: Int, id: String) {
        val app = applicationContext
        thread { NoteWidget.bind(app, widget, id) }
        toast("C’est fait : le post-it est à sa place sur l’écran d’accueil.")
    }
    private fun requestPin(id: String?) {
        if (!NoteWidget.requestPin(this, id)) toast("Ajoute le widget Post-it depuis l’écran d’accueil : appui long, puis Widgets.")
    }

    private fun dictate() = try {
        dictation.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true).putExtra(RecognizerIntent.EXTRA_PROMPT, "Dicte ton post-it"))
    } catch (_: ActivityNotFoundException) { toast("La dictée n’est pas disponible. Utilise le micro du clavier.") }

    private fun chooseReminder(note: Note) {
        val c = Calendar.getInstance().apply { if (note.remind > timeInMillis) timeInMillis = note.remind else add(Calendar.HOUR_OF_DAY, 1) }
        DatePickerDialog(this, { _, y, m, d ->
            TimePickerDialog(this, { _, h, min ->
                c.set(y, m, d, h, min, 0); c.set(Calendar.MILLISECOND, 0)
                if (c.timeInMillis <= System.currentTimeMillis()) toast("Cette heure est déjà passée.")
                else store.edit(note.id) { it.copy(remind = c.timeInMillis) }
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    /** Demandé seulement quand un rappel existe, qu'il vienne du téléphone ou du PC. */
    private fun askNotifications(notes: List<Note>) {
        if (asked || Build.VERSION.SDK_INT < 33 || notes.none { it.visible && it.remind > System.currentTimeMillis() }) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        asked = true
        notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    @OptIn(FlowPreview::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(lightBars, lightBars)
        openId = if (savedInstanceState != null) savedInstanceState.getString(NoteWidget.NOTE_ID) else intent.getStringExtra(NoteWidget.NOTE_ID)

        if (savedInstanceState == null) ImageStore.get(this).gc(store.notes.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch(Dispatchers.Default) { store.notes.debounce(400).collect { NoteWidget.updateAll(applicationContext); Reminders.refresh(applicationContext) } }
                launch { store.notes.collect(::askNotifications) }
                while (true) {
                    Sync.run(applicationContext)
                    // Toutes les 5 s, ou juste après une modification.
                    withTimeoutOrNull(5000) { store.notes.drop(1).first(); delay(700) }
                }
            }
        }
        setContent {
            val notes by store.notes.collectAsStateWithLifecycle()
            val link by Sync.link.collectAsStateWithLifecycle()
            AppTheme {
                val open = notes.firstOrNull { it.id == openId && it.visible }
                val visible = notes.filter { it.visible }.sortedByDescending { it.updatedAt }
                if (open != null && drawing && !open.locked) {
                    BackHandler { drawing = false }
                    DrawScreen(open, remember { ImageStore.get(this).file(open.drawing)?.let { BitmapFactory.decodeFile(it.path) } }, onCancel = { drawing = false }, onSave = { b ->
                        val hash = b?.let { Photos.save(applicationContext, it, Bitmap.CompressFormat.PNG) }.orEmpty()
                        store.edit(open.id) { it.copy(drawing = hash) }
                        drawing = false
                    })
                } else if (open != null) {
                    BackHandler { openId = null }
                    EditorScreen(
                        open, visible.map { it.category }.filter { it.isNotEmpty() }.distinct(), { change -> store.edit(open.id, change) },
                        EditorActions(
                            back = { openId = null },
                            pin = { pin(open.id) },
                            delete = { store.trash(open.id); openId = null },
                            photo = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            draw = { drawing = true }, dictate = ::dictate, remind = { chooseReminder(open) },
                            latest = { store.find(open.id) ?: open },
                        ),
                    )
                } else if (inTrash) {
                    BackHandler { inTrash = false }
                    TrashScreen(
                        notes.filter { it.trashed && !it.deleted }.sortedByDescending { it.updatedAt }, { inTrash = false },
                        onRestore = { store.restore(it.id) }, onPurge = { l -> l.forEach { store.purge(it.id) } },
                    )
                } else ListScreen(
                    notes = visible, link = link, pcName = if (link == Link.NONE) null else Sync.pairing(this)?.name,
                    onOpen = { openId = it.id }, onNew = { drawing = false; openId = store.create().id },
                    onScan = ::startScan, onUnlink = { Sync.unpair(this) },
                    trashed = notes.count { it.trashed && !it.deleted }, onTrash = { inTrash = true }, onAddPlace = { requestPin(null) },
                )
                pinAsk?.let { (place, widget, id) ->
                    val shown = place == NoteWidget.Companion.Place.SHOWN
                    AlertDialog(
                        onDismissRequest = { pinAsk = null },
                        title = { Text(if (shown) "Déjà sur l’écran d’accueil" else "Réutiliser un doublon ?") },
                        text = { Text(if (shown) "Ce post-it est déjà posé. Si tu ne le vois pas, regarde les autres pages de l’écran d’accueil." else "Un autre post-it est affiché en plusieurs exemplaires. L’un d’eux peut laisser sa place à celui-ci.") },
                        confirmButton = { TextButton({ pinAsk = null; if (!shown) fillPlace(widget, id) }) { Text(if (shown) "OK" else "Réutiliser") } },
                        dismissButton = { TextButton({ pinAsk = null; requestPin(id) }) { Text(if (shown) "Ajouter un autre exemplaire" else "Ajouter à côté") } },
                    )
                }
            }
        }
    }

    private fun startScan() = scan.launch(
        ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setOrientationLocked(false)
            .setPrompt("Sur le PC : Post-it, puis « Relier le téléphone »"),
    )

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(NoteWidget.NOTE_ID)?.let { if (it != openId) drawing = false; openId = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(NoteWidget.NOTE_ID, openId)
    }

    override fun onStop() {
        super.onStop()
        val app = applicationContext
        thread { NoteWidget.updateAll(app); Reminders.refresh(app) }
        Sync.soon(app)
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}

/** Choix du post-it affiché par un widget ajouté à la main. */
class PickNoteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(lightBars, lightBars)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        setResult(RESULT_CANCELED, result)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val store = NoteStore.get(this)
        fun choose(id: String) {
            lifecycleScope.launch {
                withContext(Dispatchers.Default) { NoteWidget.bind(applicationContext, widgetId, id) }
                setResult(RESULT_OK, result)
                finish()
            }
        }
        setContent {
            val notes by store.notes.collectAsStateWithLifecycle()
            AppTheme {
                PickScreen(notes.filter { it.visible }.sortedByDescending { it.updatedAt }, onPick = { choose(it.id) }, onNew = {
                    val n = store.create()
                    choose(n.id)
                    startActivity(Intent(this, MainActivity::class.java).putExtra(NoteWidget.NOTE_ID, n.id))
                })
            }
        }
    }
}
