package com.freshstock.pos.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.freshstock.pos.data.local.dao.CatalogDao
import com.freshstock.pos.data.local.dao.ExpenseDao
import com.freshstock.pos.data.local.dao.InventoryDao
import com.freshstock.pos.data.local.dao.ReportsDao
import com.freshstock.pos.data.local.dao.SalesDao
import com.freshstock.pos.data.local.entity.AdjustmentReasonEntity
import com.freshstock.pos.data.local.entity.AlertDismissalEntity
import com.freshstock.pos.data.local.entity.BatchAdjustmentEntity
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.CreditNoteEntity
import com.freshstock.pos.data.local.entity.CreditNoteItemEntity
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.DepartmentEntity
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.ExpenseCategoryEntity
import com.freshstock.pos.data.local.entity.ExpenseEntity
import com.freshstock.pos.data.local.entity.ExpensePaymentEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.LocalBackupEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.PaymentEntity
import com.freshstock.pos.data.local.entity.PrintJobEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ProductUomEntity
import com.freshstock.pos.data.local.entity.ReturnOutEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.SaleEntity
import com.freshstock.pos.data.local.entity.SaleItemBatchAllocationEntity
import com.freshstock.pos.data.local.entity.SaleItemEntity
import com.freshstock.pos.data.local.entity.ShiftEntity
import com.freshstock.pos.data.local.entity.StockMovementEntity
import com.freshstock.pos.data.local.entity.StockTransferEntity
import com.freshstock.pos.data.local.entity.StockTransferItemEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceItemEntity
import com.freshstock.pos.data.local.entity.SupplierPaymentEntity
import com.freshstock.pos.data.local.entity.SyncOutboxEntity
import com.freshstock.pos.data.local.entity.UserEntity
import java.io.File

@Database(
    entities = [
        DeviceConfigEntity::class,
        UserEntity::class,
        DepartmentEntity::class,
        CategoryEntity::class,
        ProductEntity::class,
        ProductUomEntity::class,
        CurrencyEntity::class,
        MassUnitEntity::class,
        SupplierEntity::class,
        SupplierInvoiceEntity::class,
        SupplierInvoiceItemEntity::class,
        SupplierPaymentEntity::class,
        InventoryBatchEntity::class,
        StockMovementEntity::class,
        AdjustmentReasonEntity::class,
        BatchAdjustmentEntity::class,
        ReturnReasonEntity::class,
        ReturnOutEntity::class,
        CreditNoteEntity::class,
        CreditNoteItemEntity::class,
        StockTransferEntity::class,
        StockTransferItemEntity::class,
        ShiftEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        SaleItemBatchAllocationEntity::class,
        PaymentEntity::class,
        PrintJobEntity::class,
        LocalBackupEntity::class,
        SyncOutboxEntity::class,
        ExpenseCategoryEntity::class,
        ExpenseEntity::class,
        ExpensePaymentEntity::class,
        AlertDismissalEntity::class
    ],
    version = FreshStockDatabase.CURRENT_SCHEMA_VERSION,
    exportSchema = true
)
abstract class FreshStockDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun salesDao(): SalesDao
    abstract fun reportsDao(): ReportsDao
    abstract fun expenseDao(): ExpenseDao

    companion object {
        const val DB_NAME = "freshstock_pos.db"
        const val CURRENT_SCHEMA_VERSION = 10

        /**
         * Builds the Room database safely:
         * 1. Snapshots the existing SQLite DB via VACUUM INTO before any schema upgrade runs.
         * 2. Registers explicit incremental migrations (never fallbackToDestructiveMigration).
         */
        fun build(context: Context): FreshStockDatabase {
            PreUpgradeBackupHelper.snapshotIfUpgradeNeeded(
                context = context,
                dbName = DB_NAME,
                targetVersion = CURRENT_SCHEMA_VERSION
            )

            return Room.databaseBuilder(
                context.applicationContext,
                FreshStockDatabase::class.java,
                DB_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(*DatabaseMigrations.ALL)
                // Intentionally NO fallbackToDestructiveMigration() - local data must never be wiped!
                .build()
        }
    }
}

/**
 * Add every future schema version step here (v1->v2, v2->v3, ...).
 * Prefer additive DDL (ALTER TABLE ... ADD COLUMN ... DEFAULT ...).
 */
object DatabaseMigrations {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `currencies` (
                    `code` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `symbol` TEXT NOT NULL,
                    `rate_per_usd` REAL NOT NULL,
                    `is_base` INTEGER NOT NULL,
                    `is_active` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`code`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `mass_units` (
                    `code` TEXT NOT NULL,
                    `label` TEXT NOT NULL,
                    `grams_per_unit` REAL NOT NULL,
                    `is_default_pos` INTEGER NOT NULL,
                    `is_active` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`code`)
                )
                """.trimIndent()
            )
            db.execSQL("ALTER TABLE sales ADD COLUMN currency_code TEXT NOT NULL DEFAULT 'USD'")
            db.execSQL("ALTER TABLE sales ADD COLUMN exchange_rate REAL NOT NULL DEFAULT 1.0")
            db.execSQL("ALTER TABLE sales ADD COLUMN display_total_cents INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE sales SET display_total_cents = total_cents WHERE display_total_cents = 0")
            db.execSQL("ALTER TABLE payments ADD COLUMN currency_code TEXT NOT NULL DEFAULT 'USD'")
            db.execSQL("ALTER TABLE payments ADD COLUMN exchange_rate REAL NOT NULL DEFAULT 1.0")

            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT OR IGNORE INTO currencies (code, name, symbol, rate_per_usd, is_base, is_active, updated_at)
                VALUES
                    ('USD', 'US Dollar', '$', 1.0, 1, 1, $now),
                    ('ZWG', 'Zimbabwe Gold', 'ZiG', 27.50, 0, 1, $now),
                    ('ZAR', 'South African Rand', 'R', 18.20, 0, 1, $now)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO mass_units (code, label, grams_per_unit, is_default_pos, is_active, updated_at)
                VALUES
                    ('KGS', 'Kilograms (KGS)', 1000.0, 1, 1, $now),
                    ('G', 'Grams (G)', 1.0, 0, 1, $now),
                    ('LBS', 'Pounds (LBS)', 453.59237, 0, 1, $now),
                    ('BOX_20KG', '20kg Carton', 20000.0, 0, 1, $now)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE supplier_invoices ADD COLUMN amount_paid_cents INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE supplier_invoices ADD COLUMN payment_method TEXT NOT NULL DEFAULT 'CASH'")
            db.execSQL("ALTER TABLE supplier_invoices ADD COLUMN payment_reference TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `departments` (
                    `id` TEXT NOT NULL,
                    `company_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("ALTER TABLE categories ADD COLUMN department_id TEXT")
            db.execSQL("ALTER TABLE products ADD COLUMN wholesale_price_cents INTEGER")
            db.execSQL("ALTER TABLE products ADD COLUMN reorder_base_qty INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE supplier_invoices ADD COLUMN discount_cents INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `supplier_payments` (
                    `id` TEXT NOT NULL,
                    `invoice_id` TEXT NOT NULL,
                    `amount_cents` INTEGER NOT NULL,
                    `method` TEXT NOT NULL,
                    `reference` TEXT NOT NULL,
                    `paid_at` INTEGER NOT NULL,
                    `created_by` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplier_payments_invoice_id` ON `supplier_payments` (`invoice_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplier_payments_paid_at` ON `supplier_payments` (`paid_at`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `adjustment_reasons` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `batch_adjustments` (
                    `id` TEXT NOT NULL,
                    `branch_id` TEXT NOT NULL,
                    `batch_id` TEXT NOT NULL,
                    `batch_code` TEXT NOT NULL,
                    `product_id` TEXT NOT NULL,
                    `reason_id` TEXT,
                    `reason_name` TEXT NOT NULL,
                    `adjustment_type` TEXT NOT NULL,
                    `qty_delta_milli` INTEGER NOT NULL,
                    `unit_cost_cents` INTEGER NOT NULL,
                    `notes` TEXT NOT NULL,
                    `is_reversed` INTEGER NOT NULL,
                    `reversed_by` TEXT,
                    `reversed_at` INTEGER,
                    `created_by` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_batch_adjustments_batch_id` ON `batch_adjustments` (`batch_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_batch_adjustments_product_id` ON `batch_adjustments` (`product_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_batch_adjustments_created_at` ON `batch_adjustments` (`created_at`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `return_reasons` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `returns_out` (
                    `id` TEXT NOT NULL,
                    `branch_id` TEXT NOT NULL,
                    `batch_id` TEXT NOT NULL,
                    `batch_code` TEXT NOT NULL,
                    `product_id` TEXT NOT NULL,
                    `supplier_id` TEXT,
                    `reason_id` TEXT,
                    `reason_name` TEXT NOT NULL,
                    `qty_milli` INTEGER NOT NULL,
                    `unit_cost_cents` INTEGER NOT NULL,
                    `refund_amount_cents` INTEGER NOT NULL,
                    `notes` TEXT NOT NULL,
                    `created_by` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_returns_out_batch_id` ON `returns_out` (`batch_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_returns_out_created_at` ON `returns_out` (`created_at`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `credit_notes` (
                    `id` TEXT NOT NULL,
                    `company_id` TEXT NOT NULL,
                    `branch_id` TEXT NOT NULL,
                    `note_number` TEXT NOT NULL,
                    `note_type` TEXT NOT NULL,
                    `sale_id` TEXT,
                    `receipt_number` TEXT,
                    `supplier_id` TEXT,
                    `invoice_id` TEXT,
                    `return_out_id` TEXT,
                    `reason_name` TEXT NOT NULL,
                    `total_amount_cents` INTEGER NOT NULL,
                    `refunded_cents` INTEGER NOT NULL,
                    `currency_code` TEXT NOT NULL,
                    `exchange_rate` REAL NOT NULL,
                    `notes` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `created_by` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_notes_created_at` ON `credit_notes` (`created_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_notes_sale_id` ON `credit_notes` (`sale_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_notes_supplier_id` ON `credit_notes` (`supplier_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `credit_note_items` (
                    `id` TEXT NOT NULL,
                    `credit_note_id` TEXT NOT NULL,
                    `sale_item_id` TEXT,
                    `product_id` TEXT NOT NULL,
                    `product_name` TEXT NOT NULL,
                    `qty_milli` INTEGER NOT NULL,
                    `unit_price_cents` INTEGER NOT NULL,
                    `line_total_cents` INTEGER NOT NULL,
                    `restocked` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`credit_note_id`) REFERENCES `credit_notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_note_items_credit_note_id` ON `credit_note_items` (`credit_note_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `stock_transfers` (
                    `id` TEXT NOT NULL,
                    `branch_id` TEXT NOT NULL,
                    `reference` TEXT NOT NULL,
                    `direction` TEXT NOT NULL,
                    `source_branch_name` TEXT NOT NULL,
                    `source_branch_code` TEXT NOT NULL,
                    `destination_branch_name` TEXT NOT NULL,
                    `destination_branch_code` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `dispatched_by` TEXT NOT NULL,
                    `dispatched_at` INTEGER NOT NULL,
                    `received_by` TEXT,
                    `received_at` INTEGER,
                    `carrier_driver` TEXT NOT NULL,
                    `vehicle_reg` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `inspection_notes` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_transfers_reference` ON `stock_transfers` (`reference`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_transfers_dispatched_at` ON `stock_transfers` (`dispatched_at`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `stock_transfer_items` (
                    `id` TEXT NOT NULL,
                    `transfer_id` TEXT NOT NULL,
                    `product_id` TEXT NOT NULL,
                    `product_name` TEXT NOT NULL,
                    `batch_id` TEXT,
                    `batch_code` TEXT NOT NULL,
                    `expiry_date` INTEGER,
                    `unit_cost_cents` INTEGER NOT NULL,
                    `sell_price_cents` INTEGER NOT NULL,
                    `qty_dispatched_milli` INTEGER NOT NULL,
                    `qty_received_milli` INTEGER,
                    `discrepancy_reason` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`transfer_id`) REFERENCES `stock_transfers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_transfer_items_transfer_id` ON `stock_transfer_items` (`transfer_id`)")

            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT OR IGNORE INTO adjustment_reasons (id, name, type, description, created_at)
                VALUES
                    ('adj-reason-cycle', 'Cycle Count Reconciliation', 'BOTH', 'Physical cold-room stock count difference', $now),
                    ('adj-reason-trim', 'Butchery Trim / Bone Loss', 'DECREASE', 'Deboning, fat trim and moisture loss', $now),
                    ('adj-reason-spoil', 'Cooler Spoilage', 'DECREASE', 'Chiller fault or past shelf-life', $now),
                    ('adj-reason-carcass', 'Carcass Breakup Yield', 'INCREASE', 'Yield gain from primal carcass breaking', $now),
                    ('adj-reason-promo', 'Sampling / Promo', 'DECREASE', 'Customer tasting or promotional sample', $now)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO return_reasons (id, name, created_at)
                VALUES
                    ('ret-reason-temp', 'Off-Spec Temperature', $now),
                    ('ret-reason-expiry', 'Short Expiry on Arrival', $now),
                    ('ret-reason-pack', 'Damaged Vacuum Packaging', $now),
                    ('ret-reason-wrong', 'Wrong Cut Delivered', $now),
                    ('ret-reason-cust', 'Customer Quality Return', $now)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE users ADD COLUMN username TEXT NOT NULL DEFAULT ''")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_users_username` ON `users` (`username`)")
            db.execSQL("UPDATE users SET username = 'owner' WHERE id = 'user-owner-1' AND username = ''")
            db.execSQL("UPDATE users SET username = 'sysadmin' WHERE id = 'user-sysadmin-1' AND username = ''")
            db.execSQL("UPDATE users SET username = 'manager' WHERE id = 'user-manager-1' AND username = ''")
            db.execSQL("UPDATE users SET username = 'supervisor' WHERE id = 'user-supervisor-1' AND username = ''")
            db.execSQL("UPDATE users SET username = 'cashier' WHERE id = 'user-teller-1' AND username = ''")
            db.execSQL("UPDATE users SET username = LOWER(REPLACE(TRIM(full_name), ' ', '.')) WHERE username = ''")
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE device_config ADD COLUMN owner_name TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE device_config ADD COLUMN owner_email TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE device_config ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE device_config ADD COLUMN tax_number TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE device_config ADD COLUMN subscription_ends_at INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE device_config ADD COLUMN grace_period_days INTEGER NOT NULL DEFAULT 30")
            db.execSQL("ALTER TABLE device_config ADD COLUMN last_portal_ping_at INTEGER")
            db.execSQL("ALTER TABLE device_config ADD COLUMN portal_registered INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE device_config ADD COLUMN branch_address TEXT NOT NULL DEFAULT ''")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `expense_categories` (
                    `id` TEXT NOT NULL,
                    `company_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `is_active` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `expenses` (
                    `id` TEXT NOT NULL,
                    `company_id` TEXT NOT NULL,
                    `branch_id` TEXT NOT NULL,
                    `item` TEXT NOT NULL,
                    `category_id` TEXT,
                    `category_name` TEXT NOT NULL,
                    `vendor` TEXT NOT NULL,
                    `total_amount_cents` INTEGER NOT NULL,
                    `amount_paid_cents` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `expense_date` INTEGER NOT NULL,
                    `notes` TEXT NOT NULL,
                    `is_recurring` INTEGER NOT NULL,
                    `recurrence_frequency` TEXT NOT NULL,
                    `recurrence_interval_days` INTEGER NOT NULL,
                    `next_due_date` INTEGER,
                    `auto_mark_paid` INTEGER NOT NULL,
                    `default_payment_method` TEXT NOT NULL,
                    `parent_expense_id` TEXT,
                    `created_by` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_category_id` ON `expenses` (`category_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_expense_date` ON `expenses` (`expense_date`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_next_due_date` ON `expenses` (`next_due_date`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `expense_payments` (
                    `id` TEXT NOT NULL,
                    `expense_id` TEXT NOT NULL,
                    `amount_cents` INTEGER NOT NULL,
                    `method` TEXT NOT NULL,
                    `reference` TEXT NOT NULL,
                    `paid_at` INTEGER NOT NULL,
                    `created_by` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`expense_id`) REFERENCES `expenses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_payments_expense_id` ON `expense_payments` (`expense_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_payments_paid_at` ON `expense_payments` (`paid_at`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `alert_dismissals` (
                    `alert_key` TEXT NOT NULL,
                    `alert_type` TEXT NOT NULL,
                    `dismissed_at` INTEGER NOT NULL,
                    PRIMARY KEY(`alert_key`)
                )
                """.trimIndent()
            )

            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT OR IGNORE INTO mass_units (code, label, grams_per_unit, is_default_pos, is_active, updated_at)
                VALUES ('PIECE', 'Piece (PCS)', 1000.0, 0, 1, $now)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO expense_categories (id, company_id, name, description, is_active, updated_at)
                VALUES
                    ('exp-cat-utils', 'default', 'Utilities', 'Power, water, and generator fuel', 1, $now),
                    ('exp-cat-rent', 'default', 'Rent & Lease', 'Shop and cold-room rent', 1, $now),
                    ('exp-cat-fuel', 'default', 'Cold Chain & Transport', 'Delivery fuel and refrigeration upkeep', 1, $now),
                    ('exp-cat-wages', 'default', 'Wages & Salaries', 'Staff wages and casual labour', 1, $now),
                    ('exp-cat-pack', 'default', 'Packaging & Supplies', 'Bags, trays, labels, and cleaning supplies', 1, $now),
                    ('exp-cat-maint', 'default', 'Maintenance & Repairs', 'Bandsaw blades, scales, and equipment service', 1, $now)
                """.trimIndent()
            )
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE users ADD COLUMN sync_to_portal INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE users ADD COLUMN is_tenant_creator INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                UPDATE users
                SET is_tenant_creator = 1, sync_to_portal = 1
                WHERE id = (
                    SELECT id FROM users
                    WHERE role = 'OWNER' AND id LIKE 'user-owner-%'
                    ORDER BY CASE WHEN id = 'user-owner-1' THEN 1 ELSE 0 END ASC, updated_at ASC
                    LIMIT 1
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE users ADD COLUMN must_change_password INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE users ADD COLUMN otp_code TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE users ADD COLUMN otp_expires_at INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE device_config ADD COLUMN logo_path TEXT NOT NULL DEFAULT ''")
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10
    )
}

/**
 * Protects shop tablets during APK upgrades by taking a compacted VACUUM INTO snapshot
 * before Room executes any pending Migration(oldVersion, newVersion).
 */
object PreUpgradeBackupHelper {
    fun snapshotIfUpgradeNeeded(context: Context, dbName: String, targetVersion: Int) {
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists()) return

        var existingVersion = 0
        try {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            ).use { rawDb ->
                existingVersion = rawDb.version
                if (existingVersion in 1 until targetVersion) {
                    val backupDir = File(context.filesDir, "pre_upgrade_backups").apply { mkdirs() }
                    val snapshot = File(
                        backupDir,
                        "pre_upgrade_v${existingVersion}_to_v${targetVersion}_${System.currentTimeMillis()}.db"
                    )
                    if (snapshot.exists()) snapshot.delete()
                    rawDb.execSQL("VACUUM INTO '${snapshot.absolutePath.replace("'", "''")}'")
                }
            }
        } catch (_: Exception) {
            // Do not block startup if pre-upgrade snapshot cannot be written;
            // Room will still run inside a transactional migration.
        }
    }
}
