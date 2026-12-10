package com.example.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.data.prefs.PaperSize
import com.example.engine.qr.QrPlacement
import com.example.engine.studio.BitmapIoHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

data class PdfFileInfo(
    val file: File,
    val displayName: String,
    val pageCount: Int,
    val sizeBytes: Long
)

/**
 * Native Android PDF Engine built on android.graphics.pdf.PdfRenderer & PdfDocument.
 * Supports Viewing, Merging, Splitting, Rotating, Image-to-PDF, Page Selection, QR Stamping, and Test Page generation.
 */
object PdfToolsEngine {

    /**
     * Parses a 1-based page selection expression like "1-3, 5, 8-10" into sorted 0-based page indices.
     * Blank input selects all pages.
     */
    fun parsePageSelection(spec: String, totalPages: Int): List<Int> {
        if (totalPages <= 0) return emptyList()
        val trimmed = spec.trim()
        if (trimmed.isEmpty() || trimmed.equals("all", ignoreCase = true)) {
            return (0 until totalPages).toList()
        }
        val selected = linkedSetOf<Int>()
        trimmed.split(",", ";").forEach { token ->
            val part = token.trim()
            if (part.isEmpty()) return@forEach
            if (part.contains("-")) {
                val bounds = part.split("-").mapNotNull { it.trim().toIntOrNull() }
                if (bounds.size == 2) {
                    val start = bounds[0].coerceIn(1, totalPages)
                    val end = bounds[1].coerceIn(1, totalPages)
                    val range = if (start <= end) start..end else end..start
                    for (p in range) selected.add(p - 1)
                }
            } else {
                part.toIntOrNull()?.let { p ->
                    if (p in 1..totalPages) selected.add(p - 1)
                }
            }
        }
        return selected.toList().sorted()
    }

    suspend fun copyUriToWorkingPdf(
        context: Context,
        uri: Uri
    ): Result<PdfFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(context, uri) ?: "Document_${System.currentTimeMillis()}.pdf"
            val dir = File(context.cacheDir, "print_cache").apply { mkdirs() }
            val safe = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(dir, "${System.currentTimeMillis()}_$safe")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Cannot read selected PDF file")

            val pageCount = countPages(dest)
            if (pageCount <= 0) error("Selected file is not a valid PDF document")
            PdfFileInfo(
                file = dest,
                displayName = displayName,
                pageCount = pageCount,
                sizeBytes = dest.length()
            )
        }
    }

    fun countPages(file: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        }.getOrDefault(0)
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int = 1080,
        rotationDeg: Int = 0
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val safeIdx = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                    renderer.openPage(safeIdx).use { page ->
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = targetWidthPx.coerceIn(240, 2200)
                        val h = (w * ratio).roundToInt().coerceIn(240, 3200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        if (rotationDeg % 360 != 0) {
                            val m = Matrix().apply { postRotate(rotationDeg.toFloat()) }
                            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                            if (rotated !== bmp) bmp.recycle()
                            rotated
                        } else {
                            bmp
                        }
                    }
                }
            }
        }
    }

    /**
     * Extracts selected pages and applies optional per-page rotation into a new PDF.
     * Used for Split PDF, Rotate PDF, and Selected Page Range printing.
     */
    suspend fun buildModifiedPdf(
        sourceFile: File,
        selectedPageIndices: List<Int>,
        rotationsByPage: Map<Int, Int> = emptyMap(),
        outputFile: File
    ): Result<PdfFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            require(selectedPageIndices.isNotEmpty()) { "Select at least one page" }
            val outDoc = PdfDocument()
            try {
                ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        selectedPageIndices.forEachIndexed { outIdx, srcIdx ->
                            if (srcIdx !in 0 until renderer.pageCount) return@forEachIndexed
                            renderer.openPage(srcIdx).use { srcPage ->
                                val rot = ((rotationsByPage[srcIdx] ?: 0) % 360 + 360) % 360
                                val renderW = (srcPage.width * 2).coerceIn(600, 1654)
                                val renderH = (srcPage.height * 2).coerceIn(600, 2339)
                                val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                                Canvas(bmp).drawColor(Color.WHITE)
                                srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val finalBmp = if (rot != 0) {
                                    val m = Matrix().apply { postRotate(rot.toFloat()) }
                                    val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                                    if (r !== bmp) bmp.recycle()
                                    r
                                } else bmp

                                val swapDims = rot == 90 || rot == 270
                                val pageW = if (swapDims) srcPage.height else srcPage.width
                                val pageH = if (swapDims) srcPage.width else srcPage.height

                                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, outIdx + 1).create()
                                val outPage = outDoc.startPage(pageInfo)
                                outPage.canvas.drawColor(Color.WHITE)
                                outPage.canvas.drawBitmap(
                                    finalBmp,
                                    null,
                                    RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                                )
                                outDoc.finishPage(outPage)
                                finalBmp.recycle()
                            }
                        }
                    }
                }
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { outDoc.writeTo(it) }
            } finally {
                outDoc.close()
            }
            PdfFileInfo(
                file = outputFile,
                displayName = outputFile.name,
                pageCount = countPages(outputFile),
                sizeBytes = outputFile.length()
            )
        }
    }

    suspend fun mergePdfs(
        sourceFiles: List<File>,
        outputFile: File
    ): Result<PdfFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFiles.size >= 2) { "Select at least 2 PDFs to merge" }
            val outDoc = PdfDocument()
            var outPageNum = 1
            try {
                sourceFiles.forEach { file ->
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            for (i in 0 until renderer.pageCount) {
                                renderer.openPage(i).use { srcPage ->
                                    val renderW = (srcPage.width * 2).coerceIn(600, 1654)
                                    val renderH = (srcPage.height * 2).coerceIn(600, 2339)
                                    val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                                    Canvas(bmp).drawColor(Color.WHITE)
                                    srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                    val pageInfo = PdfDocument.PageInfo.Builder(
                                        srcPage.width,
                                        srcPage.height,
                                        outPageNum++
                                    ).create()
                                    val outPage = outDoc.startPage(pageInfo)
                                    outPage.canvas.drawColor(Color.WHITE)
                                    outPage.canvas.drawBitmap(
                                        bmp,
                                        null,
                                        RectF(0f, 0f, srcPage.width.toFloat(), srcPage.height.toFloat()),
                                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                                    )
                                    outDoc.finishPage(outPage)
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                }
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { outDoc.writeTo(it) }
            } finally {
                outDoc.close()
            }
            PdfFileInfo(
                file = outputFile,
                displayName = outputFile.name,
                pageCount = countPages(outputFile),
                sizeBytes = outputFile.length()
            )
        }
    }

    suspend fun imagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        paperSize: PaperSize,
        outputFile: File
    ): Result<PdfFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageUris.isNotEmpty()) { "Select at least one image" }
            val outDoc = PdfDocument()
            val pageW = paperSize.widthPoints
            val pageH = paperSize.heightPoints
            val margin = 20f
            try {
                imageUris.forEachIndexed { idx, uri ->
                    val bmp = BitmapIoHelper.loadBitmapFromUri(context, uri, 1600).getOrThrow()
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                    val page = outDoc.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)

                    val availW = pageW - margin * 2
                    val availH = pageH - margin * 2
                    val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val left = (pageW - drawW) / 2f
                    val top = (pageH - drawH) / 2f

                    page.canvas.drawBitmap(
                        bmp,
                        null,
                        RectF(left, top, left + drawW, top + drawH),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    )
                    outDoc.finishPage(page)
                    bmp.recycle()
                }
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { outDoc.writeTo(it) }
            } finally {
                outDoc.close()
            }
            PdfFileInfo(
                file = outputFile,
                displayName = outputFile.name,
                pageCount = countPages(outputFile),
                sizeBytes = outputFile.length()
            )
        }
    }

    suspend fun stampQrOntoPdf(
        sourcePdf: File,
        qrBitmap: Bitmap,
        placement: QrPlacement,
        sizeFraction: Float,
        outputFile: File
    ): Result<PdfFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val outDoc = PdfDocument()
            try {
                ParcelFileDescriptor.open(sourcePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { srcPage ->
                                val renderW = (srcPage.width * 2).coerceIn(600, 1654)
                                val renderH = (srcPage.height * 2).coerceIn(600, 2339)
                                val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                                Canvas(bmp).drawColor(Color.WHITE)
                                srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val pageInfo = PdfDocument.PageInfo.Builder(
                                    srcPage.width,
                                    srcPage.height,
                                    i + 1
                                ).create()
                                val outPage = outDoc.startPage(pageInfo)
                                val canvas = outPage.canvas
                                canvas.drawColor(Color.WHITE)
                                canvas.drawBitmap(
                                    bmp,
                                    null,
                                    RectF(0f, 0f, srcPage.width.toFloat(), srcPage.height.toFloat()),
                                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                                )
                                bmp.recycle()

                                // Stamp QR on page 1 (or every page)
                                val qrSide = (minOf(srcPage.width, srcPage.height) * sizeFraction.coerceIn(0.10f, 0.45f))
                                val pad = 24f
                                val rect = when (placement) {
                                    QrPlacement.TOP_LEFT -> RectF(pad, pad, pad + qrSide, pad + qrSide)
                                    QrPlacement.TOP_RIGHT -> RectF(srcPage.width - pad - qrSide, pad, srcPage.width - pad, pad + qrSide)
                                    QrPlacement.BOTTOM_LEFT -> RectF(pad, srcPage.height - pad - qrSide, pad + qrSide, srcPage.height - pad)
                                    QrPlacement.BOTTOM_RIGHT -> RectF(srcPage.width - pad - qrSide, srcPage.height - pad - qrSide, srcPage.width - pad, srcPage.height - pad)
                                    QrPlacement.CENTER -> RectF((srcPage.width - qrSide) / 2f, (srcPage.height - qrSide) / 2f, (srcPage.width + qrSide) / 2f, (srcPage.height + qrSide) / 2f)
                                }
                                // Crisp white backing behind QR for reliable scannability
                                val bgPaint = Paint().apply { color = Color.WHITE }
                                canvas.drawRect(rect.left - 4f, rect.top - 4f, rect.right + 4f, rect.bottom + 4f, bgPaint)
                                canvas.drawBitmap(qrBitmap, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))

                                outDoc.finishPage(outPage)
                            }
                        }
                    }
                }
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { outDoc.writeTo(it) }
            } finally {
                outDoc.close()
            }
            PdfFileInfo(
                file = outputFile,
                displayName = outputFile.name,
                pageCount = countPages(outputFile),
                sizeBytes = outputFile.length()
            )
        }
    }

    /**
     * Generates a genuine printer calibration & color-alignment test page PDF
     * so users can test Wi-Fi / USB printer connectivity and nozzle/toner output immediately.
     */
    suspend fun generatePrinterTestPagePdf(
        context: Context,
        printerName: String
    ): Result<PdfFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val outFile = File(outDir, "PrintGo_TestPage_${System.currentTimeMillis()}.pdf")
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            c.drawColor(Color.WHITE)

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF0F172A.toInt()
                style = Paint.Style.FILL
            }
            c.drawRect(36f, 36f, 559f, 118f, headerPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 26f
                isFakeBoldText = true
            }
            c.drawText("PRINT GO • PRINTER DIAGNOSTIC TEST PAGE", 54f, 78f, titlePaint)

            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF93C5FD.toInt()
                textSize = 12f
            }
            c.drawText("Developer: KOLETI MANIDEEP  |  Target: $printerName", 54f, 102f, subPaint)

            // CMYK + RGB calibration swatches
            val colors = listOf(
                0xFF00AEEF.toInt() to "Cyan",
                0xFFEC008C.toInt() to "Magenta",
                0xFFFFF200.toInt() to "Yellow",
                0xFF111827.toInt() to "Black",
                0xFF2563EB.toInt() to "Blue",
                0xFF16A34A.toInt() to "Green"
            )
            val swatchPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF334155.toInt()
                textSize = 11f
            }
            colors.forEachIndexed { idx, (col, name) ->
                val left = 36f + idx * 87f
                swatchPaint.color = col
                c.drawRect(left, 150f, left + 75f, 210f, swatchPaint)
                c.drawText(name, left + 4f, 226f, labelPaint)
            }

            // Alignment grid lines
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF64748B.toInt()
                strokeWidth = 1f
            }
            for (y in 260..520 step 20) {
                c.drawLine(36f, y.toFloat(), 559f, y.toFloat(), linePaint)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF0F172A.toInt()
                textSize = 14f
            }
            c.drawText("Text Sharpness Verification: ABCDEFGHIJKLMNOPQRSTUVWXYZ 0123456789", 36f, 565f, bodyPaint)
            bodyPaint.textSize = 11f
            c.drawText("Protocols Supported: IPP 2.0 (631), Raw TCP JetDirect (9100), USB OTG Class 7, Android Print Spooler", 36f, 592f, bodyPaint)
            c.drawText("Paper Standard: ISO A4 (210 × 297 mm) • Offline Native Engine • Zero Cloud Dependency", 36f, 612f, bodyPaint)

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF64748B.toInt()
                textSize = 11f
            }
            c.drawText("PRINT GO — Made by KOLETI MANIDEEP", 36f, 800f, footerPaint)

            doc.finishPage(page)
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            PdfFileInfo(
                file = outFile,
                displayName = outFile.name,
                pageCount = 1,
                sizeBytes = outFile.length()
            )
        }
    }

    suspend fun textToPdf(
        context: Context,
        title: String,
        bodyText: String,
        paperSize: PaperSize
    ): Result<PdfFileInfo> = withContext(Dispatchers.IO) {
        runCatching {
            require(title.isNotBlank() || bodyText.isNotBlank()) { "Enter document title or text to print" }
            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val safeName = title.ifBlank { "QuickDoc" }.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(36)
            val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.pdf")

            val pageW = paperSize.widthPoints
            val pageH = paperSize.heightPoints
            val margin = 42f
            val maxLineWidth = pageW - margin * 2

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 18f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1E293B.toInt()
                textSize = 12.5f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF64748B.toInt()
                textSize = 9.5f
            }

            // Word-wrap all paragraphs cleanly
            val wrappedLines = mutableListOf<String>()
            bodyText.replace("\r\n", "\n").split("\n").forEach { paragraph ->
                if (paragraph.isBlank()) {
                    wrappedLines.add("")
                } else {
                    val words = paragraph.split(Regex("\\s+"))
                    var current = ""
                    for (word in words) {
                        val candidate = if (current.isEmpty()) word else "$current $word"
                        if (bodyPaint.measureText(candidate) <= maxLineWidth) {
                            current = candidate
                        } else {
                            if (current.isNotEmpty()) wrappedLines.add(current)
                            current = word
                        }
                    }
                    if (current.isNotEmpty()) wrappedLines.add(current)
                }
            }

            val doc = PdfDocument()
            try {
                var lineIdx = 0
                var pageNum = 1
                val lineHeight = 18f
                do {
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                    val page = doc.startPage(pageInfo)
                    val c = page.canvas
                    c.drawColor(Color.WHITE)

                    var y = margin + 16f
                    if (pageNum == 1 && title.isNotBlank()) {
                        c.drawText(title.take(65), margin, y, titlePaint)
                        y += 14f
                        c.drawLine(margin, y, pageW - margin, y, footerPaint)
                        y += 22f
                    }

                    val bottomLimit = pageH - margin - 18f
                    while (lineIdx < wrappedLines.size && y <= bottomLimit) {
                        c.drawText(wrappedLines[lineIdx], margin, y, bodyPaint)
                        y += lineHeight
                        lineIdx++
                    }

                    c.drawText(
                        "PRINT GO • Page $pageNum • Made by KOLETI MANIDEEP",
                        margin,
                        pageH - 22f,
                        footerPaint
                    )
                    doc.finishPage(page)
                    pageNum++
                } while (lineIdx < wrappedLines.size)

                FileOutputStream(outFile).use { doc.writeTo(it) }
            } finally {
                doc.close()
            }

            PdfFileInfo(
                file = outFile,
                displayName = outFile.name,
                pageCount = countPages(outFile).coerceAtLeast(1),
                sizeBytes = outFile.length()
            )
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
