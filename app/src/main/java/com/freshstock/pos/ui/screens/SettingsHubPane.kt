package com.freshstock.pos.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TextFields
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.PrintJobEntity
import com.freshstock.pos.domain.subscription.SubscriptionSnapshot
import com.freshstock.pos.preferences.AppFontSize
import com.freshstock.pos.preferences.AppPreferences
import com.freshstock.pos.printing.PrinterProfile
import com.freshstock.pos.printing.PrinterSettings
import com.freshstock.pos.ui.PairedBtDeviceUi
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.FreshStockColors

private enum class SettingsTab(val title: String) {
    COMPANY("Company Details"),
    PREFERENCES("Preferences"),
    CURRENCIES("Currencies"),
    UNITS("Mass Units"),
    PRINTERS("Printers"),
    PORTAL("Portal & License"),
    LOCAL_BACKUP("Local Backup")
}

@Composable
fun SettingsHubPane(
    currencies: List<CurrencyEntity>,
    massUnits: List<MassUnitEntity>,
    deviceConfig: DeviceConfigEntity?,
    subscriptionSnapshot: SubscriptionSnapshot,
    backups: List<LocalBackupEntity>,
    printJobs: List<PrintJobEntity>,
    printerSettings: PrinterSettings,
    printerProfiles: List<PrinterProfile>,
    appPreferences: AppPreferences,
    pairedBtDevices: List<PairedBtDeviceUi>,
    isBluetoothSupported: Boolean = true,
    isBluetoothEnabled: Boolean = true,
    isScanningBluetooth: Boolean = false,
    onSavePreferences: (AppPreferences) -> Unit,
    onSaveCompanyDetails: (
        companyName: String,
        branchName: String,
        branchCode: String,
        branchAddress: String,
        phone: String,
        taxNumber: String,
        receiptFooter: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onPickCompanyLogo: () -> Unit = {},
    onClearCompanyLogo: () -> Unit = {},
    onSetDefaultCurrency: (code: String) -> Unit,
    onSaveCurrency: (code: String, name: String, symbol: String, ratePerUsd: Double, isActive: Boolean) -> Unit,
    onSaveMassUnit: (code: String, label: String, gramsPerUnit: Double, isDefaultPos: Boolean, isActive: Boolean) -> Unit,
    onCreateLocalBackup: () -> Unit,
    onUploadCloudBackupNow: () -> Unit = {},
    onExportBackupToExternal: () -> Unit,
    onRestoreBackupFromFile: () -> Unit,
    onRestoreSavedBackup: (LocalBackupEntity) -> Unit,
    onExportSavedBackup: (LocalBackupEntity) -> Unit,
    onDeleteSavedBackup: (LocalBackupEntity) -> Unit,
    onSavePrinterProfile: (profile: PrinterProfile, makeDefault: Boolean) -> Unit,
    onSetDefaultPrinter: (profileId: String) -> Unit,
    onDeletePrinterProfile: (profileId: String) -> Unit,
    onCheckBtState: () -> Unit = {},
    onRefreshBtDevices: () -> Unit,
    onTestPrint: () -> Unit,
    onFlushPrintQueue: () -> Unit,
    onClearPrintQueue: () -> Unit = {},
    onPairPortal: (portalUrl: String, pairingCode: String) -> Unit,
    onSyncNow: () -> Unit,
    onPingSubscription: () -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(SettingsTab.COMPANY) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Unified attached Tabs bar replacing detached sub-setting buttons
        Surface(
            color = Color.White,
            shape = ContinuousRoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            ScrollableTabRow(
                selectedTabIndex = activeTab.ordinal,
                containerColor = Color.White,
                contentColor = FreshStockColors.NavyDark,
                edgePadding = 8.dp
            ) {
                SettingsTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Tab(
                        selected = selected,
                        onClick = { activeTab = tab },
                        selectedContentColor = FreshStockColors.GreenPrimary,
                        unselectedContentColor = FreshStockColors.TextSecondary,
                        text = {
                            Text(
                                text = tab.title,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        when (activeTab) {
            SettingsTab.COMPANY -> CompanyDetailsSection(
                deviceConfig = deviceConfig,
                onSaveCompanyDetails = onSaveCompanyDetails,
                onPickCompanyLogo = onPickCompanyLogo,
                onClearCompanyLogo = onClearCompanyLogo
            )
            SettingsTab.PREFERENCES -> PreferencesSettingsSection(
                preferences = appPreferences,
                onSavePreferences = onSavePreferences
            )
            SettingsTab.CURRENCIES -> CurrenciesManagerSection(
                currencies = currencies,
                defaultCurrencyCode = appPreferences.defaultCurrencyCode,
                onSetDefaultCurrency = onSetDefaultCurrency,
                onSaveCurrency = onSaveCurrency
            )
            SettingsTab.UNITS -> MassUnitsManagerSection(
                massUnits = massUnits,
                onSaveMassUnit = onSaveMassUnit
            )
            SettingsTab.PRINTERS -> PrintersConfigSection(
                printerProfiles = printerProfiles,
                printerSettings = printerSettings,
                printJobs = printJobs,
                pairedBtDevices = pairedBtDevices,
                isBluetoothSupported = isBluetoothSupported,
                isBluetoothEnabled = isBluetoothEnabled,
                isScanningBluetooth = isScanningBluetooth,
                onSavePrinterProfile = onSavePrinterProfile,
                onSetDefaultPrinter = onSetDefaultPrinter,
                onDeletePrinterProfile = onDeletePrinterProfile,
                onCheckBtState = onCheckBtState,
                onRefreshBtDevices = onRefreshBtDevices,
                onTestPrint = onTestPrint,
                onFlushPrintQueue = onFlushPrintQueue,
                onClearPrintQueue = onClearPrintQueue
            )
            SettingsTab.PORTAL -> PortalConfigSection(
                deviceConfig = deviceConfig,
                subscriptionSnapshot = subscriptionSnapshot,
                syncIntervalMinutes = appPreferences.syncIntervalMinutes,
                onUpdateSyncIntervalMinutes = { mins ->
                    onSavePreferences(appPreferences.copy(syncIntervalMinutes = mins.coerceIn(1, 1440)))
                },
                onPairPortal = onPairPortal,
                onSyncNow = onSyncNow,
                onPingSubscription = onPingSubscription
            )
            SettingsTab.LOCAL_BACKUP -> LocalBackupPane(
                backups = backups,
                appPreferences = appPreferences,
                onSavePreferences = onSavePreferences,
                onCreateLocalBackup = onCreateLocalBackup,
                onUploadCloudBackupNow = onUploadCloudBackupNow,
                onExportBackupToExternal = onExportBackupToExternal,
                onRestoreBackupFromFile = onRestoreBackupFromFile,
                onRestoreSavedBackup = onRestoreSavedBackup,
                onExportSavedBackup = onExportSavedBackup,
                onDeleteSavedBackup = onDeleteSavedBackup
            )
        }
    }
}

@Composable
private fun CompanyDetailsSection(
    deviceConfig: DeviceConfigEntity?,
    onSaveCompanyDetails: (
        companyName: String,
        branchName: String,
        branchCode: String,
        branchAddress: String,
        phone: String,
        taxNumber: String,
        receiptFooter: String
    ) -> Unit,
    onPickCompanyLogo: () -> Unit,
    onClearCompanyLogo: () -> Unit
) {
    var companyName by remember(deviceConfig) { mutableStateOf(deviceConfig?.companyName ?: "") }
    var branchName by remember(deviceConfig) { mutableStateOf(deviceConfig?.branchName ?: "") }
    var branchCode by remember(deviceConfig) { mutableStateOf(deviceConfig?.branchCode ?: "") }
    var branchAddress by remember(deviceConfig) { mutableStateOf(deviceConfig?.branchAddress ?: "") }
    var phone by remember(deviceConfig) { mutableStateOf(deviceConfig?.phone ?: "") }
    var taxNumber by remember(deviceConfig) { mutableStateOf(deviceConfig?.taxNumber ?: "") }
    var receiptFooter by remember(deviceConfig) { mutableStateOf(deviceConfig?.receiptFooter ?: "Thank you for your business!") }
    val logoBitmap = remember(deviceConfig?.logoPath) {
        val path = deviceConfig?.logoPath.orEmpty()
        if (path.isBlank()) null else runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
    }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Business, contentDescription = null, tint = FreshStockColors.NavyDark)
                    Column {
                        Text("Company & Branch Details", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                        Text("Shown on POS Login, thermal receipts, and Day-End summary printouts.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    }
                }
                Button(
                    enabled = companyName.isNotBlank() && branchName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        onSaveCompanyDetails(
                            companyName,
                            branchName,
                            branchCode,
                            branchAddress,
                            phone,
                            taxNumber,
                            receiptFooter
                        )
                    }
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Text("Save Company Details", maxLines = 1, softWrap = false)
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text("Company / Butchery Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Business Phone (Receipts)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = branchName,
                    onValueChange = { branchName = it },
                    label = { Text("Branch Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = branchCode,
                    onValueChange = { branchCode = it.uppercase() },
                    label = { Text("Branch Code") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
                OutlinedTextField(
                    value = taxNumber,
                    onValueChange = { taxNumber = it },
                    label = { Text("Tax / VAT #") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
            }

            OutlinedTextField(
                value = branchAddress,
                onValueChange = { branchAddress = it },
                label = { Text("Branch Physical Address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = receiptFooter,
                onValueChange = { receiptFooter = it },
                label = { Text("Thermal Receipt Footer Message") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                color = FreshStockColors.SurfaceMuted,
                shape = ContinuousRoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White,
                        shape = ContinuousRoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(6.dp)) {
                            if (logoBitmap != null) {
                                Image(
                                    bitmap = logoBitmap,
                                    contentDescription = "Company Logo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = FreshStockColors.TextSecondary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Receipt Company Logo",
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            if (logoBitmap != null) {
                                "Uploaded logo prints at the top of every thermal receipt above company details."
                            } else {
                                "No logo uploaded. Receipts will leave the logo section blank."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPickCompanyLogo,
                                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark)
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null)
                                Text(
                                    if (logoBitmap != null) "Change Logo" else "Upload Logo",
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                            if (logoBitmap != null) {
                                OutlinedButton(onClick = onClearCompanyLogo) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null)
                                    Text("Remove Logo", maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                color = FreshStockColors.SurfaceMuted,
                shape = ContinuousRoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Owner Portal & Terminal Metadata", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                    Text("Owner: ${deviceConfig?.ownerName?.ifBlank { "-" } ?: "-"}  |  Portal Email: ${deviceConfig?.ownerEmail?.ifBlank { "-" } ?: "-"}", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                    Text("Terminal: ${deviceConfig?.terminalCode ?: "T01"}  |  Portal URL: ${deviceConfig?.apiBaseUrl ?: "https://freshstock.co.zw"}", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                }
            }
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
                        "App Font Size (${preferences.fontSize.label} - ${(preferences.fontSize.scale * 100).toInt()}%)",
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
                        Text("Beef T-Bone Steak - USD 11.50 / KG", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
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
                    HorizontalDivider(color = FreshStockColors.BorderLight)
                    // Expiry Warning Days Window Setting
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = FreshStockColors.WarningAmber)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Batch Expiry Warning Window: ${preferences.expiryWarningDays} days",
                                    fontWeight = FontWeight.SemiBold,
                                    color = FreshStockColors.NavyDark
                                )
                                Text(
                                    "Batches expiring within this many days trigger Dashboard Alerts & Batches warnings (1 to 90 days).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FreshStockColors.TextSecondary
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(3, 5, 7, 14, 30, 60).forEach { days ->
                                FilterChip(
                                    selected = preferences.expiryWarningDays == days,
                                    onClick = { onSavePreferences(preferences.copy(expiryWarningDays = days)) },
                                    label = { Text("$days Days") }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = FreshStockColors.BorderLight)
                    // Auto-Sync Interval (Minutes)
                    var customSyncMinText by remember(preferences.syncIntervalMinutes) {
                        mutableStateOf(preferences.syncIntervalMinutes.toString())
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Portal Auto-Sync Interval: Every ${preferences.syncIntervalMinutes} minute(s)",
                            fontWeight = FontWeight.SemiBold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            "Automatically syncs sales, expenses, stock alerts, subscription tokens, and catalog updates without waiting for a manual tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 5, 10, 15, 30, 60).forEach { mins ->
                                FilterChip(
                                    selected = preferences.syncIntervalMinutes == mins,
                                    onClick = { onSavePreferences(preferences.copy(syncIntervalMinutes = mins)) },
                                    label = { Text("${mins}m") }
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customSyncMinText,
                                onValueChange = { customSyncMinText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Custom Interval (Minutes)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = (customSyncMinText.toIntOrNull() ?: 0) in 1..1440,
                                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                onClick = {
                                    val mins = customSyncMinText.toIntOrNull()?.coerceIn(1, 1440) ?: return@Button
                                    onSavePreferences(preferences.copy(syncIntervalMinutes = mins))
                                }
                            ) {
                                Text("Apply")
                            }
                        }
                    }
                    HorizontalDivider(color = FreshStockColors.BorderLight)
                    // Inactivity Session Lock Timeout
                    var customTimeoutMinText by remember(preferences.inactivityTimeoutMinutes) {
                        mutableStateOf(preferences.inactivityTimeoutMinutes.toString())
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LockClock, contentDescription = null, tint = FreshStockColors.NavyDark)
                            Column {
                                val lockSummary = if (preferences.inactivityTimeoutMinutes == 0) {
                                    "Until Logout or Device Power-Off"
                                } else {
                                    "After ${preferences.inactivityTimeoutMinutes} minute(s) of inactivity"
                                }
                                Text(
                                    "Auto-Lock / Inactivity Timeout: $lockSummary",
                                    fontWeight = FontWeight.SemiBold,
                                    color = FreshStockColors.NavyDark
                                )
                                Text(
                                    "Users remain logged in across app exits until this inactivity time elapses, Logout is tapped, or the device restarts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FreshStockColors.TextSecondary
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                0 to "Never (Logout/Reboot only)",
                                5 to "5m",
                                15 to "15m",
                                30 to "30m",
                                60 to "60m",
                                120 to "120m"
                            ).forEach { (mins, label) ->
                                FilterChip(
                                    selected = preferences.inactivityTimeoutMinutes == mins,
                                    onClick = { onSavePreferences(preferences.copy(inactivityTimeoutMinutes = mins)) },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customTimeoutMinText,
                                onValueChange = { customTimeoutMinText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Custom Inactivity Minutes (0 = Never)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = (customTimeoutMinText.toIntOrNull() ?: -1) in 0..1440,
                                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                onClick = {
                                    val mins = customTimeoutMinText.toIntOrNull()?.coerceIn(0, 1440) ?: return@Button
                                    onSavePreferences(preferences.copy(inactivityTimeoutMinutes = mins))
                                }
                            ) {
                                Text("Apply")
                            }
                        }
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
                            Text("Default POS Currency: ${defaultCur.code} (${defaultCur.symbol}) - ${defaultCur.name}", fontWeight = FontWeight.Bold, color = FreshStockColors.GreenOnSoft)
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
                                    Text("${cur.code} (${cur.symbol}) - ${cur.name}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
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
    val drafts = LocalModalDrafts.current
    val curPrefix = "currency_editor:${existing?.code ?: "new"}:"
    var code by rememberModalDraft("${curPrefix}code") { existing?.code ?: preset[0] }
    var name by rememberModalDraft("${curPrefix}name") { existing?.name ?: preset[1] }
    var symbol by rememberModalDraft("${curPrefix}symbol") { existing?.symbol ?: preset[2] }
    var rateStr by rememberModalDraft("${curPrefix}rate") { existing?.ratePerUsd?.toString() ?: preset[3] }
    var isActive by rememberModalDraft("${curPrefix}active") { existing?.isActive ?: true }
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
                onClick = {
                    drafts.clearPrefix(curPrefix)
                    onSave(code, name, symbol, parsedRate, isActive)
                }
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
                        Text("Default POS Unit: ${defaultUnit.code} - ${defaultUnit.label}", fontWeight = FontWeight.Bold, color = FreshStockColors.GreenOnSoft)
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
                                    Text("${unit.code} - ${unit.label}", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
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
    val drafts = LocalModalDrafts.current
    val unitPrefix = "mass_unit_editor:${existing?.code ?: "new"}:"
    var code by rememberModalDraft("${unitPrefix}code") { existing?.code ?: preset[0] }
    var label by rememberModalDraft("${unitPrefix}label") { existing?.label ?: preset[1] }
    var gramsStr by rememberModalDraft("${unitPrefix}grams") { existing?.gramsPerUnit?.toString() ?: preset[2] }
    var isDefaultPos by rememberModalDraft("${unitPrefix}defaultPos") { existing?.isDefaultPos ?: false }
    var isActive by rememberModalDraft("${unitPrefix}active") { existing?.isActive ?: true }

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
                onClick = {
                    drafts.clearPrefix(unitPrefix)
                    onSave(code, label, parsedGrams, isDefaultPos, isActive)
                }
            ) { Text("Save Unit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
