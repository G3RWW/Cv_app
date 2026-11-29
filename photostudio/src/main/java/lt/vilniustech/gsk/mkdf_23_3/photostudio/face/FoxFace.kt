package lt.vilniustech.gsk.mkdf_23_3.photostudio.face

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.suspendCancellableCoroutine
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.Layer
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.Sticker
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.cos
import kotlin.math.sin

/**
 * "Fox mode": finds faces with ML Kit (on device) and turns each one into a fox: ears on top
 * of the head and a nose with whiskers on the nose, tilted with the head. The result is plain
 * sticker layers, so the user can still move, resize or delete them, and undo the whole thing.
 */
object FoxFace {
    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.1f)
                .build(),
        )
    }

    suspend fun detect(photo: Bitmap): List<Face> = suspendCancellableCoroutine { cont ->
        detector.process(InputImage.fromBitmap(photo, 0))
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    /** Fox ears + nose layers for every face, in photo coordinates (0..1). */
    fun foxLayers(faces: List<Face>, photoWidth: Int, photoHeight: Int, nextId: () -> Long): List<Layer> =
        faces.flatMap { face ->
            val box = face.boundingBox
            val w = photoWidth.toFloat()
            val h = photoHeight.toFloat()
            // ML Kit: positive Z = counter-clockwise; Compose rotates clockwise.
            val tilt = -face.headEulerAngleZ
            val rad = Math.toRadians(tilt.toDouble())
            // "Up" for this head, so tilted heads get tilted ears in the right place.
            val up = Offset(sin(rad).toFloat(), -cos(rad).toFloat())
            val faceCenter = Offset(box.exactCenterX(), box.exactCenterY())
            val earsCenter = faceCenter + up * (box.height() * 0.62f)
            val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
                ?.let { Offset(it.x, it.y) }
                ?: (faceCenter - up * (box.height() * 0.12f))
            listOf(
                Layer.Image(nextId(), Sticker.FOX_EARS, Offset(earsCenter.x / w, earsCenter.y / h), size = box.width() * 1.3f / w, rotation = tilt),
                Layer.Image(nextId(), Sticker.FOX_NOSE, Offset(nose.x / w, nose.y / h), size = box.width() * 1.15f / w, rotation = tilt),
            )
        }
}
