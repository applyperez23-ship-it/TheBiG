package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

data class LiveSpectatorEvent(
    val minute: Int,
    val type: String,
    val label: String
)

data class LiveSpectatorSnapshot(
    val matchId: Long = 0L,
    val tournamentName: String = "",
    val homeName: String = "Local",
    val awayName: String = "Visitante",
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val homePenalties: Int? = null,
    val awayPenalties: Int? = null,
    val period: String = "1er Tiempo",
    val clockText: String = "00:00",
    val addedTimeSeconds: Int = 0,
    val status: String = "LIVE",
    val events: List<LiveSpectatorEvent> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toJson(): String {
        return JSONObject().apply {
            put("matchId", matchId)
            put("tournamentName", tournamentName)
            put("homeName", homeName)
            put("awayName", awayName)
            put("homeScore", homeScore)
            put("awayScore", awayScore)
            if (homePenalties != null) put("homePenalties", homePenalties)
            if (awayPenalties != null) put("awayPenalties", awayPenalties)
            put("period", period)
            put("clockText", clockText)
            put("addedTimeSeconds", addedTimeSeconds)
            put("status", status)
            put("updatedAt", updatedAt)
            put("events", JSONArray().apply {
                events.takeLast(12).forEach { ev ->
                    put(JSONObject().apply {
                        put("minute", ev.minute)
                        put("type", ev.type)
                        put("label", ev.label)
                    })
                }
            })
        }.toString()
    }

    companion object {
        fun fromJson(raw: String): LiveSpectatorSnapshot? {
            return try {
                val obj = JSONObject(raw)
                val evList = mutableListOf<LiveSpectatorEvent>()
                val evArr = obj.optJSONArray("events")
                if (evArr != null) {
                    for (i in 0 until evArr.length()) {
                        val e = evArr.getJSONObject(i)
                        evList.add(
                            LiveSpectatorEvent(
                                minute = e.optInt("minute", 0),
                                type = e.optString("type", ""),
                                label = e.optString("label", "")
                            )
                        )
                    }
                }
                LiveSpectatorSnapshot(
                    matchId = obj.optLong("matchId", 0L),
                    tournamentName = obj.optString("tournamentName", ""),
                    homeName = obj.optString("homeName", "Local"),
                    awayName = obj.optString("awayName", "Visitante"),
                    homeScore = obj.optInt("homeScore", 0),
                    awayScore = obj.optInt("awayScore", 0),
                    homePenalties = if (obj.has("homePenalties") && !obj.isNull("homePenalties")) obj.getInt("homePenalties") else null,
                    awayPenalties = if (obj.has("awayPenalties") && !obj.isNull("awayPenalties")) obj.getInt("awayPenalties") else null,
                    period = obj.optString("period", "1er Tiempo"),
                    clockText = obj.optString("clockText", "00:00"),
                    addedTimeSeconds = obj.optInt("addedTimeSeconds", 0),
                    status = obj.optString("status", "LIVE"),
                    events = evList,
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Real Hotspot / Local Wi-Fi Live Match Spectator broadcaster & viewer.
 * Play-Policy compliant: uses only NsdManager + TCP sockets on LAN/Hotspot (zero Location/Nearby Wi-Fi permissions).
 */
class HotspotLiveSpectatorManager(private val context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var serverSocket: ServerSocket? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    @Volatile
    private var isBroadcasting = false
    @Volatile
    private var isSubscribed = false

    @Volatile
    private var latestSnapshotJson: String = LiveSpectatorSnapshot().toJson()

    private val _hostAddress = MutableStateFlow<String?>(null)
    val hostAddress: StateFlow<String?> = _hostAddress.asStateFlow()

    private val _receivedSnapshot = MutableStateFlow<LiveSpectatorSnapshot?>(null)
    val receivedSnapshot: StateFlow<LiveSpectatorSnapshot?> = _receivedSnapshot.asStateFlow()

    private val _discoveredHosts = MutableStateFlow<List<DiscoveredTheBiGPeer>>(emptyList())
    val discoveredHosts: StateFlow<List<DiscoveredTheBiGPeer>> = _discoveredHosts.asStateFlow()

    companion object {
        const val LIVE_SERVICE_TYPE = "_thebiglive._tcp."
        const val SPECTATOR_CHANNEL_ID = "thebig_hotspot_spectator"
        const val SPECTATOR_NOTIFICATION_ID = 4401

        fun pinScoreNotification(context: Context, snap: LiveSpectatorSnapshot) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                mgr.createNotificationChannel(
                    NotificationChannel(
                        SPECTATOR_CHANNEL_ID,
                        "Marcador en Vivo (Hotspot)",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Marcador fijado recibido por red local / zona portátil"
                    }
                )
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                SPECTATOR_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val addedTxt = if (snap.addedTimeSeconds > 0) " +${snap.addedTimeSeconds / 60}'" else ""
            val penTxt = if (snap.homePenalties != null && snap.awayPenalties != null) {
                " (Pen ${snap.homePenalties}-${snap.awayPenalties})"
            } else ""
            val notif = NotificationCompat.Builder(context, SPECTATOR_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("${snap.homeName} ${snap.homeScore} - ${snap.awayScore} ${snap.awayName}$penTxt")
                .setContentText("${snap.period} • ${snap.clockText}$addedTxt • ${snap.tournamentName}")
                .setOngoing(snap.status == "LIVE")
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .build()
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.notify(SPECTATOR_NOTIFICATION_ID, notif)
        }

        fun clearPinnedNotification(context: Context) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.cancel(SPECTATOR_NOTIFICATION_ID)
        }
    }

    fun updateBroadcastSnapshot(snapshot: LiveSpectatorSnapshot) {
        latestSnapshotJson = snapshot.toJson()
    }

    fun startBroadcasting(initialSnapshot: LiveSpectatorSnapshot, onError: (String) -> Unit = {}) {
        stopBroadcasting()
        latestSnapshotJson = initialSnapshot.toJson()
        isBroadcasting = true
        Thread {
            try {
                val ss = ServerSocket(0)
                serverSocket = ss
                val port = ss.localPort
                val ip = LocalWifiTransferManager.getLocalIpAddress() ?: "127.0.0.1"
                _hostAddress.value = "$ip:$port"
                registerLiveService(initialSnapshot.homeName + "_vs_" + initialSnapshot.awayName, port)

                while (isBroadcasting && !ss.isClosed) {
                    val client = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    Thread {
                        try {
                            client.use { socket ->
                                socket.soTimeout = 5000
                                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                                while (isBroadcasting && !socket.isClosed) {
                                    writer.write(latestSnapshotJson)
                                    writer.newLine()
                                    writer.flush()
                                    Thread.sleep(1000)
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }.start()
                }
            } catch (e: Exception) {
                if (isBroadcasting) onError(e.message ?: "Error al emitir partido por Hotspot")
            }
        }.start()
    }

    fun stopBroadcasting() {
        isBroadcasting = false
        _hostAddress.value = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        registrationListener?.let {
            try { nsdManager?.unregisterService(it) } catch (_: Exception) {}
        }
        registrationListener = null
    }

    fun startDiscovery(onError: (String) -> Unit = {}) {
        stopDiscovery()
        _discoveredHosts.value = emptyList()
        val mgr = nsdManager ?: run {
            onError("NSD no disponible en este teléfono")
            return
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("_thebiglive")) {
                    try {
                        mgr.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                val host = resolved.host?.hostAddress ?: return
                                val peer = DiscoveredTheBiGPeer(resolved.serviceName, host, resolved.port)
                                val current = _discoveredHosts.value
                                if (current.none { it.host == peer.host && it.port == peer.port }) {
                                    _discoveredHosts.value = current + peer
                                }
                            }
                        })
                    } catch (_: Exception) {}
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                onError("No se pudo buscar emisiones en vivo ($errorCode)")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        try {
            mgr.discoverServices(LIVE_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            onError(e.message ?: "Error de red local")
        }
    }

    fun stopDiscovery() {
        discoveryListener?.let {
            try { nsdManager?.stopServiceDiscovery(it) } catch (_: Exception) {}
        }
        discoveryListener = null
    }

    suspend fun subscribeToHost(host: String, port: Int, onDisconnected: () -> Unit = {}) = withContext(Dispatchers.IO) {
        isSubscribed = true
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 8000)
                socket.soTimeout = 10_000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                while (isSubscribed && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    val parsed = LiveSpectatorSnapshot.fromJson(line)
                    if (parsed != null) {
                        _receivedSnapshot.value = parsed
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            isSubscribed = false
            onDisconnected()
        }
    }

    fun stopSubscription() {
        isSubscribed = false
    }

    private fun registerLiveService(label: String, port: Int) {
        val mgr = nsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = "TheBiGLive_${label.replace("[^a-zA-Z0-9_]".toRegex(), "").take(16)}"
            serviceType = LIVE_SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        try {
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {}
    }

    fun release() {
        stopBroadcasting()
        stopDiscovery()
        stopSubscription()
    }
}
