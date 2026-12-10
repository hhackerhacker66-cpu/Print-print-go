package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.hardware.usb.UsbDevice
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
import com.example.engine.printing.UsbPrinterManager
import com.example.engine.printing.WifiPrinterDiscovery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    val savedPrinters: StateFlow<List<SavedPrinterEntity>> = repository.savedPrinters.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val defaultPrinter: StateFlow<SavedPrinterEntity?> = repository.defaultPrinter.stateIn(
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
    val usbPrinters: StateFlow<List<DetectedUsbPrinter>> = usbPrinterManager.usbPrinters
    val usbMessage: StateFlow<String?> = usbPrinterManager.permissionMessage
    val livePrintState: StateFlow<LivePrintState> = livePrintEngine.state

    private val _storageStats = MutableStateFlow(StorageStats(0, 0, 0))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _probeFeedback = MutableStateFlow<String?>(null)
    val probeFeedback: StateFlow<String?> = _probeFeedback.asStateFlow()

    init {
        usbPrinterManager.registerReceiver()
        usbPrinterManager.scanUsbDevices(includeAllDevices = false)
        refreshStorageStats()
    }

    fun attachActivityProvider(provider: () -> Activity?) {
        livePrintEngine.attachActivityProvider(provider)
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

    fun connectDiscoveredWifiPrinter(discovered: DiscoveredWifiPrinter) {
        viewModelScope.launch {
            _probeFeedback.value = "Checking ${discovered.serviceName}..."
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
                ippPath = discovered.ippPath,
                isDefault = true,
                lastStatus = probe.statusText
            )
            repository.saveAndSelectPrinter(entity)
            _probeFeedback.value = "${discovered.serviceName}: ${probe.statusText}"
        }
    }

    fun addManualWifiPrinter(
        name: String,
        host: String,
        port: Int,
        protocol: PrinterProtocol,
        ippPath: String = "/ipp/print"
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
                ippPath = ippPath.ifBlank { "/ipp/print" },
                isDefault = true,
                lastStatus = probe.statusText
            )
            repository.saveAndSelectPrinter(entity)
            _probeFeedback.value = "$cleanName saved — ${probe.statusText}"
        }
    }

    fun connectUsbPrinter(usb: DetectedUsbPrinter) {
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
            repository.saveAndSelectPrinter(entity)
            _probeFeedback.value = "Selected USB printer: ${usb.displayName}"
        }
    }

    fun selectAndroidNativePrinter() {
        viewModelScope.launch {
            repository.ensureSystemPrinterFallback()
            _probeFeedback.value = "Android Native Print Driver selected"
        }
    }

    fun selectSavedPrinter(printer: SavedPrinterEntity) {
        viewModelScope.launch {
            repository.selectDefaultPrinter(printer.id)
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
                _probeFeedback.value = "Active printer: ${printer.name}"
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
            } else {
                _probeFeedback.value = "${printer.name}: OS Spooler Ready"
            }
        }
    }

    fun deleteSavedPrinter(printer: SavedPrinterEntity) {
        viewModelScope.launch { repository.deletePrinter(printer) }
    }

    fun clearProbeFeedback() {
        _probeFeedback.value = null
    }

    // ---- Direct Printing Triggers ----
    fun printBitmap(bitmap: Bitmap, jobName: String, documentType: String) {
        livePrintEngine.startBitmapPrintJob(
            bitmap = bitmap,
            jobName = jobName,
            documentType = documentType,
            printer = defaultPrinter.value,
            settings = settings.value
        )
    }

    fun printPdfFile(file: File, jobName: String, documentType: String, pageCount: Int? = null) {
        livePrintEngine.startPdfPrintJob(
            pdfFile = file,
            jobName = jobName,
            documentType = documentType,
            printer = defaultPrinter.value,
            settings = settings.value,
            knownPageCount = pageCount
        )
    }

    fun printDiagnosticTestPage() {
        viewModelScope.launch {
            val targetName = defaultPrinter.value?.name ?: "Android Native Print Driver"
            val result = PdfToolsEngine.generatePrinterTestPagePdf(getApplication(), targetName)
            result.onSuccess { info ->
                printPdfFile(info.file, "Printer Diagnostic Test Page", "Test Page", 1)
                refreshStorageStats()
            }
        }
    }

    // ---- History ----
    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { repository.clearAllHistory() }
    }

    // ---- Settings ----
    fun setThemeStyle(style: AppThemeStyle) = viewModelScope.launch { settingsRepository.updateTheme(style) }
    fun setDarkMode(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateDarkMode(enabled) }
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
