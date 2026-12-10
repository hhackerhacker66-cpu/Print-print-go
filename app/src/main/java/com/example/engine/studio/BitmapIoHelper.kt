package com.example.engine.studio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object BitmapIoHelper {

    suspend fun loadBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1800
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            } ?: error("Cannot open image stream")

            val srcW = bounds.outWidth.coerceAtLeast(1)
            val srcH = bounds.outHeight.coerceAtLeast(1)
            var sampleSize = 1
            while (srcW / sampleSize > maxDimension || srcH / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            } ?: error("Failed to decode image")

            // Scale down smoothly if still slightly above maxDimension
            val largest = maxOf(decoded.width, decoded.height)
            if (largest > maxDimension) {
                val ratio = maxDimension.toFloat() / largest.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        }
    }

    /**
     * Saves an edited photo or generated print sheet to MediaStore Pictures/PrintGo
     * (zero storage permissions needed on Android 10+) and returns display path.
     */
    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        filePrefix: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val filename = "${filePrefix}_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PrintGo")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create MediaStore entry")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: error("Could not write image stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Pictures/PrintGo/$filename"
            } else {
                val outDir = File(context.filesDir, "exports").apply { mkdirs() }
                val file = File(outDir, filename)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                file.absolutePath
            }
        }
    }

    suspend fun saveBitmapAsPdfExport(
        context: Context,
        bitmap: Bitmap,
        filePrefix: String,
        pageWidthPts: Int = 595,
        pageHeightPts: Int = 842
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPts, pageHeightPts, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)

            val scale = minOf(
                pageWidthPts.toFloat() / bitmap.width.toFloat(),
                pageHeightPts.toFloat() / bitmap.height.toFloat()
            )
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val left = (pageWidthPts - drawW) / 2f
            val top = (pageHeightPts - drawH) / 2f
            canvas.drawBitmap(
                bitmap,
                null,
                android.graphics.RectF(left, top, left + drawW, top + drawH),
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
            doc.finishPage(page)

            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(outDir, "${filePrefix}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            file
        }
    }
}
