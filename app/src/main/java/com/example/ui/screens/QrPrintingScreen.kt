package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.PrintSettings
import com.example.engine.pdf.PdfFileInfo
import com.example.engine.pdf.PdfToolsEngine
import com.example.engine.qr.QrPlacement
import com.example.engine.qr.QrSheetConfig
import com.example.engine.qr.QrStudioEngine
import com.example.engine.studio.BitmapIoHelper
import com.example.ui.components.ActivePrinterBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QrPrintingScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    onPrintBitmap: (Bitmap, String, String) -> Unit,
    onPrintPdf: (File, String, String, Int) -> Unit,
    onSwitchPrinter: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0 = QR Sheet, 1 = Stamp onto Document
    var qrContentText by remember { mutableStateOf("PRINT GO • Direct Native Printing Studio") }
    var uploadedQrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeQrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scannedText by remember { mutableStateOf<String?>(null) }
    var useUploadedRaw by remember { mutableStateOf(false) }

    var sheetConfig by remember { mutableStateOf(QrSheetConfig()) }
    var sheetPreview by remember { mutableStateOf<Bitmap?>(null) }

    // Stamp onto PDF/Image document
    var targetPdf by remember { mutableStateOf<PdfFileInfo?>(null) }
    var targetDocImage by remember { mutableStateOf<Bitmap?>(null) }
    var stampedPreview by remember { mutableStateOf<Bitmap?>(null) }
    var qrPlacement by remember { mutableStateOf(QrPlacement.BOTTOM_RIGHT) }
    var stampSizeFraction by remember { mutableFloatStateOf(0.22f) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val maxCopies = remember(sheetConfig.qrSizeMm, sheetConfig.caption) {
        QrStudioEngine.calculateMaxQrOnA4(sheetConfig.qrSizeMm, sheetConfig.caption.isNotBlank())
    }

    val qrImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BitmapIoHelper.loadBitmapFromUri(context, uri, 1000).fold(
                    onSuccess = { bmp ->
                        uploadedQrBitmap = bmp
                        val decoded = withContext(Dispatchers.Default) {
                            QrStudioEngine.scanQrFromBitmap(bmp)
                        }
                        decoded.fold(
                            onSuccess = { text ->
                                scannedText = text
                                qrContentText = text
                                useUploadedRaw = false
                                feedback = "QR decoded successfully: $text"
                            },
                            onFailure = {
                                scannedText = null
                                useUploadedRaw = true
                                feedback = "QR image loaded directly (ready to resize & print)"
                            }
                        )
                    },
                    onFailure = { feedback = it.localizedMessage }
                )
            }
        }
    }

    val pdfDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                PdfToolsEngine.copyUriToWorkingPdf(context, uri).fold(
                    onSuccess = { info ->
                        targetPdf = info
                        targetDocImage = null
                        feedback = "PDF loaded for QR stamping: ${info.displayName}"
                    },
                    onFailure = { feedback = it.localizedMessage }
                )
            }
        }
    }

    val imgDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BitmapIoHelper.loadBitmapFromUri(context, uri, 1400).fold(
                    onSuccess = { bmp ->
                        targetDocImage = bmp
                        targetPdf = null
                        feedback = "Image document loaded for QR stamping"
                    },
                    onFailure = { feedback = it.localizedMessage }
                )
            }
        }
    }

    // Generate / select active QR bitmap
    LaunchedEffect(qrContentText, uploadedQrBitmap, useUploadedRaw) {
        activeQrBitmap = if (useUploadedRaw && uploadedQrBitmap != null) {
            uploadedQrBitmap
        } else if (qrContentText.isNotBlank()) {
            withContext(Dispatchers.Default) {
                QrStudioEngine.generateQrBitmap(qrContentText, 600).getOrNull()
            }
        } else {
            uploadedQrBitmap
        }
    }

    // Render A4 QR sheet preview
    LaunchedEffect(activeQrBitmap, sheetConfig) {
        val qr = activeQrBitmap ?: return@LaunchedEffect
        sheetPreview = withContext(Dispatchers.Default) {
            QrStudioEngine.renderQrSheet(qr, sheetConfig, dpi = 135)
        }
    }

    // Render stamped preview for image/PDF
    LaunchedEffect(activeQrBitmap, targetDocImage, targetPdf, qrPlacement, stampSizeFraction) {
        val qr = activeQrBitmap ?: return@LaunchedEffect
        if (targetDocImage != null) {
            stampedPreview = withContext(Dispatchers.Default) {
                QrStudioEngine.stampQrOnImage(targetDocImage!!, qr, qrPlacement, stampSizeFraction)
            }
        } else if (targetPdf != null) {
            val pageBmp = PdfToolsEngine.renderPage(targetPdf!!.file, 0, 960).getOrNull()
            if (pageBmp != null) {
                stampedPreview = withContext(Dispatchers.Default) {
                    QrStudioEngine.stampQrOnImage(pageBmp, qr, qrPlacement, stampSizeFraction)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("QR Code Printing Studio") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("qr_printing_screen")
        ) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Scan, Resize & Sheets") },
                    icon = { Icon(Icons.Filled.QrCode2, contentDescription = null) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Add QR to Document") },
                    icon = { Icon(Icons.Filled.Description, contentDescription = null) }
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    ActivePrinterBar(
                        printer = defaultPrinter,
                        settings = settings,
                        onSwitchPrinter = onSwitchPrinter
                    )
                }

                // QR Input / Upload & Scan Card
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("QR Source (Upload / Scan / Type)", style = MaterialTheme.typography.titleMedium)
                                FilledTonalButton(
                                    onClick = {
                                        qrImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier.testTag("qr_upload_scan_btn")
                                ) {
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload & Scan")
                                }
                            }

                            if (!scannedText.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "Decoded QR: $scannedText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = qrContentText,
                                onValueChange = {
                                    qrContentText = it
                                    useUploadedRaw = false
                                },
                                label = { Text("QR Text / URL / UPI Payment String") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("qr_content_input")
                            )

                            if (uploadedQrBitmap != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !useUploadedRaw,
                                        onClick = { useUploadedRaw = false },
                                        label = { Text("Crisp Regenerated QR") }
                                    )
                                    FilterChip(
                                        selected = useUploadedRaw,
                                        onClick = { useUploadedRaw = true },
                                        label = { Text("Original Uploaded Image") }
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTab == 0) {
                    // QR SHEET PREVIEW & CONFIG
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Resize & QR Sheet Layout", style = MaterialTheme.typography.titleMedium)

                                Text("QR Size: ${sheetConfig.qrSizeMm.roundToInt()} mm × ${sheetConfig.qrSizeMm.roundToInt()} mm", style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = sheetConfig.qrSizeMm,
                                    onValueChange = { sheetConfig = sheetConfig.copy(qrSizeMm = it) },
                                    valueRange = 25f..140f
                                )

                                OutlinedTextField(
                                    value = sheetConfig.caption,
                                    onValueChange = { sheetConfig = sheetConfig.copy(caption = it) },
                                    label = { Text("Optional Label Below QR (e.g., SCAN & PAY)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text("Copies on A4 Sheet (Max $maxCopies)", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(1, 2, 4, 6, 9, 12, 16, maxCopies)
                                        .filter { it <= maxCopies }
                                        .distinct()
                                        .forEach { cnt ->
                                            FilterChip(
                                                selected = sheetConfig.copyCount == cnt,
                                                onClick = { sheetConfig = sheetConfig.copy(copyCount = cnt) },
                                                label = { Text(if (cnt == maxCopies && cnt > 1) "Max ($cnt)" else "$cnt") }
                                            )
                                        }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Show Dashed Cut Guides", style = MaterialTheme.typography.titleSmall)
                                    Switch(
                                        checked = sheetConfig.showCutGuides,
                                        onCheckedChange = { sheetConfig = sheetConfig.copy(showCutGuides = it) }
                                    )
                                }

                                sheetPreview?.let { sheet ->
                                    Image(
                                        bitmap = sheet.asImageBitmap(),
                                        contentDescription = "QR print sheet preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.71f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFE2E8F0))
                                            .padding(6.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val qr = activeQrBitmap ?: return@OutlinedButton
                                            scope.launch {
                                                val hiRes = withContext(Dispatchers.Default) {
                                                    QrStudioEngine.renderQrSheet(qr, sheetConfig, dpi = 240)
                                                }
                                                BitmapIoHelper.saveBitmapToGallery(context, hiRes, "QR_Sheet").fold(
                                                    onSuccess = { path -> feedback = "Saved QR sheet to $path" },
                                                    onFailure = { feedback = it.localizedMessage }
                                                )
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save Sheet")
                                    }
                                    Button(
                                        onClick = {
                                            val qr = activeQrBitmap ?: return@Button
                                            scope.launch {
                                                val hiRes = withContext(Dispatchers.Default) {
                                                    QrStudioEngine.renderQrSheet(qr, sheetConfig, dpi = 240)
                                                }
                                                onPrintBitmap(hiRes, "QR_Sheet_${sheetConfig.copyCount}pcs", "QR Code")
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("qr_print_sheet_btn")
                                    ) {
                                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Print QR Sheet")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // STAMP QR ONTO DOCUMENT (PDF or Image)
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Add QR Code to Document", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    FilledTonalButton(
                                        onClick = { pdfDocPicker.launch(arrayOf("application/pdf")) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Pick PDF") }
                                    FilledTonalButton(
                                        onClick = {
                                            imgDocPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Pick Image") }
                                }

                                Text("Placement Corner", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    QrPlacement.entries.forEach { pos ->
                                        FilterChip(
                                            selected = qrPlacement == pos,
                                            onClick = { qrPlacement = pos },
                                            label = { Text(pos.label) }
                                        )
                                    }
                                }

                                Text("QR Size (${(stampSizeFraction * 100).roundToInt()}% of page width)", style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = stampSizeFraction,
                                    onValueChange = { stampSizeFraction = it },
                                    valueRange = 0.12f..0.42f
                                )

                                stampedPreview?.let { preview ->
                                    Image(
                                        bitmap = preview.asImageBitmap(),
                                        contentDescription = "Document with stamped QR preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.75f)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }

                                Button(
                                    onClick = {
                                        val qr = activeQrBitmap ?: return@Button
                                        if (targetPdf != null) {
                                            scope.launch {
                                                val outDir = File(context.filesDir, "exports").apply { mkdirs() }
                                                val outFile = File(outDir, "QR_Stamped_${System.currentTimeMillis()}.pdf")
                                                PdfToolsEngine.stampQrOntoPdf(
                                                    sourcePdf = targetPdf!!.file,
                                                    qrBitmap = qr,
                                                    placement = qrPlacement,
                                                    sizeFraction = stampSizeFraction,
                                                    outputFile = outFile
                                                ).fold(
                                                    onSuccess = { res ->
                                                        onPrintPdf(res.file, "QR_${targetPdf!!.displayName}", "QR Document", res.pageCount)
                                                    },
                                                    onFailure = { feedback = it.localizedMessage }
                                                )
                                            }
                                        } else if (stampedPreview != null) {
                                            onPrintBitmap(stampedPreview!!, "QR_Stamped_Document", "QR Document")
                                        }
                                    },
                                    enabled = (targetPdf != null || targetDocImage != null) && activeQrBitmap != null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Print Stamped Document")
                                }
                            }
                        }
                    }
                }

                if (!feedback.isNullOrBlank()) {
                    item {
                        Text(feedback!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
