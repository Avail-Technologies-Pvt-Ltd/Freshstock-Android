package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.domain.fifo.CurrencyConverter
import com.freshstock.pos.domain.fifo.MassUnitConverter
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.ui.UiCartItem
import com.freshstock.pos.ui.theme.FreshStockColors
import java.util.Locale
import kotlin.math.roundToLong

data class PosPaymentMethodDef(val code: String, val label: String)

private val DEFAULT_POS_PAYMENT_METHODS = listOf(
    PosPaymentMethodDef("CASH", "Cash"),
    PosPaymentMethodDef("SWIPE", "Swipe"),
    PosPaymentMethodDef("ECOCASH", "EcoCash")
)

private data class PosPaymentOption(
    val currency: CurrencyEntity,
    val methodCode: String,
    val methodLabel: String
) {
    val currencyTag: String get() = if (currency.code == "ZWG") "ZiG" else currency.code
    val chipLabel: String get() = "[$currencyTag, $methodLabel]"
    val dropdownLabel: String get() = "[$currencyTag, $methodLabel] • 1 USD = ${currency.ratePerUsd} ${currency.code}"
}

enum class PosEntrySource {
    MASS,
    PRICE
}

@Composable
fun PosCounterPane(
    categories: List<CategoryEntity>,
    products: List<ProductEntity>,
    valuations: List<ProductStockValuationRow>,
    currencies: List<CurrencyEntity>,
    massUnits: List<MassUnitEntity>,
    defaultCurrencyCode: String = "USD",
    showMultiCurrency: Boolean = true,
    onCheckout: (
        items: List<UiCartItem>,
        paymentMethod: String,
        currencyCode: String,
        exchangeRate: Double,
        tenderedDisplayCents: Long?,
        discountDisplayCents: Long,
        onSuccess: () -> Unit
    ) -> Unit
) {
    val activeCurrencies = remember(currencies, showMultiCurrency, defaultCurrencyCode) {
        val active = currencies.filter { it.isActive }
        if (showMultiCurrency) {
            active
        } else {
            active.filter { it.code == defaultCurrencyCode }.ifEmpty { active.take(1) }
        }
    }
    val activeMassUnits = remember(massUnits) {
        massUnits.filter { it.isActive && !it.code.equals("PIECE", ignoreCase = true) }
    }
    val pieceUnit = remember(massUnits) {
        massUnits.firstOrNull { it.code.equals("PIECE", ignoreCase = true) }
            ?: MassUnitEntity("PIECE", "Piece (PCS)", 1000.0, false, true, 0L)
    }
    val defaultWeightUnit = remember(activeMassUnits) {
        activeMassUnits.firstOrNull { it.isDefaultPos }
            ?: activeMassUnits.firstOrNull()
            ?: MassUnitEntity("KGS", "Kilograms (KGS)", 1000.0, true, true, 0L)
    }

    val paymentOptions = remember(activeCurrencies) {
        val list = if (activeCurrencies.isNotEmpty()) activeCurrencies else listOf(
            CurrencyEntity("USD", "US Dollar", "$", 1.0, true, true, 0L)
        )
        list.flatMap { cur ->
            DEFAULT_POS_PAYMENT_METHODS.map { method ->
                PosPaymentOption(cur, method.code, method.label)
            }
        }
    }

    var selectedPayment by remember(paymentOptions, defaultCurrencyCode) {
        mutableStateOf(
            paymentOptions.firstOrNull { it.currency.code == defaultCurrencyCode && it.methodCode == "CASH" }
                ?: paymentOptions.firstOrNull { it.currency.isBase && it.methodCode == "CASH" }
                ?: paymentOptions.first()
        )
    }
    val selectedCurrency = selectedPayment.currency

    var selectedMassUnit by remember(defaultWeightUnit) {
        mutableStateOf(defaultWeightUnit)
    }

    // Ensure selected objects stay fresh when rates/units update in Settings
    LaunchedEffect(paymentOptions) {
        paymentOptions.firstOrNull {
            it.currency.code == selectedPayment.currency.code && it.methodCode == selectedPayment.methodCode
        }?.let { selectedPayment = it }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    val categoryRowState = rememberLazyListState()

    val orderedCategories = remember(categories, selectedCategoryId) {
        if (selectedCategoryId == null) {
            categories
        } else {
            val selected = categories.filter { it.id == selectedCategoryId }
            val others = categories.filter { it.id != selectedCategoryId }
            selected + others
        }
    }
    LaunchedEffect(selectedCategoryId) {
        categoryRowState.animateScrollToItem(0)
    }

    val categoryNamesById = remember(categories) { categories.associate { it.id to it.name } }
    val stockMap = remember(valuations) { valuations.associateBy { it.productId } }
    val filteredProducts = remember(products, searchQuery, selectedCategoryId, categoryNamesById) {
        products.filter { p ->
            val catOk = selectedCategoryId == null || p.categoryId == selectedCategoryId
            val catName = categoryNamesById[p.categoryId] ?: ""
            val qOk = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                catName.contains(searchQuery, ignoreCase = true) ||
                (p.barcode?.contains(searchQuery, ignoreCase = true) == true)
            catOk && qOk
        }
    }

    var selectedProduct by remember(products) { mutableStateOf(products.firstOrNull()) }
    LaunchedEffect(filteredProducts) {
        if (filteredProducts.isNotEmpty() && filteredProducts.none { it.id == selectedProduct?.id }) {
            selectedProduct = filteredProducts.first()
        }
    }

    val selectedIsPiece = selectedProduct?.baseUom.equals("PIECE", ignoreCase = true)
    val availableUnitsForSelected = remember(selectedIsPiece, activeMassUnits, pieceUnit) {
        if (selectedIsPiece) listOf(pieceUnit) else activeMassUnits.ifEmpty { listOf(defaultWeightUnit) }
    }

    var lastEditedSource by remember { mutableStateOf(PosEntrySource.MASS) }
    var massInput by remember { mutableStateOf("1.00") }
    val initialSellPriceStr = remember(products.firstOrNull()?.id, selectedCurrency.code, selectedMassUnit.code) {
        val prod = products.firstOrNull()
        if (prod == null || prod.sellPriceCents <= 0L) "0.00" else {
            val baseGrams = MassUnitConverter.toBaseGrams(1.0, selectedMassUnit.gramsPerUnit)
            val usdCents = UomConverter.computeLineTotalCents(baseGrams, prod.sellPriceCents)
            val dispCents = CurrencyConverter.toDisplayCents(usdCents, selectedCurrency.ratePerUsd)
            "%.2f".format(Locale.US, dispCents / 100.0)
        }
    }
    var priceInput by remember { mutableStateOf(initialSellPriceStr) }

    LaunchedEffect(selectedProduct?.id, selectedProduct?.baseUom, defaultWeightUnit.code, pieceUnit.code) {
        val prod = selectedProduct
        if (prod != null) {
            if (prod.baseUom.equals("PIECE", ignoreCase = true)) {
                selectedMassUnit = pieceUnit
                lastEditedSource = PosEntrySource.MASS
                massInput = "1"
            } else {
                if (selectedMassUnit.code.equals("PIECE", ignoreCase = true)) {
                    selectedMassUnit = defaultWeightUnit
                    lastEditedSource = PosEntrySource.MASS
                    massInput = "1.00"
                }
            }
        }
    }

    var paymentMenuOpen by remember { mutableStateOf(false) }
    var massUnitMenuOpen by remember { mutableStateOf(false) }
    var entryModalOpen by remember { mutableStateOf(false) }
    var entryModalFocus by remember { mutableStateOf(PosEntrySource.MASS) }

    val cart = remember { mutableStateListOf<UiCartItem>() }
    val receiptListState = rememberLazyListState()
    var discountDisplayInput by remember { mutableStateOf("0.00") }
    var cashTenderedInput by remember { mutableStateOf("0.00") }
    var userEditedTendered by remember { mutableStateOf(false) }

    LaunchedEffect(cart.size) {
        if (cart.isNotEmpty()) {
            receiptListState.animateScrollToItem(cart.lastIndex)
        }
    }

    val cartReservedGramsByProduct = cart.groupBy { it.product.id }.mapValues { (_, list) ->
        list.sumOf { it.baseGrams }
    }

    val selectedOnHandGrams = selectedProduct?.let { stockMap[it.id]?.qtyOnHandMilli ?: 0L } ?: 0L
    val selectedReservedGrams = selectedProduct?.let { cartReservedGramsByProduct[it.id] ?: 0L } ?: 0L
    val selectedRemainingGrams = (selectedOnHandGrams - selectedReservedGrams).coerceAtLeast(0L)

    fun recalculatePriceFromMass(rawMass: String, product: ProductEntity?, unit: MassUnitEntity, currency: CurrencyEntity) {
        val qty = rawMass.toDoubleOrNull() ?: 0.0
        if (product == null || qty <= 0.0) {
            priceInput = "0.00"
            return
        }
        val baseGrams = MassUnitConverter.toBaseGrams(qty, unit.gramsPerUnit)
        val usdCents = UomConverter.computeLineTotalCents(baseGrams, product.sellPriceCents)
        val displayCents = CurrencyConverter.toDisplayCents(usdCents, currency.ratePerUsd)
        priceInput = "%.2f".format(Locale.US, displayCents / 100.0)
    }

    fun recalculateMassFromPrice(rawPrice: String, product: ProductEntity?, unit: MassUnitEntity, currency: CurrencyEntity) {
        val displayAmt = rawPrice.toDoubleOrNull() ?: 0.0
        if (product == null || displayAmt <= 0.0 || product.sellPriceCents <= 0L) {
            massInput = "0.00"
            return
        }
        val displayCents = (displayAmt * 100.0).roundToLong()
        val usdCents = CurrencyConverter.toBaseUsdCents(displayCents, currency.ratePerUsd)
        if (usdCents <= 0L) {
            massInput = "0.00"
            return
        }
        val baseGrams = UomConverter.baseQtyForAmountCents(usdCents, product.sellPriceCents)
        val displayQty = MassUnitConverter.fromBaseGrams(baseGrams, unit.gramsPerUnit)
        massInput = "%.2f".format(Locale.US, displayQty)
    }

    // Re-sync inputs when product, currency, or mass unit changes
    LaunchedEffect(selectedProduct?.id, selectedCurrency.code, selectedCurrency.ratePerUsd, selectedMassUnit.code, selectedMassUnit.gramsPerUnit) {
        if (lastEditedSource == PosEntrySource.MASS) {
            recalculatePriceFromMass(massInput, selectedProduct, selectedMassUnit, selectedCurrency)
        } else {
            recalculateMassFromPrice(priceInput, selectedProduct, selectedMassUnit, selectedCurrency)
        }
    }

    val pendingQtyDouble = massInput.toDoubleOrNull() ?: 0.0
    val pendingPriceDouble = priceInput.toDoubleOrNull() ?: 0.0
    val pendingBaseGrams = if (selectedProduct == null || pendingQtyDouble <= 0.0 || pendingPriceDouble <= 0.0) {
        0L
    } else if (lastEditedSource == PosEntrySource.PRICE) {
        val dispCents = (pendingPriceDouble * 100.0).roundToLong()
        val usdCents = CurrencyConverter.toBaseUsdCents(dispCents, selectedCurrency.ratePerUsd).coerceAtLeast(1L)
        UomConverter.baseQtyForAmountCents(usdCents, selectedProduct!!.sellPriceCents)
    } else {
        MassUnitConverter.toBaseGrams(pendingQtyDouble, selectedMassUnit.gramsPerUnit)
    }
    val selectedOutOfStock = selectedProduct != null && selectedOnHandGrams <= 0L
    val selectedUnpriced = selectedProduct != null && (selectedProduct?.sellPriceCents ?: 0L) <= 0L
    val selectionExceedsStock = selectedProduct != null && !selectedOutOfStock && pendingBaseGrams > selectedRemainingGrams
    val canAddSelectionToCart = selectedProduct != null &&
        !selectedUnpriced &&
        pendingBaseGrams > 0L &&
        pendingPriceDouble > 0.0 &&
        pendingBaseGrams <= selectedRemainingGrams

    fun addCurrentSelectionToCart() {
        val prod = selectedProduct ?: return
        if (prod.sellPriceCents <= 0L) return
        if (pendingQtyDouble <= 0.0 || pendingPriceDouble <= 0.0 || pendingBaseGrams <= 0L) return
        val onHand = stockMap[prod.id]?.qtyOnHandMilli ?: 0L
        val alreadyReserved = cartReservedGramsByProduct[prod.id] ?: 0L
        val remaining = (onHand - alreadyReserved).coerceAtLeast(0L)
        if (pendingBaseGrams > remaining) return

        val overrideUsdCents = if (lastEditedSource == PosEntrySource.PRICE) {
            val dispCents = (pendingPriceDouble * 100.0).roundToLong()
            CurrencyConverter.toBaseUsdCents(dispCents, selectedCurrency.ratePerUsd).coerceAtLeast(1L)
        } else null

        val overrideDisplayCents = if (lastEditedSource == PosEntrySource.PRICE) {
            (pendingPriceDouble * 100.0).roundToLong()
        } else null

        cart.add(
            UiCartItem(
                product = prod,
                baseGrams = pendingBaseGrams,
                inputQtyDisplay = pendingQtyDouble,
                massUnitCode = selectedMassUnit.code,
                overrideLineTotalUsdCents = overrideUsdCents,
                overrideDisplayTotalCents = overrideDisplayCents
            )
        )
    }

    val subtotalDisplayCents = cart.sumOf { item ->
        item.displayTotalCents(selectedCurrency.ratePerUsd)
    }
    val discountDisplayCents = ((discountDisplayInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
    val totalDisplayCents = (subtotalDisplayCents - discountDisplayCents).coerceAtLeast(0L)

    LaunchedEffect(totalDisplayCents, selectedPayment) {
        if (!userEditedTendered) {
            cashTenderedInput = "%.2f".format(Locale.US, totalDisplayCents / 100.0)
        }
    }
    val cashTenderedCents = ((cashTenderedInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
    val cashChangeCents = (cashTenderedCents - totalDisplayCents).coerceAtLeast(0L)
    val cartExceedsStock = cartReservedGramsByProduct.any { (productId, reservedGrams) ->
        reservedGrams > (stockMap[productId]?.qtyOnHandMilli ?: 0L)
    }
    val cartHasUnpricedItem = cart.any { it.product.sellPriceCents <= 0L }
    val canDirectCheckout = cart.isNotEmpty() && !cartExceedsStock && !cartHasUnpricedItem &&
        (selectedPayment.methodCode != "CASH" || cashTenderedCents >= totalDisplayCents)

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // LEFT COLUMN (~64% width):
        // 1) Top: [ Search ] [ X ]
        // 2) Middle: Results grid, SCROLLABLE
        // 3) Bottom: [ USD CASH ] [ Price 0.00 ] [ KGS ] [ Mass 0.00 ] [ ADD TO CART ]
        Column(
            modifier = Modifier.weight(0.64f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. TOP ROW: [ Search ] + [ X ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = FreshStockColors.NavyDark) },
                    placeholder = { Text("Search product (name, SKU, category or barcode)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FreshStockColors.NavyDark,
                        unfocusedBorderColor = FreshStockColors.BorderLight,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = {
                        searchQuery = ""
                        selectedCategoryId = null
                    },
                    shape = ContinuousRoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FreshStockColors.NavyDark,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear search and category")
                }
            }

            // 1b. SINGLE-LINE SIDE-SCROLLABLE CATEGORIES BAR (clicked category moves to the far left)
            LazyRow(
                state = categoryRowState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedCategoryId == null) {
                    item(key = "cat-all") {
                        FilterChip(
                            selected = true,
                            onClick = { selectedCategoryId = null },
                            label = { Text("All (${products.size})", maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FreshStockColors.NavyDark,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                    lazyListItems(orderedCategories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = false,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FreshStockColors.NavyDark,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                } else {
                    val activeCat = orderedCategories.firstOrNull { it.id == selectedCategoryId }
                    if (activeCat != null) {
                        item(key = activeCat.id) {
                            FilterChip(
                                selected = true,
                                onClick = { selectedCategoryId = null },
                                label = { Text(activeCat.name, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = FreshStockColors.NavyDark,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    item(key = "cat-all") {
                        FilterChip(
                            selected = false,
                            onClick = { selectedCategoryId = null },
                            label = { Text("All (${products.size})", maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FreshStockColors.NavyDark,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                    lazyListItems(orderedCategories.filter { it.id != selectedCategoryId }, key = { it.id }) { cat ->
                        FilterChip(
                            selected = false,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FreshStockColors.NavyDark,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }

            // 2. MIDDLE: Results grid, SCROLLABLE
            Surface(
                shape = ContinuousRoundedCornerShape(16.dp),
                color = FreshStockColors.GlassSurface.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                if (filteredProducts.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No matching products found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredProducts, key = { it.id }) { product ->
                            val onHandGrams = stockMap[product.id]?.qtyOnHandMilli ?: 0L
                            val inCartGrams = cartReservedGramsByProduct[product.id] ?: 0L
                            val remainingGrams = (onHandGrams - inCartGrams).coerceAtLeast(0L)
                            val isPieceProduct = product.baseUom.equals("PIECE", ignoreCase = true)
                            val cardUnit = if (isPieceProduct) pieceUnit else if (selectedMassUnit.code.equals("PIECE", true)) defaultWeightUnit else selectedMassUnit
                            val remainingInUnit = MassUnitConverter.fromBaseGrams(remainingGrams, cardUnit.gramsPerUnit)
                            val cardUnitLabel = if (isPieceProduct) "PCS" else cardUnit.code
                            val isUnpriced = product.sellPriceCents <= 0L
                            val isOutOfStock = onHandGrams <= 0L
                            val isDepletedByCart = !isOutOfStock && remainingGrams <= 0L
                            val isLowStock = !isOutOfStock && product.lowStockBaseQty > 0L && remainingGrams <= product.lowStockBaseQty
                            val isSelected = selectedProduct?.id == product.id
                            val displayUnitCents = CurrencyConverter.toDisplayCents(product.sellPriceCents, selectedCurrency.ratePerUsd)

                            Card(
                                shape = ContinuousRoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = when {
                                        isSelected && (isOutOfStock || isUnpriced) -> Color(0xFFFEF2F2)
                                        isSelected -> Color(0xFFF0FDF4)
                                        isOutOfStock || isUnpriced -> FreshStockColors.SurfaceMuted
                                        else -> Color.White
                                    }
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = when {
                                        isSelected && (isOutOfStock || isUnpriced) -> FreshStockColors.ErrorRed
                                        isSelected -> FreshStockColors.GreenPrimary
                                        else -> FreshStockColors.BorderLight
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ContinuousRoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedProduct = product
                                        val targetUnit = if (isPieceProduct) pieceUnit else if (selectedMassUnit.code.equals("PIECE", true)) defaultWeightUnit else selectedMassUnit
                                        selectedMassUnit = targetUnit
                                        if (isPieceProduct) {
                                            lastEditedSource = PosEntrySource.MASS
                                            massInput = "1"
                                            recalculatePriceFromMass("1", product, targetUnit, selectedCurrency)
                                        } else if (lastEditedSource == PosEntrySource.MASS) {
                                            recalculatePriceFromMass(massInput, product, targetUnit, selectedCurrency)
                                        } else {
                                            recalculateMassFromPrice(priceInput, product, targetUnit, selectedCurrency)
                                        }
                                        entryModalFocus = if (isPieceProduct) PosEntrySource.MASS else lastEditedSource
                                        entryModalOpen = true
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = product.name,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOutOfStock || isUnpriced) FreshStockColors.TextSecondary else FreshStockColors.NavyDark,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = product.description.ifBlank { product.sku },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isUnpriced) {
                                            "Unpriced (Set in Stock)"
                                        } else {
                                            "${selectedCurrency.code} %.2f / ${product.baseUom}".format(Locale.US, displayUnitCents / 100.0)
                                        },
                                        color = when {
                                            isUnpriced -> FreshStockColors.ErrorRed
                                            isOutOfStock -> FreshStockColors.TextSecondary
                                            else -> FreshStockColors.GreenPrimary
                                        },
                                        fontWeight = FontWeight.Bold,
                                        style = if (isUnpriced) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Surface(
                                        color = when {
                                            isOutOfStock || isDepletedByCart -> FreshStockColors.ErrorSoft
                                            isLowStock -> FreshStockColors.WarningSoft
                                            else -> FreshStockColors.SurfaceMuted
                                        },
                                        shape = ContinuousRoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                isOutOfStock -> "Out of stock"
                                                inCartGrams > 0L -> "Avail: %.2f %s".format(Locale.US, remainingInUnit, cardUnitLabel)
                                                else -> "Stock: %.2f %s".format(Locale.US, remainingInUnit, cardUnitLabel)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when {
                                                isOutOfStock || isDepletedByCart -> FreshStockColors.ErrorRed
                                                isLowStock -> FreshStockColors.WarningAmber
                                                else -> FreshStockColors.TextSecondary
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedUnpriced || selectedOutOfStock || selectionExceedsStock) {
                val remainingInUnit = MassUnitConverter.fromBaseGrams(selectedRemainingGrams, selectedMassUnit.gramsPerUnit)
                val unitLabel = if (selectedIsPiece) "PCS" else selectedMassUnit.code
                Surface(
                    color = FreshStockColors.ErrorSoft,
                    shape = ContinuousRoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            selectedUnpriced -> "${selectedProduct?.name} has a selling price of 0.00. Set its selling price in Stock before selling."
                            selectedOutOfStock -> "${selectedProduct?.name} has 0.00 $unitLabel on hand. Receive stock before selling."
                            else -> "Cannot add more ${selectedProduct?.name}: only %.2f %s remaining in stock after cart items."
                                .format(Locale.US, remainingInUnit, unitLabel)
                        },
                        color = FreshStockColors.ErrorRed,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 3. BOTTOM LEFT BAR: [ USD CASH ] [ Price ] [ KGS ] [ Mass ] [ ADD TO CART ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                // 1. Payment Currency & Method Dropdown (USD CASH)
                Box(modifier = Modifier.weight(0.20f)) {
                    Surface(
                        color = FreshStockColors.NavyDark,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(ContinuousRoundedCornerShape(12.dp))
                            .clickable { paymentMenuOpen = true }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${selectedPayment.currencyTag} ${selectedPayment.methodCode}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select Payment Method", tint = Color.White)
                        }
                    }
                    DropdownMenu(expanded = paymentMenuOpen, onDismissRequest = { paymentMenuOpen = false }) {
                        paymentOptions.forEach { option ->
                            val isChosen = option.currency.code == selectedPayment.currency.code &&
                                option.methodCode == selectedPayment.methodCode
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        option.dropdownLabel,
                                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    selectedPayment = option
                                    paymentMenuOpen = false
                                }
                            )
                        }
                    }
                }

                // 2. Price Input Display Box (tapping opens top modal so keyboard never covers it)
                PosDisplayValueBox(
                    label = "Price (${selectedPayment.currencyTag})",
                    value = priceInput.ifBlank { "0.00" },
                    accentColor = FreshStockColors.GreenPrimary,
                    onClick = {
                        entryModalFocus = PosEntrySource.PRICE
                        entryModalOpen = true
                    },
                    modifier = Modifier.weight(0.19f)
                )

                // 3. Mass Unit Dropdown (KGS)
                Box(modifier = Modifier.weight(0.16f)) {
                    Surface(
                        color = FreshStockColors.NavyMid,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(ContinuousRoundedCornerShape(12.dp))
                            .clickable { massUnitMenuOpen = true }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (selectedMassUnit.code == "PIECE") "PCS" else selectedMassUnit.code,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select Unit", tint = Color.White)
                        }
                    }
                    DropdownMenu(expanded = massUnitMenuOpen, onDismissRequest = { massUnitMenuOpen = false }) {
                        availableUnitsForSelected.forEach { unit ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (unit.code.equals("PIECE", true)) "PIECE - Sold per Piece (PCS)"
                                        else "${unit.code} - ${unit.label} (${unit.gramsPerUnit}g)",
                                        fontWeight = if (unit.code == selectedMassUnit.code) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    selectedMassUnit = unit
                                    massUnitMenuOpen = false
                                }
                            )
                        }
                    }
                }

                // 4. Mass / Quantity Display Box (tapping opens top modal so keyboard never covers it)
                PosDisplayValueBox(
                    label = if (selectedIsPiece) "Qty (PCS)" else "Mass (${selectedMassUnit.code})",
                    value = massInput.ifBlank { "0.00" },
                    accentColor = FreshStockColors.NavyDark,
                    onClick = {
                        entryModalFocus = PosEntrySource.MASS
                        entryModalOpen = true
                    },
                    modifier = Modifier.weight(0.19f)
                )

                // 5. ADD TO CART Button
                Button(
                    onClick = ::addCurrentSelectionToCart,
                    enabled = canAddSelectionToCart,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(0.26f)
                        .height(56.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            selectedUnpriced -> "SET PRICE"
                            selectedOutOfStock -> "NO STOCK"
                            else -> "ADD TO CART"
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // RIGHT COLUMN (~36% width):
        // 1) Top: RECEIPT ITEMS, SCROLLABLE (with live Total/Subtotal/Change)
        // 2) Middle: [ DISCOUNT ] [ TENDERED ]
        // 3) Bottom: [ VOID ]     [ CHECK OUT ]
        Column(
            modifier = Modifier.weight(0.36f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = ContinuousRoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Receipt Header with Total Pill
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "RECEIPT ITEMS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                            Text(
                                "${cart.size} item(s) • 1 USD = ${selectedCurrency.ratePerUsd} ${selectedCurrency.code}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshStockColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = FreshStockColors.NavyDark,
                            shape = ContinuousRoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${selectedPayment.currencyTag} %.2f".format(Locale.US, totalDisplayCents / 100.0),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = FreshStockColors.BorderLight)

                    // Scrollable Receipt Items
                    LazyColumn(
                        state = receiptListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        if (cart.isEmpty()) {
                            item(key = "empty-receipt") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Select a cut, enter price or mass,\nand tap ADD TO CART",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(cart) { idx, item ->
                                val dispLine = item.displayTotalCents(selectedCurrency.ratePerUsd)
                                val isPieceLine = item.product.baseUom.equals("PIECE", ignoreCase = true)
                                Surface(
                                    color = FreshStockColors.SurfaceMuted,
                                    shape = ContinuousRoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                item.product.name,
                                                fontWeight = FontWeight.SemiBold,
                                                color = FreshStockColors.NavyDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                if (isPieceLine) {
                                                    UomConverter.formatBaseQty(item.baseGrams, "PIECE")
                                                } else {
                                                    "%.2f %s (%.3f kg)".format(
                                                        Locale.US,
                                                        item.inputQtyDisplay,
                                                        item.massUnitCode,
                                                        item.baseGrams / 1000.0
                                                    )
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = FreshStockColors.TextSecondary
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "${selectedCurrency.code} %.2f".format(Locale.US, dispLine / 100.0),
                                                fontWeight = FontWeight.Bold,
                                                color = FreshStockColors.NavyDark
                                            )
                                            IconButton(onClick = { cart.removeAt(idx) }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove Item", tint = FreshStockColors.ErrorRed, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (cartExceedsStock) {
                        Surface(
                            color = FreshStockColors.ErrorSoft,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Cart exceeds available stock on hand. Remove excess items before checkout.",
                                color = FreshStockColors.ErrorRed,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (cart.isNotEmpty()) {
                        HorizontalDivider(color = FreshStockColors.BorderLight)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFE9EFF6))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Sub: ${selectedPayment.currencyTag} %.2f".format(Locale.US, subtotalDisplayCents / 100.0),
                                style = MaterialTheme.typography.labelMedium,
                                color = FreshStockColors.TextSecondary
                            )
                            Text(
                                if (selectedPayment.methodCode == "CASH") {
                                    "Change: ${selectedPayment.currencyTag} %.2f".format(Locale.US, cashChangeCents / 100.0)
                                } else {
                                    selectedPayment.chipLabel
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.GreenPrimary
                            )
                        }
                    }
                }
            }

            // RIGHT MIDDLE ROW: [ DISCOUNT ] [ TENDERED ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = discountDisplayInput,
                    onValueChange = { discountDisplayInput = it },
                    label = { Text("Discount (${selectedPayment.currencyTag})", maxLines = 1, softWrap = false) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = ContinuousRoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                )

                if (selectedPayment.methodCode == "CASH") {
                    OutlinedTextField(
                        value = cashTenderedInput,
                        onValueChange = {
                            cashTenderedInput = it
                            userEditedTendered = true
                        },
                        label = { Text("Tendered (${selectedPayment.currencyTag})", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = ContinuousRoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Surface(
                        color = Color.White,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("Method", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                            Text(selectedPayment.methodLabel, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark, maxLines = 1)
                        }
                    }
                }
            }

            // RIGHT BOTTOM ROW: [ VOID ] [ CHECK OUT ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        cart.clear()
                        discountDisplayInput = "0.00"
                        userEditedTendered = false
                    },
                    enabled = cart.isNotEmpty() || discountDisplayCents > 0L || userEditedTendered,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (cart.isNotEmpty()) FreshStockColors.ErrorRed else FreshStockColors.BorderLight
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (cart.isNotEmpty()) FreshStockColors.ErrorSoft else Color.White,
                        contentColor = FreshStockColors.ErrorRed
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("VOID", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = {
                        onCheckout(
                            cart.toList(),
                            selectedPayment.methodCode,
                            selectedCurrency.code,
                            selectedCurrency.ratePerUsd,
                            if (selectedPayment.methodCode == "CASH") cashTenderedCents else null,
                            discountDisplayCents
                        ) {
                            cart.clear()
                            discountDisplayInput = "0.00"
                            userEditedTendered = false
                        }
                    },
                    enabled = canDirectCheckout,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                ) {
                    Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CHECK OUT", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }

    val modalProduct = selectedProduct
    if (entryModalOpen && modalProduct != null) {
        PosProductEntryModal(
            product = modalProduct,
            selectedCurrency = selectedCurrency,
            currencyTag = selectedPayment.currencyTag,
            paymentLabel = selectedPayment.chipLabel,
            selectedMassUnit = selectedMassUnit,
            availableUnits = availableUnitsForSelected,
            remainingBaseGrams = selectedRemainingGrams,
            massInput = massInput,
            priceInput = priceInput,
            initialFocus = entryModalFocus,
            selectedUnpriced = selectedUnpriced,
            selectedOutOfStock = selectedOutOfStock,
            selectionExceedsStock = selectionExceedsStock,
            canAddToCart = canAddSelectionToCart,
            onSelectUnit = { selectedMassUnit = it },
            onPriceChange = { raw ->
                priceInput = raw
                lastEditedSource = PosEntrySource.PRICE
                recalculateMassFromPrice(raw, modalProduct, selectedMassUnit, selectedCurrency)
            },
            onMassChange = { raw ->
                massInput = raw
                lastEditedSource = PosEntrySource.MASS
                recalculatePriceFromMass(raw, modalProduct, selectedMassUnit, selectedCurrency)
            },
            onAddToCart = {
                addCurrentSelectionToCart()
                entryModalOpen = false
            },
            onDismiss = { entryModalOpen = false }
        )
    }
}

@Composable
private fun PosDisplayValueBox(
    label: String,
    value: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shape = ContinuousRoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .height(56.dp)
            .clip(ContinuousRoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = FreshStockColors.NavyDark,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PosProductEntryModal(
    product: ProductEntity,
    selectedCurrency: CurrencyEntity,
    currencyTag: String,
    paymentLabel: String,
    selectedMassUnit: MassUnitEntity,
    availableUnits: List<MassUnitEntity>,
    remainingBaseGrams: Long,
    massInput: String,
    priceInput: String,
    initialFocus: PosEntrySource,
    selectedUnpriced: Boolean,
    selectedOutOfStock: Boolean,
    selectionExceedsStock: Boolean,
    canAddToCart: Boolean,
    onSelectUnit: (MassUnitEntity) -> Unit,
    onPriceChange: (String) -> Unit,
    onMassChange: (String) -> Unit,
    onAddToCart: () -> Unit,
    onDismiss: () -> Unit
) {
    val isPiece = product.baseUom.equals("PIECE", ignoreCase = true)
    val unitCode = if (isPiece || selectedMassUnit.code.equals("PIECE", true)) "PCS" else selectedMassUnit.code
    val displayUnitPriceCents = CurrencyConverter.toDisplayCents(product.sellPriceCents, selectedCurrency.ratePerUsd)
    val remainingInUnit = MassUnitConverter.fromBaseGrams(remainingBaseGrams, selectedMassUnit.gramsPerUnit)

    val priceFocusRequester = remember { FocusRequester() }
    val massFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(product.id, initialFocus) {
        if (initialFocus == PosEntrySource.PRICE) {
            priceFocusRequester.requestFocus()
        } else {
            massFocusRequester.requestFocus()
        }
    }

    // Positioned at TopCenter in a separate Dialog window so landscape soft keyboards never cover the inputs.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(top = 18.dp, start = 24.dp, end = 24.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Card(
                shape = ContinuousRoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.5.dp, FreshStockColors.NavyDark.copy(alpha = 0.25f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                modifier = Modifier
                    .widthIn(min = 420.dp, max = 580.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = product.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectedUnpriced) {
                                    "Unpriced (Set price in Stock) • $paymentLabel"
                                } else {
                                    "${selectedCurrency.code} %.2f / ${product.baseUom} • Avail: %.2f $unitCode • $paymentLabel"
                                        .format(Locale.US, displayUnitPriceCents / 100.0, remainingInUnit)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selectedUnpriced || selectedOutOfStock || selectionExceedsStock) {
                                    FreshStockColors.ErrorRed
                                } else {
                                    FreshStockColors.GreenPrimary
                                },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Keep and close", tint = FreshStockColors.NavyDark)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = priceInput,
                            onValueChange = onPriceChange,
                            label = { Text("Price ($currencyTag)", maxLines = 1, softWrap = false) },
                            trailingIcon = {
                                if (priceInput.isNotEmpty()) {
                                    IconButton(onClick = { onPriceChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear price", modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            shape = ContinuousRoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FreshStockColors.GreenPrimary,
                                unfocusedBorderColor = FreshStockColors.NavyMuted
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(priceFocusRequester)
                        )

                        OutlinedTextField(
                            value = massInput,
                            onValueChange = onMassChange,
                            label = {
                                Text(
                                    if (isPiece) "Qty (PCS)" else "Mass (${selectedMassUnit.code})",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            trailingIcon = {
                                if (massInput.isNotEmpty()) {
                                    IconButton(onClick = { onMassChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear quantity", modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            shape = ContinuousRoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FreshStockColors.NavyDark,
                                unfocusedBorderColor = FreshStockColors.NavyMuted
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(massFocusRequester)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (availableUnits.size > 1) {
                            availableUnits.forEach { unit ->
                                FilterChip(
                                    selected = unit.code == selectedMassUnit.code,
                                    onClick = { onSelectUnit(unit) },
                                    label = { Text(unit.code, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                        val presetValues = if (isPiece) listOf("1", "2", "5") else listOf("0.50", "1.00", "2.00")
                        val presetSuffix = if (isPiece) "pc" else selectedMassUnit.code.lowercase()
                        presetValues.forEach { preset ->
                            FilterChip(
                                selected = massInput == preset,
                                onClick = { onMassChange(preset) },
                                label = { Text("$preset $presetSuffix", maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    if (selectedUnpriced || selectedOutOfStock || selectionExceedsStock) {
                        Surface(
                            color = FreshStockColors.ErrorSoft,
                            shape = ContinuousRoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = when {
                                    selectedUnpriced -> "Set this product's selling price in Stock before adding to cart."
                                    selectedOutOfStock -> "No stock on hand (%.2f $unitCode). Receive stock first."
                                        .format(Locale.US, remainingInUnit)
                                    else -> "Requested quantity exceeds remaining available stock (%.2f $unitCode)."
                                        .format(Locale.US, remainingInUnit)
                                },
                                color = FreshStockColors.ErrorRed,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Keep & Close", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onAddToCart,
                            enabled = canAddToCart,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add to Cart", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
