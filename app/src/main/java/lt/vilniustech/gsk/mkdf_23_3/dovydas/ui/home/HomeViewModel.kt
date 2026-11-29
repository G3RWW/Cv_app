package lt.vilniustech.gsk.mkdf_23_3.dovydas.ui.home

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lt.vilniustech.gsk.mkdf_23_3.dovydas.data.ProfileRepository
import java.io.File

class HomeViewModel(private val profile: ProfileRepository) : ViewModel() {
    val photoPath: StateFlow<String?> =
        profile.photoPath.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun newPhotoFile(): File = profile.newPhotoFile()

    /** Card photo finished in the photo studio. */
    fun setPhoto(photo: Bitmap) {
        viewModelScope.launch {
            val file = profile.newPhotoFile()
            withContext(Dispatchers.IO) { file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
            profile.setPhoto(file)
        }
    }

    fun onPhotoResult(file: File, saved: Boolean) {
        viewModelScope.launch {
            if (saved && file.length() > 0) profile.setPhoto(file) else profile.discard(file)
        }
    }
}
