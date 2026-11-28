package lt.vilniustech.gsk.mkdf_23_3.photostudio

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import lt.vilniustech.gsk.mkdf_23_3.photostudio.camera.CameraScreen
import lt.vilniustech.gsk.mkdf_23_3.photostudio.camera.ReviewScreen
import lt.vilniustech.gsk.mkdf_23_3.photostudio.editor.EditorScreen
import lt.vilniustech.gsk.mkdf_23_3.photostudio.history.HistoryScreen

/**
 * What the hosting app passes in.
 * @param stamp name, surname and group printed on photos sent by email.
 * @param album folder in Pictures/ where saved photos go.
 * @param onUseAsProfilePhoto when set, the editor shows a "use as profile photo" button (CV card app).
 */
data class StudioConfig(
    val stamp: String,
    val album: String,
    val onUseAsProfilePhoto: ((Bitmap) -> Unit)? = null,
)

private object Routes {
    const val CAMERA = "camera"
    const val REVIEW = "review"
    const val EDITOR = "editor"
    const val HISTORY = "history"
}

/** Camera → review → editor, plus the saved-photo history. [onExit] closes the studio (null in FoxCam). */
@Composable
fun PhotoStudio(config: StudioConfig, onExit: (() -> Unit)? = null) {
    val vm: StudioViewModel = viewModel()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(context.getString(it)) } }

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Routes.CAMERA) {
            composable(Routes.CAMERA) {
                if (onExit != null) BackHandler(onBack = onExit)
                CameraScreen(
                    onCaptured = { photo, front ->
                        vm.onCaptured(photo, front)
                        nav.navigate(Routes.REVIEW)
                    },
                    onOpenHistory = { nav.navigate(Routes.HISTORY) },
                    onClose = onExit,
                    onError = vm::message,
                )
            }
            composable(Routes.REVIEW) {
                val captured = vm.captured
                val retake = {
                    vm.retake()
                    nav.popBackStack()
                    Unit
                }
                BackHandler(onBack = retake)
                if (captured == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                } else {
                    ReviewScreen(
                        photo = captured,
                        onRetake = retake,
                        onUse = {
                            vm.useCaptured()
                            nav.navigate(Routes.EDITOR) { popUpTo(Routes.CAMERA) }
                        },
                    )
                }
            }
            composable(Routes.EDITOR) {
                if (vm.photo == null) {
                    LaunchedEffect(Unit) { nav.popBackStack(Routes.CAMERA, inclusive = false) }
                } else {
                    EditorScreen(
                        vm = vm,
                        config = config,
                        onBack = { nav.popBackStack(Routes.CAMERA, inclusive = false) },
                        onOpenHistory = { nav.navigate(Routes.HISTORY) },
                    )
                }
            }
            composable(Routes.HISTORY) {
                HistoryScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpen = { saved ->
                        vm.openSaved(saved) { nav.navigate(Routes.EDITOR) { popUpTo(Routes.CAMERA) } }
                    },
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 110.dp))
    }
}
