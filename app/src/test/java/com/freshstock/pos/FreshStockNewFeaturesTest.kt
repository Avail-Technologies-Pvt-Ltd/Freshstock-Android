package com.freshstock.pos

import com.freshstock.pos.data.csv.CsvCodec
import com.freshstock.pos.data.local.dao.ProductStockValuationRow
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.UserEntity
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.domain.repository.computeReportPeriodWindow
import com.freshstock.pos.domain.security.PortalPasswordHasher
import com.freshstock.pos.domain.subscription.SubscriptionSnapshot
import com.freshstock.pos.domain.subscription.SubscriptionStatus
import com.freshstock.pos.preferences.AppPreferences
import com.freshstock.pos.preferences.evaluatePersistedSession
import com.freshstock.pos.printing.DayEndCashflowDetailRow
import com.freshstock.pos.printing.DayEndReportData
import com.freshstock.pos.printing.EscPosFormatter
import com.freshstock.pos.printing.ReportPeriodMode
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.UserRole
import com.freshstock.pos.ui.canManageAccountPortalSync
import com.freshstock.pos.ui.friendlyErrorMessage
import com.freshstock.pos.ui.isOtpCredentialValid
import com.freshstock.pos.ui.shouldShowSubscriptionNavPill
import com.freshstock.pos.ui.screens.subscriptionSettingsBadgeLabel
import com.freshstock.pos.ui.components.AlertKind
import com.freshstock.pos.ui.components.ModalDraftStore
import com.freshstock.pos.ui.components.buildFreshAlerts
import com.freshstock.pos.ui.components.formatAlertsForWhatsApp
import com.freshstock.pos.ui.components.localMillisToUtcDatePickerMillis
import com.freshstock.pos.ui.components.utcDatePickerMillisToLocalMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

class FreshStockNewFeaturesTest {

    @Test
    fun tellerCannotVoidOrProcessReturns() {
        val tellerPerms = RolePermissions.forRole(UserRole.TELLER)
        assertFalse(tellerPerms.canVoidSales)
        assertFalse(tellerPerms.canProcessCustomerReturns)

        val supPerms = RolePermissions.forRole(UserRole.SUPERVISOR)
        assertTrue(supPerms.canVoidSales)
        assertTrue(supPerms.canProcessCustomerReturns)
    }

    @Test
    fun pieceUomFormatsAsPiecesNotKg() {
        val label = UomConverter.formatBaseQty(5_000L, "PIECE")
        assertTrue(label.contains("pcs"))
        assertFalse(label.contains("kg"))
    }

    @Test
    fun expiryAlertsRespectWarningWindowAndDismissals() {
        val now = System.currentTimeMillis()
        val prod = ProductEntity(
            id = "prod-1",
            companyId = "comp-1",
            categoryId = "cat-1",
            sku = "CHK-1",
            barcode = null,
            name = "Whole Chicken",
            description = "Fresh whole bird",
            baseUom = "PIECE",
            sellPriceCents = 750L,
            taxRateBps = 0,
            lowStockBaseQty = 10_000L,
            reorderBaseQty = 20_000L,
            isActive = true,
            updatedAt = now
        )
        val valRow = ProductStockValuationRow(
            productId = "prod-1",
            productName = "Whole Chicken",
            productDescription = "Fresh whole bird",
            baseUom = "PIECE",
            sellPriceCents = 750L,
            lowStockBaseQty = 10_000L,
            reorderBaseQty = 20_000L,
            qtyOnHandMilli = 5_000L,
            stockCostValueCents = 2500L,
            stockRetailValueCents = 3750L,
            activeBatchCount = 1
        )
        val batchExpiringIn10d = InventoryBatchEntity(
            id = "batch-10d",
            companyId = "comp-1",
            branchId = "br-1",
            productId = "prod-1",
            sourceType = "SUPPLIER_INVOICE",
            sourceItemId = null,
            batchCode = "BR01-B0010",
            receivedAt = now,
            createdSeq = 1L,
            expiryDate = now + TimeUnit.DAYS.toMillis(10),
            initialBaseQty = 5_000L,
            remainingBaseQty = 5_000L,
            unitCostCents = 500L,
            status = "ACTIVE"
        )

        val narrowWindow = buildFreshAlerts(
            products = listOf(prod),
            valuations = listOf(valRow),
            batches = listOf(batchExpiringIn10d),
            expiryWarningDays = 5,
            dismissedKeys = emptySet(),
            nowMs = now
        )
        assertTrue(narrowWindow.any { it.kind == AlertKind.STOCK })
        assertFalse(narrowWindow.any { it.kind == AlertKind.EXPIRY })

        val wideWindow = buildFreshAlerts(
            products = listOf(prod),
            valuations = listOf(valRow),
            batches = listOf(batchExpiringIn10d),
            expiryWarningDays = 14,
            dismissedKeys = setOf("STOCK:prod-1"),
            nowMs = now
        )
        assertFalse(wideWindow.any { it.kind == AlertKind.STOCK })
        assertTrue(wideWindow.any { it.kind == AlertKind.EXPIRY })

        val waText = formatAlertsForWhatsApp("Prime Cuts", "Main Branch", wideWindow, 14)
        assertTrue(waText.contains("Prime Cuts"))
        assertTrue(waText.contains("Whole Chicken"))
        assertFalse(waText.contains("\u2014"))
    }

    @Test
    fun dayEndFormatterOutputsRequiredSectionsWithoutEmDash() {
        val data = DayEndReportData(
            companyName = "Prime Cuts",
            branchName = "Central Branch",
            phone = "+263 77 000 0000",
            branchAddress = "12 Market St",
            taxNumber = "VAT-123",
            reportDateLabel = "2026-12-06",
            generatedAtMillis = System.currentTimeMillis(),
            generatedBy = "Tendai",
            currencyCode = "USD",
            salesCount = 12,
            salesTotalCents = 45000L,
            customerReturnsCount = 1,
            customerReturnsCents = 2500L,
            netSalesCents = 42500L,
            invoicesCount = 2,
            invoicesReceivedCents = 30000L,
            invoicePaymentsCents = 10000L,
            operatingExpensesCount = 1,
            operatingExpensesCents = 5000L,
            expensePaymentsCents = 5000L,
            returnsOutCents = 0L,
            cashflowInflowCents = 45000L,
            cashflowOutflowCents = 17500L,
            netCashflowCents = 27500L,
            cashflowDetails = listOf(
                DayEndCashflowDetailRow("POS Sales", "CASH", true, 45000L),
                DayEndCashflowDetailRow("Operating Expense", "CASH", false, 5000L)
            )
        )
        val text = String(EscPosFormatter(80).formatDayEndReport(data), Charsets.US_ASCII)
        assertTrue(text.contains("DAY-END SUMMARY REPORT"))
        assertTrue(text.contains("1. SALES"))
        assertTrue(text.contains("2. INVOICES & STOCK"))
        assertTrue(text.contains("3. EXPENSES"))
        assertTrue(text.contains("4. CASHFLOW SUMMARY"))
        assertTrue(text.contains("5. CASHFLOW DETAILS"))
        assertFalse(text.contains("\u2014"))
    }

    @Test
    fun datePickerRoundTripPreservesLocalCalendarDay() {
        val orig = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 3, 22, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val utcMidnight = localMillisToUtcDatePickerMillis(orig.timeInMillis)
        val restored = Calendar.getInstance().apply {
            timeInMillis = utcDatePickerMillisToLocalMillis(utcMidnight, orig.timeInMillis)
        }
        assertEquals(2026, restored.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, restored.get(Calendar.MONTH))
        assertEquals(3, restored.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun onlyTenantCreatorManagesPortalAccountSync() {
        val now = 1_765_000_000_000L
        val cfg = DeviceConfigEntity(
            companyId = "c1",
            companyName = "Prime Cuts",
            branchId = "b1",
            branchCode = "BR01",
            branchName = "Main",
            terminalId = "t1",
            terminalCode = "T01",
            ownerEmail = "creator@prime.co.zw"
        )
        val creator = UserEntity(
            id = "user-owner-abc",
            companyId = "c1",
            branchId = "b1",
            username = "creator@prime.co.zw",
            fullName = "Tenant Creator",
            role = UserRole.OWNER.name,
            pinHash = "9999",
            isActive = true,
            updatedAt = now,
            syncToPortal = true,
            isTenantCreator = true
        )
        val secondOwner = UserEntity(
            id = "user-owner-other",
            companyId = "c1",
            branchId = "b1",
            username = "coowner",
            fullName = "Co Owner",
            role = UserRole.OWNER.name,
            pinHash = "8888",
            isActive = true,
            updatedAt = now,
            syncToPortal = false,
            isTenantCreator = false
        )
        val manager = UserEntity(
            id = "user-mgr-1",
            companyId = "c1",
            branchId = "b1",
            username = "mgr",
            fullName = "Branch Manager",
            role = UserRole.BRANCH_MANAGER.name,
            pinHash = "1234",
            isActive = true,
            updatedAt = now,
            syncToPortal = false,
            isTenantCreator = false
        )
        val recovery = UserEntity(
            id = "user-recovery-avail",
            companyId = "c1",
            branchId = "b1",
            username = "info@avail.co.zw",
            fullName = "Recovery",
            role = UserRole.SYSTEM_ADMIN.name,
            pinHash = "pass",
            isActive = true,
            updatedAt = now,
            syncToPortal = false,
            isTenantCreator = true
        )

        val all = listOf(creator, secondOwner, manager, recovery)
        assertTrue(canManageAccountPortalSync(creator, cfg, all))
        assertFalse(canManageAccountPortalSync(secondOwner, cfg, all))
        assertFalse(canManageAccountPortalSync(manager, cfg, all))
        assertFalse(canManageAccountPortalSync(recovery, cfg, all))

        // Legacy fallback before isTenantCreator flag was set
        val legacyOwner = creator.copy(isTenantCreator = false)
        val legacyAll = listOf(legacyOwner, secondOwner, manager)
        assertTrue(canManageAccountPortalSync(legacyOwner, cfg, legacyAll))
        assertFalse(canManageAccountPortalSync(secondOwner, cfg, legacyAll))
    }

    @Test
    fun otpValidationHandlesValidExpiredAndClearedStates() {
        val now = 1_765_000_000_000L
        val otpUser = UserEntity(
            id = "u-cashier",
            companyId = "c1",
            branchId = "b1",
            username = "cashier1",
            fullName = "Chipo",
            role = UserRole.TELLER.name,
            pinHash = "oldpass",
            isActive = true,
            updatedAt = now,
            mustChangePassword = true,
            otpCode = "482913",
            otpExpiresAt = now + 3_600_000L
        )
        assertTrue(isOtpCredentialValid(otpUser, "482913", now))
        assertFalse(isOtpCredentialValid(otpUser, "000000", now))
        assertFalse(isOtpCredentialValid(otpUser, "482913", now + 4_000_000L))
        assertFalse(isOtpCredentialValid(otpUser.copy(mustChangePassword = false, otpCode = ""), "482913", now))
    }

    @Test
    fun appPreferencesDefaultsSyncIntervalInMinutes() {
        val defaults = AppPreferences()
        assertEquals(5, defaults.syncIntervalMinutes)
    }

    @Test
    fun portalPasswordHasherMatchesDjangoPbkdf2Format() {
        val hashed = PortalPasswordHasher.hash("Butchery#2026", explicitSalt = "abcdefghijklmnopqrstuv")
        assertTrue(hashed.startsWith("pbkdf2_sha256\$${PortalPasswordHasher.DEFAULT_ITERATIONS}\$abcdefghijklmnopqrstuv\$"))
        assertTrue(PortalPasswordHasher.isDjangoHash(hashed))
        assertFalse(PortalPasswordHasher.needsIterationRehash(hashed))
        assertTrue(PortalPasswordHasher.verify("Butchery#2026", hashed))
        assertFalse(PortalPasswordHasher.verify("wrong-pass", hashed))
        assertTrue(PortalPasswordHasher.verify("1234", "1234"))
        assertTrue(PortalPasswordHasher.needsIterationRehash("1234"))

        // Legacy 720,000-iteration Django hashes still verify and are flagged for fast rehash
        val legacy720k = PortalPasswordHasher.hash("Butchery#2026", iterations = 720_000, explicitSalt = "abcdefghijklmnopqrstuv")
        assertTrue(PortalPasswordHasher.verify("Butchery#2026", legacy720k))
        assertTrue(PortalPasswordHasher.needsIterationRehash(legacy720k))
    }

    @Test
    fun modalDraftStorePreservesValuesAndClearsByPrefix() {
        val store = ModalDraftStore()
        assertEquals("PR-0001", store.getOrPut("product_editor:new:sku") { "PR-0001" })
        store.set("product_editor:new:name", "Prime Rump")
        store.set("pay_invoice:inv1:amt", "45.50")

        // Closing modal does not clear values
        assertEquals("Prime Rump", store.getOrPut("product_editor:new:name") { "" })
        assertEquals("45.50", store.getOrPut("pay_invoice:inv1:amt") { "0.00" })

        // Saving product clears only product_editor:new: keys
        store.clearPrefix("product_editor:new:")
        assertEquals("", store.getOrPut("product_editor:new:name") { "" })
        assertEquals("45.50", store.getOrPut("pay_invoice:inv1:amt") { "0.00" })

        store.clearAll()
        assertFalse(store.hasKey("pay_invoice:inv1:amt"))
    }

    @Test
    fun csvCodecRoundTripsQuotedCommasAndBom() {
        val row = CsvCodec.formatRow(listOf("PR-0001", "Beef, \"Prime\" Cut", "11.50"))
        assertEquals("PR-0001,\"Beef, \"\"Prime\"\" Cut\",11.50", row)

        val csv = "\uFEFFSKU,Product Name,Sell Price\r\n$row\r\n"
        val (headers, maps) = CsvCodec.toMaps(csv)
        assertEquals(listOf("sku", "product_name", "sell_price"), headers)
        assertEquals(1, maps.size)
        assertEquals("PR-0001", maps[0]["sku"])
        assertEquals("Beef, \"Prime\" Cut", maps[0]["product_name"])
        assertEquals("11.50", maps[0]["sell_price"])
    }

    @Test
    fun persistedSessionSurvivesAppExitUntilTimeoutLogoutOrReboot() {
        val t0 = 1_765_000_000_000L
        // Within 30 min timeout & same bootCount -> stays logged in across app restart
        assertTrue(
            evaluatePersistedSession(
                userId = "user-owner-1",
                savedLastActivityMs = t0,
                savedBootCount = 12,
                currentBootCount = 12,
                timeoutMinutes = 30,
                nowMs = t0 + TimeUnit.MINUTES.toMillis(25)
            )
        )
        // Beyond 30 min inactivity -> locked out
        assertFalse(
            evaluatePersistedSession(
                userId = "user-owner-1",
                savedLastActivityMs = t0,
                savedBootCount = 12,
                currentBootCount = 12,
                timeoutMinutes = 30,
                nowMs = t0 + TimeUnit.MINUTES.toMillis(31)
            )
        )
        // Timeout = 0 (Never until Logout or Reboot) stays logged in even after hours
        assertTrue(
            evaluatePersistedSession(
                userId = "user-owner-1",
                savedLastActivityMs = t0,
                savedBootCount = 12,
                currentBootCount = 12,
                timeoutMinutes = 0,
                nowMs = t0 + TimeUnit.HOURS.toMillis(12)
            )
        )
        // Device powered off / rebooted (bootCount incremented) -> logged out even if timeout = 0
        assertFalse(
            evaluatePersistedSession(
                userId = "user-owner-1",
                savedLastActivityMs = t0,
                savedBootCount = 12,
                currentBootCount = 13,
                timeoutMinutes = 0,
                nowMs = t0 + TimeUnit.MINUTES.toMillis(2)
            )
        )
        // Explicitly logged out (cleared userId) -> not restored
        assertFalse(
            evaluatePersistedSession(
                userId = null,
                savedLastActivityMs = t0,
                savedBootCount = 12,
                currentBootCount = 12,
                timeoutMinutes = 0,
                nowMs = t0 + 1000L
            )
        )
    }

    @Test
    fun navSubscriptionPillHiddenWhenFourOrMoreDaysRemaining() {
        val now = 1_765_000_000_000L
        assertFalse(
            shouldShowSubscriptionNavPill(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.ACTIVE,
                    isReadOnly = false,
                    expiresAtMs = now + TimeUnit.DAYS.toMillis(10),
                    graceEndsAtMs = now + TimeUnit.DAYS.toMillis(40),
                    gracePeriodDays = 30,
                    daysRemaining = 4,
                    graceDaysRemaining = 30
                )
            )
        )
        assertTrue(
            shouldShowSubscriptionNavPill(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.ACTIVE,
                    isReadOnly = false,
                    expiresAtMs = now + TimeUnit.DAYS.toMillis(3),
                    graceEndsAtMs = now + TimeUnit.DAYS.toMillis(33),
                    gracePeriodDays = 30,
                    daysRemaining = 3,
                    graceDaysRemaining = 30
                )
            )
        )
        assertTrue(
            shouldShowSubscriptionNavPill(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.GRACE,
                    isReadOnly = false,
                    expiresAtMs = now - TimeUnit.DAYS.toMillis(2),
                    graceEndsAtMs = now + TimeUnit.DAYS.toMillis(28),
                    gracePeriodDays = 30,
                    daysRemaining = 0,
                    graceDaysRemaining = 28
                )
            )
        )
    }

    @Test
    fun friendlyErrorMessageHidesRawSqliteAndNetworkStackDetails() {
        val uniqueErr = RuntimeException("UNIQUE constraint failed: sales.receipt_number (code 2067 SQLITE_CONSTRAINT_UNIQUE[2067])")
        val uniqueMsg = friendlyErrorMessage(uniqueErr, "Checkout failed.")
        assertTrue(uniqueMsg.contains("receipt number", ignoreCase = true))
        assertFalse(uniqueMsg.contains("2067"))
        assertFalse(uniqueMsg.contains("SQLITE_"))

        val dnsErr = java.net.UnknownHostException("primecuts.freshstock.co.zw")
        val netMsg = friendlyErrorMessage(dnsErr, "Sync failed.")
        assertTrue(netMsg.contains("internet", ignoreCase = true))
        assertFalse(netMsg.contains("UnknownHost"))

        val domainErr = IllegalStateException("Insufficient stock for Beef T-Bone: requested 5.000 kg, available 2.000 kg.")
        assertEquals(domainErr.message, friendlyErrorMessage(domainErr, "Checkout failed."))
    }

    @Test
    fun reportPeriodWindowsHandleDayMonthAndAnnualBoundaries() {
        val (dStart, dEnd, dLabel) = computeReportPeriodWindow(ReportPeriodMode.DAY_END, 2024, 2, 29)
        assertEquals("2024-02-29", dLabel)
        assertEquals(86_399_999L, dEnd - dStart)

        val (mStart, mEnd, mLabel) = computeReportPeriodWindow(ReportPeriodMode.MONTH_END, 2026, 2, 15)
        assertEquals("2026-02", mLabel)
        assertTrue(mEnd > mStart)
        assertEquals(28L * 86_400_000L - 1L, mEnd - mStart)

        val (yStart, yEnd, yLabel) = computeReportPeriodWindow(ReportPeriodMode.ANNUAL, 2026, 12, 7)
        assertEquals("2026", yLabel)
        assertEquals(365L * 86_400_000L - 1L, yEnd - yStart)

        val monthEscPos = String(
            EscPosFormatter(80).formatDayEndReport(
                DayEndReportData(
                    companyName = "Prime Cuts",
                    branchName = "Central Branch",
                    reportDateLabel = "2026-12",
                    generatedAtMillis = System.currentTimeMillis(),
                    generatedBy = "Tendai",
                    currencyCode = "USD",
                    salesCount = 50,
                    salesTotalCents = 500000L,
                    customerReturnsCount = 0,
                    customerReturnsCents = 0L,
                    netSalesCents = 500000L,
                    invoicesCount = 4,
                    invoicesReceivedCents = 200000L,
                    invoicePaymentsCents = 150000L,
                    operatingExpensesCount = 3,
                    operatingExpensesCents = 40000L,
                    expensePaymentsCents = 40000L,
                    returnsOutCents = 0L,
                    cashflowInflowCents = 500000L,
                    cashflowOutflowCents = 190000L,
                    netCashflowCents = 310000L,
                    cashflowDetails = emptyList(),
                    reportTitle = ReportPeriodMode.MONTH_END.reportTitle,
                    reportFooter = ReportPeriodMode.MONTH_END.reportFooter
                )
            ),
            Charsets.US_ASCII
        )
        assertTrue(monthEscPos.contains("MONTH-END SUMMARY REPORT"))
        assertTrue(monthEscPos.contains("Period: 2026-12"))
    }

    @Test
    fun settingsSubscriptionBadgeShowsRemainingDaysOnlyWhenExpiringSoon() {
        val now = 1_765_000_000_000L
        assertEquals(
            "ACTIVE",
            subscriptionSettingsBadgeLabel(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.ACTIVE,
                    isReadOnly = false,
                    expiresAtMs = now + TimeUnit.DAYS.toMillis(20),
                    graceEndsAtMs = now + TimeUnit.DAYS.toMillis(50),
                    gracePeriodDays = 30,
                    daysRemaining = 20,
                    graceDaysRemaining = 30
                )
            )
        )
        assertEquals(
            "ACTIVE",
            subscriptionSettingsBadgeLabel(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.ACTIVE,
                    isReadOnly = false,
                    expiresAtMs = now + TimeUnit.DAYS.toMillis(4),
                    graceEndsAtMs = now + TimeUnit.DAYS.toMillis(34),
                    gracePeriodDays = 30,
                    daysRemaining = 4,
                    graceDaysRemaining = 30
                )
            )
        )
        assertEquals(
            "EXPIRING SOON (3d left)",
            subscriptionSettingsBadgeLabel(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.ACTIVE,
                    isReadOnly = false,
                    expiresAtMs = now + TimeUnit.DAYS.toMillis(3),
                    graceEndsAtMs = now + TimeUnit.DAYS.toMillis(33),
                    gracePeriodDays = 30,
                    daysRemaining = 3,
                    graceDaysRemaining = 30
                )
            )
        )
        assertEquals(
            "1-MO GRACE (15d left)",
            subscriptionSettingsBadgeLabel(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.GRACE,
                    isReadOnly = false,
                    expiresAtMs = now - TimeUnit.DAYS.toMillis(15),
                    graceEndsAtMs = now + TimeUnit.DAYS.toMillis(15),
                    gracePeriodDays = 30,
                    daysRemaining = 0,
                    graceDaysRemaining = 15
                )
            )
        )
        assertEquals(
            "READ-ONLY LOCKED",
            subscriptionSettingsBadgeLabel(
                SubscriptionSnapshot(
                    status = SubscriptionStatus.READ_ONLY,
                    isReadOnly = true,
                    expiresAtMs = now - TimeUnit.DAYS.toMillis(40),
                    graceEndsAtMs = now - TimeUnit.DAYS.toMillis(10),
                    gracePeriodDays = 30,
                    daysRemaining = 0,
                    graceDaysRemaining = 0
                )
            )
        )
    }
}
