package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.dao.PaymentBreakdownRow
import com.freshstock.pos.data.local.dao.ProductSalesReportRow
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.dao.SaleItemWithHeaderRow
import com.freshstock.pos.data.local.dao.SalesKpiSummaryRow
import com.freshstock.pos.data.local.dao.ShrinkageLossSummaryRow
import com.freshstock.pos.data.local.entity.AlertDismissalEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.SaleEntity
import com.freshstock.pos.domain.fifo.MeatProfitCalculator
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.domain.subscription.SubscriptionSnapshot
import com.freshstock.pos.domain.subscription.SubscriptionStatus
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.components.AlertsChartTableCard
import com.freshstock.pos.ui.components.FreshAlertItem
import com.freshstock.pos.ui.components.buildFreshAlerts
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardPane(
    operatorName: String,
    companyName: String = "FreshStock POS",
    branchName: String = "Main Branch",
    permissions: RolePermissions,
    currencyCode: String,
    subscriptionSnapshot: SubscriptionSnapshot,
    kpi: SalesKpiSummaryRow,
    shrinkageSummary: ShrinkageLossSummaryRow = ShrinkageLossSummaryRow(0L, 0L, 0L, 0L),
    customerReturnsCents: Long = 0L,
    valuations: List<ProductStockValuationRow>,
    products: List<ProductEntity>,
    batches: List<InventoryBatchEntity>,
    dismissedAlerts: List<AlertDismissalEntity> = emptyList(),
    expiryWarningDays: Int = 7,
    paymentBreakdown: List<PaymentBreakdownRow>,
    productSales: List<ProductSalesReportRow>,
    recentSales: List<SaleEntity>,
    saleItems: List<SaleItemWithHeaderRow>,
    onOpenPos: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenStock: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenSubscriptionSettings: () -> Unit = {},
    onDismissAlert: (FreshAlertItem) -> Unit = {},
    onRestoreDismissedAlerts: () -> Unit = {}
) {
    val valuationMap = remember(valuations) { valuations.associateBy { it.productId } }
    val dismissedKeys = remember(dismissedAlerts) { dismissedAlerts.map { it.alertKey }.toSet() }
    val activeAlerts = remember(products, valuations, batches, expiryWarningDays, dismissedKeys) {
        buildFreshAlerts(
            products = products,
            valuations = valuations,
            batches = batches,
            expiryWarningDays = expiryWarningDays,
            dismissedKeys = dismissedKeys
        )
    }
    val lowStockProducts = remember(products, valuationMap) {
        products.filter { prod ->
            val onHand = valuationMap[prod.id]?.qtyOnHandMilli ?: 0L
            prod.lowStockBaseQty > 0L && onHand <= prod.lowStockBaseQty
        }
    }
    val activeBatchCount = remember(batches) { batches.count { it.status == "ACTIVE" && it.remainingBaseQty > 0L } }
    val totalStockCost = remember(valuations) { valuations.sumOf { it.stockCostValueCents } }
    val shrinkageCents = shrinkageSummary.netShrinkageCostCents
    val netProfitCents = MeatProfitCalculator.netMeatProfitCents(
        netSalesCents = kpi.netSalesCents,
        batchCostCents = kpi.fifoCogsCents,
        shrinkageLossCents = shrinkageCents,
        customerReturnsCents = customerReturnsCents
    )
    val netMarginPct = MeatProfitCalculator.marginPercent(netProfitCents, kpi.netSalesCents)

    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(scrollState)
            .verticalScroll(scrollState)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Welcome Header Banner + Quick Navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Welcome back, $operatorName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FreshStockColors.GreenPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Dashboard Overview",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = FreshStockColors.NavyDark
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenInvoices, shape = ContinuousRoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Receipt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Invoice", maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = onOpenStock, shape = ContinuousRoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stock (${lowStockProducts.size})", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onOpenPos,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    shape = ContinuousRoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open POS", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }

        // Subscription Status Strip
        val expDateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
        val (subCardBg, subCardFg, subCardMsg) = when (subscriptionSnapshot.status) {
            SubscriptionStatus.ACTIVE -> Triple(
                FreshStockColors.GreenSoft,
                FreshStockColors.GreenPrimary,
                "Subscription Active • Expires ${expDateFmt.format(Date(subscriptionSnapshot.expiresAtMs))} (${subscriptionSnapshot.daysRemaining} day(s) left)"
            )
            SubscriptionStatus.GRACE -> Triple(
                FreshStockColors.WarningSoft,
                FreshStockColors.WarningAmber,
                "Subscription Expired - 1-Month Grace Period Active • ${subscriptionSnapshot.graceDaysRemaining} day(s) before Read-Only (Grace ends ${expDateFmt.format(Date(subscriptionSnapshot.graceEndsAtMs))})"
            )
            SubscriptionStatus.READ_ONLY -> Triple(
                FreshStockColors.ErrorSoft,
                FreshStockColors.ErrorRed,
                "Read-Only Mode - Subscription & 1-month grace window ended on ${expDateFmt.format(Date(subscriptionSnapshot.graceEndsAtMs))}. Ping Portal or activate a token key."
            )
        }
        Surface(
            color = subCardBg,
            shape = ContinuousRoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, subCardFg.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subCardMsg,
                    color = FreshStockColors.NavyDark,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                )
                OutlinedButton(onClick = onOpenSubscriptionSettings) {
                    Text(if (subscriptionSnapshot.status == SubscriptionStatus.ACTIVE) "License Details" else "Renew / Sync")
                }
            }
        }

        // Top 4 KPI Frosted Cards
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DashKpiCard(
                label = "TODAY'S NET SALES",
                value = "$currencyCode %.2f".format(Locale.US, kpi.netSalesCents / 100.0),
                sub = "${kpi.completedCount} tx • ${saleItems.size} item sales",
                accent = FreshStockColors.NavyDark,
                modifier = Modifier.weight(1f)
            )
            DashKpiCard(
                label = if (permissions.canSeeProfitAndCost) "NET MEAT PROFIT" else "ACTIVE BATCHES",
                value = if (permissions.canSeeProfitAndCost) {
                    "$currencyCode %.2f".format(Locale.US, netProfitCents / 100.0)
                } else {
                    "$activeBatchCount"
                },
                sub = if (permissions.canSeeProfitAndCost) {
                    "%.1f%% net • Shrink: $currencyCode %.2f".format(Locale.US, netMarginPct, shrinkageCents / 100.0)
                } else {
                    "Active meat batches in stock"
                },
                accent = if (permissions.canSeeProfitAndCost && netProfitCents < 0L) FreshStockColors.ErrorRed else FreshStockColors.GreenPrimary,
                modifier = Modifier.weight(1f)
            )
            DashKpiCard(
                label = if (permissions.canSeeProfitAndCost) "STOCK VALUE (COST)" else "ACTIVE CUTS",
                value = if (permissions.canSeeProfitAndCost) {
                    "$currencyCode %.2f".format(Locale.US, totalStockCost / 100.0)
                } else {
                    "${products.size}"
                },
                sub = "$activeBatchCount active batches on hand",
                accent = FreshStockColors.GreenTeal,
                modifier = Modifier.weight(1f)
            )
            DashKpiCard(
                label = "EXPIRY & STOCK ALERTS",
                value = "${activeAlerts.size}",
                sub = if (activeAlerts.isEmpty()) "All cuts & batches healthy" else "${lowStockProducts.size} low stock | ${activeAlerts.count { it.kind.name == "EXPIRY" }} expiring",
                accent = if (activeAlerts.isEmpty()) FreshStockColors.GreenPrimary else FreshStockColors.WarningAmber,
                modifier = Modifier.weight(1f)
            )
        }

        // Expiry & Stock Alerts Chart-Like Table with Delete & WhatsApp Forwarding
        AlertsChartTableCard(
            companyName = companyName,
            branchName = branchName,
            alerts = activeAlerts,
            dismissedCount = dismissedAlerts.size,
            expiryWarningDays = expiryWarningDays,
            onDismissAlert = onDismissAlert,
            onRestoreDismissed = onRestoreDismissedAlerts
        )

        // Main 2-Column CoachPro Body (no nested LazyColumns - whole Dashboard scrolls smoothly)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left: Product Standings & Low Stock Watchlist
            Card(
                shape = ContinuousRoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.weight(0.56f)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Product Stock & Top Cuts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                    HorizontalDivider(color = FreshStockColors.BorderLight)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        valuations.forEach { row ->
                            val soldRow = productSales.firstOrNull { it.productId == row.productId }
                            val prod = products.firstOrNull { it.id == row.productId }
                            val isLow = prod != null && prod.lowStockBaseQty > 0L && row.qtyOnHandMilli <= prod.lowStockBaseQty

                            Surface(
                                color = if (isLow) FreshStockColors.WarningSoft.copy(alpha = 0.55f) else FreshStockColors.SurfaceMuted,
                                shape = ContinuousRoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(row.productName, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                            if (isLow) {
                                                Icon(
                                                    Icons.Rounded.WarningAmber,
                                                    contentDescription = "Low Stock",
                                                    tint = FreshStockColors.WarningAmber,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            "On hand: ${UomConverter.formatBaseQty(row.qtyOnHandMilli, row.baseUom)} (${row.activeBatchCount} batches)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FreshStockColors.TextSecondary
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (soldRow != null) {
                                                "$currencyCode %.2f sold".format(Locale.US, soldRow.totalSalesCents / 100.0)
                                            } else {
                                                "$currencyCode %.2f/${row.baseUom}".format(Locale.US, row.sellPriceCents / 100.0)
                                            },
                                            fontWeight = FontWeight.Bold,
                                            color = FreshStockColors.GreenPrimary
                                        )
                                        if (permissions.canSeeProfitAndCost) {
                                            val rowSub = if (soldRow != null) {
                                                val rowProfit = soldRow.totalSalesCents - soldRow.totalFifoCostCents
                                                val rowMargin = MeatProfitCalculator.marginPercent(rowProfit, soldRow.totalSalesCents)
                                                "Profit: $currencyCode %.2f (%.0f%%) • Stock: $currencyCode %.2f".format(
                                                    Locale.US,
                                                    rowProfit / 100.0,
                                                    rowMargin,
                                                    row.stockCostValueCents / 100.0
                                                )
                                            } else {
                                                "Cost val: $currencyCode %.2f".format(Locale.US, row.stockCostValueCents / 100.0)
                                            }
                                            Text(
                                                rowSub,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FreshStockColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right: Payment Mix + Recent Transactions + Gradient Sync Banner
            Column(
                modifier = Modifier.weight(0.44f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    shape = ContinuousRoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Recent Transactions & Tender Mix",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        if (paymentBreakdown.isNotEmpty()) {
                            val totalPay = paymentBreakdown.sumOf { it.totalCents }.coerceAtLeast(1L)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(ContinuousRoundedCornerShape(999.dp))
                                    .background(FreshStockColors.BorderLight)
                            ) {
                                paymentBreakdown.forEach { p ->
                                    val frac = (p.totalCents.toFloat() / totalPay.toFloat()).coerceIn(0.05f, 1f)
                                    val barColor = when (p.method) {
                                        "CASH" -> FreshStockColors.GreenPrimary
                                        "MOBILE_MONEY" -> FreshStockColors.GreenTeal
                                        else -> FreshStockColors.NavyDark
                                    }
                                    Box(modifier = Modifier.weight(frac).height(10.dp).background(barColor))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                paymentBreakdown.forEach { p ->
                                    Text(
                                        "${p.method}: $currencyCode %.2f".format(Locale.US, p.totalCents / 100.0),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.TextSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = FreshStockColors.BorderLight)
                        val fmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
                        if (recentSales.isEmpty()) {
                            Text("No transactions recorded yet today.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                recentSales.take(8).forEach { tx ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(tx.receiptNumber, fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                                            Text("${fmt.format(Date(tx.soldAt))} • ${tx.status}", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                                        }
                                        Text(
                                            "${tx.currencyCode} %.2f".format(Locale.US, tx.displayTotalCents / 100.0),
                                            fontWeight = FontWeight.Bold,
                                            color = if (tx.status == "VOIDED") FreshStockColors.ErrorRed else FreshStockColors.GreenPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Gradient Action Card (CoachPro bottom-right card inspiration)
                Surface(
                    shape = ContinuousRoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .background(Brush.horizontalGradient(listOf(FreshStockColors.NavyDark, FreshStockColors.GreenTeal)))
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                "OFFLINE-FIRST TERMINAL SYNC",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Sync Daily Summaries & Stock Values",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = onSyncNow,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = FreshStockColors.NavyDark),
                            shape = ContinuousRoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashKpiCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary, maxLines = 1, softWrap = false)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, softWrap = false)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary, maxLines = 1)
        }
    }
}
