package com.uniformdist.app.ui.screens.crop

import android.graphics.Bitmap
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniformdist.app.data.repository.OutfitRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import kotlin.math.max

data class CropUiState(
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class CropViewModel @Inject constructor(
    private val repository: OutfitRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CropUiState())
    val uiState: StateFlow<CropUiState> = _uiState.asStateFlow()

    /** Crop [bitmap] and add it to the wardrobe as a new, unworn [itemType]. */
    internal fun save(itemType: String, bitmap: Bitmap, crop: PixelCrop) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.value = CropUiState(isSaving = true)
            _uiState.value = try {
                val image = withContext(Dispatchers.Default) { cropAndEncode(bitmap, crop) }
                val response = repository.addNewItem(itemType, image)
                if (response.success) {
                    CropUiState(saved = true)
                } else {
                    CropUiState(error = response.error ?: "Unknown error from server")
                }
            } catch (e: SocketTimeoutException) {
                CropUiState(error = "Request timed out. Please try again.")
            } catch (e: UnknownHostException) {
                CropUiState(error = "No internet connection.")
            } catch (e: Exception) {
                CropUiState(error = "Failed to save: ${e.message}")
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    /** Crop, shrink to [MAX_IMAGE_SIDE_PX], and return a base64 JPEG. */
    private fun cropAndEncode(bitmap: Bitmap, crop: PixelCrop): String {
        val cropped = Bitmap.createBitmap(bitmap, crop.x, crop.y, crop.width, crop.height)
        val scale = MAX_IMAGE_SIDE_PX.toFloat() / max(crop.width, crop.height)
        val output = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                cropped,
                (crop.width * scale).toInt().coerceAtLeast(1),
                (crop.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            cropped
        }
        val stream = ByteArrayOutputStream()
        output.compress(Bitmap.CompressFormat.JPEG, 90, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private companion object {
        const val MAX_IMAGE_SIDE_PX = 1600
    }
}
