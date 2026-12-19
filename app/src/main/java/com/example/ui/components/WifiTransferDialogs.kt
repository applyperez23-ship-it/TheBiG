package com.example.ui.components

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TheBiGApp
import com.example.data.local.entity.Tournament
import com.example.util.DiscoveredTheBiGPeer
import com.example.util.LocalWifiTransferManager
import com.example.util.TheBiGBackupHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun QrMultiBackupShareDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var tournaments by remember { mutableStateOf<List<Tournament>>(emptyList()) }
    var selectedTournamentId by remember { mutableStateOf<Long?>(null) } // null = Full DB
    var includeImages by remember { mutableStateOf(false) }
    var qrChunks by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        tournaments = withContext(Dispatchers.IO) {
            TheBiGApp.instance.repository.getAllTournamentsOnce()
        }
    }

    LaunchedEffect(selectedTournamentId, includeImages, tournaments) {
        isLoading = true
        currentIndex = 0
        qrChunks = withContext(Dispatchers.IO) {
            val repo = TheBiGApp.instance.repository
            val json = if (selectedTournamentId != null) {
                repo.exportTournamentToJson(selectedTournamentId!!, context, includeImages = includeImages)
            } else {
                repo.exportDatabaseToJson(context, includeImages = includeImages)
            }
            TheBiGBackupHelper.generateQrChunks(json, maxChunkLen = 1050)
        }
        isLoading = false
    }

    val currentPayload = qrChunks.getOrNull(currentIndex)
    val qrBitmap = remember(currentPayload) {
        currentPayload?.let { payload ->
            try {
                TheBiGBackupHelper.generateQrBitmap(payload, 560)
            } catch (_: Exception) {
                null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transferir Datos por QR", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (tournaments.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTournamentId == null,
                            onClick = { selectedTournamentId = null },
                            label = { Text("Todo", fontSize = 11.sp) }
                        )
                        tournaments.take(2).forEach { t ->
                            FilterChip(
                                selected = selectedTournamentId == t.id,
                                onClick = { selectedTournamentId = t.id },
                                label = { Text(t.name.take(10), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Incluir escudos y fotos (más QRs)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = includeImages,
                        onCheckedChange = { includeImages = it }
                    )
                }

                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                    Text("Generando paquete QR comprimido...", fontSize = 12.sp)
                } else {
                    Text(
                        text = if (qrChunks.size <= 1) {
                            "Escanea este código QR único desde otro teléfono con TheBiG."
                        } else {
                            "Paquete dividido en ${qrChunks.size} códigos QR. Escanea cada parte con el escáner de TheBiG (${currentIndex + 1}/${qrChunks.size})."
                        },
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    qrBitmap?.let { bmp ->
                        Box(
                            modifier = Modifier
                                .size(230.dp)
                                .background(Color.White, RoundedCornerShape(12.dp))
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Código QR de respaldo TheBiG",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (qrChunks.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { if (currentIndex > 0) currentIndex-- },
                                enabled = currentIndex > 0
                            ) {
                                Text("Anterior", fontSize = 12.sp)
                            }
                            Text(
                                text = "QR ${currentIndex + 1} / ${qrChunks.size}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Button(
                                onClick = { if (currentIndex < qrChunks.lastIndex) currentIndex++ },
                                enabled = currentIndex < qrChunks.lastIndex
                            ) {
                                Text("Siguiente", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
fun WifiSendBackupDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val transferManager = remember(context) { LocalWifiTransferManager(context) }
    var tournaments by remember { mutableStateOf<List<Tournament>>(emptyList()) }
    var teams by remember { mutableStateOf<List<com.example.data.local.entity.Team>>(emptyList()) }
    var exportScope by remember { mutableStateOf("FULL") } // FULL, CLUBS, TOURNAMENTS
    var selectedTournamentIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedTeamIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var hostIp by remember { mutableStateOf<String?>(null) }
    var hostPort by remember { mutableIntStateOf(0) }
    var clientsServed by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("Preparando servidor Wi-Fi / Hotspot...") }

    DisposableEffect(Unit) {
        onDispose {
            transferManager.release()
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val repo = TheBiGApp.instance.repository
            tournaments = repo.getAllTournamentsOnce()
            teams = repo.getAllTeamsOnce()
        }
    }

    LaunchedEffect(exportScope, selectedTournamentIds, selectedTeamIds, tournaments, teams) {
        statusText = "Empaquetando datos, escudos y fotos..."
        val payloadStr = withContext(Dispatchers.IO) {
            val repo = TheBiGApp.instance.repository
            when (exportScope) {
                "CLUBS" -> {
                    val ids = if (selectedTeamIds.isEmpty()) teams.map { it.id }.toSet() else selectedTeamIds
                    repo.exportSelectedClubsToJson(ids, context, includeImages = true)
                }
                "TOURNAMENTS" -> {
                    val ids = if (selectedTournamentIds.isEmpty()) tournaments.map { it.id }.toSet() else selectedTournamentIds
                    repo.exportSelectedTournamentsToJson(ids, context, includeImages = true)
                }
                else -> repo.exportDatabaseToJson(context, includeImages = true)
            }
        }
        val bytes = payloadStr.toByteArray(Charsets.UTF_8)
        transferManager.startHosting(
            deviceLabel = Build.MODEL ?: "TheBiG",
            payloadBytes = bytes,
            onReady = { ip, port ->
                hostIp = ip
                hostPort = port
                statusText = "Listo en Wi-Fi / Hotspot (${bytes.size / 1024} KB)"
            },
            onClientServed = { clientsServed++ },
            onError = { err -> statusText = err }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF10B981))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Enviar por Wi-Fi / Hotspot", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Conecta ambos teléfonos al mismo Wi-Fi o Zona Portátil.\n2. Elige qué enviar y abre «Recibir Wi-Fi» en el otro teléfono.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("FULL" to "Todo", "CLUBS" to "Clubes", "TOURNAMENTS" to "Torneos").forEach { (key, lbl) ->
                        FilterChip(
                            selected = exportScope == key,
                            onClick = { exportScope = key },
                            label = { Text(lbl, fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (exportScope == "CLUBS" && teams.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Selecciona clubes (vacío = todos):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        teams.forEach { tm ->
                            val checked = selectedTeamIds.contains(tm.id)
                            FilterChip(
                                selected = checked,
                                onClick = {
                                    selectedTeamIds = if (checked) selectedTeamIds - tm.id else selectedTeamIds + tm.id
                                },
                                label = { Text(tm.name, fontSize = 11.sp) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (exportScope == "TOURNAMENTS" && tournaments.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Selecciona torneos (incluye sus clubes):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        tournaments.forEach { tr ->
                            val checked = selectedTournamentIds.contains(tr.id)
                            FilterChip(
                                selected = checked,
                                onClick = {
                                    selectedTournamentIds = if (checked) selectedTournamentIds - tr.id else selectedTournamentIds + tr.id
                                },
                                label = { Text(tr.name, fontSize = 11.sp) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hostIp != null && hostPort > 0) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Dirección directa (misma Wi-Fi / Hotspot):", fontSize = 11.sp)
                            Text(
                                text = "$hostIp:$hostPort",
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (clientsServed > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Transferencias completadas: $clientsServed", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Finalizar") }
        }
    )
}

@Composable
fun HotspotLiveSpectatorDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { com.example.util.HotspotLiveSpectatorManager(context) }
    val discovered by manager.discoveredHosts.collectAsStateWithLifecycle(emptyList())
    val snapshot by manager.receivedSnapshot.collectAsStateWithLifecycle(null)
    var manualAddress by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Buscando partidos en vivo por Hotspot / Wi-Fi...") }
    var isConnected by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        manager.startDiscovery(onError = { statusText = it })
        onDispose {
            manager.release()
        }
    }

    fun connect(host: String, port: Int) {
        statusText = "Conectando a $host:$port..."
        isConnected = true
        scope.launch {
            manager.subscribeToHost(host, port) {
                isConnected = false
                statusText = "Conexión finalizada."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF10B981))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Partido en Vivo (Hotspot)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val snap = snapshot
                if (snap != null && isConnected) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${snap.tournamentName} • ${snap.period}",
                                fontSize = 11.sp,
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${snap.clockText}${if (snap.addedTimeSeconds > 0) " +${snap.addedTimeSeconds / 60}'" else ""}",
                                fontSize = 18.sp,
                                color = Color(0xFFF59E0B),
                                fontWeight = FontWeight.Black
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(snap.homeName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                                Text("${snap.homeScore} - ${snap.awayScore}", color = Color(0xFF10B981), fontWeight = FontWeight.Black, fontSize = 26.sp)
                                Text(snap.awayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            }
                            if (snap.homePenalties != null && snap.awayPenalties != null) {
                                Text("Penaltis: ${snap.homePenalties} - ${snap.awayPenalties}", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Button(
                        onClick = {
                            com.example.util.HotspotLiveSpectatorManager.pinScoreNotification(context, snap)
                            Toast.makeText(context, "Marcador fijado en notificación", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pin_spectator_notification_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Text("Fijar marcador en notificación", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    if (snap.events.isNotEmpty()) {
                        Text("Eventos recientes", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        snap.events.asReversed().forEach { ev ->
                            Text("${ev.minute}' • ${ev.label}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Text(statusText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    discovered.forEach { peer ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { connect(peer.host, peer.port) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.serviceName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("${peer.host}:${peer.port}", fontSize = 11.sp)
                                }
                                Text("Ver", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = manualAddress,
                        onValueChange = { manualAddress = it },
                        label = { Text("IP:Puerto del árbitro") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (manualAddress.contains(":")) {
                        Button(
                            onClick = {
                                val parts = manualAddress.trim().split(":")
                                val host = parts.getOrNull(0)?.trim().orEmpty()
                                val port = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
                                if (host.isNotBlank() && port > 0) connect(host, port)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Conectar")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
fun WifiReceiveBackupDialog(
    onDismiss: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onPayloadReceived: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val transferManager = remember(context) { LocalWifiTransferManager(context) }
    val peers = remember { mutableStateListOf<DiscoveredTheBiGPeer>() }
    var manualAddress by remember { mutableStateOf("") }
    var isDownloading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Buscando dispositivos TheBiG en la misma red Wi-Fi...") }

    fun startSearch() {
        peers.clear()
        statusText = "Buscando dispositivos TheBiG en la misma red Wi-Fi..."
        transferManager.startDiscovery(
            onPeerFound = { peer ->
                if (peers.none { it.host == peer.host && it.port == peer.port }) {
                    peers.add(peer)
                    statusText = "Dispositivos encontrados: ${peers.size}"
                }
            },
            onError = { err ->
                statusText = err
            }
        )
    }

    DisposableEffect(Unit) {
        startSearch()
        onDispose {
            transferManager.release()
        }
    }

    fun connectAndReceive(host: String, port: Int) {
        if (isDownloading) return
        isDownloading = true
        scope.launch {
            val payload = transferManager.receiveFromPeer(host, port)
            isDownloading = false
            if (!payload.isNullOrBlank()) {
                onPayloadReceived(payload)
            } else {
                Toast.makeText(context, "No se pudo recibir datos de $host:$port", Toast.LENGTH_LONG).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF38BDF8))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Recibir por Wi-Fi Local", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusText,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { startSearch() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualizar búsqueda")
                    }
                }

                if (isDownloading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Descargando paquete .tb con imágenes...", fontSize = 12.sp)
                    }
                }

                peers.forEach { peer ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { connectAndReceive(peer.host, peer.port) },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.serviceName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("${peer.host}:${peer.port}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("Conectar", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Button(
                    onClick = {
                        onDismiss()
                        onOpenQrScanner()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("wifi_scan_qr_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Escanear QR del Emisor", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                OutlinedTextField(
                    value = manualAddress,
                    onValueChange = { manualAddress = it },
                    label = { Text("O escribe IP:Puerto (ej. 192.168.1.15:48621)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (manualAddress.contains(":")) {
                    Button(
                        onClick = {
                            val parts = manualAddress.trim().split(":")
                            val host = parts.getOrNull(0)?.trim().orEmpty()
                            val port = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
                            if (host.isNotBlank() && port > 0) {
                                connectAndReceive(host, port)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Conectar por IP", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
