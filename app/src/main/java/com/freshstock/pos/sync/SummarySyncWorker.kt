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
import com.freshstock.pos.data.local.dao.ReportsDao
import com.freshstock.pos.data.local.dao.SalesDao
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
    private val tabletSyncClient: TabletSyncClient
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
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
                    put(
                        JSONObject()
                            .put("category", row.categoryName)
                            .put("uom", row.baseUom)
                            .put("qtyBaseMilli", row.qtyBaseMilli)
                            .put("salesCents", row.salesCents)
                    )
                }
            }

            val grossSales = completed.sumOf { it.subtotalCents }
            val discounts = completed.sumOf { it.discountCents }
            val tax = completed.sumOf { it.taxCents }
            val netSales = completed.sumOf { it.totalCents }
            val fifoCogs = completed.sumOf { it.totalFifoCostCents }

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
                        .put("grossProfitCents", netSales - fifoCogs)
                        .put("paymentBreakdown", paymentJson)
                        .put("categoryBreakdown", categoryArray)
                )
            )

            postJson(
                url = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/summaries",
                token = config.deviceToken,
                body = summaryBody.toString()
            )

            // Upload current stock levels + FIFO batch cost & retail values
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
                    )
                }
            }

            val valuationBody = JSONObject()
                .put("asOfTimestamp", System.currentTimeMillis())
                .put("valuations", valuationArray)

            postJson(
                url = "${config.apiBaseUrl.trimEnd('/')}/api/v1/sync/stock-valuations",
                token = config.deviceToken,
                body = valuationBody.toString()
            )

            reportsDao.saveDeviceConfig(config.copy(lastSummarySyncAt = System.currentTimeMillis()))
            // Pull any product/price/staff updates made in the online portal
            tabletSyncClient.pullCatalogDelta()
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

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SummarySyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
