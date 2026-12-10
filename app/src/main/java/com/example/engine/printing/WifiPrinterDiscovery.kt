package com.example.engine.printing

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.example.data.db.PrinterProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

data class DiscoveredWifiPrinter(
    val serviceName: String,
    val host: String,
    val port: Int,
    val protocol: PrinterProtocol,
    val ippPath: String = "/ipp/print",
    val serviceType: String = ""
)

data class PrinterProbeResult(
    val isOnline: Boolean,
    val statusText: String,
    val latencyMs: Long
)

/**
 * Automatic Wi-Fi printer discovery using Android NsdManager (mDNS/Bonjour)
 * for IPP (_ipp._tcp.), Raw JetDirect (_pdl-datastream._tcp.), and LPD (_printer._tcp.).
 */
class WifiPrinterDiscovery(private val context: Context) {

    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _discoveredPrinters = MutableStateFlow<List<DiscoveredWifiPrinter>>(emptyList())
    val discoveredPrinters: StateFlow<List<DiscoveredWifiPrinter>> = _discoveredPrinters.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private var multicastLock: WifiManager.MulticastLock? = null

    private val serviceTypes = listOf(
        "_ipp._tcp." to PrinterProtocol.IPP,
        "_pdl-datastream._tcp." to PrinterProtocol.RAW_9100,
        "_printer._tcp." to PrinterProtocol.RAW_9100
    )

    fun startDiscovery() {
        stopDiscovery()
        val manager = nsdManager ?: return
        _discoveredPrinters.value = emptyList()
        _isScanning.value = true

        runCatching {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifiManager?.createMulticastLock("print_go_mdns_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        serviceTypes.forEach { (serviceType, protocol) ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    resolveService(manager, serviceInfo, protocol)
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    _discoveredPrinters.update { list ->
                        list.filterNot { it.serviceName == serviceInfo.serviceName }
                    }
                }

                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { manager.stopServiceDiscovery(this) }
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { manager.stopServiceDiscovery(this) }
                }
            }
            runCatching {
                manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                activeListeners.add(listener)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveService(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
        protocol: PrinterProtocol
    ) {
        runCatching {
            manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

                override fun onServiceResolved(info: NsdServiceInfo) {
                    val hostAddress = info.host?.hostAddress ?: return
                    val port = if (info.port > 0) info.port else protocol.defaultPort
                    val rp = info.attributes["rp"]?.let { String(it) }?.trimStart('/')
                    val ippPath = if (!rp.isNullOrBlank()) "/$rp" else "/ipp/print"
                    val printer = DiscoveredWifiPrinter(
                        serviceName = info.serviceName,
                        host = hostAddress,
                        port = port,
                        protocol = protocol,
                        ippPath = ippPath,
                        serviceType = info.serviceType
                    )
                    _discoveredPrinters.update { current ->
                        val filtered = current.filterNot { it.host == hostAddress && it.port == port }
                        filtered + printer
                    }
                }
            })
        }
    }

    fun stopDiscovery() {
        val manager = nsdManager
        activeListeners.forEach { listener ->
            runCatching { manager?.stopServiceDiscovery(listener) }
        }
        activeListeners.clear()
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
        _isScanning.value = false
    }

    suspend fun probePrinter(
        host: String,
        port: Int,
        protocol: PrinterProtocol,
        ippPath: String = "/ipp/print"
    ): PrinterProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        if (host.isBlank() || port !in 1..65535) {
            return@withContext PrinterProbeResult(false, "Invalid host or port", 0)
        }
        if (protocol == PrinterProtocol.IPP) {
            val ippResult = runCatching {
                val cleanPath = if (ippPath.startsWith("/")) ippPath else "/$ippPath"
                val url = URL("http://$host:$port$cleanPath")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 3500
                    readTimeout = 3500
                    doOutput = true
                    setRequestProperty("Content-Type", "application/ipp")
                }
                val payload = IppProtocolBuilder.buildGetPrinterAttributesRequest("ipp://$host:$port$cleanPath")
                conn.outputStream.use { it.write(payload) }
                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.use { it.readBytes() }
                } else {
                    ByteArray(0)
                }
                conn.disconnect()
                val elapsed = System.currentTimeMillis() - start
                if (code in 200..299 && body.size >= 8) {
                    val summary = IppProtocolBuilder.parseIppResponse(body)
                    PrinterProbeResult(summary.isSuccess, "${summary.statusLabel} (${elapsed}ms)", elapsed)
                } else {
                    PrinterProbeResult(false, "HTTP $code from IPP endpoint", elapsed)
                }
            }.getOrNull()
            if (ippResult != null && ippResult.isOnline) {
                return@withContext ippResult
            }
        }

        // Fallback TCP socket probe
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 3000)
                val elapsed = System.currentTimeMillis() - start
                PrinterProbeResult(true, "Online • TCP $port (${elapsed}ms)", elapsed)
            }
        }.getOrElse { ex ->
            val elapsed = System.currentTimeMillis() - start
            PrinterProbeResult(
                false,
                "Offline: ${ex.localizedMessage ?: "Connection timed out"}",
                elapsed
            )
        }
    }
}
