package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freshstock.pos.data.local.entity.ExpenseCategoryEntity
import com.freshstock.pos.data.local.entity.ExpenseEntity
import com.freshstock.pos.data.local.entity.ExpensePaymentEntity
import com.freshstock.pos.ui.components.FreshDatePickerField
import com.freshstock.pos.ui.components.FreshSweetConfirmDialog
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.SearchablePickerField
import com.freshstock.pos.ui.components.SweetAlertType
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun ExpensesPane(
    expenseCategories: List<ExpenseCategoryEntity>,
    expenses: List<ExpenseEntity>,
    expensePayments: List<ExpensePaymentEntity>,
    currencyCode: String,
    onSaveExpense: (
        categoryId: String?,
        categoryNameInput: String,
        item: String,
        vendor: String,
        totalAmountCents: Long,
        initialPaidCents: Long,
        paymentMethod: String,
        paymentReference: String,
        expenseDate: Long,
        notes: String,
        isRecurring: Boolean,
        recurrenceFrequency: String,
        recurrenceIntervalDays: Int,
        autoMarkPaid: Boolean,
        paidAt: Long
    ) -> Unit,
    onAddExpensePayment: (expenseId: String, amountCents: Long, method: String, reference: String, paidAt: Long) -> Unit,
    onUpdateExpenseRecurrence: (
        expenseId: String,
        isRecurring: Boolean,
        frequency: String,
        intervalDays: Int,
        autoMarkPaid: Boolean,
        defaultMethod: String
    ) -> Unit,
    onSaveExpenseCategory: (categoryId: String?, name: String, description: String) -> Unit,
    onDeleteExpenseCategory: (categoryId: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showManageCategoriesDialog by remember { mutableStateOf(false) }
    var inspectingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var payExpenseTarget by remember { mutableStateOf<ExpenseEntity?>(null) }

    val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val paymentsByExpense = remember(expensePayments) { expensePayments.groupBy { it.expenseId } }

    val filteredExpenses = remember(expenses, searchQuery, selectedCategoryFilter, statusFilter) {
        expenses.filter { exp ->
            val catOk = selectedCategoryFilter == null ||
                exp.categoryId == selectedCategoryFilter ||
                exp.categoryName.equals(selectedCategoryFilter, ignoreCase = true)
            val statusOk = when (statusFilter) {
                "ALL" -> true
                "RECURRING" -> exp.isRecurring
                else -> exp.status.equals(statusFilter, ignoreCase = true)
            }
            val qOk = searchQuery.isBlank() ||
                exp.item.contains(searchQuery, ignoreCase = true) ||
                exp.categoryName.contains(searchQuery, ignoreCase = true) ||
                exp.vendor.contains(searchQuery, ignoreCase = true) ||
                exp.notes.contains(searchQuery, ignoreCase = true)
            catOk && statusOk && qOk
        }
    }

    val totalAmountCents = remember(filteredExpenses) { filteredExpenses.sumOf { it.totalAmountCents } }
    val totalPaidCents = remember(filteredExpenses) { filteredExpenses.sumOf { it.amountPaidCents } }
    val totalBalanceCents = (totalAmountCents - totalPaidCents).coerceAtLeast(0L)
    val recurringCount = remember(expenses) { expenses.count { it.isRecurring } }
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(listState)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // KPI Summary Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpenseKpiCard("Expenses Shown", "${filteredExpenses.size}", FreshStockColors.NavyDark, Modifier.weight(1f))
                ExpenseKpiCard("Total Billed", "$currencyCode %.2f".format(Locale.US, totalAmountCents / 100.0), FreshStockColors.NavyMid, Modifier.weight(1f))
                ExpenseKpiCard("Total Paid", "$currencyCode %.2f".format(Locale.US, totalPaidCents / 100.0), FreshStockColors.GreenPrimary, Modifier.weight(1f))
                ExpenseKpiCard(
                    "Balance Unpaid",
                    "$currencyCode %.2f".format(Locale.US, totalBalanceCents / 100.0),
                    if (totalBalanceCents > 0L) FreshStockColors.WarningAmber else FreshStockColors.GreenPrimary,
                    Modifier.weight(1f)
                )
                ExpenseKpiCard("Recurring Rules", "$recurringCount active", FreshStockColors.GreenTeal, Modifier.weight(0.9f))
            }
        }

        // Action Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search expenses by item, category, vendor...") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { showManageCategoriesDialog = true },
                    shape = ContinuousRoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Categories (${expenseCategories.size})", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { showAddExpenseDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    shape = ContinuousRoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Record Expense", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }

        // Status + Category Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "ALL" to "All Expenses",
                        "UNPAID" to "Unpaid",
                        "PARTIAL" to "Partial",
                        "PAID" to "Paid",
                        "RECURRING" to "Recurring"
                    ).forEach { (code, label) ->
                        FilterChip(
                            selected = statusFilter == code,
                            onClick = { statusFilter = code },
                            label = { Text(label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                if (expenseCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategoryFilter == null,
                            onClick = { selectedCategoryFilter = null },
                            label = { Text("All Categories", maxLines = 1, softWrap = false) }
                        )
                        expenseCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryFilter == cat.id,
                                onClick = {
                                    selectedCategoryFilter = if (selectedCategoryFilter == cat.id) null else cat.id
                                },
                                label = { Text(cat.name, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        }

        // Table Header
        item {
            Surface(
                shape = ContinuousRoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                color = FreshStockColors.NavyDark,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("EXPENSE ITEM", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.45f))
                    Text("CATEGORY", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.05f))
                    Text("DATE", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.85f))
                    Text("TOTAL", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.85f))
                    Text("PAID", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.85f))
                    Text("BALANCE", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.85f))
                    Text("STATUS & PAY", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.25f))
                }
            }
        }

        if (filteredExpenses.isEmpty()) {
            item {
                Surface(
                    color = FreshStockColors.GlassSurface,
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    shape = ContinuousRoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "No expenses recorded for this filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            "Click '+ Record Expense' to log utilities, rent, packaging, or transport.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filteredExpenses, key = { it.id }) { exp ->
                val balanceCents = (exp.totalAmountCents - exp.amountPaidCents).coerceAtLeast(0L)
                Surface(
                    color = FreshStockColors.GlassSurface,
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspectingExpense = exp }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1.45f).padding(end = 6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    exp.item,
                                    fontWeight = FontWeight.Bold,
                                    color = FreshStockColors.NavyDark,
                                    maxLines = 1
                                )
                                if (exp.isRecurring) {
                                    Surface(
                                        color = FreshStockColors.GreenTeal.copy(alpha = 0.14f),
                                        shape = ContinuousRoundedCornerShape(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.Rounded.Repeat, contentDescription = null, tint = FreshStockColors.GreenTeal, modifier = Modifier.size(12.dp))
                                            Text(
                                                exp.recurrenceFrequency,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FreshStockColors.GreenTeal,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                            if (exp.vendor.isNotBlank()) {
                                Text(exp.vendor, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary, maxLines = 1)
                            }
                        }
                        BoxCategoryPill(name = exp.categoryName, modifier = Modifier.weight(1.05f).padding(end = 6.dp))
                        Text(
                            fmt.format(Date(exp.expenseDate)),
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary,
                            modifier = Modifier.weight(0.85f).padding(end = 4.dp)
                        )
                        Text(
                            "$currencyCode %.2f".format(Locale.US, exp.totalAmountCents / 100.0),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.85f).padding(end = 6.dp)
                        )
                        Text(
                            "$currencyCode %.2f".format(Locale.US, exp.amountPaidCents / 100.0),
                            color = if (exp.amountPaidCents > 0L) FreshStockColors.GreenPrimary else FreshStockColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.85f).padding(end = 6.dp)
                        )
                        Text(
                            "$currencyCode %.2f".format(Locale.US, balanceCents / 100.0),
                            fontWeight = FontWeight.SemiBold,
                            color = if (balanceCents > 0L) FreshStockColors.WarningAmber else FreshStockColors.TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(0.85f).padding(end = 6.dp)
                        )
                        Row(
                            modifier = Modifier.weight(1.25f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = when (exp.status) {
                                    "PAID" -> FreshStockColors.GreenSoft
                                    "PARTIAL" -> FreshStockColors.WarningSoft
                                    else -> FreshStockColors.ErrorSoft
                                },
                                shape = ContinuousRoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    exp.status,
                                    color = when (exp.status) {
                                        "PAID" -> FreshStockColors.GreenOnSoft
                                        "PARTIAL" -> FreshStockColors.WarningAmber
                                        else -> FreshStockColors.ErrorRed
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (balanceCents > 0L) {
                                OutlinedButton(
                                    onClick = { payExpenseTarget = exp },
                                    shape = ContinuousRoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("Pay", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = FreshStockColors.GreenPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddExpenseDialog) {
        AddExpenseModal(
            categories = expenseCategories,
            currencyCode = currencyCode,
            onDismiss = { showAddExpenseDialog = false },
            onSave = { catId, catName, item, vendor, totalCents, paidCents, method, ref, dateMs, notes, isRec, freq, days, autoPaid, paidAtMs ->
                onSaveExpense(catId, catName, item, vendor, totalCents, paidCents, method, ref, dateMs, notes, isRec, freq, days, autoPaid, paidAtMs)
                showAddExpenseDialog = false
            }
        )
    }

    if (showManageCategoriesDialog) {
        ManageExpenseCategoriesDialog(
            categories = expenseCategories,
            onDismiss = { showManageCategoriesDialog = false },
            onSave = onSaveExpenseCategory,
            onDelete = onDeleteExpenseCategory
        )
    }

    inspectingExpense?.let { exp ->
        val drafts = LocalModalDrafts.current
        val recPrefix = "expense_recurrence:${exp.id}:"
        val pays = paymentsByExpense[exp.id].orEmpty()
        val balanceCents = (exp.totalAmountCents - exp.amountPaidCents).coerceAtLeast(0L)
        var recEnabled by rememberModalDraft("${recPrefix}enabled") { exp.isRecurring }
        var recFreq by rememberModalDraft("${recPrefix}freq") { exp.recurrenceFrequency.ifBlank { "MONTHLY" }.let { if (it == "NONE") "MONTHLY" else it } }
        var recDays by rememberModalDraft("${recPrefix}days") { exp.recurrenceIntervalDays.toString() }
        var autoPaid by rememberModalDraft("${recPrefix}autoPaid") { exp.autoMarkPaid }
        var defMethod by rememberModalDraft("${recPrefix}method") { exp.defaultPaymentMethod.ifBlank { "CASH" } }

        AlertDialog(
            onDismissRequest = { inspectingExpense = null },
            title = { Text("${exp.item} (${exp.categoryName})", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Date: ${fmt.format(Date(exp.expenseDate))}  |  Status: ${exp.status}", style = MaterialTheme.typography.bodySmall)
                    if (exp.vendor.isNotBlank()) Text("Vendor: ${exp.vendor}", style = MaterialTheme.typography.bodySmall)
                    if (exp.notes.isNotBlank()) Text("Notes: ${exp.notes}", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    HorizontalDivider()
                    Text("Total Bill: $currencyCode %.2f".format(Locale.US, exp.totalAmountCents / 100.0), fontWeight = FontWeight.Bold)
                    Text("Paid Total: $currencyCode %.2f".format(Locale.US, exp.amountPaidCents / 100.0), color = FreshStockColors.GreenPrimary)
                    Text("Remaining Balance: $currencyCode %.2f".format(Locale.US, balanceCents / 100.0), color = if (balanceCents > 0L) FreshStockColors.WarningAmber else FreshStockColors.TextSecondary)

                    if (pays.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Payments Recorded (${pays.size}):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        pays.forEach { p ->
                            Text(
                                "${fmt.format(Date(p.paidAt))}: $currencyCode ${"%.2f".format(Locale.US, p.amountCents / 100.0)} (${p.method}${p.reference.takeIf { it.isNotBlank() }?.let { " #$it" } ?: ""})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Recurring Expense Schedule", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            exp.nextDueDate?.let {
                                Text("Next Due: ${fmt.format(Date(it))}", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.GreenTeal)
                            }
                        }
                        Switch(checked = recEnabled, onCheckedChange = { recEnabled = it })
                    }
                    if (recEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("DAILY", "WEEKLY", "MONTHLY", "CUSTOM_DAYS").forEach { f ->
                                FilterChip(selected = recFreq == f, onClick = { recFreq = f }, label = { Text(f.replace("_", " "), style = MaterialTheme.typography.labelSmall) })
                            }
                        }
                        if (recFreq == "CUSTOM_DAYS") {
                            OutlinedTextField(
                                value = recDays,
                                onValueChange = { recDays = it.filter(Char::isDigit) },
                                label = { Text("Repeat Every N Days") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-mark new bills Paid ($defMethod)", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = autoPaid, onCheckedChange = { autoPaid = it })
                        }
                        if (autoPaid) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("CASH", "BANK_TRANSFER", "MOBILE_MONEY").forEach { m ->
                                    FilterChip(selected = defMethod == m, onClick = { defMethod = m }, label = { Text(m.replace("_", " "), style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdateExpenseRecurrence(
                                exp.id,
                                recEnabled,
                                recFreq,
                                recDays.toIntOrNull() ?: 30,
                                autoPaid,
                                defMethod
                            )
                            drafts.clearPrefix(recPrefix)
                            inspectingExpense = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Recurrence Settings")
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (balanceCents > 0L) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            onClick = {
                                inspectingExpense = null
                                payExpenseTarget = exp
                            }
                        ) { Text("Add Payment") }
                    }
                    Button(onClick = { inspectingExpense = null }) { Text("Close") }
                }
            }
        )
    }

    payExpenseTarget?.let { exp ->
        val drafts = LocalModalDrafts.current
        val payPrefix = "pay_expense:${exp.id}:"
        val balanceCents = (exp.totalAmountCents - exp.amountPaidCents).coerceAtLeast(0L)
        var amtText by rememberModalDraft("${payPrefix}amt") { "%.2f".format(Locale.US, balanceCents / 100.0) }
        var method by rememberModalDraft("${payPrefix}method") { exp.defaultPaymentMethod.ifBlank { "CASH" } }
        var refText by rememberModalDraft("${payPrefix}ref") { "" }
        var paidAtMillis by rememberModalDraft("${payPrefix}date") { System.currentTimeMillis() }
        AlertDialog(
            onDismissRequest = { payExpenseTarget = null },
            title = { Text("Pay Expense - ${exp.item}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Balance Due: $currencyCode %.2f".format(Locale.US, balanceCents / 100.0), fontWeight = FontWeight.SemiBold, color = FreshStockColors.WarningAmber)
                        TextButton(onClick = { amtText = "%.2f".format(Locale.US, balanceCents / 100.0) }) {
                            Text("Pay Full")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH" to "Cash", "BANK_TRANSFER" to "Bank", "MOBILE_MONEY" to "Mobile").forEach { (code, label) ->
                            FilterChip(selected = method == code, onClick = { method = code }, label = { Text(label) })
                        }
                    }
                    FreshDatePickerField(
                        label = "Payment Date",
                        dateMillis = paidAtMillis,
                        onDateSelected = { paidAtMillis = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it },
                        label = { Text("Payment Amount ($currencyCode) - partial or full") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = refText,
                        onValueChange = { refText = it },
                        label = { Text("Reference / Voucher #") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                val cents = ((amtText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                Button(
                    enabled = cents > 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        onAddExpensePayment(exp.id, cents, method, refText, paidAtMillis)
                        drafts.clearPrefix(payPrefix)
                        payExpenseTarget = null
                    }
                ) { Text("Save Payment") }
            },
            dismissButton = { TextButton(onClick = { payExpenseTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AddExpenseModal(
    categories: List<ExpenseCategoryEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSave: (
        categoryId: String?,
        categoryNameInput: String,
        item: String,
        vendor: String,
        totalAmountCents: Long,
        initialPaidCents: Long,
        paymentMethod: String,
        paymentReference: String,
        expenseDate: Long,
        notes: String,
        isRecurring: Boolean,
        recurrenceFrequency: String,
        recurrenceIntervalDays: Int,
        autoMarkPaid: Boolean,
        paidAt: Long
    ) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val expPrefix = "expense_editor:"
    var selectedCategory by rememberModalDraft<ExpenseCategoryEntity?>("${expPrefix}cat") { categories.firstOrNull() }
    var typedCategoryName by rememberModalDraft("${expPrefix}typedCat") { categories.firstOrNull()?.name ?: "" }
    var item by rememberModalDraft("${expPrefix}item") { "" }
    var vendor by rememberModalDraft("${expPrefix}vendor") { "" }
    var amountText by rememberModalDraft("${expPrefix}amount") { "" }
    var expenseDateMillis by rememberModalDraft("${expPrefix}date") { System.currentTimeMillis() }
    var initialPaidAtMillis by rememberModalDraft("${expPrefix}paidDate") { System.currentTimeMillis() }
    var userEditedPayDate by rememberModalDraft("${expPrefix}editedPayDate") { false }
    var notes by rememberModalDraft("${expPrefix}notes") { "" }

    var payNow by rememberModalDraft("${expPrefix}payNow") { false }
    var initialPaidText by rememberModalDraft("${expPrefix}initialPaid") { "0.00" }
    var paymentMethod by rememberModalDraft("${expPrefix}payMethod") { "CASH" }
    var paymentRef by rememberModalDraft("${expPrefix}payRef") { "" }

    var isRecurring by rememberModalDraft("${expPrefix}isRec") { false }
    var recFreq by rememberModalDraft("${expPrefix}recFreq") { "MONTHLY" }
    var customDays by rememberModalDraft("${expPrefix}customDays") { "30" }
    var autoMarkPaid by rememberModalDraft("${expPrefix}autoPaid") { false }

    val totalCents = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
    val initialPaidCents = if (payNow) {
        ((initialPaidText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
    } else {
        0L
    }
    val modalScroll = rememberScrollState()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = ContinuousRoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier
                .widthIn(min = 640.dp, max = 820.dp)
                .heightIn(max = 760.dp)
                .imePadding()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Record Operating Expense", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                        Text("Search or type a new category (auto-created on save). Payments can be added separately.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
                HorizontalDivider(color = FreshStockColors.BorderLight)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .drawVerticalScrollbar(modalScroll)
                        .verticalScroll(modalScroll)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SearchablePickerField(
                        label = "Expense Category (Search or type new category)",
                        placeholder = "e.g. Utilities, Packaging, Cold Storage...",
                        items = categories,
                        selectedItem = selectedCategory,
                        initialQuery = typedCategoryName,
                        allowCustomText = true,
                        itemKey = { it.id },
                        itemTitle = { it.name },
                        itemSubtitle = { it.description },
                        matchesQuery = { c, q -> c.name.contains(q, ignoreCase = true) || c.description.contains(q, ignoreCase = true) },
                        isExactMatch = { c, q -> c.name.equals(q, ignoreCase = true) },
                        onQueryChange = { q ->
                            typedCategoryName = q
                            val cur = selectedCategory
                            if (cur != null && !cur.name.equals(q.trim(), ignoreCase = true)) {
                                selectedCategory = null
                            }
                        },
                        onSelect = { cat ->
                            selectedCategory = cat
                            typedCategoryName = cat.name
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = item,
                            onValueChange = { item = it },
                            label = { Text("Expense Item / Description") },
                            placeholder = { Text("e.g. Cold Room Electricity Token") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = {
                                amountText = it
                                if (!payNow) initialPaidText = it
                            },
                            label = { Text("Amount ($currencyCode)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = vendor,
                            onValueChange = { vendor = it },
                            label = { Text("Vendor / Payee (Optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.1f)
                        )
                        FreshDatePickerField(
                            label = "Expense Date",
                            dateMillis = expenseDateMillis,
                            onDateSelected = { picked ->
                                expenseDateMillis = picked
                                if (!userEditedPayDate) initialPaidAtMillis = picked
                            },
                            modifier = Modifier.weight(0.9f)
                        )
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes / Invoice Ref (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Optional initial payment card
                    Surface(
                        color = FreshStockColors.SurfaceMuted,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("Pay Initial Amount Now (Optional)", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    Text("Leave OFF to record as UNPAID bill and add partial/full payments later.", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                                }
                                Switch(checked = payNow, onCheckedChange = { payNow = it })
                            }
                            if (payNow) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("CASH" to "Cash", "BANK_TRANSFER" to "Bank", "MOBILE_MONEY" to "Mobile").forEach { (code, label) ->
                                        FilterChip(selected = paymentMethod == code, onClick = { paymentMethod = code }, label = { Text(label) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = initialPaidText,
                                        onValueChange = { initialPaidText = it },
                                        label = { Text("Paid Now ($currencyCode)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    FreshDatePickerField(
                                        label = "Payment Date",
                                        dateMillis = initialPaidAtMillis,
                                        onDateSelected = {
                                            initialPaidAtMillis = it
                                            userEditedPayDate = true
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = paymentRef,
                                        onValueChange = { paymentRef = it },
                                        label = { Text("Payment Reference") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Recurring option card
                    Surface(
                        color = FreshStockColors.SurfaceMuted,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("Recurring Expense Schedule", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    Text("Automatically generates due bills on schedule (UNPAID by default unless Auto-mark Paid is ON).", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                                }
                                Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
                            }
                            if (isRecurring) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("DAILY", "WEEKLY", "MONTHLY", "CUSTOM_DAYS").forEach { f ->
                                        FilterChip(selected = recFreq == f, onClick = { recFreq = f }, label = { Text(f.replace("_", " ")) })
                                    }
                                }
                                if (recFreq == "CUSTOM_DAYS") {
                                    OutlinedTextField(
                                        value = customDays,
                                        onValueChange = { customDays = it.filter(Char::isDigit) },
                                        label = { Text("Interval (Days)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Auto-mark generated recurring bills Paid", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = autoMarkPaid, onCheckedChange = { autoMarkPaid = it })
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    val canSubmit = item.isNotBlank() && totalCents > 0L && (selectedCategory != null || typedCategoryName.isNotBlank())
                    Button(
                        enabled = canSubmit,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                        onClick = {
                            val savedCatId = selectedCategory?.id
                            val savedCatName = selectedCategory?.name ?: typedCategoryName.trim()
                            val savedItem = item.trim()
                            val savedVendor = vendor.trim()
                            val savedPayMethod = paymentMethod
                            val savedPayRef = paymentRef.trim()
                            val savedDate = expenseDateMillis
                            val savedNotes = notes.trim()
                            val savedIsRec = isRecurring
                            val savedRecFreq = recFreq
                            val savedDays = customDays.toIntOrNull() ?: 30
                            val savedAutoPaid = autoMarkPaid
                            val savedPaidAt = initialPaidAtMillis
                            drafts.clearPrefix(expPrefix)
                            onSave(
                                savedCatId,
                                savedCatName,
                                savedItem,
                                savedVendor,
                                totalCents,
                                initialPaidCents,
                                savedPayMethod,
                                savedPayRef,
                                savedDate,
                                savedNotes,
                                savedIsRec,
                                savedRecFreq,
                                savedDays,
                                savedAutoPaid,
                                savedPaidAt
                            )
                        }
                    ) {
                        Text("Save Expense")
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageExpenseCategoriesDialog(
    categories: List<ExpenseCategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (categoryId: String?, name: String, description: String) -> Unit,
    onDelete: (categoryId: String) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val catPrefix = "expense_cat_editor:"
    var editingCat by rememberModalDraft<ExpenseCategoryEntity?>("${catPrefix}editing") { null }
    var nameInput by rememberModalDraft("${catPrefix}name") { "" }
    var descInput by rememberModalDraft("${catPrefix}desc") { "" }
    var deleteConfirmTarget by remember { mutableStateOf<ExpenseCategoryEntity?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = ContinuousRoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier
                .widthIn(min = 520.dp, max = 660.dp)
                .heightIn(max = 640.dp)
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Expense Categories (Editable)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(if (editingCat == null) "New Category Name" else "Edit Category Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = descInput,
                        onValueChange = { descInput = it },
                        label = { Text("Description") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = nameInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                        onClick = {
                            onSave(editingCat?.id, nameInput.trim(), descInput.trim())
                            editingCat = null
                            nameInput = ""
                            descInput = ""
                            drafts.clearPrefix(catPrefix)
                        }
                    ) {
                        Text(if (editingCat == null) "Add" else "Save")
                    }
                    if (editingCat != null) {
                        TextButton(onClick = {
                            editingCat = null
                            nameInput = ""
                            descInput = ""
                        }) { Text("Clear") }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                val listScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .drawVerticalScrollbar(listScroll)
                        .verticalScroll(listScroll)
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        Surface(
                            color = FreshStockColors.SurfaceMuted,
                            shape = ContinuousRoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    if (cat.description.isNotBlank()) {
                                        Text(cat.description, style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(onClick = {
                                        editingCat = cat
                                        nameInput = cat.name
                                        descInput = cat.description
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Category", tint = FreshStockColors.NavyMid)
                                    }
                                    IconButton(onClick = { deleteConfirmTarget = cat }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Category", tint = FreshStockColors.ErrorRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleteConfirmTarget?.let { target ->
        FreshSweetConfirmDialog(
            visible = true,
            type = SweetAlertType.WARNING,
            title = "Delete Category?",
            message = "Delete \"${target.name}\"? Existing expenses will retain the category label text cleanly.",
            confirmText = "Delete",
            confirmColor = FreshStockColors.ErrorRed,
            onConfirm = {
                onDelete(target.id)
                deleteConfirmTarget = null
            },
            onDismiss = { deleteConfirmTarget = null }
        )
    }
}

@Composable
private fun BoxCategoryPill(name: String, modifier: Modifier = Modifier) {
    Surface(
        color = FreshStockColors.NavyDark.copy(alpha = 0.08f),
        shape = ContinuousRoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = FreshStockColors.NavyDark,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ExpenseKpiCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Card(
        shape = ContinuousRoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        }
    }
}
