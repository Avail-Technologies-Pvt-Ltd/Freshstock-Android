package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.DepartmentEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.domain.fifo.CurrencyConverter
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.printing.ProductLabelPrintData
import com.freshstock.pos.printing.StockExportHelper
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.theme.FreshStockColors
import java.util.Locale
import kotlin.math.roundToLong

private enum class ProductViewMode(val label: String) {
    CARDS("Cards"),
    TABLE("Table")
}

@Composable
fun ProductsManagementPane(
    companyName: String,
    departments: List<DepartmentEntity>,
    categories: List<CategoryEntity>,
    products: List<ProductEntity>,
    valuations: List<ProductStockValuationRow>,
    currencies: List<CurrencyEntity>,
    onSaveProduct: (
        existingId: String?,
        name: String,
        sku: String,
        barcode: String?,
        categoryId: String?,
        newCategoryName: String?,
        description: String,
        baseUom: String,
        sellPriceUsdCents: Long,
        lowStockGrams: Long,
        isActive: Boolean,
        reorderGrams: Long
    ) -> Unit,
    onSaveCategory: (existingId: String?, name: String, departmentId: String?, sortOrder: Int?) -> Unit,
    onDeleteCategory: (categoryId: String) -> Unit,
    onSaveDepartment: (name: String) -> Unit,
    onPrintProductLabel: (ProductLabelPrintData) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedDeptId by remember { mutableStateOf<String?>(null) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showCreateProduct by remember { mutableStateOf(false) }
    var showManageCategories by remember { mutableStateOf(false) }
    var showAddDepartment by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(ProductViewMode.CARDS) }

    val deptMap = remember(departments) { departments.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val stockMap = remember(valuations) { valuations.associateBy { it.productId } }
    val secondaryCurrencies = remember(currencies) { currencies.filter { it.isActive && !it.isBase } }
    val baseCurrencyCode = remember(currencies) { currencies.firstOrNull { it.isBase }?.code ?: "USD" }
    val context = LocalContext.current

    val visibleCategories = remember(categories, selectedDeptId) {
        if (selectedDeptId == null) categories else categories.filter { it.departmentId == selectedDeptId }
    }

    val filtered = remember(products, searchQuery, selectedDeptId, selectedCategoryId, categoryMap) {
        products.filter { p ->
            val cat = p.categoryId?.let { categoryMap[it] }
            val deptOk = selectedDeptId == null || cat?.departmentId == selectedDeptId
            val catOk = selectedCategoryId == null || p.categoryId == selectedCategoryId
            val qOk = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                (p.barcode ?: "").contains(searchQuery, ignoreCase = true)
            deptOk && catOk && qOk
        }
    }

    val gridState = rememberLazyGridState()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 270.dp),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(gridState, columns = if (viewMode == ProductViewMode.TABLE) 1 else 2)
            .padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search product name or SKU") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showAddDepartment = true }, shape = ContinuousRoundedCornerShape(12.dp)) {
                        Text("+ Dept", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(onClick = { showManageCategories = true }, shape = ContinuousRoundedCornerShape(12.dp)) {
                        Text("Categories (${categories.size})", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        enabled = filtered.isNotEmpty(),
                        shape = ContinuousRoundedCornerShape(12.dp),
                        onClick = {
                            val header = "SKU,Barcode,Name,Category,UOM,Price($baseCurrencyCode),LowAlert,ReorderQty,OnHand\n"
                            val rows = filtered.joinToString("\n") { p ->
                                val oh = stockMap[p.id]?.qtyOnHandMilli ?: 0L
                                "\"${p.sku}\",\"${p.barcode ?: ""}\",\"${p.name}\",\"${categoryMap[p.categoryId]?.name ?: ""}\",${p.baseUom},${"%.2f".format(Locale.US, p.sellPriceCents / 100.0)},${"%.3f".format(Locale.US, p.lowStockBaseQty / 1000.0)},${"%.3f".format(Locale.US, p.reorderBaseQty / 1000.0)},${"%.3f".format(Locale.US, oh / 1000.0)}"
                            }
                            StockExportHelper.shareCsvContent(context, "FreshStock_Catalog.csv", header + rows)
                        }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { showCreateProduct = true },
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                        shape = ContinuousRoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("New Product", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (departments.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = selectedDeptId == null, onClick = { selectedDeptId = null; selectedCategoryId = null }, label = { Text("All Departments") })
                    departments.forEach { d ->
                        FilterChip(
                            selected = selectedDeptId == d.id,
                            onClick = { selectedDeptId = d.id; selectedCategoryId = null },
                            label = { Text(d.name) }
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = selectedCategoryId == null, onClick = { selectedCategoryId = null }, label = { Text("All Cuts (${products.size})") })
                    visibleCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProductViewMode.entries.forEach { mode ->
                        val selected = viewMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewMode = mode },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (mode == ProductViewMode.CARDS) Icons.Rounded.GridView else Icons.Rounded.TableRows,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(mode.label, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FreshStockColors.NavyDark,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            )
                        )
                    }
                }
            }
        }

        if (viewMode == ProductViewMode.TABLE) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    color = FreshStockColors.NavyDark,
                    shape = ContinuousRoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("PRODUCT / SKU", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.9f))
                        Text("CATEGORY", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.95f))
                        Text("PRICE / UOM", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                        Text("ON HAND", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.95f))
                        Text("STATUS", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.65f))
                        Text("ACTIONS", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.35f))
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        color = Color.White,
                        shape = ContinuousRoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No products match your search or category filter.",
                            color = FreshStockColors.TextSecondary,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(filtered, key = { _, p -> "tbl-${p.id}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { idx, prod ->
                    val catName = categoryMap[prod.categoryId]?.name ?: "Uncategorized"
                    val onHand = stockMap[prod.id]?.qtyOnHandMilli ?: 0L
                    val isLow = prod.lowStockBaseQty > 0L && onHand <= prod.lowStockBaseQty
                    val rowBg = if (idx % 2 == 0) Color.White else FreshStockColors.SurfaceMuted

                    Surface(
                        color = rowBg,
                        border = BorderStroke(0.5.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1.9f)) {
                                Text(prod.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                Text(
                                    "SKU: ${prod.sku}${prod.barcode?.let { " • BC: $it" } ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshStockColors.TextSecondary
                                )
                            }
                            Text(catName, style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextPrimary, modifier = Modifier.weight(0.95f))
                            Column(modifier = Modifier.weight(1.1f)) {
                                Text(
                                    "$baseCurrencyCode %.2f / ${prod.baseUom}".format(Locale.US, prod.sellPriceCents / 100.0),
                                    fontWeight = FontWeight.Bold,
                                    color = FreshStockColors.GreenPrimary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (secondaryCurrencies.isNotEmpty()) {
                                    val firstConv = secondaryCurrencies.first().let { cur ->
                                        val c = CurrencyConverter.toDisplayCents(prod.sellPriceCents, cur.ratePerUsd)
                                        "${cur.code} %.2f".format(Locale.US, c / 100.0)
                                    }
                                    Text(firstConv, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                                }
                            }
                            Text(
                                UomConverter.formatBaseQty(onHand, prod.baseUom),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isLow) FreshStockColors.WarningAmber else FreshStockColors.NavyDark,
                                modifier = Modifier.weight(0.95f)
                            )
                            Box(modifier = Modifier.weight(0.65f)) {
                                Surface(
                                    color = if (prod.isActive) FreshStockColors.GreenSoft else FreshStockColors.ErrorSoft,
                                    shape = ContinuousRoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        if (prod.isActive) "Active" else "Archived",
                                        color = if (prod.isActive) FreshStockColors.GreenOnSoft else FreshStockColors.ErrorRed,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(modifier = Modifier.weight(1.35f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    onPrintProductLabel(
                                        ProductLabelPrintData(
                                            companyName = companyName,
                                            productName = prod.name,
                                            sku = prod.sku,
                                            barcode = prod.barcode,
                                            priceFormatted = "$baseCurrencyCode ${"%.2f".format(Locale.US, prod.sellPriceCents / 100.0)}/${prod.baseUom}"
                                        )
                                    )
                                }) {
                                    Icon(Icons.Rounded.Print, contentDescription = "Label", modifier = Modifier.size(16.dp))
                                }
                                OutlinedButton(onClick = { editingProduct = prod }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { prod ->
                val catName = categoryMap[prod.categoryId]?.name ?: "Uncategorized"
                val onHand = stockMap[prod.id]?.qtyOnHandMilli ?: 0L

                Card(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = FreshStockColors.SurfaceMuted, shape = ContinuousRoundedCornerShape(8.dp)) {
                                Text(catName, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                            Surface(
                                color = if (prod.isActive) FreshStockColors.GreenSoft else FreshStockColors.ErrorSoft,
                                shape = ContinuousRoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    if (prod.isActive) "Active" else "Archived",
                                    color = if (prod.isActive) FreshStockColors.GreenOnSoft else FreshStockColors.ErrorRed,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(prod.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = FreshStockColors.NavyDark)
                        Text("SKU: ${prod.sku}${prod.barcode?.let { " • BC: $it" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        if (prod.description.isNotBlank()) {
                            Text(prod.description, style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary, maxLines = 2)
                        }

                        Text(
                            "USD %.2f / ${prod.baseUom}".format(Locale.US, prod.sellPriceCents / 100.0),
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.GreenPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )

                        if (secondaryCurrencies.isNotEmpty()) {
                            val convertedSummary = secondaryCurrencies.joinToString(" • ") { cur ->
                                val c = CurrencyConverter.toDisplayCents(prod.sellPriceCents, cur.ratePerUsd)
                                "${cur.code} %.2f".format(Locale.US, c / 100.0)
                            }
                            Text(convertedSummary, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Stock: ${UomConverter.formatBaseQty(onHand, prod.baseUom)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    onPrintProductLabel(
                                        ProductLabelPrintData(
                                            companyName = companyName,
                                            productName = prod.name,
                                            sku = prod.sku,
                                            barcode = prod.barcode,
                                            priceFormatted = "$baseCurrencyCode ${"%.2f".format(Locale.US, prod.sellPriceCents / 100.0)}/${prod.baseUom}"
                                        )
                                    )
                                }) {
                                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Label", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(onClick = { editingProduct = prod }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null)
                                    Spacer(Modifier.size(4.dp))
                                    Text("Edit")
                                }
                            }
                        }
                    }
                }
            }
        }
        }

    if (showCreateProduct) {
        ProductEditorDialog(
            existing = null,
            existingCount = products.size,
            categories = categories,
            onDismiss = { showCreateProduct = false },
            onSave = { name, sku, bc, catId, newCatName, desc, baseUom, priceCents, lowGrams, reorderGrams, active ->
                onSaveProduct(null, name, sku, bc, catId, newCatName, desc, baseUom, priceCents, lowGrams, active, reorderGrams)
                showCreateProduct = false
            }
        )
    }

    editingProduct?.let { target ->
        ProductEditorDialog(
            existing = target,
            existingCount = products.size,
            categories = categories,
            onDismiss = { editingProduct = null },
            onSave = { name, sku, bc, catId, newCatName, desc, baseUom, priceCents, lowGrams, reorderGrams, active ->
                onSaveProduct(target.id, name, sku, bc, catId, newCatName, desc, baseUom, priceCents, lowGrams, active, reorderGrams)
                editingProduct = null
            }
        )
    }

    if (showAddDepartment) {
        var deptName by remember { mutableStateOf("Game & Specialty Meats") }
        AlertDialog(
            onDismissRequest = { showAddDepartment = false },
            title = { Text("Add Department") },
            text = {
                OutlinedTextField(value = deptName, onValueChange = { deptName = it }, label = { Text("Department Name") }, singleLine = true)
            },
            confirmButton = {
                Button(enabled = deptName.isNotBlank(), onClick = {
                    onSaveDepartment(deptName)
                    showAddDepartment = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDepartment = false }) { Text("Cancel") } }
        )
    }

    if (showManageCategories) {
        CategoriesManagerDialog(
            categories = categories,
            departments = departments,
            products = products,
            onDismiss = { showManageCategories = false },
            onSaveCategory = onSaveCategory,
            onDeleteCategory = { catId ->
                if (selectedCategoryId == catId) selectedCategoryId = null
                onDeleteCategory(catId)
            }
        )
    }
}

@Composable
private fun CategoriesManagerDialog(
    categories: List<CategoryEntity>,
    departments: List<DepartmentEntity>,
    products: List<ProductEntity>,
    onDismiss: () -> Unit,
    onSaveCategory: (existingId: String?, name: String, departmentId: String?, sortOrder: Int?) -> Unit,
    onDeleteCategory: (categoryId: String) -> Unit
) {
    val deptMap = remember(departments) { departments.associateBy { it.id } }
    val productCounts = remember(products) { products.groupingBy { it.categoryId }.eachCount() }
    var showEditDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<CategoryEntity?>(null) }
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = ContinuousRoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier
                .widthIn(min = 640.dp, max = 820.dp)
                .fillMaxHeight(0.86f)
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Manage Product Categories", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                        Text("Create, edit, or delete catalog categories.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                editingCategory = null
                                showEditDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Text("New Category", maxLines = 1, softWrap = false)
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .drawVerticalScrollbar(scrollState)
                        .verticalScroll(scrollState)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (categories.isEmpty()) {
                        Text("No categories created yet.", color = FreshStockColors.TextSecondary, modifier = Modifier.padding(12.dp))
                    } else {
                        categories.forEach { cat ->
                            val deptName = cat.departmentId?.let { deptMap[it]?.name } ?: "No Department"
                            val linkedCount = productCounts[cat.id] ?: 0
                            Card(
                                colors = CardDefaults.cardColors(containerColor = FreshStockColors.SurfaceMuted),
                                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                                shape = ContinuousRoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(cat.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                        Text(
                                            "$deptName • $linkedCount product(s) • Order #${cat.sortOrder}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FreshStockColors.TextSecondary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = {
                                            editingCategory = cat
                                            showEditDialog = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Edit")
                                        }
                                        OutlinedButton(onClick = { deleteConfirmTarget = cat }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Category", tint = FreshStockColors.ErrorRed, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Delete", color = FreshStockColors.ErrorRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark)) {
                        Text("Done")
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        val target = editingCategory
        var catName by remember(target) { mutableStateOf(target?.name ?: "") }
        var catDeptId by remember(target) { mutableStateOf(target?.departmentId ?: departments.firstOrNull()?.id) }
        var sortOrderStr by remember(target) { mutableStateOf((target?.sortOrder ?: (categories.size + 1)).toString()) }
        var deptMenu by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(if (target == null) "Create Category" else "Edit Category", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = { catName = it },
                        label = { Text("Category Name (e.g. Lamb & Mutton)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (departments.isNotEmpty()) {
                        Box {
                            OutlinedButton(onClick = { deptMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("Department: ${deptMap[catDeptId]?.name ?: "None"}")
                            }
                            DropdownMenu(expanded = deptMenu, onDismissRequest = { deptMenu = false }) {
                                DropdownMenuItem(text = { Text("None") }, onClick = { catDeptId = null; deptMenu = false })
                                departments.forEach { d ->
                                    DropdownMenuItem(text = { Text(d.name) }, onClick = { catDeptId = d.id; deptMenu = false })
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = sortOrderStr,
                        onValueChange = { sortOrderStr = it },
                        label = { Text("Display Sort Order") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = catName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        onSaveCategory(target?.id, catName, catDeptId, sortOrderStr.toIntOrNull())
                        showEditDialog = false
                    }
                ) { Text(if (target == null) "Create" else "Update") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } }
        )
    }

    deleteConfirmTarget?.let { target ->
        val affectedCount = productCounts[target.id] ?: 0
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            title = { Text("Delete '${target.name}'?", color = FreshStockColors.ErrorRed, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (affectedCount > 0) {
                        "This category is assigned to $affectedCount product(s). Deleting it will move those products to Uncategorized."
                    } else {
                        "Remove category '${target.name}' from the catalog?"
                    }
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.ErrorRed),
                    onClick = {
                        onDeleteCategory(target.id)
                        deleteConfirmTarget = null
                    }
                ) { Text("Delete Category") }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    existing: ProductEntity?,
    existingCount: Int,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        sku: String,
        barcode: String?,
        categoryId: String?,
        newCategoryName: String?,
        description: String,
        baseUom: String,
        sellPriceUsdCents: Long,
        lowStockGrams: Long,
        reorderGrams: Long,
        isActive: Boolean
    ) -> Unit
) {
    val nextNum = existingCount + 1
    var name by remember { mutableStateOf(existing?.name ?: "Premium Cut #$nextNum") }
    var sku by remember { mutableStateOf(existing?.sku ?: "CUT-${nextNum.toString().padStart(3, '0')}") }
    var barcode by remember { mutableStateOf(existing?.barcode ?: "200000${(1000 + nextNum)}") }
    var description by remember { mutableStateOf(existing?.description ?: "Fresh chilled grade-A carcass cut") }
    val initialCat = remember(existing, categories) {
        existing?.categoryId?.let { id -> categories.firstOrNull { it.id == id } } ?: categories.firstOrNull()
    }
    var selectedCategory by remember { mutableStateOf<CategoryEntity?>(initialCat) }
    var catQuery by remember { mutableStateOf(initialCat?.name ?: "") }
    var catDropdownOpen by remember { mutableStateOf(false) }
    val catFocusRequester = remember { FocusRequester() }

    var baseUom by remember { mutableStateOf(existing?.baseUom ?: "KG") }
    var priceUsd by remember { mutableStateOf("%.2f".format(Locale.US, (existing?.sellPriceCents ?: 950L) / 100.0)) }
    var lowStockKg by remember { mutableStateOf("%.3f".format(Locale.US, (existing?.lowStockBaseQty ?: 5000L) / 1000.0)) }
    var reorderKg by remember {
        mutableStateOf("%.3f".format(Locale.US, (existing?.reorderBaseQty?.takeIf { it > 0L } ?: ((existing?.lowStockBaseQty ?: 5000L) * 2L)) / 1000.0))
    }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }

    val filteredCategories = remember(categories, catQuery, catDropdownOpen, selectedCategory) {
        val currentName = selectedCategory?.name
        if (catQuery.isBlank() || (currentName != null && catQuery == currentName && catDropdownOpen)) {
            categories
        } else {
            categories.filter { it.name.contains(catQuery.trim(), ignoreCase = true) }
        }
    }
    val trimmedCatQuery = catQuery.trim()
    val showCreateNewCategory = trimmedCatQuery.isNotBlank() &&
        selectedCategory == null &&
        categories.none { it.name.equals(trimmedCatQuery, ignoreCase = true) }

    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = ContinuousRoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier
                .widthIn(min = 640.dp, max = 820.dp)
                .fillMaxHeight(0.90f)
                .imePadding()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (existing == null) "New Meat / Product Cut" else "Edit Product Details",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            text = "Search an existing category or type a new category name to create it automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .drawVerticalScrollbar(scrollState)
                        .verticalScroll(scrollState)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("Barcode (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }

                    // Searchable Category Picker with Auto-Create on Save
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = catQuery,
                            onValueChange = { next ->
                                catQuery = next
                                catDropdownOpen = true
                                val cur = selectedCategory
                                if (cur != null && !cur.name.equals(next.trim(), ignoreCase = true)) {
                                    selectedCategory = null
                                }
                            },
                            label = { Text("Category (Search or type new name)") },
                            placeholder = { Text("Type category name...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (showCreateNewCategory) {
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
                                    if (catQuery.isNotEmpty()) {
                                        IconButton(onClick = {
                                            catQuery = ""
                                            selectedCategory = null
                                            catDropdownOpen = true
                                            catFocusRequester.requestFocus()
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear category", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(onClick = { catDropdownOpen = !catDropdownOpen }) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Toggle categories", modifier = Modifier.size(20.dp))
                                    }
                                }
                            },
                            supportingText = if (showCreateNewCategory) {
                                {
                                    Text(
                                        "Will create category \"$trimmedCatQuery\" when saved",
                                        color = FreshStockColors.WarningAmber,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            } else null,
                            singleLine = true,
                            shape = ContinuousRoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().focusRequester(catFocusRequester)
                        )

                        if (catDropdownOpen) {
                            val ddScroll = rememberScrollState()
                            Surface(
                                color = Color.White,
                                shape = ContinuousRoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, FreshStockColors.NavyMid.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp)
                            ) {
                                if (filteredCategories.isEmpty() && !showCreateNewCategory) {
                                    Text(
                                        "No matching categories for \"$catQuery\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.TextSecondary,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .drawVerticalScrollbar(ddScroll)
                                            .verticalScroll(ddScroll)
                                            .padding(end = 6.dp)
                                    ) {
                                        if (showCreateNewCategory) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(FreshStockColors.GreenSoft.copy(alpha = 0.7f))
                                                    .clickable {
                                                        catQuery = trimmedCatQuery
                                                        selectedCategory = null
                                                        catDropdownOpen = false
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = null, tint = FreshStockColors.GreenPrimary, modifier = Modifier.size(16.dp))
                                                Text(
                                                    "Use new \"$trimmedCatQuery\" (creates on save)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FreshStockColors.GreenOnSoft
                                                )
                                            }
                                            if (filteredCategories.isNotEmpty()) {
                                                HorizontalDivider(color = FreshStockColors.BorderLight)
                                            }
                                        }
                                        filteredCategories.forEachIndexed { idx, cat ->
                                            val isSelected = selectedCategory?.id == cat.id
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(if (isSelected) FreshStockColors.GreenSoft else Color.Transparent)
                                                    .clickable {
                                                        selectedCategory = cat
                                                        catQuery = cat.name
                                                        catDropdownOpen = false
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    cat.name,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = FreshStockColors.NavyDark,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                if (isSelected) {
                                                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = FreshStockColors.GreenPrimary, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            if (idx < filteredCategories.lastIndex) {
                                                HorizontalDivider(color = FreshStockColors.BorderLight.copy(alpha = 0.6f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Cut Description") }, modifier = Modifier.fillMaxWidth())

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = baseUom == "KG", onClick = { baseUom = "KG" }, label = { Text("Sold by Mass (KG)") })
                        FilterChip(selected = baseUom == "PIECE", onClick = { baseUom = "PIECE" }, label = { Text("Sold per Piece") })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = priceUsd,
                            onValueChange = { priceUsd = it },
                            label = { Text("Price (USD/$baseUom)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lowStockKg,
                            onValueChange = { lowStockKg = it },
                            label = { Text("Low Alert ($baseUom)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = reorderKg,
                            onValueChange = { reorderKg = it },
                            label = { Text("Reorder ($baseUom)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Active on POS")
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(
                        enabled = name.isNotBlank() && sku.isNotBlank() && (priceUsd.toDoubleOrNull() ?: 0.0) > 0.0,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                        onClick = {
                            val cents = ((priceUsd.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                            val lowGrams = ((lowStockKg.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                            val reorderGrams = ((reorderKg.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                            val resolvedId = selectedCategory?.id
                            val resolvedNewName = if (resolvedId == null) trimmedCatQuery.takeIf { it.isNotBlank() } else null
                            onSave(name, sku, barcode, resolvedId, resolvedNewName, description, baseUom, cents, lowGrams, reorderGrams, isActive)
                        }
                    ) { Text("Save Product") }
                }
            }
        }
    }
}
