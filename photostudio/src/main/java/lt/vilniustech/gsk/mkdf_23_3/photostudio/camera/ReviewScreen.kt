package lt.vilniustech.gsk.mkdf_23_3.photostudio.camera

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lt.vilniustech.gsk.mkdf_23_3.designsystem.SectionHeader
import lt.vilniustech.gsk.mkdf_23_3.photostudio.R

/** Shows the photo just taken: take it again, or continue to the editor. */
@Composable
fun ReviewScreen(photo: Bitmap, onRetake: () -> Unit, onUse: () -> Unit) {
    val image = remember(photo) { photo.asImageBitmap() }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SectionHeader(stringResource(R.string.studio_review_title))
        Image(
            image,
            contentDescription = stringResource(R.string.studio_review_title),
            contentScale = ContentScale.Fit,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onRetake, shape = MaterialTheme.shapes.small) {
                ButtonLabel(Icons.Default.Replay, R.string.studio_action_retake)
            }
            Button(onClick = onUse, shape = MaterialTheme.shapes.small) {
                ButtonLabel(Icons.Default.Check, R.string.studio_action_use_photo)
            }
        }
    }
}

@Composable
private fun ButtonLabel(icon: ImageVector, label: Int) {
    Icon(icon, contentDescription = null, Modifier.padding(end = 0.dp))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(stringResource(label).uppercase())
}
