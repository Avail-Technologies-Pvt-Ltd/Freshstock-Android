package com.freshstock.pos.printing

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object DayEndReportGenerator {

    fun shareAsPng(context: Context, data: DayEndReportData) {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = data.reportDateLabel.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').ifBlank { "report" }
        val shortTag = data.reportTitle.lowercase().substringBefore(" summary").replace(Regex("[^a-z0-9]+"), "_")
        val outFile = File(exportsDir, "${shortTag}_$stamp.png")

        val bitmap = renderReportBitmap(data)
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        bitmap.recycle()

        shareFile(context, outFile, "image/png", "${data.reportTitle} (${data.reportDateLabel})")
    }

    fun shareAsPdf(context: Context, data: DayEndReportData) {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = data.reportDateLabel.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').ifBlank { "report" }
        val shortTag = data.reportTitle.lowercase().substringBefore(" summary").replace(Regex("[^a-z0-9]+"), "_")
        val outFile = File(exportsDir, "${shortTag}_$stamp.pdf")

        val bitmap = renderReportBitmap(data)
        val document = PdfDocument()
        val pageWidth = 595
        val scale = pageWidth.toFloat() / bitmap.width.toFloat()
        val pageHeight = (bitmap.height * scale).toInt().coerceAtLeast(842)
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        canvas.restore()
        document.finishPage(page)

        FileOutputStream(outFile).use { stream ->
            document.writeTo(stream)
        }
        document.close()
        bitmap.recycle()

        shareFile(context, outFile, "application/pdf", "${data.reportTitle} PDF (${data.reportDateLabel})")
    }

    private fun shareFile(context: Context, file: File, mimeType: String, subject: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val chooser = Intent.createChooser(intent, subject).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    private fun renderReportBitmap(data: DayEndReportData): Bitmap {
        val width = 920
        val pad = 44f
        val lineStep = 34f
        val extraDetailRows = data.cashflowDetails.size.coerceAtLeast(1)
        val totalHeight = (880 + extraDetailRows * 38).coerceAtLeast(980)

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2544")
            style = Paint.Style.FILL
        }
        val whiteBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE6F5")
            textSize = 20f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2544")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 20f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val positivePaint = Paint(valuePaint).apply {
            color = Color.parseColor("#15803D")
        }
        val negativePaint = Paint(valuePaint).apply {
            color = Color.parseColor("#7A1C24")
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D8E3EC")
            strokeWidth = 2f
        }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F7FAFC")
            style = Paint.Style.FILL
        }

        // Header banner
        canvas.drawRect(0f, 0f, width.toFloat(), 170f, navyPaint)
        canvas.drawText(data.companyName, pad, 56f, whiteBold)
        val branchLine = buildString {
            append(data.branchName)
            if (data.phone.isNotBlank()) append("  |  Tel: ${data.phone}")
        }
        canvas.drawText(branchLine, pad, 90f, whiteSub)
        if (data.branchAddress.isNotBlank()) {
            canvas.drawText(data.branchAddress, pad, 118f, whiteSub)
        }
        val genTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(data.generatedAtMillis))
        canvas.drawText("${data.reportTitle}  |  Period: ${data.reportDateLabel}  |  Generated: $genTime", pad, 150f, whiteSub)

        var y = 215f
        val rightX = width - pad

        fun money(cents: Long): String {
            val sign = if (cents < 0) "-" else ""
            val absCents = abs(cents)
            return String.format(Locale.US, "%s%s %d.%02d", sign, data.currencyCode, absCents / 100L, absCents % 100L)
        }

        fun drawRow(label: String, value: String, paintVal: Paint = valuePaint, boldLabel: Boolean = false) {
            val lp = if (boldLabel) {
                Paint(labelPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            } else {
                labelPaint
            }
            canvas.drawText(label, pad, y, lp)
            canvas.drawText(value, rightX, y, paintVal)
            y += lineStep
        }

        fun drawSection(title: String) {
            canvas.drawRect(pad - 12f, y - 24f, rightX + 12f, y + 10f, cardBgPaint)
            canvas.drawText(title, pad, y, sectionPaint)
            y += 40f
        }

        drawSection("1. SALES SUMMARY")
        drawRow("Gross POS Sales (${data.salesCount} tickets)", money(data.salesTotalCents), positivePaint)
        drawRow("Voided Transactions (${data.voidedSalesCount})", money(data.voidedSalesCents), negativePaint)
        drawRow("Customer Returns / Refunds (${data.customerReturnsCount})", "-" + money(data.customerReturnsCents), negativePaint)
        drawRow("Net Sales Revenue", money(data.netSalesCents), valuePaint, boldLabel = true)
        canvas.drawLine(pad, y - 10f, rightX, y - 10f, dividerPaint)
        y += 18f

        drawSection("2. INVOICES & STOCK")
        drawRow("Supplier Invoices Received (${data.invoicesCount})", money(data.invoicesReceivedCents))
        drawRow("Invoice Payments Settled", money(data.invoicePaymentsCents), negativePaint)
        drawRow("Supplier Returns Out / Credits", money(data.returnsOutCents), positivePaint)
        canvas.drawLine(pad, y - 10f, rightX, y - 10f, dividerPaint)
        y += 18f

        drawSection("3. OPERATING EXPENSES")
        drawRow("Expenses Recorded (${data.operatingExpensesCount})", money(data.operatingExpensesCents))
        drawRow("Expense Payments Disbursed", money(data.expensePaymentsCents), negativePaint)
        canvas.drawLine(pad, y - 10f, rightX, y - 10f, dividerPaint)
        y += 18f

        drawSection("4. CASHFLOW SUMMARY")
        drawRow("Total Cash & Digital Inflow", money(data.cashflowInflowCents), positivePaint)
        drawRow("Total Outflows (Invoices, Expenses, Refunds)", "-" + money(data.cashflowOutflowCents), negativePaint)
        drawRow(
            "Net Cashflow Position",
            money(data.netCashflowCents),
            if (data.netCashflowCents >= 0L) positivePaint else negativePaint,
            boldLabel = true
        )
        canvas.drawLine(pad, y - 10f, rightX, y - 10f, dividerPaint)
        y += 18f

        drawSection("5. CASHFLOW DETAILS BY PAYMENT METHOD")
        if (data.cashflowDetails.isEmpty()) {
            drawRow("No cashflow transactions recorded for this date", "--")
        } else {
            for (detail in data.cashflowDetails) {
                val p = if (detail.isInflow) positivePaint else negativePaint
                val prefix = if (detail.isInflow) "+" else "-"
                drawRow("${detail.category} (${detail.method})", "$prefix${money(detail.amountCents)}", p)
            }
        }

        y += 12f
        canvas.drawLine(pad, y, rightX, y, dividerPaint)
        y += 30f
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 18f
        }
        canvas.drawText("Prepared by: ${data.generatedBy}  |  FreshStock POS", pad, y, footerPaint)

        return bitmap
    }
}
