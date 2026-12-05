package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.PrintJobEntity
import com.freshstock.pos.preferences.AppFontSize
import com.freshstock.pos.preferences.AppPreferences
import com.freshstock.pos.printing.PrinterProfile
import com.freshstock.pos.printing.PrinterSettings
import com.freshstock.pos.ui.PairedBtDeviceUi
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.theme.FreshStockColors

private enum class SettingsSection(val title: String) {
    PREFERENCES("Preferences"),
    CONFIG("Configuration"),
    LOCAL_BACKUP("Local Backup")
}

private enum class ConfigSubTab(val title: String) {
    CURRENCIES("Currencies & Default"),
    UNITS("Units & Default"),
    PRINTERS("Printers & Default"),
    PORTAL("Portal")
}

@Composable
fun SettingsHubPane(
    currencies: List<CurrencyEntity>,
    massUnits: List<MassUnitEntity>,
    deviceConfig: DeviceConfigEntity?,
    backups: List<LocalBackupEntity>,
    printJobs: List<PrintJobEntity>,
    printerSettings: PrinterSettings,
    printerProfiles: List<PrinterProfile>,
    appPreferences: AppPreferences,
    pairedBtDevices: List<PairedBtDeviceUi>,
    onSavePreferences: (AppPreferences) -> Unit,
    onSetDefaultCurrency: (code: String) -> Unit,
    onSaveCurrency: (code: String, name: String, symbol: String, ratePerUsd: Double, isActive: Boolean) -> Unit,
    onSaveMassUnit: (code: String, label: String, gramsPerUnit: Double, isDefaultPos: Boolean, isActive: Boolean) -> Unit,
    onCreateLocalBackup: () -> Unit,
    onExportBackupToExternal: () -> Unit,
    onRestoreBackupFromFile: () -> Unit,
    onRestoreSavedBackup: (LocalBackupEntity) -> Unit,
    onExportSavedBackup: (LocalBackupEntity) -> Unit,
    onDeleteSavedBackup: (LocalBackupEntity) -> Unit,
    onSavePrinterProfile: (profile: PrinterProfile, makeDefault: Boolean) -> Unit,
    onSetDefaultPrinter: (profileId: String) -> Unit,
    onDeletePrinterProfile: (profileId: String) -> Unit,
    onRefreshBtDevices: () -> Unit,
    onTestPrint: () -> Unit,
    onFlushPrintQueue: () -> Unit,
    onPairPortal: (portalUrl: String, pairingCode: String) -> Unit,
    onSyncNow: () -> Unit
) {
    var activeSection by remember { mutableStateOf(SettingsSection.PREFERENCES) }
    var activeConfigTab by remember { mutableStateOf(ConfigSubTab.CURRENCIES) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Level 1: Preferences | Configuration | Local Backup
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsSection.entries.forEach { section ->
                FilterChip(
                    selected = activeSection == section,
                    onClick = { activeSection = section },
                    label = { Text(section.title, maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FreshStockColors.NavyDark,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Level 2 inside Configuration: Currencies & Default | Units & Default | Printers & Default | Portal
        if (activeSection == SettingsSection.CONFIG) {
            Surface(
                color = FreshStockColors.GlassSurface,
                shape = ContinuousRoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Config:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.TextSecondary
                    )
                    ConfigSubTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeConfigTab == tab,
                            onClick = { activeConfigTab = tab },
                            label = { Text(tab.title, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }

        when (activeSection) {
            SettingsSection.PREFERENCES -> PreferencesSettingsSection(
                preferences = appPreferences,
                onSavePreferences = onSavePreferences
            )
            SettingsSection.CONFIG -> when (activeConfigTab) {
                ConfigSubTab.CURRENCIES -> CurrenciesManagerSection(
                    currencies = currencies,
                    defaultCurrencyCode = appPreferences.defaultCurrencyCode,
                    onSetDefaultCurrency = onSetDefaultCurrency,
                    onSaveCurrency = onSaveCurrency
                )
                ConfigSubTab.UNITS -> MassUnitsManagerSection(
                    massUnits = massUnits,
                    onSaveMassUnit = onSaveMassUnit
                )
                ConfigSubTab.PRINTERS -> PrintersConfigSection(
                    printerProfiles = printerProfiles,
                    printerSettings = printerSettings,
                    printJobs = printJobs,
                    pairedBtDevices = pairedBtDevices,
                    onSavePrinterProfile = onSavePrinterProfile,
                    onSetDefaultPrinter = onSetDefaultPrinter,
                    onDeletePrinterProfile = onDeletePrinterProfile,
                    onRefreshBtDevices = onRefreshBtDevices,
                    onTestPrint = onTestPrint,
                    onFlushPrintQueue = onFlushPrintQueue
                )
                ConfigSubTab.PORTAL -> PortalConfigSection(
                    deviceConfig = deviceConfig,
                    onPairPortal = onPairPortal,
                    onSyncNow = onSyncNow
                )
            }
            SettingsSection.LOCAL_BACKUP -> LocalBackupPane(
                backups = backups,
                appPreferences = appPreferences,
                onSavePreferences = onSavePreferences,
                onCreateLocalBackup = onCreateLocalBackup,
                onExportBackupToExternal = onExportBackupToExternal,
                onRestoreBackupFromFile = onRestoreBackupFromFile,
                onRestoreSavedBackup = onRestoreSavedBackup,
                onExportSavedBackup = onExportSavedBackup,
                onDeleteSavedBackup = onDeleteSavedBackup
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferencesSettingsSection(
    preferences: AppPreferences,
    onSavePreferences: (AppPreferences) -> Unit
) {
    val scrollState = rememberScrollState()

    Card(
        shape = ContinuousRoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawVerticalScrollbar(scrollState)
                .verticalScroll(scrollState)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        "Display & System Preferences",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                    Text(
                        "Customize tablet font scale and POS workflow behavior across all screens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                }
                if (preferences.fontSize != AppFontSize.NORMAL) {
                    OutlinedButton(onClick = { onSavePreferences(preferences.copy(fontSize = AppFontSize.NORMAL)) }) {
                        Text("Reset Font to Normal", maxLines = 1, softWrap = false)
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            // Font Size Setting
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.TextFields, contentDescription = null, tint = FreshStockColors.NavyDark)
                    Text(
                        "App Font Size (${preferences.fontSize.label} — ${(preferences.fontSize.scale * 100).toInt()}%)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AppFontSize.entries.forEach { sizeOption ->
                        val selected = preferences.fontSize == sizeOption
                        Card(
                            onClick = { onSavePreferences(preferences.copy(fontSize = sizeOption)) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) FreshStockColors.GreenSoft else FreshStockColors.SurfaceMuted
                            ),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) FreshStockColors.GreenPrimary else FreshStockColors.BorderLight
                            ),
                            shape = ContinuousRoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        sizeOption.label,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) FreshStockColors.GreenOnSoft else FreshStockColors.NavyDark
                                    )
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = FreshStockColors.GreenPrimary)
                                    }
                                }
                                Text(
                                    sizeOption.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) FreshStockColors.GreenOnSoft else FreshStockColors.TextSecondary
                                )
                            }
                        }
                    }
                }

                // Live Preview Card
                Surface(
                    color = Color.White,
                    shape = ContinuousRoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Live Typography Preview", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                        Text("Beef T-Bone Steak — USD 11.50 / KG", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                        Text("2.500 KGS • Highland Abattoir • Active FIFO batch ready at counter.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            // POS Counter & Receipt Preferences
            Text("POS Counter & Receipt Behavior", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
            Surface(
                color = FreshStockColors.SurfaceMuted,
                shape = ContinuousRoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Auto-Print Receipt on Checkout", fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                            Text("Immediately flush thermal receipt job after completing a POS sale.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                        }
                        Switch(
                            checked = preferences.autoPrintReceipt,
                            onCheckedChange = { onSavePreferences(preferences.copy(autoPrintReceipt = it)) }
                        )
                    }
                    HorizontalDivider(color = FreshStockColors.BorderLight)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Allow Multi-Currency Switching at POS", fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                            Text("When off, POS Counter locks directly to your configured Default POS Currency.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                        }
                        Switch(
                            checked = preferences.showMultiCurrencyOnPos,
                            onCheckedChange = { onSavePreferences(preferences.copy(showMultiCurrencyOnPos = it)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrenciesManagerSection(
    currencies: List<CurrencyEntity>,
    defaultCurrencyCode: String,
    onSetDefaultCurrency: (String) -> Unit,
    onSaveCurrency: (String, String, String, Double, Boolean) -> Unit
) {
    var editingCurrency by remember { mutableStateOf<CurrencyEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val defaultCur = currencies.firstOrNull { it.code == defaultCurrencyCode } ?: currencies.firstOrNull { it.isBase }

    Card(
        shape = ContinuousRoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawVerticalScrollbar(scrollState)
                .verticalScroll(scrollState)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("POS Currencies & Default", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                    Text("USD is the accounting base currency (rate = 1.0). Choose which active currency loads by default on the POS Counter.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                }
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add Currency", maxLines = 1, softWrap = false)
                }
            }

            if (defaultCur != null) {
                Surface(
                    color = FreshStockColors.GreenSoft,
                    shape = ContinuousRoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FreshStockColors.GreenPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Default POS Currency: ${defaultCur.code} (${defaultCur.symbol}) — ${defaultCur.name}", fontWeight = FontWeight.Bold, color = FreshStockColors.GreenOnSoft)
                            Text("POS Counter defaults to ${defaultCur.code} at 1.00 USD = ${defaultCur.ratePerUsd} ${defaultCur.code}", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.GreenOnSoft)
                        }
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.forEach { cur ->
                    val isDefaultPos = cur.code == defaultCurrencyCode
                    Card(
                        colors = CardDefaults.cardColors(containerColor = FreshStockColors.SurfaceMuted),
                        border = BorderStroke(1.dp, if (isDefaultPos) FreshStockColors.GreenPrimary else FreshStockColors.BorderLight),
                        shape = ContinuousRoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${cur.code} (${cur.symbol}) — ${cur.name}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    if (cur.isBase) {
                                        Surface(color = Color(0xFFE0E7FF), shape = ContinuousRoundedCornerShape(6.dp)) {
                                            Text("BASE", color = FreshStockColors.NavyDark, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (isDefaultPos) {
                                        Surface(color = FreshStockColors.GreenSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                            Text("POS DEFAULT", color = FreshStockColors.GreenOnSoft, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (!cur.isActive) {
                                        Surface(color = FreshStockColors.ErrorSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                            Text("INACTIVE", color = FreshStockColors.ErrorRed, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text("Rate: 1.00 USD = ${cur.ratePerUsd} ${cur.code}", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!isDefaultPos) {
                                    OutlinedButton(onClick = { onSetDefaultCurrency(cur.code) }) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                        Text("Set Default", maxLines = 1, softWrap = false)
                                    }
                                }
                                OutlinedButton(onClick = { editingCurrency = cur }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null)
                                    Text(if (cur.isBase) "Base Rate Locked" else "Edit Rate", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CurrencyDialog(
            existing = null,
            existingCurrencies = currencies,
            onDismiss = { showCreateDialog = false },
            onSave = { code, name, symbol, rate, active ->
                onSaveCurrency(code, name, symbol, rate, active)
                showCreateDialog = false
            }
        )
    }

    editingCurrency?.let { target ->
        CurrencyDialog(
            existing = target,
            existingCurrencies = currencies,
            onDismiss = { editingCurrency = null },
            onSave = { code, name, symbol, rate, active ->
                onSaveCurrency(code, name, symbol, rate, active)
                editingCurrency = null
            }
        )
    }
}

@Composable
private fun CurrencyDialog(
    existing: CurrencyEntity?,
    existingCurrencies: List<CurrencyEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Double, Boolean) -> Unit
) {
    val usedCodes = remember(existingCurrencies) { existingCurrencies.map { it.code }.toSet() }
    val preset = remember(usedCodes) {
        listOf(
            listOf("BWP", "Botswana Pula", "P", "13.60"),
            listOf("GBP", "British Pound", "£", "0.79"),
            listOf("EUR", "Euro", "€", "0.92"),
            listOf("ZMW", "Zambian Kwacha", "ZK", "26.50")
        ).firstOrNull { it[0] !in usedCodes } ?: listOf("CUR${existingCurrencies.size + 1}", "New Currency", "C", "1.00")
    }
    var code by remember { mutableStateOf(existing?.code ?: preset[0]) }
    var name by remember { mutableStateOf(existing?.name ?: preset[1]) }
    var symbol by remember { mutableStateOf(existing?.symbol ?: preset[2]) }
    var rateStr by remember { mutableStateOf(existing?.ratePerUsd?.toString() ?: preset[3]) }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }
    val isBase = existing?.isBase == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Currency" else "Edit ${existing.code}", color = FreshStockColors.NavyDark) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    enabled = existing == null,
                    label = { Text("Currency Code (e.g. ZWG, ZAR, BWP)") },
                    singleLine = true
                )
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Currency Name") }, singleLine = true)
                OutlinedTextField(value = symbol, onValueChange = { symbol = it }, label = { Text("Symbol (e.g. ZiG, R, P)") }, singleLine = true)
                OutlinedTextField(
                    value = rateStr,
                    onValueChange = { rateStr = it },
                    enabled = !isBase,
                    label = { Text("Rate per 1.00 USD") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (!isBase) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show on POS Dropdown")
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            }
        },
        confirmButton = {
            val parsedRate = rateStr.toDoubleOrNull() ?: 0.0
            Button(
                enabled = code.isNotBlank() && parsedRate > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = { onSave(code, name, symbol, parsedRate, isActive) }
            ) { Text("Save Currency") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MassUnitsManagerSection(
    massUnits: List<MassUnitEntity>,
    onSaveMassUnit: (String, String, Double, Boolean, Boolean) -> Unit
) {
    var editingUnit by remember { mutableStateOf<MassUnitEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val defaultUnit = massUnits.firstOrNull { it.isDefaultPos } ?: massUnits.firstOrNull()

    Card(
        shape = ContinuousRoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawVerticalScrollbar(scrollState)
                .verticalScroll(scrollState)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Mass Units & Default POS Unit", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                    Text("Configure weight units (e.g. KGS = 1000g, G = 1g, LBS = 453.59g, TRAY_5KG = 5000g) and choose the POS Counter default.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                }
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add Mass Unit", maxLines = 1, softWrap = false)
                }
            }

            if (defaultUnit != null) {
                Surface(
                    color = FreshStockColors.GreenSoft,
                    shape = ContinuousRoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FreshStockColors.GreenPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Default POS Unit: ${defaultUnit.code} — ${defaultUnit.label}", fontWeight = FontWeight.Bold, color = FreshStockColors.GreenOnSoft)
                        Text("1 ${defaultUnit.code} = ${defaultUnit.gramsPerUnit} g (${defaultUnit.gramsPerUnit / 1000.0} kg)", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.GreenOnSoft)
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                massUnits.forEach { unit ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = FreshStockColors.SurfaceMuted),
                        border = BorderStroke(1.dp, if (unit.isDefaultPos) FreshStockColors.GreenPrimary else FreshStockColors.BorderLight),
                        shape = ContinuousRoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${unit.code} — ${unit.label}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    if (unit.isDefaultPos) {
                                        Surface(color = FreshStockColors.GreenSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                            Text("POS DEFAULT", color = FreshStockColors.GreenOnSoft, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (!unit.isActive) {
                                        Surface(color = FreshStockColors.ErrorSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                            Text("INACTIVE", color = FreshStockColors.ErrorRed, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text("1 ${unit.code} = ${unit.gramsPerUnit} grams (${unit.gramsPerUnit / 1000.0} kg)", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!unit.isDefaultPos) {
                                    OutlinedButton(onClick = { onSaveMassUnit(unit.code, unit.label, unit.gramsPerUnit, true, true) }) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                        Text("Set Default", maxLines = 1, softWrap = false)
                                    }
                                }
                                OutlinedButton(onClick = { editingUnit = unit }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null)
                                    Text("Edit", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        MassUnitDialog(
            existing = null,
            existingUnits = massUnits,
            onDismiss = { showCreateDialog = false },
            onSave = { code, label, grams, isDef, active ->
                onSaveMassUnit(code, label, grams, isDef, active)
                showCreateDialog = false
            }
        )
    }

    editingUnit?.let { target ->
        MassUnitDialog(
            existing = target,
            existingUnits = massUnits,
            onDismiss = { editingUnit = null },
            onSave = { code, label, grams, isDef, active ->
                onSaveMassUnit(code, label, grams, isDef, active)
                editingUnit = null
            }
        )
    }
}

@Composable
private fun MassUnitDialog(
    existing: MassUnitEntity?,
    existingUnits: List<MassUnitEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Boolean, Boolean) -> Unit
) {
    val usedCodes = remember(existingUnits) { existingUnits.map { it.code }.toSet() }
    val preset = remember(usedCodes) {
        listOf(
            listOf("TRAY_5KG", "5kg Butcher Tray", "5000.0"),
            listOf("OZ", "Ounces (OZ)", "28.3495"),
            listOf("PACK_500G", "500g Retail Pack", "500.0"),
            listOf("HALF_BOX", "10kg Half Carton", "10000.0")
        ).firstOrNull { it[0] !in usedCodes } ?: listOf("UNIT_${existingUnits.size + 1}", "Custom Unit", "1000.0")
    }
    var code by remember { mutableStateOf(existing?.code ?: preset[0]) }
    var label by remember { mutableStateOf(existing?.label ?: preset[1]) }
    var gramsStr by remember { mutableStateOf(existing?.gramsPerUnit?.toString() ?: preset[2]) }
    var isDefaultPos by remember { mutableStateOf(existing?.isDefaultPos ?: false) }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Mass Unit" else "Edit ${existing.code}", color = FreshStockColors.NavyDark) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    enabled = existing == null,
                    label = { Text("Unit Code (e.g. OZ, TRAY_5KG)") },
                    singleLine = true
                )
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Display Label") }, singleLine = true)
                OutlinedTextField(
                    value = gramsStr,
                    onValueChange = { gramsStr = it },
                    label = { Text("Grams per 1 Unit (e.g. 1000 for KG)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Set as Default POS Mass Unit")
                    Switch(checked = isDefaultPos, onCheckedChange = { isDefaultPos = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active on POS Dropdown")
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            val parsedGrams = gramsStr.toDoubleOrNull() ?: 0.0
            Button(
                enabled = code.isNotBlank() && parsedGrams > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = { onSave(code, label, parsedGrams, isDefaultPos, isActive) }
            ) { Text("Save Unit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
