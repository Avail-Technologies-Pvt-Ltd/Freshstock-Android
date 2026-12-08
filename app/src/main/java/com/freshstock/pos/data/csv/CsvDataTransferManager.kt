package com.freshstock.pos.data.csv

import androidx.room.withTransaction
import com.freshstock.pos.data.local.FreshStockDatabase
import com.freshstock.pos.data.local.dao.CatalogDao
import com.freshstock.pos.data.local.dao.ExpenseDao
import com.freshstock.pos.data.local.dao.InventoryDao
import com.freshstock.pos.data.local.dao.ReportsDao
import com.freshstock.pos.data.local.dao.SalesDao
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.ExpenseCategoryEntity
import com.freshstock.pos.data.local.entity.ExpenseEntity
import com.freshstock.pos.data.local.entity.ExpensePaymentEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.PaymentEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.SaleEntity
import com.freshstock.pos.data.local.entity.SaleItemEntity
import com.freshstock.pos.data.local.entity.ShiftEntity
import com.freshstock.pos.data.local.entity.StockMovementEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

enum class CsvDataset(
    val label: String,
    val fileSlug: String,
    val description: String,
    val expectedColumns: List<String>
) {
    PRODUCTS(
        label = "Products",
        fileSlug = "freshstock_products",
        description = "Catalog items, SKUs, barcodes, categories, selling prices, UOM, and low-stock alerts.",
        expectedColumns = listOf("sku", "barcode", "name", "category", "base_uom", "sell_price", "tax_rate_pct", "low_stock_qty", "reorder_qty", "is_active")
    ),
    STOCK(
        label = "Stock",
        fileSlug = "freshstock_stock",
        description = "FIFO inventory batches, quantities on hand, unit costs, received dates, and expiry dates.",
        expectedColumns = listOf("sku", "product_name", "batch_code", "source_type", "base_uom", "initial_qty", "remaining_qty", "unit_cost", "received_at", "expiry_date", "status")
    ),
    SALES(
        label = "Sales",
        fileSlug = "freshstock_sales",
        description = "Individual sold product line items linked to receipts, quantities, unit prices, and FIFO cost.",
        expectedColumns = listOf("receipt_number", "sold_at", "status", "sku", "product_name", "qty", "uom", "base_qty", "unit_price", "tax", "line_total", "fifo_cost", "currency_code")
    ),
    TRANSACTIONS(
        label = "Transactions",
        fileSlug = "freshstock_transactions",
        description = "Complete receipt headers with totals, discounts, tax, currency rates, and payment tenders.",
        expectedColumns = listOf("receipt_number", "sold_at", "status", "void_reason", "currency_code", "exchange_rate", "subtotal", "discount", "tax", "total", "fifo_cost", "payment_method", "amount_paid", "tendered", "change_given")
    ),
    EXPENSES(
        label = "Expenses",
        fileSlug = "freshstock_expenses",
        description = "Operating expenses, categories, vendors, paid amounts, statuses, dates, and recurrence.",
        expectedColumns = listOf("item", "category", "vendor", "total_amount", "amount_paid", "status", "expense_date", "notes", "is_recurring", "recurrence_frequency", "recurrence_interval_days", "payment_method")
    )
}

enum class CsvImportMode {
    APPEND,
    OVERWRITE
}

data class CsvImportPreview(
    val dataset: CsvDataset,
    val fileName: String,
    val csvText: String,
    val headers: List<String>,
    val rowCount: Int,
    val warning: String? = null
)

data class CsvImportResult(
    val dataset: CsvDataset,
    val mode: CsvImportMode,
    val importedRows: Int,
    val skippedRows: Int
)

object CsvCodec {
    fun escapeCell(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    fun formatRow(cells: List<String>): String = cells.joinToString(",") { escapeCell(it) }

    /**
     * RFC-4180 CSV parser supporting UTF-8 BOM, quoted fields, escaped quotes (""),
     * embedded commas/newlines, and CRLF or LF line endings.
     */
    fun parse(rawText: String): List<List<String>> {
        val text = rawText.removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(field.toString())
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') {
                            i += 1
                        }
                        row.add(field.toString())
                        field.clear()
                        if (row.any { it.isNotBlank() }) rows.add(row)
                        row = mutableListOf()
                    }
                    '\n' -> {
                        row.add(field.toString())
                        field.clear()
                        if (row.any { it.isNotBlank() }) rows.add(row)
                        row = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i += 1
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    fun toMaps(rawText: String): Pair<List<String>, List<Map<String, String>>> {
        val parsed = parse(rawText)
        if (parsed.isEmpty()) return emptyList<String>() to emptyList()
        val headers = parsed.first().map { normalizeHeader(it) }
        val dataRows = parsed.drop(1).map { values ->
            headers.mapIndexed { idx, key ->
                key to values.getOrElse(idx) { "" }.trim()
            }.toMap()
        }
        return headers to dataRows
    }

    fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_')
}

@Singleton
class CsvDataTransferManager @Inject constructor(
    private val db: FreshStockDatabase,
    private val catalogDao: CatalogDao,
    private val inventoryDao: InventoryDao,
    private val salesDao: SalesDao,
    private val expenseDao: ExpenseDao,
    private val reportsDao: ReportsDao
) {
    private val dateTimeFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    private val dateOnlyFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    fun previewImport(dataset: CsvDataset, fileName: String, csvText: String): CsvImportPreview {
        val (headers, rows) = CsvCodec.toMaps(csvText)
        val requiredHint = when (dataset) {
            CsvDataset.PRODUCTS -> listOf("name", "sku")
            CsvDataset.STOCK -> listOf("sku", "product_name")
            CsvDataset.SALES -> listOf("product_name", "sku")
            CsvDataset.TRANSACTIONS -> listOf("receipt_number", "total")
            CsvDataset.EXPENSES -> listOf("item", "total_amount")
        }
        val warning = when {
            headers.isEmpty() -> "File appears empty or has no header row."
            rows.isEmpty() -> "Header found, but there are 0 data rows to import."
            requiredHint.none { it in headers } -> "Columns (${headers.take(5).joinToString(", ")}) may not match ${dataset.label} CSV format."
            else -> null
        }
        return CsvImportPreview(
            dataset = dataset,
            fileName = fileName,
            csvText = csvText,
            headers = headers,
            rowCount = rows.size,
            warning = warning
        )
    }

    suspend fun exportCsv(dataset: CsvDataset): String {
        val cfg = reportsDao.getDeviceConfig()
        val branchId = cfg?.branchId ?: "branch-default"
        val sb = StringBuilder()
        sb.appendLine(CsvCodec.formatRow(dataset.expectedColumns))

        when (dataset) {
            CsvDataset.PRODUCTS -> {
                val cats = catalogDao.getAllCategoriesOnce().associateBy { it.id }
                val products = catalogDao.getAllProductsOnce()
                products.forEach { p ->
                    sb.appendLine(
                        CsvCodec.formatRow(
                            listOf(
                                p.sku,
                                p.barcode.orEmpty(),
                                p.name,
                                cats[p.categoryId]?.name.orEmpty(),
                                p.baseUom,
                                formatCents(p.sellPriceCents),
                                "%.2f".format(Locale.US, p.taxRateBps / 100.0),
                                formatMilli(p.lowStockBaseQty),
                                formatMilli(p.reorderBaseQty),
                                if (p.isActive) "true" else "false"
                            )
                        )
                    )
                }
            }
            CsvDataset.STOCK -> {
                val products = catalogDao.getAllProductsOnce().associateBy { it.id }
                val batches = inventoryDao.getAllBatchesOnce(branchId)
                batches.forEach { b ->
                    val prod = products[b.productId]
                    sb.appendLine(
                        CsvCodec.formatRow(
                            listOf(
                                prod?.sku.orEmpty(),
                                prod?.name ?: b.productId,
                                b.batchCode,
                                b.sourceType,
                                prod?.baseUom ?: "KG",
                                formatMilli(b.initialBaseQty),
                                formatMilli(b.remainingBaseQty),
                                formatCents(b.unitCostCents),
                                formatTimestamp(b.receivedAt),
                                b.expiryDate?.let { formatDate(it) }.orEmpty(),
                                b.status
                            )
                        )
                    )
                }
            }
            CsvDataset.SALES -> {
                val products = catalogDao.getAllProductsOnce().associateBy { it.id }
                val items = salesDao.getAllSaleItemsWithHeaderOnce()
                items.forEach { row ->
                    val sku = products[row.productId]?.sku.orEmpty()
                    sb.appendLine(
                        CsvCodec.formatRow(
                            listOf(
                                row.receiptNumber,
                                formatTimestamp(row.soldAt),
                                row.saleStatus,
                                sku,
                                row.productName,
                                formatMilli(row.inputQtyMilli),
                                row.inputUomCode,
                                formatMilli(row.baseQtySold),
                                formatCents(row.unitPriceCents),
                                "0.00",
                                formatCents(row.lineTotalCents),
                                formatCents(row.fifoCostCents),
                                row.currencyCode
                            )
                        )
                    )
                }
            }
            CsvDataset.TRANSACTIONS -> {
                val sales = salesDao.getAllSalesOnce()
                val paymentsBySale = salesDao.getAllPaymentsOnce().groupBy { it.saleId }
                sales.forEach { s ->
                    val pays = paymentsBySale[s.id].orEmpty()
                    val firstPay = pays.firstOrNull()
                    val paidTotal = pays.sumOf { it.amountCents }
                    sb.appendLine(
                        CsvCodec.formatRow(
                            listOf(
                                s.receiptNumber,
                                formatTimestamp(s.soldAt),
                                s.status,
                                s.voidReason.orEmpty(),
                                s.currencyCode,
                                "%.4f".format(Locale.US, s.exchangeRate),
                                formatCents(s.subtotalCents),
                                formatCents(s.discountCents),
                                formatCents(s.taxCents),
                                formatCents(s.totalCents),
                                formatCents(s.totalFifoCostCents),
                                firstPay?.method ?: "CASH",
                                formatCents(if (paidTotal > 0L) paidTotal else s.totalCents),
                                firstPay?.tenderedCents?.let { formatCents(it) }.orEmpty(),
                                firstPay?.changeGivenCents?.let { formatCents(it) }.orEmpty()
                            )
                        )
                    )
                }
            }
            CsvDataset.EXPENSES -> {
                val expenses = expenseDao.getAllExpensesOnce()
                expenses.forEach { e ->
                    sb.appendLine(
                        CsvCodec.formatRow(
                            listOf(
                                e.item,
                                e.categoryName,
                                e.vendor,
                                formatCents(e.totalAmountCents),
                                formatCents(e.amountPaidCents),
                                e.status,
                                formatDate(e.expenseDate),
                                e.notes,
                                if (e.isRecurring) "true" else "false",
                                e.recurrenceFrequency,
                                e.recurrenceIntervalDays.toString(),
                                e.defaultPaymentMethod
                            )
                        )
                    )
                }
            }
        }
        return sb.toString()
    }

    suspend fun importCsv(
        dataset: CsvDataset,
        csvText: String,
        mode: CsvImportMode,
        actorUserId: String
    ): CsvImportResult = db.withTransaction {
        val cfg = reportsDao.getDeviceConfig()
            ?: error("Device must be configured before importing CSV data")
        val (_, rows) = CsvCodec.toMaps(csvText)
        if (rows.isEmpty()) {
            return@withTransaction CsvImportResult(dataset, mode, 0, 0)
        }
        val now = System.currentTimeMillis()
        var imported = 0
        var skipped = 0

        when (dataset) {
            CsvDataset.PRODUCTS -> {
                if (mode == CsvImportMode.OVERWRITE) {
                    catalogDao.deleteAllProducts()
                }
                val existingCats = catalogDao.getAllCategoriesOnce().associateBy { it.name.lowercase(Locale.US) }.toMutableMap()
                val defaultDeptId = catalogDao.getDepartments().firstOrNull()?.id
                val existingProducts = catalogDao.getAllProductsOnce().associateBy { it.sku.uppercase(Locale.US) }.toMutableMap()
                var skuSeq = existingProducts.size + 1

                rows.forEach { r ->
                    val name = r.firstNonBlank("name", "product_name", "product").trim()
                    if (name.isBlank()) {
                        skipped += 1
                        return@forEach
                    }
                    var sku = r.firstNonBlank("sku", "product_sku").trim().uppercase(Locale.US)
                    if (sku.isBlank()) {
                        do {
                            sku = "PR-${skuSeq.toString().padStart(4, '0')}"
                            skuSeq += 1
                        } while (sku in existingProducts)
                    }
                    val barcode = r.firstNonBlank("barcode", "bc").trim().ifBlank { null }
                    val catName = r.firstNonBlank("category", "category_name").trim()
                    val catId = if (catName.isNotBlank()) {
                        val key = catName.lowercase(Locale.US)
                        existingCats[key]?.id ?: run {
                            val created = CategoryEntity(
                                id = "cat-${UUID.randomUUID().toString().take(8)}",
                                companyId = cfg.companyId,
                                name = catName,
                                sortOrder = existingCats.size + 1,
                                updatedAt = now,
                                departmentId = defaultDeptId
                            )
                            catalogDao.upsertCategory(created)
                            existingCats[key] = created
                            created.id
                        }
                    } else null

                    val rawUom = r.firstNonBlank("base_uom", "uom", "sell_uom").trim().uppercase(Locale.US)
                    val baseUom = if (rawUom == "PIECE" || rawUom == "PCS" || rawUom == "EA" || rawUom == "UNIT") "PIECE" else "KG"
                    val existing = existingProducts[sku]
                    val sellCents = parseCents(r.firstNonBlank("sell_price", "price", "sell_price_usd"), existing?.sellPriceCents ?: 0L)
                    val taxBps = ((r.firstNonBlank("tax_rate_pct", "tax_pct", "tax_rate").toDoubleOrNull() ?: ((existing?.taxRateBps ?: 0) / 100.0)) * 100.0)
                        .toInt().coerceIn(0, 10_000)
                    val lowQty = parseMilli(r.firstNonBlank("low_stock_qty", "low_stock"), existing?.lowStockBaseQty ?: 0L)
                    val reorderQty = parseMilli(r.firstNonBlank("reorder_qty", "reorder_level"), existing?.reorderBaseQty ?: lowQty)
                    val isActive = parseBool(r.firstNonBlank("is_active", "active"), existing?.isActive ?: true)

                    val entity = ProductEntity(
                        id = existing?.id ?: "prod-${UUID.randomUUID().toString().take(8)}",
                        companyId = cfg.companyId,
                        categoryId = catId ?: existing?.categoryId,
                        sku = sku,
                        barcode = barcode ?: existing?.barcode,
                        name = name,
                        description = "",
                        baseUom = baseUom,
                        sellPriceCents = sellCents,
                        taxRateBps = taxBps,
                        lowStockBaseQty = lowQty,
                        reorderBaseQty = reorderQty,
                        isActive = isActive,
                        updatedAt = now
                    )
                    catalogDao.upsertProduct(entity)
                    existingProducts[sku] = entity
                    imported += 1
                }
            }

            CsvDataset.STOCK -> {
                if (mode == CsvImportMode.OVERWRITE) {
                    inventoryDao.deleteAllBatchesForBranch(cfg.branchId)
                }
                val productsBySku = catalogDao.getAllProductsOnce().associateBy { it.sku.uppercase(Locale.US) }.toMutableMap()
                val productsByName = productsBySku.values.associateBy { it.name.lowercase(Locale.US) }.toMutableMap()
                var nextSeq = cfg.nextBatchSeq
                var skuAutoSeq = productsBySku.size + 1

                rows.forEach { r ->
                    val skuRaw = r.firstNonBlank("sku", "product_sku").trim().uppercase(Locale.US)
                    val prodName = r.firstNonBlank("product_name", "name", "product").trim()
                    if (skuRaw.isBlank() && prodName.isBlank()) {
                        skipped += 1
                        return@forEach
                    }
                    val prod = productsBySku[skuRaw]
                        ?: productsByName[prodName.lowercase(Locale.US)]
                        ?: run {
                            var newSku = skuRaw
                            if (newSku.isBlank()) {
                                do {
                                    newSku = "PR-${skuAutoSeq.toString().padStart(4, '0')}"
                                    skuAutoSeq += 1
                                } while (newSku in productsBySku)
                            }
                            val rawUom = r.firstNonBlank("base_uom", "uom").uppercase(Locale.US)
                            val baseUom = if (rawUom == "PIECE" || rawUom == "PCS") "PIECE" else "KG"
                            val created = ProductEntity(
                                id = "prod-${UUID.randomUUID().toString().take(8)}",
                                companyId = cfg.companyId,
                                sku = newSku,
                                name = prodName.ifBlank { newSku },
                                description = "",
                                baseUom = baseUom,
                                sellPriceCents = 0L,
                                isActive = true,
                                updatedAt = now
                            )
                            catalogDao.upsertProduct(created)
                            productsBySku[newSku] = created
                            productsByName[created.name.lowercase(Locale.US)] = created
                            created
                        }

                    val remQty = parseMilli(r.firstNonBlank("remaining_qty", "qty_on_hand", "qty", "quantity"), 0L)
                    val initQty = parseMilli(r.firstNonBlank("initial_qty", "initial_base_qty"), remQty).coerceAtLeast(remQty)
                    val costCents = parseCents(r.firstNonBlank("unit_cost", "cost", "unit_cost_usd"), 0L)
                    val batchCodeRaw = r.firstNonBlank("batch_code", "batch").trim()
                    val existingBatch = if (batchCodeRaw.isNotBlank()) {
                        inventoryDao.getBatchByCodeIgnoreCase(cfg.branchId, batchCodeRaw)
                    } else null
                    val seq = existingBatch?.createdSeq ?: nextSeq++
                    val batchCode = batchCodeRaw.ifBlank {
                        "${cfg.branchCode}-IMP-${seq.toString().padStart(4, '0')}"
                    }
                    val receivedAt = parseTimestamp(r.firstNonBlank("received_at", "date"), now)
                    val expiryDate = r.firstNonBlank("expiry_date", "expiry").takeIf { it.isNotBlank() }?.let { parseTimestamp(it, now) }
                    val sourceType = r.firstNonBlank("source_type").uppercase(Locale.US).ifBlank { "OPENING_STOCK" }
                    val status = r.firstNonBlank("status").uppercase(Locale.US).ifBlank {
                        if (remQty <= 0L) "DEPLETED" else "ACTIVE"
                    }

                    val batch = InventoryBatchEntity(
                        id = existingBatch?.id ?: UUID.randomUUID().toString(),
                        companyId = cfg.companyId,
                        branchId = cfg.branchId,
                        productId = prod.id,
                        sourceType = sourceType,
                        sourceItemId = existingBatch?.sourceItemId,
                        batchCode = batchCode,
                        receivedAt = receivedAt,
                        createdSeq = seq,
                        expiryDate = expiryDate,
                        initialBaseQty = initQty,
                        remainingBaseQty = remQty,
                        unitCostCents = costCents,
                        status = status
                    )
                    inventoryDao.upsertBatches(listOf(batch))
                    inventoryDao.insertStockMovement(
                        StockMovementEntity(
                            id = UUID.randomUUID().toString(),
                            branchId = cfg.branchId,
                            productId = prod.id,
                            batchId = batch.id,
                            movementType = "ADJUSTMENT",
                            qtyDelta = remQty,
                            unitCostCents = costCents,
                            notes = "CSV Stock Import ($batchCode)",
                            createdBy = actorUserId,
                            createdAt = now
                        )
                    )
                    imported += 1
                }
                if (nextSeq != cfg.nextBatchSeq) {
                    reportsDao.saveDeviceConfig(cfg.copy(nextBatchSeq = nextSeq))
                }
            }

            CsvDataset.TRANSACTIONS -> {
                if (mode == CsvImportMode.OVERWRITE) {
                    salesDao.deleteAllSales()
                }
                val shiftId = ensureImportShift(cfg, actorUserId, now)
                rows.forEach { r ->
                    val receipt = r.firstNonBlank("receipt_number", "receipt", "invoice_number").trim()
                    if (receipt.isBlank()) {
                        skipped += 1
                        return@forEach
                    }
                    val existing = salesDao.getSaleByReceiptNumberIgnoreCase(receipt)
                    val soldAt = parseTimestamp(r.firstNonBlank("sold_at", "date", "timestamp"), now)
                    val status = r.firstNonBlank("status").uppercase(Locale.US).ifBlank { "COMPLETED" }
                    val voidReason = r.firstNonBlank("void_reason").ifBlank { null }
                    val currencyCode = r.firstNonBlank("currency_code", "currency").uppercase(Locale.US).ifBlank { cfg.currencyCode }
                    val exchangeRate = (r.firstNonBlank("exchange_rate", "rate").toDoubleOrNull() ?: 1.0).coerceAtLeast(0.0001)
                    val totalCents = parseCents(r.firstNonBlank("total", "total_amount", "amount"), 0L)
                    val discountCents = parseCents(r.firstNonBlank("discount"), 0L)
                    val taxCents = parseCents(r.firstNonBlank("tax"), 0L)
                    val subtotalCents = parseCents(r.firstNonBlank("subtotal"), (totalCents + discountCents - taxCents).coerceAtLeast(0L))
                    val fifoCostCents = parseCents(r.firstNonBlank("fifo_cost", "cogs", "cost"), 0L)

                    val saleId = existing?.id ?: UUID.randomUUID().toString()
                    val sale = SaleEntity(
                        id = saleId,
                        companyId = cfg.companyId,
                        branchId = cfg.branchId,
                        terminalId = cfg.terminalId,
                        shiftId = existing?.shiftId ?: shiftId,
                        cashierId = existing?.cashierId ?: actorUserId,
                        receiptNumber = receipt,
                        subtotalCents = subtotalCents,
                        discountCents = discountCents,
                        taxCents = taxCents,
                        totalCents = totalCents,
                        totalFifoCostCents = fifoCostCents,
                        status = status,
                        voidReason = voidReason,
                        soldAt = soldAt,
                        currencyCode = currencyCode,
                        exchangeRate = exchangeRate,
                        displayTotalCents = (totalCents * exchangeRate).roundToLong()
                    )
                    salesDao.upsertSale(sale)

                    val method = r.firstNonBlank("payment_method", "method").uppercase(Locale.US).ifBlank { "CASH" }
                    val paidCents = parseCents(r.firstNonBlank("amount_paid", "paid"), totalCents)
                    val tendered = r.firstNonBlank("tendered").takeIf { it.isNotBlank() }?.let { parseCents(it, paidCents) }
                    val changeGiven = r.firstNonBlank("change_given", "change").takeIf { it.isNotBlank() }?.let { parseCents(it, 0L) }
                    salesDao.deletePaymentsForSale(saleId)
                    salesDao.upsertPayments(
                        listOf(
                            PaymentEntity(
                                id = UUID.randomUUID().toString(),
                                saleId = saleId,
                                method = method,
                                amountCents = paidCents,
                                tenderedCents = tendered,
                                changeGivenCents = changeGiven,
                                reference = "CSV Import",
                                paidAt = soldAt,
                                currencyCode = currencyCode,
                                exchangeRate = exchangeRate
                            )
                        )
                    )
                    imported += 1
                }
            }

            CsvDataset.SALES -> {
                if (mode == CsvImportMode.OVERWRITE) {
                    salesDao.deleteAllSaleItems()
                }
                val shiftId = ensureImportShift(cfg, actorUserId, now)
                val productsBySku = catalogDao.getAllProductsOnce().associateBy { it.sku.uppercase(Locale.US) }
                val productsByName = productsBySku.values.associateBy { it.name.lowercase(Locale.US) }
                val touchedCreatedSales = mutableMapOf<String, SaleEntity>()

                rows.forEach { r ->
                    val prodName = r.firstNonBlank("product_name", "name", "product").trim()
                    val sku = r.firstNonBlank("sku", "product_sku").trim().uppercase(Locale.US)
                    if (prodName.isBlank() && sku.isBlank()) {
                        skipped += 1
                        return@forEach
                    }
                    val matchedProd = productsBySku[sku] ?: productsByName[prodName.lowercase(Locale.US)]
                    val receipt = r.firstNonBlank("receipt_number", "receipt").trim().ifBlank {
                        "IMP-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
                    }
                    val soldAt = parseTimestamp(r.firstNonBlank("sold_at", "date"), now)
                    val status = r.firstNonBlank("status").uppercase(Locale.US).ifBlank { "COMPLETED" }
                    val currencyCode = r.firstNonBlank("currency_code", "currency").uppercase(Locale.US).ifBlank { cfg.currencyCode }
                    val inputQtyMilli = parseMilli(r.firstNonBlank("qty", "input_qty", "quantity"), 1000L)
                    val baseQtySold = parseMilli(r.firstNonBlank("base_qty", "base_qty_sold"), inputQtyMilli)
                    val uom = r.firstNonBlank("uom", "input_uom", "base_uom").uppercase(Locale.US)
                        .ifBlank { matchedProd?.baseUom ?: "KG" }
                    val unitPriceCents = parseCents(r.firstNonBlank("unit_price", "price"), matchedProd?.sellPriceCents ?: 0L)
                    val taxCents = parseCents(r.firstNonBlank("tax"), 0L)
                    val computedTotal = ((baseQtySold * unitPriceCents) / 1000L)
                    val lineTotalCents = parseCents(r.firstNonBlank("line_total", "total"), computedTotal)
                    val fifoCostCents = parseCents(r.firstNonBlank("fifo_cost", "cost"), 0L)

                    val existingSale = salesDao.getSaleByReceiptNumberIgnoreCase(receipt)
                    val saleId = if (existingSale != null) {
                        existingSale.id
                    } else {
                        val created = touchedCreatedSales[receipt] ?: SaleEntity(
                            id = UUID.randomUUID().toString(),
                            companyId = cfg.companyId,
                            branchId = cfg.branchId,
                            terminalId = cfg.terminalId,
                            shiftId = shiftId,
                            cashierId = actorUserId,
                            receiptNumber = receipt,
                            subtotalCents = 0L,
                            discountCents = 0L,
                            taxCents = 0L,
                            totalCents = 0L,
                            totalFifoCostCents = 0L,
                            status = status,
                            soldAt = soldAt,
                            currencyCode = currencyCode,
                            exchangeRate = 1.0,
                            displayTotalCents = 0L
                        )
                        val updatedSale = created.copy(
                            subtotalCents = created.subtotalCents + lineTotalCents,
                            taxCents = created.taxCents + taxCents,
                            totalCents = created.totalCents + lineTotalCents,
                            totalFifoCostCents = created.totalFifoCostCents + fifoCostCents,
                            displayTotalCents = created.totalCents + lineTotalCents
                        )
                        touchedCreatedSales[receipt] = updatedSale
                        salesDao.upsertSale(updatedSale)
                        updatedSale.id
                    }

                    salesDao.upsertSaleItems(
                        listOf(
                            SaleItemEntity(
                                id = UUID.randomUUID().toString(),
                                saleId = saleId,
                                productId = matchedProd?.id ?: "imported-${sku.ifBlank { prodName.lowercase(Locale.US) }}",
                                productName = prodName.ifBlank { matchedProd?.name ?: sku },
                                descriptionSnapshot = "",
                                inputQtyMilli = inputQtyMilli,
                                inputUomCode = uom,
                                baseQtySold = baseQtySold,
                                unitPriceCents = unitPriceCents,
                                taxCents = taxCents,
                                lineTotalCents = lineTotalCents,
                                fifoCostCents = fifoCostCents
                            )
                        )
                    )
                    imported += 1
                }
            }

            CsvDataset.EXPENSES -> {
                if (mode == CsvImportMode.OVERWRITE) {
                    expenseDao.deleteAllExpenses()
                }
                rows.forEach { r ->
                    val item = r.firstNonBlank("item", "title", "expense", "name").trim()
                    if (item.isBlank()) {
                        skipped += 1
                        return@forEach
                    }
                    val catName = r.firstNonBlank("category", "category_name").trim().ifBlank { "General" }
                    val existingCat = expenseDao.getCategoryByNameIgnoreCase(catName)
                    val catId = existingCat?.id ?: run {
                        val created = ExpenseCategoryEntity(
                            id = "expcat-${UUID.randomUUID().toString().take(8)}",
                            companyId = cfg.companyId,
                            name = catName,
                            description = "",
                            isActive = true,
                            updatedAt = now
                        )
                        expenseDao.upsertExpenseCategory(created)
                        created.id
                    }
                    val vendor = r.firstNonBlank("vendor", "supplier", "payee").trim()
                    val totalCents = parseCents(r.firstNonBlank("total_amount", "amount", "total"), 0L)
                    val paidCents = parseCents(r.firstNonBlank("amount_paid", "paid"), 0L).coerceAtMost(totalCents.coerceAtLeast(0L))
                    val status = r.firstNonBlank("status").uppercase(Locale.US).ifBlank {
                        when {
                            paidCents <= 0L -> "UNPAID"
                            paidCents >= totalCents -> "PAID"
                            else -> "PARTIAL"
                        }
                    }
                    val expenseDate = parseTimestamp(r.firstNonBlank("expense_date", "date"), now)
                    val notes = r.firstNonBlank("notes", "note").trim()
                    val isRecurring = parseBool(r.firstNonBlank("is_recurring", "recurring"), false)
                    val freq = r.firstNonBlank("recurrence_frequency", "frequency").uppercase(Locale.US)
                        .ifBlank { if (isRecurring) "MONTHLY" else "NONE" }
                    val intervalDays = (r.firstNonBlank("recurrence_interval_days", "interval_days").toIntOrNull() ?: 30).coerceAtLeast(1)
                    val payMethod = r.firstNonBlank("payment_method", "default_payment_method", "method").uppercase(Locale.US).ifBlank { "CASH" }

                    val expenseId = "exp-${UUID.randomUUID().toString().take(8)}"
                    expenseDao.upsertExpense(
                        ExpenseEntity(
                            id = expenseId,
                            companyId = cfg.companyId,
                            branchId = cfg.branchId,
                            item = item,
                            categoryId = catId,
                            categoryName = catName,
                            vendor = vendor,
                            totalAmountCents = totalCents,
                            amountPaidCents = paidCents,
                            status = status,
                            expenseDate = expenseDate,
                            notes = notes,
                            isRecurring = isRecurring,
                            recurrenceFrequency = freq,
                            recurrenceIntervalDays = intervalDays,
                            nextDueDate = null,
                            autoMarkPaid = false,
                            defaultPaymentMethod = payMethod,
                            createdBy = actorUserId,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    if (paidCents > 0L) {
                        expenseDao.insertExpensePayment(
                            ExpensePaymentEntity(
                                id = UUID.randomUUID().toString(),
                                expenseId = expenseId,
                                amountCents = paidCents,
                                method = payMethod,
                                reference = "CSV Import",
                                paidAt = expenseDate,
                                createdBy = actorUserId
                            )
                        )
                    }
                    imported += 1
                }
            }
        }

        CsvImportResult(dataset = dataset, mode = mode, importedRows = imported, skippedRows = skipped)
    }

    private suspend fun ensureImportShift(
        cfg: com.freshstock.pos.data.local.entity.DeviceConfigEntity,
        actorUserId: String,
        now: Long
    ): String {
        val open = salesDao.getOpenShift()
        if (open != null) return open.id
        val shiftId = "shift-imp-${UUID.randomUUID().toString().take(8)}"
        salesDao.insertShift(
            ShiftEntity(
                id = shiftId,
                companyId = cfg.companyId,
                branchId = cfg.branchId,
                terminalId = cfg.terminalId,
                openedBy = actorUserId,
                openedAt = now
            )
        )
        return shiftId
    }

    private fun Map<String, String>.firstNonBlank(vararg keys: String): String {
        for (k in keys) {
            val v = this[k]
            if (!v.isNullOrBlank()) return v
        }
        return ""
    }

    private fun formatCents(cents: Long): String = "%.2f".format(Locale.US, cents / 100.0)

    private fun formatMilli(milli: Long): String = "%.3f".format(Locale.US, milli / 1000.0)

    private fun formatTimestamp(ms: Long): String = dateTimeFormat.get()!!.format(Date(ms))

    private fun formatDate(ms: Long): String = dateOnlyFormat.get()!!.format(Date(ms))

    private fun parseCents(raw: String, fallback: Long): Long {
        val cleaned = raw.replace(Regex("[^0-9.-]"), "")
        val d = cleaned.toDoubleOrNull() ?: return fallback
        return (d * 100.0).roundToLong()
    }

    private fun parseMilli(raw: String, fallback: Long): Long {
        val cleaned = raw.replace(Regex("[^0-9.-]"), "")
        val d = cleaned.toDoubleOrNull() ?: return fallback
        return (d * 1000.0).roundToLong()
    }

    private fun parseBool(raw: String, fallback: Boolean): Boolean = when (raw.trim().lowercase(Locale.US)) {
        "true", "1", "yes", "y", "active" -> true
        "false", "0", "no", "n", "inactive" -> false
        else -> fallback
    }

    private fun parseTimestamp(raw: String, fallback: Long): Long {
        val clean = raw.trim()
        if (clean.isBlank()) return fallback
        clean.toLongOrNull()?.let { num ->
            return if (num < 10_000_000_000L) num * 1000L else num
        }
        val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy")
        for (pattern in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                fmt.parse(clean)?.time
            }.getOrNull()?.let { return it }
        }
        return fallback
    }
}
