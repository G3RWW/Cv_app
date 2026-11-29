package lt.vilniustech.gsk.mkdf_23_3.photostudio.io

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lt.vilniustech.gsk.mkdf_23_3.photostudio.R
import java.io.File

/** FileProvider of its own, so it never clashes with a FileProvider the host app declares. */
class StudioFileProvider : FileProvider()

/** Longest side of the photo the editor works with: sharp enough to print, light enough to edit smoothly. */
const val MAX_PHOTO_SIDE = 2048

fun Bitmap.scaledToMax(maxSide: Int = MAX_PHOTO_SIDE): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return this
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true)
}

/** Saves [bitmap] as a JPEG in Pictures/[album] and returns its gallery URI. */
suspend fun saveToGallery(context: Context, bitmap: Bitmap, album: String): Uri = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val name = "${album}_${System.currentTimeMillis()}.jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$album")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), album).apply { mkdirs() }
            @Suppress("DEPRECATION")
            put(MediaStore.Images.Media.DATA, File(dir, name).absolutePath)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("MediaStore refused the new image")
    resolver.openOutputStream(uri).use { out ->
        checkNotNull(out) { "Cannot open $uri" }
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    }
    uri
}

/** Loads a gallery photo for editing, scaled down to [MAX_PHOTO_SIDE]. */
suspend fun loadPhoto(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_PHOTO_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }?.scaledToMax()
    }.getOrNull()
}

/** Deletes a photo this app saved; returns false if it was already gone or is not ours. */
suspend fun deleteFromGallery(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
}

/**
 * Opens an email app with [bitmap] attached. The photo goes through a cache file shared via
 * [StudioFileProvider]; the mailto: selector keeps the choice to email apps only.
 */
suspend fun sendByEmail(context: Context, bitmap: Bitmap, subject: String, body: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "studio_share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        File(dir, "photo_${System.currentTimeMillis()}.jpg").also { f ->
            f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.studio.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val emailOnly = Intent(send).apply { selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) }
    try {
        context.startActivity(emailOnly)
    } catch (e: ActivityNotFoundException) {
        // Some email apps do not answer the selector; fall back to the normal share sheet.
        try {
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.studio_error_no_email_app, Toast.LENGTH_LONG).show()
        }
    }
}
