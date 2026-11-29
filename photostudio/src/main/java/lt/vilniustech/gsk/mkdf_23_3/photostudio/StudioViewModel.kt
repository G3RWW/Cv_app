package lt.vilniustech.gsk.mkdf_23_3.photostudio

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.EditHistory
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.EditorDoc
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.FrameStyle
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.Layer
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.PhotoFilter
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.Sticker
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.StickerImages
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.applyFilter
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.renderDocument
import lt.vilniustech.gsk.mkdf_23_3.photostudio.face.FoxFace
import lt.vilniustech.gsk.mkdf_23_3.photostudio.history.PhotoCategory
import lt.vilniustech.gsk.mkdf_23_3.photostudio.history.PhotoHistoryDatabase
import lt.vilniustech.gsk.mkdf_23_3.photostudio.history.SavedPhoto
import lt.vilniustech.gsk.mkdf_23_3.photostudio.io.deleteFromGallery
import lt.vilniustech.gsk.mkdf_23_3.photostudio.io.loadPhoto
import lt.vilniustech.gsk.mkdf_23_3.photostudio.io.saveToGallery
import lt.vilniustech.gsk.mkdf_23_3.photostudio.io.sendByEmail

enum class Tool { SELECT, DRAW }

/** State of one studio session: the captured photo, the edit history and the saved-photo list. */
class StudioViewModel(application: Application) : AndroidViewModel(application) {
    val stickers = StickerImages(application.resources)
    private val photos = PhotoHistoryDatabase.get(application).photos()

    /** Photo just taken, waiting for "use" or "retake". */
    var captured by mutableStateOf<Bitmap?>(null)
        private set
    private var capturedWithFrontCamera = true

    /** Photo being edited (without filter or layers) and its on-screen version with the filter applied. */
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    var filteredPhoto by mutableStateOf<ImageBitmap?>(null)
        private set
    private var filteredFor: Pair<Bitmap, PhotoFilter>? = null
    private var filterJob: Job? = null
    private var category = PhotoCategory.SELFIE

    private var history = EditHistory()
    var doc by mutableStateOf(EditorDoc())
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    var tool by mutableStateOf(Tool.SELECT)
    var selectedId by mutableStateOf<Long?>(null)
    var color by mutableStateOf(Color(0xFFFF8A3D))
        private set
    /** Brush and frame line width, as a fraction of the photo width. */
    var lineWidth by mutableFloatStateOf(0.015f)
    var busy by mutableStateOf(false)
        private set

    private val messageChannel = Channel<Int>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    val savedPhotos: StateFlow<List<SavedPhoto>> =
        photos.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var lastId = 0L
    fun nextId() = ++lastId

    // --- Camera ---------------------------------------------------------------------------

    fun onCaptured(bitmap: Bitmap, frontCamera: Boolean) {
        captured = bitmap
        capturedWithFrontCamera = frontCamera
    }

    fun retake() {
        captured = null
    }

    fun useCaptured() {
        val bitmap = captured ?: return
        captured = null
        // Back camera pointed at a mirror is the usual way to get a mirror photo.
        startEditing(bitmap, if (capturedWithFrontCamera) PhotoCategory.SELFIE else PhotoCategory.MIRROR)
    }

    private fun startEditing(bitmap: Bitmap, photoCategory: PhotoCategory) {
        photo = bitmap
        category = photoCategory
        history = EditHistory()
        selectedId = null
        tool = Tool.SELECT
        sync()
    }

    // --- Edit history ---------------------------------------------------------------------

    fun commit(newDoc: EditorDoc) { history.commit(newDoc); sync() }
    fun preview(newDoc: EditorDoc) { history.preview(newDoc); sync() }
    fun endGesture() { history.endGesture(); sync() }
    fun undo() { history.undo(); sync() }
    fun redo() { history.redo(); sync() }

    private fun sync() {
        doc = history.current
        canUndo = history.canUndo
        canRedo = history.canRedo
        if (doc.layer(selectedId) == null) selectedId = null
        refreshFilter()
    }

    private fun refreshFilter() {
        val source = photo ?: return
        val wanted = source to doc.filter
        if (filteredFor == wanted) return
        filteredFor = wanted
        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { applyFilter(source, wanted.second) }
            filteredPhoto = result.asImageBitmap()
        }
    }

    // --- Editing tools --------------------------------------------------------------------

    fun addSticker(sticker: Sticker) = addAndSelect(Layer.Image(nextId(), sticker, Offset(0.5f, 0.4f), size = 0.45f))

    fun addText(text: String) = addAndSelect(Layer.Text(nextId(), text.trim(), Offset(0.5f, 0.82f), size = 0.08f, color = color))

    fun addFrame(style: FrameStyle) =
        addAndSelect(Layer.Frame(nextId(), style, Offset(0.5f, 0.5f), size = 0.9f, color = color, width = lineWidth.coerceAtLeast(0.012f)))

    private fun addAndSelect(layer: Layer) {
        commit(doc.add(layer))
        selectedId = layer.id
        tool = Tool.SELECT
    }

    fun setFilter(filter: PhotoFilter) = commit(doc.copy(filter = filter))

    /** Picks the colour for new strokes, text and frames, and recolours the selected layer. */
    fun pickColor(newColor: Color) {
        color = newColor
        val recoloured = when (val layer = doc.layer(selectedId)) {
            is Layer.Text -> layer.copy(color = newColor)
            is Layer.Frame -> layer.copy(color = newColor)
            is Layer.Stroke -> layer.copy(color = newColor)
            else -> null
        }
        recoloured?.let { commit(doc.replace(it)) }
    }

    /** Line width for new strokes; also thickens the selected stroke or frame. Call [endGesture] when the slider stops. */
    fun changeLineWidth(width: Float) {
        lineWidth = width
        when (val layer = doc.layer(selectedId)) {
            is Layer.Stroke -> preview(doc.replace(layer.copy(width = width)))
            is Layer.Frame -> preview(doc.replace(layer.copy(width = width)))
            else -> Unit
        }
    }

    /** Size of the selected sticker, text or frame (slider). Call [endGesture] when the slider stops. */
    fun resizeSelected(size: Float) {
        val resized = when (val layer = doc.layer(selectedId)) {
            is Layer.Image -> layer.copy(size = size)
            is Layer.Text -> layer.copy(size = size)
            is Layer.Frame -> layer.copy(size = size)
            else -> null
        }
        resized?.let { preview(doc.replace(it)) }
    }

    fun deleteSelected() {
        val id = selectedId ?: return
        commit(doc.remove(id))
        selectedId = null
    }

    /** ML Kit "fox mode": fox ears and nose on every detected face. */
    fun foxify() = runBusy {
        val source = photo ?: return@runBusy
        val faces = try {
            FoxFace.detect(source)
        } catch (e: Exception) {
            messageChannel.send(R.string.studio_message_face_error)
            return@runBusy
        }
        if (faces.isEmpty()) {
            messageChannel.send(R.string.studio_message_no_face)
            return@runBusy
        }
        commit(doc.copy(layers = doc.layers + FoxFace.foxLayers(faces, source.width, source.height, ::nextId)))
        messageChannel.send(if (faces.size == 1) R.string.studio_message_fox_one else R.string.studio_message_fox_many)
    }

    // --- Results --------------------------------------------------------------------------

    private suspend fun render(stamp: String? = null): Bitmap? {
        val source = photo ?: return null
        val current = doc
        return withContext(Dispatchers.Default) { renderDocument(source, current, stickers, stamp) }
    }

    /** Saves the edited photo to the gallery and remembers it in the history. */
    fun save(album: String) = runBusy {
        val result = render() ?: return@runBusy
        val uri = try {
            saveToGallery(getApplication(), result, album)
        } catch (e: Exception) {
            messageChannel.send(R.string.studio_message_save_failed)
            return@runBusy
        }
        photos.insert(SavedPhoto(uri = uri.toString(), savedAt = System.currentTimeMillis(), category = category))
        messageChannel.send(R.string.studio_message_saved)
    }

    /** Stamps [stamp] (name, surname, group) on the photo and hands it to an email app. */
    fun email(context: Context, stamp: String, subject: String, body: String) = runBusy {
        val result = render(stamp) ?: return@runBusy
        sendByEmail(context, result, subject, body)
    }

    /** Hands the finished photo (no stamp) to the host app, e.g. as the business card photo. */
    fun export(onResult: (Bitmap) -> Unit) = runBusy {
        render()?.let(onResult)
    }

    // --- History --------------------------------------------------------------------------

    fun openSaved(saved: SavedPhoto, onOpened: () -> Unit) = runBusy {
        val bitmap = loadPhoto(getApplication(), Uri.parse(saved.uri))
        if (bitmap == null) {
            messageChannel.send(R.string.studio_message_open_failed)
        } else {
            startEditing(bitmap, saved.category)
            onOpened()
        }
    }

    fun toggleFavorite(saved: SavedPhoto) = viewModelScope.launch { photos.update(saved.copy(favorite = !saved.favorite)) }

    fun setCategory(saved: SavedPhoto, newCategory: PhotoCategory) =
        viewModelScope.launch { photos.update(saved.copy(category = newCategory)) }

    fun deleteSaved(saved: SavedPhoto) = viewModelScope.launch {
        deleteFromGallery(getApplication(), Uri.parse(saved.uri))
        photos.delete(saved)
    }

    private fun runBusy(block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block()
            } finally {
                busy = false
            }
        }
    }

    fun message(@StringRes text: Int) {
        messageChannel.trySend(text)
    }
}
