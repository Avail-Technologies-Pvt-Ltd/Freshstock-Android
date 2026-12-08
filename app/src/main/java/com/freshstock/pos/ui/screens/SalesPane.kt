package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.dao.SaleItemWithHeaderRow
import com.freshstock.pos.domain.fifo.CurrencyConverter
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Displays every individual Sale item inside Transactions
 * (e.g. a transaction with 3 kg Super Beef and 2 kg Chicken displays 2 Sales).
 */
@Composable
fun SalesPane(
    permissions: RolePermissions,
    saleItems: List<SaleItemWithHeaderRow>,
    baseCurrencyCode: String
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val filtered = remember(saleItems, searchQuery, statusFilter) {
        saleItems.filter { row ->
            val stOk = statusFilter == "ALL" || row.saleStatus.equals(statusFilter, ignoreCase = true)
            val qOk = searchQuery.isBlank() ||
                row.productName.contains(searchQuery, ignoreCase = true) ||
                row.receiptNumber.contains(searchQuery, ignoreCase = true)
            stOk && qOk
        }
    }

    val completedItems = remember(filtered) { filtered.filter { it.saleStatus == "COMPLETED" } }
    val voidedItems = remember(filtered) { filtered.filter { it.saleStatus == "VOIDED" } }
    val totalMassKg = remember(completedItems) { completedItems.sumOf { it.baseQtySold } / 1000.0 }
    val totalUsdCents = remember(completedItems) { completedItems.sumOf { it.lineTotalCents } }
    val voidedUsdCents = remember(voidedItems) { voidedItems.sumOf { it.lineTotalCents } }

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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SalesStatPill("Individual Item Sales", "${completedItems.size}", FreshStockColors.NavyDark, Modifier.weight(1f))
                SalesStatPill("Total Mass Sold", "%.3f kg".format(Locale.US, totalMassKg), FreshStockColors.GreenTeal, Modifier.weight(1f))
                SalesStatPill("Item Revenue ($baseCurrencyCode)", "$baseCurrencyCode %.2f".format(Locale.US, totalUsdCents / 100.0), FreshStockColors.GreenPrimary, Modifier.weight(1f))
                SalesStatPill(
                    "Voided Item Sales",
                    "${voidedItems.size} ($baseCurrencyCode ${"%.2f".format(Locale.US, voidedUsdCents / 100.0)})",
                    if (voidedItems.isNotEmpty()) FreshStockColors.ErrorRed else FreshStockColors.TextSecondary,
                    Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search sold product or transaction #...") },
                    singleLine = true,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                listOf("ALL" to "All Sales", "COMPLETED" to "Completed", "VOIDED" to "Voided").forEach { (code, label) ->
                    FilterChip(
                        selected = statusFilter == code,
                        onClick = { statusFilter = code },
                        label = { Text(label, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { item ->
                val dispLineCents = CurrencyConverter.toDisplayCents(item.lineTotalCents, item.exchangeRate)
                val marginUsd = item.lineTotalCents - item.fifoCostCents

                Card(
                    shape = ContinuousRoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item.productName, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                Surface(color = FreshStockColors.SurfaceMuted, shape = ContinuousRoundedCornerShape(6.dp)) {
                                    Text(
                                        "Tx: ${item.receiptNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.NavyDark,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    color = if (item.saleStatus == "VOIDED") FreshStockColors.ErrorSoft else FreshStockColors.GreenSoft,
                                    shape = ContinuousRoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        item.saleStatus,
                                        color = if (item.saleStatus == "VOIDED") FreshStockColors.ErrorRed else FreshStockColors.GreenOnSoft,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "${"%.2f".format(Locale.US, item.inputQtyMilli / 1000.0)} ${item.inputUomCode} (Base: ${"%.3f".format(Locale.US, item.baseQtySold / 1000.0)} kg) • ${fmt.format(Date(item.soldAt))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${item.currencyCode} %.2f".format(Locale.US, dispLineCents / 100.0),
                                fontWeight = FontWeight.Bold,
                                color = if (item.saleStatus == "VOIDED") FreshStockColors.ErrorRed else FreshStockColors.NavyDark
                            )
                            if (item.currencyCode != baseCurrencyCode) {
                                Text(
                                    "$baseCurrencyCode %.2f".format(Locale.US, item.lineTotalCents / 100.0),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshStockColors.TextSecondary
                                )
                            }
                            if (permissions.canSeeProfitAndCost && item.saleStatus == "COMPLETED") {
                                Text(
                                    "COGS: $baseCurrencyCode %.2f | Margin: $baseCurrencyCode %.2f".format(
                                        Locale.US,
                                        item.fifoCostCents / 100.0,
                                        marginUsd / 100.0
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshStockColors.GreenPrimary
                                )
                            }
                        }
                    }
                }
            }
    }
}

@Composable
private fun SalesStatPill(label: String, value: String, accent: androidx.compose.ui.graphics.Color, modifier: Modifier) {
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
