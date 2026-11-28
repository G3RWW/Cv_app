package lt.vilniustech.gsk.mkdf_23_3.dovydas.ui.booth

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lt.vilniustech.gsk.mkdf_23_3.dovydas.R
import lt.vilniustech.gsk.mkdf_23_3.dovydas.data.ProfileRepository
import java.io.File

enum class Stage { CAMERA, REVIEW, EDIT }

/**
 * Photo booth flow: camera → review (retake or use) → editor. The photo and the edit history
 * live here so they survive screen rotation.
 */
class PhotoBoothViewModel(private val app: Context, private val profile: ProfileRepository) : ViewModel() {
    val renderer = PhotoRenderer(app.resources)

    var stage by mutableStateOf(Stage.CAMERA)
        private set
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    /** [photo] with the current filter; null while the filter is being computed. */
    var filtered by mutableStateOf<Bitmap?>(null)
        private set
    var edit by mutableStateOf(Edit())
        private set

    private val past = mutableStateListOf<Edit>()
    private val future = mutableStateListOf<Edit>()
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    private var filterJob: Job? = null

    fun onCaptured(bitmap: Bitmap) {
        photo = bitmap
        stage = Stage.REVIEW
    }

    fun retake() {
        photo = null
        filtered = null
        stage = Stage.CAMERA
    }

    fun confirm() {
        past.clear()
        future.clear()
        show(Edit())
        stage = Stage.EDIT
    }

    /** A new undo step. */
    fun commit(next: Edit) {
        past.add(edit)
        future.clear()
        show(next)
    }

    /** Live update inside the current step (finger still moving), so a drag is one undo step. */
    fun replace(next: Edit) = show(next)

    fun undo() {
        val previous = past.removeLastOrNull() ?: return
        future.add(edit)
        show(previous)
    }

    fun redo() {
        val next = future.removeLastOrNull() ?: return
        past.add(edit)
        show(next)
    }

    private fun show(next: Edit) {
        val filterChanged = next.filter != edit.filter || filtered == null
        edit = next
        if (!filterChanged) return
        val source = photo ?: return
        filterJob?.cancel()
        filtered = null
        filterJob = viewModelScope.launch {
            filtered = withContext(Dispatchers.Default) { next.filter.applyTo(source) }
        }
    }

    /** Saves the edited photo to the gallery (Pictures/CvCard). Returns where, or null on failure. */
    fun save(onDone: (String?) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching { saveToGallery(render(signature = false)) }.getOrNull()
        }
        onDone(result)
    }

    /** Stamps name, surname and group on the photo and opens an email app with it attached. */
    fun email(onIntent: (Intent) -> Unit) = viewModelScope.launch {
        val uri = withContext(Dispatchers.IO) {
            val file = File(File(app.filesDir, "booth").apply { mkdirs() }, "photo_booth.jpg")
            file.outputStream().use { render(signature = true).compress(Bitmap.CompressFormat.JPEG, 92, it) }
            FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, app.getString(R.string.booth_email_subject))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) // only email apps
        }
        onIntent(intent)
    }

    /** Uses the edited photo as the business card's profile photo. */
    fun setAsProfilePhoto(onDone: () -> Unit) = viewModelScope.launch {
        val file = profile.newPhotoFile()
        withContext(Dispatchers.IO) {
            file.outputStream().use { render(signature = false).compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }
        profile.setPhoto(file)
        onDone()
    }

    /** Full-resolution result: filter, then every layer, then optionally the signature band. */
    private fun render(signature: Boolean): Bitmap {
        val source = checkNotNull(photo)
        val current = edit
        val out = current.filter.applyTo(source).copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        renderer.draw(canvas, out.width, current.layers)
        if (signature) renderer.drawSignature(canvas, out.width, out.height, app.getString(R.string.booth_signature))
        return out
    }

    private fun saveToGallery(bitmap: Bitmap): String {
        val name = "photo_booth_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Before Android 10 the shared gallery needs a storage permission; the app's own
            // Pictures folder does not.
            val file = File(app.getExternalFilesDir(Environment.DIRECTORY_PICTURES), name)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            return file.path
        }
        val resolver = app.contentResolver
        val folder = "${Environment.DIRECTORY_PICTURES}/CvCard"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, folder)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // no half-written file left in the gallery
            throw e
        }
        return "$folder/$name"
    }
}
