package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.AppLanguage
import com.example.data.prefs.AppThemeStyle
import com.example.data.prefs.ColorMode
import com.example.data.prefs.PaperSize
import com.example.data.prefs.PrintQuality
import com.example.data.prefs.PrintSettings
import com.example.data.prefs.StorageStats

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: PrintSettings,
    defaultPrinter: SavedPrinterEntity?,
    storageStats: StorageStats,
    onSelectTheme: (AppThemeStyle) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectPaperSize: (PaperSize) -> Unit,
    onSelectPrintQuality: (PrintQuality) -> Unit,
    onSelectColorMode: (ColorMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleWifiAutoDiscovery: (Boolean) -> Unit,
    onTogglePreferIpp: (Boolean) -> Unit,
    onSetDefaultPort: (Int) -> Unit,
    onToggleUsbAutoDetect: (Boolean) -> Unit,
    onToggleAutoFallback: (Boolean) -> Unit,
    onSetCopies: (Int) -> Unit,
    onOpenPrinters: () -> Unit,
    onRefreshStorage: () -> Unit,
    onClearCache: () -> Unit,
    onClearExports: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    LaunchedEffect(Unit) { onRefreshStorage() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("settings_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. THREE PREMIUM THEMES
            item {
                SettingsSectionCard(title = "Premium Themes") {
                    AppThemeStyle.entries.forEach { style ->
                        val isSelected = settings.themeStyle == style
                        val swatches = when (style) {
                            AppThemeStyle.CLASSIC_PROFESSIONAL -> listOf(Color(0xFF1E293B), Color(0xFFB45309), Color(0xFF0F766E))
                            AppThemeStyle.MODERN_BLUE -> listOf(Color(0xFF0057D9), Color(0xFF0284C7), Color(0xFFDBEAFE))
                            AppThemeStyle.PREMIUM_PURPLE -> listOf(Color(0xFF5B21B6), Color(0xFF9333EA), Color(0xFFEDE9FE))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectTheme(style) }
                                .padding(12.dp)
                                .testTag("theme_option_${style.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(style.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    style.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                swatches.forEach { color ->
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(1.dp, Color.White, CircleShape)
                                    )
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Selected theme",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Dark Appearance", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Switch active theme into dark studio mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.darkMode,
                            onCheckedChange = onToggleDarkMode,
                            modifier = Modifier.testTag("dark_mode_switch")
                        )
                    }
                }
            }

            // 2. PRINTER MANAGEMENT
            item {
                SettingsSectionCard(title = "Printer Management") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                defaultPrinter?.name ?: "No default printer configured",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                defaultPrinter?.endpointSummary ?: "Tap Manage to connect Wi-Fi or USB printer",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = onOpenPrinters) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Manage")
                        }
                    }
                }
            }

            // 3. WI-FI & USB SETTINGS
            item {
                SettingsSectionCard(title = "Wi-Fi & USB OTG Settings") {
                    SettingsSwitchRow(
                        title = "Auto-discover Wi-Fi printers (mDNS)",
                        subtitle = "Automatically detect IPP, AirPrint, and JetDirect printers on LAN",
                        checked = settings.wifiAutoDiscovery,
                        onCheckedChange = onToggleWifiAutoDiscovery
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsSwitchRow(
                        title = "Prefer IPP 2.0 Protocol",
                        subtitle = "Use IPP (port 631) before Raw TCP Socket (port 9100)",
                        checked = settings.preferIppProtocol,
                        onCheckedChange = onTogglePreferIpp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Default Wi-Fi Port", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(9100 to "9100 (Raw)", 631 to "631 (IPP)", 515 to "515 (LPD)").forEach { (port, label) ->
                            FilterChip(
                                selected = settings.wifiDefaultPort == port,
                                onClick = { onSetDefaultPort(port) },
                                label = { Text(label) }
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    SettingsSwitchRow(
                        title = "USB OTG Auto-Detect",
                        subtitle = "Detect USB Printer Class (0x07) automatically on OTG attach",
                        checked = settings.usbAutoDetect,
                        onCheckedChange = onToggleUsbAutoDetect
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    SettingsSwitchRow(
                        title = "Auto-Fallback to Android Print Spooler",
                        subtitle = "Automatically send via Android Print Spooler if direct Wi-Fi/USB printer is unreachable",
                        checked = settings.autoFallbackToSystemPrint,
                        onCheckedChange = onToggleAutoFallback
                    )
                }
            }

            // 4. PAPER SIZE, PRINT QUALITY & COLOUR MODE
            item {
                SettingsSectionCard(title = "Paper Size, Quality & Colour") {
                    Text("Paper Size", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PaperSize.entries.forEach { size ->
                            FilterChip(
                                selected = settings.paperSize == size,
                                onClick = { onSelectPaperSize(size) },
                                label = { Text(size.name.replace("_", " ")) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Print Quality", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PrintQuality.entries.forEach { q ->
                            FilterChip(
                                selected = settings.printQuality == q,
                                onClick = { onSelectPrintQuality(q) },
                                label = { Text(q.label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Colour Mode", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ColorMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.colorMode == mode,
                                onClick = { onSelectColorMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Default Print Copies: ${settings.copies}", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onSetCopies((settings.copies - 1).coerceAtLeast(1)) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                            ) { Text("-") }
                            OutlinedButton(
                                onClick = { onSetCopies((settings.copies + 1).coerceAtMost(50)) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                            ) { Text("+") }
                        }
                    }
                }
            }

            // 5. LANGUAGE SELECTION
            item {
                SettingsSectionCard(title = "Language Selection") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.displayName) }
                            )
                        }
                    }
                }
            }

            // 6. STORAGE MANAGEMENT
            item {
                SettingsSectionCard(title = "Local Storage Management") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "Print Cache: ${formatBytes(storageStats.cacheBytes)}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Exported PDFs/Sheets: ${formatBytes(storageStats.exportsBytes)} (${storageStats.exportedFileCount} files)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onClearCache,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("clear_cache_btn")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear Cache")
                        }
                        OutlinedButton(
                            onClick = onClearExports,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Exports")
                        }
                    }
                }
            }

            // 7. ABOUT PRINT GO
            item {
                SettingsSectionCard(title = "About PRINT GO") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("PRINT GO • Version 1.0.0", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Developer: KOLETI MANIDEEP",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "100% Offline-First Native Android Printing Studio. No Firebase, no mandatory cloud account, no ads, and zero third-party printing apps required. Supports Wi-Fi IPP 2.0, Raw TCP 9100, USB OTG Class 7, and Android Native Print Spooler.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Made by KOLETI MANIDEEP",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024f)
        else -> String.format("%.2f MB", bytes / (1024f * 1024f))
    }
}
