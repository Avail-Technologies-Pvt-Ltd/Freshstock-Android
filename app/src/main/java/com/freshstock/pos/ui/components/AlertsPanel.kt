package com.freshstock.pos.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.AlertDismissalEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

enum class AlertKind { EXPIRY, STOCK }
enum class AlertSeverity { CRITICAL, WARNING, NOTICE }

data class FreshAlertItem(
    val key: String,
    val kind: AlertKind,
    val severity: AlertSeverity,
    val title: String,
    val subtitle: String,
    val badgeText: String,
    val gaugeLabel: String,
    val fillFraction: Float
)

fun buildFreshAlerts(
    products: List<ProductEntity>,
    valuations: List<ProductStockValuationRow>,
    batches: List<InventoryBatchEntity>,
    expiryWarningDays: Int,
    dismissedKeys: Set<String>,
    nowMs: Long = System.currentTimeMillis()
): List<FreshAlertItem> {
    val valMap = valuations.associateBy { it.productId }
    val prodMap = products.associateBy { it.id }
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val warnWindowMs = expiryWarningDays.coerceIn(1, 90).toLong() * 86_400_000L

    val expiryAlerts = batches.mapNotNull { b ->
        if (b.status != "ACTIVE" || b.remainingBaseQty <= 0L || b.expiryDate == null) return@mapNotNull null
        val diffMs = b.expiryDate - nowMs
        if (diffMs > warnWindowMs) return@mapNotNull null
        val key = "EXPIRY:${b.id}"
        if (key in dismissedKeys) return@mapNotNull null

        val prod = prodMap[b.productId]
        val uom = prod?.baseUom ?: "KG"
        val daysLeft = ceil(diffMs.toDouble() / 86_400_000.0).toInt()
        val severity = when {
            daysLeft <= 0 -> AlertSeverity.CRITICAL
            daysLeft <= (expiryWarningDays / 3).coerceAtLeast(2) -> AlertSeverity.WARNING
            else -> AlertSeverity.NOTICE
        }
        val ratio = if (daysLeft <= 0) 1f else (1f - (daysLeft.toFloat() / expiryWarningDays.toFloat())).coerceIn(0.15f, 1f)
        val badge = if (daysLeft <= 0) "EXPIRED" else "${daysLeft}d LEFT"
        FreshAlertItem(
            key = key,
            kind = AlertKind.EXPIRY,
            severity = severity,
            title = "${prod?.name ?: b.productId} (${b.batchCode})",
            subtitle = "Rem: ${UomConverter.formatBaseQty(b.remainingBaseQty, uom)} | Exp: ${dayFmt.format(Date(b.expiryDate))}",
            badgeText = badge,
            gaugeLabel = if (daysLeft <= 0) "Past expiry date" else "$daysLeft of ${expiryWarningDays}d window",
            fillFraction = ratio
        )
    }

    val stockAlerts = products.mapNotNull { p ->
        val onHand = valMap[p.id]?.qtyOnHandMilli ?: 0L
        if (p.lowStockBaseQty <= 0L || onHand > p.lowStockBaseQty) return@mapNotNull null
        val key = "STOCK:${p.id}"
        if (key in dismissedKeys) return@mapNotNull null

        val severity = when {
            onHand <= 0L -> AlertSeverity.CRITICAL
            onHand <= (p.lowStockBaseQty / 2L) -> AlertSeverity.WARNING
            else -> AlertSeverity.NOTICE
        }
        val ratio = if (p.lowStockBaseQty > 0L) (onHand.toFloat() / p.lowStockBaseQty.toFloat()).coerceIn(0.05f, 1f) else 0.05f
        FreshAlertItem(
            key = key,
            kind = AlertKind.STOCK,
            severity = severity,
            title = p.name,
            subtitle = "On hand: ${UomConverter.formatBaseQty(onHand, p.baseUom)} | Alert <= ${UomConverter.formatBaseQty(p.lowStockBaseQty, p.baseUom)}",
            badgeText = if (onHand <= 0L) "OUT OF STOCK" else "LOW STOCK",
            gaugeLabel = "${(ratio * 100).toInt()}% of threshold",
            fillFraction = (1f - ratio).coerceIn(0.18f, 1f)
        )
    }

    return (expiryAlerts + stockAlerts).sortedWith(
        compareBy<FreshAlertItem> { it.severity.ordinal }.thenBy { it.kind.ordinal }.thenBy { it.title }
    )
}

fun formatAlertsForWhatsApp(
    companyName: String,
    branchName: String,
    alerts: List<FreshAlertItem>,
    expiryWarningDays: Int
): String {
    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
    val expiry = alerts.filter { it.kind == AlertKind.EXPIRY }
    val stock = alerts.filter { it.kind == AlertKind.STOCK }
    return buildString {
        appendLine("*FRESHSTOCK ALERTS REPORT*")
        appendLine("Company: $companyName ($branchName)")
        appendLine("Generated: $dateStr")
        appendLine("--------------------------------")
        if (expiry.isNotEmpty()) {
            appendLine("*EXPIRY ALERTS (<= ${expiryWarningDays}d): ${expiry.size}*")
            expiry.forEachIndexed { idx, a ->
                appendLine("${idx + 1}. [${a.badgeText}] ${a.title} - ${a.subtitle}")
            }
            appendLine()
        }
        if (stock.isNotEmpty()) {
            appendLine("*LOW / OUT OF STOCK ALERTS: ${stock.size}*")
            stock.forEachIndexed { idx, a ->
                appendLine("${idx + 1}. [${a.badgeText}] ${a.title} - ${a.subtitle}")
            }
        }
        if (alerts.isEmpty()) {
            appendLine("No active expiry or low-stock alerts.")
        }
    }.trim()
}

fun shareAlertsViaWhatsApp(context: Context, messageText: String) {
    val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
    for (pkg in packages) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(pkg)
            putExtra(Intent.EXTRA_TEXT, messageText)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            return
        }
    }
    val fallback = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, messageText)
    }
    context.startActivity(Intent.createChooser(fallback, "Forward Alerts via WhatsApp"))
}

@Composable
fun AlertsChartTableCard(
    companyName: String,
    branchName: String,
    alerts: List<FreshAlertItem>,
    dismissedCount: Int,
    expiryWarningDays: Int,
    onDismissAlert: (FreshAlertItem) -> Unit,
    onRestoreDismissed: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterScope by remember { mutableStateOf("ALL") }
    var deleteConfirmItem by remember { mutableStateOf<FreshAlertItem?>(null) }
    val context = LocalContext.current

    val visibleAlerts = remember(alerts, filterScope) {
        when (filterScope) {
            "EXPIRY" -> alerts.filter { it.kind == AlertKind.EXPIRY }
            "STOCK" -> alerts.filter { it.kind == AlertKind.STOCK }
            else -> alerts
        }
    }
    val expiryCount = remember(alerts) { alerts.count { it.kind == AlertKind.EXPIRY } }
    val stockCount = remember(alerts) { alerts.count { it.kind == AlertKind.STOCK } }

    Card(
        shape = ContinuousRoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.5.dp, FreshStockColors.NavyDark.copy(alpha = 0.16f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Distinct Dark Navy Chart-Header Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(FreshStockColors.NavyDark, FreshStockColors.BrandBurgundy.copy(alpha = 0.85f))
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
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
                            color = Color.White.copy(alpha = 0.16f),
                            shape = ContinuousRoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.padding(8.dp).size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Expiry & Stock Risk Monitor",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Window: ${expiryWarningDays}d expiry | $expiryCount expiry | $stockCount stock alert(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (dismissedCount > 0) {
                            OutlinedButton(
                                onClick = onRestoreDismissed,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Restore ($dismissedCount)", color = Color.White, maxLines = 1, softWrap = false)
                            }
                        }
                        Button(
                            enabled = visibleAlerts.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FreshStockColors.GreenPrimary,
                                contentColor = Color.White
                            ),
                            shape = ContinuousRoundedCornerShape(10.dp),
                            onClick = {
                                val text = formatAlertsForWhatsApp(companyName, branchName, visibleAlerts, expiryWarningDays)
                                shareAlertsViaWhatsApp(context, text)
                            }
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Forward to WhatsApp", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // Scope Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FreshStockColors.SurfaceMuted)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filterScope == "ALL", onClick = { filterScope = "ALL" }, label = { Text("All (${alerts.size})") })
                    FilterChip(selected = filterScope == "EXPIRY", onClick = { filterScope = "EXPIRY" }, label = { Text("Expiry ($expiryCount)") })
                    FilterChip(selected = filterScope == "STOCK", onClick = { filterScope = "STOCK" }, label = { Text("Stock ($stockCount)") })
                }
                Text(
                    text = "Risk Gauge",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = FreshStockColors.TextSecondary
                )
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            if (visibleAlerts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "All active stock levels and batch expiry dates are healthy.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FreshStockColors.GreenPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    visibleAlerts.forEachIndexed { idx, alert ->
                        val accentColor = when (alert.severity) {
                            AlertSeverity.CRITICAL -> FreshStockColors.BrandBurgundy
                            AlertSeverity.WARNING -> FreshStockColors.WarningAmber
                            AlertSeverity.NOTICE -> FreshStockColors.NavyDark
                        }
                        val softBadgeBg = when (alert.severity) {
                            AlertSeverity.CRITICAL -> FreshStockColors.ErrorSoft
                            AlertSeverity.WARNING -> FreshStockColors.WarningSoft
                            AlertSeverity.NOTICE -> Color(0xFFE0EAFF)
                        }
                        val rowBg = if (idx % 2 == 0) Color.White else FreshStockColors.SurfaceMuted.copy(alpha = 0.65f)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Vertical Severity Accent Bar
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height(38.dp)
                                    .clip(ContinuousRoundedCornerShape(4.dp))
                                    .background(accentColor)
                            )

                            // Type Tag
                            Surface(
                                color = if (alert.kind == AlertKind.EXPIRY) FreshStockColors.BrandBurgundy.copy(alpha = 0.12f) else FreshStockColors.NavyDark.copy(alpha = 0.10f),
                                shape = ContinuousRoundedCornerShape(8.dp),
                                modifier = Modifier.width(68.dp)
                            ) {
                                Text(
                                    text = alert.kind.name,
                                    color = if (alert.kind == AlertKind.EXPIRY) FreshStockColors.BrandBurgundy else FreshStockColors.NavyDark,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    maxLines = 1
                                )
                            }

                            // Item + Batch/Stock Subtitle
                            Column(modifier = Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = alert.title,
                                    fontWeight = FontWeight.Bold,
                                    color = FreshStockColors.NavyDark,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = alert.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshStockColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Chart-like Horizontal Risk Meter Bar
                            Column(modifier = Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = alert.gaugeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(ContinuousRoundedCornerShape(999.dp))
                                        .background(Color(0xFFE2E8F0))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(alert.fillFraction)
                                            .fillMaxHeight()
                                            .clip(ContinuousRoundedCornerShape(999.dp))
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(accentColor.copy(alpha = 0.78f), accentColor)
                                                )
                                            )
                                    )
                                }
                            }

                            // Urgency Pill
                            Surface(
                                color = softBadgeBg,
                                shape = ContinuousRoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = alert.badgeText,
                                    color = accentColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            // Delete / Dismiss Alert Button
                            IconButton(
                                onClick = { deleteConfirmItem = alert },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete Alert",
                                    tint = FreshStockColors.ErrorRed,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        if (idx < visibleAlerts.lastIndex) {
                            HorizontalDivider(color = FreshStockColors.BorderLight.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }

    deleteConfirmItem?.let { target ->
        FreshSweetConfirmDialog(
            visible = true,
            type = SweetAlertType.WARNING,
            title = "Dismiss Alert?",
            message = "Remove '${target.title}' (${target.badgeText}) from active alerts? You can restore dismissed alerts anytime.",
            confirmText = "Delete Alert",
            confirmColor = FreshStockColors.ErrorRed,
            onConfirm = {
                onDismissAlert(target)
                deleteConfirmItem = null
            },
            onDismiss = { deleteConfirmItem = null }
        )
    }
}
