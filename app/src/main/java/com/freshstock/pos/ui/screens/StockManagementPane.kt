package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.AdjustmentReasonEntity
import com.freshstock.pos.data.local.entity.BatchAdjustmentEntity
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.CreditNoteEntity
import com.freshstock.pos.data.local.entity.CreditNoteItemEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ReturnOutEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.StockMovementEntity
import com.freshstock.pos.data.local.entity.StockTransferEntity
import com.freshstock.pos.data.local.entity.StockTransferItemEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceEntity
import com.freshstock.pos.domain.fifo.PriceFormulaBase
import com.freshstock.pos.domain.fifo.PriceFormulaDirection
import com.freshstock.pos.domain.fifo.PriceFormulaValueMode
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.domain.repository.IncomingTransferLineDraft
import com.freshstock.pos.domain.repository.TransferDispatchLineDraft
import com.freshstock.pos.domain.repository.TransferReceiveLineDraft
import com.freshstock.pos.printing.ReorderPrintItemData
import com.freshstock.pos.printing.StockExportHelper
import com.freshstock.pos.printing.StockReconcileItemData
import com.freshstock.pos.printing.StockSummaryPrintData
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private enum class StockHubTab(val title: String) {
    LEVELS("Levels & Valuation"),
    REORDER("Reorder & PO"),
    MASS_PRICE("Mass Price Formulas"),
    ADJUSTMENTS("Adjustments Log"),
    RETURNS("Returns & Credits"),
    TRANSFERS("Transfers")
}

private enum class StockLevelFilter(val title: String) {
    ALL("All"),
    IN_STOCK("In Stock"),
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock")
}

@Composable
fun StockManagementPane(
    permissions: RolePermissions,
    companyName: String,
    branchName: String,
    products: List<ProductEntity>,
    categories: List<CategoryEntity>,
    suppliers: List<SupplierEntity>,
    invoices: List<SupplierInvoiceEntity>,
    valuations: List<ProductStockValuationRow>,
    batches: List<InventoryBatchEntity>,
    stockMovements: List<StockMovementEntity>,
    adjustmentReasons: List<AdjustmentReasonEntity>,
    batchAdjustments: List<BatchAdjustmentEntity>,
    returnReasons: List<ReturnReasonEntity>,
    returnsOut: List<ReturnOutEntity>,
    creditNotes: List<CreditNoteEntity>,
    creditNoteItems: List<CreditNoteItemEntity>,
    stockTransfers: List<StockTransferEntity>,
    stockTransferItems: List<StockTransferItemEntity>,
    currencyCode: String,
    onAdjustStock: (productId: String, deltaGrams: Long, unitCostUsdCents: Long, reason: String) -> Unit,
    onUpdateStockSettings: (productId: String, sellPriceCents: Long, lowStockBaseQty: Long, reorderBaseQty: Long, isActive: Boolean) -> Unit,
    onApplyMassPrices: (List<Pair<String, Long>>) -> Unit,
    onSaveAdjustmentReason: (name: String, type: String, description: String) -> Unit,
    onReverseBatchAdjustment: (String) -> Unit,
    onAddSupplierCreditNote: (supplierId: String?, invoiceId: String?, amountCents: Long, reasonName: String, notes: String) -> Unit,
    onMarkCreditNoteSettled: (String) -> Unit,
    onDispatchTransfer: (destName: String, destCode: String, driver: String, vehicle: String, notes: String, lines: List<TransferDispatchLineDraft>) -> Unit,
    onLogIncomingTransfer: (srcName: String, srcCode: String, refNum: String, driver: String, vehicle: String, notes: String, lines: List<IncomingTransferLineDraft>) -> Unit,
    onConfirmTransferDelivery: (transferId: String, receivedLines: List<TransferReceiveLineDraft>, inspectionNotes: String) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onPrintStockSummary: (StockSummaryPrintData) -> Unit,
    onPrintStockReconcile: (String, List<StockReconcileItemData>) -> Unit,
    onPrintReorderSlip: (List<ReorderPrintItemData>, Long, String) -> Unit,
    onReceiveStock: (() -> Unit)? = null
) {
    var activeSubTab by rememberSaveable { mutableStateOf(StockHubTab.LEVELS) }

    // Levels & Valuation state
    var searchQuery by remember { mutableStateOf("") }
    var levelFilter by remember { mutableStateOf(StockLevelFilter.ALL) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var showSummaryModal by remember { mutableStateOf(false) }
    var showPrintReconcileModal by remember { mutableStateOf(false) }
    var detailsTarget by remember { mutableStateOf<ProductEntity?>(null) }
    var editPriceTarget by remember { mutableStateOf<ProductEntity?>(null) }
    var adjustTarget by remember { mutableStateOf<ProductEntity?>(null) }

    // Reorder state
    var reorderSearch by remember { mutableStateOf("") }
    var reorderFilterMode by remember { mutableStateOf(ReorderFilterMode.ALL_LOW) }
    var reorderCatId by remember { mutableStateOf<String?>(null) }
    val reorderSelectedIds = remember { mutableStateMapOf<String, Boolean>() }
    val reorderQtyInputs = remember { mutableStateMapOf<String, String>() }

    // Mass Price state
    var massSearch by remember { mutableStateOf("") }
    var massCatId by remember { mutableStateOf<String?>(null) }
    var formulaDirection by remember { mutableStateOf(PriceFormulaDirection.INCREASE) }
    var formulaMode by remember { mutableStateOf(PriceFormulaValueMode.PERCENTAGE) }
    var formulaBase by remember { mutableStateOf(PriceFormulaBase.SELLING_PRICE) }
    var formulaValueText by remember { mutableStateOf("10") }
    val massPricePreviewInputs = remember { mutableStateMapOf<String, String>() }

    // Batch Adjustments Log state
    var adjSearch by remember { mutableStateOf("") }
    var adjTypeFilter by remember { mutableStateOf("ALL") }
    var adjReasonFilter by remember { mutableStateOf<String?>(null) }
    var inspectAdjTarget by remember { mutableStateOf<BatchAdjustmentEntity?>(null) }
    var showNewReasonDialog by remember { mutableStateOf(false) }

    // Returns & Credits state
    var returnsSubMode by remember { mutableStateOf(ReturnsSubMode.RETURNS_OUT) }
    var returnsSearch by remember { mutableStateOf("") }
    var noteTypeFilter by remember { mutableStateOf("ALL") }
    var showAddSupplierCreditDialog by remember { mutableStateOf(false) }

    // Transfers state
    var transferSearch by remember { mutableStateOf("") }
    var transferDirFilter by remember { mutableStateOf("ALL") }
    var showDispatchDialog by remember { mutableStateOf(false) }
    var showIncomingDialog by remember { mutableStateOf(false) }
    var confirmDeliveryTarget by remember { mutableStateOf<StockTransferEntity?>(null) }

    val valMap = remember(valuations) { valuations.associateBy { it.productId } }
    val totalKgOnHand = remember(valuations) { valuations.sumOf { it.qtyOnHandMilli } / 1000.0 }
    val totalCostVal = remember(valuations) { valuations.sumOf { it.stockCostValueCents } }
    val totalRetailVal = remember(valuations) { valuations.sumOf { it.stockRetailValueCents } }
    val projectedProfit = (totalRetailVal - totalCostVal)
    val marginPct = if (totalRetailVal > 0L) (projectedProfit.toDouble() / totalRetailVal.toDouble()) * 100.0 else 0.0
    val lowCount = remember(products, valMap) {
        products.count { p -> p.lowStockBaseQty > 0L && (valMap[p.id]?.qtyOnHandMilli ?: 0L) <= p.lowStockBaseQty }
    }

    val filtered = remember(products, valMap, searchQuery, levelFilter, selectedCategoryId) {
        products.filter { prod ->
            val onHand = valMap[prod.id]?.qtyOnHandMilli ?: 0L
            val isLow = prod.lowStockBaseQty > 0L && onHand <= prod.lowStockBaseQty
            val levelOk = when (levelFilter) {
                StockLevelFilter.ALL -> true
                StockLevelFilter.IN_STOCK -> onHand > 0L
                StockLevelFilter.LOW_STOCK -> isLow
                StockLevelFilter.OUT_OF_STOCK -> onHand <= 0L
            }
            val catOk = selectedCategoryId == null || prod.categoryId == selectedCategoryId
            val qOk = searchQuery.isBlank() || prod.name.contains(searchQuery, ignoreCase = true) || prod.sku.contains(searchQuery, ignoreCase = true)
            levelOk && catOk && qOk
        }
    }

    val listState = rememberLazyListState()
    val context = LocalContext.current

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(listState)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Consolidated Stock Hub Sub-Navigation Strip
        item {
            Card(
                shape = ContinuousRoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StockHubTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeSubTab == tab,
                            onClick = { activeSubTab = tab },
                            label = {
                                Text(
                                    when (tab) {
                                        StockHubTab.REORDER -> "${tab.title} ($lowCount)"
                                        StockHubTab.ADJUSTMENTS -> "${tab.title} (${batchAdjustments.size})"
                                        StockHubTab.RETURNS -> "${tab.title} (${returnsOut.size + creditNotes.size})"
                                        StockHubTab.TRANSFERS -> "${tab.title} (${stockTransfers.size})"
                                        else -> tab.title
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
            }
        }

        when (activeSubTab) {
            StockHubTab.LEVELS -> {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StockSummaryPill("Total Stock On Hand", "%.3f kg".format(Locale.US, totalKgOnHand), FreshStockColors.NavyDark, Modifier.weight(1f))
                        StockSummaryPill("Low Stock Alerts", "$lowCount", FreshStockColors.WarningAmber, Modifier.weight(1f))
                        if (permissions.canSeeProfitAndCost) {
                            StockSummaryPill("FIFO Cost Value", "$currencyCode %.2f".format(Locale.US, totalCostVal / 100.0), FreshStockColors.NavyMid, Modifier.weight(1f))
                            StockSummaryPill("Retail Stock Value", "$currencyCode %.2f".format(Locale.US, totalRetailVal / 100.0), FreshStockColors.GreenPrimary, Modifier.weight(1f))
                        }
                    }
                }

                item {
                    Card(
                        shape = ContinuousRoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    placeholder = { Text("Search cut name or SKU...") },
                                    singleLine = true,
                                    shape = ContinuousRoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                if (onReceiveStock != null) {
                                    Button(
                                        onClick = onReceiveStock,
                                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                        shape = ContinuousRoundedCornerShape(12.dp)
                                    ) {
                                        Text("Receive Stock", maxLines = 1, softWrap = false)
                                    }
                                }
                                OutlinedButton(onClick = { showSummaryModal = true }) {
                                    Icon(Icons.Rounded.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Valuation", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(onClick = { showPrintReconcileModal = true }) {
                                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Print Sheet", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(onClick = {
                                    val header = "SKU,CutName,UOM,OnHand,SellPrice($currencyCode),CostValue($currencyCode),RetailValue($currencyCode),LowStockAlert\n"
                                    val rows = filtered.joinToString("\n") { p ->
                                        val r = valMap[p.id]
                                        "\"${p.sku}\",\"${p.name}\",${p.baseUom},${"%.3f".format(Locale.US, (r?.qtyOnHandMilli ?: 0L) / 1000.0)},${"%.2f".format(Locale.US, p.sellPriceCents / 100.0)},${"%.2f".format(Locale.US, (r?.stockCostValueCents ?: 0L) / 100.0)},${"%.2f".format(Locale.US, (r?.stockRetailValueCents ?: 0L) / 100.0)},${"%.3f".format(Locale.US, p.lowStockBaseQty / 1000.0)}"
                                    }
                                    StockExportHelper.shareCsvContent(context, "FreshStock_Inventory_Valuation.csv", header + rows)
                                }) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("CSV", maxLines = 1, softWrap = false)
                                }
                            }

                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StockLevelFilter.entries.forEach { lf ->
                                    FilterChip(selected = levelFilter == lf, onClick = { levelFilter = lf }, label = { Text(lf.title, maxLines = 1, softWrap = false) })
                                }
                                if (categories.isNotEmpty()) {
                                    FilterChip(selected = selectedCategoryId == null, onClick = { selectedCategoryId = null }, label = { Text("All Categories") })
                                    categories.forEach { c ->
                                        FilterChip(selected = selectedCategoryId == c.id, onClick = { selectedCategoryId = c.id }, label = { Text(c.name) })
                                    }
                                }
                            }
                        }
                    }
                }

                items(filtered, key = { it.id }) { prod ->
                    val row = valMap[prod.id]
                    val onHand = row?.qtyOnHandMilli ?: 0L
                    val batchesCount = row?.activeBatchCount ?: 0
                    val isLow = prod.lowStockBaseQty > 0L && onHand <= prod.lowStockBaseQty

                    Card(
                        shape = ContinuousRoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                        border = BorderStroke(1.dp, if (isLow) FreshStockColors.WarningAmber else FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth().clickable { detailsTarget = prod }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(prod.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                        if (!prod.isActive) {
                                            Surface(color = FreshStockColors.ErrorSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                                Text(
                                                    "INACTIVE ON POS",
                                                    color = FreshStockColors.ErrorRed,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (prod.sellPriceCents <= 0L) {
                                            Surface(color = FreshStockColors.ErrorSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                                Text(
                                                    "UNPRICED",
                                                    color = FreshStockColors.ErrorRed,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (isLow) {
                                            Surface(color = FreshStockColors.WarningSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                                Text(
                                                    if (onHand <= 0L) "OUT OF STOCK" else "LOW STOCK",
                                                    color = FreshStockColors.WarningAmber,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "${prod.sku} • On hand: ${UomConverter.formatBaseQty(onHand, prod.baseUom)} • $batchesCount active batch(es) • Alert: ${UomConverter.formatBaseQty(prod.lowStockBaseQty, prod.baseUom)} • Sell: $currencyCode ${"%.2f".format(Locale.US, prod.sellPriceCents / 100.0)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }
                                if (permissions.canSeeProfitAndCost && row != null) {
                                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
                                        Text(
                                            "Cost: $currencyCode %.2f".format(Locale.US, row.stockCostValueCents / 100.0),
                                            fontWeight = FontWeight.Bold,
                                            color = FreshStockColors.NavyDark,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text(
                                            "Retail: $currencyCode %.2f".format(Locale.US, row.stockRetailValueCents / 100.0),
                                            color = FreshStockColors.GreenPrimary,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(onClick = { detailsTarget = prod }) {
                                        Text("Details", maxLines = 1, softWrap = false)
                                    }
                                    if (permissions.canManageProducts) {
                                        OutlinedButton(onClick = { editPriceTarget = prod }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Price, Alerts & Status", maxLines = 1, softWrap = false)
                                        }
                                    }
                                    Button(
                                        onClick = { adjustTarget = prod },
                                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark)
                                    ) {
                                        Text("Adjust", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            StockHubTab.REORDER -> {
                reorderPurchaseOrderItems(
                    permissions = permissions,
                    companyName = companyName,
                    branchName = branchName,
                    currencyCode = currencyCode,
                    products = products,
                    categories = categories,
                    valuations = valuations,
                    batches = batches,
                    searchQuery = reorderSearch,
                    onSearchChange = { reorderSearch = it },
                    filterMode = reorderFilterMode,
                    onFilterModeChange = { reorderFilterMode = it },
                    selectedCategoryId = reorderCatId,
                    onCategoryChange = { reorderCatId = it },
                    selectedIds = reorderSelectedIds,
                    orderQtyInputs = reorderQtyInputs,
                    onPrintReorderSlip = onPrintReorderSlip
                )
            }

            StockHubTab.MASS_PRICE -> {
                massPriceAdjustmentItems(
                    permissions = permissions,
                    currencyCode = currencyCode,
                    products = products,
                    categories = categories,
                    valuations = valuations,
                    batches = batches,
                    searchQuery = massSearch,
                    onSearchChange = { massSearch = it },
                    selectedCategoryId = massCatId,
                    onCategoryChange = { massCatId = it },
                    direction = formulaDirection,
                    onDirectionChange = { formulaDirection = it },
                    valueMode = formulaMode,
                    onValueModeChange = { formulaMode = it },
                    formulaBase = formulaBase,
                    onFormulaBaseChange = { formulaBase = it },
                    formulaValueText = formulaValueText,
                    onFormulaValueTextChange = { formulaValueText = it },
                    previewPriceInputs = massPricePreviewInputs,
                    onApplyBulkPrices = onApplyMassPrices
                )
            }

            StockHubTab.ADJUSTMENTS -> {
                batchAdjustmentsAuditItems(
                    permissions = permissions,
                    adjustments = batchAdjustments,
                    reasons = adjustmentReasons,
                    products = products,
                    searchQuery = adjSearch,
                    onSearchChange = { adjSearch = it },
                    typeFilter = adjTypeFilter,
                    onTypeFilterChange = { adjTypeFilter = it },
                    reasonFilter = adjReasonFilter,
                    onReasonFilterChange = { adjReasonFilter = it },
                    onInspectAdjustment = { inspectAdjTarget = it },
                    onOpenNewReasonDialog = { showNewReasonDialog = true },
                    onReverseAdjustment = onReverseBatchAdjustment
                )
            }

            StockHubTab.RETURNS -> {
                returnsAndCreditsItems(
                    permissions = permissions,
                    currencyCode = currencyCode,
                    subMode = returnsSubMode,
                    onSubModeChange = { returnsSubMode = it },
                    searchQuery = returnsSearch,
                    onSearchChange = { returnsSearch = it },
                    noteTypeFilter = noteTypeFilter,
                    onNoteTypeFilterChange = { noteTypeFilter = it },
                    returnsOut = returnsOut,
                    creditNotes = creditNotes,
                    creditNoteItems = creditNoteItems,
                    products = products,
                    suppliers = suppliers,
                    onOpenAddSupplierCredit = { showAddSupplierCreditDialog = true },
                    onMarkCreditNoteSettled = onMarkCreditNoteSettled
                )
            }

            StockHubTab.TRANSFERS -> {
                stockTransfersItems(
                    permissions = permissions,
                    currencyCode = currencyCode,
                    transfers = stockTransfers,
                    transferItems = stockTransferItems,
                    searchQuery = transferSearch,
                    onSearchChange = { transferSearch = it },
                    directionFilter = transferDirFilter,
                    onDirectionFilterChange = { transferDirFilter = it },
                    onOpenDispatchModal = { showDispatchDialog = true },
                    onOpenIncomingModal = { showIncomingDialog = true },
                    onConfirmDelivery = { confirmDeliveryTarget = it },
                    onCancelTransfer = onCancelTransfer
                )
            }
        }
    }

    // ─── Modals for Stock Hub ─────────────────────────────────────────────

    if (showSummaryModal) {
        AlertDialog(
            onDismissRequest = { showSummaryModal = false },
            title = { Text("Stock Inventory Valuation Summary", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StockSummaryPill("Total Product Catalog", "${products.size} Cuts", FreshStockColors.NavyDark, Modifier.weight(1f))
                        StockSummaryPill("Total Physical Mass", "%.3f kg".format(Locale.US, totalKgOnHand), FreshStockColors.NavyMid, Modifier.weight(1f))
                    }
                    if (permissions.canSeeProfitAndCost) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StockSummaryPill("Purchase Cost Value", "$currencyCode %.2f".format(Locale.US, totalCostVal / 100.0), FreshStockColors.NavyDark, Modifier.weight(1f))
                            StockSummaryPill("Retail Selling Value", "$currencyCode %.2f".format(Locale.US, totalRetailVal / 100.0), FreshStockColors.GreenPrimary, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StockSummaryPill("Gross Margin Potential", "%.1f%%".format(Locale.US, marginPct), FreshStockColors.WarningAmber, Modifier.weight(1f))
                            StockSummaryPill("Projected Gross Profit", "$currencyCode %.2f".format(Locale.US, projectedProfit / 100.0), FreshStockColors.GreenPrimary, Modifier.weight(1f))
                        }
                    } else {
                        Text("Cost & profit valuation metrics require Branch Manager privileges.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        onPrintStockSummary(
                            StockSummaryPrintData(
                                companyName = companyName,
                                branchName = branchName,
                                currencyCode = currencyCode,
                                totalProducts = products.size,
                                totalPhysicalKg = totalKgOnHand,
                                totalCostCents = totalCostVal,
                                totalRetailCents = totalRetailVal,
                                projectedProfitCents = projectedProfit,
                                marginPct = marginPct
                            )
                        )
                        showSummaryModal = false
                    }
                ) { Text("Print Summary (ESC/POS)") }
            },
            dismissButton = { TextButton(onClick = { showSummaryModal = false }) { Text("Close") } }
        )
    }

    if (showPrintReconcileModal) {
        var printScope by remember { mutableStateOf(StockLevelFilter.IN_STOCK) }
        val scopeItems = remember(products, valMap, printScope) {
            products.filter { p ->
                val qty = valMap[p.id]?.qtyOnHandMilli ?: 0L
                val isLow = p.lowStockBaseQty > 0L && qty <= p.lowStockBaseQty
                when (printScope) {
                    StockLevelFilter.ALL -> true
                    StockLevelFilter.IN_STOCK -> qty > 0L
                    StockLevelFilter.LOW_STOCK -> isLow
                    StockLevelFilter.OUT_OF_STOCK -> qty <= 0L
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showPrintReconcileModal = false },
            title = { Text("Print Stock Take / Reconcile Sheet", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Print thermal stock-taking sheets with blank physical count lines:", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StockLevelFilter.entries.forEach { sf ->
                            FilterChip(selected = printScope == sf, onClick = { printScope = sf }, label = { Text(sf.title) })
                        }
                    }
                    Text("${scopeItems.size} item(s) match selected scope.", fontWeight = FontWeight.SemiBold, color = FreshStockColors.GreenPrimary)
                }
            },
            confirmButton = {
                Button(
                    enabled = scopeItems.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        onPrintStockReconcile(
                            "STOCK RECONCILE (${printScope.title.uppercase()})",
                            scopeItems.map { p ->
                                val qty = valMap[p.id]?.qtyOnHandMilli ?: 0L
                                StockReconcileItemData(
                                    name = p.name,
                                    sku = p.sku,
                                    onHandFormatted = UomConverter.formatBaseQty(qty, p.baseUom),
                                    priceFormatted = "$currencyCode %.2f".format(Locale.US, p.sellPriceCents / 100.0)
                                )
                            }
                        )
                        showPrintReconcileModal = false
                    }
                ) { Text("Print Reconcile Sheet") }
            },
            dismissButton = { TextButton(onClick = { showPrintReconcileModal = false }) { Text("Cancel") } }
        )
    }

    detailsTarget?.let { prod ->
        val row = valMap[prod.id]
        val prodBatches = batches.filter { it.productId == prod.id && it.status == "ACTIVE" && it.remainingBaseQty > 0L }
        val prodMovs = stockMovements.filter { it.productId == prod.id }.take(6)
        val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            title = { Text("Stock Details - ${prod.name}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${prod.sku} • On Hand: ${UomConverter.formatBaseQty(row?.qtyOnHandMilli ?: 0L, prod.baseUom)} • Low Stock Alert: ${UomConverter.formatBaseQty(prod.lowStockBaseQty, prod.baseUom)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (permissions.canSeeProfitAndCost && row != null) {
                        val avgCost = if (row.qtyOnHandMilli > 0L) (row.stockCostValueCents * 1000L) / row.qtyOnHandMilli else 0L
                        Text(
                            "Sell Price: $currencyCode ${"%.2f".format(Locale.US, prod.sellPriceCents / 100.0)} | Avg FIFO Cost: $currencyCode ${"%.2f".format(Locale.US, avgCost / 100.0)} | Stock Retail Val: $currencyCode ${"%.2f".format(Locale.US, row.stockRetailValueCents / 100.0)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = FreshStockColors.GreenPrimary
                        )
                    }
                    HorizontalDivider()
                    Text("Active FIFO Lots (${prodBatches.size}):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    if (prodBatches.isEmpty()) {
                        Text("No active batches on hand.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.ErrorRed)
                    } else {
                        prodBatches.forEach { b ->
                            Text(
                                "• ${b.batchCode}: ${UomConverter.formatBaseQty(b.remainingBaseQty, prod.baseUom)}" +
                                    if (permissions.canSeeProfitAndCost) " @ $currencyCode ${"%.2f".format(Locale.US, b.unitCostCents / 100.0)}" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    HorizontalDivider()
                    Text("Recent Stock Movements:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    prodMovs.forEach { m ->
                        val sign = if (m.qtyDelta > 0) "+" else ""
                        Text("${m.movementType}: $sign${"%.3f".format(Locale.US, m.qtyDelta / 1000.0)} (${fmt.format(Date(m.createdAt))})", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                    }
                }
            },
            confirmButton = { Button(onClick = { detailsTarget = null }) { Text("Close") } }
        )
    }

    editPriceTarget?.let { prod ->
        val drafts = LocalModalDrafts.current
        val draftPrefix = "stock_settings:${prod.id}:"
        var priceText by rememberModalDraft("${draftPrefix}price") { "%.2f".format(Locale.US, prod.sellPriceCents / 100.0) }
        var lowText by rememberModalDraft("${draftPrefix}low") { "%.3f".format(Locale.US, prod.lowStockBaseQty / 1000.0) }
        var isActive by rememberModalDraft("${draftPrefix}active") { prod.isActive }

        AlertDialog(
            onDismissRequest = { editPriceTarget = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = prod.name,
                        color = FreshStockColors.NavyDark,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = FreshStockColors.SurfaceMuted,
                        shape = ContinuousRoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = prod.sku,
                            color = FreshStockColors.TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it }, label = { Text("Selling Price ($currencyCode/${prod.baseUom})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = lowText,
                        onValueChange = { lowText = it },
                        label = { Text("Low Stock Alert (${prod.baseUom})") },
                        supportingText = { Text("Triggers low-stock alerts and purchase reorder suggestions at or below this level.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Active on POS Counter", fontWeight = FontWeight.Medium)
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            },
            confirmButton = {
                val cents = ((priceText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                Button(
                    enabled = cents >= 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        val lowMilli = ((lowText.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                        onUpdateStockSettings(prod.id, cents, lowMilli, lowMilli, isActive)
                        drafts.clearPrefix(draftPrefix)
                        editPriceTarget = null
                    }
                ) { Text("Save Settings") }
            },
            dismissButton = { TextButton(onClick = { editPriceTarget = null }) { Text("Cancel") } }
        )
    }

    adjustTarget?.let { prod ->
        val drafts = LocalModalDrafts.current
        val draftPrefix = "stock_adjust:${prod.id}:"
        var isAdd by rememberModalDraft("${draftPrefix}isAdd") { true }
        var qtyKg by rememberModalDraft("${draftPrefix}qty") { "1.000" }
        var costUsd by rememberModalDraft("${draftPrefix}cost") { "%.2f".format(Locale.US, (prod.sellPriceCents * 0.65) / 100.0) }
        var reason by rememberModalDraft("${draftPrefix}reason") { adjustmentReasons.firstOrNull()?.name ?: "Cycle count reconciliation" }

        AlertDialog(
            onDismissRequest = { adjustTarget = null },
            title = { Text("Adjust Stock - ${prod.name}", color = FreshStockColors.NavyDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isAdd, onClick = { isAdd = true }, label = { Text("+ Add Stock") })
                        FilterChip(selected = !isAdd, onClick = { isAdd = false }, label = { Text("- Deduct Stock") })
                    }
                    OutlinedTextField(
                        value = qtyKg,
                        onValueChange = { qtyKg = it },
                        label = { Text("Mass (${prod.baseUom})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isAdd) {
                        OutlinedTextField(
                            value = costUsd,
                            onValueChange = { costUsd = it },
                            label = { Text("Unit Cost (USD/${prod.baseUom})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        val grams = ((qtyKg.toDoubleOrNull() ?: 0.0) * 1000.0).roundToLong()
                        val costCents = ((costUsd.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        if (grams > 0L) {
                            onAdjustStock(prod.id, if (isAdd) grams else -grams, costCents, reason)
                            drafts.clearPrefix(draftPrefix)
                            adjustTarget = null
                        }
                    }
                ) { Text("Apply Adjustment") }
            },
            dismissButton = { TextButton(onClick = { adjustTarget = null }) { Text("Cancel") } }
        )
    }

    inspectAdjTarget?.let { adj ->
        val prod = products.firstOrNull { it.id == adj.productId }
        val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
        AlertDialog(
            onDismissRequest = { inspectAdjTarget = null },
            title = { Text("Adjustment Audit - ${adj.batchCode}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Product: ${prod?.name ?: adj.productId}", fontWeight = FontWeight.SemiBold)
                    Text("Type: ${adj.adjustmentType} | Delta: ${UomConverter.formatBaseQty(adj.qtyDeltaMilli, prod?.baseUom ?: "KG")}")
                    Text("Reason: ${adj.reasonName}")
                    Text("Recorded: ${fmt.format(Date(adj.createdAt))}")
                    if (adj.notes.isNotBlank()) Text("Notes: ${adj.notes}")
                    Text("Status: ${if (adj.isReversed) "REVERSED" else "ACTIVE"}", fontWeight = FontWeight.Bold, color = if (adj.isReversed) FreshStockColors.TextSecondary else FreshStockColors.GreenPrimary)
                }
            },
            confirmButton = {
                if (permissions.canVoidSales && !adj.isReversed) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.ErrorRed),
                        onClick = {
                            onReverseBatchAdjustment(adj.id)
                            inspectAdjTarget = null
                        }
                    ) { Text("Reverse Adjustment") }
                } else {
                    Button(onClick = { inspectAdjTarget = null }) { Text("Close") }
                }
            },
            dismissButton = { TextButton(onClick = { inspectAdjTarget = null }) { Text("Close") } }
        )
    }

    if (showNewReasonDialog) {
        NewAdjustmentReasonDialog(
            onDismiss = { showNewReasonDialog = false },
            onSave = { name, type, desc ->
                onSaveAdjustmentReason(name, type, desc)
                showNewReasonDialog = false
            }
        )
    }

    if (showAddSupplierCreditDialog) {
        AddSupplierCreditNoteDialog(
            suppliers = suppliers,
            invoices = invoices,
            returnReasons = returnReasons,
            currencyCode = currencyCode,
            onDismiss = { showAddSupplierCreditDialog = false },
            onSave = { supId, invId, cents, reason, notes ->
                onAddSupplierCreditNote(supId, invId, cents, reason, notes)
                showAddSupplierCreditDialog = false
            }
        )
    }

    if (showDispatchDialog) {
        DispatchTransferDialog(
            activeBatches = batches,
            products = products,
            onDismiss = { showDispatchDialog = false },
            onDispatch = { destName, destCode, driver, vehicle, notes, lines ->
                onDispatchTransfer(destName, destCode, driver, vehicle, notes, lines)
                showDispatchDialog = false
            }
        )
    }

    if (showIncomingDialog) {
        ReceiveIncomingTransferDialog(
            products = products,
            currencyCode = currencyCode,
            onDismiss = { showIncomingDialog = false },
            onReceive = { srcName, srcCode, refNum, driver, vehicle, notes, lines ->
                onLogIncomingTransfer(srcName, srcCode, refNum, driver, vehicle, notes, lines)
                showIncomingDialog = false
            }
        )
    }

    confirmDeliveryTarget?.let { tr ->
        val items = stockTransferItems.filter { it.transferId == tr.id }
        ConfirmTransferDeliveryDialog(
            transfer = tr,
            items = items,
            onDismiss = { confirmDeliveryTarget = null },
            onConfirm = { recLines, inspNotes ->
                onConfirmTransferDelivery(tr.id, recLines, inspNotes)
                confirmDeliveryTarget = null
            }
        )
    }
}

@Composable
fun StockSummaryPill(label: String, value: String, accent: Color, modifier: Modifier) {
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
