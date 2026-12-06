package com.freshstock.pos.printing

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PoPrintLine(
    val sku: String,
    val name: String,
    val onHandFormatted: String,
    val orderQtyFormatted: String,
    val unitCostFormatted: String,
    val lineTotalFormatted: String
)

object StockExportHelper {
    /**
     * Writes an actual UTF-8 .csv document to the app's FileProvider cache directory
     * and shares it as a file attachment (EXTRA_STREAM) so WhatsApp, Email, and Drive
     * receive a downloadable CSV file rather than raw pasted text.
     */
    fun shareCsvContent(context: Context, title: String, csvText: String) {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = title
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifBlank { "freshstock_export" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val csvFile = File(exportsDir, "${safeName}_$stamp.csv")
        csvFile.writeText(csvText, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            csvFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share CSV: $title").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    /**
     * Renders an A4 Purchase Reorder Order Sheet and opens the native Android Print / Save-to-PDF preview.
     */
    fun printA4PurchaseOrder(
        context: Context,
        companyName: String,
        branchName: String,
        currencyCode: String,
        supplierFilterLabel: String,
        lines: List<PoPrintLine>,
        totalFormatted: String
    ) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val rowsHtml = lines.joinToString("\n") { line ->
            """
            <tr>
                <td>${escapeHtml(line.sku)}</td>
                <td>${escapeHtml(line.name)}</td>
                <td style="text-align:right;">${escapeHtml(line.onHandFormatted)}</td>
                <td style="text-align:right;font-weight:700;">${escapeHtml(line.orderQtyFormatted)}</td>
                <td style="text-align:right;">${escapeHtml(line.unitCostFormatted)}</td>
                <td style="text-align:right;font-weight:700;">${escapeHtml(line.lineTotalFormatted)}</td>
            </tr>
            """.trimIndent()
        }

        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <style>
                body { font-family: sans-serif; color: #0f172a; padding: 24px; font-size: 12px; }
                .header { display: flex; justify-content: space-between; border-bottom: 2px solid #0f2544; padding-bottom: 12px; margin-bottom: 16px; }
                .title { color: #0f2544; font-size: 20px; font-weight: 800; margin: 0; }
                .meta { color: #475569; font-size: 11px; margin-top: 4px; }
                table { width: 100%; border-collapse: collapse; margin-top: 12px; }
                th { background: #0f2544; color: #fff; text-align: left; padding: 8px; font-size: 11px; }
                td { border: 1px solid #cbd5e1; padding: 7px 8px; }
                tr:nth-child(even) td { background: #f8fafc; }
                .summary { margin-top: 16px; text-align: right; font-size: 15px; font-weight: 800; color: #15803d; }
              </style>
            </head>
            <body>
              <div class="header">
                <div>
                  <div class="title">${escapeHtml(companyName)} - Purchase Reorder Order</div>
                  <div class="meta">Branch: ${escapeHtml(branchName)} &bull; Supplier Scope: ${escapeHtml(supplierFilterLabel)}</div>
                </div>
                <div class="meta" style="text-align:right;">
                  Generated: $dateStr<br/>Currency: ${escapeHtml(currencyCode)}
                </div>
              </div>
              <table>
                <thead>
                  <tr>
                    <th>SKU</th>
                    <th>Product Cut</th>
                    <th style="text-align:right;">On Hand</th>
                    <th style="text-align:right;">Order Qty</th>
                    <th style="text-align:right;">Est. Unit Cost</th>
                    <th style="text-align:right;">Line Total</th>
                  </tr>
                </thead>
                <tbody>
                  $rowsHtml
                </tbody>
              </table>
              <div class="summary">Estimated PO Total (${lines.size} items): ${escapeHtml(totalFormatted)}</div>
            </body>
            </html>
        """.trimIndent()

        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printMgr = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = view.createPrintDocumentAdapter("FreshStock_PO_${System.currentTimeMillis()}")
                printMgr.print("FreshStock Purchase Reorder Order", adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/HTML", "UTF-8", null)
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
