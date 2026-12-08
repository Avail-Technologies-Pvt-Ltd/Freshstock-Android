package com.freshstock.pos.sync

import com.freshstock.pos.data.local.FreshStockDatabase
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.UserEntity
import com.freshstock.pos.domain.subscription.SubscriptionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PairingResult(
    val companyName: String,
    val branchCode: String,
    val branchName: String,
    val terminalCode: String
)

data class PosRegistrationRequest(
    val companyName: String,
    val ownerName: String,
    val email: String,
    val username: String,
    val password: String,
    val branchName: String,
    val branchCode: String,
    val currencyCode: String,
    val phone: String = "",
    val taxNumber: String = "",
    val branchAddress: String = "",
    val receiptFooter: String = "Thank you for your business!",
    val ownerFirstName: String = "",
    val ownerLastName: String = ""
)

data class SubscriptionSyncResult(
    val status: String,
    val isReadOnly: Boolean,
    val subscriptionEndsAtMs: Long,
    val graceEndsAtMs: Long,
    val gracePeriodDays: Int,
    val daysRemaining: Int,
    val graceDaysRemaining: Int,
    val appliedDays: Int = 0,
    val planLabel: String = "",
    val grabbedTokenCodes: List<String> = emptyList(),
    val latestTokenCode: String = ""
)

@Singleton
class TabletSyncClient @Inject constructor(
    private val db: FreshStockDatabase
) {
    private val reportsDao = db.reportsDao()
    private val catalogDao = db.catalogDao()

    /**
     * Exchanges a 6-character pairing code from the FreshStock django-tenants portal
     * for a terminal device token and updates DeviceConfigEntity.
     */
    suspend fun pairWithPortal(portalBaseUrl: String, pairingCode: String): Result<PairingResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = portalBaseUrl.trim().trimEnd('/')
                val reqBody = JSONObject().put("pairingCode", pairingCode.trim().uppercase()).toString()
                val resText = executeHttp("POST", "$cleanBase/api/v1/sync/pair", null, reqBody)
                val json = JSONObject(resText)

                val existing = reportsDao.getDeviceConfig()
                val updated = DeviceConfigEntity(
                    id = 1,
                    companyId = json.getString("companyId"),
                    companyName = json.getString("companyName"),
                    branchId = json.getString("branchId"),
                    branchCode = json.getString("branchCode"),
                    branchName = json.getString("branchName"),
                    terminalId = json.getString("terminalId"),
                    terminalCode = json.getString("terminalCode"),
                    currencyCode = json.optString("currencyCode", "USD"),
                    receiptFooter = existing?.receiptFooter ?: "Thank you for your business!",
                    printerWidthMm = existing?.printerWidthMm ?: 58,
                    nextReceiptSeq = existing?.nextReceiptSeq ?: 1L,
                    nextBatchSeq = existing?.nextBatchSeq ?: 1L,
                    lastSummarySyncAt = existing?.lastSummarySyncAt,
                    lastCatalogSyncAt = existing?.lastCatalogSyncAt,
                    apiBaseUrl = cleanBase,
                    deviceToken = json.getString("deviceToken"),
                    ownerName = existing?.ownerName ?: "",
                    ownerEmail = existing?.ownerEmail ?: "",
                    phone = existing?.phone ?: "",
                    taxNumber = existing?.taxNumber ?: "",
                    subscriptionEndsAt = existing?.subscriptionEndsAt ?: 0L,
                    gracePeriodDays = existing?.gracePeriodDays ?: SubscriptionPolicy.DEFAULT_GRACE_DAYS,
                    lastPortalPingAt = System.currentTimeMillis(),
                    portalRegistered = true,
                    logoPath = existing?.logoPath ?: ""
                )
                val withSub = mergeSubscriptionSnapshot(updated, json.optJSONObject("subscription"))
                reportsDao.saveDeviceConfig(withSub)
                pullCatalogDelta().getOrThrow()

                PairingResult(
                    companyName = withSub.companyName,
                    branchCode = withSub.branchCode,
                    branchName = withSub.branchName,
                    terminalCode = withSub.terminalCode
                )
            }
        }

    /**
     * Automatically provisions a new isolated tenant + initial branch/terminal on the Portal
     * during first-time POS setup, starting the 30-day starter subscription.
     */
    suspend fun registerPosTenant(portalBaseUrl: String, req: PosRegistrationRequest): Result<PairingResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = portalBaseUrl.trim().trimEnd('/')
                val existing = reportsDao.getDeviceConfig()
                val body = JSONObject()
                    .put("companyName", req.companyName.trim())
                    .put("ownerName", req.ownerName.trim())
                    .put("ownerFirstName", req.ownerFirstName.trim())
                    .put("ownerLastName", req.ownerLastName.trim())
                    .put("email", req.email.trim())
                    .put("username", req.username.trim())
                    .put("password", req.password)
                    .put("branchName", req.branchName.trim())
                    .put("branchCode", req.branchCode.trim().uppercase())
                    .put("currencyCode", req.currencyCode.trim().uppercase())
                    .put("phone", req.phone.trim())
                    .put("taxNumber", req.taxNumber.trim())
                    .put("branchAddress", req.branchAddress.trim())
                    .put("receiptFooter", req.receiptFooter.trim())
                    .put("terminalCode", existing?.terminalCode ?: "T01")
                    .put("deviceName", "${req.branchName.trim()} Counter")
                    .toString()

                val resText = executeHttp("POST", "$cleanBase/api/public/register-pos/", null, body)
                val json = JSONObject(resText)
                val returnedPortal = json.optString("portalUrl", "").trim().trimEnd('/')
                val isIpOrLocal = cleanBase.contains("10.0.2.2") || Regex("""\d+\.\d+\.\d+\.\d+""").containsMatchIn(cleanBase)
                val resolvedBase = if (!isIpOrLocal && returnedPortal.isNotBlank()) returnedPortal else cleanBase
                val now = System.currentTimeMillis()

                val baseConfig = DeviceConfigEntity(
                    id = 1,
                    companyId = json.getString("companyId"),
                    companyName = json.getString("companyName"),
                    branchId = json.getString("branchId"),
                    branchCode = json.getString("branchCode"),
                    branchName = json.getString("branchName"),
                    terminalId = json.getString("terminalId"),
                    terminalCode = json.getString("terminalCode"),
                    currencyCode = json.optString("currencyCode", req.currencyCode),
                    receiptFooter = req.receiptFooter.trim().ifBlank { existing?.receiptFooter ?: "Thank you for your business!" },
                    printerWidthMm = existing?.printerWidthMm ?: 58,
                    nextReceiptSeq = existing?.nextReceiptSeq ?: 1L,
                    nextBatchSeq = existing?.nextBatchSeq ?: 1L,
                    lastSummarySyncAt = existing?.lastSummarySyncAt,
                    lastCatalogSyncAt = existing?.lastCatalogSyncAt,
                    apiBaseUrl = resolvedBase,
                    deviceToken = json.getString("deviceToken"),
                    ownerName = req.ownerName.trim(),
                    ownerEmail = req.email.trim(),
                    phone = req.phone.trim(),
                    taxNumber = req.taxNumber.trim(),
                    branchAddress = req.branchAddress.trim(),
                    subscriptionEndsAt = existing?.subscriptionEndsAt ?: (now + SubscriptionPolicy.DEFAULT_TRIAL_DAYS * SubscriptionPolicy.DAY_MS),
                    gracePeriodDays = SubscriptionPolicy.DEFAULT_GRACE_DAYS,
                    lastPortalPingAt = now,
                    portalRegistered = true,
                    logoPath = existing?.logoPath ?: ""
                )
                val savedConfig = mergeSubscriptionSnapshot(baseConfig, json.optJSONObject("subscription"))
                reportsDao.saveDeviceConfig(savedConfig)

                PairingResult(
                    companyName = savedConfig.companyName,
                    branchCode = savedConfig.branchCode,
                    branchName = savedConfig.branchName,
                    terminalCode = savedConfig.terminalCode
                )
            }
        }

    /**
     * Retries initial Portal tenant provisioning if the POS was set up while offline.
     */
    suspend fun ensureRegisteredIfPending() {
        val cfg = reportsDao.getDeviceConfig() ?: return
        if (cfg.portalRegistered || cfg.ownerEmail.isBlank() || cfg.apiBaseUrl.isBlank()) return
        val owner = catalogDao.getAllUsersOnce().firstOrNull { it.role == "OWNER" } ?: return
        registerPosTenant(
            portalBaseUrl = cfg.apiBaseUrl,
            req = PosRegistrationRequest(
                companyName = cfg.companyName,
                ownerName = cfg.ownerName.ifBlank { owner.fullName },
                email = cfg.ownerEmail,
                username = owner.username.ifBlank { cfg.ownerEmail },
                password = owner.pinHash.ifBlank { "1234" },
                branchName = cfg.branchName,
                branchCode = cfg.branchCode,
                currencyCode = cfg.currencyCode,
                phone = cfg.phone,
                taxNumber = cfg.taxNumber
            )
        )
    }

    /**
     * Pings Portal to refresh subscription expiration date & grace period configuration.
     */
    suspend fun pingSubscription(): Result<SubscriptionSyncResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensureRegisteredIfPending()
            val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
            if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
                error("Connect tablet to portal first")
            }
            val url = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/subscription"
            val resText = executeHttp("GET", url, config.deviceToken, null)
            val json = JSONObject(resText)
            val subJson = json.optJSONObject("subscription") ?: error("Missing subscription payload")
            val updated = mergeSubscriptionSnapshot(config, subJson)
            reportsDao.updateSubscriptionWindow(
                subscriptionEndsAt = updated.subscriptionEndsAt,
                gracePeriodDays = updated.gracePeriodDays,
                lastPortalPingAt = updated.lastPortalPingAt ?: System.currentTimeMillis()
            )
            val grabbedArr = json.optJSONArray("grabbedTokens")
            val grabbedCodes = buildList {
                if (grabbedArr != null) {
                    for (i in 0 until grabbedArr.length()) {
                        val code = grabbedArr.optJSONObject(i)?.optString("keyCode", "")?.trim().orEmpty()
                        if (code.isNotBlank()) add(code)
                    }
                }
            }
            val totalGrabbedDays = buildList {
                if (grabbedArr != null) {
                    for (i in 0 until grabbedArr.length()) {
                        add(grabbedArr.optJSONObject(i)?.optInt("appliedDays", 0) ?: 0)
                    }
                }
            }.sum()
            parseSubscriptionResult(
                subJson = subJson,
                appliedDays = totalGrabbedDays,
                grabbedTokenCodes = grabbedCodes,
                latestTokenCode = json.optString("latestTokenCode", "").trim()
            )
        }
    }

    /**
     * Redeems a monthly/annual/custom subscription key issued from the Portal Admin console.
     */
    suspend fun redeemSubscriptionKey(keyCode: String): Result<SubscriptionSyncResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensureRegisteredIfPending()
            val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
            if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
                error("Connect tablet to portal first")
            }
            val url = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/subscription/redeem"
            val body = JSONObject().put("keyCode", keyCode.trim().uppercase()).toString()
            val resText = executeHttp("POST", url, config.deviceToken, body)
            val json = JSONObject(resText)
            val subJson = json.optJSONObject("subscription") ?: error("Missing subscription payload")
            val updated = mergeSubscriptionSnapshot(config, subJson)
            reportsDao.updateSubscriptionWindow(
                subscriptionEndsAt = updated.subscriptionEndsAt,
                gracePeriodDays = updated.gracePeriodDays,
                lastPortalPingAt = updated.lastPortalPingAt ?: System.currentTimeMillis()
            )
            parseSubscriptionResult(
                subJson = subJson,
                appliedDays = json.optInt("appliedDays", 0),
                planLabel = json.optString("planLabel", "")
            )
        }
    }

    /**
     * Pulls updated categories, products (with descriptions & KG-first UoM), and staff PINs from portal.
     */
    suspend fun verifyPortalOtp(username: String, otp: String): Result<UserEntity> = withContext(Dispatchers.IO) {
        val config = reportsDao.getDeviceConfig()
            ?: return@withContext Result.failure(IllegalStateException("Workspace not configured"))
        if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Tablet not linked to Online Portal"))
        }
        return@withContext runCatching {
            val body = JSONObject()
                .put("username", username.trim().lowercase())
                .put("otp", otp.trim())
            val raw = executeHttp(
                method = "POST",
                urlStr = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/otp-verify",
                token = config.deviceToken,
                body = body.toString(),
                connectTimeoutMs = 3_500,
                readTimeoutMs = 4_000
            )
            val u = JSONObject(raw).getJSONObject("user")
            val fullName = u.getString("fullName")
            val resolvedUsername = u.optString("username", "").trim().lowercase().ifBlank {
                username.trim().lowercase()
            }
            UserEntity(
                id = u.getString("id"),
                companyId = config.companyId,
                branchId = if (u.isNull("branchId")) config.branchId else u.optString("branchId"),
                username = resolvedUsername,
                fullName = fullName,
                role = u.optString("role", "TELLER"),
                pinHash = u.optString("pinHash", otp.trim()),
                isActive = u.optBoolean("isActive", true),
                updatedAt = u.optLong("updatedAt", System.currentTimeMillis()),
                syncToPortal = u.optBoolean("syncToPortal", true),
                isTenantCreator = u.optBoolean("isTenantCreator", false),
                mustChangePassword = u.optBoolean("mustChangePassword", true),
                otpCode = u.optString("otpCode", otp.trim()),
                otpExpiresAt = u.optLong("otpExpiresAt", 0L)
            )
        }
    }

    suspend fun completeOtpPasswordReset(
        userId: String,
        username: String,
        newPassword: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val config = reportsDao.getDeviceConfig()
            ?: return@withContext Result.failure(IllegalStateException("Workspace not configured"))
        if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
            return@withContext Result.success(false)
        }
        return@withContext runCatching {
            val body = JSONObject()
                .put("userId", userId)
                .put("username", username.trim().lowercase())
                .put("newPassword", newPassword.trim())
            val raw = executeHttp(
                method = "POST",
                urlStr = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/staff/complete-reset",
                token = config.deviceToken,
                body = body.toString()
            )
            JSONObject(raw).optBoolean("updated", true)
        }
    }

    suspend fun pushSyncedStaff(): Result<Int> = withContext(Dispatchers.IO) {
        val config = reportsDao.getDeviceConfig()
            ?: return@withContext Result.failure(IllegalStateException("Workspace not configured"))
        if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
            return@withContext Result.success(0)
        }
        return@withContext runCatching {
            val allUsers = catalogDao.getAllUsersOnce()
                .filterNot {
                    it.id == "user-recovery-avail" ||
                        it.username.equals("info@avail.co.zw", ignoreCase = true) ||
                        it.username.equals("info@freshstock.co.zw", ignoreCase = true)
                }
            val syncedUsers = allUsers.filter { it.syncToPortal }
            val removedUsers = allUsers.filterNot { it.syncToPortal }
            if (syncedUsers.isEmpty() && removedUsers.isEmpty()) {
                return@runCatching 0
            }

            val syncedArray = org.json.JSONArray().apply {
                syncedUsers.forEach { u ->
                    put(
                        JSONObject()
                            .put("id", u.id)
                            .put("username", u.username)
                            .put("fullName", u.fullName)
                            .put("role", u.role)
                            .put("pinHash", u.pinHash)
                            .put("isActive", u.isActive)
                            .put("isTenantCreator", u.isTenantCreator)
                    )
                }
            }
            val removedArray = org.json.JSONArray().apply {
                removedUsers.forEach { u -> put(u.id) }
            }
            val body = JSONObject()
                .put("syncedUsers", syncedArray)
                .put("removedUserIds", removedArray)
            executeHttp(
                method = "POST",
                urlStr = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/staff",
                token = config.deviceToken,
                body = body.toString()
            )
            syncedUsers.size
        }
    }

    suspend fun pullCatalogDelta(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
            if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
                error("Connect tablet to portal first")
            }

            val since = config.lastCatalogSyncAt ?: 0L
            val url = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/catalog?since=$since"
            val resText = executeHttp("GET", url, config.deviceToken, null)
            val json = JSONObject(resText)

            val catArr = json.optJSONArray("categories")
            val categories = buildList {
                if (catArr != null) {
                    for (i in 0 until catArr.length()) {
                        val c = catArr.getJSONObject(i)
                        add(
                            CategoryEntity(
                                id = c.getString("id"),
                                companyId = config.companyId,
                                name = c.getString("name"),
                                sortOrder = c.optInt("sortOrder", 0),
                                updatedAt = c.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
            if (categories.isNotEmpty()) catalogDao.upsertCategories(categories)

            val prodArr = json.optJSONArray("products")
            val products = buildList {
                if (prodArr != null) {
                    for (i in 0 until prodArr.length()) {
                        val p = prodArr.getJSONObject(i)
                        add(
                            ProductEntity(
                                id = p.getString("id"),
                                companyId = config.companyId,
                                categoryId = if (p.isNull("categoryId")) null else p.optString("categoryId"),
                                sku = p.getString("sku"),
                                barcode = p.optString("barcode").ifBlank { null },
                                name = p.getString("name"),
                                description = p.optString("description", ""),
                                baseUom = p.optString("baseUom", "KG"),
                                sellPriceCents = p.getLong("sellPriceCents"),
                                taxRateBps = p.optInt("taxRateBps", 0),
                                lowStockBaseQty = p.optLong("lowStockBaseQty", 0L),
                                isActive = p.optBoolean("isActive", true),
                                updatedAt = p.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
            if (products.isNotEmpty()) catalogDao.upsertProducts(products)

            val allLocalUsers = catalogDao.getAllUsersOnce()
            val existingUsersById = allLocalUsers.associateBy { it.id }
            val existingUsersByUsername = allLocalUsers.associateBy { it.username.trim().lowercase() }
            val userArr = json.optJSONArray("users")
            val users = buildList {
                if (userArr != null) {
                    for (i in 0 until userArr.length()) {
                        val u = userArr.getJSONObject(i)
                        val userId = u.getString("id")
                        val fullName = u.getString("fullName")
                        val rawUsername = u.optString("username", "").trim()
                        val resolvedUsername = rawUsername.ifBlank {
                            fullName.lowercase().replace(Regex("[^a-z0-9]+"), ".").trim('.')
                        }
                        if (userId == "user-recovery-avail" ||
                            resolvedUsername.equals("info@avail.co.zw", ignoreCase = true) ||
                            resolvedUsername.equals("info@freshstock.co.zw", ignoreCase = true)
                        ) {
                            continue
                        }
                        val existing = existingUsersById[userId] ?: existingUsersByUsername[resolvedUsername.lowercase()]
                        val resolvedId = existing?.id ?: userId
                        val serverMustChange = u.optBoolean("mustChangePassword", false)
                        val serverOtp = u.optString("otpCode", "")
                        val serverOtpExp = u.optLong("otpExpiresAt", 0L)
                        add(
                            UserEntity(
                                id = resolvedId,
                                companyId = config.companyId,
                                branchId = if (u.isNull("branchId")) null else u.optString("branchId"),
                                username = resolvedUsername,
                                fullName = fullName,
                                role = existing?.role ?: u.optString("role", "CASHIER"),
                                pinHash = u.optString("pinHash", existing?.pinHash ?: "1234"),
                                isActive = u.optBoolean("isActive", true),
                                updatedAt = u.optLong("updatedAt", System.currentTimeMillis()),
                                syncToPortal = existing?.syncToPortal ?: u.optBoolean("syncToPortal", true),
                                isTenantCreator = (existing?.isTenantCreator == true) || u.optBoolean("isTenantCreator", false),
                                mustChangePassword = serverMustChange || (existing?.mustChangePassword == true),
                                otpCode = if (serverMustChange && serverOtp.isNotBlank()) serverOtp else (existing?.otpCode ?: ""),
                                otpExpiresAt = if (serverMustChange && serverOtpExp > 0L) serverOtpExp else (existing?.otpExpiresAt ?: 0L)
                            )
                        )
                    }
                }
            }
            if (users.isNotEmpty()) catalogDao.upsertUsers(users)

            val serverMs = json.optLong("serverTimeMs", System.currentTimeMillis())
            val nextCfg = mergeSubscriptionSnapshot(
                config.copy(lastCatalogSyncAt = serverMs),
                json.optJSONObject("subscription")
            )
            reportsDao.updateCatalogAndSubscriptionSync(
                lastCatalogSyncAt = nextCfg.lastCatalogSyncAt ?: serverMs,
                subscriptionEndsAt = nextCfg.subscriptionEndsAt,
                gracePeriodDays = nextCfg.gracePeriodDays,
                lastPortalPingAt = nextCfg.lastPortalPingAt ?: System.currentTimeMillis()
            )
            products.size + categories.size
        }
    }

    suspend fun uploadDatabaseBackup(
        zipFile: File,
        schemaVersion: Int,
        checksumSha256: String,
        triggerType: String = "AUTO_CLOUD"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(zipFile.exists() && zipFile.length() > 0L) { "Backup ZIP file is missing or empty" }
            ensureRegisteredIfPending()
            val config = reportsDao.getDeviceConfig() ?: error("Device config not initialized")
            if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
                error("Portal sync is not paired yet")
            }

            val urlStr = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/backup"
            val boundary = "----FreshStockBoundary${UUID.randomUUID().toString().replace("-", "")}"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                useCaches = false
                setChunkedStreamingMode(0)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-device-token", config.deviceToken)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }

            fun DataOutputStream.writeFormField(name: String, value: String) {
                writeBytes("--$boundary\r\n")
                writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                write(value.toByteArray(Charsets.UTF_8))
                writeBytes("\r\n")
            }

            DataOutputStream(conn.outputStream).use { out ->
                out.writeFormField("schemaVersion", schemaVersion.toString())
                out.writeFormField("checksumSha256", checksumSha256)
                out.writeFormField("triggerType", triggerType)
                out.writeFormField("fileName", zipFile.name)

                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"backupFile\"; filename=\"${zipFile.name}\"\r\n")
                out.writeBytes("Content-Type: application/zip\r\n\r\n")
                FileInputStream(zipFile).use { input ->
                    val buf = ByteArray(8192)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        out.write(buf, 0, read)
                    }
                }
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            if (code !in 200..299) error("HTTP $code: $text")
            val json = JSONObject(text)
            json.optString("fileName", zipFile.name)
        }
    }

    private fun mergeSubscriptionSnapshot(config: DeviceConfigEntity, subJson: JSONObject?): DeviceConfigEntity {
        if (subJson == null) return config
        val endsAtMs = subJson.optLong("subscriptionEndsAtMs", config.subscriptionEndsAt)
        val graceDays = subJson.optInt("gracePeriodDays", config.gracePeriodDays).coerceAtLeast(1)
        return config.copy(
            subscriptionEndsAt = if (endsAtMs > 0L) endsAtMs else config.subscriptionEndsAt,
            gracePeriodDays = graceDays,
            lastPortalPingAt = System.currentTimeMillis()
        )
    }

    private fun parseSubscriptionResult(
        subJson: JSONObject,
        appliedDays: Int = 0,
        planLabel: String = "",
        grabbedTokenCodes: List<String> = emptyList(),
        latestTokenCode: String = ""
    ): SubscriptionSyncResult = SubscriptionSyncResult(
        status = subJson.optString("status", "ACTIVE"),
        isReadOnly = subJson.optBoolean("isReadOnly", false),
        subscriptionEndsAtMs = subJson.optLong("subscriptionEndsAtMs", 0L),
        graceEndsAtMs = subJson.optLong("graceEndsAtMs", 0L),
        gracePeriodDays = subJson.optInt("gracePeriodDays", SubscriptionPolicy.DEFAULT_GRACE_DAYS),
        daysRemaining = subJson.optInt("daysRemaining", 0),
        graceDaysRemaining = subJson.optInt("graceDaysRemaining", 0),
        appliedDays = appliedDays,
        planLabel = planLabel,
        grabbedTokenCodes = grabbedTokenCodes,
        latestTokenCode = latestTokenCode
    )

    private fun executeHttp(
        method: String,
        urlStr: String,
        token: String?,
        body: String?,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                setRequestProperty("x-device-token", token)
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()
        if (code !in 200..299) error("HTTP $code: $text")
        return text
    }
}
