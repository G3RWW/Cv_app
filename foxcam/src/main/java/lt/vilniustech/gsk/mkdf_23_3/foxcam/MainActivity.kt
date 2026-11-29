package lt.vilniustech.gsk.mkdf_23_3.foxcam

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import lt.vilniustech.gsk.mkdf_23_3.designsystem.SpaceBackground
import lt.vilniustech.gsk.mkdf_23_3.designsystem.SpaceFoxTheme
import lt.vilniustech.gsk.mkdf_23_3.photostudio.PhotoStudio
import lt.vilniustech.gsk.mkdf_23_3.photostudio.StudioConfig

/** FoxCam: the photo studio as a stand-alone app (camera → editor → history). */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            SpaceFoxTheme {
                Box(Modifier.fillMaxSize()) {
                    SpaceBackground(Modifier.fillMaxSize())
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        PhotoStudio(StudioConfig(stamp = stringResource(R.string.photo_stamp), album = "FoxCam"))
                    }
                }
            }
        }
    }
}
