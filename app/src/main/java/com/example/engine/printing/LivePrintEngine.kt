package com.example.engine.printing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.data.db.PrintHistoryEntity
import com.example.data.db.PrintJobStatus
import com.example.data.db.PrinterConnectionType
import com.example.data.db.PrinterProtocol
import com.example.data.db.SavedPrinterEntity
import com.example.data.prefs.ColorMode
import com.example.data.prefs.PrintSettings
import com.example.data.repository.PrintGoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

enum class LivePrintPhase {
    IDLE,
    PREPARING,
    CONNECTING,
    PRINTING,
    PAUSED,
    COMPLETED,
    ERROR,
    CANCELLED
}

data class LivePrintState(
    val isVisible: Boolean = false,
    val phase: LivePrintPhase = LivePrintPhase.IDLE,
    val jobName: String = "",
    val documentType: String = "Document",
    val printerName: String = "",
    val printerEndpoint: String = "",
    val transportLabel: String = "DIRECT PRINT",
    val progressPercent: Int = 0,
    val currentPage: Int = 0,
    val totalPages: Int = 1,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val filePath: String = ""
)

data class QueuedDirectPrintJob(
    val jobName: String,
    val documentType: String,
    val pdfFile: File,
    val pageCount: Int,
    val settings: PrintSettings,
    val useThermalEscPos: Boolean = false
)

data class PendingPrintRequest(
    val jobName: String,
    val documentType: String,
    val pdfFile: File,
    val pageCount: Int,
    val printer: SavedPrinterEntity,
    val settings: PrintSettings,
    val useThermalEscPos: Boolean = false
)

/**
 * 100% Direct-to-Printer Live Printing Engine (Zero Third-Party / External Print App Redirects):
 * - Direct Wi-Fi IPP 2.0 (port 631) with automatic path probing (/ipp/print, /ipp/printer, /ipp, /)
 *   and automatic multi-page JPEG compatibility for consumer inkjets.
 * - Direct Wi-Fi Raw TCP 9100 (JetDirect / PJL-PDF) and Thermal ESC/POS raster streams.
 * - Direct USB OTG (Class 7 printer interface & bulk OUT transfer) for PJL/PDF and ESC/POS.
 * - If no physical Wi-Fi/USB printer is paired yet, opens PRINT GO's built-in Direct Printer
 *   Connect Picker so the job dispatches directly to the chosen printer without leaving the app.
 */
class LivePrintEngine(
    private val context: Context,
    private val repository: PrintGoRepository,
    private val usbPrinterManager: UsbPrinterManager,
    private val notificationHelper: PrintNotificationHelper,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(LivePrintState())
    val state: StateFlow<LivePrintState> = _state.asStateFlow()

    private val _queuedJobForPicker = MutableStateFlow<QueuedDirectPrintJob?>(null)
    val queuedJobForPicker: StateFlow<QueuedDirectPrintJob?> = _queuedJobForPicker.asStateFlow()

    @Volatile
    private var paused: Boolean = false

    @Volatile
    private var cancelled: Boolean = false

    private var activeJob: Job? = null
    private var lastRequest: PendingPrintRequest? = null

    fun startBitmapPrintJob(
        bitmap: Bitmap,
        jobName: String,
        documentType: String,
        printer: SavedPrinterEntity?,
        settings: PrintSettings,
        useThermalEscPos: Boolean = false
    ) {
        scope.launch {
            val directPrinter = printer?.takeIf { it.typeEnum != PrinterConnectionType.SYSTEM }
            _state.value = LivePrintState(
                isVisible = directPrinter != null,
                phase = LivePrintPhase.PREPARING,
                jobName = jobName,
                documentType = documentType,
                printerName = directPrinter?.name ?: "Select Direct Printer",
                printerEndpoint = directPrinter?.endpointSummary ?: "Wi-Fi IPP / Raw TCP / USB OTG",
                transportLabel = directPrinter?.let { transportBadgeFor(it, useThermalEscPos) } ?: "DIRECT PRINT",
                progressPercent = 8,
                currentPage = 1,
                totalPages = 1,
                statusMessage = "Preparing print-ready page (${settings.paperSize.label})..."
            )
            val pdfResult = withContext(Dispatchers.IO) {
                renderBitmapToPdf(bitmap, jobName, settings)
            }
            pdfResult.fold(
                onSuccess = { pdfFile ->
                    if (directPrinter == null) {
                        _state.update { it.copy(isVisible = false, phase = LivePrintPhase.IDLE) }
                        _queuedJobForPicker.value = QueuedDirectPrintJob(
                            jobName = jobName,
                            documentType = documentType,
                            pdfFile = pdfFile,
                            pageCount = 1,
                            settings = settings,
                            useThermalEscPos = useThermalEscPos
                        )
                    } else {
                        executePrintRequest(
                            PendingPrintRequest(
                                jobName = jobName,
                                documentType = documentType,
                                pdfFile = pdfFile,
                                pageCount = 1,
                                printer = directPrinter,
                                settings = settings,
                                useThermalEscPos = useThermalEscPos
                            )
                        )
                    }
                },
                onFailure = { ex ->
                    markFailed(
                        jobName = jobName,
                        documentType = documentType,
                        printerName = directPrinter?.name ?: "Direct Printer",
                        pageCount = 1,
                        filePath = "",
                        error = ex.localizedMessage ?: "Failed to prepare printable page"
                    )
                }
            )
        }
    }

    fun startPdfPrintJob(
        pdfFile: File,
        jobName: String,
        documentType: String,
        printer: SavedPrinterEntity?,
        settings: PrintSettings,
        knownPageCount: Int? = null,
        useThermalEscPos: Boolean = false
    ) {
        scope.launch {
            val directPrinter = printer?.takeIf { it.typeEnum != PrinterConnectionType.SYSTEM }
            val pageCount = knownPageCount ?: withContext(Dispatchers.IO) {
                countPdfPages(pdfFile)
            }.coerceAtLeast(1)

            if (directPrinter == null) {
                _state.update { it.copy(isVisible = false, phase = LivePrintPhase.IDLE) }
                _queuedJobForPicker.value = QueuedDirectPrintJob(
                    jobName = jobName,
                    documentType = documentType,
                    pdfFile = pdfFile,
                    pageCount = pageCount,
                    settings = settings,
                    useThermalEscPos = useThermalEscPos
                )
            } else {
                executePrintRequest(
                    PendingPrintRequest(
                        jobName = jobName,
                        documentType = documentType,
                        pdfFile = pdfFile,
                        pageCount = pageCount,
                        printer = directPrinter,
                        settings = settings,
                        useThermalEscPos = useThermalEscPos
                    )
                )
            }
        }
    }

    fun dispatchQueuedJobToPrinter(
        printer: SavedPrinterEntity,
        thermalOverride: Boolean? = null
    ) {
        val queued = _queuedJobForPicker.value ?: return
        if (printer.typeEnum == PrinterConnectionType.SYSTEM) return
        _queuedJobForPicker.value = null
        executePrintRequest(
            PendingPrintRequest(
                jobName = queued.jobName,
                documentType = queued.documentType,
                pdfFile = queued.pdfFile,
                pageCount = queued.pageCount,
                printer = printer,
                settings = queued.settings,
                useThermalEscPos = thermalOverride ?: queued.useThermalEscPos
            )
        )
    }

    fun dismissQueuedPicker() {
        _queuedJobForPicker.value = null
    }

    fun reopenPickerForLastJob() {
        val req = lastRequest ?: return
        _state.update { it.copy(isVisible = false) }
        _queuedJobForPicker.value = QueuedDirectPrintJob(
            jobName = req.jobName,
            documentType = req.documentType,
            pdfFile = req.pdfFile,
            pageCount = req.pageCount,
            settings = req.settings,
            useThermalEscPos = req.useThermalEscPos
        )
    }

    fun pause() {
        if (_state.value.phase == LivePrintPhase.PRINTING || _state.value.phase == LivePrintPhase.CONNECTING) {
            paused = true
            _state.update {
                it.copy(
                    phase = LivePrintPhase.PAUSED,
                    statusMessage = "Printing paused at ${it.progressPercent}%"
                )
            }
        }
    }

    fun resume() {
        if (_state.value.phase == LivePrintPhase.PAUSED) {
            paused = false
            _state.update {
                it.copy(
                    phase = LivePrintPhase.PRINTING,
                    statusMessage = "Resuming direct stream to ${it.printerName}..."
                )
            }
        }
    }

    fun cancel() {
        cancelled = true
        paused = false
        activeJob?.cancel()
        val current = _state.value
        if (current.phase != LivePrintPhase.COMPLETED && current.phase != LivePrintPhase.IDLE) {
            _state.update {
                it.copy(
                    phase = LivePrintPhase.CANCELLED,
                    statusMessage = "Print job cancelled by user",
                    errorMessage = null
                )
            }
            scope.launch {
                repository.recordPrintJob(
                    PrintHistoryEntity(
                        documentName = current.jobName,
                        documentType = current.documentType,
                        printerName = current.printerName,
                        pageCount = current.totalPages,
                        status = PrintJobStatus.CANCELLED.name,
                        statusDetail = "Cancelled at ${current.progressPercent}%",
                        filePath = current.filePath
                    )
                )
            }
        }
    }

    fun retry() {
        val req = lastRequest ?: return
        executePrintRequest(req)
    }

    fun dismiss() {
        _state.update { it.copy(isVisible = false) }
    }

    private fun executePrintRequest(request: PendingPrintRequest) {
        activeJob?.cancel()
        lastRequest = request
        paused = false
        cancelled = false

        activeJob = scope.launch {
            val totalPages = request.pageCount.coerceAtLeast(1)
            val badge = transportBadgeFor(request.printer, request.useThermalEscPos)

            _state.value = LivePrintState(
                isVisible = true,
                phase = LivePrintPhase.CONNECTING,
                jobName = request.jobName,
                documentType = request.documentType,
                printerName = request.printer.name,
                printerEndpoint = request.printer.endpointSummary,
                transportLabel = badge,
                progressPercent = 10,
                currentPage = 1,
                totalPages = totalPages,
                statusMessage = "Connecting directly to ${request.printer.name}...",
                errorMessage = null,
                filePath = request.pdfFile.absolutePath
            )

            try {
                when (request.printer.typeEnum) {
                    PrinterConnectionType.WIFI -> dispatchWifiPrint(request)
                    PrinterConnectionType.USB -> dispatchUsbPrint(request)
                    PrinterConnectionType.SYSTEM -> {
                        _state.update { it.copy(isVisible = false, phase = LivePrintPhase.IDLE) }
                        _queuedJobForPicker.value = QueuedDirectPrintJob(
                            jobName = request.jobName,
                            documentType = request.documentType,
                            pdfFile = request.pdfFile,
                            pageCount = totalPages,
                            settings = request.settings,
                            useThermalEscPos = request.useThermalEscPos
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                markFailed(
                    jobName = request.jobName,
                    documentType = request.documentType,
                    printerName = request.printer.name,
                    pageCount = totalPages,
                    filePath = request.pdfFile.absolutePath,
                    error = ex.localizedMessage ?: "Direct printer communication failed"
                )
            }
        }
    }

    private suspend fun dispatchWifiPrint(request: PendingPrintRequest) {
        val pdfBytes = withContext(Dispatchers.IO) { request.pdfFile.readBytes() }
        val printer = request.printer
        val isGrayscale = request.settings.colorMode == ColorMode.BLACK_AND_WHITE

        _state.update {
            it.copy(
                phase = LivePrintPhase.PRINTING,
                progressPercent = 15,
                statusMessage = "Streaming directly via ${printer.protocolEnum.label} to ${printer.host}:${printer.port}..."
            )
        }

        val result = withContext(Dispatchers.IO) {
            if (printer.protocolEnum == PrinterProtocol.IPP && !request.useThermalEscPos) {
                streamViaIppWithAutoFallback(
                    host = printer.host,
                    port = printer.port,
                    ippPath = printer.ippPath,
                    pdfFile = request.pdfFile,
                    jobName = request.jobName,
                    pdfBytes = pdfBytes,
                    copies = request.settings.copies,
                    grayscale = isGrayscale,
                    totalPages = request.pageCount
                )
            } else {
                val payload = if (request.useThermalEscPos) {
                    renderPdfToEscPosBytes(request.pdfFile)
                } else {
                    IppProtocolBuilder.buildPjlPdfPrefix(request.jobName, request.settings.copies, isGrayscale) +
                        pdfBytes +
                        IppProtocolBuilder.buildPjlSuffix()
                }
                streamViaRawSocket(
                    host = printer.host,
                    port = printer.port,
                    payload = payload,
                    totalPages = request.pageCount
                )
            }
        }

        result.fold(
            onSuccess = { detail ->
                if (printer.id > 0) repository.updatePrinterStatus(printer.id, "Online • Last job OK")
                markCompleted(request, detail)
            },
            onFailure = { ex ->
                if (!cancelled) {
                    if (printer.id > 0) repository.updatePrinterStatus(printer.id, "Unreachable")
                    markFailed(
                        request.jobName,
                        request.documentType,
                        printer.name,
                        request.pageCount,
                        request.pdfFile.absolutePath,
                        ex.localizedMessage
                            ?: "Could not reach Wi-Fi printer at ${printer.host}:${printer.port}. Verify both phone and printer are on the same Wi-Fi network."
                    )
                }
            }
        )
    }

    private suspend fun dispatchUsbPrint(request: PendingPrintRequest) {
        val printer = request.printer
        val isGrayscale = request.settings.colorMode == ColorMode.BLACK_AND_WHITE

        _state.update {
            it.copy(
                phase = LivePrintPhase.PRINTING,
                progressPercent = 18,
                statusMessage = "Encoding direct USB OTG print stream..."
            )
        }

        val payload = withContext(Dispatchers.IO) {
            if (request.useThermalEscPos) {
                renderPdfToEscPosBytes(request.pdfFile)
            } else {
                val pdfBytes = request.pdfFile.readBytes()
                IppProtocolBuilder.buildPjlPdfPrefix(request.jobName, request.settings.copies, isGrayscale) +
                    pdfBytes +
                    IppProtocolBuilder.buildPjlSuffix()
            }
        }

        val result = usbPrinterManager.sendBytesToUsbPrinter(
            vendorId = printer.usbVendorId,
            productId = printer.usbProductId,
            payload = payload,
            isPaused = { paused },
            isCancelled = { cancelled },
            onProgress = { fraction ->
                updateTransmissionProgress(fraction, request.pageCount, "Direct USB OTG")
            }
        )

        result.fold(
            onSuccess = {
                if (printer.id > 0) repository.updatePrinterStatus(printer.id, "USB Ready • Last job OK")
                markCompleted(request, "Sent directly via USB OTG cable")
            },
            onFailure = { ex ->
                if (!cancelled) {
                    markFailed(
                        request.jobName,
                        request.documentType,
                        printer.name,
                        request.pageCount,
                        request.pdfFile.absolutePath,
                        ex.localizedMessage ?: "USB OTG printer transfer failed. Re-seat OTG cable and approve USB permission."
                    )
                }
            }
        )
    }

    private suspend fun streamViaIppWithAutoFallback(
        host: String,
        port: Int,
        ippPath: String,
        pdfFile: File,
        jobName: String,
        pdfBytes: ByteArray,
        copies: Int,
        grayscale: Boolean,
        totalPages: Int
    ): Result<String> {
        val paths = listOf(ippPath, "/ipp/print", "/ipp/printer", "/ipp", "/")
            .map { if (it.startsWith("/")) it else "/$it" }
            .distinct()

        var lastError: Throwable = IllegalStateException("No reachable IPP endpoint at $host:$port")
        for (path in paths) {
            val attempt = sendSingleIppJob(
                host = host,
                port = port,
                path = path,
                jobName = jobName,
                documentFormat = "application/pdf",
                documentBytes = pdfBytes,
                copies = copies,
                grayscale = grayscale,
                totalPages = totalPages
            )
            if (attempt.isSuccess) return attempt

            val errMsg = attempt.exceptionOrNull()?.message.orEmpty()
            // If printer rejects PDF format (0x040A), automatically rasterize all pages to JPEG & send via IPP
            if (errMsg.contains("0x40a", ignoreCase = true) || errMsg.contains("Format unsupported", ignoreCase = true)) {
                val jpegPages = renderAllPdfPagesToJpegs(pdfFile, grayscale)
                if (jpegPages.isNotEmpty()) {
                    var allPagesOk = true
                    var lastPageResult: Result<String> = Result.failure(lastError)
                    for ((idx, pageBytes) in jpegPages.withIndex()) {
                        if (cancelled) return Result.failure(IllegalStateException("Cancelled by user"))
                        val pageTitle = if (jpegPages.size == 1) "$jobName (JPEG)" else "$jobName (Page ${idx + 1}/${jpegPages.size})"
                        lastPageResult = sendSingleIppJob(
                            host = host,
                            port = port,
                            path = path,
                            jobName = pageTitle,
                            documentFormat = "image/jpeg",
                            documentBytes = pageBytes,
                            copies = copies,
                            grayscale = grayscale,
                            totalPages = jpegPages.size
                        )
                        if (lastPageResult.isFailure) {
                            allPagesOk = false
                            break
                        }
                    }
                    if (allPagesOk) {
                        return Result.success("Printed ${jpegPages.size} page(s) directly via Wi-Fi IPP JPEG ($path)")
                    }
                }
            }
            lastError = attempt.exceptionOrNull() ?: lastError
            if (!errMsg.contains("HTTP 404") && !errMsg.contains("HTTP 405")) {
                break
            }
        }
        return Result.failure(lastError)
    }

    private suspend fun sendSingleIppJob(
        host: String,
        port: Int,
        path: String,
        jobName: String,
        documentFormat: String,
        documentBytes: ByteArray,
        copies: Int,
        grayscale: Boolean,
        totalPages: Int
    ): Result<String> = runCatching {
        val header = IppProtocolBuilder.buildPrintJobHeader(
            printerUri = "ipp://$host:$port$path",
            jobName = jobName,
            documentFormat = documentFormat,
            copies = copies,
            grayscale = grayscale
        )
        val combined = ByteArray(header.size + documentBytes.size)
        System.arraycopy(header, 0, combined, 0, header.size)
        System.arraycopy(documentBytes, 0, combined, header.size, documentBytes.size)

        val url = URL("http://$host:$port$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5000
            readTimeout = 12000
            doOutput = true
            setFixedLengthStreamingMode(combined.size)
            setRequestProperty("Content-Type", "application/ipp")
        }
        try {
            BufferedOutputStream(conn.outputStream).use { out ->
                val chunk = 8192
                var offset = 0
                while (offset < combined.size) {
                    while (paused && !cancelled) delay(120)
                    if (cancelled) error("Cancelled by user")
                    val len = minOf(chunk, combined.size - offset)
                    out.write(combined, offset, len)
                    offset += len
                    updateTransmissionProgress(offset.toFloat() / combined.size, totalPages, "Direct IPP 2.0")
                }
                out.flush()
            }
            val code = conn.responseCode
            val responseBytes = if (code in 200..299) {
                conn.inputStream.use { it.readBytes() }
            } else {
                ByteArray(0)
            }
            if (code !in 200..299) {
                error("IPP printer returned HTTP $code at $path")
            }
            val parsed = IppProtocolBuilder.parseIppResponse(responseBytes)
            if (!parsed.isSuccess) {
                error(parsed.statusLabel)
            }
            "Sent directly to Wi-Fi printer at $path (${parsed.statusLabel})"
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun streamViaRawSocket(
        host: String,
        port: Int,
        payload: ByteArray,
        totalPages: Int
    ): Result<String> = runCatching {
        Socket().use { socket ->
            socket.soTimeout = 10000
            socket.connect(InetSocketAddress(host, port), 4500)
            BufferedOutputStream(socket.getOutputStream()).use { out ->
                val chunk = 8192
                var offset = 0
                while (offset < payload.size) {
                    while (paused && !cancelled) delay(120)
                    if (cancelled) error("Cancelled by user")
                    val len = minOf(chunk, payload.size - offset)
                    out.write(payload, offset, len)
                    offset += len
                    updateTransmissionProgress(offset.toFloat() / payload.size, totalPages, "Direct TCP $port")
                }
                out.flush()
            }
        }
        "Streamed ${payload.size / 1024} KB directly to $host:$port"
    }

    private fun renderAllPdfPagesToJpegs(pdfFile: File, grayscale: Boolean): List<ByteArray> {
        return runCatching {
            val pages = mutableListOf<ByteArray>()
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val bmp = Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val finalBmp = if (grayscale) {
                                val g = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                                val p = Paint().apply {
                                    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                                }
                                Canvas(g).drawBitmap(bmp, 0f, 0f, p)
                                bmp.recycle()
                                g
                            } else bmp
                            val baos = ByteArrayOutputStream()
                            finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, baos)
                            finalBmp.recycle()
                            pages.add(baos.toByteArray())
                        }
                    }
                }
            }
            pages
        }.getOrDefault(emptyList())
    }

    private fun renderPdfToEscPosBytes(pdfFile: File): ByteArray {
        val baos = ByteArrayOutputStream()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = 576
                        val h = (w * ratio).toInt().coerceIn(64, 2400)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val esc = EscPosRasterEncoder.encodeBitmapToEscPos(
                            source = bmp,
                            printerWidthPx = 576,
                            cutPaper = (i == renderer.pageCount - 1)
                        )
                        bmp.recycle()
                        baos.write(esc)
                    }
                }
            }
        }
        return baos.toByteArray()
    }

    private fun updateTransmissionProgress(fraction: Float, totalPages: Int, transport: String) {
        val pct = (15 + (fraction.coerceIn(0f, 1f) * 80)).toInt().coerceIn(15, 95)
        val currentPage = ((fraction * totalPages).toInt() + 1).coerceIn(1, totalPages)
        _state.update {
            if (it.phase == LivePrintPhase.PAUSED || it.phase == LivePrintPhase.CANCELLED) it
            else it.copy(
                phase = LivePrintPhase.PRINTING,
                progressPercent = pct,
                currentPage = currentPage,
                statusMessage = "Sending page $currentPage of $totalPages via $transport ($pct%)"
            )
        }
    }

    private suspend fun markCompleted(request: PendingPrintRequest, detail: String) {
        _state.update {
            it.copy(
                isVisible = true,
                phase = LivePrintPhase.COMPLETED,
                progressPercent = 100,
                currentPage = request.pageCount,
                totalPages = request.pageCount,
                printerName = request.printer.name,
                statusMessage = detail,
                errorMessage = null
            )
        }
        repository.recordPrintJob(
            PrintHistoryEntity(
                documentName = request.jobName,
                documentType = request.documentType,
                printerName = request.printer.name,
                pageCount = request.pageCount,
                status = PrintJobStatus.COMPLETED.name,
                statusDetail = detail,
                filePath = request.pdfFile.absolutePath
            )
        )
        notificationHelper.showPrintCompleted(request.jobName, request.printer.name, request.pageCount)
    }

    private suspend fun markFailed(
        jobName: String,
        documentType: String,
        printerName: String,
        pageCount: Int,
        filePath: String,
        error: String
    ) {
        _state.update {
            it.copy(
                isVisible = true,
                phase = LivePrintPhase.ERROR,
                statusMessage = "Direct printer connection failed",
                errorMessage = error
            )
        }
        repository.recordPrintJob(
            PrintHistoryEntity(
                documentName = jobName,
                documentType = documentType,
                printerName = printerName,
                pageCount = pageCount,
                status = PrintJobStatus.FAILED.name,
                statusDetail = error,
                filePath = filePath
            )
        )
        notificationHelper.showPrintError(jobName, error)
    }

    private fun transportBadgeFor(printer: SavedPrinterEntity, thermal: Boolean): String {
        return when {
            thermal && printer.typeEnum == PrinterConnectionType.USB -> "DIRECT USB ESC/POS"
            thermal -> "DIRECT WI-FI ESC/POS"
            printer.typeEnum == PrinterConnectionType.USB -> "DIRECT USB OTG"
            printer.protocolEnum == PrinterProtocol.IPP -> "DIRECT WI-FI IPP"
            else -> "DIRECT RAW TCP"
        }
    }

    private fun renderBitmapToPdf(
        bitmap: Bitmap,
        jobName: String,
        settings: PrintSettings
    ): Result<File> = runCatching {
        val doc = PdfDocument()
        val pageWidth = settings.paperSize.widthPoints
        val pageHeight = settings.paperSize.heightPoints
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val margin = 16f
        val availW = pageWidth - margin * 2
        val availH = pageHeight - margin * 2
        val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (pageWidth - drawW) / 2f
        val top = (pageHeight - drawH) / 2f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (settings.colorMode == ColorMode.BLACK_AND_WHITE) {
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
        doc.finishPage(page)

        val outDir = File(context.cacheDir, "print_cache").apply { mkdirs() }
        val safeName = jobName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40)
        val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        doc.close()
        outFile
    }

    private fun countPdfPages(file: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrDefault(1)
    }
}
