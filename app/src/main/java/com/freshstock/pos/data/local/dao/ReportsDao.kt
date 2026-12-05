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
    @ColumnInfo(name = "fifo_cogs_cents") val fifoCogsCents: Long
)

@Dao
interface ReportsDao {
    @Query("SELECT * FROM device_config WHERE id = 1 LIMIT 1")
    suspend fun getDeviceConfig(): DeviceConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDeviceConfig(config: DeviceConfigEntity)

    @Query("UPDATE device_config SET next_receipt_seq = next_receipt_seq + 1 WHERE id = 1")
    suspend fun incrementReceiptSeq()

    @Query("UPDATE device_config SET next_batch_seq = next_batch_seq + 1 WHERE id = 1")
    suspend fun incrementBatchSeq()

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
            COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN total_fifo_cost_cents ELSE 0 END), 0) AS fifo_cogs_cents
        FROM sales
        WHERE sold_at BETWEEN :startMs AND :endMs
        """
    )
    suspend fun getSalesKpiInRange(startMs: Long, endMs: Long): SalesKpiSummaryRow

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
