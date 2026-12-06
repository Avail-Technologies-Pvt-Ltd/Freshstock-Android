package com.freshstock.pos.di

import android.content.Context
import com.freshstock.pos.data.local.FreshStockDatabase
import com.freshstock.pos.data.local.dao.CatalogDao
import com.freshstock.pos.data.local.dao.ExpenseDao
import com.freshstock.pos.data.local.dao.InventoryDao
import com.freshstock.pos.data.local.dao.ReportsDao
import com.freshstock.pos.data.local.dao.SalesDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FreshStockDatabase =
        FreshStockDatabase.build(context)

    @Provides fun provideCatalogDao(db: FreshStockDatabase): CatalogDao = db.catalogDao()
    @Provides fun provideInventoryDao(db: FreshStockDatabase): InventoryDao = db.inventoryDao()
    @Provides fun provideSalesDao(db: FreshStockDatabase): SalesDao = db.salesDao()
    @Provides fun provideReportsDao(db: FreshStockDatabase): ReportsDao = db.reportsDao()
    @Provides fun provideExpenseDao(db: FreshStockDatabase): ExpenseDao = db.expenseDao()
}
