package lt.vilniustech.gsk.mkdf_23_3.photostudio.editor

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.hypot

/** Sticker PNGs decoded once and reused; safe to use from the UI and from a background export. */
class StickerImages(private val resources: Resources) {
    private val cache = mutableMapOf<Sticker, ImageBitmap>()
    operator fun get(sticker: Sticker): ImageBitmap = synchronized(cache) {
        cache.getOrPut(sticker) { ImageBitmap.imageResource(resources, sticker.image) }
    }
}

/** Where a photo of [imageSize] sits when scaled to fit inside [area], centred. */
fun fitRect(imageSize: Size, area: Size): Rect {
    if (imageSize.width <= 0f || imageSize.height <= 0f) return Rect.Zero
    val scale = minOf(area.width / imageSize.width, area.height / imageSize.height)
    val w = imageSize.width * scale
    val h = imageSize.height * scale
    return Rect(Offset((area.width - w) / 2, (area.height - h) / 2), Size(w, h))
}

private fun Rect.at(p: Offset) = Offset(left + p.x * width, top + p.y * height)

// A new Paint per use: the screen and a background export may draw text at the same time.
private fun textPaint(size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    textAlign = Paint.Align.CENTER
    strokeJoin = Paint.Join.ROUND
    textSize = size
}

/** Bounds of [layer] in pixels when the photo is drawn into [photo]. */
fun layerBounds(layer: Layer, photo: Rect, stickers: StickerImages): Rect = when (layer) {
    is Layer.Image -> {
        val image = stickers[layer.sticker]
        val w = layer.size * photo.width
        val h = w * image.height / image.width
        Rect(photo.at(layer.center) - Offset(w / 2, h / 2), Size(w, h))
    }
    is Layer.Text -> {
        val h = layer.size * photo.width
        val w = textPaint(h).measureText(layer.text)
        Rect(photo.at(layer.center) - Offset(w / 2, h * 0.6f), Size(w, h * 1.2f))
    }
    is Layer.Frame -> {
        val w = layer.size * photo.width
        val h = layer.size * photo.height
        Rect(photo.at(layer.center) - Offset(w / 2, h / 2), Size(w, h))
    }
    is Layer.Stroke -> {
        val points = layer.points.map { photo.at(it) }
        val pad = layer.width * photo.width / 2
        Rect(
            points.minOf { it.x } - pad, points.minOf { it.y } - pad,
            points.maxOf { it.x } + pad, points.maxOf { it.y } + pad,
        )
    }
}

/** Topmost layer under [point] (pixels), or null. Frames are only grabbed near their edge. */
fun hitTest(doc: EditorDoc, point: Offset, photo: Rect, stickers: StickerImages, touchSlop: Float): Layer? =
    doc.layers.asReversed().firstOrNull { layer ->
        val bounds = layerBounds(layer, photo, stickers)
        when (layer) {
            is Layer.Frame -> {
                val outer = bounds.inflate(touchSlop)
                val inner = bounds.deflate(touchSlop)
                outer.contains(point) && !(inner.width > 0 && inner.height > 0 && inner.contains(point))
            }
            is Layer.Stroke -> layer.points.any {
                val p = photo.at(it)
                hypot(p.x - point.x, p.y - point.y) <= layer.width * photo.width / 2 + touchSlop
            }
            else -> bounds.inflate(touchSlop).contains(point)
        }
    }

/** Draws every layer of [doc] over a photo drawn into [photo]; [selectedId] gets a dashed outline (screen only). */
fun DrawScope.drawLayers(doc: EditorDoc, photo: Rect, stickers: StickerImages, selectedId: Long? = null) {
    doc.layers.forEach { layer ->
        when (layer) {
            is Layer.Stroke -> drawStrokeLayer(layer, photo)
            is Layer.Image -> drawImageLayer(layer, photo, stickers)
            is Layer.Text -> drawTextLayer(layer, photo)
            is Layer.Frame -> drawFrameLayer(layer, photo)
        }
    }
    doc.layer(selectedId)?.let { selected ->
        val bounds = layerBounds(selected, photo, stickers).inflate(6.dp(photo))
        val outline = Stroke(width = 2.dp(photo), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
        drawRect(Color.White, bounds.topLeft, bounds.size, style = outline)
        drawRect(Color(0xFFFF8A3D), bounds.topLeft, bounds.size, style = Stroke(1.dp(photo)))
    }
}

// Screen-ish unit that also scales sensibly in a full-resolution export.
private fun Float.dp(photo: Rect) = this * photo.width / 400f
private fun Int.dp(photo: Rect) = toFloat().dp(photo)

private fun DrawScope.drawStrokeLayer(layer: Layer.Stroke, photo: Rect) {
    val width = layer.width * photo.width
    if (layer.points.size == 1) {
        drawCircle(layer.color, width / 2, photo.at(layer.points.first()))
        return
    }
    val path = Path().apply {
        val first = photo.at(layer.points.first())
        moveTo(first.x, first.y)
        layer.points.drop(1).forEach { val p = photo.at(it); lineTo(p.x, p.y) }
    }
    drawPath(path, layer.color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawImageLayer(layer: Layer.Image, photo: Rect, stickers: StickerImages) {
    val image = stickers[layer.sticker]
    val bounds = layerBounds(layer, photo, stickers)
    rotate(layer.rotation, pivot = bounds.center) {
        drawImage(
            image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(bounds.left.toInt(), bounds.top.toInt()),
            dstSize = IntSize(bounds.width.toInt().coerceAtLeast(1), bounds.height.toInt().coerceAtLeast(1)),
        )
    }
}

private fun DrawScope.drawTextLayer(layer: Layer.Text, photo: Rect) {
    val center = photo.at(layer.center)
    val size = layer.size * photo.width
    drawIntoCanvas { canvas ->
        val paint = textPaint(size)
        val baseline = center.y - (paint.descent() + paint.ascent()) / 2
        // Dark outline first, so light text stays readable on any photo.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * 0.14f
        paint.color = android.graphics.Color.argb(200, 20, 12, 40)
        canvas.nativeCanvas.drawText(layer.text, center.x, baseline, paint)
        paint.style = Paint.Style.FILL
        paint.color = layer.color.toArgb()
        canvas.nativeCanvas.drawText(layer.text, center.x, baseline, paint)
    }
}

private fun DrawScope.drawFrameLayer(layer: Layer.Frame, photo: Rect) {
    val w = layer.size * photo.width
    val h = layer.size * photo.height
    val c = photo.at(layer.center)
    val box = Rect(c - Offset(w / 2, h / 2), Size(w, h))
    val t = (layer.width * photo.width).coerceAtLeast(1f)
    when (layer.style) {
        FrameStyle.CLASSIC -> {
            val inset = box.deflate(t / 2)
            drawRect(layer.color, inset.topLeft, inset.size, style = Stroke(t))
        }
        FrameStyle.NEON -> {
            // Soft glow: wide faint strokes under a thin bright core.
            val inset = box.deflate(t)
            listOf(4f to 0.15f, 2.5f to 0.3f, 1.5f to 0.6f).forEach { (scale, alpha) ->
                drawRoundRect(layer.color.copy(alpha = alpha), inset.topLeft, inset.size, androidx.compose.ui.geometry.CornerRadius(t * 2), style = Stroke(t * scale))
            }
            drawRoundRect(Color.White.copy(alpha = 0.9f), inset.topLeft, inset.size, androidx.compose.ui.geometry.CornerRadius(t * 2), style = Stroke(t * 0.5f))
        }
        FrameStyle.CORNERS -> {
            // Game-UI brackets: cut corners with a hard offset shadow, like the app's cards.
            val inset = box.deflate(t)
            val arm = minOf(inset.width, inset.height) * 0.22f
            val cut = arm * 0.35f
            val path = Path().apply {
                with(inset) {
                    moveTo(left, top + arm); lineTo(left, top + cut); lineTo(left + cut, top); lineTo(left + arm, top)
                    moveTo(right - arm, top); lineTo(right, top); lineTo(right, top + arm)
                    moveTo(right, bottom - arm); lineTo(right, bottom - cut); lineTo(right - cut, bottom); lineTo(right - arm, bottom)
                    moveTo(left + arm, bottom); lineTo(left, bottom); lineTo(left, bottom - arm)
                }
            }
            translateBy(t * 0.6f) { drawPath(path, Color(0xAA1A1030), style = Stroke(t, join = StrokeJoin.Miter)) }
            drawPath(path, layer.color, style = Stroke(t, join = StrokeJoin.Miter))
        }
    }
}

private inline fun DrawScope.translateBy(d: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(d, d)
    block()
    drawContext.transform.translate(-d, -d)
}

/** Name, surname and group printed in the bottom-left corner of photos sent by email. */
fun DrawScope.drawStamp(text: String) {
    val band = size.width * 0.065f
    drawRect(Color(0x99140C28), Offset(0f, size.height - band), Size(size.width, band))
    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = band * 0.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val baseline = size.height - band / 2 - (paint.descent() + paint.ascent()) / 2
        canvas.nativeCanvas.drawText(text, band * 0.4f, baseline, paint)
    }
}

/** Full-resolution result: [photo] with the filter, every layer and optionally [stamp]. */
fun renderDocument(photo: Bitmap, doc: EditorDoc, stickers: StickerImages, stamp: String? = null): Bitmap {
    val filtered = applyFilter(photo, doc.filter)
    val out = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
    val size = Size(photo.width.toFloat(), photo.height.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out.asImageBitmap()), size) {
        drawImage(filtered.asImageBitmap())
        drawLayers(doc, Rect(Offset.Zero, size), stickers)
        if (stamp != null) drawStamp(stamp)
    }
    return out
}

/** Returns a filtered copy of [source] ([source] itself for [PhotoFilter.NONE]). */
fun applyFilter(source: Bitmap, filter: PhotoFilter): Bitmap = when (filter) {
    PhotoFilter.NONE -> source
    PhotoFilter.SEPIA -> withMatrix(source, ColorMatrix(floatArrayOf(
        0.393f, 0.769f, 0.189f, 0f, 0f,
        0.349f, 0.686f, 0.168f, 0f, 0f,
        0.272f, 0.534f, 0.131f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )))
    PhotoFilter.GRAYSCALE -> withMatrix(source, ColorMatrix().apply { setSaturation(0f) })
    PhotoFilter.FOX -> withMatrix(source, ColorMatrix().apply {
        setSaturation(1.25f)
        postConcat(ColorMatrix(floatArrayOf(
            1.18f, 0f, 0f, 0f, 12f,
            0f, 1.02f, 0f, 0f, 0f,
            0f, 0f, 0.8f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
        )))
    })
    PhotoFilter.NIGHT -> withMatrix(source, ColorMatrix().apply {
        setSaturation(0.55f)
        postConcat(ColorMatrix(floatArrayOf(
            0.85f, 0f, 0f, 0f, 6f,
            0f, 0.9f, 0f, 0f, 0f,
            0f, 0f, 1.25f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f,
        )))
    })
    PhotoFilter.SHARPEN -> sharpen(source)
}

private fun withMatrix(source: Bitmap, matrix: ColorMatrix): Bitmap {
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) }
    android.graphics.Canvas(out).drawBitmap(source, 0f, 0f, paint)
    return out
}

/** 3×3 sharpen kernel (centre 5, neighbours −1) applied to each colour channel. */
private fun sharpen(source: Bitmap): Bitmap {
    val w = source.width
    val h = source.height
    val src = IntArray(w * h).also { source.getPixels(it, 0, w, 0, 0, w, h) }
    val dst = src.copyOf()
    for (y in 1 until h - 1) {
        val row = y * w
        for (x in 1 until w - 1) {
            val i = row + x
            val c = src[i]; val u = src[i - w]; val d = src[i + w]; val l = src[i - 1]; val r = src[i + 1]
            fun ch(shift: Int): Int {
                val v = 5 * (c shr shift and 0xFF) - (u shr shift and 0xFF) - (d shr shift and 0xFF) -
                    (l shr shift and 0xFF) - (r shr shift and 0xFF)
                return v.coerceIn(0, 255)
            }
            dst[i] = (c and 0xFF000000.toInt()) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
    }
    return Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
}
