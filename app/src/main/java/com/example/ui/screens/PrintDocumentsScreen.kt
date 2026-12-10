package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.ColorMode
import com.example.data.prefs.PrintSettings
import com.example.engine.pdf.PdfFileInfo
import com.example.engine.pdf.PdfToolsEngine
import com.example.ui.components.ActivePrinterBar
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintDocumentsScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    onColorModeChange: (ColorMode) -> Unit,
    onCopiesChange: (Int) -> Unit,
    onPrintPdf: (File, String, String, Int) -> Unit,
    onPrintTextDocument: (String, String) -> Unit,
    onPrintTestPage: () -> Unit,
    onSwitchPrinter: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0 = PDF File, 1 = Quick Text / Note
    var pdfInfo by remember { mutableStateOf<PdfFileInfo?>(null) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageRangeSpec by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Quick Text / Note state
    var noteTitle by remember { mutableStateOf("Quick Print Note") }
    var noteBody by remember {
        mutableStateOf(
            "PRINT GO — Instant Text & Document Print\n\nType or paste any letter, bill, address, checklist, or message here and tap Print Document to send directly to your printer."
        )
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isLoading = true
                errorMessage = null
                PdfToolsEngine.copyUriToWorkingPdf(context, uri).fold(
                    onSuccess = { info ->
                        pdfInfo = info
                        currentPage = 0
                        pageRangeSpec = "1-${info.pageCount}"
                        activeTab = 0
                    },
                    onFailure = { ex ->
                        errorMessage = ex.localizedMessage ?: "Failed to open PDF document"
                    }
                )
                isLoading = false
            }
        }
    }

    LaunchedEffect(pdfInfo, currentPage) {
        val info = pdfInfo ?: return@LaunchedEffect
        isLoading = true
        PdfToolsEngine.renderPage(info.file, currentPage, 1080).fold(
            onSuccess = { pageBitmap = it },
            onFailure = { errorMessage = it.localizedMessage }
        )
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Print Documents", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .testTag("pick_document_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open PDF")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("print_documents_screen")
        ) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("PDF File") },
                    icon = { Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Quick Note / Text") },
                    icon = { Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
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

                if (activeTab == 0) {
                    if (pdfInfo == null) {
                        item {
                            Card(
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(26.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Description,
                                            contentDescription = "Select PDF document",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Text("Select a PDF Document", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Pick any PDF from your device for live preview, page selection, and instant printing — or switch to Quick Note to type and print immediately.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(18.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                            modifier = Modifier.testTag("open_pdf_primary_btn")
                                        ) {
                                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Choose PDF")
                                        }
                                        OutlinedButton(onClick = onPrintTestPage) {
                                            Text("Test Page")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val info = pdfInfo!!

                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(info.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${info.pageCount} page(s) • Ready to print",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(12.dp))

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.72f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isLoading) {
                                            CircularProgressIndicator()
                                        } else if (pageBitmap != null) {
                                            Image(
                                                bitmap = pageBitmap!!.asImageBitmap(),
                                                contentDescription = "PDF page ${currentPage + 1} preview",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(6.dp)
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { if (currentPage > 0) currentPage-- },
                                            enabled = currentPage > 0
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                                        }
                                        Text(
                                            "Page ${currentPage + 1} of ${info.pageCount}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        IconButton(
                                            onClick = { if (currentPage < info.pageCount - 1) currentPage++ },
                                            enabled = currentPage < info.pageCount - 1
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            PrintOptionsCard(
                                pageRangeSpec = pageRangeSpec,
                                onPageRangeChange = { pageRangeSpec = it },
                                showPageRange = true,
                                settings = settings,
                                onColorModeChange = onColorModeChange,
                                onCopiesChange = onCopiesChange,
                                buttonLabel = "Print PDF Document Now",
                                buttonTestTag = "print_document_submit_btn",
                                onSubmit = {
                                    scope.launch {
                                        val selectedIndices = PdfToolsEngine.parsePageSelection(pageRangeSpec, info.pageCount)
                                        if (selectedIndices.isEmpty()) {
                                            errorMessage = "Invalid page range"
                                            return@launch
                                        }
                                        if (selectedIndices.size == info.pageCount && selectedIndices == (0 until info.pageCount).toList()) {
                                            onPrintPdf(info.file, info.displayName, "PDF Document", info.pageCount)
                                        } else {
                                            val outFile = File(context.cacheDir, "print_cache/range_${System.currentTimeMillis()}.pdf")
                                            PdfToolsEngine.buildModifiedPdf(info.file, selectedIndices, emptyMap(), outFile).fold(
                                                onSuccess = { sub ->
                                                    onPrintPdf(sub.file, "${info.displayName} (Pages $pageRangeSpec)", "PDF Document", sub.pageCount)
                                                },
                                                onFailure = { errorMessage = it.localizedMessage }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                } else {
                    // Quick Text / Note Editor — works immediately with zero external files
                    item {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Quick Text / Note Printer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Type or paste text to generate a crisp paginated PDF and send it directly to your printer.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = noteTitle,
                                    onValueChange = { noteTitle = it },
                                    label = { Text("Document Heading") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_note_title_input")
                                )
                                OutlinedTextField(
                                    value = noteBody,
                                    onValueChange = { noteBody = it },
                                    label = { Text("Document Content") },
                                    minLines = 6,
                                    maxLines = 14,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_note_body_input")
                                )
                            }
                        }
                    }

                    item {
                        PrintOptionsCard(
                            pageRangeSpec = "",
                            onPageRangeChange = {},
                            showPageRange = false,
                            settings = settings,
                            onColorModeChange = onColorModeChange,
                            onCopiesChange = onCopiesChange,
                            buttonLabel = "Print Text Document",
                            buttonTestTag = "print_quick_note_btn",
                            onSubmit = {
                                if (noteBody.isBlank() && noteTitle.isBlank()) {
                                    errorMessage = "Enter some text before printing"
                                } else {
                                    errorMessage = null
                                    onPrintTextDocument(noteTitle.ifBlank { "Quick Note" }, noteBody)
                                }
                            }
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrintOptionsCard(
    pageRangeSpec: String,
    onPageRangeChange: (String) -> Unit,
    showPageRange: Boolean,
    settings: PrintSettings,
    onColorModeChange: (ColorMode) -> Unit,
    onCopiesChange: (Int) -> Unit,
    buttonLabel: String,
    buttonTestTag: String,
    onSubmit: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Print Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            if (showPageRange) {
                OutlinedTextField(
                    value = pageRangeSpec,
                    onValueChange = onPageRangeChange,
                    label = { Text("Page Selection (e.g., 1-3, 5 or leave blank for all)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.colorMode == mode,
                        onClick = { onColorModeChange(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Copies: ${settings.copies}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onCopiesChange((settings.copies - 1).coerceAtLeast(1)) }) { Text("-") }
                    OutlinedButton(onClick = { onCopiesChange((settings.copies + 1).coerceAtMost(50)) }) { Text("+") }
                }
            }

            Button(
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag(buttonTestTag),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(buttonLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
