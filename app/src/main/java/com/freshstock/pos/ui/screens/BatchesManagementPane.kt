package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Print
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.AdjustmentReasonEntity
import com.freshstock.pos.data.local.entity.BatchAdjustmentEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ReturnOutEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.printing.ProductLabelPrintData
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun BatchesManagementPane(
    permissions: RolePermissions,
    companyName: String,
    batches: List<InventoryBatchEntity>,
    products: List<ProductEntity>,
    suppliers: List<SupplierEntity>,
    adjustmentReasons: List<AdjustmentReasonEntity>,
    batchAdjustments: List<BatchAdjustmentEntity>,
    returnReasons: List<ReturnReasonEntity>,
    returnsOut: List<ReturnOutEntity>,
    currencyCode: String,
    expiryWarningDays: Int = 7,
    onMarkBatchExpired: (batchId: String) -> Unit,
    onRecordBatchAdjustment: (batchId: String, isIncrease: Boolean, qtyMilli: Long, reasonId: String?, reasonName: String, notes: String) -> Unit,
    onRecordReturnOut: (batchId: String, qtyMilli: Long, supplierId: String?, reasonId: String?, reasonName: String, createSupplierCredit: Boolean, notes: String) -> Unit,
    onPrintBatchLabel: (ProductLabelPrintData) -> Unit
) {
    var statusFilter by remember { mutableStateOf("ACTIVE") }
    var searchQuery by remember { mutableStateOf("") }
    var adjustBatchTarget by remember { mutableStateOf<InventoryBatchEntity?>(null) }
    var returnBatchTarget by remember { mutableStateOf<InventoryBatchEntity?>(null) }
    var inspectBatchTarget by remember { mutableStateOf<InventoryBatchEntity?>(null) }

    val productMap = remember(products) { products.associateBy { it.id } }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val now = System.currentTimeMillis()
    val warningWindowMs = expiryWarningDays.coerceIn(1, 90).toLong() * 86_400_000L

    val filtered = remember(batches, statusFilter, searchQuery, productMap, warningWindowMs) {
        batches.filter { b ->
            val stOk = when (statusFilter) {
                "ALL" -> true
                "EXPIRING" -> b.status == "ACTIVE" && b.expiryDate != null && (b.expiryDate - now) <= warningWindowMs
                else -> b.status.equals(statusFilter, ignoreCase = true)
            }
            val prodName = productMap[b.productId]?.name ?: ""
            val qOk = searchQuery.isBlank() ||
                b.batchCode.contains(searchQuery, ignoreCase = true) ||
                prodName.contains(searchQuery, ignoreCase = true)
            stOk && qOk
        }
    }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(listState)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = ContinuousRoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text("Search batch code or product...") },
                        singleLine = true,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "ACTIVE" to "Active",
                            "EXPIRING" to "Expiring <= ${expiryWarningDays}d",
                            "DEPLETED" to "Depleted",
                            "EXPIRED" to "Expired",
                            "ALL" to "All"
                        ).forEach { (code, label) ->
                            FilterChip(
                                selected = statusFilter == code,
                                onClick = { statusFilter = code },
                                label = { Text(label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        }

        itemsIndexed(filtered, key = { _, b -> b.id }) { idx, batch ->
            val prod = productMap[batch.productId]
            val uom = prod?.baseUom ?: "KG"
            val isExpiringSoon = batch.expiryDate != null && (batch.expiryDate - now) <= 3L * 86_400_000L

            Card(
                shape = ContinuousRoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(
                    1.dp,
                    if (isExpiringSoon && batch.status == "ACTIVE") FreshStockColors.WarningAmber else FreshStockColors.BorderLight
                ),
                modifier = Modifier.fillMaxWidth().clickable { inspectBatchTarget = batch }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = FreshStockColors.NavyDark, shape = ContinuousRoundedCornerShape(6.dp)) {
                                Text(
                                    "#${idx + 1} FIFO",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text("${batch.batchCode} • ${prod?.name ?: batch.productId}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Surface(
                                color = when (batch.status) {
                                    "ACTIVE" -> FreshStockColors.GreenSoft
                                    "EXPIRED" -> FreshStockColors.ErrorSoft
                                    else -> FreshStockColors.SurfaceMuted
                                },
                                shape = ContinuousRoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    batch.status,
                                    color = when (batch.status) {
                                        "ACTIVE" -> FreshStockColors.GreenOnSoft
                                        "EXPIRED" -> FreshStockColors.ErrorRed
                                        else -> FreshStockColors.TextSecondary
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            "Source: ${batch.sourceType} • Received: ${fmt.format(Date(batch.receivedAt))}" +
                                (batch.expiryDate?.let { " • Exp: ${dayFmt.format(Date(it))}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${UomConverter.formatBaseQty(batch.remainingBaseQty, uom)} / ${UomConverter.formatBaseQty(batch.initialBaseQty, uom)}",
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                            if (permissions.canSeeProfitAndCost) {
                                Text(
                                    "Cost: $currencyCode %.2f / $uom".format(Locale.US, batch.unitCostCents / 100.0),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshStockColors.GreenPrimary
                                )
                            }
                        }

                        OutlinedButton(onClick = {
                            if (prod != null) {
                                onPrintBatchLabel(
                                    ProductLabelPrintData(
                                        companyName = companyName,
                                        productName = prod.name,
                                        sku = prod.sku,
                                        barcode = prod.barcode,
                                        priceFormatted = "$currencyCode ${"%.2f".format(Locale.US, prod.sellPriceCents / 100.0)}/${prod.baseUom}",
                                        batchCode = batch.batchCode,
                                        expiryFormatted = batch.expiryDate?.let { dayFmt.format(Date(it)) }
                                    )
                                )
                            }
                        }) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Label", maxLines = 1, softWrap = false)
                        }

                        if (batch.status == "ACTIVE" || batch.remainingBaseQty > 0L) {
                            OutlinedButton(onClick = { adjustBatchTarget = batch }) {
                                Text("Adjust", maxLines = 1, softWrap = false)
                            }
                        }
                        if (batch.remainingBaseQty > 0L) {
                            OutlinedButton(onClick = { returnBatchTarget = batch }) {
                                Text("Return Out", maxLines = 1, softWrap = false)
                            }
                        }
                        if (batch.status == "ACTIVE" && batch.remainingBaseQty > 0L) {
                            TextButton(onClick = { onMarkBatchExpired(batch.id) }) {
                                Text("Expire", color = FreshStockColors.ErrorRed, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }

    adjustBatchTarget?.let { batch ->
        val drafts = LocalModalDrafts.current
        val adjPrefix = "batch_adjust:${batch.id}:"
        val prod = productMap[batch.productId]
        val uom = prod?.baseUom ?: "KG"
        var isIncrease by rememberModalDraft("${adjPrefix}isIncrease") { false }
        var qtyText by rememberModalDraft("${adjPrefix}qty") { "1.000" }
        var selectedReason by rememberModalDraft("${adjPrefix}reason") { adjustmentReasons.firstOrNull() }
        var reasonMenu by remember { mutableStateOf(false) }
        var notes by rememberModalDraft("${adjPrefix}notes") { "Batch physical verification count" }

        AlertDialog(
            onDismissRequest = { adjustBatchTarget = null },
            title = { Text("Adjust Batch ${batch.batchCode}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${prod?.name ?: batch.productId} • Current Remaining: ${UomConverter.formatBaseQty(batch.remainingBaseQty, uom)}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isIncrease, onClick = { isIncrease = true }, label = { Text("Increase (+)") })
                        FilterChip(selected = !isIncrease, onClick = { isIncrease = false }, label = { Text("Decrease (-)") })
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Adjustment Qty ($uom)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box {
                        OutlinedButton(onClick = { reasonMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Reason: ${selectedReason?.name ?: "Manual Batch Adjustment"}")
                        }
                        DropdownMenu(expanded = reasonMenu, onDismissRequest = { reasonMenu = false }) {
                            adjustmentReasons.forEach { r ->
                                DropdownMenuItem(text = { Text(r.name) }, onClick = {
                                    selectedReason = r
                                    reasonMenu = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Audit Notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val qtyMilli = ((qtyText.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                Button(
                    enabled = qtyMilli > 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        onRecordBatchAdjustment(batch.id, isIncrease, qtyMilli, selectedReason?.id, selectedReason?.name ?: "Manual Batch Adjustment", notes)
                        drafts.clearPrefix(adjPrefix)
                        adjustBatchTarget = null
                    }
                ) { Text("Save Adjustment") }
            },
            dismissButton = { TextButton(onClick = { adjustBatchTarget = null }) { Text("Cancel") } }
        )
    }

    returnBatchTarget?.let { batch ->
        val drafts = LocalModalDrafts.current
        val retPrefix = "batch_return:${batch.id}:"
        val prod = productMap[batch.productId]
        val uom = prod?.baseUom ?: "KG"
        var selectedSupplier by rememberModalDraft("${retPrefix}supplier") { suppliers.firstOrNull() }
        var supMenu by remember { mutableStateOf(false) }
        var selectedReason by rememberModalDraft("${retPrefix}reason") { returnReasons.firstOrNull() }
        var reasonMenu by remember { mutableStateOf(false) }
        var qtyText by rememberModalDraft("${retPrefix}qty") { "%.3f".format(Locale.US, minOf(batch.remainingBaseQty, 2000L) / 1000.0) }
        var createCredit by rememberModalDraft("${retPrefix}credit") { true }
        var notes by rememberModalDraft("${retPrefix}notes") { "Returned to supplier during cold-room QC check" }

        AlertDialog(
            onDismissRequest = { returnBatchTarget = null },
            title = { Text("Return Batch to Supplier - ${batch.batchCode}", color = FreshStockColors.ErrorRed, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${prod?.name ?: batch.productId} • Avail: ${UomConverter.formatBaseQty(batch.remainingBaseQty, uom)}", style = MaterialTheme.typography.bodySmall)
                    Box {
                        OutlinedButton(onClick = { supMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Supplier: ${selectedSupplier?.name ?: "Select Supplier"}")
                        }
                        DropdownMenu(expanded = supMenu, onDismissRequest = { supMenu = false }) {
                            suppliers.forEach { s ->
                                DropdownMenuItem(text = { Text(s.name) }, onClick = { selectedSupplier = s; supMenu = false })
                            }
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { reasonMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Return Reason: ${selectedReason?.name ?: "Supplier Return"}")
                        }
                        DropdownMenu(expanded = reasonMenu, onDismissRequest = { reasonMenu = false }) {
                            returnReasons.forEach { r ->
                                DropdownMenuItem(text = { Text(r.name) }, onClick = { selectedReason = r; reasonMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Return Qty ($uom)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = createCredit, onCheckedChange = { createCredit = it })
                        Text("Create Supplier Credit Note automatically", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val qtyMilli = ((qtyText.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong().coerceAtMost(batch.remainingBaseQty)
                Button(
                    enabled = qtyMilli > 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.ErrorRed),
                    onClick = {
                        onRecordReturnOut(batch.id, qtyMilli, selectedSupplier?.id, selectedReason?.id, selectedReason?.name ?: "Supplier Return", createCredit, notes)
                        drafts.clearPrefix(retPrefix)
                        returnBatchTarget = null
                    }
                ) { Text("Confirm Return Out") }
            },
            dismissButton = { TextButton(onClick = { returnBatchTarget = null }) { Text("Cancel") } }
        )
    }

    inspectBatchTarget?.let { batch ->
        val prod = productMap[batch.productId]
        val uom = prod?.baseUom ?: "KG"
        val adjs = batchAdjustments.filter { it.batchId == batch.id }
        val rets = returnsOut.filter { it.batchId == batch.id }

        AlertDialog(
            onDismissRequest = { inspectBatchTarget = null },
            title = { Text("Batch Lot Traceability - ${batch.batchCode}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cut: ${prod?.name ?: batch.productId} • Status: ${batch.status}", fontWeight = FontWeight.SemiBold)
                    Text("Remaining: ${UomConverter.formatBaseQty(batch.remainingBaseQty, uom)} of ${UomConverter.formatBaseQty(batch.initialBaseQty, uom)}")
                    Text("Received: ${fmt.format(Date(batch.receivedAt))}" + (batch.expiryDate?.let { " • Expires: ${dayFmt.format(Date(it))}" } ?: ""))
                    if (permissions.canSeeProfitAndCost) {
                        Text("Unit Cost: $currencyCode ${"%.2f".format(Locale.US, batch.unitCostCents / 100.0)}/$uom", color = FreshStockColors.GreenPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider()
                    Text("Adjustments (${adjs.size}):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    if (adjs.isEmpty()) Text("None.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    adjs.forEach { a ->
                        Text("• ${a.adjustmentType} ${UomConverter.formatBaseQty(a.qtyDeltaMilli, uom)} - ${a.reasonName}${if (a.isReversed) " [REVERSED]" else ""}", style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                    Text("Returns Out (${rets.size}):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    if (rets.isEmpty()) Text("None.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    rets.forEach { r ->
                        Text("• -${UomConverter.formatBaseQty(r.qtyMilli, uom)} - ${r.reasonName}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { Button(onClick = { inspectBatchTarget = null }) { Text("Close") } }
        )
    }
}
