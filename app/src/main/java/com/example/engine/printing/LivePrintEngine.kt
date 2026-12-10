package com.example.engine.printing

import android.app.Activity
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
    val progressPercent: Int = 0,
    val currentPage: Int = 0,
    val totalPages: Int = 1,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val filePath: String = ""
)

data class PendingPrintRequest(
    val jobName: String,
    val documentType: String,
    val pdfFile: File,
    val pageCount: Int,
    val printer: SavedPrinterEntity,
    val settings: PrintSettings
)

/**
 * Live Printing Engine handling direct Wi-Fi IPP, Raw TCP 9100, USB OTG, and Android Native Print.
 * Provides live percentage, page tracking, Pause/Resume/Cancel/Retry, notifications, and Room logging.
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

    @Volatile
    private var paused: Boolean = false

    @Volatile
    private var cancelled: Boolean = false

    private var activeJob: Job? = null
    private var lastRequest: PendingPrintRequest? = null
    private var activityProvider: (() -> Activity?)? = null

    fun attachActivityProvider(provider: () -> Activity?) {
        activityProvider = provider
    }

    fun startBitmapPrintJob(
        bitmap: Bitmap,
        jobName: String,
        documentType: String,
        printer: SavedPrinterEntity?,
        settings: PrintSettings
    ) {
        scope.launch {
            val targetPrinter = printer ?: repository.ensureSystemPrinterFallback()
            _state.value = LivePrintState(
                isVisible = true,
                phase = LivePrintPhase.PREPARING,
                jobName = jobName,
                documentType = documentType,
                printerName = targetPrinter.name,
                printerEndpoint = targetPrinter.endpointSummary,
                progressPercent = 5,
                currentPage = 1,
                totalPages = 1,
                statusMessage = "Rendering print-ready PDF (${settings.paperSize.label})..."
            )
            val pdfResult = withContext(Dispatchers.IO) {
                renderBitmapToPdf(bitmap, jobName, settings)
            }
            pdfResult.fold(
                onSuccess = { pdfFile ->
                    executePrintRequest(
                        PendingPrintRequest(
                            jobName = jobName,
                            documentType = documentType,
                            pdfFile = pdfFile,
                            pageCount = 1,
                            printer = targetPrinter,
                            settings = settings
                        )
                    )
                },
                onFailure = { ex ->
                    markFailed(
                        jobName = jobName,
                        documentType = documentType,
                        printerName = targetPrinter.name,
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
        knownPageCount: Int? = null
    ) {
        scope.launch {
            val targetPrinter = printer ?: repository.ensureSystemPrinterFallback()
            val pageCount = knownPageCount ?: withContext(Dispatchers.IO) {
                countPdfPages(pdfFile)
            }.coerceAtLeast(1)

            executePrintRequest(
                PendingPrintRequest(
                    jobName = jobName,
                    documentType = documentType,
                    pdfFile = pdfFile,
                    pageCount = pageCount,
                    printer = targetPrinter,
                    settings = settings
                )
            )
        }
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
                    statusMessage = "Resuming transmission to ${it.printerName}..."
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
        if (_state.value.phase == LivePrintPhase.PRINTING || _state.value.phase == LivePrintPhase.CONNECTING) {
            return
        }
        _state.update { it.copy(isVisible = false) }
    }

    private fun executePrintRequest(request: PendingPrintRequest) {
        activeJob?.cancel()
        lastRequest = request
        paused = false
        cancelled = false

        activeJob = scope.launch {
            val totalPages = request.pageCount.coerceAtLeast(1)
            _state.value = LivePrintState(
                isVisible = true,
                phase = LivePrintPhase.CONNECTING,
                jobName = request.jobName,
                documentType = request.documentType,
                printerName = request.printer.name,
                printerEndpoint = request.printer.endpointSummary,
                progressPercent = 10,
                currentPage = 1,
                totalPages = totalPages,
                statusMessage = "Connecting to ${request.printer.name}...",
                errorMessage = null,
                filePath = request.pdfFile.absolutePath
            )

            try {
                when (request.printer.typeEnum) {
                    PrinterConnectionType.SYSTEM -> {
                        dispatchAndroidSystemPrint(request)
                    }
                    PrinterConnectionType.WIFI -> {
                        dispatchWifiPrint(request)
                    }
                    PrinterConnectionType.USB -> {
                        dispatchUsbPrint(request)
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
                    error = ex.localizedMessage ?: "Unexpected printer communication failure"
                )
            }
        }
    }

    private suspend fun dispatchAndroidSystemPrint(request: PendingPrintRequest) {
        val activity = activityProvider?.invoke()
        if (activity == null) {
            markFailed(
                request.jobName,
                request.documentType,
                request.printer.name,
                request.pageCount,
                request.pdfFile.absolutePath,
                "Unable to attach to Android Print Spooler activity"
            )
            return
        }
        _state.update {
            it.copy(
                phase = LivePrintPhase.PRINTING,
                progressPercent = 45,
                statusMessage = "Handing document to Android Native Print Spooler..."
            )
        }
        withContext(Dispatchers.Main) {
            AndroidNativePrintAdapter.launchSystemPrint(
                activity = activity,
                pdfFile = request.pdfFile,
                jobName = request.jobName,
                settings = request.settings,
                onComplete = {
                    scope.launch {
                        markCompleted(request, "Sent to Android Native Print Spooler")
                    }
                },
                onError = { err ->
                    scope.launch {
                        markFailed(
                            request.jobName,
                            request.documentType,
                            request.printer.name,
                            request.pageCount,
                            request.pdfFile.absolutePath,
                            err
                        )
                    }
                }
            )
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
                statusMessage = "Streaming via ${printer.protocolEnum.label} to ${printer.host}:${printer.port}..."
            )
        }

        val result = withContext(Dispatchers.IO) {
            if (printer.protocolEnum == PrinterProtocol.IPP) {
                streamViaIpp(
                    host = printer.host,
                    port = printer.port,
                    ippPath = printer.ippPath,
                    jobName = request.jobName,
                    pdfBytes = pdfBytes,
                    copies = request.settings.copies,
                    grayscale = isGrayscale,
                    totalPages = request.pageCount
                )
            } else {
                streamViaRawSocket(
                    host = printer.host,
                    port = printer.port,
                    jobName = request.jobName,
                    pdfBytes = pdfBytes,
                    copies = request.settings.copies,
                    grayscale = isGrayscale,
                    totalPages = request.pageCount
                )
            }
        }

        result.fold(
            onSuccess = { detail ->
                if (printer.id > 0) {
                    repository.updatePrinterStatus(printer.id, "Online • Last job OK")
                }
                markCompleted(request, detail)
            },
            onFailure = { ex ->
                if (!cancelled) {
                    if (printer.id > 0) {
                        repository.updatePrinterStatus(printer.id, "Unreachable")
                    }
                    markFailed(
                        request.jobName,
                        request.documentType,
                        printer.name,
                        request.pageCount,
                        request.pdfFile.absolutePath,
                        ex.localizedMessage ?: "Wi-Fi printer did not respond at ${printer.host}:${printer.port}"
                    )
                }
            }
        )
    }

    private suspend fun dispatchUsbPrint(request: PendingPrintRequest) {
        val pdfBytes = withContext(Dispatchers.IO) { request.pdfFile.readBytes() }
        val printer = request.printer
        val isGrayscale = request.settings.colorMode == ColorMode.BLACK_AND_WHITE
        val pjlPayload = IppProtocolBuilder.buildPjlPdfPrefix(
            request.jobName,
            request.settings.copies,
            isGrayscale
        ) + pdfBytes + IppProtocolBuilder.buildPjlSuffix()

        _state.update {
            it.copy(
                phase = LivePrintPhase.PRINTING,
                progressPercent = 18,
                statusMessage = "Sending direct USB OTG print stream..."
            )
        }

        val result = usbPrinterManager.sendBytesToUsbPrinter(
            vendorId = printer.usbVendorId,
            productId = printer.usbProductId,
            payload = pjlPayload,
            isPaused = { paused },
            isCancelled = { cancelled },
            onProgress = { fraction ->
                updateTransmissionProgress(fraction, request.pageCount, "USB OTG Transfer")
            }
        )

        result.fold(
            onSuccess = {
                if (printer.id > 0) {
                    repository.updatePrinterStatus(printer.id, "USB Ready • Last job OK")
                }
                markCompleted(request, "Printed via direct USB OTG")
            },
            onFailure = { ex ->
                if (!cancelled) {
                    markFailed(
                        request.jobName,
                        request.documentType,
                        printer.name,
                        request.pageCount,
                        request.pdfFile.absolutePath,
                        ex.localizedMessage ?: "USB OTG printer transfer failed"
                    )
                }
            }
        )
    }

    private suspend fun streamViaIpp(
        host: String,
        port: Int,
        ippPath: String,
        jobName: String,
        pdfBytes: ByteArray,
        copies: Int,
        grayscale: Boolean,
        totalPages: Int
    ): Result<String> = runCatching {
        val cleanPath = if (ippPath.startsWith("/")) ippPath else "/$ippPath"
        val header = IppProtocolBuilder.buildPrintJobHeader(
            printerUri = "ipp://$host:$port$cleanPath",
            jobName = jobName,
            documentFormat = "application/pdf",
            copies = copies,
            grayscale = grayscale
        )
        val combined = ByteArray(header.size + pdfBytes.size)
        System.arraycopy(header, 0, combined, 0, header.size)
        System.arraycopy(pdfBytes, 0, combined, header.size, pdfBytes.size)

        val url = URL("http://$host:$port$cleanPath")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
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
                    updateTransmissionProgress(offset.toFloat() / combined.size, totalPages, "IPP 2.0")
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
                error("IPP printer returned HTTP $code")
            }
            val parsed = IppProtocolBuilder.parseIppResponse(responseBytes)
            if (!parsed.isSuccess) {
                error(parsed.statusLabel)
            }
            "IPP Print-Job accepted (${parsed.statusLabel})"
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun streamViaRawSocket(
        host: String,
        port: Int,
        jobName: String,
        pdfBytes: ByteArray,
        copies: Int,
        grayscale: Boolean,
        totalPages: Int
    ): Result<String> = runCatching {
        val payload = IppProtocolBuilder.buildPjlPdfPrefix(jobName, copies, grayscale) +
            pdfBytes +
            IppProtocolBuilder.buildPjlSuffix()

        Socket().use { socket ->
            socket.soTimeout = 10000
            socket.connect(InetSocketAddress(host, port), 5000)
            BufferedOutputStream(socket.getOutputStream()).use { out ->
                val chunk = 8192
                var offset = 0
                while (offset < payload.size) {
                    while (paused && !cancelled) delay(120)
                    if (cancelled) error("Cancelled by user")
                    val len = minOf(chunk, payload.size - offset)
                    out.write(payload, offset, len)
                    offset += len
                    updateTransmissionProgress(offset.toFloat() / payload.size, totalPages, "Raw TCP $port")
                }
                out.flush()
            }
        }
        "Streamed ${payload.size / 1024} KB directly to $host:$port"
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
                phase = LivePrintPhase.COMPLETED,
                progressPercent = 100,
                currentPage = request.pageCount,
                totalPages = request.pageCount,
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
                phase = LivePrintPhase.ERROR,
                statusMessage = "Printer error occurred",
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

        val margin = 18f
        val availW = pageWidth - margin * 2
        val availH = pageHeight - margin * 2
        val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (pageWidth - drawW) / 2f
        val top = (pageHeight - drawH) / 2f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (settings.colorMode == ColorMode.BLACK_AND_WHITE) {
            val cm = ColorMatrix().apply { setSaturation(0f) }
            paint.colorFilter = ColorMatrixColorFilter(cm)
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
