package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.AdjustmentReasonEntity
import com.freshstock.pos.data.local.entity.BatchAdjustmentEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.printing.StockExportHelper
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun LazyListScope.batchAdjustmentsAuditItems(
    permissions: RolePermissions,
    adjustments: List<BatchAdjustmentEntity>,
    reasons: List<AdjustmentReasonEntity>,
    products: List<ProductEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    typeFilter: String,
    onTypeFilterChange: (String) -> Unit,
    reasonFilter: String?,
    onReasonFilterChange: (String?) -> Unit,
    onInspectAdjustment: (BatchAdjustmentEntity) -> Unit,
    onOpenNewReasonDialog: () -> Unit,
    onReverseAdjustment: (String) -> Unit
) {
    val productMap = products.associateBy { it.id }
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    val filtered = adjustments.filter { adj ->
        val prodName = productMap[adj.productId]?.name ?: ""
        val typeOk = typeFilter == "ALL" || adj.adjustmentType.equals(typeFilter, ignoreCase = true)
        val reasonOk = reasonFilter == null || adj.reasonName.equals(reasonFilter, ignoreCase = true)
        val qOk = searchQuery.isBlank() ||
            prodName.contains(searchQuery, ignoreCase = true) ||
            adj.batchCode.contains(searchQuery, ignoreCase = true) ||
            adj.reasonName.contains(searchQuery, ignoreCase = true) ||
            adj.notes.contains(searchQuery, ignoreCase = true)
        typeOk && reasonOk && qOk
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
                        Text("Batch Adjustments Audit Log", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = FreshStockColors.NavyDark)
                        Text("${filtered.size} logged adjustment(s) • Record batch +/- edits from Batches tab", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenNewReasonDialog) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reason", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            enabled = filtered.isNotEmpty(),
                            onClick = {
                                val header = "Date,BatchCode,Product,Type,DeltaQty,Reason,Status,Notes\n"
                                val rows = filtered.joinToString("\n") { a ->
                                    val p = productMap[a.productId]
                                    val st = if (a.isReversed) "REVERSED" else "ACTIVE"
                                    "\"${fmt.format(Date(a.createdAt))}\",\"${a.batchCode}\",\"${p?.name ?: a.productId}\",${a.adjustmentType},${"%.3f".format(Locale.US, a.qtyDeltaMilli / 1000.0)},\"${a.reasonName}\",$st,\"${a.notes.replace("\"", "'")}\""
                                }
                                StockExportHelper.shareCsvContent(context, "FreshStock_Batch_Adjustments.csv", header + rows)
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", maxLines = 1, softWrap = false)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search batch code, product, or reason...") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "All Types", "INCREASE" to "Increase (+)", "DECREASE" to "Decrease (-)").forEach { (code, label) ->
                        FilterChip(selected = typeFilter == code, onClick = { onTypeFilterChange(code) }, label = { Text(label) })
                    }
                }

                if (reasons.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = reasonFilter == null, onClick = { onReasonFilterChange(null) }, label = { Text("All Reasons") })
                        reasons.forEach { r ->
                            FilterChip(selected = reasonFilter == r.name, onClick = { onReasonFilterChange(r.name) }, label = { Text(r.name) })
                        }
                    }
                }
            }
        }
    }

    if (filtered.isEmpty()) {
        item {
            Card(shape = ContinuousRoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface), border = BorderStroke(1.dp, FreshStockColors.BorderLight)) {
                Text("No batch adjustments recorded yet. Use 'Adjust' on any batch in Batches Management.", modifier = Modifier.padding(20.dp), color = FreshStockColors.TextSecondary)
            }
        }
    } else {
        items(filtered, key = { "ba-${it.id}" }) { adj ->
            val prod = productMap[adj.productId]
            val uom = prod?.baseUom ?: "KG"
            val isInc = adj.qtyDeltaMilli > 0L

            Card(
                shape = ContinuousRoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, if (adj.isReversed) FreshStockColors.BorderLight else if (isInc) FreshStockColors.GreenPrimary else FreshStockColors.WarningAmber),
                modifier = Modifier.fillMaxWidth().clickable { onInspectAdjustment(adj) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${adj.batchCode} • ${prod?.name ?: adj.productId}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Surface(
                                color = if (adj.isReversed) FreshStockColors.SurfaceMuted else if (isInc) FreshStockColors.GreenSoft else FreshStockColors.ErrorSoft,
                                shape = ContinuousRoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    if (adj.isReversed) "REVERSED" else adj.adjustmentType,
                                    color = if (adj.isReversed) FreshStockColors.TextSecondary else if (isInc) FreshStockColors.GreenOnSoft else FreshStockColors.ErrorRed,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            "${fmt.format(Date(adj.createdAt))} • Reason: ${adj.reasonName}" +
                                if (adj.notes.isNotBlank()) " • ${adj.notes}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${if (isInc) "+" else ""}${UomConverter.formatBaseQty(adj.qtyDeltaMilli, uom)}",
                            fontWeight = FontWeight.Bold,
                            color = if (adj.isReversed) FreshStockColors.TextSecondary else if (isInc) FreshStockColors.GreenPrimary else FreshStockColors.ErrorRed
                        )
                        if (permissions.canVoidSales && !adj.isReversed) {
                            TextButton(onClick = { onReverseAdjustment(adj.id) }) {
                                Text("Reverse", color = FreshStockColors.ErrorRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NewAdjustmentReasonDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, type: String, description: String) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val prefix = "adj_reason:"
    var name by rememberModalDraft("${prefix}name") { "Carcass Yield Recalculation" }
    var type by rememberModalDraft("${prefix}type") { "BOTH" }
    var description by rememberModalDraft("${prefix}desc") { "Cold-room variance after primal breakup" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Adjustment Reason", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Reason Name") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("BOTH" to "Both +/-", "INCREASE" to "Increase +", "DECREASE" to "Decrease -").forEach { (code, label) ->
                        FilterChip(selected = type == code, onClick = { type = code }, label = { Text(label) })
                    }
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") })
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = {
                    drafts.clearPrefix(prefix)
                    onSave(name, type, description)
                }
            ) { Text("Save Reason") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
