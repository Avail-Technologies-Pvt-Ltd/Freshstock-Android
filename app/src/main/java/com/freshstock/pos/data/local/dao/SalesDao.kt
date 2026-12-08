package com.freshstock.pos.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.freshstock.pos.data.local.entity.PaymentEntity
import com.freshstock.pos.data.local.entity.SaleEntity
import com.freshstock.pos.data.local.entity.SaleItemBatchAllocationEntity
import com.freshstock.pos.data.local.entity.SaleItemEntity
import com.freshstock.pos.data.local.entity.ShiftEntity
import kotlinx.coroutines.flow.Flow

data class SaleItemWithHeaderRow(
    val id: String,
    @ColumnInfo(name = "sale_id") val saleId: String,
    @ColumnInfo(name = "receipt_number") val receiptNumber: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "product_name") val productName: String,
    @ColumnInfo(name = "input_qty_milli") val inputQtyMilli: Long,
    @ColumnInfo(name = "input_uom_code") val inputUomCode: String,
    @ColumnInfo(name = "base_qty_sold") val baseQtySold: Long,
    @ColumnInfo(name = "unit_price_cents") val unitPriceCents: Long,
    @ColumnInfo(name = "line_total_cents") val lineTotalCents: Long,
    @ColumnInfo(name = "fifo_cost_cents") val fifoCostCents: Long,
    @ColumnInfo(name = "sale_status") val saleStatus: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "exchange_rate") val exchangeRate: Double,
    @ColumnInfo(name = "sold_at") val soldAt: Long,
    @ColumnInfo(name = "cashier_id") val cashierId: String
)

data class PaymentWithReceiptRow(
    val id: String,
    @ColumnInfo(name = "sale_id") val saleId: String,
    @ColumnInfo(name = "receipt_number") val receiptNumber: String,
    val method: String,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "tendered_cents") val tenderedCents: Long?,
    @ColumnInfo(name = "change_given_cents") val changeGivenCents: Long?,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "exchange_rate") val exchangeRate: Double,
    @ColumnInfo(name = "sale_status") val saleStatus: String,
    @ColumnInfo(name = "paid_at") val paidAt: Long
)

@Dao
interface SalesDao {
    @Query("SELECT * FROM shifts WHERE closed_at IS NULL ORDER BY opened_at DESC LIMIT 1")
    suspend fun getOpenShift(): ShiftEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertShift(shift: ShiftEntity)

    @Query("UPDATE shifts SET closed_by = :closedBy, expected_cash_cents = :expectedCashCents, counted_cash_cents = :countedCashCents, closed_at = :closedAt WHERE id = :shiftId")
    suspend fun closeShift(
        shiftId: String,
        closedBy: String,
        expectedCashCents: Long,
        countedCashCents: Long,
        closedAt: Long
    )

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBatchAllocations(allocations: List<SaleItemBatchAllocationEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSaleItems(items: List<SaleItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayments(payments: List<PaymentEntity>)

    @Query("SELECT * FROM sales ORDER BY sold_at DESC")
    suspend fun getAllSalesOnce(): List<SaleEntity>

    @Query("SELECT * FROM sales WHERE LOWER(TRIM(receipt_number)) = LOWER(TRIM(:receiptNumber)) LIMIT 1")
    suspend fun getSaleByReceiptNumberIgnoreCase(receiptNumber: String): SaleEntity?

    @Query("SELECT * FROM payments ORDER BY paid_at DESC")
    suspend fun getAllPaymentsOnce(): List<PaymentEntity>

    @Query(
        """
        SELECT
            si.id AS id,
            si.sale_id AS sale_id,
            s.receipt_number AS receipt_number,
            si.product_id AS product_id,
            si.product_name AS product_name,
            si.input_qty_milli AS input_qty_milli,
            si.input_uom_code AS input_uom_code,
            si.base_qty_sold AS base_qty_sold,
            si.unit_price_cents AS unit_price_cents,
            si.line_total_cents AS line_total_cents,
            si.fifo_cost_cents AS fifo_cost_cents,
            s.status AS sale_status,
            s.currency_code AS currency_code,
            s.exchange_rate AS exchange_rate,
            s.sold_at AS sold_at,
            s.cashier_id AS cashier_id
        FROM sale_items si
        INNER JOIN sales s ON s.id = si.sale_id
        ORDER BY s.sold_at DESC
        """
    )
    suspend fun getAllSaleItemsWithHeaderOnce(): List<SaleItemWithHeaderRow>

    @Query("DELETE FROM payments WHERE sale_id = :saleId")
    suspend fun deletePaymentsForSale(saleId: String)

    @Query("DELETE FROM sale_items")
    suspend fun deleteAllSaleItems()

    @Query("DELETE FROM sales")
    suspend fun deleteAllSales()

    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun getSaleById(saleId: String): SaleEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM sales WHERE receipt_number = :receiptNumber)")
    suspend fun receiptNumberExists(receiptNumber: String): Boolean

    @Query("SELECT * FROM sale_items WHERE sale_id = :saleId")
    suspend fun getSaleItems(saleId: String): List<SaleItemEntity>

    @Query("SELECT * FROM sale_item_batch_allocations WHERE sale_item_id = :saleItemId")
    suspend fun getAllocationsForSaleItem(saleItemId: String): List<SaleItemBatchAllocationEntity>

    @Query("SELECT * FROM payments WHERE sale_id = :saleId")
    suspend fun getPaymentsForSale(saleId: String): List<PaymentEntity>

    @Query("UPDATE sales SET status = 'VOIDED', void_reason = :reason WHERE id = :saleId")
    suspend fun markSaleVoided(saleId: String, reason: String)

    @Query("SELECT * FROM sales ORDER BY sold_at DESC LIMIT :limit")
    fun observeRecentSales(limit: Int = 200): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE sold_at BETWEEN :startMs AND :endMs ORDER BY sold_at DESC")
    suspend fun getSalesInRange(startMs: Long, endMs: Long): List<SaleEntity>

    @Query(
        """
        SELECT
            si.id AS id,
            si.sale_id AS sale_id,
            s.receipt_number AS receipt_number,
            si.product_id AS product_id,
            si.product_name AS product_name,
            si.input_qty_milli AS input_qty_milli,
            si.input_uom_code AS input_uom_code,
            si.base_qty_sold AS base_qty_sold,
            si.unit_price_cents AS unit_price_cents,
            si.line_total_cents AS line_total_cents,
            si.fifo_cost_cents AS fifo_cost_cents,
            s.status AS sale_status,
            s.currency_code AS currency_code,
            s.exchange_rate AS exchange_rate,
            s.sold_at AS sold_at,
            s.cashier_id AS cashier_id
        FROM sale_items si
        INNER JOIN sales s ON s.id = si.sale_id
        ORDER BY s.sold_at DESC
        LIMIT :limit
        """
    )
    fun observeAllSaleItems(limit: Int = 400): Flow<List<SaleItemWithHeaderRow>>

    @Query(
        """
        SELECT
            p.id AS id,
            p.sale_id AS sale_id,
            s.receipt_number AS receipt_number,
            p.method AS method,
            p.amount_cents AS amount_cents,
            p.tendered_cents AS tendered_cents,
            p.change_given_cents AS change_given_cents,
            p.currency_code AS currency_code,
            p.exchange_rate AS exchange_rate,
            s.status AS sale_status,
            p.paid_at AS paid_at
        FROM payments p
        INNER JOIN sales s ON s.id = p.sale_id
        ORDER BY p.paid_at DESC
        LIMIT :limit
        """
    )
    fun observeRecentPayments(limit: Int = 300): Flow<List<PaymentWithReceiptRow>>
}
