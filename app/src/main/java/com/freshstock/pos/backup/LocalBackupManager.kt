package com.freshstock.pos.backup

import android.content.Context
import android.net.Uri
import com.freshstock.pos.data.local.FreshStockDatabase
import com.freshstock.pos.data.local.dao.ReportsDao
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FreshStockDatabase,
    private val reportsDao: ReportsDao
) {
    /**
     * Safely snapshots the live WAL SQLite database using VACUUM INTO, zips it with SHA-256 verification,
     * and optionally copies it to an Android SAF URI (SD card / USB OTG flash drive / Downloads).
     */
    suspend fun createBackup(
        triggerType: String = "MANUAL",
        externalDirectoryUri: Uri? = null,
        keepCount: Int = 14
    ): LocalBackupEntity = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val rawSnapshot = File(context.cacheDir, "freshstock_snapshot_$timestamp.db")
        val zipFileName = "freshstock_backup_${timestamp}.zip"
        val internalBackupDir = File(context.filesDir, "backups").apply { mkdirs() }
        val localZipFile = File(internalBackupDir, zipFileName)

        if (rawSnapshot.exists()) rawSnapshot.delete()

        val writableDb = db.openHelper.writableDatabase
        writableDb.execSQL("VACUUM INTO '${rawSnapshot.absolutePath.replace("'", "''")}'")

        ZipOutputStream(FileOutputStream(localZipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("freshstock_pos.db"))
            FileInputStream(rawSnapshot).use { fis -> fis.copyTo(zos) }
            zos.closeEntry()
        }
        rawSnapshot.delete()

        val sha256 = computeSha256(localZipFile)
        var finalUri = Uri.fromFile(localZipFile).toString()

        if (externalDirectoryUri != null) {
            val docTree = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, externalDirectoryUri)
            val created = docTree?.createFile("application/zip", zipFileName)
            if (created != null) {
                context.contentResolver.openOutputStream(created.uri)?.use { out ->
                    FileInputStream(localZipFile).use { input -> input.copyTo(out) }
                }
                finalUri = created.uri.toString()
            }
        }

        val record = LocalBackupEntity(
            id = UUID.randomUUID().toString(),
            fileName = zipFileName,
            destinationUri = finalUri,
            schemaVersion = FreshStockDatabase.CURRENT_SCHEMA_VERSION,
            sizeBytes = localZipFile.length(),
            checksumSha256 = sha256,
            triggerType = triggerType,
            createdAt = System.currentTimeMillis()
        )
        reportsDao.insertBackupRecord(record)
        rotateOldInternalBackups(internalBackupDir, keepCount = keepCount.coerceIn(3, 60))
        record
    }

    fun getInternalBackupFile(fileName: String): File? {
        val f = File(File(context.filesDir, "backups"), fileName)
        return if (f.exists() && f.length() > 0L) f else null
    }

    suspend fun restoreBackupRecord(backup: LocalBackupEntity): Result<Unit> {
        val localFile = getInternalBackupFile(backup.fileName)
        val uri = if (localFile != null) Uri.fromFile(localFile) else Uri.parse(backup.destinationUri)
        return restoreFromZipUri(uri)
    }

    suspend fun exportBackupRecordToUri(backup: LocalBackupEntity, destUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val localFile = getInternalBackupFile(backup.fileName)
                val inputStream = if (localFile != null) {
                    FileInputStream(localFile)
                } else {
                    context.contentResolver.openInputStream(Uri.parse(backup.destinationUri))
                        ?: error("Saved backup file is no longer accessible")
                }
                inputStream.use { input ->
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        input.copyTo(out)
                    } ?: error("Unable to open destination file for export")
                }
                Unit
            }
        }

    suspend fun deleteBackup(backup: LocalBackupEntity) = withContext(Dispatchers.IO) {
        getInternalBackupFile(backup.fileName)?.delete()
        reportsDao.deleteBackupRecord(backup.id)
    }

    /**
     * Restores a zipped backup file safely after verifying it contains a valid SQLite header.
     * Caller should restart the app process after restore so Room reopens cleanly (running forward migrations if older).
     */
    suspend fun restoreFromZipUri(sourceUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val tempDb = File(context.cacheDir, "restore_candidate.db")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    val entry = zis.nextEntry ?: error("Empty backup archive")
                    require(entry.name.endsWith(".db")) { "Invalid backup payload" }
                    FileOutputStream(tempDb).use { out -> zis.copyTo(out) }
                }
            } ?: error("Unable to open backup URI")

            // Verify SQLite magic header "SQLite format 3\u0000"
            val header = ByteArray(16)
            FileInputStream(tempDb).use { it.read(header) }
            require(String(header, 0, 15, Charsets.US_ASCII) == "SQLite format 3") {
                "Corrupt or non-SQLite backup file"
            }

            db.close()
            val targetDb = context.getDatabasePath(FreshStockDatabase.DB_NAME)
            File(targetDb.absolutePath + "-wal").delete()
            File(targetDb.absolutePath + "-shm").delete()
            tempDb.copyTo(targetDb, overwrite = true)
            tempDb.delete()
            Unit
        }
    }

    private fun rotateOldInternalBackups(dir: File, keepCount: Int) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(keepCount).forEach { it.delete() }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8192)
            var read: Int
            while (fis.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
