package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Portrait
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.db.PrintHistoryEntity
import com.example.data.db.PrintJobStatus
import com.example.data.db.PrinterConnectionType
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.LocalUiStrings
import com.example.data.prefs.PrintSettings
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DashboardToolItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val route: String,
    val accentTint: Color,
    val testTag: String
)

@Composable
fun DashboardScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    recentHistory: List<PrintHistoryEntity>,
    onNavigate: (String) -> Unit,
    onPrintTestPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalUiStrings.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val studioTools = listOf(
        DashboardToolItem(
            title = strings.printDocuments,
            subtitle = "PDF & page ranges",
            icon = Icons.Filled.Description,
            route = AppRoute.PRINT_DOCUMENTS,
            accentTint = primary,
            testTag = "tool_print_documents"
        ),
        DashboardToolItem(
            title = strings.printPhotos,
            subtitle = "Direct photo prints",
            icon = Icons.Filled.Image,
            route = AppRoute.PRINT_PHOTOS,
            accentTint = secondary,
            testTag = "tool_print_photos"
        ),
        DashboardToolItem(
            title = strings.photoEditor,
            subtitle = "Crop, filter & BG",
            icon = Icons.Filled.Crop,
            route = AppRoute.PHOTO_EDITOR,
            accentTint = tertiary,
            testTag = "tool_photo_editor"
        ),
        DashboardToolItem(
            title = strings.passportPhotos,
            subtitle = "India 35×45 & A4",
            icon = Icons.Filled.Portrait,
            route = AppRoute.PASSPORT_STUDIO,
            accentTint = primary,
            testTag = "tool_passport_photos"
        ),
        DashboardToolItem(
            title = strings.idCardMaker,
            subtitle = "Front & Back CR80",
            icon = Icons.Filled.Badge,
            route = AppRoute.ID_CARD_MAKER,
            accentTint = secondary,
            testTag = "tool_id_card_maker"
        ),
        DashboardToolItem(
            title = strings.qrPrinting,
            subtitle = "Scan, sheet & stamp",
            icon = Icons.Filled.QrCode2,
            route = AppRoute.QR_PRINTING,
            accentTint = tertiary,
            testTag = "tool_qr_printing"
        ),
        DashboardToolItem(
            title = strings.pdfTools,
            subtitle = "Merge, split, rotate",
            icon = Icons.Filled.PictureAsPdf,
            route = AppRoute.PDF_TOOLS,
            accentTint = primary,
            testTag = "tool_pdf_tools"
        ),
        DashboardToolItem(
            title = strings.connectPrinter,
            subtitle = "Wi-Fi IPP & USB OTG",
            icon = Icons.Filled.Print,
            route = AppRoute.CONNECT_PRINTER,
            accentTint = secondary,
            testTag = "tool_connect_printer"
        ),
        DashboardToolItem(
            title = strings.printHistory,
            subtitle = "Local print logs",
            icon = Icons.Filled.History,
            route = AppRoute.PRINT_HISTORY,
            accentTint = tertiary,
            testTag = "tool_print_history"
        ),
        DashboardToolItem(
            title = strings.settings,
            subtitle = "Themes, paper & DPI",
            icon = Icons.Filled.Settings,
            route = AppRoute.SETTINGS,
            accentTint = primary,
            testTag = "tool_settings"
        )
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Top Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(13.dp),
                        color = Color(0xFF0F172A)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.print_go_icon_1796889304130),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "PRINT GO",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${settings.paperSize.name} • ${settings.printQuality.dpi} DPI • ${settings.colorMode.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onNavigate(AppRoute.SETTINGS) }
                        .testTag("header_theme_chip")
                ) {
                    Text(
                        text = settings.themeStyle.title.split(" ").first(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Studio Hero Printer Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hero_printer_card"),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(198.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_printer_hero_1796889305606),
                        contentDescription = stringResource(R.string.cd_hero_printer),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xEE0B1324),
                                        Color(0xCC0F172A),
                                        Color(0x660F172A)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isConnected = defaultPrinter != null
                            Surface(
                                shape = CircleShape,
                                color = if (isConnected) StatusSuccess.copy(alpha = 0.24f) else StatusWarning.copy(alpha = 0.24f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isConnected) Color(0xFF4ADE80) else Color(0xFFFBBF24))
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isConnected) strings.connected else strings.notConnected,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            if (defaultPrinter != null) {
                                Icon(
                                    imageVector = when (defaultPrinter.typeEnum) {
                                        PrinterConnectionType.WIFI -> Icons.Filled.Wifi
                                        PrinterConnectionType.USB -> Icons.Filled.Usb
                                        PrinterConnectionType.SYSTEM -> Icons.Filled.Print
                                    },
                                    contentDescription = defaultPrinter.typeEnum.label,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = defaultPrinter?.name ?: "Connect Wi-Fi or USB Printer",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = defaultPrinter?.let { "${it.endpointSummary} • ${it.lastStatus}" }
                                    ?: "Auto-discover LAN IPP, Raw 9100, or plug in USB OTG",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onNavigate(AppRoute.CONNECT_PRINTER) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("hero_connect_btn")
                            ) {
                                Text(
                                    text = if (defaultPrinter == null) "Connect Printer" else "Switch Printer",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            FilledTonalButton(
                                onClick = onPrintTestPage,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("hero_test_page_btn")
                            ) {
                                Text("Test Page", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Section Header: Print Studio Tools
        item {
            Text(
                text = strings.quickStudio,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // 2-Column Adaptive Grid for All 10 Studio Modules
        items(studioTools.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { tool ->
                    StudioToolCard(
                        item = tool,
                        onClick = { onNavigate(tool.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // Recent Print History Preview
        if (recentHistory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.recentJobs,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onNavigate(AppRoute.PRINT_HISTORY) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "View All",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "View all print history",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            items(recentHistory.take(3)) { job ->
                RecentJobRow(job = job, onClick = { onNavigate(AppRoute.PRINT_HISTORY) })
            }
        }

        // Mandatory Branded Footer
        item {
            Spacer(Modifier.height(4.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_footer"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PRINT GO • Offline Native Print Engine",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = strings.footerCredit,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StudioToolCard(
    item: DashboardToolItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(item.testTag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(item.accentTint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = item.accentTint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecentJobRow(
    job: PrintHistoryEntity,
    onClick: () -> Unit
) {
    val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
    val badgeColor = when (job.statusEnum) {
        PrintJobStatus.COMPLETED -> StatusSuccess
        PrintJobStatus.FAILED -> StatusError
        PrintJobStatus.CANCELLED -> StatusWarning
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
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
                Text(
                    text = job.documentName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${job.printerName} • ${job.pageCount} pg • ${formatter.format(Date(job.timestamp))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = CircleShape,
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = job.statusEnum.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
