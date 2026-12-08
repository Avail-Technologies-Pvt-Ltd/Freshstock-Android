package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freshstock.pos.data.csv.CsvDataset
import com.freshstock.pos.data.csv.CsvImportMode
import com.freshstock.pos.data.csv.CsvImportPreview
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors

@Composable
fun ExportImportPane(
    productsCount: Int,
    stockBatchesCount: Int,
    salesItemsCount: Int,
    transactionsCount: Int,
    expensesCount: Int,
    isBusy: Boolean,
    pendingImportPreview: CsvImportPreview?,
    onSaveCsv: (CsvDataset) -> Unit,
    onShareCsv: (CsvDataset) -> Unit,
    onPickImportCsv: (CsvDataset) -> Unit,
    onDismissImportPreview: () -> Unit,
    onConfirmImport: (CsvImportMode) -> Unit
) {
    val listState = rememberLazyListState()
    val counts = mapOf(
        CsvDataset.PRODUCTS to productsCount,
        CsvDataset.STOCK to stockBatchesCount,
        CsvDataset.SALES to salesItemsCount,
        CsvDataset.TRANSACTIONS to transactionsCount,
        CsvDataset.EXPENSES to expensesCount
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(listState)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = ContinuousRoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.NavyDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = ContinuousRoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ImportExport,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "CSV Data Export & Import",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Export Products, Stock, Sales, Transactions, and Expenses as standard CSV spreadsheets, or import CSV files using Append or Overwrite mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.NavyMuted
                        )
                    }
                }
            }
        }

        items(CsvDataset.entries, key = { it.name }) { dataset ->
            val icon = datasetIcon(dataset)
            val recordCount = counts[dataset] ?: 0
            Card(
                shape = ContinuousRoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = FreshStockColors.SurfaceMuted,
                        shape = ContinuousRoundedCornerShape(12.dp),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = FreshStockColors.NavyDark,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dataset.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                            Surface(
                                color = FreshStockColors.GreenSoft,
                                shape = ContinuousRoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "$recordCount records",
                                    color = FreshStockColors.GreenOnSoft,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = dataset.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                        Text(
                            text = "Columns: ${dataset.expectedColumns.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshStockColors.TextSecondary.copy(alpha = 0.8f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { onSaveCsv(dataset) },
                            shape = ContinuousRoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Save CSV", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { onShareCsv(dataset) },
                            shape = ContinuousRoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Share", maxLines = 1, softWrap = false)
                        }
                        Button(
                            enabled = !isBusy,
                            onClick = { onPickImportCsv(dataset) },
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                            shape = ContinuousRoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Import CSV", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    pendingImportPreview?.let { preview ->
        CsvImportModeDialog(
            preview = preview,
            isBusy = isBusy,
            onDismiss = onDismissImportPreview,
            onConfirm = onConfirmImport
        )
    }
}

@Composable
private fun CsvImportModeDialog(
    preview: CsvImportPreview,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CsvImportMode) -> Unit
) {
    var selectedMode by remember(preview.fileName, preview.dataset) { mutableStateOf(CsvImportMode.APPEND) }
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
                .widthIn(min = 500.dp, max = 620.dp)
                .heightIn(max = 580.dp)
                .imePadding()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import ${preview.dataset.label} CSV",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            text = "${preview.fileName} • ${preview.rowCount} row(s) detected",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!preview.warning.isNullOrBlank()) {
                        Surface(
                            color = FreshStockColors.WarningSoft,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, FreshStockColors.WarningAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = FreshStockColors.WarningAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = preview.warning,
                                    color = FreshStockColors.NavyDark,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Text(
                        text = "Choose how to import this file:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )

                    ImportModeOptionCard(
                        title = "Append (Add & Merge)",
                        subtitle = "Keep all existing ${preview.dataset.label.lowercase()} records and add the new CSV rows (matching SKUs, batch codes, or receipt numbers are updated in place).",
                        selected = selectedMode == CsvImportMode.APPEND,
                        accent = FreshStockColors.GreenPrimary,
                        onClick = { selectedMode = CsvImportMode.APPEND }
                    )

                    ImportModeOptionCard(
                        title = "Overwrite (Replace All)",
                        subtitle = "Delete all existing ${preview.dataset.label.lowercase()} records first, then replace them with the rows from this CSV file.",
                        selected = selectedMode == CsvImportMode.OVERWRITE,
                        accent = FreshStockColors.ErrorRed,
                        onClick = { selectedMode = CsvImportMode.OVERWRITE }
                    )

                    if (selectedMode == CsvImportMode.OVERWRITE) {
                        Surface(
                            color = FreshStockColors.ErrorSoft,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, FreshStockColors.ErrorRed.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = FreshStockColors.ErrorRed, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Overwrite will permanently clear current ${preview.dataset.label.lowercase()} data before importing. Consider exporting a CSV backup first.",
                                    color = FreshStockColors.ErrorRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(enabled = !isBusy, onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = !isBusy && preview.rowCount > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedMode == CsvImportMode.OVERWRITE) FreshStockColors.ErrorRed else FreshStockColors.GreenPrimary
                        ),
                        shape = ContinuousRoundedCornerShape(12.dp),
                        onClick = { onConfirm(selectedMode) }
                    ) {
                        Text(
                            text = if (selectedMode == CsvImportMode.OVERWRITE) "Overwrite & Import (${preview.rowCount})" else "Append & Import (${preview.rowCount})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.08f) else FreshStockColors.SurfaceMuted,
        shape = ContinuousRoundedCornerShape(14.dp),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else FreshStockColors.BorderLight),
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = accent)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) accent else FreshStockColors.NavyDark,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = FreshStockColors.TextSecondary
                )
            }
        }
    }
}

private fun datasetIcon(dataset: CsvDataset): ImageVector = when (dataset) {
    CsvDataset.PRODUCTS -> Icons.Rounded.Category
    CsvDataset.STOCK -> Icons.Rounded.Inventory2
    CsvDataset.SALES -> Icons.Rounded.Sell
    CsvDataset.TRANSACTIONS -> Icons.AutoMirrored.Rounded.ReceiptLong
    CsvDataset.EXPENSES -> Icons.Rounded.Payments
}
