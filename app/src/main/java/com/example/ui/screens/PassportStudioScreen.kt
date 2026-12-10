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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Portrait
import androidx.compose.material.icons.filled.Print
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.PrintSettings
import com.example.engine.studio.BitmapIoHelper
import com.example.engine.studio.PassportBgOption
import com.example.engine.studio.PassportPreset
import com.example.engine.studio.PassportSheetConfig
import com.example.engine.studio.PassportSheetPaper
import com.example.engine.studio.PassportStudioEngine
import com.example.ui.components.ActivePrinterBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PassportStudioScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    onPrintBitmap: (Bitmap, String, String) -> Unit,
    onSwitchPrinter: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourcePortrait by remember { mutableStateOf<Bitmap?>(null) }
    var sheetPreview by remember { mutableStateOf<Bitmap?>(null) }
    var config by remember { mutableStateOf(PassportSheetConfig()) }
    var customWText by remember { mutableStateOf("35") }
    var customHText by remember { mutableStateOf("45") }
    var feedback by remember { mutableStateOf<String?>(null) }

    val gridMetrics = remember(config) {
        PassportStudioEngine.calculateGridLayout(
            sheetWidthMm = config.sheetPaper.widthMm,
            sheetHeightMm = config.sheetPaper.heightMm,
            photoWidthMm = config.activeWidthMm,
            photoHeightMm = config.activeHeightMm,
            gapMm = config.gapMm,
            marginMm = config.marginMm
        )
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BitmapIoHelper.loadBitmapFromUri(context, uri, 1200).fold(
                    onSuccess = { bmp ->
                        sourcePortrait = bmp
                        feedback = "Portrait loaded — arranged automatically on ${config.sheetPaper.label}"
                    },
                    onFailure = { feedback = it.localizedMessage }
                )
            }
        }
    }

    LaunchedEffect(sourcePortrait, config) {
        val portrait = sourcePortrait ?: return@LaunchedEffect
        sheetPreview = withContext(Dispatchers.Default) {
            PassportStudioEngine.renderPassportSheet(portrait, config, dpi = 140)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Passport Photo Studio") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .testTag("passport_pick_btn")
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Portrait")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("passport_studio_screen"),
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

            if (sourcePortrait == null) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Filled.Portrait,
                                contentDescription = "Passport Studio",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("Indian Passport Photo Studio", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Create exact 35×45 mm Indian Passport, 51×51 mm Visa/OCI, PAN/Aadhaar, Stamp, or custom size sheets automatically arranged on A4 or 4×6 paper.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.testTag("passport_select_portrait_btn")
                            ) {
                                Text("Select Portrait Photo")
                            }
                        }
                    }
                }
            } else {
                // Live A4 / 4x6 Print Preview
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                "Print Sheet Preview • ${gridMetrics.columns}×${gridMetrics.rows} grid (max ${gridMetrics.maxCapacity})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            sheetPreview?.let { sheet ->
                                Image(
                                    bitmap = sheet.asImageBitmap(),
                                    contentDescription = "Passport photo print sheet preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.71f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFE2E8F0))
                                        .padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Preset & Custom Dimensions Card (always configurable even before picking)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Indian & Custom Photo Presets", style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PassportPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = config.preset == preset,
                                    onClick = { config = config.copy(preset = preset) },
                                    label = { Text("${preset.title} (${preset.widthMm.roundToInt()}×${preset.heightMm.roundToInt()})") }
                                )
                            }
                        }

                        if (config.preset == PassportPreset.CUSTOM) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = customWText,
                                    onValueChange = {
                                        customWText = it
                                        it.toFloatOrNull()?.let { v -> config = config.copy(customWidthMm = v) }
                                    },
                                    label = { Text("Width (mm)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = customHText,
                                    onValueChange = {
                                        customHText = it
                                        it.toFloatOrNull()?.let { v -> config = config.copy(customHeightMm = v) }
                                    },
                                    label = { Text("Height (mm)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text("Paper Sheet Size", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PassportSheetPaper.entries.forEach { sheet ->
                                FilterChip(
                                    selected = config.sheetPaper == sheet,
                                    onClick = { config = config.copy(sheetPaper = sheet) },
                                    label = { Text(sheet.label.substringBefore(" (")) }
                                )
                            }
                        }

                        Text("Photos on Sheet (Max ${gridMetrics.maxCapacity})", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val options = listOf(4, 6, 8, 12, 16, 24, gridMetrics.maxCapacity)
                                .filter { it <= gridMetrics.maxCapacity }
                                .distinct()
                            options.forEach { count ->
                                FilterChip(
                                    selected = config.copyCount == count,
                                    onClick = { config = config.copy(copyCount = count) },
                                    label = { Text(if (count == gridMetrics.maxCapacity) "Max ($count)" else "$count") }
                                )
                            }
                        }

                        Text("Background Option", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PassportBgOption.entries.forEach { bg ->
                                FilterChip(
                                    selected = config.background == bg,
                                    onClick = { config = config.copy(background = bg) },
                                    label = { Text(bg.label) }
                                )
                            }
                        }

                        if (config.background != PassportBgOption.ORIGINAL) {
                            Text(
                                "Background Replacement Sensitivity (${config.bgTolerance})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = config.bgTolerance.toFloat(),
                                onValueChange = { config = config.copy(bgTolerance = it.roundToInt()) },
                                valueRange = 14f..100f
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show Dashed Cut Guides", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = config.showCutGuides,
                                onCheckedChange = { config = config.copy(showCutGuides = it) }
                            )
                        }
                    }
                }
            }

            if (sourcePortrait != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val portrait = sourcePortrait ?: return@OutlinedButton
                                scope.launch {
                                    val hiRes = withContext(Dispatchers.Default) {
                                        PassportStudioEngine.renderPassportSheet(portrait, config, dpi = 240)
                                    }
                                    BitmapIoHelper.saveBitmapToGallery(context, hiRes, "PassportSheet").fold(
                                        onSuccess = { path -> feedback = "Saved sheet to $path" },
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
                                val portrait = sourcePortrait ?: return@Button
                                scope.launch {
                                    val hiRes = withContext(Dispatchers.Default) {
                                        PassportStudioEngine.renderPassportSheet(portrait, config, dpi = 240)
                                    }
                                    onPrintBitmap(
                                        hiRes,
                                        "Passport_${config.preset.title}_${config.copyCount}pcs",
                                        "Passport Photos"
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("passport_print_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Print Sheet")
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
