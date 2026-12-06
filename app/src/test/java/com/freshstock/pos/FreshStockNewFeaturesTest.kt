package com.freshstock.pos

import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.printing.DayEndCashflowDetailRow
import com.freshstock.pos.printing.DayEndReportData
import com.freshstock.pos.printing.EscPosFormatter
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.UserRole
import com.freshstock.pos.ui.components.AlertKind
import com.freshstock.pos.ui.components.buildFreshAlerts
import com.freshstock.pos.ui.components.formatAlertsForWhatsApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class FreshStockNewFeaturesTest {

    @Test
    fun tellerCannotVoidOrProcessReturns() {
        val tellerPerms = RolePermissions.forRole(UserRole.TELLER)
        assertFalse(tellerPerms.canVoidSales)
        assertFalse(tellerPerms.canProcessCustomerReturns)

        val supPerms = RolePermissions.forRole(UserRole.SUPERVISOR)
        assertTrue(supPerms.canVoidSales)
        assertTrue(supPerms.canProcessCustomerReturns)
    }

    @Test
    fun pieceUomFormatsAsPiecesNotKg() {
        val label = UomConverter.formatBaseQty(5_000L, "PIECE")
        assertTrue(label.contains("pcs"))
        assertFalse(label.contains("kg"))
    }

    @Test
    fun expiryAlertsRespectWarningWindowAndDismissals() {
        val now = System.currentTimeMillis()
        val prod = ProductEntity(
            id = "prod-1",
            companyId = "comp-1",
            categoryId = "cat-1",
            sku = "CHK-1",
            barcode = null,
            name = "Whole Chicken",
            description = "Fresh whole bird",
            baseUom = "PIECE",
            sellPriceCents = 750L,
            taxRateBps = 0,
            lowStockBaseQty = 10_000L,
            reorderBaseQty = 20_000L,
            isActive = true,
            updatedAt = now
        )
        val valRow = ProductStockValuationRow(
            productId = "prod-1",
            productName = "Whole Chicken",
            productDescription = "Fresh whole bird",
            baseUom = "PIECE",
            sellPriceCents = 750L,
            lowStockBaseQty = 10_000L,
            reorderBaseQty = 20_000L,
            qtyOnHandMilli = 5_000L,
            stockCostValueCents = 2500L,
            stockRetailValueCents = 3750L,
            activeBatchCount = 1
        )
        val batchExpiringIn10d = InventoryBatchEntity(
            id = "batch-10d",
            companyId = "comp-1",
            branchId = "br-1",
            productId = "prod-1",
            sourceType = "SUPPLIER_INVOICE",
            sourceItemId = null,
            batchCode = "BR01-B0010",
            receivedAt = now,
            createdSeq = 1L,
            expiryDate = now + TimeUnit.DAYS.toMillis(10),
            initialBaseQty = 5_000L,
            remainingBaseQty = 5_000L,
            unitCostCents = 500L,
            status = "ACTIVE"
        )

        val narrowWindow = buildFreshAlerts(
            products = listOf(prod),
            valuations = listOf(valRow),
            batches = listOf(batchExpiringIn10d),
            expiryWarningDays = 5,
            dismissedKeys = emptySet(),
            nowMs = now
        )
        assertTrue(narrowWindow.any { it.kind == AlertKind.STOCK })
        assertFalse(narrowWindow.any { it.kind == AlertKind.EXPIRY })

        val wideWindow = buildFreshAlerts(
            products = listOf(prod),
            valuations = listOf(valRow),
            batches = listOf(batchExpiringIn10d),
            expiryWarningDays = 14,
            dismissedKeys = setOf("STOCK:prod-1"),
            nowMs = now
        )
        assertFalse(wideWindow.any { it.kind == AlertKind.STOCK })
        assertTrue(wideWindow.any { it.kind == AlertKind.EXPIRY })

        val waText = formatAlertsForWhatsApp("Prime Cuts", "Main Branch", wideWindow, 14)
        assertTrue(waText.contains("Prime Cuts"))
        assertTrue(waText.contains("Whole Chicken"))
        assertFalse(waText.contains("\u2014"))
    }

    @Test
    fun dayEndFormatterOutputsRequiredSectionsWithoutEmDash() {
        val data = DayEndReportData(
            companyName = "Prime Cuts",
            branchName = "Central Branch",
            phone = "+263 77 000 0000",
            branchAddress = "12 Market St",
            taxNumber = "VAT-123",
            reportDateLabel = "2026-12-06",
            generatedAtMillis = System.currentTimeMillis(),
            generatedBy = "Tendai",
            currencyCode = "USD",
            salesCount = 12,
            salesTotalCents = 45000L,
            customerReturnsCount = 1,
            customerReturnsCents = 2500L,
            netSalesCents = 42500L,
            invoicesCount = 2,
            invoicesReceivedCents = 30000L,
            invoicePaymentsCents = 10000L,
            operatingExpensesCount = 1,
            operatingExpensesCents = 5000L,
            expensePaymentsCents = 5000L,
            returnsOutCents = 0L,
            cashflowInflowCents = 45000L,
            cashflowOutflowCents = 17500L,
            netCashflowCents = 27500L,
            cashflowDetails = listOf(
                DayEndCashflowDetailRow("POS Sales", "CASH", true, 45000L),
                DayEndCashflowDetailRow("Operating Expense", "CASH", false, 5000L)
            )
        )
        val text = String(EscPosFormatter(80).formatDayEndReport(data), Charsets.US_ASCII)
        assertTrue(text.contains("DAY-END SUMMARY REPORT"))
        assertTrue(text.contains("1. SALES"))
        assertTrue(text.contains("2. INVOICES & STOCK"))
        assertTrue(text.contains("3. EXPENSES"))
        assertTrue(text.contains("4. CASHFLOW SUMMARY"))
        assertTrue(text.contains("5. CASHFLOW DETAILS"))
        assertFalse(text.contains("\u2014"))
    }
}
