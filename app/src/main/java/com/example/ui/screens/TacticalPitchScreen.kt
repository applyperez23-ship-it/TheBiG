package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.ui.components.ExportSaveOrShareDialog
import com.example.util.TeamCrestView
import com.example.util.TeamJerseyView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

data class PitchPosition(
    val xRatio: Float, // 0.0 (left) to 1.0 (right)
    val yRatio: Float, // 0.0 (top goal) to 1.0 (bottom goal)
    val label: String
)

private val ShieldBadgeShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, h * 0.72f)
    quadraticTo(w * 0.72f, h * 0.90f, w * 0.50f, h)
    quadraticTo(w * 0.28f, h * 0.90f, 0f, h * 0.72f)
    close()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TacticalPitchScreen(
    team: Team,
    players: List<Player>,
    defaultFormatPlayersCount: Int = 7,
    inTournament: Boolean = false,
    playerRatings: Map<Long, Int> = emptyMap(),
    teamTitlesCount: Int = 0,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val density = LocalDensity.current
    val prefs = remember { context.getSharedPreferences("thebig_prefs", Context.MODE_PRIVATE) }
    val powerSavingMode = remember { prefs.getBoolean("power_saving_mode", false) }

    val initialCount = remember(players.size, inTournament, defaultFormatPlayersCount) {
        if (inTournament) {
            defaultFormatPlayersCount.coerceIn(5, 11)
        } else {
            players.size.coerceIn(1, 11)
        }
    }

    var formationPlayerCount by remember { mutableIntStateOf(initialCount) }
    var formationSystem by remember { mutableStateOf("4-3-3") }
    val starters = remember { mutableStateListOf<Player>() }
    val bench = remember { mutableStateListOf<Player>() }

    var swapSourcePlayerId by remember { mutableStateOf<Long?>(null) }
    var playerForStatsPopup by remember { mutableStateOf<Player?>(null) }

    // Continuous 2D Ball Engine state (pauses cleanly when Power Saving Mode is enabled)
    var isBallSimulationActive by remember { mutableStateOf(!powerSavingMode) }
    val ballX = remember { Animatable(0.5f) }
    val ballY = remember { Animatable(0.86f) }
    val ballRotation = remember { Animatable(0f) }
    val trailPoints = remember { mutableStateListOf<Offset>() }
    var activeReceiverPlayerId by remember { mutableStateOf<Long?>(null) }
    var exportDialogData by remember { mutableStateOf<Triple<String, String, Bitmap?>?>(null) }

    // Drag-and-drop state on pitch
    var draggingStarterIndex by remember { mutableStateOf<Int?>(null) }
    var dragDeltaPx by remember { mutableStateOf(Offset.Zero) }
    var hoveredDropIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(players, formationPlayerCount) {
        starters.clear()
        bench.clear()

        val targetCount = formationPlayerCount.coerceIn(1, 11)
        val gk = players.firstOrNull { it.isGoalkeeper } ?: players.firstOrNull()
        val nonGk = players.filter { it.id != gk?.id }

        val activeList = mutableListOf<Player>()
        if (gk != null) activeList.add(gk)
        activeList.addAll(nonGk.take((targetCount - activeList.size).coerceAtLeast(0)))

        val benchList = players.filter { p -> activeList.none { it.id == p.id } }
        starters.addAll(activeList)
        bench.addAll(benchList)
    }

    val tacticalPositions = remember(formationPlayerCount, formationSystem) {
        calculateTacticalPositions(formationPlayerCount, formationSystem)
    }

    // Continuous random ball passing loop between GK -> defenders -> midfield -> forwards -> back
    LaunchedEffect(isBallSimulationActive, starters.size, tacticalPositions) {
        if (!isBallSimulationActive || starters.isEmpty()) {
            trailPoints.clear()
            activeReceiverPlayerId = null
            return@LaunchedEffect
        }

        var currentIndex = 0
        val startPos = tacticalPositions.getOrElse(0) { PitchPosition(0.5f, 0.86f, "POR") }
        ballX.snapTo(startPos.xRatio)
        ballY.snapTo(startPos.yRatio)
        activeReceiverPlayerId = starters.getOrNull(0)?.id

        while (isActive && isBallSimulationActive && starters.isNotEmpty()) {
            val count = starters.size.coerceAtMost(tacticalPositions.size)
            if (count <= 1) break

            // Pick a logical next pass (GK -> forward half, or random teammate != current)
            val nextIndex = if (currentIndex == 0) {
                Random.nextInt(1, count)
            } else if (Random.nextFloat() < 0.25f) {
                0
            } else {
                val candidates = (0 until count).filter { it != currentIndex }
                candidates[Random.nextInt(candidates.size)]
            }

            val targetPos = tacticalPositions.getOrElse(nextIndex) { PitchPosition(0.5f, 0.5f, "JUG") }
            val startX = ballX.value
            val startY = ballY.value
            val dist = hypot((targetPos.xRatio - startX).toDouble(), (targetPos.yRatio - startY).toDouble()).toFloat()
            val durationMs = (420 + (dist * 900f)).roundToInt().coerceIn(480, 1250)

            trailPoints.clear()
            val steps = 8
            val rotTarget = ballRotation.value + 360f + dist * 900f
            val rotJob = launch {
                ballRotation.animateTo(rotTarget, tween(durationMs, easing = LinearEasing))
            }

            val stepDelay = (durationMs / steps).toLong()
            for (s in 1..steps) {
                if (!isActive || !isBallSimulationActive) break
                trailPoints.add(Offset(ballX.value, ballY.value))
                if (trailPoints.size > 5) trailPoints.removeAt(0)
                val t = s.toFloat() / steps.toFloat()
                val eased = FastOutSlowInEasing.transform(t)
                ballX.snapTo(startX + (targetPos.xRatio - startX) * eased)
                ballY.snapTo(startY + (targetPos.yRatio - startY) * eased)
                delay(stepDelay)
            }
            rotJob.join()

            activeReceiverPlayerId = starters.getOrNull(nextIndex)?.id
            currentIndex = nextIndex
            delay(360)
        }
    }

    fun swapPlayersByIds(firstId: Long, secondId: Long) {
        if (firstId == secondId) return
        val firstInStarters = starters.indexOfFirst { it.id == firstId }
        val firstInBench = bench.indexOfFirst { it.id == firstId }
        val secondInStarters = starters.indexOfFirst { it.id == secondId }
        val secondInBench = bench.indexOfFirst { it.id == secondId }

        when {
            firstInStarters != -1 && secondInStarters != -1 -> {
                val temp = starters[firstInStarters]
                starters[firstInStarters] = starters[secondInStarters]
                starters[secondInStarters] = temp
            }
            firstInStarters != -1 && secondInBench != -1 -> {
                val pStarter = starters[firstInStarters]
                val pBench = bench[secondInBench]
                starters[firstInStarters] = pBench
                bench[secondInBench] = pStarter
            }
            firstInBench != -1 && secondInStarters != -1 -> {
                val pBench = bench[firstInBench]
                val pStarter = starters[secondInStarters]
                bench[firstInBench] = pStarter
                starters[secondInStarters] = pBench
            }
            firstInBench != -1 && secondInBench != -1 -> {
                val temp = bench[firstInBench]
                bench[firstInBench] = bench[secondInBench]
                bench[secondInBench] = temp
            }
        }
    }

    fun handlePlayerClick(player: Player) {
        val pendingSwapId = swapSourcePlayerId
        if (pendingSwapId != null) {
            if (pendingSwapId != player.id) {
                swapPlayersByIds(pendingSwapId, player.id)
            }
            swapSourcePlayerId = null
        } else {
            playerForStatsPopup = player
        }
    }

    val captain = remember(players) { players.firstOrNull { it.isCaptain } }
    val starPlayer = remember(starters.toList(), bench.toList(), playerRatings) {
        val all = starters + bench
        all.maxByOrNull { playerRatings[it.id] ?: if (it.isCaptain) 96 else (82 + it.dorsal % 14) }
            ?: captain ?: starters.firstOrNull()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Pizarra Táctica",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "${team.name} • F${starters.size.coerceAtLeast(1)}${if (formationPlayerCount == 11) " ($formationSystem)" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("tactical_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { isBallSimulationActive = !isBallSimulationActive },
                        modifier = Modifier.testTag("toggle_ball_sim_button")
                    ) {
                        Icon(
                            imageVector = if (isBallSimulationActive) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isBallSimulationActive) "Pausar Balón" else "Activar Balón 2D",
                            tint = if (isBallSimulationActive) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            val bmp = generateTacticalPitchBitmap(context, team, starters.toList(), formationPlayerCount, formationSystem)
                            exportDialogData = Triple(
                                "Pizarra Táctica • ${team.name}",
                                "${team.shortName}_pizarra_F$formationPlayerCount.png",
                                bmp
                            )
                        },
                        modifier = Modifier.testTag("share_tactical_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Compartir o Guardar Alineación")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Sketch Top Header: [Jugador ★]  [Nombre + Capitán]  [Logros]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left block: Jugador ★
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
                    modifier = Modifier
                        .weight(0.28f)
                        .clickable { starPlayer?.let { playerForStatsPopup = it } }
                        .testTag("star_player_header_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Jugador",
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                color = Color(0xFFF59E0B)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = starPlayer?.name?.split(" ")?.firstOrNull() ?: "—",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val starPct = starPlayer?.let {
                            playerRatings[it.id] ?: (86 + (it.dorsal % 13))
                        } ?: 0
                        Text(
                            text = if (starPlayer != null) "#${starPlayer.dorsal} • $starPct%" else "Sin ficha",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                // Center block: Team Name & Captain
                Column(
                    modifier = Modifier.weight(0.44f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TeamCrestView(team = team, size = 28.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = team.name,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = if (captain != null) "Capitán: ${captain.name.split(" ").firstOrNull() ?: captain.name} (#${captain.dorsal})" else "Capitán: Sin asignar",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (captain != null) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Right block: Logros
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(0.28f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Logros",
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                color = Color(0xFFF59E0B)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (teamTitlesCount > 0) "$teamTitlesCount Títulos" else "Plantilla",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "${players.size} Jugadores",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // Formation & Mode Selector (Context-aware: F5..F11 inside tournament, dynamic 1..11 outside tournament)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val modeCounts = if (inTournament) {
                        listOf(5, 7, 8, 9, 11)
                    } else {
                        val dynamicMax = players.size.coerceIn(1, 11)
                        (listOf(dynamicMax, 5, 7, 8, 9, 11)).distinct().sorted()
                    }
                    modeCounts.forEach { count ->
                        FilterChip(
                            selected = formationPlayerCount == count,
                            onClick = { formationPlayerCount = count },
                            label = {
                                Text(
                                    text = if (!inTournament && count == players.size.coerceIn(1, 11) && count !in listOf(5, 7, 8, 9, 11)) "Todo($count)" else "F$count",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 11-player (or 7/9) formation system selector
                AnimatedVisibility(visible = formationPlayerCount == 11) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("4-3-3", "4-4-2", "3-5-2", "4-2-3-1").forEach { system ->
                            FilterChip(
                                selected = formationSystem == system,
                                onClick = { formationSystem = system },
                                label = { Text(system, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Swap / Drag Instruction Bar
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (swapSourcePlayerId != null) Color(0xFFF59E0B).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (swapSourcePlayerId != null) {
                                "Selecciona otro jugador para permutar posición"
                            } else {
                                "Toca un jugador para ver ficha • Arrastra para mover"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (swapSourcePlayerId != null) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (swapSourcePlayerId != null) {
                        Text(
                            text = "Cancelar",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .clickable { swapSourcePlayerId = null }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // PITCH + SIDE BENCH ROW (per sketch: pitch on left/main, bench column cleanly on right side)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                // GREEN PITCH CANVAS + INTERACTIVE BADGES
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(0.66f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF15803D))
                        .border(2.5.dp, Color(0xFFF59E0B).copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                ) {
                    // Pitch grass stripes & regulation lines
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val bands = 8
                        val bandH = h / bands
                        for (i in 0 until bands) {
                            if (i % 2 == 0) {
                                drawRect(
                                    color = Color(0xFF166534).copy(alpha = 0.36f),
                                    topLeft = Offset(0f, i * bandH),
                                    size = Size(w, bandH)
                                )
                            }
                        }

                        val lineColor = Color.White.copy(alpha = 0.82f)
                        val stroke = Stroke(width = 2.4.dp.toPx())
                        val margin = 16.dp.toPx()

                        // Outer boundary
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(margin, margin),
                            size = Size(w - 2 * margin, h - 2 * margin),
                            style = stroke
                        )

                        // Halfway line & center circle
                        val midY = h / 2f
                        drawLine(lineColor, Offset(margin, midY), Offset(w - margin, midY), strokeWidth = stroke.width)
                        drawCircle(lineColor, radius = 42.dp.toPx(), center = Offset(w / 2f, midY), style = stroke)
                        drawCircle(lineColor, radius = 3.5.dp.toPx(), center = Offset(w / 2f, midY))

                        // Top & Bottom penalty areas + semi-circle arcs
                        val boxW = w * 0.54f
                        val boxH = h * 0.15f
                        val boxLeft = (w - boxW) / 2f
                        drawRect(lineColor, Offset(boxLeft, margin), Size(boxW, boxH), style = stroke)
                        drawRect(lineColor, Offset(boxLeft, h - margin - boxH), Size(boxW, boxH), style = stroke)

                        val goalBoxW = w * 0.28f
                        val goalBoxH = h * 0.06f
                        val goalBoxLeft = (w - goalBoxW) / 2f
                        drawRect(lineColor, Offset(goalBoxLeft, margin), Size(goalBoxW, goalBoxH), style = stroke)
                        drawRect(lineColor, Offset(goalBoxLeft, h - margin - goalBoxH), Size(goalBoxW, goalBoxH), style = stroke)

                        // Goals outside touchline
                        val netW = w * 0.26f
                        val netH = 10.dp.toPx()
                        drawRect(Color.White.copy(alpha = 0.55f), Offset((w - netW) / 2f, margin - netH), Size(netW, netH), style = stroke)
                        drawRect(Color.White.copy(alpha = 0.55f), Offset((w - netW) / 2f, h - margin), Size(netW, netH), style = stroke)
                    }

                    // Player Shield Badges & Ball
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val pitchWidthPx = with(density) { maxWidth.toPx() }
                        val pitchHeightPx = with(density) { maxHeight.toPx() }
                        val cardW = if (starters.size >= 10) 56.dp else 62.dp
                        val cardH = if (starters.size >= 10) 64.dp else 70.dp
                        val cardWPx = with(density) { cardW.toPx() }
                        val cardHPx = with(density) { cardH.toPx() }

                        // 2D Moving Ball + Estela Trail
                        if (isBallSimulationActive) {
                            trailPoints.forEachIndexed { tIdx, pt ->
                                val alpha = ((tIdx + 1).toFloat() / trailPoints.size.coerceAtLeast(1)) * 0.42f
                                val trailSize = (8 + tIdx * 2).dp
                                val halfTrailPx = with(density) { (trailSize / 2).toPx() }
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                (pitchWidthPx * pt.x - halfTrailPx).roundToInt(),
                                                (pitchHeightPx * pt.y - halfTrailPx).roundToInt()
                                            )
                                        }
                                        .size(trailSize)
                                        .background(Color.White.copy(alpha = alpha), CircleShape)
                                )
                            }

                            val ballRadiusPx = with(density) { 10.dp.toPx() }
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (pitchWidthPx * ballX.value - ballRadiusPx).roundToInt(),
                                            (pitchHeightPx * ballY.value - ballRadiusPx).roundToInt()
                                        )
                                    }
                                    .size(20.dp)
                                    .zIndex(5f)
                                    .rotate(ballRotation.value)
                                    .background(Color.White, CircleShape)
                                    .border(1.2.dp, Color(0xFF0F172A), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.SportsSoccer,
                                    contentDescription = null,
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        // Render each Starter Card on the pitch
                        starters.forEachIndexed { index, player ->
                            val pos = tacticalPositions.getOrElse(index) { PitchPosition(0.5f, 0.5f, "JUG") }
                            val isSelectedForSwap = player.id == swapSourcePlayerId
                            val isDragging = draggingStarterIndex == index
                            val isHoveredDrop = hoveredDropIndex == index && draggingStarterIndex != null && draggingStarterIndex != index
                            val isReceiving = isBallSimulationActive && player.id == activeReceiverPlayerId

                            val animatedScale by animateFloatAsState(
                                targetValue = when {
                                    isDragging -> 1.15f
                                    isHoveredDrop -> 1.12f
                                    isReceiving -> 1.09f
                                    else -> 1f
                                },
                                animationSpec = spring(dampingRatio = 0.6f),
                                label = "player_scale"
                            )

                            val baseX = pitchWidthPx * pos.xRatio - cardWPx / 2f
                            val baseY = pitchHeightPx * pos.yRatio - cardHPx / 2f
                            val finalX = (baseX + if (isDragging) dragDeltaPx.x else 0f)
                                .coerceIn(4f, (pitchWidthPx - cardWPx - 4f).coerceAtLeast(4f))
                            val finalY = (baseY + if (isDragging) dragDeltaPx.y else 0f)
                                .coerceIn(4f, (pitchHeightPx - cardHPx - 4f).coerceAtLeast(4f))

                            val ratingPct = playerRatings[player.id] ?: (84 + ((player.dorsal * 3) % 15))

                            PitchPlayerShieldCard(
                                player = player,
                                team = team,
                                isGoalkeeper = player.isGoalkeeper || index == 0,
                                ratingPct = ratingPct,
                                isHighlighted = isSelectedForSwap || isHoveredDrop,
                                modifier = Modifier
                                    .offset { IntOffset(finalX.roundToInt(), finalY.roundToInt()) }
                                    .size(width = cardW, height = cardH)
                                    .zIndex(if (isDragging) 10f else 2f)
                                    .scale(animatedScale)
                                    .pointerInput(player.id, starters.size) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingStarterIndex = index
                                                dragDeltaPx = Offset.Zero
                                                hoveredDropIndex = null
                                            },
                                            onDragEnd = {
                                                val dropIdx = hoveredDropIndex
                                                if (dropIdx != null && dropIdx != index && dropIdx in starters.indices) {
                                                    val temp = starters[index]
                                                    starters[index] = starters[dropIdx]
                                                    starters[dropIdx] = temp
                                                }
                                                draggingStarterIndex = null
                                                dragDeltaPx = Offset.Zero
                                                hoveredDropIndex = null
                                            },
                                            onDragCancel = {
                                                draggingStarterIndex = null
                                                dragDeltaPx = Offset.Zero
                                                hoveredDropIndex = null
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragDeltaPx += dragAmount
                                                val draggedCenter = Offset(
                                                    baseX + dragDeltaPx.x + cardWPx / 2f,
                                                    baseY + dragDeltaPx.y + cardHPx / 2f
                                                )
                                                var closestIdx: Int? = null
                                                var bestDist = cardWPx * 1.15f
                                                for (targetIdx in starters.indices) {
                                                    if (targetIdx == index) continue
                                                    val tPos = tacticalPositions.getOrElse(targetIdx) { continue }
                                                    val tCenter = Offset(pitchWidthPx * tPos.xRatio, pitchHeightPx * tPos.yRatio)
                                                    val d = hypot(draggedCenter.x - tCenter.x, draggedCenter.y - tCenter.y)
                                                    if (d < bestDist) {
                                                        bestDist = d
                                                        closestIdx = targetIdx
                                                    }
                                                }
                                                hoveredDropIndex = closestIdx
                                            }
                                        )
                                    }
                                    .clickable { handlePlayerClick(player) }
                                    .testTag("pitch_player_${player.id}")
                            )
                        }
                    }
                }

                // SINGLE COMPACT SIDE BENCH COLUMN (right edge outside pitch, never overlaps pitch)
                if (bench.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .width(72.dp)
                            .height(340.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "BANCA (${bench.size})",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFF59E0B),
                                textAlign = TextAlign.Center
                            )

                            bench.forEach { bPlayer ->
                                val isSel = bPlayer.id == swapSourcePlayerId
                                val ratingPct = playerRatings[bPlayer.id] ?: (82 + ((bPlayer.dorsal * 3) % 15))
                                PitchPlayerShieldCard(
                                    player = bPlayer,
                                    team = team,
                                    isGoalkeeper = bPlayer.isGoalkeeper,
                                    ratingPct = ratingPct,
                                    isHighlighted = isSel,
                                    modifier = Modifier
                                        .size(width = 58.dp, height = 64.dp)
                                        .clickable { handlePlayerClick(bPlayer) }
                                        .testTag("bench_player_${bPlayer.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Share / Save Action Button
            Button(
                onClick = {
                    val bmp = generateTacticalPitchBitmap(context, team, starters.toList(), formationPlayerCount, formationSystem)
                    exportDialogData = Triple(
                        "Pizarra Táctica",
                        "${team.shortName}_pizarra_F$formationPlayerCount.png",
                        bmp
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_tactical_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Compartir / Guardar Pizarra HD", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        exportDialogData?.let { (title, filename, bmp) ->
            ExportSaveOrShareDialog(
                title = title,
                fileName = filename,
                bitmap = bmp,
                onDismiss = { exportDialogData = null }
            )
        }

        playerForStatsPopup?.let { p ->
            val ratingPct = playerRatings[p.id] ?: (84 + ((p.dorsal * 3) % 15))
            PlayerStatsPopupDialog(
                player = p,
                team = team,
                isStarter = starters.any { it.id == p.id },
                ratingPct = ratingPct,
                onDismiss = { playerForStatsPopup = null },
                onSwap = {
                    swapSourcePlayerId = p.id
                    playerForStatsPopup = null
                }
            )
        }
    }
}

@Composable
private fun PitchPlayerShieldCard(
    player: Player,
    team: Team,
    isGoalkeeper: Boolean,
    ratingPct: Int,
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val firstName = remember(player.name) {
        player.name.trim().split(" ").firstOrNull().orEmpty().ifBlank { player.name }
    }

    Surface(
        modifier = modifier.clip(ShieldBadgeShape),
        shape = ShieldBadgeShape,
        color = if (isHighlighted) Color(0xFFF59E0B) else Color(0xFF0F172A).copy(alpha = 0.92f),
        border = BorderStroke(
            width = if (isHighlighted) 2.dp else 1.2.dp,
            color = if (isHighlighted) Color.White else Color(0xFFF59E0B)
        ),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: #Dorsal (left) + Photo or Jersey (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#${player.dorsal}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isHighlighted) Color.Black else Color(0xFFF59E0B),
                    maxLines = 1
                )

                if (!player.photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(player.photoUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = player.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(5.dp))
                    )
                } else {
                    TeamJerseyView(
                        team = team,
                        isGoalkeeper = isGoalkeeper,
                        dorsal = player.dorsal,
                        size = 24.dp
                    )
                }
            }

            // Bottom: Name & % Rating inside shield tip
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 3.dp)
            ) {
                Text(
                    text = firstName,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isHighlighted) Color.Black else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 9.sp
                )
                Text(
                    text = "$ratingPct%",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isHighlighted) Color.Black else Color(0xFFF59E0B),
                    lineHeight = 9.sp
                )
            }
        }
    }
}

/**
 * Calculates balanced soccer pitch coordinates (xRatio 0..1, yRatio 0..1) based on player count and formation system.
 */
fun calculateTacticalPositions(playerCount: Int, formationSystem: String = "4-3-3"): List<PitchPosition> {
    return when (playerCount) {
        1 -> listOf(PitchPosition(0.5f, 0.86f, "POR"))
        2 -> listOf(PitchPosition(0.5f, 0.86f, "POR"), PitchPosition(0.5f, 0.34f, "DEL"))
        3 -> listOf(
            PitchPosition(0.5f, 0.86f, "POR"),
            PitchPosition(0.5f, 0.56f, "MED"),
            PitchPosition(0.5f, 0.24f, "DEL")
        )
        4 -> listOf(
            PitchPosition(0.5f, 0.86f, "POR"),
            PitchPosition(0.30f, 0.62f, "DEF"),
            PitchPosition(0.70f, 0.62f, "DEF"),
            PitchPosition(0.5f, 0.26f, "DEL")
        )
        5 -> listOf(
            PitchPosition(0.5f, 0.87f, "POR"),
            PitchPosition(0.28f, 0.66f, "DEF"),
            PitchPosition(0.72f, 0.66f, "DEF"),
            PitchPosition(0.5f, 0.44f, "MED"),
            PitchPosition(0.5f, 0.20f, "DEL")
        )
        6 -> listOf(
            PitchPosition(0.5f, 0.87f, "POR"),
            PitchPosition(0.28f, 0.68f, "DEF"),
            PitchPosition(0.72f, 0.68f, "DEF"),
            PitchPosition(0.30f, 0.44f, "MED"),
            PitchPosition(0.70f, 0.44f, "MED"),
            PitchPosition(0.5f, 0.20f, "DEL")
        )
        7 -> listOf(
            PitchPosition(0.5f, 0.87f, "POR"),
            PitchPosition(0.25f, 0.69f, "LI"),
            PitchPosition(0.75f, 0.69f, "LD"),
            PitchPosition(0.30f, 0.46f, "MC"),
            PitchPosition(0.70f, 0.46f, "MC"),
            PitchPosition(0.32f, 0.20f, "DEL"),
            PitchPosition(0.68f, 0.20f, "DEL")
        )
        8 -> listOf(
            PitchPosition(0.5f, 0.87f, "POR"),
            PitchPosition(0.22f, 0.69f, "LI"),
            PitchPosition(0.5f, 0.71f, "DFC"),
            PitchPosition(0.78f, 0.69f, "LD"),
            PitchPosition(0.32f, 0.46f, "MC"),
            PitchPosition(0.68f, 0.46f, "MC"),
            PitchPosition(0.34f, 0.20f, "DEL"),
            PitchPosition(0.66f, 0.20f, "DEL")
        )
        9 -> listOf(
            PitchPosition(0.5f, 0.87f, "POR"),
            PitchPosition(0.20f, 0.70f, "LI"),
            PitchPosition(0.5f, 0.72f, "DFC"),
            PitchPosition(0.80f, 0.70f, "LD"),
            PitchPosition(0.22f, 0.46f, "MI"),
            PitchPosition(0.5f, 0.48f, "MC"),
            PitchPosition(0.78f, 0.46f, "MD"),
            PitchPosition(0.35f, 0.20f, "DEL"),
            PitchPosition(0.65f, 0.20f, "DEL")
        )
        10 -> listOf(
            PitchPosition(0.5f, 0.88f, "POR"),
            PitchPosition(0.18f, 0.71f, "LI"),
            PitchPosition(0.5f, 0.73f, "DFC"),
            PitchPosition(0.82f, 0.71f, "LD"),
            PitchPosition(0.20f, 0.49f, "MI"),
            PitchPosition(0.5f, 0.51f, "MC"),
            PitchPosition(0.80f, 0.49f, "MD"),
            PitchPosition(0.22f, 0.23f, "EI"),
            PitchPosition(0.5f, 0.18f, "DC"),
            PitchPosition(0.78f, 0.23f, "ED")
        )
        11 -> when (formationSystem) {
            "4-4-2" -> listOf(
                PitchPosition(0.5f, 0.89f, "POR"),
                PitchPosition(0.16f, 0.72f, "LI"),
                PitchPosition(0.38f, 0.74f, "DFC"),
                PitchPosition(0.62f, 0.74f, "DFC"),
                PitchPosition(0.84f, 0.72f, "LD"),
                PitchPosition(0.16f, 0.48f, "MI"),
                PitchPosition(0.39f, 0.50f, "MC"),
                PitchPosition(0.61f, 0.50f, "MC"),
                PitchPosition(0.84f, 0.48f, "MD"),
                PitchPosition(0.35f, 0.21f, "DC"),
                PitchPosition(0.65f, 0.21f, "DC")
            )
            "3-5-2" -> listOf(
                PitchPosition(0.5f, 0.89f, "POR"),
                PitchPosition(0.24f, 0.73f, "DFC"),
                PitchPosition(0.5f, 0.75f, "DFC"),
                PitchPosition(0.76f, 0.73f, "DFC"),
                PitchPosition(0.14f, 0.49f, "CI"),
                PitchPosition(0.35f, 0.53f, "MC"),
                PitchPosition(0.5f, 0.42f, "MCO"),
                PitchPosition(0.65f, 0.53f, "MC"),
                PitchPosition(0.86f, 0.49f, "CD"),
                PitchPosition(0.35f, 0.20f, "DC"),
                PitchPosition(0.65f, 0.20f, "DC")
            )
            "4-2-3-1" -> listOf(
                PitchPosition(0.5f, 0.89f, "POR"),
                PitchPosition(0.16f, 0.73f, "LI"),
                PitchPosition(0.38f, 0.75f, "DFC"),
                PitchPosition(0.62f, 0.75f, "DFC"),
                PitchPosition(0.84f, 0.73f, "LD"),
                PitchPosition(0.36f, 0.56f, "MCD"),
                PitchPosition(0.64f, 0.56f, "MCD"),
                PitchPosition(0.20f, 0.36f, "EI"),
                PitchPosition(0.5f, 0.38f, "MCO"),
                PitchPosition(0.80f, 0.36f, "ED"),
                PitchPosition(0.5f, 0.17f, "DC")
            )
            else -> listOf(
                PitchPosition(0.5f, 0.89f, "POR"),
                PitchPosition(0.16f, 0.73f, "LI"),
                PitchPosition(0.38f, 0.75f, "DFC"),
                PitchPosition(0.62f, 0.75f, "DFC"),
                PitchPosition(0.84f, 0.73f, "LD"),
                PitchPosition(0.22f, 0.50f, "MC"),
                PitchPosition(0.5f, 0.52f, "MCD"),
                PitchPosition(0.78f, 0.50f, "MC"),
                PitchPosition(0.20f, 0.22f, "EI"),
                PitchPosition(0.5f, 0.18f, "DC"),
                PitchPosition(0.80f, 0.22f, "ED")
            )
        }
        else -> calculateTacticalPositions(playerCount.coerceIn(1, 11), formationSystem)
    }
}

/**
 * Generates an HD 1080x1080 tactical pitch card with team branding, field lines, and starters.
 */
fun generateTacticalPitchBitmap(
    context: Context,
    team: Team,
    starters: List<Player>,
    playerCount: Int,
    formationSystem: String = "4-3-3"
): Bitmap {
    val size = 1080
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0F172A")
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = AndroidColor.parseColor("#F59E0B")
    paint.textSize = 28f
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    canvas.drawText("TheBiG • PIZARRA TÁCTICA", 60f, 70f, paint)

    paint.color = AndroidColor.WHITE
    paint.textSize = 38f
    val label = if (playerCount == 11) "${team.name.uppercase()} ($formationSystem)" else "${team.name.uppercase()} (F$playerCount)"
    canvas.drawText(label, 60f, 120f, paint)

    val pitchRect = RectF(60f, 160f, 1020f, 960f)
    val grassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#15803D")
    }
    canvas.drawRoundRect(pitchRect, 24f, 24f, grassPaint)

    val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#166534")
    }
    val bandH = pitchRect.height() / 8f
    for (i in 0 until 8) {
        if (i % 2 == 0) {
            canvas.drawRect(pitchRect.left, pitchRect.top + (i * bandH), pitchRect.right, pitchRect.top + ((i + 1) * bandH), stripePaint)
        }
    }

    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    canvas.drawRoundRect(pitchRect, 24f, 24f, linePaint)

    val midY = pitchRect.centerY()
    canvas.drawLine(pitchRect.left, midY, pitchRect.right, midY, linePaint)
    canvas.drawCircle(pitchRect.centerX(), midY, 110f, linePaint)

    val boxW = pitchRect.width() * 0.46f
    val boxH = pitchRect.height() * 0.16f
    val boxLeft = pitchRect.centerX() - (boxW / 2f)
    canvas.drawRect(boxLeft, pitchRect.top, boxLeft + boxW, pitchRect.top + boxH, linePaint)
    canvas.drawRect(boxLeft, pitchRect.bottom - boxH, boxLeft + boxW, pitchRect.bottom, linePaint)

    val positions = calculateTacticalPositions(playerCount, formationSystem)
    paint.style = Paint.Style.FILL
    paint.textAlign = Paint.Align.CENTER

    starters.take(playerCount).forEachIndexed { index, player ->
        val pos = positions.getOrElse(index) { PitchPosition(0.5f, 0.5f, "JUG") }
        val cx = pitchRect.left + (pitchRect.width() * pos.xRatio)
        val cy = pitchRect.top + (pitchRect.height() * pos.yRatio)

        paint.color = if (player.isGoalkeeper || index == 0) AndroidColor.parseColor("#10B981") else AndroidColor.parseColor("#F59E0B")
        canvas.drawCircle(cx, cy, 32f, paint)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawCircle(cx, cy, 32f, border)

        paint.color = AndroidColor.parseColor("#0F172A")
        paint.textSize = 24f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("${player.dorsal}", cx, cy + 8f, paint)

        paint.color = AndroidColor.WHITE
        paint.textSize = 20f
        val shortName = player.name.split(" ").firstOrNull() ?: player.name
        canvas.drawText(shortName, cx, cy + 54f, paint)
    }

    paint.color = AndroidColor.parseColor("#64748B")
    paint.textSize = 22f
    paint.textAlign = Paint.Align.CENTER
    canvas.drawText("TheBiG • Plataforma Oficial", 540f, 1020f, paint)

    return bitmap
}

@Composable
fun PlayerStatsPopupDialog(
    player: Player,
    team: Team,
    isStarter: Boolean,
    ratingPct: Int = 85 + (player.dorsal % 14),
    onDismiss: () -> Unit,
    onSwap: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!player.photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(player.photoUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = player.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, Color(0xFFF59E0B), CircleShape)
                    )
                } else {
                    TeamJerseyView(
                        team = team,
                        isGoalkeeper = player.isGoalkeeper,
                        dorsal = player.dorsal,
                        size = 44.dp
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(player.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        text = "Dorsal #${player.dorsal} • ${team.name} • $ratingPct%",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Condición:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (isStarter) "TITULAR (EN CANCHA)" else "SUPLENTE (EN BANCA)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (isStarter) Color(0xFF10B981) else Color(0xFFF59E0B)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Posición / Rol:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = when {
                                    player.isGoalkeeper -> "Arquero Oficial [POR]"
                                    player.isCaptain -> "Capitán del Club (C)"
                                    else -> "Jugador de Campo"
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Rendimiento:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "$ratingPct%",
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                color = Color(0xFFF59E0B)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Estado de Cuota:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (player.feePaid) "PAGADO ✓" else "PENDIENTE",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (player.feePaid) Color(0xFF10B981) else Color(0xFFEF4444)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSwap,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("popup_swap_player_button")
            ) {
                Text("Permutar Posición")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                Text("Cerrar")
            }
        }
    )
}
