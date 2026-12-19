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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.example.TheBiGApp
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.ui.components.ExportSaveOrShareDialog
import com.example.util.TeamCrestView
import com.example.util.TeamJerseyView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class PitchPosition(
    val xRatio: Float, // 0.0 (left) to 1.0 (right)
    val yRatio: Float, // 0.0 (top goal) to 1.0 (bottom goal)
    val label: String
)

private fun evalQuadBezier(p0: Offset, ctrl: Offset, p1: Offset, t: Float): Offset {
    val u = 1f - t
    return Offset(
        x = u * u * p0.x + 2f * u * t * ctrl.x + t * t * p1.x,
        y = u * u * p0.y + 2f * u * t * ctrl.y + t * t * p1.y
    )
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
    onUpdatePlayerPhoto: (Player, String) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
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

    // Continuous 2D Ball Engine state (60fps Bezier pass + spin + arrival ripple)
    var isBallSimulationActive by remember { mutableStateOf(!powerSavingMode) }
    var passStartPos by remember { mutableStateOf(Offset(0.5f, 0.86f)) }
    var passCtrlPos by remember { mutableStateOf(Offset(0.5f, 0.65f)) }
    var passEndPos by remember { mutableStateOf(Offset(0.5f, 0.46f)) }
    val passProgress = remember { Animatable(1f) }
    val ballRotation = remember { Animatable(0f) }
    val arrivalRipple = remember { Animatable(1f) }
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

    // Continuous 60fps curved ball passing engine
    LaunchedEffect(isBallSimulationActive, starters.size, tacticalPositions) {
        if (!isBallSimulationActive || starters.isEmpty()) {
            activeReceiverPlayerId = null
            return@LaunchedEffect
        }

        var currentIndex = 0
        val initPos = tacticalPositions.getOrElse(0) { PitchPosition(0.5f, 0.86f, "POR") }
        val initOffset = Offset(initPos.xRatio, initPos.yRatio)
        passStartPos = initOffset
        passCtrlPos = initOffset
        passEndPos = initOffset
        passProgress.snapTo(1f)
        activeReceiverPlayerId = starters.getOrNull(0)?.id

        while (isActive && isBallSimulationActive && starters.isNotEmpty()) {
            val count = starters.size.coerceAtMost(tacticalPositions.size)
            if (count <= 1) break

            val nextIndex = if (currentIndex == 0) {
                Random.nextInt(1, count)
            } else if (Random.nextFloat() < 0.25f) {
                0
            } else {
                val candidates = (0 until count).filter { it != currentIndex }
                candidates[Random.nextInt(candidates.size)]
            }

            val fromPos = tacticalPositions.getOrElse(currentIndex) { PitchPosition(0.5f, 0.5f, "JUG") }
            val toPos = tacticalPositions.getOrElse(nextIndex) { PitchPosition(0.5f, 0.5f, "JUG") }
            val p0 = Offset(fromPos.xRatio, fromPos.yRatio)
            val p1 = Offset(toPos.xRatio, toPos.yRatio)
            val dx = p1.x - p0.x
            val dy = p1.y - p0.y
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(0.05f)
            // Perpendicular natural arc curve
            val perpX = -dy / dist
            val perpY = dx / dist
            val curveSign = if (Random.nextBoolean()) 1f else -1f
            val curveMag = (dist * 0.18f).coerceIn(0.02f, 0.10f) * curveSign
            val ctrl = Offset(
                x = ((p0.x + p1.x) * 0.5f + perpX * curveMag).coerceIn(0.06f, 0.94f),
                y = ((p0.y + p1.y) * 0.5f + perpY * curveMag).coerceIn(0.06f, 0.94f)
            )

            passStartPos = p0
            passCtrlPos = ctrl
            passEndPos = p1
            passProgress.snapTo(0f)
            activeReceiverPlayerId = null

            val durationMs = (460 + (dist * 850f)).roundToInt().coerceIn(500, 1200)
            val rotTarget = ballRotation.value + 360f + dist * 760f
            val rotJob = launch {
                ballRotation.animateTo(rotTarget, tween(durationMs, easing = LinearEasing))
            }
            passProgress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
            rotJob.join()

            activeReceiverPlayerId = starters.getOrNull(nextIndex)?.id
            arrivalRipple.snapTo(0f)
            arrivalRipple.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            currentIndex = nextIndex
            delay(220)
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
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${team.name} • F${starters.size.coerceAtLeast(1)}${if (formationPlayerCount == 11) " ($formationSystem)" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                            contentDescription = if (isBallSimulationActive) "Pausar simulación del balón" else "Activar simulación del balón",
                            tint = if (isBallSimulationActive) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface
                        )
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
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.2.dp, Color(0xFFF59E0B)),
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
                                color = Color(0xFFF59E0B),
                                maxLines = 1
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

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
                    Spacer(modifier = Modifier.height(4.dp))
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
                                color = Color(0xFFF59E0B),
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (teamTitlesCount > 0) "$teamTitlesCount Títulos" else "Plantilla",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${players.size} Jugadores",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Formation & Mode Selector (scroll-safe so labels never clip)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val modeCounts = if (inTournament) {
                    listOf(5, 7, 8, 9, 11)
                } else {
                    val dynamicMax = players.size.coerceIn(1, 11)
                    (listOf(dynamicMax, 5, 7, 8, 9, 11)).distinct().sorted()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                            }
                        )
                    }
                }

                AnimatedVisibility(visible = formationPlayerCount == 11) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("4-3-3", "4-4-2", "3-5-2", "4-2-3-1").forEach { system ->
                            FilterChip(
                                selected = formationSystem == system,
                                onClick = { formationSystem = system },
                                label = {
                                    Text(
                                        text = system,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                },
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
                        .padding(horizontal = 10.dp, vertical = 7.dp),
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
                                "Toca un jugador para ficha • Arrastra para mover"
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
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // PITCH + SIDE BENCH ROW
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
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

                        drawRect(
                            color = lineColor,
                            topLeft = Offset(margin, margin),
                            size = Size(w - 2 * margin, h - 2 * margin),
                            style = stroke
                        )

                        val midY = h / 2f
                        drawLine(lineColor, Offset(margin, midY), Offset(w - margin, midY), strokeWidth = stroke.width)
                        drawCircle(lineColor, radius = 42.dp.toPx(), center = Offset(w / 2f, midY), style = stroke)
                        drawCircle(lineColor, radius = 3.5.dp.toPx(), center = Offset(w / 2f, midY))

                        val boxW = w * 0.54f
                        val boxH = h * 0.15f
                        val boxLeft = (w - boxW) / 2f
                        drawRect(lineColor, Offset(boxLeft, margin), Size(boxW, boxH), style = stroke)
                        drawRect(lineColor, Offset(boxLeft, h - margin - boxH), Size(boxW, boxH), style = stroke)

                        // Penalty arcs
                        val arcSize = Size(w * 0.22f, h * 0.08f)
                        drawArc(
                            color = lineColor,
                            startAngle = 20f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset((w - arcSize.width) / 2f, margin + boxH - arcSize.height * 0.45f),
                            size = arcSize,
                            style = stroke
                        )
                        drawArc(
                            color = lineColor,
                            startAngle = 200f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset((w - arcSize.width) / 2f, h - margin - boxH - arcSize.height * 0.55f),
                            size = arcSize,
                            style = stroke
                        )

                        val goalBoxW = w * 0.28f
                        val goalBoxH = h * 0.06f
                        val goalBoxLeft = (w - goalBoxW) / 2f
                        drawRect(lineColor, Offset(goalBoxLeft, margin), Size(goalBoxW, goalBoxH), style = stroke)
                        drawRect(lineColor, Offset(goalBoxLeft, h - margin - goalBoxH), Size(goalBoxW, goalBoxH), style = stroke)

                        // Crisp white goal nets with crosshatch mesh at top & bottom
                        val netW = w * 0.26f
                        val netH = 11.dp.toPx()
                        val netLeft = (w - netW) / 2f
                        val netStroke = Stroke(width = 1.8.dp.toPx())
                        val meshStrokeW = 1.dp.toPx()
                        drawRect(Color.White.copy(alpha = 0.85f), Offset(netLeft, margin - netH), Size(netW, netH), style = netStroke)
                        drawRect(Color.White.copy(alpha = 0.85f), Offset(netLeft, h - margin), Size(netW, netH), style = netStroke)
                        for (i in 1..6) {
                            val gx = netLeft + (netW * i / 7f)
                            drawLine(Color.White.copy(alpha = 0.45f), Offset(gx, margin - netH), Offset(gx, margin), strokeWidth = meshStrokeW)
                            drawLine(Color.White.copy(alpha = 0.45f), Offset(gx, h - margin), Offset(gx, h - margin + netH), strokeWidth = meshStrokeW)
                        }
                        drawLine(Color.White.copy(alpha = 0.45f), Offset(netLeft, margin - netH / 2f), Offset(netLeft + netW, margin - netH / 2f), strokeWidth = meshStrokeW)
                        drawLine(Color.White.copy(alpha = 0.45f), Offset(netLeft, h - margin + netH / 2f), Offset(netLeft + netW, h - margin + netH / 2f), strokeWidth = meshStrokeW)
                    }

                    // Player Cards & Smooth 2D Soccer Ball Overlay
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val pitchWidthPx = with(density) { maxWidth.toPx() }
                        val pitchHeightPx = with(density) { maxHeight.toPx() }
                        val cardW = if (starters.size >= 10) 56.dp else 62.dp
                        val cardH = if (starters.size >= 10) 64.dp else 70.dp
                        val cardWPx = with(density) { cardW.toPx() }
                        val cardHPx = with(density) { cardH.toPx() }

                        // Starter cards on pitch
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
                                animationSpec = spring(dampingRatio = 0.62f),
                                label = "player_scale"
                            )

                            val baseX = (if (player.pitchX in 0.02f..0.98f) pitchWidthPx * player.pitchX else pitchWidthPx * pos.xRatio) - cardWPx / 2f
                            val baseY = (if (player.pitchY in 0.02f..0.98f) pitchHeightPx * player.pitchY else pitchHeightPx * pos.yRatio) - cardHPx / 2f
                            val finalX = (baseX + if (isDragging) dragDeltaPx.x else 0f)
                                .coerceIn(4f, (pitchWidthPx - cardWPx - 4f).coerceAtLeast(4f))
                            val finalY = (baseY + if (isDragging) dragDeltaPx.y else 0f)
                                .coerceIn(4f, (pitchHeightPx - cardHPx - 4f).coerceAtLeast(4f))

                            val ratingPct = playerRatings[player.id] ?: 50

                            PitchPlayerShieldCard(
                                player = player,
                                team = team,
                                isGoalkeeper = player.isGoalkeeper || index == 0,
                                ratingPct = ratingPct,
                                isHighlighted = isSelectedForSwap || isHoveredDrop,
                                isReceiving = isReceiving,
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
                                                    val pA = starters[index]
                                                    val pB = starters[dropIdx]
                                                    val posA = tacticalPositions.getOrNull(index)
                                                    val posB = tacticalPositions.getOrNull(dropIdx)
                                                    starters[index] = pB.copy(
                                                        pitchX = posA?.xRatio ?: pB.pitchX,
                                                        pitchY = posA?.yRatio ?: pB.pitchY,
                                                        isStarter = true
                                                    )
                                                    starters[dropIdx] = pA.copy(
                                                        pitchX = posB?.xRatio ?: pA.pitchX,
                                                        pitchY = posB?.yRatio ?: pA.pitchY,
                                                        isStarter = true
                                                    )
                                                    val movedA = starters[dropIdx]
                                                    val movedB = starters[index]
                                                    scope.launch(Dispatchers.IO) {
                                                        val repo = TheBiGApp.instance.repository
                                                        repo.updatePlayerPitchPosition(movedA.id, movedA.pitchX, movedA.pitchY, true)
                                                        repo.updatePlayerPitchPosition(movedB.id, movedB.pitchX, movedB.pitchY, true)
                                                    }
                                                } else if (pitchWidthPx > 0f && pitchHeightPx > 0f && (dragDeltaPx.x != 0f || dragDeltaPx.y != 0f)) {
                                                    val newX = ((baseX + dragDeltaPx.x + cardWPx / 2f) / pitchWidthPx).coerceIn(0.08f, 0.92f)
                                                    val newY = ((baseY + dragDeltaPx.y + cardHPx / 2f) / pitchHeightPx).coerceIn(0.08f, 0.92f)
                                                    val updated = starters[index].copy(pitchX = newX, pitchY = newY, isStarter = true)
                                                    starters[index] = updated
                                                    scope.launch(Dispatchers.IO) {
                                                        TheBiGApp.instance.repository.updatePlayerPitchPosition(updated.id, newX, newY, true)
                                                    }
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
                                                    val tPos = tacticalPositions.getOrNull(targetIdx) ?: continue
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

                        // 60fps 2D Soccer Ball Canvas Overlay (curved trail, shadow, rolling panels, arrival ripple)
                        if (isBallSimulationActive) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(6f)
                            ) {
                                val t = passProgress.value.coerceIn(0f, 1f)
                                val p0 = Offset(size.width * passStartPos.x, size.height * passStartPos.y)
                                val ctrl = Offset(size.width * passCtrlPos.x, size.height * passCtrlPos.y)
                                val p1 = Offset(size.width * passEndPos.x, size.height * passEndPos.y)

                                // Smooth fading curved pass trail while ball is in flight
                                if (t in 0.02f..0.98f) {
                                    val trailSteps = 6
                                    for (s in trailSteps downTo 1) {
                                        val tt = (t - s * 0.045f).coerceAtLeast(0f)
                                        val pt = evalQuadBezier(p0, ctrl, p1, tt)
                                        val fade = ((trailSteps + 1 - s).toFloat() / (trailSteps + 1)) * 0.45f
                                        val r = (3.5f + (trailSteps - s) * 0.85f).dp.toPx()
                                        drawCircle(
                                            color = Color.White.copy(alpha = fade),
                                            radius = r,
                                            center = pt
                                        )
                                    }
                                }

                                // Receiver arrival ripple ring
                                val rippleT = arrivalRipple.value
                                if (rippleT in 0.01f..0.98f) {
                                    val rippleRadius = (12f + rippleT * 26f).dp.toPx()
                                    drawCircle(
                                        color = Color(0xFFF59E0B).copy(alpha = (1f - rippleT) * 0.72f),
                                        radius = rippleRadius,
                                        center = p1,
                                        style = Stroke(width = 2.2.dp.toPx())
                                    )
                                }

                                val ballCenter = evalQuadBezier(p0, ctrl, p1, t)
                                drawSoccerBall2D(
                                    center = ballCenter,
                                    radius = 10.5.dp.toPx(),
                                    rotationDeg = ballRotation.value
                                )
                            }
                        }
                    }
                }

                // Compact side bench column
                if (bench.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .width(74.dp)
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
                                textAlign = TextAlign.Center,
                                maxLines = 1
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
                                    isReceiving = false,
                                    modifier = Modifier
                                        .size(width = 60.dp, height = 64.dp)
                                        .clickable { handlePlayerClick(bPlayer) }
                                        .testTag("bench_player_${bPlayer.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Unified Export / Share Action Button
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
            val currentPlayer = players.firstOrNull { it.id == p.id } ?: p
            val ratingPct = playerRatings[currentPlayer.id] ?: (84 + ((currentPlayer.dorsal * 3) % 15))
            PlayerStatsPopupDialog(
                player = currentPlayer,
                team = team,
                isStarter = starters.any { it.id == currentPlayer.id },
                ratingPct = ratingPct,
                onDismiss = { playerForStatsPopup = null },
                onUpdatePhoto = { newUri ->
                    onUpdatePlayerPhoto(currentPlayer, newUri)
                    playerForStatsPopup = currentPlayer.copy(photoUri = newUri)
                },
                onSwap = {
                    swapSourcePlayerId = currentPlayer.id
                    playerForStatsPopup = null
                }
            )
        }
    }
}

private fun DrawScope.drawSoccerBall2D(
    center: Offset,
    radius: Float,
    rotationDeg: Float
) {
    // Ground drop shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.34f),
        topLeft = Offset(center.x - radius * 0.85f, center.y + radius * 0.55f),
        size = Size(radius * 1.7f, radius * 0.65f)
    )

    // Base ivory leather sphere
    drawCircle(
        color = Color(0xFFF8FAFC),
        radius = radius,
        center = center
    )

    // Rotating center pentagon & seam geometry
    val rad = (rotationDeg * PI / 180.0).toFloat()
    val pentR = radius * 0.40f
    val centerPentagon = Path()
    val vertexOffsets = Array(5) { idx ->
        val angle = rad + (idx * 2f * PI.toFloat() / 5f)
        Offset(
            x = center.x + pentR * cos(angle),
            y = center.y + pentR * sin(angle)
        )
    }
    vertexOffsets.forEachIndexed { idx, pt ->
        if (idx == 0) centerPentagon.moveTo(pt.x, pt.y) else centerPentagon.lineTo(pt.x, pt.y)
    }
    centerPentagon.close()

    val darkPatch = Color(0xFF0F172A)
    drawPath(path = centerPentagon, color = darkPatch)

    // Radiating seam lines + outer rim patches
    vertexOffsets.forEachIndexed { idx, v ->
        val angle = rad + (idx * 2f * PI.toFloat() / 5f)
        val outer = Offset(
            x = center.x + radius * 0.94f * cos(angle),
            y = center.y + radius * 0.94f * sin(angle)
        )
        drawLine(
            color = darkPatch,
            start = v,
            end = outer,
            strokeWidth = (radius * 0.12f).coerceAtLeast(1.2f),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = darkPatch,
            radius = radius * 0.18f,
            center = Offset(
                x = center.x + radius * 0.84f * cos(angle),
                y = center.y + radius * 0.84f * sin(angle)
            )
        )
    }

    // Specular highlight & crisp outer outline
    drawCircle(
        color = Color.White.copy(alpha = 0.55f),
        radius = radius * 0.24f,
        center = Offset(center.x - radius * 0.30f, center.y - radius * 0.32f)
    )
    drawCircle(
        color = darkPatch,
        radius = radius,
        center = center,
        style = Stroke(width = (radius * 0.13f).coerceAtLeast(1.3f))
    )
}

private val FifaShieldShape = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(w * 0.14f, 0f)
    lineTo(w * 0.86f, 0f)
    quadraticTo(w, 0f, w, h * 0.14f)
    lineTo(w, h * 0.68f)
    quadraticTo(w * 0.96f, h * 0.86f, w * 0.50f, h)
    quadraticTo(w * 0.04f, h * 0.86f, 0f, h * 0.68f)
    lineTo(0f, h * 0.14f)
    quadraticTo(0f, 0f, w * 0.14f, 0f)
    close()
}

@Composable
private fun PitchPlayerShieldCard(
    player: Player,
    team: Team,
    isGoalkeeper: Boolean,
    ratingPct: Int,
    isHighlighted: Boolean,
    isReceiving: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val firstName = remember(player.name) {
        player.name.trim().split(" ").firstOrNull().orEmpty().ifBlank { player.name }
    }
    val borderColor = when {
        isHighlighted -> Color.White
        isReceiving -> Color(0xFF10B981)
        else -> Color(0xFFF59E0B)
    }

    Surface(
        modifier = modifier.clip(FifaShieldShape),
        shape = FifaShieldShape,
        color = if (isHighlighted) Color(0xFFF59E0B) else Color(0xFF0F172A).copy(alpha = 0.96f),
        border = BorderStroke(
            width = if (isHighlighted || isReceiving) 2.2.dp else 1.4.dp,
            color = borderColor
        ),
        shadowElevation = 5.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top row: # + % stacked top-left, photo or clean silhouette top-right (per user sketch)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "#${player.dorsal}",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isHighlighted) Color.Black else Color(0xFFF59E0B),
                        lineHeight = 9.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "$ratingPct%",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isHighlighted) Color.Black else Color(0xFF10B981),
                        lineHeight = 8.sp,
                        maxLines = 1
                    )
                }

                if (!player.photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(player.photoUri)
                            .memoryCacheKey("player_photo_${player.id}_${player.photoUri}")
                            .diskCacheKey("player_photo_${player.id}_${player.photoUri}")
                            .crossfade(true)
                            .build(),
                        contentDescription = player.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(21.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(5.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(21.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isGoalkeeper) Color(0xFF065F46) else Color(0xFF1E293B))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f), RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Person,
                            contentDescription = "Sin foto",
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Center: player name
            Text(
                text = firstName,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (isHighlighted) Color.Black else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 9.sp
            )

            // Bottom tip: club crest (per user sketch)
            com.example.util.TeamCrestView(
                team = team,
                size = 11.dp
            )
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
    onUpdatePhoto: (String) -> Unit = {},
    onSwap: () -> Unit
) {
    val context = LocalContext.current
    val photoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val saved = com.example.util.ImageEnhancer.copyAndNormalizePhotoToInternal(
                context = context,
                sourceUri = uri,
                subDir = "player_photos",
                prefix = "player",
                maxDim = 480
            )
            if (saved != null) {
                onUpdatePhoto(saved)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!player.photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(player.photoUri)
                            .memoryCacheKey(player.photoUri)
                            .diskCacheKey(player.photoUri)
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
                    }
                }

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("popup_change_player_photo_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (player.photoUri.isNullOrBlank()) "Subir Foto del Jugador" else "Cambiar Foto del Jugador", fontSize = 12.sp)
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
