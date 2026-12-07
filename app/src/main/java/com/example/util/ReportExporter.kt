package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.model.AuditLog
import com.example.data.model.BorrowRecord
import com.example.data.model.BorrowStatus
import com.example.data.model.InventoryItem
import com.example.data.model.ItemCondition
import com.example.data.model.ItemStatus
import com.example.data.model.StockTransaction
import com.google.firebase.Timestamp
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BarangayReportType(val title: String, val subtitle: String) {
    COMPLETE_INVENTORY("Complete Inventory Report", "All registered barangay assets & supplies"),
    AVAILABLE_ITEMS("Available Items Report", "Items ready for issuance or borrowing"),
    BORROWED_ITEMS("Borrowed Items Report", "Currently checked-out items and borrowers"),
    RETURNED_ITEMS("Returned Items Report", "Completed borrowing return history"),
    DAMAGED_ITEMS("Damaged Items Report", "Assets damaged or needing repair"),
    MISSING_ITEMS("Missing Items Report", "Unaccounted or missing barangay assets"),
    STOCK_MOVEMENTS("Stock-In & Stock-Out Report", "Replenishment and issuance ledger"),
    BY_CATEGORY("Inventory by Category", "Grouped breakdown across categories"),
    BY_LOCATION("Inventory by Location", "Assets assigned per office or storage room"),
    VALUATION("Inventory Valuation Report", "Acquisition cost and total asset value"),
    QR_CODE_INVENTORY("QR Code Inventory Report", "Registered Item IDs & QR label registry"),
    AUDIT_TRAIL("Inventory Audit Report", "Chronological system user activity log")
}

data class ReportTableData(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryLine: String
)

object ReportExporter {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private fun fmtTs(ts: Timestamp?): String =
        if (ts != null) dateFmt.format(ts.toDate()) else dateFmt.format(Date())

    fun buildReportTable(
        type: BarangayReportType,
        items: List<InventoryItem>,
        borrows: List<BorrowRecord>,
        stockTx: List<StockTransaction>,
        audits: List<AuditLog>
    ): ReportTableData {
        return when (type) {
            BarangayReportType.COMPLETE_INVENTORY -> {
                val totalVal = items.sumOf { it.totalValue }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Name", "Category", "Qty/Avail", "Condition", "Location", "Status"),
                    rows = items.map {
                        listOf(
                            it.itemCode,
                            it.name,
                            it.categoryName,
                            "${it.quantity}/${it.availableQuantity} ${it.unit}",
                            it.conditionEnum.label,
                            it.locationName.ifBlank { "-" },
                            it.statusEnum.label
                        )
                    },
                    summaryLine = "Total Records: ${items.size} | Total Units: ${items.sumOf { it.quantity }} | Total Value: PHP ${"%.2f".format(totalVal)}"
                )
            }

            BarangayReportType.AVAILABLE_ITEMS -> {
                val filtered = items.filter {
                    it.availableQuantity > 0 && it.conditionEnum != ItemCondition.DAMAGED && it.conditionEnum != ItemCondition.MISSING
                }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Name", "Category", "Available", "Location", "Person in Charge"),
                    rows = filtered.map {
                        listOf(it.itemCode, it.name, it.categoryName, "${it.availableQuantity} ${it.unit}", it.locationName.ifBlank { "-" }, it.personInCharge.ifBlank { "-" })
                    },
                    summaryLine = "Available Items: ${filtered.size} | Total Available Units: ${filtered.sumOf { it.availableQuantity }}"
                )
            }

            BarangayReportType.BORROWED_ITEMS -> {
                val filtered = borrows.filter { it.statusEnum == BorrowStatus.BORROWED }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Item Name", "Qty", "Borrower", "Borrow Date", "Expected Return"),
                    rows = filtered.map {
                        listOf(it.itemCode, it.itemName, it.quantity.toString(), it.borrowerName, it.borrowDate, it.expectedReturnDate)
                    },
                    summaryLine = "Active Borrowings: ${filtered.size} | Units Out: ${filtered.sumOf { it.quantity }}"
                )
            }

            BarangayReportType.RETURNED_ITEMS -> {
                val filtered = borrows.filter { it.statusEnum == BorrowStatus.RETURNED }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Item Name", "Qty", "Borrower", "Borrow Date", "Returned Date"),
                    rows = filtered.map {
                        listOf(it.itemCode, it.itemName, it.quantity.toString(), it.borrowerName, it.borrowDate, it.actualReturnDate ?: "-")
                    },
                    summaryLine = "Returned Transactions: ${filtered.size}"
                )
            }

            BarangayReportType.DAMAGED_ITEMS -> {
                val filtered = items.filter {
                    it.conditionEnum == ItemCondition.DAMAGED || it.conditionEnum == ItemCondition.NEEDS_REPAIR || it.statusEnum == ItemStatus.DAMAGED
                }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Name", "Category", "Qty", "Condition", "Location", "Custodian"),
                    rows = filtered.map {
                        listOf(it.itemCode, it.name, it.categoryName, "${it.quantity} ${it.unit}", it.conditionEnum.label, it.locationName.ifBlank { "-" }, it.personInCharge.ifBlank { "-" })
                    },
                    summaryLine = "Damaged / Needs Repair Assets: ${filtered.size}"
                )
            }

            BarangayReportType.MISSING_ITEMS -> {
                val filtered = items.filter {
                    it.conditionEnum == ItemCondition.MISSING || it.statusEnum == ItemStatus.MISSING
                }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Name", "Category", "Qty", "Last Location", "Person in Charge"),
                    rows = filtered.map {
                        listOf(it.itemCode, it.name, it.categoryName, "${it.quantity} ${it.unit}", it.locationName.ifBlank { "-" }, it.personInCharge.ifBlank { "-" })
                    },
                    summaryLine = "Missing Assets: ${filtered.size}"
                )
            }

            BarangayReportType.STOCK_MOVEMENTS -> {
                ReportTableData(
                    title = type.title,
                    headers = listOf("Date", "Item ID", "Item Name", "Type", "Delta", "Prev->New", "Reason"),
                    rows = stockTx.map {
                        listOf(fmtTs(it.createdAt), it.itemCode, it.itemName, it.typeEnum.label, it.quantityDelta.toString(), "${it.previousQty}->${it.newQty}", it.reason.ifBlank { "-" })
                    },
                    summaryLine = "Total Stock Transactions: ${stockTx.size}"
                )
            }

            BarangayReportType.BY_CATEGORY -> {
                val grouped = items.groupBy { it.categoryName.ifBlank { "Uncategorized" } }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Category", "Item Count", "Total Qty", "Available Qty", "Total Value (PHP)"),
                    rows = grouped.entries.sortedBy { it.key }.map { (cat, list) ->
                        listOf(cat, list.size.toString(), list.sumOf { it.quantity }.toString(), list.sumOf { it.availableQuantity }.toString(), "%.2f".format(list.sumOf { it.totalValue }))
                    },
                    summaryLine = "Categories Represented: ${grouped.size} | Total Items: ${items.size}"
                )
            }

            BarangayReportType.BY_LOCATION -> {
                val grouped = items.groupBy { it.locationName.ifBlank { "Unassigned Location" } }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Location", "Item Count", "Total Qty", "Available Qty", "Total Value (PHP)"),
                    rows = grouped.entries.sortedBy { it.key }.map { (loc, list) ->
                        listOf(loc, list.size.toString(), list.sumOf { it.quantity }.toString(), list.sumOf { it.availableQuantity }.toString(), "%.2f".format(list.sumOf { it.totalValue }))
                    },
                    summaryLine = "Locations Represented: ${grouped.size} | Total Items: ${items.size}"
                )
            }

            BarangayReportType.VALUATION -> {
                val total = items.sumOf { it.totalValue }
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Name", "Qty", "Unit Cost (PHP)", "Total Value (PHP)", "Acq. Date"),
                    rows = items.map {
                        listOf(it.itemCode, it.name, "${it.quantity} ${it.unit}", "%.2f".format(it.acquisitionCost), "%.2f".format(it.totalValue), it.acquisitionDate.ifBlank { "-" })
                    },
                    summaryLine = "Total Barangay Inventory Valuation: PHP ${"%.2f".format(total)}"
                )
            }

            BarangayReportType.QR_CODE_INVENTORY -> {
                ReportTableData(
                    title = type.title,
                    headers = listOf("Item ID", "Name", "QR Payload", "Location", "Status"),
                    rows = items.map {
                        listOf(it.itemCode, it.name, it.qrCode, it.locationName.ifBlank { "-" }, it.statusEnum.label)
                    },
                    summaryLine = "Total QR-Tagged Items: ${items.size}"
                )
            }

            BarangayReportType.AUDIT_TRAIL -> {
                ReportTableData(
                    title = type.title,
                    headers = listOf("Timestamp", "User", "Action", "Item Affected", "Previous -> Updated"),
                    rows = audits.map {
                        val delta = if (it.previousInfo.isNotBlank() || it.updatedInfo.isNotBlank()) {
                            "${it.previousInfo.ifBlank { "-" }} -> ${it.updatedInfo.ifBlank { "-" }}"
                        } else "-"
                        listOf(fmtTs(it.createdAt), it.actorName, it.action, it.itemAffected.ifBlank { it.entityType }, delta)
                    },
                    summaryLine = "Total Audit Events: ${audits.size}"
                )
            }
        }
    }

    fun exportCsvAndShare(context: Context, table: ReportTableData, barangayName: String): Result<Unit> {
        return try {
            val sb = StringBuilder()
            sb.append("\uFEFF") // UTF-8 BOM for Microsoft Excel compatibility
            sb.append("\"${escapeCsv(barangayName)} - ${escapeCsv(table.title)}\"\n")
            sb.append("\"Generated: ${dateFmt.format(Date())}\"\n")
            sb.append("\"${escapeCsv(table.summaryLine)}\"\n\n")
            sb.append(table.headers.joinToString(",") { "\"${escapeCsv(it)}\"" }).append("\n")
            for (row in table.rows) {
                sb.append(row.joinToString(",") { "\"${escapeCsv(it)}\"" }).append("\n")
            }
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = table.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
            val file = File(exportDir, "${safeName}.csv")
            FileOutputStream(file).use { out ->
                out.write(sb.toString().toByteArray(Charsets.UTF_8))
            }
            QrCodeHelper.shareFile(context, file, "text/csv", "Export ${table.title} (Excel/CSV)")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportPdfAndShare(context: Context, table: ReportTableData, barangayName: String): Result<Unit> {
        return try {
            val pdfDoc = buildReportPdf(table, barangayName)
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = table.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
            val file = File(exportDir, "${safeName}.pdf")
            FileOutputStream(file).use { out ->
                pdfDoc.writeTo(out)
            }
            pdfDoc.close()
            QrCodeHelper.shareFile(context, file, "application/pdf", "Export ${table.title} (PDF)")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printReport(context: Context, table: ReportTableData, barangayName: String): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable"))
            printManager.print(table.title, object : PrintDocumentAdapter() {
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
                    val info = PrintDocumentInfo.Builder("${table.title}.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val pdfDoc = buildReportPdf(table, barangayName)
                    try {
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

    private fun buildReportPdf(table: ReportTableData, barangayName: String): PdfDocument {
        val pdfDoc = PdfDocument()
        val pageWidth = 842 // A4 Landscape
        val pageHeight = 595
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F4C5C")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4F5D63")
            textSize = 10f
        }
        val colHeaderBg = Paint().apply {
            color = Color.parseColor("#0F4C5C")
        }
        val colHeaderText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#152024")
            textSize = 9f
        }
        val altRowBg = Paint().apply {
            color = Color.parseColor("#F4F1EA")
        }

        val colCount = table.headers.size.coerceAtLeast(1)
        val colWidth = contentWidth / colCount
        val rowHeight = 20f
        var pageNum = 1
        var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = margin

        fun drawPageHeader() {
            canvas.drawText("$barangayName — ${table.title}", margin, y + 14f, headerPaint)
            y += 24f
            canvas.drawText("Generated: ${dateFmt.format(Date())}   |   ${table.summaryLine}", margin, y + 10f, subPaint)
            y += 20f
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, colHeaderBg)
            table.headers.forEachIndexed { idx, h ->
                canvas.drawText(h.take(18), margin + idx * colWidth + 4f, y + 14f, colHeaderText)
            }
            y += 24f
        }

        drawPageHeader()

        if (table.rows.isEmpty()) {
            canvas.drawText("No records match this report criteria.", margin, y + 18f, rowTextPaint)
        } else {
            table.rows.forEachIndexed { rIdx, row ->
                if (y + rowHeight > pageHeight - margin) {
                    pdfDoc.finishPage(page)
                    pageNum++
                    page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin
                    drawPageHeader()
                }
                if (rIdx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, altRowBg)
                }
                row.forEachIndexed { cIdx, cell ->
                    canvas.drawText(cell.take(22), margin + cIdx * colWidth + 4f, y + 13f, rowTextPaint)
                }
                y += rowHeight
            }
        }

        pdfDoc.finishPage(page)
        return pdfDoc
    }

    private fun escapeCsv(raw: String): String = raw.replace("\"", "\"\"")
}
