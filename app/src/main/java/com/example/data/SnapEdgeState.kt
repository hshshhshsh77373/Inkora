package com.example.data

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class EdgeSide {
    LEFT,
    RIGHT,
    NONE
}

enum class CaptureFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    PNG(label = "PNG", extension = "png", mimeType = "image/png"),
    WEBP(label = "WEBP", extension = "webp", mimeType = "image/webp"),
    JPG(label = "JPG", extension = "jpg", mimeType = "image/jpeg")
}

data class SnapEdgeSettings(
    val folderTreeUriString: String? = null,
    val folderDisplayPath: String = "Pictures / Inkora",
    val sessionName: String = "Default",
    val sessionShotCount: Int = 0,
    val captureFormat: CaptureFormat = CaptureFormat.PNG,
    val edgeSide: EdgeSide = EdgeSide.RIGHT,
    val xFraction: Float = 0.85f,
    val yFraction: Float = 0.42f,
    val allFilesPrompted: Boolean = false,
    val galleryTreeUriString: String? = null,
    val galleryDisplayPath: String? = null
)

data class GalleryImageItem(
    val uri: Uri,
    val name: String,
    val width: Int,
    val height: Int,
    val dateModifiedSeconds: Long
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat()).coerceIn(0.22f, 4.5f)
        } else {
            0.5625f
        }
}

data class SavedCaptureResult(
    val uri: Uri,
    val fileName: String,
    val displayPath: String,
    val format: CaptureFormat,
    val thumbnail: Bitmap? = null
)

object ServiceRuntimeState {
    private val _isFloatingActive = MutableStateFlow(false)
    val isFloatingActive: StateFlow<Boolean> = _isFloatingActive.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun setFloatingActive(active: Boolean) {
        _isFloatingActive.value = active
    }

    fun postStatusBanner(message: String?) {
        _statusBanner.value = message
    }
}
