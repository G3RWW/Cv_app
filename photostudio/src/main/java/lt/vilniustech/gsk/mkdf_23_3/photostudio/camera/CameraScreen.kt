package lt.vilniustech.gsk.mkdf_23_3.photostudio.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import lt.vilniustech.gsk.mkdf_23_3.designsystem.CelCard
import lt.vilniustech.gsk.mkdf_23_3.designsystem.SpaceFox
import lt.vilniustech.gsk.mkdf_23_3.photostudio.R
import lt.vilniustech.gsk.mkdf_23_3.photostudio.io.scaledToMax
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val TIMER_STEPS = listOf(0, 3, 10)

/**
 * The app's own camera (CameraX): live preview, front/back switch, a selfie timer for photos at
 * arm's length or in a mirror, and the shutter. No other camera app is involved.
 */
@Composable
fun CameraScreen(
    onCaptured: (Bitmap, Boolean) -> Unit,
    onOpenHistory: () -> Unit,
    onClose: (() -> Unit)?,
    onError: (Int) -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askPermission.launch(Manifest.permission.CAMERA) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraPreview(onCaptured, onOpenHistory, onClose, onError)
        } else {
            PermissionRequest(onAsk = { askPermission.launch(Manifest.permission.CAMERA) }, onClose = onClose)
        }
    }
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun CameraPreview(
    onCaptured: (Bitmap, Boolean) -> Unit,
    onOpenHistory: () -> Unit,
    onClose: (() -> Unit)?,
    onError: (Int) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var frontCamera by rememberSaveable { mutableStateOf(true) }
    var timerSeconds by rememberSaveable { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var capturing by remember { mutableStateOf(false) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(android.util.Size(2048, 1536), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                    )
                    .build(),
            )
            .build()
    }

    LaunchedEffect(frontCamera) {
        val cameraProvider = cameraProvider(context).also { provider = it }
        var selector = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (!cameraProvider.hasCamera(selector)) {
            // Tablets and emulators sometimes have only one camera.
            frontCamera = !frontCamera
            selector = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            if (!cameraProvider.hasCamera(selector)) {
                onError(R.string.studio_message_no_camera)
                return@LaunchedEffect
            }
        }
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        cameraProvider.unbindAll()
        try {
            cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
        } catch (e: Exception) {
            onError(R.string.studio_message_no_camera)
        }
    }
    // Leaving the camera screen (to the editor) releases the camera even though the activity lives on.
    DisposableEffect(Unit) { onDispose { provider?.unbindAll() } }

    fun shoot() {
        if (capturing) return
        capturing = true
        scope.launch {
            try {
                for (second in timerSeconds downTo 1) {
                    countdown = second
                    delay(1_000)
                }
                countdown = 0
                imageCapture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val photo = takePhoto(context, imageCapture, mirror = frontCamera)
                onCaptured(photo, frontCamera)
            } catch (e: ImageCaptureException) {
                onError(R.string.studio_message_capture_failed)
            } finally {
                countdown = 0
                capturing = false
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        if (countdown > 0) {
            Text(
                countdown.toString(),
                modifier = Modifier.align(Alignment.Center),
                color = SpaceFox.Orange,
                fontSize = 120.sp,
                fontWeight = FontWeight.Black,
            )
        }

        Row(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (onClose != null) {
                RoundButton(onClick = onClose) { Icon(Icons.Default.Close, stringResource(R.string.studio_action_close)) }
            } else {
                Spacer(Modifier.size(48.dp))
            }
            TextButton(
                onClick = { timerSeconds = TIMER_STEPS[(TIMER_STEPS.indexOf(timerSeconds) + 1) % TIMER_STEPS.size] },
                modifier = Modifier.background(Color(0x99140C28), MaterialTheme.shapes.small),
            ) {
                Icon(if (timerSeconds == 0) Icons.Default.TimerOff else Icons.Default.Timer, contentDescription = null, tint = Color.White)
                Text(
                    if (timerSeconds == 0) stringResource(R.string.studio_timer_off) else stringResource(R.string.studio_timer_seconds, timerSeconds),
                    color = Color.White,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(onClick = onOpenHistory) { Icon(Icons.Default.Collections, stringResource(R.string.studio_action_history)) }
            // Shutter: white disc in a fox-orange ring.
            val shutterLabel = stringResource(R.string.studio_action_take_photo)
            Box(
                Modifier
                    .size(84.dp)
                    .border(5.dp, SpaceFox.Orange, CircleShape)
                    .padding(9.dp)
                    .clip(CircleShape)
                    .background(if (capturing) Color.Gray else Color.White)
                    .clickable(enabled = !capturing, onClickLabel = shutterLabel, role = Role.Button) { shoot() }
                    .semantics { contentDescription = shutterLabel },
            )
            RoundButton(onClick = { frontCamera = !frontCamera }) { Icon(Icons.Default.Flip, stringResource(R.string.studio_action_flip_camera)) }
        }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(52.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color(0x99140C28), contentColor = Color.White),
        content = content,
    )
}

@Composable
private fun PermissionRequest(onAsk: () -> Unit, onClose: (() -> Unit)?) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        CelCard(Modifier.widthIn(max = 420.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.studio_camera_permission_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.studio_camera_permission_text), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAsk, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.studio_camera_permission_allow)) }
                    if (onClose != null) TextButton(onClick = onClose) { Text(stringResource(R.string.studio_action_close)) }
                }
            }
        }
    }
}

private suspend fun cameraProvider(context: Context): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
    val future = ProcessCameraProvider.getInstance(context)
    future.addListener({ cont.resume(future.get()) }, ContextCompat.getMainExecutor(context))
}

/** Takes one photo into memory, turns it upright, mirrors selfies like the preview and scales it down. */
private suspend fun takePhoto(context: Context, capture: ImageCapture, mirror: Boolean): Bitmap {
    val (raw, rotation) = suspendCancellableCoroutine { cont ->
        capture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = image.toBitmap()
                    val degrees = image.imageInfo.rotationDegrees
                    image.close()
                    cont.resume(bitmap to degrees)
                }

                override fun onError(exception: ImageCaptureException) = cont.resumeWithException(exception)
            },
        )
    }
    return withContext(Dispatchers.Default) {
        val matrix = Matrix().apply {
            postRotate(rotation.toFloat())
            if (mirror) postScale(-1f, 1f)
        }
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).scaledToMax()
    }
}
