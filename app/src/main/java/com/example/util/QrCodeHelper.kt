package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.InventoryItem
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object QrCodeHelper {

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.parseColor("#0F4C5C") else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun generateQrLabelBitmap(item: InventoryItem, barangayName: String): Bitmap? {
        val qrBitmap = generateQrBitmap(item.qrCode, 420) ?: return null
        val width = 680
        val height = 820
        val label = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(label)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F4C5C")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRect(18f, 18f, width - 18f, height - 18f, borderPaint)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F4C5C")
            style = Paint.Style.FILL
        }
        canvas.drawRect(18f, 18f, width - 18f, 118f, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(barangayName.take(30).uppercase(), width / 2f, 64f, titlePaint)

        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FAECD0")
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("OFFICIAL PROPERTY & INVENTORY QR LABEL", width / 2f, 96f, subHeaderPaint)

        val qrLeft = (width - qrBitmap.width) / 2f
        canvas.drawBitmap(qrBitmap, qrLeft, 150f, null)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F4C5C")
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(item.itemCode, width / 2f, 620f, codePaint)

        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#152024")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(item.name.take(32), width / 2f, 668f, itemPaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4F5D63")
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        val locText = item.locationName.ifBlank { "Unassigned Location" }
        canvas.drawText("${item.categoryName} • $locText", width / 2f, 712f, metaPaint)
        canvas.drawText("QR: ${item.qrCode.take(40)}", width / 2f, 750f, metaPaint)

        return label
    }

    fun exportQrPngAndShare(context: Context, item: InventoryItem, barangayName: String): Result<Unit> {
        return try {
            val bitmap = generateQrLabelBitmap(item, barangayName)
                ?: return Result.failure(IllegalStateException("Failed to generate QR label"))
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "QR_${item.itemCode.replace(Regex("[^A-Za-z0-9_-]"), "_")}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            shareFile(context, file, "image/png", "Share QR Label (${item.itemCode})")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportQrPdfAndShare(context: Context, item: InventoryItem, barangayName: String): Result<Unit> {
        return try {
            val bitmap = generateQrLabelBitmap(item, barangayName)
                ?: return Result.failure(IllegalStateException("Failed to generate QR label"))
            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas
            val scaled = Bitmap.createScaledBitmap(bitmap, 440, 530, true)
            canvas.drawBitmap(scaled, (595f - 440f) / 2f, 120f, null)
            pdfDoc.finishPage(page)

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "QR_Label_${item.itemCode.replace(Regex("[^A-Za-z0-9_-]"), "_")}.pdf")
            FileOutputStream(file).use { out ->
                pdfDoc.writeTo(out)
            }
            pdfDoc.close()
            shareFile(context, file, "application/pdf", "Share QR Label PDF (${item.itemCode})")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printQrLabel(context: Context, item: InventoryItem, barangayName: String): Result<Unit> {
        return try {
            val bitmap = generateQrLabelBitmap(item, barangayName)
                ?: return Result.failure(IllegalStateException("Failed to render QR label"))
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable"))
            val jobName = "BarangayTrack QR - ${item.itemCode}"
            printManager.print(jobName, object : PrintDocumentAdapter() {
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
                    val info = PrintDocumentInfo.Builder("${item.itemCode}_qr_label.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val pdfDoc = PdfDocument()
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                        val page = pdfDoc.startPage(pageInfo)
                        val scaled = Bitmap.createScaledBitmap(bitmap, 440, 530, true)
                        page.canvas.drawBitmap(scaled, (595f - 440f) / 2f, 120f, null)
                        pdfDoc.finishPage(page)
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            pdfDoc.writeTo(out)
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message)
                    } finally {
                        pdfDoc.close()
                    }
                }
            }, null)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun compressPickedImageToBase64(context: Context, uri: Uri): String? {
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val original = input.use { BitmapFactory.decodeStream(it) } ?: return null
            val maxDim = 360f
            val scale = minOf(maxDim / original.width, maxDim / original.height, 1f)
            val targetW = (original.width * scale).toInt().coerceAtLeast(1)
            val targetH = (original.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(original, targetW, targetH, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
            val bytes = out.toByteArray()
            if (bytes.size > 160_000) {
                val tighter = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 50, tighter)
                Base64.encodeToString(tighter.toByteArray(), Base64.NO_WRAP)
            } else {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
