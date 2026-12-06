package com.freshstock.pos.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.freshstock.pos.backup.LocalBackupManager
import com.freshstock.pos.backup.LocalBackupWorker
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
import com.freshstock.pos.domain.repository.SupplierInvoiceLineDraft
import com.freshstock.pos.domain.repository.TransferDispatchLineDraft
import com.freshstock.pos.domain.repository.TransferReceiveLineDraft
import com.freshstock.pos.printing.DayEndReportData
import com.freshstock.pos.printing.DayEndReportGenerator
import com.freshstock.pos.ui.components.FreshAlertItem
import com.freshstock.pos.domain.subscription.SubscriptionPolicy
import com.freshstock.pos.domain.subscription.SubscriptionSnapshot
import com.freshstock.pos.preferences.AppPreferences
import com.freshstock.pos.preferences.AppPreferencesStore
import com.freshstock.pos.printing.PrinterProfile
import com.freshstock.pos.printing.PrinterSettings
import com.freshstock.pos.printing.PrinterSettingsStore
import com.freshstock.pos.printing.ProductLabelPrintData
import com.freshstock.pos.printing.ReorderPrintItemData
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
    val mac: String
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
    val dayEndReport: DayEndReportData? = null,
    val backups: List<LocalBackupEntity> = emptyList(),
    val printJobs: List<PrintJobEntity> = emptyList(),
    val printerSettings: PrinterSettings = PrinterSettings(),
    val printerProfiles: List<PrinterProfile> = emptyList(),
    val appPreferences: AppPreferences = AppPreferences(),
    val pairedBtDevices: List<PairedBtDeviceUi> = emptyList(),
    val statusMessage: String? = null,
    val isBusy: Boolean = false
) {
    val activeRole: UserRole
        get() = UserRole.fromRaw(activeUser?.role)

    val permissions: RolePermissions
        get() = RolePermissions.forRole(activeRole)

    val subscriptionSnapshot: SubscriptionSnapshot
        get() = SubscriptionPolicy.evaluate(
            subscriptionEndsAtMs = deviceConfig?.subscriptionEndsAt ?: 0L,
            gracePeriodDays = deviceConfig?.gracePeriodDays ?: SubscriptionPolicy.DEFAULT_GRACE_DAYS
        )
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
    private val syncClient: TabletSyncClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PosUiState(
            printerSettings = printerSettingsStore.load(),
            printerProfiles = printerSettingsStore.loadProfiles(),
            appPreferences = appPreferencesStore.load()
        )
    )
    val uiState: StateFlow<PosUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val existingCfg = reportsDao.getDeviceConfig()
            val needsSetup = existingCfg == null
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
                SummarySyncWorker.schedulePeriodic(context)
            }
            LocalBackupWorker.syncSchedule(context, _uiState.value.appPreferences.autoBackupDaily)
            observeDatabaseFlows()
            refreshAll()
            _uiState.update { it.copy(isInitializing = false, needsInitialSetup = needsSetup) }
        }
    }

    private fun ensureWritable(): Boolean {
        if (!_uiState.value.subscriptionSnapshot.isReadOnly) return true
        _uiState.update {
            it.copy(
                statusMessage = "Read-Only Mode: subscription and 1-month grace period expired. Sync or redeem a subscription key in Settings -> Config -> Portal."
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
            val ownerUser = UserEntity(
                id = "user-owner-${UUID.randomUUID().toString().take(8)}",
                companyId = finalCfg.companyId,
                branchId = finalCfg.branchId,
                username = cleanUser,
                fullName = request.ownerName.trim(),
                role = UserRole.OWNER.name,
                pinHash = request.password.trim(),
                isActive = true,
                updatedAt = now
            )
            catalogDao.upsertUser(ownerUser)
            ensureRecoveryAccount()
            ensureDefaultCurrenciesAndMassUnits()
            SummarySyncWorker.schedulePeriodic(context)

            val setupNote = if (regResult.isSuccess) {
                "Workspace '${finalCfg.companyName}' provisioned on Portal! 30-day starter subscription active."
            } else {
                "Workspace '${finalCfg.companyName}' created locally (30-day starter trial). Portal sync will auto-register when online."
            }

            refreshAll()
            val allUsers = catalogDao.getAllUsersOnce()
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
            SummarySyncWorker.schedulePeriodic(context)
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
            }
        }
        viewModelScope.launch {
            expenseDao.observeExpensePayments().collect { pays ->
                _uiState.update { it.copy(expensePayments = pays) }
                refreshOfflineReports(_uiState.value.reportDaysBack)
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
                        refreshOfflineReports(_uiState.value.reportDaysBack)
                    }
                }
            }
            refreshOfflineReports(_uiState.value.reportDaysBack)
            loadPairedBluetoothDevices()
        }
    }

    fun setReportDaysBack(daysBack: Int) {
        _uiState.update { it.copy(reportDaysBack = daysBack) }
        viewModelScope.launch { refreshOfflineReports(daysBack) }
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
        val trendBuckets = buildTrendBuckets(daysBack, startMs, endMs, rangeSales)
        val dayEnd = runCatching {
            posRepository.buildDayEndReportData(
                dateMillis = _uiState.value.dayEndDateMillis,
                generatedBy = _uiState.value.activeUser?.fullName ?: "Operator"
            )
        }.getOrNull()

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

    fun authenticateWithCredentials(username: String, password: String): UserEntity? {
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) return null

        // Built-in recovery account always available even if database users were locked/modified
        if (cleanUser.equals(RECOVERY_EMAIL, ignoreCase = true) && cleanPass == RECOVERY_PASSWORD) {
            val cfg = _uiState.value.deviceConfig
            val existingRecovery = _uiState.value.users.firstOrNull {
                it.id == RECOVERY_USER_ID || it.username.equals(RECOVERY_EMAIL, ignoreCase = true)
            }
            val recoveryUser = existingRecovery?.copy(isActive = true, role = UserRole.SYSTEM_ADMIN.name, pinHash = RECOVERY_PASSWORD)
                ?: UserEntity(
                    id = RECOVERY_USER_ID,
                    companyId = cfg?.companyId ?: "comp-default",
                    branchId = cfg?.branchId ?: "branch-default",
                    username = RECOVERY_EMAIL,
                    fullName = "Avail Recovery Admin",
                    role = UserRole.SYSTEM_ADMIN.name,
                    pinHash = RECOVERY_PASSWORD,
                    isActive = true,
                    updatedAt = System.currentTimeMillis()
                )
            viewModelScope.launch { ensureRecoveryAccount() }
            _uiState.update {
                it.copy(
                    activeUser = recoveryUser,
                    isAuthenticated = true,
                    statusMessage = "Signed in with Recovery Account (${recoveryUser.fullName})"
                )
            }
            return recoveryUser
        }

        val match = _uiState.value.users.firstOrNull {
            it.isActive &&
                it.username.equals(cleanUser, ignoreCase = true) &&
                it.pinHash == cleanPass
        }
        if (match != null) {
            _uiState.update {
                it.copy(
                    activeUser = match,
                    isAuthenticated = true,
                    statusMessage = "Signed in as ${match.fullName}"
                )
            }
        }
        return match
    }

    fun switchUserWithCredentials(username: String, password: String): Boolean =
        authenticateWithCredentials(username, password) != null

    fun logout() {
        _uiState.update {
            it.copy(
                isAuthenticated = false,
                activeUser = null
            )
        }
    }

    fun updateOwnProfile(username: String, fullName: String, newPassword: String) {
        if (!ensureWritable()) return
        val current = _uiState.value.activeUser ?: return
        val cleanUser = username.trim().lowercase()
        val cleanName = fullName.trim()
        val cleanPass = newPassword.trim()
        if (cleanUser.isBlank() || cleanName.isBlank() || cleanPass.length < 4) {
            _uiState.update { it.copy(statusMessage = "Username, full name, and a 4+ character password are required.") }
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
            val updated = current.copy(
                username = cleanUser,
                fullName = cleanName,
                pinHash = cleanPass,
                updatedAt = System.currentTimeMillis()
            )
            catalogDao.upsertUser(updated)
            _uiState.update { it.copy(activeUser = updated, statusMessage = "Profile updated for $cleanName.") }
        }
    }

    fun saveUserAccount(
        existingId: String?,
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        isActive: Boolean
    ) {
        if (!ensureWritable()) return
        val perms = _uiState.value.permissions
        if (!perms.canManageUsers) {
            _uiState.update { it.copy(statusMessage = "Only Owners, System Admins, and Branch Managers can manage user accounts.") }
            return
        }
        if (existingId == RECOVERY_USER_ID || username.trim().equals(RECOVERY_EMAIL, ignoreCase = true)) {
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
        val duplicateUsername = _uiState.value.users.any {
            it.id != existingId && it.username.equals(cleanUser, ignoreCase = true)
        }
        if (duplicateUsername) {
            _uiState.update { it.copy(statusMessage = "Another user already uses username '$cleanUser'.") }
            return
        }

        viewModelScope.launch {
            val existingUser = existingId?.let { catalogDao.getUserById(it) }
            if (existingUser != null && existingUser.id != _uiState.value.activeUser?.id &&
                !perms.canResetUserPasswords &&
                (UserRole.fromRaw(existingUser.role) == UserRole.OWNER || UserRole.fromRaw(existingUser.role) == UserRole.SYSTEM_ADMIN)
            ) {
                _uiState.update { it.copy(statusMessage = "Only Owner or System Admin can modify Owner/System Admin accounts.") }
                return@launch
            }
            val effectivePassword = if (
                existingUser != null &&
                existingUser.id != _uiState.value.activeUser?.id &&
                !perms.canResetUserPasswords
            ) {
                existingUser.pinHash
            } else {
                if (cleanPass.length < 4) {
                    _uiState.update { it.copy(statusMessage = "Password must be at least 4 characters.") }
                    return@launch
                }
                cleanPass
            }
            val cfg = reportsDao.getDeviceConfig() ?: return@launch
            val user = UserEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                companyId = cfg.companyId,
                branchId = cfg.branchId,
                username = cleanUser,
                fullName = cleanName,
                role = role.name,
                pinHash = effectivePassword,
                isActive = isActive,
                updatedAt = System.currentTimeMillis()
            )
            catalogDao.upsertUser(user)
            _uiState.update { it.copy(statusMessage = "Saved ${role.label}: $cleanName (@$cleanUser)") }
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
            val updated = target.copy(pinHash = cleanPass, updatedAt = System.currentTimeMillis())
            catalogDao.upsertUser(updated)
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
        appPreferencesStore.save(updated)
        LocalBackupWorker.syncSchedule(context, updated.autoBackupDaily)
        _uiState.update {
            it.copy(
                appPreferences = updated,
                statusMessage = "Preferences saved (Font: ${updated.fontSize.label})."
            )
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
            refreshOfflineReports(_uiState.value.reportDaysBack)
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Stock adjusted & logged.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Adjustment error: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Batch marked expired & deducted.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Batch error: ${err.message}") }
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
                posRepository.updateProductStockSettings(productId, sellPriceCents, lowStockBaseQty, reorderBaseQty, isActive)
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Updated stock price, thresholds & POS status.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Update failed: ${err.message}") }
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
                _uiState.update { it.copy(statusMessage = "Failed to save company details: ${err.message}") }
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
        autoMarkPaid: Boolean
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
                    userId = userId
                )
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Saved expense '${exp.item}' (${exp.status}).") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Expense error: ${err.message}") }
            }
        }
    }

    fun addExpensePayment(expenseId: String, amountCents: Long, method: String, reference: String) {
        if (!ensureWritable()) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-owner-1"
                posRepository.addExpensePayment(expenseId, amountCents, method, reference, userId)
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Expense payment recorded.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Payment error: ${err.message}") }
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
                _uiState.update { it.copy(statusMessage = "Recurrence update failed: ${err.message}") }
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
                _uiState.update { it.copy(statusMessage = "Category error: ${err.message}") }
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

    fun selectDayEndDate(dateMillis: Long) {
        _uiState.update { it.copy(dayEndDateMillis = dateMillis) }
        viewModelScope.launch {
            val report = runCatching {
                posRepository.buildDayEndReportData(dateMillis, _uiState.value.activeUser?.fullName ?: "Operator")
            }.getOrNull()
            _uiState.update { it.copy(dayEndReport = report) }
        }
    }

    fun printDayEndReport(data: DayEndReportData) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueDayEndPrint(data)
                val target = _uiState.value.printerSettings.toPrinterTargetOrNull()
                val note = if (target != null) {
                    val printed = printerService.flushPrintQueue(target)
                    if (printed > 0) "Day-End report printed." else "Day-End print queued (printer offline)."
                } else {
                    "Day-End print queued."
                }
                _uiState.update { it.copy(printJobs = reportsDao.getRecentPrintJobs(), statusMessage = note) }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Day-End print failed: ${err.message}") }
            }
        }
    }

    fun shareDayEndPng(data: DayEndReportData) {
        runCatching { DayEndReportGenerator.shareAsPng(context, data) }
            .onFailure { err -> _uiState.update { it.copy(statusMessage = "PNG export failed: ${err.message}") } }
    }

    fun shareDayEndPdf(data: DayEndReportData) {
        runCatching { DayEndReportGenerator.shareAsPdf(context, data) }
            .onFailure { err -> _uiState.update { it.copy(statusMessage = "PDF export failed: ${err.message}") } }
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
                posRepository.updateProductPriceAndThresholds(productId, sellPriceCents, lowStockBaseQty, reorderBaseQty)
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Updated product price & reorder thresholds.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Update failed: ${err.message}") }
            }
        }
    }

    fun applyMassPriceUpdates(updates: List<Pair<String, Long>>) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canManageProducts || updates.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                posRepository.applyMassPriceUpdates(updates)
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Applied bulk price updates to ${updates.size} product(s).") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Mass pricing failed: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Batch adjustment recorded & audited.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Adjustment error: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Adjustment reversed & batch restored.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Reversal error: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Supplier Return Out recorded from batch.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Return Out failed: ${err.message}") }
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
                _uiState.update { it.copy(statusMessage = "Credit note error: ${err.message}") }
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

    fun addSupplierInvoicePayment(invoiceId: String, amountCents: Long, method: String, reference: String) {
        if (!ensureWritable()) return
        if (!_uiState.value.permissions.canAccessSupplierIntake || amountCents <= 0L) return
        viewModelScope.launch {
            runCatching {
                val userId = _uiState.value.activeUser?.id ?: "user-manager-1"
                posRepository.addSupplierInvoicePayment(invoiceId, amountCents, method, reference, userId)
                _uiState.update { it.copy(statusMessage = "Supplier installment payment recorded.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Payment error: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Customer Credit Note ${note.noteNumber} issued.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Customer return error: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Dispatched transfer ${tr.reference} (${lines.size} batch lot(s)).") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Dispatch failed: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Received transfer ${tr.reference} into active FIFO batches.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Incoming transfer error: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Transfer recalled & batches restored.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Recall failed: ${err.message}") }
            }
        }
    }

    fun printStockSummary(data: StockSummaryPrintData) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueStockSummaryPrint(data)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Print failed: ${err.message}") }
            }
        }
    }

    fun printStockReconcileSheet(title: String, items: List<StockReconcileItemData>) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueStockReconcilePrint(title, items)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Print failed: ${err.message}") }
            }
        }
    }

    fun printReorderSlip(items: List<ReorderPrintItemData>, totalEstCents: Long, currencyCode: String) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueReorderSlipPrint(items, totalEstCents, currencyCode)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Print failed: ${err.message}") }
            }
        }
    }

    fun printProductLabel(data: ProductLabelPrintData) {
        viewModelScope.launch {
            runCatching {
                posRepository.queueProductLabelPrint(data)
                flushPrintQueueInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Label print failed: ${err.message}") }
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
        if (cartItems.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val cfg = reportsDao.getDeviceConfig() ?: error("Device not configured")
                val user = _uiState.value.activeUser ?: error("No active operator")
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Checkout failed: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Transaction voided & FIFO batches restored.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Void failed: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update {
                    it.copy(statusMessage = "Invoice $invoiceNumber posted -> ${lines.size} FIFO batch(es) created.")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Invoice error: ${err.message}") }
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
                _uiState.update { it.copy(statusMessage = "Supplier error: ${err.message}") }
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
                refreshOfflineReports(_uiState.value.reportDaysBack)
                _uiState.update { it.copy(statusMessage = "Recorded spoilage/trim deduction against oldest FIFO batch.") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Spoilage error: ${err.message}") }
            }
        }
    }

    fun createBackup(externalTreeUri: Uri? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                val rec = backupManager.createBackup(
                    triggerType = "MANUAL",
                    externalDirectoryUri = externalTreeUri,
                    keepCount = _uiState.value.appPreferences.backupRetentionCount
                )
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        backups = reportsDao.getRecentBackups(),
                        statusMessage = "Backup saved: ${rec.fileName} (${rec.sizeBytes / 1024} KB)"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "Backup failed: ${err.message}") }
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
                        "Restore failed: ${result.exceptionOrNull()?.message}"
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
                        "Export failed: ${result.exceptionOrNull()?.message}"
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
                _uiState.update { it.copy(statusMessage = "Delete backup failed: ${err.message}") }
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
                        "Restore failed: ${result.exceptionOrNull()?.message}"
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
                reportsDao.saveDeviceConfig(cfg.copy(printerWidthMm = settings.paperWidthMm))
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
                reportsDao.saveDeviceConfig(cfg.copy(printerWidthMm = activeDefault.settings.paperWidthMm))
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
                reportsDao.saveDeviceConfig(cfg.copy(printerWidthMm = target.settings.paperWidthMm))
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
                _uiState.update { it.copy(statusMessage = "Test print failed: ${err.message}") }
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
        val printed = printerService.flushPrintQueue(target)
        _uiState.update {
            it.copy(
                printJobs = reportsDao.getRecentPrintJobs(),
                statusMessage = if (printed > 0) "Sent $printed job(s) to printer." else "Printer unreachable; job kept in queue."
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun loadPairedBluetoothDevices() {
        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val devices = runCatching {
            btMgr?.adapter?.bondedDevices?.map {
                PairedBtDeviceUi(name = it.name ?: "Unnamed Printer", mac = it.address)
            } ?: emptyList()
        }.getOrDefault(emptyList())
        _uiState.update { it.copy(pairedBtDevices = devices) }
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
                _uiState.update { it.copy(isBusy = false, statusMessage = "Pairing failed: ${err.message}") }
            }
        }
    }

    fun syncNow() {
        WorkManager.getInstance(context)
            .enqueue(OneTimeWorkRequestBuilder<SummarySyncWorker>().build())
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val subRes = syncClient.pingSubscription()
            val catalogRes = syncClient.pullCatalogDelta()
            val updatedCfg = reportsDao.getDeviceConfig()
            val msg = when {
                catalogRes.isSuccess -> "Summary/stock upload queued, subscription refreshed & pulled ${catalogRes.getOrDefault(0)} catalog updates."
                subRes.isSuccess -> "Subscription synced (${subRes.getOrNull()?.status}); summary upload queued."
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
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        deviceConfig = cfg,
                        statusMessage = "Subscription verified (${sub.status}): ${sub.daysRemaining} day(s) left (${sub.graceDaysRemaining}d grace window)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Portal ping failed (offline?): ${err.message}")
                }
            }
        }
    }

    fun redeemSubscriptionKey(keyCode: String) {
        val cleanKey = keyCode.trim().uppercase()
        if (cleanKey.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = syncClient.redeemSubscriptionKey(cleanKey)
            val cfg = reportsDao.getDeviceConfig()
            res.onSuccess { sub ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        deviceConfig = cfg,
                        statusMessage = "${sub.planLabel} token redeemed (+${sub.appliedDays} days)! Subscription is now ${sub.status}."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = "Key activation failed: ${err.message}")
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
            if (u.username.isBlank()) {
                val mapped = when (u.id) {
                    "user-owner-1" -> "owner"
                    "user-sysadmin-1" -> "sysadmin"
                    "user-manager-1" -> "manager"
                    "user-supervisor-1" -> "supervisor"
                    "user-teller-1" -> "cashier"
                    else -> u.fullName.lowercase().replace(Regex("[^a-z0-9]+"), ".").trim('.').ifBlank { u.id }
                }
                toSave += u.copy(username = mapped)
            }
        }

        if (existing.none { UserRole.fromRaw(it.role) == UserRole.OWNER }) {
            toSave += UserEntity("user-owner-1", cfg.companyId, cfg.branchId, "owner", "Rudo Mupfumi", UserRole.OWNER.name, "9999", true, now)
        }
        if (existing.none { UserRole.fromRaw(it.role) == UserRole.SYSTEM_ADMIN }) {
            toSave += UserEntity("user-sysadmin-1", cfg.companyId, cfg.branchId, "sysadmin", "System Admin", UserRole.SYSTEM_ADMIN.name, "8888", true, now)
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
            reportsDao.saveDeviceConfig(cfg.copy(apiBaseUrl = "https://primecuts.freshstock.co.zw"))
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
        catalogDao.upsertUsers(
            listOf(
                UserEntity("user-owner-1", companyId, branchId, "owner", "Rudo Mupfumi", UserRole.OWNER.name, "9999", true, now),
                UserEntity("user-sysadmin-1", companyId, branchId, "sysadmin", "System Admin", UserRole.SYSTEM_ADMIN.name, "8888", true, now),
                UserEntity("user-manager-1", companyId, branchId, "manager", "Tendai Moyo", UserRole.BRANCH_MANAGER.name, "1234", true, now),
                UserEntity("user-supervisor-1", companyId, branchId, "supervisor", "Chipo Banda", UserRole.SUPERVISOR.name, "2222", true, now),
                UserEntity("user-teller-1", companyId, branchId, "cashier", "Tafadzwa Ncube", UserRole.TELLER.name, "0000", true, now)
            )
        )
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
        val desired = UserEntity(
            id = RECOVERY_USER_ID,
            companyId = cfg?.companyId ?: "comp-default",
            branchId = cfg?.branchId ?: "branch-default",
            username = RECOVERY_EMAIL,
            fullName = "Avail Recovery Admin",
            role = UserRole.SYSTEM_ADMIN.name,
            pinHash = RECOVERY_PASSWORD,
            isActive = true,
            updatedAt = now
        )
        if (existing == null || existing.pinHash != RECOVERY_PASSWORD || !existing.isActive || !existing.username.equals(RECOVERY_EMAIL, ignoreCase = true)) {
            catalogDao.upsertUser(desired)
        }
    }

    companion object {
        const val RECOVERY_USER_ID = "user-recovery-avail"
        const val RECOVERY_EMAIL = "info@freshstock.co.zw"
        const val RECOVERY_PASSWORD = "recusantm181103F"
    }
}
