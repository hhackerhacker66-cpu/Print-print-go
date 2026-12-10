package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Portrait
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RestartAlt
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.InteractivePhotoCropper
import com.example.ui.components.NormalizedCropRect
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
    var rotatedPortrait by remember { mutableStateOf<Bitmap?>(null) }
    var singleTilePreview by remember { mutableStateOf<Bitmap?>(null) }
    var sheetPreview by remember { mutableStateOf<Bitmap?>(null) }
    var config by remember { mutableStateOf(PassportSheetConfig()) }
    var cropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var previewTab by remember { mutableIntStateOf(0) } // 0 = Visual Crop & Portrait, 1 = Print Sheet
    var customWText by remember { mutableStateOf("35") }
    var customHText by remember { mutableStateOf("45") }
    var feedback by remember { mutableStateOf<String?>(null) }

    val targetAspect = remember(config.activeWidthMm, config.activeHeightMm) {
        (config.activeWidthMm / config.activeHeightMm.coerceAtLeast(1f)).coerceIn(0.4f, 2.2f)
    }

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
                BitmapIoHelper.loadBitmapFromUri(context, uri, 1280).fold(
                    onSuccess = { bmp ->
                        sourcePortrait = bmp
                        val initialCrop = NormalizedCropRect.centeredForAspect(
                            bitmapWidth = bmp.width,
                            bitmapHeight = bmp.height,
                            targetAspect = targetAspect,
                            portraitBias = true
                        )
                        cropRect = initialCrop
                        config = config.copy(
                            rotationDeg = 0,
                            cropLeft = initialCrop.left,
                            cropTop = initialCrop.top,
                            cropRight = initialCrop.right,
                            cropBottom = initialCrop.bottom,
                            useManualCrop = true
                        )
                        previewTab = 0
                        feedback = "Portrait loaded — drag crop box to align face inside the passport oval"
                    },
                    onFailure = { feedback = it.localizedMessage }
                )
            }
        }
    }

    LaunchedEffect(sourcePortrait, config.rotationDeg) {
        val src = sourcePortrait ?: return@LaunchedEffect
        rotatedPortrait = withContext(Dispatchers.Default) {
            PassportStudioEngine.rotateBitmapIfNeeded(src, config.rotationDeg)
        }
    }

    LaunchedEffect(sourcePortrait, config) {
        val portrait = sourcePortrait ?: return@LaunchedEffect
        val tile = withContext(Dispatchers.Default) {
            PassportStudioEngine.preparePassportTile(portrait, config)
        }
        singleTilePreview = tile
        val sheet = withContext(Dispatchers.Default) {
            PassportStudioEngine.renderPassportSheet(portrait, config, dpi = 140)
        }
        sheetPreview = sheet
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Passport Size Studio") },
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
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Portrait,
                                    contentDescription = "Passport Studio",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "Indian & Global Passport Photo Studio",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Interactive visual head-guide photo cropping, studio background colors (White / Sky Blue / Royal Blue / Cream), brightness & contrast polish, and exact multi-copy A4 / 4×6 / 5×7 print sheets.",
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
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Select Portrait Photo")
                            }
                        }
                    }
                }
            } else {
                // Visual Crop vs Print Sheet Segmented Switcher
                item {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = previewTab == 0,
                            onClick = { previewTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            icon = { Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        ) {
                            Text("Crop & Adjust")
                        }
                        SegmentedButton(
                            selected = previewTab == 1,
                            onClick = { previewTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            icon = { Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        ) {
                            Text("Print Sheet (${config.copyCount})")
                        }
                    }
                }

                // Active Preview Card
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (previewTab == 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Align Face in Passport Guide",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${config.activeWidthMm.roundToInt()}×${config.activeHeightMm.roundToInt()} mm",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                rotatedPortrait?.let { bmp ->
                                    InteractivePhotoCropper(
                                        bitmap = bmp,
                                        cropRect = cropRect,
                                        onCropChange = { nextRect ->
                                            cropRect = nextRect
                                            config = config.copy(
                                                cropLeft = nextRect.left,
                                                cropTop = nextRect.top,
                                                cropRight = nextRect.right,
                                                cropBottom = nextRect.bottom,
                                                useManualCrop = true
                                            )
                                        },
                                        aspectRatio = targetAspect,
                                        showPassportGuide = true,
                                        badgeLabel = "${config.preset.title} (${config.activeWidthMm.roundToInt()}×${config.activeHeightMm.roundToInt()}mm)"
                                    )
                                }

                                // Rotate + Reset Crop + Live Cropped Tile Thumbnail
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            config = config.copy(rotationDeg = (config.rotationDeg + 270) % 360)
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate left", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("-90°")
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            config = config.copy(rotationDeg = (config.rotationDeg + 90) % 360)
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate right", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("+90°")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val bmp = rotatedPortrait ?: return@OutlinedButton
                                            val reset = NormalizedCropRect.centeredForAspect(
                                                bmp.width,
                                                bmp.height,
                                                targetAspect,
                                                portraitBias = true
                                            )
                                            cropRect = reset
                                            config = config.copy(
                                                cropLeft = reset.left,
                                                cropTop = reset.top,
                                                cropRight = reset.right,
                                                cropBottom = reset.bottom,
                                                useManualCrop = true,
                                                brightness = 0f,
                                                contrast = 1f
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset crop", modifier = Modifier.size(16.dp))
                                    }
                                }

                                // Live Single Cropped Passport Result Preview
                                singleTilePreview?.let { tile ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Image(
                                                bitmap = tile.asImageBitmap(),
                                                contentDescription = "Single passport result preview",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(width = 66.dp, height = (66f / targetAspect).dp.coerceIn(54.dp, 90.dp))
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "Live Passport Output",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "${config.preset.title} • ${config.activeWidthMm.roundToInt()}×${config.activeHeightMm.roundToInt()} mm • BG: ${config.background.label}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    "${config.copyCount} copies fit on ${config.sheetPaper.label.substringBefore(" (")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            FilledTonalButton(onClick = { previewTab = 1 }) {
                                                Text("Sheet")
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Print Sheet • ${gridMetrics.columns}×${gridMetrics.rows} grid",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Max ${gridMetrics.maxCapacity} photos",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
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
            }

            // Passport Presets, Custom mm, Paper & Copies
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Passport & ID Photo Size", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PassportPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = config.preset == preset,
                                    onClick = { config = config.copy(preset = preset) },
                                    label = {
                                        Text(
                                            if (preset == PassportPreset.CUSTOM) "Custom mm"
                                            else "${preset.title} (${preset.widthMm.roundToInt()}×${preset.heightMm.roundToInt()})"
                                        )
                                    }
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

                        Text("Paper Sheet Size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PassportSheetPaper.entries.forEach { sheet ->
                                FilterChip(
                                    selected = config.sheetPaper == sheet,
                                    onClick = { config = config.copy(sheetPaper = sheet) },
                                    label = { Text(sheet.label.substringBefore(" (")) }
                                )
                            }
                        }

                        Text("Copies on Sheet (Max ${gridMetrics.maxCapacity})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val options = listOf(2, 4, 6, 8, 12, 16, 24, gridMetrics.maxCapacity)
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

                        Text("Studio Background Color", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PassportBgOption.entries.forEach { bg ->
                                val selected = config.background == bg
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { config = config.copy(background = bg) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(bg.colorInt?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant)
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (bg == PassportBgOption.ORIGINAL) {
                                            Text("Orig", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = bg.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (config.background != PassportBgOption.ORIGINAL) {
                            Text(
                                "Background Edge Sensitivity (${config.bgTolerance})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = config.bgTolerance.toFloat(),
                                onValueChange = { config = config.copy(bgTolerance = it.roundToInt()) },
                                valueRange = 14f..100f
                            )
                        }

                        if (sourcePortrait != null) {
                            Text(
                                "Studio Brightness (${config.brightness.roundToInt()})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = config.brightness,
                                onValueChange = { config = config.copy(brightness = it) },
                                valueRange = -45f..45f
                            )
                            Text(
                                "Studio Contrast (${String.format("%.2f", config.contrast)}x)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = config.contrast,
                                onValueChange = { config = config.copy(contrast = it) },
                                valueRange = 0.75f..1.45f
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Thin Photo Border", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = config.showPhotoBorder,
                                onCheckedChange = { config = config.copy(showPhotoBorder = it) }
                            )
                        }
                    }
                }
            }

            if (sourcePortrait != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val portrait = sourcePortrait ?: return@OutlinedButton
                                    scope.launch {
                                        val tile = withContext(Dispatchers.Default) {
                                            PassportStudioEngine.preparePassportTile(portrait, config)
                                        }
                                        BitmapIoHelper.saveBitmapToGallery(context, tile, "PassportSingle").fold(
                                            onSuccess = { path -> feedback = "Saved single passport photo to $path" },
                                            onFailure = { feedback = it.localizedMessage }
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Single")
                            }
                            OutlinedButton(
                                onClick = {
                                    val portrait = sourcePortrait ?: return@OutlinedButton
                                    scope.launch {
                                        val hiRes = withContext(Dispatchers.Default) {
                                            PassportStudioEngine.renderPassportSheet(portrait, config, dpi = 240)
                                        }
                                        BitmapIoHelper.saveBitmapToGallery(context, hiRes, "PassportSheet").fold(
                                            onSuccess = { path -> feedback = "Saved print sheet to $path" },
                                            onFailure = { feedback = it.localizedMessage }
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Sheet")
                            }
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
                                .fillMaxWidth()
                                .testTag("passport_print_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Print Passport Sheet Directly")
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
