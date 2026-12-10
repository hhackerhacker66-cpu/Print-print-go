package com.example.engine.printing

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.prefs.ColorMode
import com.example.data.prefs.PaperSize
import com.example.data.prefs.PrintSettings
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Built-in Android OS Print Framework adapter (no third-party app needed).
 * Allows direct printing to any OS-registered driver or saving via system spooler.
 */
object AndroidNativePrintAdapter {

    fun launchSystemPrint(
        activity: Activity,
        pdfFile: File,
        jobName: String,
        settings: PrintSettings,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            onError("Android Print Service unavailable on this device")
            return
        }

        val mediaSize = when (settings.paperSize) {
            PaperSize.A4 -> PrintAttributes.MediaSize.ISO_A4
            PaperSize.LETTER -> PrintAttributes.MediaSize.NA_LETTER
            PaperSize.LEGAL -> PrintAttributes.MediaSize.NA_LEGAL
            PaperSize.PHOTO_4X6 -> PrintAttributes.MediaSize.NA_INDEX_4X6
            PaperSize.PHOTO_5X7 -> PrintAttributes.MediaSize("PHOTO_5X7", "5x7 Photo", 5000, 7000)
            PaperSize.A5 -> PrintAttributes.MediaSize.ISO_A5
        }

        val attributes = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .setColorMode(
                if (settings.colorMode == ColorMode.BLACK_AND_WHITE) {
                    PrintAttributes.COLOR_MODE_MONOCHROME
                } else {
                    PrintAttributes.COLOR_MODE_COLOR
                }
            )
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            val buffer = ByteArray(8192)
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                if (cancellationSignal?.isCanceled == true) {
                                    callback.onWriteCancelled()
                                    return
                                }
                                output.write(buffer, 0, read)
                            }
                            output.flush()
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    onComplete()
                }.onFailure { ex ->
                    val msg = ex.localizedMessage ?: "Failed writing PDF to Android print spooler"
                    callback.onWriteFailed(msg)
                    onError(msg)
                }
            }
        }

        runCatching {
            printManager.print("PRINT_GO_$jobName", adapter, attributes)
        }.onFailure { ex ->
            onError(ex.localizedMessage ?: "Failed to open Android Print Manager")
        }
    }
}
