package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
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
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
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
import com.example.engine.studio.BackgroundEditMode
import com.example.engine.studio.BitmapIoHelper
import com.example.engine.studio.CropAspectPreset
import com.example.engine.studio.PhotoEditParams
import com.example.engine.studio.PhotoEditorEngine
import com.example.engine.studio.PhotoFilter
import com.example.ui.components.ActivePrinterBar
import com.example.ui.components.InteractivePhotoCropper
import com.example.ui.components.NormalizedCropRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PhotoEditorScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    onPrintBitmap: (Bitmap, String, String) -> Unit,
    onSwitchPrinter: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotatedForCrop by remember { mutableStateOf<Bitmap?>(null) }
    var editedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var params by remember { mutableStateOf(PhotoEditParams()) }
    var cropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var activeTab by remember { mutableIntStateOf(0) }
    var showFinalCroppedPreview by remember { mutableStateOf(false) }
    var resizeWText by remember { mutableStateOf("") }
    var resizeHText by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BitmapIoHelper.loadBitmapFromUri(context, uri, 1400).fold(
                    onSuccess = { bmp ->
                        sourceBitmap = bmp
                        params = PhotoEditParams()
                        cropRect = NormalizedCropRect()
                        showFinalCroppedPreview = false
                        resizeWText = bmp.width.toString()
                        resizeHText = bmp.height.toString()
                        feedback = "Loaded ${bmp.width} × ${bmp.height} px — drag crop handles on preview"
                    },
                    onFailure = { feedback = it.localizedMessage }
                )
            }
        }
    }

    LaunchedEffect(sourceBitmap, params.rotation90Steps, params.fineRotationDeg, params.flipHorizontal, params.flipVertical) {
        val src = sourceBitmap ?: return@LaunchedEffect
        rotatedForCrop = withContext(Dispatchers.Default) {
            PhotoEditorEngine.rotateAndFlipOnly(src, params)
        }
    }

    LaunchedEffect(sourceBitmap, params) {
        val src = sourceBitmap ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            PhotoEditorEngine.applyEdits(src, params)
        }
        editedBitmap = rendered
    }

    val bgSwatches = listOf(
        AndroidColor.WHITE to "White",
        0xFFD6ECFF.toInt() to "Sky Blue",
        0xFF1D4ED8.toInt() to "Royal Blue",
        0xFFECEFF4.toInt() to "Light Gray",
        0xFFFAF6EE.toInt() to "Cream",
        0xFF1E293B.toInt() to "Charcoal"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Photo Editor") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (sourceBitmap != null) {
                        IconButton(onClick = {
                            params = PhotoEditParams()
                            cropRect = NormalizedCropRect()
                        }) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = "Reset edits")
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .testTag("photo_editor_pick_btn")
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("photo_editor_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ActivePrinterBar(
                    printer = defaultPrinter,
                    settings = settings,
                    onSwitchPrinter = onSwitchPrinter
                )
            }

            if (sourceBitmap == null) {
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
                                Icons.Filled.Crop,
                                contentDescription = "Photo Editor",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("Studio Photo Editor", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Interactive touch-drag photo cropping directly on the preview, resize, rotate, brightness & contrast, studio filters, background editing, save, and direct print.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.testTag("photo_editor_open_btn")
                            ) {
                                Text("Choose Photo to Edit")
                            }
                        }
                    }
                }
            } else {
                // Live Interactive Cropper (on Crop tab) OR Full Edited Output Preview
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            val useInteractiveCropper = activeTab == 0 && !showFinalCroppedPreview && rotatedForCrop != null
                            if (useInteractiveCropper) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Interactive Visual Crop Preview",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedButton(onClick = { showFinalCroppedPreview = true }) {
                                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Result")
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                rotatedForCrop?.let { cropSource ->
                                    InteractivePhotoCropper(
                                        bitmap = cropSource,
                                        cropRect = cropRect,
                                        onCropChange = { nextRect ->
                                            cropRect = nextRect
                                            params = params.copy(
                                                cropLeft = nextRect.left,
                                                cropTop = nextRect.top,
                                                cropRight = (1f - nextRect.right).coerceIn(0f, 0.90f),
                                                cropBottom = (1f - nextRect.bottom).coerceIn(0f, 0.90f)
                                            )
                                        },
                                        aspectRatio = params.cropPreset.ratio,
                                        badgeLabel = params.cropPreset.label
                                    )
                                }
                            } else {
                                if (activeTab == 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Cropped & Edited Result",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        FilledTonalButton(onClick = { showFinalCroppedPreview = false }) {
                                            Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Adjust Crop")
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                editedBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Edited photo preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1.15f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Output: ${bmp.width} × ${bmp.height} px • Filter: ${params.filter.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Tool Tabs
                item {
                    val tabs = listOf("Crop", "Rotate & Resize", "Tune", "Filters", "Background")
                    ScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 0.dp) {
                        tabs.forEachIndexed { idx, label ->
                            Tab(
                                selected = activeTab == idx,
                                onClick = {
                                    activeTab = idx
                                    if (idx == 0) showFinalCroppedPreview = false
                                },
                                text = { Text(label) }
                            )
                        }
                    }
                }

                // Active Tool Panel
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when (activeTab) {
                                0 -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Aspect Ratio Preset", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        OutlinedButton(onClick = {
                                            cropRect = NormalizedCropRect()
                                            params = params.copy(
                                                cropPreset = CropAspectPreset.ORIGINAL,
                                                cropLeft = 0f,
                                                cropTop = 0f,
                                                cropRight = 0f,
                                                cropBottom = 0f
                                            )
                                        }) {
                                            Text("Reset Crop")
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CropAspectPreset.entries.forEach { preset ->
                                            FilterChip(
                                                selected = params.cropPreset == preset,
                                                onClick = {
                                                    val bmp = rotatedForCrop
                                                    val snapped = if (bmp != null) {
                                                        NormalizedCropRect.centeredForAspect(bmp.width, bmp.height, preset.ratio)
                                                    } else {
                                                        NormalizedCropRect()
                                                    }
                                                    cropRect = snapped
                                                    params = params.copy(
                                                        cropPreset = preset,
                                                        cropLeft = snapped.left,
                                                        cropTop = snapped.top,
                                                        cropRight = (1f - snapped.right).coerceIn(0f, 0.90f),
                                                        cropBottom = (1f - snapped.bottom).coerceIn(0f, 0.90f)
                                                    )
                                                    showFinalCroppedPreview = false
                                                },
                                                label = { Text(preset.label) }
                                            )
                                        }
                                    }
                                    Text(
                                        "Drag any corner handle on the photo above to resize, or drag inside the frame to move it.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                1 -> {
                                    Text("Rotate & Flip", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = {
                                            params = params.copy(rotation90Steps = (params.rotation90Steps + 270) % 360)
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate left", modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("-90°")
                                        }
                                        FilledTonalButton(onClick = {
                                            params = params.copy(rotation90Steps = (params.rotation90Steps + 90) % 360)
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate right", modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("+90°")
                                        }
                                        OutlinedButton(onClick = {
                                            params = params.copy(flipHorizontal = !params.flipHorizontal)
                                        }) {
                                            Icon(Icons.Filled.Flip, contentDescription = "Flip horizontal", modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Flip")
                                        }
                                    }

                                    LabeledSlider("Straighten (${params.fineRotationDeg.roundToInt()}°)", params.fineRotationDeg, -45f..45f) {
                                        params = params.copy(fineRotationDeg = it)
                                    }

                                    Text("Resize Output (px)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(
                                            value = resizeWText,
                                            onValueChange = { resizeWText = it },
                                            label = { Text("Width px") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = resizeHText,
                                            onValueChange = { resizeHText = it },
                                            label = { Text("Height px") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = {
                                            val w = resizeWText.toIntOrNull() ?: 0
                                            val h = resizeHText.toIntOrNull() ?: 0
                                            if (w >= 32 && h >= 32) {
                                                params = params.copy(resizeWidth = w, resizeHeight = h)
                                                feedback = "Resized to ${w}×${h} px"
                                            }
                                        }) { Text("Apply Size") }
                                        OutlinedButton(onClick = {
                                            resizeWText = "1200"
                                            resizeHText = "1800"
                                            params = params.copy(resizeWidth = 1200, resizeHeight = 1800)
                                        }) { Text("4×6 Print") }
                                        OutlinedButton(onClick = {
                                            params = params.copy(resizeWidth = 0, resizeHeight = 0)
                                        }) { Text("Original") }
                                    }
                                }

                                2 -> {
                                    LabeledSlider("Brightness (${params.brightness.roundToInt()})", params.brightness, -80f..80f) {
                                        params = params.copy(brightness = it)
                                    }
                                    LabeledSlider("Contrast (${String.format("%.2f", params.contrast)}x)", params.contrast, 0.5f..1.9f) {
                                        params = params.copy(contrast = it)
                                    }
                                    LabeledSlider("Saturation (${String.format("%.2f", params.saturation)}x)", params.saturation, 0f..2f) {
                                        params = params.copy(saturation = it)
                                    }
                                }

                                3 -> {
                                    Text("Studio Print Filters", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PhotoFilter.entries.forEach { filter ->
                                            FilterChip(
                                                selected = params.filter == filter,
                                                onClick = { params = params.copy(filter = filter) },
                                                label = { Text(filter.label) }
                                            )
                                        }
                                    }
                                }

                                4 -> {
                                    Text("Background Editing Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        BackgroundEditMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = params.backgroundMode == mode,
                                                onClick = { params = params.copy(backgroundMode = mode) },
                                                label = { Text(mode.label) }
                                            )
                                        }
                                    }
                                    if (params.backgroundMode != BackgroundEditMode.NONE) {
                                        Text("Background Color", style = MaterialTheme.typography.titleSmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            bgSwatches.forEach { (colInt, _) ->
                                                val selected = params.backgroundColor == colInt
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(colInt))
                                                        .border(
                                                            width = if (selected) 3.dp else 1.dp,
                                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                                            shape = CircleShape
                                                        )
                                                        .clickable { params = params.copy(backgroundColor = colInt) }
                                                )
                                            }
                                        }
                                        if (params.backgroundMode == BackgroundEditMode.REPLACE_EDGE) {
                                            LabeledSlider(
                                                label = "Edge Sensitivity (${params.bgTolerance})",
                                                value = params.bgTolerance.toFloat(),
                                                range = 12f..110f
                                            ) {
                                                params = params.copy(bgTolerance = it.roundToInt())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Save & Direct Print Actions
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val bmp = editedBitmap ?: return@OutlinedButton
                                scope.launch {
                                    BitmapIoHelper.saveBitmapToGallery(context, bmp, "PrintGo_Edited").fold(
                                        onSuccess = { path -> feedback = "Saved to $path" },
                                        onFailure = { feedback = it.localizedMessage }
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("photo_editor_save_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Photo")
                        }
                        Button(
                            onClick = {
                                val bmp = editedBitmap ?: return@Button
                                onPrintBitmap(bmp, "Edited_Photo", "Photo Editor")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("photo_editor_print_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Print Direct")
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

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
