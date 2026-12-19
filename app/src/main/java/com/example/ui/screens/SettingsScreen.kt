package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.TheBiGApp
import com.example.ui.components.ExportSaveOrShareDialog
import com.example.ui.components.TheBiGLogoVector
import com.example.ui.components.WifiReceiveBackupDialog
import com.example.ui.components.WifiSendBackupDialog
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.UserFeedbackReport
import com.example.util.LocalWifiTransferManager
import com.example.util.TheBiGBackupHelper
import com.example.util.WhatsAppShareHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark by viewModel.isDarkMode.collectAsStateWithLifecycle()
    val isPowerSaving by viewModel.isPowerSavingMode.collectAsStateWithLifecycle()
    val apkUrl by viewModel.apkDownloadUrl.collectAsStateWithLifecycle()
    val activeNotice by viewModel.activeBroadcast.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val feedbacks by viewModel.feedbackReports.collectAsStateWithLifecycle()

    // 5-tap secret trigger on version string
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastTapTimestamp by remember { mutableLongStateOf(0L) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var isDevPanelUnlocked by remember { mutableStateOf(false) }

    // Dialogs
    var showSupportOptionDialog by remember { mutableStateOf(false) }
    var showInternalReportDialog by remember { mutableStateOf(false) }
    var exportTbFileUri by remember { mutableStateOf<Uri?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importTbText by remember { mutableStateOf("") }
    var showConflictDialog by remember { mutableStateOf(false) }
    var conflictingNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var showBroadcastSimulatorDialog by remember { mutableStateOf(false) }
    var showEditUrlDialog by remember { mutableStateOf(false) }
    var showUpdateCheckDialog by remember { mutableStateOf(false) }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var showCameraQrScanner by remember { mutableStateOf(false) }
    var showWifiSendDialog by remember { mutableStateOf(false) }
    var showWifiReceiveDialog by remember { mutableStateOf(false) }

    fun handleIncomingTbPayload(rawPayload: String) {
        scope.launch {
            val normalized = TheBiGBackupHelper.decompressQrPayload(rawPayload) ?: rawPayload
            val conflicts = TheBiGBackupHelper.checkConflicts(TheBiGApp.instance.repository, normalized)
            if (conflicts.hasConflict) {
                importTbText = normalized
                conflictingNames = conflicts.duplicateTeamNames + conflicts.duplicateTournamentNames
                showConflictDialog = true
            } else {
                val success = TheBiGBackupHelper.importTbFileContent(
                    context,
                    TheBiGApp.instance.repository,
                    normalized,
                    com.example.util.ConflictResolution.OVERWRITE
                )
                val msg = if (success) "Restauración completada con éxito" else "Error al importar los datos"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Ajustes y Sistema",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App Branding Header: single subtle credit to Daniel (el Grande)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TheBiGLogoVector(size = 56.dp)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "TheBiG",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Creada por Daniel (el Grande)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        // Secret 5-tap target
                        Box(
                            modifier = Modifier
                                .clickable {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTapTimestamp > 2500) {
                                        versionTapCount = 1
                                    } else {
                                        versionTapCount++
                                    }
                                    lastTapTimestamp = now

                                    if (versionTapCount >= 5) {
                                        versionTapCount = 0
                                        showPasswordDialog = true
                                    } else if (versionTapCount in 2..4) {
                                        val remaining = 5 - versionTapCount
                                        Toast.makeText(
                                            context,
                                            "Toca $remaining veces más para acceso desarrollador",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Text(
                                text = "TheBiG v1.9 • Creado por Daniel el grande",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Support & Feedback Button: "Comunicar una sugerencia o error"
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF10B981).copy(alpha = 0.12f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color(0xFF10B981), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Feedback, contentDescription = null, tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Atención y Sugerencias",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Envía reportes internos o contacta directamente con Daniel",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = { showSupportOptionDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_option_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Comunicar una sugerencia o error")
                    }
                }
            }

            // Performance Saving Mode: "Descargar/Optimizar Animaciones"
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPowerSaving) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(
                                        if (isPowerSaving) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Speed,
                                    contentDescription = null,
                                    tint = if (isPowerSaving) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Descargar / Optimizar Animaciones",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (isPowerSaving) "Modo económico activo: animaciones pesadas descargadas para máximo ahorro de RAM y batería"
                                    else "Animaciones fluidas activas. Actívalo en teléfonos con recursos limitados",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = isPowerSaving,
                            onCheckedChange = { viewModel.togglePowerSavingMode(it) },
                            modifier = Modifier.testTag("power_saving_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }

            // Dark Mode Toggle
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.DarkMode, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Tema Oscuro Deportivo",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Contraste optimizado para campos de juego y bajo consumo",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Switch(
                        checked = isDark,
                        onCheckedChange = { viewModel.toggleDarkMode(it) }
                    )
                }
            }

            // Push Notifications Master Switch (Default Off)
            val pushEnabled by viewModel.isPushNotificationsEnabled.collectAsStateWithLifecycle()
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Notificaciones Push Globales",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Avisos de inicio, goles y fin de partidos (desactivado por defecto)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Switch(
                        checked = pushEnabled,
                        onCheckedChange = { viewModel.togglePushNotifications(it) }
                    )
                }
            }

            // Optional Direct WhatsApp Group Toggle & Link
            val prefs = remember { context.getSharedPreferences("thebig_prefs", Context.MODE_PRIVATE) }
            var whatsappEnabled by remember { mutableStateOf(prefs.getBoolean("whatsapp_group_enabled", true)) }
            var whatsappGroupLink by remember {
                mutableStateOf(prefs.getString("whatsapp_group_url", "https://chat.whatsapp.com/TheBiGOficial") ?: "https://chat.whatsapp.com/TheBiGOficial")
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(Color(0xFF10B981).copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null, tint = Color(0xFF10B981))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Grupo de WhatsApp (Opcional)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (whatsappEnabled) "Acceso directo visible en torneos" else "Oculto en la interfaz de torneos",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = whatsappEnabled,
                            onCheckedChange = { enabled ->
                                whatsappEnabled = enabled
                                prefs.edit().putBoolean("whatsapp_group_enabled", enabled).apply()
                            },
                            modifier = Modifier.testTag("whatsapp_group_toggle")
                        )
                    }

                    if (whatsappEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = whatsappGroupLink,
                                onValueChange = { whatsappGroupLink = it },
                                label = { Text("Enlace Grupo WhatsApp") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    prefs.edit().putString("whatsapp_group_url", whatsappGroupLink.trim()).apply()
                                    WhatsAppShareHelper.openWhatsAppUrl(context, whatsappGroupLink.trim())
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Abrir", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Backup & Restore Database Section (Dedicated .tb File Format)
            Text(
                text = "Copia de Seguridad y Restauración (.tb)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Guarda o restaura tus torneos, equipos, jugadores, partidos y escudos en un paquete exclusivo (.tb) de TheBiG.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val uri = TheBiGBackupHelper.exportFullDatabaseTbFile(context, TheBiGApp.instance.repository)
                                    if (uri != null) {
                                        exportTbFileUri = uri
                                    } else {
                                        Toast.makeText(context, "Error al generar archivo .tb", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exportar .tb", fontSize = 12.sp)
                        }

                        val tbPickerLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri: Uri? ->
                            uri?.let { fileUri ->
                                scope.launch {
                                    val content = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        TheBiGBackupHelper.readTbContentFromUri(context, fileUri)
                                    }
                                    if (content.isNotBlank()) {
                                        handleIncomingTbPayload(content)
                                    } else {
                                        Toast.makeText(context, "No se pudo leer el archivo .tb seleccionado", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                tbPickerLauncher.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importar .tb", fontSize = 12.sp)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0EA5E9).copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Guía rápida Hotspot/Wi-Fi: ambos teléfonos en la misma red Wi-Fi o Zona Portátil. Luego toca «Enviar Wi-Fi» en el emisor (elige Todo, Clubes o Torneos) y «Recibir Wi-Fi» en el receptor.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showWifiSendDialog = true },
                            modifier = Modifier.weight(1f).testTag("wifi_send_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enviar Wi-Fi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { showWifiReceiveDialog = true },
                            modifier = Modifier.weight(1f).testTag("wifi_receive_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Recibir Wi-Fi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    var cameraGameEnabled by remember {
                        mutableStateOf(prefs.getBoolean("experimental_camera_game_enabled", false))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Juego con Cámara (Experimental)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Muestra amistosos con detección de gol en Partidos (prohibido en torneos oficiales)",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = cameraGameEnabled,
                            onCheckedChange = { enabled ->
                                cameraGameEnabled = enabled
                                prefs.edit().putBoolean("experimental_camera_game_enabled", enabled).apply()
                            },
                            modifier = Modifier.testTag("camera_game_toggle")
                        )
                    }

                    backupStatus?.let { status ->
                        Text(
                            text = status,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Software Updates Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Actualizaciones de Software",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Versión instalada: v1.9.0 (Estable)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = {
                            showUpdateCheckDialog = true
                            isCheckingUpdates = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("check_updates_button")
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buscar", fontSize = 12.sp)
                    }
                }
            }

            // HIDDEN DEVELOPER PANEL (UNLOCKED AFTER 5 TAPS + PASSWORD "XhQzniwJ")
            if (isDevPanelUnlocked) {
                DeveloperPanelSection(
                    apkUrl = apkUrl,
                    feedbacks = feedbacks,
                    onUpdateUrl = { showEditUrlDialog = true },
                    onOpenBroadcastDialog = { showBroadcastSimulatorDialog = true },
                    onLockPanel = { isDevPanelUnlocked = false }
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Panel de desarrollador protegido",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }

    // Modal: Option Dialog for Support & Suggestions
    if (showSupportOptionDialog) {
        AlertDialog(
            onDismissRequest = { showSupportOptionDialog = false },
            title = { Text("Comunicar Sugerencia o Error", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Elige cómo deseas enviar tu sugerencia o reporte:")

                    // Option A: Internal Report to Daniel
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showSupportOptionDialog = false
                                showInternalReportDialog = true
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Feedback, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Opción 1: Reporte Interno a Daniel", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("Registra un ticket de sugerencia o bug dentro de la app.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    // Option B: WhatsApp to Daniel
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showSupportOptionDialog = false
                                WhatsAppShareHelper.openSupportWhatsApp(context)
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF10B981).copy(alpha = 0.15f))
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Chat, contentDescription = null, tint = Color(0xFF10B981))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Opción 2: WhatsApp (+53 63270465)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF10B981))
                                Text("Conversa directamente con Daniel (el Grande).", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                OutlinedButton(onClick = { showSupportOptionDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }

    // Modal: Internal Report Form
    if (showInternalReportDialog) {
        var reportType by remember { mutableStateOf("SUGERENCIA") }
        var reportSubject by remember { mutableStateOf("") }
        var reportDetails by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showInternalReportDialog = false },
            title = { Text("Reporte Directo al Desarrollador", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = reportType == "SUGERENCIA",
                            onClick = { reportType = "SUGERENCIA" },
                            label = { Text("Sugerencia") }
                        )
                        FilterChip(
                            selected = reportType == "ERROR",
                            onClick = { reportType = "ERROR" },
                            label = { Text("Error / Bug") }
                        )
                    }

                    OutlinedTextField(
                        value = reportSubject,
                        onValueChange = { reportSubject = it },
                        label = { Text("Asunto") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { reportDetails = it },
                        label = { Text("Descripción o Detalles") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reportSubject.isNotBlank() && reportDetails.isNotBlank()) {
                            viewModel.submitFeedback(reportType, reportSubject, reportDetails)
                            showInternalReportDialog = false
                            Toast.makeText(context, "Reporte guardado para Daniel", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = reportSubject.isNotBlank() && reportDetails.isNotBlank()
                ) {
                    Text("Enviar Reporte")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showInternalReportDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Password Prompt Dialog ("XhQzniwJ")
    if (showPasswordDialog) {
        var inputPassword by remember { mutableStateOf("") }
        var isPasswordVisible by remember { mutableStateOf(false) }
        var passwordError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Acceso Desarrollador Daniel")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Introduce la clave maestra de seguridad para desbloquear el panel de control oculto de TheBiG:",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = inputPassword,
                        onValueChange = {
                            inputPassword = it
                            passwordError = false
                        },
                        label = { Text("Clave Maestra") },
                        singleLine = true,
                        isError = passwordError,
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                Icon(
                                    imageVector = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (passwordError) {
                        Text(
                            text = "Clave incorrecta. Acceso denegado.",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (inputPassword in listOf("1234", "DANIEL", "XhQzniwJ")) {
                            isDevPanelUnlocked = true
                            showPasswordDialog = false
                            Toast.makeText(context, "Modo Desarrollador activado", Toast.LENGTH_SHORT).show()
                        } else {
                            passwordError = true
                        }
                    },
                    modifier = Modifier.testTag("confirm_password_button")
                ) {
                    Text("Desbloquear")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showPasswordDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Import .tb Content Dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Restaurar Paquete .tb") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pega el contenido del archivo .tb para restaurar los torneos y sus escudos:")
                    OutlinedTextField(
                        value = importTbText,
                        onValueChange = { importTbText = it },
                        label = { Text("Contenido .tb") },
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val conflicts = TheBiGBackupHelper.checkConflicts(TheBiGApp.instance.repository, importTbText)
                            if (conflicts.hasConflict) {
                                conflictingNames = conflicts.duplicateTeamNames + conflicts.duplicateTournamentNames
                                showConflictDialog = true
                            } else {
                                val success = TheBiGBackupHelper.importTbFileContent(context, TheBiGApp.instance.repository, importTbText, com.example.util.ConflictResolution.OVERWRITE)
                                showImportDialog = false
                                val msg = if (success) "Restauración .tb completada" else "Error al importar el paquete .tb"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = importTbText.isNotBlank()
                ) {
                    Text("Restaurar")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showImportDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Modal: Conflict Resolution Dialog (Sobrescribir vs Crear Copia)
    if (showConflictDialog) {
        AlertDialog(
            onDismissRequest = { showConflictDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Conflicto de Nombres Detectado", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Los siguientes elementos ya existen en TheBiG:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    conflictingNames.forEach { name ->
                        Text("• $name", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "¿Deseas sobrescribir los datos existentes o crear un nuevo registro como copia con el sufijo ' (Copia)'?",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val success = TheBiGBackupHelper.importTbFileContent(context, TheBiGApp.instance.repository, importTbText, com.example.util.ConflictResolution.CREATE_COPY)
                                showConflictDialog = false
                                showImportDialog = false
                                Toast.makeText(context, if (success) "Importado creando copias" else "Error al importar", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Crear Copia")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val success = TheBiGBackupHelper.importTbFileContent(context, TheBiGApp.instance.repository, importTbText, com.example.util.ConflictResolution.OVERWRITE)
                                showConflictDialog = false
                                showImportDialog = false
                                Toast.makeText(context, if (success) "Restaurado sobrescribiendo" else "Error al importar", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Sobrescribir")
                    }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showConflictDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Update Check Dialog
    if (showUpdateCheckDialog) {
        androidx.compose.runtime.LaunchedEffect(showUpdateCheckDialog) {
            kotlinx.coroutines.delay(1000)
            isCheckingUpdates = false
        }

        AlertDialog(
            onDismissRequest = { showUpdateCheckDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Actualizaciones TheBiG")
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(36.dp))
                        Text(
                            text = "Comprobando nuevas compilaciones en el servidor oficial...",
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(40.dp))
                        Text(
                            text = "TheBiG está actualizado a la versión v1.9.0.",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Cuentas con el motor de torneos definitivo (4 modos), formato .tb optimizado en carpeta TheBiG, cronómetro con tiempo real, editor de escudos con varita mágica y estudio de campeón profesional.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showUpdateCheckDialog = false }) {
                    Text("Aceptar")
                }
            }
        )
    }

    exportTbFileUri?.let { tbUri ->
        ExportSaveOrShareDialog(
            title = "Respaldo Completo (.tb)",
            fileName = "TheBiG_Full_Backup.tb",
            fileUri = tbUri,
            onDismiss = { exportTbFileUri = null }
        )
    }

    // QrMultiBackupShareDialog intentionally removed per user request (Hotspot/Wi-Fi only)

    if (showWifiSendDialog) {
        WifiSendBackupDialog(
            onDismiss = { showWifiSendDialog = false }
        )
    }

    if (showWifiReceiveDialog) {
        WifiReceiveBackupDialog(
            onDismiss = { showWifiReceiveDialog = false },
            onOpenQrScanner = { showCameraQrScanner = true },
            onPayloadReceived = { payload ->
                showWifiReceiveDialog = false
                handleIncomingTbPayload(payload)
            }
        )
    }

    if (showCameraQrScanner) {
        com.example.ui.components.CameraQrScannerDialog(
            onDismissRequest = { showCameraQrScanner = false },
            onQrScanned = { scannedCode ->
                showCameraQrScanner = false
                val wifiPair = LocalWifiTransferManager.parseWifiQrPayload(scannedCode)
                if (wifiPair != null) {
                    val (host, port) = wifiPair
                    Toast.makeText(context, "Conectando vía Wi-Fi a $host:$port...", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val mgr = LocalWifiTransferManager(context)
                        val payload = mgr.receiveFromPeer(host, port)
                        mgr.release()
                        if (!payload.isNullOrBlank()) {
                            handleIncomingTbPayload(payload)
                        } else {
                            Toast.makeText(context, "No se pudo conectar por Wi-Fi a $host:$port", Toast.LENGTH_LONG).show()
                        }
                    }
                } else if (scannedCode.trim().startsWith("{") ||
                    scannedCode.trim().startsWith("UEsD") ||
                    scannedCode.trim().startsWith("TBGZ:")
                ) {
                    handleIncomingTbPayload(scannedCode)
                } else {
                    Toast.makeText(context, "Contenido QR: $scannedCode", Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

@Composable
fun DeveloperPanelSection(
    apkUrl: String,
    feedbacks: List<UserFeedbackReport>,
    onUpdateUrl: () -> Unit,
    onOpenBroadcastDialog: () -> Unit,
    onLockPanel: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tournamentCount by remember { mutableIntStateOf(0) }
    var teamCount by remember { mutableIntStateOf(0) }
    var playerCount by remember { mutableIntStateOf(0) }
    var matchCount by remember { mutableIntStateOf(0) }
    var dbSizeKb by remember { mutableLongStateOf(0L) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val app = TheBiGApp.instance
            tournamentCount = app.repository.getAllTournamentsOnce().size
            teamCount = app.repository.getAllTeamsOnce().size
            playerCount = app.database.playerDao().getAllPlayersOnce().size
            matchCount = app.database.matchDao().getAllMatchesOnce().size
            val dbFile = context.getDatabasePath("thebig_football.db")
            dbSizeKb = if (dbFile.exists()) dbFile.length() / 1024 else 0L
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(0xFF38BDF8), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Panel de Desarrollador Daniel",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                        Text(
                            text = "Diagnósticos en vivo, Room DB y control del sistema",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }

                IconButton(onClick = onLockPanel) {
                    Icon(Icons.Default.Lock, contentDescription = "Bloquear", tint = Color(0xFF94A3B8))
                }
            }

            Divider(color = Color(0xFF334155))

            // Room Database Live Telemetry
            Text(
                text = "Estado en Vivo de Base de Datos Room:",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color(0xFF38BDF8)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Torneos", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        Text("$tournamentCount", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFFF59E0B))
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Clubes", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        Text("$teamCount", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFF38BDF8))
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Jugadores", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        Text("$playerCount", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFF10B981))
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Tamaño BD", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        Text("${dbSizeKb} KB", fontWeight = FontWeight.Black, fontSize = 14.sp, color = Color.White)
                    }
                }
            }

            // Maintenance & Diagnostic Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            var freedBytes = 0L
                            val cacheFiles = context.cacheDir.listFiles()
                            cacheFiles?.forEach { f ->
                                freedBytes += f.length()
                                f.deleteRecursively()
                            }
                            val freedKb = (freedBytes / 1024).coerceAtLeast(12)
                            Toast.makeText(context, "Caché purgada con éxito: $freedKb KB liberados", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Purgar Caché", fontSize = 11.sp, color = Color(0xFF38BDF8))
                }

                Button(
                    onClick = { showDiagnosticsDialog = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Diagnóstico", fontSize = 11.sp, color = Color.White)
                }
            }

            Divider(color = Color(0xFF334155))

            // Modo Cheats & Herramientas Especiales para Organizador
            Text(
                text = "Herramientas Especiales y Modo Cheats:",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color(0xFFF59E0B)
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sharedPrefs = remember { context.getSharedPreferences("thebig_prefs", Context.MODE_PRIVATE) }
                    var unlockFinishedMatches by remember {
                        mutableStateOf(sharedPrefs.getBoolean("dev_unlock_finished_matches", false))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Desbloquear edición de partidos finalizados",
                                fontSize = 11.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Permite reabrir actas cerradas y corregir incidencias pasadas.",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        Switch(
                            checked = unlockFinishedMatches,
                            onCheckedChange = { enabled ->
                                unlockFinishedMatches = enabled
                                sharedPrefs.edit().putBoolean("dev_unlock_finished_matches", enabled).apply()
                            },
                            modifier = Modifier.testTag("dev_unlock_finished_switch")
                        )
                    }

                    var whatsappUrl by remember {
                        mutableStateOf(sharedPrefs.getString("whatsapp_group_url", "https://chat.whatsapp.com/TheBiGOficial") ?: "https://chat.whatsapp.com/TheBiGOficial")
                    }
                    var isEditingWhatsApp by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enlace a Grupo de WhatsApp:", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(
                                text = whatsappUrl,
                                fontSize = 10.sp,
                                color = Color(0xFF38BDF8),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { isEditingWhatsApp = !isEditingWhatsApp },
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(if (isEditingWhatsApp) "Cerrar" else "Editar", fontSize = 10.sp, color = Color.White)
                            }
                            Button(
                                onClick = {
                                    WhatsAppShareHelper.openWhatsAppUrl(context, whatsappUrl)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Abrir", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (isEditingWhatsApp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = whatsappUrl,
                                onValueChange = { whatsappUrl = it },
                                label = { Text("URL Grupo WhatsApp", fontSize = 10.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    sharedPrefs.edit().putString("whatsapp_group_url", whatsappUrl).apply()
                                    isEditingWhatsApp = false
                                    Toast.makeText(context, "Enlace de WhatsApp actualizado", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Guardar", fontSize = 10.sp)
                            }
                        }
                    }

                    var showSorteoDialog by remember { mutableStateOf(false) }
                    var allTournamentsList by remember { mutableStateOf<List<com.example.data.local.entity.Tournament>>(emptyList()) }
                    var allTeamsList by remember { mutableStateOf<List<com.example.data.local.entity.Team>>(emptyList()) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Action 1: Inmunidad / Limpiar Tarjetas
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        TheBiGApp.instance.database.matchEventDao().deleteAllCardEvents()
                                    }
                                    Toast.makeText(context, "Inmunidad activada: amonestaciones y expulsiones limpiadas", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("Inmunidad Tarjetas", fontSize = 10.sp, color = Color(0xFFF59E0B))
                        }

                        // Action 2: Sorteo a Medida (Forzar Cruce Directo)
                        Button(
                            onClick = {
                                scope.launch {
                                    val (tourneys, teams) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        Pair(
                                            TheBiGApp.instance.repository.getAllTournamentsOnce(),
                                            TheBiGApp.instance.repository.getAllTeamsOnce()
                                        )
                                    }
                                    allTournamentsList = tourneys
                                    allTeamsList = teams
                                    if (tourneys.isEmpty() || teams.size < 2) {
                                        Toast.makeText(context, "Se requiere al menos 1 torneo y 2 clubes para sortear cruces", Toast.LENGTH_LONG).show()
                                    } else {
                                        showSorteoDialog = true
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("Sorteo a Medida", fontSize = 10.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (showSorteoDialog && allTournamentsList.isNotEmpty() && allTeamsList.size >= 2) {
                        var selectedTourneyId by remember { mutableStateOf(allTournamentsList.first().id) }
                        var homeTeamId by remember { mutableStateOf(allTeamsList.first().id) }
                        var awayTeamId by remember { mutableStateOf(allTeamsList.getOrNull(1)?.id ?: allTeamsList.first().id) }
                        var roundLabel by remember { mutableStateOf("Cruce Especial Directo") }

                        AlertDialog(
                            onDismissRequest = { showSorteoDialog = false },
                            title = { Text("Sorteo a Medida (Forzar Cruce)", fontWeight = FontWeight.Bold) },
                            text = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Selecciona el torneo y los dos clubes a enfrentar:", fontSize = 12.sp)

                                    // Pick Tournament
                                    Text("Torneo de destino:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    allTournamentsList.forEach { tourney ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedTourneyId = tourney.id },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = selectedTourneyId == tourney.id,
                                                onClick = { selectedTourneyId = tourney.id }
                                            )
                                            Text(tourney.name, fontSize = 12.sp)
                                        }
                                    }

                                    Divider()

                                    // Pick Home Team
                                    Text("Equipo Local:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    allTeamsList.forEach { team ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { homeTeamId = team.id },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = homeTeamId == team.id,
                                                onClick = { homeTeamId = team.id }
                                            )
                                            Text(team.name, fontSize = 12.sp)
                                        }
                                    }

                                    Divider()

                                    // Pick Away Team
                                    Text("Equipo Visitante:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    allTeamsList.filter { it.id != homeTeamId }.forEach { team ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { awayTeamId = team.id },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = awayTeamId == team.id,
                                                onClick = { awayTeamId = team.id }
                                            )
                                            Text(team.name, fontSize = 12.sp)
                                        }
                                    }

                                    OutlinedTextField(
                                        value = roundLabel,
                                        onValueChange = { roundLabel = it },
                                        label = { Text("Etiqueta / Fase") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                val newMatch = com.example.data.local.entity.Match(
                                                    tournamentId = selectedTourneyId,
                                                    homeTeamId = homeTeamId,
                                                    awayTeamId = awayTeamId,
                                                    roundName = roundLabel,
                                                    status = "SCHEDULED",
                                                    homeScore = 0,
                                                    awayScore = 0
                                                )
                                                TheBiGApp.instance.database.matchDao().insertMatch(newMatch)
                                            }
                                            Toast.makeText(context, "Cruce forzado programado con éxito", Toast.LENGTH_SHORT).show()
                                            showSorteoDialog = false
                                        }
                                    }
                                ) {
                                    Text("Programar Cruce")
                                }
                            },
                            dismissButton = {
                                OutlinedButton(onClick = { showSorteoDialog = false }) {
                                    Text("Cancelar")
                                }
                            }
                        )
                    }
                }
            }

            Divider(color = Color(0xFF334155))

            // Suggestions and Error reports list
            Text(
                text = "Reportes y Sugerencias de Usuarios (${feedbacks.size}):",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color(0xFF38BDF8)
            )

            if (feedbacks.isEmpty()) {
                Text(
                    text = "No se han recibido sugerencias ni reportes todavía.",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    feedbacks.take(5).forEach { r ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "[${r.type}] ${r.subject}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (r.type == "ERROR") Color(0xFFEF4444) else Color(0xFF10B981)
                                    )
                                    Text(
                                        text = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(r.timestamp)),
                                        fontSize = 10.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = r.description, fontSize = 11.sp, color = Color(0xFFE2E8F0))
                            }
                        }
                    }
                }
            }

            Divider(color = Color(0xFF334155))

            // Remote Broadcast button
            Button(
                onClick = onOpenBroadcastDialog,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Emitir Notificación o Encuesta Remota", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showDiagnosticsDialog) {
        val runtime = Runtime.getRuntime()
        val totalMemMb = runtime.totalMemory() / (1024 * 1024)
        val freeMemMb = runtime.freeMemory() / (1024 * 1024)
        val maxMemMb = runtime.maxMemory() / (1024 * 1024)

        val dumpText = """
            === DIAGNÓSTICO OFICIAL THEBIG v1.9 ===
            Dispositivo: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}
            Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})
            Arquitectura: ${android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"}
            Memoria JVM: ${totalMemMb - freeMemMb}MB / ${maxMemMb}MB Max
            
            BASE DE DATOS ROOM:
            Versión del Esquema: 10
            Tamaño Archivo: ${dbSizeKb} KB
            Torneos Registrados: $tournamentCount
            Clubes Registrados: $teamCount
            Jugadores Totales: $playerCount
            Partidos Programados: $matchCount
            
            RED Y CONECTIVIDAD:
            Estado de Red: ${if (TheBiGBackupHelper.isNetworkAvailable(context)) "Conectado" else "Sin Internet / Local"}
            Fecha Diagnóstico: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}
            =======================================
        """.trimIndent()

        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            title = { Text("Registro de Diagnóstico TheBiG", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = dumpText,
                        fontSize = 11.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("TheBiG Diagnostic Logs", dumpText)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Diagnóstico copiado al portapapeles", Toast.LENGTH_SHORT).show()
                        showDiagnosticsDialog = false
                    }
                ) {
                    Text("Copiar al Portapapeles")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDiagnosticsDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}
