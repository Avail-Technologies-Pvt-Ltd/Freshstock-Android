package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceItemEntity
import com.freshstock.pos.data.local.entity.SupplierPaymentEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.domain.repository.SupplierInvoiceLineDraft
import com.freshstock.pos.ui.components.FreshDatePickerField
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.components.rememberModalDraftList
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

private data class UiInvoiceLine(
    val product: ProductEntity? = null,
    val pendingProductName: String? = null,
    val baseUom: String = product?.baseUom ?: "KG",
    val qtyMilli: Long,
    val uomCode: String,
    val factorToBase: Long,
    val unitCostPerInputCents: Long,
    val expiryDate: Long?,
    val sellPriceCents: Long? = null
) {
    val displayName: String
        get() = product?.name ?: (pendingProductName?.trim()?.takeIf { it.isNotBlank() } ?: "Unnamed Product")
    val isNewProduct: Boolean
        get() = product == null
}

private data class UomOption(val code: String, val label: String, val factorToBase: Long)

private val DEFAULT_INVOICE_UOMS = listOf(
    UomOption("KGS", "Kilograms (KGS)", 1000L),
    UomOption("G", "Grams (G)", 1L),
    UomOption("BOX_20KG", "20kg Carton", 20_000L),
    UomOption("PIECE", "Piece", 1000L)
)

@Composable
fun SupplierIntakePane(
    suppliers: List<SupplierEntity>,
    products: List<ProductEntity>,
    batches: List<InventoryBatchEntity>,
    recentInvoices: List<SupplierInvoiceEntity>,
    invoiceItems: List<SupplierInvoiceItemEntity>,
    supplierPayments: List<SupplierPaymentEntity>,
    massUnits: List<MassUnitEntity>,
    currencyCode: String,
    onPostInvoice: (
        supplierId: String?,
        newSupplierName: String?,
        invoiceNumber: String,
        lines: List<SupplierInvoiceLineDraft>,
        notes: String,
        amountPaidCents: Long,
        paymentMethod: String,
        paymentReference: String,
        discountCents: Long
    ) -> Unit,
    onAddFollowUpPayment: (invoiceId: String, amountCents: Long, method: String, reference: String, paidAt: Long) -> Unit,
    onAddSupplier: (name: String, phone: String, notes: String) -> Unit,
    onRecordSpoilage: (productId: String, lossGramsOrMilli: Long, reason: String) -> Unit,
    openReceiveModalSignal: Boolean = false,
    onConsumeReceiveModalSignal: () -> Unit = {}
) {
    val dynamicUoms = remember(massUnits) {
        val active = massUnits.filter { it.isActive }.map {
            UomOption(it.code, it.label, it.gramsPerUnit.roundToLong().coerceAtLeast(1L))
        }
        (active + UomOption("PIECE", "Piece", 1000L)).distinctBy { it.code }.ifEmpty { DEFAULT_INVOICE_UOMS }
    }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var showReceiveModal by remember { mutableStateOf(false) }
    LaunchedEffect(openReceiveModalSignal) {
        if (openReceiveModalSignal) {
            showReceiveModal = true
            onConsumeReceiveModalSignal()
        }
    }
    var showNewSupplierDialog by remember { mutableStateOf(false) }
    var spoilageTargetProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var inspectingInvoice by remember { mutableStateOf<SupplierInvoiceEntity?>(null) }
    var payInvoiceTarget by remember { mutableStateOf<SupplierInvoiceEntity?>(null) }

    val supplierMap = remember(suppliers) { suppliers.associateBy { it.id } }
    val productMap = remember(products) { products.associateBy { it.id } }
    val itemsByInvoice = remember(invoiceItems) { invoiceItems.groupBy { it.invoiceId } }
    val paymentsByInvoice = remember(supplierPayments) { supplierPayments.groupBy { it.invoiceId } }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val filteredInvoices = remember(recentInvoices, searchQuery, statusFilter, supplierMap) {
        recentInvoices.filter { inv ->
            val supName = supplierMap[inv.supplierId]?.name ?: ""
            val stOk = when (statusFilter) {
                "ALL" -> true
                "UNPAID" -> inv.status.equals("UNPAID", ignoreCase = true) || inv.status.equals("CREDIT", ignoreCase = true)
                else -> inv.status.equals(statusFilter, ignoreCase = true)
            }
            val qOk = searchQuery.isBlank() ||
                inv.invoiceNumber.contains(searchQuery, ignoreCase = true) ||
                supName.contains(searchQuery, ignoreCase = true) ||
                inv.paymentReference.contains(searchQuery, ignoreCase = true)
            stOk && qOk
        }
    }

    val totalReceivedCents = remember(filteredInvoices) { filteredInvoices.sumOf { it.totalCostCents } }
    val totalPaidCents = remember(filteredInvoices) { filteredInvoices.sumOf { it.amountPaidCents } }
    val totalBalanceCents = (totalReceivedCents - totalPaidCents).coerceAtLeast(0L)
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
                InvoiceKpiCard("Received Invoices", "${filteredInvoices.size}", FreshStockColors.NavyDark, Modifier.weight(1f))
                InvoiceKpiCard("Total Billed Cost", "$currencyCode %.2f".format(Locale.US, totalReceivedCents / 100.0), FreshStockColors.NavyMid, Modifier.weight(1f))
                InvoiceKpiCard("Total Paid", "$currencyCode %.2f".format(Locale.US, totalPaidCents / 100.0), FreshStockColors.GreenPrimary, Modifier.weight(1f))
                InvoiceKpiCard(
                    "Balance Payable",
                    "$currencyCode %.2f".format(Locale.US, totalBalanceCents / 100.0),
                    if (totalBalanceCents > 0L) FreshStockColors.WarningAmber else FreshStockColors.GreenPrimary,
                    Modifier.weight(1f)
                )
            }
        }

        // Action Bar: Search, Filters, + Supplier, Spoilage, + Receive Invoice Modal Button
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
                    placeholder = { Text("Search invoice #, supplier...") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = { showNewSupplierDialog = true }, shape = ContinuousRoundedCornerShape(12.dp)) {
                    Text("+ Supplier", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    enabled = products.isNotEmpty(),
                    onClick = { spoilageTargetProduct = products.firstOrNull() },
                    shape = ContinuousRoundedCornerShape(12.dp)
                ) {
                    Text("Spoilage", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { showReceiveModal = true },
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    shape = ContinuousRoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Receive New Invoice", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }

        // Status Filters
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All Invoices", "UNPAID" to "Unpaid", "PARTIAL" to "Partial", "PAID" to "Paid").forEach { (code, label) ->
                    FilterChip(
                        selected = statusFilter == code,
                        onClick = { statusFilter = code },
                        label = { Text(label, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }

        // Received Invoices Table Header
        item {
            Surface(
                shape = ContinuousRoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                color = FreshStockColors.NavyDark,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("INVOICE #", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.25f))
                    Text("SUPPLIER", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.35f))
                    Text("RECEIVED", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.05f))
                    Text("LINES", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                    Text("TOTAL", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.95f))
                    Text("PAID", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                    Text("BALANCE", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.85f))
                    Text("STATUS & PAY", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.15f))
                }
            }
        }

        if (filteredInvoices.isEmpty()) {
            item {
                Surface(
                    color = FreshStockColors.GlassSurface,
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    shape = ContinuousRoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp),
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No received invoices yet. Tap '+ Receive New Invoice' to record stock delivery & payment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filteredInvoices, key = { it.id }) { inv ->
                val supName = supplierMap[inv.supplierId]?.name ?: inv.supplierId
                val linesCount = itemsByInvoice[inv.id]?.size ?: 0
                val balanceCents = (inv.totalCostCents - inv.amountPaidCents).coerceAtLeast(0L)
                Surface(
                    color = FreshStockColors.GlassSurface,
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspectingInvoice = inv }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(inv.invoiceNumber, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark, maxLines = 1, softWrap = false, modifier = Modifier.weight(1.25f).padding(end = 6.dp))
                        Text(supName, style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.weight(1.35f).padding(end = 6.dp))
                        Text(fmt.format(Date(inv.receivedAt)), style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary, modifier = Modifier.weight(1.05f).padding(end = 4.dp))
                        Text("$linesCount", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.55f))
                        Text("$currencyCode %.2f".format(Locale.US, inv.totalCostCents / 100.0), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.weight(0.95f).padding(end = 6.dp))
                        Text(
                            if (inv.amountPaidCents > 0L) {
                                "$currencyCode %.2f (%s)".format(Locale.US, inv.amountPaidCents / 100.0, inv.paymentMethod)
                            } else {
                                "$currencyCode 0.00"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (inv.amountPaidCents > 0L) FreshStockColors.GreenPrimary else FreshStockColors.TextSecondary,
                            modifier = Modifier.weight(1.1f).padding(end = 6.dp)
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
                            modifier = Modifier.weight(1.15f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val normalizedStatus = if (inv.status.equals("CREDIT", ignoreCase = true)) "UNPAID" else inv.status
                            Surface(
                                color = when (normalizedStatus) {
                                    "PAID", "POSTED" -> FreshStockColors.GreenSoft
                                    "PARTIAL" -> FreshStockColors.WarningSoft
                                    else -> FreshStockColors.ErrorSoft
                                },
                                shape = ContinuousRoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    normalizedStatus,
                                    color = when (normalizedStatus) {
                                        "PAID", "POSTED" -> FreshStockColors.GreenOnSoft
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
                                    onClick = { payInvoiceTarget = inv },
                                    shape = ContinuousRoundedCornerShape(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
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

    if (showReceiveModal) {
        ReceiveInvoiceModal(
            suppliers = suppliers,
            products = products,
            uoms = dynamicUoms,
            existingInvoiceCount = recentInvoices.size,
            currencyCode = currencyCode,
            onDismiss = { showReceiveModal = false },
            onCommit = { supId, newSupName, invNum, lines, notes, paidCents, payMethod, payRef, discCents ->
                onPostInvoice(supId, newSupName, invNum, lines, notes, paidCents, payMethod, payRef, discCents)
                showReceiveModal = false
            }
        )
    }

    inspectingInvoice?.let { inv ->
        val items = itemsByInvoice[inv.id].orEmpty()
        val pays = paymentsByInvoice[inv.id].orEmpty()
        val supName = supplierMap[inv.supplierId]?.name ?: inv.supplierId
        val balanceCents = (inv.totalCostCents - inv.amountPaidCents).coerceAtLeast(0L)
        AlertDialog(
            onDismissRequest = { inspectingInvoice = null },
            title = { Text("Invoice ${inv.invoiceNumber} - $supName", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Received: ${fmt.format(Date(inv.receivedAt))} • Status: ${inv.status}", style = MaterialTheme.typography.bodySmall)
                    if (inv.notes.isNotBlank()) {
                        Text("Notes: ${inv.notes}", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                    HorizontalDivider()
                    items.forEach { line ->
                        val prod = productMap[line.productId]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prod?.name ?: line.productId, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${"%.3f".format(Locale.US, line.inputQtyMilli / 1000.0)} ${line.inputUomCode} -> ${UomConverter.formatBaseQty(line.baseQtyReceived, prod?.baseUom ?: "KG")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshStockColors.TextSecondary
                                )
                            }
                            Text("$currencyCode %.2f".format(Locale.US, line.lineTotalCostCents / 100.0), fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider()
                    if (inv.discountCents > 0L) {
                        Text("Invoice Discount: -$currencyCode %.2f".format(Locale.US, inv.discountCents / 100.0), color = FreshStockColors.GreenPrimary)
                    }
                    Text("Total Billed: $currencyCode %.2f".format(Locale.US, inv.totalCostCents / 100.0), fontWeight = FontWeight.Bold)
                    Text("Paid Total: $currencyCode %.2f".format(Locale.US, inv.amountPaidCents / 100.0), color = FreshStockColors.GreenPrimary)
                    Text("Balance: $currencyCode %.2f".format(Locale.US, balanceCents / 100.0), color = if (balanceCents > 0L) FreshStockColors.WarningAmber else FreshStockColors.TextSecondary)

                    if (pays.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Payment Installment History (${pays.size}):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        pays.forEach { p ->
                            Text("• ${fmt.format(Date(p.paidAt))}: $currencyCode ${"%.2f".format(Locale.US, p.amountCents / 100.0)} (${p.method}${p.reference.takeIf { it.isNotBlank() }?.let { " #$it" } ?: ""})", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (balanceCents > 0L) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            onClick = {
                                inspectingInvoice = null
                                payInvoiceTarget = inv
                            }
                        ) { Text("Record Payment") }
                    }
                    Button(onClick = { inspectingInvoice = null }) { Text("Close") }
                }
            }
        )
    }

    payInvoiceTarget?.let { inv ->
        val drafts = LocalModalDrafts.current
        val payPrefix = "pay_invoice:${inv.id}:"
        val balanceCents = (inv.totalCostCents - inv.amountPaidCents).coerceAtLeast(0L)
        val supName = supplierMap[inv.supplierId]?.name ?: "Supplier"
        var amtText by rememberModalDraft("${payPrefix}amt") { "%.2f".format(Locale.US, balanceCents / 100.0) }
        var method by rememberModalDraft("${payPrefix}method") { "CASH" }
        var refText by rememberModalDraft("${payPrefix}ref") { "PAY-${inv.invoiceNumber}-2" }
        var paidAtMillis by rememberModalDraft("${payPrefix}date") { System.currentTimeMillis() }
        val payScroll = rememberScrollState()

        Dialog(
            onDismissRequest = { payInvoiceTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = ContinuousRoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier
                    .widthIn(min = 480.dp, max = 580.dp)
                    .heightIn(max = 580.dp)
                    .imePadding()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Record Invoice Payment",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                            Text(
                                text = "${inv.invoiceNumber} • $supName",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        IconButton(onClick = { payInvoiceTarget = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }

                    HorizontalDivider(color = FreshStockColors.BorderLight)

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .drawVerticalScrollbar(payScroll)
                            .verticalScroll(payScroll)
                            .padding(end = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = FreshStockColors.SurfaceMuted,
                            shape = ContinuousRoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "REMAINING BALANCE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                    Text(
                                        text = "$currencyCode %.2f".format(Locale.US, balanceCents / 100.0),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = FreshStockColors.WarningAmber
                                    )
                                    Text(
                                        text = "Total: $currencyCode ${"%.2f".format(Locale.US, inv.totalCostCents / 100.0)} • Paid: $currencyCode ${"%.2f".format(Locale.US, inv.amountPaidCents / 100.0)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }
                                OutlinedButton(
                                    onClick = { amtText = "%.2f".format(Locale.US, balanceCents / 100.0) },
                                    shape = ContinuousRoundedCornerShape(10.dp)
                                ) {
                                    Text("Pay Full", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Payment Method",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = FreshStockColors.NavyDark
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("CASH" to "Cash", "BANK_TRANSFER" to "Bank Transfer", "MOBILE_MONEY" to "Mobile Money").forEach { (code, label) ->
                                    FilterChip(
                                        selected = method == code,
                                        onClick = { method = code },
                                        label = { Text(label, maxLines = 1, softWrap = false) }
                                    )
                                }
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
                            label = { Text("Amount ($currencyCode)") },
                            supportingText = { Text("Enter partial or full payment amount") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = refText,
                            onValueChange = { refText = it },
                            label = { Text("Payment Reference") },
                            singleLine = true,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider(color = FreshStockColors.BorderLight)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { payInvoiceTarget = null }) {
                            Text("Cancel")
                        }
                        val cents = ((amtText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        Button(
                            enabled = cents > 0L,
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            shape = ContinuousRoundedCornerShape(12.dp),
                            onClick = {
                                onAddFollowUpPayment(inv.id, cents, method, refText, paidAtMillis)
                                drafts.clearPrefix(payPrefix)
                                payInvoiceTarget = null
                            }
                        ) {
                            Text("Save Payment", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showNewSupplierDialog) {
        val drafts = LocalModalDrafts.current
        val supPrefix = "new_supplier:"
        var supName by rememberModalDraft("${supPrefix}name") { "" }
        var supPhone by rememberModalDraft("${supPrefix}phone") { "" }
        var supNotes by rememberModalDraft("${supPrefix}notes") { "" }
        AlertDialog(
            onDismissRequest = { showNewSupplierDialog = false },
            title = { Text("Add Supplier", color = FreshStockColors.NavyDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = supName, onValueChange = { supName = it }, label = { Text("Supplier Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = supPhone, onValueChange = { supPhone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = supNotes, onValueChange = { supNotes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = supName.isNotBlank(), onClick = {
                    onAddSupplier(supName, supPhone, supNotes)
                    drafts.clearPrefix(supPrefix)
                    showNewSupplierDialog = false
                }) { Text("Save Supplier") }
            },
            dismissButton = { TextButton(onClick = { showNewSupplierDialog = false }) { Text("Cancel") } }
        )
    }

    spoilageTargetProduct?.let { initialProd ->
        val drafts = LocalModalDrafts.current
        val spoilPrefix = "spoilage:"
        var chosenProdId by rememberModalDraft("${spoilPrefix}prodId") { initialProd.id }
        val chosenProd = products.firstOrNull { it.id == chosenProdId } ?: initialProd
        var prodDropOpen by remember { mutableStateOf(false) }
        var lossKg by rememberModalDraft("${spoilPrefix}loss") { "0.500" }
        var reason by rememberModalDraft("${spoilPrefix}reason") { "Trim / Moisture Loss" }

        AlertDialog(
            onDismissRequest = { spoilageTargetProduct = null },
            title = { Text("Record Spoilage / Trim Loss (FIFO)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        OutlinedButton(onClick = { prodDropOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(chosenProd.name)
                        }
                        DropdownMenu(expanded = prodDropOpen, onDismissRequest = { prodDropOpen = false }) {
                            products.forEach { p ->
                                DropdownMenuItem(text = { Text(p.name) }, onClick = {
                                    chosenProdId = p.id
                                    prodDropOpen = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = lossKg,
                        onValueChange = { lossKg = it },
                        label = { Text("Loss Qty (${chosenProd.baseUom})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val milli = ((lossKg.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                    onRecordSpoilage(chosenProd.id, milli, reason)
                    drafts.clearPrefix(spoilPrefix)
                    spoilageTargetProduct = null
                }) { Text("Deduct FIFO") }
            },
            dismissButton = { TextButton(onClick = { spoilageTargetProduct = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun <T> SearchablePickerField(
    label: String,
    placeholder: String,
    items: List<T>,
    selectedItem: T?,
    itemKey: (T) -> String,
    itemTitle: (T) -> String,
    itemSubtitle: (T) -> String,
    matchesQuery: (T, String) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    initialQuery: String = selectedItem?.let(itemTitle) ?: "",
    allowCustomText: Boolean = false,
    isExactMatch: (T, String) -> Boolean = { item, q -> itemTitle(item).equals(q, ignoreCase = true) },
    onQueryChange: ((String) -> Unit)? = null,
    resetTrigger: Int = 0,
    externalFocusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    var query by remember { mutableStateOf(initialQuery) }
    var expanded by remember { mutableStateOf(false) }
    val focusRequester = externalFocusRequester ?: remember { FocusRequester() }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            query = ""
            expanded = false
        }
    }

    LaunchedEffect(selectedItem) {
        if (selectedItem != null && query.isBlank()) {
            query = itemTitle(selectedItem)
        }
    }

    val filtered = remember(items, query, expanded, selectedItem) {
        val currentTitle = selectedItem?.let(itemTitle)
        if (query.isBlank() || (currentTitle != null && query == currentTitle && expanded)) {
            items
        } else {
            items.filter { matchesQuery(it, query.trim()) }
        }
    }

    val trimmedQuery = query.trim()
    val showCreateNewOption = allowCustomText &&
        trimmedQuery.isNotBlank() &&
        selectedItem == null &&
        items.none { isExactMatch(it, trimmedQuery) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { next ->
                query = next
                expanded = true
                onQueryChange?.invoke(next)
            },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showCreateNewOption) {
                        Surface(
                            color = FreshStockColors.WarningAmber.copy(alpha = 0.16f),
                            shape = ContinuousRoundedCornerShape(999.dp)
                        ) {
                            Text(
                                "New",
                                color = FreshStockColors.WarningAmber,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            expanded = true
                            onQueryChange?.invoke("")
                            focusRequester.requestFocus()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Toggle list", modifier = Modifier.size(20.dp))
                    }
                }
            },
            supportingText = if (showCreateNewOption) {
                {
                    Text(
                        "Will create \"$trimmedQuery\" on commit",
                        color = FreshStockColors.WarningAmber,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            } else null,
            singleLine = true,
            keyboardOptions = keyboardOptions,
            keyboardActions = KeyboardActions(
                onNext = {
                    expanded = false
                    keyboardActions.onNext?.invoke(this)
                },
                onDone = {
                    expanded = false
                    keyboardActions.onDone?.invoke(this)
                }
            ),
            shape = ContinuousRoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
        )

        if (expanded) {
            val listScroll = rememberScrollState()
            Surface(
                color = Color.White,
                shape = ContinuousRoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, FreshStockColors.NavyMid.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 185.dp)
            ) {
                if (filtered.isEmpty() && !showCreateNewOption) {
                    Text(
                        "No matches for \"$query\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawVerticalScrollbar(listScroll)
                            .verticalScroll(listScroll)
                            .padding(end = 6.dp)
                    ) {
                        if (showCreateNewOption) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(FreshStockColors.GreenSoft.copy(alpha = 0.7f))
                                    .clickable {
                                        query = trimmedQuery
                                        onQueryChange?.invoke(trimmedQuery)
                                        expanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = FreshStockColors.GreenPrimary, modifier = Modifier.size(16.dp))
                                Text(
                                    "Use new \"$trimmedQuery\" (creates on commit)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FreshStockColors.GreenOnSoft
                                )
                            }
                            if (filtered.isNotEmpty()) {
                                HorizontalDivider(color = FreshStockColors.BorderLight)
                            }
                        }
                        filtered.forEachIndexed { idx, entry ->
                            val isSelected = selectedItem != null && itemKey(entry) == itemKey(selectedItem)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) FreshStockColors.GreenSoft else Color.Transparent)
                                    .clickable {
                                        onSelect(entry)
                                        query = itemTitle(entry)
                                        expanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        itemTitle(entry),
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = FreshStockColors.NavyDark,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    val sub = itemSubtitle(entry)
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                                    }
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = FreshStockColors.GreenPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (idx < filtered.lastIndex) {
                                HorizontalDivider(color = FreshStockColors.BorderLight.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiveInvoiceModal(
    suppliers: List<SupplierEntity>,
    products: List<ProductEntity>,
    uoms: List<UomOption>,
    existingInvoiceCount: Int,
    currencyCode: String,
    onDismiss: () -> Unit,
    onCommit: (
        supplierId: String?,
        newSupplierName: String?,
        invoiceNumber: String,
        lines: List<SupplierInvoiceLineDraft>,
        notes: String,
        amountPaidCents: Long,
        paymentMethod: String,
        paymentReference: String,
        discountCents: Long
    ) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val invPrefix = "receive_invoice:"
    val dateStamp = remember { SimpleDateFormat("MMdd", Locale.US).format(Date()) }
    val defaultInvNo = remember(existingInvoiceCount) {
        "INV-$dateStamp-${(existingInvoiceCount + 1).toString().padStart(3, '0')}"
    }

    var isReviewStep by rememberModalDraft("${invPrefix}isReviewStep") { false }
    var editingReviewIndex by remember { mutableStateOf<Int?>(null) }
    var selectedSupplier by rememberModalDraft<SupplierEntity?>("${invPrefix}selectedSupplier") { suppliers.firstOrNull() }
    var typedSupplierName by rememberModalDraft("${invPrefix}typedSupplier") { suppliers.firstOrNull()?.name ?: "" }
    var invoiceNumber by rememberModalDraft("${invPrefix}invoiceNumber") { defaultInvNo }

    var selectedProduct by rememberModalDraft<ProductEntity?>("${invPrefix}selectedProduct") { null }
    var typedProductName by rememberModalDraft("${invPrefix}typedProduct") { "" }
    var productPickerResetKey by remember { mutableStateOf(0) }
    var lineEntryError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(suppliers) {
        if (selectedSupplier == null && typedSupplierName.isBlank() && suppliers.isNotEmpty()) {
            selectedSupplier = suppliers.first()
            typedSupplierName = suppliers.first().name
        }
    }
    fun defaultUomForProduct(product: ProductEntity?): UomOption {
        val isPiece = product?.baseUom.equals("PIECE", ignoreCase = true)
        return if (isPiece) {
            uoms.firstOrNull { it.code.equals("PIECE", ignoreCase = true) || it.code.equals("PCS", ignoreCase = true) }
                ?: UomOption("PIECE", "Piece", 1000L)
        } else {
            uoms.firstOrNull { !it.code.equals("PIECE", ignoreCase = true) && !it.code.equals("PCS", ignoreCase = true) }
                ?: uoms.first()
        }
    }

    var selectedUom by rememberModalDraft("${invPrefix}selectedUom") { defaultUomForProduct(null) }
    var uomMenuOpen by remember { mutableStateOf(false) }
    var qtyInput by rememberModalDraft("${invPrefix}qtyInput") { "" }
    var unitCostInput by rememberModalDraft("${invPrefix}unitCostInput") { "" }
    var sellPriceInput by rememberModalDraft("${invPrefix}sellPriceInput") { "" }
    var expiryDaysInput by rememberModalDraft("${invPrefix}expiryDaysInput") { "14" }

    val productFocusRequester = remember { FocusRequester() }
    val qtyFocusRequester = remember { FocusRequester() }
    val costFocusRequester = remember { FocusRequester() }
    val sellFocusRequester = remember { FocusRequester() }
    val expFocusRequester = remember { FocusRequester() }

    val draftLines = rememberModalDraftList<UiInvoiceLine>("${invPrefix}draftLines")

    val isCurrentEntryValid = (selectedProduct != null || typedProductName.trim().isNotBlank()) &&
        ((qtyInput.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong() > 0L &&
        ((unitCostInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong() >= 0L

    fun commitEntryLine(refocusProduct: Boolean = true): Boolean {
        val prod = selectedProduct
        val customName = if (prod == null) typedProductName.trim() else null
        if (prod == null && customName.isNullOrBlank()) {
            lineEntryError = "Select or type a product first."
            productFocusRequester.requestFocus()
            return false
        }
        val qtyMilli = ((qtyInput.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
        if (qtyMilli <= 0L) {
            lineEntryError = "Enter a quantity greater than 0."
            qtyFocusRequester.requestFocus()
            return false
        }
        val costCents = ((unitCostInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
        if (costCents < 0L) {
            lineEntryError = "Unit cost cannot be negative."
            costFocusRequester.requestFocus()
            return false
        }
        val inferredBaseUom = prod?.baseUom ?: if (selectedUom.code == "PIECE") "PIECE" else "KG"
        val parsedSellCents = sellPriceInput.toDoubleOrNull()
            ?.let { (it * 100.0).roundToLong() }
            ?.takeIf { it > 0L }
            ?: prod?.sellPriceCents
        val days = expiryDaysInput.toLongOrNull()
        val expMs = days?.let { System.currentTimeMillis() + TimeUnit.DAYS.toMillis(it) }
        draftLines.add(
            UiInvoiceLine(
                product = prod,
                pendingProductName = customName,
                baseUom = inferredBaseUom,
                qtyMilli = qtyMilli,
                uomCode = selectedUom.code,
                factorToBase = selectedUom.factorToBase,
                unitCostPerInputCents = costCents,
                expiryDate = expMs,
                sellPriceCents = parsedSellCents
            )
        )
        selectedProduct = null
        typedProductName = ""
        qtyInput = ""
        unitCostInput = ""
        sellPriceInput = ""
        selectedUom = defaultUomForProduct(null)
        lineEntryError = null
        productPickerResetKey += 1
        if (refocusProduct) {
            productFocusRequester.requestFocus()
        }
        return true
    }

    val subtotalInvoiceCents = draftLines.sumOf { (it.qtyMilli * it.unitCostPerInputCents) / 1000L }
    var discountInput by rememberModalDraft("${invPrefix}discountInput") { "0.00" }
    val discountCents = ((discountInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
    val totalInvoiceCents = (subtotalInvoiceCents - discountCents).coerceAtLeast(0L)
    val modalScrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = ContinuousRoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier
                .widthIn(min = 760.dp, max = 940.dp)
                .fillMaxHeight(0.92f)
                .imePadding()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Header & Step Indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (!isReviewStep) "Receive New Supplier Invoice" else "Review Invoice Before Committing",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            text = if (!isReviewStep) "Step 1 of 2: Supplier & Item Lines (Received Unpaid)" else "Step 2 of 2: Verify FIFO Batches & Invoice Total",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = if (!isReviewStep) FreshStockColors.NavyDark else FreshStockColors.GreenSoft,
                            shape = ContinuousRoundedCornerShape(999.dp)
                        ) {
                            Text(
                                "1. Entry",
                                color = if (!isReviewStep) Color.White else FreshStockColors.GreenOnSoft,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = if (isReviewStep) FreshStockColors.GreenPrimary else FreshStockColors.SurfaceMuted,
                            shape = ContinuousRoundedCornerShape(999.dp)
                        ) {
                            Text(
                                "2. Review & Commit",
                                color = if (isReviewStep) Color.White else FreshStockColors.TextSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                // Scrollable Body with Visible Scrollbar
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .drawVerticalScrollbar(modalScrollState)
                        .verticalScroll(modalScrollState)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isReviewStep) {
                        // Searchable Supplier + Invoice Number (No Delivery Notes)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            SearchablePickerField(
                                label = "Supplier (Search or type new name)",
                                placeholder = "Type supplier name...",
                                items = suppliers,
                                selectedItem = selectedSupplier,
                                initialQuery = typedSupplierName,
                                allowCustomText = true,
                                itemKey = { it.id },
                                itemTitle = { it.name },
                                itemSubtitle = { it.phone.ifBlank { it.notes } },
                                matchesQuery = { s, q ->
                                    s.name.contains(q, ignoreCase = true) || s.phone.contains(q, ignoreCase = true)
                                },
                                isExactMatch = { s, q -> s.name.equals(q, ignoreCase = true) },
                                onQueryChange = { q ->
                                    typedSupplierName = q
                                    val cur = selectedSupplier
                                    if (cur != null && !cur.name.equals(q.trim(), ignoreCase = true)) {
                                        selectedSupplier = null
                                    }
                                },
                                onSelect = { sup ->
                                    selectedSupplier = sup
                                    typedSupplierName = sup.name
                                },
                                modifier = Modifier.weight(1.35f)
                            )
                            OutlinedTextField(
                                value = invoiceNumber,
                                onValueChange = { invoiceNumber = it },
                                label = { Text("Invoice Number") },
                                singleLine = true,
                                modifier = Modifier.weight(0.85f)
                            )
                        }

                        // Item Line Adder Card
                        Surface(
                            color = FreshStockColors.SurfaceMuted,
                            shape = ContinuousRoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Add Item Line to Invoice", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    Text(
                                        "Press Enter / Done on the keyboard to add the line and clear for the next item.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }

                                SearchablePickerField(
                                    label = "Product (Search or type new cut)",
                                    placeholder = "Type cut name or SKU...",
                                    items = products,
                                    selectedItem = selectedProduct,
                                    initialQuery = typedProductName,
                                    allowCustomText = true,
                                    resetTrigger = productPickerResetKey,
                                    externalFocusRequester = productFocusRequester,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(
                                        onNext = { qtyFocusRequester.requestFocus() }
                                    ),
                                    itemKey = { it.id },
                                    itemTitle = { "${it.name} (${it.baseUom})" },
                                    itemSubtitle = {
                                        "SKU: ${it.sku}${it.barcode?.let { b -> " • BC: $b" } ?: ""} • Sell: $currencyCode ${"%.2f".format(Locale.US, it.sellPriceCents / 100.0)}"
                                    },
                                    matchesQuery = { p, q ->
                                        p.name.contains(q, ignoreCase = true) ||
                                            p.sku.contains(q, ignoreCase = true) ||
                                            (p.barcode ?: "").contains(q, ignoreCase = true)
                                    },
                                    isExactMatch = { p, q ->
                                        p.name.equals(q, ignoreCase = true) || "${p.name} (${p.baseUom})".equals(q, ignoreCase = true)
                                    },
                                    onQueryChange = { q ->
                                        typedProductName = q
                                        lineEntryError = null
                                        val cur = selectedProduct
                                        if (cur != null && !("${cur.name} (${cur.baseUom})").equals(q.trim(), ignoreCase = true) && !cur.name.equals(q.trim(), ignoreCase = true)) {
                                            selectedProduct = null
                                        }
                                    },
                                    onSelect = { prod ->
                                        selectedProduct = prod
                                        typedProductName = prod.name
                                        lineEntryError = null
                                        selectedUom = defaultUomForProduct(prod)
                                        unitCostInput = "%.2f".format(Locale.US, (prod.sellPriceCents * 0.65) / 100.0)
                                        sellPriceInput = "%.2f".format(Locale.US, prod.sellPriceCents / 100.0)
                                        qtyFocusRequester.requestFocus()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = qtyInput,
                                        onValueChange = {
                                            qtyInput = it
                                            lineEntryError = null
                                        },
                                        label = { Text("Qty") },
                                        placeholder = { Text("0") },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = ImeAction.Next
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = { costFocusRequester.requestFocus() }
                                        ),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .focusRequester(qtyFocusRequester)
                                    )
                                    Box(modifier = Modifier.weight(0.9f)) {
                                        OutlinedButton(onClick = { uomMenuOpen = true }, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                                            Text(selectedUom.code)
                                        }
                                        DropdownMenu(expanded = uomMenuOpen, onDismissRequest = { uomMenuOpen = false }) {
                                            uoms.forEach { u ->
                                                DropdownMenuItem(text = { Text(u.label) }, onClick = {
                                                    selectedUom = u
                                                    uomMenuOpen = false
                                                })
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = unitCostInput,
                                        onValueChange = {
                                            unitCostInput = it
                                            lineEntryError = null
                                        },
                                        label = { Text("Cost/${selectedUom.code}") },
                                        placeholder = { Text("0.00") },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = ImeAction.Next
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = { sellFocusRequester.requestFocus() }
                                        ),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1.0f)
                                            .focusRequester(costFocusRequester)
                                    )
                                    val targetSellUom = selectedProduct?.baseUom ?: if (selectedUom.code == "PIECE") "PIECE" else "KG"
                                    OutlinedTextField(
                                        value = sellPriceInput,
                                        onValueChange = {
                                            sellPriceInput = it
                                            lineEntryError = null
                                        },
                                        label = { Text("Sell/$targetSellUom") },
                                        placeholder = { Text("0.00") },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = ImeAction.Next
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = { expFocusRequester.requestFocus() }
                                        ),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1.0f)
                                            .focusRequester(sellFocusRequester)
                                    )
                                    OutlinedTextField(
                                        value = expiryDaysInput,
                                        onValueChange = {
                                            expiryDaysInput = it
                                            lineEntryError = null
                                        },
                                        label = { Text("Exp(d)") },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { commitEntryLine(refocusProduct = true) }
                                        ),
                                        singleLine = true,
                                        modifier = Modifier
                                            .width(92.dp)
                                            .focusRequester(expFocusRequester)
                                            .onPreviewKeyEvent { event ->
                                                if (event.type == KeyEventType.KeyUp &&
                                                    (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                                ) {
                                                    commitEntryLine(refocusProduct = true)
                                                    true
                                                } else {
                                                    false
                                                }
                                            }
                                    )
                                }

                                if (!lineEntryError.isNullOrBlank()) {
                                    Text(
                                        text = lineEntryError!!,
                                        color = FreshStockColors.ErrorRed,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                // Current Draft Item Lines Table
                                HorizontalDivider(color = FreshStockColors.BorderLight)
                                Text("Invoice Item Lines (${draftLines.size}) - Total: $currencyCode %.2f".format(Locale.US, totalInvoiceCents / 100.0), fontWeight = FontWeight.SemiBold)
                                draftLines.forEachIndexed { idx, line ->
                                    val baseQty = UomConverter.toBaseQty(line.qtyMilli, line.factorToBase)
                                    val lineCost = (line.qtyMilli * line.unitCostPerInputCents) / 1000L
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val sellSummary = line.sellPriceCents?.let {
                                            " | Sell: $currencyCode %.2f/${line.baseUom}".format(Locale.US, it / 100.0)
                                        } ?: ""
                                        Text(
                                            "${idx + 1}. ${line.displayName}${if (line.isNewProduct) " [NEW]" else ""} - ${if (line.baseUom.equals("PIECE", true)) UomConverter.formatBaseQty(baseQty, "PIECE") else "${"%.3f".format(Locale.US, line.qtyMilli / 1000.0)} ${line.uomCode} (${UomConverter.formatBaseQty(baseQty, line.baseUom)})"} @ $currencyCode ${"%.2f".format(Locale.US, line.unitCostPerInputCents / 100.0)}$sellSummary",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text("$currencyCode %.2f".format(Locale.US, lineCost / 100.0), fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { draftLines.removeAt(idx) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove Line", tint = FreshStockColors.ErrorRed, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // Invoice Discount & Unpaid Terms Card (payments recorded separately)
                        Surface(
                            color = FreshStockColors.SurfaceMuted,
                            shape = ContinuousRoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1.4f)) {
                                    Text("Separate Supplier Payment Workflow", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    Text(
                                        "Invoices post as UNPAID ($currencyCode ${"%.2f".format(Locale.US, totalInvoiceCents / 100.0)} balance). Add partial or full payments from the Invoices table.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }
                                OutlinedTextField(
                                    value = discountInput,
                                    onValueChange = { discountInput = it },
                                    label = { Text("Invoice Discount ($currencyCode)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(0.7f)
                                )
                            }
                        }
                    } else {
                        // STEP 2: REVIEW BEFORE COMMITTING
                        Surface(
                            color = FreshStockColors.GreenSoft,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Posting this invoice will create ${draftLines.size} active FIFO stock batch(es) and record an UNPAID balance of $currencyCode %.2f.".format(
                                    Locale.US,
                                    totalInvoiceCents / 100.0
                                ),
                                color = FreshStockColors.GreenOnSoft,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        val supplierDisplay = selectedSupplier?.name
                            ?: typedSupplierName.trim().takeIf { it.isNotBlank() }?.let { "$it (New - creates on commit)" }
                            ?: "-"
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Supplier: $supplierDisplay", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                Text("Invoice #: $invoiceNumber", style = MaterialTheme.typography.bodyMedium)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Invoice Total: $currencyCode %.2f".format(Locale.US, totalInvoiceCents / 100.0), fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                if (discountCents > 0L) {
                                    Text("Discount: -$currencyCode %.2f".format(Locale.US, discountCents / 100.0), color = FreshStockColors.GreenPrimary)
                                }
                                Text("Initial Status: UNPAID (Pay separately)", color = FreshStockColors.WarningAmber, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        HorizontalDivider(color = FreshStockColors.BorderLight)
                        Text(
                            "Item Lines to Post (${draftLines.size}) - Tap any item to edit",
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        draftLines.forEachIndexed { idx, line ->
                            val baseQty = UomConverter.toBaseQty(line.qtyMilli, line.factorToBase)
                            val lineTotal = (line.qtyMilli * line.unitCostPerInputCents) / 1000L
                            val isEditingThis = editingReviewIndex == idx

                            Surface(
                                color = if (isEditingThis) Color.White else FreshStockColors.SurfaceMuted,
                                shape = ContinuousRoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    if (isEditingThis) 1.5.dp else 1.dp,
                                    if (isEditingThis) FreshStockColors.GreenPrimary else FreshStockColors.BorderLight
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ContinuousRoundedCornerShape(10.dp))
                                    .clickable {
                                        editingReviewIndex = if (isEditingThis) null else idx
                                    }
                            ) {
                                if (!isEditingThis) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text("${idx + 1}. ${line.displayName}", fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                                                if (line.isNewProduct) {
                                                    Surface(color = FreshStockColors.WarningAmber.copy(alpha = 0.16f), shape = ContinuousRoundedCornerShape(999.dp)) {
                                                        Text(
                                                            "New Product",
                                                            color = FreshStockColors.WarningAmber,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            val reviewSellTag = line.sellPriceCents?.let {
                                                " | Sell: $currencyCode %.2f/${line.baseUom}".format(Locale.US, it / 100.0)
                                            } ?: ""
                                            Text(
                                                "${"%.3f".format(Locale.US, line.qtyMilli / 1000.0)} ${line.uomCode} -> ${UomConverter.formatBaseQty(baseQty, line.baseUom)} @ $currencyCode ${"%.2f".format(Locale.US, line.unitCostPerInputCents / 100.0)}$reviewSellTag",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = FreshStockColors.TextSecondary
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("$currencyCode %.2f".format(Locale.US, lineTotal / 100.0), fontWeight = FontWeight.Bold, color = FreshStockColors.GreenPrimary)
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit Line", tint = FreshStockColors.NavyMid, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                } else {
                                    var editProduct by remember(line) { mutableStateOf(line.product) }
                                    var editProductName by remember(line) { mutableStateOf(line.product?.name ?: line.pendingProductName.orEmpty()) }
                                    var editQty by remember(line) { mutableStateOf("%.3f".format(Locale.US, line.qtyMilli / 1000.0)) }
                                    var editUom by remember(line, uoms) {
                                        mutableStateOf(uoms.firstOrNull { it.code == line.uomCode } ?: UomOption(line.uomCode, line.uomCode, line.factorToBase))
                                    }
                                    var editUomMenuOpen by remember { mutableStateOf(false) }
                                    var editCost by remember(line) { mutableStateOf("%.2f".format(Locale.US, line.unitCostPerInputCents / 100.0)) }
                                    var editSellPrice by remember(line) {
                                        mutableStateOf("%.2f".format(Locale.US, (line.sellPriceCents ?: line.product?.sellPriceCents ?: 0L) / 100.0))
                                    }
                                    val defaultExpDays = remember(line.expiryDate) {
                                        line.expiryDate?.let { ((it - System.currentTimeMillis()) / TimeUnit.DAYS.toMillis(1)).coerceAtLeast(1L).toString() } ?: ""
                                    }
                                    var editExpDays by remember(line) { mutableStateOf(defaultExpDays) }

                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Editing Item #${idx + 1}", fontWeight = FontWeight.Bold, color = FreshStockColors.GreenPrimary)
                                            TextButton(onClick = { editingReviewIndex = null }) { Text("Close") }
                                        }
                                        SearchablePickerField(
                                            label = "Product (Search or type new cut)",
                                            placeholder = "Type cut name or SKU...",
                                            items = products,
                                            selectedItem = editProduct,
                                            initialQuery = line.product?.let { "${it.name} (${it.baseUom})" } ?: line.pendingProductName.orEmpty(),
                                            allowCustomText = true,
                                            itemKey = { it.id },
                                            itemTitle = { "${it.name} (${it.baseUom})" },
                                            itemSubtitle = { "SKU: ${it.sku} • Sell: $currencyCode ${"%.2f".format(Locale.US, it.sellPriceCents / 100.0)}" },
                                            matchesQuery = { p, q ->
                                                p.name.contains(q, ignoreCase = true) ||
                                                    p.sku.contains(q, ignoreCase = true) ||
                                                    (p.barcode ?: "").contains(q, ignoreCase = true)
                                            },
                                            isExactMatch = { p, q ->
                                                p.name.equals(q, ignoreCase = true) || "${p.name} (${p.baseUom})".equals(q, ignoreCase = true)
                                            },
                                            onQueryChange = { q ->
                                                editProductName = q
                                                val cur = editProduct
                                                if (cur != null && !("${cur.name} (${cur.baseUom})").equals(q.trim(), ignoreCase = true) && !cur.name.equals(q.trim(), ignoreCase = true)) {
                                                    editProduct = null
                                                }
                                            },
                                            onSelect = { prod ->
                                                editProduct = prod
                                                editProductName = prod.name
                                                editUom = defaultUomForProduct(prod)
                                                editCost = "%.2f".format(Locale.US, (prod.sellPriceCents * 0.65) / 100.0)
                                                editSellPrice = "%.2f".format(Locale.US, prod.sellPriceCents / 100.0)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(
                                                value = editQty,
                                                onValueChange = { editQty = it },
                                                label = { Text("Qty") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(0.8f)
                                            )
                                            Box(modifier = Modifier.weight(0.85f)) {
                                                OutlinedButton(onClick = { editUomMenuOpen = true }, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                                                    Text(editUom.code)
                                                }
                                                DropdownMenu(expanded = editUomMenuOpen, onDismissRequest = { editUomMenuOpen = false }) {
                                                    uoms.forEach { u ->
                                                        DropdownMenuItem(text = { Text(u.label) }, onClick = {
                                                            editUom = u
                                                            editUomMenuOpen = false
                                                        })
                                                    }
                                                }
                                            }
                                            OutlinedTextField(
                                                value = editCost,
                                                onValueChange = { editCost = it },
                                                label = { Text("Cost/${editUom.code}") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(0.95f)
                                            )
                                            val editSellUom = editProduct?.baseUom ?: if (editUom.code == "PIECE") "PIECE" else "KG"
                                            OutlinedTextField(
                                                value = editSellPrice,
                                                onValueChange = { editSellPrice = it },
                                                label = { Text("Sell/$editSellUom") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(0.95f)
                                            )
                                            OutlinedTextField(
                                                value = editExpDays,
                                                onValueChange = { editExpDays = it },
                                                label = { Text("Exp(d)") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.width(82.dp)
                                            )
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            TextButton(
                                                onClick = {
                                                    draftLines.removeAt(idx)
                                                    editingReviewIndex = null
                                                }
                                            ) {
                                                Text("Remove Item", color = FreshStockColors.ErrorRed)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(onClick = { editingReviewIndex = null }) { Text("Cancel") }
                                                val parsedQty = ((editQty.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                                                val parsedCost = ((editCost.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                                                val hasProductChoice = editProduct != null || editProductName.trim().isNotBlank()
                                                Button(
                                                    enabled = hasProductChoice && parsedQty > 0L && parsedCost >= 0L,
                                                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                                    onClick = {
                                                        val expMs = editExpDays.toLongOrNull()?.let {
                                                            System.currentTimeMillis() + TimeUnit.DAYS.toMillis(it)
                                                        }
                                                        val resolvedBaseUom = editProduct?.baseUom ?: if (editUom.code == "PIECE") "PIECE" else "KG"
                                                        val parsedSellCents = editSellPrice.toDoubleOrNull()
                                                            ?.let { (it * 100.0).roundToLong() }
                                                            ?.takeIf { it > 0L }
                                                            ?: editProduct?.sellPriceCents
                                                        draftLines[idx] = UiInvoiceLine(
                                                            product = editProduct,
                                                            pendingProductName = if (editProduct == null) editProductName.trim() else null,
                                                            baseUom = resolvedBaseUom,
                                                            qtyMilli = parsedQty,
                                                            uomCode = editUom.code,
                                                            factorToBase = editUom.factorToBase,
                                                            unitCostPerInputCents = parsedCost,
                                                            expiryDate = expMs,
                                                            sellPriceCents = parsedSellCents
                                                        )
                                                        editingReviewIndex = null
                                                    }
                                                ) { Text("Update Item") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                // Footer Buttons
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (!isReviewStep) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Button(
                            enabled = (selectedSupplier != null || typedSupplierName.trim().isNotBlank()) &&
                                invoiceNumber.isNotBlank() &&
                                (draftLines.isNotEmpty() || isCurrentEntryValid),
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark),
                            onClick = {
                                if (isCurrentEntryValid) {
                                    commitEntryLine(refocusProduct = false)
                                }
                                if (draftLines.isNotEmpty()) {
                                    isReviewStep = true
                                }
                            }
                        ) {
                            Text("Review Invoice Before Committing ->")
                        }
                    } else {
                        OutlinedButton(onClick = {
                            editingReviewIndex = null
                            isReviewStep = false
                        }) {
                            Text("<- Back to Edit")
                        }
                        Button(
                            enabled = draftLines.isNotEmpty() && (selectedSupplier != null || typedSupplierName.trim().isNotBlank()),
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            onClick = {
                                val supId = selectedSupplier?.id
                                val newSupName = if (supId == null) typedSupplierName.trim().takeIf { it.isNotBlank() } else null
                                if (supId == null && newSupName == null) return@Button
                                val invoiceDraftLines = draftLines.map {
                                    SupplierInvoiceLineDraft(
                                        productId = it.product?.id,
                                        newProductName = if (it.product == null) it.pendingProductName?.trim() else null,
                                        newProductBaseUom = it.baseUom,
                                        inputQtyMilli = it.qtyMilli,
                                        inputUomCode = it.uomCode,
                                        factorToBase = it.factorToBase,
                                        unitCostPerInputCents = it.unitCostPerInputCents,
                                        expiryDate = it.expiryDate,
                                        sellPriceCents = it.sellPriceCents
                                    )
                                }
                                val finalInvNum = invoiceNumber
                                val finalDisc = discountCents
                                drafts.clearPrefix(invPrefix)
                                onCommit(supId, newSupName, finalInvNum, invoiceDraftLines, "", 0L, "UNPAID", "", finalDisc)
                            }
                        ) {
                            Text("Confirm & Commit Invoice")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoiceKpiCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Card(
        shape = ContinuousRoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}
