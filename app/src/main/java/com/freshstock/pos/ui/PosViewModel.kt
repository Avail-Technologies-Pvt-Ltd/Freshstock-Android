package com.freshstock.pos.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import com.freshstock.pos.backup.LocalBackupManager
import com.freshstock.pos.backup.LocalBackupWorker
import com.freshstock.pos.data.csv.CsvDataTransferManager
import com.freshstock.pos.data.csv.CsvDataset
import com.freshstock.pos.data.csv.CsvImportMode
import com.freshstock.pos.data.csv.CsvImportPreview
import com.freshstock.pos.data.local.dao.CashierPerformanceRow
import com.freshstock.pos.data.local.dao.CatalogDao
import com.freshstock.pos.data.local.dao.CategoryBreakdownRow
import com.freshstock.pos.data.local.dao.ExpenseDao
import com.freshstock.pos.data.local.dao.InventoryDao
import com.freshstock.pos.data.local.dao.PaymentBreakdownRow
import com.freshstock.pos.data.local.dao.PaymentWithReceiptRow
import com.freshstock.pos.data.local.dao.ProductSalesReportRow
import com.freshstock.pos.data.local.dao.ProductShrinkageRow
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.dao.ReportsDao
import com.freshstock.pos.data.local.dao.SaleItemWithHeaderRow
import com.freshstock.pos.data.local.dao.SalesDao
import com.freshstock.pos.data.local.dao.SalesKpiSummaryRow
import com.freshstock.pos.data.local.dao.ShrinkageLossSummaryRow
import com.freshstock.pos.data.local.entity.AdjustmentReasonEntity
import com.freshstock.pos.data.local.entity.AlertDismissalEntity
import com.freshstock.pos.data.local.entity.BatchAdjustmentEntity
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.CreditNoteEntity
import com.freshstock.pos.data.local.entity.CreditNoteItemEntity
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.DepartmentEntity
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.ExpenseCategoryEntity
import com.freshstock.pos.data.local.entity.ExpenseEntity
import com.freshstock.pos.data.local.entity.ExpensePaymentEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.PrintJobEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ReturnOutEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.SaleEntity
import com.freshstock.pos.data.local.entity.ShiftEntity
import com.freshstock.pos.data.local.entity.StockMovementEntity
import com.freshstock.pos.data.local.entity.StockTransferEntity
import com.freshstock.pos.data.local.entity.StockTransferItemEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceItemEntity
import com.freshstock.pos.data.local.entity.SupplierPaymentEntity
import com.freshstock.pos.data.local.entity.UserEntity
import com.freshstock.pos.domain.fifo.CurrencyConverter
import com.freshstock.pos.domain.repository.CustomerReturnItemDraft
import com.freshstock.pos.domain.repository.IncomingTransferLineDraft
import com.freshstock.pos.domain.repository.PaymentDraft
import com.freshstock.pos.domain.repository.PosCartLineDraft
import com.freshstock.pos.domain.repository.PosRepository
import com.freshstock.pos.domain.security.PortalPasswordHasher
import com.freshstock.pos.domain.repository.SupplierInvoiceLineDraft
import com.freshstock.pos.domain.repository.TransferDispatchLineDraft
import com.freshstock.pos.domain.repository.TransferReceiveLineDraft
import com.freshstock.pos.printing.DayEndReportData
import com.freshstock.pos.printing.DayEndReportGenerator
import com.freshstock.pos.printing.StockExportHelper
import com.freshstock.pos.ui.components.FreshAlertItem
import com.freshstock.pos.ui.components.ModalDraftStore
import com.freshstock.pos.domain.subscription.SubscriptionPolicy
import com.freshstock.pos.domain.subscription.SubscriptionSnapshot
import com.freshstock.pos.preferences.AppPreferences
import com.freshstock.pos.preferences.AppPreferencesStore
import com.freshstock.pos.printing.PrinterProfile
import com.freshstock.pos.printing.PrinterSettings
import com.freshstock.pos.printing.PrinterSettingsStore
import com.freshstock.pos.printing.PrinterTarget
import com.freshstock.pos.printing.ProductLabelPrintData
import com.freshstock.pos.printing.ReorderPrintItemData
import com.freshstock.pos.printing.ReportPeriodMode
import com.freshstock.pos.printing.StockReconcileItemData
import com.freshstock.pos.printing.StockSummaryPrintData
import com.freshstock.pos.printing.ThermalPrinterService
import com.freshstock.pos.sync.PosRegistrationRequest
import com.freshstock.pos.sync.SummarySyncWorker
import com.freshstock.pos.sync.TabletSyncClient
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.roundToLong

enum class UserRole(val label: String) {
    SYSTEM_ADMIN("System Admin"),
    OWNER("Owner"),
    BRANCH_MANAGER("Branch Manager"),
    SUPERVISOR("Supervisor"),
    TELLER("Teller / Cashier");

    companion object {
        fun fromRaw(raw: String?): UserRole = when (raw?.uppercase()) {
            "SYSTEM_ADMIN", "SYSADMIN", "ADMIN" -> SYSTEM_ADMIN
            "OWNER" -> OWNER
            "BRANCH_MANAGER", "MANAGER" -> BRANCH_MANAGER
            "SUPERVISOR" -> SUPERVISOR
            else -> TELLER
        }
    }
}

data class RolePermissions(
    val canAccessDashboard: Boolean,
    val canAccessProducts: Boolean,
    val canManageProducts: Boolean,
    val canAccessStockAndBatches: Boolean,
    val canAccessSupplierIntake: Boolean,
    val canAccessTransactions: Boolean,
    val canAccessReports: Boolean,
    val canSeeProfitAndCost: Boolean,
    val canVoidSales: Boolean,
    val canProcessCustomerReturns: Boolean,
    val canAccessSettings: Boolean,
    val canManageUsers: Boolean,
    val canResetUserPasswords: Boolean
) {
    companion object {
        fun forRole(role: UserRole): RolePermissions = when (role) {
            UserRole.SYSTEM_ADMIN -> RolePermissions(
                canAccessDashboard = true,
                canAccessProducts = true,
                canManageProducts = true,
                canAccessStockAndBatches = true,
                canAccessSupplierIntake = true,
                canAccessTransactions = true,
                canAccessReports = true,
                canSeeProfitAndCost = true,
                canVoidSales = true,
                canProcessCustomerReturns = true,
                canAccessSettings = true,
                canManageUsers = true,
                canResetUserPasswords = true
            )
            UserRole.OWNER -> RolePermissions(
                canAccessDashboard = true,
                canAccessProducts = true,
                canManageProducts = true,
                canAccessStockAndBatches = true,
                canAccessSupplierIntake = true,
                canAccessTransactions = true,
                canAccessReports = true,
                canSeeProfitAndCost = true,
                canVoidSales = true,
                canProcessCustomerReturns = true,
                canAccessSettings = true,
                canManageUsers = true,
                canResetUserPasswords = true
            )
            UserRole.BRANCH_MANAGER -> RolePermissions(
                canAccessDashboard = true,
                canAccessProducts = true,
                canManageProducts = true,
                canAccessStockAndBatches = true,
                canAccessSupplierIntake = true,
                canAccessTransactions = true,
                canAccessReports = true,
                canSeeProfitAndCost = true,
                canVoidSales = true,
                canProcessCustomerReturns = true,
                canAccessSettings = true,
                canManageUsers = true,
                canResetUserPasswords = false
            )
            UserRole.SUPERVISOR -> RolePermissions(
                canAccessDashboard = true,
                canAccessProducts = true,
                canManageProducts = true,
                canAccessStockAndBatches = true,
                canAccessSupplierIntake = true,
                canAccessTransactions = true,
                canAccessReports = true,
                canSeeProfitAndCost = false,
                canVoidSales = true,
                canProcessCustomerReturns = true,
                canAccessSettings = false,
                canManageUsers = false,
                canResetUserPasswords = false
            )
            UserRole.TELLER -> RolePermissions(
                canAccessDashboard = false,
                canAccessProducts = false,
                canManageProducts = false,
                canAccessStockAndBatches = false,
                canAccessSupplierIntake = false,
                canAccessTransactions = false,
                canAccessReports = false,
                canSeeProfitAndCost = false,
                canVoidSales = false,
                canProcessCustomerReturns = false,
                canAccessSettings = false,
                canManageUsers = false,
                canResetUserPasswords = false
            )
        }
    }
}

data class PairedBtDeviceUi(
    val name: String,
    val mac: String,
    val isPaired: Boolean = true
)

data class SalesTrendBucketUi(
    val label: String,
    val revenueCents: Long,
    val profitCents: Long,
    val cogsCents: Long,
    val txCount: Int,
    val shrinkageCents: Long = 0L,
    val netProfitCents: Long = profitCents
)

data class PosUiState(
    val isInitializing: Boolean = true,
    val needsInitialSetup: Boolean = false,
    val isAuthenticated: Boolean = false,
    val deviceConfig: DeviceConfigEntity? = null,
    val activeUser: UserEntity? = null,
    val users: List<UserEntity> = emptyList(),
    val departments: List<DepartmentEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val allProducts: List<ProductEntity> = emptyList(),
    val currencies: List<CurrencyEntity> = emptyList(),
    val massUnits: List<MassUnitEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val recentInvoices: List<SupplierInvoiceEntity> = emptyList(),
    val invoiceItems: List<SupplierInvoiceItemEntity> = emptyList(),
    val supplierPayments: List<SupplierPaymentEntity> = emptyList(),
    val batches: List<InventoryBatchEntity> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val adjustmentReasons: List<AdjustmentReasonEntity> = emptyList(),
    val batchAdjustments: List<BatchAdjustmentEntity> = emptyList(),
    val returnReasons: List<ReturnReasonEntity> = emptyList(),
    val returnsOut: List<ReturnOutEntity> = emptyList(),
    val creditNotes: List<CreditNoteEntity> = emptyList(),
    val creditNoteItems: List<CreditNoteItemEntity> = emptyList(),
    val stockTransfers: List<StockTransferEntity> = emptyList(),
    val stockTransferItems: List<StockTransferItemEntity> = emptyList(),
    val expenseCategories: List<ExpenseCategoryEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val expensePayments: List<ExpensePaymentEntity> = emptyList(),
    val dismissedAlerts: List<AlertDismissalEntity> = emptyList(),
    val recentSales: List<SaleEntity> = emptyList(),
    val saleItems: List<SaleItemWithHeaderRow> = emptyList(),
    val recentPayments: List<PaymentWithReceiptRow> = emptyList(),
    val valuations: List<ProductStockValuationRow> = emptyList(),
    val productSales: List<ProductSalesReportRow> = emptyList(),
    val categoryBreakdown: List<CategoryBreakdownRow> = emptyList(),
    val cashierPerformance: List<CashierPerformanceRow> = emptyList(),
    val salesTrend: List<SalesTrendBucketUi> = emptyList(),
    val paymentBreakdown: List<PaymentBreakdownRow> = emptyList(),
    val kpiSummary: SalesKpiSummaryRow = SalesKpiSummaryRow(0, 0, 0L, 0L),
    val shrinkageSummary: ShrinkageLossSummaryRow = ShrinkageLossSummaryRow(0L, 0L, 0L, 0L),
    val customerReturnsCents: Long = 0L,
    val productShrinkage: Map<String, ProductShrinkageRow> = emptyMap(),
    val reportDaysBack: Int = 7, // 0 = Today, 7 = 7 Days, 30 = 30 Days, 3650 = All
    val dayEndDateMillis: Long = System.currentTimeMillis(),
    val dayEndPeriodMode: ReportPeriodMode = ReportPeriodMode.DAY_END,
    val reportYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val reportMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1,
    val reportDay: Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH),
    val dayEndReport: DayEndReportData? = null,
    val backups: List<LocalBackupEntity> = emptyList(),
    val printJobs: List<PrintJobEntity> = emptyList(),
    val printerSettings: PrinterSettings = PrinterSettings(),
    val printerProfiles: List<PrinterProfile> = emptyList(),
    val appPreferences: AppPreferences = AppPreferences(),
    val pairedBtDevices: List<PairedBtDeviceUi> = emptyList(),
    val isBluetoothSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = true,
    val isScanningBluetooth: Boolean = false,
    val activeTab: TabletTab = TabletTab.DASHBOARD,
    val pendingCsvImportPreview: CsvImportPreview? = null,
    val statusMessage: String? = null,
    val isBusy: Boolean = false
) {
    val activeRole: UserRole
        get() = UserRole.fromRaw(activeUser?.role)

    val permissions: RolePermissions
        get() = RolePermissions.forRole(activeRole)

    val canManageAccountPortalSync: Boolean
        get() = canManageAccountPortalSync(activeUser, deviceConfig, users)

    val subscriptionSnapshot: SubscriptionSnapshot
        get() = SubscriptionPolicy.evaluate(
            subscriptionEndsAtMs = deviceConfig?.subscriptionEndsAt ?: 0L,
            gracePeriodDays = deviceConfig?.gracePeriodDays ?: SubscriptionPolicy.DEFAULT_GRACE_DAYS
        )
}

fun isOtpCredentialValid(
    user: UserEntity,
    rawSecret: String,
    nowMs: Long = System.currentTimeMillis()
): Boolean {
    val clean = rawSecret.trim()
    if (clean.isBlank()) return false
    if (!user.isActive || !user.mustChangePassword || user.otpCode.isBlank()) return false
    if (user.otpCode != clean) return false
    return user.otpExpiresAt == 0L || user.otpExpiresAt > nowMs
}

fun canManageAccountPortalSync(
    activeUser: UserEntity?,
    deviceConfig: DeviceConfigEntity?,
    allUsers: List<UserEntity>
): Boolean {
    if (activeUser == null) return false
    if (activeUser.id == PosViewModel.RECOVERY_USER_ID ||
        activeUser.username.equals(PosViewModel.RECOVERY_EMAIL, ignoreCase = true) ||
        activeUser.username.equals(PosViewModel.LEGACY_RECOVERY_EMAIL, ignoreCase = true)
    ) {
        return false
    }
    if (activeUser.isTenantCreator) return true
    if (allUsers.any { it.isTenantCreator }) return false
    return UserRole.fromRaw(activeUser.role) == UserRole.OWNER &&
        !deviceConfig?.ownerEmail.isNullOrBlank() &&
        activeUser.username.equals(deviceConfig?.ownerEmail?.trim(), ignoreCase = true)
}

@HiltViewModel
class PosViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalogDao: CatalogDao,
    private val inventoryDao: InventoryDao,
    private val salesDao: SalesDao,
    private val reportsDao: ReportsDao,
    private val expenseDao: ExpenseDao,
    private val posRepository: PosRepository,
    private val backupManager: LocalBackupManager,
    private val printerService: ThermalPrinterService,
    private val printerSettingsStore: PrinterSettingsStore,
    private val appPreferencesStore: AppPreferencesStore,
    private val syncClient: TabletSyncClient,
    private val csvTransferManager: CsvDataTransferManager
) : ViewModel() {

    val modalDraftStore = ModalDraftStore()

    private val _uiState = MutableStateFlow(
        PosUiState(
            printerSettings = printerSettingsStore.load(),
            printerProfiles = printerSettingsStore.loadProfiles(),
            appPreferences = appPreferencesStore.load()
        )
    )
    val uiState: StateFlow<PosUiState> = _uiState.asStateFlow()

    private var autoSyncJob: Job? = null
    private var inactivityJob: Job? = null
    private var reportsRefreshJob: Job? = null
    private var btScanJob: Job? = null
    private var btDiscoveryReceiver: BroadcastReceiver? = null
    private var lastTouchRecordMs: Long = 0L
    private var checkoutInProgress: Boolean = false

    init {
        viewModelScope.launch {
            val existingCfg = reportsDao.getDeviceConfig()
            val needsSetup = existingCfg == null
            var restoredUser: UserEntity? = null
            if (existingCfg != null) {
                val prefs = _uiState.value.appPreferences
                val validUserId = appPreferencesStore.loadValidSessionUserId(prefs.inactivityTimeoutMinutes)
                if (!validUserId.isNullOrBlank()) {
                    val found = catalogDao.getUserById(validUserId)
                    if (found != null && found.isActive) {
                        restoredUser = found
                        appPreferencesStore.touchSessionActivity()
                        startInactivityWatcher(prefs.inactivityTimeoutMinutes)
                    } else {
                        appPreferencesStore.clearActiveSession()
                    }
                }
            }
            observeDatabaseFlows()
            refreshAll()
            _uiState.update {
                it.copy(
                    isInitializing = false,
                    needsInitialSetup = needsSetup,
                    deviceConfig = existingCfg ?: it.deviceConfig,
                    activeUser = restoredUser ?: it.activeUser,
                    isAuthenticated = restoredUser != null || it.isAuthenticated,
                    activeTab = restoredUser?.let { u -> resolveInitialTabForUser(u) } ?: it.activeTab
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                if (existingCfg != null) {
                    if (existingCfg.subscriptionEndsAt <= 0L) {
                        val now = System.currentTimeMillis()
                        reportsDao.saveDeviceConfig(
                            existingCfg.copy(
                                subscriptionEndsAt = now + SubscriptionPolicy.DEFAULT_TRIAL_DAYS * SubscriptionPolicy.DAY_MS,
                                gracePeriodDays = SubscriptionPolicy.DEFAULT_GRACE_DAYS
                            )
                        )
                    }
                    ensureDefaultSystemRoles()
                    ensureRecoveryAccount()
                    ensureDefaultPortalUrl()
                    ensureDefaultCurrenciesAndMassUnits()
                    posRepository.processDueRecurringExpenses("user-sysadmin-1")
                    val syncMins = _uiState.value.appPreferences.syncIntervalMinutes
                    SummarySyncWorker.schedulePeriodic(context, syncMins)
                    startAutoSyncLoop(syncMins)
                    if (existingCfg.deviceToken.isNotBlank() && existingCfg.apiBaseUrl.isNotBlank()) {
                        viewModelScope.launch { runCatching { syncClient.pingSubscription() } }
                    }
                }
                LocalBackupWorker.syncSchedule(
                    context,
                    _uiState.value.appPreferences.autoBackupDaily || _uiState.value.appPreferences.autoBackupCloud
                )
            }
        }
    }

    private fun ensureWritable(): Boolean {
        if (!_uiState.value.subscriptionSnapshot.isReadOnly) return true
        _uiState.update {
            it.copy(
                statusMessage = "Read-Only Mode: subscription and 1-month grace period expired. Sync with Portal in Settings -> Config -> Portal to grab your renewed subscription."
            )
        }
        return false
    }

    fun completeInitialSetup(portalUrl: String, request: PosRegistrationRequest) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = null) }
            val now = System.currentTimeMillis()
            val localCompanyId = UUID.randomUUID().toString()
            val localBranchId = UUID.randomUUID().toString()
            val localTerminalId = UUID.randomUUID().toString()
            val defaultExpiresAt = now + SubscriptionPolicy.DEFAULT_TRIAL_DAYS * SubscriptionPolicy.DAY_MS
            val cleanUser = request.username.trim().lowercase().ifBlank { "owner" }

            reportsDao.saveDeviceConfig(
                DeviceConfigEntity(
                    id = 1,
                    companyId = localCompanyId,
                    companyName = request.companyName.trim(),
                    branchId = localBranchId,
                    branchCode = request.branchCode.trim().uppercase(),
                    branchName = request.branchName.trim(),
                    branchAddress = request.branchAddress.trim(),
                    terminalId = localTerminalId,
                    terminalCode = "T01",
                    currencyCode = request.currencyCode.trim().uppercase(),
                    receiptFooter = request.receiptFooter.trim().ifBlank { "Thank you for your business!" },
                    apiBaseUrl = portalUrl.trim().trimEnd('/'),
                    ownerName = request.ownerName.trim(),
                    ownerEmail = request.email.trim(),
                    phone = request.phone.trim(),
                    taxNumber = request.taxNumber.trim(),
                    subscriptionEndsAt = defaultExpiresAt,
                    gracePeriodDays = SubscriptionPolicy.DEFAULT_GRACE_DAYS,
                    portalRegistered = false
                )
            )

            val regResult = syncClient.registerPosTenant(portalUrl, request)
            val finalCfg = reportsDao.getDeviceConfig()!!
            val hashedOwnerPass = withContext(Dispatchers.Default) {
                PortalPasswordHasher.hash(request.password.trim())
            }
            val ownerUser = UserEntity(
                id = "user-owner-${UUID.randomUUID().toString().take(8)}",
                companyId = finalCfg.companyId,
                branchId = finalCfg.branchId,
                username = cleanUser,
                fullName = request.ownerName.trim(),
                role = UserRole.OWNER.name,
                pinHash = hashedOwnerPass,
                isActive = true,
                updatedAt = now,
                syncToPortal = true,
                isTenantCreator = true
            )
            catalogDao.upsertUser(ownerUser)
            ensureRecoveryAccount()
            ensureDefaultCurrenciesAndMassUnits()
            val syncMins = _uiState.value.appPreferences.syncIntervalMinutes
            SummarySyncWorker.schedulePeriodic(context, syncMins)
            startAutoSyncLoop(syncMins)

            val setupNote = if (regResult.isSuccess) {
                "Workspace '${finalCfg.companyName}' provisioned on Portal! 30-day starter subscription active."
            } else {
                "Workspace '${finalCfg.companyName}' created locally (30-day starter trial). Portal sync will auto-register when online."
            }

            refreshAll()
            val allUsers = catalogDao.getAllUsersOnce()
            appPreferencesStore.saveActiveSession(ownerUser.id)
            startInactivityWatcher(_uiState.value.appPreferences.inactivityTimeoutMinutes)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    needsInitialSetup = false,
                    isAuthenticated = true,
                    activeUser = ownerUser,
                    users = allUsers,
                    deviceConfig = finalCfg,
                    statusMessage = setupNote
                )
            }
        }
    }

    fun loadDemoWorkspace() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = null) }
            seedInitialDemoIfEmpty()
            val cfg = reportsDao.getDeviceConfig()
            if (cfg != null && cfg.subscriptionEndsAt <= 0L) {
                val now = System.currentTimeMillis()
                reportsDao.saveDeviceConfig(
                    cfg.copy(
                        subscriptionEndsAt = now + SubscriptionPolicy.DEFAULT_TRIAL_DAYS * SubscriptionPolicy.DAY_MS,
                        gracePeriodDays = SubscriptionPolicy.DEFAULT_GRACE_DAYS
                    )
                )
            }
            ensureDefaultSystemRoles()
            ensureRecoveryAccount()
            ensureDefaultCurrenciesAndMassUnits()
            val syncMins = _uiState.value.appPreferences.syncIntervalMinutes
            SummarySyncWorker.schedulePeriodic(context, syncMins)
            startAutoSyncLoop(syncMins)
            refreshAll()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    needsInitialSetup = false,
                    statusMessage = "Loaded offline Prime Cuts demo butchery."
                )
            }
        }
    }

    private fun observeDatabaseFlows() {
        viewModelScope.launch {
            catalogDao.observeAllUsers().collect { allUsers ->
                _uiState.update { state ->
                    val refreshedActive = state.activeUser?.let { cur ->
                        allUsers.firstOrNull { it.id == cur.id && it.isActive }
                    }
                    state.copy(users = allUsers, activeUser = refreshedActive)
                }
            }
        }
        viewModelScope.launch {
            catalogDao.observeDepartments().collect { depts ->
                _uiState.update { it.copy(departments = depts) }
            }
        }
        viewModelScope.launch {
            catalogDao.observeCategories().collect { cats ->
                _uiState.update { it.copy(categories = cats) }
            }
        }
        viewModelScope.launch {
            catalogDao.observeActiveProducts().collect { prods ->
                _uiState.update { it.copy(products = prods) }
            }
        }
        viewModelScope.launch {
            catalogDao.observeAllProducts().collect { prods ->
                _uiState.update { it.copy(allProducts = prods) }
            }
        }
        viewModelScope.launch {
            catalogDao.observeCurrencies().collect { list ->
                _uiState.update { it.copy(currencies = list) }
            }
        }
        viewModelScope.launch {
            catalogDao.observeMassUnits().collect { list ->
                _uiState.update { it.copy(massUnits = list) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeSuppliers().collect { sups ->
                _uiState.update { it.copy(suppliers = sups) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeRecentInvoices().collect { invs ->
                _uiState.update { it.copy(recentInvoices = invs) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeRecentInvoiceItems().collect { items ->
                _uiState.update { it.copy(invoiceItems = items) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeRecentStockMovements().collect { movs ->
                _uiState.update { it.copy(stockMovements = movs) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeSupplierPayments().collect { pays ->
                _uiState.update { it.copy(supplierPayments = pays) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeAdjustmentReasons().collect { reasons ->
                _uiState.update { it.copy(adjustmentReasons = reasons) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeBatchAdjustments().collect { adjs ->
                _uiState.update { it.copy(batchAdjustments = adjs) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeReturnReasons().collect { reasons ->
                _uiState.update { it.copy(returnReasons = reasons) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeReturnsOut().collect { ro ->
                _uiState.update { it.copy(returnsOut = ro) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeCreditNotes().collect { cns ->
                _uiState.update { it.copy(creditNotes = cns) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeCreditNoteItems().collect { items ->
                _uiState.update { it.copy(creditNoteItems = items) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeStockTransfers().collect { tr ->
                _uiState.update { it.copy(stockTransfers = tr) }
            }
        }
        viewModelScope.launch {
            inventoryDao.observeStockTransferItems().collect { trItems ->
                _uiState.update { it.copy(stockTransferItems = trItems) }
            }
        }
        viewModelScope.launch {
            salesDao.observeRecentSales(200).collect { sales ->
                _uiState.update { it.copy(recentSales = sales) }
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
            }
        }
        viewModelScope.launch {
            salesDao.observeAllSaleItems(400).collect { rows ->
                _uiState.update { it.copy(saleItems = rows) }
            }
        }
        viewModelScope.launch {
            salesDao.observeRecentPayments(300).collect { rows ->
                _uiState.update { it.copy(recentPayments = rows) }
            }
        }
        viewModelScope.launch {
            expenseDao.observeAllExpenseCategories().collect { cats ->
                _uiState.update { it.copy(expenseCategories = cats) }
            }
        }
        viewModelScope.launch {
            expenseDao.observeExpenses().collect { exps ->
                _uiState.update { it.copy(expenses = exps) }
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
            }
        }
        viewModelScope.launch {
            expenseDao.observeExpensePayments().collect { pays ->
                _uiState.update { it.copy(expensePayments = pays) }
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
            }
        }
        viewModelScope.launch {
            expenseDao.observeDismissedAlerts().collect { dismissed ->
                _uiState.update { it.copy(dismissedAlerts = dismissed) }
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val cfg = reportsDao.getDeviceConfig()
            val users = catalogDao.getActiveUsers()

            _uiState.update {
                it.copy(
                    deviceConfig = cfg,
                    users = if (it.users.isEmpty()) users else it.users,
                    backups = reportsDao.getRecentBackups(),
                    printJobs = reportsDao.getRecentPrintJobs()
                )
            }
            if (cfg != null) {
                viewModelScope.launch {
                    inventoryDao.observeAllBatches(cfg.branchId).collect { batchList ->
                        _uiState.update { it.copy(batches = batchList) }
                        scheduleReportsRefresh(_uiState.value.reportDaysBack)
                    }
                }
            }
            scheduleReportsRefresh(_uiState.value.reportDaysBack, immediate = true)
            loadPairedBluetoothDevices()
        }
    }

    fun setReportDaysBack(daysBack: Int) {
        _uiState.update { it.copy(reportDaysBack = daysBack) }
        scheduleReportsRefresh(daysBack, immediate = true)
    }

    private fun scheduleReportsRefresh(
        daysBack: Int = _uiState.value.reportDaysBack,
        immediate: Boolean = false
    ) {
        reportsRefreshJob?.cancel()
        reportsRefreshJob = viewModelScope.launch {
            if (!immediate) {
                delay(150L)
            }
            refreshOfflineReports(daysBack)
        }
    }

    private suspend fun refreshOfflineReports(daysBack: Int) {
        val cfg = reportsDao.getDeviceConfig() ?: return
        val endMs = System.currentTimeMillis()
        val startMs = if (daysBack == 0) {
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } else {
            endMs - TimeUnit.DAYS.toMillis(daysBack.toLong())
        }

        val valuations = reportsDao.getBranchStockValuations(cfg.branchId)
        val prodSales = reportsDao.getProductSalesInRange(startMs, endMs)
        val catRows = reportsDao.getCategoryBreakdownInRange(startMs, endMs)
        val cashierRows = reportsDao.getCashierPerformanceInRange(startMs, endMs)
        val payRows = reportsDao.getPaymentBreakdownInRange(startMs, endMs)
        val kpi = reportsDao.getSalesKpiInRange(startMs, endMs)
        val shrinkage = reportsDao.getShrinkageLossInRange(startMs, endMs)
        val custReturns = reportsDao.getCustomerReturnsInRange(startMs, endMs).returnCents
        val prodShrinkage = reportsDao.getProductShrinkageInRange(startMs, endMs).associateBy { it.productId }
        val rangeSales = salesDao.getSalesInRange(startMs, endMs).filter { it.status == "COMPLETED" }
        val trendBuckets = withContext(Dispatchers.Default) {
            buildTrendBuckets(daysBack, startMs, endMs, rangeSales)
        }
        val dayEnd = withContext(Dispatchers.IO) {
            val st = _uiState.value
            val who = st.activeUser?.fullName ?: "Operator"
            runCatching {
                buildPeriodReportFor(st.dayEndPeriodMode, st.reportYear, st.reportMonth, st.reportDay, st.dayEndDateMillis, who)
            }.getOrNull()
        }

        _uiState.update {
            it.copy(
                valuations = valuations,
                productSales = prodSales,
                categoryBreakdown = catRows,
                cashierPerformance = cashierRows,
                salesTrend = trendBuckets,
                paymentBreakdown = payRows,
                kpiSummary = kpi,
                shrinkageSummary = shrinkage,
                customerReturnsCents = custReturns,
                productShrinkage = prodShrinkage,
                dayEndReport = dayEnd
            )
        }
    }

    private fun buildTrendBuckets(
        daysBack: Int,
        startMs: Long,
        endMs: Long,
        sales: List<SaleEntity>
    ): List<SalesTrendBucketUi> {
        val cal = Calendar.getInstance()
        return if (daysBack == 0) {
            val labels = listOf("00–04h", "04–08h", "08–12h", "12–16h", "16–20h", "20–24h")
            val grouped = sales.groupBy { s ->
                cal.timeInMillis = s.soldAt
                (cal.get(Calendar.HOUR_OF_DAY) / 4).coerceIn(0, 5)
            }
            labels.mapIndexed { idx, label ->
                val list = grouped[idx].orEmpty()
                val rev = list.sumOf { it.totalCents }
                val cogs = list.sumOf { it.totalFifoCostCents }
                SalesTrendBucketUi(label, rev, rev - cogs, cogs, list.size)
            }
        } else {
            val dayFmt = java.text.SimpleDateFormat("MM/dd", java.util.Locale.US)
            val totalDays = when {
                daysBack <= 7 -> 7
                daysBack <= 30 -> 10
                else -> 6
            }
            val effectiveStart = if (daysBack >= 3650 && sales.isNotEmpty()) {
                sales.minOf { it.soldAt }
            } else {
                startMs
            }
            val span = (endMs - effectiveStart).coerceAtLeast(TimeUnit.DAYS.toMillis(1))
            val bucketWidth = (span / totalDays.toLong()).coerceAtLeast(1L)
            val grouped = sales.groupBy { s ->
                (((s.soldAt - effectiveStart) * totalDays) / (span + 1L)).toInt().coerceIn(0, totalDays - 1)
            }
            (0 until totalDays).map { idx ->
                val bucketStart = effectiveStart + idx * bucketWidth
                val list = grouped[idx].orEmpty()
                val rev = list.sumOf { it.totalCents }
                val cogs = list.sumOf { it.totalFifoCostCents }
                SalesTrendBucketUi(dayFmt.format(java.util.Date(bucketStart)), rev, rev - cogs, cogs, list.size)
            }
        }
    }

    fun authenticateWithCredentials(
        username: String,
        password: String,
        usersOverride: List<UserEntity>? = null
    ): UserEntity? {
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) return null

        val candidateUsers = usersOverride ?: _uiState.value.users

        // Built-in recovery account always available even if database users were locked/modified
        if ((cleanUser.equals(RECOVERY_EMAIL, ignoreCase = true) ||
                cleanUser.equals(LEGACY_RECOVERY_EMAIL, ignoreCase = true)) &&
            cleanPass == RECOVERY_PASSWORD
        ) {
            val cfg = _uiState.value.deviceConfig
            val existingRecovery = candidateUsers.firstOrNull {
                it.id == RECOVERY_USER_ID || it.username.equals(RECOVERY_EMAIL, ignoreCase = true)
            }
            val recoveryUser = existingRecovery?.copy(
                username = RECOVERY_EMAIL,
                isActive = true,
                role = UserRole.SYSTEM_ADMIN.name,
                pinHash = RECOVERY_PASSWORD,
                syncToPortal = false,
                isTenantCreator = false
            )
                ?: UserEntity(
                    id = RECOVERY_USER_ID,
                    companyId = cfg?.companyId ?: "comp-default",
                    branchId = cfg?.branchId ?: "branch-default",
                    username = RECOVERY_EMAIL,
                    fullName = "Avail Recovery Admin",
                    role = UserRole.SYSTEM_ADMIN.name,
                    pinHash = RECOVERY_PASSWORD,
                    isActive = true,
                    updatedAt = System.currentTimeMillis(),
                    syncToPortal = false,
                    isTenantCreator = false
                )
            viewModelScope.launch { ensureRecoveryAccount() }
            appPreferencesStore.saveActiveSession(recoveryUser.id)
            startInactivityWatcher(_uiState.value.appPreferences.inactivityTimeoutMinutes)
            val resolvedTab = resolveInitialTabForUser(recoveryUser)
            appPreferencesStore.saveLastActiveTab(recoveryUser.id, resolvedTab.name)
            _uiState.update {
                it.copy(
                    activeUser = recoveryUser,
                    isAuthenticated = true,
                    activeTab = resolvedTab,
                    statusMessage = "Signed in with Recovery Account (${recoveryUser.fullName})"
                )
            }
            return recoveryUser
        }

        val match = candidateUsers.firstOrNull {
            it.isActive &&
                it.username.equals(cleanUser, ignoreCase = true) &&
                (isOtpCredentialValid(it, cleanPass) || PortalPasswordHasher.verify(cleanPass, it.pinHash))
        }
        if (match != null) {
            if (!match.mustChangePassword && PortalPasswordHasher.needsIterationRehash(match.pinHash)) {
                viewModelScope.launch {
                    val upgradedHash = withContext(Dispatchers.Default) {
                        PortalPasswordHasher.hash(cleanPass)
                    }
                    catalogDao.upsertUser(match.copy(pinHash = upgradedHash, updatedAt = System.currentTimeMillis()))
                }
            }
            val statusMsg = if (match.mustChangePassword) {
                "Signed in with temporary OTP. Please create a new password."
            } else {
                "Signed in as ${match.fullName}"
            }
            appPreferencesStore.saveActiveSession(match.id)
            startInactivityWatcher(_uiState.value.appPreferences.inactivityTimeoutMinutes)
            val resolvedTab = resolveInitialTabForUser(match)
            appPreferencesStore.saveLastActiveTab(match.id, resolvedTab.name)
            _uiState.update {
                it.copy(
                    activeUser = match,
                    isAuthenticated = true,
                    activeTab = resolvedTab,
                    statusMessage = statusMsg
                )
            }
        }
        return match
    }

    suspend fun authenticateWithPortalOtpFallback(username: String, password: String): UserEntity? {
        val localUsers = _uiState.value.users.ifEmpty {
            withContext(Dispatchers.IO) { catalogDao.getAllUsersOnce() }
        }
        withContext(Dispatchers.Default) {
            authenticateWithCredentials(username, password, localUsers)
        }?.let { return it }
        val cleanUser = username.trim().lowercase()
        val cleanPass = password.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) return null

        val remote = syncClient.verifyPortalOtp(cleanUser, cleanPass).getOrNull() ?: return null
        val allUsers = catalogDao.getAllUsersOnce()
        val existing = allUsers.firstOrNull {
            it.id == remote.id || it.username.equals(cleanUser, ignoreCase = true)
        }
        val merged = existing?.copy(
            isActive = true,
            mustChangePassword = true,
            otpCode = cleanPass,
            otpExpiresAt = remote.otpExpiresAt,
            updatedAt = System.currentTimeMillis()
        ) ?: remote.copy(
            mustChangePassword = true,
            otpCode = cleanPass
        )
        catalogDao.upsertUser(merged)
        val updatedList = catalogDao.getAllUsersOnce()
        appPreferencesStore.saveActiveSession(merged.id)
        startInactivityWatcher(_uiState.value.appPreferences.inactivityTimeoutMinutes)
        val resolvedTab = resolveInitialTabForUser(merged)
        appPreferencesStore.saveLastActiveTab(merged.id, resolvedTab.name)
        _uiState.update {
            it.copy(
                users = updatedList,
                activeUser = merged,
                isAuthenticated = true,
                activeTab = resolvedTab,
                statusMessage = "OTP verified for ${merged.fullName}. Please create a new password."
            )
        }
        return merged
    }

    fun completeMandatoryPasswordReset(newPassword: String) {
        val current = _uiState.value.activeUser ?: return
        val cleanPass = newPassword.trim()
        if (cleanPass.length < 4) {
            _uiState.update { it.copy(statusMessage = "New password must be at least 4 characters.") }
            return
        }
        viewModelScope.launch {
            val hashed = withContext(Dispatchers.Default) {
                PortalPasswordHasher.hash(cleanPass)
            }
            val updated = current.copy(
                pinHash = hashed,
                mustChangePassword = false,
                otpCode = "",
                otpExpiresAt = 0L,
                updatedAt = System.currentTimeMillis()
            )
            catalogDao.upsertUser(updated)
            val updatedList = catalogDao.getAllUsersOnce()
            val cfg = reportsDao.getDeviceConfig()
            val syncedRemote = if (cfg != null && cfg.deviceToken.isNotBlank() && cfg.apiBaseUrl.isNotBlank()) {
                syncClient.completeOtpPasswordReset(updated.id, updated.username, hashed).isSuccess
            } else {
                false
            }
            _uiState.update {
                it.copy(
                    users = updatedList,
                    activeUser = updated,
                    statusMessage = if (syncedRemote) {
                        "New password saved and synced to Portal."
                    } else {
                        "New password saved locally."
                    }
                )
            }
        }
    }

    fun switchUserWithCredentials(username: String, password: String): Boolean =
        authenticateWithCredentials(username, password) != null

    fun selectTab(tab: TabletTab) {
        _uiState.update { it.copy(activeTab = tab) }
        val userId = _uiState.value.activeUser?.id
        if (!userId.isNullOrBlank()) {
            appPreferencesStore.saveLastActiveTab(userId, tab.name)
        }
    }

    private fun resolveInitialTabForUser(user: UserEntity): TabletTab {
        val role = UserRole.fromRaw(user.role)
        val savedName = appPreferencesStore.loadLastActiveTab(user.id)
        val savedTab = TabletTab.entries.firstOrNull { it.name == savedName }
        if (savedTab != null) {
            val perms = RolePermissions.forRole(role)
            val allowed = when (savedTab) {
                TabletTab.POS, TabletTab.PROFILE -> true
                TabletTab.DASHBOARD -> perms.canAccessDashboard
                TabletTab.PRODUCTS -> perms.canAccessProducts
                TabletTab.STOCK, TabletTab.BATCHES -> perms.canAccessStockAndBatches
                TabletTab.INVOICES, TabletTab.EXPENSES -> perms.canAccessSupplierIntake
                TabletTab.SALES, TabletTab.TRANSACTIONS -> perms.canAccessTransactions || role == UserRole.TELLER
                TabletTab.REPORTS -> perms.canAccessReports
                TabletTab.EXPORT_IMPORT, TabletTab.SETTINGS -> perms.canAccessSettings
            }
            if (allowed) return savedTab
        }
        return if (role == UserRole.TELLER) TabletTab.POS else TabletTab.DASHBOARD
    }

    fun shareDatasetCsv(dataset: CsvDataset) {
        viewModelScope.launch {
            runCatching {
                val csv = withContext(Dispatchers.IO) { csvTransferManager.exportCsv(dataset) }
                StockExportHelper.shareCsvContent(context, dataset.fileSlug, csv)
                _uiState.update { it.copy(statusMessage = "Prepared ${dataset.label} CSV for sharing.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Failed to export ${dataset.label} CSV.")) }
            }
        }
    }

    fun exportDatasetToUri(dataset: CsvDataset, destUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                val csv = withContext(Dispatchers.IO) { csvTransferManager.exportCsv(dataset) }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open destination file.")
                }
                _uiState.update { it.copy(isBusy = false, statusMessage = "Saved ${dataset.label} CSV successfully.") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = friendlyErrorMessage(err, "Failed to save ${dataset.label} CSV.")) }
            }
        }
    }

    fun prepareCsvImportFromUri(dataset: CsvDataset, srcUri: Uri) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSettings) {
            _uiState.update { it.copy(statusMessage = "Only Owner, System Admin, or Branch Manager can import CSV data.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                val fileName = resolveDisplayName(srcUri) ?: "${dataset.fileSlug}.csv"
                val csvText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(srcUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Unable to read selected CSV file.")
                }
                val preview = csvTransferManager.previewImport(dataset, fileName, csvText)
                _uiState.update { it.copy(isBusy = false, pendingCsvImportPreview = preview) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = friendlyErrorMessage(err, "Could not read CSV file.")) }
            }
        }
    }

    fun dismissCsvImportPreview() {
        _uiState.update { it.copy(pendingCsvImportPreview = null) }
    }

    fun confirmCsvImport(mode: CsvImportMode) {
        if (!ensureWritable()) return
        val preview = _uiState.value.pendingCsvImportPreview ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, pendingCsvImportPreview = null) }
            runCatching {
                val actorId = _uiState.value.activeUser?.id ?: "user-owner-1"
                val result = withContext(Dispatchers.IO) {
                    csvTransferManager.importCsv(preview.dataset, preview.csvText, mode, actorId)
                }
                refreshAll()
                val modeLabel = if (mode == CsvImportMode.OVERWRITE) "Overwrote" else "Appended"
                val skippedNote = if (result.skippedRows > 0) " (${result.skippedRows} skipped)" else ""
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "$modeLabel ${preview.dataset.label}: imported ${result.importedRows} row(s)$skippedNote."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = friendlyErrorMessage(err, "Failed to import ${preview.dataset.label} CSV.")
                    )
                }
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    fun logout() {
        performLogout(null)
    }

    private fun performLogout(reason: String?) {
        inactivityJob?.cancel()
        modalDraftStore.clearAll()
        appPreferencesStore.clearActiveSession()
        _uiState.update {
            it.copy(
                isAuthenticated = false,
                activeUser = null,
                pendingCsvImportPreview = null,
                statusMessage = reason ?: it.statusMessage
            )
        }
    }

    fun recordUserActivity() {
        if (!_uiState.value.isAuthenticated) return
        val now = System.currentTimeMillis()
        if (now - lastTouchRecordMs < 5_000L) return
        lastTouchRecordMs = now
        appPreferencesStore.touchSessionActivity()
    }

    fun checkInactivityOnResume() {
        if (!_uiState.value.isAuthenticated) return
        val timeoutMinutes = _uiState.value.appPreferences.inactivityTimeoutMinutes
        val validUserId = appPreferencesStore.loadValidSessionUserId(timeoutMinutes)
        if (validUserId == null) {
            performLogout("Session locked after inactivity timeout or device restart.")
        } else {
            appPreferencesStore.touchSessionActivity()
            startInactivityWatcher(timeoutMinutes)
        }
    }

    private fun startInactivityWatcher(timeoutMinutes: Int) {
        inactivityJob?.cancel()
        val safeMinutes = timeoutMinutes.coerceIn(0, 1440)
        if (safeMinutes <= 0) return
        val timeoutMs = safeMinutes * 60_000L
        inactivityJob = viewModelScope.launch {
            val pollMs = minOf(15_000L, timeoutMs)
            while (isActive) {
                delay(pollMs)
                if (!_uiState.value.isAuthenticated) break
                val lastActivity = appPreferencesStore.getLastActivityMs()
                if (lastActivity > 0L && System.currentTimeMillis() - lastActivity >= timeoutMs) {
                    performLogout("Session locked after $safeMinutes min of inactivity.")
                    break
                }
            }
        }
    }

    fun updateOwnProfile(username: String, fullName: String, newPassword: String) {
        if (!ensureWritable()) return
        val current = _uiState.value.activeUser ?: return
        val cleanUser = username.trim().lowercase()
        val cleanName = fullName.trim()
        val cleanPass = newPassword.trim()
        if (cleanUser.isBlank() || cleanName.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Username and full name are required.") }
            return
        }
        if (cleanPass.isNotEmpty() && cleanPass.length < 4) {
            _uiState.update { it.copy(statusMessage = "New password must be at least 4 characters.") }
            return
        }
        val duplicateUsername = _uiState.value.users.any {
            it.id != current.id && it.username.equals(cleanUser, ignoreCase = true)
        }
        if (duplicateUsername) {
            _uiState.update { it.copy(statusMessage = "That username is already in use.") }
            return
        }
        viewModelScope.launch {
            val nextHash = if (cleanPass.isNotEmpty()) {
                withContext(Dispatchers.Default) { PortalPasswordHasher.hash(cleanPass) }
            } else {
                current.pinHash
            }
            val updated = current.copy(
                username = cleanUser,
                fullName = cleanName,
                pinHash = nextHash,
                updatedAt = System.currentTimeMillis()
            )
            catalogDao.upsertUser(updated)
            if (updated.syncToPortal) {
                runCatching { syncClient.pushSyncedStaff() }
            }
            _uiState.update { it.copy(activeUser = updated, statusMessage = "Profile updated for $cleanName.") }
        }
    }

    fun saveUserAccount(
        existingId: String?,
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        isActive: Boolean,
        syncToPortal: Boolean? = null
    ) {
        if (!ensureWritable()) return
        val stateSnapshot = _uiState.value
        val perms = stateSnapshot.permissions
        if (!perms.canManageUsers) {
            _uiState.update { it.copy(statusMessage = "Only Owners, System Admins, and Branch Managers can manage user accounts.") }
            return
        }
        if (existingId == RECOVERY_USER_ID ||
            username.trim().equals(RECOVERY_EMAIL, ignoreCase = true) ||
            username.trim().equals(LEGACY_RECOVERY_EMAIL, ignoreCase = true)
        ) {
            _uiState.update { it.copy(statusMessage = "System recovery account is protected and cannot be modified.") }
            return
        }
        val cleanUser = username.trim().lowercase()
        val cleanName = fullName.trim()
        val cleanPass = password.trim()
        if (cleanUser.isBlank() || cleanName.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Username and full name are required.") }
            return
        }
        if (!perms.canResetUserPasswords && (role == UserRole.OWNER || role == UserRole.SYSTEM_ADMIN)) {
            _uiState.update { it.copy(statusMessage = "Only Owner or System Admin can assign Owner or System Admin roles.") }
            return
        }
        val duplicateUsername = stateSnapshot.users.any {
            it.id != existingId && it.username.equals(cleanUser, ignoreCase = true)
        }
        if (duplicateUsername) {
            _uiState.update { it.copy(statusMessage = "Another user already uses username '$cleanUser'.") }
            return
        }

        val canManagePortalSync = canManageAccountPortalSync(
            activeUser = stateSnapshot.activeUser,
            deviceConfig = stateSnapshot.deviceConfig,
            allUsers = stateSnapshot.users
        )

        viewModelScope.launch {
            val existingUser = existingId?.let { catalogDao.getUserById(it) }
            if (existingUser != null && existingUser.id != stateSnapshot.activeUser?.id &&
                !perms.canResetUserPasswords &&
                (UserRole.fromRaw(existingUser.role) == UserRole.OWNER || UserRole.fromRaw(existingUser.role) == UserRole.SYSTEM_ADMIN)
            ) {
                _uiState.update { it.copy(statusMessage = "Only Owner or System Admin can modify Owner/System Admin accounts.") }
                return@launch
            }

            val requestedSync = syncToPortal ?: (existingUser?.syncToPortal ?: false)
            if (existingUser == null && requestedSync && !canManagePortalSync) {
                _uiState.update {
                    it.copy(statusMessage = "Only the Tenant Creator account can allow local accounts to sync to Portal.")
                }
                return@launch
            }
            if (existingUser != null && requestedSync != existingUser.syncToPortal && !canManagePortalSync) {
                _uiState.update {
                    it.copy(statusMessage = "Only the Tenant Creator account can change Portal Sync permissions.")
                }
                return@launch
            }

            val effectivePassword = if (
                existingUser != null &&
                existingUser.id != stateSnapshot.activeUser?.id &&
                !perms.canResetUserPasswords
            ) {
                existingUser.pinHash
            } else if (existingUser != null && cleanPass.isBlank()) {
                existingUser.pinHash
            } else {
                if (cleanPass.length < 4) {
                    _uiState.update { it.copy(statusMessage = "Password must be at least 4 characters.") }
                    return@launch
                }
                withContext(Dispatchers.Default) { PortalPasswordHasher.hash(cleanPass) }
            }
            val cfg = reportsDao.getDeviceConfig() ?: return@launch
            val effectiveSync = if (canManagePortalSync) requestedSync else (existingUser?.syncToPortal ?: false)
            val user = UserEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                companyId = cfg.companyId,
                branchId = cfg.branchId,
                username = cleanUser,
                fullName = cleanName,
                role = role.name,
                pinHash = effectivePassword,
                isActive = isActive,
                updatedAt = System.currentTimeMillis(),
                syncToPortal = effectiveSync,
                isTenantCreator = existingUser?.isTenantCreator ?: false
            )
            catalogDao.upsertUser(user)
            val refreshedActive = if (stateSnapshot.activeUser?.id == user.id) user else stateSnapshot.activeUser
            if (cfg.deviceToken.isNotBlank() && cfg.apiBaseUrl.isNotBlank()) {
                runCatching { syncClient.pushSyncedStaff() }
            }
            val syncTag = if (effectiveSync) "Portal Sync enabled" else "Local only"
            _uiState.update {
                it.copy(
                    activeUser = refreshedActive,
                    statusMessage = "Saved ${role.label}: $cleanName (@$cleanUser) [$syncTag]"
                )
            }
        }
    }

    fun toggleUserPortalSync(targetUserId: String, allowSync: Boolean) {
        if (!ensureWritable()) return
        val stateSnapshot = _uiState.value
        val canManagePortalSync = canManageAccountPortalSync(
            activeUser = stateSnapshot.activeUser,
            deviceConfig = stateSnapshot.deviceConfig,
            allUsers = stateSnapshot.users
        )
        if (!canManagePortalSync) {
            _uiState.update {
                it.copy(statusMessage = "Only the Tenant Creator account (created during initial setup) can manage Portal Sync permissions.")
            }
            return
        }
        if (targetUserId == RECOVERY_USER_ID) {
            _uiState.update { it.copy(statusMessage = "System recovery account cannot be synced to the Online Portal.") }
            return
        }
        viewModelScope.launch {
            val target = catalogDao.getUserById(targetUserId) ?: return@launch
            val updated = target.copy(
                syncToPortal = allowSync,
                updatedAt = System.currentTimeMillis()
            )
            catalogDao.upsertUser(updated)
            val refreshedActive = if (stateSnapshot.activeUser?.id == updated.id) updated else stateSnapshot.activeUser
            val cfg = reportsDao.getDeviceConfig()
            val syncPushNote = if (cfg != null && cfg.deviceToken.isNotBlank() && cfg.apiBaseUrl.isNotBlank()) {
                val res = syncClient.pushSyncedStaff()
                if (res.isSuccess) " Portal updated." else " Will update Portal on next sync."
            } else {
                ""
            }
            _uiState.update {
                it.copy(
                    activeUser = refreshedActive,
                    statusMessage = if (allowSync) {
                        "${updated.fullName} allowed to sync to the Online Portal.$syncPushNote"
                    } else {
                        "${updated.fullName} set to Local Only (excluded from Online Portal sync).$syncPushNote"
                    }
                )
            }
        }
    }

    fun resetUserPassword(targetUserId: String, newPassword: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canResetUserPasswords) {
            _uiState.update { it.copy(statusMessage = "Only Owner or System Admin can reset passwords for other users.") }
            return
        }
        if (targetUserId == RECOVERY_USER_ID) {
            _uiState.update { it.copy(statusMessage = "System recovery account is protected.") }
            return
        }
        val cleanPass = newPassword.trim()
        if (cleanPass.length < 4) {
            _uiState.update { it.copy(statusMessage = "New password must be at least 4 characters.") }
            return
        }
        viewModelScope.launch {
            val target = catalogDao.getUserById(targetUserId) ?: return@launch
            val hashed = withContext(Dispatchers.Default) { PortalPasswordHasher.hash(cleanPass) }
            val updated = target.copy(pinHash = hashed, updatedAt = System.currentTimeMillis())
            catalogDao.upsertUser(updated)
            if (updated.syncToPortal) {
                runCatching { syncClient.pushSyncedStaff() }
            }
            val refreshedActive = if (_uiState.value.activeUser?.id == target.id) updated else _uiState.value.activeUser
            _uiState.update {
                it.copy(
                    activeUser = refreshedActive,
                    statusMessage = "Password reset for ${target.fullName}."
                )
            }
        }
    }

    fun saveAppPreferences(updated: AppPreferences) {
        val cleanUpdated = updated.copy(
            syncIntervalMinutes = updated.syncIntervalMinutes.coerceIn(1, 1440),
            inactivityTimeoutMinutes = updated.inactivityTimeoutMinutes.coerceIn(0, 1440)
        )
        appPreferencesStore.save(cleanUpdated)
        LocalBackupWorker.syncSchedule(
            context,
            cleanUpdated.autoBackupDaily || cleanUpdated.autoBackupCloud
        )
        SummarySyncWorker.schedulePeriodic(context, cleanUpdated.syncIntervalMinutes)
        startAutoSyncLoop(cleanUpdated.syncIntervalMinutes)
        if (_uiState.value.isAuthenticated) {
            appPreferencesStore.touchSessionActivity()
            startInactivityWatcher(cleanUpdated.inactivityTimeoutMinutes)
        }
        val lockLabel = if (cleanUpdated.inactivityTimeoutMinutes == 0) {
            "Until Logout/Reboot"
        } else {
            "${cleanUpdated.inactivityTimeoutMinutes} min"
        }
        _uiState.update {
            it.copy(
                appPreferences = cleanUpdated,
                statusMessage = "Preferences saved (Font: ${cleanUpdated.fontSize.label}, Sync: every ${cleanUpdated.syncIntervalMinutes} min, Lock: $lockLabel)."
            )
        }
    }

    private fun startAutoSyncLoop(intervalMinutes: Int) {
        autoSyncJob?.cancel()
        val safeMinutes = intervalMinutes.coerceIn(1, 1440)
        autoSyncJob = viewModelScope.launch {
            val delayMs = safeMinutes * 60_000L
            while (isActive) {
                delay(delayMs)
                val cfg = reportsDao.getDeviceConfig() ?: continue
                if (cfg.apiBaseUrl.isBlank()) continue
                if (cfg.deviceToken.isBlank() && cfg.portalRegistered) continue
                WorkManager.getInstance(context)
                    .enqueue(OneTimeWorkRequestBuilder<SummarySyncWorker>().build())
                runCatching {
                    syncClient.pingSubscription()
                    syncClient.pushSyncedStaff()
                    syncClient.pullCatalogDelta()
                    val prefsNow = _uiState.value.appPreferences
                    val cloudIntervalMs = TimeUnit.HOURS.toMillis(6)
                    if (prefsNow.autoBackupCloud &&
                        System.currentTimeMillis() - appPreferencesStore.getLastCloudBackupAtMs() >= cloudIntervalMs
                    ) {
                        val rec = backupManager.createBackup(
                            triggerType = "AUTO_CLOUD",
                            externalDirectoryUri = null,
                            keepCount = prefsNow.backupRetentionCount
                        )
                        backupManager.getInternalBackupFile(rec.fileName)?.let { zipFile ->
                            val res = syncClient.uploadDatabaseBackup(
                                zipFile = zipFile,
                                schemaVersion = rec.schemaVersion,
                                checksumSha256 = rec.checksumSha256,
                                triggerType = "AUTO_CLOUD"
                            )
                            if (res.isSuccess) {
                                appPreferencesStore.markCloudBackupSuccess()
                            }
                        }
                    }
                }
                val updatedCfg = reportsDao.getDeviceConfig()
                if (updatedCfg != null) {
                    _uiState.update { it.copy(deviceConfig = updatedCfg) }
                }
            }
        }
    }

    fun setDefaultPosCurrency(code: String) {
        if (!_uiState.value.permissions.canAccessSettings) return
        val clean = code.trim().uppercase()
        val match = _uiState.value.currencies.firstOrNull { it.code == clean } ?: return
        viewModelScope.launch {
            if (!match.isActive) {
                posRepository.upsertCurrency(match.copy(isActive = true, updatedAt = System.currentTimeMillis()))
            }
            val updatedPrefs = _uiState.value.appPreferences.copy(defaultCurrencyCode = clean)
            appPreferencesStore.save(updatedPrefs)
            _uiState.update {
                it.copy(
                    appPreferences = updatedPrefs,
                    statusMessage = "Default POS currency set to $clean."
                )
            }
        }
    }

    fun saveProduct(
        existingId: String?,
        name: String,
        sku: String,
        barcode: String?,
        categoryId: String?,
        newCategoryName: String?,
        description: String,
        baseUom: String,
        taxRateBps: Int = 0
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts) {
            _uiState.update { it.copy(statusMessage = "Permission denied to modify products.") }
            return
        }
        viewModelScope.launch {
            val cfg = reportsDao.getDeviceConfig() ?: return@launch
            val cleanSku = sku.trim().uppercase()
            val cleanBarcode = barcode?.trim()?.ifBlank { null }
            val duplicate = _uiState.value.allProducts.firstOrNull {
                it.id != existingId && (it.sku.equals(cleanSku, ignoreCase = true) ||
                    (cleanBarcode != null && it.barcode.equals(cleanBarcode, ignoreCase = true)))
            }
            if (duplicate != null) {
                _uiState.update {
                    it.copy(statusMessage = "Duplicate SKU or barcode matches '${duplicate.name}' (${duplicate.sku}).")
                }
                return@launch
            }
            val prod = ProductEntity(
                id = existingId ?: "prod-${UUID.randomUUID().toString().take(8)}",
                companyId = cfg.companyId,
                categoryId = categoryId,
                sku = cleanSku,
                barcode = cleanBarcode,
                name = name.trim(),
                description = description.trim(),
                baseUom = baseUom,
                sellPriceCents = 0L,
                taxRateBps = taxRateBps.coerceIn(0, 10_000),
                lowStockBaseQty = 0L,
                reorderBaseQty = 0L,
                isActive = true,
                updatedAt = System.currentTimeMillis()
            )
            val saved = posRepository.saveProductWithCategory(prod, newCategoryName)
            scheduleReportsRefresh(_uiState.value.reportDaysBack)
            _uiState.update { it.copy(statusMessage = "Saved product '${saved.name}'.") }
        }
    }

    fun saveDepartment(name: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts || name.isBlank()) return
        viewModelScope.launch {
            val cfg = reportsDao.getDeviceConfig() ?: return@launch
            val nextSort = (_uiState.value.departments.maxOfOrNull { it.sortOrder } ?: 0) + 1
            posRepository.upsertDepartment(
                DepartmentEntity(
                    id = "dept-${UUID.randomUUID().toString().take(8)}",
                    companyId = cfg.companyId,
                    name = name.trim(),
                    sortOrder = nextSort,
                    updatedAt = System.currentTimeMillis()
                )
            )
            _uiState.update { it.copy(statusMessage = "Added department '${name.trim()}'.") }
        }
    }

    fun saveCategory(
        existingId: String?,
        name: String,
        departmentId: String? = null,
        sortOrder: Int? = null
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts || name.isBlank()) return
        val cleanName = name.trim()
        val dup = _uiState.value.categories.firstOrNull {
            it.id != existingId && it.name.equals(cleanName, ignoreCase = true)
        }
        if (dup != null) {
            _uiState.update { it.copy(statusMessage = "Category '$cleanName' already exists.") }
            return
        }
        viewModelScope.launch {
            val cfg = reportsDao.getDeviceConfig() ?: return@launch
            val existing = existingId?.let { id -> _uiState.value.categories.firstOrNull { it.id == id } }
            val resolvedSort = sortOrder ?: existing?.sortOrder
                ?: ((_uiState.value.categories.maxOfOrNull { it.sortOrder } ?: 0) + 1)
            posRepository.upsertCategory(
                CategoryEntity(
                    id = existingId ?: "cat-${UUID.randomUUID().toString().take(8)}",
                    companyId = cfg.companyId,
                    name = cleanName,
                    sortOrder = resolvedSort,
                    updatedAt = System.currentTimeMillis(),
                    departmentId = departmentId
                )
            )
            _uiState.update {
                it.copy(statusMessage = if (existingId == null) "Added category '$cleanName'." else "Updated category '$cleanName'.")
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts) return
        val catName = _uiState.value.categories.firstOrNull { it.id == categoryId }?.name ?: "Category"
        viewModelScope.launch {
            posRepository.deleteCategory(categoryId)
            _uiState.update { it.copy(statusMessage = "Deleted category '$catName'. Linked products moved to Uncategorized.") }
        }
    }

    fun saveCurrency(
        code: String,
        name: String,
        symbol: String,
        ratePerUsd: Double,
        isActive: Boolean
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSettings) {
            _uiState.update { it.copy(statusMessage = "Only Branch Managers can change currency settings.") }
            return
        }
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isBlank() || ratePerUsd <= 0.0) {
            _uiState.update { it.copy(statusMessage = "Valid currency code and positive rate required.") }
            return
        }
        viewModelScope.launch {
            val existing = _uiState.value.currencies.firstOrNull { it.code == cleanCode }
            val isBase = existing?.isBase == true || cleanCode == "USD"
            posRepository.upsertCurrency(
                CurrencyEntity(
                    code = cleanCode,
                    name = name.trim().ifBlank { cleanCode },
                    symbol = symbol.trim().ifBlank { cleanCode },
                    ratePerUsd = if (isBase) 1.0 else ratePerUsd,
                    isBase = isBase,
                    isActive = if (isBase) true else isActive,
                    updatedAt = System.currentTimeMillis()
                )
            )
            _uiState.update { it.copy(statusMessage = "Saved currency $cleanCode (1 USD = $ratePerUsd $cleanCode).") }
        }
    }

    fun saveMassUnit(
        code: String,
        label: String,
        gramsPerUnit: Double,
        isDefaultPos: Boolean,
        isActive: Boolean
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSettings) {
            _uiState.update { it.copy(statusMessage = "Only Branch Managers can change mass units.") }
            return
        }
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isBlank() || gramsPerUnit <= 0.0) {
            _uiState.update { it.copy(statusMessage = "Valid mass unit code and positive gram conversion required.") }
            return
        }
        viewModelScope.launch {
            posRepository.upsertMassUnit(
                MassUnitEntity(
                    code = cleanCode,
                    label = label.trim().ifBlank { cleanCode },
                    gramsPerUnit = gramsPerUnit,
                    isDefaultPos = isDefaultPos,
                    isActive = if (isDefaultPos) true else isActive,
                    updatedAt = System.currentTimeMillis()
                ),
                makeDefaultPos = isDefaultPos
            )
            _uiState.update { it.copy(statusMessage = "Saved mass unit $cleanCode (${gramsPerUnit}g).") }
        }
    }

    fun adjustStock(productId: String, deltaGrams: Long, unitCostUsdCents: Long, reason: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches) return
        if (deltaGrams == 0L) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.adjustStockFifo(productId, deltaGrams, unitCostUsdCents, reason, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Stock adjusted & logged.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not adjust stock right now.")) }
            }
        }
    }

    fun markBatchExpired(batchId: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.markBatchExpired(batchId, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Batch marked expired & deducted.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not mark batch expired.")) }
            }
        }
    }

    fun updateProductStockSettings(
        productId: String,
        sellPriceCents: Long,
        lowStockBaseQty: Long,
        reorderBaseQty: Long,
        isActive: Boolean
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts) return
        viewModelScope.launch {
            runCatching {
                posRepository.updateProductStockSettings(productId, sellPriceCents, lowStockBaseQty, lowStockBaseQty, isActive)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Updated selling price, low stock alert & POS status.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not update product settings.")) }
            }
        }
    }

    fun saveCompanyDetails(
        companyName: String,
        branchName: String,
        branchCode: String,
        branchAddress: String,
        phone: String,
        taxNumber: String,
        receiptFooter: String
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSettings) return
        viewModelScope.launch {
            runCatching {
                posRepository.updateCompanyDetails(
                    companyName = companyName,
                    branchName = branchName,
                    branchCode = branchCode,
                    branchAddress = branchAddress,
                    phone = phone,
                    taxNumber = taxNumber,
                    receiptFooter = receiptFooter
                )
                _uiState.update {
                    it.copy(
                        deviceConfig = reportsDao.getDeviceConfig(),
                        statusMessage = "Company details saved."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not save company details.")) }
            }
        }
    }

    fun saveCompanyLogo(uri: Uri) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSettings) return
        viewModelScope.launch {
            runCatching {
                val logoPath = withContext(Dispatchers.IO) {
                    val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    } ?: error("Selected file is not a supported image.")
                    val maxDim = 512
                    val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
                        val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height)
                        val w = (decoded.width * scale).toInt().coerceAtLeast(1)
                        val h = (decoded.height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(decoded, w, h, true).also {
                            if (it !== decoded) decoded.recycle()
                        }
                    } else {
                        decoded
                    }
                    context.filesDir.listFiles { _, name ->
                        name.startsWith("company_logo_") && name.endsWith(".png")
                    }?.forEach { it.delete() }
                    val destFile = File(context.filesDir, "company_logo_${System.currentTimeMillis()}.png")
                    FileOutputStream(destFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    scaled.recycle()
                    destFile.absolutePath
                }
                posRepository.updateCompanyLogo(logoPath)
                _uiState.update {
                    it.copy(
                        deviceConfig = reportsDao.getDeviceConfig(),
                        statusMessage = "Company logo uploaded for thermal receipts."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not upload the selected logo image.")) }
            }
        }
    }

    fun clearCompanyLogo() {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSettings) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.filesDir.listFiles { _, name ->
                        name.startsWith("company_logo_") && name.endsWith(".png")
                    }?.forEach { it.delete() }
                }
                posRepository.updateCompanyLogo("")
                _uiState.update {
                    it.copy(
                        deviceConfig = reportsDao.getDeviceConfig(),
                        statusMessage = "Company logo removed. Receipts will leave the logo space blank."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not remove company logo.")) }
            }
        }
    }

    fun saveExpense(
        categoryId: String?,
        categoryNameInput: String,
        item: String,
        vendor: String,
        totalAmountCents: Long,
        initialPaidCents: Long,
        paymentMethod: String,
        paymentReference: String,
        expenseDate: Long,
        notes: String,
        isRecurring: Boolean,
        recurrenceFrequency: String,
        recurrenceIntervalDays: Int,
        autoMarkPaid: Boolean,
        paidAt: Long = expenseDate
    ) {
        if (!ensureWritable()) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-owner-1"
                val exp = posRepository.saveExpense(
                    categoryId = categoryId,
                    categoryNameInput = categoryNameInput,
                    item = item,
                    vendor = vendor,
                    totalAmountCents = totalAmountCents,
                    initialPaidCents = initialPaidCents,
                    paymentMethod = paymentMethod,
                    paymentReference = paymentReference,
                    expenseDate = expenseDate,
                    notes = notes,
                    isRecurring = isRecurring,
                    recurrenceFrequency = recurrenceFrequency,
                    recurrenceIntervalDays = recurrenceIntervalDays,
                    autoMarkPaid = autoMarkPaid,
                    userId = userId,
                    paidAt = paidAt
                )
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Saved expense '${exp.item}' (${exp.status}).") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not save expense.")) }
            }
        }
    }

    fun addExpensePayment(
        expenseId: String,
        amountCents: Long,
        method: String,
        reference: String,
        paidAt: Long = System.currentTimeMillis()
    ) {
        if (!ensureWritable()) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-owner-1"
                posRepository.addExpensePayment(expenseId, amountCents, method, reference, userId, paidAt)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Expense payment recorded.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not record expense payment.")) }
            }
        }
    }

    fun updateExpenseRecurrence(
        expenseId: String,
        isRecurring: Boolean,
        frequency: String,
        intervalDays: Int,
        autoMarkPaid: Boolean,
        defaultMethod: String
    ) {
        if (!ensureWritable()) return
        viewModelScope.launch {
            runCatching {
                posRepository.updateExpenseRecurrence(expenseId, isRecurring, frequency, intervalDays, autoMarkPaid, defaultMethod)
                _uiState.update { it.copy(statusMessage = "Updated recurring schedule.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not update recurring schedule.")) }
            }
        }
    }

    fun saveExpenseCategory(categoryId: String?, name: String, description: String) {
        if (!ensureWritable()) return
        viewModelScope.launch {
            runCatching {
                val cat = posRepository.saveExpenseCategory(categoryId, name, description)
                _uiState.update { it.copy(statusMessage = "Saved expense category '${cat.name}'.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not save expense category.")) }
            }
        }
    }

    fun deleteExpenseCategory(categoryId: String) {
        if (!ensureWritable()) return
        viewModelScope.launch {
            runCatching {
                posRepository.deleteExpenseCategory(categoryId)
                _uiState.update { it.copy(statusMessage = "Expense category deleted.") }
            }
        }
    }

    fun dismissAlert(alert: FreshAlertItem) {
        viewModelScope.launch {
            posRepository.dismissAlert(alert.key, alert.kind.name)
            _uiState.update { it.copy(statusMessage = "Alert '${alert.title}' dismissed.") }
        }
    }

    fun restoreDismissedAlerts() {
        viewModelScope.launch {
            posRepository.restoreDismissedAlerts()
            _uiState.update { it.copy(statusMessage = "Dismissed alerts restored.") }
        }
    }

    private suspend fun buildPeriodReportFor(
        mode: ReportPeriodMode,
        year: Int,
        month: Int,
        day: Int,
        dateMillis: Long,
        generatedBy: String
    ): DayEndReportData = when (mode) {
        ReportPeriodMode.DAY_END -> posRepository.buildDayEndReportData(dateMillis, generatedBy)
        ReportPeriodMode.MONTH_END -> posRepository.buildMonthEndReportData(year, month, generatedBy)
        ReportPeriodMode.ANNUAL -> posRepository.buildAnnualReportData(year, generatedBy)
    }

    fun selectDayEndDate(dateMillis: Long) {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        selectReportPeriod(_uiState.value.dayEndPeriodMode, y, m, d)
    }

    fun selectReportPeriod(mode: ReportPeriodMode, year: Int, month: Int, day: Int) {
        val safeYear = year.coerceIn(2000, 2100)
        val safeMonth = month.coerceIn(1, 12)
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, safeYear)
            set(Calendar.MONTH, safeMonth - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val safeDay = day.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.DAY_OF_MONTH, safeDay)
        val targetMillis = cal.timeInMillis
        _uiState.update {
            it.copy(
                dayEndPeriodMode = mode,
                dayEndDateMillis = targetMillis,
                reportYear = safeYear,
                reportMonth = safeMonth,
                reportDay = safeDay
            )
        }
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                val who = _uiState.value.activeUser?.fullName ?: "Operator"
                runCatching { buildPeriodReportFor(mode, safeYear, safeMonth, safeDay, targetMillis, who) }.getOrNull()
            }
            _uiState.update { it.copy(dayEndReport = report) }
        }
    }

    fun printPeriodicReportToPos(mode: ReportPeriodMode, year: Int, month: Int, day: Int) {
        val safeYear = year.coerceIn(2000, 2100)
        val safeMonth = month.coerceIn(1, 12)
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, safeYear)
            set(Calendar.MONTH, safeMonth - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val safeDay = day.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.DAY_OF_MONTH, safeDay)
        val targetMillis = cal.timeInMillis
        viewModelScope.launch {
            runCatching {
                val who = _uiState.value.activeUser?.fullName ?: "Operator"
                val report = withContext(Dispatchers.IO) {
                    buildPeriodReportFor(mode, safeYear, safeMonth, safeDay, targetMillis, who)
                }
                posRepository.queueDayEndPrint(report)
                val target = _uiState.value.printerSettings.toPrinterTargetOrNull()
                val note = if (target != null) {
                    val printed = printerService.flushPrintQueue(target)
                    if (printed > 0) "${mode.shortLabel} (${report.reportDateLabel}) printed to POS printer."
                    else "${mode.shortLabel} (${report.reportDateLabel}) print queued (printer offline)."
                } else {
                    "${mode.shortLabel} (${report.reportDateLabel}) print queued."
                }
                _uiState.update {
                    it.copy(
                        dayEndPeriodMode = mode,
                        dayEndDateMillis = targetMillis,
                        reportYear = safeYear,
                        reportMonth = safeMonth,
                        reportDay = safeDay,
                        dayEndReport = report,
                        printJobs = reportsDao.getRecentPrintJobs(),
                        statusMessage = note
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = friendlyErrorMessage(err, "Could not print ${mode.shortLabel} report."))
                }
            }
        }
    }

    fun printDayEndReport(data: DayEndReportData) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueDayEndPrint(data)
                val target = _uiState.value.printerSettings.toPrinterTargetOrNull()
                val label = _uiState.value.dayEndPeriodMode.shortLabel
                val note = if (target != null) {
                    val printed = printerService.flushPrintQueue(target)
                    if (printed > 0) "$label report printed." else "$label print queued (printer offline)."
                } else {
                    "$label print queued."
                }
                _uiState.update { it.copy(printJobs = reportsDao.getRecentPrintJobs(), statusMessage = note) }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not print report.")) }
            }
        }
    }

    fun shareDayEndPng(data: DayEndReportData) {
        runCatching { DayEndReportGenerator.shareAsPng(context, data) }
            .onFailure { err -> _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not export PNG report.")) } }
    }

    fun shareDayEndPdf(data: DayEndReportData) {
        runCatching { DayEndReportGenerator.shareAsPdf(context, data) }
            .onFailure { err -> _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not export PDF report.")) } }
    }

    fun updateProductPriceAndThresholds(
        productId: String,
        sellPriceCents: Long,
        lowStockBaseQty: Long,
        reorderBaseQty: Long
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts) return
        viewModelScope.launch {
            runCatching {
                posRepository.updateProductPriceAndThresholds(productId, sellPriceCents, lowStockBaseQty, lowStockBaseQty)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Updated selling price & low stock alert.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not update product pricing.")) }
            }
        }
    }

    fun applyMassPriceUpdates(updates: List<Pair<String, Long>>) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts || updates.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                posRepository.applyMassPriceUpdates(updates)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Applied bulk price updates to ${updates.size} product(s).") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not apply mass price updates.")) }
            }
        }
    }

    fun upsertAdjustmentReason(name: String, type: String, description: String) {
        if (!ensureWritable()) return
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val r = posRepository.upsertAdjustmentReason(name, type, description)
                _uiState.update { it.copy(statusMessage = "Saved adjustment reason '${r.name}'.") }
            }
        }
    }

    fun recordBatchAdjustment(
        batchId: String,
        isIncrease: Boolean,
        qtyMilli: Long,
        reasonId: String?,
        reasonName: String,
        notes: String
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches || qtyMilli <= 0L) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.recordBatchAdjustment(batchId, isIncrease, qtyMilli, reasonId, reasonName, notes, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Batch adjustment recorded & audited.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not record batch adjustment.")) }
            }
        }
    }

    fun reverseBatchAdjustment(adjustmentId: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.reverseBatchAdjustment(adjustmentId, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Adjustment reversed & batch restored.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not reverse batch adjustment.")) }
            }
        }
    }

    fun upsertReturnReason(name: String) {
        if (!ensureWritable()) return
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val r = posRepository.upsertReturnReason(name)
                _uiState.update { it.copy(statusMessage = "Saved return reason '${r.name}'.") }
            }
        }
    }

    fun recordReturnOut(
        batchId: String,
        qtyMilli: Long,
        supplierId: String?,
        reasonId: String?,
        reasonName: String,
        createSupplierCredit: Boolean,
        notes: String
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches || qtyMilli <= 0L) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.recordReturnOut(batchId, qtyMilli, supplierId, reasonId, reasonName, createSupplierCredit, notes, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Supplier Return Out recorded from batch.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not record supplier return.")) }
            }
        }
    }

    fun addSupplierCreditNote(
        supplierId: String?,
        invoiceId: String?,
        amountCents: Long,
        reasonName: String,
        notes: String
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSupplierIntake || amountCents <= 0L) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.addSupplierCreditNote(supplierId, invoiceId, amountCents, reasonName, notes, userId)
                _uiState.update { it.copy(statusMessage = "Supplier credit note saved.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not save supplier credit note.")) }
            }
        }
    }

    fun markCreditNoteSettled(noteId: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessTransactions) return
        viewModelScope.launch {
            runCatching {
                posRepository.markCreditNoteSettled(noteId)
                _uiState.update { it.copy(statusMessage = "Credit note marked CLEARED.") }
            }
        }
    }

    fun addSupplierInvoicePayment(
        invoiceId: String,
        amountCents: Long,
        method: String,
        reference: String,
        paidAt: Long = System.currentTimeMillis()
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSupplierIntake || amountCents <= 0L) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.addSupplierInvoicePayment(invoiceId, amountCents, method, reference, userId, paidAt)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Supplier installment payment recorded.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not record supplier payment.")) }
            }
        }
    }

    fun recordCustomerCreditNote(
        saleId: String,
        items: List<CustomerReturnItemDraft>,
        reasonName: String,
        notes: String,
        refundPaidImmediately: Boolean
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canProcessCustomerReturns) {
            _uiState.update { it.copy(statusMessage = "Cashiers are not permitted to process returns.") }
            return
        }
        if (items.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                val note = posRepository.recordCustomerCreditNote(saleId, items, reasonName, notes, refundPaidImmediately, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Customer Credit Note ${note.noteNumber} issued.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not issue customer credit note.")) }
            }
        }
    }

    fun dispatchStockTransfer(
        destinationBranchName: String,
        destinationBranchCode: String,
        carrierDriver: String,
        vehicleReg: String,
        notes: String,
        lines: List<TransferDispatchLineDraft>
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches || lines.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                val tr = posRepository.dispatchStockTransfer(destinationBranchName, destinationBranchCode, carrierDriver, vehicleReg, notes, lines, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Dispatched transfer ${tr.reference} (${lines.size} batch lot(s)).") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not dispatch stock transfer.")) }
            }
        }
    }

    fun logIncomingStockTransfer(
        sourceBranchName: String,
        sourceBranchCode: String,
        referenceNumber: String,
        carrierDriver: String,
        vehicleReg: String,
        notes: String,
        lines: List<IncomingTransferLineDraft>
    ) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches || lines.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                val tr = posRepository.logIncomingStockTransfer(sourceBranchName, sourceBranchCode, referenceNumber, carrierDriver, vehicleReg, notes, lines, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Received transfer ${tr.reference} into active FIFO batches.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not log incoming transfer.")) }
            }
        }
    }

    fun confirmOutgoingTransferDelivery(transferId: String, receivedLines: List<TransferReceiveLineDraft>, inspectionNotes: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.confirmOutgoingTransferDelivery(transferId, receivedLines, inspectionNotes, userId)
                _uiState.update { it.copy(statusMessage = "Transfer delivery confirmed.") }
            }
        }
    }

    fun cancelStockTransfer(transferId: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessStockAndBatches) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.cancelStockTransfer(transferId, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Transfer recalled & batches restored.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not recall stock transfer.")) }
            }
        }
    }

    fun printStockSummary(data: StockSummaryPrintData) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueStockSummaryPrint(data)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not print stock summary.")) }
            }
        }
    }

    fun printStockReconcileSheet(title: String, items: List<StockReconcileItemData>) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueStockReconcilePrint(title, items)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not print reconcile sheet.")) }
            }
        }
    }

    fun printReorderSlip(items: List<ReorderPrintItemData>, totalEstCents: Long, currencyCode: String) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueReorderSlipPrint(items, totalEstCents, currencyCode)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not print reorder slip.")) }
            }
        }
    }

    fun printProductLabel(data: ProductLabelPrintData) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueProductLabelPrint(data)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not print product label.")) }
            }
        }
    }

    fun completeSale(
        cartItems: List<UiCartItem>,
        paymentMethod: String,
        currencyCode: String,
        exchangeRate: Double,
        tenderedDisplayCents: Long? = null,
        discountDisplayCents: Long = 0L,
        onSuccess: () -> Unit = {}
    ) {
        if (!ensureWritable()) return
        if (cartItems.isEmpty() || checkoutInProgress) return
        checkoutInProgress = true
        viewModelScope.launch {
            try {
                runCatching {
                    val cfg = reportsDao.getDeviceConfig() ?: error("Device must be configured before making sales.")
                    val user = _uiState.value.activeUser ?: error("Please sign in again before checking out.")
                    val shift = salesDao.getOpenShift() ?: ShiftEntity(
                        id = UUID.randomUUID().toString(),
                        companyId = cfg.companyId,
                        branchId = cfg.branchId,
                        terminalId = cfg.terminalId,
                        openedBy = user.id,
                        openingFloatCents = 5000L,
                        openedAt = System.currentTimeMillis()
                    ).also { salesDao.insertShift(it) }

                    val lines = cartItems.map {
                        PosCartLineDraft(
                            productId = it.product.id,
                            baseQtySold = it.baseGrams,
                            inputQtyMilli = (it.inputQtyDisplay * 1000.0).roundToLong(),
                            inputUomCode = it.massUnitCode,
                            unitPriceCents = it.product.sellPriceCents,
                            overrideLineTotalCents = it.overrideLineTotalUsdCents
                        )
                    }
                    val discountUsdCents = CurrencyConverter.toBaseUsdCents(discountDisplayCents, exchangeRate)
                    val netTotalUsdCents = (cartItems.sumOf { it.lineTotalUsdCents } - discountUsdCents).coerceAtLeast(0L)
                    val tenderedUsdCents = tenderedDisplayCents?.let { CurrencyConverter.toBaseUsdCents(it, exchangeRate) }

                    val sale = posRepository.completeSale(
                        shiftId = shift.id,
                        cashierId = user.id,
                        cashierName = user.fullName,
                        cartLines = lines,
                        payments = listOf(
                            PaymentDraft(
                                method = paymentMethod,
                                amountCents = netTotalUsdCents,
                                tenderedCents = tenderedUsdCents
                            )
                        ),
                        discountCents = discountUsdCents,
                        currencyCode = currencyCode,
                        exchangeRate = exchangeRate
                    )

                    val target = _uiState.value.printerSettings.toPrinterTargetOrNull()
                    val printNote = if (!_uiState.value.appPreferences.autoPrintReceipt) {
                        " (auto-print off, queued)"
                    } else if (target != null) {
                        val printed = printerService.flushPrintQueue(target)
                        if (printed > 0) " & printed" else " (print queued, printer offline)"
                    } else {
                        " (receipt queued)"
                    }

                    _uiState.update {
                        it.copy(
                            statusMessage = "Transaction ${sale.receiptNumber} recorded$printNote",
                            printJobs = reportsDao.getRecentPrintJobs()
                        )
                    }
                    scheduleReportsRefresh(_uiState.value.reportDaysBack)
                    onSuccess()
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            statusMessage = friendlyErrorMessage(
                                err,
                                "Could not complete checkout. Please check the cart and try again."
                            )
                        )
                    }
                }
            } finally {
                checkoutInProgress = false
            }
        }
    }

    fun voidSale(saleId: String, reason: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canVoidSales) {
            _uiState.update { it.copy(statusMessage = "Cashiers are not permitted to void sales.") }
            return
        }
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-cashier-1"
                posRepository.voidSale(saleId, reason.ifBlank { "Voided by operator" }, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Transaction voided & FIFO batches restored.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not void this transaction.")) }
            }
        }
    }

    fun receiveSupplierInvoice(
        supplierId: String?,
        newSupplierName: String? = null,
        invoiceNumber: String,
        lines: List<SupplierInvoiceLineDraft>,
        notes: String,
        amountPaidCents: Long,
        paymentMethod: String,
        paymentReference: String,
        discountCents: Long = 0L
    ) {
        if (!ensureWritable()) return
        if (lines.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-cashier-1"
                val now = System.currentTimeMillis()
                posRepository.receiveSupplierInvoice(
                    supplierId = supplierId,
                    newSupplierName = newSupplierName,
                    invoiceNumber = invoiceNumber.trim(),
                    invoiceDate = now,
                    receivedAt = now,
                    lines = lines,
                    notes = notes.trim(),
                    amountPaidCents = amountPaidCents,
                    paymentMethod = paymentMethod,
                    paymentReference = paymentReference,
                    discountCents = discountCents,
                    userId = userId
                )
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update {
                    it.copy(statusMessage = "Invoice $invoiceNumber posted -> ${lines.size} FIFO batch(es) created.")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not post supplier invoice.")) }
            }
        }
    }

    fun addSupplier(name: String, phone: String, notes: String) {
        if (!ensureWritable()) return
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val sup = posRepository.addSupplier(name, phone, notes)
                _uiState.update { it.copy(statusMessage = "Supplier '${sup.name}' saved offline.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not save supplier.")) }
            }
        }
    }

    fun recordSpoilage(productId: String, lossGramsOrMilli: Long, reason: String) {
        if (!ensureWritable()) return
        if (lossGramsOrMilli <= 0L) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-cashier-1"
                posRepository.recordSpoilage(productId, lossGramsOrMilli, reason.ifBlank { "Trim/Spoilage" }, userId)
                scheduleReportsRefresh(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Recorded spoilage/trim deduction against oldest FIFO batch.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not record spoilage deduction.")) }
            }
        }
    }

    fun createBackup(externalTreeUri: Uri? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                val rec = backupManager.createBackup(
                    triggerType = if (externalTreeUri != null) "USB_EXPORT" else "MANUAL",
                    externalDirectoryUri = externalTreeUri,
                    keepCount = _uiState.value.appPreferences.backupRetentionCount
                )
                var cloudNote = ""
                if (externalTreeUri == null && _uiState.value.appPreferences.autoBackupCloud) {
                    val zipFile = backupManager.getInternalBackupFile(rec.fileName)
                    if (zipFile != null) {
                        val up = syncClient.uploadDatabaseBackup(
                            zipFile = zipFile,
                            schemaVersion = rec.schemaVersion,
                            checksumSha256 = rec.checksumSha256,
                            triggerType = "MANUAL"
                        )
                        if (up.isSuccess) {
                            appPreferencesStore.markCloudBackupSuccess()
                            cloudNote = " & uploaded to Portal!"
                        }
                    }
                }
                val baseLabel = if (externalTreeUri != null) {
                    "Exported backup to USB/SD: ${rec.fileName} (${rec.sizeBytes / 1024} KB)"
                } else {
                    "Backup saved: ${rec.fileName} (${rec.sizeBytes / 1024} KB)$cloudNote"
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        backups = reportsDao.getRecentBackups(),
                        statusMessage = baseLabel
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = friendlyErrorMessage(err, "Could not create backup. Please check storage and try again.")) }
            }
        }
    }

    fun uploadBackupToCloud() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                val rec = backupManager.createBackup(
                    triggerType = "MANUAL_CLOUD",
                    externalDirectoryUri = null,
                    keepCount = _uiState.value.appPreferences.backupRetentionCount
                )
                val zipFile = backupManager.getInternalBackupFile(rec.fileName)
                    ?: error("Local snapshot ZIP could not be read.")
                val uploadedName = syncClient.uploadDatabaseBackup(
                    zipFile = zipFile,
                    schemaVersion = rec.schemaVersion,
                    checksumSha256 = rec.checksumSha256,
                    triggerType = "MANUAL_CLOUD"
                ).getOrThrow()
                appPreferencesStore.markCloudBackupSuccess()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        backups = reportsDao.getRecentBackups(),
                        statusMessage = "Uploaded DB backup to Online Portal: $uploadedName (${rec.sizeBytes / 1024} KB)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        backups = runCatching { reportsDao.getRecentBackups() }.getOrDefault(it.backups),
                        statusMessage = friendlyErrorMessage(err, "Could not upload database backup to the Online Portal.")
                    )
                }
            }
        }
    }

    fun restoreSavedBackup(backup: LocalBackupEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = backupManager.restoreBackupRecord(backup)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (result.isSuccess) {
                        "Restored ${backup.fileName}! Close & reopen app to reload restored data."
                    } else {
                        friendlyErrorMessage(result.exceptionOrNull(), "Could not restore the selected backup.")
                    }
                )
            }
        }
    }

    fun exportSavedBackup(backup: LocalBackupEntity, destUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = backupManager.exportBackupRecordToUri(backup, destUri)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (result.isSuccess) {
                        "Exported ${backup.fileName} cleanly."
                    } else {
                        friendlyErrorMessage(result.exceptionOrNull(), "Could not export backup file to that folder.")
                    }
                )
            }
        }
    }

    fun deleteSavedBackup(backup: LocalBackupEntity) {
        viewModelScope.launch {
            runCatching {
                backupManager.deleteBackup(backup)
                _uiState.update {
                    it.copy(
                        backups = reportsDao.getRecentBackups(),
                        statusMessage = "Deleted local backup ${backup.fileName}."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not delete local backup.")) }
            }
        }
    }

    fun restoreBackup(zipUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = backupManager.restoreFromZipUri(zipUri)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (result.isSuccess) {
                        "Backup restored! Restart the app to reload restored records."
                    } else {
                        friendlyErrorMessage(result.exceptionOrNull(), "Could not restore backup from that ZIP file.")
                    }
                )
            }
        }
    }

    fun savePrinterSettings(settings: PrinterSettings) {
        val currentProfiles = _uiState.value.printerProfiles
        val defaultProfile = currentProfiles.firstOrNull { it.isDefault }
        val updatedProfiles = if (defaultProfile != null) {
            currentProfiles.map { if (it.id == defaultProfile.id) it.copy(settings = settings) else it }
        } else {
            listOf(PrinterProfile("printer-default-1", "Primary Receipt Printer", settings, isDefault = true))
        }
        printerSettingsStore.saveProfiles(updatedProfiles)
        printerSettingsStore.save(settings)
        viewModelScope.launch {
            val cfg = reportsDao.getDeviceConfig()
            if (cfg != null && cfg.printerWidthMm != settings.paperWidthMm) {
                reportsDao.updatePrinterWidthMm(settings.paperWidthMm)
            }
            _uiState.update {
                it.copy(
                    printerSettings = settings,
                    printerProfiles = printerSettingsStore.loadProfiles(),
                    deviceConfig = reportsDao.getDeviceConfig(),
                    statusMessage = "Printer settings saved (${settings.paperWidthMm}mm, ${settings.transportType})."
                )
            }
        }
    }

    fun savePrinterProfile(profile: PrinterProfile, makeDefault: Boolean) {
        val current = _uiState.value.printerProfiles
        val exists = current.any { it.id == profile.id }
        val baseList = if (exists) {
            current.map { if (it.id == profile.id) profile else it }
        } else {
            current + profile
        }
        val finalDefault = makeDefault || profile.isDefault || baseList.none { it.isDefault }
        val normalized = if (finalDefault) {
            baseList.map { it.copy(isDefault = it.id == profile.id) }
        } else {
            baseList
        }
        printerSettingsStore.saveProfiles(normalized)
        val activeDefault = normalized.firstOrNull { it.isDefault } ?: normalized.first()
        viewModelScope.launch {
            val cfg = reportsDao.getDeviceConfig()
            if (cfg != null && cfg.printerWidthMm != activeDefault.settings.paperWidthMm) {
                reportsDao.updatePrinterWidthMm(activeDefault.settings.paperWidthMm)
            }
            _uiState.update {
                it.copy(
                    printerProfiles = printerSettingsStore.loadProfiles(),
                    printerSettings = activeDefault.settings,
                    deviceConfig = reportsDao.getDeviceConfig(),
                    statusMessage = "Saved printer '${profile.name}'${if (finalDefault) " as Default Printer" else ""}."
                )
            }
        }
    }

    fun setDefaultPrinterProfile(profileId: String) {
        val current = _uiState.value.printerProfiles
        val target = current.firstOrNull { it.id == profileId } ?: return
        val updated = current.map { it.copy(isDefault = it.id == profileId) }
        printerSettingsStore.saveProfiles(updated)
        viewModelScope.launch {
            val cfg = reportsDao.getDeviceConfig()
            if (cfg != null && cfg.printerWidthMm != target.settings.paperWidthMm) {
                reportsDao.updatePrinterWidthMm(target.settings.paperWidthMm)
            }
            _uiState.update {
                it.copy(
                    printerProfiles = printerSettingsStore.loadProfiles(),
                    printerSettings = target.settings,
                    deviceConfig = reportsDao.getDeviceConfig(),
                    statusMessage = "Default receipt printer switched to '${target.name}'."
                )
            }
        }
    }

    fun deletePrinterProfile(profileId: String) {
        val current = _uiState.value.printerProfiles
        if (current.size <= 1) {
            _uiState.update { it.copy(statusMessage = "At least one printer profile is required.") }
            return
        }
        val remaining = current.filterNot { it.id == profileId }
        val ensuredDefault = if (remaining.any { it.isDefault }) remaining else remaining.mapIndexed { i, p -> p.copy(isDefault = i == 0) }
        printerSettingsStore.saveProfiles(ensuredDefault)
        val activeDefault = ensuredDefault.firstOrNull { it.isDefault } ?: ensuredDefault.first()
        _uiState.update {
            it.copy(
                printerProfiles = printerSettingsStore.loadProfiles(),
                printerSettings = activeDefault.settings,
                statusMessage = "Removed printer profile."
            )
        }
    }

    fun testPrint() {
        viewModelScope.launch {
            runCatching {
                posRepository.queueTestPrintJob()
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Test print failed.")) }
            }
        }
    }

    fun reprintSale(saleId: String) {
        viewModelScope.launch {
            posRepository.requeueSaleReceipt(saleId)
            flushPrintQueueInternal()
        }
    }

    fun flushPrintQueue() {
        viewModelScope.launch { flushPrintQueueInternal() }
    }

    fun clearPrintQueue() {
        viewModelScope.launch {
            runCatching {
                posRepository.clearPrintQueue()
                _uiState.update {
                    it.copy(
                        printJobs = reportsDao.getRecentPrintJobs(),
                        statusMessage = "Print queue deleted."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = friendlyErrorMessage(err, "Could not delete print queue.")) }
            }
        }
    }

    private suspend fun flushPrintQueueInternal() {
        val target = _uiState.value.printerSettings.toPrinterTargetOrNull()
        if (target == null) {
            _uiState.update {
                it.copy(
                    printJobs = reportsDao.getRecentPrintJobs(),
                    statusMessage = "Print job queued - configure a Bluetooth/LAN/USB printer first."
                )
            }
            return
        }
        if (target is PrinterTarget.BluetoothMac) {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            if (adapter == null) {
                _uiState.update {
                    it.copy(
                        printJobs = reportsDao.getRecentPrintJobs(),
                        isBluetoothSupported = false,
                        isBluetoothEnabled = false,
                        statusMessage = "Bluetooth is not supported on this device."
                    )
                }
                return
            }
            if (!adapter.isEnabled) {
                _uiState.update {
                    it.copy(
                        printJobs = reportsDao.getRecentPrintJobs(),
                        isBluetoothSupported = true,
                        isBluetoothEnabled = false,
                        statusMessage = "Bluetooth is turned OFF. Turn on Bluetooth in Printer Settings to print."
                    )
                }
                return
            }
        }
        val printed = printerService.flushPrintQueue(target)
        _uiState.update {
            it.copy(
                printJobs = reportsDao.getRecentPrintJobs(),
                statusMessage = if (printed > 0) "Sent $printed job(s) to printer." else "Printer unreachable; job kept in queue."
            )
        }
    }

    fun refreshBluetoothStatus() {
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        _uiState.update {
            it.copy(
                isBluetoothSupported = adapter != null,
                isBluetoothEnabled = adapter?.isEnabled == true
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun loadPairedBluetoothDevices() {
        viewModelScope.launch {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            val devices = withContext(Dispatchers.IO) {
                runCatching {
                    adapter?.bondedDevices?.map {
                        PairedBtDeviceUi(name = it.name ?: "Unnamed Printer", mac = it.address, isPaired = true)
                    } ?: emptyList()
                }.getOrDefault(emptyList())
            }
            _uiState.update {
                it.copy(
                    pairedBtDevices = devices,
                    isBluetoothSupported = adapter != null,
                    isBluetoothEnabled = adapter?.isEnabled == true
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startBluetoothScan() {
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        if (adapter == null) {
            _uiState.update {
                it.copy(
                    isBluetoothSupported = false,
                    isBluetoothEnabled = false,
                    isScanningBluetooth = false,
                    statusMessage = "Bluetooth is not available on this device."
                )
            }
            return
        }
        if (!adapter.isEnabled) {
            _uiState.update {
                it.copy(
                    isBluetoothSupported = true,
                    isBluetoothEnabled = false,
                    isScanningBluetooth = false,
                    statusMessage = "Bluetooth is OFF. Turn on Bluetooth and try scanning again."
                )
            }
            return
        }

        loadPairedBluetoothDevices()
        stopBluetoothDiscovery()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        val mac = dev?.address ?: return
                        val devName = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth Device"
                        val bonded = runCatching { dev.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                        _uiState.update { cur ->
                            val existing = cur.pairedBtDevices
                            if (existing.any { it.mac.equals(mac, ignoreCase = true) }) {
                                cur
                            } else {
                                cur.copy(
                                    pairedBtDevices = existing + PairedBtDeviceUi(
                                        name = devName,
                                        mac = mac,
                                        isPaired = bonded
                                    )
                                )
                            }
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _uiState.update { it.copy(isScanningBluetooth = false) }
                        stopBluetoothDiscovery()
                    }
                }
            }
        }

        btDiscoveryReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        val started = runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        }.getOrDefault(false)

        _uiState.update {
            it.copy(
                isBluetoothSupported = true,
                isBluetoothEnabled = true,
                isScanningBluetooth = started,
                statusMessage = if (started) {
                    "Scanning for nearby Bluetooth printers..."
                } else {
                    "Could not start nearby Bluetooth scan. Loaded paired printers."
                }
            )
        }
        if (!started) {
            stopBluetoothDiscovery()
            return
        }
        btScanJob = viewModelScope.launch {
            delay(12_000L)
            stopBluetoothDiscovery()
            _uiState.update { it.copy(isScanningBluetooth = false) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBluetoothDiscovery() {
        btScanJob?.cancel()
        btScanJob = null
        btDiscoveryReceiver?.let { rcv ->
            runCatching { context.unregisterReceiver(rcv) }
        }
        btDiscoveryReceiver = null
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        runCatching {
            if (adapter?.isDiscovering == true) adapter.cancelDiscovery()
        }
    }

    override fun onCleared() {
        stopBluetoothDiscovery()
        super.onCleared()
    }

    fun pairWithPortal(portalUrl: String, pairingCode: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = syncClient.pairWithPortal(portalUrl, pairingCode)
            result.onSuccess { p ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        deviceConfig = reportsDao.getDeviceConfig(),
                        statusMessage = "Paired to ${p.companyName} (${p.branchCode}-${p.terminalCode}) & synced catalog!"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = friendlyErrorMessage(err, "Could not pair with Online Portal. Check your Portal URL and pairing code.")) }
            }
        }
    }

    fun syncNow() {
        WorkManager.getInstance(context)
            .enqueue(OneTimeWorkRequestBuilder<SummarySyncWorker>().build())
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val subRes = syncClient.pingSubscription()
            syncClient.pushSyncedStaff()
            val catalogRes = syncClient.pullCatalogDelta()
            val updatedCfg = reportsDao.getDeviceConfig()
            val sub = subRes.getOrNull()
            val grabbedNote = if (sub != null && sub.grabbedTokenCodes.isNotEmpty()) {
                " Auto-grabbed token ${sub.grabbedTokenCodes.joinToString()}!"
            } else {
                ""
            }
            val msg = when {
                catalogRes.isSuccess -> "Portal synced: ${catalogRes.getOrDefault(0)} catalog updates.$grabbedNote"
                sub != null -> "Subscription synced (${sub.status}).$grabbedNote"
                else -> "Summary upload queued (offline or portal unreachable)."
            }
            _uiState.update { it.copy(isBusy = false, statusMessage = msg, deviceConfig = updatedCfg) }
        }
    }

    fun pingSubscriptionStatus() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = syncClient.pingSubscription()
            val cfg = reportsDao.getDeviceConfig()
            res.onSuccess { sub ->
                val msg = if (sub.grabbedTokenCodes.isNotEmpty()) {
                    "Auto-grabbed Portal token ${sub.grabbedTokenCodes.joinToString()} (+${sub.appliedDays} days)! Subscription is ${sub.status} (${sub.daysRemaining}d left)."
                } else {
                    val tokenTag = if (sub.latestTokenCode.isNotBlank()) " [Token: ${sub.latestTokenCode}]" else ""
                    "Subscription synced (${sub.status})$tokenTag: ${sub.daysRemaining} day(s) left (${sub.graceDaysRemaining}d grace window)."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        deviceConfig = cfg,
                        statusMessage = msg
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = friendlyErrorMessage(err, "Portal sync is offline right now. Local data stays safe."))
                }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private suspend fun ensureDefaultSystemRoles() {
        val cfg = reportsDao.getDeviceConfig() ?: return
        val existing = catalogDao.getAllUsersOnce()
        val now = System.currentTimeMillis()
        val toSave = mutableListOf<UserEntity>()

        existing.forEach { u ->
            var next = u
            if (next.username.isBlank()) {
                val mapped = when (next.id) {
                    "user-owner-1" -> "owner"
                    "user-sysadmin-1" -> "sysadmin"
                    "user-manager-1" -> "manager"
                    "user-supervisor-1" -> "supervisor"
                    "user-teller-1" -> "cashier"
                    else -> next.fullName.lowercase().replace(Regex("[^a-z0-9]+"), ".").trim('.').ifBlank { next.id }
                }
                next = next.copy(username = mapped)
            }
            if (next.id != RECOVERY_USER_ID && !PortalPasswordHasher.isDjangoHash(next.pinHash) && next.pinHash.isNotBlank()) {
                val upgradedHash = withContext(Dispatchers.Default) { PortalPasswordHasher.hash(next.pinHash) }
                next = next.copy(pinHash = upgradedHash, updatedAt = now)
            }
            if (next != u) {
                toSave += next
            }
        }

        if (existing.none { it.isTenantCreator }) {
            val creatorCandidate = existing.firstOrNull {
                UserRole.fromRaw(it.role) == UserRole.OWNER &&
                    cfg.ownerEmail.isNotBlank() &&
                    it.username.equals(cfg.ownerEmail.trim(), ignoreCase = true)
            } ?: existing.firstOrNull {
                UserRole.fromRaw(it.role) == UserRole.OWNER && it.id.startsWith("user-owner-")
            }
            if (creatorCandidate != null && !creatorCandidate.isTenantCreator) {
                toSave += creatorCandidate.copy(
                    isTenantCreator = true,
                    syncToPortal = true,
                    updatedAt = now
                )
            }
        }

        if (existing.none { UserRole.fromRaw(it.role) == UserRole.OWNER }) {
            val ownerHash = withContext(Dispatchers.Default) { PortalPasswordHasher.hash("9999") }
            toSave += UserEntity("user-owner-1", cfg.companyId, cfg.branchId, "owner", "Rudo Mupfumi", UserRole.OWNER.name, ownerHash, true, now, syncToPortal = true, isTenantCreator = true)
        }
        if (existing.none { UserRole.fromRaw(it.role) == UserRole.SYSTEM_ADMIN }) {
            val adminHash = withContext(Dispatchers.Default) { PortalPasswordHasher.hash("8888") }
            toSave += UserEntity("user-sysadmin-1", cfg.companyId, cfg.branchId, "sysadmin", "System Admin", UserRole.SYSTEM_ADMIN.name, adminHash, true, now)
        }
        if (toSave.isNotEmpty()) {
            catalogDao.upsertUsers(toSave)
        }
    }

    private suspend fun ensureDefaultCurrenciesAndMassUnits() {
        val now = System.currentTimeMillis()
        if (catalogDao.getActiveCurrencies().isEmpty()) {
            catalogDao.upsertCurrencies(
                listOf(
                    CurrencyEntity("USD", "US Dollar", "$", 1.0, isBase = true, isActive = true, updatedAt = now),
                    CurrencyEntity("ZWG", "Zimbabwe Gold", "ZiG", 27.50, isBase = false, isActive = true, updatedAt = now),
                    CurrencyEntity("ZAR", "South African Rand", "R", 18.20, isBase = false, isActive = true, updatedAt = now)
                )
            )
        }
        if (catalogDao.getActiveMassUnits().isEmpty()) {
            catalogDao.upsertMassUnits(
                listOf(
                    MassUnitEntity("KGS", "Kilograms (KGS)", 1000.0, isDefaultPos = true, isActive = true, updatedAt = now),
                    MassUnitEntity("G", "Grams (G)", 1.0, isDefaultPos = false, isActive = true, updatedAt = now),
                    MassUnitEntity("LBS", "Pounds (LBS)", 453.59237, isDefaultPos = false, isActive = true, updatedAt = now),
                    MassUnitEntity("BOX_20KG", "20kg Carton", 20000.0, isDefaultPos = false, isActive = true, updatedAt = now),
                    MassUnitEntity("PIECE", "Piece (PCS)", 1000.0, isDefaultPos = false, isActive = true, updatedAt = now)
                )
            )
        } else if (catalogDao.getActiveMassUnits().none { it.code.equals("PIECE", ignoreCase = true) }) {
            catalogDao.upsertMassUnit(
                MassUnitEntity("PIECE", "Piece (PCS)", 1000.0, isDefaultPos = false, isActive = true, updatedAt = now)
            )
        }
        if (inventoryDao.getAdjustmentReasons().isEmpty()) {
            inventoryDao.upsertAdjustmentReasons(
                listOf(
                    AdjustmentReasonEntity("adj-reason-cycle", "Cycle Count Reconciliation", "BOTH", "Physical cold-room stock count difference", now),
                    AdjustmentReasonEntity("adj-reason-trim", "Butchery Trim / Bone Loss", "DECREASE", "Deboning, fat trim and moisture loss", now),
                    AdjustmentReasonEntity("adj-reason-spoil", "Cooler Spoilage", "DECREASE", "Chiller fault or past shelf-life", now),
                    AdjustmentReasonEntity("adj-reason-carcass", "Carcass Breakup Yield", "INCREASE", "Yield gain from primal carcass breaking", now),
                    AdjustmentReasonEntity("adj-reason-promo", "Sampling / Promo", "DECREASE", "Customer tasting or promotional sample", now)
                )
            )
        }
        if (inventoryDao.getReturnReasons().isEmpty()) {
            inventoryDao.upsertReturnReasons(
                listOf(
                    ReturnReasonEntity("ret-reason-temp", "Off-Spec Temperature", now),
                    ReturnReasonEntity("ret-reason-expiry", "Short Expiry on Arrival", now),
                    ReturnReasonEntity("ret-reason-pack", "Damaged Vacuum Packaging", now),
                    ReturnReasonEntity("ret-reason-wrong", "Wrong Cut Delivered", now),
                    ReturnReasonEntity("ret-reason-cust", "Customer Quality Return", now)
                )
            )
        }
    }

    private suspend fun ensureDefaultPortalUrl() {
        val cfg = reportsDao.getDeviceConfig() ?: return
        if (cfg.deviceToken.isBlank() && (cfg.apiBaseUrl.isBlank() || cfg.apiBaseUrl.contains("localhost:8072"))) {
            reportsDao.updateApiBaseUrl("https://primecuts.freshstock.co.zw")
        }
    }

    private suspend fun seedInitialDemoIfEmpty() {
        if (reportsDao.getDeviceConfig() != null) return
        val now = System.currentTimeMillis()
        val companyId = "11111111-1111-1111-1111-111111111111"
        val branchId = "22222222-2222-2222-2222-222222222222"
        val terminalId = "33333333-3333-3333-3333-333333333333"

        reportsDao.saveDeviceConfig(
            DeviceConfigEntity(
                companyId = companyId,
                companyName = "Prime Cuts Butchery Ltd",
                branchId = branchId,
                branchCode = "BR01",
                branchName = "Central Market Branch",
                terminalId = terminalId,
                terminalCode = "T01",
                apiBaseUrl = "https://primecuts.freshstock.co.zw"
            )
        )
        val demoUsers = withContext(Dispatchers.Default) {
            listOf(
                UserEntity("user-owner-1", companyId, branchId, "owner", "Rudo Mupfumi", UserRole.OWNER.name, PortalPasswordHasher.hash("9999"), true, now, syncToPortal = true, isTenantCreator = true),
                UserEntity("user-sysadmin-1", companyId, branchId, "sysadmin", "System Admin", UserRole.SYSTEM_ADMIN.name, PortalPasswordHasher.hash("8888"), true, now),
                UserEntity("user-manager-1", companyId, branchId, "manager", "Tendai Moyo", UserRole.BRANCH_MANAGER.name, PortalPasswordHasher.hash("1234"), true, now),
                UserEntity("user-supervisor-1", companyId, branchId, "supervisor", "Chipo Banda", UserRole.SUPERVISOR.name, PortalPasswordHasher.hash("2222"), true, now),
                UserEntity("user-teller-1", companyId, branchId, "cashier", "Tafadzwa Ncube", UserRole.TELLER.name, PortalPasswordHasher.hash("0000"), true, now)
            )
        }
        catalogDao.upsertUsers(demoUsers)
        catalogDao.upsertDepartments(
            listOf(
                DepartmentEntity("dept-meats", companyId, "Fresh Meats", 1, now),
                DepartmentEntity("dept-poultry", companyId, "Poultry & Birds", 2, now),
                DepartmentEntity("dept-deli", companyId, "Processed & Deli", 3, now)
            )
        )
        catalogDao.upsertCategories(
            listOf(
                CategoryEntity("cat-beef", companyId, "Beef", 1, now, "dept-meats"),
                CategoryEntity("cat-pork", companyId, "Pork", 2, now, "dept-meats"),
                CategoryEntity("cat-poultry", companyId, "Poultry", 3, now, "dept-poultry"),
                CategoryEntity("cat-sausage", companyId, "Sausages", 4, now, "dept-deli")
            )
        )
        catalogDao.upsertProducts(
            listOf(
                ProductEntity("prod-tbone", companyId, "cat-beef", "BEEF-TBONE", "2000001001", "Beef T-Bone Steak", "Grade A bone-in loin cut, chilled", "KG", 1150L, null, 0, 10000L, 25000L, true, now),
                ProductEntity("prod-mince", companyId, "cat-beef", "BEEF-MINCE", "2000001002", "Lean Beef Mince", "Freshly ground 90/10 chuck mince", "KG", 890L, null, 0, 15000L, 35000L, true, now),
                ProductEntity("prod-pork", companyId, "cat-pork", "PORK-CHOPS", "2000001003", "Pork Loin Chops", "Center-cut bone-in pork chops", "KG", 780L, null, 0, 8000L, 20000L, true, now),
                ProductEntity("prod-chicken", companyId, "cat-poultry", "CHICK-BREAST", "2000001004", "Chicken Breasts", "Skinless chilled chicken fillet", "KG", 650L, null, 0, 12000L, 30000L, true, now),
                ProductEntity("prod-boerewors", companyId, "cat-sausage", "SAUS-WORS", "2000001005", "Traditional Boerewors", "Coarse beef & spice coil", "KG", 950L, null, 0, 10000L, 25000L, true, now),
                ProductEntity("prod-brisket", companyId, "cat-beef", "BEEF-BRISKET", "2000001006", "Prime Beef Brisket", "Slow-roast trim-ready brisket", "KG", 980L, null, 0, 10000L, 25000L, true, now)
            )
        )
        inventoryDao.upsertSuppliers(
            listOf(
                SupplierEntity("sup-highland", companyId, "Highland Abattoir", "+263 77 100 2200", "", "Primary beef & pork carcass supplier", true, now),
                SupplierEntity("sup-valley", companyId, "Valley Farms Coldchain", "+263 77 300 4400", "", "Boxed poultry & offals", true, now)
            )
        )
    }

    private suspend fun ensureRecoveryAccount() {
        val cfg = reportsDao.getDeviceConfig()
        val now = System.currentTimeMillis()
        val existing = catalogDao.getUserById(RECOVERY_USER_ID)
        val alreadyProvisioned = existing != null &&
            existing.isActive &&
            existing.username.equals(RECOVERY_EMAIL, ignoreCase = true) &&
            PortalPasswordHasher.isDjangoHash(existing.pinHash)
        if (!alreadyProvisioned) {
            val hashedRecovery = withContext(Dispatchers.Default) { PortalPasswordHasher.hash(RECOVERY_PASSWORD) }
            val desired = UserEntity(
                id = RECOVERY_USER_ID,
                companyId = cfg?.companyId ?: "comp-default",
                branchId = cfg?.branchId ?: "branch-default",
                username = RECOVERY_EMAIL,
                fullName = "Avail Recovery Admin",
                role = UserRole.SYSTEM_ADMIN.name,
                pinHash = hashedRecovery,
                isActive = true,
                updatedAt = now,
                syncToPortal = false,
                isTenantCreator = false
            )
            catalogDao.upsertUser(desired)
        }
    }

    companion object {
        const val RECOVERY_USER_ID = "user-recovery-avail"
        const val RECOVERY_EMAIL = "info@avail.co.zw"
        const val LEGACY_RECOVERY_EMAIL = "info@freshstock.co.zw"
        const val RECOVERY_PASSWORD = "recusantm181103F."
    }
}
