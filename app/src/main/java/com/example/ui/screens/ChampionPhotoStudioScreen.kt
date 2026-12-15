package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.TheBiGApp
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.domain.rules.AssisterStat
import com.example.domain.rules.GoalkeeperStat
import com.example.domain.rules.ScorerStat
import com.example.ui.components.ExportSaveOrShareDialog
import com.example.util.ChampionAwardInfo
import com.example.util.ChampionStudioHelper
import com.example.util.GraphicCardGenerator
import com.example.util.TeamCrestHelper
import com.example.util.TeamCrestView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class FreeCanvasElement(val label: String) {
    BACKGROUND("Fondo"),
    CREST("Escudo"),
    TITLE("Título"),
    ROSTER("Plantilla")
}

private data class ElementTransform(
    val offsetXRatio: Float = 0f,
    val offsetYRatio: Float = 0f,
    val scale: Float = 1f
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChampionPhotoStudioScreen(
    tournament: Tournament,
    championTeam: Team,
    teamPlayers: List<Player> = emptyList(),
    topScorers: List<ScorerStat> = emptyList(),
    topAssisters: List<AssisterStat> = emptyList(),
    goalkeeperRankings: List<GoalkeeperStat> = emptyList(),
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val density = LocalDensity.current
    val app = TheBiGApp.instance
    val scope = rememberCoroutineScope()

    var players by remember { mutableStateOf(teamPlayers) }
    var customPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isVibrantFilter by remember { mutableStateOf(false) }
    var photoOpacity by remember { mutableFloatStateOf(1f) }
    var selectedDesignMode by remember { mutableStateOf(GraphicCardGenerator.ChampionDesignMode.CENTERED_CONTAINED) }
    var isDecodingPhoto by remember { mutableStateOf(false) }
    var exportBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Mode 3 Free-Canvas independent element transforms
    var selectedElement by remember { mutableStateOf(FreeCanvasElement.CREST) }
    var bgTransform by remember { mutableStateOf(ElementTransform(0f, 0f, 1f)) }
    var crestTransform by remember { mutableStateOf(ElementTransform(0f, -0.26f, 1f)) }
    var titleTransform by remember { mutableStateOf(ElementTransform(0f, -0.02f, 1f)) }
    var rosterTransform by remember { mutableStateOf(ElementTransform(0f, 0.25f, 1f)) }
    var showTitleBg by remember { mutableStateOf(true) }
    var showRosterBg by remember { mutableStateOf(true) }

    LaunchedEffect(championTeam.id, teamPlayers) {
        players = if (teamPlayers.isNotEmpty()) {
            teamPlayers
        } else {
            withContext(Dispatchers.IO) { app.repository.getPlayersForTeamOnce(championTeam.id) }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            scope.launch {
                isDecodingPhoto = true
                val decoded = ChampionStudioHelper.decodeSampledBitmapFromUri(context, selectedUri, 1200, 1200)
                if (decoded != null) {
                    customPhotoBitmap = decoded
                }
                isDecodingPhoto = false
            }
        }
    }

    val teamPrimaryColor = remember(championTeam.primaryColorHex) {
        TeamCrestHelper.parseColor(championTeam.primaryColorHex, Color(0xFFF59E0B))
    }
    val teamSecondaryColor = remember(championTeam.secondaryColorHex) {
        TeamCrestHelper.parseColor(championTeam.secondaryColorHex, Color(0xFF0F172A))
    }
    val vibrantColorFilter = remember(isVibrantFilter) {
        if (isVibrantFilter) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.22f) })
        } else null
    }

    fun triggerExport() {
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                if (selectedDesignMode == GraphicCardGenerator.ChampionDesignMode.FULL_BACKGROUND) {
                    renderFreeCanvasChampionBitmap(
                        context = context,
                        tournament = tournament,
                        championTeam = championTeam,
                        players = players,
                        customPhoto = customPhotoBitmap,
                        applyVibrantFilter = isVibrantFilter,
                        photoOpacity = photoOpacity,
                        bgTransform = bgTransform,
                        crestTransform = crestTransform,
                        titleTransform = titleTransform,
                        rosterTransform = rosterTransform,
                        showTitleBg = showTitleBg,
                        showRosterBg = showRosterBg
                    )
                } else {
                    GraphicCardGenerator.generateChampionFrameBitmap(
                        tournament = tournament,
                        championTeam = championTeam,
                        players = players,
                        customPhoto = customPhotoBitmap,
                        designMode = selectedDesignMode,
                        context = context,
                        applyVibrantFilter = isVibrantFilter,
                        photoOpacity = photoOpacity
                    )
                }
            }
            exportBitmap = bmp
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Cuadro del Campeón",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${tournament.name} • ${championTeam.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Team Jersey Header Strip
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = teamSecondaryColor.copy(alpha = 0.16f)),
                border = BorderStroke(1.dp, teamPrimaryColor.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TeamCrestView(team = championTeam, size = 46.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "CAMPEÓN OFICIAL",
                                color = Color(0xFFF59E0B),
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = championTeam.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val captain = players.firstOrNull { it.isCaptain }
                        if (captain != null) {
                            Text(
                                text = "Capitán: ${captain.name} (#${captain.dorsal})",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3 Modes Selector & Photo Actions
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedDesignMode == GraphicCardGenerator.ChampionDesignMode.CENTERED_CONTAINED,
                        onClick = { selectedDesignMode = GraphicCardGenerator.ChampionDesignMode.CENTERED_CONTAINED },
                        label = { Text("1. Centrado", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedDesignMode == GraphicCardGenerator.ChampionDesignMode.SPLIT_HALF,
                        onClick = { selectedDesignMode = GraphicCardGenerator.ChampionDesignMode.SPLIT_HALF },
                        label = { Text("2. Dividido", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedDesignMode == GraphicCardGenerator.ChampionDesignMode.FULL_BACKGROUND,
                        onClick = { selectedDesignMode = GraphicCardGenerator.ChampionDesignMode.FULL_BACKGROUND },
                        label = { Text("3. Libre", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !isDecodingPhoto,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Photo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isDecodingPhoto -> "Cargando..."
                                customPhotoBitmap != null -> "Cambiar Foto"
                                else -> "Subir Foto"
                            },
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = { isVibrantFilter = !isVibrantFilter },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isVibrantFilter) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isVibrantFilter) "Color Vivo ✓" else "Realzar Color", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            // Photo Opacity Control (available across all 3 modes when a champion photo is loaded)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Opacity,
                        contentDescription = null,
                        tint = if (customPhotoBitmap != null) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (customPhotoBitmap != null) {
                            "Opacidad (${(photoOpacity * 100).roundToInt()}%)"
                        } else {
                            "Opacidad (sube foto)"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (customPhotoBitmap != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = photoOpacity,
                        onValueChange = { photoOpacity = it },
                        valueRange = 0.15f..1f,
                        enabled = customPhotoBitmap != null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("champion_photo_opacity_slider")
                    )
                }
            }

            // Mode 3 Interactive Element Picker & Size Slider
            if (selectedDesignMode == GraphicCardGenerator.ChampionDesignMode.FULL_BACKGROUND) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.OpenWith, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Edición Libre: arrastra elementos o ajusta tamaño",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    bgTransform = ElementTransform(0f, 0f, 1f)
                                    crestTransform = ElementTransform(0f, -0.26f, 1f)
                                    titleTransform = ElementTransform(0f, -0.02f, 1f)
                                    rosterTransform = ElementTransform(0f, 0.25f, 1f)
                                    photoOpacity = 1f
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Restablecer", modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FreeCanvasElement.entries.forEach { elem ->
                                FilterChip(
                                    selected = selectedElement == elem,
                                    onClick = { selectedElement = elem },
                                    label = { Text(elem.label, fontSize = 10.sp, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        val currentScale = when (selectedElement) {
                            FreeCanvasElement.BACKGROUND -> bgTransform.scale
                            FreeCanvasElement.CREST -> crestTransform.scale
                            FreeCanvasElement.TITLE -> titleTransform.scale
                            FreeCanvasElement.ROSTER -> rosterTransform.scale
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Tamaño (${(currentScale * 100).roundToInt()}%):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Slider(
                                value = currentScale,
                                onValueChange = { newScale ->
                                    when (selectedElement) {
                                        FreeCanvasElement.BACKGROUND -> bgTransform = bgTransform.copy(scale = newScale)
                                        FreeCanvasElement.CREST -> crestTransform = crestTransform.copy(scale = newScale)
                                        FreeCanvasElement.TITLE -> titleTransform = titleTransform.copy(scale = newScale)
                                        FreeCanvasElement.ROSTER -> rosterTransform = rosterTransform.copy(scale = newScale)
                                    }
                                },
                                valueRange = 0.5f..2.2f,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = showTitleBg,
                                onClick = { showTitleBg = !showTitleBg },
                                label = { Text(if (showTitleBg) "Fondo Título: SÍ" else "Fondo Título: NO", fontSize = 10.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = showRosterBg,
                                onClick = { showRosterBg = !showRosterBg },
                                label = { Text(if (showRosterBg) "Fondo Plantilla: SÍ" else "Fondo Plantilla: NO", fontSize = 10.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // INSTANT LIVE COMPOSABLE PREVIEW (1:1 Aspect Ratio)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF090D16), teamSecondaryColor.copy(alpha = 0.85f), Color(0xFF0F172A))
                        )
                    )
                    .border(2.5.dp, teamPrimaryColor, RoundedCornerShape(18.dp))
            ) {
                val framePx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

                when (selectedDesignMode) {
                    GraphicCardGenerator.ChampionDesignMode.CENTERED_CONTAINED -> {
                        CenteredChampionPreview(
                            tournament = tournament,
                            team = championTeam,
                            players = players,
                            customPhoto = customPhotoBitmap,
                            photoOpacity = photoOpacity,
                            colorFilter = vibrantColorFilter,
                            accentColor = teamPrimaryColor
                        )
                    }
                    GraphicCardGenerator.ChampionDesignMode.SPLIT_HALF -> {
                        SplitChampionPreview(
                            tournament = tournament,
                            team = championTeam,
                            players = players,
                            customPhoto = customPhotoBitmap,
                            photoOpacity = photoOpacity,
                            colorFilter = vibrantColorFilter,
                            accentColor = teamPrimaryColor
                        )
                    }
                    GraphicCardGenerator.ChampionDesignMode.FULL_BACKGROUND -> {
                        val latestBgTransform by rememberUpdatedState(bgTransform)

                        // Interactive Free-Canvas Layer 1: Background Photo (smooth non-canceling drag)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(framePx) {
                                    detectDragGestures(
                                        onDragStart = { selectedElement = FreeCanvasElement.BACKGROUND },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val cur = latestBgTransform
                                            bgTransform = cur.copy(
                                                offsetXRatio = (cur.offsetXRatio + dragAmount.x / framePx).coerceIn(-0.45f, 0.45f),
                                                offsetYRatio = (cur.offsetYRatio + dragAmount.y / framePx).coerceIn(-0.45f, 0.45f)
                                            )
                                        }
                                    )
                                }
                                .clickable { selectedElement = FreeCanvasElement.BACKGROUND }
                        ) {
                            customPhotoBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Foto Fondo Campeón",
                                    contentScale = ContentScale.Crop,
                                    colorFilter = vibrantColorFilter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(photoOpacity)
                                        .graphicsLayer(
                                            scaleX = bgTransform.scale,
                                            scaleY = bgTransform.scale,
                                            translationX = bgTransform.offsetXRatio * framePx,
                                            translationY = bgTransform.offsetYRatio * framePx
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0xFF090D16).copy(alpha = 0.55f),
                                                    Color.Transparent,
                                                    Color(0xFF090D16).copy(alpha = 0.65f)
                                                )
                                            )
                                        )
                                )
                            }
                        }

                        // Layer 2: Draggable & Resizable Crest ONLY (no jersey overlap)
                        FreeCanvasDraggableItem(
                            elementKey = FreeCanvasElement.CREST,
                            transform = crestTransform,
                            framePx = framePx,
                            isSelected = selectedElement == FreeCanvasElement.CREST,
                            onSelect = { selectedElement = FreeCanvasElement.CREST },
                            onUpdate = { crestTransform = it }
                        ) {
                            Box(modifier = Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                                TeamCrestView(team = championTeam, size = 68.dp)
                            }
                        }

                        // Layer 3: Draggable & Resizable Title Block
                        FreeCanvasDraggableItem(
                            elementKey = FreeCanvasElement.TITLE,
                            transform = titleTransform,
                            framePx = framePx,
                            isSelected = selectedElement == FreeCanvasElement.TITLE,
                            onSelect = { selectedElement = FreeCanvasElement.TITLE },
                            onUpdate = { titleTransform = it }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (showTitleBg) Color(0xFF090D16).copy(alpha = 0.72f) else Color.Transparent,
                                border = if (showTitleBg) BorderStroke(1.dp, teamPrimaryColor) else null
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "CAMPEÓN • ${tournament.name.uppercase()}",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFFF59E0B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = championTeam.name.uppercase(),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Layer 4: Draggable & Resizable Squad Roster (ALL players)
                        FreeCanvasDraggableItem(
                            elementKey = FreeCanvasElement.ROSTER,
                            transform = rosterTransform,
                            framePx = framePx,
                            isSelected = selectedElement == FreeCanvasElement.ROSTER,
                            onSelect = { selectedElement = FreeCanvasElement.ROSTER },
                            onUpdate = { rosterTransform = it }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (showRosterBg) Color(0xFF090D16).copy(alpha = 0.78f) else Color.Transparent,
                                border = if (showRosterBg) BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)) else null
                            ) {
                                CompactTwoColumnRoster(players = players, modifier = Modifier.padding(10.dp))
                            }
                        }

                        Text(
                            text = "TheBiG • ${ChampionAwardInfo.getCurrentMonthYearSpanish()}",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 10.dp, bottom = 6.dp)
                        )
                    }
                }
            }

            // Unified Export & Share Action
            Button(
                onClick = { triggerExport() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_champion_card_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Compartir / Guardar Cuadro HD", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }

    exportBitmap?.let { bmp ->
        ExportSaveOrShareDialog(
            title = "Cuadro del Campeón",
            fileName = "Campeon_${championTeam.shortName}_${tournament.name.replace(" ", "_")}.png",
            bitmap = bmp,
            onDismiss = { exportBitmap = null }
        )
    }
}

@Composable
private fun CenteredChampionPreview(
    tournament: Tournament,
    team: Team,
    players: List<Player>,
    customPhoto: Bitmap?,
    photoOpacity: Float,
    colorFilter: ColorFilter?,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("★ CAMPEÓN OFICIAL ★", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color(0xFFF59E0B))
            Text(
                text = tournament.name.uppercase(),
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("EDICIÓN ${tournament.edition.uppercase()}", fontSize = 9.sp, color = Color(0xFFCBD5E1), maxLines = 1)
        }

        Box(contentAlignment = Alignment.Center) {
            if (customPhoto != null) {
                Image(
                    bitmap = customPhoto.asImageBitmap(),
                    contentDescription = "Foto Equipo Campeón",
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .size(width = 140.dp, height = 104.dp)
                        .alpha(photoOpacity)
                        .clip(RoundedCornerShape(14.dp))
                        .border(2.dp, accentColor, RoundedCornerShape(14.dp))
                )
                Box(modifier = Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp)) {
                    TeamCrestView(team = team, size = 34.dp)
                }
            } else {
                TeamCrestView(team = team, size = 84.dp)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = team.name.uppercase(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFFF59E0B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            CompactTwoColumnRoster(players = players)
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "TheBiG • ${ChampionAwardInfo.getCurrentMonthYearSpanish()}",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun SplitChampionPreview(
    tournament: Tournament,
    team: Team,
    players: List<Player>,
    customPhoto: Bitmap?,
    photoOpacity: Float,
    colorFilter: ColorFilter?,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("★ CAMPEÓN OFICIAL ★", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFFF59E0B))
            Text(
                text = tournament.name.uppercase(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(0.48f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                if (customPhoto != null) {
                    Image(
                        bitmap = customPhoto.asImageBitmap(),
                        contentDescription = "Foto Campeón",
                        contentScale = ContentScale.Crop,
                        colorFilter = colorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(photoOpacity)
                            .clip(RoundedCornerShape(14.dp))
                            .border(2.dp, accentColor, RoundedCornerShape(14.dp))
                    )
                } else {
                    TeamCrestView(team = team, size = 88.dp)
                }
            }

            Column(
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = team.name.uppercase(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    color = accentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text("PLANTILLA CAMPEONA", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(modifier = Modifier.height(4.dp))
                val compactFont = if (players.size > 14) 7.5.sp else 9.sp
                players.forEach { p ->
                    Text(
                        text = "#${p.dorsal} ${p.name}${if (p.isCaptain) " (C)" else ""}",
                        fontSize = compactFont,
                        lineHeight = if (players.size > 14) 9.sp else 11.sp,
                        fontWeight = if (p.isCaptain) FontWeight.Bold else FontWeight.Normal,
                        color = if (p.isCaptain) Color(0xFFF59E0B) else Color(0xFFF8FAFC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = "TheBiG • ${ChampionAwardInfo.getCurrentMonthYearSpanish()}",
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.End)
        )
    }
}

@Composable
private fun CompactTwoColumnRoster(players: List<Player>, modifier: Modifier = Modifier) {
    val shown = players
    val half = (shown.size + 1) / 2
    val fontSize = if (shown.size > 14) 7.5.sp else 9.sp
    Row(
        modifier = modifier.fillMaxWidth(0.92f),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            shown.take(half).forEach { p ->
                Text(
                    text = "#${p.dorsal} ${p.name}${if (p.isCaptain) " (C)" else ""}",
                    fontSize = fontSize,
                    lineHeight = if (shown.size > 14) 9.sp else 11.sp,
                    fontWeight = if (p.isCaptain) FontWeight.Bold else FontWeight.Normal,
                    color = if (p.isCaptain) Color(0xFFF59E0B) else Color(0xFFF8FAFC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            shown.drop(half).forEach { p ->
                Text(
                    text = "#${p.dorsal} ${p.name}${if (p.isCaptain) " (C)" else ""}",
                    fontSize = fontSize,
                    lineHeight = if (shown.size > 14) 9.sp else 11.sp,
                    fontWeight = if (p.isCaptain) FontWeight.Bold else FontWeight.Normal,
                    color = if (p.isCaptain) Color(0xFFF59E0B) else Color(0xFFF8FAFC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FreeCanvasDraggableItem(
    elementKey: FreeCanvasElement,
    transform: ElementTransform,
    framePx: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onUpdate: (ElementTransform) -> Unit,
    content: @Composable () -> Unit
) {
    val latestTransform by rememberUpdatedState(transform)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnUpdate by rememberUpdatedState(onUpdate)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isSelected) 5f else 1f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (transform.offsetXRatio * framePx).roundToInt(),
                        (transform.offsetYRatio * framePx).roundToInt()
                    )
                }
                .graphicsLayer(scaleX = transform.scale, scaleY = transform.scale)
                .border(
                    width = if (isSelected) 1.8.dp else 0.dp,
                    color = if (isSelected) Color(0xFFF59E0B) else Color.Transparent,
                    shape = RoundedCornerShape(10.dp)
                )
                .pointerInput(elementKey, framePx) {
                    detectDragGestures(
                        onDragStart = { latestOnSelect() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val cur = latestTransform
                            latestOnUpdate(
                                cur.copy(
                                    offsetXRatio = (cur.offsetXRatio + dragAmount.x / framePx).coerceIn(-0.42f, 0.42f),
                                    offsetYRatio = (cur.offsetYRatio + dragAmount.y / framePx).coerceIn(-0.42f, 0.42f)
                                )
                            )
                        }
                    )
                }
                .clickable { latestOnSelect() }
        ) {
            content()
        }
    }
}

/**
 * Renders the Mode 3 free-canvas layout onto an exact 1080x1080 bitmap preserving user positions, scales & photo opacity.
 */
private fun renderFreeCanvasChampionBitmap(
    context: Context,
    tournament: Tournament,
    championTeam: Team,
    players: List<Player>,
    customPhoto: Bitmap?,
    applyVibrantFilter: Boolean,
    photoOpacity: Float,
    bgTransform: ElementTransform,
    crestTransform: ElementTransform,
    titleTransform: ElementTransform,
    rosterTransform: ElementTransform,
    showTitleBg: Boolean,
    showRosterBg: Boolean
): Bitmap {
    val size = 1080
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val teamPrimary = try { AndroidColor.parseColor(championTeam.primaryColorHex) } catch (_: Exception) { AndroidColor.parseColor("#F59E0B") }
    val teamSecondary = try { AndroidColor.parseColor(championTeam.secondaryColorHex) } catch (_: Exception) { AndroidColor.parseColor("#0F172A") }

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, size.toFloat(), size.toFloat(),
            intArrayOf(AndroidColor.parseColor("#090D16"), teamSecondary, AndroidColor.parseColor("#0F172A")),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

    if (customPhoto != null) {
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (photoOpacity.coerceIn(0.15f, 1f) * 255f).toInt()
        }
        if (applyVibrantFilter) {
            val cm = android.graphics.ColorMatrix().apply { setSaturation(1.22f) }
            photoPaint.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
        }
        canvas.save()
        val cx = size / 2f + bgTransform.offsetXRatio * size
        val cy = size / 2f + bgTransform.offsetYRatio * size
        canvas.translate(cx, cy)
        canvas.scale(bgTransform.scale, bgTransform.scale)
        val srcRatio = customPhoto.width.toFloat() / customPhoto.height.coerceAtLeast(1)
        val dstSize = size.toFloat()
        val drawRect = if (srcRatio > 1f) {
            val w = dstSize * srcRatio
            RectF(-w / 2f, -dstSize / 2f, w / 2f, dstSize / 2f)
        } else {
            val h = dstSize / srcRatio
            RectF(-dstSize / 2f, -h / 2f, dstSize / 2f, h / 2f)
        }
        canvas.drawBitmap(customPhoto, null, drawRect, photoPaint)
        canvas.restore()

        val scrim = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                intArrayOf(AndroidColor.argb(140, 9, 13, 22), AndroidColor.argb(15, 9, 13, 22), AndroidColor.argb(165, 9, 13, 22)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), scrim)
    }

    val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f
        color = teamPrimary
    }
    canvas.drawRoundRect(RectF(24f, 24f, 1056f, 1056f), 28f, 28f, borderP)

    val crestCx = size / 2f + crestTransform.offsetXRatio * size
    val crestCy = size / 2f + crestTransform.offsetYRatio * size
    TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
        canvas = canvas,
        cx = crestCx,
        cy = crestCy,
        radius = 86f * crestTransform.scale,
        team = championTeam,
        context = context
    )

    val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.argb(185, 9, 13, 22) }

    val titleCx = size / 2f + titleTransform.offsetXRatio * size
    val titleCy = size / 2f + titleTransform.offsetYRatio * size
    canvas.save()
    canvas.translate(titleCx, titleCy)
    canvas.scale(titleTransform.scale, titleTransform.scale)
    if (showTitleBg) {
        val titleRect = RectF(-340f, -68f, 340f, 68f)
        canvas.drawRoundRect(titleRect, 20f, 20f, boxPaint)
        borderP.strokeWidth = 3f
        canvas.drawRoundRect(titleRect, 20f, 20f, borderP)
    }
    val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = AndroidColor.parseColor("#F59E0B")
        textSize = 24f
    }
    canvas.drawText("CAMPEÓN • ${tournament.name.uppercase().take(24)}", 0f, -18f, tPaint)
    tPaint.color = AndroidColor.WHITE
    tPaint.textSize = 42f
    canvas.drawText(championTeam.name.uppercase().take(22), 0f, 36f, tPaint)
    canvas.restore()

    val rosterCx = size / 2f + rosterTransform.offsetXRatio * size
    val rosterCy = size / 2f + rosterTransform.offsetYRatio * size
    canvas.save()
    canvas.translate(rosterCx, rosterCy)
    canvas.scale(rosterTransform.scale, rosterTransform.scale)
    val shown = players
    val half = (shown.size + 1) / 2
    val rowStep = if (half > 7) 26f else 36f
    val boxHalfH = (half * rowStep * 0.55f + 36f).coerceAtLeast(110f)
    if (showRosterBg) {
        val rosterRect = RectF(-420f, -boxHalfH, 420f, boxHalfH)
        canvas.drawRoundRect(rosterRect, 20f, 20f, boxPaint)
    }
    val pPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = if (half > 7) 17f else 21f
        textAlign = Paint.Align.LEFT
    }
    val startY = -((half - 1) * rowStep) / 2f + 6f
    shown.forEachIndexed { idx, player ->
        val x = if (idx < half) -390f else 20f
        val y = startY + (if (idx < half) idx else idx - half) * rowStep
        pPaint.color = if (player.isCaptain) AndroidColor.parseColor("#F59E0B") else AndroidColor.WHITE
        pPaint.typeface = Typeface.create(Typeface.DEFAULT, if (player.isCaptain) Typeface.BOLD else Typeface.NORMAL)
        canvas.drawText("#${player.dorsal} ${player.name.take(18)}${if (player.isCaptain) " (C)" else ""}", x, y, pPaint)
    }
    canvas.restore()

    // Discreet corner watermark
    val wPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        color = AndroidColor.argb(150, 248, 250, 252)
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText("TheBiG • ${ChampionAwardInfo.getCurrentMonthYearSpanish()}", 1024f, 1024f, wPaint)

    return bitmap
}
