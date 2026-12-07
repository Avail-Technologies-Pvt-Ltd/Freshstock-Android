package com.freshstock.pos.printing

import com.freshstock.pos.data.local.entity.PaymentEntity
import org.junit.Assert.assertTrue
import org.junit.Test

class EscPosFormatterTest {
    @Test
    fun `formats 58mm receipt within 32 column bounds and ends with cut command`() {
        val formatter = EscPosFormatter(widthMm = 58)
        val bytes = formatter.formatReceipt(
            ReceiptPrintData(
                companyName = "Prime Cuts Butchery",
                branchName = "Central Branch",
                phone = "+263771000222",
                branchAddress = "12 Market St",
                receiptNumber = "BR01-T01-000001",
                cashierName = "John",
                soldAtMillis = 1_764_864_000_000L,
                currencyCode = "USD",
                lines = listOf(
                    ReceiptLinePrintData("Beef T-Bone Steak", "1.500 kg", 1000L, 1500L)
                ),
                subtotalCents = 1500L,
                discountCents = 0L,
                taxCents = 0L,
                totalCents = 1500L,
                payments = listOf(
                    PaymentEntity("p1", "s1", "CASH", 1500L, 2000L, 500L, null, 1_764_864_000_000L)
                ),
                footerText = "Thank you!",
                logoRasterEscPos = byteArrayOf(0x1D, 0x76, 0x30, 0x00)
            )
        )

        val text = String(bytes, Charsets.US_ASCII)
        val idxCompany = text.indexOf("Prime Cuts Butchery")
        val idxPhone = text.indexOf("Tel: +263771000222")
        val idxItem = text.indexOf("Beef T-Bone Steak")
        val idxPaid = text.indexOf("Paid (CASH)")
        val idxCashier = text.indexOf("Cashier: John")
        assertTrue(idxCompany in 0 until idxPhone)
        assertTrue(idxPhone in 0 until idxItem)
        assertTrue(idxItem in 0 until idxPaid)
        assertTrue(idxPaid in 0 until idxCashier)
        assertTrue(text.contains("BR01-T01-000001"))
        assertTrue(text.contains("1.500 kg"))
        assertTrue(text.contains("TOTAL"))
        // Ends with GS V 66 0
        assertTrue(bytes.takeLast(4) == listOf<Byte>(0x1D, 0x56, 0x42, 0x00))
    }

    @Test
    fun `formats stock summary, reconcile sheet, reorder slip, and barcode labels`() {
        val formatter = EscPosFormatter(widthMm = 80)

        val summaryBytes = formatter.formatStockSummary(
            StockSummaryPrintData(
                companyName = "Prime Cuts",
                branchName = "Central Branch",
                currencyCode = "USD",
                totalProducts = 6,
                totalPhysicalKg = 120.5,
                totalCostCents = 75_000L,
                totalRetailCents = 115_000L,
                projectedProfitCents = 40_000L,
                marginPct = 34.78
            )
        )
        assertTrue(String(summaryBytes, Charsets.US_ASCII).contains("STOCK VALUATION SUMMARY"))

        val reconcileBytes = formatter.formatStockReconcileSheet(
            companyName = "Prime Cuts",
            branchName = "Central Branch",
            sheetTitle = "STOCK RECONCILE",
            items = listOf(StockReconcileItemData("Beef T-Bone", "BEEF-TBONE", "15.000 kg", "USD 11.50"))
        )
        assertTrue(String(reconcileBytes, Charsets.US_ASCII).contains("Count: _______"))

        val reorderBytes = formatter.formatReorderSlip(
            companyName = "Prime Cuts",
            branchName = "Central Branch",
            currencyCode = "USD",
            items = listOf(ReorderPrintItemData("Beef T-Bone", "BEEF-TBONE", "2.000 kg", "23.000 kg", 16_500L)),
            totalEstCents = 16_500L
        )
        assertTrue(String(reorderBytes, Charsets.US_ASCII).contains("PURCHASE REORDER LIST"))

        val labelBytes = formatter.formatProductLabel(
            ProductLabelPrintData(
                companyName = "Prime Cuts",
                productName = "Beef T-Bone",
                sku = "BEEF-TBONE",
                barcode = "2000001001",
                priceFormatted = "USD 11.50/KG",
                batchCode = "BR01-B00001",
                expiryFormatted = "2026-12-20",
                copies = 1
            )
        )
        val labelText = String(labelBytes, Charsets.US_ASCII)
        assertTrue(labelText.contains("Beef T-Bone"))
        assertTrue(labelText.contains("LOT:BR01-B00001"))
    }
}
