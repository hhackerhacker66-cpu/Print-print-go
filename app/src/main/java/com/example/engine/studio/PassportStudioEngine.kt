package com.example.engine.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

enum class PassportPreset(
    val title: String,
    val subtitle: String,
    val widthMm: Float,
    val heightMm: Float
) {
    INDIA_PASSPORT("India Passport", "35 × 45 mm (3.5 × 4.5 cm)", 35f, 45f),
    INDIA_VISA_OCI("India Visa / US / OCI", "51 × 51 mm (2 × 2 in)", 51f, 51f),
    INDIA_PAN_AADHAAR("PAN / Aadhaar / DL", "25 × 35 mm", 25f, 35f),
    INDIA_STAMP("Stamp Size", "20 × 25 mm", 20f, 25f),
    SCHENGEN_UK("UK / Schengen / EU", "35 × 45 mm", 35f, 45f),
    CUSTOM("Custom Size", "Enter custom mm", 35f, 45f)
}

enum class PassportSheetPaper(val label: String, val widthMm: Float, val heightMm: Float) {
    A4("A4 Sheet (210 × 297 mm)", 210f, 297f),
    PHOTO_4X6("4 × 6 Photo (102 × 152 mm)", 101.6f, 152.4f),
    PHOTO_5X7("5 × 7 Photo (127 × 178 mm)", 127f, 177.8f)
}

enum class PassportBgOption(val label: String, val colorInt: Int?) {
    ORIGINAL("Original", null),
    WHITE("Pure White", Color.WHITE),
    SKY_BLUE("Sky Blue", 0xFFD6ECFF.toInt()),
    ROYAL_BLUE("Studio Blue", 0xFF3B82F6.toInt()),
    LIGHT_GRAY("Light Gray", 0xFFECEFF4.toInt()),
    CREAM("Soft Cream", 0xFFFAF6EE.toInt())
}

data class PassportGridMetrics(
    val columns: Int,
    val rows: Int,
    val maxCapacity: Int,
    val photoWidthMm: Float,
    val photoHeightMm: Float
)

data class PassportSheetConfig(
    val preset: PassportPreset = PassportPreset.INDIA_PASSPORT,
    val customWidthMm: Float = 35f,
    val customHeightMm: Float = 45f,
    val sheetPaper: PassportSheetPaper = PassportSheetPaper.A4,
    val copyCount: Int = 8,
    val gapMm: Float = 4f,
    val marginMm: Float = 10f,
    val background: PassportBgOption = PassportBgOption.WHITE,
    val bgTolerance: Int = 38,
    val showCutGuides: Boolean = true,
    val showPhotoBorder: Boolean = true,
    val rotationDeg: Int = 0,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    // Interactive visual crop rect in 0f..1f coordinates (applied AFTER rotation)
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val useManualCrop: Boolean = false
) {
    val activeWidthMm: Float
        get() = if (preset == PassportPreset.CUSTOM) customWidthMm.coerceIn(15f, 100f) else preset.widthMm
    val activeHeightMm: Float
        get() = if (preset == PassportPreset.CUSTOM) customHeightMm.coerceIn(15f, 120f) else preset.heightMm
}

object PassportStudioEngine {

    fun calculateGridLayout(
        sheetWidthMm: Float,
        sheetHeightMm: Float,
        photoWidthMm: Float,
        photoHeightMm: Float,
        gapMm: Float = 4f,
        marginMm: Float = 10f
    ): PassportGridMetrics {
        val usableW = (sheetWidthMm - marginMm * 2f).coerceAtLeast(photoWidthMm)
        val usableH = (sheetHeightMm - marginMm * 2f).coerceAtLeast(photoHeightMm)
        val cols = floor((usableW + gapMm) / (photoWidthMm + gapMm)).toInt().coerceAtLeast(1)
        val rows = floor((usableH + gapMm) / (photoHeightMm + gapMm)).toInt().coerceAtLeast(1)
        return PassportGridMetrics(
            columns = cols,
            rows = rows,
            maxCapacity = cols * rows,
            photoWidthMm = photoWidthMm,
            photoHeightMm = photoHeightMm
        )
    }

    fun rotateBitmapIfNeeded(source: Bitmap, rotationDeg: Int): Bitmap {
        val norm = ((rotationDeg % 360) + 360) % 360
        if (norm == 0) return source
        val m = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
    }

    fun preparePassportTile(
        source: Bitmap,
        config: PassportSheetConfig
    ): Bitmap {
        val rotated = rotateBitmapIfNeeded(source, config.rotationDeg)
        val base = if (config.background.colorInt != null) {
            PhotoEditorEngine.replaceCornerSeededBackground(rotated, config.background.colorInt, config.bgTolerance)
        } else {
            rotated.copy(Bitmap.Config.ARGB_8888, false)
        }
        if (rotated !== source) rotated.recycle()

        val targetAspectRatio = config.activeWidthMm / config.activeHeightMm
        val cropRect = if (config.useManualCrop) {
            val l = (base.width * config.cropLeft.coerceIn(0f, 0.92f)).roundToInt()
            val t = (base.height * config.cropTop.coerceIn(0f, 0.92f)).roundToInt()
            val r = (base.width * config.cropRight.coerceIn(config.cropLeft + 0.06f, 1f)).roundToInt()
            val b = (base.height * config.cropBottom.coerceIn(config.cropTop + 0.06f, 1f)).roundToInt()
            Rect(
                l.coerceIn(0, base.width - 1),
                t.coerceIn(0, base.height - 1),
                r.coerceIn(l + 1, base.width),
                b.coerceIn(t + 1, base.height)
            )
        } else {
            val srcRatio = base.width.toFloat() / base.height.toFloat()
            if (srcRatio > targetAspectRatio) {
                val newW = (base.height * targetAspectRatio).roundToInt().coerceAtLeast(1)
                val left = (base.width - newW) / 2
                Rect(left, 0, left + newW, base.height)
            } else {
                val newH = (base.width / targetAspectRatio).roundToInt().coerceAtLeast(1)
                val top = ((base.height - newH) * 0.22f).roundToInt().coerceAtLeast(0)
                Rect(0, top, base.width, min(base.height, top + newH))
            }
        }

        val cropped = Bitmap.createBitmap(
            base,
            cropRect.left,
            cropRect.top,
            cropRect.width().coerceAtLeast(1),
            cropRect.height().coerceAtLeast(1)
        )
        if (cropped !== base) base.recycle()

        // Optional brightness/contrast studio polish
        if (abs(config.brightness) > 0.5f || abs(config.contrast - 1f) > 0.01f) {
            val c = config.contrast.coerceIn(0.6f, 1.8f)
            val b = config.brightness.coerceIn(-60f, 60f)
            val t = (-0.5f * c + 0.5f) * 255f + b
            val cm = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            val tuned = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
            }
            Canvas(tuned).drawBitmap(cropped, 0f, 0f, p)
            cropped.recycle()
            return tuned
        }
        return cropped
    }

    fun renderPassportSheet(
        source: Bitmap,
        config: PassportSheetConfig,
        dpi: Int = 150
    ): Bitmap {
        val pxPerMm = dpi / 25.4f
        val sheetW = (config.sheetPaper.widthMm * pxPerMm).roundToInt().coerceAtLeast(400)
        val sheetH = (config.sheetPaper.heightMm * pxPerMm).roundToInt().coerceAtLeast(600)

        val photoWmm = config.activeWidthMm
        val photoHmm = config.activeHeightMm
        val metrics = calculateGridLayout(
            sheetWidthMm = config.sheetPaper.widthMm,
            sheetHeightMm = config.sheetPaper.heightMm,
            photoWidthMm = photoWmm,
            photoHeightMm = photoHmm,
            gapMm = config.gapMm,
            marginMm = config.marginMm
        )

        val processedPortrait = preparePassportTile(source, config)

        val outSheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outSheet)
        canvas.drawColor(Color.WHITE)

        val tileW = photoWmm * pxPerMm
        val tileH = photoHmm * pxPerMm
        val gapPx = config.gapMm * pxPerMm

        val totalGridW = metrics.columns * tileW + (metrics.columns - 1) * gapPx
        val startX = ((sheetW - totalGridW) / 2f).coerceAtLeast(config.marginMm * pxPerMm)
        val startY = config.marginMm * pxPerMm

        val countToDraw = config.copyCount.coerceIn(1, metrics.maxCapacity)
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val thinBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1f, pxPerMm * 0.22f)
        }
        val cutGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1f, pxPerMm * 0.28f)
            pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        }

        for (i in 0 until countToDraw) {
            val col = i % metrics.columns
            val row = i / metrics.columns
            val left = startX + col * (tileW + gapPx)
            val top = startY + row * (tileH + gapPx)
            val destRect = RectF(left, top, left + tileW, top + tileH)
            canvas.drawBitmap(processedPortrait, null, destRect, photoPaint)
            if (config.showPhotoBorder) {
                canvas.drawRect(destRect, thinBorderPaint)
            }
            if (config.showCutGuides) {
                canvas.drawRect(destRect, cutGuidePaint)
            }
        }

        val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            textSize = (pxPerMm * 2.5f).coerceIn(14f, 26f)
        }
        canvas.drawText(
            "PRINT GO • ${config.preset.title} (${photoWmm.roundToInt()}×${photoHmm.roundToInt()}mm) • $countToDraw photos",
            startX,
            sheetH - (config.marginMm * pxPerMm * 0.45f),
            infoPaint
        )

        if (processedPortrait !== source) {
            processedPortrait.recycle()
        }
        return outSheet
    }
}
