package com.freshstock.pos.printing

import com.freshstock.pos.data.local.entity.PaymentEntity
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReceiptLinePrintData(
    val name: String,
    val qtyFormatted: String,
    val unitPriceCents: Long,
    val lineTotalCents: Long
)

data class ReceiptPrintData(
    val companyName: String,
    val branchName: String,
    val phone: String = "",
    val branchAddress: String = "",
    val taxNumber: String = "",
    val receiptNumber: String,
    val cashierName: String,
    val soldAtMillis: Long,
    val currencyCode: String,
    val lines: List<ReceiptLinePrintData>,
    val subtotalCents: Long,
    val discountCents: Long,
    val taxCents: Long,
    val totalCents: Long,
    val payments: List<PaymentEntity>,
    val footerText: String,
    val logoRasterEscPos: ByteArray? = null
)

data class DayEndCashflowDetailRow(
    val category: String,
    val method: String,
    val isInflow: Boolean,
    val amountCents: Long
)

enum class ReportPeriodMode(val shortLabel: String, val reportTitle: String, val reportFooter: String) {
    DAY_END("Day-End", "DAY-END SUMMARY REPORT", "FreshStock POS End of Day"),
    MONTH_END("Month-End", "MONTH-END SUMMARY REPORT", "FreshStock POS Month-End"),
    ANNUAL("Annual", "ANNUAL SUMMARY REPORT", "FreshStock POS Annual Report")
}

data class DayEndReportData(
    val companyName: String,
    val branchName: String,
    val phone: String = "",
    val branchAddress: String = "",
    val taxNumber: String = "",
    val reportDateLabel: String,
    val generatedAtMillis: Long,
    val generatedBy: String,
    val currencyCode: String,
    val salesCount: Int,
    val salesTotalCents: Long,
    val voidedSalesCount: Int = 0,
    val voidedSalesCents: Long = 0L,
    val customerReturnsCount: Int,
    val customerReturnsCents: Long,
    val netSalesCents: Long,
    val invoicesCount: Int,
    val invoicesReceivedCents: Long,
    val invoicePaymentsCents: Long,
    val operatingExpensesCount: Int,
    val operatingExpensesCents: Long,
    val expensePaymentsCents: Long,
    val returnsOutCents: Long,
    val cashflowInflowCents: Long,
    val cashflowOutflowCents: Long,
    val netCashflowCents: Long,
    val cashflowDetails: List<DayEndCashflowDetailRow>,
    val reportTitle: String = ReportPeriodMode.DAY_END.reportTitle,
    val reportFooter: String = ReportPeriodMode.DAY_END.reportFooter
)

data class StockSummaryPrintData(
    val companyName: String,
    val branchName: String,
    val currencyCode: String,
    val totalProducts: Int,
    val totalPhysicalKg: Double,
    val totalCostCents: Long,
    val totalRetailCents: Long,
    val projectedProfitCents: Long,
    val marginPct: Double,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

data class StockReconcileItemData(
    val name: String,
    val sku: String,
    val onHandFormatted: String,
    val priceFormatted: String
)

data class ReorderPrintItemData(
    val name: String,
    val sku: String,
    val onHandFormatted: String,
    val orderQtyFormatted: String,
    val lineTotalCents: Long
)

data class ProductLabelPrintData(
    val companyName: String,
    val productName: String,
    val sku: String,
    val barcode: String?,
    val priceFormatted: String,
    val batchCode: String? = null,
    val expiryFormatted: String? = null,
    val copies: Int = 1
)

/**
 * Formats receipts for 58mm (32 cols) and 80mm (48 cols) ESC/POS thermal printers.
 */
class EscPosFormatter(widthMm: Int = 58) {
    val columns: Int = if (widthMm >= 80) 48 else 32

    fun formatReceipt(data: ReceiptPrintData): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBytes(vararg b: Int) = b.forEach { out.write(it) }
        fun writeLine(text: String = "") {
            out.write((text + "\n").toByteArray(Charsets.US_ASCII))
        }

        // ESC @ (Initialize printer)
        writeBytes(0x1B, 0x40)
        // Center align: 1) Optional Company Logo (leave blank if none) -> 2) Company Details -> 3) Contacts
        writeBytes(0x1B, 0x61, 0x01)
        val logoBytes = data.logoRasterEscPos
        if (logoBytes != null && logoBytes.isNotEmpty()) {
            out.write(logoBytes)
            writeLine("")
        }
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(data.companyName.take(columns))
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(data.branchName.take(columns))
        if (data.branchAddress.isNotBlank()) {
            writeLine(data.branchAddress.take(columns))
        }
        if (data.taxNumber.isNotBlank()) {
            writeLine("Tax/VAT: ${data.taxNumber}".take(columns))
        }
        if (data.phone.isNotBlank()) {
            writeLine("Tel: ${data.phone}".take(columns))
        }
        writeLine("-".repeat(columns))

        // Left align receipt number & date -> 4) Items
        writeBytes(0x1B, 0x61, 0x00)
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(data.soldAtMillis))
        writeLine("Rcpt: ${data.receiptNumber}")
        writeLine("Date: $dateStr")
        writeLine("-".repeat(columns))

        for (line in data.lines) {
            writeLine(line.name.take(columns))
            val left = "  ${line.qtyFormatted} x ${formatMoney(line.unitPriceCents, data.currencyCode)}"
            val right = formatMoney(line.lineTotalCents, data.currencyCode)
            writeLine(padColumns(left, right))
        }

        writeLine("-".repeat(columns))
        writeLine(padColumns("Subtotal", formatMoney(data.subtotalCents, data.currencyCode)))
        if (data.discountCents > 0L) {
            writeLine(padColumns("Discount", "-" + formatMoney(data.discountCents, data.currencyCode)))
        }
        if (data.taxCents > 0L) {
            writeLine(padColumns("Tax", formatMoney(data.taxCents, data.currencyCode)))
        }

        writeBytes(0x1B, 0x45, 0x01)
        writeLine(padColumns("TOTAL", formatMoney(data.totalCents, data.currencyCode)))
        writeBytes(0x1B, 0x45, 0x00)

        // 5) Payments
        for (p in data.payments) {
            writeLine(padColumns("Paid (${p.method})", formatMoney(p.amountCents, data.currencyCode)))
            if (p.changeGivenCents != null && p.changeGivenCents > 0L) {
                writeLine(padColumns("Change", formatMoney(p.changeGivenCents, data.currencyCode)))
            }
        }

        writeLine("-".repeat(columns))
        // 6) Cashier Name & Footer
        writeLine("Cashier: ${data.cashierName}".take(columns))
        writeLine("-".repeat(columns))
        writeBytes(0x1B, 0x61, 0x01)
        writeLine(data.footerText.take(columns))
        writeLine("")
        writeLine("")

        // GS V 66 0 (Feed and partial paper cut)
        writeBytes(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    fun formatStockSummary(data: StockSummaryPrintData): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBytes(vararg b: Int) = b.forEach { out.write(it) }
        fun writeLine(text: String = "") = out.write((text + "\n").toByteArray(Charsets.US_ASCII))

        writeBytes(0x1B, 0x40)
        writeBytes(0x1B, 0x61, 0x01)
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(data.companyName.take(columns))
        writeLine("STOCK VALUATION SUMMARY")
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(data.branchName.take(columns))
        writeLine(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(data.generatedAtMillis)))
        writeLine("-".repeat(columns))
        writeBytes(0x1B, 0x61, 0x00)
        writeLine(padColumns("Active Cuts", "${data.totalProducts} items"))
        writeLine(padColumns("Total Mass", String.format(Locale.US, "%.3f kg", data.totalPhysicalKg)))
        writeLine(padColumns("Cost Value", formatMoney(data.totalCostCents, data.currencyCode)))
        writeLine(padColumns("Retail Value", formatMoney(data.totalRetailCents, data.currencyCode)))
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(padColumns("Est. Profit", formatMoney(data.projectedProfitCents, data.currencyCode)))
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(padColumns("Gross Margin", String.format(Locale.US, "%.1f%%", data.marginPct)))
        writeLine("-".repeat(columns))
        writeLine("")
        writeLine("")
        writeBytes(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    fun formatStockReconcileSheet(
        companyName: String,
        branchName: String,
        sheetTitle: String,
        items: List<StockReconcileItemData>
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBytes(vararg b: Int) = b.forEach { out.write(it) }
        fun writeLine(text: String = "") = out.write((text + "\n").toByteArray(Charsets.US_ASCII))

        writeBytes(0x1B, 0x40)
        writeBytes(0x1B, 0x61, 0x01)
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(companyName.take(columns))
        writeLine(sheetTitle.take(columns))
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(branchName.take(columns))
        writeLine(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()))
        writeLine("-".repeat(columns))
        writeBytes(0x1B, 0x61, 0x00)
        for (item in items) {
            writeLine("${item.sku}: ${item.name}".take(columns))
            writeLine(padColumns("  Sys: ${item.onHandFormatted}", "Count: _______"))
            writeLine(padColumns("  Price: ${item.priceFormatted}", ""))
        }
        writeLine("-".repeat(columns))
        writeLine("Checked By: ____________________")
        writeLine("")
        writeLine("")
        writeBytes(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    fun formatReorderSlip(
        companyName: String,
        branchName: String,
        currencyCode: String,
        items: List<ReorderPrintItemData>,
        totalEstCents: Long
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBytes(vararg b: Int) = b.forEach { out.write(it) }
        fun writeLine(text: String = "") = out.write((text + "\n").toByteArray(Charsets.US_ASCII))

        writeBytes(0x1B, 0x40)
        writeBytes(0x1B, 0x61, 0x01)
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(companyName.take(columns))
        writeLine("PURCHASE REORDER LIST")
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(branchName.take(columns))
        writeLine(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()))
        writeLine("-".repeat(columns))
        writeBytes(0x1B, 0x61, 0x00)
        for (item in items) {
            writeLine("${item.sku} ${item.name}".take(columns))
            writeLine(padColumns("  OnHand:${item.onHandFormatted} -> Ord:${item.orderQtyFormatted}", formatMoney(item.lineTotalCents, currencyCode)))
        }
        writeLine("-".repeat(columns))
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(padColumns("EST. PO TOTAL (${items.size} lines)", formatMoney(totalEstCents, currencyCode)))
        writeBytes(0x1B, 0x45, 0x00)
        writeLine("")
        writeLine("")
        writeBytes(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    fun formatProductLabel(data: ProductLabelPrintData): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBytes(vararg b: Int) = b.forEach { out.write(it) }
        fun writeLine(text: String = "") = out.write((text + "\n").toByteArray(Charsets.US_ASCII))

        val count = data.copies.coerceIn(1, 20)
        writeBytes(0x1B, 0x40)
        repeat(count) {
            writeBytes(0x1B, 0x61, 0x01)
            writeLine(data.companyName.take(columns))
            writeBytes(0x1B, 0x45, 0x01)
            writeLine(data.productName.take(columns))
            writeLine(data.priceFormatted.take(columns))
            writeBytes(0x1B, 0x45, 0x00)
            val codeText = data.barcode?.takeIf { it.isNotBlank() } ?: data.sku
            if (!data.batchCode.isNullOrBlank()) {
                val exp = data.expiryFormatted?.let { " EXP:$it" } ?: ""
                writeLine("LOT:${data.batchCode}$exp".take(columns))
            }
            // ESC/POS Code39 printable barcode (fallback to HRI + ASCII code text)
            val cleanCode = codeText.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(16)
            if (cleanCode.isNotEmpty()) {
                writeBytes(0x1D, 0x48, 0x02) // HRI below barcode
                writeBytes(0x1D, 0x68, 48)   // height 48 dots
                writeBytes(0x1D, 0x6B, 0x04) // CODE39
                out.write(cleanCode.toByteArray(Charsets.US_ASCII))
                writeBytes(0x00)
            }
            writeLine("-".repeat(columns))
            writeBytes(0x1D, 0x56, 0x42, 0x00)
        }
        return out.toByteArray()
    }

    fun formatDayEndReport(data: DayEndReportData): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBytes(vararg b: Int) = b.forEach { out.write(it) }
        fun writeLine(text: String = "") = out.write((text + "\n").toByteArray(Charsets.US_ASCII))
        fun money(cents: Long) = formatMoney(cents, data.currencyCode)

        writeBytes(0x1B, 0x40)
        writeBytes(0x1B, 0x61, 0x01)
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(data.companyName.take(columns))
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(data.branchName.take(columns))
        if (data.phone.isNotBlank()) writeLine("Tel: ${data.phone}".take(columns))
        writeLine(data.reportTitle.take(columns))
        writeLine("=".repeat(columns))

        writeBytes(0x1B, 0x61, 0x00)
        val genStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(data.generatedAtMillis))
        writeLine("Period: ${data.reportDateLabel}".take(columns))
        writeLine("By:   ${data.generatedBy}".take(columns))
        writeLine("Prnt: $genStr")
        writeLine("-".repeat(columns))

        writeBytes(0x1B, 0x45, 0x01)
        writeLine("1. SALES")
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(padColumns("POS Sales (${data.salesCount})", money(data.salesTotalCents)))
        writeLine(padColumns("Voided (${data.voidedSalesCount})", money(data.voidedSalesCents)))
        writeLine(padColumns("Returns (${data.customerReturnsCount})", "-" + money(data.customerReturnsCents)))
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(padColumns("NET SALES", money(data.netSalesCents)))
        writeBytes(0x1B, 0x45, 0x00)
        writeLine("-".repeat(columns))

        writeBytes(0x1B, 0x45, 0x01)
        writeLine("2. INVOICES & STOCK")
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(padColumns("Received (${data.invoicesCount})", money(data.invoicesReceivedCents)))
        writeLine(padColumns("Inv. Payments", money(data.invoicePaymentsCents)))
        writeLine(padColumns("Supplier Returns", money(data.returnsOutCents)))
        writeLine("-".repeat(columns))

        writeBytes(0x1B, 0x45, 0x01)
        writeLine("3. EXPENSES")
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(padColumns("Bills (${data.operatingExpensesCount})", money(data.operatingExpensesCents)))
        writeLine(padColumns("Expense Paid", money(data.expensePaymentsCents)))
        writeLine("-".repeat(columns))

        writeBytes(0x1B, 0x45, 0x01)
        writeLine("4. CASHFLOW SUMMARY")
        writeBytes(0x1B, 0x45, 0x00)
        writeLine(padColumns("Total Inflow", money(data.cashflowInflowCents)))
        writeLine(padColumns("Total Outflow", "-" + money(data.cashflowOutflowCents)))
        writeBytes(0x1B, 0x45, 0x01)
        writeLine(padColumns("NET CASHFLOW", money(data.netCashflowCents)))
        writeBytes(0x1B, 0x45, 0x00)
        writeLine("-".repeat(columns))

        writeBytes(0x1B, 0x45, 0x01)
        writeLine("5. CASHFLOW DETAILS")
        writeBytes(0x1B, 0x45, 0x00)
        if (data.cashflowDetails.isEmpty()) {
            writeLine("No cashflow movements recorded")
        } else {
            for (row in data.cashflowDetails) {
                val sign = if (row.isInflow) "+" else "-"
                writeLine(padColumns("${row.category} (${row.method})", "$sign${money(row.amountCents)}"))
            }
        }
        writeLine("=".repeat(columns))
        writeBytes(0x1B, 0x61, 0x01)
        writeLine(data.reportFooter.take(columns))
        writeLine("")
        writeLine("")
        writeBytes(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    internal fun padColumns(left: String, right: String): String {
        val maxLeft = (columns - right.length - 1).coerceAtLeast(1)
        val trimmedLeft = left.take(maxLeft)
        val spaces = (columns - trimmedLeft.length - right.length).coerceAtLeast(1)
        return trimmedLeft + " ".repeat(spaces) + right
    }

    private fun formatMoney(cents: Long, currency: String): String {
        val whole = cents / 100L
        val rem = kotlin.math.abs(cents % 100L)
        return String.format(Locale.US, "%s %d.%02d", currency, whole, rem)
    }
}
