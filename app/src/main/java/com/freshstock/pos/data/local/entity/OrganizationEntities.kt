package com.freshstock.pos.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "device_config")
data class DeviceConfigEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "company_name") val companyName: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "branch_code") val branchCode: String,
    @ColumnInfo(name = "branch_name") val branchName: String,
    @ColumnInfo(name = "terminal_id") val terminalId: String,
    @ColumnInfo(name = "terminal_code") val terminalCode: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String = "USD",
    @ColumnInfo(name = "receipt_footer") val receiptFooter: String = "Thank you for your business!",
    @ColumnInfo(name = "printer_width_mm") val printerWidthMm: Int = 58,
    @ColumnInfo(name = "next_receipt_seq") val nextReceiptSeq: Long = 1L,
    @ColumnInfo(name = "next_batch_seq") val nextBatchSeq: Long = 1L,
    @ColumnInfo(name = "last_summary_sync_at") val lastSummarySyncAt: Long? = null,
    @ColumnInfo(name = "last_catalog_sync_at") val lastCatalogSyncAt: Long? = null,
    @ColumnInfo(name = "api_base_url") val apiBaseUrl: String = "",
    @ColumnInfo(name = "device_token") val deviceToken: String = "",
    @ColumnInfo(name = "owner_name") val ownerName: String = "",
    @ColumnInfo(name = "owner_email") val ownerEmail: String = "",
    @ColumnInfo(name = "phone") val phone: String = "",
    @ColumnInfo(name = "branch_address", defaultValue = "") val branchAddress: String = "",
    @ColumnInfo(name = "tax_number") val taxNumber: String = "",
    @ColumnInfo(name = "subscription_ends_at") val subscriptionEndsAt: Long = 0L,
    @ColumnInfo(name = "grace_period_days") val gracePeriodDays: Int = 30,
    @ColumnInfo(name = "last_portal_ping_at") val lastPortalPingAt: Long? = null,
    @ColumnInfo(name = "portal_registered") val portalRegistered: Boolean = false,
    @ColumnInfo(name = "logo_path", defaultValue = "") val logoPath: String = ""
)

@Entity(
    tableName = "users",
    indices = [Index(value = ["username"])]
)
data class UserEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "branch_id") val branchId: String? = null,
    @ColumnInfo(name = "username", defaultValue = "") val username: String = "",
    @ColumnInfo(name = "full_name") val fullName: String,
    val role: String, // SYSTEM_ADMIN | OWNER | BRANCH_MANAGER | SUPERVISOR | TELLER
    @ColumnInfo(name = "pin_hash") val pinHash: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "sync_to_portal", defaultValue = "0") val syncToPortal: Boolean = false,
    @ColumnInfo(name = "is_tenant_creator", defaultValue = "0") val isTenantCreator: Boolean = false,
    @ColumnInfo(name = "must_change_password", defaultValue = "0") val mustChangePassword: Boolean = false,
    @ColumnInfo(name = "otp_code", defaultValue = "") val otpCode: String = "",
    @ColumnInfo(name = "otp_expires_at", defaultValue = "0") val otpExpiresAt: Long = 0L
)
