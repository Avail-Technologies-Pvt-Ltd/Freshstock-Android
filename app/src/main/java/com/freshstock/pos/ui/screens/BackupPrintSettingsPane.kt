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
import androidx.compose.foundation.text.KeyboardOptions
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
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
import androidx.compose.runtime.LaunchedEffect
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
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.data.local.entity.PrintJobEntity
import com.freshstock.pos.domain.subscription.SubscriptionSnapshot
import com.freshstock.pos.domain.subscription.SubscriptionStatus
import com.freshstock.pos.preferences.AppPreferences
import com.freshstock.pos.printing.PrinterProfile
import com.freshstock.pos.printing.PrinterSettings
import com.freshstock.pos.printing.PrinterTransportType
import com.freshstock.pos.ui.PairedBtDeviceUi
import com.freshstock.pos.ui.components.FreshSweetConfirmDialog
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.SweetAlertType
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.FreshStockColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun PrintersConfigSection(
    printerProfiles: List<PrinterProfile>,
    printerSettings: PrinterSettings,
    printJobs: List<PrintJobEntity>,
    pairedBtDevices: List<PairedBtDeviceUi>,
    isBluetoothSupported: Boolean = true,
    isBluetoothEnabled: Boolean = true,
    isScanningBluetooth: Boolean = false,
    onSavePrinterProfile: (profile: PrinterProfile, makeDefault: Boolean) -> Unit,
    onSetDefaultPrinter: (profileId: String) -> Unit,
    onDeletePrinterProfile: (profileId: String) -> Unit,
    onCheckBtState: () -> Unit = {},
    onRefreshBtDevices: () -> Unit,
    onTestPrint: () -> Unit,
    onFlushPrintQueue: () -> Unit,
    onClearPrintQueue: () -> Unit = {}
) {
    val activeDefault = remember(printerProfiles, printerSettings) {
        printerProfiles.firstOrNull { it.isDefault } ?: PrinterProfile(
            id = "printer-default-1",
            name = "Primary Receipt Printer",
            settings = printerSettings,
            isDefault = true
        )
    }
    var editingProfile by remember { mutableStateOf<PrinterProfile?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showDeleteQueueConfirm by remember { mutableStateOf(false) }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        "Printers & Default Receipt Printer",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                    Text(
                        "Configure Bluetooth, LAN TCP, or USB OTG ESC/POS printers and choose the active default for receipts and Z-reports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add Printer", maxLines = 1, softWrap = false)
                }
            }

            // Default Printer Banner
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
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Print, contentDescription = null, tint = FreshStockColors.GreenOnSoft)
                        Column {
                            Text(
                                "Default Printer: ${activeDefault.name} (${activeDefault.settings.paperWidthMm}mm)",
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.GreenOnSoft
                            )
                            Text(
                                activeDefault.settings.targetSummary(),
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.GreenOnSoft
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onTestPrint) { Text("Test Print", maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            enabled = printJobs.isNotEmpty(),
                            onClick = onFlushPrintQueue
                        ) { Text("Flush (Print All)", maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            enabled = printJobs.isNotEmpty(),
                            onClick = { showDeleteQueueConfirm = true }
                        ) { Text("Delete Queue", color = if (printJobs.isNotEmpty()) FreshStockColors.ErrorRed else FreshStockColors.TextSecondary, maxLines = 1, softWrap = false) }
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            // Saved Printer Profiles
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val displayList = printerProfiles.ifEmpty { listOf(activeDefault) }
                displayList.forEach { profile ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = FreshStockColors.SurfaceMuted),
                        border = BorderStroke(1.dp, if (profile.isDefault) FreshStockColors.GreenPrimary else FreshStockColors.BorderLight),
                        shape = ContinuousRoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(profile.name, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                    Surface(color = FreshStockColors.SurfaceWhite, shape = ContinuousRoundedCornerShape(6.dp), border = BorderStroke(1.dp, FreshStockColors.BorderLight)) {
                                        Text("${profile.settings.paperWidthMm}mm", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    if (profile.isDefault) {
                                        Surface(color = FreshStockColors.GreenSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                            Text("DEFAULT", color = FreshStockColors.GreenOnSoft, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text(profile.settings.targetSummary(), style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!profile.isDefault) {
                                    OutlinedButton(onClick = { onSetDefaultPrinter(profile.id) }) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                        Text("Set Default", maxLines = 1, softWrap = false)
                                    }
                                }
                                OutlinedButton(onClick = { editingProfile = profile }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null)
                                    Text("Configure", maxLines = 1, softWrap = false)
                                }
                                if (displayList.size > 1) {
                                    OutlinedButton(onClick = { onDeletePrinterProfile(profile.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Printer", tint = FreshStockColors.ErrorRed)
                                    }
                                }
                            }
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
                Text("Print Queue (${printJobs.size})", fontWeight = FontWeight.SemiBold, color = FreshStockColors.NavyDark)
                if (printJobs.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onFlushPrintQueue) { Text("Print All") }
                        TextButton(onClick = { showDeleteQueueConfirm = true }) {
                            Text("Delete Queue", color = FreshStockColors.ErrorRed)
                        }
                    }
                }
            }
            if (printJobs.isEmpty()) {
                Text("No queued or recent print jobs.", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    printJobs.take(12).forEach { job ->
                        Text(
                            "${job.jobType} • ${job.status} (${job.attempts} tries)${job.lastError?.let { " - $it" } ?: ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PrinterProfileDialog(
            existing = null,
            pairedBtDevices = pairedBtDevices,
            isBluetoothSupported = isBluetoothSupported,
            isBluetoothEnabled = isBluetoothEnabled,
            isScanningBluetooth = isScanningBluetooth,
            onCheckBtState = onCheckBtState,
            onRefreshBtDevices = onRefreshBtDevices,
            onDismiss = { showCreateDialog = false },
            onSave = { prof, makeDefault ->
                onSavePrinterProfile(prof, makeDefault)
                showCreateDialog = false
            }
        )
    }

    editingProfile?.let { target ->
        PrinterProfileDialog(
            existing = target,
            pairedBtDevices = pairedBtDevices,
            isBluetoothSupported = isBluetoothSupported,
            isBluetoothEnabled = isBluetoothEnabled,
            isScanningBluetooth = isScanningBluetooth,
            onCheckBtState = onCheckBtState,
            onRefreshBtDevices = onRefreshBtDevices,
            onDismiss = { editingProfile = null },
            onSave = { prof, makeDefault ->
                onSavePrinterProfile(prof, makeDefault)
                editingProfile = null
            }
        )
    }

    FreshSweetConfirmDialog(
        visible = showDeleteQueueConfirm,
        type = SweetAlertType.WARNING,
        title = "Delete Print Queue?",
        message = "This will permanently remove all ${printJobs.size} queued and recent print job(s) without printing them.",
        confirmText = "Delete Queue",
        onConfirm = {
            showDeleteQueueConfirm = false
            onClearPrintQueue()
        },
        onDismiss = { showDeleteQueueConfirm = false }
    )
}

@Composable
private fun PrinterProfileDialog(
    existing: PrinterProfile?,
    pairedBtDevices: List<PairedBtDeviceUi>,
    isBluetoothSupported: Boolean,
    isBluetoothEnabled: Boolean,
    isScanningBluetooth: Boolean,
    onCheckBtState: () -> Unit,
    onRefreshBtDevices: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (PrinterProfile, Boolean) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val printerPrefix = "printer_profile:${existing?.id ?: "new"}:"
    var name by rememberModalDraft("${printerPrefix}name") { existing?.name ?: "Counter Printer" }
    var draft by rememberModalDraft("${printerPrefix}settings") { existing?.settings ?: PrinterSettings() }
    var makeDefault by rememberModalDraft("${printerPrefix}makeDefault") { existing?.isDefault ?: true }
    val scroll = rememberScrollState()

    LaunchedEffect(Unit) {
        if (draft.transportType == PrinterTransportType.BLUETOOTH) {
            onCheckBtState()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Receipt Printer" else "Configure ${existing.name}", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Printer Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Paper Width", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = draft.paperWidthMm == 58,
                        onClick = { draft = draft.copy(paperWidthMm = 58) },
                        label = { Text("58mm (32 cols)") }
                    )
                    FilterChip(
                        selected = draft.paperWidthMm == 80,
                        onClick = { draft = draft.copy(paperWidthMm = 80) },
                        label = { Text("80mm (48 cols)") }
                    )
                }
                Text("Transport", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrinterTransportType.entries.forEach { t ->
                        FilterChip(
                            selected = draft.transportType == t,
                            onClick = {
                                draft = draft.copy(transportType = t)
                                if (t == PrinterTransportType.BLUETOOTH) {
                                    onCheckBtState()
                                }
                            },
                            label = { Text(t.name, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                when (draft.transportType) {
                    PrinterTransportType.BLUETOOTH -> {
                        if (!isBluetoothSupported) {
                            Surface(
                                color = FreshStockColors.ErrorSoft,
                                shape = ContinuousRoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Bluetooth is not supported on this device.",
                                    color = FreshStockColors.ErrorRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else if (!isBluetoothEnabled) {
                            Surface(
                                color = FreshStockColors.WarningSoft,
                                shape = ContinuousRoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, FreshStockColors.WarningAmber.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Bluetooth is currently OFF. Tap \"Turn On Bluetooth & Scan\" below to enable Bluetooth and search for your thermal printer.",
                                    color = FreshStockColors.WarningAmber,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                enabled = isBluetoothSupported && !isScanningBluetooth,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (!isBluetoothEnabled) FreshStockColors.WarningAmber else FreshStockColors.NavyDark
                                ),
                                onClick = onRefreshBtDevices
                            ) {
                                Text(
                                    when {
                                        !isBluetoothEnabled -> "Turn On Bluetooth & Scan"
                                        isScanningBluetooth -> "Scanning..."
                                        else -> "Scan Bluetooth Printers"
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                if (draft.bluetoothMac.isNotBlank()) "${draft.bluetoothName} (${draft.bluetoothMac})" else "No device selected",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pairedBtDevices.isEmpty() && isBluetoothEnabled) {
                            Text(
                                if (isScanningBluetooth) {
                                    "Searching for nearby & paired Bluetooth printers..."
                                } else {
                                    "No Bluetooth printers listed yet. Make sure your printer is powered on and tap \"Scan Bluetooth Printers\"."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        pairedBtDevices.forEach { dev ->
                            OutlinedButton(
                                onClick = { draft = draft.copy(bluetoothMac = dev.mac, bluetoothName = dev.name) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${dev.name} (${dev.mac}) [${if (dev.isPaired) "PAIRED" else "NEARBY"}]")
                            }
                        }
                    }
                    PrinterTransportType.LAN_TCP -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.lanHost,
                                onValueChange = { draft = draft.copy(lanHost = it) },
                                label = { Text("Printer IP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.lanPort.toString(),
                                onValueChange = { draft = draft.copy(lanPort = it.toIntOrNull() ?: 9100) },
                                label = { Text("Port") },
                                singleLine = true,
                                modifier = Modifier.weight(0.5f)
                            )
                        }
                    }
                    PrinterTransportType.USB_OTG -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.usbVendorId.toString(),
                                onValueChange = { draft = draft.copy(usbVendorId = it.toIntOrNull() ?: 0) },
                                label = { Text("USB Vendor ID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.usbProductId.toString(),
                                onValueChange = { draft = draft.copy(usbProductId = it.toIntOrNull() ?: 0) },
                                label = { Text("USB Product ID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Set as Default Receipt Printer")
                    Switch(checked = makeDefault, onCheckedChange = { makeDefault = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = {
                    val prof = PrinterProfile(
                        id = existing?.id ?: "printer-${UUID.randomUUID().toString().take(8)}",
                        name = name.trim(),
                        settings = draft,
                        isDefault = makeDefault
                    )
                    drafts.clearPrefix(printerPrefix)
                    onSave(prof, makeDefault)
                }
            ) { Text("Save Printer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

internal fun subscriptionSettingsBadgeLabel(sub: SubscriptionSnapshot): String = when (sub.status) {
    SubscriptionStatus.ACTIVE -> if (sub.daysRemaining < 4) {
        "EXPIRING SOON (${sub.daysRemaining}d left)"
    } else {
        "ACTIVE"
    }
    SubscriptionStatus.GRACE -> "1-MO GRACE (${sub.graceDaysRemaining}d left)"
    SubscriptionStatus.READ_ONLY -> "READ-ONLY LOCKED"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortalConfigSection(
    deviceConfig: DeviceConfigEntity?,
    subscriptionSnapshot: SubscriptionSnapshot,
    syncIntervalMinutes: Int,
    onUpdateSyncIntervalMinutes: (Int) -> Unit,
    onPairPortal: (portalUrl: String, pairingCode: String) -> Unit,
    onSyncNow: () -> Unit,
    onPingSubscription: () -> Unit
) {
    var portalUrl by remember(deviceConfig) {
        mutableStateOf(
            deviceConfig?.apiBaseUrl?.takeIf { it.isNotBlank() && !it.contains("localhost:8072") }
                ?: "https://freshstock.co.zw"
        )
    }
    var pairingCode by remember { mutableStateOf("PAIR01") }
    var customSyncMinText by remember(syncIntervalMinutes) { mutableStateOf(syncIntervalMinutes.toString()) }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Online Portal Pairing & Cloud Sync",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = FreshStockColors.NavyDark
            )
            Text(
                "Connect this tablet terminal to your freshstock.co.zw workspace (e.g. https://yourcompany.freshstock.co.zw) to push daily sales summaries & stock valuations and pull catalog updates.",
                style = MaterialTheme.typography.bodySmall,
                color = FreshStockColors.TextSecondary
            )

            if (deviceConfig != null) {
                val subLabel = subscriptionSettingsBadgeLabel(subscriptionSnapshot)
                val (subBg, subFg) = when (subscriptionSnapshot.status) {
                    SubscriptionStatus.ACTIVE -> if (subscriptionSnapshot.daysRemaining < 4) {
                        FreshStockColors.WarningSoft to FreshStockColors.WarningAmber
                    } else {
                        FreshStockColors.GreenSoft to FreshStockColors.GreenPrimary
                    }
                    SubscriptionStatus.GRACE -> FreshStockColors.WarningSoft to FreshStockColors.WarningAmber
                    SubscriptionStatus.READ_ONLY -> FreshStockColors.ErrorSoft to FreshStockColors.ErrorRed
                }

                Surface(
                    color = subBg,
                    shape = ContinuousRoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, subFg.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Subscription & License Details",
                                fontWeight = FontWeight.Bold,
                                color = FreshStockColors.NavyDark
                            )
                            Surface(color = Color.White.copy(alpha = 0.85f), shape = ContinuousRoundedCornerShape(999.dp)) {
                                Text(
                                    subLabel,
                                    color = subFg,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            "Expires On: ${dayFmt.format(Date(subscriptionSnapshot.expiresAtMs))} • 1-Month Grace Ends: ${dayFmt.format(Date(subscriptionSnapshot.graceEndsAtMs))}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = FreshStockColors.NavyDark
                        )
                        val ownerInfo = listOfNotNull(
                            deviceConfig.ownerName.takeIf { it.isNotBlank() },
                            deviceConfig.ownerEmail.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        if (ownerInfo.isNotBlank()) {
                            Text(
                                "Account Owner: $ownerInfo",
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshStockColors.TextSecondary
                            )
                        }
                        val lastPing = deviceConfig.lastPortalPingAt?.let { fmt.format(Date(it)) } ?: "Pending first portal ping"
                        Text(
                            "Portal Provisioning: ${if (deviceConfig.portalRegistered) "Cloud Tenant Active" else "Pending Auto-Registration"} • Last Ping: $lastPing",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshStockColors.TextSecondary
                        )
                        if (subscriptionSnapshot.status == SubscriptionStatus.READ_ONLY) {
                            Text(
                                "POS writes (checkout, intake, adjustments) are locked until the tablet syncs with the Portal and grabs your renewed subscription token.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FreshStockColors.ErrorRed
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Subscription tokens (e.g. MONALISA, GREENPAPER) generated on the Portal are grabbed automatically during sync. No manual typing required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                    Button(
                        onClick = onPingSubscription,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Sync & Grab Subscription from Portal")
                    }
                }

                Surface(
                    color = FreshStockColors.SurfaceMuted,
                    shape = ContinuousRoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Terminal: ${deviceConfig.companyName} • ${deviceConfig.branchCode}-${deviceConfig.terminalCode}",
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            "Status: ${if (deviceConfig.deviceToken.isNotBlank()) "Paired" else "Offline / Local Demo Mode"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (deviceConfig.deviceToken.isNotBlank()) FreshStockColors.GreenPrimary else FreshStockColors.TextSecondary
                        )
                        val summarySync = deviceConfig.lastSummarySyncAt?.let { fmt.format(Date(it)) } ?: "Not yet synced"
                        val catSync = deviceConfig.lastCatalogSyncAt?.let { fmt.format(Date(it)) } ?: "Not yet synced"
                        Text("Last Summary Sync: $summarySync • Catalog Sync: $catSync", style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                    }
                }
            }

            OutlinedTextField(
                value = portalUrl,
                onValueChange = { portalUrl = it },
                label = { Text("Tenant Portal URL (freshstock.co.zw)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = pairingCode,
                    onValueChange = { pairingCode = it.uppercase() },
                    label = { Text("6-Char Pairing Code") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = pairingCode.isNotBlank() && portalUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark),
                    onClick = { onPairPortal(portalUrl, pairingCode) }
                ) {
                    Text("Pair Tablet")
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Auto-Sync Interval: Every $syncIntervalMinutes minute(s)",
                    fontWeight = FontWeight.Bold,
                    color = FreshStockColors.NavyDark
                )
                Text(
                    "Runs automatically in the background without waiting for manual clicks (WorkManager minimum offline wake-up is 15m; open app syncs every $syncIntervalMinutes min).",
                    style = MaterialTheme.typography.bodySmall,
                    color = FreshStockColors.TextSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 5, 10, 15, 30, 60).forEach { mins ->
                        FilterChip(
                            selected = syncIntervalMinutes == mins,
                            onClick = { onUpdateSyncIntervalMinutes(mins) },
                            label = { Text("${mins}m") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            onUpdateSyncIntervalMinutes(mins)
                        }
                    ) {
                        Text("Apply")
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onSyncNow,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Text("Sync Summaries & Catalog Now")
                }
            }
        }
    }
}

@Composable
fun LocalBackupPane(
    backups: List<LocalBackupEntity>,
    appPreferences: AppPreferences,
    onSavePreferences: (AppPreferences) -> Unit,
    onCreateLocalBackup: () -> Unit,
    onUploadCloudBackupNow: () -> Unit = {},
    onExportBackupToExternal: () -> Unit,
    onRestoreBackupFromFile: () -> Unit,
    onRestoreSavedBackup: (LocalBackupEntity) -> Unit,
    onExportSavedBackup: (LocalBackupEntity) -> Unit,
    onDeleteSavedBackup: (LocalBackupEntity) -> Unit
) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    var restoreConfirmTarget by remember { mutableStateOf<LocalBackupEntity?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<LocalBackupEntity?>(null) }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        "Local Backup & Recovery",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = FreshStockColors.NavyDark
                    )
                    Text(
                        "Create WAL-safe SQLite snapshots (SHA-256 ZIP), auto-upload DB backups to the Online Portal, export to USB/SD, or restore any saved snapshot.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onCreateLocalBackup,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                    ) { Text("Backup Now", maxLines = 1, softWrap = false) }
                    Button(
                        onClick = onUploadCloudBackupNow,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark)
                    ) { Text("Cloud Backup", maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = onExportBackupToExternal) { Text("Export USB/SD", maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = onRestoreBackupFromFile) { Text("Restore ZIP File", maxLines = 1, softWrap = false) }
                }
            }

            // Auto-backup schedule card
            Surface(
                color = FreshStockColors.SurfaceMuted,
                shape = ContinuousRoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Automatic Daily Local Backup", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Switch(
                                checked = appPreferences.autoBackupDaily,
                                onCheckedChange = { onSavePreferences(appPreferences.copy(autoBackupDaily = it)) }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Auto-Upload DB Backup to Portal (Every 6h & Daily)", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                            Switch(
                                checked = appPreferences.autoBackupCloud,
                                onCheckedChange = { onSavePreferences(appPreferences.copy(autoBackupCloud = it)) }
                            )
                        }
                        Text(
                            "Keep latest ${appPreferences.backupRetentionCount} local snapshots; Portal keeps Daily (7d), Weekly (5w) & Monthly (3 months).",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 14, 30).forEach { count ->
                            FilterChip(
                                selected = appPreferences.backupRetentionCount == count,
                                onClick = { onSavePreferences(appPreferences.copy(backupRetentionCount = count)) },
                                label = { Text("Keep $count") }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.BorderLight)
            Text("Saved Local Snapshots (${backups.size})", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)

            if (backups.isEmpty()) {
                Surface(
                    color = FreshStockColors.SurfaceMuted,
                    shape = ContinuousRoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No local backups created yet. Click \"Backup Now\" to take your first offline SQLite snapshot.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FreshStockColors.TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    backups.forEach { b ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                            shape = ContinuousRoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(b.fileName, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                        Surface(color = FreshStockColors.GreenSoft, shape = ContinuousRoundedCornerShape(6.dp)) {
                                            Text(
                                                b.triggerType,
                                                color = FreshStockColors.GreenOnSoft,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "${b.sizeBytes / 1024} KB • Schema v${b.schemaVersion} • SHA-256: ${b.checksumSha256.take(16)}… • ${fmt.format(Date(b.createdAt))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onExportSavedBackup(b) }) {
                                        Text("Export ZIP", maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = { restoreConfirmTarget = b },
                                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark)
                                    ) {
                                        Text("Restore", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(onClick = { deleteConfirmTarget = b }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Snapshot", tint = FreshStockColors.ErrorRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    restoreConfirmTarget?.let { target ->
        FreshSweetConfirmDialog(
            visible = true,
            type = SweetAlertType.WARNING,
            title = "Restore Local Backup?",
            message = "Restoring ${target.fileName} (${fmt.format(Date(target.createdAt))}) will replace the current offline database with this snapshot. Reopen the app afterward.",
            confirmText = "Restore Snapshot",
            confirmColor = FreshStockColors.ErrorRed,
            onConfirm = {
                onRestoreSavedBackup(target)
                restoreConfirmTarget = null
            },
            onDismiss = { restoreConfirmTarget = null }
        )
    }

    deleteConfirmTarget?.let { target ->
        FreshSweetConfirmDialog(
            visible = true,
            type = SweetAlertType.WARNING,
            title = "Delete Backup Snapshot?",
            message = "Delete ${target.fileName} from local app storage? Exported external copies are not affected.",
            confirmText = "Delete",
            confirmColor = FreshStockColors.ErrorRed,
            onConfirm = {
                onDeleteSavedBackup(target)
                deleteConfirmTarget = null
            },
            onDismiss = { deleteConfirmTarget = null }
        )
    }
}
