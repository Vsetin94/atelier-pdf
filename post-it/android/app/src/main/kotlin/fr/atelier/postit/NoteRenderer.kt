package fr.atelier.postit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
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
            alpha = note.alpha * 255 / 100
            setShadowLayer(2.5f * scale, 0f, 1.2f * scale, 0x55000000)
        }
        val sx = width / 100f
        val sy = height / 100f
        val outline = path(shape.path, sx, sy)
        canvas.drawPath(outline, paint)
        drawPattern(canvas, note, outline, width, height, scale)
        val fade = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        image(context, note.photo, maxOf(width, height))?.let { photo -> // remplit la forme sans déformer
            val k = maxOf(width.toFloat() / photo.width, height.toFloat() / photo.height)
            fade.alpha = note.alpha * 255 / 100
            fade.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate((width - photo.width * k) / 2, (height - photo.height * k) / 2) })
            }
            canvas.drawPath(outline, fade)
        }
        shape.fold?.let { canvas.drawPath(path(it, sx, sy), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x29000000 }) }
        image(context, note.drawing, maxOf(width, height))?.let {
            canvas.drawBitmap(it, null, Rect(0, 0, width, height), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        drawPin(canvas, note.pin, width / 2f, shape.top * sy, minOf(width, height) / 100f, scale)
        if (withText && note.text.isNotBlank()) drawText(context, canvas, note, shape, width, height, scale)
        return bmp
    }

    private fun drawPattern(canvas: Canvas, note: Note, outline: Path, width: Int, height: Int, scale: Float) {
        if (note.pattern == "none") return
        val w = width.toFloat()
        val h = height.toFloat()
        if (note.pattern == "gradient") {
            canvas.drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0x8CFFFFFF.toInt(), 0x2E000000), null, Shader.TileMode.CLAMP)
                alpha = note.alpha * 255 / 100
            })
            return
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(note.ink); alpha = 56 * note.alpha / 100; strokeWidth = scale }
        canvas.save()
        canvas.clipPath(outline)
        for (v in 9 until 100 step 9) {
            canvas.drawLine(0f, v * h / 100, w, v * h / 100, line)
            if (note.pattern == "grid") canvas.drawLine(v * w / 100, 0f, v * w / 100, h, line)
        }
        canvas.restore()
    }

    private fun drawPin(canvas: Canvas, pin: String, x: Float, top: Float, u: Float, scale: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (pin == "pin") {
            p.color = 0x40000000; canvas.drawCircle(x + u, top + 6 * u, 4.5f * u, p)
            p.color = 0xFFD7263D.toInt(); canvas.drawCircle(x, top + 4.5f * u, 4.5f * u, p)
            p.color = 0xBFFFFFFF.toInt(); canvas.drawCircle(x - 1.4f * u, top + 3.1f * u, 1.4f * u, p)
        } else if (pin == "tape") {
            val tape = Path().apply {
                moveTo(x - 17 * u, top - u); lineTo(x + 16 * u, top - 2.5f * u); lineTo(x + 17 * u, top + 6 * u); lineTo(x - 16 * u, top + 7.5f * u); close()
            }
            p.color = 0xD1EBE1BE.toInt(); canvas.drawPath(tape, p)
            p.color = 0x24000000; p.style = Paint.Style.STROKE; p.strokeWidth = scale; canvas.drawPath(tape, p)
        }
    }

    private val images = LruCache<String, Bitmap>(12)

    /** Image réduite à la taille utile, ou null si elle n'est pas encore arrivée du PC. */
    private fun image(context: Context, hash: String, size: Int): Bitmap? {
        if (hash.isEmpty()) return null
        val sample = if (size <= 250) 4 else if (size <= 500) 2 else 1
        images.get("$hash/$sample")?.let { return it }
        val file = ImageStore.get(context).file(hash) ?: return null
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.also { images.put("$hash/$sample", it) }
    }

    /** Alignement choisi, ou celui de la forme. */
    fun align(note: Note, shape: Shape) = if (note.align != "auto") note.align else if (shape.centered) "center" else "left"

    private fun drawText(context: Context, canvas: Canvas, note: Note, shape: Shape, width: Int, height: Int, scale: Float) {
        val (l, t, r, b) = shape.box
        val w = ((r - l) / 100 * width).toInt().coerceAtLeast(1)
        val h = (b - t) / 100 * height
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(note.ink)
            typeface = typeface(context, note.font)
            isFakeBoldText = note.bold
            isUnderlineText = note.underline
            isStrikeThruText = note.strike
        }
        fun layout(maxLines: Int = Int.MAX_VALUE) = StaticLayout.Builder.obtain(note.text, 0, note.text.length, paint, w)
            .setAlignment(when (align(note, shape)) { "center" -> Layout.Alignment.ALIGN_CENTER; "right" -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL })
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
