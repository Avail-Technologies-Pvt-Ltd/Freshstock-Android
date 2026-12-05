package com.freshstock.pos.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "print_jobs")
data class PrintJobEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "sale_id") val saleId: String? = null,
    @ColumnInfo(name = "job_type") val jobType: String, // RECEIPT | SHIFT_Z_REPORT | TEST
    @ColumnInfo(name = "escpos_payload", typeAffinity = ColumnInfo.BLOB) val escposPayload: ByteArray,
    val status: String = "QUEUED", // QUEUED | PRINTED | FAILED
    val attempts: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(tableName = "local_backups")
data class LocalBackupEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "destination_uri") val destinationUri: String,
    @ColumnInfo(name = "schema_version") val schemaVersion: Int,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "checksum_sha256") val checksumSha256: String,
    @ColumnInfo(name = "trigger_type") val triggerType: String, // AUTO_SCHEDULED | MANUAL | PRE_UPGRADE
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(tableName = "sync_outbox")
data class SyncOutboxEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "sync_type") val syncType: String, // DAILY_SUMMARY | STOCK_VALUATION
    @ColumnInfo(name = "business_date") val businessDate: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    val status: String = "PENDING", // PENDING | SENT | FAILED
    val attempts: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "sent_at") val sentAt: Long? = null
)
