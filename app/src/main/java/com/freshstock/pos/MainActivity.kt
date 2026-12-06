package com.freshstock.pos

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.ui.FreshStockTabletShell
import com.freshstock.pos.ui.PosViewModel
import com.freshstock.pos.ui.screens.InitialSetupScreen
import com.freshstock.pos.ui.screens.LoginScreen
import com.freshstock.pos.ui.screens.SplashScreen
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
                var splashCompleted by remember { mutableStateOf(false) }
                var pendingExportBackup by remember { mutableStateOf<LocalBackupEntity?>(null) }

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

                val btPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    vm.loadPairedBluetoothDevices()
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
                            onLogin = vm::authenticateWithCredentials
                        )
                    }
                    else -> {
                        FreshStockTabletShell(
                            state = state,
                            onSwitchUserCredentials = vm::switchUserWithCredentials,
                            onLogout = vm::logout,
                            onUpdateOwnProfile = vm::updateOwnProfile,
                            onSaveUserAccount = vm::saveUserAccount,
                            onResetUserPassword = vm::resetUserPassword,
                            onSavePreferences = vm::saveAppPreferences,
                            onSaveCompanyDetails = vm::saveCompanyDetails,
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
                            onRefreshBtDevices = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    btPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.BLUETOOTH_CONNECT,
                                            Manifest.permission.BLUETOOTH_SCAN
                                        )
                                    )
                                } else {
                                    vm.loadPairedBluetoothDevices()
                                }
                            },
                            onTestPrint = vm::testPrint,
                            onFlushPrintQueue = vm::flushPrintQueue,
                            onPairPortal = vm::pairWithPortal,
                            onSyncNow = vm::syncNow,
                            onPingSubscription = vm::pingSubscriptionStatus,
                            onRedeemSubscriptionKey = vm::redeemSubscriptionKey,
                            onDismissStatus = vm::clearStatusMessage
                        )
                    }
                }
            }
        }
    }
}
