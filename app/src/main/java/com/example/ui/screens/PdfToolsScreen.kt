package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.PaperSize
import com.example.data.prefs.PrintSettings
import com.example.engine.pdf.PdfFileInfo
import com.example.engine.pdf.PdfToolsEngine
import com.example.ui.components.ActivePrinterBar
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolsScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    onPrintPdf: (File, String, String, Int) -> Unit,
    onSwitchPrinter: () -> Unit,
    onBack: () -> Unit
) {
    val defaultPaperSize = settings.paperSize
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportsDir = remember { File(context.filesDir, "exports").apply { mkdirs() } }

    var activeTab by remember { mutableIntStateOf(0) }
    var workingPdf by remember { mutableStateOf<PdfFileInfo?>(null) }
    var pageIdx by remember { mutableIntStateOf(0) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    // Merge state
    var mergeList by remember { mutableStateOf<List<PdfFileInfo>>(emptyList()) }
    // Split / Page Selection state
    var splitRangeText by remember { mutableStateOf("1-2") }
    // Rotate state (0-based page -> degrees)
    val pageRotations = remember { mutableStateMapOf<Int, Int>() }
    // Image to PDF state
    var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var imgPdfPaper by remember { mutableStateOf(defaultPaperSize) }

    val singlePdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                PdfToolsEngine.copyUriToWorkingPdf(context, uri).fold(
                    onSuccess = { info ->
                        workingPdf = info
                        pageIdx = 0
                        pageRotations.clear()
                        splitRangeText = "1-${info.pageCount}"
                        statusMsg = "Opened ${info.displayName} (${info.pageCount} pages)"
                    },
                    onFailure = { statusMsg = it.localizedMessage }
                )
                isBusy = false
            }
        }
    }

    val mergePdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                PdfToolsEngine.copyUriToWorkingPdf(context, uri).fold(
                    onSuccess = { info ->
                        mergeList = mergeList + info
                        statusMsg = "Added ${info.displayName} to merge queue (${mergeList.size} files)"
                    },
                    onFailure = { statusMsg = it.localizedMessage }
                )
                isBusy = false
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedImageUris = uris
            statusMsg = "${uris.size} image(s) ready to convert into PDF"
        }
    }

    LaunchedEffect(workingPdf, pageIdx, pageRotations[pageIdx]) {
        val info = workingPdf ?: return@LaunchedEffect
        isBusy = true
        val rot = pageRotations[pageIdx] ?: 0
        PdfToolsEngine.renderPage(info.file, pageIdx, 960, rot).onSuccess {
            previewBmp = it
        }
        isBusy = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PDF Tools Studio") },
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
                .testTag("pdf_tools_screen")
        ) {
            val tabs = listOf("Viewer & Print", "Merge PDFs", "Split PDF", "Rotate Pages", "Image to PDF")
            ScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 12.dp) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(label) }
                    )
                }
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

                if (!statusMsg.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                when (activeTab) {
                    // 0. PDF VIEWER & PAGE SELECTION PRINT
                    0 -> {
                        item {
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("PDF Viewer & Print Preview", style = MaterialTheme.typography.titleMedium)
                                        FilledTonalButton(
                                            onClick = { singlePdfPicker.launch(arrayOf("application/pdf")) },
                                            modifier = Modifier.testTag("pdf_viewer_open_btn")
                                        ) {
                                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Open PDF")
                                        }
                                    }

                                    workingPdf?.let { info ->
                                        Text(
                                            "${info.displayName} • ${info.pageCount} pages",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(0.73f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isBusy) CircularProgressIndicator()
                                            else previewBmp?.let { bmp ->
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "PDF page preview",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(onClick = { if (pageIdx > 0) pageIdx-- }, enabled = pageIdx > 0) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                                            }
                                            Text("Page ${pageIdx + 1} / ${info.pageCount}", style = MaterialTheme.typography.titleSmall)
                                            IconButton(onClick = { if (pageIdx < info.pageCount - 1) pageIdx++ }, enabled = pageIdx < info.pageCount - 1) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
                                            }
                                        }

                                        OutlinedTextField(
                                            value = splitRangeText,
                                            onValueChange = { splitRangeText = it },
                                            label = { Text("Pages to Print (e.g., 1-3, 5)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val indices = PdfToolsEngine.parsePageSelection(splitRangeText, info.pageCount)
                                                    if (indices.isEmpty()) {
                                                        statusMsg = "Enter a valid page range"
                                                        return@launch
                                                    }
                                                    val out = File(exportsDir, "PrintSel_${System.currentTimeMillis()}.pdf")
                                                    PdfToolsEngine.buildModifiedPdf(info.file, indices, pageRotations.toMap(), out).fold(
                                                        onSuccess = { built ->
                                                            onPrintPdf(built.file, info.displayName, "PDF Tools", built.pageCount)
                                                        },
                                                        onFailure = { statusMsg = it.localizedMessage }
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Print Selected Pages")
                                        }
                                    } ?: Text(
                                        "Tap Open PDF to view pages, inspect layout, select pages, and print directly.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 1. MERGE PDFs
                    1 -> {
                        item {
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Merge Multiple PDFs", style = MaterialTheme.typography.titleMedium)
                                        FilledTonalButton(
                                            onClick = { mergePdfPicker.launch(arrayOf("application/pdf")) },
                                            modifier = Modifier.testTag("pdf_merge_add_btn")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Add PDF")
                                        }
                                    }

                                    if (mergeList.isEmpty()) {
                                        Text(
                                            "Add 2 or more PDF files to combine them into a single printable PDF document.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        mergeList.forEachIndexed { idx, fileInfo ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text("${idx + 1}. ${fileInfo.displayName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text("${fileInfo.pageCount} pages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    IconButton(onClick = { mergeList = mergeList.filterIndexed { i, _ -> i != idx } }) {
                                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove PDF")
                                                    }
                                                }
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    isBusy = true
                                                    val outFile = File(exportsDir, "Merged_${System.currentTimeMillis()}.pdf")
                                                    PdfToolsEngine.mergePdfs(mergeList.map { it.file }, outFile).fold(
                                                        onSuccess = { merged ->
                                                            workingPdf = merged
                                                            pageIdx = 0
                                                            statusMsg = "Merged ${merged.pageCount} pages -> ${merged.displayName}"
                                                            onPrintPdf(merged.file, merged.displayName, "Merged PDF", merged.pageCount)
                                                        },
                                                        onFailure = { statusMsg = it.localizedMessage }
                                                    )
                                                    isBusy = false
                                                }
                                            },
                                            enabled = mergeList.size >= 2 && !isBusy,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Merge & Print (${mergeList.sumOf { it.pageCount }} pages)")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. SPLIT PDF
                    2 -> {
                        item {
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Split / Extract PDF Pages", style = MaterialTheme.typography.titleMedium)
                                    FilledTonalButton(onClick = { singlePdfPicker.launch(arrayOf("application/pdf")) }) {
                                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(workingPdf?.displayName ?: "Choose PDF to Split")
                                    }
                                    workingPdf?.let { info ->
                                        Text("Total pages: ${info.pageCount}", style = MaterialTheme.typography.bodySmall)
                                        OutlinedTextField(
                                            value = splitRangeText,
                                            onValueChange = { splitRangeText = it },
                                            label = { Text("Extract Page Range (e.g., 1-2, 4)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        val indices = PdfToolsEngine.parsePageSelection(splitRangeText, info.pageCount)
                                                        if (indices.isEmpty()) {
                                                            statusMsg = "Invalid page range"
                                                            return@launch
                                                        }
                                                        val outFile = File(exportsDir, "Split_${System.currentTimeMillis()}.pdf")
                                                        PdfToolsEngine.buildModifiedPdf(info.file, indices, emptyMap(), outFile).fold(
                                                            onSuccess = { res ->
                                                                workingPdf = res
                                                                pageIdx = 0
                                                                statusMsg = "Extracted ${res.pageCount} page(s) to ${res.displayName}"
                                                            },
                                                            onFailure = { statusMsg = it.localizedMessage }
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Split & Save")
                                            }
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val indices = PdfToolsEngine.parsePageSelection(splitRangeText, info.pageCount)
                                                        if (indices.isEmpty()) return@launch
                                                        val outFile = File(exportsDir, "Split_${System.currentTimeMillis()}.pdf")
                                                        PdfToolsEngine.buildModifiedPdf(info.file, indices, emptyMap(), outFile).fold(
                                                            onSuccess = { res ->
                                                                onPrintPdf(res.file, res.displayName, "Split PDF", res.pageCount)
                                                            },
                                                            onFailure = { statusMsg = it.localizedMessage }
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Split & Print")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. ROTATE PDF PAGES
                    3 -> {
                        item {
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Rotate PDF Pages", style = MaterialTheme.typography.titleMedium)
                                    FilledTonalButton(onClick = { singlePdfPicker.launch(arrayOf("application/pdf")) }) {
                                        Text(workingPdf?.displayName ?: "Choose PDF")
                                    }
                                    workingPdf?.let { info ->
                                        previewBmp?.let { bmp ->
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Rotated PDF page preview",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(0.76f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(onClick = { if (pageIdx > 0) pageIdx-- }, enabled = pageIdx > 0) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                                            }
                                            Text("Page ${pageIdx + 1}/${info.pageCount} (${pageRotations[pageIdx] ?: 0}°)", style = MaterialTheme.typography.titleSmall)
                                            IconButton(onClick = { if (pageIdx < info.pageCount - 1) pageIdx++ }, enabled = pageIdx < info.pageCount - 1) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilledTonalButton(
                                                onClick = {
                                                    pageRotations[pageIdx] = ((pageRotations[pageIdx] ?: 0) + 90) % 360
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Rotate Page +90°")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    for (p in 0 until info.pageCount) {
                                                        pageRotations[p] = ((pageRotations[p] ?: 0) + 90) % 360
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Rotate All +90°")
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val out = File(exportsDir, "Rotated_${System.currentTimeMillis()}.pdf")
                                                    PdfToolsEngine.buildModifiedPdf(
                                                        info.file,
                                                        (0 until info.pageCount).toList(),
                                                        pageRotations.toMap(),
                                                        out
                                                    ).fold(
                                                        onSuccess = { res ->
                                                            workingPdf = res
                                                            pageRotations.clear()
                                                            statusMsg = "Saved rotated PDF (${res.displayName})"
                                                            onPrintPdf(res.file, res.displayName, "Rotated PDF", res.pageCount)
                                                        },
                                                        onFailure = { statusMsg = it.localizedMessage }
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Save & Print Rotated PDF")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. IMAGE TO PDF
                    4 -> {
                        item {
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Convert Images to PDF", style = MaterialTheme.typography.titleMedium)
                                    FilledTonalButton(
                                        onClick = {
                                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        modifier = Modifier.testTag("pdf_img_pick_btn")
                                    ) {
                                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (selectedImageUris.isEmpty()) "Select Images (up to 30)"
                                            else "${selectedImageUris.size} Image(s) Selected"
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(PaperSize.A4, PaperSize.LETTER, PaperSize.PHOTO_4X6).forEach { ps ->
                                            FilterChip(
                                                selected = imgPdfPaper == ps,
                                                onClick = { imgPdfPaper = ps },
                                                label = { Text(ps.name) }
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            scope.launch {
                                                isBusy = true
                                                val out = File(exportsDir, "ImagesToPdf_${System.currentTimeMillis()}.pdf")
                                                PdfToolsEngine.imagesToPdf(context, selectedImageUris, imgPdfPaper, out).fold(
                                                    onSuccess = { created ->
                                                        workingPdf = created
                                                        pageIdx = 0
                                                        statusMsg = "Created ${created.pageCount}-page PDF: ${created.displayName}"
                                                        onPrintPdf(created.file, created.displayName, "Image to PDF", created.pageCount)
                                                    },
                                                    onFailure = { statusMsg = it.localizedMessage }
                                                )
                                                isBusy = false
                                            }
                                        },
                                        enabled = selectedImageUris.isNotEmpty() && !isBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Create PDF & Print")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
