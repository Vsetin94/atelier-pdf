package fr.atelier.postit

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

    @OptIn(FlowPreview::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(lightBars, lightBars)
        openId = if (savedInstanceState != null) savedInstanceState.getString(NoteWidget.NOTE_ID) else intent.getStringExtra(NoteWidget.NOTE_ID)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch(Dispatchers.Default) { store.notes.drop(1).debounce(400).collect { NoteWidget.updateAll(applicationContext) } }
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
                val open = notes.firstOrNull { it.id == openId && !it.deleted }
                if (open == null) ListScreen(
                    notes = notes.filter { !it.deleted }.sortedByDescending { it.updatedAt },
                    link = link, pcName = if (link == Link.NONE) null else Sync.pairing(this)?.name,
                    onOpen = { openId = it.id }, onNew = { openId = store.create().id },
                    onScan = ::startScan, onUnlink = { Sync.unpair(this) },
                ) else {
                    BackHandler { openId = null }
                    EditorScreen(
                        note = open, onBack = { openId = null }, onChange = { change -> store.edit(open.id, change) },
                        onPin = { if (!NoteWidget.requestPin(this, open.id)) toast("Ajoute le widget Post-it depuis l’écran d’accueil : appui long, puis Widgets.") },
                        onDelete = { store.remove(open.id); openId = null },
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
        intent.getStringExtra(NoteWidget.NOTE_ID)?.let { openId = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(NoteWidget.NOTE_ID, openId)
    }

    override fun onStop() {
        super.onStop()
        val app = applicationContext
        thread { NoteWidget.updateAll(app) }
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
                PickScreen(notes.filter { !it.deleted }.sortedByDescending { it.updatedAt }, onPick = { choose(it.id) }, onNew = {
                    val n = store.create()
                    choose(n.id)
                    startActivity(Intent(this, MainActivity::class.java).putExtra(NoteWidget.NOTE_ID, n.id))
                })
            }
        }
    }
}
