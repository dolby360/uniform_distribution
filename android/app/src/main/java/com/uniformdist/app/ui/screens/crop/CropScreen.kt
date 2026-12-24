package com.uniformdist.app.ui.screens.crop

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import androidx.hilt.navigation.compose.hiltViewModel
import com.uniformdist.app.ui.components.CropOverlay
import com.uniformdist.app.ui.components.LoadingOverlay
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLDecoder

/** Frame one garment in the photo and save it as a new wardrobe item. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropScreen(
    itemType: String,
    imageUri: String,
    onSaved: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: CropViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    val bitmap = remember(imageUri) {
        decodeUpright(File(URLDecoder.decode(imageUri, "UTF-8")).readBytes())
    }

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val imageRect = remember(boxSize, bitmap) {
        if (bitmap == null || boxSize == IntSize.Zero) null
        else fittedImageRect(
            boxSize.width.toFloat(), boxSize.height.toFloat(), bitmap.width, bitmap.height
        )
    }

    // Start with nearly the whole photo: it's already a picture of one garment.
    var cropRect by remember(imageRect) {
        mutableStateOf(
            imageRect?.let {
                val insetX = it.width * 0.05f
                val insetY = it.height * 0.05f
                Rect(it.left + insetX, it.top + insetY, it.right - insetX, it.bottom - insetY)
            }
        )
    }

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) onSaved()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add $itemType") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Text(
                text = if (bitmap == null) "Couldn't open this photo. Go back and try another."
                else "Drag the frame around the $itemType",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .onSizeChanged { boxSize = it }
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                        contentDescription = "Photo of the $itemType",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                cropRect?.let { rect ->
                    CropOverlay(
                        cropRect = rect,
                        onCropRectChanged = { cropRect = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Button(
                onClick = {
                    val rect = cropRect
                    if (bitmap != null && rect != null && imageRect != null) {
                        viewModel.save(
                            itemType,
                            bitmap,
                            toPixelCrop(rect, imageRect, bitmap.width, bitmap.height)
                        )
                    }
                },
                enabled = cropRect != null && !uiState.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text("Save $itemType")
            }
        }

        if (uiState.isSaving) {
            LoadingOverlay(message = "Saving...")
        }

        uiState.error?.let { error ->
            AlertDialog(
                onDismissRequest = { viewModel.clearError() },
                title = { Text("Error") },
                text = { Text(error) },
                confirmButton = {
                    TextButton(onClick = { viewModel.clearError() }) {
                        Text("OK")
                    }
                }
            )
        }
    }
}

/** Decode a photo with its EXIF rotation applied; null if it isn't readable. */
private fun decodeUpright(imageBytes: ByteArray): Bitmap? {
    val raw = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: return null
    val orientation = ExifInterface(ByteArrayInputStream(imageBytes)).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL
    )
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return raw
    }
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}
