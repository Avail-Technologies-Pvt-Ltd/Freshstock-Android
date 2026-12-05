package com.freshstock.pos.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "shifts")
data class ShiftEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "terminal_id") val terminalId: String,
    @ColumnInfo(name = "opened_by") val openedBy: String,
    @ColumnInfo(name = "closed_by") val closedBy: String? = null,
    @ColumnInfo(name = "opening_float_cents") val openingFloatCents: Long = 0L,
    @ColumnInfo(name = "expected_cash_cents") val expectedCashCents: Long? = null,
    @ColumnInfo(name = "counted_cash_cents") val countedCashCents: Long? = null,
    @ColumnInfo(name = "opened_at") val openedAt: Long,
    @ColumnInfo(name = "closed_at") val closedAt: Long? = null,
    @ColumnInfo(name = "summary_synced") val summarySynced: Boolean = false
)

@Entity(
    tableName = "sales",
    indices = [
        Index(value = ["receipt_number"], unique = true),
        Index(value = ["sold_at"]),
        Index(value = ["shift_id"])
    ]
)
data class SaleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "terminal_id") val terminalId: String,
    @ColumnInfo(name = "shift_id") val shiftId: String,
    @ColumnInfo(name = "cashier_id") val cashierId: String,
    @ColumnInfo(name = "receipt_number") val receiptNumber: String,
    @ColumnInfo(name = "subtotal_cents") val subtotalCents: Long,
    @ColumnInfo(name = "discount_cents") val discountCents: Long = 0L,
    @ColumnInfo(name = "tax_cents") val taxCents: Long = 0L,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
    @ColumnInfo(name = "total_fifo_cost_cents") val totalFifoCostCents: Long,
    val status: String = "COMPLETED", // COMPLETED | VOIDED
    @ColumnInfo(name = "void_reason") val voidReason: String? = null,
    @ColumnInfo(name = "sold_at") val soldAt: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "USD") val currencyCode: String = "USD",
    @ColumnInfo(name = "exchange_rate", defaultValue = "1.0") val exchangeRate: Double = 1.0,
    @ColumnInfo(name = "display_total_cents", defaultValue = "0") val displayTotalCents: Long = totalCents
)

@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["sale_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sale_id"]), Index(value = ["product_id"])]
)
data class SaleItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "sale_id") val saleId: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "product_name") val productName: String,
    @ColumnInfo(name = "description_snapshot") val descriptionSnapshot: String,
    @ColumnInfo(name = "input_qty_milli") val inputQtyMilli: Long,
    @ColumnInfo(name = "input_uom_code") val inputUomCode: String,
    @ColumnInfo(name = "base_qty_sold") val baseQtySold: Long,
    @ColumnInfo(name = "unit_price_cents") val unitPriceCents: Long,
    @ColumnInfo(name = "tax_cents") val taxCents: Long = 0L,
    @ColumnInfo(name = "line_total_cents") val lineTotalCents: Long,
    @ColumnInfo(name = "fifo_cost_cents") val fifoCostCents: Long
)

@Entity(
    tableName = "sale_item_batch_allocations",
    foreignKeys = [
        ForeignKey(
            entity = SaleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["sale_item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sale_item_id"]), Index(value = ["batch_id"])]
)
data class SaleItemBatchAllocationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "sale_item_id") val saleItemId: String,
    @ColumnInfo(name = "batch_id") val batchId: String? = null,
    @ColumnInfo(name = "allocated_qty") val allocatedQty: Long,
    @ColumnInfo(name = "unit_cost_cents") val unitCostCents: Long,
    @ColumnInfo(name = "cost_total_cents") val costTotalCents: Long
)

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["sale_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sale_id"])]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "sale_id") val saleId: String,
    val method: String, // CASH | CARD | MOBILE_MONEY | CREDIT_TAB
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "tendered_cents") val tenderedCents: Long? = null,
    @ColumnInfo(name = "change_given_cents") val changeGivenCents: Long? = null,
    val reference: String? = null,
    @ColumnInfo(name = "paid_at") val paidAt: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "USD") val currencyCode: String = "USD",
    @ColumnInfo(name = "exchange_rate", defaultValue = "1.0") val exchangeRate: Double = 1.0
)
