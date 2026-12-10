package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized crop rectangle in 0f..1f bitmap coordinates.
 */
data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)

    companion object {
        fun centeredForAspect(
            bitmapWidth: Int,
            bitmapHeight: Int,
            targetAspect: Float?,
            portraitBias: Boolean = false
        ): NormalizedCropRect {
            if (targetAspect == null || targetAspect <= 0f || bitmapWidth <= 0 || bitmapHeight <= 0) {
                return NormalizedCropRect(0f, 0f, 1f, 1f)
            }
            val srcRatio = bitmapWidth.toFloat() / bitmapHeight.toFloat()
            return if (srcRatio > targetAspect) {
                val fracW = (targetAspect / srcRatio).coerceIn(0.15f, 1f)
                val l = (1f - fracW) / 2f
                NormalizedCropRect(l, 0f, l + fracW, 1f)
            } else {
                val fracH = (srcRatio / targetAspect).coerceIn(0.15f, 1f)
                val t = if (portraitBias) ((1f - fracH) * 0.22f) else ((1f - fracH) / 2f)
                NormalizedCropRect(0f, t, 1f, (t + fracH).coerceAtMost(1f))
            }
        }
    }
}

private enum class CropDragHandle {
    NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE
}

/**
 * Interactive touch-drag visual photo cropper directly on the live preview:
 * - Drag any of the 4 glowing corners to resize the crop frame.
 * - Drag inside the frame to reposition smoothly over the subject/face.
 * - Automatically locks aspect ratio when `aspectRatio` is provided (e.g., 35/45 for Passport, 85.6/54 for ID).
 * - Optional Passport Head & Shoulders oval alignment guide (`showPassportGuide = true`).
 */
@Composable
fun InteractivePhotoCropper(
    bitmap: Bitmap,
    cropRect: NormalizedCropRect,
    onCropChange: (NormalizedCropRect) -> Unit,
    aspectRatio: Float? = null,
    showPassportGuide: Boolean = false,
    badgeLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val latestCrop by rememberUpdatedState(cropRect)
    val latestAspect by rememberUpdatedState(aspectRatio)
    val latestOnChange by rememberUpdatedState(onCropChange)

    val bitmapRatio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat())
        .coerceIn(0.55f, 1.85f)

    // Auto-snap crop box when aspect ratio changes
    LaunchedEffect(aspectRatio, bitmap.width, bitmap.height) {
        if (aspectRatio != null && aspectRatio > 0f) {
            val snapped = NormalizedCropRect.centeredForAspect(
                bitmapWidth = bitmap.width,
                bitmapHeight = bitmap.height,
                targetAspect = aspectRatio,
                portraitBias = showPassportGuide
            )
            latestOnChange(snapped)
        }
    }

    val density = LocalDensity.current
    val accentColor = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(bitmapRatio)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0F172A))
            .testTag("interactive_photo_cropper")
    ) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Compute exact displayed image bounds inside ContentScale.Fit
        val imgBounds = remember(bitmap.width, bitmap.height, boxW, boxH) {
            val scale = min(boxW / bitmap.width.coerceAtLeast(1), boxH / bitmap.height.coerceAtLeast(1))
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val offsetX = (boxW - drawW) / 2f
            val offsetY = (boxH - drawH) / 2f
            Rect(offsetX, offsetY, offsetX + drawW, offsetY + drawH)
        }

        var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Interactive crop preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(imgBounds, bitmap.width, bitmap.height) {
                    val touchSlopPx = 56f
                    val minSizeNorm = 0.14f

                    detectDragGestures(
                        onDragStart = { start ->
                            val c = latestCrop
                            val leftPx = imgBounds.left + c.left * imgBounds.width
                            val topPx = imgBounds.top + c.top * imgBounds.height
                            val rightPx = imgBounds.left + c.right * imgBounds.width
                            val bottomPx = imgBounds.top + c.bottom * imgBounds.height

                            val dTL = hypot(start.x - leftPx, start.y - topPx)
                            val dTR = hypot(start.x - rightPx, start.y - topPx)
                            val dBL = hypot(start.x - leftPx, start.y - bottomPx)
                            val dBR = hypot(start.x - rightPx, start.y - bottomPx)
                            val minCorner = min(min(dTL, dTR), min(dBL, dBR))

                            activeHandle = when {
                                minCorner <= touchSlopPx && minCorner == dTL -> CropDragHandle.TOP_LEFT
                                minCorner <= touchSlopPx && minCorner == dTR -> CropDragHandle.TOP_RIGHT
                                minCorner <= touchSlopPx && minCorner == dBL -> CropDragHandle.BOTTOM_LEFT
                                minCorner <= touchSlopPx && minCorner == dBR -> CropDragHandle.BOTTOM_RIGHT
                                start.x in leftPx..rightPx && start.y in topPx..bottomPx -> CropDragHandle.MOVE
                                else -> CropDragHandle.MOVE
                            }
                        },
                        onDragEnd = { activeHandle = CropDragHandle.NONE },
                        onDragCancel = { activeHandle = CropDragHandle.NONE },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x / imgBounds.width.coerceAtLeast(1f)
                            val dy = dragAmount.y / imgBounds.height.coerceAtLeast(1f)
                            val c = latestCrop
                            val lockedRatio = latestAspect
                            val imgRatio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()

                            val next = when (activeHandle) {
                                CropDragHandle.MOVE -> {
                                    val w = c.right - c.left
                                    val h = c.bottom - c.top
                                    val nl = (c.left + dx).coerceIn(0f, 1f - w)
                                    val nt = (c.top + dy).coerceIn(0f, 1f - h)
                                    NormalizedCropRect(nl, nt, nl + w, nt + h)
                                }

                                CropDragHandle.TOP_LEFT -> {
                                    if (lockedRatio != null && lockedRatio > 0f) {
                                        val normRatio = lockedRatio / imgRatio
                                        val newW = (c.right - (c.left + dx)).coerceIn(minSizeNorm, c.right)
                                        val newH = newW / normRatio
                                        val clampedH = newH.coerceIn(minSizeNorm, c.bottom)
                                        val finalW = (clampedH * normRatio).coerceIn(minSizeNorm, c.right)
                                        NormalizedCropRect(c.right - finalW, c.bottom - clampedH, c.right, c.bottom)
                                    } else {
                                        val nl = (c.left + dx).coerceIn(0f, c.right - minSizeNorm)
                                        val nt = (c.top + dy).coerceIn(0f, c.bottom - minSizeNorm)
                                        NormalizedCropRect(nl, nt, c.right, c.bottom)
                                    }
                                }

                                CropDragHandle.TOP_RIGHT -> {
                                    if (lockedRatio != null && lockedRatio > 0f) {
                                        val normRatio = lockedRatio / imgRatio
                                        val newW = ((c.right + dx) - c.left).coerceIn(minSizeNorm, 1f - c.left)
                                        val newH = newW / normRatio
                                        val clampedH = newH.coerceIn(minSizeNorm, c.bottom)
                                        val finalW = (clampedH * normRatio).coerceIn(minSizeNorm, 1f - c.left)
                                        NormalizedCropRect(c.left, c.bottom - clampedH, c.left + finalW, c.bottom)
                                    } else {
                                        val nr = (c.right + dx).coerceIn(c.left + minSizeNorm, 1f)
                                        val nt = (c.top + dy).coerceIn(0f, c.bottom - minSizeNorm)
                                        NormalizedCropRect(c.left, nt, nr, c.bottom)
                                    }
                                }

                                CropDragHandle.BOTTOM_LEFT -> {
                                    if (lockedRatio != null && lockedRatio > 0f) {
                                        val normRatio = lockedRatio / imgRatio
                                        val newW = (c.right - (c.left + dx)).coerceIn(minSizeNorm, c.right)
                                        val newH = newW / normRatio
                                        val clampedH = newH.coerceIn(minSizeNorm, 1f - c.top)
                                        val finalW = (clampedH * normRatio).coerceIn(minSizeNorm, c.right)
                                        NormalizedCropRect(c.right - finalW, c.top, c.right, c.top + clampedH)
                                    } else {
                                        val nl = (c.left + dx).coerceIn(0f, c.right - minSizeNorm)
                                        val nb = (c.bottom + dy).coerceIn(c.top + minSizeNorm, 1f)
                                        NormalizedCropRect(nl, c.top, c.right, nb)
                                    }
                                }

                                CropDragHandle.BOTTOM_RIGHT -> {
                                    if (lockedRatio != null && lockedRatio > 0f) {
                                        val normRatio = lockedRatio / imgRatio
                                        val newW = ((c.right + dx) - c.left).coerceIn(minSizeNorm, 1f - c.left)
                                        val newH = newW / normRatio
                                        val clampedH = newH.coerceIn(minSizeNorm, 1f - c.top)
                                        val finalW = (clampedH * normRatio).coerceIn(minSizeNorm, 1f - c.left)
                                        NormalizedCropRect(c.left, c.top, c.left + finalW, c.top + clampedH)
                                    } else {
                                        val nr = (c.right + dx).coerceIn(c.left + minSizeNorm, 1f)
                                        val nb = (c.bottom + dy).coerceIn(c.top + minSizeNorm, 1f)
                                        NormalizedCropRect(c.left, c.top, nr, nb)
                                    }
                                }

                                CropDragHandle.NONE -> c
                            }
                            latestOnChange(next)
                        }
                    )
                }
        ) {
            val l = imgBounds.left + cropRect.left * imgBounds.width
            val t = imgBounds.top + cropRect.top * imgBounds.height
            val r = imgBounds.left + cropRect.right * imgBounds.width
            val b = imgBounds.top + cropRect.bottom * imgBounds.height
            val cw = max(1f, r - l)
            val ch = max(1f, b - t)

            val scrim = Color.Black.copy(alpha = 0.54f)
            // Darken outside crop frame (top, bottom, left, right bands)
            drawRect(scrim, topLeft = Offset.Zero, size = Size(size.width, t))
            drawRect(scrim, topLeft = Offset(0f, b), size = Size(size.width, max(0f, size.height - b)))
            drawRect(scrim, topLeft = Offset(0f, t), size = Size(l, ch))
            drawRect(scrim, topLeft = Offset(r, t), size = Size(max(0f, size.width - r), ch))

            // 3x3 Rule-of-Thirds grid lines
            val gridColor = Color.White.copy(alpha = 0.35f)
            for (i in 1..2) {
                val gx = l + cw * (i / 3f)
                val gy = t + ch * (i / 3f)
                drawLine(gridColor, Offset(gx, t), Offset(gx, b), strokeWidth = 1.2f)
                drawLine(gridColor, Offset(l, gy), Offset(r, gy), strokeWidth = 1.2f)
            }

            // Optional Passport Head & Eye-level Oval Guide
            if (showPassportGuide) {
                val guideDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                val ovalW = cw * 0.56f
                val ovalH = ch * 0.56f
                val ovalLeft = l + (cw - ovalW) / 2f
                val ovalTop = t + ch * 0.12f
                drawOval(
                    color = Color(0xFF38BDF8).copy(alpha = 0.85f),
                    topLeft = Offset(ovalLeft, ovalTop),
                    size = Size(ovalW, ovalH),
                    style = Stroke(width = 2.4f, pathEffect = guideDash)
                )
                // Eye line indicator
                val eyeY = t + ch * 0.40f
                drawLine(
                    color = Color(0xFF38BDF8).copy(alpha = 0.65f),
                    start = Offset(l + cw * 0.14f, eyeY),
                    end = Offset(r - cw * 0.14f, eyeY),
                    strokeWidth = 1.6f,
                    pathEffect = guideDash
                )
            }

            // Outer white crop border
            drawRect(
                color = Color.White,
                topLeft = Offset(l, t),
                size = Size(cw, ch),
                style = Stroke(width = 2.5f)
            )

            // 4 Bold L-Shaped Corner Handles
            val handleLen = min(30f, min(cw, ch) * 0.28f)
            val handleStroke = 6.5f
            val handleColor = Color.White
            val dotColor = accentColor

            // Top-Left
            drawLine(handleColor, Offset(l, t), Offset(l + handleLen, t), handleStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(l, t), Offset(l, t + handleLen), handleStroke, StrokeCap.Round)
            // Top-Right
            drawLine(handleColor, Offset(r, t), Offset(r - handleLen, t), handleStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(r, t), Offset(r, t + handleLen), handleStroke, StrokeCap.Round)
            // Bottom-Left
            drawLine(handleColor, Offset(l, b), Offset(l + handleLen, b), handleStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(l, b), Offset(l, b - handleLen), handleStroke, StrokeCap.Round)
            // Bottom-Right
            drawLine(handleColor, Offset(r, b), Offset(r - handleLen, b), handleStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(r, b), Offset(r, b - handleLen), handleStroke, StrokeCap.Round)

            // Accent dots on corners for unmistakable touch targets
            listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { pt ->
                drawCircle(color = dotColor, radius = 6f, center = pt)
            }
        }

        // Floating live crop resolution / hint pill
        val cropPxW = (bitmap.width * cropRect.width).roundToInt()
        val cropPxH = (bitmap.height * cropRect.height).roundToInt()
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            shape = RoundedCornerShape(10.dp),
            color = Color.Black.copy(alpha = 0.65f)
        ) {
            Text(
                text = badgeLabel?.let { "$it • ${cropPxW}×${cropPxH}px" }
                    ?: "Drag corners or box • ${cropPxW}×${cropPxH}px",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}
