package com.freshstock.pos.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    val name: String,
    val phone: String = "",
    @ColumnInfo(name = "tax_id") val taxId: String = "",
    val notes: String = "",
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "supplier_invoices",
    indices = [Index(value = ["received_at"])]
)
data class SupplierInvoiceEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "terminal_id") val terminalId: String,
    @ColumnInfo(name = "supplier_id") val supplierId: String,
    @ColumnInfo(name = "invoice_number") val invoiceNumber: String,
    @ColumnInfo(name = "invoice_date") val invoiceDate: Long,
    @ColumnInfo(name = "received_at") val receivedAt: Long,
    @ColumnInfo(name = "total_cost_cents") val totalCostCents: Long,
    val notes: String = "",
    val status: String = "POSTED",
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "amount_paid_cents", defaultValue = "0") val amountPaidCents: Long = 0L,
    @ColumnInfo(name = "payment_method", defaultValue = "CASH") val paymentMethod: String = "CASH",
    @ColumnInfo(name = "payment_reference", defaultValue = "") val paymentReference: String = "",
    @ColumnInfo(name = "discount_cents", defaultValue = "0") val discountCents: Long = 0L
)

@Entity(
    tableName = "supplier_invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = SupplierInvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoice_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["invoice_id"])]
)
data class SupplierInvoiceItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "invoice_id") val invoiceId: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "description_snapshot") val descriptionSnapshot: String,
    @ColumnInfo(name = "input_qty_milli") val inputQtyMilli: Long,
    @ColumnInfo(name = "input_uom_code") val inputUomCode: String,
    @ColumnInfo(name = "base_qty_received") val baseQtyReceived: Long,
    @ColumnInfo(name = "unit_cost_per_input_cents") val unitCostPerInputCents: Long,
    @ColumnInfo(name = "unit_cost_per_base_cents") val unitCostPerBaseCents: Long,
    @ColumnInfo(name = "line_total_cost_cents") val lineTotalCostCents: Long,
    @ColumnInfo(name = "expiry_date") val expiryDate: Long? = null
)

@Entity(
    tableName = "inventory_batches",
    indices = [Index(value = ["product_id", "branch_id", "status", "received_at", "created_seq"])]
)
data class InventoryBatchEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "source_type") val sourceType: String, // SUPPLIER_INVOICE | OPENING_STOCK | ADJUSTMENT_IN
    @ColumnInfo(name = "source_item_id") val sourceItemId: String? = null,
    @ColumnInfo(name = "batch_code") val batchCode: String,
    @ColumnInfo(name = "received_at") val receivedAt: Long,
    @ColumnInfo(name = "created_seq") val createdSeq: Long,
    @ColumnInfo(name = "expiry_date") val expiryDate: Long? = null,
    @ColumnInfo(name = "initial_base_qty") val initialBaseQty: Long,
    @ColumnInfo(name = "remaining_base_qty") val remainingBaseQty: Long,
    @ColumnInfo(name = "unit_cost_cents") val unitCostCents: Long, // Cents per KG / base UoM
    val status: String = "ACTIVE" // ACTIVE | DEPLETED | EXPIRED
)

@Entity(
    tableName = "stock_movements",
    indices = [Index(value = ["product_id", "created_at"])]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "batch_id") val batchId: String? = null,
    @ColumnInfo(name = "movement_type") val movementType: String, // INVOICE_IN | SALE_FIFO_OUT | VOID_RETURN | SPOILAGE | ADJUSTMENT
    @ColumnInfo(name = "qty_delta") val qtyDelta: Long,
    @ColumnInfo(name = "unit_cost_cents") val unitCostCents: Long,
    @ColumnInfo(name = "reference_id") val referenceId: String? = null,
    val notes: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "supplier_payments",
    indices = [Index(value = ["invoice_id"]), Index(value = ["paid_at"])]
)
data class SupplierPaymentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "invoice_id") val invoiceId: String,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    val method: String = "CASH",
    val reference: String = "",
    @ColumnInfo(name = "paid_at") val paidAt: Long,
    @ColumnInfo(name = "created_by") val createdBy: String
)

@Entity(tableName = "adjustment_reasons")
data class AdjustmentReasonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String = "BOTH", // INCREASE | DECREASE | BOTH
    val description: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "batch_adjustments",
    indices = [Index(value = ["batch_id"]), Index(value = ["product_id"]), Index(value = ["created_at"])]
)
data class BatchAdjustmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "batch_id") val batchId: String,
    @ColumnInfo(name = "batch_code") val batchCode: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "reason_id") val reasonId: String? = null,
    @ColumnInfo(name = "reason_name") val reasonName: String,
    @ColumnInfo(name = "adjustment_type") val adjustmentType: String, // INCREASE | DECREASE
    @ColumnInfo(name = "qty_delta_milli") val qtyDeltaMilli: Long,
    @ColumnInfo(name = "unit_cost_cents") val unitCostCents: Long,
    val notes: String = "",
    @ColumnInfo(name = "is_reversed") val isReversed: Boolean = false,
    @ColumnInfo(name = "reversed_by") val reversedBy: String? = null,
    @ColumnInfo(name = "reversed_at") val reversedAt: Long? = null,
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(tableName = "return_reasons")
data class ReturnReasonEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "returns_out",
    indices = [Index(value = ["batch_id"]), Index(value = ["created_at"])]
)
data class ReturnOutEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "batch_id") val batchId: String,
    @ColumnInfo(name = "batch_code") val batchCode: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "supplier_id") val supplierId: String? = null,
    @ColumnInfo(name = "reason_id") val reasonId: String? = null,
    @ColumnInfo(name = "reason_name") val reasonName: String,
    @ColumnInfo(name = "qty_milli") val qtyMilli: Long,
    @ColumnInfo(name = "unit_cost_cents") val unitCostCents: Long,
    @ColumnInfo(name = "refund_amount_cents") val refundAmountCents: Long,
    val notes: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "credit_notes",
    indices = [Index(value = ["created_at"]), Index(value = ["sale_id"]), Index(value = ["supplier_id"])]
)
data class CreditNoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "note_number") val noteNumber: String,
    @ColumnInfo(name = "note_type") val noteType: String, // CUSTOMER_RETURN | SUPPLIER_CREDIT
    @ColumnInfo(name = "sale_id") val saleId: String? = null,
    @ColumnInfo(name = "receipt_number") val receiptNumber: String? = null,
    @ColumnInfo(name = "supplier_id") val supplierId: String? = null,
    @ColumnInfo(name = "invoice_id") val invoiceId: String? = null,
    @ColumnInfo(name = "return_out_id") val returnOutId: String? = null,
    @ColumnInfo(name = "reason_name") val reasonName: String,
    @ColumnInfo(name = "total_amount_cents") val totalAmountCents: Long,
    @ColumnInfo(name = "refunded_cents") val refundedCents: Long = 0L,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "USD",
    @ColumnInfo(name = "exchange_rate") val exchangeRate: Double = 1.0,
    val notes: String = "",
    val status: String = "CLEARED", // OPEN | CLEARED
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "credit_note_items",
    foreignKeys = [
        ForeignKey(
            entity = CreditNoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["credit_note_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["credit_note_id"])]
)
data class CreditNoteItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "credit_note_id") val creditNoteId: String,
    @ColumnInfo(name = "sale_item_id") val saleItemId: String? = null,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "product_name") val productName: String,
    @ColumnInfo(name = "qty_milli") val qtyMilli: Long,
    @ColumnInfo(name = "unit_price_cents") val unitPriceCents: Long,
    @ColumnInfo(name = "line_total_cents") val lineTotalCents: Long,
    val restocked: Boolean = true
)

@Entity(
    tableName = "stock_transfers",
    indices = [Index(value = ["reference"]), Index(value = ["dispatched_at"])]
)
data class StockTransferEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    val reference: String,
    val direction: String = "OUTGOING", // OUTGOING | INCOMING
    @ColumnInfo(name = "source_branch_name") val sourceBranchName: String,
    @ColumnInfo(name = "source_branch_code") val sourceBranchCode: String = "",
    @ColumnInfo(name = "destination_branch_name") val destinationBranchName: String,
    @ColumnInfo(name = "destination_branch_code") val destinationBranchCode: String = "",
    val status: String = "DISPATCHED", // DISPATCHED | RECEIVED | PARTIAL_RECEIPT | CANCELLED
    @ColumnInfo(name = "dispatched_by") val dispatchedBy: String,
    @ColumnInfo(name = "dispatched_at") val dispatchedAt: Long,
    @ColumnInfo(name = "received_by") val receivedBy: String? = null,
    @ColumnInfo(name = "received_at") val receivedAt: Long? = null,
    @ColumnInfo(name = "carrier_driver") val carrierDriver: String = "",
    @ColumnInfo(name = "vehicle_reg") val vehicleReg: String = "",
    val notes: String = "",
    @ColumnInfo(name = "inspection_notes") val inspectionNotes: String = ""
)

@Entity(
    tableName = "stock_transfer_items",
    foreignKeys = [
        ForeignKey(
            entity = StockTransferEntity::class,
            parentColumns = ["id"],
            childColumns = ["transfer_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["transfer_id"])]
)
data class StockTransferItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "transfer_id") val transferId: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "product_name") val productName: String,
    @ColumnInfo(name = "batch_id") val batchId: String? = null,
    @ColumnInfo(name = "batch_code") val batchCode: String = "",
    @ColumnInfo(name = "expiry_date") val expiryDate: Long? = null,
    @ColumnInfo(name = "unit_cost_cents") val unitCostCents: Long,
    @ColumnInfo(name = "sell_price_cents") val sellPriceCents: Long,
    @ColumnInfo(name = "qty_dispatched_milli") val qtyDispatchedMilli: Long,
    @ColumnInfo(name = "qty_received_milli") val qtyReceivedMilli: Long? = null,
    @ColumnInfo(name = "discrepancy_reason") val discrepancyReason: String = ""
)
