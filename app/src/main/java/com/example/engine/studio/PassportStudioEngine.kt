package com.example.engine.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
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
    INDIA_VISA_OCI("India Visa / OCI", "51 × 51 mm (2 × 2 in)", 51f, 51f),
    INDIA_PAN_AADHAAR("PAN / Aadhaar / DL", "25 × 35 mm", 25f, 35f),
    INDIA_STAMP("Stamp Size", "20 × 25 mm", 20f, 25f),
    CUSTOM("Custom Size", "Enter custom mm", 35f, 45f)
}

enum class PassportSheetPaper(val label: String, val widthMm: Float, val heightMm: Float) {
    A4("A4 Sheet (210 × 297 mm)", 210f, 297f),
    PHOTO_4X6("4 × 6 Photo (102 × 152 mm)", 101.6f, 152.4f)
}

enum class PassportBgOption(val label: String, val colorInt: Int?) {
    ORIGINAL("Original", null),
    WHITE("Pure White", Color.WHITE),
    SKY_BLUE("Sky Blue", 0xFFD6ECFF.toInt()),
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
    val showCutGuides: Boolean = true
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

        // Prepare single passport tile (background replace + center aspect crop)
        val processedPortrait = preparePassportTile(
            source = source,
            targetAspectRatio = photoWmm / photoHmm,
            bgOption = config.background,
            bgTolerance = config.bgTolerance
        )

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
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1f, pxPerMm * 0.25f)
            pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        }

        for (i in 0 until countToDraw) {
            val col = i % metrics.columns
            val row = i / metrics.columns
            val left = startX + col * (tileW + gapPx)
            val top = startY + row * (tileH + gapPx)
            val destRect = RectF(left, top, left + tileW, top + tileH)
            canvas.drawBitmap(processedPortrait, null, destRect, photoPaint)
            if (config.showCutGuides) {
                canvas.drawRect(destRect, borderPaint)
            }
        }

        // Subtle footer info on sheet outside photo zone
        val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = (pxPerMm * 2.6f).coerceIn(14f, 28f)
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

    private fun preparePassportTile(
        source: Bitmap,
        targetAspectRatio: Float,
        bgOption: PassportBgOption,
        bgTolerance: Int
    ): Bitmap {
        val base = if (bgOption.colorInt != null) {
            PhotoEditorEngine.replaceCornerSeededBackground(source, bgOption.colorInt, bgTolerance)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val srcRatio = base.width.toFloat() / base.height.toFloat()
        val cropRect = if (srcRatio > targetAspectRatio) {
            val newW = (base.height * targetAspectRatio).roundToInt().coerceAtLeast(1)
            val left = (base.width - newW) / 2
            Rect(left, 0, left + newW, base.height)
        } else {
            val newH = (base.width / targetAspectRatio).roundToInt().coerceAtLeast(1)
            // Slightly bias upward for portraits so head stays centered
            val top = ((base.height - newH) * 0.25f).roundToInt().coerceAtLeast(0)
            Rect(0, top, base.width, min(base.height, top + newH))
        }
        val cropped = Bitmap.createBitmap(
            base,
            cropRect.left,
            cropRect.top,
            cropRect.width().coerceAtLeast(1),
            cropRect.height().coerceAtLeast(1)
        )
        if (cropped !== base) base.recycle()
        return cropped
    }
}
