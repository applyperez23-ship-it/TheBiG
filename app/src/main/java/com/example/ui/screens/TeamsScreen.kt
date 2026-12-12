package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.Team
import com.example.ui.components.CreateTeamWizardDialog
import com.example.ui.components.DeleteConfirmationDialog
import com.example.ui.viewmodel.TeamViewModel
import com.example.util.TeamCrestView
import com.example.util.TeamJerseyView
import kotlinx.coroutines.launch

@Composable
fun TeamsScreen(
    viewModel: TeamViewModel,
    onTeamClick: (Long) -> Unit
) {
    val teams by viewModel.teams.collectAsStateWithLifecycle()
    var showCreateDialog by remember { mutableStateOf(false) }
    var teamToDelete by remember { mutableStateOf<Team?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("create_team_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Crear Club")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (teams.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(18.dp)
                                .size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "No hay equipos registrados",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Toca '+' para registrar un club con su escudo, colores, uniforme y plantilla.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Clubes Registrados",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${teams.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    items(teams, key = { it.id }) { team ->
                        TeamCard(
                            team = team,
                            viewModel = viewModel,
                            onClick = { onTeamClick(team.id) },
                            onDelete = { teamToDelete = team }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateTeamWizardDialog(
            existingTeamNames = teams.map { it.name },
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, shortName, shieldIdx, pColor, sColor, bColor, customUri, pattern, gkColor, roster, shieldColor ->
                scope.launch {
                    try {
                        val id = viewModel.createTeam(
                            name = name,
                            shortName = shortName,
                            shieldVectorIndex = shieldIdx,
                            primaryColorHex = pColor,
                            secondaryColorHex = sColor,
                            borderColorHex = bColor,
                            customShieldUri = customUri,
                            jerseyPattern = pattern,
                            goalkeeperColorHex = gkColor,
                            shieldPrimaryColorHex = shieldColor
                        )
                        for (dp in roster) {
                            viewModel.addPlayer(
                                teamId = id,
                                name = dp.name,
                                dorsal = dp.number,
                                isGoalkeeper = dp.isGoalkeeper,
                                feePaid = false,
                                isCaptain = dp.isCaptain
                            )
                        }
                        showCreateDialog = false
                        onTeamClick(id)
                    } catch (e: Exception) {
                        errorMessage = e.message ?: "No se pudo crear el club"
                    }
                }
            }
        )
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Nombre Duplicado o Inválido", fontWeight = FontWeight.Bold) },
            text = { Text(errorMessage ?: "") },
            confirmButton = {
                Button(onClick = { errorMessage = null }) {
                    Text("Entendido")
                }
            }
        )
    }

    if (teamToDelete != null) {
        DeleteConfirmationDialog(
            itemName = "al club '${teamToDelete!!.name}' y toda su plantilla",
            onDismiss = { teamToDelete = null },
            onConfirm = {
                viewModel.deleteTeam(teamToDelete!!.id)
                teamToDelete = null
            }
        )
    }
}

@Composable
private fun TeamCard(
    team: Team,
    viewModel: TeamViewModel,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val playersFlow = remember(team.id) { viewModel.getPlayersForTeam(team.id) }
    val players by playersFlow.collectAsStateWithLifecycle()
    val captain = remember(players) { players.firstOrNull { it.isCaptain } }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("team_card_${team.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamCrestView(
                shieldIndex = team.shieldVectorIndex,
                primaryColorHex = team.primaryColorHex,
                secondaryColorHex = team.secondaryColorHex,
                borderColorHex = team.borderColorHex,
                shortName = team.shortName,
                customShieldUri = team.customShieldUri,
                size = 50.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = team.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "[${team.shortName}] • ${players.size} jugadores",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (captain != null) {
                    Text(
                        text = "(C) Capitán: ${captain.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            TeamJerseyView(
                team = team,
                isGoalkeeper = false,
                dorsal = null,
                size = 36.dp
            )

            Spacer(modifier = Modifier.width(4.dp))

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_team_button_${team.id}")
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Eliminar club",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

