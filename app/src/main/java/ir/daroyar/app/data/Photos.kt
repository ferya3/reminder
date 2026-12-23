package ir.daroyar.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.UUID

/** Medicine photos, copied into the app's private storage. */
class Photos(private val context: Context) {
    val dir = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String) = File(dir, name)

    /** Copies, downsizes and rotates the picture; returns its file name, or null if it is not a readable image. */
    fun import(uri: Uri): String? = runCatching {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= MAX) sample *= 2
        val raw = cr.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val degrees = cr.openInputStream(uri)!!.use { ExifInterface(it).rotationDegrees }
        val scale = minOf(1f, MAX.toFloat() / maxOf(raw.width, raw.height))
        val matrix = Matrix().apply { postScale(scale, scale); postRotate(degrees.toFloat()) }
        val bitmap = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        val name = "${UUID.randomUUID()}.jpg"
        file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        name
    }.getOrNull()

    fun thumbnail(name: String?): Bitmap? = name?.let {
        BitmapFactory.decodeFile(file(it).path, BitmapFactory.Options().apply { inSampleSize = 4 })
    }

    /** Removes photos nothing refers to. Fresh ones are kept: they may belong to a form still being filled in. */
    fun cleanUp(used: Set<String>) {
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        dir.listFiles()?.filter { it.name !in used && it.lastModified() < dayAgo }?.forEach { it.delete() }
    }

    private companion object { const val MAX = 1280 }
}
