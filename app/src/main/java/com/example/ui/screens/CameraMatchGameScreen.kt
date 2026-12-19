package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.util.BallGoalTracker
import com.example.util.GoalLineSegment
import com.example.util.GoalSide
import com.example.util.Point2D
import com.example.util.RefereeAudioManager
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Experimental Camera Match Game (strictly ephemeral friendlies OUTSIDE official tournaments).
 * Features:
 * - Pre-match setup: teams, duration, 1x default / 0.5x ultra-wide probe if supported
 * - Tripod warning & real-time ambient luminance indicator
 * - Interactive 2-line goal calibration (tap 2 points per goal) + ball luminance target lock
 * - CameraX ImageAnalysis centroid tracker + BallGoalTracker (short occlusion prediction & cooldown)
 * - RefereeAudioManager whistles + ~1.5s crowd celebration fade-out
 */
@Composable
fun CameraMatchGameDialog(
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    // Check hardware support for ultra-wide 0.5x lens zoom
    var supportsUltraWide by remember { mutableStateOf(false) }
    var useUltraWide by remember { mutableStateOf(false) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(Unit) {
        try {
            val cm = context.getSystemService(CameraManager::class.java)
            cm?.cameraIdList?.forEach { id ->
                val chars = cm.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    val minZoom = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.lower ?: 1f
                    } else 1f
                    if (minZoom <= 0.7f) supportsUltraWide = true
                }
            }
        } catch (_: Exception) {
        }
    }

    var stage by remember { mutableStateOf("SETUP") } // SETUP, CALIBRATE_LEFT, CALIBRATE_RIGHT, PLAYING
    var homeName by remember { mutableStateOf("Equipo A") }
    var awayName by remember { mutableStateOf("Equipo B") }
    var durationMinutes by remember { mutableIntStateOf(10) }

    var leftPts by remember { mutableStateOf<List<Point2D>>(emptyList()) }
    var rightPts by remember { mutableStateOf<List<Point2D>>(emptyList()) }
    var targetLuma by remember { mutableIntStateOf(215) } // bright ball target default
    var avgLuminance by remember { mutableFloatStateOf(128f) }
    var ballEstimate by remember { mutableStateOf<Point2D?>(null) }

    var homeScore by remember { mutableIntStateOf(0) }
    var awayScore by remember { mutableIntStateOf(0) }
    var secondsLeft by remember { mutableIntStateOf(durationMinutes * 60) }
    var lastGoalBanner by remember { mutableStateOf<String?>(null) }
    var isRunning by remember { mutableStateOf(false) }

    val tracker = remember { BallGoalTracker(goalCooldownMs = 3500L, maxPredictionFrames = 5) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(isRunning, secondsLeft) {
        if (isRunning && secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
            if (secondsLeft == 0) {
                isRunning = false
                RefereeAudioManager.playEndPeriodWhistle()
                lastGoalBanner = "FINAL DEL AMISTOSO"
            }
        }
    }

    LaunchedEffect(lastGoalBanner) {
        if (lastGoalBanner != null && lastGoalBanner != "FINAL DEL AMISTOSO") {
            delay(2200L)
            lastGoalBanner = null
        }
    }

    LaunchedEffect(useUltraWide, activeCamera) {
        val cam = activeCamera ?: return@LaunchedEffect
        val minZ = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
        cam.cameraControl.setZoomRatio(if (useUltraWide && supportsUltraWide) minZ else 1f)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0B1120)
        ) {
            if (!hasCameraPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Juego con Cámara (Experimental)", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Amistoso efímero (no se guarda como torneo). Coloca el teléfono en un trípode firme.",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Permitir Cámara", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                        Text("Volver", color = Color.White)
                    }
                }
            } else if (stage == "SETUP") {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Juego con Cámara • Amistoso", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = Color.White)
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF78350F).copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFF59E0B))
                            Text(
                                "Solo para partidos amistosos fuera de torneos. Fija el móvil en un trípode con buena luz.",
                                color = Color(0xFFFEF3C7),
                                fontSize = 11.sp
                            )
                        }
                    }

                    OutlinedTextField(
                        value = homeName,
                        onValueChange = { homeName = it },
                        label = { Text("Equipo Local") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = awayName,
                        onValueChange = { awayName = it },
                        label = { Text("Equipo Visitante") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Duración (minutos):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 20).forEach { mins ->
                            FilterChip(
                                selected = durationMinutes == mins,
                                onClick = {
                                    durationMinutes = mins
                                    secondsLeft = mins * 60
                                },
                                label = { Text("${mins}m") }
                            )
                        }
                    }

                    Text("Lente de cámara:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useUltraWide,
                            onClick = { useUltraWide = false },
                            label = { Text("1x Estándar") }
                        )
                        if (supportsUltraWide) {
                            FilterChip(
                                selected = useUltraWide,
                                onClick = { useUltraWide = true },
                                label = { Text("0.5x Ultra Angular") }
                            )
                        } else {
                            Text("0.5x no disponible en este equipo", color = Color(0xFF94A3B8), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            leftPts = emptyList()
                            rightPts = emptyList()
                            tracker.reset()
                            homeScore = 0
                            awayScore = 0
                            secondsLeft = durationMinutes * 60
                            stage = "CALIBRATE_LEFT"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("start_camera_calibration_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Text("Ir a Calibrar Porterías", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    }
                }
            } else {
                // LIVE CAMERA + CALIBRATION + COMPACT HUD
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val future = ProcessCameraProvider.getInstance(ctx)
                            future.addListener({
                                try {
                                    val provider = future.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analyzer = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analyzer.setAnalyzer(analysisExecutor) { image ->
                                        try {
                                            val plane = image.planes.firstOrNull() ?: return@setAnalyzer
                                            val buf = plane.buffer
                                            val w = image.width
                                            val h = image.height
                                            val rowStride = plane.rowStride
                                            var sumLuma = 0L
                                            var count = 0
                                            var brightX = 0L
                                            var brightY = 0L
                                            var brightCount = 0

                                            val step = 8
                                            var y = 0
                                            while (y < h) {
                                                var x = 0
                                                while (x < w) {
                                                    val idx = y * rowStride + x
                                                    if (idx < buf.limit()) {
                                                        val luma = buf.get(idx).toInt() and 0xFF
                                                        sumLuma += luma
                                                        count++
                                                        if (abs(luma - targetLuma) < 28 && luma > 165) {
                                                            brightX += x
                                                            brightY += y
                                                            brightCount++
                                                        }
                                                    }
                                                    x += step
                                                }
                                                y += step
                                            }
                                            if (count > 0) avgLuminance = sumLuma.toFloat() / count
                                            val observed = if (brightCount in 3..450) {
                                                Point2D(
                                                    x = (brightX.toFloat() / brightCount) / w.toFloat(),
                                                    y = (brightY.toFloat() / brightCount) / h.toFloat()
                                                )
                                            } else null

                                            if (stage == "PLAYING" && isRunning) {
                                                val side = tracker.update(observed, System.currentTimeMillis())
                                                ballEstimate = tracker.getCurrentEstimate()
                                                if (side == GoalSide.LEFT) {
                                                    awayScore++
                                                    lastGoalBanner = "⚽ ¡GOL DE ${awayName.uppercase()}!"
                                                    RefereeAudioManager.playGoalCelebration()
                                                } else if (side == GoalSide.RIGHT) {
                                                    homeScore++
                                                    lastGoalBanner = "⚽ ¡GOL DE ${homeName.uppercase()}!"
                                                    RefereeAudioManager.playGoalCelebration()
                                                }
                                            } else {
                                                ballEstimate = observed
                                            }
                                        } finally {
                                            image.close()
                                        }
                                    }
                                    provider.unbindAll()
                                    val cam = provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        analyzer
                                    )
                                    activeCamera = cam
                                } catch (_: Exception) {
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )

                    // Overlay for tapping goal-line endpoints & rendering live tracking
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(stage) {
                                detectTapGestures { offset ->
                                    val norm = Point2D(
                                        x = (offset.x / size.width).coerceIn(0f, 1f),
                                        y = (offset.y / size.height).coerceIn(0f, 1f)
                                    )
                                    if (stage == "CALIBRATE_LEFT") {
                                        val next = (leftPts + norm).takeLast(2)
                                        leftPts = next
                                        if (next.size == 2) {
                                            tracker.leftGoalLine = GoalLineSegment(next[0], next[1])
                                            stage = "CALIBRATE_RIGHT"
                                        }
                                    } else if (stage == "CALIBRATE_RIGHT") {
                                        val next = (rightPts + norm).takeLast(2)
                                        rightPts = next
                                        if (next.size == 2) {
                                            tracker.rightGoalLine = GoalLineSegment(next[0], next[1])
                                            stage = "PLAYING"
                                        }
                                    }
                                }
                            }
                    ) {
                        if (leftPts.size == 2) {
                            drawLine(
                                color = Color(0xFF10B981),
                                start = Offset(leftPts[0].x * size.width, leftPts[0].y * size.height),
                                end = Offset(leftPts[1].x * size.width, leftPts[1].y * size.height),
                                strokeWidth = 8f
                            )
                        }
                        if (rightPts.size == 2) {
                            drawLine(
                                color = Color(0xFF38BDF8),
                                start = Offset(rightPts[0].x * size.width, rightPts[0].y * size.height),
                                end = Offset(rightPts[1].x * size.width, rightPts[1].y * size.height),
                                strokeWidth = 8f
                            )
                        }
                        ballEstimate?.let { bp ->
                            drawCircle(
                                color = Color(0xFFF59E0B),
                                radius = 22f,
                                center = Offset(bp.x * size.width, bp.y * size.height)
                            )
                        }
                    }

                    // Compact top HUD
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val mm = secondsLeft / 60
                        val ss = secondsLeft % 60
                        Text(
                            text = "${homeName.take(8)} $homeScore - $awayScore ${awayName.take(8)}",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp
                        )
                        Text(
                            text = String.format("%02d:%02d", mm, ss),
                            color = Color(0xFFF59E0B),
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        )
                        val lightColor = if (avgLuminance < 65f) Color(0xFFEF4444) else Color(0xFF10B981)
                        Text(
                            text = if (avgLuminance < 65f) "Luz baja" else "Luz OK",
                            color = lightColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Salir", tint = Color.White)
                        }
                    }

                    lastGoalBanner?.let { banner ->
                        Surface(
                            color = Color(0xFFF59E0B),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Text(
                                text = banner,
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                            )
                        }
                    }

                    // Bottom control strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(12.dp)
                            .align(Alignment.BottomCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (stage) {
                                "CALIBRATE_LEFT" -> "Toca 2 puntos: Portería IZQUIERDA (${leftPts.size}/2)"
                                "CALIBRATE_RIGHT" -> "Toca 2 puntos: Portería DERECHA (${rightPts.size}/2)"
                                else -> if (isRunning) "Detección activa" else "Listo para iniciar"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (stage == "PLAYING") {
                            IconButton(onClick = {
                                stage = "CALIBRATE_LEFT"
                                leftPts = emptyList()
                                rightPts = emptyList()
                                isRunning = false
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Recalibrar", tint = Color.White)
                            }
                            Button(
                                onClick = {
                                    isRunning = !isRunning
                                    if (isRunning) RefereeAudioManager.playKickoffWhistle()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) Color(0xFFEF4444) else Color(0xFF10B981)
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isRunning) "Pausar" else "Iniciar", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
