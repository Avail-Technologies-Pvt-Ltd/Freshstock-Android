package com.freshstock.pos.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.DepartmentEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ProductUomEntity
import com.freshstock.pos.data.local.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    @Query("SELECT * FROM departments ORDER BY sort_order ASC, name ASC")
    fun observeDepartments(): Flow<List<DepartmentEntity>>

    @Query("SELECT * FROM departments")
    suspend fun getDepartments(): List<DepartmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDepartment(department: DepartmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDepartments(items: List<DepartmentEntity>)

    @Query("SELECT * FROM categories ORDER BY sort_order ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM products WHERE is_active = 1 ORDER BY name ASC")
    fun observeActiveProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY is_active DESC, name ASC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :productId LIMIT 1")
    suspend fun getProductById(productId: String): ProductEntity?

    @Query("SELECT * FROM products ORDER BY name ASC")
    suspend fun getAllProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE LOWER(TRIM(sku)) = LOWER(TRIM(:sku)) LIMIT 1")
    suspend fun getProductBySkuIgnoreCase(sku: String): ProductEntity?

    @Query("SELECT * FROM categories ORDER BY sort_order ASC, name ASC")
    suspend fun getAllCategoriesOnce(): List<CategoryEntity>

    @Query("DELETE FROM products")
    suspend fun deleteAllProducts()

    @Query("SELECT * FROM products WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun getProductByNameIgnoreCase(name: String): ProductEntity?

    @Query("SELECT * FROM categories ORDER BY sort_order ASC LIMIT 1")
    suspend fun getFirstCategory(): CategoryEntity?

    @Query("SELECT * FROM categories WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun getCategoryByNameIgnoreCase(name: String): CategoryEntity?

    @Query("UPDATE products SET category_id = NULL, updated_at = :updatedAt WHERE category_id = :categoryId")
    suspend fun clearCategoryFromProducts(categoryId: String, updatedAt: Long)

    @Query("DELETE FROM categories WHERE id = :categoryId")
    suspend fun deleteCategoryById(categoryId: String)

    @Query("SELECT * FROM products WHERE barcode = :barcode AND is_active = 1 LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    @Query("SELECT * FROM product_uoms WHERE product_id = :productId")
    suspend fun getUomsForProduct(productId: String): List<ProductUomEntity>

    @Query("SELECT * FROM users WHERE is_active = 1 ORDER BY full_name ASC")
    suspend fun getActiveUsers(): List<UserEntity>

    @Query("SELECT * FROM users ORDER BY full_name ASC")
    suspend fun getAllUsersOnce(): List<UserEntity>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: String): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(TRIM(username)) = LOWER(TRIM(:username)) LIMIT 1")
    suspend fun getUserByUsernameIgnoreCase(username: String): UserEntity?

    @Query("SELECT * FROM users ORDER BY full_name ASC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM currencies ORDER BY is_base DESC, is_active DESC, code ASC")
    fun observeCurrencies(): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM currencies WHERE is_active = 1")
    suspend fun getActiveCurrencies(): List<CurrencyEntity>

    @Query("SELECT * FROM mass_units ORDER BY is_default_pos DESC, is_active DESC, grams_per_unit DESC")
    fun observeMassUnits(): Flow<List<MassUnitEntity>>

    @Query("SELECT * FROM mass_units WHERE is_active = 1")
    suspend fun getActiveMassUnits(): List<MassUnitEntity>

    @Query("UPDATE mass_units SET is_default_pos = 0")
    suspend fun clearDefaultPosMassUnits()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(items: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(items: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProductUoms(items: List<ProductUomEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUsers(items: List<UserEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrency(currency: CurrencyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrencies(items: List<CurrencyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMassUnit(unit: MassUnitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMassUnits(items: List<MassUnitEntity>)

    @Query("UPDATE products SET sell_price_cents = :sellPriceCents, updated_at = :updatedAt WHERE id = :productId")
    suspend fun updateProductSellPrice(productId: String, sellPriceCents: Long, updatedAt: Long)

    @Query("UPDATE products SET is_active = :isActive, updated_at = :updatedAt WHERE id = :productId")
    suspend fun updateProductActiveStatus(productId: String, isActive: Boolean, updatedAt: Long)

    @Query("UPDATE products SET sell_price_cents = :sellPriceCents, low_stock_base_qty = :lowStockBaseQty, reorder_base_qty = :reorderBaseQty, is_active = :isActive, updated_at = :updatedAt WHERE id = :productId")
    suspend fun updateProductStockSettings(
        productId: String,
        sellPriceCents: Long,
        lowStockBaseQty: Long,
        reorderBaseQty: Long,
        isActive: Boolean,
        updatedAt: Long
    )

    @Query("UPDATE products SET sell_price_cents = :sellPriceCents, low_stock_base_qty = :lowStockBaseQty, reorder_base_qty = :reorderBaseQty, updated_at = :updatedAt WHERE id = :productId")
    suspend fun updateProductPriceAndThresholds(
        productId: String,
        sellPriceCents: Long,
        lowStockBaseQty: Long,
        reorderBaseQty: Long,
        updatedAt: Long
    )
}
