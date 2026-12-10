package com.example.engine.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Free", null),
    SQUARE("1:1", 1f),
    PHOTO_4_3("4:3", 4f / 3f),
    PHOTO_3_4("3:4", 3f / 4f),
    PHOTO_4_6("4×6", 2f / 3f),
    A4("A4", 210f / 297f),
    WIDE_16_9("16:9", 16f / 9f)
}

enum class PhotoFilter(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    BW_DOCUMENT("B&W Doc"),
    GRAYSCALE("Grayscale"),
    WARM_STUDIO("Warm"),
    COOL_PRO("Cool"),
    HIGH_CONTRAST("Crisp"),
    SEPIA("Vintage")
}

enum class BackgroundEditMode(val label: String) {
    NONE("Original"),
    REPLACE_EDGE("Replace BG"),
    STUDIO_MATTE("Studio Matte")
}

data class PhotoEditParams(
    val cropPreset: CropAspectPreset = CropAspectPreset.ORIGINAL,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f,
    val rotation90Steps: Int = 0, // 0, 90, 180, 270
    val fineRotationDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Float = 0f,   // -100f..100f
    val contrast: Float = 1f,     // 0.5f..2.0f
    val saturation: Float = 1f,   // 0f..2.0f
    val filter: PhotoFilter = PhotoFilter.ORIGINAL,
    val backgroundMode: BackgroundEditMode = BackgroundEditMode.NONE,
    val backgroundColor: Int = Color.WHITE,
    val bgTolerance: Int = 42,    // 10..120 Euclidean RGB tolerance for edge flood-fill
    val resizeWidth: Int = 0,
    val resizeHeight: Int = 0,
    val lockAspectRatio: Boolean = true
)

/**
 * Real offline native Android Photo Editor Engine supporting crop, resize, rotate/flip,
 * brightness/contrast/saturation, filters, and corner-seeded background replacement.
 */
object PhotoEditorEngine {

    fun applyEdits(source: Bitmap, params: PhotoEditParams): Bitmap {
        var current = source.copy(Bitmap.Config.ARGB_8888, true)

        // 1. Rotate & Flip
        val totalAngle = (params.rotation90Steps + params.fineRotationDeg) % 360f
        if (totalAngle != 0f || params.flipHorizontal || params.flipVertical) {
            val matrix = Matrix().apply {
                if (params.flipHorizontal || params.flipVertical) {
                    postScale(
                        if (params.flipHorizontal) -1f else 1f,
                        if (params.flipVertical) -1f else 1f,
                        current.width / 2f,
                        current.height / 2f
                    )
                }
                if (totalAngle != 0f) {
                    postRotate(totalAngle)
                }
            }
            val transformed = Bitmap.createBitmap(
                current, 0, 0, current.width, current.height, matrix, true
            )
            if (transformed !== current) current.recycle()
            current = transformed
        }

        // 2. Crop (preset + manual inset sliders)
        current = applyCrop(current, params)

        // 3. Background editing (Edge-flood replace or studio matte)
        when (params.backgroundMode) {
            BackgroundEditMode.REPLACE_EDGE -> {
                val replaced = replaceCornerSeededBackground(
                    bitmap = current,
                    replacementColor = params.backgroundColor,
                    tolerance = params.bgTolerance
                )
                if (replaced !== current) current.recycle()
                current = replaced
            }
            BackgroundEditMode.STUDIO_MATTE -> {
                val framed = applyStudioMatteFrame(current, params.backgroundColor)
                if (framed !== current) current.recycle()
                current = framed
            }
            BackgroundEditMode.NONE -> Unit
        }

        // 4. Brightness, Contrast, Saturation & Filters via ColorMatrix
        val cm = buildColorMatrix(params)
        val filtered = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(filtered)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(current, 0f, 0f, paint)
        current.recycle()
        current = filtered

        // 5. Resize if specified
        if (params.resizeWidth > 16 && params.resizeHeight > 16) {
            val safeW = params.resizeWidth.coerceIn(32, 3600)
            val safeH = params.resizeHeight.coerceIn(32, 3600)
            if (safeW != current.width || safeH != current.height) {
                val resized = Bitmap.createScaledBitmap(current, safeW, safeH, true)
                if (resized !== current) current.recycle()
                current = resized
            }
        }

        return current
    }

    /**
     * Applies only rotation & flip so the interactive visual cropper always displays
     * the exact pre-crop coordinate space matching applyEdits().
     */
    fun rotateAndFlipOnly(source: Bitmap, params: PhotoEditParams): Bitmap {
        val totalAngle = (params.rotation90Steps + params.fineRotationDeg) % 360f
        if (totalAngle == 0f && !params.flipHorizontal && !params.flipVertical) {
            return source
        }
        val matrix = Matrix().apply {
            if (params.flipHorizontal || params.flipVertical) {
                postScale(
                    if (params.flipHorizontal) -1f else 1f,
                    if (params.flipVertical) -1f else 1f,
                    source.width / 2f,
                    source.height / 2f
                )
            }
            if (totalAngle != 0f) {
                postRotate(totalAngle)
            }
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun applyCrop(bitmap: Bitmap, params: PhotoEditParams): Bitmap {
        var left = (bitmap.width * params.cropLeft.coerceIn(0f, 0.90f)).roundToInt()
        var top = (bitmap.height * params.cropTop.coerceIn(0f, 0.90f)).roundToInt()
        var right = bitmap.width - (bitmap.width * params.cropRight.coerceIn(0f, 0.90f)).roundToInt()
        var bottom = bitmap.height - (bitmap.height * params.cropBottom.coerceIn(0f, 0.90f)).roundToInt()

        if (right <= left + 16) right = (left + 16).coerceAtMost(bitmap.width)
        if (bottom <= top + 16) bottom = (top + 16).coerceAtMost(bitmap.height)

        var cropW = (right - left).coerceAtLeast(16)
        var cropH = (bottom - top).coerceAtLeast(16)

        val hasManualInsets = params.cropLeft > 0.002f || params.cropTop > 0.002f ||
            params.cropRight > 0.002f || params.cropBottom > 0.002f
        val targetRatio = params.cropPreset.ratio
        if (targetRatio != null && targetRatio > 0f && !hasManualInsets) {
            val currentRatio = cropW.toFloat() / cropH.toFloat()
            if (currentRatio > targetRatio) {
                val newW = (cropH * targetRatio).roundToInt().coerceAtLeast(16)
                left += (cropW - newW) / 2
                cropW = newW
            } else {
                val newH = (cropW / targetRatio).roundToInt().coerceAtLeast(16)
                top += (cropH - newH) / 2
                cropH = newH
            }
        }

        left = left.coerceIn(0, max(0, bitmap.width - 16))
        top = top.coerceIn(0, max(0, bitmap.height - 16))
        cropW = cropW.coerceAtMost(bitmap.width - left).coerceAtLeast(1)
        cropH = cropH.coerceAtMost(bitmap.height - top).coerceAtLeast(1)

        if (left == 0 && top == 0 && cropW == bitmap.width && cropH == bitmap.height) {
            return bitmap
        }
        val cropped = Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    private fun buildColorMatrix(params: PhotoEditParams): ColorMatrix {
        val result = ColorMatrix()

        // Filter preset first
        val filterMatrix = when (params.filter) {
            PhotoFilter.ORIGINAL -> ColorMatrix()
            PhotoFilter.VIVID -> ColorMatrix().apply { setSaturation(1.45f) }
            PhotoFilter.GRAYSCALE -> ColorMatrix().apply { setSaturation(0f) }
            PhotoFilter.BW_DOCUMENT -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val c = 1.55f
                val t = (-0.5f * c + 0.5f) * 255f + 18f
                gray.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, t,
                            0f, c, 0f, 0f, t,
                            0f, 0f, c, 0f, t,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
                gray
            }
            PhotoFilter.WARM_STUDIO -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 8f,
                    0f, 1.04f, 0f, 0f, 3f,
                    0f, 0f, 0.90f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.COOL_PRO -> ColorMatrix(
                floatArrayOf(
                    0.92f, 0f, 0f, 0f, 0f,
                    0f, 1.02f, 0f, 0f, 3f,
                    0f, 0f, 1.15f, 0f, 8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilter.HIGH_CONTRAST -> {
                val c = 1.35f
                val t = (-0.5f * c + 0.5f) * 255f
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            PhotoFilter.SEPIA -> ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        result.postConcat(filterMatrix)

        // Saturation
        if (abs(params.saturation - 1f) > 0.01f) {
            result.postConcat(ColorMatrix().apply { setSaturation(params.saturation.coerceIn(0f, 2f)) })
        }

        // Contrast & Brightness
        val c = params.contrast.coerceIn(0.4f, 2.2f)
        val b = params.brightness.coerceIn(-120f, 120f)
        val translate = (-0.5f * c + 0.5f) * 255f + b
        if (abs(c - 1f) > 0.01f || abs(b) > 0.5f) {
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, translate,
                        0f, c, 0f, 0f, translate,
                        0f, 0f, c, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        return result
    }

    /**
     * Offline corner-seeded BFS flood-fill background replacement for studio photos & portraits.
     * Samples the top corners and replaces contiguous border background pixels within RGB tolerance.
     */
    fun replaceCornerSeededBackground(
        bitmap: Bitmap,
        replacementColor: Int,
        tolerance: Int = 45
    ): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val seeds = intArrayOf(
            0,
            w - 1,
            (h / 4) * w,
            (h / 4) * w + (w - 1)
        )
        var refR = 0
        var refG = 0
        var refB = 0
        for (s in seeds) {
            val c = pixels[s]
            refR += Color.red(c)
            refG += Color.green(c)
            refB += Color.blue(c)
        }
        refR /= seeds.size
        refG /= seeds.size
        refB /= seeds.size

        val tolSq = tolerance * tolerance * 3
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun enqueueIfMatch(idx: Int) {
            if (visited[idx]) return
            val c = pixels[idx]
            val dr = Color.red(c) - refR
            val dg = Color.green(c) - refG
            val db = Color.blue(c) - refB
            if (dr * dr + dg * dg + db * db <= tolSq) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        // Seed from top, left, and right edges
        for (x in 0 until w) enqueueIfMatch(x)
        for (y in 0 until h) {
            enqueueIfMatch(y * w)
            enqueueIfMatch(y * w + (w - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            pixels[idx] = replacementColor
            val x = idx % w
            val y = idx / w
            if (x > 0) enqueueIfMatch(idx - 1)
            if (x < w - 1) enqueueIfMatch(idx + 1)
            if (y > 0) enqueueIfMatch(idx - w)
            if (y < h - 1) enqueueIfMatch(idx + w)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyStudioMatteFrame(bitmap: Bitmap, matteColor: Int): Bitmap {
        val border = (min(bitmap.width, bitmap.height) * 0.06f).roundToInt().coerceAtLeast(16)
        val out = Bitmap.createBitmap(
            bitmap.width + border * 2,
            bitmap.height + border * 2,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(out)
        canvas.drawColor(matteColor)
        canvas.drawBitmap(bitmap, border.toFloat(), border.toFloat(), null)
        return out
    }
}
