package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.PrinterConnectionType
import com.example.data.db.PrinterProtocol
import com.example.data.db.SavedPrinterEntity
import com.example.engine.printing.DetectedUsbPrinter
import com.example.engine.printing.DiscoveredWifiPrinter
import com.example.engine.printing.QueuedDirectPrintJob
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusSuccess

/**
 * In-app Direct Printer Connect & Dispatch Sheet.
 * Appears automatically inside PRINT GO whenever a print job is started with no physical
 * Wi-Fi or USB OTG printer connected yet — keeping the entire print workflow direct and native.
 */
@Composable
fun DirectPrinterPickerDialog(
    queuedJob: QueuedDirectPrintJob?,
    savedPrinters: List<SavedPrinterEntity>,
    discoveredWifi: List<DiscoveredWifiPrinter>,
    usbPrinters: List<DetectedUsbPrinter>,
    isWifiScanning: Boolean,
    wifiScanStatus: String?,
    onStartWifiScan: () -> Unit,
    onScanUsb: () -> Unit,
    onSelectSavedPrinter: (SavedPrinterEntity) -> Unit,
    onSelectDiscoveredWifi: (DiscoveredWifiPrinter) -> Unit,
    onSelectUsbPrinter: (DetectedUsbPrinter) -> Unit,
    onConnectManualWifiAndPrint: (name: String, host: String, port: Int, protocol: PrinterProtocol, thermal: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    if (queuedJob == null) return

    var manualName by remember { mutableStateOf("Office Wi-Fi Printer") }
    var manualHost by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("631") }
    var selectedMode by remember { mutableStateOf(0) } // 0 = IPP 631, 1 = Raw TCP 9100, 2 = Thermal ESC/POS

    val directSaved = remember(savedPrinters) {
        savedPrinters.filter { it.typeEnum != PrinterConnectionType.SYSTEM }
    }

    LaunchedEffect(queuedJob.jobName) {
        onScanUsb()
        if (!isWifiScanning) onStartWifiScan()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 680.dp)
                .testTag("direct_printer_picker_dialog"),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DIRECT PRINTER DISPATCH",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Choose Wi-Fi or USB Printer",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${queuedJob.jobName} • ${queuedJob.pageCount} pg • ${queuedJob.settings.paperSize.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Close printer picker",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Saved Direct Printers
                    if (directSaved.isNotEmpty()) {
                        Text(
                            text = "Saved Direct Printers",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        directSaved.forEach { printer ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectSavedPrinter(printer) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (printer.typeEnum == PrinterConnectionType.USB) Icons.Filled.Usb else Icons.Filled.Wifi,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(printer.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            printer.endpointSummary,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                        Text(
                                            text = "Print",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Live Wi-Fi Auto-Discovery
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Radar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Nearby Wi-Fi Printers",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(onClick = onStartWifiScan) {
                            if (isWifiScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Scanning…")
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan")
                            }
                        }
                    }

                    wifiScanStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (discoveredWifi.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isWifiScanning) "Looking for Wi-Fi IPP (631) & JetDirect (9100) printers on your LAN..."
                                else "No Wi-Fi printers auto-discovered yet. Enter printer IP below or plug a USB OTG cable.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        discoveredWifi.forEach { wifi ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectDiscoveredWifi(wifi) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Wifi, contentDescription = null, tint = StatusSuccess)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(wifi.serviceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${wifi.host}:${wifi.port} • ${wifi.protocol.label}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(onClick = { onSelectDiscoveredWifi(wifi) }) {
                                        Text("Print")
                                    }
                                }
                            }
                        }
                    }

                    // USB OTG Printers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Usb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "USB OTG Printers",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(onClick = onScanUsb) {
                            Text("Detect USB")
                        }
                    }

                    if (usbPrinters.isNotEmpty()) {
                        usbPrinters.forEach { usb ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectUsbPrinter(usb) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Usb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(usb.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (usb.hasPermission) "USB Ready" else "Tap to grant USB permission & print",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(onClick = { onSelectUsbPrinter(usb) }) {
                                        Text("Print")
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Plug a USB OTG cable into your printer and tap Detect USB.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider()

                    // Manual Direct Wi-Fi IP Quick Entry
                    Text(
                        text = "Direct Wi-Fi Printer IP",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedMode == 0,
                            onClick = {
                                selectedMode = 0
                                manualPort = "631"
                            },
                            label = { Text("IPP 631") }
                        )
                        FilterChip(
                            selected = selectedMode == 1,
                            onClick = {
                                selectedMode = 1
                                manualPort = "9100"
                            },
                            label = { Text("Raw 9100") }
                        )
                        FilterChip(
                            selected = selectedMode == 2,
                            onClick = {
                                selectedMode = 2
                                manualPort = "9100"
                            },
                            label = { Text("Thermal") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualHost,
                            onValueChange = { manualHost = it },
                            label = { Text("Printer IP (e.g. 192.168.1.50)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.7f)
                                .testTag("picker_manual_ip_input")
                        )
                        OutlinedTextField(
                            value = manualPort,
                            onValueChange = { manualPort = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    OutlinedTextField(
                        value = manualName,
                        onValueChange = { manualName = it },
                        label = { Text("Printer Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val host = manualHost.trim()
                            if (host.isNotEmpty()) {
                                val protocol = if (selectedMode == 0) PrinterProtocol.IPP else PrinterProtocol.RAW_9100
                                val defaultPort = if (selectedMode == 0) 631 else 9100
                                val port = manualPort.toIntOrNull() ?: defaultPort
                                onConnectManualWifiAndPrint(
                                    manualName.trim().ifEmpty { "Wi-Fi Printer ($host)" },
                                    host,
                                    port,
                                    protocol,
                                    selectedMode == 2
                                )
                            }
                        },
                        enabled = manualHost.trim().isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_connect_and_print_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Connect & Send Print Job Directly")
                    }
                }
            }
        }
    }
}
