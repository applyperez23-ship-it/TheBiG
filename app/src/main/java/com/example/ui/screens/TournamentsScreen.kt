package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TheBiGApp
import com.example.data.local.entity.Tournament
import com.example.data.local.entity.TournamentModes
import com.example.domain.rules.TournamentScheduler
import com.example.ui.components.CreateTournamentWizardDialog
import com.example.ui.components.DeleteConfirmationDialog
import com.example.ui.components.TheBiGLogo
import com.example.ui.viewmodel.TournamentStatusKind
import com.example.ui.viewmodel.TournamentSummary
import com.example.ui.viewmodel.TournamentViewModel
import com.example.util.TeamCrestView
import kotlinx.coroutines.launch

@Composable
fun TournamentsScreen(
    viewModel: TournamentViewModel,
    onTournamentClick: (Long) -> Unit
) {
    val tournaments by viewModel.tournaments.collectAsStateWithLifecycle()
    val summaries by viewModel.tournamentSummaries.collectAsStateWithLifecycle()
    val allTeams by viewModel.allTeams.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var tournamentToDelete by remember { mutableStateOf<Tournament?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("create_tournament_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Crear Torneo")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(padding)
        ) {
            // Clean Editorial Top Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TheBiGLogo(size = 34.dp, showText = true)

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${tournaments.size} ${if (tournaments.size == 1) "Torneo" else "Torneos"}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (tournaments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            TheBiGLogo(size = 64.dp, showText = false)
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Aún no tienes torneos",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Crea tu primera liga, copa eliminatoria o torneo mixto con tabla automática, premios y actas en vivo.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = { showCreateDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Crear Primer Torneo", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(tournaments, key = { it.id }) { tournament ->
                        TournamentCard(
                            tournament = tournament,
                            summary = summaries[tournament.id],
                            onClick = { onTournamentClick(tournament.id) },
                            onDelete = { tournamentToDelete = tournament }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateTournamentWizardDialog(
            availableTeams = allTeams,
            existingTournamentNames = tournaments.map { it.name },
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, edition, type, durationMin, fee, playersTotal, playersField, selectedTeamIds, financesEnabled, ch, ru, sc, gk, regularTwoLeg, repTwoLeg, semiTwoLeg, financialModel, awardTiming, assisterPrize, mvpPrize, regularRounds, whatsappGroupUrl ->
                scope.launch {
                    val id = viewModel.createTournament(
                        name = name,
                        edition = edition,
                        entryFee = fee,
                        playersPerTeam = playersTotal,
                        playersOnField = playersField,
                        matchDurationMinutes = durationMin,
                        tournamentType = type,
                        awardTiming = awardTiming,
                        financesEnabled = financesEnabled,
                        prizeChampion = ch,
                        prizeRunnerUp = ru,
                        prizeScorer = sc,
                        prizeAssister = assisterPrize,
                        prizeBestGk = gk,
                        prizeMvp = mvpPrize,
                        yellowCardFine = 5.0,
                        redCardFine = 10.0,
                        minMatchesGk = 2,
                        financialModel = financialModel,
                        whatsappGroupUrl = whatsappGroupUrl,
                        isHomeAwayEnabled = regularTwoLeg,
                        regularTwoLegged = regularTwoLeg,
                        repechajeTwoLegged = repTwoLeg,
                        semiFinalsTwoLegged = semiTwoLeg,
                        regularRounds = regularRounds
                    )
                    for (tId in selectedTeamIds) {
                        viewModel.enrollTeam(id, tId, feePaid = false)
                    }
                    if (selectedTeamIds.size >= 3) {
                        val enrolled = allTeams.filter { selectedTeamIds.contains(it.id) }
                        val generatedMatches = TournamentScheduler.generateSchedule(
                            tournamentId = id,
                            tournamentType = type,
                            teams = enrolled,
                            homeAndAway = regularTwoLeg,
                            regularTwoLegged = regularTwoLeg,
                            regularRounds = regularRounds,
                            matchDurationMinutes = durationMin
                        )
                        for (m in generatedMatches) {
                            TheBiGApp.instance.repository.saveMatch(m)
                        }
                    }
                    showCreateDialog = false
                    onTournamentClick(id)
                }
            }
        )
    }

    if (tournamentToDelete != null) {
        DeleteConfirmationDialog(
            itemName = "el torneo '${tournamentToDelete!!.name}'",
            onDismiss = { tournamentToDelete = null },
            onConfirm = {
                viewModel.deleteTournament(tournamentToDelete!!.id)
                tournamentToDelete = null
            }
        )
    }
}

@Composable
private fun TournamentCard(
    tournament: Tournament,
    summary: TournamentSummary?,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val statusKind = summary?.statusKind ?: TournamentStatusKind.PLANNING
    val statusLabel = summary?.statusLabel ?: "Por Iniciar"

    val (badgeBg, badgeText) = when (statusKind) {
        TournamentStatusKind.FINISHED -> Color(0xFFF59E0B).copy(alpha = 0.18f) to Color(0xFFF59E0B)
        TournamentStatusKind.LIVE_NOW -> Color(0xFF10B981).copy(alpha = 0.20f) to Color(0xFF10B981)
        TournamentStatusKind.IN_PROGRESS -> Color(0xFF38BDF8).copy(alpha = 0.18f) to Color(0xFF38BDF8)
        TournamentStatusKind.PLANNING -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val cardBorderColor = when (statusKind) {
        TournamentStatusKind.FINISHED -> Color(0xFFF59E0B).copy(alpha = 0.45f)
        TournamentStatusKind.LIVE_NOW -> Color(0xFF10B981).copy(alpha = 0.50f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("tournament_card_${tournament.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        ),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Icon + Title/Meta + Status Pill + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = if (summary?.isChampion == true) Color(0xFFF59E0B).copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (summary?.isChampion == true) Icons.Default.EmojiEvents else Icons.Default.SportsScore,
                        contentDescription = null,
                        tint = if (summary?.isChampion == true) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tournament.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Edición ${tournament.edition} • ${formatModeName(tournament.tournamentType)} • F${tournament.playersOnField}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (statusKind == TournamentStatusKind.LIVE_NOW) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(badgeText, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = statusLabel,
                            color = badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_tournament_button_${tournament.id}")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Eliminar torneo",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Middle Leader / Champion Highlight Strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (summary?.isChampion == true) {
                    Color(0xFFF59E0B).copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (summary?.highlightTeam != null) {
                            TeamCrestView(team = summary.highlightTeam, size = 30.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.highlightLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (summary.isChampion) Color(0xFFF59E0B) else MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = summary.highlightTeam.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = summary?.highlightLabel ?: "Inscribe clubes para comenzar",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (summary != null && summary.enrolledCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "${summary.enrolledCount} eq.",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Match Progress & Financial Row
            val played = summary?.playedMatches ?: 0
            val total = summary?.totalMatches ?: 0
            val progress = if (total > 0) (played.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (total > 0) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (statusKind == TournamentStatusKind.FINISHED) Color(0xFFF59E0B) else Color(0xFF10B981),
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (total > 0) "$played de $total partidos jugados" else "Calendario pendiente",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (tournament.financesEnabled && tournament.entryFee > 0) {
                        Text(
                            text = "$${tournament.entryFee.toInt()}/${if (tournament.financialModel == "BY_PLAYER") "jug" else "eq"} • $${tournament.feePerPlayer.toInt()}/jug",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private fun formatModeName(mode: String): String {
    return when (mode) {
        TournamentModes.LEAGUE -> "Liga"
        TournamentModes.CUP -> "Copa K.O."
        TournamentModes.GROUPS_CUP -> "Grupos + Copa"
        TournamentModes.MIXED -> "Modo Mixto"
        else -> mode
    }
}
