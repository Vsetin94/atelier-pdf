package fr.atelier.postit

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import android.graphics.Color as AColor

private val Ink = Color(0xFF22252B)
private val Soft = Color(0xFF5B6170)
private val Bg = Color(0xFFECEEF2)
private val Line = Color(0xFFD3D7DF)
private val Red = Color(0xFFB4132F)
private fun hex(s: String) = Color(AColor.parseColor(s))

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Ink, onPrimary = Color.White, background = Bg, onBackground = Ink, surface = Bg, onSurface = Ink,
        onSurfaceVariant = Soft, outline = Line, error = Red, surfaceContainerHigh = Color.White, secondaryContainer = Line,
    ),
    content = content,
)

/** Image du post-it, dessinée exactement comme le widget. */
@Composable
fun NotePicture(note: Note, modifier: Modifier = Modifier, withText: Boolean = true, zoom: Float = 1f) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val images by Sync.imagesVersion.collectAsState()
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth; val h = constraints.maxHeight
        val key = if (withText) note else note.copy(text = "")
        val image = remember(key, w, h, images) { NoteRenderer.render(context, note, w, h, density * zoom, withText).asImageBitmap() }
        Image(image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    }
}

@Composable
private fun NoteGrid(notes: List<Note>, padding: PaddingValues, onOpen: (Note) -> Unit, extra: @Composable (Note) -> Unit = {}) = LazyVerticalGrid(
    GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = padding,
    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
) {
    items(notes, key = { it.id }) { n -> Column {
        NotePicture(n, Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable { onOpen(n) }
            .semantics { contentDescription = n.text.ifBlank { "Post-it vide" } }, zoom = .85f)
        extra(n)
    } }
}

@Composable
fun ListScreen(
    notes: List<Note>, link: Link, pcName: String?, onOpen: (Note) -> Unit, onNew: () -> Unit, onScan: () -> Unit, onUnlink: () -> Unit,
    trashed: Int = 0, onTrash: () -> Unit = {}, onAddPlace: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("") }
    val cats = notes.map { it.category }.filter { it.isNotEmpty() }.distinct().sortedBy(::plain)
    val chosen = cat.takeIf { it in cats }.orEmpty()
    val shown = notes.filter { (chosen.isEmpty() || it.category == chosen) && plain(it.text + " " + it.category).contains(plain(query.trim())) }
    var dialog by remember { mutableStateOf(false) }
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onNew, containerColor = Ink, contentColor = Color.White, modifier = Modifier.semantics { contentDescription = "Nouveau post-it" }) {
                Text("+", fontSize = 28.sp)
            }
        },
    ) { inner ->
        Column(Modifier.padding(top = inner.calculateTopPadding()).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(20.dp, 18.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mes post-it", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when (link) {
                            Link.NONE -> "Pas encore relié au PC"
                            Link.SEARCHING -> "Recherche du PC…"
                            Link.OK -> "Relié à $pcName"
                            Link.UNREACHABLE -> "PC introuvable sur ce Wi-Fi"
                            Link.REFUSED -> "Liaison à refaire : scanne le QR code"
                        },
                        color = if (link == Link.REFUSED) Red else Soft, fontSize = 14.sp,
                    )
                }
                OutlinedButton({ if (link == Link.NONE) onScan() else dialog = true }) { Text(if (link == Link.NONE) "Relier au PC" else "Liaison", color = Ink) }
            }
            if (notes.isNotEmpty()) OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Rechercher…") },
                singleLine = true, shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White),
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                if (cats.isNotEmpty()) FilterChip(chosen.isEmpty(), { cat = "" }, { Text("Toutes") })
                for (c in cats) FilterChip(c == chosen, { cat = c }, { Text(c) })
                if (trashed > 0) AssistChip(onTrash, { Text("Corbeille ($trashed)") })
                AssistChip(onAddPlace, { Text("+ Place sur l’accueil") })
            }
            if (notes.isEmpty()) Box(Modifier.fillMaxSize().padding(40.dp), Alignment.Center) {
                Text("Aucun post-it pour l’instant.\nTouche + pour créer le premier.", color = Soft, textAlign = TextAlign.Center)
            } else if (shown.isEmpty()) Text("Aucun post-it ne correspond.", Modifier.fillMaxWidth().padding(40.dp), color = Soft, textAlign = TextAlign.Center)
            else NoteGrid(shown, PaddingValues(16.dp, 8.dp, 16.dp, 96.dp + inner.calculateBottomPadding()), onOpen) { n ->
                val info = listOfNotNull("🔒".takeIf { n.locked }, n.remind.takeIf { it > 0 }?.let { "⏰ " + whenText(it) }, n.category.ifEmpty { null })
                if (info.isNotEmpty()) Text(info.joinToString(" · "), Modifier.padding(top = 4.dp), color = Soft, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text("Liaison avec $pcName") },
        text = {
            Text("Les post-it se mettent à jour quand le PC est allumé, avec Post-it lancé, et que le téléphone est sur le même Wi-Fi.\n\nSi le PC reste introuvable, vérifie que Windows autorise Post-it sur le réseau.")
        },
        confirmButton = { TextButton({ dialog = false; onScan() }) { Text("Scanner à nouveau") } },
        dismissButton = { TextButton({ dialog = false; onUnlink() }) { Text("Dissocier", color = Red) } },
    )
}

@Composable
fun PickScreen(notes: List<Note>, onPick: (Note) -> Unit, onNew: () -> Unit) = Scaffold { inner ->
    Column(Modifier.padding(top = inner.calculateTopPadding()).fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(20.dp, 18.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Quel post-it afficher ?", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Button(onNew) { Text("Nouveau") }
        }
        NoteGrid(notes, PaddingValues(16.dp, 8.dp, 16.dp, 24.dp + inner.calculateBottomPadding()), onPick)
    }
}

private fun plain(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
fun whenText(ms: Long): String = java.text.SimpleDateFormat("EEE d MMM HH:mm", java.util.Locale.FRANCE).format(java.util.Date(ms))

@Composable
fun TrashScreen(notes: List<Note>, onBack: () -> Unit, onRestore: (Note) -> Unit, onPurge: (List<Note>) -> Unit) {
    var ask by remember { mutableStateOf<List<Note>?>(null) }
    Scaffold { inner ->
        Column(Modifier.padding(top = inner.calculateTopPadding()).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp, 10.dp, 16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onBack) { Text("‹ Retour", color = Ink) }
                Text("Corbeille", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (notes.isNotEmpty()) TextButton({ ask = notes }) { Text("Vider", color = Red) }
            }
            Text(if (notes.isEmpty()) "La corbeille est vide." else "Rien n’est effacé tant que tu ne vides pas la corbeille.", Modifier.padding(horizontal = 20.dp), color = Soft, fontSize = 14.sp)
            NoteGrid(notes, PaddingValues(16.dp, 12.dp, 16.dp, 24.dp + inner.calculateBottomPadding()), onRestore) { n ->
                Row {
                    TextButton({ onRestore(n) }, contentPadding = PaddingValues(6.dp)) { Text("Restaurer") }
                    TextButton({ ask = listOf(n) }, contentPadding = PaddingValues(6.dp)) { Text("Effacer", color = Red) }
                }
            }
        }
    }
    ask?.let { list ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(if (list.size == 1) "Effacer ce post-it ?" else "Effacer ces ${list.size} post-it ?") },
            text = { Text("Cette action est définitive, sur le téléphone et sur le PC.") },
            confirmButton = { TextButton({ ask = null; onPurge(list) }) { Text("Effacer", color = Red) } },
            dismissButton = { TextButton({ ask = null }) { Text("Annuler") } },
        )
    }
}

/** Ce que l'éditeur demande à l'activité. */
class EditorActions(
    val back: () -> Unit, val pin: () -> Unit, val delete: () -> Unit,
    val photo: () -> Unit, val draw: () -> Unit, val dictate: () -> Unit, val remind: () -> Unit,
    /** La note telle qu'enregistrée à l'instant : celle de l'écran peut avoir une image de retard sur la frappe. */
    val latest: () -> Note,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(note: Note, categories: List<String>, onChange: ((Note) -> Note) -> Unit, act: EditorActions) {
    val context = LocalContext.current
    val style = remember { Style.get(context) }
    var confirm by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var field by remember(note.id) { mutableStateOf(TextFieldValue(note.text, TextRange(note.text.length))) }
    // Texte changé ailleurs (PC, dictée) : on le reprend en gardant le curseur.
    val saved = act.latest().text
    if (field.text != saved) field = TextFieldValue(saved, TextRange(field.selection.end.coerceAtMost(saved.length)))
    val write = { v: TextFieldValue -> field = v; onChange { it.copy(text = v.text) } }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp, 6.dp, 16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(act.back) { Text("‹ Retour", color = Ink) }
                Spacer(Modifier.weight(1f))
                if (!note.locked) TextButton({ if (note.text.isBlank() && note.photo.isEmpty() && note.drawing.isEmpty()) act.delete() else confirm = true }) { Text("Supprimer", color = Red) }
                Button(act.pin) { Text("Épingler") }
            }
            // Le post-it reste visible pendant qu'on le règle ; il se fait petit si le clavier sert à autre chose que son texte.
            val fixed = LocalConfiguration.current.screenHeightDp >= 600
            val side = if (fixed && WindowInsets.isImeVisible && !writing) 130.dp else 250.dp
            val paper: @Composable () -> Unit = {
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    PaperEditor(note, style, field, write, Modifier.padding(vertical = 8.dp).size(side).onFocusChanged { writing = it.hasFocus })
                }
            }
            if (fixed) paper()
            val scroll = rememberScrollState()
            // Faire défiler les réglages referme le clavier : il en cachait presque tout.
            LaunchedEffect(scroll.isScrollInProgress) { if (fixed && writing && scroll.isScrollInProgress) focus.clearFocus() }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp)) {
                if (!fixed) paper()
                if (note.locked) {
                    Text("🔒 Ce post-it est verrouillé : il ne peut être ni modifié ni supprimé.", Modifier.padding(vertical = 16.dp), color = Soft)
                    Button({ onChange { it.copy(locked = false) } }, Modifier.fillMaxWidth()) { Text("Déverrouiller") }
                } else {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                        Pill("☑ Cases", Modifier.weight(1f)) {
                            val e = Cases.list(field.text, field.selection.min, field.selection.max)
                            write(TextFieldValue(e.text, TextRange(e.pos)))
                        }
                        Pill("🎤 Dicter", Modifier.weight(1f), onClick = act.dictate)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
                        listOf("Papier", "Texte", "Options").forEachIndexed { i, t -> Pill(t, Modifier.weight(1f), tab == i) { tab = i; focus.clearFocus() } } // referme le clavier
                    }
                    when (tab) { 0 -> PaperTab(note, style, onChange, act); 1 -> TextTab(note, style, onChange); else -> MoreTab(note, categories, onChange, act) }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Supprimer ce post-it ?") },
        text = { Text(if (Sync.pairing(context) != null) "Il ira dans la corbeille, ici et sur le PC." else "Il ira dans la corbeille.") },
        confirmButton = { TextButton({ confirm = false; act.delete() }) { Text("Supprimer", color = Red) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Annuler") } },
    )
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier, on: Boolean = false, deco: TextDecoration? = null, weight: FontWeight? = null, onClick: () -> Unit) = Box(
    modifier.height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Ink else Color.White).clickable(onClick = onClick).semantics { selected = on },
    Alignment.Center,
) { Text(text, fontSize = 14.sp, maxLines = 1, color = if (on) Color.White else Ink, textDecoration = deco, fontWeight = weight) }

@Composable
private fun Choices(map: Map<String, String>, current: String, onPick: (String) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    for ((k, label) in map) Pill(label, Modifier.weight(1f), k == current) { onPick(k) }
}

@Composable
private fun PaperTab(note: Note, style: Style, onChange: ((Note) -> Note) -> Unit, act: EditorActions) {
    Title("Forme")
    for (row in style.shapes.values.chunked(6)) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        for (s in row) NotePicture(
            Note.create(style, 0).copy(id = "", shape = s.id, paper = note.paper),
            Modifier.weight(1f).aspectRatio(1f).option(s.id == note.shape, s.label) { onChange { it.copy(shape = s.id) } }.padding(7.dp), withText = false,
        )
        repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
    }
    Title("Couleur du papier")
    Colors(style.papers, note.paper) { c -> onChange { it.copy(paper = c) } }
    Title("Motif")
    Choices(style.patterns, note.pattern) { k -> onChange { it.copy(pattern = k) } }
    Title("Accroche")
    Choices(style.pins, note.pin) { k -> onChange { it.copy(pin = k) } }
    Title("Opacité du papier : ${note.alpha} %")
    Slider(
        note.alpha.toFloat(), { v -> onChange { it.copy(alpha = Math.round(v / 5) * 5) } }, Modifier.semantics { contentDescription = "Opacité du papier" },
        valueRange = style.alpha.first.toFloat()..style.alpha.last.toFloat(),
    )
    Title("Image")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Pill(if (note.photo.isEmpty()) "🖼️ Photo" else "Enlever la photo", Modifier.weight(1f)) { if (note.photo.isEmpty()) act.photo() else onChange { it.copy(photo = "") } }
        Pill(if (note.drawing.isEmpty()) "✏️ Dessiner" else "✏️ Dessin", Modifier.weight(1f), onClick = act.draw)
    }
}

@Composable
private fun TextTab(note: Note, style: Style, onChange: ((Note) -> Note) -> Unit) {
    Title("Police")
    for (row in style.fonts.chunked(3)) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        for (f in row) {
            val on = f.id == note.font
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Ink else Color.White)
                    .clickable { onChange { it.copy(font = f.id) } }.semantics { selected = on }, Alignment.Center,
            ) { Text(f.label, fontFamily = family(f.id), fontSize = 16.sp, maxLines = 1, color = if (on) Color.White else Ink) }
        }
    }
    Title("Mise en forme")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Pill("Gras", Modifier.weight(1f), note.bold, weight = FontWeight.Bold) { onChange { it.copy(bold = !it.bold) } }
        Pill("Souligné", Modifier.weight(1f), note.underline, TextDecoration.Underline) { onChange { it.copy(underline = !it.underline) } }
        Pill("Barré", Modifier.weight(1f), note.strike, TextDecoration.LineThrough) { onChange { it.copy(strike = !it.strike) } }
    }
    Title("Alignement")
    Choices(style.aligns, note.align) { k -> onChange { it.copy(align = k) } }
    Title("Taille du texte : ${note.size}")
    Slider(
        note.size.toFloat(), { v -> onChange { it.copy(size = Math.round(v)) } }, Modifier.semantics { contentDescription = "Taille du texte" },
        valueRange = style.sizes.first.toFloat()..style.sizes.last.toFloat(),
    )
    Title("Couleur du texte")
    Colors(style.inks, note.ink) { c -> onChange { it.copy(ink = c) } }
}

@Composable
private fun MoreTab(note: Note, categories: List<String>, onChange: ((Note) -> Note) -> Unit, act: EditorActions) {
    Title("Rappel")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Pill(if (note.remind == 0L) "⏰ Ajouter un rappel" else "⏰ " + whenText(note.remind), Modifier.weight(1f), onClick = act.remind)
        if (note.remind != 0L) Pill("Enlever", Modifier.width(90.dp)) { onChange { it.copy(remind = 0) } }
    }
    Text("Le téléphone et le PC te préviendront. Le post-it reste affiché.", Modifier.padding(top = 6.dp), color = Soft, fontSize = 13.sp)
    Title("Catégorie")
    var name by remember(note.id) { mutableStateOf(note.category) }
    act.latest().category.let { if (Note.category(name) != it) name = it }
    OutlinedTextField(
        name, { v -> name = v.take(30).replace("\n", ""); onChange { it.copy(category = Note.category(name)) } }, Modifier.fillMaxWidth().semantics { contentDescription = "Catégorie" },
        placeholder = { Text("Maison, Travail, Courses…") }, singleLine = true, shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White, focusedContainerColor = Color.White),
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        for (c in categories) if (c != note.category) AssistChip({ onChange { it.copy(category = c) } }, { Text(c) })
    }
    Title("Protection")
    Pill("🔒 Verrouiller", Modifier.fillMaxWidth()) { onChange { it.copy(locked = true) } }
}

@Composable
private fun family(id: String): FontFamily {
    val context = LocalContext.current
    return remember(id) { FontFamily(NoteRenderer.typeface(context, id)) }
}

/** Le post-it lui-même, où l'on écrit directement et où l'on coche les cases. */
@Composable
private fun PaperEditor(note: Note, style: Style, field: TextFieldValue, write: (TextFieldValue) -> Unit, modifier: Modifier) = BoxWithConstraints(modifier) {
    val shape = style.shapes.getValue(note.shape)
    val (l, t, r, b) = shape.box
    NotePicture(note, Modifier.fillMaxSize(), withText = false)
    val ts = TextStyle(
        color = hex(note.ink), fontFamily = family(note.font), fontSize = with(LocalDensity.current) { note.size.dp.toSp() }, lineHeight = 1.25.em,
        fontWeight = if (note.bold) FontWeight.Bold else FontWeight.Normal,
        textDecoration = TextDecoration.combine(listOfNotNull(TextDecoration.Underline.takeIf { note.underline }, TextDecoration.LineThrough.takeIf { note.strike })),
        textAlign = when (NoteRenderer.align(note, shape)) { "center" -> TextAlign.Center; "right" -> TextAlign.End; else -> TextAlign.Start },
    )
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val current by rememberUpdatedState(field)
    val send by rememberUpdatedState(write)
    BasicTextField(
        field,
        { v ->
            val capped = if (v.text.length > Note.MAX_TEXT) v.copy(text = v.text.take(Note.MAX_TEXT)) else v
            val p = field.selection.start
            val entered = field.selection.collapsed && capped.text.length == field.text.length + 1 && capped.text.getOrNull(p) == '\n' && capped.text.removeRange(p, p + 1) == field.text
            val next = if (entered) Cases.enter(field.text, p) else null
            write(next?.let { TextFieldValue(it.text, TextRange(it.pos)) } ?: capped)
        },
        Modifier.offset(maxWidth * l / 100, maxHeight * t / 100).size(maxWidth * (r - l) / 100, maxHeight * (b - t) / 100)
            .semantics { contentDescription = "Texte du post-it" }
            .pointerInput(note.locked) {
                if (note.locked) return@pointerInput
                // Un appui sur une case la coche, sans ouvrir le clavier.
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    val text = current.text
                    val at = layout?.takeIf { it.layoutInput.text.text == text }?.let { box(it, text, down.position) } ?: return@awaitEachGesture
                    down.consume()
                    val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                    up.consume()
                    Cases.tick(text, at)?.let { send(TextFieldValue(it.text, current.selection)) }
                }
            },
        readOnly = note.locked, textStyle = ts, cursorBrush = SolidColor(hex(note.ink)), onTextLayout = { layout = it },
        decorationBox = { inner ->
            if (field.text.isEmpty()) Text("Écris ici…", Modifier.fillMaxWidth(), style = ts.copy(color = ts.color.copy(alpha = .5f)))
            inner()
        },
    )
}

/** Position de la case touchée, ou null. */
private fun box(layout: TextLayoutResult, text: String, p: Offset): Int? {
    var i = 0
    while (i < text.length) {
        if (text.startsWith("☐ ", i) || text.startsWith("☑ ", i)) {
            val r = layout.getBoundingBox(i)
            if (p.y in r.top..r.bottom && p.x in r.left - 24..r.right + 16) return i
        }
        i = text.indexOf('\n', i).let { if (it < 0) text.length else it + 1 }
    }
    return null
}

@Composable
private fun Title(text: String) = Text(text, Modifier.padding(top = 18.dp, bottom = 8.dp), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)

private fun Modifier.option(on: Boolean, label: String, onClick: () -> Unit) = this
    .clip(RoundedCornerShape(10.dp)).background(Color.White)
    .border(if (on) 2.5.dp else 1.dp, if (on) Ink else Line, RoundedCornerShape(10.dp))
    .clickable(onClick = onClick).semantics { contentDescription = label; selected = on }

@Composable
private fun Colors(list: List<String>, current: String, onPick: (String) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val rainbow = Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        Dot(rainbow, current !in list, "Autre couleur") { custom = true }
        for (c in list) Dot(SolidColor(hex(c)), c == current, c) { onPick(c) }
    }
    if (custom) ColorDialog(current, onDismiss = { custom = false }) { custom = false; onPick(it) }
}

@Composable
private fun Dot(fill: Brush, on: Boolean, label: String, onClick: () -> Unit) = Box(
    Modifier.size(42.dp).border(if (on) 2.5.dp else 0.dp, if (on) Ink else Color.Transparent, CircleShape).padding(5.dp)
        .clip(CircleShape).background(fill).border(1.dp, Color(0x40000000), CircleShape)
        .clickable(onClick = onClick).semantics { contentDescription = label; selected = on },
)

@Composable
private fun ColorDialog(start: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val hsv = remember { FloatArray(3).also { AColor.colorToHSV(AColor.parseColor(start), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    val color = "#%06X".format(AColor.HSVToColor(floatArrayOf(h, s, v)) and 0xFFFFFF)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Autre couleur") },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(hex(color)).border(1.dp, Line, RoundedCornerShape(12.dp)))
                Title("Teinte"); Slider(h, { h = it }, valueRange = 0f..360f)
                Title("Intensité"); Slider(s, { s = it })
                Title("Luminosité"); Slider(v, { v = it })
            }
        },
        confirmButton = { TextButton({ onPick(color) }) { Text("Choisir") } },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}
