package lt.vilniustech.gsk.mkdf_23_3.dovydas.ui.booth

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import lt.vilniustech.gsk.mkdf_23_3.dovydas.R

/*
 * Everything the editor adds lives in the photo's own pixel coordinates, so the screen preview
 * (scaled to fit) and the saved file are drawn by the same code and always match.
 * `size` is the 0..1 value of the size slider; each layer type maps it to its own pixel size.
 */

sealed interface Layer {
    val size: Float
    fun moved(by: Offset): Layer
    fun resized(size: Float): Layer
    fun recolored(color: Int): Layer
}

data class Stroke(val points: List<Offset>, val color: Int, override val size: Float) : Layer {
    override fun moved(by: Offset) = copy(points = points.map { it + by })
    override fun resized(size: Float) = copy(size = size)
    override fun recolored(color: Int) = copy(color = color)
}

data class Sticker(@DrawableRes val res: Int, val center: Offset, override val size: Float) : Layer {
    override fun moved(by: Offset) = copy(center = center + by)
    override fun resized(size: Float) = copy(size = size)
    override fun recolored(color: Int) = this // a picture keeps its own colours
}

data class Label(val text: String, val center: Offset, val color: Int, override val size: Float) : Layer {
    override fun moved(by: Offset) = copy(center = center + by)
    override fun resized(size: Float) = copy(size = size)
    override fun recolored(color: Int) = copy(color = color)
}

data class Frame(val center: Offset, val color: Int, override val size: Float) : Layer {
    override fun moved(by: Offset) = copy(center = center + by)
    override fun resized(size: Float) = copy(size = size)
    override fun recolored(color: Int) = copy(color = color)
}

enum class PhotoFilter(@StringRes val label: Int) {
    NONE(R.string.booth_filter_none),
    SEPIA(R.string.booth_filter_sepia),
    GRAYSCALE(R.string.booth_filter_gray),
    SHARPEN(R.string.booth_filter_sharpen),
}

/** One undo step: the layers, the filter and which layer the size/colour controls act on. */
data class Edit(
    val layers: List<Layer> = emptyList(),
    val filter: PhotoFilter = PhotoFilter.NONE,
    val selected: Int = -1,
)

class StickerOption(@DrawableRes val res: Int, @StringRes val label: Int)

val STICKERS = listOf(
    StickerOption(R.drawable.sticker_fox_glasses, R.string.sticker_fox_glasses),
    StickerOption(R.drawable.sticker_fox_ears, R.string.sticker_fox_ears),
    StickerOption(R.drawable.sticker_fox_tail, R.string.sticker_fox_tail),
    StickerOption(R.drawable.sticker_fox_nose, R.string.sticker_fox_nose),
)

fun PhotoFilter.applyTo(src: Bitmap): Bitmap = when (this) {
    PhotoFilter.NONE -> src
    PhotoFilter.GRAYSCALE -> src.withColorMatrix(ColorMatrix().apply { setSaturation(0f) })
    PhotoFilter.SEPIA -> src.withColorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    PhotoFilter.SHARPEN -> {
        val pixels = IntArray(src.width * src.height)
        src.getPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        Bitmap.createBitmap(sharpen(pixels, src.width, src.height), src.width, src.height, Bitmap.Config.ARGB_8888)
    }
}

private fun Bitmap.withColorMatrix(matrix: ColorMatrix): Bitmap {
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(this, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
    return out
}

/** 3×3 sharpen kernel [0 -1 0; -1 5 -1; 0 -1 0] on ARGB pixels; the 1-pixel border is left as is. */
internal fun sharpen(pixels: IntArray, w: Int, h: Int): IntArray {
    val out = pixels.copyOf()
    for (y in 1 until h - 1) {
        for (x in 1 until w - 1) {
            val i = y * w + x
            var argb = pixels[i] and 0xFF000000.toInt()
            for (shift in intArrayOf(16, 8, 0)) {
                fun c(j: Int) = (pixels[j] shr shift) and 0xFF
                val v = 5 * c(i) - c(i - 1) - c(i + 1) - c(i - w) - c(i + w)
                argb = argb or (v.coerceIn(0, 255) shl shift)
            }
            out[i] = argb
        }
    }
    return out
}

/** Draws layers onto a canvas in photo pixel coordinates. Sticker pictures are decoded once. */
class PhotoRenderer(resources: Resources) {
    private val stickers: Map<Int, Bitmap> = STICKERS.associate { it.res to BitmapFactory.decodeResource(resources, it.res) }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = android.graphics.Color.WHITE
    }

    fun draw(canvas: Canvas, photoWidth: Int, layers: List<Layer>) {
        val w = photoWidth.toFloat()
        layers.forEach { layer ->
            when (layer) {
                is Stroke -> {
                    strokePaint.color = layer.color
                    strokePaint.strokeWidth = w * (0.004f + 0.04f * layer.size)
                    if (layer.points.size == 1) {
                        val p = layer.points[0]
                        canvas.drawPoint(p.x, p.y, strokePaint)
                    } else {
                        val path = Path()
                        layer.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                        canvas.drawPath(path, strokePaint)
                    }
                }
                is Sticker -> stickers[layer.res]?.let { canvas.drawBitmap(it, null, bounds(layer, w), bitmapPaint) }
                is Label -> {
                    setUpText(layer, w)
                    val baseline = layer.center.y - (textPaint.ascent() + textPaint.descent()) / 2
                    canvas.drawText(layer.text, layer.center.x, baseline, textPaint)
                }
                is Frame -> drawFrame(canvas, layer, w)
            }
        }
    }

    /** Dashed box around the selected layer; drawn on screen only, never into the saved photo. */
    fun drawSelection(canvas: Canvas, photoWidth: Int, layer: Layer, screenScale: Float) {
        val box = RectF(bounds(layer, photoWidth.toFloat()))
        val pad = 6f / screenScale
        box.inset(-pad, -pad)
        selectionPaint.strokeWidth = 2f / screenScale
        selectionPaint.pathEffect = DashPathEffect(floatArrayOf(10f / screenScale, 8f / screenScale), 0f)
        canvas.drawRect(box, selectionPaint)
    }

    /** Name, surname and group in a band along the bottom of the emailed photo. */
    fun drawSignature(canvas: Canvas, width: Int, height: Int, text: String) {
        val band = height * 0.07f
        fillPaint.color = 0x99000000.toInt()
        canvas.drawRect(0f, height - band, width.toFloat(), height.toFloat(), fillPaint)
        textPaint.textSize = band * 0.45f
        textPaint.color = android.graphics.Color.WHITE
        textPaint.clearShadowLayer()
        canvas.drawText(text, width / 2f, height - band / 2 - (textPaint.ascent() + textPaint.descent()) / 2, textPaint)
    }

    /** Topmost layer under [point], or -1. Strokes are not grabbed by tapping inside their bounds. */
    fun hitTest(layers: List<Layer>, photoWidth: Int, point: Offset): Int =
        layers.indices.reversed().firstOrNull { i ->
            val layer = layers[i]
            layer !is Stroke && bounds(layer, photoWidth.toFloat()).contains(point.x, point.y)
        } ?: -1

    fun bounds(layer: Layer, w: Float): RectF = when (layer) {
        is Stroke -> {
            val half = w * (0.004f + 0.04f * layer.size) / 2
            RectF(
                layer.points.minOf { it.x } - half, layer.points.minOf { it.y } - half,
                layer.points.maxOf { it.x } + half, layer.points.maxOf { it.y } + half,
            )
        }
        is Sticker -> {
            val bitmap = stickers.getValue(layer.res)
            val sw = w * (0.1f + 0.8f * layer.size)
            val sh = sw * bitmap.height / bitmap.width
            RectF(layer.center.x - sw / 2, layer.center.y - sh / 2, layer.center.x + sw / 2, layer.center.y + sh / 2)
        }
        is Label -> {
            setUpText(layer, w)
            val half = textPaint.measureText(layer.text) / 2
            val textHeight = textPaint.descent() - textPaint.ascent()
            RectF(layer.center.x - half, layer.center.y - textHeight / 2, layer.center.x + half, layer.center.y + textHeight / 2)
        }
        is Frame -> {
            val fw = w * (0.3f + 0.7f * layer.size)
            val fh = fw * 1.25f
            RectF(layer.center.x - fw / 2, layer.center.y - fh / 2, layer.center.x + fw / 2, layer.center.y + fh / 2)
        }
    }

    private fun setUpText(layer: Label, w: Float) {
        textPaint.textSize = w * (0.03f + 0.12f * layer.size)
        textPaint.color = layer.color
        textPaint.setShadowLayer(textPaint.textSize * 0.08f, 0f, 0f, android.graphics.Color.BLACK)
    }

    /** Stylised frame: thick coloured border, thin white inner line and round corner studs. */
    private fun drawFrame(canvas: Canvas, frame: Frame, w: Float) {
        val box = bounds(frame, w)
        val border = box.width() * 0.04f
        strokePaint.color = frame.color
        strokePaint.strokeWidth = border
        val outer = RectF(box).apply { inset(border / 2, border / 2) }
        canvas.drawRoundRect(outer, border * 2, border * 2, strokePaint)
        strokePaint.color = android.graphics.Color.WHITE
        strokePaint.strokeWidth = border / 4
        val inner = RectF(box).apply { inset(border * 1.5f, border * 1.5f) }
        canvas.drawRoundRect(inner, border, border, strokePaint)
        fillPaint.color = frame.color
        for (x in floatArrayOf(outer.left, outer.right)) {
            for (y in floatArrayOf(outer.top, outer.bottom)) canvas.drawCircle(x, y, border * 1.2f, fillPaint)
        }
    }
}
