package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.dao.PaymentWithReceiptRow
import com.freshstock.pos.data.local.dao.SaleItemWithHeaderRow
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.SaleEntity
import com.freshstock.pos.data.local.entity.StockMovementEntity
import com.freshstock.pos.domain.fifo.CurrencyConverter
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.domain.repository.CustomerReturnItemDraft
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.FreshSweetConfirmDialog
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.SweetAlertType
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.components.rememberModalDraftMap
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private enum class TxTab(val title: String) {
    RECEIPTS("Receipt Transactions"),
    PAYMENTS("Payment Tenders"),
    MOVEMENTS("Stock Movements")
}

/**
 * Transactions screen: complete checkout orders (containing 1 or more item Sales),
 * multi-currency payment tenders, and stock movements audit trail.
 */
@Composable
fun TransactionsPane(
    permissions: RolePermissions,
    recentSales: List<SaleEntity>,
    saleItems: List<SaleItemWithHeaderRow>,
    payments: List<PaymentWithReceiptRow>,
    stockMovements: List<StockMovementEntity>,
    products: List<ProductEntity>,
    returnReasons: List<ReturnReasonEntity>,
    baseCurrencyCode: String,
    onReprintSale: (String) -> Unit,
    onVoidSale: (String, String) -> Unit,
    onIssueCreditNote: (saleId: String, items: List<CustomerReturnItemDraft>, reasonName: String, notes: String, refundPaidImmediately: Boolean) -> Unit
) {
    val allowedTabs = remember(permissions) {
        if (permissions.canAccessTransactions) {
            TxTab.entries
        } else {
            listOf(TxTab.RECEIPTS) // Teller sees basic Receipt Transactions for Reprints
        }
    }

    var activeTab by remember(allowedTabs) { mutableStateOf(allowedTabs.first()) }
    var searchQuery by remember { mutableStateOf("") }
    var inspectSale by remember { mutableStateOf<SaleEntity?>(null) }
    var voidTarget by remember { mutableStateOf<SaleEntity?>(null) }
    var returnTarget by remember { mutableStateOf<SaleEntity?>(null) }

    val itemsBySale = remember(saleItems) { saleItems.groupBy { it.saleId } }
    val productMap = remember(products) { products.associateBy { it.id } }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val listState = rememberLazyListState()

    val filteredTx = remember(recentSales, searchQuery) {
        recentSales.filter { s ->
            searchQuery.isBlank() || s.receiptNumber.contains(searchQuery, ignoreCase = true)
        }
    }
    val completedTx = remember(filteredTx) { filteredTx.filter { it.status.equals("COMPLETED", ignoreCase = true) } }
    val voidedTx = remember(filteredTx) { filteredTx.filter { it.status.equals("VOIDED", ignoreCase = true) } }
    val completedTotalCents = remember(completedTx) { completedTx.sumOf { it.totalCents } }
    val voidedTotalCents = remember(voidedTx) { voidedTx.sumOf { it.totalCents } }
    val filteredPay = remember(payments, searchQuery) {
        payments.filter { p ->
            searchQuery.isBlank() ||
                p.receiptNumber.contains(searchQuery, ignoreCase = true) ||
                p.method.contains(searchQuery, ignoreCase = true)
        }
    }
    val filteredMov = remember(stockMovements, searchQuery, productMap) {
        stockMovements.filter { m ->
            val prodName = productMap[m.productId]?.name ?: ""
            searchQuery.isBlank() || prodName.contains(searchQuery, ignoreCase = true) || m.movementType.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(listState)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    shape = ContinuousRoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Completed Receipts", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        Text("${completedTx.size} ($baseCurrencyCode ${"%.2f".format(Locale.US, completedTotalCents / 100.0)})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.GreenPrimary)
                    }
                }
                Card(
                    shape = ContinuousRoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Voided Transactions", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        Text(
                            "${voidedTx.size} ($baseCurrencyCode ${"%.2f".format(Locale.US, voidedTotalCents / 100.0)})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (voidedTx.isNotEmpty()) FreshStockColors.ErrorRed else FreshStockColors.TextSecondary
                        )
                    }
                }
                Card(
                    shape = ContinuousRoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Payment Tenders", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        Text("${filteredPay.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                    }
                }
            }
        }
        if (allowedTabs.size > 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allowedTabs.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.title, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search receipt # or product...", maxLines = 1) },
                singleLine = true,
                shape = ContinuousRoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        when (activeTab) {
            TxTab.RECEIPTS -> items(filteredTx, key = { it.id }) { tx ->
                val lines = itemsBySale[tx.id].orEmpty()
                Card(
                    shape = ContinuousRoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ContinuousRoundedCornerShape(16.dp))
                        .clickable { inspectSale = tx }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tx.receiptNumber, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                Surface(color = FreshStockColors.SurfaceMuted, shape = ContinuousRoundedCornerShape(6.dp)) {
                                    Text(
                                        "${lines.size} sale item(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    color = if (tx.status == "VOIDED") FreshStockColors.ErrorSoft else FreshStockColors.GreenSoft,
                                    shape = ContinuousRoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        tx.status,
                                        color = if (tx.status == "VOIDED") FreshStockColors.ErrorRed else FreshStockColors.GreenOnSoft,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "${fmt.format(Date(tx.soldAt))} • Total: ${tx.currencyCode} %.2f".format(Locale.US, tx.displayTotalCents / 100.0) +
                                    if (tx.currencyCode != baseCurrencyCode) " ($baseCurrencyCode %.2f)".format(Locale.US, tx.totalCents / 100.0) else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { inspectSale = tx }) {
                                Text("Items", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(onClick = { onReprintSale(tx.id) }) {
                                Text("Reprint", maxLines = 1, softWrap = false)
                            }
                            if (tx.status == "COMPLETED") {
                                if (permissions.canProcessCustomerReturns) {
                                    OutlinedButton(onClick = { returnTarget = tx }) {
                                        Text("Return", maxLines = 1, softWrap = false)
                                    }
                                }
                                if (permissions.canVoidSales) {
                                    TextButton(onClick = { voidTarget = tx }) {
                                        Text("Void", color = FreshStockColors.ErrorRed, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            TxTab.PAYMENTS -> items(filteredPay, key = { it.id }) { pay ->
                val dispAmt = CurrencyConverter.toDisplayCents(pay.amountCents, pay.exchangeRate)
                Card(
                    shape = ContinuousRoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${pay.method} • ${pay.receiptNumber}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Text(
                                "${fmt.format(Date(pay.paidAt))} • Currency: ${pay.currencyCode} (Rate ${pay.exchangeRate}) • ${pay.saleStatus}",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${pay.currencyCode} %.2f".format(Locale.US, dispAmt / 100.0), fontWeight = FontWeight.Bold, color = FreshStockColors.GreenPrimary)
                            if (pay.currencyCode != baseCurrencyCode) {
                                Text("$baseCurrencyCode %.2f".format(Locale.US, pay.amountCents / 100.0), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            TxTab.MOVEMENTS -> items(filteredMov, key = { it.id }) { mov ->
                val prod = productMap[mov.productId]
                val isPositive = mov.qtyDelta > 0L
                Card(
                    shape = ContinuousRoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${mov.movementType} • ${prod?.name ?: mov.productId}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Text("${fmt.format(Date(mov.createdAt))} • ${mov.notes}", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                        }
                        Text(
                            text = "${if (isPositive) "+" else ""}%.3f kg".format(Locale.US, mov.qtyDelta / 1000.0),
                            fontWeight = FontWeight.Bold,
                            color = if (isPositive) FreshStockColors.GreenPrimary else FreshStockColors.ErrorRed
                        )
                    }
                }
            }
        }
    }

    inspectSale?.let { tx ->
        val lines = itemsBySale[tx.id].orEmpty()
        AlertDialog(
            onDismissRequest = { inspectSale = null },
            title = { Text("Transaction ${tx.receiptNumber} (${lines.size} Sales)", color = FreshStockColors.NavyDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Date: ${fmt.format(Date(tx.soldAt))} • Currency: ${tx.currencyCode} • Status: ${tx.status}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    if (lines.isEmpty()) {
                        Text("No line items loaded.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        lines.forEachIndexed { idx, line ->
                            val dispCents = CurrencyConverter.toDisplayCents(line.lineTotalCents, tx.exchangeRate)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${idx + 1}. ${line.productName}", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${"%.2f".format(Locale.US, line.inputQtyMilli / 1000.0)} ${line.inputUomCode} (%.3f kg)".format(Locale.US, line.baseQtySold / 1000.0),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }
                                Text("${tx.currencyCode} %.2f".format(Locale.US, dispCents / 100.0), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    HorizontalDivider()
                    Text(
                        "TOTAL: ${tx.currencyCode} %.2f".format(Locale.US, tx.displayTotalCents / 100.0),
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.GreenPrimary
                    )
                }
            },
            confirmButton = {
                Button(onClick = { inspectSale = null }) { Text("Close") }
            }
        )
    }

    voidTarget?.let { sale ->
        val drafts = LocalModalDrafts.current
        val voidPrefix = "void_sale:${sale.id}:"
        var reason by rememberModalDraft("${voidPrefix}reason") { "Customer return / mistake" }
        FreshSweetConfirmDialog(
            visible = true,
            type = SweetAlertType.ERROR,
            title = "Void ${sale.receiptNumber}?",
            message = "Voiding restores exact sold quantities back into the original FIFO batches.",
            confirmText = "Confirm Void",
            confirmColor = FreshStockColors.ErrorRed,
            onConfirm = {
                onVoidSale(sale.id, reason)
                drafts.clearPrefix(voidPrefix)
                voidTarget = null
            },
            onDismiss = { voidTarget = null },
            extraContent = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Void Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        )
    }

    returnTarget?.let { sale ->
        val modalDrafts = LocalModalDrafts.current
        val retPrefix = "customer_return:${sale.id}:"
        val lines = itemsBySale[sale.id].orEmpty()
        val selectedMap = rememberModalDraftMap<String, Boolean>("${retPrefix}selected")
        val qtyMap = rememberModalDraftMap("${retPrefix}qty") {
            lines.associate { it.id to "%.3f".format(Locale.US, it.baseQtySold / 1000.0) }
        }
        val restockMap = rememberModalDraftMap("${retPrefix}restock") {
            lines.associate { it.id to true }
        }
        var reasonName by rememberModalDraft("${retPrefix}reason") { returnReasons.lastOrNull()?.name ?: "Customer Quality Return" }
        var reasonMenu by remember { mutableStateOf(false) }
        var notes by rememberModalDraft("${retPrefix}notes") { "Partial receipt return & credit note" }
        var refundPaidNow by rememberModalDraft("${retPrefix}refundNow") { true }

        val drafts = lines.mapNotNull { l ->
            if (selectedMap[l.id] != true) return@mapNotNull null
            val retQtyMilli = (((qtyMap[l.id] ?: "0").toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                .coerceIn(0L, l.baseQtySold)
            if (retQtyMilli <= 0L) return@mapNotNull null
            val lineRefundBaseCents = UomConverter.computeLineTotalCents(retQtyMilli, l.unitPriceCents)
            CustomerReturnItemDraft(
                saleItemId = l.id,
                productId = l.productId,
                productName = l.productName,
                qtyMilli = retQtyMilli,
                unitPriceCents = l.unitPriceCents,
                lineTotalCents = lineRefundBaseCents,
                restockToFifo = restockMap[l.id] ?: true
            )
        }
        val totalCreditBase = drafts.sumOf { it.lineTotalCents }
        val totalCreditDisplay = CurrencyConverter.toDisplayCents(totalCreditBase, sale.exchangeRate)

        AlertDialog(
            onDismissRequest = { returnTarget = null },
            title = { Text("Customer Return / Credit Note - ${sale.receiptNumber}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(onClick = { reasonMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Reason: $reasonName")
                        }
                        DropdownMenu(expanded = reasonMenu, onDismissRequest = { reasonMenu = false }) {
                            returnReasons.forEach { r ->
                                DropdownMenuItem(text = { Text(r.name) }, onClick = { reasonName = r.name; reasonMenu = false })
                            }
                        }
                    }
                    HorizontalDivider()
                    lines.forEach { line ->
                        val checked = selectedMap[line.id] ?: false
                        val restock = restockMap[line.id] ?: true
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Checkbox(checked = checked, onCheckedChange = { selectedMap[line.id] = it })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.productName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("Sold: ${"%.3f".format(Locale.US, line.baseQtySold / 1000.0)} (${sale.currencyCode} ${"%.2f".format(Locale.US, CurrencyConverter.toDisplayCents(line.lineTotalCents, sale.exchangeRate) / 100.0)})", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                                }
                                OutlinedTextField(
                                    value = qtyMap[line.id] ?: "0.000",
                                    onValueChange = { qtyMap[line.id] = it; selectedMap[line.id] = true },
                                    label = { Text("Ret Qty") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.width(105.dp)
                                )
                            }
                            if (checked) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 36.dp)) {
                                    Checkbox(checked = restock, onCheckedChange = { restockMap[line.id] = it })
                                    Text(if (restock) "Restock back into FIFO batch" else "Condemned (do not restock)", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = refundPaidNow, onCheckedChange = { refundPaidNow = it })
                        Text("Refund paid immediately (CLEARED)", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Return Notes") }, modifier = Modifier.fillMaxWidth())
                    Text(
                        "Credit Note Total: ${sale.currencyCode} %.2f".format(Locale.US, totalCreditDisplay / 100.0),
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.GreenPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = drafts.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        onIssueCreditNote(sale.id, drafts, reasonName, notes, refundPaidNow)
                        modalDrafts.clearPrefix(retPrefix)
                        returnTarget = null
                    }
                ) { Text("Issue Credit Note (${drafts.size})") }
            },
            dismissButton = { TextButton(onClick = { returnTarget = null }) { Text("Cancel") } }
        )
    }
}
