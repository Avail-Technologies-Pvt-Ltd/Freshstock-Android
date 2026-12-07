package com.freshstock.pos.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.freshstock.pos.preferences.AppPreferencesStore
import com.freshstock.pos.sync.TabletSyncClient
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class LocalBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val backupManager: LocalBackupManager,
    private val appPreferencesStore: AppPreferencesStore,
    private val tabletSyncClient: TabletSyncClient
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = appPreferencesStore.load()
        if (!prefs.autoBackupDaily && !prefs.autoBackupCloud) return Result.success()
        return runCatching {
            val rec = backupManager.createBackup(
                triggerType = "AUTO_SCHEDULED",
                externalDirectoryUri = null,
                keepCount = prefs.backupRetentionCount
            )
            if (prefs.autoBackupCloud) {
                backupManager.getInternalBackupFile(rec.fileName)?.let { zipFile ->
                    val upload = tabletSyncClient.uploadDatabaseBackup(
                        zipFile = zipFile,
                        schemaVersion = rec.schemaVersion,
                        checksumSha256 = rec.checksumSha256,
                        triggerType = "AUTO_DAILY"
                    )
                    if (upload.isSuccess) {
                        appPreferencesStore.markCloudBackupSuccess()
                    }
                }
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val WORK_NAME = "freshstock_daily_local_backup"

        fun syncSchedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<LocalBackupWorker>(24, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
