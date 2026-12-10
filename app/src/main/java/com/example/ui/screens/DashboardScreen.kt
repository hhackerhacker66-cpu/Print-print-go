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
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Portrait
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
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
import com.example.data.prefs.AppThemeStyle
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

private data class StudioTile(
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
    onSelectTheme: (AppThemeStyle) -> Unit,
    onAutoSetupPrinter: () -> Unit,
    onNavigate: (String) -> Unit,
    onPrintTestPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalUiStrings.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val directPrinter = defaultPrinter?.takeIf { it.typeEnum != PrinterConnectionType.SYSTEM }

    val featuredStudios = listOf(
        StudioTile(
            title = strings.passportPhotos,
            subtitle = "Visual crop guide, BG & A4 sheet",
            badge = "CROP + A4",
            icon = Icons.Filled.Portrait,
            route = AppRoute.PASSPORT_STUDIO,
            tint = primary,
            tag = "tool_passport_photos"
        ),
        StudioTile(
            title = strings.photoEditor,
            subtitle = "Touch crop, filters, BG & print",
            badge = "EDITOR",
            icon = Icons.Filled.Crop,
            route = AppRoute.PHOTO_EDITOR,
            tint = secondary,
            tag = "tool_photo_editor"
        ),
        StudioTile(
            title = strings.idCardMaker,
            subtitle = "Front & Back crop CR80 cards",
            badge = "ID CARD",
            icon = Icons.Filled.Badge,
            route = AppRoute.ID_CARD_MAKER,
            tint = tertiary,
            tag = "tool_id_card_maker"
        )
    )

    val workspaceTools = listOf(
        StudioTile(
            title = strings.printDocuments,
            subtitle = "PDF, notes & range",
            badge = "DOC",
            icon = Icons.Filled.Description,
            route = AppRoute.PRINT_DOCUMENTS,
            tint = primary,
            tag = "tool_print_documents"
        ),
        StudioTile(
            title = strings.printPhotos,
            subtitle = "HD gallery prints",
            badge = "PHOTO",
            icon = Icons.Filled.Image,
            route = AppRoute.PRINT_PHOTOS,
            tint = secondary,
            tag = "tool_print_photos"
        ),
        StudioTile(
            title = strings.pdfTools,
            subtitle = "Merge, split, rotate",
            badge = "PDF",
            icon = Icons.Filled.PictureAsPdf,
            route = AppRoute.PDF_TOOLS,
            tint = tertiary,
            tag = "tool_pdf_tools"
        ),
        StudioTile(
            title = strings.qrPrinting,
            subtitle = "Scan, sheet & stamp",
            badge = "QR",
            icon = Icons.Filled.QrCode2,
            route = AppRoute.QR_PRINTING,
            tint = primary,
            tag = "tool_qr_printing"
        ),
        StudioTile(
            title = strings.connectPrinter,
            subtitle = "Direct Wi-Fi & USB",
            badge = "DIRECT",
            icon = Icons.Filled.Print,
            route = AppRoute.CONNECT_PRINTER,
            tint = secondary,
            tag = "tool_connect_printer"
        ),
        StudioTile(
            title = strings.printHistory,
            subtitle = "${recentHistory.size}+ local jobs",
            badge = "LOG",
            icon = Icons.Filled.History,
            route = AppRoute.PRINT_HISTORY,
            tint = tertiary,
            tag = "tool_print_history"
        ),
        StudioTile(
            title = strings.settings,
            subtitle = "3 Themes & paper",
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
            .background(MaterialTheme.colorScheme.background)
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Fresh Architectural Theme-Reactive Header + Floating Direct Printer Deck
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(primary, secondary)
                        )
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_printer_hero_1796889305606),
                    contentDescription = stringResource(R.string.cd_hero_printer),
                    contentScale = ContentScale.Crop,
                    alpha = 0.14f,
                    modifier = Modifier.matchParentSize()
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Brand Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.size(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                shadowElevation = 4.dp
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
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = "DIRECT PRINTER INTERFACE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        letterSpacing = 1.0.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.84f)
                                )
                            }
                        }

                        // Auto-Scan Direct Printer Button
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.20f),
                            modifier = Modifier
                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .clip(CircleShape)
                                .clickable(enabled = !isAutoSettingUp, onClick = onAutoSetupPrinter)
                                .testTag("hero_auto_setup_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isAutoSettingUp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.AutoFixHigh,
                                        contentDescription = "Auto scan printer",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isAutoSettingUp) "Scanning" else "Auto Scan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Instant 3-Theme Switcher Strip (Strictly 3 Themes Only)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val themeOptions = listOf(
                            Triple(AppThemeStyle.CLASSIC_PROFESSIONAL, "Classic", Color(0xFFB45309)),
                            Triple(AppThemeStyle.MODERN_BLUE, "Blue", Color(0xFF0284C7)),
                            Triple(AppThemeStyle.PREMIUM_PURPLE, "Purple", Color(0xFF9333EA))
                        )
                        themeOptions.forEach { (style, shortLabel, dotColor) ->
                            val selected = settings.themeStyle == style
                            Surface(
                                shape = CircleShape,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable { onSelectTheme(style) }
                                    .testTag("quick_theme_${style.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                            .border(1.dp, Color.White, CircleShape)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) primary else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Crisp White Direct Printer Deck Card
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hero_printer_card"),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(15.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                    .clickable { onNavigate(AppRoute.CONNECT_PRINTER) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(primary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when (directPrinter?.typeEnum) {
                                                PrinterConnectionType.WIFI -> Icons.Filled.Wifi
                                                PrinterConnectionType.USB -> Icons.Filled.Usb
                                                else -> Icons.Filled.Print
                                            },
                                            contentDescription = "Direct printer",
                                            tint = primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (directPrinter != null) StatusSuccess else StatusWarning)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = directPrinter?.name ?: "Connect Direct Printer",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = directPrinter?.endpointSummary
                                                ?: "Direct Wi-Fi IPP / Raw 9100 / USB OTG",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Open printer hub",
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            if (!autoSetupStatus.isNullOrBlank()) {
                                Text(
                                    text = autoSetupStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 4 Quick Action Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QuickHeroPill(
                                    icon = Icons.Filled.Description,
                                    label = "Doc",
                                    filled = true,
                                    onClick = { onNavigate(AppRoute.PRINT_DOCUMENTS) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_quick_doc_btn")
                                )
                                QuickHeroPill(
                                    icon = Icons.Filled.Image,
                                    label = "Photo",
                                    filled = false,
                                    onClick = { onNavigate(AppRoute.PRINT_PHOTOS) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hero_quick_photo_btn")
                                )
                                QuickHeroPill(
                                    icon = Icons.Filled.Portrait,
                                    label = "Passport",
                                    filled = false,
                                    onClick = { onNavigate(AppRoute.PASSPORT_STUDIO) },
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .testTag("hero_quick_passport_btn")
                                )
                                QuickHeroPill(
                                    icon = Icons.Filled.Print,
                                    label = "Test",
                                    filled = false,
                                    onClick = onPrintTestPage,
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .testTag("hero_test_page_btn")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Pro Photo & Passport Studios (with Interactive Visual Crop)
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Photo & Passport Studios",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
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

        // 3. Complete Print Workspace Bento Grid
        item {
            Text(
                text = strings.quickStudio,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        items(workspaceTools.chunked(2)) { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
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

        // 4. Recent Direct Print Activity
        if (recentHistory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.recentJobs,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNavigate(AppRoute.PRINT_HISTORY) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            items(recentHistory.take(3)) { job ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    DashboardHistoryTile(job = job, onClick = { onNavigate(AppRoute.PRINT_HISTORY) })
                }
            }
        }

        // 5. Signature Branded Footer
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("dashboard_footer"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 15.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PRINT GO • Direct Wi-Fi IPP, Raw TCP 9100 & USB OTG",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = strings.footerCredit,
                        style = MaterialTheme.typography.titleSmall,
                        color = primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickHeroPill(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val fg = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = bg,
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FeaturedStudioCard(
    tool: StudioTile,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(204.dp)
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
                Surface(shape = CircleShape, color = tool.tint.copy(alpha = 0.14f)) {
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
    tool: StudioTile,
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
                    .background(tool.tint.copy(alpha = 0.14f)),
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
                    fontWeight = FontWeight.SemiBold,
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
