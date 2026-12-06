package com.freshstock.pos.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "expense_categories")
data class ExpenseCategoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "expenses",
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["expense_date"]),
        Index(value = ["next_due_date"])
    ]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    val item: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "category_name") val categoryName: String,
    val vendor: String = "",
    @ColumnInfo(name = "total_amount_cents") val totalAmountCents: Long,
    @ColumnInfo(name = "amount_paid_cents") val amountPaidCents: Long = 0L,
    val status: String = "UNPAID", // UNPAID | PARTIAL | PAID
    @ColumnInfo(name = "expense_date") val expenseDate: Long,
    val notes: String = "",
    @ColumnInfo(name = "is_recurring") val isRecurring: Boolean = false,
    @ColumnInfo(name = "recurrence_frequency") val recurrenceFrequency: String = "NONE", // NONE | DAILY | WEEKLY | MONTHLY | CUSTOM_DAYS
    @ColumnInfo(name = "recurrence_interval_days") val recurrenceIntervalDays: Int = 30,
    @ColumnInfo(name = "next_due_date") val nextDueDate: Long? = null,
    @ColumnInfo(name = "auto_mark_paid") val autoMarkPaid: Boolean = false,
    @ColumnInfo(name = "default_payment_method") val defaultPaymentMethod: String = "CASH",
    @ColumnInfo(name = "parent_expense_id") val parentExpenseId: String? = null,
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "expense_payments",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expense_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["expense_id"]),
        Index(value = ["paid_at"])
    ]
)
data class ExpensePaymentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "expense_id") val expenseId: String,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    val method: String = "CASH",
    val reference: String = "",
    @ColumnInfo(name = "paid_at") val paidAt: Long,
    @ColumnInfo(name = "created_by") val createdBy: String
)

@Entity(tableName = "alert_dismissals")
data class AlertDismissalEntity(
    @PrimaryKey @ColumnInfo(name = "alert_key") val alertKey: String,
    @ColumnInfo(name = "alert_type") val alertType: String, // EXPIRY | STOCK
    @ColumnInfo(name = "dismissed_at") val dismissedAt: Long
)
