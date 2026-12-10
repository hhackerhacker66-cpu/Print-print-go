package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PrintGoDatabase
import com.example.data.db.PrintHistoryEntity
import com.example.data.db.PrintJobStatus
import com.example.data.db.PrinterConnectionType
import com.example.data.db.PrinterProtocol
import com.example.data.db.SavedPrinterEntity
import com.example.engine.pdf.PdfToolsEngine
import com.example.engine.printing.IppProtocolBuilder
import com.example.engine.qr.QrSheetConfig
import com.example.engine.qr.QrStudioEngine
import com.example.engine.studio.BackgroundEditMode
import com.example.engine.studio.CropAspectPreset
import com.example.engine.studio.IdCardConfig
import com.example.engine.studio.IdCardStudioEngine
import com.example.engine.studio.IdCardTemplate
import com.example.engine.studio.PassportPreset
import com.example.engine.studio.PassportSheetConfig
import com.example.engine.studio.PassportStudioEngine
import com.example.engine.studio.PhotoEditParams
import com.example.engine.studio.PhotoEditorEngine
import com.example.engine.studio.PhotoFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrintGoEnginesTest {

    @Test
    fun verifyBrandingResources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Print Go", context.getString(R.string.app_name))
        assertEquals("PRINT GO", context.getString(R.string.brand_title))
        assertEquals("KOLETI MANIDEEP", context.getString(R.string.developer_name))
        assertEquals("Made by KOLETI MANIDEEP", context.getString(R.string.footer_made_by))
    }

    @Test
    fun verifyIppAndPjlPacketBuilders() {
        val header = IppProtocolBuilder.buildPrintJobHeader(
            printerUri = "ipp://192.168.1.40:631/ipp/print",
            jobName = "Invoice.pdf",
            copies = 2,
            grayscale = true
        )
        assertTrue(header.size > 40)
        // IPP version 2.0
        assertEquals(2, header[0].toInt())
        assertEquals(0, header[1].toInt())
        // Print-Job op code 0x0002
        assertEquals(0, header[2].toInt())
        assertEquals(2, header[3].toInt())
        // End-of-attributes tag 0x03 at end
        assertEquals(3, header.last().toInt())

        val okResp = IppProtocolBuilder.parseIppResponse(byteArrayOf(2, 0, 0, 0, 0, 0, 0, 1))
        assertTrue(okResp.isSuccess)

        val errResp = IppProtocolBuilder.parseIppResponse(byteArrayOf(2, 0, 5, 0, 0, 0, 0, 1))
        assertFalse(errResp.isSuccess)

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
    }

    @Test
    fun verifyPassportAndIdCardLayoutMath() {
        // Indian Passport 35x45mm on A4 (210x297mm)
        val indiaA4 = PassportStudioEngine.calculateGridLayout(
            sheetWidthMm = 210f,
            sheetHeightMm = 297f,
            photoWidthMm = PassportPreset.INDIA_PASSPORT.widthMm,
            photoHeightMm = PassportPreset.INDIA_PASSPORT.heightMm
        )
        assertTrue(indiaA4.columns >= 4)
        assertTrue(indiaA4.rows >= 5)
        assertTrue(indiaA4.maxCapacity >= 20)

        val maxIdPairs = IdCardStudioEngine.calculateMaxPairsOnA4(85.6f, 53.98f, IdCardTemplate.SIDE_BY_SIDE)
        assertEquals(4, maxIdPairs)
    }

    @Test
    fun verifyQrEncodeDecodeAndSheetRender() {
        val payload = "upi://pay?pa=printgo@upi&pn=KOLETI%20MANIDEEP"
        val qrBitmap = QrStudioEngine.generateQrBitmap(payload, 360).getOrThrow()
        assertEquals(360, qrBitmap.width)

        val decoded = QrStudioEngine.scanQrFromBitmap(qrBitmap).getOrThrow()
        assertEquals(payload, decoded)

        val sheet = QrStudioEngine.renderQrSheet(
            qrBitmap = qrBitmap,
            config = QrSheetConfig(qrSizeMm = 45f, copyCount = 6, caption = "SCAN & PAY"),
            dpi = 100
        )
        assertTrue(sheet.width > 500)
        assertTrue(sheet.height > 800)
    }

    @Test
    fun verifyPhotoEditorPassportAndIdRendering() {
        val sample = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888)
        val c = Canvas(sample)
        c.drawColor(Color.LTGRAY)
        val paint = Paint().apply { color = Color.BLUE }
        c.drawCircle(120f, 160f, 60f, paint)

        val edited = PhotoEditorEngine.applyEdits(
            sample,
            PhotoEditParams(
                cropPreset = CropAspectPreset.SQUARE,
                rotation90Steps = 90,
                brightness = 15f,
                contrast = 1.15f,
                filter = PhotoFilter.VIVID,
                backgroundMode = BackgroundEditMode.REPLACE_EDGE,
                backgroundColor = Color.WHITE,
                resizeWidth = 200,
                resizeHeight = 200
            )
        )
        assertEquals(200, edited.width)
        assertEquals(200, edited.height)

        val passportSheet = PassportStudioEngine.renderPassportSheet(
            source = sample,
            config = PassportSheetConfig(preset = PassportPreset.INDIA_PASSPORT, copyCount = 8),
            dpi = 96
        )
        assertTrue(passportSheet.width > 500)

        val idSheet = IdCardStudioEngine.renderIdCardSheet(
            frontBitmap = sample,
            backBitmap = sample,
            config = IdCardConfig(copiesOnSheet = 2),
            dpi = 96
        )
        assertTrue(idSheet.height > idSheet.width)
    }

    @Test
    fun verifyLocalRoomPrinterAndHistoryPersistence() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PrintGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val printerDao = db.savedPrinterDao()
            val historyDao = db.printHistoryDao()

            printerDao.insertPrinter(
                SavedPrinterEntity(
                    name = "Office HP IPP",
                    connectionType = PrinterConnectionType.WIFI.name,
                    protocol = PrinterProtocol.IPP.name,
                    host = "192.168.1.55",
                    port = 631,
                    isDefault = true
                )
            )
            val saved = printerDao.observeAllPrinters().first()
            assertEquals(1, saved.size)
            assertEquals("Office HP IPP", saved.first().name)

            historyDao.insertHistory(
                PrintHistoryEntity(
                    documentName = "Passport_Sheet.pdf",
                    documentType = "Passport Photos",
                    printerName = "Office HP IPP",
                    pageCount = 1,
                    status = PrintJobStatus.COMPLETED.name
                )
            )
            val logs = historyDao.observeAllHistory().first()
            assertEquals(1, logs.size)
            assertEquals("Passport_Sheet.pdf", logs.first().documentName)
        } finally {
            db.close()
        }
    }
}
