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
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.GridView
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.engine.studio.IdCardConfig
import com.example.engine.studio.IdCardPreset
import com.example.engine.studio.IdCardStudioEngine
import com.example.engine.studio.IdCardTemplate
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
fun IdCardMakerScreen(
    defaultPrinter: SavedPrinterEntity?,
    settings: PrintSettings,
    onPrintBitmap: (Bitmap, String, String) -> Unit,
    onSwitchPrinter: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var frontBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var backBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var frontCropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var backCropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var previewTab by remember { mutableIntStateOf(0) } // 0 = A4 Sheet, 1 = Crop Front, 2 = Crop Back
    var sheetPreview by remember { mutableStateOf<Bitmap?>(null) }
    var config by remember { mutableStateOf(IdCardConfig()) }
    var customWText by remember { mutableStateOf("85.6") }
    var customHText by remember { mutableStateOf("54.0") }
    var feedback by remember { mutableStateOf<String?>(null) }

    val cardAspect = remember(config.activeWidthMm, config.activeHeightMm) {
        (config.activeWidthMm / config.activeHeightMm.coerceAtLeast(1f)).coerceIn(0.45f, 2.5f)
    }

    val maxPairs = remember(config.activeWidthMm, config.activeHeightMm, config.template) {
        IdCardStudioEngine.calculateMaxPairsOnA4(config.activeWidthMm, config.activeHeightMm, config.template)
    }

    val rotatedFront = remember(frontBitmap, config.frontRotation) {
        frontBitmap?.let { PassportStudioEngine.rotateBitmapIfNeeded(it, config.frontRotation) }
    }
    val rotatedBack = remember(backBitmap, config.backRotation) {
        backBitmap?.let { PassportStudioEngine.rotateBitmapIfNeeded(it, config.backRotation) }
    }

    val frontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BitmapIoHelper.loadBitmapFromUri(context, uri, 1280).onSuccess { bmp ->
                    frontBitmap = bmp
                    frontCropRect = NormalizedCropRect.centeredForAspect(bmp.width, bmp.height, cardAspect)
                    config = config.copy(frontRotation = 0, frontCropInset = 0f)
                    previewTab = 1
                    feedback = "Front ID loaded — adjust visual crop frame"
                }
            }
        }
    }

    val backPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BitmapIoHelper.loadBitmapFromUri(context, uri, 1280).onSuccess { bmp ->
                    backBitmap = bmp
                    backCropRect = NormalizedCropRect.centeredForAspect(bmp.width, bmp.height, cardAspect)
                    config = config.copy(backRotation = 0, backCropInset = 0f)
                    previewTab = 2
                    feedback = "Back ID loaded — adjust visual crop frame"
                }
            }
        }
    }

    LaunchedEffect(rotatedFront, rotatedBack, frontCropRect, backCropRect, config) {
        sheetPreview = withContext(Dispatchers.Default) {
            val croppedFront = rotatedFront?.let { cropNormalized(it, frontCropRect) }
            val croppedBack = rotatedBack?.let { cropNormalized(it, backCropRect) }
            val neutralConfig = config.copy(frontRotation = 0, backRotation = 0, frontCropInset = 0f, backCropInset = 0f)
            IdCardStudioEngine.renderIdCardSheet(croppedFront, croppedBack, neutralConfig, dpi = 135)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ID Card Maker") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("id_card_maker_screen"),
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

            // Upload Front & Back Cards
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Upload Front & Back ID Sides", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    frontPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("id_upload_front_btn")
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (frontBitmap == null) "Front Photo" else "Change Front")
                            }
                            FilledTonalButton(
                                onClick = {
                                    backPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("id_upload_back_btn")
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (backBitmap == null) "Back Photo" else "Change Back")
                            }
                        }

                        if (frontBitmap != null || backBitmap != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (frontBitmap != null) {
                                    OutlinedButton(
                                        onClick = { config = config.copy(frontRotation = (config.frontRotation + 90) % 360) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Rotate Front")
                                    }
                                }
                                if (backBitmap != null) {
                                    OutlinedButton(
                                        onClick = { config = config.copy(backRotation = (config.backRotation + 90) % 360) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Rotate Back")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Visual Crop Tabs & Live Sheet Preview
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = previewTab == 0,
                            onClick = { previewTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            icon = { Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        ) { Text("A4 Sheet") }
                        SegmentedButton(
                            selected = previewTab == 1,
                            onClick = { previewTab = 1 },
                            enabled = rotatedFront != null,
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            icon = { Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        ) { Text("Crop Front") }
                        SegmentedButton(
                            selected = previewTab == 2,
                            onClick = { previewTab = 2 },
                            enabled = rotatedBack != null,
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            icon = { Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        ) { Text("Crop Back") }
                    }

                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            when {
                                previewTab == 1 && rotatedFront != null -> {
                                    Text(
                                        "Visual Crop • Front ID (${config.activeWidthMm}×${config.activeHeightMm} mm)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    InteractivePhotoCropper(
                                        bitmap = rotatedFront,
                                        cropRect = frontCropRect,
                                        onCropChange = { frontCropRect = it },
                                        aspectRatio = cardAspect,
                                        badgeLabel = "Front ID"
                                    )
                                }

                                previewTab == 2 && rotatedBack != null -> {
                                    Text(
                                        "Visual Crop • Back ID (${config.activeWidthMm}×${config.activeHeightMm} mm)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    InteractivePhotoCropper(
                                        bitmap = rotatedBack,
                                        cropRect = backCropRect,
                                        onCropChange = { backCropRect = it },
                                        aspectRatio = cardAspect,
                                        badgeLabel = "Back ID"
                                    )
                                }

                                else -> {
                                    Text(
                                        "Print-Ready A4 Preview (${config.activeWidthMm}×${config.activeHeightMm} mm)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    sheetPreview?.let { sheet ->
                                        Image(
                                            bitmap = sheet.asImageBitmap(),
                                            contentDescription = "ID card print sheet preview",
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
            }

            // Dimensions & Professional Templates
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Card Size Preset", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IdCardPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = config.preset == preset,
                                    onClick = { config = config.copy(preset = preset) },
                                    label = { Text(preset.title) }
                                )
                            }
                        }

                        if (config.preset == IdCardPreset.CUSTOM) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = customWText,
                                    onValueChange = {
                                        customWText = it
                                        it.toFloatOrNull()?.let { v -> config = config.copy(customWidthMm = v) }
                                    },
                                    label = { Text("Width mm") },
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
                                    label = { Text("Height mm") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text("Professional Layout Template", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IdCardTemplate.entries.forEach { tpl ->
                                FilterChip(
                                    selected = config.template == tpl,
                                    onClick = { config = config.copy(template = tpl) },
                                    label = { Text(tpl.title) }
                                )
                            }
                        }

                        Text("Card Pairs on Sheet (1 to $maxPairs)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..maxPairs).forEach { count ->
                                FilterChip(
                                    selected = config.copiesOnSheet == count,
                                    onClick = { config = config.copy(copiesOnSheet = count) },
                                    label = { Text("$count Pair${if (count == 1) "" else "s"}") }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Rounded ID Corners", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = config.roundedCorners,
                                onCheckedChange = { config = config.copy(roundedCorners = it) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Cut & Fold Guide Lines", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = config.showCutGuides,
                                onCheckedChange = { config = config.copy(showCutGuides = it) }
                            )
                        }
                    }
                }
            }

            // Export & Direct Print Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val hiRes = withContext(Dispatchers.Default) {
                                    val croppedFront = rotatedFront?.let { cropNormalized(it, frontCropRect) }
                                    val croppedBack = rotatedBack?.let { cropNormalized(it, backCropRect) }
                                    val neutralConfig = config.copy(frontRotation = 0, backRotation = 0, frontCropInset = 0f, backCropInset = 0f)
                                    IdCardStudioEngine.renderIdCardSheet(croppedFront, croppedBack, neutralConfig, dpi = 240)
                                }
                                BitmapIoHelper.saveBitmapToGallery(context, hiRes, "IDCardSheet").fold(
                                    onSuccess = { path -> feedback = "Saved ID sheet to $path" },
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
                            scope.launch {
                                val hiRes = withContext(Dispatchers.Default) {
                                    val croppedFront = rotatedFront?.let { cropNormalized(it, frontCropRect) }
                                    val croppedBack = rotatedBack?.let { cropNormalized(it, backCropRect) }
                                    val neutralConfig = config.copy(frontRotation = 0, backRotation = 0, frontCropInset = 0f, backCropInset = 0f)
                                    IdCardStudioEngine.renderIdCardSheet(croppedFront, croppedBack, neutralConfig, dpi = 240)
                                }
                                onPrintBitmap(hiRes, "ID_Card_${config.preset.name}", "ID Card")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("id_card_print_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Print Direct")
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

private fun cropNormalized(source: Bitmap, rect: NormalizedCropRect): Bitmap {
    val l = (source.width * rect.left.coerceIn(0f, 0.92f)).roundToInt().coerceIn(0, source.width - 1)
    val t = (source.height * rect.top.coerceIn(0f, 0.92f)).roundToInt().coerceIn(0, source.height - 1)
    val r = (source.width * rect.right.coerceIn(rect.left + 0.06f, 1f)).roundToInt().coerceIn(l + 1, source.width)
    val b = (source.height * rect.bottom.coerceIn(rect.top + 0.06f, 1f)).roundToInt().coerceIn(t + 1, source.height)
    return Bitmap.createBitmap(source, l, t, (r - l).coerceAtLeast(1), (b - t).coerceAtLeast(1))
}
