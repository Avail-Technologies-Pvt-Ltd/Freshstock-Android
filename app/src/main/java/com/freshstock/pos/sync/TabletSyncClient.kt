package com.freshstock.pos.sync

import com.freshstock.pos.data.local.FreshStockDatabase
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.UserEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class PairingResult(
    val companyName: String,
    val branchCode: String,
    val branchName: String,
    val terminalCode: String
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
                    deviceToken = json.getString("deviceToken")
                )
                reportsDao.saveDeviceConfig(updated)
                pullCatalogDelta().getOrThrow()

                PairingResult(
                    companyName = updated.companyName,
                    branchCode = updated.branchCode,
                    branchName = updated.branchName,
                    terminalCode = updated.terminalCode
                )
            }
        }

    /**
     * Pulls updated categories, products (with descriptions & KG-first UoM), and staff PINs from portal.
     */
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

            val userArr = json.optJSONArray("users")
            val users = buildList {
                if (userArr != null) {
                    for (i in 0 until userArr.length()) {
                        val u = userArr.getJSONObject(i)
                        val fullName = u.getString("fullName")
                        val rawUsername = u.optString("username", "").trim()
                        val resolvedUsername = rawUsername.ifBlank {
                            fullName.lowercase().replace(Regex("[^a-z0-9]+"), ".").trim('.')
                        }
                        add(
                            UserEntity(
                                id = u.getString("id"),
                                companyId = config.companyId,
                                branchId = if (u.isNull("branchId")) null else u.optString("branchId"),
                                username = resolvedUsername,
                                fullName = fullName,
                                role = u.optString("role", "CASHIER"),
                                pinHash = u.optString("pinHash", "1234"),
                                isActive = u.optBoolean("isActive", true),
                                updatedAt = u.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
            if (users.isNotEmpty()) catalogDao.upsertUsers(users)

            val serverMs = json.optLong("serverTimeMs", System.currentTimeMillis())
            reportsDao.saveDeviceConfig(config.copy(lastCatalogSyncAt = serverMs))
            products.size + categories.size
        }
    }

    private fun executeHttp(method: String, urlStr: String, token: String?, body: String?): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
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
