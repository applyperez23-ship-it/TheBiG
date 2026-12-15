package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.Match
import com.example.data.local.entity.Team
import com.example.domain.rules.TournamentScheduler
import com.example.util.GraphicCardGenerator
import com.example.util.TeamCrestView

/**
 * Vertical continuous knockout bracket tree:
 * Clean facing quarter/semifinal cards -> U-bracket connectors -> Finalist circles ('?' or crest) -> T-bracket -> Grand Final Trophy.
 * Supports single-leg and Ida/Vuelta aggregate series seamlessly.
 */
@Composable
fun VerticalKnockoutTreeFlow(
    matches: List<Match>,
    teams: List<Team>,
    tournamentName: String = "Torneo",
    onMatchClick: (Long) -> Unit,
    showHeaderShare: Boolean = false
) {
    val context = LocalContext.current
    val teamMap = remember(teams) { teams.associateBy { it.id } }
    var exportTreeBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val repechaje = matches.filter {
        it.roundName.contains("Repechaje", ignoreCase = true) ||
            it.roundName.contains("Playoff", ignoreCase = true) ||
            it.roundName.contains("Previa", ignoreCase = true)
    }
    val quarters = matches.filter { it.roundName.contains("Cuartos", ignoreCase = true) }
    val semis = matches.filter { it.roundName.contains("Semi", ignoreCase = true) }
    val grandFinal = matches.filter {
        it.roundName.contains("Final", ignoreCase = true) &&
            !it.roundName.contains("Semi", ignoreCase = true) &&
            !it.roundName.contains("Cuartos", ignoreCase = true) &&
            !it.roundName.contains("Octavos", ignoreCase = true) &&
            !it.roundName.contains("Repechaje", ignoreCase = true)
    }

    val hasAnyKnockout = repechaje.isNotEmpty() || quarters.isNotEmpty() || semis.isNotEmpty() || grandFinal.isNotEmpty()
    if (!hasAnyKnockout) return

    val semiSeries = remember(semis) { groupMatchesIntoSeries(semis) }
    val quarterSeries = remember(quarters) { groupMatchesIntoSeries(quarters) }
    val repechajeSeries = remember(repechaje) { groupMatchesIntoSeries(repechaje) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact header (unified share button lives in parent tab)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cuadro de Eliminatorias",
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.primary
            )
            if (showHeaderShare) {
                IconButton(
                    onClick = {
                        exportTreeBitmap = GraphicCardGenerator.generateKnockoutTreeBitmap(
                            tournamentName = tournamentName,
                            matches = matches,
                            teams = teams,
                            context = context
                        )
                    },
                    modifier = Modifier.testTag("export_knockout_tree_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Exportar Llaves",
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (repechajeSeries.isNotEmpty()) {
            PhaseHeaderBadge("REPECHAJE / PREVIA")
            repechajeSeries.forEach { series ->
                KnockoutSeriesCard(series = series, teamMap = teamMap, onMatchClick = onMatchClick)
            }
            PhaseConnectorArrow()
        }

        if (quarterSeries.isNotEmpty()) {
            PhaseHeaderBadge("CUARTOS DE FINAL")
            quarterSeries.forEach { series ->
                KnockoutSeriesCard(series = series, teamMap = teamMap, onMatchClick = onMatchClick)
            }
            PhaseConnectorArrow()
        }

        // Main Vertical Tree: Semis -> Finalist Nodes -> Trophy Node
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val semiSeries1 = semiSeries.getOrNull(0).orEmpty()
                val semiSeries2 = semiSeries.getOrNull(1).orEmpty()

                val semi1WinnerId = if (semiSeries1.isNotEmpty() && semiSeries1.all { it.status == "FINISHED" }) {
                    TournamentScheduler.calculateSeriesWinnerId(semiSeries1[0].homeTeamId, semiSeries1[0].awayTeamId, semiSeries1)
                } else null
                val semi2WinnerId = if (semiSeries2.isNotEmpty() && semiSeries2.all { it.status == "FINISHED" }) {
                    TournamentScheduler.calculateSeriesWinnerId(semiSeries2[0].homeTeamId, semiSeries2[0].awayTeamId, semiSeries2)
                } else null

                val finalMatch = grandFinal.firstOrNull()
                val finalist1Team = semi1WinnerId?.let { teamMap[it] } ?: finalMatch?.let { teamMap[it.homeTeamId] }
                val finalist2Team = semi2WinnerId?.let { teamMap[it] } ?: finalMatch?.let { teamMap[it.awayTeamId] }

                val championId = finalMatch?.let { calculateWinnerId(it) }
                val championTeam = championId?.let { teamMap[it] }

                // TOP ROW: Two Semifinals (or 1 Semifinal in 3-team Mixed mode)
                if (semiSeries2.isEmpty() && semiSeries1.isNotEmpty()) {
                    // Single semifinal (3-team Mixed: 2º vs 3º -> Winner vs 1º)
                    Box(modifier = Modifier.fillMaxWidth(0.72f)) {
                        FacingSeriesHeader(
                            series = semiSeries1,
                            fallbackTitle = "Semifinal",
                            teamMap = teamMap,
                            onMatchClick = onMatchClick
                        )
                    }
                    PhaseConnectorArrow()
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FacingSeriesHeader(
                                series = semiSeries1,
                                fallbackTitle = "Semifinal 1",
                                teamMap = teamMap,
                                onMatchClick = onMatchClick
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FacingSeriesHeader(
                                series = semiSeries2,
                                fallbackTitle = "Semifinal 2",
                                teamMap = teamMap,
                                onMatchClick = onMatchClick
                            )
                        }
                    }

                    // U-Bracket Connectors Semis -> Finalist Circles
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                    ) {
                        val lineColor = Color(0xFFF59E0B)
                        val stroke = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                        val leftCenterX = size.width * 0.25f
                        val rightCenterX = size.width * 0.75f
                        val branchSpread = size.width * 0.14f

                        val pathLeft = Path().apply {
                            moveTo(leftCenterX - branchSpread, 0f)
                            lineTo(leftCenterX - branchSpread, size.height * 0.48f)
                            lineTo(leftCenterX + branchSpread, size.height * 0.48f)
                            lineTo(leftCenterX + branchSpread, 0f)
                            moveTo(leftCenterX, size.height * 0.48f)
                            lineTo(leftCenterX, size.height)
                        }
                        drawPath(pathLeft, lineColor, style = stroke)

                        val pathRight = Path().apply {
                            moveTo(rightCenterX - branchSpread, 0f)
                            lineTo(rightCenterX - branchSpread, size.height * 0.48f)
                            lineTo(rightCenterX + branchSpread, size.height * 0.48f)
                            lineTo(rightCenterX + branchSpread, 0f)
                            moveTo(rightCenterX, size.height * 0.48f)
                            lineTo(rightCenterX, size.height)
                        }
                        drawPath(pathRight, lineColor, style = stroke)
                    }
                }

                // MIDDLE ROW: Finalist Nodes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        WinnerCircleNode(
                            team = finalist1Team,
                            label = "Finalista 1",
                            isDecided = finalist1Team != null,
                            onClick = { semiSeries1.lastOrNull()?.let { onMatchClick(it.id) } ?: finalMatch?.let { onMatchClick(it.id) } }
                        )
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        WinnerCircleNode(
                            team = finalist2Team,
                            label = "Finalista 2",
                            isDecided = finalist2Team != null,
                            onClick = { semiSeries2.lastOrNull()?.let { onMatchClick(it.id) } ?: finalMatch?.let { onMatchClick(it.id) } }
                        )
                    }
                }

                // T-Bracket Connector -> Grand Final Trophy
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    val lineColor = Color(0xFFF59E0B)
                    val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    val leftCenterX = size.width * 0.25f
                    val rightCenterX = size.width * 0.75f
                    val centerX = size.width * 0.5f

                    val pathT = Path().apply {
                        moveTo(leftCenterX, 0f)
                        lineTo(leftCenterX, size.height * 0.35f)
                        lineTo(rightCenterX, size.height * 0.35f)
                        lineTo(rightCenterX, 0f)
                        moveTo(centerX, size.height * 0.35f)
                        lineTo(centerX, size.height)
                    }
                    drawPath(pathT, lineColor, style = stroke)
                }

                // BOTTOM ROW: Trophy & Champion Circle
                GrandFinalTrophyNode(
                    match = finalMatch,
                    champion = championTeam,
                    onClick = { finalMatch?.let { onMatchClick(it.id) } }
                )
            }
        }
    }

    exportTreeBitmap?.let { bmp ->
        ExportSaveOrShareDialog(
            title = "Llaves de Eliminatorias",
            fileName = "${tournamentName.replace(" ", "_")}_llaves.png",
            bitmap = bmp,
            onDismiss = { exportTreeBitmap = null }
        )
    }
}

private fun groupMatchesIntoSeries(matches: List<Match>): List<List<Match>> {
    val grouped = linkedMapOf<Pair<Long, Long>, MutableList<Match>>()
    matches.forEach { m ->
        val key = minOf(m.homeTeamId, m.awayTeamId) to maxOf(m.homeTeamId, m.awayTeamId)
        grouped.getOrPut(key) { mutableListOf() }.add(m)
    }
    return grouped.values.toList()
}

@Composable
private fun FacingSeriesHeader(
    series: List<Match>,
    fallbackTitle: String,
    teamMap: Map<Long, Team>,
    onMatchClick: (Long) -> Unit
) {
    val firstLeg = series.firstOrNull()
    val secondLeg = series.getOrNull(1)
    val activeMatch = series.firstOrNull { it.status != "FINISHED" } ?: series.lastOrNull()

    val teamA = firstLeg?.let { teamMap[it.homeTeamId] }
    val teamB = firstLeg?.let { teamMap[it.awayTeamId] }

    var scoreA = 0
    var scoreB = 0
    series.forEach { leg ->
        if (leg.status == "FINISHED" || leg.status == "LIVE") {
            if (leg.homeTeamId == firstLeg?.homeTeamId) {
                scoreA += leg.homeScore
                scoreB += leg.awayScore
            } else {
                scoreA += leg.awayScore
                scoreB += leg.homeScore
            }
        }
    }
    val hasAnyScore = series.any { it.status == "FINISHED" || it.status == "LIVE" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = activeMatch != null) { activeMatch?.let { onMatchClick(it.id) } },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (secondLeg != null) "${firstLeg?.roundName?.substringBefore("(")?.trim() ?: fallbackTitle} (Ida/Vuelta)"
                else firstLeg?.roundName ?: fallbackTitle,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    if (teamA != null) {
                        TeamCrestView(team = teamA, size = 30.dp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = teamA.shortName.ifBlank { teamA.name.take(6) },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else {
                        TBDShield()
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (hasAnyScore) {
                        Text(
                            text = "$scoreA - $scoreB",
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            color = Color(0xFFF59E0B)
                        )
                        if (secondLeg != null) {
                            Text("Global", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (firstLeg?.homePenalties != null && firstLeg.awayPenalties != null) {
                            Text(
                                text = "(${firstLeg.homePenalties}-${firstLeg.awayPenalties}p)",
                                fontSize = 8.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    } else {
                        Text("VS", fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color(0xFFF59E0B))
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    if (teamB != null) {
                        TeamCrestView(team = teamB, size = 30.dp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = teamB.shortName.ifBlank { teamB.name.take(6) },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else {
                        TBDShield()
                    }
                }
            }
        }
    }
}

@Composable
private fun TBDShield() {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Text("?", fontSize = 13.sp, fontWeight = FontWeight.Black)
    }
    Text("TBD", fontSize = 9.sp, color = MaterialTheme.colorScheme.outline)
}

@Composable
private fun WinnerCircleNode(
    team: Team?,
    label: String,
    isDecided: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(if (isDecided) Color(0xFF0F172A) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .border(
                    width = 2.2.dp,
                    color = if (isDecided) Color(0xFFF59E0B) else Color(0xFFF59E0B).copy(alpha = 0.45f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (team != null) {
                TeamCrestView(team = team, size = 36.dp)
            } else {
                Text(
                    text = "?",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFF59E0B)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = team?.name ?: label,
            fontSize = 11.sp,
            fontWeight = if (isDecided) FontWeight.Bold else FontWeight.Medium,
            color = if (isDecided) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GrandFinalTrophyNode(
    match: Match?,
    champion: Team?,
    onClick: () -> Unit
) {
    val isFinished = match?.status == "FINISHED"

    Card(
        modifier = Modifier
            .fillMaxWidth(0.88f)
            .clickable(enabled = match != null) { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        border = BorderStroke(2.dp, Color(0xFFF59E0B))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E293B))
                    .border(2.5.dp, Color(0xFFF59E0B), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (champion != null) {
                    TeamCrestView(team = champion, size = 46.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (champion != null) {
                Text(
                    text = "CAMPEÓN OFICIAL",
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = Color(0xFFF59E0B)
                )
                Text(
                    text = champion.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                if (match != null && isFinished) {
                    Text(
                        text = "Marcador: ${match.homeScore} - ${match.awayScore}" +
                            if (match.homePenalties != null) " (${match.homePenalties}-${match.awayPenalties} p.)" else "",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            } else {
                Text(
                    text = "GRAN FINAL",
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = Color(0xFFF59E0B)
                )
                Text(
                    text = if (match != null) "Toca para registrar resultado" else "Por definir finalistas",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            }
        }
    }
}

@Composable
private fun PhaseHeaderBadge(title: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Black,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PhaseConnectorArrow() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(12.dp)
                .background(Color(0xFFF59E0B).copy(alpha = 0.6f))
        )
        Icon(
            Icons.Default.ArrowDownward,
            contentDescription = null,
            tint = Color(0xFFF59E0B),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun KnockoutSeriesCard(
    series: List<Match>,
    teamMap: Map<Long, Team>,
    onMatchClick: (Long) -> Unit
) {
    val firstLeg = series.firstOrNull() ?: return
    val secondLeg = series.getOrNull(1)
    val activeMatch = series.firstOrNull { it.status != "FINISHED" } ?: series.last()

    val teamA = teamMap[firstLeg.homeTeamId]
    val teamB = teamMap[firstLeg.awayTeamId]
    val allFinished = series.all { it.status == "FINISHED" }

    var aggA = 0
    var aggB = 0
    series.forEach { leg ->
        if (leg.status == "FINISHED" || leg.status == "LIVE") {
            if (leg.homeTeamId == firstLeg.homeTeamId) {
                aggA += leg.homeScore
                aggB += leg.awayScore
            } else {
                aggA += leg.awayScore
                aggB += leg.homeScore
            }
        }
    }
    val hasScore = series.any { it.status == "FINISHED" || it.status == "LIVE" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onMatchClick(activeMatch.id) },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (secondLeg != null) "${firstLeg.roundName.substringBefore("(").trim()} • Serie Ida/Vuelta" else firstLeg.roundName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (allFinished) "FINALIZADA" else "EN JUEGO",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = if (allFinished) Color(0xFF10B981) else Color(0xFFF59E0B)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (teamA != null) {
                        TeamCrestView(team = teamA, size = 24.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(teamA.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    } else {
                        Text("Por definir", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
                    }
                }
                Text(
                    text = if (hasScore) "$aggA" else "-",
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = if (allFinished && aggA > aggB) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (teamB != null) {
                        TeamCrestView(team = teamB, size = 24.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(teamB.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    } else {
                        Text("Por definir", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
                    }
                }
                Text(
                    text = if (hasScore) "$aggB" else "-",
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = if (allFinished && aggB > aggA) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun calculateWinnerId(match: Match): Long? {
    if (match.status != "FINISHED") return null
    return if (match.homeScore > match.awayScore) {
        match.homeTeamId
    } else if (match.awayScore > match.homeScore) {
        match.awayTeamId
    } else {
        val hp = match.homePenalties ?: 0
        val ap = match.awayPenalties ?: 0
        if (hp > ap) match.homeTeamId
        else if (ap > hp) match.awayTeamId
        else null
    }
}
