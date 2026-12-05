package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.domain.fifo.ReorderCalculator
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.printing.PoPrintLine
import com.freshstock.pos.printing.ReorderPrintItemData
import com.freshstock.pos.printing.StockExportHelper
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.theme.FreshStockColors
import java.util.Locale
import kotlin.math.roundToLong

enum class ReorderFilterMode(val label: String) {
    ALL_LOW("All Low / Reorder"),
    OUT_OF_STOCK("Out of Stock (<= 0)"),
    CRITICAL_ALERT("Critical Alert"),
    BELOW_REORDER("Below Reorder Level")
}

data class ReorderItemEntry(
    val product: ProductEntity,
    val onHandMilli: Long,
    val avgCostCents: Long,
    val suggestedOrderMilli: Long
)

fun LazyListScope.reorderPurchaseOrderItems(
    permissions: RolePermissions,
    companyName: String,
    branchName: String,
    currencyCode: String,
    products: List<ProductEntity>,
    categories: List<CategoryEntity>,
    valuations: List<ProductStockValuationRow>,
    batches: List<InventoryBatchEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filterMode: ReorderFilterMode,
    onFilterModeChange: (ReorderFilterMode) -> Unit,
    selectedCategoryId: String?,
    onCategoryChange: (String?) -> Unit,
    selectedIds: MutableMap<String, Boolean>,
    orderQtyInputs: MutableMap<String, String>,
    onPrintReorderSlip: (List<ReorderPrintItemData>, Long, String) -> Unit
) {
    val valMap = valuations.associateBy { it.productId }
    val latestBatchCostByProd = batches
        .groupBy { it.productId }
        .mapValues { (_, list) -> list.maxByOrNull { it.receivedAt }?.unitCostCents ?: 0L }

    val candidateEntries = products.mapNotNull { prod ->
        val onHand = valMap[prod.id]?.qtyOnHandMilli ?: 0L
        val reorderTarget = if (prod.reorderBaseQty > 0L) prod.reorderBaseQty else (prod.lowStockBaseQty * 2L).coerceAtLeast(10_000L)
        val isOut = onHand <= 0L
        val isCritical = prod.lowStockBaseQty > 0L && onHand <= prod.lowStockBaseQty
        val isBelowReorder = onHand < reorderTarget

        val matchesMode = when (filterMode) {
            ReorderFilterMode.ALL_LOW -> isOut || isCritical || isBelowReorder
            ReorderFilterMode.OUT_OF_STOCK -> isOut
            ReorderFilterMode.CRITICAL_ALERT -> isCritical
            ReorderFilterMode.BELOW_REORDER -> isBelowReorder
        }
        val catOk = selectedCategoryId == null || prod.categoryId == selectedCategoryId
        val qOk = searchQuery.isBlank() || prod.name.contains(searchQuery, ignoreCase = true) || prod.sku.contains(searchQuery, ignoreCase = true)

        if (!matchesMode || !catOk || !qOk) return@mapNotNull null

        val avgCost = if (valMap[prod.id] != null && onHand > 0L) {
            ((valMap[prod.id]!!.stockCostValueCents * 1000L) / onHand)
        } else {
            latestBatchCostByProd[prod.id] ?: (prod.sellPriceCents * 65L / 100L)
        }
        val suggested = ReorderCalculator.recommendedOrderBaseQty(onHand, prod.lowStockBaseQty, prod.reorderBaseQty)
        ReorderItemEntry(prod, onHand, avgCost, suggested)
    }.sortedWith(compareBy<ReorderItemEntry> { it.onHandMilli }.thenBy { it.product.name })

    val selectedEntries = candidateEntries.filter { selectedIds[it.product.id] ?: true }
    val totalEstimatedCents = selectedEntries.sumOf { entry ->
        val rawStr = orderQtyInputs[entry.product.id]
        val qtyMilli = if (rawStr != null) {
            ((rawStr.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong().coerceAtLeast(0L)
        } else {
            entry.suggestedOrderMilli
        }
        UomConverter.computeLineTotalCents(qtyMilli, entry.avgCostCents)
    }

    item {
        val context = LocalContext.current
        Card(
            shape = ContinuousRoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Purchase Reorder & PO Builder", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = FreshStockColors.NavyDark)
                        Text(
                            "${candidateEntries.size} cuts need restocking • ${selectedEntries.size} selected" +
                                if (permissions.canSeeProfitAndCost) " • Est. PO: $currencyCode %.2f".format(Locale.US, totalEstimatedCents / 100.0) else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            enabled = selectedEntries.isNotEmpty(),
                            onClick = {
                                val header = "SKU,Product,UOM,OnHand,ReorderThreshold,OrderQty,UnitCost($currencyCode),LineTotal($currencyCode)\n"
                                val rows = selectedEntries.joinToString("\n") { e ->
                                    val qtyMilli = ((orderQtyInputs[e.product.id]?.toDoubleOrNull() ?: (e.suggestedOrderMilli / 1000.0)) * 1000.0).roundToLong()
                                    val lineCents = UomConverter.computeLineTotalCents(qtyMilli, e.avgCostCents)
                                    "\"${e.product.sku}\",\"${e.product.name}\",${e.product.baseUom},${"%.3f".format(Locale.US, e.onHandMilli / 1000.0)},${"%.3f".format(Locale.US, e.product.reorderBaseQty / 1000.0)},${"%.3f".format(Locale.US, qtyMilli / 1000.0)},${"%.2f".format(Locale.US, e.avgCostCents / 100.0)},${"%.2f".format(Locale.US, lineCents / 100.0)}"
                                }
                                StockExportHelper.shareCsvContent(context, "FreshStock_Reorder_PO.csv", header + rows)
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            enabled = selectedEntries.isNotEmpty(),
                            onClick = {
                                val poLines = selectedEntries.map { e ->
                                    val qtyMilli = ((orderQtyInputs[e.product.id]?.toDoubleOrNull() ?: (e.suggestedOrderMilli / 1000.0)) * 1000.0).roundToLong()
                                    val lineCents = UomConverter.computeLineTotalCents(qtyMilli, e.avgCostCents)
                                    PoPrintLine(
                                        sku = e.product.sku,
                                        name = e.product.name,
                                        onHandFormatted = UomConverter.formatBaseQty(e.onHandMilli, e.product.baseUom),
                                        orderQtyFormatted = UomConverter.formatBaseQty(qtyMilli, e.product.baseUom),
                                        unitCostFormatted = "$currencyCode %.2f".format(Locale.US, e.avgCostCents / 100.0),
                                        lineTotalFormatted = "$currencyCode %.2f".format(Locale.US, lineCents / 100.0)
                                    )
                                }
                                StockExportHelper.printA4PurchaseOrder(
                                    context = context,
                                    companyName = companyName,
                                    branchName = branchName,
                                    currencyCode = currencyCode,
                                    supplierFilterLabel = categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "All Categories",
                                    lines = poLines,
                                    totalFormatted = "$currencyCode %.2f".format(Locale.US, totalEstimatedCents / 100.0)
                                )
                            }
                        ) {
                            Text("A4 PO Sheet", maxLines = 1, softWrap = false)
                        }
                        Button(
                            enabled = selectedEntries.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            onClick = {
                                val printItems = selectedEntries.map { e ->
                                    val qtyMilli = ((orderQtyInputs[e.product.id]?.toDoubleOrNull() ?: (e.suggestedOrderMilli / 1000.0)) * 1000.0).roundToLong()
                                    val lineCents = UomConverter.computeLineTotalCents(qtyMilli, e.avgCostCents)
                                    ReorderPrintItemData(
                                        name = e.product.name,
                                        sku = e.product.sku,
                                        onHandFormatted = UomConverter.formatBaseQty(e.onHandMilli, e.product.baseUom),
                                        orderQtyFormatted = UomConverter.formatBaseQty(qtyMilli, e.product.baseUom),
                                        lineTotalCents = lineCents
                                    )
                                }
                                onPrintReorderSlip(printItems, totalEstimatedCents, currencyCode)
                            }
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Print 80mm", maxLines = 1, softWrap = false)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text("Search low stock cuts...") },
                        singleLine = true,
                        shape = ContinuousRoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        candidateEntries.forEachIndexed { idx, e -> selectedIds[e.product.id] = idx < 15 }
                    }) { Text("Top 15") }
                    OutlinedButton(onClick = {
                        candidateEntries.forEach { selectedIds[it.product.id] = true }
                    }) { Text("All") }
                    OutlinedButton(onClick = {
                        candidateEntries.forEach { selectedIds[it.product.id] = false }
                    }) { Text("Clear") }
                }

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReorderFilterMode.entries.forEach { mode ->
                        FilterChip(selected = filterMode == mode, onClick = { onFilterModeChange(mode) }, label = { Text(mode.label, maxLines = 1, softWrap = false) })
                    }
                }

                if (categories.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = selectedCategoryId == null, onClick = { onCategoryChange(null) }, label = { Text("All Categories") })
                        categories.forEach { cat ->
                            FilterChip(selected = selectedCategoryId == cat.id, onClick = { onCategoryChange(cat.id) }, label = { Text(cat.name) })
                        }
                    }
                }
            }
        }
    }

    if (candidateEntries.isEmpty()) {
        item {
            Card(shape = ContinuousRoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface), border = BorderStroke(1.dp, FreshStockColors.BorderLight)) {
                Text("All cuts meet healthy stock & reorder thresholds for the active filter.", modifier = Modifier.padding(20.dp), color = FreshStockColors.GreenPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    } else {
        items(candidateEntries, key = { "re-${it.product.id}" }) { entry ->
            val checked = selectedIds[entry.product.id] ?: true
            val qtyStr = orderQtyInputs[entry.product.id] ?: "%.3f".format(Locale.US, entry.suggestedOrderMilli / 1000.0)
            val qtyMilli = ((qtyStr.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong().coerceAtLeast(0L)
            val lineTotal = UomConverter.computeLineTotalCents(qtyMilli, entry.avgCostCents)

            Card(
                shape = ContinuousRoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, if (entry.onHandMilli <= 0L) FreshStockColors.ErrorRed else FreshStockColors.WarningAmber)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = { selectedIds[entry.product.id] = it })
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(entry.product.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Surface(
                                color = if (entry.onHandMilli <= 0L) FreshStockColors.ErrorSoft else FreshStockColors.WarningSoft,
                                shape = ContinuousRoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    if (entry.onHandMilli <= 0L) "OUT OF STOCK" else "LOW STOCK",
                                    color = if (entry.onHandMilli <= 0L) FreshStockColors.ErrorRed else FreshStockColors.WarningAmber,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            "${entry.product.sku} • On hand: ${UomConverter.formatBaseQty(entry.onHandMilli, entry.product.baseUom)} • Alert <= ${UomConverter.formatBaseQty(entry.product.lowStockBaseQty, entry.product.baseUom)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { orderQtyInputs[entry.product.id] = it },
                        label = { Text("Order (${entry.product.baseUom})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.width(120.dp)
                    )
                    if (permissions.canSeeProfitAndCost) {
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(115.dp)) {
                            Text("$currencyCode %.2f".format(Locale.US, lineTotal / 100.0), fontWeight = FontWeight.Bold, color = FreshStockColors.GreenPrimary)
                            Text("@ $currencyCode %.2f/${entry.product.baseUom}".format(Locale.US, entry.avgCostCents / 100.0), style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
