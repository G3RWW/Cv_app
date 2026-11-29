package lt.vilniustech.gsk.mkdf_23_3.photostudio.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import lt.vilniustech.gsk.mkdf_23_3.photostudio.R

// Everything the user adds is stored in photo coordinates: x and y go from 0 to 1 across the
// photo, sizes are fractions of the photo width. The same document then draws identically on
// screen (photo scaled to fit) and when saved at full resolution.

enum class Sticker(@param:DrawableRes val image: Int, @param:StringRes val label: Int) {
    FOX_EARS(R.drawable.sticker_fox_ears, R.string.studio_sticker_fox_ears),
    FOX_NOSE(R.drawable.sticker_fox_nose, R.string.studio_sticker_fox_nose),
    GLASSES(R.drawable.sticker_glasses, R.string.studio_sticker_glasses),
    BUNNY_EARS(R.drawable.sticker_bunny_ears, R.string.studio_sticker_bunny_ears),
    CROWN(R.drawable.sticker_crown, R.string.studio_sticker_crown),
    SPARKLE(R.drawable.sticker_sparkle, R.string.studio_sticker_sparkle),
    HEART(R.drawable.sticker_heart, R.string.studio_sticker_heart),
}

enum class FrameStyle(@param:StringRes val label: Int) {
    CLASSIC(R.string.studio_frame_classic),
    NEON(R.string.studio_frame_neon),
    CORNERS(R.string.studio_frame_corners),
}

enum class PhotoFilter(@param:StringRes val label: Int) {
    NONE(R.string.studio_filter_none),
    SEPIA(R.string.studio_filter_sepia),
    GRAYSCALE(R.string.studio_filter_grayscale),
    SHARPEN(R.string.studio_filter_sharpen),
    FOX(R.string.studio_filter_fox),
    NIGHT(R.string.studio_filter_night),
}

sealed interface Layer {
    val id: Long

    /** Brush stroke drawn with a finger. */
    data class Stroke(override val id: Long, val points: List<Offset>, val color: Color, val width: Float) : Layer

    /** Picture from a PNG file (glasses, ears…), centred on [center], [size] wide, rotated by [rotation] degrees. */
    data class Image(override val id: Long, val sticker: Sticker, val center: Offset, val size: Float, val rotation: Float = 0f) : Layer

    /** Greeting or any other text; [size] is the text height. */
    data class Text(override val id: Long, val text: String, val center: Offset, val size: Float, val color: Color) : Layer

    /** Decorative frame: a rectangle with the photo's proportions, [size] = fraction of the photo it covers. */
    data class Frame(override val id: Long, val style: FrameStyle, val center: Offset, val size: Float, val color: Color, val width: Float) : Layer
}

/** One state of the edited photo. Immutable, so every state can be kept for undo/redo. */
data class EditorDoc(
    val filter: PhotoFilter = PhotoFilter.NONE,
    val layers: List<Layer> = emptyList(),
) {
    fun replace(layer: Layer) = copy(layers = layers.map { if (it.id == layer.id) layer else it })
    fun remove(id: Long) = copy(layers = layers.filterNot { it.id == id })
    fun add(layer: Layer) = copy(layers = layers + layer)
    fun layer(id: Long?) = layers.firstOrNull { it.id == id }
}

/**
 * Undo/redo history. [commit] records a finished change; while a finger drags or pinches,
 * [preview] shows each step and [endGesture] records the whole gesture as one undo step.
 */
class EditHistory(initial: EditorDoc = EditorDoc(), private val limit: Int = 50) {
    var current: EditorDoc = initial
        private set
    private val undoStack = ArrayDeque<EditorDoc>()
    private val redoStack = ArrayDeque<EditorDoc>()
    private var gestureStart: EditorDoc? = null

    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()

    fun commit(doc: EditorDoc) {
        if (doc == current) return
        push(current)
        current = doc
    }

    fun preview(doc: EditorDoc) {
        if (gestureStart == null) gestureStart = current
        current = doc
    }

    fun endGesture() {
        val start = gestureStart ?: return
        gestureStart = null
        if (start != current) push(start)
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        current = previous
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        current = next
    }

    private fun push(doc: EditorDoc) {
        undoStack.addLast(doc)
        if (undoStack.size > limit) undoStack.removeFirst()
        redoStack.clear()
    }
}
