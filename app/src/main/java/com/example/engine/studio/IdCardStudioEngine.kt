package com.example.engine.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.roundToInt

enum class IdCardPreset(
    val title: String,
    val subtitle: String,
    val widthMm: Float,
    val heightMm: Float
) {
    CR80_STANDARD("CR80 / Aadhaar / PAN / DL", "85.6 × 54 mm (ISO Standard)", 85.6f, 53.98f),
    VERTICAL_SMART("Vertical Smart ID", "54 × 85.6 mm", 53.98f, 85.6f),
    OFFICE_BADGE("Office / Student Badge", "90 × 60 mm", 90f, 60f),
    CUSTOM("Custom Dimensions", "Set width × height in mm", 85.6f, 54f)
}

enum class IdCardTemplate(val title: String, val subtitle: String) {
    SIDE_BY_SIDE("Side-by-Side Pair", "Front & Back beside each other for fold & laminate"),
    STACKED_VERTICAL("Top & Bottom Stack", "Front card above Back card"),
    EXECUTIVE_ROUNDED("Executive Border", "Rounded corners with crisp framing border"),
    MULTI_SHEET("Multi-Card A4 Sheet", "Repeat Front + Back pairs down the full A4 sheet")
}

data class IdCardConfig(
    val preset: IdCardPreset = IdCardPreset.CR80_STANDARD,
    val template: IdCardTemplate = IdCardTemplate.SIDE_BY_SIDE,
    val customWidthMm: Float = 85.6f,
    val customHeightMm: Float = 54f,
    val copiesOnSheet: Int = 1, // 1..4 pairs on A4
    val frontRotation: Int = 0,
    val backRotation: Int = 0,
    val frontCropInset: Float = 0f,
    val backCropInset: Float = 0f,
    val showCutGuides: Boolean = true,
    val roundedCorners: Boolean = true
) {
    val activeWidthMm: Float
        get() = if (preset == IdCardPreset.CUSTOM) customWidthMm.coerceIn(30f, 180f) else preset.widthMm
    val activeHeightMm: Float
        get() = if (preset == IdCardPreset.CUSTOM) customHeightMm.coerceIn(30f, 180f) else preset.heightMm
}

object IdCardStudioEngine {

    fun calculateMaxPairsOnA4(cardWidthMm: Float, cardHeightMm: Float, template: IdCardTemplate): Int {
        val marginMm = 12f
        val gapMm = 6f
        val usableH = 297f - marginMm * 2f
        return when (template) {
            IdCardTemplate.STACKED_VERTICAL -> {
                val pairH = cardHeightMm * 2 + gapMm
                (usableH / (pairH + gapMm)).toInt().coerceIn(1, 4)
            }
            else -> {
                (usableH / (cardHeightMm + gapMm)).toInt().coerceIn(1, 4)
            }
        }
    }

    fun renderIdCardSheet(
        frontBitmap: Bitmap?,
        backBitmap: Bitmap?,
        config: IdCardConfig,
        dpi: Int = 150
    ): Bitmap {
        val pxPerMm = dpi / 25.4f
        val sheetW = (210f * pxPerMm).roundToInt()
        val sheetH = (297f * pxPerMm).roundToInt()

        val out = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val cardW = config.activeWidthMm * pxPerMm
        val cardH = config.activeHeightMm * pxPerMm
        val gapPx = 6f * pxPerMm
        val marginPx = 14f * pxPerMm

        val preparedFront = frontBitmap?.let {
            prepareCardBitmap(it, config.frontRotation, config.frontCropInset, cardW / cardH)
        }
        val preparedBack = backBitmap?.let {
            prepareCardBitmap(it, config.backRotation, config.backCropInset, cardW / cardH)
        }

        val maxPairs = calculateMaxPairsOnA4(config.activeWidthMm, config.activeHeightMm, config.template)
        val pairCount = if (config.template == IdCardTemplate.MULTI_SHEET) {
            config.copiesOnSheet.coerceIn(1, maxPairs)
        } else {
            config.copiesOnSheet.coerceIn(1, maxPairs)
        }

        val cornerRadius = if (config.roundedCorners || config.template == IdCardTemplate.EXECUTIVE_ROUNDED) {
            3.2f * pxPerMm
        } else {
            0f
        }

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.2f, pxPerMm * 0.3f)
            pathEffect = DashPathEffect(floatArrayOf(8f, 5f), 0f)
        }
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            style = Paint.Style.STROKE
            strokeWidth = maxOf(2f, pxPerMm * 0.55f)
        }
        val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF1F5F9.toInt()
            style = Paint.Style.FILL
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            textSize = (pxPerMm * 3.2f).coerceIn(16f, 34f)
            textAlign = Paint.Align.CENTER
        }

        for (i in 0 until pairCount) {
            when (config.template) {
                IdCardTemplate.STACKED_VERTICAL -> {
                    val blockH = cardH * 2f + gapPx
                    val left = (sheetW - cardW) / 2f
                    val topFront = marginPx + i * (blockH + gapPx * 1.5f)
                    val topBack = topFront + cardH + gapPx
                    val frontRect = RectF(left, topFront, left + cardW, topFront + cardH)
                    val backRect = RectF(left, topBack, left + cardW, topBack + cardH)
                    drawCardSlot(canvas, preparedFront, frontRect, "FRONT SIDE", cornerRadius, config, placeholderPaint, labelPaint, guidePaint, framePaint)
                    drawCardSlot(canvas, preparedBack, backRect, "BACK SIDE", cornerRadius, config, placeholderPaint, labelPaint, guidePaint, framePaint)
                }
                else -> {
                    val totalRowW = cardW * 2f + gapPx
                    val scaleDown = if (totalRowW + marginPx > sheetW) {
                        (sheetW - marginPx * 2f - gapPx) / (cardW * 2f)
                    } else 1f
                    val drawW = cardW * scaleDown
                    val drawH = cardH * scaleDown
                    val startX = (sheetW - (drawW * 2f + gapPx)) / 2f
                    val top = marginPx + i * (drawH + gapPx * 1.6f)

                    val frontRect = RectF(startX, top, startX + drawW, top + drawH)
                    val backRect = RectF(startX + drawW + gapPx, top, startX + drawW * 2f + gapPx, top + drawH)
                    drawCardSlot(canvas, preparedFront, frontRect, "FRONT SIDE", cornerRadius, config, placeholderPaint, labelPaint, guidePaint, framePaint)
                    drawCardSlot(canvas, preparedBack, backRect, "BACK SIDE", cornerRadius, config, placeholderPaint, labelPaint, guidePaint, framePaint)

                    if (config.showCutGuides) {
                        val foldX = startX + drawW + gapPx / 2f
                        canvas.drawLine(foldX, top - 8f, foldX, top + drawH + 8f, guidePaint)
                    }
                }
            }
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = (pxPerMm * 2.5f).coerceIn(14f, 26f)
        }
        canvas.drawText(
            "PRINT GO ID Studio • ${config.preset.title} • ${config.activeWidthMm}×${config.activeHeightMm}mm • $pairCount pair(s)",
            marginPx,
            sheetH - marginPx * 0.5f,
            footerPaint
        )

        preparedFront?.recycle()
        preparedBack?.recycle()
        return out
    }

    private fun drawCardSlot(
        canvas: Canvas,
        bitmap: Bitmap?,
        rect: RectF,
        placeholderLabel: String,
        cornerRadius: Float,
        config: IdCardConfig,
        placeholderPaint: Paint,
        labelPaint: Paint,
        guidePaint: Paint,
        framePaint: Paint
    ) {
        if (bitmap != null) {
            val saveCount = canvas.save()
            if (cornerRadius > 0f) {
                val clipPath = Path().apply {
                    addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
                }
                canvas.clipPath(clipPath)
            }
            canvas.drawBitmap(
                bitmap,
                null,
                rect,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            canvas.restoreToCount(saveCount)
        } else {
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, placeholderPaint)
            canvas.drawText(placeholderLabel, rect.centerX(), rect.centerY() + 8f, labelPaint)
        }

        if (config.template == IdCardTemplate.EXECUTIVE_ROUNDED) {
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, framePaint)
        } else if (config.showCutGuides) {
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, guidePaint)
        }
    }

    private fun prepareCardBitmap(
        source: Bitmap,
        rotationDeg: Int,
        insetFraction: Float,
        targetAspectRatio: Float
    ): Bitmap {
        var current = if (rotationDeg % 360 != 0) {
            val m = Matrix().apply { postRotate(rotationDeg.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val inset = insetFraction.coerceIn(0f, 0.25f)
        if (inset > 0.005f) {
            val dx = (current.width * inset).roundToInt()
            val dy = (current.height * inset).roundToInt()
            val cw = (current.width - dx * 2).coerceAtLeast(16)
            val ch = (current.height - dy * 2).coerceAtLeast(16)
            val trimmed = Bitmap.createBitmap(current, dx, dy, cw, ch)
            if (trimmed !== current) current.recycle()
            current = trimmed
        }

        // Fit card aspect ratio via center crop
        val srcRatio = current.width.toFloat() / current.height.toFloat()
        val rect = if (srcRatio > targetAspectRatio) {
            val newW = (current.height * targetAspectRatio).roundToInt().coerceAtLeast(1)
            val left = (current.width - newW) / 2
            Rect(left, 0, left + newW, current.height)
        } else {
            val newH = (current.width / targetAspectRatio).roundToInt().coerceAtLeast(1)
            val top = (current.height - newH) / 2
            Rect(0, top, current.width, top + newH)
        }
        val out = Bitmap.createBitmap(
            current,
            rect.left,
            rect.top,
            rect.width().coerceAtLeast(1),
            rect.height().coerceAtLeast(1)
        )
        if (out !== current) current.recycle()
        return out
    }
}
