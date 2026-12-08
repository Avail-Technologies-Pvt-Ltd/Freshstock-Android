package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.printing.ProductLabelPrintData
import com.freshstock.pos.printing.StockExportHelper
import com.freshstock.pos.ui.components.FreshSweetConfirmDialog
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.SearchablePickerField
import com.freshstock.pos.ui.components.SweetAlertType
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors
import java.util.Locale

private enum class ProductViewMode(val label: String) {
    CARDS("Cards"),
    TABLE("Table")
}

/**
 * Products catalog screen: strictly manages item details (Name, SKU, Barcode, Category, Base UOM, Tax).
 * Selling price, alert quantities, and POS Active status are managed in Stock.
 */
@Composable
fun ProductsManagementPane(
    companyName: String,
    currencyCode: String,
    categories: List<CategoryEntity>,
    products: List<ProductEntity>,
    onSaveProduct: (
        existingId: String?,
        name: String,
        sku: String,
        barcode: String?,
        categoryId: String?,
        newCategoryName: String?,
        description: String,
        baseUom: String,
        taxRateBps: Int
    ) -> Unit,
    onSaveCategory: (existingId: String?, name: String, sortOrder: Int?) -> Unit,
    onDeleteCategory: (categoryId: String) -> Unit,
    onPrintProductLabel: (ProductLabelPrintData) -> Unit,
    onReceiveStock: (() -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showCreateProduct by remember { mutableStateOf(false) }
    var showManageCategories by remember { mutableStateOf(false) }
    var viewMode by rememberSaveable { mutableStateOf(ProductViewMode.TABLE) }

    val suggestedSku = remember(products) {
        val existingSkus = products.map { it.sku.uppercase(Locale.US) }.toSet()
        var n = products.size + 1
        var candidate = "PR-${n.toString().padStart(4, '0')}"
        while (candidate in existingSkus) {
            n += 1
            candidate = "PR-${n.toString().padStart(4, '0')}"
        }
        candidate
    }

    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val context = LocalContext.current

    val filtered = remember(products, searchQuery, selectedCategoryId) {
        products.filter { p ->
            val catOk = selectedCategoryId == null || p.categoryId == selectedCategoryId
            val qOk = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                (p.barcode ?: "").contains(searchQuery, ignoreCase = true)
            catOk && qOk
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
                    placeholder = { Text("Search product name, SKU, or barcode") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showManageCategories = true }, shape = ContinuousRoundedCornerShape(12.dp)) {
                        Text("Categories (${categories.size})", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        enabled = filtered.isNotEmpty(),
                        shape = ContinuousRoundedCornerShape(12.dp),
                        onClick = {
                            val header = "SKU,Barcode,Name,Category,UOM\n"
                            val rows = filtered.joinToString("\n") { p ->
                                "\"${p.sku}\",\"${p.barcode ?: ""}\",\"${p.name}\",\"${categoryMap[p.categoryId]?.name ?: ""}\",${p.baseUom}"
                            }
                            StockExportHelper.shareCsvContent(context, "FreshStock_Products.csv", header + rows)
                        }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV", maxLines = 1, softWrap = false)
                    }
                    if (onReceiveStock != null) {
                        Button(
                            onClick = onReceiveStock,
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark),
                            shape = ContinuousRoundedCornerShape(12.dp)
                        ) {
                            Text("Receive Stock", maxLines = 1, softWrap = false)
                        }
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
                    categories.forEach { cat ->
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
                        Text("PRODUCT / SKU", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(2.2f))
                        Text("CATEGORY", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.2f))
                        Text("SELL UOM", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                        Text("ACTIONS", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.4f))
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
                            Column(modifier = Modifier.weight(2.2f)) {
                                Text(prod.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                Text(
                                    "SKU: ${prod.sku}${prod.barcode?.let { " | BC: $it" } ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshStockColors.TextSecondary
                                )
                            }
                            Text(catName, style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextPrimary, modifier = Modifier.weight(1.2f))
                            Surface(
                                color = FreshStockColors.SurfaceMuted,
                                shape = ContinuousRoundedCornerShape(8.dp),
                                modifier = Modifier.weight(0.8f)
                            ) {
                                Text(
                                    prod.baseUom,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FreshStockColors.NavyDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Row(modifier = Modifier.weight(1.4f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    onPrintProductLabel(
                                        ProductLabelPrintData(
                                            companyName = companyName,
                                            productName = prod.name,
                                            sku = prod.sku,
                                            barcode = prod.barcode,
                                            priceFormatted = "$currencyCode ${"%.2f".format(Locale.US, prod.sellPriceCents / 100.0)}/${prod.baseUom}"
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

                Card(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = FreshStockColors.SurfaceMuted, shape = ContinuousRoundedCornerShape(8.dp)) {
                                Text(catName, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                            Surface(color = Color(0xFFE0EAFF), shape = ContinuousRoundedCornerShape(8.dp)) {
                                Text(
                                    if (prod.baseUom.equals("PIECE", true)) "Sold per Piece" else "Sold by KG",
                                    color = FreshStockColors.NavyDark,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(prod.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = FreshStockColors.NavyDark)
                        Text("SKU: ${prod.sku}${prod.barcode?.let { " | BC: $it" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    onPrintProductLabel(
                                        ProductLabelPrintData(
                                            companyName = companyName,
                                            productName = prod.name,
                                            sku = prod.sku,
                                            barcode = prod.barcode,
                                            priceFormatted = "$currencyCode ${"%.2f".format(Locale.US, prod.sellPriceCents / 100.0)}/${prod.baseUom}"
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
            suggestedSku = suggestedSku,
            categories = categories,
            onDismiss = { showCreateProduct = false },
            onSave = { name, sku, bc, catId, newCatName, baseUom, taxBps ->
                onSaveProduct(null, name, sku, bc, catId, newCatName, "", baseUom, taxBps)
                showCreateProduct = false
            }
        )
    }

    editingProduct?.let { target ->
        ProductEditorDialog(
            existing = target,
            suggestedSku = target.sku,
            categories = categories,
            onDismiss = { editingProduct = null },
            onSave = { name, sku, bc, catId, newCatName, baseUom, taxBps ->
                onSaveProduct(target.id, name, sku, bc, catId, newCatName, "", baseUom, taxBps)
                editingProduct = null
            }
        )
    }

    if (showManageCategories) {
        CategoriesManagerDialog(
            categories = categories,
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
    products: List<ProductEntity>,
    onDismiss: () -> Unit,
    onSaveCategory: (existingId: String?, name: String, sortOrder: Int?) -> Unit,
    onDeleteCategory: (categoryId: String) -> Unit
) {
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
                .widthIn(min = 600.dp, max = 780.dp)
                .fillMaxHeight(0.84f)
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
                                            "$linkedCount product(s) • Order #${cat.sortOrder}",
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
        val drafts = LocalModalDrafts.current
        val target = editingCategory
        val catDraftPrefix = "category_editor:${target?.id ?: "new"}:"
        var catName by rememberModalDraft("${catDraftPrefix}name") { target?.name ?: "" }
        var sortOrderStr by rememberModalDraft("${catDraftPrefix}sort") { (target?.sortOrder ?: (categories.size + 1)).toString() }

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
                        onSaveCategory(target?.id, catName, sortOrderStr.toIntOrNull())
                        drafts.clearPrefix(catDraftPrefix)
                        showEditDialog = false
                    }
                ) { Text(if (target == null) "Create" else "Update") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } }
        )
    }

    deleteConfirmTarget?.let { target ->
        val affectedCount = productCounts[target.id] ?: 0
        FreshSweetConfirmDialog(
            visible = true,
            type = SweetAlertType.WARNING,
            title = "Delete '${target.name}'?",
            message = if (affectedCount > 0) {
                "This category is assigned to $affectedCount product(s). Deleting it will move those products to Uncategorized."
            } else {
                "Remove category '${target.name}' from the catalog?"
            },
            confirmText = "Delete Category",
            confirmColor = FreshStockColors.ErrorRed,
            onConfirm = {
                onDeleteCategory(target.id)
                deleteConfirmTarget = null
            },
            onDismiss = { deleteConfirmTarget = null }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    existing: ProductEntity?,
    suggestedSku: String,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        sku: String,
        barcode: String?,
        categoryId: String?,
        newCategoryName: String?,
        baseUom: String,
        taxRateBps: Int
    ) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val draftPrefix = "product_editor:${existing?.id ?: "new"}:"
    var name by rememberModalDraft("${draftPrefix}name") { existing?.name ?: "" }
    var sku by rememberModalDraft("${draftPrefix}sku") { existing?.sku ?: suggestedSku }
    var barcode by rememberModalDraft("${draftPrefix}barcode") { existing?.barcode ?: "" }
    val initialCat = remember(existing, categories) {
        existing?.categoryId?.let { id -> categories.firstOrNull { it.id == id } }
    }
    var selectedCategoryId by rememberModalDraft("${draftPrefix}catId") { initialCat?.id }
    val selectedCategory = remember(selectedCategoryId, categories) {
        selectedCategoryId?.let { id -> categories.firstOrNull { it.id == id } }
    }
    var typedCatName by rememberModalDraft("${draftPrefix}typedCat") { initialCat?.name ?: "" }
    var baseUom by rememberModalDraft("${draftPrefix}baseUom") { existing?.baseUom ?: "KG" }
    var taxPctInput by rememberModalDraft("${draftPrefix}taxPct") {
        existing?.takeIf { it.taxRateBps > 0 }?.let { "%.2f".format(Locale.US, it.taxRateBps / 100.0) } ?: ""
    }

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
                .widthIn(min = 600.dp, max = 780.dp)
                .fillMaxHeight(0.86f)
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
                            text = if (existing == null) "New Product Details" else "Edit Product Details",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            text = "Define item details here. Selling price, alert quantities, and Active status are set in Stock.",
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
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Product Name") },
                        placeholder = { Text("Enter product name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = sku,
                            onValueChange = { sku = it },
                            label = { Text("SKU") },
                            placeholder = { Text("Enter SKU") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = barcode,
                            onValueChange = { barcode = it },
                            label = { Text("Barcode (optional)") },
                            placeholder = { Text("Optional barcode") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SearchablePickerField(
                        label = "Category (Search or type new name)",
                        placeholder = "Type category name...",
                        items = categories,
                        selectedItem = selectedCategory,
                        initialQuery = typedCatName,
                        allowCustomText = true,
                        itemKey = { it.id },
                        itemTitle = { it.name },
                        itemSubtitle = { "Order #${it.sortOrder}" },
                        matchesQuery = { c, q -> c.name.contains(q, ignoreCase = true) },
                        isExactMatch = { c, q -> c.name.equals(q, ignoreCase = true) },
                        onQueryChange = { q ->
                            typedCatName = q
                            val cur = selectedCategory
                            if (cur != null && !cur.name.equals(q.trim(), ignoreCase = true)) {
                                selectedCategoryId = null
                            }
                        },
                        onSelect = { cat ->
                            selectedCategoryId = cat.id
                            typedCatName = cat.name
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1.3f)) {
                            FilterChip(selected = baseUom == "KG", onClick = { baseUom = "KG" }, label = { Text("Sold by Mass (KG)") })
                            FilterChip(selected = baseUom == "PIECE", onClick = { baseUom = "PIECE" }, label = { Text("Sold per Piece (PCS)") })
                        }
                        OutlinedTextField(
                            value = taxPctInput,
                            onValueChange = { taxPctInput = it },
                            label = { Text("Tax Rate (%)") },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(
                        enabled = name.isNotBlank() && sku.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                        onClick = {
                            val resolvedId = selectedCategory?.id
                            val resolvedNewName = if (resolvedId == null) typedCatName.trim().takeIf { it.isNotBlank() } else null
                            val parsedTaxBps = ((taxPctInput.toDoubleOrNull() ?: 0.0) * 100.0).toInt().coerceIn(0, 10_000)
                            drafts.clearPrefix(draftPrefix)
                            onSave(name, sku, barcode, resolvedId, resolvedNewName, baseUom, parsedTaxBps)
                        }
                    ) { Text("Save Product") }
                }
            }
        }
    }
}
