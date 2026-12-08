package com.freshstock.pos.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.freshstock.pos.data.local.entity.AlertDismissalEntity
import com.freshstock.pos.data.local.entity.ExpenseCategoryEntity
import com.freshstock.pos.data.local.entity.ExpenseEntity
import com.freshstock.pos.data.local.entity.ExpensePaymentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense_categories WHERE is_active = 1 ORDER BY name ASC")
    fun observeActiveExpenseCategories(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories ORDER BY name ASC")
    fun observeAllExpenseCategories(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun getCategoryByNameIgnoreCase(name: String): ExpenseCategoryEntity?

    @Query("SELECT * FROM expense_categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: String): ExpenseCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenseCategory(category: ExpenseCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenseCategories(categories: List<ExpenseCategoryEntity>)

    @Query("UPDATE expenses SET category_id = :newCatId, category_name = :newName, updated_at = :updatedAt WHERE category_id = :catId")
    suspend fun updateCategoryNameOnExpenses(catId: String, newCatId: String?, newName: String, updatedAt: Long)

    @Query("DELETE FROM expense_categories WHERE id = :categoryId")
    suspend fun deleteExpenseCategory(categoryId: String)

    @Query("SELECT * FROM expenses ORDER BY expense_date DESC, created_at DESC LIMIT 300")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY expense_date DESC, created_at DESC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE is_recurring = 1 AND next_due_date IS NOT NULL AND next_due_date <= :nowMs")
    suspend fun getDueRecurringExpenses(nowMs: Long): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Query("UPDATE expenses SET amount_paid_cents = :amountPaidCents, status = :status, updated_at = :updatedAt WHERE id = :expenseId")
    suspend fun updateExpensePaymentSummary(expenseId: String, amountPaidCents: Long, status: String, updatedAt: Long)

    @Query("UPDATE expenses SET next_due_date = :nextDueDate, updated_at = :updatedAt WHERE id = :expenseId")
    suspend fun updateNextDueDate(expenseId: String, nextDueDate: Long?, updatedAt: Long)

    @Query("UPDATE expenses SET is_recurring = :isRecurring, recurrence_frequency = :frequency, recurrence_interval_days = :intervalDays, next_due_date = :nextDueDate, auto_mark_paid = :autoMarkPaid, default_payment_method = :defaultMethod, updated_at = :updatedAt WHERE id = :expenseId")
    suspend fun updateExpenseRecurrence(
        expenseId: String,
        isRecurring: Boolean,
        frequency: String,
        intervalDays: Int,
        nextDueDate: Long?,
        autoMarkPaid: Boolean,
        defaultMethod: String,
        updatedAt: Long
    )

    @Query("SELECT * FROM expense_payments ORDER BY paid_at DESC LIMIT 400")
    fun observeExpensePayments(): Flow<List<ExpensePaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpensePayment(payment: ExpensePaymentEntity)

    // Alert Dismissals
    @Query("SELECT * FROM alert_dismissals ORDER BY dismissed_at DESC")
    fun observeDismissedAlerts(): Flow<List<AlertDismissalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun dismissAlert(dismissal: AlertDismissalEntity)

    @Query("DELETE FROM alert_dismissals WHERE alert_key = :alertKey")
    suspend fun restoreAlert(alertKey: String)

    @Query("DELETE FROM alert_dismissals")
    suspend fun clearAllDismissals()
}
