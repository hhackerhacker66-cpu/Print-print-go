package com.example

import com.example.engine.pdf.PdfToolsEngine
import com.example.engine.printing.IppProtocolBuilder
import com.example.engine.qr.QrStudioEngine
import com.example.engine.studio.IdCardStudioEngine
import com.example.engine.studio.IdCardTemplate
import com.example.engine.studio.PassportPreset
import com.example.engine.studio.PassportStudioEngine
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintGoPureUnitTest {

    @Test
    fun verifyIppAndPjlPacketConstruction() {
        val header = IppProtocolBuilder.buildPrintJobHeader(
            printerUri = "ipp://192.168.1.40:631/ipp/print",
            jobName = "Invoice.pdf",
            copies = 2,
            grayscale = true
        )
        assertTrue(header.size > 40)
        assertEquals(2, header[0].toInt())
        assertEquals(0, header[1].toInt())
        assertEquals(0, header[2].toInt())
        assertEquals(2, header[3].toInt())
        assertEquals(3, header.last().toInt())

        val attrReq = IppProtocolBuilder.buildGetPrinterAttributesRequest("ipp://192.168.1.40:631/ipp/print")
        assertEquals(0x0B, attrReq[3].toInt())
        assertEquals(3, attrReq.last().toInt())

        assertTrue(IppProtocolBuilder.parseIppResponse(byteArrayOf(2, 0, 0, 0, 0, 0, 0, 1)).isSuccess)
        assertFalse(IppProtocolBuilder.parseIppResponse(byteArrayOf(2, 0, 5, 0, 0, 0, 0, 1)).isSuccess)

        val pjl = String(IppProtocolBuilder.buildPjlPdfPrefix("Report", 3, true))
        assertTrue(pjl.contains("SET COPIES=3"))
        assertTrue(pjl.contains("RENDERMODE=GRAYSCALE"))
        assertTrue(pjl.contains("ENTER LANGUAGE=PDF"))
    }

    @Test
    fun verifyPdfPageRangeParser() {
        assertEquals(listOf(0, 1, 2, 4, 7, 8, 9), PdfToolsEngine.parsePageSelection("1-3, 5, 8-10", 12))
        assertEquals(listOf(0, 1, 2, 3), PdfToolsEngine.parsePageSelection("", 4))
        assertEquals(listOf(0, 1), PdfToolsEngine.parsePageSelection("1-99", 2))
        assertEquals(listOf(2, 3, 4), PdfToolsEngine.parsePageSelection("5-3", 10))
    }

    @Test
    fun verifyIndianPassportAndIdCardAndQrGridLayouts() {
        val indiaA4 = PassportStudioEngine.calculateGridLayout(
            sheetWidthMm = 210f,
            sheetHeightMm = 297f,
            photoWidthMm = PassportPreset.INDIA_PASSPORT.widthMm,
            photoHeightMm = PassportPreset.INDIA_PASSPORT.heightMm
        )
        assertEquals(4, indiaA4.columns)
        assertEquals(5, indiaA4.rows)
        assertEquals(20, indiaA4.maxCapacity)

        val maxIdSide = IdCardStudioEngine.calculateMaxPairsOnA4(85.6f, 53.98f, IdCardTemplate.SIDE_BY_SIDE)
        assertEquals(4, maxIdSide)

        val maxQr = QrStudioEngine.calculateMaxQrOnA4(45f, hasCaption = true)
        assertTrue(maxQr >= 12)
    }

    @Test
    fun verifyZxingQrEncodeAndDecodeRoundTrip() {
        val payload = "PRINT GO • KOLETI MANIDEEP"
        val encHints = mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8")
        val decHints = mapOf(com.google.zxing.DecodeHintType.CHARACTER_SET to "UTF-8")
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 256, 256, encHints)
        val luminances = ByteArray(256 * 256) { idx ->
            val x = idx % 256
            val y = idx / 256
            if (matrix[x, y]) 0x00.toByte() else 0xFF.toByte()
        }
        val source = object : LuminanceSource(256, 256) {
            override fun getRow(y: Int, row: ByteArray?): ByteArray {
                val out = if (row == null || row.size < width) ByteArray(width) else row
                System.arraycopy(luminances, y * width, out, 0, width)
                return out
            }
            override fun getMatrix(): ByteArray = luminances
        }
        val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), decHints).text
        assertEquals(payload, decoded)
    }
}
