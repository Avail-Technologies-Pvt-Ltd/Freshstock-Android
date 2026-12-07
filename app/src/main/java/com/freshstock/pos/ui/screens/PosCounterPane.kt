package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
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
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

    val stockMap = remember(valuations) { valuations.associateBy { it.productId } }
    val filteredProducts = remember(products, searchQuery, selectedCategoryId) {
        products.filter { p ->
            val catMatch = selectedCategoryId == null || p.categoryId == selectedCategoryId
            val qMatch = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                (p.barcode?.contains(searchQuery, ignoreCase = true) == true)
            catMatch && qMatch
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

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // LEFT / CENTER POS FLOW:
        // 1) Top: Product Search & Category Filters
        // 2) Middle: Scrollable 3-Column Product Grid
        // 3) Bottom Dock: Payment + Unit + Mass + Price + Add to Cart
        Column(
            modifier = Modifier.weight(0.64f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. TOP CARD: Product Search + Category Filters
            Card(
                shape = ContinuousRoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = FreshStockColors.NavyDark) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = FreshStockColors.TextSecondary)
                                }
                            }
                        },
                        placeholder = { Text("PRODUCT SEARCH (Name, SKU or Barcode)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null },
                            label = { Text("All Cuts", maxLines = 1, softWrap = false) }
                        )
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.name, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }

            // 2. MIDDLE: Scrollable 3-Column Product Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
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
                        shape = ContinuousRoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                isSelected && (isOutOfStock || isUnpriced) -> Color(0xFFFEF2F2)
                                isSelected -> Color(0xFFF0FDF4)
                                isOutOfStock || isUnpriced -> FreshStockColors.SurfaceMuted
                                else -> FreshStockColors.GlassSurface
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
                            .clip(ContinuousRoundedCornerShape(16.dp))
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
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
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
                                style = if (isUnpriced) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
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
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. BOTTOM DOCK: [Payment] [Unit] [Mass] [Price] + Selected Status + [ADD TO CART]
            Card(
                shape = ContinuousRoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                    selectedOutOfStock -> "${selectedProduct?.name} has 0.00 $unitLabel on hand. Receive stock before selling so FIFO profit stays accurate."
                                    else -> "Cannot add more ${selectedProduct?.name}: only %.2f %s remaining in stock after items already in cart."
                                        .format(Locale.US, remainingInUnit, unitLabel)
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Combined [Currency, Payment Method] Dropdown
                        Box(modifier = Modifier.weight(0.28f)) {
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
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            "PAYMENT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FreshStockColors.NavyMuted
                                        )
                                        Text(
                                            selectedPayment.chipLabel,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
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

                        // 2. Mass Unit Dropdown (KGS)
                        Box(modifier = Modifier.weight(0.20f)) {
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
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            if (selectedIsPiece) "SELL UNIT" else "MASS UNIT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FreshStockColors.NavyMuted
                                        )
                                        Text(
                                            if (selectedMassUnit.code == "PIECE") "PCS" else selectedMassUnit.code,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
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

                        // 3. Mass / Quantity Input Box
                        OutlinedTextField(
                            value = massInput,
                            onValueChange = { raw ->
                                massInput = raw
                                lastEditedSource = PosEntrySource.MASS
                                recalculatePriceFromMass(raw, selectedProduct, selectedMassUnit, selectedCurrency)
                            },
                            label = {
                                Text(
                                    if (selectedIsPiece) "Qty (PCS)" else "Mass (${selectedMassUnit.code})",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = ContinuousRoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FreshStockColors.NavyDark,
                                unfocusedBorderColor = FreshStockColors.NavyMuted,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier.weight(0.26f)
                        )

                        // 4. Selling Price Input Box (prefilled from cut price / bidirectionally synced)
                        OutlinedTextField(
                            value = priceInput,
                            onValueChange = { raw ->
                                priceInput = raw
                                lastEditedSource = PosEntrySource.PRICE
                                recalculateMassFromPrice(raw, selectedProduct, selectedMassUnit, selectedCurrency)
                            },
                            label = { Text("Price (${selectedPayment.currencyTag})", maxLines = 1, softWrap = false) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = ContinuousRoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FreshStockColors.GreenPrimary,
                                unfocusedBorderColor = FreshStockColors.NavyMuted,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier.weight(0.26f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(0.62f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            selectedProduct?.let { prod ->
                                val isPieceProd = prod.baseUom.equals("PIECE", ignoreCase = true)
                                val dispUnitCents = CurrencyConverter.toDisplayCents(prod.sellPriceCents, selectedCurrency.ratePerUsd)
                                val unitForAvail = if (isPieceProd) pieceUnit else selectedMassUnit
                                val availInUnit = MassUnitConverter.fromBaseGrams(selectedRemainingGrams, unitForAvail.gramsPerUnit)
                                val availCode = if (isPieceProd) "PCS" else unitForAvail.code
                                Surface(
                                    color = if (selectedUnpriced || selectedOutOfStock || selectionExceedsStock) FreshStockColors.ErrorSoft else FreshStockColors.GreenSoft,
                                    shape = ContinuousRoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${prod.name}: ${selectedCurrency.code} %.2f/${prod.baseUom} (%.2f $availCode avail)".format(
                                            Locale.US,
                                            dispUnitCents / 100.0,
                                            availInUnit
                                        ),
                                        color = if (selectedUnpriced || selectedOutOfStock || selectionExceedsStock) FreshStockColors.ErrorRed else FreshStockColors.GreenOnSoft,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            val presetValues = if (selectedIsPiece) listOf("1", "2", "5") else listOf("0.50", "1.00", "2.00")
                            val presetLabelSuffix = if (selectedIsPiece) "pc" else selectedMassUnit.code.lowercase()
                            presetValues.forEach { preset ->
                                FilterChip(
                                    selected = massInput == preset && lastEditedSource == PosEntrySource.MASS,
                                    onClick = {
                                        massInput = preset
                                        lastEditedSource = PosEntrySource.MASS
                                        recalculatePriceFromMass(preset, selectedProduct, selectedMassUnit, selectedCurrency)
                                    },
                                    label = { Text("$preset $presetLabelSuffix", maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        Button(
                            onClick = ::addCurrentSelectionToCart,
                            enabled = canAddSelectionToCart,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            modifier = Modifier
                                .weight(0.38f)
                                .height(54.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    selectedUnpriced -> "SET PRICE IN STOCK"
                                    selectedOutOfStock -> "OUT OF STOCK"
                                    else -> "ADD TO CART"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // RIGHT WIREFRAME AREA: [ RECEIPT AREA ] + [ TOTAL ] [ CHECK OUT ] (~36% width)
        Column(
            modifier = Modifier.weight(0.36f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = ContinuousRoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Receipt Header
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "RECEIPT AREA",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                            Text(
                                "${cart.size} sale item(s) • Rate 1 USD = ${selectedCurrency.ratePerUsd} ${selectedCurrency.code}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        if (cart.isNotEmpty()) {
                            IconButton(onClick = { cart.clear() }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear Receipt", tint = FreshStockColors.ErrorRed)
                            }
                        }
                    }

                    HorizontalDivider(color = FreshStockColors.BorderLight)

                    // Scrollable Items ONLY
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
                                        "Select a cut, type price or qty,\nand tap ADD TO CART",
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

                    // Pinned Bottom Controls (Stuck at bottom with distinct tinted background)
                    Surface(
                        color = Color(0xFFE9EFF6),
                        shape = ContinuousRoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (cartExceedsStock) {
                                Surface(
                                    color = FreshStockColors.ErrorSoft,
                                    shape = ContinuousRoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "One or more cart items exceed available stock on hand. Remove excess items before checkout.",
                                        color = FreshStockColors.ErrorRed,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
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

                            if (selectedPayment.methodCode == "CASH" && cart.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Subtotal: ${selectedPayment.currencyTag} %.2f".format(Locale.US, subtotalDisplayCents / 100.0),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FreshStockColors.TextSecondary
                                    )
                                    Text(
                                        "Change: ${selectedPayment.currencyTag} %.2f".format(Locale.US, cashChangeCents / 100.0),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = FreshStockColors.GreenPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // BOTTOM WIREFRAME ROW: [ TOTAL ] [ DIRECT CHECK OUT ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = FreshStockColors.NavyDark,
                    shape = ContinuousRoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.52f)
                        .height(58.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "TOTAL • ${selectedPayment.chipLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshStockColors.NavyMuted,
                            maxLines = 1
                        )
                        Text(
                            text = "${selectedPayment.currencyTag} %.2f".format(Locale.US, totalDisplayCents / 100.0),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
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
                    shape = ContinuousRoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(0.48f)
                        .height(58.dp)
                ) {
                    Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CHECK OUT", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
