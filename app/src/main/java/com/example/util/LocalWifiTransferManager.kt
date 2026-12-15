package com.example.util

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

data class DiscoveredTheBiGPeer(
    val serviceName: String,
    val host: String,
    val port: Int
)

/**
 * Play-Policy compliant Local Wi-Fi / Portable Hotspot peer transfer using Android NsdManager + TCP Sockets.
 * Zero dangerous Location or Nearby Wi-Fi permissions required.
 */
class LocalWifiTransferManager(context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var serverSocket: ServerSocket? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    @Volatile
    private var isHosting = false

    companion object {
        const val SERVICE_TYPE = "_thebig._tcp."
        const val QR_WIFI_PREFIX = "TBWIFI:"
        const val DEFAULT_PORT = 48621

        fun buildWifiQrPayload(ip: String, port: Int): String = "$QR_WIFI_PREFIX$ip:$port"

        fun parseWifiQrPayload(raw: String): Pair<String, Int>? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith(QR_WIFI_PREFIX)) return null
            val parts = trimmed.removePrefix(QR_WIFI_PREFIX).split(":")
            if (parts.size != 2) return null
            val ip = parts[0].trim()
            val port = parts[1].trim().toIntOrNull() ?: return null
            if (ip.isBlank() || port <= 0) return null
            return ip to port
        }

        fun getLocalIpAddress(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    val addrs = intf.inetAddresses
                    for (addr in addrs) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            return addr.hostAddress
                        }
                    }
                }
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Starts a local TCP server broadcasting the given JSON/tb payload with full Base64 images,
     * and registers it on the LAN via NSD.
     */
    fun startHosting(
        deviceLabel: String,
        payloadBytes: ByteArray,
        onReady: (ip: String, port: Int) -> Unit,
        onClientServed: () -> Unit,
        onError: (String) -> Unit
    ) {
        stopHosting()
        isHosting = true
        Thread {
            try {
                val ss = ServerSocket(0)
                serverSocket = ss
                val port = ss.localPort
                val localIp = getLocalIpAddress() ?: "127.0.0.1"
                registerNsdService(deviceLabel, port)
                onReady(localIp, port)

                while (isHosting && !ss.isClosed) {
                    val client = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    client.use { socket ->
                        socket.soTimeout = 15_000
                        val out = DataOutputStream(socket.getOutputStream())
                        out.writeInt(payloadBytes.size)
                        out.write(payloadBytes)
                        out.flush()
                    }
                    onClientServed()
                }
            } catch (e: Exception) {
                if (isHosting) {
                    onError(e.message ?: "Error al iniciar servidor Wi-Fi")
                }
            }
        }.start()
    }

    private fun registerNsdService(deviceLabel: String, port: Int) {
        val manager = nsdManager ?: return
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "TheBiG_${deviceLabel.take(18)}"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        try {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    fun stopHosting() {
        isHosting = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        registrationListener?.let { listener ->
            try {
                nsdManager?.unregisterService(listener)
            } catch (_: Exception) {
            }
        }
        registrationListener = null
    }

    fun startDiscovery(
        onPeerFound: (DiscoveredTheBiGPeer) -> Unit,
        onError: (String) -> Unit
    ) {
        stopDiscovery()
        val manager = nsdManager ?: run {
            onError("NSD no disponible en este dispositivo")
            return
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("_thebig")) {
                    try {
                        manager.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                val host = resolved.host?.hostAddress ?: return
                                onPeerFound(
                                    DiscoveredTheBiGPeer(
                                        serviceName = resolved.serviceName,
                                        host = host,
                                        port = resolved.port
                                    )
                                )
                            }
                        })
                    } catch (_: Exception) {
                    }
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                onError("No se pudo iniciar búsqueda Wi-Fi ($errorCode)")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        try {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            onError(e.message ?: "Error al buscar dispositivos")
        }
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            try {
                nsdManager?.stopServiceDiscovery(listener)
            } catch (_: Exception) {
            }
        }
        discoveryListener = null
    }

    suspend fun receiveFromPeer(host: String, port: Int): String? = withContext(Dispatchers.IO) {
        try {
            Socket().use { socket ->
                socket.connect(java.net.InetSocketAddress(host, port), 8_000)
                socket.soTimeout = 25_000
                val input = DataInputStream(socket.getInputStream())
                val len = input.readInt()
                if (len <= 0 || len > 50 * 1024 * 1024) return@withContext null
                val bytes = ByteArray(len)
                input.readFully(bytes)
                String(bytes, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun release() {
        stopHosting()
        stopDiscovery()
    }
}
