package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.dao.CashierPerformanceRow
import com.freshstock.pos.data.local.dao.CategoryBreakdownRow
import com.freshstock.pos.data.local.dao.PaymentBreakdownRow
import com.freshstock.pos.data.local.dao.ProductSalesReportRow
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.dao.SalesKpiSummaryRow
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.SalesTrendBucketUi
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.theme.FreshStockColors
import java.util.Locale
import kotlin.math.max

private enum class ReportSubTab(val title: String) {
    OVERVIEW("Overview & Graphs"),
    TOP_PERFORMERS("Top Performers"),
    STOCK_VALUATION("Stock Valuation Graph")
}

private enum class PerformerMetric(val label: String, val requiresProfitAccess: Boolean) {
    PROFIT("Profit", true),
    REVENUE("Revenue", false),
    SALES_COUNT("Sales Count", false),
    VOLUME("Volume (Qty)", false),
    MARGIN_PCT("Margin %", true)
}

private val CHART_PALETTE = listOf(
    Color(0xFF15803D), // GreenPrimary
    Color(0xFF0F2544), // NavyDark
    Color(0xFF0E7490), // Teal
    Color(0xFFB45309), // Amber
    Color(0xFF7A1C24), // Burgundy
    Color(0xFF4F46E5)  // Indigo
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfflineReportsPane(
    permissions: RolePermissions,
    reportDaysBack: Int,
    kpi: SalesKpiSummaryRow,
    paymentBreakdown: List<PaymentBreakdownRow>,
    productSales: List<ProductSalesReportRow>,
    categoryBreakdown: List<CategoryBreakdownRow>,
    cashierPerformance: List<CashierPerformanceRow>,
    salesTrend: List<SalesTrendBucketUi>,
    valuations: List<ProductStockValuationRow>,
    currencyCode: String,
    onChangeRange: (Int) -> Unit,
    onSyncNow: () -> Unit
) {
    val availableMetrics = remember(permissions) {
        PerformerMetric.entries.filter { !it.requiresProfitAccess || permissions.canSeeProfitAndCost }
    }
    var activeSubTab by remember { mutableStateOf(ReportSubTab.OVERVIEW) }
    var selectedMetric by remember(availableMetrics) { mutableStateOf(availableMetrics.first()) }
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(listState)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Range selector + Cloud Summary Upload
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = reportDaysBack == 0, onClick = { onChangeRange(0) }, label = { Text("Today", maxLines = 1, softWrap = false) })
                    if (permissions.canSeeProfitAndCost || permissions.canAccessSupplierIntake) {
                        FilterChip(selected = reportDaysBack == 7, onClick = { onChangeRange(7) }, label = { Text("7 Days", maxLines = 1, softWrap = false) })
                        FilterChip(selected = reportDaysBack == 30, onClick = { onChangeRange(30) }, label = { Text("30 Days", maxLines = 1, softWrap = false) })
                        FilterChip(selected = reportDaysBack == 3650, onClick = { onChangeRange(3650) }, label = { Text("All Time", maxLines = 1, softWrap = false) })
                    }
                }
                if (permissions.canSeeProfitAndCost) {
                    Button(
                        onClick = onSyncNow,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                    ) {
                        Text("Upload Summaries & Stock Values", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // KPI Summary Strip
        item {
            val profitCents = kpi.netSalesCents - kpi.fifoCogsCents
            val marginPct = if (kpi.netSalesCents > 0L) (profitCents * 100.0) / kpi.netSalesCents else 0.0
            val avgBasketCents = if (kpi.completedCount > 0) kpi.netSalesCents / kpi.completedCount else 0L
            val totalStockCost = valuations.sumOf { it.stockCostValueCents }
            val totalStockRetail = valuations.sumOf { (it.qtyOnHandMilli * it.sellPriceCents) / 1000L }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportKpiCard("Net Revenue", "$currencyCode %.2f".format(Locale.US, kpi.netSalesCents / 100.0), "${kpi.completedCount} completed", FreshStockColors.NavyDark)
                if (permissions.canSeeProfitAndCost) {
                    ReportKpiCard("Gross Profit", "$currencyCode %.2f".format(Locale.US, profitCents / 100.0), "%.1f%% margin".format(Locale.US, marginPct), FreshStockColors.GreenPrimary)
                    ReportKpiCard("FIFO COGS", "$currencyCode %.2f".format(Locale.US, kpi.fifoCogsCents / 100.0), "Cost of goods sold", FreshStockColors.TextPrimary)
                    ReportKpiCard("Stock Value (Cost)", "$currencyCode %.2f".format(Locale.US, totalStockCost / 100.0), "Retail: $currencyCode %.2f".format(Locale.US, totalStockRetail / 100.0), FreshStockColors.NavyMid)
                }
                ReportKpiCard("Avg Basket", "$currencyCode %.2f".format(Locale.US, avgBasketCents / 100.0), "${kpi.voidedCount} voided", FreshStockColors.GreenTeal)
            }
        }

        // Analytics Sub-Tabs
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportSubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeSubTab == tab,
                        onClick = { activeSubTab = tab },
                        label = { Text(tab.title, maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FreshStockColors.NavyDark,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        when (activeSubTab) {
            ReportSubTab.OVERVIEW -> {
                item {
                    RevenueProfitTrendChartCard(
                        trend = salesTrend,
                        showProfit = permissions.canSeeProfitAndCost,
                        currencyCode = currencyCode
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PaymentDonutChartCard(
                            payments = paymentBreakdown,
                            currencyCode = currencyCode,
                            modifier = Modifier.weight(0.48f)
                        )
                        CategoryPerformanceBarCard(
                            categories = categoryBreakdown,
                            showProfit = permissions.canSeeProfitAndCost,
                            currencyCode = currencyCode,
                            modifier = Modifier.weight(0.52f)
                        )
                    }
                }
            }

            ReportSubTab.TOP_PERFORMERS -> {
                item {
                    Surface(
                        color = FreshStockColors.GlassSurface,
                        shape = ContinuousRoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FlowRow(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Rank By:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark,
                                modifier = Modifier.padding(top = 8.dp, end = 4.dp)
                            )
                            availableMetrics.forEach { m ->
                                FilterChip(
                                    selected = selectedMetric == m,
                                    onClick = { selectedMetric = m },
                                    label = { Text(m.label, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = FreshStockColors.GreenPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }

                item {
                    MostPerformingProductsCard(
                        productSales = productSales,
                        metric = selectedMetric,
                        showProfit = permissions.canSeeProfitAndCost,
                        currencyCode = currencyCode
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MostPerformingCategoriesCard(
                            categories = categoryBreakdown,
                            metric = selectedMetric,
                            showProfit = permissions.canSeeProfitAndCost,
                            currencyCode = currencyCode,
                            modifier = Modifier.weight(0.5f)
                        )
                        MostPerformingStaffCard(
                            staff = cashierPerformance,
                            metric = selectedMetric,
                            showProfit = permissions.canSeeProfitAndCost,
                            currencyCode = currencyCode,
                            modifier = Modifier.weight(0.5f)
                        )
                    }
                }
            }

            ReportSubTab.STOCK_VALUATION -> {
                item {
                    StockValuationComparisonChartCard(
                        valuations = valuations,
                        showCostAndProfit = permissions.canSeeProfitAndCost,
                        currencyCode = currencyCode
                    )
                }
            }
        }
    }
}

@Composable
private fun RevenueProfitTrendChartCard(
    trend: List<SalesTrendBucketUi>,
    showProfit: Boolean,
    currencyCode: String
) {
    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        if (showProfit) "Revenue vs Gross Profit Trend" else "Revenue Trend",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                    Text("Completed checkout performance across the selected window", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChartLegendDot(FreshStockColors.NavyDark, "Revenue")
                    if (showProfit) {
                        ChartLegendDot(FreshStockColors.GreenPrimary, "Gross Profit")
                    }
                }
            }

            val maxVal = remember(trend) {
                (trend.maxOfOrNull { it.revenueCents } ?: 0L).coerceAtLeast(100L).toFloat()
            }

            if (trend.all { it.revenueCents == 0L }) {
                EmptyChartPlaceholder("No completed revenue recorded in this time range.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Peak: $currencyCode %.2f".format(Locale.US, maxVal / 100.0), style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        Text("Total Tx: ${trend.sumOf { it.txCount }}", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .padding(top = 6.dp)
                    ) {
                        val gridColor = Color(0xFFE2E8F0)
                        for (i in 0..3) {
                            val y = size.height * (i / 3f)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        val slotWidth = size.width / trend.size.coerceAtLeast(1)
                        val groupWidth = slotWidth * 0.68f
                        val barWidth = if (showProfit) (groupWidth * 0.44f) else (groupWidth * 0.65f)

                        trend.forEachIndexed { idx, b ->
                            val centerX = slotWidth * idx + slotWidth / 2f
                            val revH = ((b.revenueCents / maxVal) * size.height).coerceIn(0f, size.height)
                            val revLeft = if (showProfit) centerX - barWidth - 3.dp.toPx() else centerX - barWidth / 2f
                            if (revH > 0f) {
                                drawRoundRect(
                                    color = FreshStockColors.NavyDark,
                                    topLeft = Offset(revLeft, size.height - revH),
                                    size = Size(barWidth, revH),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                )
                            }
                            if (showProfit) {
                                val profH = ((b.profitCents.coerceAtLeast(0L) / maxVal) * size.height).coerceIn(0f, size.height)
                                val profLeft = centerX + 3.dp.toPx()
                                if (profH > 0f) {
                                    drawRoundRect(
                                        color = FreshStockColors.GreenPrimary,
                                        topLeft = Offset(profLeft, size.height - profH),
                                        size = Size(barWidth, profH),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        trend.forEach { bucket ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(bucket.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                                Text(
                                    "$currencyCode %.0f".format(Locale.US, bucket.revenueCents / 100.0),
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

@Composable
private fun PaymentDonutChartCard(
    payments: List<PaymentBreakdownRow>,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Payment Mix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
            val total = payments.sumOf { it.totalCents }.coerceAtLeast(1L)
            if (payments.isEmpty() || payments.all { it.totalCents == 0L }) {
                EmptyChartPlaceholder("No payments in this period.")
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(140.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            var startAngle = -90f
                            val strokeW = 24.dp.toPx()
                            payments.forEachIndexed { idx, row ->
                                val sweep = (row.totalCents.toFloat() / total.toFloat()) * 360f
                                drawArc(
                                    color = CHART_PALETTE[idx % CHART_PALETTE.size],
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                                    useCenter = false,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("TOTAL", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                            Text(
                                "$currencyCode %.0f".format(Locale.US, total / 100.0),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        payments.forEachIndexed { idx, row ->
                            val pct = (row.totalCents * 100.0) / total
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(10.dp).background(CHART_PALETTE[idx % CHART_PALETTE.size], CircleShape))
                                    Text(row.method, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    "$currencyCode %.2f (%.0f%%)".format(Locale.US, row.totalCents / 100.0, pct),
                                    style = MaterialTheme.typography.bodySmall,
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

@Composable
private fun CategoryPerformanceBarCard(
    categories: List<CategoryBreakdownRow>,
    showProfit: Boolean,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Category Revenue Share", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
            if (categories.isEmpty()) {
                EmptyChartPlaceholder("No category sales recorded in this range.")
            } else {
                val maxRev = categories.maxOf { it.salesCents }.coerceAtLeast(1L).toFloat()
                val totalRev = categories.sumOf { it.salesCents }.coerceAtLeast(1L).toFloat()
                categories.forEachIndexed { idx, cat ->
                    val ratio = (cat.salesCents / maxRev).coerceIn(0.04f, 1f)
                    val profit = cat.salesCents - cat.fifoCostCents
                    val sharePct = (cat.salesCents / totalRev) * 100f
                    val color = CHART_PALETTE[idx % CHART_PALETTE.size]
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${cat.categoryName} (${UomConverter.formatBaseQty(cat.qtyBaseMilli, cat.baseUom)})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FreshStockColors.NavyDark
                            )
                            Text(
                                if (showProfit) {
                                    "$currencyCode %.2f (Profit %.2f • %.0f%%)".format(Locale.US, cat.salesCents / 100.0, profit / 100.0, sharePct)
                                } else {
                                    "$currencyCode %.2f (%.0f%%)".format(Locale.US, cat.salesCents / 100.0, sharePct)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(ContinuousRoundedCornerShape(999.dp))
                                .background(FreshStockColors.SurfaceMuted)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .fillMaxHeight()
                                    .clip(ContinuousRoundedCornerShape(999.dp))
                                    .background(color)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MostPerformingProductsCard(
    productSales: List<ProductSalesReportRow>,
    metric: PerformerMetric,
    showProfit: Boolean,
    currencyCode: String
) {
    fun scoreFor(r: ProductSalesReportRow): Double = when (metric) {
        PerformerMetric.PROFIT -> (r.totalSalesCents - r.totalFifoCostCents).toDouble()
        PerformerMetric.REVENUE -> r.totalSalesCents.toDouble()
        PerformerMetric.SALES_COUNT -> r.saleCount.toDouble()
        PerformerMetric.VOLUME -> r.totalBaseQty.toDouble()
        PerformerMetric.MARGIN_PCT -> if (r.totalSalesCents > 0L) ((r.totalSalesCents - r.totalFifoCostCents) * 100.0) / r.totalSalesCents else 0.0
    }

    val ranked = remember(productSales, metric) {
        productSales.sortedByDescending { scoreFor(it) }
    }
    val topScore = ranked.maxOfOrNull { max(scoreFor(it), 0.0) }?.coerceAtLeast(1.0) ?: 1.0

    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        "Most Performing Products by ${metric.label}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                    Text("Visual comparison across ${ranked.size} sold cuts (top performer = 100% bar)", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                }
            }

            if (ranked.isEmpty()) {
                EmptyChartPlaceholder("No product performance data recorded in this period.")
            } else {
                ranked.forEachIndexed { idx, row ->
                    val profitCents = row.totalSalesCents - row.totalFifoCostCents
                    val marginPct = if (row.totalSalesCents > 0L) (profitCents * 100.0) / row.totalSalesCents else 0.0
                    val valueScore = max(scoreFor(row), 0.0)
                    val ratio = (valueScore / topScore).toFloat().coerceIn(0.03f, 1f)
                    val primaryText = when (metric) {
                        PerformerMetric.PROFIT -> "$currencyCode %.2f".format(Locale.US, profitCents / 100.0)
                        PerformerMetric.REVENUE -> "$currencyCode %.2f".format(Locale.US, row.totalSalesCents / 100.0)
                        PerformerMetric.SALES_COUNT -> "${row.saleCount} sales"
                        PerformerMetric.VOLUME -> UomConverter.formatBaseQty(row.totalBaseQty, row.baseUom)
                        PerformerMetric.MARGIN_PCT -> "%.1f%%".format(Locale.US, marginPct)
                    }
                    val barColor = if (idx == 0) FreshStockColors.GreenPrimary else if (idx == 1) FreshStockColors.NavyDark else FreshStockColors.GreenTeal

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = if (idx == 0) FreshStockColors.GreenSoft else FreshStockColors.SurfaceMuted,
                                    shape = ContinuousRoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        "#${idx + 1}",
                                        fontWeight = FontWeight.Bold,
                                        color = if (idx == 0) FreshStockColors.GreenOnSoft else FreshStockColors.NavyDark,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Column {
                                    Text(row.productName, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    Text(
                                        buildString {
                                            append("${row.saleCount} sales • ${UomConverter.formatBaseQty(row.totalBaseQty, row.baseUom)}")
                                            append(" • Rev $currencyCode %.2f".format(Locale.US, row.totalSalesCents / 100.0))
                                            if (showProfit) {
                                                append(" • Profit $currencyCode %.2f (%.1f%%)".format(Locale.US, profitCents / 100.0, marginPct))
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                primaryText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .clip(ContinuousRoundedCornerShape(999.dp))
                                .background(FreshStockColors.SurfaceMuted)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .fillMaxHeight()
                                    .clip(ContinuousRoundedCornerShape(999.dp))
                                    .background(barColor)
                            )
                        }
                        if (idx < ranked.lastIndex) {
                            HorizontalDivider(color = FreshStockColors.BorderLight.copy(alpha = 0.5f), modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MostPerformingCategoriesCard(
    categories: List<CategoryBreakdownRow>,
    metric: PerformerMetric,
    showProfit: Boolean,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    fun scoreFor(c: CategoryBreakdownRow): Double = when (metric) {
        PerformerMetric.PROFIT -> (c.salesCents - c.fifoCostCents).toDouble()
        PerformerMetric.REVENUE -> c.salesCents.toDouble()
        PerformerMetric.SALES_COUNT -> c.saleCount.toDouble()
        PerformerMetric.VOLUME -> c.qtyBaseMilli.toDouble()
        PerformerMetric.MARGIN_PCT -> if (c.salesCents > 0L) ((c.salesCents - c.fifoCostCents) * 100.0) / c.salesCents else 0.0
    }
    val ranked = remember(categories, metric) { categories.sortedByDescending { scoreFor(it) } }
    val topScore = ranked.maxOfOrNull { max(scoreFor(it), 0.0) }?.coerceAtLeast(1.0) ?: 1.0

    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Top Categories (${metric.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
            if (ranked.isEmpty()) {
                EmptyChartPlaceholder("No categories sold yet.")
            } else {
                ranked.forEachIndexed { idx, cat ->
                    val profit = cat.salesCents - cat.fifoCostCents
                    val marginPct = if (cat.salesCents > 0L) (profit * 100.0) / cat.salesCents else 0.0
                    val ratio = (max(scoreFor(cat), 0.0) / topScore).toFloat().coerceIn(0.04f, 1f)
                    val headline = when (metric) {
                        PerformerMetric.PROFIT -> "$currencyCode %.2f".format(Locale.US, profit / 100.0)
                        PerformerMetric.REVENUE -> "$currencyCode %.2f".format(Locale.US, cat.salesCents / 100.0)
                        PerformerMetric.SALES_COUNT -> "${cat.saleCount} sales"
                        PerformerMetric.VOLUME -> UomConverter.formatBaseQty(cat.qtyBaseMilli, cat.baseUom)
                        PerformerMetric.MARGIN_PCT -> "%.1f%%".format(Locale.US, marginPct)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("#${idx + 1} ${cat.categoryName}", fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                            Text(headline, fontWeight = FontWeight.Bold, color = FreshStockColors.GreenPrimary)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(ContinuousRoundedCornerShape(999.dp)).background(FreshStockColors.SurfaceMuted)) {
                            Box(modifier = Modifier.fillMaxWidth(ratio).fillMaxHeight().clip(ContinuousRoundedCornerShape(999.dp)).background(CHART_PALETTE[idx % CHART_PALETTE.size]))
                        }
                        if (showProfit) {
                            Text(
                                "Rev $currencyCode %.2f • Profit $currencyCode %.2f • ${cat.saleCount} sales".format(Locale.US, cat.salesCents / 100.0, profit / 100.0),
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

@Composable
private fun MostPerformingStaffCard(
    staff: List<CashierPerformanceRow>,
    metric: PerformerMetric,
    showProfit: Boolean,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    fun scoreFor(s: CashierPerformanceRow): Double = when (metric) {
        PerformerMetric.PROFIT -> (s.totalRevenueCents - s.totalCogsCents).toDouble()
        PerformerMetric.REVENUE, PerformerMetric.VOLUME -> s.totalRevenueCents.toDouble()
        PerformerMetric.SALES_COUNT -> s.txCount.toDouble()
        PerformerMetric.MARGIN_PCT -> if (s.totalRevenueCents > 0L) ((s.totalRevenueCents - s.totalCogsCents) * 100.0) / s.totalRevenueCents else 0.0
    }
    val ranked = remember(staff, metric) { staff.sortedByDescending { scoreFor(it) } }
    val topScore = ranked.maxOfOrNull { max(scoreFor(it), 0.0) }?.coerceAtLeast(1.0) ?: 1.0

    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Top Operators (${metric.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
            if (ranked.isEmpty()) {
                EmptyChartPlaceholder("No operator checkout performance in this range.")
            } else {
                ranked.forEachIndexed { idx, row ->
                    val profit = row.totalRevenueCents - row.totalCogsCents
                    val marginPct = if (row.totalRevenueCents > 0L) (profit * 100.0) / row.totalRevenueCents else 0.0
                    val ratio = (max(scoreFor(row), 0.0) / topScore).toFloat().coerceIn(0.04f, 1f)
                    val headline = when (metric) {
                        PerformerMetric.PROFIT -> "$currencyCode %.2f".format(Locale.US, profit / 100.0)
                        PerformerMetric.SALES_COUNT -> "${row.txCount} checkouts"
                        PerformerMetric.MARGIN_PCT -> "%.1f%%".format(Locale.US, marginPct)
                        else -> "$currencyCode %.2f".format(Locale.US, row.totalRevenueCents / 100.0)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("#${idx + 1} ${row.cashierName}", fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                            Text(headline, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyMid)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(ContinuousRoundedCornerShape(999.dp)).background(FreshStockColors.SurfaceMuted)) {
                            Box(modifier = Modifier.fillMaxWidth(ratio).fillMaxHeight().clip(ContinuousRoundedCornerShape(999.dp)).background(FreshStockColors.NavyDark))
                        }
                        Text(
                            if (showProfit) {
                                "${row.txCount} checkouts • Rev $currencyCode %.2f • Profit $currencyCode %.2f".format(Locale.US, row.totalRevenueCents / 100.0, profit / 100.0)
                            } else {
                                "${row.txCount} checkouts • Rev $currencyCode %.2f".format(Locale.US, row.totalRevenueCents / 100.0)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockValuationComparisonChartCard(
    valuations: List<ProductStockValuationRow>,
    showCostAndProfit: Boolean,
    currencyCode: String
) {
    val activeCuts = remember(valuations) {
        valuations.sortedByDescending { (it.qtyOnHandMilli * it.sellPriceCents) / 1000L }
    }
    val lowCount = valuations.count { it.lowStockBaseQty > 0L && it.qtyOnHandMilli in 1L..it.lowStockBaseQty }
    val outCount = valuations.count { it.qtyOnHandMilli <= 0L }
    val healthyCount = (valuations.size - lowCount - outCount).coerceAtLeast(0)

    Card(
        shape = ContinuousRoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        if (showCostAndProfit) "Inventory Retail Value vs FIFO Cost Graph" else "Stock On-Hand Graph",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                    Text("Per-cut capital tied up in stock vs expected retail return", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                }
                if (showCostAndProfit) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChartLegendDot(FreshStockColors.NavyDark, "FIFO Cost")
                        ChartLegendDot(FreshStockColors.GreenPrimary, "Retail Value")
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill("Healthy SKUs: $healthyCount", FreshStockColors.GreenSoft, FreshStockColors.GreenOnSoft)
                StatusPill("Low Stock: $lowCount", FreshStockColors.WarningSoft, FreshStockColors.WarningAmber)
                StatusPill("Out of Stock: $outCount", FreshStockColors.ErrorSoft, FreshStockColors.ErrorRed)
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            if (activeCuts.isEmpty()) {
                EmptyChartPlaceholder("No active products in catalog.")
            } else {
                val maxRetail = activeCuts.maxOf { (it.qtyOnHandMilli * it.sellPriceCents) / 1000L }.coerceAtLeast(100L).toFloat()
                val maxQty = activeCuts.maxOf { it.qtyOnHandMilli }.coerceAtLeast(1L).toFloat()
                activeCuts.forEach { row ->
                    val retailCents = (row.qtyOnHandMilli * row.sellPriceCents) / 1000L
                    val estMargin = (retailCents - row.stockCostValueCents).coerceAtLeast(0L)
                    val retailRatio = if (showCostAndProfit) (retailCents / maxRetail).coerceIn(0f, 1f) else (row.qtyOnHandMilli / maxQty).coerceIn(0f, 1f)
                    val costRatio = (row.stockCostValueCents / maxRetail).coerceIn(0f, 1f)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${row.productName} (${UomConverter.formatBaseQty(row.qtyOnHandMilli, row.baseUom)})",
                                fontWeight = FontWeight.SemiBold,
                                color = FreshStockColors.NavyDark
                            )
                            Text(
                                if (showCostAndProfit) {
                                    "Cost $currencyCode %.2f • Retail $currencyCode %.2f (+%.2f)".format(
                                        Locale.US,
                                        row.stockCostValueCents / 100.0,
                                        retailCents / 100.0,
                                        estMargin / 100.0
                                    )
                                } else {
                                    "${row.activeBatchCount} batch(es)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .clip(ContinuousRoundedCornerShape(999.dp))
                                .background(FreshStockColors.SurfaceMuted)
                        ) {
                            if (retailRatio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(retailRatio)
                                        .fillMaxHeight()
                                        .clip(ContinuousRoundedCornerShape(999.dp))
                                        .background(FreshStockColors.GreenPrimary.copy(alpha = 0.35f))
                                )
                            }
                            if (showCostAndProfit && costRatio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(costRatio)
                                        .fillMaxHeight()
                                        .clip(ContinuousRoundedCornerShape(999.dp))
                                        .background(FreshStockColors.NavyDark)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportKpiCard(label: String, value: String, subtitle: String, accentColor: Color) {
    Card(
        modifier = Modifier.widthIn(min = 175.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = FreshStockColors.TextSecondary, maxLines = 1, softWrap = false)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accentColor, maxLines = 1, softWrap = false)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatusPill(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = ContinuousRoundedCornerShape(999.dp)) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EmptyChartPlaceholder(message: String) {
    Surface(
        color = FreshStockColors.SurfaceMuted,
        shape = ContinuousRoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = FreshStockColors.TextSecondary,
            modifier = Modifier.padding(16.dp)
        )
    }
}
