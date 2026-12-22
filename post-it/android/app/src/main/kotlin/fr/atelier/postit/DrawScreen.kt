package fr.atelier.postit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext

private const val SIDE = 800

/** Dessin au doigt ou au stylet, par-dessus le post-it. Rend null si tout a été effacé. */
@Composable
fun DrawScreen(note: Note, start: Bitmap?, onSave: (Bitmap?) -> Unit, onCancel: () -> Unit) {
    val inks = Style.get(LocalContext.current).inks
    val sheet = remember {
        Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888).also { b ->
            start?.let { Canvas(b).drawBitmap(it, null, android.graphics.Rect(0, 0, SIDE, SIDE), Paint(Paint.FILTER_BITMAP_FLAG)) }
        }
    }
    val undo = remember { ArrayDeque<Bitmap>() }
    var version by remember { mutableIntStateOf(0) }
    var ink by remember { mutableStateOf<String?>(if (note.ink in inks) note.ink else inks.first()) } // null = gomme
    var width by remember { mutableFloatStateOf(10f) }
    fun keep() { undo.addLast(sheet.copy(Bitmap.Config.ARGB_8888, false)); if (undo.size > 10) undo.removeFirst() }
    fun line(a: Offset, b: Offset, size: IntSize) {
        val k = SIDE.toFloat() / size.width
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = if (ink == null) width * 2.5f else width
            strokeCap = Paint.Cap.ROUND
            ink?.let { color = android.graphics.Color.parseColor(it) } ?: run { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        }
        Canvas(sheet).drawLine(a.x * k, a.y * k, b.x * k + .01f, b.y * k, p)
        version++
    }
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { inner ->
        Column(Modifier.padding(inner).padding(horizontal = 16.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onCancel) { Text("Annuler") }
                Spacer(Modifier.weight(1f))
                Button({
                    val px = IntArray(SIDE * SIDE).also { sheet.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
                    onSave(if (px.all { it ushr 24 == 0 }) null else sheet)
                }) { Text("Enregistrer") }
            }
            Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(1f)) {
                NotePicture(note.copy(drawing = ""), Modifier.fillMaxSize(), withText = false)
                Box(Modifier.fillMaxSize().semantics { contentDescription = "Zone de dessin" }
                    .drawBehind {
                        if (version >= 0) drawImage(sheet.asImageBitmap(), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            keep()
                            var last = down.position
                            line(last, last, size)
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                for (h in c.historical) { line(last, h.position, size); last = h.position }
                                line(last, c.position, size); last = c.position
                                c.consume()
                            }
                        }
                    })
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
                for (c in inks) Box(
                    Modifier.size(30.dp).border(if (c == ink) 2.5.dp else 0.dp, if (c == ink) Color(0xFF22252B) else Color.Transparent, CircleShape).padding(4.dp)
                        .clip(CircleShape).background(Color(android.graphics.Color.parseColor(c))).border(1.dp, Color(0x40000000), CircleShape)
                        .clickable { ink = c }.semantics { contentDescription = "Trait $c"; selected = c == ink },
                )
            }
            Slider(width, { width = it }, Modifier.semantics { contentDescription = "Épaisseur du trait" }, valueRange = 3f..50f)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                FilterChip(ink == null, { ink = if (ink == null) inks.first() else null }, { Text("Gomme") })
                TextButton({ undo.removeLastOrNull()?.let { sheet.eraseColor(0); Canvas(sheet).drawBitmap(it, 0f, 0f, null); version++ } }) { Text("Annuler le trait") }
                TextButton({ keep(); sheet.eraseColor(0); version++ }) { Text("Tout effacer") }
            }
        }
    }
}
