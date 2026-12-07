package com.freshstock.pos.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val testDbName = "freshstock_migration_test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FreshStockDatabase::class.java
    )

    @Test
    fun migrate1To2_preservesProductsBatchesAndSales() {
        helper.createDatabase(testDbName, 1).apply {
            execSQL(
                """
                INSERT INTO products (id, company_id, sku, name, description, base_uom, sell_price_cents, tax_rate_bps, low_stock_base_qty, is_active, updated_at)
                VALUES ('p1', 'c1', 'SKU-1', 'Beef Chuck', 'Boneless stewing beef', 'KG', 950, 0, 5000, 1, 1000)
                """.trimIndent()
            )
            close()
        }

        // Run all incremental migrations 1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8 -> 9 -> 10 and assert existing rows survive:
        val migrated = helper.runMigrationsAndValidate(
            testDbName,
            10,
            true,
            DatabaseMigrations.MIGRATION_1_2,
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
            DatabaseMigrations.MIGRATION_6_7,
            DatabaseMigrations.MIGRATION_7_8,
            DatabaseMigrations.MIGRATION_8_9,
            DatabaseMigrations.MIGRATION_9_10
        )
        migrated.query("SELECT name, description, base_uom, reorder_base_qty FROM products WHERE id = 'p1'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("Beef Chuck", cursor.getString(0))
            assertEquals("Boneless stewing beef", cursor.getString(1))
            assertEquals("KG", cursor.getString(2))
            assertEquals(0L, cursor.getLong(3))
        }
        migrated.query("SELECT code, rate_per_usd FROM currencies WHERE code = 'USD'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("USD", cursor.getString(0))
        }
        migrated.query("SELECT code, grams_per_unit FROM mass_units WHERE code = 'KGS'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("KGS", cursor.getString(0))
        }
        migrated.query("SELECT code FROM mass_units WHERE code = 'PIECE'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals("PIECE", cursor.getString(0))
        }
        migrated.query("SELECT COUNT(*) FROM adjustment_reasons").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(5, cursor.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM return_reasons").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(5, cursor.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM expense_categories").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(6, cursor.getInt(0))
        }
        migrated.query("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'users'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            val usersDdl = cursor.getString(0)
            assertEquals(true, usersDdl.contains("username"))
            assertEquals(true, usersDdl.contains("sync_to_portal"))
            assertEquals(true, usersDdl.contains("is_tenant_creator"))
            assertEquals(true, usersDdl.contains("must_change_password"))
            assertEquals(true, usersDdl.contains("otp_code"))
            assertEquals(true, usersDdl.contains("otp_expires_at"))
        }
        migrated.query("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'device_config'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            val ddl = cursor.getString(0)
            assertEquals(true, ddl.contains("subscription_ends_at"))
            assertEquals(true, ddl.contains("grace_period_days"))
            assertEquals(true, ddl.contains("portal_registered"))
            assertEquals(true, ddl.contains("branch_address"))
            assertEquals(true, ddl.contains("logo_path"))
        }
    }
}
