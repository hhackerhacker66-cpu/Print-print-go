package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class BentoTool(
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val route: String,
    val tint: Color,
    val tag: String
)

@Composable
fun DashboardScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    recentHistory: List<PrintHistoryEntity>,
    isAutoSettingUp: Boolean,
    autoSetupStatus: String?,
    onAutoSetupPrinter: () -> Unit,
    onNavigate: (String) -> Unit,
    onPrintTestPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalUiStrings.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val featuredStudios = listOf(
        BentoTool(
            title = strings.passportPhotos,
            subtitle = "India 35×45 mm & A4 auto-grid",
            badge = "STUDIO",
            icon = Icons.Filled.Portrait,
            route = AppRoute.PASSPORT_STUDIO,
            tint = primary,
            tag = "tool_passport_photos"
        ),
        BentoTool(
            title = strings.idCardMaker,
            subtitle = "Front & Back CR80 Aadhaar/PAN",
            badge = "CR80",
            icon = Icons.Filled.Badge,
            route = AppRoute.ID_CARD_MAKER,
            tint = secondary,
            tag = "tool_id_card_maker"
        ),
        BentoTool(
            title = strings.photoEditor,
            subtitle = "Crop, filter, BG replace & print",
            badge = "PRO",
            icon = Icons.Filled.Crop,
            route = AppRoute.PHOTO_EDITOR,
            tint = tertiary,
            tag = "tool_photo_editor"
        )
    )

    val allWorkspaceTools = listOf(
        BentoTool(
            title = strings.printDocuments,
            subtitle = "PDF, notes & page range",
            badge = "DOC",
            icon = Icons.Filled.Description,
            route = AppRoute.PRINT_DOCUMENTS,
            tint = primary,
            tag = "tool_print_documents"
        ),
        BentoTool(
            title = strings.printPhotos,
            subtitle = "Batch gallery prints",
            badge = "HD",
            icon = Icons.Filled.Image,
            route = AppRoute.PRINT_PHOTOS,
            tint = secondary,
            tag = "tool_print_photos"
        ),
        BentoTool(
            title = strings.pdfTools,
            subtitle = "View, merge, split, rotate",
            badge = "PDF",
            icon = Icons.Filled.PictureAsPdf,
            route = AppRoute.PDF_TOOLS,
            tint = tertiary,
            tag = "tool_pdf_tools"
        ),
        BentoTool(
            title = strings.qrPrinting,
            subtitle = "Scan, sheets & doc stamp",
            badge = "QR",
            icon = Icons.Filled.QrCode2,
            route = AppRoute.QR_PRINTING,
            tint = primary,
            tag = "tool_qr_printing"
        ),
        BentoTool(
            title = strings.connectPrinter,
            subtitle = "Wi-Fi scan, IPP & USB",
            badge = "LINK",
            icon = Icons.Filled.Print,
            route = AppRoute.CONNECT_PRINTER,
            tint = secondary,
            tag = "tool_connect_printer"
        ),
        BentoTool(
            title = strings.printHistory,
            subtitle = "${recentHistory.size}+ logged jobs",
            badge = "LOG",
            icon = Icons.Filled.History,
            route = AppRoute.PRINT_HISTORY,
            tint = tertiary,
            tag = "tool_print_history"
        ),
        BentoTool(
            title = strings.settings,
            subtitle = "3 Themes, paper & DPI",
            badge = "PREFS",
            icon = Icons.Filled.Settings,
            route = AppRoute.SETTINGS,
            tint = primary,
            tag = "tool_settings"
        )
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Sleek Top Studio Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0F172A),
                        shadowElevation = 3.dp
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
                                letterSpacing = 1.8.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "NATIVE PRINT STUDIO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                letterSpacing = 1.1.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clip(CircleShape)
                        .clickable { onNavigate(AppRoute.SETTINGS) }
                        .testTag("header_theme_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Palette,
                            contentDescription = "Change theme",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = settings.themeStyle.title.substringBefore(" "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // 2. Command Center Hero Printer Deck
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hero_printer_card"),
                shape = RoundedCornerShape(26.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF0A1324),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                                    Color(0xFF0F172A)
                                )
                            )
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_printer_hero_1796889305606),
                        contentDescription = stringResource(R.string.cd_hero_printer),
                        contentScale = ContentScale.Crop,
                        alpha = 0.24f,
                        modifier = Modifier.matchParentSize()
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Top Row: Live Status Pill + Auto Setup Action
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isAutoSettingUp) Color(0xFF38BDF8) else Color(0xFF4ADE80))
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = if (isAutoSettingUp) "AUTO SETUP..." else if (defaultPrinter != null) strings.connected else "READY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF38BDF8).copy(alpha = 0.22f),
                                modifier = Modifier
                                    .border(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.45f), CircleShape)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isAutoSettingUp, onClick = onAutoSetupPrinter)
                                    .testTag("hero_auto_setup_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isAutoSettingUp) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.AutoFixHigh,
                                            contentDescription = "Auto setup printer",
                                            tint = Color(0xFFBAE6FD),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Auto Setup",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (!autoSetupStatus.isNullOrBlank()) {
                            Text(
                                text = autoSetupStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFBAE6FD),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Active Printer Name + Transport Endpoint
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { onNavigate(AppRoute.CONNECT_PRINTER) }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF38BDF8).copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (defaultPrinter?.typeEnum) {
                                            PrinterConnectionType.WIFI -> Icons.Filled.Wifi
                                            PrinterConnectionType.USB -> Icons.Filled.Usb
                                            else -> Icons.Filled.Print
                                        },
                                        contentDescription = "Active printer",
                                        tint = Color(0xFF7DD3FC),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = defaultPrinter?.name ?: "Android Native Print Driver",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = defaultPrinter?.endpointSummary ?: "Built-in OS Spooler • Tap to switch Wi-Fi/USB",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Manage printers",
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Instant Print Quick Actions Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onNavigate(AppRoute.PRINT_DOCUMENTS) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF0F172A)
                                ),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hero_quick_doc_btn")
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Print Doc", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onNavigate(AppRoute.PRINT_PHOTOS) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF38BDF8),
                                    contentColor = Color(0xFF082F49)
                                ),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hero_quick_photo_btn")
                            ) {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Photo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable(onClick = onPrintTestPage)
                                    .testTag("hero_test_page_btn")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Test",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Featured Pro Studios (Horizontal Asymmetric Carousel)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Creative Print Studios",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(featuredStudios) { studio ->
                        FeaturedStudioCard(
                            tool = studio,
                            onClick = { onNavigate(studio.route) }
                        )
                    }
                }
            }
        }

        // 4. All Workspace Tools Bento Grid
        item {
            Text(
                text = strings.quickStudio,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(allWorkspaceTools.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { tool ->
                    BentoToolCard(
                        tool = tool,
                        onClick = { onNavigate(tool.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // 5. Recent Print Activity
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
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNavigate(AppRoute.PRINT_HISTORY) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            items(recentHistory.take(3)) { job ->
                DashboardHistoryTile(job = job, onClick = { onNavigate(AppRoute.PRINT_HISTORY) })
            }
        }

        // 6. Signature Branded Footer
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_footer"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 15.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PRINT GO • Direct Wi-Fi, USB OTG & Android Spooler",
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
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FeaturedStudioCard(
    tool: BentoTool,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(tool.tag),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(tool.tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(tool.icon, contentDescription = tool.title, tint = tool.tint, modifier = Modifier.size(24.dp))
                }
                Surface(shape = CircleShape, color = tool.tint.copy(alpha = 0.12f)) {
                    Text(
                        text = tool.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = tool.tint,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BentoToolCard(
    tool: BentoTool,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(tool.tag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tool.tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(tool.icon, contentDescription = tool.title, tint = tool.tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle,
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
private fun DashboardHistoryTile(
    job: PrintHistoryEntity,
    onClick: () -> Unit
) {
    val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
    val badgeColor = when (job.statusEnum) {
        PrintJobStatus.COMPLETED -> StatusSuccess
        PrintJobStatus.FAILED -> StatusError
        PrintJobStatus.CANCELLED -> StatusWarning
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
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
                    text = "${job.printerName} • ${job.pageCount} pg • ${fmt.format(Date(job.timestamp))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = CircleShape, color = badgeColor.copy(alpha = 0.14f)) {
                Text(
                    text = job.statusEnum.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
