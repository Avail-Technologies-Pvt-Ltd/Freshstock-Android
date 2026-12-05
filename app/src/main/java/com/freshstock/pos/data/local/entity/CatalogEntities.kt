package com.freshstock.pos.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "departments")
data class DepartmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "department_id") val departmentId: String? = null
)

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["category_id", "is_active"]),
        Index(value = ["sku"]),
        Index(value = ["barcode"])
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "company_id") val companyId: String,
    @ColumnInfo(name = "category_id") val categoryId: String? = null,
    val sku: String,
    val barcode: String? = null,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "base_uom") val baseUom: String = "KG", // KG prioritized | PIECE
    @ColumnInfo(name = "sell_price_cents") val sellPriceCents: Long,
    @ColumnInfo(name = "wholesale_price_cents") val wholesalePriceCents: Long? = null,
    @ColumnInfo(name = "tax_rate_bps") val taxRateBps: Int = 0,
    @ColumnInfo(name = "low_stock_base_qty") val lowStockBaseQty: Long = 0L,
    @ColumnInfo(name = "reorder_base_qty", defaultValue = "0") val reorderBaseQty: Long = 0L,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "product_uoms",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["product_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["product_id"])]
)
data class ProductUomEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "product_id") val productId: String,
    @ColumnInfo(name = "uom_code") val uomCode: String, // KG, G, BOX_20KG, PACK_500G, PIECE
    @ColumnInfo(name = "display_label") val displayLabel: String,
    @ColumnInfo(name = "factor_to_base") val factorToBase: Long, // KG=1000g, G=1g, BOX_20KG=20000g
    @ColumnInfo(name = "is_default_purchase") val isDefaultPurchase: Boolean = false,
    @ColumnInfo(name = "is_default_sale") val isDefaultSale: Boolean = false,
    @ColumnInfo(name = "override_price_cents") val overridePriceCents: Long? = null
)

@Entity(tableName = "currencies")
data class CurrencyEntity(
    @PrimaryKey val code: String,
    val name: String,
    val symbol: String,
    @ColumnInfo(name = "rate_per_usd") val ratePerUsd: Double,
    @ColumnInfo(name = "is_base") val isBase: Boolean = false,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(tableName = "mass_units")
data class MassUnitEntity(
    @PrimaryKey val code: String,
    val label: String,
    @ColumnInfo(name = "grams_per_unit") val gramsPerUnit: Double,
    @ColumnInfo(name = "is_default_pos") val isDefaultPos: Boolean = false,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)
