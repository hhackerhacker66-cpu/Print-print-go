package com.example.engine.printing

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Genuine ESC/POS GS v 0 monochrome raster encoder with Floyd-Steinberg dithering
 * for direct USB OTG and Wi-Fi port 9100 thermal receipt/label printers (58mm = 384px, 80mm = 576px).
 */
object EscPosRasterEncoder {

    fun encodeBitmapToEscPos(
        source: Bitmap,
        printerWidthPx: Int = 576,
        feedLines: Int = 4,
        cutPaper: Boolean = true
    ): ByteArray {
        val targetW = ((printerWidthPx / 8) * 8).coerceIn(384, 576)
        val scale = targetW.toFloat() / source.width.coerceAtLeast(1).toFloat()
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(8)

        val scaled = if (source.width != targetW || source.height != targetH) {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }

        val gray = FloatArray(targetW * targetH)
        val pixels = IntArray(targetW * targetH)
        scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (scaled !== source) scaled.recycle()

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a < 128) {
                gray[i] = 255f
            } else {
                gray[i] = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
            }
        }

        // Floyd-Steinberg error diffusion dithering
        val mono = BooleanArray(targetW * targetH)
        for (y in 0 until targetH) {
            for (x in 0 until targetW) {
                val idx = y * targetW + x
                val oldVal = gray[idx]
                val newVal = if (oldVal < 128f) 0f else 255f
                mono[idx] = newVal == 0f
                val err = oldVal - newVal
                if (x + 1 < targetW) gray[idx + 1] += err * 7f / 16f
                if (y + 1 < targetH) {
                    if (x > 0) gray[idx + targetW - 1] += err * 3f / 16f
                    gray[idx + targetW] += err * 5f / 16f
                    if (x + 1 < targetW) gray[idx + targetW + 1] += err * 1f / 16f
                }
            }
        }

        val out = ByteArrayOutputStream()
        // ESC @ (Initialize printer)
        out.write(byteArrayOf(0x1B, 0x40))

        val bytesPerRow = targetW / 8
        val sliceHeight = 256
        var yStart = 0
        while (yStart < targetH) {
            val h = minOf(sliceHeight, targetH - yStart)
            // GS v 0 m xL xH yL yH
            out.write(0x1D)
            out.write(0x76)
            out.write(0x30)
            out.write(0x00)
            out.write(bytesPerRow and 0xFF)
            out.write((bytesPerRow shr 8) and 0xFF)
            out.write(h and 0xFF)
            out.write((h shr 8) and 0xFF)

            for (row in 0 until h) {
                val y = yStart + row
                for (bx in 0 until bytesPerRow) {
                    var byteVal = 0
                    for (bit in 0 until 8) {
                        val x = bx * 8 + bit
                        if (mono[y * targetW + x]) {
                            byteVal = byteVal or (1 shl (7 - bit))
                        }
                    }
                    out.write(byteVal)
                }
            }
            yStart += h
        }

        // Feed paper
        out.write(byteArrayOf(0x1B, 0x64, feedLines.coerceIn(1, 10).toByte()))
        // Partial cut command (GS V 66 0)
        if (cutPaper) {
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        }
        return out.toByteArray()
    }
}
