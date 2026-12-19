package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.BitmapAssetCache

data class ImageCropParams(
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val rotationDeg: Float = 0f
)

@Composable
fun ImageCropRotateDialog(
    sourceUri: Uri,
    title: String = "Ajustar Imagen",
    subDir: String = "player_photos",
    prefix: String = "cropped",
    initialParams: ImageCropParams = ImageCropParams(),
    circularGuide: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmed: (savedUri: String, params: ImageCropParams) -> Unit
) {
    val context = LocalContext.current
    val previewBitmap = remember(sourceUri) {
        BitmapAssetCache.decodeSampledWithExif(context, sourceUri.toString(), maxDimPx = 640)
    }

    var zoom by remember { mutableFloatStateOf(initialParams.zoom.coerceIn(0.6f, 3.5f)) }
    var offsetX by remember { mutableFloatStateOf(initialParams.offsetX) }
    var offsetY by remember { mutableFloatStateOf(initialParams.offsetY) }
    var rotation by remember { mutableFloatStateOf(initialParams.rotationDeg) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(12.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            "Pellizca, arrastra o usa los controles para encuadrar",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar editor")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0F172A))
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, gestureZoom, gestureRotate ->
                                zoom = (zoom * gestureZoom).coerceIn(0.6f, 3.5f)
                                offsetX = (offsetX + pan.x / size.width).coerceIn(-0.8f, 0.8f)
                                offsetY = (offsetY + pan.y / size.height).coerceIn(-0.8f, 0.8f)
                                rotation = (rotation + gestureRotate) % 360f
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Vista previa para recorte",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = offsetX * size.width
                                    translationY = offsetY * size.height
                                    rotationZ = rotation
                                }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.86f)
                            .border(
                                width = 2.dp,
                                color = Color(0xFFF59E0B),
                                shape = if (circularGuide) CircleShape else RoundedCornerShape(16.dp)
                            )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Zoom", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        valueRange = 0.6f..3.5f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(zoom * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { rotation = (rotation - 90f) % 360f }) {
                        Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Girar izquierda")
                    }
                    IconButton(onClick = { rotation = (rotation + 90f) % 360f }) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Girar derecha")
                    }
                    OutlinedButton(
                        onClick = {
                            zoom = 1f
                            offsetX = 0f
                            offsetY = 0f
                            rotation = 0f
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Centrar", fontSize = 12.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            val saved = BitmapAssetCache.copyUriWithExifToInternal(
                                context = context,
                                uri = sourceUri,
                                subDir = subDir,
                                prefix = prefix,
                                maxDimPx = 512,
                                cropZoom = zoom,
                                cropOffsetX = offsetX,
                                cropOffsetY = offsetY,
                                cropRotation = rotation
                            )
                            if (saved != null) {
                                previewBitmap?.recycle()
                                onConfirmed(saved, ImageCropParams(zoom, offsetX, offsetY, rotation))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("confirm_crop_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Guardar")
                    }
                }
            }
        }
    }
}
