package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.StockTransferEntity
import com.freshstock.pos.data.local.entity.StockTransferItemEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.domain.repository.IncomingTransferLineDraft
import com.freshstock.pos.domain.repository.TransferDispatchLineDraft
import com.freshstock.pos.domain.repository.TransferReceiveLineDraft
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.components.rememberModalDraftList
import com.freshstock.pos.ui.components.rememberModalDraftMap
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

fun LazyListScope.stockTransfersItems(
    permissions: RolePermissions,
    currencyCode: String,
    transfers: List<StockTransferEntity>,
    transferItems: List<StockTransferItemEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    directionFilter: String,
    onDirectionFilterChange: (String) -> Unit,
    onOpenDispatchModal: () -> Unit,
    onOpenIncomingModal: () -> Unit,
    onConfirmDelivery: (StockTransferEntity) -> Unit,
    onCancelTransfer: (String) -> Unit
) {
    val itemsByTransfer = transferItems.groupBy { it.transferId }
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    val sentOutCount = transfers.count { it.direction == "OUTGOING" }
    val inTransitCount = transfers.count { it.status == "DISPATCHED" }
    val receivedCount = transfers.count { it.status == "RECEIVED" }
    val discrepancyCount = transfers.count { it.status == "PARTIAL_RECEIPT" || it.status == "CANCELLED" }

    val filtered = transfers.filter { tr ->
        val dirOk = when (directionFilter) {
            "OUTGOING" -> tr.direction == "OUTGOING"
            "INCOMING" -> tr.direction == "INCOMING"
            "DISPATCHED" -> tr.status == "DISPATCHED"
            else -> true
        }
        val lines = itemsByTransfer[tr.id].orEmpty()
        val qOk = searchQuery.isBlank() ||
            tr.reference.contains(searchQuery, ignoreCase = true) ||
            tr.destinationBranchName.contains(searchQuery, ignoreCase = true) ||
            tr.sourceBranchName.contains(searchQuery, ignoreCase = true) ||
            lines.any { it.productName.contains(searchQuery, ignoreCase = true) || it.batchCode.contains(searchQuery, ignoreCase = true) }
        dirOk && qOk
    }

    item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StockSummaryPill("Sent Out", "$sentOutCount", FreshStockColors.NavyDark, Modifier.weight(1f))
            StockSummaryPill("In Transit", "$inTransitCount", FreshStockColors.WarningAmber, Modifier.weight(1f))
            StockSummaryPill("Received", "$receivedCount", FreshStockColors.GreenPrimary, Modifier.weight(1f))
            StockSummaryPill("Discrepancy / Recall", "$discrepancyCount", FreshStockColors.ErrorRed, Modifier.weight(1f))
        }
    }

    item {
        Card(
            shape = ContinuousRoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Inter-Branch Stock Transfers (Batch-Centric)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = FreshStockColors.NavyDark)
                        Text("Dispatch exact FIFO batches to peer branches or receive incoming stock transfers.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenIncomingModal) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Receive Incoming", maxLines = 1, softWrap = false)
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            onClick = onOpenDispatchModal
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Dispatch Out", maxLines = 1, softWrap = false)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search transfer ref #, branch, product, or batch...") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "All Transfers", "OUTGOING" to "Sent Out", "INCOMING" to "Received In", "DISPATCHED" to "In Transit").forEach { (code, label) ->
                        FilterChip(selected = directionFilter == code, onClick = { onDirectionFilterChange(code) }, label = { Text(label) })
                    }
                }
            }
        }
    }

    if (filtered.isEmpty()) {
        item {
            Card(shape = ContinuousRoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface), border = BorderStroke(1.dp, FreshStockColors.BorderLight)) {
                Text("No stock transfers recorded yet. Use '+ Dispatch Out' or '+ Receive Incoming' above.", modifier = Modifier.padding(20.dp), color = FreshStockColors.TextSecondary)
            }
        }
    } else {
        items(filtered, key = { "tr-${it.id}" }) { tr ->
            val lines = itemsByTransfer[tr.id].orEmpty()
            val totalCost = lines.sumOf { UomConverter.computeLineTotalCents(it.qtyDispatchedMilli, it.unitCostCents) }

            Card(
                shape = ContinuousRoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(
                    1.dp,
                    when (tr.status) {
                        "DISPATCHED" -> FreshStockColors.WarningAmber
                        "CANCELLED" -> FreshStockColors.ErrorRed
                        else -> FreshStockColors.BorderLight
                    }
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr.reference, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Surface(color = FreshStockColors.SurfaceMuted, shape = ContinuousRoundedCornerShape(6.dp)) {
                                Text(tr.direction, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Surface(
                                color = when (tr.status) {
                                    "RECEIVED" -> FreshStockColors.GreenSoft
                                    "DISPATCHED", "PARTIAL_RECEIPT" -> FreshStockColors.WarningSoft
                                    else -> FreshStockColors.ErrorSoft
                                },
                                shape = ContinuousRoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    tr.status,
                                    color = when (tr.status) {
                                        "RECEIVED" -> FreshStockColors.GreenOnSoft
                                        "DISPATCHED", "PARTIAL_RECEIPT" -> FreshStockColors.WarningAmber
                                        else -> FreshStockColors.ErrorRed
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (permissions.canSeeProfitAndCost) {
                            Text("Cost Val: $currencyCode %.2f".format(Locale.US, totalCost / 100.0), fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                        }
                    }

                    Text(
                        "${tr.sourceBranchName} -> ${tr.destinationBranchName} • ${fmt.format(Date(tr.dispatchedAt))}" +
                            (tr.carrierDriver.takeIf { it.isNotBlank() }?.let { " • Driver: $it (${tr.vehicleReg})" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )

                    lines.forEach { item ->
                        val recInfo = item.qtyReceivedMilli?.let { " | Received: ${"%.3f".format(Locale.US, it / 1000.0)}" } ?: ""
                        Text(
                            "  • ${item.productName} (${item.batchCode}): ${"%.3f".format(Locale.US, item.qtyDispatchedMilli / 1000.0)} kg$recInfo",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshStockColors.NavyDark
                        )
                    }

                    if (tr.status == "DISPATCHED" && tr.direction == "OUTGOING") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onCancelTransfer(tr.id) }) {
                                Text("Recall / Cancel", color = FreshStockColors.ErrorRed)
                            }
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                onClick = { onConfirmDelivery(tr) }
                            ) { Text("Confirm Delivery") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DispatchTransferDialog(
    activeBatches: List<InventoryBatchEntity>,
    products: List<ProductEntity>,
    onDismiss: () -> Unit,
    onDispatch: (destName: String, destCode: String, driver: String, vehicle: String, notes: String, lines: List<TransferDispatchLineDraft>) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val prefix = "transfer_dispatch:"
    val prodMap = remember(products) { products.associateBy { it.id } }
    val available = remember(activeBatches) { activeBatches.filter { it.status == "ACTIVE" && it.remainingBaseQty > 0L } }
    var destName by rememberModalDraft("${prefix}destName") { "Avondale Butchery Branch" }
    var destCode by rememberModalDraft("${prefix}destCode") { "BR02" }
    var driver by rememberModalDraft("${prefix}driver") { "Tatenda Mwanza" }
    var vehicle by rememberModalDraft("${prefix}vehicle") { "AGX 4412 (Chiller Van)" }
    var notes by rememberModalDraft("${prefix}notes") { "Chilled FIFO batch transfer between branches" }
    val selected = rememberModalDraftMap<String, Boolean>("${prefix}selected")
    val qtyInputs = rememberModalDraftMap<String, String>("${prefix}qtyInputs")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dispatch Stock Transfer", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = destName, onValueChange = { destName = it }, label = { Text("Destination Branch") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(value = destCode, onValueChange = { destCode = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.weight(0.6f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = driver, onValueChange = { driver = it }, label = { Text("Driver / Courier") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text("Vehicle Reg") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Dispatch Notes") }, modifier = Modifier.fillMaxWidth())
                HorizontalDivider()
                Text("Select Active FIFO Batches to Transfer:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                if (available.isEmpty()) {
                    Text("No active batches with stock on hand.", color = FreshStockColors.ErrorRed, style = MaterialTheme.typography.bodySmall)
                } else {
                    available.forEach { batch ->
                        val prod = prodMap[batch.productId]
                        val uom = prod?.baseUom ?: "KG"
                        val defaultQty = "%.3f".format(Locale.US, (minOf(batch.remainingBaseQty, 5000L)) / 1000.0)
                        val qtyText = qtyInputs[batch.id] ?: defaultQty
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Checkbox(checked = selected[batch.id] ?: false, onCheckedChange = { selected[batch.id] = it })
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${prod?.name ?: batch.batchCode} (${batch.batchCode})", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                Text("Avail: ${UomConverter.formatBaseQty(batch.remainingBaseQty, uom)}", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                            }
                            OutlinedTextField(
                                value = qtyText,
                                onValueChange = { qtyInputs[batch.id] = it; selected[batch.id] = true },
                                label = { Text(uom) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.width(105.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val lines = available.mapNotNull { b ->
                if (selected[b.id] != true) return@mapNotNull null
                val raw = qtyInputs[b.id] ?: "%.3f".format(Locale.US, minOf(b.remainingBaseQty, 5000L) / 1000.0)
                val milli = ((raw.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong().coerceAtMost(b.remainingBaseQty)
                if (milli > 0L) TransferDispatchLineDraft(b.id, milli) else null
            }
            Button(
                enabled = destName.isNotBlank() && lines.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = {
                    drafts.clearPrefix(prefix)
                    onDispatch(destName, destCode, driver, vehicle, notes, lines)
                }
            ) { Text("Dispatch (${lines.size} lot)") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ReceiveIncomingTransferDialog(
    products: List<ProductEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onReceive: (srcName: String, srcCode: String, refNum: String, driver: String, vehicle: String, notes: String, lines: List<IncomingTransferLineDraft>) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val prefix = "transfer_incoming:"
    var srcName by rememberModalDraft("${prefix}srcName") { "Borrowdale Hub" }
    var srcCode by rememberModalDraft("${prefix}srcCode") { "BR03" }
    var refNum by rememberModalDraft("${prefix}refNum") { "TR-IN-${(System.currentTimeMillis() % 100000)}" }
    var driver by rememberModalDraft("${prefix}driver") { "Farai Dube" }
    var vehicle by rememberModalDraft("${prefix}vehicle") { "ADZ 8801" }
    var notes by rememberModalDraft("${prefix}notes") { "Chilled incoming peer branch restock" }
    var selProd by rememberModalDraft("${prefix}selProd") { products.firstOrNull() }
    var prodMenu by remember { mutableStateOf(false) }
    var qtyText by rememberModalDraft("${prefix}qtyText") { "10.000" }
    var costText by rememberModalDraft("${prefix}costText") { "7.20" }
    var batchCodeText by rememberModalDraft("${prefix}batchCode") { "" }
    val lines = rememberModalDraftList<Pair<ProductEntity, IncomingTransferLineDraft>>("${prefix}lines")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receive Incoming Transfer", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = srcName, onValueChange = { srcName = it }, label = { Text("Source Branch") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(value = srcCode, onValueChange = { srcCode = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.weight(0.6f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = refNum, onValueChange = { refNum = it }, label = { Text("Transfer Ref #") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = driver, onValueChange = { driver = it }, label = { Text("Driver") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                HorizontalDivider()
                Box {
                    OutlinedButton(onClick = { prodMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Cut: ${selProd?.name ?: "Select Product"}")
                    }
                    DropdownMenu(expanded = prodMenu, onDismissRequest = { prodMenu = false }) {
                        products.forEach { p ->
                            DropdownMenuItem(text = { Text(p.name) }, onClick = {
                                selProd = p
                                costText = "%.2f".format(Locale.US, (p.sellPriceCents * 0.65) / 100.0)
                                prodMenu = false
                            })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = qtyText, onValueChange = { qtyText = it }, label = { Text("Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = costText, onValueChange = { costText = it }, label = { Text("Cost ($currencyCode)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    Button(
                        enabled = selProd != null,
                        onClick = {
                            val p = selProd ?: return@Button
                            val qtyMilli = ((qtyText.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                            val costCents = ((costText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                            if (qtyMilli > 0L) {
                                lines.add(p to IncomingTransferLineDraft(p.id, batchCodeText, qtyMilli, costCents, null))
                            }
                        }
                    ) { Text("+ Line") }
                }
                OutlinedTextField(value = batchCodeText, onValueChange = { batchCodeText = it }, label = { Text("Incoming Batch Code (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                lines.forEachIndexed { idx, (p, d) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${idx + 1}. ${p.name}: ${"%.3f".format(Locale.US, d.qtyReceivedMilli / 1000.0)} ${p.baseUom} @ $currencyCode ${"%.2f".format(Locale.US, d.unitCostCents / 100.0)}", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { lines.removeAt(idx) }) { Text("Remove", color = FreshStockColors.ErrorRed) }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = srcName.isNotBlank() && lines.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = {
                    val savedLines = lines.map { it.second }
                    drafts.clearPrefix(prefix)
                    onReceive(srcName, srcCode, refNum, driver, vehicle, notes, savedLines)
                }
            ) { Text("Receive & Restock (${lines.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ConfirmTransferDeliveryDialog(
    transfer: StockTransferEntity,
    items: List<StockTransferItemEntity>,
    onDismiss: () -> Unit,
    onConfirm: (List<TransferReceiveLineDraft>, inspectionNotes: String) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val prefix = "transfer_confirm:${transfer.id}:"
    val qtyInputs = rememberModalDraftMap("${prefix}qtyInputs") {
        items.associate { it.id to "%.3f".format(Locale.US, it.qtyDispatchedMilli / 1000.0) }
    }
    var inspectionNotes by rememberModalDraft("${prefix}notes") { "Delivered chilled & signed off by receiving store" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm Delivery - ${transfer.reference}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.productName} (${item.batchCode})", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text("Dispatched: ${"%.3f".format(Locale.US, item.qtyDispatchedMilli / 1000.0)} kg", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedTextField(
                            value = qtyInputs[item.id] ?: "0.000",
                            onValueChange = { qtyInputs[item.id] = it },
                            label = { Text("Rec'd") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.width(105.dp)
                        )
                    }
                }
                OutlinedTextField(value = inspectionNotes, onValueChange = { inspectionNotes = it }, label = { Text("Inspection Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = {
                    val rec = items.map { item ->
                        val milli = (((qtyInputs[item.id] ?: "0").toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong().coerceAtLeast(0L)
                        TransferReceiveLineDraft(item.id, milli, if (milli != item.qtyDispatchedMilli) "Weight variance on receipt" else "")
                    }
                    drafts.clearPrefix(prefix)
                    onConfirm(rec, inspectionNotes)
                }
            ) { Text("Mark Delivered") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
