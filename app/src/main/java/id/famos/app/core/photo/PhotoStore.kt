package id.famos.app.core.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Copies proof photos into app storage. Paths returned are relative to filesDir ("photos/x.jpg"). */
class PhotoStore(private val context: Context) {
    val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(path: String): File = File(context.filesDir, path)

    fun delete(path: String) {
        file(path).delete()
    }

    fun newCaptureFile(): File = File(context.cacheDir, "capture").apply { mkdirs() }.let { File(it, "${UUID.randomUUID()}.jpg") }

    suspend fun import(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "import-${UUID.randomUUID()}")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext Result.failure(PhotoException("Foto tidak bisa dibaca"))
            var total = 0L
            input.use { src ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = src.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return@withContext Result.failure(PhotoException("Foto maksimal 5 MB"))
                        out.write(buffer, 0, n)
                    }
                }
            }
            val name = "${UUID.randomUUID()}.jpg"
            val target = File(dir, name)
            if (!compress(tmp, target)) tmp.copyTo(target, overwrite = true)
            Result.success("$DIR/$name")
        } catch (e: Exception) {
            Result.failure(PhotoException("Foto gagal disimpan"))
        } finally {
            tmp.delete()
        }
    }

    /** Downscales to at most [MAX_EDGE] px and re-encodes as JPEG. Returns false if the file is not a decodable image. */
    private fun compress(source: File, target: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE) sample *= 2
        val bitmap = BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        bitmap.recycle()
        return true
    }

    companion object {
        const val MAX_BYTES = 5L * 1024 * 1024
        private const val MAX_EDGE = 1600
        private const val DIR = "photos"
    }
}

class PhotoException(message: String) : Exception(message)
