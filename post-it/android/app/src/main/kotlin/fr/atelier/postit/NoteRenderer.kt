package fr.atelier.postit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import java.util.concurrent.ConcurrentHashMap

/** Dessine un post-it. Sert au widget, à la liste et à l'éditeur. */
object NoteRenderer {
    private const val MIN_TEXT_DP = 9
    private val faces = ConcurrentHashMap<String, Typeface>()

    fun typeface(context: Context, fontId: String): Typeface = faces.getOrPut(fontId) {
        val file = Style.get(context).fonts.first { it.id == fontId }.file
        Typeface.createFromAsset(context.assets, "polices/$file")
    }

    /** [scale] : pixels par dp. */
    fun render(context: Context, note: Note, width: Int, height: Int, scale: Float, withText: Boolean = true): Bitmap {
        val shape = Style.get(context).shapes.getValue(note.shape)
        val bmp = createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(note.paper)
            setShadowLayer(2.5f * scale, 0f, 1.2f * scale, 0x55000000)
        }
        canvas.drawPath(path(shape.path, width / 100f, height / 100f), paint)
        shape.fold?.let {
            canvas.drawPath(path(it, width / 100f, height / 100f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x29000000 })
        }
        if (withText && note.text.isNotBlank()) drawText(context, canvas, note, shape, width, height, scale)
        return bmp
    }

    private fun drawText(context: Context, canvas: Canvas, note: Note, shape: Shape, width: Int, height: Int, scale: Float) {
        val (l, t, r, b) = shape.box
        val w = ((r - l) / 100 * width).toInt().coerceAtLeast(1)
        val h = (b - t) / 100 * height
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(note.ink)
            typeface = typeface(context, note.font)
        }
        fun layout(maxLines: Int = Int.MAX_VALUE) = StaticLayout.Builder.obtain(note.text, 0, note.text.length, paint, w)
            .setAlignment(if (shape.centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()

        // La taille choisie est un maximum : on réduit pour que tout tienne, sans couper les mots.
        var size = note.size
        val longest = note.text.split(Regex("\\s+")).filter { it.length <= 24 }
        while (true) {
            paint.textSize = size * scale
            if (size <= MIN_TEXT_DP || (layout().height <= h && longest.all { paint.measureText(it) <= w })) break
            size--
        }
        var text = layout()
        if (text.height > h) text = layout((0 until text.lineCount).count { text.getLineBottom(it) <= h }.coerceAtLeast(1))
        canvas.save()
        canvas.translate(l / 100 * width, t / 100 * height)
        text.draw(canvas)
        canvas.restore()
    }

    /** Tracés de style.json : commandes M, L, C et Z absolues seulement. */
    internal fun path(d: String, sx: Float, sy: Float) = Path().apply {
        for (m in Regex("([MLCZ])([^MLCZ]*)").findAll(d)) {
            val n = m.groupValues[2].trim().split(Regex("[ ,]+")).filter { it.isNotEmpty() }.map { it.toFloat() }
            when (m.groupValues[1]) {
                "M" -> moveTo(n[0] * sx, n[1] * sy)
                "L" -> lineTo(n[0] * sx, n[1] * sy)
                "C" -> cubicTo(n[0] * sx, n[1] * sy, n[2] * sx, n[3] * sy, n[4] * sx, n[5] * sy)
                "Z" -> close()
            }
        }
    }
}
