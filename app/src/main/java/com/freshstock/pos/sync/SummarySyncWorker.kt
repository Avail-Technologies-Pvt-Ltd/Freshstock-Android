package com.freshstock.pos.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.freshstock.pos.backup.LocalBackupManager
import com.freshstock.pos.data.local.dao.CatalogDao
import com.freshstock.pos.data.local.dao.InventoryDao
import com.freshstock.pos.data.local.dao.ReportsDao
import com.freshstock.pos.data.local.dao.SalesDao
import com.freshstock.pos.preferences.AppPreferencesStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Periodic background sync worker.
 * Uploads ONLY aggregated daily sales summaries and FIFO branch stock valuations.
 * Local granular sales, invoices, and batches are NEVER deleted after sync.
 */
@HiltWorker
class SummarySyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val reportsDao: ReportsDao,
    private val salesDao: SalesDao,
    private val inventoryDao: InventoryDao,
    private val catalogDao: CatalogDao,
    private val tabletSyncClient: TabletSyncClient,
    private val backupManager: LocalBackupManager,
    private val appPreferencesStore: AppPreferencesStore
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        tabletSyncClient.ensureRegisteredIfPending()
        val config = reportsDao.getDeviceConfig() ?: return@withContext Result.success()
        if (config.apiBaseUrl.isBlank() || config.deviceToken.isBlank()) {
            return@withContext Result.success()
        }

        return@withContext try {
            val todayCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dayStart = todayCal.timeInMillis
            val dayEnd = dayStart + TimeUnit.DAYS.toMillis(1) - 1L
            val businessDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(dayStart))

            val salesToday = salesDao.getSalesInRange(dayStart, dayEnd)
            val completed = salesToday.filter { it.status == "COMPLETED" }
            val voidedCount = salesToday.count { it.status == "VOIDED" }

            val paymentRows = reportsDao.getPaymentBreakdownInRange(dayStart, dayEnd)
            val paymentJson = JSONObject().apply {
                paymentRows.forEach { put(it.method, it.totalCents) }
            }

            val categoryRows = reportsDao.getCategoryBreakdownInRange(dayStart, dayEnd)
            val categoryArray = JSONArray().apply {
                categoryRows.forEach { row ->
                    val catProfit = row.salesCents - row.fifoCostCents
                    put(
                        JSONObject()
                            .put("category", row.categoryName)
                            .put("uom", row.baseUom)
                            .put("qtyBaseMilli", row.qtyBaseMilli)
                            .put("salesCents", row.salesCents)
                            .put("costCents", row.fifoCostCents)
                            .put("profitCents", catProfit)
                    )
                }
            }

            val shrinkage = reportsDao.getShrinkageLossInRange(dayStart, dayEnd)
            val shrinkageLoss = shrinkage.netShrinkageCostCents
            val customerReturns = reportsDao.getCustomerReturnsInRange(dayStart, dayEnd).returnCents

            val grossSales = completed.sumOf { it.subtotalCents }
            val discounts = completed.sumOf { it.discountCents }
            val tax = completed.sumOf { it.taxCents }
            val netSales = completed.sumOf { it.totalCents }
            val fifoCogs = completed.sumOf { it.totalFifoCostCents }
            val grossProfit = netSales - customerReturns - fifoCogs
            val netProfit = grossProfit - shrinkageLoss

            val baseUrl = config.apiBaseUrl.trimEnd('/')
            val summaryBody = JSONObject().put(
                "summaries",
                JSONArray().put(
                    JSONObject()
                        .put("id", UUID.randomUUID().toString())
                        .put("businessDate", businessDate)
                        .put("transactionCount", completed.size)
                        .put("voidCount", voidedCount)
                        .put("grossSalesCents", grossSales)
                        .put("discountCents", discounts)
                        .put("taxCents", tax)
                        .put("netSalesCents", netSales)
                        .put("fifoCogsCents", fifoCogs)
                        .put("grossProfitCents", grossProfit)
                        .put("shrinkageLossCents", shrinkageLoss)
                        .put("customerReturnsCents", customerReturns)
                        .put("netProfitCents", netProfit)
                        .put("paymentBreakdown", paymentJson)
                        .put("categoryBreakdown", categoryArray)
                )
            )

            postJson(
                url = "$baseUrl/api/v1/sync/summaries",
                token = config.deviceToken,
                body = summaryBody.toString()
            )

            val syncSales = reportsDao.getSyncSalesInRange(dayStart, dayEnd)
            if (syncSales.isNotEmpty()) {
                val txArray = JSONArray().apply {
                    syncSales.forEach { tx ->
                        put(
                            JSONObject()
                                .put("id", tx.id)
                                .put("receiptNumber", tx.receiptNumber)
                                .put("cashierName", tx.cashierName)
                                .put("paymentMethod", tx.paymentSummary)
                                .put("subtotalCents", tx.subtotalCents)
                                .put("discountCents", tx.discountCents)
                                .put("taxCents", tx.taxCents)
                                .put("totalCents", tx.totalCents)
                                .put("batchCostCents", tx.batchCostCents)
                                .put("profitCents", tx.totalCents - tx.batchCostCents)
                                .put("status", tx.status)
                                .put("soldAt", tx.soldAt)
                        )
                    }
                }
                postJson(
                    url = "$baseUrl/api/v1/sync/transactions",
                    token = config.deviceToken,
                    body = JSONObject().put("transactions", txArray).toString()
                )
            }

            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val expenseSyncStart = dayStart - TimeUnit.DAYS.toMillis(30)
            val syncExpenses = reportsDao.getSyncExpensesInRange(expenseSyncStart, dayEnd)
            if (syncExpenses.isNotEmpty()) {
                val expArray = JSONArray().apply {
                    syncExpenses.forEach { exp ->
                        put(
                            JSONObject()
                                .put("id", exp.id)
                                .put("item", exp.item)
                                .put("category", exp.category)
                                .put("amountCents", exp.amountCents)
                                .put("paidCents", exp.paidCents)
                                .put("status", exp.status)
                                .put("expenseDate", dateFmt.format(Date(exp.expenseDate)))
                                .put("recordedAt", exp.expenseDate)
                        )
                    }
                }
                postJson(
                    url = "$baseUrl/api/v1/sync/expenses",
                    token = config.deviceToken,
                    body = JSONObject().put("expenses", expArray).toString()
                )
            }

            // Upload current stock levels + FIFO batch cost & retail values + low-stock & expiry alerts
            val productMap = catalogDao.getAllProductsOnce().associateBy { it.id }
            val valuations = reportsDao.getBranchStockValuations(config.branchId)
            val valuationArray = JSONArray().apply {
                valuations.forEach { v ->
                    val retailValue = (v.qtyOnHandMilli * v.sellPriceCents) / 1000L
                    put(
                        JSONObject()
                            .put("productId", v.productId)
                            .put("productName", v.productName)
                            .put("productDescription", v.productDescription)
                            .put("baseUom", v.baseUom)
                            .put("qtyOnHandMilli", v.qtyOnHandMilli)
                            .put("stockCostValueCents", v.stockCostValueCents)
                            .put("stockRetailValueCents", retailValue)
                            .put("activeBatchCount", v.activeBatchCount)
                            .put("lowStockBaseQty", productMap[v.productId]?.lowStockBaseQty ?: 0L)
                    )
                }
            }

            val expiryCutoffMs = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30)
            val batchAlertsArray = JSONArray().apply {
                inventoryDao.getActiveBatchesWithExpiry(config.branchId)
                    .filter { (it.expiryDate ?: Long.MAX_VALUE) <= expiryCutoffMs }
                    .forEach { batch ->
                        val prod = productMap[batch.productId]
                        put(
                            JSONObject()
                                .put("batchId", batch.id)
                                .put("productId", batch.productId)
                                .put("productName", prod?.name ?: batch.productId)
                                .put("batchCode", batch.batchCode)
                                .put("baseUom", prod?.baseUom ?: "KG")
                                .put("remainingBaseQty", batch.remainingBaseQty)
                                .put("expiryDateMillis", batch.expiryDate)
                        )
                    }
            }

            val valuationBody = JSONObject()
                .put("asOfTimestamp", System.currentTimeMillis())
                .put("valuations", valuationArray)
                .put("batchAlerts", batchAlertsArray)

            postJson(
                url = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/stock-valuations",
                token = config.deviceToken,
                body = valuationBody.toString()
            )

            reportsDao.updateLastSummarySyncAt(System.currentTimeMillis())
            // Auto-grab any newly issued Portal subscription tokens, push portal-approved staff, then pull catalog
            runCatching { tabletSyncClient.pingSubscription() }
            tabletSyncClient.pushSyncedStaff()
            tabletSyncClient.pullCatalogDelta()
            val prefs = appPreferencesStore.load()
            val cloudIntervalMs = TimeUnit.HOURS.toMillis(6)
            if (prefs.autoBackupCloud &&
                System.currentTimeMillis() - appPreferencesStore.getLastCloudBackupAtMs() >= cloudIntervalMs
            ) {
                runCatching {
                    val rec = backupManager.createBackup(
                        triggerType = "AUTO_CLOUD",
                        externalDirectoryUri = null,
                        keepCount = prefs.backupRetentionCount
                    )
                    backupManager.getInternalBackupFile(rec.fileName)?.let { zipFile ->
                        val res = tabletSyncClient.uploadDatabaseBackup(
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
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun postJson(url: String, token: String, body: String) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-device-token", token)
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        conn.disconnect()
        if (code !in 200..299) error("Sync HTTP $code")
    }

    companion object {
        private const val WORK_NAME = "freshstock_interval_summary_sync"

        fun schedulePeriodic(context: Context, intervalMinutes: Int = 15) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val effectiveWorkManagerMinutes = intervalMinutes.toLong().coerceAtLeast(15L)
            val request = PeriodicWorkRequestBuilder<SummarySyncWorker>(effectiveWorkManagerMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
