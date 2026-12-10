package com.example.engine.qr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

enum class QrPlacement(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right"),
    CENTER("Center")
}

data class QrSheetConfig(
    val qrSizeMm: Float = 45f,
    val copyCount: Int = 6,
    val caption: String = "",
    val showCutGuides: Boolean = true,
    val gapMm: Float = 8f,
    val marginMm: Float = 12f
)

/**
 * Offline QR Studio Engine powered by ZXing Core.
 * Supports scanning QR codes from images, generating crisp vector-sharp QR bitmaps,
 * resizing, creating multi-QR A4 sheets, and stamping QR codes onto images/documents.
 */
object QrStudioEngine {

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Result<Bitmap> = runCatching {
        require(content.isNotBlank()) { "QR content cannot be empty" }
        val safeSize = sizePx.coerceIn(128, 2048)
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, safeSize, safeSize, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                pixels[rowOffset + x] = if (matrix[x, y]) foregroundColor else backgroundColor
            }
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    fun scanQrFromBitmap(bitmap: Bitmap): Result<String> = runCatching {
        // Scale down overly large images for snappy decoding
        val maxDim = 1000
        val working = if (maxOf(bitmap.width, bitmap.height) > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).roundToInt().coerceAtLeast(1),
                (bitmap.height * ratio).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        try {
            val w = working.width
            val h = working.height
            val pixels = IntArray(w * h)
            working.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val hints = mapOf(
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.CHARACTER_SET to "UTF-8",
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
            )
            val result = MultiFormatReader().decode(binaryBitmap, hints)
            result.text
        } finally {
            if (working !== bitmap) working.recycle()
        }
    }

    fun calculateMaxQrOnA4(qrSizeMm: Float, hasCaption: Boolean, gapMm: Float = 8f, marginMm: Float = 12f): Int {
        val cellH = qrSizeMm + if (hasCaption) 9f else 0f
        val usableW = (210f - marginMm * 2f).coerceAtLeast(qrSizeMm)
        val usableH = (297f - marginMm * 2f).coerceAtLeast(cellH)
        val cols = floor((usableW + gapMm) / (qrSizeMm + gapMm)).toInt().coerceAtLeast(1)
        val rows = floor((usableH + gapMm) / (cellH + gapMm)).toInt().coerceAtLeast(1)
        return cols * rows
    }

    fun renderQrSheet(
        qrBitmap: Bitmap,
        config: QrSheetConfig,
        dpi: Int = 150
    ): Bitmap {
        val pxPerMm = dpi / 25.4f
        val sheetW = (210f * pxPerMm).roundToInt()
        val sheetH = (297f * pxPerMm).roundToInt()

        val out = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val qrMm = config.qrSizeMm.coerceIn(20f, 160f)
        val hasCaption = config.caption.isNotBlank()
        val captionExtraMm = if (hasCaption) 9f else 0f
        val cellW = qrMm * pxPerMm
        val cellH = (qrMm + captionExtraMm) * pxPerMm
        val gapPx = config.gapMm * pxPerMm
        val marginPx = config.marginMm * pxPerMm

        val usableW = (210f - config.marginMm * 2f).coerceAtLeast(qrMm)
        val usableH = (297f - config.marginMm * 2f).coerceAtLeast(qrMm + captionExtraMm)
        val cols = floor((usableW + config.gapMm) / (qrMm + config.gapMm)).toInt().coerceAtLeast(1)
        val rows = floor((usableH + config.gapMm) / (qrMm + captionExtraMm + config.gapMm)).toInt().coerceAtLeast(1)
        val maxCap = cols * rows
        val count = config.copyCount.coerceIn(1, maxCap)

        val gridW = cols * cellW + (cols - 1) * gapPx
        val startX = ((sheetW - gridW) / 2f).coerceAtLeast(marginPx)
        val startY = marginPx

        val qrPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1f, pxPerMm * 0.25f)
            pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = (pxPerMm * 3.5f).coerceIn(14f, 34f)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        for (i in 0 until count) {
            val col = i % cols
            val row = i / cols
            val left = startX + col * (cellW + gapPx)
            val top = startY + row * (cellH + gapPx)
            val cellRect = RectF(left, top, left + cellW, top + cellH)
            val qrRect = RectF(left + 4f, top + 4f, left + cellW - 4f, top + cellW - 4f)

            canvas.drawBitmap(qrBitmap, null, qrRect, qrPaint)
            if (hasCaption) {
                canvas.drawText(
                    config.caption.take(28),
                    cellRect.centerX(),
                    top + cellW + (captionExtraMm * pxPerMm * 0.68f),
                    textPaint
                )
            }
            if (config.showCutGuides) {
                canvas.drawRect(cellRect, cutPaint)
            }
        }

        return out
    }

    fun stampQrOnImage(
        documentBitmap: Bitmap,
        qrBitmap: Bitmap,
        placement: QrPlacement,
        sizeFraction: Float
    ): Bitmap {
        val out = documentBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val qrSide = min(out.width, out.height) * sizeFraction.coerceIn(0.10f, 0.45f)
        val pad = min(out.width, out.height) * 0.04f
        val rect = when (placement) {
            QrPlacement.TOP_LEFT -> RectF(pad, pad, pad + qrSide, pad + qrSide)
            QrPlacement.TOP_RIGHT -> RectF(out.width - pad - qrSide, pad, out.width - pad, pad + qrSide)
            QrPlacement.BOTTOM_LEFT -> RectF(pad, out.height - pad - qrSide, pad + qrSide, out.height - pad)
            QrPlacement.BOTTOM_RIGHT -> RectF(out.width - pad - qrSide, out.height - pad - qrSide, out.width - pad, out.height - pad)
            QrPlacement.CENTER -> RectF((out.width - qrSide) / 2f, (out.height - qrSide) / 2f, (out.width + qrSide) / 2f, (out.height + qrSide) / 2f)
        }
        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(rect.left - 8f, rect.top - 8f, rect.right + 8f, rect.bottom + 8f, bgPaint)
        canvas.drawBitmap(qrBitmap, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
