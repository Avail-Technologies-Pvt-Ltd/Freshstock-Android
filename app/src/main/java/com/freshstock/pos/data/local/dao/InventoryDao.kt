package com.freshstock.pos.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.freshstock.pos.data.local.entity.AdjustmentReasonEntity
import com.freshstock.pos.data.local.entity.BatchAdjustmentEntity
import com.freshstock.pos.data.local.entity.CreditNoteEntity
import com.freshstock.pos.data.local.entity.CreditNoteItemEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ReturnOutEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.StockMovementEntity
import com.freshstock.pos.data.local.entity.StockTransferEntity
import com.freshstock.pos.data.local.entity.StockTransferItemEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceItemEntity
import com.freshstock.pos.data.local.entity.SupplierPaymentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {
    @Query("SELECT * FROM suppliers WHERE is_active = 1 ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun getSupplierByNameIgnoreCase(name: String): SupplierEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSuppliers(items: List<SupplierEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoice(invoice: SupplierInvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoiceItems(items: List<SupplierInvoiceItemEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBatches(batches: List<InventoryBatchEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatches(batches: List<InventoryBatchEntity>)

    @Query("SELECT * FROM inventory_batches WHERE branch_id = :branchId ORDER BY received_at ASC, created_seq ASC")
    suspend fun getAllBatchesOnce(branchId: String): List<InventoryBatchEntity>

    @Query("SELECT * FROM inventory_batches WHERE branch_id = :branchId AND LOWER(TRIM(batch_code)) = LOWER(TRIM(:batchCode)) LIMIT 1")
    suspend fun getBatchByCodeIgnoreCase(branchId: String, batchCode: String): InventoryBatchEntity?

    @Query("DELETE FROM inventory_batches WHERE branch_id = :branchId")
    suspend fun deleteAllBatchesForBranch(branchId: String)

    /**
     * Strict FIFO ordering: oldest received_at first, then deterministic created_seq.
     */
    @Query(
        """
        SELECT * FROM inventory_batches
        WHERE product_id = :productId
          AND branch_id = :branchId
          AND status = 'ACTIVE'
          AND remaining_base_qty > 0
        ORDER BY received_at ASC, created_seq ASC
        """
    )
    suspend fun getActiveFifoBatches(productId: String, branchId: String): List<InventoryBatchEntity>

    @Query("SELECT * FROM inventory_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatchById(batchId: String): InventoryBatchEntity?

    @Query(
        """
        UPDATE inventory_batches
        SET remaining_base_qty = :remainingQty,
            status = CASE WHEN :remainingQty <= 0 THEN 'DEPLETED' ELSE 'ACTIVE' END
        WHERE id = :batchId
        """
    )
    suspend fun updateBatchRemaining(batchId: String, remainingQty: Long)

    @Query("SELECT * FROM inventory_batches WHERE branch_id = :branchId ORDER BY received_at ASC, created_seq ASC")
    fun observeAllBatches(branchId: String): Flow<List<InventoryBatchEntity>>

    @Query(
        """
        SELECT * FROM inventory_batches
        WHERE branch_id = :branchId
          AND status = 'ACTIVE'
          AND remaining_base_qty > 0
          AND expiry_date IS NOT NULL
        ORDER BY expiry_date ASC
        """
    )
    suspend fun getActiveBatchesWithExpiry(branchId: String): List<InventoryBatchEntity>

    @Query("SELECT * FROM supplier_invoices ORDER BY received_at DESC LIMIT 100")
    fun observeRecentInvoices(): Flow<List<SupplierInvoiceEntity>>

    @Query("SELECT * FROM supplier_invoice_items WHERE invoice_id = :invoiceId")
    suspend fun getItemsForInvoice(invoiceId: String): List<SupplierInvoiceItemEntity>

    @Query("SELECT * FROM supplier_invoice_items ORDER BY rowid DESC LIMIT 400")
    fun observeRecentInvoiceItems(): Flow<List<SupplierInvoiceItemEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY created_at DESC LIMIT :limit")
    fun observeRecentStockMovements(limit: Int = 300): Flow<List<StockMovementEntity>>

    @Query("UPDATE inventory_batches SET status = :status WHERE id = :batchId")
    suspend fun updateBatchStatus(batchId: String, status: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockMovements(movements: List<StockMovementEntity>)

    // ─── Invoice Payments ───────────────────────────────────────────────
    @Query("SELECT * FROM supplier_invoices WHERE id = :invoiceId LIMIT 1")
    suspend fun getInvoiceById(invoiceId: String): SupplierInvoiceEntity?

    @Query("UPDATE supplier_invoices SET amount_paid_cents = :amountPaidCents, status = :status WHERE id = :invoiceId")
    suspend fun updateInvoicePaymentSummary(invoiceId: String, amountPaidCents: Long, status: String)

    @Query("SELECT * FROM supplier_payments ORDER BY paid_at DESC LIMIT 300")
    fun observeSupplierPayments(): Flow<List<SupplierPaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSupplierPayment(payment: SupplierPaymentEntity)

    // ─── Adjustment Reasons & Batch Adjustments Audit Log ───────────────
    @Query("SELECT * FROM adjustment_reasons ORDER BY name ASC")
    fun observeAdjustmentReasons(): Flow<List<AdjustmentReasonEntity>>

    @Query("SELECT * FROM adjustment_reasons")
    suspend fun getAdjustmentReasons(): List<AdjustmentReasonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdjustmentReason(reason: AdjustmentReasonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdjustmentReasons(reasons: List<AdjustmentReasonEntity>)

    @Query("SELECT * FROM batch_adjustments ORDER BY created_at DESC LIMIT 300")
    fun observeBatchAdjustments(): Flow<List<BatchAdjustmentEntity>>

    @Query("SELECT * FROM batch_adjustments WHERE id = :adjustmentId LIMIT 1")
    suspend fun getBatchAdjustmentById(adjustmentId: String): BatchAdjustmentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBatchAdjustment(adj: BatchAdjustmentEntity)

    @Query("UPDATE batch_adjustments SET is_reversed = 1, reversed_by = :reversedBy, reversed_at = :reversedAt WHERE id = :adjustmentId")
    suspend fun markBatchAdjustmentReversed(adjustmentId: String, reversedBy: String, reversedAt: Long)

    // ─── Return Reasons, Returns Out & Credit Notes ─────────────────────
    @Query("SELECT * FROM return_reasons ORDER BY name ASC")
    fun observeReturnReasons(): Flow<List<ReturnReasonEntity>>

    @Query("SELECT * FROM return_reasons")
    suspend fun getReturnReasons(): List<ReturnReasonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReturnReason(reason: ReturnReasonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReturnReasons(reasons: List<ReturnReasonEntity>)

    @Query("SELECT * FROM returns_out ORDER BY created_at DESC LIMIT 300")
    fun observeReturnsOut(): Flow<List<ReturnOutEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReturnOut(ret: ReturnOutEntity)

    @Query("SELECT * FROM credit_notes ORDER BY created_at DESC LIMIT 300")
    fun observeCreditNotes(): Flow<List<CreditNoteEntity>>

    @Query("SELECT * FROM credit_note_items ORDER BY rowid DESC LIMIT 500")
    fun observeCreditNoteItems(): Flow<List<CreditNoteItemEntity>>

    @Query("SELECT * FROM credit_notes WHERE id = :noteId LIMIT 1")
    suspend fun getCreditNoteById(noteId: String): CreditNoteEntity?

    @Query("UPDATE credit_notes SET refunded_cents = :refundedCents, status = :status WHERE id = :noteId")
    suspend fun updateCreditNoteRefund(noteId: String, refundedCents: Long, status: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCreditNote(note: CreditNoteEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCreditNoteItems(items: List<CreditNoteItemEntity>)

    // ─── Inter-Branch Stock Transfers ───────────────────────────────────
    @Query("SELECT * FROM stock_transfers ORDER BY dispatched_at DESC LIMIT 200")
    fun observeStockTransfers(): Flow<List<StockTransferEntity>>

    @Query("SELECT * FROM stock_transfer_items ORDER BY rowid DESC LIMIT 600")
    fun observeStockTransferItems(): Flow<List<StockTransferItemEntity>>

    @Query("SELECT * FROM stock_transfers WHERE id = :transferId LIMIT 1")
    suspend fun getStockTransferById(transferId: String): StockTransferEntity?

    @Query("SELECT * FROM stock_transfer_items WHERE transfer_id = :transferId")
    suspend fun getStockTransferItems(transferId: String): List<StockTransferItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockTransfer(transfer: StockTransferEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockTransferItems(items: List<StockTransferItemEntity>)

    @Query("UPDATE stock_transfers SET status = :status, received_by = :receivedBy, received_at = :receivedAt, inspection_notes = :inspectionNotes WHERE id = :transferId")
    suspend fun updateStockTransferStatus(
        transferId: String,
        status: String,
        receivedBy: String?,
        receivedAt: Long?,
        inspectionNotes: String
    )

    @Query("UPDATE stock_transfer_items SET qty_received_milli = :qtyReceivedMilli, discrepancy_reason = :discrepancyReason WHERE id = :itemId")
    suspend fun updateStockTransferItemReceipt(
        itemId: String,
        qtyReceivedMilli: Long,
        discrepancyReason: String
    )
}
