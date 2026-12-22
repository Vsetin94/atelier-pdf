package fr.atelier.postit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException

object Photos {
    private const val SIDE = 1000

    /** Réduit la photo, la remet à l'endroit et retire ses données cachées (lieu, appareil). */
    fun import(context: Context, uri: Uri): String? = try {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            val k = minOf(1f, SIDE.toFloat() / maxOf(info.size.width, info.size.height))
            d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        save(context, bmp, Bitmap.CompressFormat.JPEG)
    } catch (_: IOException) { null } catch (_: SecurityException) { null }

    fun save(context: Context, bmp: Bitmap, format: Bitmap.CompressFormat): String? =
        ImageStore.get(context).put(ByteArrayOutputStream().also { bmp.compress(format, 82, it) }.toByteArray())
}
