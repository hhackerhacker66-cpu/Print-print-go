package com.example.engine.printing

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.data.db.PrinterProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.util.concurrent.Executors
import kotlin.coroutines.resume

data class DiscoveredWifiPrinter(
    val serviceName: String,
    val host: String,
    val port: Int,
    val protocol: PrinterProtocol,
    val ippPath: String = "/ipp/print",
    val serviceType: String = "",
    val discoverySource: String = "mDNS"
)

data class PrinterProbeResult(
    val isOnline: Boolean,
    val statusText: String,
    val latencyMs: Long,
    val resolvedIppPath: String = "/ipp/print"
)

/**
 * Dual-mode Wi-Fi Printer Discovery:
 * 1. Android NsdManager (mDNS/Bonjour) with queued resolution & Android 14+ ServiceInfoCallback.
 * 2. Active LAN IPv4 subnet scanner probing port 631 (IPP) & port 9100 (Raw JetDirect) so printers
 *    are discovered even when Wi-Fi routers block mDNS multicast!
 */
class WifiPrinterDiscovery(private val context: Context) {

    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private val _discoveredPrinters = MutableStateFlow<List<DiscoveredWifiPrinter>>(emptyList())
    val discoveredPrinters: StateFlow<List<DiscoveredWifiPrinter>> = _discoveredPrinters.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanStatus = MutableStateFlow<String?>(null)
    val scanStatus: StateFlow<String?> = _scanStatus.asStateFlow()

    private val _scanProgress = MutableStateFlow(0f)
    val scanProgress: StateFlow<Float> = _scanProgress.asStateFlow()

    private val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val activeInfoCallbacks = mutableListOf<NsdManager.ServiceInfoCallback>()
    private var multicastLock: WifiManager.MulticastLock? = null
    private var subnetScanJob: Job? = null
    private var resolveQueueJob: Job? = null
    private val resolveChannel = Channel<Pair<NsdServiceInfo, PrinterProtocol>>(Channel.UNLIMITED)

    private val serviceTypes = listOf(
        "_ipp._tcp." to PrinterProtocol.IPP,
        "_ipps._tcp." to PrinterProtocol.IPP,
        "_pdl-datastream._tcp." to PrinterProtocol.RAW_9100,
        "_printer._tcp." to PrinterProtocol.RAW_9100
    )

    fun startDiscovery() {
        stopDiscovery()
        _discoveredPrinters.value = emptyList()
        _isScanning.value = true
        _scanProgress.value = 0.05f
        _scanStatus.value = "Scanning local Wi-Fi (mDNS + LAN ports 631 & 9100)..."

        startMdnsDiscovery()
        startSubnetPortScan()
    }

    private fun startMdnsDiscovery() {
        val manager = nsdManager ?: return
        runCatching {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifiManager?.createMulticastLock("print_go_mdns_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        // Sequential queue for legacy resolveService (< API 34) so concurrent finds never drop
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            resolveQueueJob = scope.launch {
                for ((serviceInfo, protocol) in resolveChannel) {
                    resolveServiceSequential(manager, serviceInfo, protocol)
                }
            }
        }

        serviceTypes.forEach { (serviceType, protocol) ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        resolveServiceModern(manager, serviceInfo, protocol)
                    } else {
                        resolveChannel.trySend(serviceInfo to protocol)
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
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

    private fun resolveServiceModern(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
        protocol: PrinterProtocol
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val cb = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit
            override fun onServiceUpdated(info: NsdServiceInfo) {
                val hostAddr = info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                    ?: info.hostAddresses.firstOrNull()?.hostAddress
                    ?: return
                val port = if (info.port > 0) info.port else protocol.defaultPort
                val rp = info.attributes["rp"]?.let { String(it) }?.trimStart('/')
                val ippPath = if (!rp.isNullOrBlank()) "/$rp" else "/ipp/print"
                addOrMergeDiscovered(
                    DiscoveredWifiPrinter(
                        serviceName = info.serviceName,
                        host = hostAddr,
                        port = port,
                        protocol = protocol,
                        ippPath = ippPath,
                        serviceType = info.serviceType,
                        discoverySource = "mDNS"
                    )
                )
            }
            override fun onServiceLost() = Unit
            override fun onServiceInfoCallbackUnregistered() = Unit
        }
        runCatching {
            manager.registerServiceInfoCallback(serviceInfo, callbackExecutor, cb)
            activeInfoCallbacks.add(cb)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceSequential(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
        protocol: PrinterProtocol
    ) {
        suspendCancellableCoroutine<Unit> { cont ->
            runCatching {
                manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val hostAddress = info.host?.hostAddress
                        if (!hostAddress.isNullOrBlank()) {
                            val port = if (info.port > 0) info.port else protocol.defaultPort
                            val rp = info.attributes["rp"]?.let { String(it) }?.trimStart('/')
                            val ippPath = if (!rp.isNullOrBlank()) "/$rp" else "/ipp/print"
                            addOrMergeDiscovered(
                                DiscoveredWifiPrinter(
                                    serviceName = info.serviceName,
                                    host = hostAddress,
                                    port = port,
                                    protocol = protocol,
                                    ippPath = ippPath,
                                    serviceType = info.serviceType,
                                    discoverySource = "mDNS"
                                )
                            )
                        }
                        if (cont.isActive) cont.resume(Unit)
                    }
                })
            }.onFailure {
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    private fun startSubnetPortScan() {
        subnetScanJob?.cancel()
        subnetScanJob = scope.launch {
            val localIp = detectLocalIpv4Address()
            if (localIp == null) {
                _scanStatus.value = "Connect phone to Wi-Fi network or enter printer IP manually"
                _scanProgress.value = 1f
                _isScanning.value = false
                return@launch
            }
            val prefix = localIp.substringBeforeLast(".")
            _scanStatus.value = "Scanning $prefix.1–254 for IPP (631) & Raw (9100) printers..."

            val semaphore = Semaphore(48)
            var checked = 0
            val jobs = (1..254).map { hostOctet ->
                async {
                    val ip = "$prefix.$hostOctet"
                    if (ip == localIp) return@async
                    semaphore.withPermit {
                        if (isPortOpen(ip, 631, 220)) {
                            addOrMergeDiscovered(
                                DiscoveredWifiPrinter(
                                    serviceName = "Wi-Fi IPP Printer ($ip)",
                                    host = ip,
                                    port = 631,
                                    protocol = PrinterProtocol.IPP,
                                    ippPath = "/ipp/print",
                                    discoverySource = "LAN Scan"
                                )
                            )
                        } else if (isPortOpen(ip, 9100, 220)) {
                            addOrMergeDiscovered(
                                DiscoveredWifiPrinter(
                                    serviceName = "Network Printer ($ip)",
                                    host = ip,
                                    port = 9100,
                                    protocol = PrinterProtocol.RAW_9100,
                                    discoverySource = "LAN Scan"
                                )
                            )
                        }
                    }
                    checked++
                    if (checked % 12 == 0 || checked == 254) {
                        _scanProgress.value = (checked / 254f).coerceIn(0.05f, 1f)
                    }
                }
            }
            jobs.awaitAll()
            val foundCount = _discoveredPrinters.value.size
            _scanProgress.value = 1f
            _scanStatus.value = if (foundCount > 0) {
                "Found $foundCount Wi-Fi printer${if (foundCount == 1) "" else "s"} on $prefix.x"
            } else {
                "No open printer ports found on $prefix.x — use Android Print Spooler or enter IP manually"
            }
            _isScanning.value = false
        }
    }

    private fun addOrMergeDiscovered(printer: DiscoveredWifiPrinter) {
        _discoveredPrinters.update { current ->
            val existing = current.firstOrNull { it.host == printer.host && it.port == printer.port }
            if (existing != null) {
                // Prefer friendly mDNS name over generic LAN Scan name
                if (existing.discoverySource == "mDNS" && printer.discoverySource != "mDNS") {
                    current
                } else {
                    current.map { if (it.host == printer.host && it.port == printer.port) printer else it }
                }
            } else {
                current + printer
            }
        }
    }

    private fun detectLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            interfaces
                .filter { it.isUp && !it.isLoopback }
                .sortedByDescending { it.name.startsWith("wlan") || it.name.startsWith("eth") }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { addr ->
                    addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress
                }
                ?.hostAddress
        }.getOrNull()
    }

    private fun isPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    fun stopDiscovery() {
        subnetScanJob?.cancel()
        subnetScanJob = null
        resolveQueueJob?.cancel()
        resolveQueueJob = null
        val manager = nsdManager
        activeListeners.forEach { listener ->
            runCatching { manager?.stopServiceDiscovery(listener) }
        }
        activeListeners.clear()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activeInfoCallbacks.forEach { cb ->
                runCatching { manager?.unregisterServiceInfoCallback(cb) }
            }
        }
        activeInfoCallbacks.clear()
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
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
            return@withContext PrinterProbeResult(false, "Invalid IP address or port", 0)
        }
        if (protocol == PrinterProtocol.IPP) {
            val candidatePaths = listOf(ippPath, "/ipp/print", "/ipp/printer", "/ipp", "/")
                .map { if (it.startsWith("/")) it else "/$it" }
                .distinct()

            for (path in candidatePaths) {
                val ippResult = runCatching {
                    val url = URL("http://$host:$port$path")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 2500
                        readTimeout = 2500
                        doOutput = true
                        setRequestProperty("Content-Type", "application/ipp")
                    }
                    val payload = IppProtocolBuilder.buildGetPrinterAttributesRequest("ipp://$host:$port$path")
                    conn.outputStream.use { it.write(payload) }
                    val code = conn.responseCode
                    val body = if (code in 200..299) conn.inputStream.use { it.readBytes() } else ByteArray(0)
                    conn.disconnect()
                    val elapsed = System.currentTimeMillis() - start
                    if (code in 200..299 && body.size >= 8) {
                        val summary = IppProtocolBuilder.parseIppResponse(body)
                        PrinterProbeResult(
                            isOnline = summary.isSuccess,
                            statusText = "${summary.statusLabel} • $path (${elapsed}ms)",
                            latencyMs = elapsed,
                            resolvedIppPath = path
                        )
                    } else null
                }.getOrNull()
                if (ippResult != null && ippResult.isOnline) {
                    return@withContext ippResult
                }
            }
        }

        // TCP socket probe fallback
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 3000)
                val elapsed = System.currentTimeMillis() - start
                PrinterProbeResult(true, "Online • TCP $port (${elapsed}ms)", elapsed, ippPath)
            }
        }.getOrElse { ex ->
            val elapsed = System.currentTimeMillis() - start
            PrinterProbeResult(
                false,
                "Offline: ${ex.localizedMessage ?: "Connection timed out"}",
                elapsed,
                ippPath
            )
        }
    }
}
