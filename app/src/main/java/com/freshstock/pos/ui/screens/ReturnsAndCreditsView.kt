package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.CreditNoteEntity
import com.freshstock.pos.data.local.entity.CreditNoteItemEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ReturnOutEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.printing.StockExportHelper
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

enum class ReturnsSubMode(val title: String) {
    RETURNS_OUT("Returns Out (To Supplier)"),
    CREDIT_NOTES("Credit Notes Journal")
}

fun LazyListScope.returnsAndCreditsItems(
    permissions: RolePermissions,
    currencyCode: String,
    subMode: ReturnsSubMode,
    onSubModeChange: (ReturnsSubMode) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    noteTypeFilter: String,
    onNoteTypeFilterChange: (String) -> Unit,
    returnsOut: List<ReturnOutEntity>,
    creditNotes: List<CreditNoteEntity>,
    creditNoteItems: List<CreditNoteItemEntity>,
    products: List<ProductEntity>,
    suppliers: List<SupplierEntity>,
    onOpenAddSupplierCredit: () -> Unit,
    onMarkCreditNoteSettled: (String) -> Unit
) {
    val prodMap = products.associateBy { it.id }
    val supMap = suppliers.associateBy { it.id }
    val cnItemsByNote = creditNoteItems.groupBy { it.creditNoteId }
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    val filteredReturnsOut = returnsOut.filter { r ->
        val prodName = prodMap[r.productId]?.name ?: ""
        val supName = r.supplierId?.let { supMap[it]?.name } ?: ""
        searchQuery.isBlank() ||
            prodName.contains(searchQuery, ignoreCase = true) ||
            supName.contains(searchQuery, ignoreCase = true) ||
            r.batchCode.contains(searchQuery, ignoreCase = true) ||
            r.reasonName.contains(searchQuery, ignoreCase = true)
    }

    val filteredNotes = creditNotes.filter { cn ->
        val supName = cn.supplierId?.let { supMap[it]?.name } ?: ""
        val typeOk = noteTypeFilter == "ALL" || cn.noteType.equals(noteTypeFilter, ignoreCase = true)
        val qOk = searchQuery.isBlank() ||
            cn.noteNumber.contains(searchQuery, ignoreCase = true) ||
            (cn.receiptNumber ?: "").contains(searchQuery, ignoreCase = true) ||
            supName.contains(searchQuery, ignoreCase = true) ||
            cn.reasonName.contains(searchQuery, ignoreCase = true)
        typeOk && qOk
    }

    item {
        val context = LocalContext.current
        Card(
            shape = ContinuousRoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Returns Out & Credit Notes Journal", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = FreshStockColors.NavyDark)
                        Text(
                            "Supplier batch returns (${returnsOut.size}) and customer/supplier credit notes (${creditNotes.size}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (permissions.canAccessSupplierIntake) {
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                onClick = onOpenAddSupplierCredit
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Supplier Credit", maxLines = 1, softWrap = false)
                            }
                        }
                        OutlinedButton(onClick = {
                            if (subMode == ReturnsSubMode.RETURNS_OUT) {
                                val header = "Date,Batch,Product,Supplier,Qty,Reason,RefundCost($currencyCode)\n"
                                val rows = filteredReturnsOut.joinToString("\n") { r ->
                                    "\"${fmt.format(Date(r.createdAt))}\",\"${r.batchCode}\",\"${prodMap[r.productId]?.name ?: r.productId}\",\"${r.supplierId?.let { supMap[it]?.name } ?: "-"}\",${"%.3f".format(Locale.US, r.qtyMilli / 1000.0)},\"${r.reasonName}\",${"%.2f".format(Locale.US, r.refundAmountCents / 100.0)}"
                                }
                                StockExportHelper.shareCsvContent(context, "FreshStock_Returns_Out.csv", header + rows)
                            } else {
                                val header = "Date,Note#,Type,Party,Reason,Total,Refunded,Status\n"
                                val rows = filteredNotes.joinToString("\n") { cn ->
                                    val party = cn.supplierId?.let { supMap[it]?.name } ?: (cn.receiptNumber ?: "-")
                                    "\"${fmt.format(Date(cn.createdAt))}\",\"${cn.noteNumber}\",${cn.noteType},\"$party\",\"${cn.reasonName}\",${"%.2f".format(Locale.US, cn.totalAmountCents / 100.0)},${"%.2f".format(Locale.US, cn.refundedCents / 100.0)},${cn.status}"
                                }
                                StockExportHelper.shareCsvContent(context, "FreshStock_Credit_Notes.csv", header + rows)
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReturnsSubMode.entries.forEach { m ->
                        FilterChip(selected = subMode == m, onClick = { onSubModeChange(m) }, label = { Text(m.title, maxLines = 1, softWrap = false) })
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search product, batch, supplier, note # or receipt #...") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (subMode == ReturnsSubMode.CREDIT_NOTES) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ALL" to "All Notes", "CUSTOMER_RETURN" to "Customer Returns In", "SUPPLIER_CREDIT" to "Supplier Credits").forEach { (code, label) ->
                            FilterChip(selected = noteTypeFilter == code, onClick = { onNoteTypeFilterChange(code) }, label = { Text(label) })
                        }
                    }
                }
            }
        }
    }

    if (subMode == ReturnsSubMode.RETURNS_OUT) {
        if (filteredReturnsOut.isEmpty()) {
            item {
                Card(shape = ContinuousRoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface), border = BorderStroke(1.dp, FreshStockColors.BorderLight)) {
                    Text("No supplier returns logged. Open Batches -> 'Return Out' on any batch to return damaged/off-spec cuts.", modifier = Modifier.padding(20.dp), color = FreshStockColors.TextSecondary)
                }
            }
        } else {
            items(filteredReturnsOut, key = { "ro-${it.id}" }) { ret ->
                val prod = prodMap[ret.productId]
                val sup = ret.supplierId?.let { supMap[it]?.name } ?: "No supplier linked"
                val uom = prod?.baseUom ?: "KG"

                Card(
                    shape = ContinuousRoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.WarningAmber)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${ret.batchCode} • ${prod?.name ?: ret.productId}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Text(
                                "${fmt.format(Date(ret.createdAt))} • Supplier: $sup • Reason: ${ret.reasonName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                            if (ret.notes.isNotBlank()) {
                                Text(ret.notes, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("-${UomConverter.formatBaseQty(ret.qtyMilli, uom)}", fontWeight = FontWeight.Bold, color = FreshStockColors.ErrorRed)
                            if (permissions.canSeeProfitAndCost) {
                                Text("Credit Val: $currencyCode %.2f".format(Locale.US, ret.refundAmountCents / 100.0), style = MaterialTheme.typography.labelSmall, color = FreshStockColors.GreenPrimary)
                            }
                        }
                    }
                }
            }
        }
    } else {
        if (filteredNotes.isEmpty()) {
            item {
                Card(shape = ContinuousRoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface), border = BorderStroke(1.dp, FreshStockColors.BorderLight)) {
                    Text("No credit notes recorded yet. Issue a customer return from Transactions or add a supplier credit note above.", modifier = Modifier.padding(20.dp), color = FreshStockColors.TextSecondary)
                }
            }
        } else {
            items(filteredNotes, key = { "cn-${it.id}" }) { note ->
                val party = note.supplierId?.let { supMap[it]?.name } ?: (note.receiptNumber?.let { "Receipt $it" } ?: "Walk-in Customer")
                val cnItems = cnItemsByNote[note.id].orEmpty()
                val balanceCents = (note.totalAmountCents - note.refundedCents).coerceAtLeast(0L)

                Card(
                    shape = ContinuousRoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, if (note.status == "CLEARED") FreshStockColors.BorderLight else FreshStockColors.WarningAmber)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${note.noteNumber} • $party", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                Surface(
                                    color = if (note.noteType == "CUSTOMER_RETURN") FreshStockColors.ErrorSoft else FreshStockColors.SurfaceMuted,
                                    shape = ContinuousRoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        if (note.noteType == "CUSTOMER_RETURN") "CUSTOMER RETURN" else "SUPPLIER CREDIT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (note.noteType == "CUSTOMER_RETURN") FreshStockColors.ErrorRed else FreshStockColors.NavyDark,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    color = if (note.status == "CLEARED") FreshStockColors.GreenSoft else FreshStockColors.WarningSoft,
                                    shape = ContinuousRoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        note.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (note.status == "CLEARED") FreshStockColors.GreenOnSoft else FreshStockColors.WarningAmber,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "${fmt.format(Date(note.createdAt))} • Reason: ${note.reasonName} • ${cnItems.size} item(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                            if (cnItems.isNotEmpty()) {
                                val summary = cnItems.joinToString(", ") { "${it.productName} (${"%.2f".format(Locale.US, it.qtyMilli / 1000.0)})" }
                                Text(summary, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.NavyDark)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${note.currencyCode} %.2f".format(Locale.US, note.totalAmountCents / 100.0),
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                            if (balanceCents > 0L) {
                                Text("Bal: ${note.currencyCode} %.2f".format(Locale.US, balanceCents / 100.0), style = MaterialTheme.typography.labelSmall, color = FreshStockColors.WarningAmber)
                                if (permissions.canAccessTransactions) {
                                    TextButton(onClick = { onMarkCreditNoteSettled(note.id) }) {
                                        Text("Mark Cleared", color = FreshStockColors.GreenPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddSupplierCreditNoteDialog(
    suppliers: List<SupplierEntity>,
    invoices: List<SupplierInvoiceEntity>,
    returnReasons: List<ReturnReasonEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSave: (supplierId: String?, invoiceId: String?, amountCents: Long, reasonName: String, notes: String) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val prefix = "supplier_credit_note:"
    var selectedSupplier by rememberModalDraft("${prefix}supplier") { suppliers.firstOrNull() }
    var selectedInvoice by rememberModalDraft<SupplierInvoiceEntity?>("${prefix}invoice") { null }
    var reasonName by rememberModalDraft("${prefix}reason") { returnReasons.firstOrNull()?.name ?: "Damaged Vacuum Packaging" }
    var amountText by rememberModalDraft("${prefix}amount") { "25.00" }
    var notes by rememberModalDraft("${prefix}notes") { "Supplier credit allowance issued on delivery inspection" }
    var supMenu by remember { mutableStateOf(false) }
    var invMenu by remember { mutableStateOf(false) }
    var reasonMenu by remember { mutableStateOf(false) }

    val supInvoices = remember(selectedSupplier, invoices) {
        invoices.filter { selectedSupplier == null || it.supplierId == selectedSupplier?.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Supplier Credit Note", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { supMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Supplier: ${selectedSupplier?.name ?: "Select Supplier"}")
                    }
                    DropdownMenu(expanded = supMenu, onDismissRequest = { supMenu = false }) {
                        suppliers.forEach { s ->
                            DropdownMenuItem(text = { Text(s.name) }, onClick = {
                                selectedSupplier = s
                                selectedInvoice = null
                                supMenu = false
                            })
                        }
                    }
                }
                Box {
                    OutlinedButton(onClick = { invMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Link Invoice (optional): ${selectedInvoice?.invoiceNumber ?: "None"}")
                    }
                    DropdownMenu(expanded = invMenu, onDismissRequest = { invMenu = false }) {
                        DropdownMenuItem(text = { Text("None") }, onClick = { selectedInvoice = null; invMenu = false })
                        supInvoices.forEach { inv ->
                            DropdownMenuItem(text = { Text("${inv.invoiceNumber} ($currencyCode ${"%.2f".format(Locale.US, inv.totalCostCents / 100.0)})") }, onClick = {
                                selectedInvoice = inv
                                invMenu = false
                            })
                        }
                    }
                }
                Box {
                    OutlinedButton(onClick = { reasonMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Reason: $reasonName")
                    }
                    DropdownMenu(expanded = reasonMenu, onDismissRequest = { reasonMenu = false }) {
                        returnReasons.forEach { r ->
                            DropdownMenuItem(text = { Text(r.name) }, onClick = {
                                reasonName = r.name
                                reasonMenu = false
                            })
                        }
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Credit Amount ($currencyCode)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val cents = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
            Button(
                enabled = cents > 0L,
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = {
                    drafts.clearPrefix(prefix)
                    onSave(selectedSupplier?.id, selectedInvoice?.id, cents, reasonName, notes)
                }
            ) { Text("Save Credit Note") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
