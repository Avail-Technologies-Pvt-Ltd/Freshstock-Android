package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.DepartmentEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.domain.fifo.MassPriceCalculator
import com.freshstock.pos.domain.fifo.PriceFormulaBase
import com.freshstock.pos.domain.fifo.PriceFormulaDirection
import com.freshstock.pos.domain.fifo.PriceFormulaValueMode
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.theme.FreshStockColors
import java.util.Locale
import kotlin.math.roundToLong

fun LazyListScope.massPriceAdjustmentItems(
    permissions: RolePermissions,
    currencyCode: String,
    products: List<ProductEntity>,
    departments: List<DepartmentEntity>,
    categories: List<CategoryEntity>,
    valuations: List<ProductStockValuationRow>,
    batches: List<InventoryBatchEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedDepartmentId: String?,
    onDepartmentChange: (String?) -> Unit,
    selectedCategoryId: String?,
    onCategoryChange: (String?) -> Unit,
    direction: PriceFormulaDirection,
    onDirectionChange: (PriceFormulaDirection) -> Unit,
    valueMode: PriceFormulaValueMode,
    onValueModeChange: (PriceFormulaValueMode) -> Unit,
    formulaBase: PriceFormulaBase,
    onFormulaBaseChange: (PriceFormulaBase) -> Unit,
    formulaValueText: String,
    onFormulaValueTextChange: (String) -> Unit,
    previewPriceInputs: MutableMap<String, String>,
    onApplyBulkPrices: (List<Pair<String, Long>>) -> Unit
) {
    val catMap = categories.associateBy { it.id }
    val valMap = valuations.associateBy { it.productId }
    val latestCostMap = batches.groupBy { it.productId }
        .mapValues { (_, list) -> list.maxByOrNull { it.receivedAt }?.unitCostCents ?: 0L }

    val visibleCats = if (selectedDepartmentId == null) categories else categories.filter { it.departmentId == selectedDepartmentId }
    val filteredProducts = products.filter { p ->
        val cat = p.categoryId?.let { catMap[it] }
        val deptOk = selectedDepartmentId == null || cat?.departmentId == selectedDepartmentId
        val catOk = selectedCategoryId == null || p.categoryId == selectedCategoryId
        val qOk = searchQuery.isBlank() || p.name.contains(searchQuery, ignoreCase = true) || p.sku.contains(searchQuery, ignoreCase = true)
        deptOk && catOk && qOk
    }

    fun avgCostFor(p: ProductEntity): Long {
        val v = valMap[p.id]
        if (v != null && v.qtyOnHandMilli > 0L) return (v.stockCostValueCents * 1000L) / v.qtyOnHandMilli
        return latestCostMap[p.id] ?: (p.sellPriceCents * 65L / 100L)
    }

    val pendingUpdates = filteredProducts.mapNotNull { prod ->
        val draftCents = ((previewPriceInputs[prod.id]?.toDoubleOrNull() ?: (prod.sellPriceCents / 100.0)) * 100.0).roundToLong()
        if (draftCents != prod.sellPriceCents && draftCents >= 0L) prod.id to draftCents else null
    }

    item {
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
                        Text("Mass Price Adjustments & Formula Engine", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = FreshStockColors.NavyDark)
                        Text(
                            "Preview formula adjustments across ${filteredProducts.size} cut(s) or override rows individually before saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { previewPriceInputs.clear() }) {
                            Text("Reset", maxLines = 1, softWrap = false)
                        }
                        Button(
                            enabled = permissions.canManageProducts && pendingUpdates.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            onClick = {
                                onApplyBulkPrices(pendingUpdates)
                                previewPriceInputs.clear()
                            }
                        ) {
                            Text("Save (${pendingUpdates.size})", maxLines = 1, softWrap = false)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Filter cuts by name or SKU...") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (departments.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = selectedDepartmentId == null, onClick = { onDepartmentChange(null); onCategoryChange(null) }, label = { Text("All Depts") })
                        departments.forEach { d ->
                            FilterChip(selected = selectedDepartmentId == d.id, onClick = { onDepartmentChange(d.id); onCategoryChange(null) }, label = { Text(d.name) })
                        }
                    }
                }

                if (visibleCats.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = selectedCategoryId == null, onClick = { onCategoryChange(null) }, label = { Text("All Categories") })
                        visibleCats.forEach { c ->
                            FilterChip(selected = selectedCategoryId == c.id, onClick = { onCategoryChange(c.id) }, label = { Text(c.name) })
                        }
                    }
                }

                Surface(color = FreshStockColors.SurfaceMuted, shape = ContinuousRoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        var dirMenu by remember { mutableStateOf(false) }
                        var modeMenu by remember { mutableStateOf(false) }
                        var baseMenu by remember { mutableStateOf(false) }

                        Box {
                            OutlinedButton(onClick = { dirMenu = true }) {
                                Text(
                                    when (direction) {
                                        PriceFormulaDirection.INCREASE -> "Increase (+)"
                                        PriceFormulaDirection.DECREASE -> "Decrease (-)"
                                        PriceFormulaDirection.SET_DIRECT -> "Set Direct (=)"
                                    }
                                )
                            }
                            DropdownMenu(expanded = dirMenu, onDismissRequest = { dirMenu = false }) {
                                DropdownMenuItem(text = { Text("Increase (+)") }, onClick = { onDirectionChange(PriceFormulaDirection.INCREASE); dirMenu = false })
                                DropdownMenuItem(text = { Text("Decrease (-)") }, onClick = { onDirectionChange(PriceFormulaDirection.DECREASE); dirMenu = false })
                                DropdownMenuItem(text = { Text("Set Direct (=)") }, onClick = { onDirectionChange(PriceFormulaDirection.SET_DIRECT); dirMenu = false })
                            }
                        }

                        OutlinedTextField(
                            value = formulaValueText,
                            onValueChange = onFormulaValueTextChange,
                            label = { Text("Value") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.width(100.dp)
                        )

                        Box {
                            OutlinedButton(onClick = { modeMenu = true }) {
                                Text(if (valueMode == PriceFormulaValueMode.PERCENTAGE) "Percent (%)" else "Fixed ($currencyCode)")
                            }
                            DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                                DropdownMenuItem(text = { Text("Percent (%)") }, onClick = { onValueModeChange(PriceFormulaValueMode.PERCENTAGE); modeMenu = false })
                                DropdownMenuItem(text = { Text("Fixed ($currencyCode)") }, onClick = { onValueModeChange(PriceFormulaValueMode.FIXED_CENTS); modeMenu = false })
                            }
                        }

                        Box {
                            OutlinedButton(onClick = { baseMenu = true }) {
                                Text(if (formulaBase == PriceFormulaBase.SELLING_PRICE) "Of Selling Price" else "Of Buying Cost")
                            }
                            DropdownMenu(expanded = baseMenu, onDismissRequest = { baseMenu = false }) {
                                DropdownMenuItem(text = { Text("Of Selling Price") }, onClick = { onFormulaBaseChange(PriceFormulaBase.SELLING_PRICE); baseMenu = false })
                                if (permissions.canSeeProfitAndCost) {
                                    DropdownMenuItem(text = { Text("Of Buying Cost") }, onClick = { onFormulaBaseChange(PriceFormulaBase.COST_PRICE); baseMenu = false })
                                }
                            }
                        }

                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark),
                            onClick = {
                                val rawVal = formulaValueText.toDoubleOrNull() ?: 0.0
                                filteredProducts.forEach { prod ->
                                    val newCents = MassPriceCalculator.computeNewPriceCents(
                                        currentSellCents = prod.sellPriceCents,
                                        costCents = avgCostFor(prod),
                                        direction = direction,
                                        mode = valueMode,
                                        base = formulaBase,
                                        rawValue = rawVal
                                    )
                                    previewPriceInputs[prod.id] = "%.2f".format(Locale.US, newCents / 100.0)
                                }
                            }
                        ) {
                            Text("Preview Formula", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    items(filteredProducts, key = { "mp-${it.id}" }) { prod ->
        val costCents = avgCostFor(prod)
        val newText = previewPriceInputs[prod.id] ?: "%.2f".format(Locale.US, prod.sellPriceCents / 100.0)
        val newCents = ((newText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
        val isModified = newCents != prod.sellPriceCents
        val newMarginPct = if (newCents > 0L) ((newCents - costCents).toDouble() / newCents.toDouble()) * 100.0 else 0.0

        Card(
            shape = ContinuousRoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
            border = BorderStroke(1.dp, if (isModified) FreshStockColors.GreenPrimary else FreshStockColors.BorderLight)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(prod.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                    Text(
                        "${prod.sku} • Current: $currencyCode %.2f/${prod.baseUom}".format(Locale.US, prod.sellPriceCents / 100.0) +
                            if (permissions.canSeeProfitAndCost) " • Avg Cost: $currencyCode %.2f".format(Locale.US, costCents / 100.0) else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (permissions.canSeeProfitAndCost) {
                        Surface(
                            color = if (newMarginPct >= 15.0) FreshStockColors.GreenSoft else FreshStockColors.WarningSoft,
                            shape = ContinuousRoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "Margin %.1f%%".format(Locale.US, newMarginPct),
                                color = if (newMarginPct >= 15.0) FreshStockColors.GreenOnSoft else FreshStockColors.WarningAmber,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newText,
                        onValueChange = { previewPriceInputs[prod.id] = it },
                        label = { Text("New ($currencyCode)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.width(130.dp)
                    )
                }
            }
        }
    }
}
