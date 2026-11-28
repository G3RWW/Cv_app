package lt.vilniustech.gsk.mkdf_23_3.photostudio.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders a sample edit with real Android graphics and writes PNGs to build/render-preview for a visual check. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class RenderPreviewTest {
    private val outDir = File("build/render-preview").apply { mkdirs() }
    private val stickers = StickerImages(ApplicationProvider.getApplicationContext<android.app.Application>().resources)

    private fun samplePhoto(): Bitmap {
        val photo = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { shader = LinearGradient(0f, 0f, 1200f, 900f, 0xFF3A6EA5.toInt(), 0xFFF2C14E.toInt(), Shader.TileMode.CLAMP) }
        Canvas(photo).apply {
            drawRect(0f, 0f, 1200f, 900f, paint)
            drawCircle(600f, 470f, 230f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8B89A.toInt() })
        }
        return photo
    }

    private val doc = EditorDoc(
        filter = PhotoFilter.NONE,
        layers = listOf(
            Layer.Image(1, Sticker.FOX_EARS, Offset(0.5f, 0.2f), 0.5f, rotation = -8f),
            Layer.Image(2, Sticker.FOX_NOSE, Offset(0.5f, 0.6f), 0.45f),
            Layer.Image(3, Sticker.GLASSES, Offset(0.5f, 0.45f), 0.4f),
            Layer.Stroke(4, listOf(Offset(0.08f, 0.85f), Offset(0.2f, 0.75f), Offset(0.32f, 0.88f)), Color(0xFF4FE3D6), 0.015f),
            Layer.Text(5, "Su gimtadieniu!", Offset(0.5f, 0.9f), 0.07f, Color.White),
            Layer.Frame(6, FrameStyle.CORNERS, Offset(0.5f, 0.5f), 0.92f, Color(0xFFFF8A3D), 0.014f),
            Layer.Frame(7, FrameStyle.NEON, Offset(0.25f, 0.3f), 0.35f, Color(0xFF8F7CFF), 0.01f),
            Layer.Frame(8, FrameStyle.CLASSIC, Offset(0.8f, 0.3f), 0.3f, Color.White, 0.012f),
        ),
    )

    @Test
    fun renderEditedPhotoWithStamp() {
        val result = renderDocument(samplePhoto(), doc, stickers, stamp = "Dovydas Gencevičius · MKDF23/3")
        assertEquals(1200, result.width)
        File(outDir, "edited.png").outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderEveryFilter() {
        val photo = samplePhoto()
        PhotoFilter.entries.forEach { filter ->
            val result = renderDocument(photo, doc.copy(filter = filter), stickers)
            File(outDir, "filter_${filter.name.lowercase()}.png").outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (filter != PhotoFilter.NONE) {
                assertNotEquals("$filter should change the photo", photo.getPixel(100, 100), applyFilter(photo, filter).getPixel(100, 100))
            }
        }
    }
}
