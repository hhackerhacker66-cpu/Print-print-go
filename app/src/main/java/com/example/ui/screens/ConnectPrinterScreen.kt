package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.PrinterConnectionType
import com.example.data.db.PrinterProtocol
import com.example.data.db.SavedPrinterEntity
import com.example.engine.printing.DetectedUsbPrinter
import com.example.engine.printing.DiscoveredWifiPrinter
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectPrinterScreen(
    savedPrinters: List<SavedPrinterEntity>,
    discoveredWifiPrinters: List<DiscoveredWifiPrinter>,
    isWifiScanning: Boolean,
    wifiScanStatus: String?,
    wifiScanProgress: Float,
    usbPrinters: List<DetectedUsbPrinter>,
    probeFeedback: String?,
    usbMessage: String?,
    defaultPort: Int,
    useThermalEscPos: Boolean,
    isAutoSettingUp: Boolean,
    autoSetupStatus: String?,
    onAutoSetupPrinter: () -> Unit,
    onToggleThermalEscPos: (Boolean) -> Unit,
    onStartWifiScan: () -> Unit,
    onStopWifiScan: () -> Unit,
    onConnectWifiDiscovered: (DiscoveredWifiPrinter) -> Unit,
    onAddManualWifi: (name: String, host: String, port: Int, protocol: PrinterProtocol, ippPath: String) -> Unit,
    onScanUsb: (Boolean) -> Unit,
    onConnectUsb: (DetectedUsbPrinter) -> Unit,
    onSelectSystemDriver: () -> Unit,
    onSelectSaved: (SavedPrinterEntity) -> Unit,
    onTestSaved: (SavedPrinterEntity) -> Unit,
    onDeleteSaved: (SavedPrinterEntity) -> Unit,
    onPrintTestPage: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var manualName by remember { mutableStateOf("") }
    var manualHost by remember { mutableStateOf("192.168.1.") }
    var manualPort by remember { mutableStateOf(defaultPort.toString()) }
    var manualProtocol by remember { mutableStateOf(PrinterProtocol.IPP) }
    var manualIppPath by remember { mutableStateOf("/ipp/print") }
    var showAllUsb by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { onStopWifiScan() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Printer Connection Hub") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("printer_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onPrintTestPage,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .testTag("printer_test_page_action")
                    ) {
                        Text("Test Print")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("connect_printer_screen")
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Wi-Fi & OS") },
                    icon = { Icon(Icons.Filled.Wifi, contentDescription = "Wi-Fi Printers") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        onScanUsb(showAllUsb)
                    },
                    text = { Text("USB OTG") },
                    icon = { Icon(Icons.Filled.Usb, contentDescription = "USB OTG Printers") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Saved (${savedPrinters.size})") },
                    icon = { Icon(Icons.Filled.Print, contentDescription = "Saved Printers") }
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Printer Setup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = autoSetupStatus ?: "Automatically detects USB OTG, Wi-Fi IPP/9100, or Android Print Driver.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = onAutoSetupPrinter,
                        enabled = !isAutoSettingUp,
                        modifier = Modifier.testTag("printer_hub_auto_setup_btn")
                    ) {
                        if (isAutoSettingUp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Auto")
                        }
                    }
                }
            }

            val bannerText = probeFeedback ?: usbMessage
            if (!bannerText.isNullOrBlank() && bannerText != autoSetupStatus) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            when (selectedTab) {
                0 -> WifiTabContent(
                    discovered = discoveredWifiPrinters,
                    isScanning = isWifiScanning,
                    scanStatus = wifiScanStatus,
                    scanProgress = wifiScanProgress,
                    manualName = manualName,
                    manualHost = manualHost,
                    manualPort = manualPort,
                    manualProtocol = manualProtocol,
                    manualIppPath = manualIppPath,
                    useThermalEscPos = useThermalEscPos,
                    onToggleThermal = onToggleThermalEscPos,
                    onManualNameChange = { manualName = it },
                    onManualHostChange = { manualHost = it },
                    onManualPortChange = { manualPort = it },
                    onManualProtocolChange = {
                        manualProtocol = it
                        manualPort = it.defaultPort.toString()
                    },
                    onManualIppPathChange = { manualIppPath = it },
                    onToggleScan = { if (isWifiScanning) onStopWifiScan() else onStartWifiScan() },
                    onConnectDiscovered = onConnectWifiDiscovered,
                    onSaveManual = {
                        val portInt = manualPort.toIntOrNull() ?: manualProtocol.defaultPort
                        if (manualHost.isNotBlank()) {
                            onAddManualWifi(manualName, manualHost, portInt, manualProtocol, manualIppPath)
                        }
                    },
                    onSelectSystemDriver = onSelectSystemDriver
                )

                1 -> UsbTabContent(
                    usbPrinters = usbPrinters,
                    showAllUsb = showAllUsb,
                    useThermalEscPos = useThermalEscPos,
                    onToggleThermal = onToggleThermalEscPos,
                    onToggleShowAll = {
                        showAllUsb = it
                        onScanUsb(it)
                    },
                    onRefreshUsb = { onScanUsb(showAllUsb) },
                    onConnectUsb = onConnectUsb
                )

                2 -> SavedPrintersTabContent(
                    savedPrinters = savedPrinters,
                    onSelect = onSelectSaved,
                    onTest = onTestSaved,
                    onDelete = onDeleteSaved,
                    onAddSystemDriver = onSelectSystemDriver
                )
            }
        }
    }
}

@Composable
private fun WifiTabContent(
    discovered: List<DiscoveredWifiPrinter>,
    isScanning: Boolean,
    scanStatus: String?,
    scanProgress: Float,
    manualName: String,
    manualHost: String,
    manualPort: String,
    manualProtocol: PrinterProtocol,
    manualIppPath: String,
    useThermalEscPos: Boolean,
    onToggleThermal: (Boolean) -> Unit,
    onManualNameChange: (String) -> Unit,
    onManualHostChange: (String) -> Unit,
    onManualPortChange: (String) -> Unit,
    onManualProtocolChange: (PrinterProtocol) -> Unit,
    onManualIppPathChange: (String) -> Unit,
    onToggleScan: () -> Unit,
    onConnectDiscovered: (DiscoveredWifiPrinter) -> Unit,
    onSaveManual: () -> Unit,
    onSelectSystemDriver: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Universal Android Native Print Spooler Card (Works with ALL HP, Canon, Epson, Brother, Mopria)
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Android Native Print Spooler",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Works immediately with HP, Canon, Epson, Brother, Mopria Wi-Fi Direct & Save as PDF without IP setup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = onSelectSystemDriver,
                            modifier = Modifier.testTag("select_os_driver_btn")
                        ) {
                            Text("Use Now")
                        }
                    }
                }
            }
        }

        // Dual mDNS + Active LAN Subnet Scanner Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Direct Wi-Fi Auto-Scanner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Scans mDNS + your entire Wi-Fi subnet for ports 631 (IPP) & 9100 (Raw)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onToggleScan,
                            modifier = Modifier.testTag("wifi_scan_btn")
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Stop")
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = "Scan Wi-Fi", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan")
                            }
                        }
                    }

                    if (isScanning) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { scanProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            strokeCap = StrokeCap.Round
                        )
                    }

                    if (!scanStatus.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = scanStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (discovered.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        discovered.forEach { printer ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(printer.serviceName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${printer.host}:${printer.port} • ${printer.protocol.name} (${printer.discoverySource})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = { onConnectDiscovered(printer) }) {
                                        Text("Connect")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Manual IP Setup Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Manual Wi-Fi Printer Setup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = manualProtocol == PrinterProtocol.IPP,
                            onClick = { onManualProtocolChange(PrinterProtocol.IPP) },
                            label = { Text("IPP 2.0 (631)") }
                        )
                        FilterChip(
                            selected = manualProtocol == PrinterProtocol.RAW_9100,
                            onClick = { onManualProtocolChange(PrinterProtocol.RAW_9100) },
                            label = { Text("Raw TCP (9100)") }
                        )
                    }

                    OutlinedTextField(
                        value = manualName,
                        onValueChange = onManualNameChange,
                        label = { Text("Printer Name (e.g., Epson EcoTank / HP LaserJet)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_printer_name")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = manualHost,
                            onValueChange = onManualHostChange,
                            label = { Text("Printer IP Address") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.7f)
                                .testTag("manual_printer_ip")
                        )
                        OutlinedTextField(
                            value = manualPort,
                            onValueChange = onManualPortChange,
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_printer_port")
                        )
                    }

                    if (manualProtocol == PrinterProtocol.IPP) {
                        OutlinedTextField(
                            value = manualIppPath,
                            onValueChange = onManualIppPathChange,
                            label = { Text("IPP Path (auto-probes /ipp/print, /ipp/printer, /)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Thermal ESC/POS Mode (58/80mm)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Enable for receipt/label thermal printers on port 9100",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = useThermalEscPos, onCheckedChange = onToggleThermal)
                        }
                    }

                    Button(
                        onClick = onSaveManual,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_printer_save_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add Printer", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Probe, Connect & Remember Printer")
                    }
                }
            }
        }
    }
}

@Composable
private fun UsbTabContent(
    usbPrinters: List<DetectedUsbPrinter>,
    showAllUsb: Boolean,
    useThermalEscPos: Boolean,
    onToggleThermal: (Boolean) -> Unit,
    onToggleShowAll: (Boolean) -> Unit,
    onRefreshUsb: () -> Unit,
    onConnectUsb: (DetectedUsbPrinter) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("USB OTG Direct Printing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Connect any USB Printer (Class 0x07) via OTG adapter",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onRefreshUsb,
                            modifier = Modifier.testTag("usb_scan_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Scan USB", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Thermal ESC/POS Raster Mode", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Enable for USB thermal receipt/label printers; disable for PDF/Laser printers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = useThermalEscPos, onCheckedChange = onToggleThermal)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Inspect all attached USB devices", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = showAllUsb, onCheckedChange = onToggleShowAll)
                    }
                }
            }
        }

        if (usbPrinters.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Usb,
                            contentDescription = "No USB printer connected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("No USB OTG Printer Detected", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Plug in a USB-C / OTG cable connected to your printer, enable OTG in Android settings if required, and tap Scan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(usbPrinters) { usb ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(usb.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "VID:0x${usb.vendorId.toString(16).uppercase()} PID:0x${usb.productId.toString(16).uppercase()} • ${if (usb.hasPermission) "Authorized" else "Tap Authorize"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = { onConnectUsb(usb) }) {
                            Text(if (usb.hasPermission) "Connect" else "Authorize")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedPrintersTabContent(
    savedPrinters: List<SavedPrinterEntity>,
    onSelect: (SavedPrinterEntity) -> Unit,
    onTest: (SavedPrinterEntity) -> Unit,
    onDelete: (SavedPrinterEntity) -> Unit,
    onAddSystemDriver: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (savedPrinters.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.Print,
                            contentDescription = "No remembered printers",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("No Remembered Printers Yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onAddSystemDriver) {
                            Text("Enable Android Native Print Driver")
                        }
                    }
                }
            }
        } else {
            items(savedPrinters, key = { it.id }) { printer ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (printer.isDefault) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when (printer.typeEnum) {
                                        PrinterConnectionType.WIFI -> Icons.Filled.Wifi
                                        PrinterConnectionType.USB -> Icons.Filled.Usb
                                        PrinterConnectionType.SYSTEM -> Icons.Filled.Print
                                    },
                                    contentDescription = printer.typeEnum.label,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(printer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        printer.endpointSummary,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (printer.isDefault) {
                                Surface(shape = CircleShape, color = StatusSuccess.copy(alpha = 0.16f)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Active printer",
                                            tint = StatusSuccess,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Active",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusSuccess,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Status: ${printer.lastStatus}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!printer.isDefault) {
                                Button(onClick = { onSelect(printer) }) {
                                    Text("Set Active")
                                }
                            }
                            OutlinedButton(onClick = { onTest(printer) }) {
                                Icon(Icons.Filled.NetworkCheck, contentDescription = "Check status", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check Status")
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { onDelete(printer) }) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Forget printer",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
