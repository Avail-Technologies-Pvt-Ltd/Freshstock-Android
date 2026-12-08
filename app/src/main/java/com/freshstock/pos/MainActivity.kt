package com.freshstock.pos

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.freshstock.pos.data.csv.CsvDataset
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.ui.FreshStockTabletShell
import com.freshstock.pos.ui.PosViewModel
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.screens.InitialSetupScreen
import com.freshstock.pos.ui.screens.LoginScreen
import com.freshstock.pos.ui.screens.SplashScreen
import com.freshstock.pos.ui.theme.FreshStockColors
import com.freshstock.pos.ui.theme.FreshStockTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: PosViewModel = hiltViewModel()
            val state by vm.uiState.collectAsState()
            FreshStockTheme(fontScale = state.appPreferences.fontSize.scale) {
                var splashCompleted by rememberSaveable { mutableStateOf(false) }
                var pendingExportBackup by remember { mutableStateOf<LocalBackupEntity?>(null) }
                var pendingExportCsvDataset by remember { mutableStateOf<CsvDataset?>(null) }
                var pendingImportCsvDataset by remember { mutableStateOf<CsvDataset?>(null) }

                val exportCsvLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("text/csv")
                ) { destUri ->
                    val target = pendingExportCsvDataset
                    pendingExportCsvDataset = null
                    if (destUri != null && target != null) {
                        vm.exportDatasetToUri(target, destUri)
                    }
                }

                val importCsvLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { srcUri ->
                    val target = pendingImportCsvDataset
                    pendingImportCsvDataset = null
                    if (srcUri != null && target != null) {
                        vm.prepareCsvImportFromUri(target, srcUri)
                    }
                }

                val exportBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { treeUri ->
                    if (treeUri != null) {
                        vm.createBackup(externalTreeUri = treeUri)
                    }
                }

                val exportSingleBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/zip")
                ) { destUri ->
                    val target = pendingExportBackup
                    pendingExportBackup = null
                    if (destUri != null && target != null) {
                        vm.exportSavedBackup(target, destUri)
                    }
                }

                val restoreBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { docUri ->
                    if (docUri != null) {
                        vm.restoreBackup(docUri)
                    }
                }

                val enableBtLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    vm.refreshBluetoothStatus()
                    val btAdapter = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                    if (btAdapter?.isEnabled == true) {
                        vm.startBluetoothScan()
                    }
                }

                fun ensureBluetoothEnabledAndScan() {
                    val btAdapter = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                    vm.refreshBluetoothStatus()
                    if (btAdapter == null) {
                        return
                    }
                    if (!btAdapter.isEnabled) {
                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    } else {
                        vm.startBluetoothScan()
                    }
                }

                val btPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    ensureBluetoothEnabledAndScan()
                }

                val pickLogoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { logoUri ->
                    if (logoUri != null) {
                        vm.saveCompanyLogo(logoUri)
                    }
                }

                DisposableEffect(this@MainActivity) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            vm.checkInactivityOnResume()
                        }
                    }
                    this@MainActivity.lifecycle.addObserver(observer)
                    onDispose { this@MainActivity.lifecycle.removeObserver(observer) }
                }

                when {
                    !splashCompleted -> {
                        SplashScreen(
                            isAppReady = !state.isInitializing,
                            onSplashComplete = { splashCompleted = true }
                        )
                    }
                    state.needsInitialSetup -> {
                        InitialSetupScreen(
                            isBusy = state.isBusy,
                            statusMessage = state.statusMessage,
                            onCompleteSetup = vm::completeInitialSetup,
                            onLoadDemoShop = vm::loadDemoWorkspace
                        )
                    }
                    !state.isAuthenticated -> {
                        LoginScreen(
                            deviceConfig = state.deviceConfig,
                            onLogin = vm::authenticateWithPortalOtpFallback
                        )
                    }
                    else -> {
                        CompositionLocalProvider(LocalModalDrafts provides vm.modalDraftStore) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(pass = PointerEventPass.Initial)
                                            vm.recordUserActivity()
                                        }
                                    }
                                }
                        ) {
                            FreshStockTabletShell(
                            state = state,
                            onSelectTab = vm::selectTab,
                            onSaveDatasetCsv = { dataset ->
                                pendingExportCsvDataset = dataset
                                exportCsvLauncher.launch("${dataset.fileSlug}.csv")
                            },
                            onShareDatasetCsv = vm::shareDatasetCsv,
                            onPickImportCsv = { dataset ->
                                pendingImportCsvDataset = dataset
                                importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                            },
                            onDismissCsvImportPreview = vm::dismissCsvImportPreview,
                            onConfirmCsvImport = vm::confirmCsvImport,
                            onSwitchUserCredentials = vm::switchUserWithCredentials,
                            onLogout = vm::logout,
                            onUpdateOwnProfile = vm::updateOwnProfile,
                            onSaveUserAccount = { id, uname, name, role, pass, active, allowSync ->
                                vm.saveUserAccount(id, uname, name, role, pass, active, allowSync)
                            },
                            onToggleUserPortalSync = vm::toggleUserPortalSync,
                            onResetUserPassword = vm::resetUserPassword,
                            onSavePreferences = vm::saveAppPreferences,
                            onSaveCompanyDetails = vm::saveCompanyDetails,
                            onPickCompanyLogo = { pickLogoLauncher.launch("image/*") },
                            onClearCompanyLogo = vm::clearCompanyLogo,
                            onSetDefaultCurrency = vm::setDefaultPosCurrency,
                            onCheckout = { items, method, currency, rate, tendered, discount, onSuccess ->
                                vm.completeSale(items, method, currency, rate, tendered, discount, onSuccess)
                            },
                            onSaveProduct = vm::saveProduct,
                            onSaveCategory = { id, name, sort -> vm.saveCategory(id, name, null, sort) },
                            onDeleteCategory = vm::deleteCategory,
                            onAdjustStock = vm::adjustStock,
                            onMarkBatchExpired = vm::markBatchExpired,
                            onPostInvoice = vm::receiveSupplierInvoice,
                            onAddFollowUpPayment = vm::addSupplierInvoicePayment,
                            onAddSupplier = vm::addSupplier,
                            onRecordSpoilage = vm::recordSpoilage,
                            onUpdateStockSettings = vm::updateProductStockSettings,
                            onSaveExpense = vm::saveExpense,
                            onAddExpensePayment = vm::addExpensePayment,
                            onUpdateExpenseRecurrence = vm::updateExpenseRecurrence,
                            onSaveExpenseCategory = vm::saveExpenseCategory,
                            onDeleteExpenseCategory = vm::deleteExpenseCategory,
                            onDismissAlert = vm::dismissAlert,
                            onRestoreDismissedAlerts = vm::restoreDismissedAlerts,
                            onSelectDayEndDate = vm::selectDayEndDate,
                            onSelectReportPeriod = vm::selectReportPeriod,
                            onPrintPeriodicReport = vm::printPeriodicReportToPos,
                            onPrintDayEnd = vm::printDayEndReport,
                            onShareDayEndPng = vm::shareDayEndPng,
                            onShareDayEndPdf = vm::shareDayEndPdf,
                            onApplyMassPrices = vm::applyMassPriceUpdates,
                            onSaveAdjustmentReason = vm::upsertAdjustmentReason,
                            onRecordBatchAdjustment = vm::recordBatchAdjustment,
                            onReverseBatchAdjustment = vm::reverseBatchAdjustment,
                            onRecordReturnOut = vm::recordReturnOut,
                            onAddSupplierCreditNote = vm::addSupplierCreditNote,
                            onMarkCreditNoteSettled = vm::markCreditNoteSettled,
                            onIssueCreditNote = vm::recordCustomerCreditNote,
                            onDispatchTransfer = vm::dispatchStockTransfer,
                            onLogIncomingTransfer = vm::logIncomingStockTransfer,
                            onConfirmTransferDelivery = vm::confirmOutgoingTransferDelivery,
                            onCancelTransfer = vm::cancelStockTransfer,
                            onPrintStockSummary = vm::printStockSummary,
                            onPrintStockReconcile = vm::printStockReconcileSheet,
                            onPrintReorderSlip = vm::printReorderSlip,
                            onPrintProductLabel = vm::printProductLabel,
                            onSaveCurrency = vm::saveCurrency,
                            onSaveMassUnit = vm::saveMassUnit,
                            onChangeReportRange = vm::setReportDaysBack,
                            onReprintSale = vm::reprintSale,
                            onVoidSale = vm::voidSale,
                            onCreateLocalBackup = { vm.createBackup(null) },
                            onUploadCloudBackupNow = vm::uploadBackupToCloud,
                            onExportBackupExternal = { exportBackupLauncher.launch(null) },
                            onRestoreBackupFile = { restoreBackupLauncher.launch(arrayOf("application/zip", "*/*")) },
                            onRestoreSavedBackup = vm::restoreSavedBackup,
                            onExportSavedBackup = { rec ->
                                pendingExportBackup = rec
                                exportSingleBackupLauncher.launch(rec.fileName)
                            },
                            onDeleteSavedBackup = vm::deleteSavedBackup,
                            onSavePrinterProfile = vm::savePrinterProfile,
                            onSetDefaultPrinter = vm::setDefaultPrinterProfile,
                            onDeletePrinterProfile = vm::deletePrinterProfile,
                            onCheckBtState = { vm.refreshBluetoothStatus() },
                            onRefreshBtDevices = {
                                val requiredPerms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.BLUETOOTH_SCAN
                                    )
                                } else {
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                }
                                val allGranted = requiredPerms.all { perm ->
                                    ContextCompat.checkSelfPermission(this@MainActivity, perm) == PackageManager.PERMISSION_GRANTED
                                }
                                if (allGranted) {
                                    ensureBluetoothEnabledAndScan()
                                } else {
                                    btPermLauncher.launch(requiredPerms)
                                }
                            },
                            onTestPrint = vm::testPrint,
                            onFlushPrintQueue = vm::flushPrintQueue,
                            onClearPrintQueue = vm::clearPrintQueue,
                            onPairPortal = vm::pairWithPortal,
                            onSyncNow = vm::syncNow,
                            onPingSubscription = vm::pingSubscriptionStatus,
                            onDismissStatus = vm::clearStatusMessage
                        )
                        val activeUser = state.activeUser
                        if (activeUser != null && activeUser.mustChangePassword) {
                            ForceNewPasswordDialog(
                                username = activeUser.username,
                                fullName = activeUser.fullName,
                                onConfirmNewPassword = vm::completeMandatoryPasswordReset
                            )
                        }
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForceNewPasswordDialog(
    username: String,
    fullName: String,
    onConfirmNewPassword: (String) -> Unit
) {
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    val mismatch = confirmPass.isNotEmpty() && newPass.trim() != confirmPass.trim()
    val valid = newPass.trim().length >= 4 && newPass.trim() == confirmPass.trim()

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = {
            Text(
                "Create New Password",
                fontWeight = FontWeight.Bold,
                color = FreshStockColors.NavyDark
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "You signed in with a temporary OTP for $fullName (@$username). Create a new permanent password (4+ characters) to continue.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FreshStockColors.TextSecondary
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("New Password (4+ chars)") },
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                imageVector = if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPass) "Hide password" else "Show password"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("Confirm New Password") },
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (mismatch) {
                    Text(
                        "Passwords do not match.",
                        color = FreshStockColors.ErrorRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = { onConfirmNewPassword(newPass) }
            ) {
                Text("Save New Password")
            }
        }
    )
}
