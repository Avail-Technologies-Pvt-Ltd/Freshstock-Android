package com.freshstock.pos.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.data.local.entity.PrintJobEntity
import com.freshstock.pos.data.local.entity.SyncOutboxEntity

data class DayEndSalesTotalsRow(
    @ColumnInfo(name = "tx_count") val txCount: Int,
    @ColumnInfo(name = "void_count") val voidCount: Int,
    @ColumnInfo(name = "voided_sales_cents") val voidedSalesCents: Long = 0L,
    @ColumnInfo(name = "gross_sales_cents") val grossSalesCents: Long,
    @ColumnInfo(name = "discount_cents") val discountCents: Long,
    @ColumnInfo(name = "net_sales_cents") val netSalesCents: Long,
    @ColumnInfo(name = "fifo_cogs_cents") val fifoCogsCents: Long,
    @ColumnInfo(name = "items_sold_count") val itemsSoldCount: Int
)

data class DayEndInvoiceTotalsRow(
    @ColumnInfo(name = "invoice_count") val invoiceCount: Int,
    @ColumnInfo(name = "total_cost_cents") val totalCostCents: Long,
    @ColumnInfo(name = "discount_cents") val discountCents: Long,
    @ColumnInfo(name = "items_received_count") val itemsReceivedCount: Int
)

data class DayEndExpenseTotalsRow(
    @ColumnInfo(name = "expense_count") val expenseCount: Int,
    @ColumnInfo(name = "total_incurred_cents") val totalIncurredCents: Long
)

data class DayEndCreditNoteTotalsRow(
    @ColumnInfo(name = "note_count") val noteCount: Int,
    @ColumnInfo(name = "total_amount_cents") val totalAmountCents: Long,
    @ColumnInfo(name = "refunded_cents") val refundedCents: Long
)

data class DayEndReturnsOutTotalsRow(
    @ColumnInfo(name = "return_count") val returnCount: Int,
    @ColumnInfo(name = "refund_amount_cents") val refundAmountCents: Long
)

data class DayEndPaymentCurrencyRow(
    val method: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "exchange_rate") val exchangeRate: Double,
    @ColumnInfo(name = "base_cents") val baseCents: Long
)

data class ScalarCentsRow(
    @ColumnInfo(name = "total_cents") val totalCents: Long
)

data class ProductStockValuationRow(
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "product_name") val productName: String,
    @ColumnInfo(name = "product_description") val productDescription: String,
    @ColumnInfo(name = "base_uom") val baseUom: String,
    @ColumnInfo(name = "sell_price_cents") val sellPriceCents: Long,
    @ColumnInfo(name = "low_stock_base_qty") val lowStockBaseQty: Long,
    @ColumnInfo(name = "reorder_base_qty") val reorderBaseQty: Long,
    @ColumnInfo(name = "qty_on_hand_milli") val qtyOnHandMilli: Long,
    @ColumnInfo(name = "stock_cost_value_cents") val stockCostValueCents: Long,
    @ColumnInfo(name = "stock_retail_value_cents") val stockRetailValueCents: Long,
    @ColumnInfo(name = "active_batch_count") val activeBatchCount: Int
)

data class ProductSalesReportRow(
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "product_name") val productName: String,
    @ColumnInfo(name = "base_uom") val baseUom: String,
    @ColumnInfo(name = "sale_count") val saleCount: Int,
    @ColumnInfo(name = "total_base_qty") val totalBaseQty: Long,
    @ColumnInfo(name = "total_sales_cents") val totalSalesCents: Long,
    @ColumnInfo(name = "total_fifo_cost_cents") val totalFifoCostCents: Long
)

data class PaymentBreakdownRow(
    val method: String,
    @ColumnInfo(name = "total_cents") val totalCents: Long
)

data class CategoryBreakdownRow(
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "base_uom") val baseUom: String,
    @ColumnInfo(name = "sale_count") val saleCount: Int,
    @ColumnInfo(name = "qty_base_milli") val qtyBaseMilli: Long,
    @ColumnInfo(name = "sales_cents") val salesCents: Long,
    @ColumnInfo(name = "fifo_cost_cents") val fifoCostCents: Long
)

data class CashierPerformanceRow(
    @ColumnInfo(name = "cashier_id") val cashierId: String,
    @ColumnInfo(name = "cashier_name") val cashierName: String,
    @ColumnInfo(name = "tx_count") val txCount: Int,
    @ColumnInfo(name = "total_revenue_cents") val totalRevenueCents: Long,
    @ColumnInfo(name = "total_cogs_cents") val totalCogsCents: Long
)

data class SalesKpiSummaryRow(
    @ColumnInfo(name = "completed_count") val completedCount: Int,
    @ColumnInfo(name = "voided_count") val voidedCount: Int,
    @ColumnInfo(name = "net_sales_cents") val netSalesCents: Long,
    @ColumnInfo(name = "fifo_cogs_cents") val fifoCogsCents: Long,
    @ColumnInfo(name = "voided_sales_cents") val voidedSalesCents: Long = 0L
)

data class ShrinkageLossSummaryRow(
    @ColumnInfo(name = "spoilage_cost_cents") val spoilageCostCents: Long,
    @ColumnInfo(name = "trim_deduction_cost_cents") val trimDeductionCostCents: Long,
    @ColumnInfo(name = "reversed_shrinkage_cost_cents") val reversedShrinkageCostCents: Long,
    @ColumnInfo(name = "shrinkage_qty_milli") val shrinkageQtyMilli: Long
) {
    val netShrinkageCostCents: Long
        get() = (spoilageCostCents + trimDeductionCostCents - reversedShrinkageCostCents).coerceAtLeast(0L)
}

data class ProductShrinkageRow(
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "shrinkage_qty_milli") val shrinkageQtyMilli: Long,
    @ColumnInfo(name = "shrinkage_cost_cents") val shrinkageCostCents: Long
)

data class CustomerReturnLossSummaryRow(
    @ColumnInfo(name = "return_cents") val returnCents: Long
)

data class SyncSaleRow(
    val id: String,
    @ColumnInfo(name = "receipt_number") val receiptNumber: String,
    @ColumnInfo(name = "cashier_name") val cashierName: String,
    @ColumnInfo(name = "subtotal_cents") val subtotalCents: Long,
    @ColumnInfo(name = "discount_cents") val discountCents: Long,
    @ColumnInfo(name = "tax_cents") val taxCents: Long,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
    @ColumnInfo(name = "batch_cost_cents") val batchCostCents: Long,
    val status: String,
    @ColumnInfo(name = "sold_at") val soldAt: Long,
    @ColumnInfo(name = "payment_summary") val paymentSummary: String
)

data class SyncExpenseRow(
    val id: String,
    val item: String,
    val category: String,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "paid_cents") val paidCents: Long,
    val status: String,
    @ColumnInfo(name = "expense_date") val expenseDate: Long
)

@Dao
interface ReportsDao {
    @Query("SELECT * FROM device_config WHERE id = 1 LIMIT 1")
    suspend fun getDeviceConfig(): DeviceConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDeviceConfig(config: DeviceConfigEntity)

    @Query("UPDATE device_config SET next_receipt_seq = next_receipt_seq + 1 WHERE id = 1")
    suspend fun incrementReceiptSeq()

    @Query("UPDATE device_config SET next_receipt_seq = :nextSeq WHERE id = 1")
    suspend fun setNextReceiptSeq(nextSeq: Long)

    @Query("UPDATE device_config SET next_batch_seq = next_batch_seq + 1 WHERE id = 1")
    suspend fun incrementBatchSeq()

    @Query("UPDATE device_config SET next_batch_seq = :nextSeq WHERE id = 1")
    suspend fun setNextBatchSeq(nextSeq: Long)

    @Query("UPDATE device_config SET last_summary_sync_at = :syncedAt WHERE id = 1")
    suspend fun updateLastSummarySyncAt(syncedAt: Long)

    @Query("UPDATE device_config SET printer_width_mm = :widthMm WHERE id = 1")
    suspend fun updatePrinterWidthMm(widthMm: Int)

    @Query("UPDATE device_config SET api_base_url = :apiBaseUrl WHERE id = 1")
    suspend fun updateApiBaseUrl(apiBaseUrl: String)

    @Query("UPDATE device_config SET logo_path = :logoPath WHERE id = 1")
    suspend fun updateCompanyLogoPath(logoPath: String)

    @Query(
        """
        UPDATE device_config
        SET company_name = :companyName,
            branch_name = :branchName,
            branch_code = :branchCode,
            branch_address = :branchAddress,
            phone = :phone,
            tax_number = :taxNumber,
            receipt_footer = :receiptFooter
        WHERE id = 1
        """
    )
    suspend fun updateCompanyProfileFields(
        companyName: String,
        branchName: String,
        branchCode: String,
        branchAddress: String,
        phone: String,
        taxNumber: String,
        receiptFooter: String
    )

    @Query(
        """
        UPDATE device_config
        SET subscription_ends_at = :subscriptionEndsAt,
            grace_period_days = :gracePeriodDays,
            last_portal_ping_at = :lastPortalPingAt
        WHERE id = 1
        """
    )
    suspend fun updateSubscriptionWindow(
        subscriptionEndsAt: Long,
        gracePeriodDays: Int,
        lastPortalPingAt: Long
    )

    @Query(
        """
        UPDATE device_config
        SET last_catalog_sync_at = :lastCatalogSyncAt,
            subscription_ends_at = :subscriptionEndsAt,
            grace_period_days = :gracePeriodDays,
            last_portal_ping_at = :lastPortalPingAt
        WHERE id = 1
        """
    )
    suspend fun updateCatalogAndSubscriptionSync(
        lastCatalogSyncAt: Long,
        subscriptionEndsAt: Long,
        gracePeriodDays: Int,
        lastPortalPingAt: Long
    )

    /**
     * Computes exact current stock quantity and FIFO batch cost valuation per active product.
     * Note: unit_cost_cents is per KG (1000g) or per PIECE (1000 milli-units).
     */
    @Query(
        """
        SELECT
            p.id AS product_id,
            p.name AS product_name,
            p.description AS product_description,
            p.base_uom AS base_uom,
            p.sell_price_cents AS sell_price_cents,
            p.low_stock_base_qty AS low_stock_base_qty,
            p.reorder_base_qty AS reorder_base_qty,
            COALESCE(SUM(CASE WHEN b.status = 'ACTIVE' THEN b.remaining_base_qty ELSE 0 END), 0) AS qty_on_hand_milli,
            COALESCE(SUM(CASE WHEN b.status = 'ACTIVE' THEN (b.remaining_base_qty * b.unit_cost_cents) / 1000 ELSE 0 END), 0) AS stock_cost_value_cents,
            COALESCE(SUM(CASE WHEN b.status = 'ACTIVE' THEN (b.remaining_base_qty * p.sell_price_cents) / 1000 ELSE 0 END), 0) AS stock_retail_value_cents,
            COALESCE(SUM(CASE WHEN b.status = 'ACTIVE' AND b.remaining_base_qty > 0 THEN 1 ELSE 0 END), 0) AS active_batch_count
        FROM products p
        LEFT JOIN inventory_batches b ON b.product_id = p.id AND b.branch_id = :branchId
        WHERE p.is_active = 1
        GROUP BY p.id
        ORDER BY p.name ASC
        """
    )
    suspend fun getBranchStockValuations(branchId: String): List<ProductStockValuationRow>

    @Query(
        """
        SELECT
            si.product_id AS product_id,
            si.product_name AS product_name,
            p.base_uom AS base_uom,
            COUNT(si.id) AS sale_count,
            SUM(si.base_qty_sold) AS total_base_qty,
            SUM(si.line_total_cents) AS total_sales_cents,
            SUM(si.fifo_cost_cents) AS total_fifo_cost_cents
        FROM sale_items si
        INNER JOIN sales s ON s.id = si.sale_id
        INNER JOIN products p ON p.id = si.product_id
        WHERE s.status = 'COMPLETED' AND s.sold_at BETWEEN :startMs AND :endMs
        GROUP BY si.product_id
        ORDER BY total_sales_cents DESC
        """
    )
    suspend fun getProductSalesInRange(startMs: Long, endMs: Long): List<ProductSalesReportRow>

    @Query(
        """
        SELECT py.method AS method, COALESCE(SUM(py.amount_cents), 0) AS total_cents
        FROM payments py
        INNER JOIN sales s ON s.id = py.sale_id
        WHERE s.status = 'COMPLETED' AND s.sold_at BETWEEN :startMs AND :endMs
        GROUP BY py.method
        """
    )
    suspend fun getPaymentBreakdownInRange(startMs: Long, endMs: Long): List<PaymentBreakdownRow>

    @Query(
        """
        SELECT
            COALESCE(c.name, 'Uncategorized') AS category_name,
            p.base_uom AS base_uom,
            COUNT(si.id) AS sale_count,
            SUM(si.base_qty_sold) AS qty_base_milli,
            SUM(si.line_total_cents) AS sales_cents,
            SUM(si.fifo_cost_cents) AS fifo_cost_cents
        FROM sale_items si
        INNER JOIN sales s ON s.id = si.sale_id
        INNER JOIN products p ON p.id = si.product_id
        LEFT JOIN categories c ON c.id = p.category_id
        WHERE s.status = 'COMPLETED' AND s.sold_at BETWEEN :startMs AND :endMs
        GROUP BY category_name, p.base_uom
        ORDER BY sales_cents DESC
        """
    )
    suspend fun getCategoryBreakdownInRange(startMs: Long, endMs: Long): List<CategoryBreakdownRow>

    @Query(
        """
        SELECT
            s.cashier_id AS cashier_id,
            COALESCE(u.full_name, s.cashier_id) AS cashier_name,
            COUNT(s.id) AS tx_count,
            COALESCE(SUM(s.total_cents), 0) AS total_revenue_cents,
            COALESCE(SUM(s.total_fifo_cost_cents), 0) AS total_cogs_cents
        FROM sales s
        LEFT JOIN users u ON u.id = s.cashier_id
        WHERE s.status = 'COMPLETED' AND s.sold_at BETWEEN :startMs AND :endMs
        GROUP BY s.cashier_id
        ORDER BY total_revenue_cents DESC
        """
    )
    suspend fun getCashierPerformanceInRange(startMs: Long, endMs: Long): List<CashierPerformanceRow>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed_count,
            COALESCE(SUM(CASE WHEN status = 'VOIDED' THEN 1 ELSE 0 END), 0) AS voided_count,
            COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN total_cents ELSE 0 END), 0) AS net_sales_cents,
            COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN total_fifo_cost_cents ELSE 0 END), 0) AS fifo_cogs_cents,
            COALESCE(SUM(CASE WHEN status = 'VOIDED' THEN total_cents ELSE 0 END), 0) AS voided_sales_cents
        FROM sales
        WHERE sold_at BETWEEN :startMs AND :endMs
        """
    )
    suspend fun getSalesKpiInRange(startMs: Long, endMs: Long): SalesKpiSummaryRow

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN movement_type = 'SPOILAGE' AND qty_delta < 0 THEN ((-qty_delta) * unit_cost_cents) / 1000 ELSE 0 END), 0) AS spoilage_cost_cents,
            COALESCE(SUM(CASE WHEN movement_type = 'ADJUSTMENT' AND qty_delta < 0 THEN ((-qty_delta) * unit_cost_cents) / 1000 ELSE 0 END), 0) AS trim_deduction_cost_cents,
            COALESCE(SUM(CASE WHEN movement_type = 'ADJUSTMENT_REVERSAL' AND qty_delta > 0 THEN (qty_delta * unit_cost_cents) / 1000 ELSE 0 END), 0) AS reversed_shrinkage_cost_cents,
            COALESCE(SUM(
                CASE
                    WHEN (movement_type = 'SPOILAGE' AND qty_delta < 0) OR (movement_type = 'ADJUSTMENT' AND qty_delta < 0) THEN -qty_delta
                    WHEN movement_type = 'ADJUSTMENT_REVERSAL' AND qty_delta > 0 THEN -qty_delta
                    ELSE 0
                END
            ), 0) AS shrinkage_qty_milli
        FROM stock_movements
        WHERE created_at BETWEEN :startMs AND :endMs
        """
    )
    suspend fun getShrinkageLossInRange(startMs: Long, endMs: Long): ShrinkageLossSummaryRow

    @Query(
        """
        SELECT
            product_id AS product_id,
            COALESCE(SUM(
                CASE
                    WHEN (movement_type = 'SPOILAGE' AND qty_delta < 0) OR (movement_type = 'ADJUSTMENT' AND qty_delta < 0) THEN -qty_delta
                    WHEN movement_type = 'ADJUSTMENT_REVERSAL' AND qty_delta > 0 THEN -qty_delta
                    ELSE 0
                END
            ), 0) AS shrinkage_qty_milli,
            COALESCE(SUM(
                CASE
                    WHEN (movement_type = 'SPOILAGE' AND qty_delta < 0) OR (movement_type = 'ADJUSTMENT' AND qty_delta < 0) THEN ((-qty_delta) * unit_cost_cents) / 1000
                    WHEN movement_type = 'ADJUSTMENT_REVERSAL' AND qty_delta > 0 THEN -((qty_delta * unit_cost_cents) / 1000)
                    ELSE 0
                END
            ), 0) AS shrinkage_cost_cents
        FROM stock_movements
        WHERE created_at BETWEEN :startMs AND :endMs
          AND (movement_type IN ('SPOILAGE', 'ADJUSTMENT', 'ADJUSTMENT_REVERSAL'))
        GROUP BY product_id
        HAVING shrinkage_cost_cents > 0 OR shrinkage_qty_milli > 0
        """
    )
    suspend fun getProductShrinkageInRange(startMs: Long, endMs: Long): List<ProductShrinkageRow>

    @Query(
        """
        SELECT COALESCE(SUM(total_amount_cents), 0) AS return_cents
        FROM credit_notes
        WHERE note_type = 'CUSTOMER_RETURN' AND created_at BETWEEN :startMs AND :endMs
        """
    )
    suspend fun getCustomerReturnsInRange(startMs: Long, endMs: Long): CustomerReturnLossSummaryRow

    @Query(
        """
        SELECT
            s.id AS id,
            s.receipt_number AS receipt_number,
            COALESCE(u.full_name, 'Operator') AS cashier_name,
            s.subtotal_cents AS subtotal_cents,
            s.discount_cents AS discount_cents,
            s.tax_cents AS tax_cents,
            s.total_cents AS total_cents,
            s.total_fifo_cost_cents AS batch_cost_cents,
            s.status AS status,
            s.sold_at AS sold_at,
            COALESCE((SELECT GROUP_CONCAT(DISTINCT p.method) FROM payments p WHERE p.sale_id = s.id), 'CASH') AS payment_summary
        FROM sales s
        LEFT JOIN users u ON u.id = s.cashier_id
        WHERE s.sold_at BETWEEN :startMs AND :endMs
        ORDER BY s.sold_at DESC
        LIMIT 150
        """
    )
    suspend fun getSyncSalesInRange(startMs: Long, endMs: Long): List<SyncSaleRow>

    @Query(
        """
        SELECT
            e.id AS id,
            e.item AS item,
            e.category_name AS category,
            e.total_amount_cents AS amount_cents,
            e.amount_paid_cents AS paid_cents,
            e.status AS status,
            e.expense_date AS expense_date
        FROM expenses e
        WHERE e.expense_date BETWEEN :startMs AND :endMs
           OR e.updated_at BETWEEN :startMs AND :endMs
        UNION ALL
        SELECT
            sp.id AS id,
            COALESCE(sup.name || ' (' || si.invoice_number || ')', 'Supplier Payment ' || sp.reference) AS item,
            'Supplier Payment' AS category,
            sp.amount_cents AS amount_cents,
            sp.amount_cents AS paid_cents,
            'PAID' AS status,
            sp.paid_at AS expense_date
        FROM supplier_payments sp
        LEFT JOIN supplier_invoices si ON si.id = sp.invoice_id
        LEFT JOIN suppliers sup ON sup.id = si.supplier_id
        WHERE sp.paid_at BETWEEN :startMs AND :endMs
        UNION ALL
        SELECT
            ba.id AS id,
            COALESCE(p.name || ' - ' || ba.reason_name, ba.reason_name) AS item,
            COALESCE(NULLIF(ba.reason_name, ''), 'Shrinkage & Trim') AS category,
            CAST((ABS(ba.qty_delta_milli) * ba.unit_cost_cents) / 1000 AS INTEGER) AS amount_cents,
            0 AS paid_cents,
            'INCURRED' AS status,
            ba.created_at AS expense_date
        FROM batch_adjustments ba
        LEFT JOIN products p ON p.id = ba.product_id
        WHERE ba.adjustment_type = 'DECREASE' AND ba.is_reversed = 0 AND ba.created_at BETWEEN :startMs AND :endMs
        ORDER BY expense_date DESC
        LIMIT 250
        """
    )
    suspend fun getSyncExpensesInRange(startMs: Long, endMs: Long): List<SyncExpenseRow>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN s.status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS tx_count,
            COALESCE(SUM(CASE WHEN s.status = 'VOIDED' THEN 1 ELSE 0 END), 0) AS void_count,
            COALESCE(SUM(CASE WHEN s.status = 'VOIDED' THEN s.total_cents ELSE 0 END), 0) AS voided_sales_cents,
            COALESCE(SUM(CASE WHEN s.status = 'COMPLETED' THEN s.subtotal_cents ELSE 0 END), 0) AS gross_sales_cents,
            COALESCE(SUM(CASE WHEN s.status = 'COMPLETED' THEN s.discount_cents ELSE 0 END), 0) AS discount_cents,
            COALESCE(SUM(CASE WHEN s.status = 'COMPLETED' THEN s.total_cents ELSE 0 END), 0) AS net_sales_cents,
            COALESCE(SUM(CASE WHEN s.status = 'COMPLETED' THEN s.total_fifo_cost_cents ELSE 0 END), 0) AS fifo_cogs_cents,
            COALESCE((SELECT COUNT(si.id) FROM sale_items si INNER JOIN sales s2 ON s2.id = si.sale_id WHERE s2.status = 'COMPLETED' AND s2.sold_at BETWEEN :startMs AND :endMs), 0) AS items_sold_count
        FROM sales s
        WHERE s.sold_at BETWEEN :startMs AND :endMs
        """
    )
    suspend fun getDayEndSalesTotals(startMs: Long, endMs: Long): DayEndSalesTotalsRow

    @Query(
        """
        SELECT
            COUNT(si.id) AS invoice_count,
            COALESCE(SUM(si.total_cost_cents), 0) AS total_cost_cents,
            COALESCE(SUM(si.discount_cents), 0) AS discount_cents,
            COALESCE((SELECT COUNT(sii.id) FROM supplier_invoice_items sii INNER JOIN supplier_invoices inv2 ON inv2.id = sii.invoice_id WHERE inv2.received_at BETWEEN :startMs AND :endMs), 0) AS items_received_count
        FROM supplier_invoices si
        WHERE si.received_at BETWEEN :startMs AND :endMs
        """
    )
    suspend fun getDayEndInvoiceTotals(startMs: Long, endMs: Long): DayEndInvoiceTotalsRow

    @Query("SELECT COALESCE(SUM(amount_cents), 0) AS total_cents FROM supplier_payments WHERE paid_at BETWEEN :startMs AND :endMs")
    suspend fun getDayEndSupplierPaymentsTotal(startMs: Long, endMs: Long): ScalarCentsRow

    @Query("SELECT COUNT(id) AS expense_count, COALESCE(SUM(total_amount_cents), 0) AS total_incurred_cents FROM expenses WHERE expense_date BETWEEN :startMs AND :endMs")
    suspend fun getDayEndExpenseTotals(startMs: Long, endMs: Long): DayEndExpenseTotalsRow

    @Query("SELECT COALESCE(SUM(amount_cents), 0) AS total_cents FROM expense_payments WHERE paid_at BETWEEN :startMs AND :endMs")
    suspend fun getDayEndExpensePaymentsTotal(startMs: Long, endMs: Long): ScalarCentsRow

    @Query("SELECT COUNT(id) AS note_count, COALESCE(SUM(total_amount_cents), 0) AS total_amount_cents, COALESCE(SUM(refunded_cents), 0) AS refunded_cents FROM credit_notes WHERE note_type = 'CUSTOMER_RETURN' AND created_at BETWEEN :startMs AND :endMs")
    suspend fun getDayEndCustomerReturnsTotals(startMs: Long, endMs: Long): DayEndCreditNoteTotalsRow

    @Query("SELECT COUNT(id) AS return_count, COALESCE(SUM(refund_amount_cents), 0) AS refund_amount_cents FROM returns_out WHERE created_at BETWEEN :startMs AND :endMs")
    suspend fun getDayEndReturnsOutTotals(startMs: Long, endMs: Long): DayEndReturnsOutTotalsRow

    @Query(
        """
        SELECT
            py.method AS method,
            py.currency_code AS currency_code,
            MAX(py.exchange_rate) AS exchange_rate,
            COALESCE(SUM(py.amount_cents), 0) AS base_cents
        FROM payments py
        INNER JOIN sales s ON s.id = py.sale_id
        WHERE s.status = 'COMPLETED' AND s.sold_at BETWEEN :startMs AND :endMs
        GROUP BY py.method, py.currency_code
        """
    )
    suspend fun getDayEndSalesPaymentBreakdown(startMs: Long, endMs: Long): List<DayEndPaymentCurrencyRow>

    @Query(
        """
        SELECT
            method AS method,
            'USD' AS currency_code,
            1.0 AS exchange_rate,
            COALESCE(SUM(amount_cents), 0) AS base_cents
        FROM supplier_payments
        WHERE paid_at BETWEEN :startMs AND :endMs
        GROUP BY method
        """
    )
    suspend fun getDayEndSupplierPaymentsByMethod(startMs: Long, endMs: Long): List<DayEndPaymentCurrencyRow>

    @Query(
        """
        SELECT
            method AS method,
            'USD' AS currency_code,
            1.0 AS exchange_rate,
            COALESCE(SUM(amount_cents), 0) AS base_cents
        FROM expense_payments
        WHERE paid_at BETWEEN :startMs AND :endMs
        GROUP BY method
        """
    )
    suspend fun getDayEndExpensePaymentsByMethod(startMs: Long, endMs: Long): List<DayEndPaymentCurrencyRow>

    @Query("SELECT * FROM print_jobs ORDER BY created_at DESC LIMIT 50")
    suspend fun getRecentPrintJobs(): List<PrintJobEntity>

    @Query("SELECT * FROM print_jobs WHERE id = :jobId LIMIT 1")
    suspend fun getPrintJobById(jobId: String): PrintJobEntity?

    @Query("SELECT * FROM print_jobs WHERE sale_id = :saleId AND job_type = 'RECEIPT' ORDER BY created_at DESC LIMIT 1")
    suspend fun getReceiptPrintJobForSale(saleId: String): PrintJobEntity?

    @Query("SELECT * FROM print_jobs WHERE status != 'PRINTED' ORDER BY created_at DESC LIMIT 50")
    suspend fun getPendingOrFailedPrintJobs(): List<PrintJobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrintJob(job: PrintJobEntity)

    @Query("UPDATE print_jobs SET status = :status, attempts = attempts + 1, last_error = :error WHERE id = :jobId")
    suspend fun updatePrintJobStatus(jobId: String, status: String, error: String?)

    @Query("DELETE FROM print_jobs")
    suspend fun clearPrintQueue()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackupRecord(backup: LocalBackupEntity)

    @Query("SELECT * FROM local_backups ORDER BY created_at DESC LIMIT 30")
    suspend fun getRecentBackups(): List<LocalBackupEntity>

    @Query("DELETE FROM local_backups WHERE id = :id")
    suspend fun deleteBackupRecord(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSyncPayload(item: SyncOutboxEntity)

    @Query("SELECT * FROM sync_outbox WHERE status IN ('PENDING', 'FAILED') ORDER BY created_at ASC LIMIT 50")
    suspend fun getPendingSyncPayloads(): List<SyncOutboxEntity>

    @Query("UPDATE sync_outbox SET status = 'SENT', sent_at = :sentAt WHERE id = :id")
    suspend fun markSyncSent(id: String, sentAt: Long)

    @Query("UPDATE sync_outbox SET status = 'FAILED', attempts = attempts + 1, last_error = :error WHERE id = :id")
    suspend fun markSyncFailed(id: String, error: String)
}
