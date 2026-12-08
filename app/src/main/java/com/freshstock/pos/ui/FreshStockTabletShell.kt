package com.freshstock.pos.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.freshstock.pos.BuildConfig
import com.freshstock.pos.R
import com.freshstock.pos.data.csv.CsvDataset
import com.freshstock.pos.data.csv.CsvImportMode
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.StockTransferEntity
import com.freshstock.pos.domain.fifo.CurrencyConverter
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.domain.repository.CustomerReturnItemDraft
import com.freshstock.pos.domain.repository.IncomingTransferLineDraft
import com.freshstock.pos.domain.repository.SupplierInvoiceLineDraft
import com.freshstock.pos.domain.repository.TransferDispatchLineDraft
import com.freshstock.pos.domain.repository.TransferReceiveLineDraft
import com.freshstock.pos.domain.subscription.SubscriptionSnapshot
import com.freshstock.pos.domain.subscription.SubscriptionStatus
import com.freshstock.pos.preferences.AppPreferences
import com.freshstock.pos.printing.DayEndReportData
import com.freshstock.pos.printing.PrinterProfile
import com.freshstock.pos.printing.PrinterSettings
import com.freshstock.pos.printing.ProductLabelPrintData
import com.freshstock.pos.printing.ReorderPrintItemData
import com.freshstock.pos.printing.ReportPeriodMode
import com.freshstock.pos.printing.StockReconcileItemData
import com.freshstock.pos.printing.StockSummaryPrintData
import com.freshstock.pos.ui.components.FreshAlertItem
import com.freshstock.pos.ui.components.FreshSweetConfirmDialog
import com.freshstock.pos.ui.components.FreshSweetToastBanner
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.SweetAlertType
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.screens.BatchesManagementPane
import com.freshstock.pos.ui.screens.DashboardPane
import com.freshstock.pos.ui.screens.ExpensesPane
import com.freshstock.pos.ui.screens.ExportImportPane
import com.freshstock.pos.ui.screens.OfflineReportsPane
import com.freshstock.pos.ui.screens.PosCounterPane
import com.freshstock.pos.ui.screens.ProductsManagementPane
import com.freshstock.pos.ui.screens.ProfileUsersPane
import kotlinx.coroutines.delay
import com.freshstock.pos.ui.screens.RoleBadge
import com.freshstock.pos.ui.screens.SalesPane
import com.freshstock.pos.ui.screens.SettingsHubPane
import com.freshstock.pos.ui.screens.StockManagementPane
import com.freshstock.pos.ui.screens.SupplierIntakePane
import com.freshstock.pos.ui.screens.TransactionsPane
import com.freshstock.pos.ui.theme.FreshStockColors
import kotlinx.coroutines.launch

enum class TabletTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
    POS("POS Counter", Icons.Rounded.PointOfSale),
    PRODUCTS("Products", Icons.Rounded.Category),
    STOCK("Stock", Icons.Rounded.Inventory2),
    BATCHES("Batches", Icons.Rounded.Layers),
    INVOICES("Receiving Invoices", Icons.Rounded.Receipt),
    EXPENSES("Expenses", Icons.Rounded.Payments),
    SALES("Sales", Icons.Rounded.Sell),
    TRANSACTIONS("Transactions", Icons.AutoMirrored.Rounded.ReceiptLong),
    REPORTS("Reports", Icons.Rounded.Assessment),
    EXPORT_IMPORT("Export/Import", Icons.Rounded.ImportExport),
    SETTINGS("Settings", Icons.Rounded.Settings),
    PROFILE("Users & Profile", Icons.Rounded.Person)
}

data class UiCartItem(
    val product: ProductEntity,
    val baseGrams: Long,
    val inputQtyDisplay: Double,
    val massUnitCode: String,
    val overrideLineTotalUsdCents: Long? = null,
    val overrideDisplayTotalCents: Long? = null
) {
    val lineTotalUsdCents: Long
        get() = overrideLineTotalUsdCents ?: UomConverter.computeLineTotalCents(baseGrams, product.sellPriceCents)

    fun displayTotalCents(ratePerUsd: Double): Long =
        overrideDisplayTotalCents ?: CurrencyConverter.toDisplayCents(lineTotalUsdCents, ratePerUsd)
}

internal fun shouldShowSubscriptionNavPill(sub: SubscriptionSnapshot): Boolean =
    sub.status != SubscriptionStatus.ACTIVE || sub.daysRemaining < 4

@Composable
fun FreshStockTabletShell(
    state: PosUiState,
    onSelectTab: (TabletTab) -> Unit,
    onSaveDatasetCsv: (CsvDataset) -> Unit,
    onShareDatasetCsv: (CsvDataset) -> Unit,
    onPickImportCsv: (CsvDataset) -> Unit,
    onDismissCsvImportPreview: () -> Unit,
    onConfirmCsvImport: (CsvImportMode) -> Unit,
    onSwitchUserCredentials: (String, String) -> Boolean,
    onLogout: () -> Unit,
    onUpdateOwnProfile: (String, String, String) -> Unit,
    onSaveUserAccount: (String?, String, String, UserRole, String, Boolean, Boolean) -> Unit,
    onToggleUserPortalSync: (String, Boolean) -> Unit,
    onResetUserPassword: (String, String) -> Unit,
    onSavePreferences: (AppPreferences) -> Unit,
    onSaveCompanyDetails: (String, String, String, String, String, String, String) -> Unit,
    onPickCompanyLogo: () -> Unit = {},
    onClearCompanyLogo: () -> Unit = {},
    onSetDefaultCurrency: (String) -> Unit,
    onCheckout: (List<UiCartItem>, String, String, Double, Long?, Long, () -> Unit) -> Unit,
    onSaveProduct: (String?, String, String, String?, String?, String?, String, String, Int) -> Unit,
    onSaveCategory: (String?, String, Int?) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onAdjustStock: (String, Long, Long, String) -> Unit,
    onMarkBatchExpired: (String) -> Unit,
    onPostInvoice: (String?, String?, String, List<SupplierInvoiceLineDraft>, String, Long, String, String, Long) -> Unit,
    onAddFollowUpPayment: (String, Long, String, String, Long) -> Unit,
    onAddSupplier: (String, String, String) -> Unit,
    onRecordSpoilage: (String, Long, String) -> Unit,
    onUpdateStockSettings: (String, Long, Long, Long, Boolean) -> Unit,
    onSaveExpense: (String?, String, String, String, Long, Long, String, String, Long, String, Boolean, String, Int, Boolean, Long) -> Unit,
    onAddExpensePayment: (String, Long, String, String, Long) -> Unit,
    onUpdateExpenseRecurrence: (String, Boolean, String, Int, Boolean, String) -> Unit,
    onSaveExpenseCategory: (String?, String, String) -> Unit,
    onDeleteExpenseCategory: (String) -> Unit,
    onDismissAlert: (FreshAlertItem) -> Unit,
    onRestoreDismissedAlerts: () -> Unit,
    onSelectDayEndDate: (Long) -> Unit,
    onSelectReportPeriod: (ReportPeriodMode, Int, Int, Int) -> Unit = { _, _, _, _ -> },
    onPrintPeriodicReport: (ReportPeriodMode, Int, Int, Int) -> Unit = { _, _, _, _ -> },
    onPrintDayEnd: (DayEndReportData) -> Unit,
    onShareDayEndPng: (DayEndReportData) -> Unit,
    onShareDayEndPdf: (DayEndReportData) -> Unit,
    onApplyMassPrices: (List<Pair<String, Long>>) -> Unit,
    onSaveAdjustmentReason: (String, String, String) -> Unit,
    onRecordBatchAdjustment: (String, Boolean, Long, String?, String, String) -> Unit,
    onReverseBatchAdjustment: (String) -> Unit,
    onRecordReturnOut: (String, Long, String?, String?, String, Boolean, String) -> Unit,
    onAddSupplierCreditNote: (String?, String?, Long, String, String) -> Unit,
    onMarkCreditNoteSettled: (String) -> Unit,
    onIssueCreditNote: (String, List<CustomerReturnItemDraft>, String, String, Boolean) -> Unit,
    onDispatchTransfer: (String, String, String, String, String, List<TransferDispatchLineDraft>) -> Unit,
    onLogIncomingTransfer: (String, String, String, String, String, String, List<IncomingTransferLineDraft>) -> Unit,
    onConfirmTransferDelivery: (String, List<TransferReceiveLineDraft>, String) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onPrintStockSummary: (StockSummaryPrintData) -> Unit,
    onPrintStockReconcile: (String, List<StockReconcileItemData>) -> Unit,
    onPrintReorderSlip: (List<ReorderPrintItemData>, Long, String) -> Unit,
    onPrintProductLabel: (ProductLabelPrintData) -> Unit,
    onSaveCurrency: (String, String, String, Double, Boolean) -> Unit,
    onSaveMassUnit: (String, String, Double, Boolean, Boolean) -> Unit,
    onChangeReportRange: (Int) -> Unit,
    onReprintSale: (String) -> Unit,
    onVoidSale: (String, String) -> Unit,
    onCreateLocalBackup: () -> Unit,
    onUploadCloudBackupNow: () -> Unit = {},
    onExportBackupExternal: () -> Unit,
    onRestoreBackupFile: () -> Unit,
    onRestoreSavedBackup: (LocalBackupEntity) -> Unit,
    onExportSavedBackup: (LocalBackupEntity) -> Unit,
    onDeleteSavedBackup: (LocalBackupEntity) -> Unit,
    onSavePrinterProfile: (PrinterProfile, Boolean) -> Unit,
    onSetDefaultPrinter: (String) -> Unit,
    onDeletePrinterProfile: (String) -> Unit,
    onCheckBtState: () -> Unit = {},
    onRefreshBtDevices: () -> Unit,
    onTestPrint: () -> Unit,
    onFlushPrintQueue: () -> Unit,
    onClearPrintQueue: () -> Unit = {},
    onPairPortal: (String, String) -> Unit,
    onSyncNow: () -> Unit,
    onPingSubscription: () -> Unit,
    onDismissStatus: () -> Unit
) {
    val permissions = state.permissions
    var isSidebarExpanded by remember { mutableStateOf(true) }
    var openReceiveInvoiceModalRequest by remember { mutableStateOf(false) }
    val activeTab = state.activeTab
    var showSwitchDialog by remember { mutableStateOf(false) }
    var showUserDropdown by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val allowedNavTabs = remember(state.activeRole) {
        when (state.activeRole) {
            UserRole.SYSTEM_ADMIN, UserRole.OWNER, UserRole.BRANCH_MANAGER -> listOf(
                TabletTab.DASHBOARD,
                TabletTab.POS,
                TabletTab.PRODUCTS,
                TabletTab.STOCK,
                TabletTab.BATCHES,
                TabletTab.INVOICES,
                TabletTab.EXPENSES,
                TabletTab.SALES,
                TabletTab.TRANSACTIONS,
                TabletTab.REPORTS,
                TabletTab.EXPORT_IMPORT,
                TabletTab.SETTINGS
            )
            UserRole.SUPERVISOR -> listOf(
                TabletTab.DASHBOARD,
                TabletTab.POS,
                TabletTab.PRODUCTS,
                TabletTab.STOCK,
                TabletTab.BATCHES,
                TabletTab.INVOICES,
                TabletTab.EXPENSES,
                TabletTab.SALES,
                TabletTab.TRANSACTIONS,
                TabletTab.REPORTS
            )
            UserRole.TELLER -> listOf(
                TabletTab.POS,
                TabletTab.TRANSACTIONS
            )
        }
    }

    LaunchedEffect(allowedNavTabs) {
        if (activeTab != TabletTab.PROFILE && activeTab !in allowedNavTabs) {
            onSelectTab(allowedNavTabs.firstOrNull() ?: TabletTab.POS)
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            toastMessage = msg
            onDismissStatus()
        }
    }
    LaunchedEffect(toastMessage) {
        if (!toastMessage.isNullOrBlank()) {
            delay(3600L)
            toastMessage = null
        }
    }

    val sidebarWidth by animateDpAsState(
        targetValue = if (isSidebarExpanded) 236.dp else 76.dp,
        label = "sidebarWidth"
    )
    val currency = state.deviceConfig?.currencyCode ?: "USD"
    val pendingPrints = state.printJobs.count { it.status != "PRINTED" }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = (activeTab == TabletTab.POS),
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = FreshStockColors.NavyDark,
                modifier = Modifier.width(280.dp)
            ) {
                NavigationContent(
                    allowedNavTabs = allowedNavTabs,
                    activeTab = activeTab,
                    expanded = true,
                    activeUserName = state.activeUser?.fullName ?: "Operator",
                    activeRoleLabel = state.activeRole.label,
                    showCollapseButton = false,
                    onToggleExpand = {},
                    onSelectTab = { tab ->
                        onSelectTab(tab)
                        scope.launch { drawerState.close() }
                    }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = Color.Transparent
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FreshStockColors.ScreenBackdropBrush)
                    .padding(padding)
            ) {
                // On POS Counter: HIDE sidebar (hamburger icon only!). Show collapsible sidebar on Management screens.
                if (activeTab != TabletTab.POS) {
                    Surface(
                        color = FreshStockColors.NavyDark,
                        modifier = Modifier.width(sidebarWidth).fillMaxHeight()
                    ) {
                        NavigationContent(
                            allowedNavTabs = allowedNavTabs,
                            activeTab = activeTab,
                            expanded = isSidebarExpanded,
                            activeUserName = state.activeUser?.fullName ?: "Operator",
                            activeRoleLabel = state.activeRole.label,
                            showCollapseButton = true,
                            onToggleExpand = { isSidebarExpanded = !isSidebarExpanded },
                            onSelectTab = onSelectTab
                        )
                    }
                }

                // Main Content Area
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Header Bar
                    Surface(
                        color = FreshStockColors.GlassSurface,
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // On POS Counter (where sidebar is hidden), show the Hamburger icon to open Drawer.
                                // On all other views, navigation toggle lives inside the sidebar itself.
                                if (activeTab == TabletTab.POS) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Menu,
                                            contentDescription = "Open Navigation Menu",
                                            tint = FreshStockColors.NavyDark
                                        )
                                    }
                                }

                                Column {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = activeTab.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = FreshStockColors.NavyDark
                                        )
                                        Surface(color = FreshStockColors.GreenSoft, shape = ContinuousRoundedCornerShape(999.dp)) {
                                            Text(
                                                text = state.deviceConfig?.companyName ?: "FreshStock POS",
                                                color = FreshStockColors.GreenOnSoft,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${state.deviceConfig?.branchCode ?: "BR01"} - ${state.deviceConfig?.branchName ?: "Main Branch"} • Offline-First",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.TextSecondary
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                val sub = state.subscriptionSnapshot
                                if (shouldShowSubscriptionNavPill(sub)) {
                                    val subDateText = remember(sub.expiresAtMs) {
                                        java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.US).format(java.util.Date(sub.expiresAtMs))
                                    }
                                    val (pillBg, pillFg, pillText) = when (sub.status) {
                                        SubscriptionStatus.ACTIVE -> Triple(
                                            FreshStockColors.WarningSoft,
                                            FreshStockColors.WarningAmber,
                                            "Sub: ${sub.daysRemaining}d left (Exp $subDateText)"
                                        )
                                        SubscriptionStatus.GRACE -> Triple(
                                            FreshStockColors.WarningSoft,
                                            FreshStockColors.WarningAmber,
                                            "Grace: ${sub.graceDaysRemaining}d left"
                                        )
                                        SubscriptionStatus.READ_ONLY -> Triple(
                                            FreshStockColors.ErrorSoft,
                                            FreshStockColors.ErrorRed,
                                            "READ-ONLY"
                                        )
                                    }
                                    Surface(
                                        color = pillBg,
                                        shape = ContinuousRoundedCornerShape(999.dp),
                                        onClick = {
                                            if (permissions.canAccessSettings) onSelectTab(TabletTab.SETTINGS) else onPingSubscription()
                                        }
                                    ) {
                                        Text(
                                            text = pillText,
                                            color = pillFg,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                if (pendingPrints > 0) {
                                    Surface(color = FreshStockColors.WarningSoft, shape = ContinuousRoundedCornerShape(8.dp)) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = FreshStockColors.WarningAmber, modifier = Modifier.size(16.dp))
                                            Text(
                                                "$pendingPrints Print Queued",
                                                color = FreshStockColors.WarningAmber,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                                // User Dropdown (no role badge): Profile, Switch Account, Logout with confirmation
                                Box {
                                    OutlinedButton(
                                        onClick = { showUserDropdown = true },
                                        shape = ContinuousRoundedCornerShape(10.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = FreshStockColors.NavyDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = state.activeUser?.fullName ?: "Operator",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = FreshStockColors.NavyDark,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Account Menu",
                                            tint = FreshStockColors.NavyDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showUserDropdown,
                                        onDismissRequest = { showUserDropdown = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("My Profile & Accounts") },
                                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                            onClick = {
                                                showUserDropdown = false
                                                onSelectTab(TabletTab.PROFILE)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Switch Account") },
                                            leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                            onClick = {
                                                showUserDropdown = false
                                                showSwitchDialog = true
                                            }
                                        )
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Logout", color = FreshStockColors.ErrorRed, fontWeight = FontWeight.SemiBold) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.Logout,
                                                    contentDescription = null,
                                                    tint = FreshStockColors.ErrorRed
                                                )
                                            },
                                            onClick = {
                                                showUserDropdown = false
                                                showLogoutConfirm = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                        when (activeTab) {
                            TabletTab.DASHBOARD -> DashboardPane(
                                operatorName = state.activeUser?.fullName ?: "Operator",
                                companyName = state.deviceConfig?.companyName ?: "FreshStock POS",
                                branchName = state.deviceConfig?.branchName ?: "Main Branch",
                                permissions = permissions,
                                currencyCode = currency,
                                subscriptionSnapshot = state.subscriptionSnapshot,
                                kpi = state.kpiSummary,
                                shrinkageSummary = state.shrinkageSummary,
                                customerReturnsCents = state.customerReturnsCents,
                                valuations = state.valuations,
                                products = state.allProducts,
                                batches = state.batches,
                                dismissedAlerts = state.dismissedAlerts,
                                expiryWarningDays = state.appPreferences.expiryWarningDays,
                                paymentBreakdown = state.paymentBreakdown,
                                productSales = state.productSales,
                                recentSales = state.recentSales,
                                saleItems = state.saleItems,
                                onOpenPos = { onSelectTab(TabletTab.POS) },
                                onOpenInvoices = { onSelectTab(TabletTab.INVOICES) },
                                onOpenStock = { onSelectTab(TabletTab.STOCK) },
                                onSyncNow = onSyncNow,
                                onOpenSubscriptionSettings = {
                                    if (permissions.canAccessSettings) onSelectTab(TabletTab.SETTINGS)
                                    else onPingSubscription()
                                },
                                onDismissAlert = onDismissAlert,
                                onRestoreDismissedAlerts = onRestoreDismissedAlerts
                            )
                            TabletTab.POS -> PosCounterPane(
                                categories = state.categories,
                                products = state.products,
                                valuations = state.valuations,
                                currencies = state.currencies,
                                massUnits = state.massUnits,
                                defaultCurrencyCode = state.appPreferences.defaultCurrencyCode,
                                showMultiCurrency = state.appPreferences.showMultiCurrencyOnPos,
                                onCheckout = onCheckout
                            )
                            TabletTab.PRODUCTS -> ProductsManagementPane(
                                companyName = state.deviceConfig?.companyName ?: "FreshStock Butchery",
                                currencyCode = currency,
                                categories = state.categories,
                                products = state.allProducts,
                                onSaveProduct = onSaveProduct,
                                onSaveCategory = onSaveCategory,
                                onDeleteCategory = onDeleteCategory,
                                onPrintProductLabel = onPrintProductLabel,
                                onReceiveStock = if (permissions.canAccessSupplierIntake) {
                                    {
                                        openReceiveInvoiceModalRequest = true
                                        onSelectTab(TabletTab.INVOICES)
                                    }
                                } else {
                                    null
                                }
                            )
                            TabletTab.STOCK -> StockManagementPane(
                                permissions = permissions,
                                companyName = state.deviceConfig?.companyName ?: "FreshStock Butchery",
                                branchName = state.deviceConfig?.branchName ?: "Main Branch",
                                products = state.allProducts,
                                categories = state.categories,
                                suppliers = state.suppliers,
                                invoices = state.recentInvoices,
                                valuations = state.valuations,
                                batches = state.batches,
                                stockMovements = state.stockMovements,
                                adjustmentReasons = state.adjustmentReasons,
                                batchAdjustments = state.batchAdjustments,
                                returnReasons = state.returnReasons,
                                returnsOut = state.returnsOut,
                                creditNotes = state.creditNotes,
                                creditNoteItems = state.creditNoteItems,
                                stockTransfers = state.stockTransfers,
                                stockTransferItems = state.stockTransferItems,
                                currencyCode = currency,
                                onAdjustStock = onAdjustStock,
                                onUpdateStockSettings = onUpdateStockSettings,
                                onApplyMassPrices = onApplyMassPrices,
                                onSaveAdjustmentReason = onSaveAdjustmentReason,
                                onReverseBatchAdjustment = onReverseBatchAdjustment,
                                onAddSupplierCreditNote = onAddSupplierCreditNote,
                                onMarkCreditNoteSettled = onMarkCreditNoteSettled,
                                onDispatchTransfer = onDispatchTransfer,
                                onLogIncomingTransfer = onLogIncomingTransfer,
                                onConfirmTransferDelivery = onConfirmTransferDelivery,
                                onCancelTransfer = onCancelTransfer,
                                onPrintStockSummary = onPrintStockSummary,
                                onPrintStockReconcile = onPrintStockReconcile,
                                onPrintReorderSlip = onPrintReorderSlip,
                                onReceiveStock = if (permissions.canAccessSupplierIntake) {
                                    {
                                        openReceiveInvoiceModalRequest = true
                                        onSelectTab(TabletTab.INVOICES)
                                    }
                                } else {
                                    null
                                }
                            )
                            TabletTab.BATCHES -> BatchesManagementPane(
                                permissions = permissions,
                                companyName = state.deviceConfig?.companyName ?: "FreshStock Butchery",
                                batches = state.batches,
                                products = state.allProducts,
                                suppliers = state.suppliers,
                                adjustmentReasons = state.adjustmentReasons,
                                batchAdjustments = state.batchAdjustments,
                                returnReasons = state.returnReasons,
                                returnsOut = state.returnsOut,
                                currencyCode = currency,
                                expiryWarningDays = state.appPreferences.expiryWarningDays,
                                onMarkBatchExpired = onMarkBatchExpired,
                                onRecordBatchAdjustment = onRecordBatchAdjustment,
                                onRecordReturnOut = onRecordReturnOut,
                                onPrintBatchLabel = onPrintProductLabel
                            )
                            TabletTab.INVOICES -> SupplierIntakePane(
                                suppliers = state.suppliers,
                                products = state.allProducts,
                                batches = state.batches,
                                recentInvoices = state.recentInvoices,
                                invoiceItems = state.invoiceItems,
                                supplierPayments = state.supplierPayments,
                                massUnits = state.massUnits,
                                currencyCode = currency,
                                onPostInvoice = onPostInvoice,
                                onAddFollowUpPayment = onAddFollowUpPayment,
                                onAddSupplier = onAddSupplier,
                                onRecordSpoilage = onRecordSpoilage,
                                openReceiveModalSignal = openReceiveInvoiceModalRequest,
                                onConsumeReceiveModalSignal = { openReceiveInvoiceModalRequest = false }
                            )
                            TabletTab.EXPENSES -> ExpensesPane(
                                expenseCategories = state.expenseCategories,
                                expenses = state.expenses,
                                expensePayments = state.expensePayments,
                                currencyCode = currency,
                                onSaveExpense = onSaveExpense,
                                onAddExpensePayment = onAddExpensePayment,
                                onUpdateExpenseRecurrence = onUpdateExpenseRecurrence,
                                onSaveExpenseCategory = onSaveExpenseCategory,
                                onDeleteExpenseCategory = onDeleteExpenseCategory
                            )
                            TabletTab.SALES -> SalesPane(
                                permissions = permissions,
                                saleItems = state.saleItems,
                                baseCurrencyCode = currency
                            )
                            TabletTab.TRANSACTIONS -> TransactionsPane(
                                permissions = permissions,
                                recentSales = state.recentSales,
                                saleItems = state.saleItems,
                                payments = state.recentPayments,
                                stockMovements = state.stockMovements,
                                products = state.allProducts,
                                returnReasons = state.returnReasons,
                                baseCurrencyCode = currency,
                                onReprintSale = onReprintSale,
                                onVoidSale = onVoidSale,
                                onIssueCreditNote = onIssueCreditNote
                            )
                            TabletTab.REPORTS -> OfflineReportsPane(
                                permissions = permissions,
                                reportDaysBack = state.reportDaysBack,
                                kpi = state.kpiSummary,
                                shrinkageSummary = state.shrinkageSummary,
                                customerReturnsCents = state.customerReturnsCents,
                                productShrinkage = state.productShrinkage,
                                paymentBreakdown = state.paymentBreakdown,
                                productSales = state.productSales,
                                categoryBreakdown = state.categoryBreakdown,
                                cashierPerformance = state.cashierPerformance,
                                salesTrend = state.salesTrend,
                                valuations = state.valuations,
                                currencyCode = currency,
                                onChangeRange = onChangeReportRange,
                                onSyncNow = onSyncNow,
                                dayEndReport = state.dayEndReport,
                                dayEndDateMillis = state.dayEndDateMillis,
                                reportPeriodMode = state.dayEndPeriodMode,
                                reportYear = state.reportYear,
                                reportMonth = state.reportMonth,
                                reportDay = state.reportDay,
                                onSelectDayEndDate = onSelectDayEndDate,
                                onSelectReportPeriod = onSelectReportPeriod,
                                onPrintPeriodicReport = onPrintPeriodicReport,
                                onPrintDayEnd = onPrintDayEnd,
                                onShareDayEndPng = onShareDayEndPng,
                                onShareDayEndPdf = onShareDayEndPdf
                            )
                            TabletTab.EXPORT_IMPORT -> ExportImportPane(
                                productsCount = state.allProducts.size,
                                stockBatchesCount = state.batches.size,
                                salesItemsCount = state.saleItems.size,
                                transactionsCount = state.recentSales.size,
                                expensesCount = state.expenses.size,
                                isBusy = state.isBusy,
                                pendingImportPreview = state.pendingCsvImportPreview,
                                onSaveCsv = onSaveDatasetCsv,
                                onShareCsv = onShareDatasetCsv,
                                onPickImportCsv = onPickImportCsv,
                                onDismissImportPreview = onDismissCsvImportPreview,
                                onConfirmImport = onConfirmCsvImport
                            )
                            TabletTab.SETTINGS -> SettingsHubPane(
                                currencies = state.currencies,
                                massUnits = state.massUnits,
                                deviceConfig = state.deviceConfig,
                                subscriptionSnapshot = state.subscriptionSnapshot,
                                backups = state.backups,
                                printJobs = state.printJobs,
                                printerSettings = state.printerSettings,
                                printerProfiles = state.printerProfiles,
                                appPreferences = state.appPreferences,
                                pairedBtDevices = state.pairedBtDevices,
                                isBluetoothSupported = state.isBluetoothSupported,
                                isBluetoothEnabled = state.isBluetoothEnabled,
                                isScanningBluetooth = state.isScanningBluetooth,
                                onSavePreferences = onSavePreferences,
                                onSaveCompanyDetails = onSaveCompanyDetails,
                                onPickCompanyLogo = onPickCompanyLogo,
                                onClearCompanyLogo = onClearCompanyLogo,
                                onSetDefaultCurrency = onSetDefaultCurrency,
                                onSaveCurrency = onSaveCurrency,
                                onSaveMassUnit = onSaveMassUnit,
                                onCreateLocalBackup = onCreateLocalBackup,
                                onUploadCloudBackupNow = onUploadCloudBackupNow,
                                onExportBackupToExternal = onExportBackupExternal,
                                onRestoreBackupFromFile = onRestoreBackupFile,
                                onRestoreSavedBackup = onRestoreSavedBackup,
                                onExportSavedBackup = onExportSavedBackup,
                                onDeleteSavedBackup = onDeleteSavedBackup,
                                onSavePrinterProfile = onSavePrinterProfile,
                                onSetDefaultPrinter = onSetDefaultPrinter,
                                onDeletePrinterProfile = onDeletePrinterProfile,
                                onCheckBtState = onCheckBtState,
                                onRefreshBtDevices = onRefreshBtDevices,
                                onTestPrint = onTestPrint,
                                onFlushPrintQueue = onFlushPrintQueue,
                                onClearPrintQueue = onClearPrintQueue,
                                onPairPortal = onPairPortal,
                                onSyncNow = onSyncNow,
                                onPingSubscription = onPingSubscription
                            )
                            TabletTab.PROFILE -> ProfileUsersPane(
                                activeUser = state.activeUser,
                                activeRole = state.activeRole,
                                permissions = permissions,
                                canManagePortalSync = state.canManageAccountPortalSync,
                                allUsers = state.users,
                                onUpdateOwnProfile = onUpdateOwnProfile,
                                onOpenAccountSwitch = { showSwitchDialog = true },
                                onSaveUserAccount = onSaveUserAccount,
                                onToggleUserPortalSync = onToggleUserPortalSync,
                                onResetUserPassword = onResetUserPassword
                            )
                        }

                        // SweetAlert2-style floating notification toast
                        FreshSweetToastBanner(
                            message = toastMessage,
                            onDismiss = { toastMessage = null },
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    }
                }
            }
        }
    }

    if (showSwitchDialog) {
        val drafts = LocalModalDrafts.current
        var usernameInput by rememberModalDraft("switch_operator:username") { "" }
        var passwordInput by rememberModalDraft("switch_operator:password") { "" }
        var showPassword by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSwitchDialog = false },
            title = { Text("Switch Operator", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter username and password to switch operator session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = {
                            usernameInput = it
                            errorText = ""
                        },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorText = ""
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorText.isNotBlank()) {
                        Text(errorText, color = FreshStockColors.ErrorRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                    onClick = {
                        if (onSwitchUserCredentials(usernameInput, passwordInput)) {
                            drafts.clearPrefix("switch_operator:")
                            showSwitchDialog = false
                        } else {
                            errorText = "Invalid username or password"
                        }
                    }
                ) { Text("Sign In") }
            },
            dismissButton = { TextButton(onClick = { showSwitchDialog = false }) { Text("Cancel") } }
        )
    }

    if (showLogoutConfirm) {
        FreshSweetConfirmDialog(
            visible = true,
            type = SweetAlertType.QUESTION,
            title = "Are you sure?",
            message = "Do you want to log out of your current POS operator session?",
            confirmText = "Yes, Logout",
            confirmColor = FreshStockColors.ErrorRed,
            onConfirm = {
                showLogoutConfirm = false
                onLogout()
            },
            onDismiss = { showLogoutConfirm = false }
        )
    }
}

@Composable
private fun NavigationContent(
    allowedNavTabs: List<TabletTab>,
    activeTab: TabletTab,
    expanded: Boolean,
    activeUserName: String,
    activeRoleLabel: String,
    showCollapseButton: Boolean,
    onToggleExpand: () -> Unit,
    onSelectTab: (TabletTab) -> Unit
) {
    val navScrollState = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 10.dp, horizontal = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Pinned Brand Header (never scrolls away)
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Center
            ) {
                if (expanded) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = ContinuousRoundedCornerShape(10.dp),
                            color = FreshStockColors.BrandCream,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.freshstock_logo),
                                contentDescription = "FreshStock Logo",
                                contentScale = ContentScale.Crop
                            )
                        }
                        Text(
                            text = "FreshStock",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (showCollapseButton) {
                    IconButton(onClick = onToggleExpand) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ChevronLeft else Icons.Rounded.Menu,
                            contentDescription = if (expanded) "Collapse Sidebar" else "Expand Sidebar",
                            tint = Color.White
                        )
                    }
                }
            }

            HorizontalDivider(color = FreshStockColors.NavyMid, modifier = Modifier.padding(vertical = 4.dp))
        }

        // Independently Scrollable Nav Items with visible scrollbar
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .drawVerticalScrollbar(navScrollState, thumbColor = Color.White.copy(alpha = 0.35f), width = 4.dp)
                .verticalScroll(navScrollState)
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            allowedNavTabs.forEach { tab ->
                SidebarNavItem(
                    label = tab.label,
                    icon = tab.icon,
                    expanded = expanded,
                    selected = activeTab == tab,
                    onClick = { onSelectTab(tab) }
                )
            }
        }

        // Bottom-left software name and version badge
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HorizontalDivider(color = FreshStockColors.NavyMid)
            Surface(
                color = FreshStockColors.NavyMid,
                shape = ContinuousRoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
                ) {
                    Surface(
                        color = FreshStockColors.BrandCream,
                        shape = CircleShape,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.freshstock_logo),
                            contentDescription = "FreshStock POS",
                            contentScale = ContentScale.Crop
                        )
                    }
                    if (expanded) {
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "FreshStock POS",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = FreshStockColors.NavyMuted,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    icon: ImageVector,
    expanded: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) FreshStockColors.GreenPrimary else Color.Transparent
    val contentColor = if (selected) Color.White else FreshStockColors.NavyMuted

    Surface(
        color = bgColor,
        shape = ContinuousRoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(20.dp))
            if (expanded) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = label,
                    color = contentColor,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun SidebarProfileItem(
    fullName: String,
    roleLabel: String,
    expanded: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) FreshStockColors.GreenPrimary else FreshStockColors.NavyMid
    Surface(
        color = bgColor,
        shape = ContinuousRoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            Surface(
                color = FreshStockColors.GreenSoft,
                shape = CircleShape,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Person, contentDescription = "User & Profile Settings", tint = FreshStockColors.GreenOnSoft, modifier = Modifier.size(20.dp))
                }
            }
            if (expanded) {
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = fullName,
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = roleLabel,
                        color = FreshStockColors.NavyMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
