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
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth; val h = constraints.maxHeight
        val key = if (withText) note else note.copy(text = "")
        val image = remember(key, w, h) { NoteRenderer.render(context, note, w, h, density * zoom, withText).asImageBitmap() }
        Image(image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    }
}

@Composable
private fun NoteGrid(notes: List<Note>, padding: PaddingValues, onOpen: (Note) -> Unit) = LazyVerticalGrid(
    GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = padding,
    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
) {
    items(notes, key = { it.id }) { n ->
        NotePicture(n, Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable { onOpen(n) }
            .semantics { contentDescription = n.text.ifBlank { "Post-it vide" } }, zoom = .85f)
    }
}

@Composable
fun ListScreen(
    notes: List<Note>, link: Link, pcName: String?, onOpen: (Note) -> Unit, onNew: () -> Unit, onScan: () -> Unit, onUnlink: () -> Unit,
) {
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
            if (notes.isEmpty()) Box(Modifier.fillMaxSize().padding(40.dp), Alignment.Center) {
                Text("Aucun post-it pour l’instant.\nTouche + pour créer le premier.", color = Soft, textAlign = TextAlign.Center)
            } else NoteGrid(notes, PaddingValues(16.dp, 8.dp, 16.dp, 96.dp + inner.calculateBottomPadding()), onOpen)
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

@Composable
fun EditorScreen(note: Note, onBack: () -> Unit, onChange: ((Note) -> Note) -> Unit, onPin: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val style = remember { Style.get(context) }
    var confirm by remember { mutableStateOf(false) }
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp, 6.dp, 16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onBack) { Text("‹ Retour", color = Ink) }
                Spacer(Modifier.weight(1f))
                TextButton({ if (note.text.isBlank()) onDelete() else confirm = true }) { Text("Supprimer", color = Red) }
                Button(onPin) { Text("Épingler") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                PaperEditor(note, style, onChange, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp).size(250.dp))

                Title("Forme")
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    for (s in style.shapes.values) NotePicture(
                        note.copy(shape = s.id), Modifier.weight(1f).aspectRatio(1f).option(s.id == note.shape, s.label) { onChange { it.copy(shape = s.id) } }.padding(7.dp), withText = false,
                    )
                }
                Title("Couleur du papier")
                Colors(style.papers, note.paper) { c -> onChange { it.copy(paper = c) } }
                Title("Police")
                for (pair in style.fonts.chunked(3)) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                    for (f in pair) {
                        val on = f.id == note.font
                        Box(
                            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Ink else Color.White)
                                .clickable { onChange { it.copy(font = f.id) } }.semantics { selected = on }, Alignment.Center,
                        ) { Text(f.label, fontFamily = family(f.id), fontSize = 16.sp, maxLines = 1, color = if (on) Color.White else Ink) }
                    }
                }
                Title("Taille du texte : ${note.size}")
                Slider(
                    note.size.toFloat(), { v -> onChange { it.copy(size = Math.round(v)) } },
                    Modifier.semantics { contentDescription = "Taille du texte" },
                    valueRange = style.sizes.first.toFloat()..style.sizes.last.toFloat(),
                )
                Title("Couleur du texte")
                Colors(style.inks, note.ink) { c -> onChange { it.copy(ink = c) } }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Supprimer ce post-it ?") },
        text = { Text(if (Sync.pairing(context) != null) "Il disparaîtra aussi du PC." else "Cette action est définitive.") },
        confirmButton = { TextButton({ confirm = false; onDelete() }) { Text("Supprimer", color = Red) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Annuler") } },
    )
}

@Composable
private fun family(id: String): FontFamily {
    val context = LocalContext.current
    return remember(id) { FontFamily(NoteRenderer.typeface(context, id)) }
}

/** Le post-it lui-même, où l'on écrit directement. */
@Composable
private fun PaperEditor(note: Note, style: Style, onChange: ((Note) -> Note) -> Unit, modifier: Modifier) = BoxWithConstraints(modifier) {
    val shape = style.shapes.getValue(note.shape)
    val (l, t, r, b) = shape.box
    var field by remember(note.id) { mutableStateOf(TextFieldValue(note.text, TextRange(note.text.length))) }
    // Texte changé ailleurs (PC) : on le reprend en gardant le curseur.
    if (field.text != note.text) field = TextFieldValue(note.text, TextRange(field.selection.end.coerceAtMost(note.text.length)))
    NotePicture(note, Modifier.fillMaxSize(), withText = false)
    val textSize = with(LocalDensity.current) { note.size.dp.toSp() }
    val ts = TextStyle(
        color = hex(note.ink), fontFamily = family(note.font), fontSize = textSize, lineHeight = 1.25.em,
        textAlign = if (shape.centered) TextAlign.Center else TextAlign.Start,
    )
    BasicTextField(
        field,
        { v ->
            val capped = if (v.text.length > Note.MAX_TEXT) v.copy(text = v.text.take(Note.MAX_TEXT)) else v
            field = capped
            onChange { it.copy(text = capped.text) }
        },
        Modifier.offset(maxWidth * l / 100, maxHeight * t / 100).size(maxWidth * (r - l) / 100, maxHeight * (b - t) / 100)
            .semantics { contentDescription = "Texte du post-it" },
        textStyle = ts, cursorBrush = SolidColor(hex(note.ink)),
        decorationBox = { inner ->
            if (field.text.isEmpty()) Text("Écris ici…", Modifier.fillMaxWidth(), style = ts.copy(color = ts.color.copy(alpha = .5f)))
            inner()
        },
    )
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
