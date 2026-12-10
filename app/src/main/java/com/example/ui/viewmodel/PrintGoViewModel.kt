package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.hardware.usb.UsbDevice
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.PrintGoDatabase
import com.example.data.db.PrintHistoryEntity
import com.example.data.db.PrinterConnectionType
import com.example.data.db.PrinterProtocol
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.AppLanguage
import com.example.data.prefs.AppThemeStyle
import com.example.data.prefs.ColorMode
import com.example.data.prefs.PaperSize
import com.example.data.prefs.PrintQuality
import com.example.data.prefs.PrintSettings
import com.example.data.prefs.SettingsRepository
import com.example.data.prefs.StorageStats
import com.example.data.repository.PrintGoRepository
import com.example.engine.pdf.PdfToolsEngine
import com.example.engine.printing.DetectedUsbPrinter
import com.example.engine.printing.DiscoveredWifiPrinter
import com.example.engine.printing.LivePrintEngine
import com.example.engine.printing.LivePrintState
import com.example.engine.printing.PrintNotificationHelper
import com.example.engine.printing.PrinterProbeResult
import com.example.engine.printing.QueuedDirectPrintJob
import com.example.engine.printing.UsbPrinterManager
import com.example.engine.printing.WifiPrinterDiscovery
import com.example.engine.studio.BitmapIoHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class PrintGoViewModel(application: Application) : AndroidViewModel(application) {

    private val database = PrintGoDatabase.getInstance(application)
    val repository = PrintGoRepository(database.savedPrinterDao(), database.printHistoryDao())
    val settingsRepository = SettingsRepository(application)
    val wifiDiscovery = WifiPrinterDiscovery(application)
    val usbPrinterManager = UsbPrinterManager(application)
    private val notificationHelper = PrintNotificationHelper(application)

    val livePrintEngine = LivePrintEngine(
        context = application,
        repository = repository,
        usbPrinterManager = usbPrinterManager,
        notificationHelper = notificationHelper,
        scope = viewModelScope
    )

    val settings: StateFlow<PrintSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PrintSettings()
    )

    // Strictly direct physical printers (Wi-Fi / USB OTG) — never show external OS print spooler rows
    val savedPrinters: StateFlow<List<SavedPrinterEntity>> = repository.savedPrinters
        .map { list -> list.filter { it.typeEnum != PrinterConnectionType.SYSTEM } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val defaultPrinter: StateFlow<SavedPrinterEntity?> = repository.defaultPrinter
        .map { printer -> printer?.takeIf { it.typeEnum != PrinterConnectionType.SYSTEM } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val printHistory: StateFlow<List<PrintHistoryEntity>> = repository.allHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val recentHistory: StateFlow<List<PrintHistoryEntity>> = repository.recentHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val discoveredWifiPrinters: StateFlow<List<DiscoveredWifiPrinter>> = wifiDiscovery.discoveredPrinters
    val isWifiScanning: StateFlow<Boolean> = wifiDiscovery.isScanning
    val wifiScanStatus: StateFlow<String?> = wifiDiscovery.scanStatus
    val wifiScanProgress: StateFlow<Float> = wifiDiscovery.scanProgress
    val usbPrinters: StateFlow<List<DetectedUsbPrinter>> = usbPrinterManager.usbPrinters
    val usbMessage: StateFlow<String?> = usbPrinterManager.permissionMessage
    val livePrintState: StateFlow<LivePrintState> = livePrintEngine.state
    val queuedJobForPicker: StateFlow<QueuedDirectPrintJob?> = livePrintEngine.queuedJobForPicker

    private val _storageStats = MutableStateFlow(StorageStats(0, 0, 0))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _probeFeedback = MutableStateFlow<String?>(null)
    val probeFeedback: StateFlow<String?> = _probeFeedback.asStateFlow()

    private val _useThermalEscPos = MutableStateFlow(false)
    val useThermalEscPos: StateFlow<Boolean> = _useThermalEscPos.asStateFlow()

    private val _isAutoSettingUp = MutableStateFlow(false)
    val isAutoSettingUp: StateFlow<Boolean> = _isAutoSettingUp.asStateFlow()

    private val _autoSetupStatus = MutableStateFlow<String?>(null)
    val autoSetupStatus: StateFlow<String?> = _autoSetupStatus.asStateFlow()

    private var autoSetupJob: Job? = null

    init {
        usbPrinterManager.registerReceiver()
        refreshStorageStats()
        runAutoPrinterSetup(userInitiated = false)
    }

    fun setUseThermalEscPos(enabled: Boolean) {
        _useThermalEscPos.value = enabled
    }

    /**
     * 100% Direct Printer Auto-Setup (Wi-Fi & USB OTG only, zero third-party/external apps):
     * 1. Detects attached USB OTG printers & auto-connects.
     * 2. Verifies existing saved Wi-Fi printer if online.
     * 3. Scans local Wi-Fi (mDNS + LAN ports 631/9100) and auto-configures the first reachable printer.
     */
    fun runAutoPrinterSetup(userInitiated: Boolean = true) {
        autoSetupJob?.cancel()
        autoSetupJob = viewModelScope.launch {
            _isAutoSettingUp.value = true
            _autoSetupStatus.value = "Scanning USB OTG & Wi-Fi network for direct printers..."

            val currentSettings = runCatching { settingsRepository.settingsFlow.first() }
                .getOrDefault(PrintSettings())

            // 1. USB OTG Auto-Detect
            if (currentSettings.usbAutoDetect || userInitiated) {
                val usbList = usbPrinterManager.scanUsbDevices(includeAllDevices = false)
                val firstUsb = usbList.firstOrNull()
                if (firstUsb != null) {
                    connectUsbPrinter(firstUsb)
                    _autoSetupStatus.value = if (firstUsb.hasPermission) {
                        "Direct USB Ready: ${firstUsb.displayName}"
                    } else {
                        "USB printer ${firstUsb.displayName} detected — approve USB permission prompt"
                    }
                    _probeFeedback.value = _autoSetupStatus.value
                    _isAutoSettingUp.value = false
                    return@launch
                }
            }

            // 2. Verify existing saved default Wi-Fi printer first
            val currentDefault = runCatching { repository.defaultPrinter.first() }
                .getOrNull()
                ?.takeIf { it.typeEnum == PrinterConnectionType.WIFI }
            if (currentDefault != null) {
                _autoSetupStatus.value = "Verifying saved Wi-Fi printer ${currentDefault.name}..."
                val probe = wifiDiscovery.probePrinter(
                    host = currentDefault.host,
                    port = currentDefault.port,
                    protocol = currentDefault.protocolEnum,
                    ippPath = currentDefault.ippPath
                )
                if (probe.isOnline) {
                    repository.saveAndSelectPrinter(
                        currentDefault.copy(
                            ippPath = probe.resolvedIppPath,
                            lastStatus = probe.statusText
                        )
                    )
                    _autoSetupStatus.value = "Direct Wi-Fi Ready: ${currentDefault.name} (${probe.latencyMs}ms)"
                    _probeFeedback.value = _autoSetupStatus.value
                    _isAutoSettingUp.value = false
                    return@launch
                }
            }

            // 3. Background Wi-Fi Discovery (mDNS + LAN port 631/9100 scan)
            if (currentSettings.wifiAutoDiscovery || userInitiated) {
                _autoSetupStatus.value = "Scanning Wi-Fi LAN for IPP (631) & Raw TCP (9100) printers..."
                wifiDiscovery.startDiscovery()
                val maxWaitMs = if (userInitiated) 5000L else 3200L
                val startedAt = System.currentTimeMillis()
                var matched: DiscoveredWifiPrinter? = null

                while (System.currentTimeMillis() - startedAt < maxWaitMs) {
                    val found = wifiDiscovery.discoveredPrinters.value.firstOrNull()
                    if (found != null) {
                        matched = found
                        break
                    }
                    if (!wifiDiscovery.isScanning.value) break
                    delay(250)
                }
                wifiDiscovery.stopDiscovery()

                if (matched != null) {
                    _autoSetupStatus.value = "Connecting directly to ${matched.serviceName} (${matched.host})..."
                    val probe = wifiDiscovery.probePrinter(
                        host = matched.host,
                        port = matched.port,
                        protocol = matched.protocol,
                        ippPath = matched.ippPath
                    )
                    val entity = SavedPrinterEntity(
                        name = matched.serviceName,
                        connectionType = PrinterConnectionType.WIFI.name,
                        protocol = matched.protocol.name,
                        host = matched.host,
                        port = matched.port,
                        ippPath = probe.resolvedIppPath,
                        isDefault = true,
                        lastStatus = probe.statusText
                    )
                    repository.saveAndSelectPrinter(entity)
                    _autoSetupStatus.value = "Direct Wi-Fi Connected: ${matched.serviceName} (${matched.host}:${matched.port})"
                    _probeFeedback.value = _autoSetupStatus.value
                    _isAutoSettingUp.value = false
                    return@launch
                }
            }

            // 4. No physical printer found yet — remain strictly direct inside PRINT GO
            _autoSetupStatus.value = "No Wi-Fi/USB printer found yet — tap Connect Printer to enter IP or plug USB OTG"
            if (userInitiated) {
                _probeFeedback.value = _autoSetupStatus.value
            }
            _isAutoSettingUp.value = false
        }
    }

    fun handleUsbDeviceAttached(device: UsbDevice?) {
        val found = usbPrinterManager.scanUsbDevices(includeAllDevices = false)
        val target = if (device != null) {
            found.firstOrNull { it.vendorId == device.vendorId && it.productId == device.productId }
        } else {
            found.firstOrNull()
        }
        if (target != null) {
            connectUsbPrinter(target)
            _autoSetupStatus.value = "Direct USB OTG Connected: ${target.displayName}"
        }
    }

    fun handleSharedUri(uri: Uri, mimeType: String?) {
        viewModelScope.launch {
            val isPdf = mimeType?.contains("pdf", ignoreCase = true) == true ||
                uri.toString().endsWith(".pdf", ignoreCase = true)
            if (isPdf) {
                PdfToolsEngine.copyUriToWorkingPdf(getApplication(), uri).fold(
                    onSuccess = { info ->
                        printPdfFile(info.file, info.displayName, "Shared PDF", info.pageCount)
                    },
                    onFailure = { ex ->
                        _autoSetupStatus.value = ex.localizedMessage ?: "Unable to import shared PDF"
                    }
                )
            } else {
                BitmapIoHelper.loadBitmapFromUri(getApplication(), uri, 1800).fold(
                    onSuccess = { bmp ->
                        printBitmap(bmp, "Shared_Photo_${System.currentTimeMillis()}", "Shared Photo")
                    },
                    onFailure = { ex ->
                        _autoSetupStatus.value = ex.localizedMessage ?: "Unable to import shared image"
                    }
                )
            }
        }
    }

    // ---- Printer Discovery & Management ----
    fun startWifiScan() = wifiDiscovery.startDiscovery()
    fun stopWifiScan() = wifiDiscovery.stopDiscovery()

    fun scanUsb(includeAll: Boolean = false) {
        usbPrinterManager.scanUsbDevices(includeAllDevices = includeAll)
    }

    fun requestUsbPermission(device: UsbDevice) {
        usbPrinterManager.requestUsbPermission(device)
    }

    fun connectDiscoveredWifiPrinter(discovered: DiscoveredWifiPrinter, dispatchPendingJob: Boolean = false) {
        viewModelScope.launch {
            _probeFeedback.value = "Verifying ${discovered.serviceName}..."
            val probe = wifiDiscovery.probePrinter(
                host = discovered.host,
                port = discovered.port,
                protocol = discovered.protocol,
                ippPath = discovered.ippPath
            )
            val entity = SavedPrinterEntity(
                name = discovered.serviceName,
                connectionType = PrinterConnectionType.WIFI.name,
                protocol = discovered.protocol.name,
                host = discovered.host,
                port = discovered.port,
                ippPath = probe.resolvedIppPath,
                isDefault = true,
                lastStatus = probe.statusText
            )
            val saved = repository.saveAndSelectPrinter(entity)
            _probeFeedback.value = "${discovered.serviceName}: ${probe.statusText}"
            if (dispatchPendingJob) {
                livePrintEngine.dispatchQueuedJobToPrinter(saved)
            }
        }
    }

    fun addManualWifiPrinter(
        name: String,
        host: String,
        port: Int,
        protocol: PrinterProtocol,
        ippPath: String = "/ipp/print",
        dispatchPendingJob: Boolean = false,
        thermalMode: Boolean? = null
    ) {
        viewModelScope.launch {
            val cleanHost = host.trim()
            val cleanName = name.trim().ifEmpty { "Wi-Fi Printer ($cleanHost)" }
            _probeFeedback.value = "Probing $cleanHost:$port..."
            val probe: PrinterProbeResult = wifiDiscovery.probePrinter(cleanHost, port, protocol, ippPath)
            val entity = SavedPrinterEntity(
                name = cleanName,
                connectionType = PrinterConnectionType.WIFI.name,
                protocol = protocol.name,
                host = cleanHost,
                port = port,
                ippPath = probe.resolvedIppPath,
                isDefault = true,
                lastStatus = probe.statusText
            )
            val saved = repository.saveAndSelectPrinter(entity)
            if (thermalMode != null) {
                _useThermalEscPos.value = thermalMode
            }
            _probeFeedback.value = "$cleanName saved — ${probe.statusText}"
            if (dispatchPendingJob) {
                livePrintEngine.dispatchQueuedJobToPrinter(saved, thermalOverride = thermalMode)
            }
        }
    }

    fun connectUsbPrinter(usb: DetectedUsbPrinter, dispatchPendingJob: Boolean = false) {
        viewModelScope.launch {
            if (!usb.hasPermission) {
                usbPrinterManager.requestUsbPermission(usb.device)
            }
            val entity = SavedPrinterEntity(
                name = usb.displayName,
                connectionType = PrinterConnectionType.USB.name,
                protocol = PrinterProtocol.USB_RAW.name,
                usbVendorId = usb.vendorId,
                usbProductId = usb.productId,
                usbDeviceName = usb.devicePath,
                isDefault = true,
                lastStatus = if (usb.hasPermission) "USB Connected & Ready" else "Awaiting USB Permission"
            )
            val saved = repository.saveAndSelectPrinter(entity)
            _probeFeedback.value = "Selected USB printer: ${usb.displayName}"
            if (dispatchPendingJob) {
                livePrintEngine.dispatchQueuedJobToPrinter(saved)
            }
        }
    }

    fun selectSavedPrinter(printer: SavedPrinterEntity, dispatchPendingJob: Boolean = false) {
        if (printer.typeEnum == PrinterConnectionType.SYSTEM) return
        viewModelScope.launch {
            repository.selectDefaultPrinter(printer.id)
            if (dispatchPendingJob) {
                livePrintEngine.dispatchQueuedJobToPrinter(printer)
            }
            if (printer.typeEnum == PrinterConnectionType.WIFI) {
                val probe = wifiDiscovery.probePrinter(
                    printer.host,
                    printer.port,
                    printer.protocolEnum,
                    printer.ippPath
                )
                repository.updatePrinterStatus(printer.id, probe.statusText)
                _probeFeedback.value = "${printer.name}: ${probe.statusText}"
            } else {
                _probeFeedback.value = "Active USB printer: ${printer.name}"
            }
        }
    }

    fun testSavedPrinter(printer: SavedPrinterEntity) {
        viewModelScope.launch {
            if (printer.typeEnum == PrinterConnectionType.WIFI) {
                _probeFeedback.value = "Testing ${printer.host}:${printer.port}..."
                val probe = wifiDiscovery.probePrinter(
                    printer.host,
                    printer.port,
                    printer.protocolEnum,
                    printer.ippPath
                )
                repository.updatePrinterStatus(printer.id, probe.statusText)
                _probeFeedback.value = "${printer.name}: ${probe.statusText}"
            } else if (printer.typeEnum == PrinterConnectionType.USB) {
                val found = usbPrinterManager.findDevice(printer.usbVendorId, printer.usbProductId)
                val status = if (found != null) "USB OTG Attached" else "USB Cable Not Detected"
                repository.updatePrinterStatus(printer.id, status)
                _probeFeedback.value = "${printer.name}: $status"
            }
        }
    }

    fun deleteSavedPrinter(printer: SavedPrinterEntity) {
        viewModelScope.launch { repository.deletePrinter(printer) }
    }

    // ---- Direct Printing Triggers ----
    fun printBitmap(bitmap: Bitmap, jobName: String, documentType: String) {
        livePrintEngine.startBitmapPrintJob(
            bitmap = bitmap,
            jobName = jobName,
            documentType = documentType,
            printer = defaultPrinter.value,
            settings = settings.value,
            useThermalEscPos = _useThermalEscPos.value
        )
    }

    fun printPdfFile(file: File, jobName: String, documentType: String, pageCount: Int? = null) {
        livePrintEngine.startPdfPrintJob(
            pdfFile = file,
            jobName = jobName,
            documentType = documentType,
            printer = defaultPrinter.value,
            settings = settings.value,
            knownPageCount = pageCount,
            useThermalEscPos = _useThermalEscPos.value
        )
    }

    fun printTextDocument(title: String, bodyText: String) {
        viewModelScope.launch {
            PdfToolsEngine.textToPdf(getApplication(), title, bodyText, settings.value.paperSize).onSuccess { info ->
                printPdfFile(info.file, title.ifBlank { info.displayName }, "Text Document", info.pageCount)
                refreshStorageStats()
            }
        }
    }

    fun printDiagnosticTestPage() {
        viewModelScope.launch {
            val targetName = defaultPrinter.value?.name ?: "Direct Wi-Fi / USB Printer"
            val result = PdfToolsEngine.generatePrinterTestPagePdf(getApplication(), targetName)
            result.onSuccess { info ->
                printPdfFile(info.file, "Printer Diagnostic Test Page", "Test Page", 1)
                refreshStorageStats()
            }
        }
    }

    fun switchDirectPrinterForLastJob() {
        livePrintEngine.reopenPickerForLastJob()
    }

    fun dismissDirectPrinterPicker() {
        livePrintEngine.dismissQueuedPicker()
    }

    // ---- History ----
    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { repository.clearAllHistory() }
    }

    // ---- Settings (Strictly Three Premium Themes Only) ----
    fun setThemeStyle(style: AppThemeStyle) = viewModelScope.launch { settingsRepository.updateTheme(style) }
    fun setPaperSize(size: PaperSize) = viewModelScope.launch { settingsRepository.updatePaperSize(size) }
    fun setPrintQuality(quality: PrintQuality) = viewModelScope.launch { settingsRepository.updatePrintQuality(quality) }
    fun setColorMode(mode: ColorMode) = viewModelScope.launch { settingsRepository.updateColorMode(mode) }
    fun setLanguage(language: AppLanguage) = viewModelScope.launch { settingsRepository.updateLanguage(language) }
    fun setWifiAutoDiscovery(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateWifiAutoDiscovery(enabled) }
    fun setWifiDefaultPort(port: Int) = viewModelScope.launch { settingsRepository.updateWifiDefaultPort(port) }
    fun setPreferIpp(prefer: Boolean) = viewModelScope.launch { settingsRepository.updatePreferIpp(prefer) }
    fun setUsbAutoDetect(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateUsbAutoDetect(enabled) }
    fun setCopies(copies: Int) = viewModelScope.launch { settingsRepository.updateCopies(copies) }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = settingsRepository.calculateStorageStats()
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            settingsRepository.clearTempCache()
            refreshStorageStats()
        }
    }

    fun clearExportedFiles() {
        viewModelScope.launch {
            settingsRepository.clearExports()
            refreshStorageStats()
        }
    }

    override fun onCleared() {
        super.onCleared()
        wifiDiscovery.stopDiscovery()
        usbPrinterManager.unregisterReceiver()
    }
}
