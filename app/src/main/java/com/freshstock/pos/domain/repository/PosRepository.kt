package com.freshstock.pos.domain.repository

import androidx.room.withTransaction
import com.freshstock.pos.data.local.FreshStockDatabase
import com.freshstock.pos.data.local.entity.AdjustmentReasonEntity
import com.freshstock.pos.data.local.entity.AlertDismissalEntity
import com.freshstock.pos.data.local.entity.BatchAdjustmentEntity
import com.freshstock.pos.data.local.entity.CategoryEntity
import com.freshstock.pos.data.local.entity.CreditNoteEntity
import com.freshstock.pos.data.local.entity.CreditNoteItemEntity
import com.freshstock.pos.data.local.entity.CurrencyEntity
import com.freshstock.pos.data.local.entity.DepartmentEntity
import com.freshstock.pos.data.local.entity.ExpenseCategoryEntity
import com.freshstock.pos.data.local.entity.ExpenseEntity
import com.freshstock.pos.data.local.entity.ExpensePaymentEntity
import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import com.freshstock.pos.data.local.entity.MassUnitEntity
import com.freshstock.pos.data.local.entity.PaymentEntity
import com.freshstock.pos.data.local.entity.PrintJobEntity
import com.freshstock.pos.data.local.entity.ProductEntity
import com.freshstock.pos.data.local.entity.ReturnOutEntity
import com.freshstock.pos.data.local.entity.ReturnReasonEntity
import com.freshstock.pos.data.local.entity.SaleEntity
import com.freshstock.pos.data.local.entity.SaleItemBatchAllocationEntity
import com.freshstock.pos.data.local.entity.SaleItemEntity
import com.freshstock.pos.data.local.entity.StockMovementEntity
import com.freshstock.pos.data.local.entity.StockTransferEntity
import com.freshstock.pos.data.local.entity.StockTransferItemEntity
import com.freshstock.pos.data.local.entity.SupplierEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceEntity
import com.freshstock.pos.data.local.entity.SupplierInvoiceItemEntity
import com.freshstock.pos.data.local.entity.SupplierPaymentEntity
import com.freshstock.pos.domain.fifo.CurrencyConverter
import com.freshstock.pos.domain.fifo.FifoAllocator
import com.freshstock.pos.domain.fifo.UomConverter
import com.freshstock.pos.printing.DayEndCashflowDetailRow
import com.freshstock.pos.printing.DayEndReportData
import com.freshstock.pos.printing.EscPosFormatter
import com.freshstock.pos.printing.ProductLabelPrintData
import com.freshstock.pos.printing.ReceiptLinePrintData
import com.freshstock.pos.printing.ReceiptLogoEncoder
import com.freshstock.pos.printing.ReceiptPrintData
import com.freshstock.pos.printing.ReorderPrintItemData
import com.freshstock.pos.printing.ReportPeriodMode
import com.freshstock.pos.printing.StockReconcileItemData
import com.freshstock.pos.printing.StockSummaryPrintData
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

data class SupplierInvoiceLineDraft(
    val productId: String? = null,
    val newProductName: String? = null,
    val newProductBaseUom: String = "KG",
    val inputQtyMilli: Long,
    val inputUomCode: String,
    val factorToBase: Long,
    val unitCostPerInputCents: Long,
    val expiryDate: Long? = null,
    val sellPriceCents: Long? = null
)

data class PosCartLineDraft(
    val productId: String,
    val baseQtySold: Long,
    val inputQtyMilli: Long,
    val inputUomCode: String,
    val unitPriceCents: Long,
    val overrideLineTotalCents: Long? = null
)

data class PaymentDraft(
    val method: String,
    val amountCents: Long,
    val tenderedCents: Long? = null,
    val reference: String? = null
)

data class CustomerReturnItemDraft(
    val saleItemId: String,
    val productId: String,
    val productName: String,
    val qtyMilli: Long,
    val unitPriceCents: Long,
    val lineTotalCents: Long,
    val restockToFifo: Boolean
)

data class TransferDispatchLineDraft(
    val batchId: String,
    val qtyMilli: Long
)

data class TransferReceiveLineDraft(
    val itemId: String,
    val qtyReceivedMilli: Long,
    val discrepancyReason: String = ""
)

data class IncomingTransferLineDraft(
    val productId: String,
    val batchCode: String,
    val qtyReceivedMilli: Long,
    val unitCostCents: Long,
    val expiryDate: Long? = null
)

@Singleton
class PosRepository @Inject constructor(
    private val db: FreshStockDatabase
) {
    private val catalogDao = db.catalogDao()
    private val inventoryDao = db.inventoryDao()
    private val salesDao = db.salesDao()
    private val reportsDao = db.reportsDao()
    private val expenseDao = db.expenseDao()

    /**
     * Records a supplier invoice offline and automatically generates one FIFO batch per line item.
     */
    suspend fun receiveSupplierInvoice(
        supplierId: String?,
        newSupplierName: String? = null,
        invoiceNumber: String,
        invoiceDate: Long,
        receivedAt: Long,
        lines: List<SupplierInvoiceLineDraft>,
        notes: String,
        amountPaidCents: Long = 0L,
        paymentMethod: String = "CASH",
        paymentReference: String = "",
        discountCents: Long = 0L,
        userId: String
    ): String = db.withTransaction {
        val config = reportsDao.getDeviceConfig()
            ?: error("Device must be configured before receiving stock")

        val now = System.currentTimeMillis()
        val resolvedSupplierId = if (!supplierId.isNullOrBlank()) {
            supplierId
        } else {
            val cleanSupName = newSupplierName?.trim().orEmpty()
            require(cleanSupName.isNotBlank()) { "Supplier is required" }
            val existingSup = inventoryDao.getSupplierByNameIgnoreCase(cleanSupName)
            if (existingSup != null) {
                existingSup.id
            } else {
                val createdSup = SupplierEntity(
                    id = UUID.randomUUID().toString(),
                    companyId = config.companyId,
                    name = cleanSupName,
                    updatedAt = now
                )
                inventoryDao.upsertSuppliers(listOf(createdSup))
                createdSup.id
            }
        }

        val invoiceId = UUID.randomUUID().toString()
        val invoiceItems = mutableListOf<SupplierInvoiceItemEntity>()
        val batches = mutableListOf<InventoryBatchEntity>()
        val movements = mutableListOf<StockMovementEntity>()
        val newlyCreatedProducts = mutableMapOf<String, ProductEntity>()
        var totalCost = 0L
        var batchSeq = config.nextBatchSeq

        for (line in lines) {
            val baseQtyReceived = UomConverter.toBaseQty(line.inputQtyMilli, line.factorToBase)
            val lineTotalCost = (line.inputQtyMilli * line.unitCostPerInputCents) / 1000L
            // Exact cost per 1000 base units (i.e. per KG or per PIECE)
            val unitCostPerBase = if (baseQtyReceived > 0L) {
                (lineTotalCost * 1000L) / baseQtyReceived
            } else {
                0L
            }

            val product = if (!line.productId.isNullOrBlank()) {
                catalogDao.getProductById(line.productId)
                    ?.let { existingProd ->
                        val nextSell = line.sellPriceCents?.coerceAtLeast(0L)
                        if (nextSell != null && nextSell != existingProd.sellPriceCents) {
                            existingProd.copy(sellPriceCents = nextSell, updatedAt = now).also {
                                catalogDao.upsertProduct(it)
                            }
                        } else {
                            existingProd
                        }
                    }
                    ?: error("Product ${line.productId} not found")
            } else {
                val cleanProdName = line.newProductName?.trim().orEmpty()
                require(cleanProdName.isNotBlank()) { "Product name is required" }
                val key = cleanProdName.lowercase()
                newlyCreatedProducts[key]
                    ?: catalogDao.getProductByNameIgnoreCase(cleanProdName)
                    ?: run {
                        val slug = cleanProdName.uppercase().filter { it.isLetterOrDigit() }.take(8).ifBlank { "CUT" }
                        val prodId = "prod-${UUID.randomUUID().toString().take(8)}"
                        val firstCatId = catalogDao.getFirstCategory()?.id
                        val created = ProductEntity(
                            id = prodId,
                            companyId = config.companyId,
                            categoryId = firstCatId,
                            sku = "$slug-${prodId.takeLast(3).uppercase()}",
                            barcode = null,
                            name = cleanProdName,
                            description = "Created from receiving invoice $invoiceNumber",
                            baseUom = line.newProductBaseUom.uppercase(),
                            sellPriceCents = line.sellPriceCents?.coerceAtLeast(0L) ?: 0L,
                            taxRateBps = 0,
                            lowStockBaseQty = 0L,
                            reorderBaseQty = 0L,
                            isActive = true,
                            updatedAt = now
                        )
                        catalogDao.upsertProduct(created)
                        newlyCreatedProducts[key] = created
                        created
                    }
            }

            val itemId = UUID.randomUUID().toString()
            invoiceItems.add(
                SupplierInvoiceItemEntity(
                    id = itemId,
                    invoiceId = invoiceId,
                    productId = product.id,
                    descriptionSnapshot = product.description,
                    inputQtyMilli = line.inputQtyMilli,
                    inputUomCode = line.inputUomCode,
                    baseQtyReceived = baseQtyReceived,
                    unitCostPerInputCents = line.unitCostPerInputCents,
                    unitCostPerBaseCents = unitCostPerBase,
                    lineTotalCostCents = lineTotalCost,
                    expiryDate = line.expiryDate
                )
            )

            val batchId = UUID.randomUUID().toString()
            val batchCode = "${config.branchCode}-B${batchSeq.toString().padStart(5, '0')}"
            batches.add(
                InventoryBatchEntity(
                    id = batchId,
                    companyId = config.companyId,
                    branchId = config.branchId,
                    productId = product.id,
                    sourceType = "SUPPLIER_INVOICE",
                    sourceItemId = itemId,
                    batchCode = batchCode,
                    receivedAt = receivedAt,
                    createdSeq = batchSeq,
                    expiryDate = line.expiryDate,
                    initialBaseQty = baseQtyReceived,
                    remainingBaseQty = baseQtyReceived,
                    unitCostCents = unitCostPerBase,
                    status = "ACTIVE"
                )
            )

            movements.add(
                StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    branchId = config.branchId,
                    productId = product.id,
                    batchId = batchId,
                    movementType = "INVOICE_IN",
                    qtyDelta = baseQtyReceived,
                    unitCostCents = unitCostPerBase,
                    referenceId = invoiceId,
                    notes = "Invoice $invoiceNumber",
                    createdBy = userId,
                    createdAt = receivedAt
                )
            )

            totalCost += lineTotalCost
            batchSeq++
        }

        val netInvoiceTotal = (totalCost - discountCents.coerceAtLeast(0L)).coerceAtLeast(0L)
        val invoiceStatus = when {
            amountPaidCents >= netInvoiceTotal && netInvoiceTotal > 0L -> "PAID"
            amountPaidCents > 0L -> "PARTIAL"
            else -> "UNPAID"
        }
        val payTime = System.currentTimeMillis()
        inventoryDao.insertInvoice(
            SupplierInvoiceEntity(
                id = invoiceId,
                companyId = config.companyId,
                branchId = config.branchId,
                terminalId = config.terminalId,
                supplierId = resolvedSupplierId,
                invoiceNumber = invoiceNumber,
                invoiceDate = invoiceDate,
                receivedAt = receivedAt,
                totalCostCents = netInvoiceTotal,
                notes = notes,
                status = invoiceStatus,
                createdBy = userId,
                createdAt = payTime,
                amountPaidCents = amountPaidCents.coerceAtLeast(0L),
                paymentMethod = paymentMethod,
                paymentReference = paymentReference.trim(),
                discountCents = discountCents.coerceAtLeast(0L)
            )
        )
        if (amountPaidCents > 0L) {
            inventoryDao.insertSupplierPayment(
                SupplierPaymentEntity(
                    id = UUID.randomUUID().toString(),
                    invoiceId = invoiceId,
                    amountCents = amountPaidCents,
                    method = paymentMethod,
                    reference = paymentReference.trim(),
                    paidAt = payTime,
                    createdBy = userId
                )
            )
        }
        inventoryDao.insertInvoiceItems(invoiceItems)
        inventoryDao.insertBatches(batches)
        inventoryDao.insertStockMovements(movements)
        reportsDao.setNextBatchSeq(batchSeq)
        invoiceId
    }

    /**
     * Completes an offline POS sale:
     * - Deducts quantities using FIFO across oldest batches
     * - Persists sale, items, batch allocations, payments & stock movements locally forever
     * - Queues an ESC/POS receipt print job
     */
    suspend fun completeSale(
        shiftId: String,
        cashierId: String,
        cashierName: String,
        cartLines: List<PosCartLineDraft>,
        payments: List<PaymentDraft>,
        discountCents: Long = 0L,
        currencyCode: String = "USD",
        exchangeRate: Double = 1.0
    ): SaleEntity = db.withTransaction {
        val config = reportsDao.getDeviceConfig()
            ?: error("Device must be configured before making sales")

        val now = System.currentTimeMillis()
        val saleId = UUID.randomUUID().toString()
        var candidateSeq = config.nextReceiptSeq.coerceAtLeast(1L)
        var receiptNumber: String
        while (true) {
            receiptNumber = "${config.branchCode}-${config.terminalCode}-${
                candidateSeq.toString().padStart(6, '0')
            }"
            if (!salesDao.receiptNumberExists(receiptNumber)) break
            candidateSeq++
        }

        var subtotalCents = 0L
        var taxTotalCents = 0L
        var totalFifoCostCents = 0L

        val saleItems = mutableListOf<SaleItemEntity>()
        val allocations = mutableListOf<SaleItemBatchAllocationEntity>()
        val movements = mutableListOf<StockMovementEntity>()
        val printLines = mutableListOf<ReceiptLinePrintData>()

        val requestedByProduct = cartLines.groupBy { it.productId }.mapValues { (_, items) ->
            items.sumOf { it.baseQtySold }
        }
        for ((productId, totalRequestedQty) in requestedByProduct) {
            val product = catalogDao.getProductById(productId)
                ?: error("Product $productId not found")
            if (!product.isActive) {
                error("${product.name} is inactive on POS. Enable it in Stock Management before selling.")
            }
            if (product.sellPriceCents <= 0L) {
                error("${product.name} has no selling price set. Set a price in Stock Management before selling.")
            }
            val availableQty = inventoryDao.getActiveFifoBatches(productId, config.branchId)
                .sumOf { it.remainingBaseQty.coerceAtLeast(0L) }
            if (totalRequestedQty > availableQty) {
                error(
                    "Insufficient stock for ${product.name}: requested ${UomConverter.formatBaseQty(totalRequestedQty, product.baseUom)}, " +
                        "available ${UomConverter.formatBaseQty(availableQty, product.baseUom)}. Receive stock before selling."
                )
            }
        }

        for (line in cartLines) {
            val product = catalogDao.getProductById(line.productId)
                ?: error("Product ${line.productId} not found")

            val baseQtySold = line.baseQtySold
            val lineSubtotal = line.overrideLineTotalCents
                ?: UomConverter.computeLineTotalCents(baseQtySold, line.unitPriceCents)
            val lineTax = (lineSubtotal * product.taxRateBps) / 10_000L

            val activeBatches = inventoryDao.getActiveFifoBatches(product.id, config.branchId)
            val fifoResult = FifoAllocator.allocate(baseQtySold, activeBatches, requireFullStock = true)

            val saleItemId = UUID.randomUUID().toString()
            saleItems.add(
                SaleItemEntity(
                    id = saleItemId,
                    saleId = saleId,
                    productId = product.id,
                    productName = product.name,
                    descriptionSnapshot = product.description,
                    inputQtyMilli = line.inputQtyMilli,
                    inputUomCode = line.inputUomCode,
                    baseQtySold = baseQtySold,
                    unitPriceCents = line.unitPriceCents,
                    taxCents = lineTax,
                    lineTotalCents = lineSubtotal + lineTax,
                    fifoCostCents = fifoResult.totalFifoCostCents
                )
            )

            for (slice in fifoResult.slices) {
                allocations.add(
                    SaleItemBatchAllocationEntity(
                        id = UUID.randomUUID().toString(),
                        saleItemId = saleItemId,
                        batchId = slice.batchId,
                        allocatedQty = slice.allocatedQty,
                        unitCostCents = slice.unitCostCents,
                        costTotalCents = slice.costTotalCents
                    )
                )

                if (slice.batchId != null && slice.newRemainingQty != null) {
                    inventoryDao.updateBatchRemaining(slice.batchId, slice.newRemainingQty)
                }

                movements.add(
                    StockMovementEntity(
                        id = UUID.randomUUID().toString(),
                        branchId = config.branchId,
                        productId = product.id,
                        batchId = slice.batchId,
                        movementType = "SALE_FIFO_OUT",
                        qtyDelta = -slice.allocatedQty,
                        unitCostCents = slice.unitCostCents,
                        referenceId = saleId,
                        notes = "Receipt $receiptNumber",
                        createdBy = cashierId,
                        createdAt = now
                    )
                )
            }

            val qtyLabel = if (product.baseUom.equals("PIECE", ignoreCase = true)) {
                UomConverter.formatBaseQty(baseQtySold, "PIECE")
            } else {
                "${"%.2f".format(line.inputQtyMilli / 1000.0)} ${line.inputUomCode}"
            }
            printLines.add(
                ReceiptLinePrintData(
                    name = product.name,
                    qtyFormatted = qtyLabel,
                    unitPriceCents = CurrencyConverter.toDisplayCents(line.unitPriceCents, exchangeRate),
                    lineTotalCents = CurrencyConverter.toDisplayCents(lineSubtotal + lineTax, exchangeRate)
                )
            )

            subtotalCents += lineSubtotal
            taxTotalCents += lineTax
            totalFifoCostCents += fifoResult.totalFifoCostCents
        }

        val totalCents = (subtotalCents - discountCents + taxTotalCents).coerceAtLeast(0L)
        val displayTotalCents = CurrencyConverter.toDisplayCents(totalCents, exchangeRate)
        val sale = SaleEntity(
            id = saleId,
            companyId = config.companyId,
            branchId = config.branchId,
            terminalId = config.terminalId,
            shiftId = shiftId,
            cashierId = cashierId,
            receiptNumber = receiptNumber,
            subtotalCents = subtotalCents,
            discountCents = discountCents,
            taxCents = taxTotalCents,
            totalCents = totalCents,
            totalFifoCostCents = totalFifoCostCents,
            status = "COMPLETED",
            soldAt = now,
            currencyCode = currencyCode,
            exchangeRate = exchangeRate,
            displayTotalCents = displayTotalCents
        )

        val paymentEntities = payments.map { p ->
            val change = if (p.method == "CASH" && p.tenderedCents != null) {
                (p.tenderedCents - p.amountCents).coerceAtLeast(0L)
            } else {
                null
            }
            PaymentEntity(
                id = UUID.randomUUID().toString(),
                saleId = saleId,
                method = p.method,
                amountCents = p.amountCents,
                tenderedCents = p.tenderedCents,
                changeGivenCents = change,
                reference = p.reference,
                paidAt = now,
                currencyCode = currencyCode,
                exchangeRate = exchangeRate
            )
        }

        salesDao.insertSale(sale)
        salesDao.insertSaleItems(saleItems)
        salesDao.insertBatchAllocations(allocations)
        salesDao.insertPayments(paymentEntities)
        inventoryDao.insertStockMovements(movements)
        reportsDao.setNextReceiptSeq(candidateSeq + 1L)

        val displayPayments = paymentEntities.map { p ->
            p.copy(
                amountCents = CurrencyConverter.toDisplayCents(p.amountCents, exchangeRate),
                changeGivenCents = p.changeGivenCents?.let { CurrencyConverter.toDisplayCents(it, exchangeRate) }
            )
        }
        val escposBytes = EscPosFormatter(config.printerWidthMm).formatReceipt(
            ReceiptPrintData(
                companyName = config.companyName,
                branchName = config.branchName,
                phone = config.phone,
                branchAddress = config.branchAddress,
                taxNumber = config.taxNumber,
                receiptNumber = receiptNumber,
                cashierName = cashierName,
                soldAtMillis = now,
                currencyCode = currencyCode,
                lines = printLines,
                subtotalCents = CurrencyConverter.toDisplayCents(subtotalCents, exchangeRate),
                discountCents = CurrencyConverter.toDisplayCents(discountCents, exchangeRate),
                taxCents = CurrencyConverter.toDisplayCents(taxTotalCents, exchangeRate),
                totalCents = displayTotalCents,
                payments = displayPayments,
                footerText = config.receiptFooter,
                logoRasterEscPos = ReceiptLogoEncoder.encodeEscPosLogo(config.logoPath, config.printerWidthMm)
            )
        )

        reportsDao.insertPrintJob(
            PrintJobEntity(
                id = UUID.randomUUID().toString(),
                saleId = saleId,
                jobType = "RECEIPT",
                escposPayload = escposBytes,
                status = "QUEUED",
                createdAt = now
            )
        )

        sale
    }

    /**
     * Voids a sale and restores exact quantities back to the original FIFO batches.
     */
    suspend fun voidSale(saleId: String, reason: String, userId: String) = db.withTransaction {
        val sale = salesDao.getSaleById(saleId) ?: error("Sale not found")
        if (sale.status == "VOIDED") return@withTransaction

        val items = salesDao.getSaleItems(saleId)
        val now = System.currentTimeMillis()
        val returnMovements = mutableListOf<StockMovementEntity>()

        for (item in items) {
            val allocations = salesDao.getAllocationsForSaleItem(item.id)
            for (alloc in allocations) {
                if (alloc.batchId != null) {
                    val batch = inventoryDao.getBatchById(alloc.batchId)
                    if (batch != null) {
                        inventoryDao.updateBatchRemaining(
                            batchId = batch.id,
                            remainingQty = batch.remainingBaseQty + alloc.allocatedQty
                        )
                    }
                }
                returnMovements.add(
                    StockMovementEntity(
                        id = UUID.randomUUID().toString(),
                        branchId = sale.branchId,
                        productId = item.productId,
                        batchId = alloc.batchId,
                        movementType = "VOID_RETURN",
                        qtyDelta = alloc.allocatedQty,
                        unitCostCents = alloc.unitCostCents,
                        referenceId = sale.id,
                        notes = "Void ${sale.receiptNumber}: $reason",
                        createdBy = userId,
                        createdAt = now
                    )
                )
            }
        }

        inventoryDao.insertStockMovements(returnMovements)
        salesDao.markSaleVoided(saleId, reason)
    }

    /**
     * Records spoilage/trim weight loss against oldest FIFO batches.
     */
    suspend fun recordSpoilage(
        productId: String,
        lossBaseQty: Long,
        reason: String,
        userId: String
    ) = db.withTransaction {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val batches = inventoryDao.getActiveFifoBatches(productId, config.branchId)
        val fifo = FifoAllocator.allocate(lossBaseQty, batches)
        val now = System.currentTimeMillis()

        val movements = fifo.slices.map { slice ->
            if (slice.batchId != null && slice.newRemainingQty != null) {
                inventoryDao.updateBatchRemaining(slice.batchId, slice.newRemainingQty)
            }
            StockMovementEntity(
                id = UUID.randomUUID().toString(),
                branchId = config.branchId,
                productId = productId,
                batchId = slice.batchId,
                movementType = "SPOILAGE",
                qtyDelta = -slice.allocatedQty,
                unitCostCents = slice.unitCostCents,
                notes = reason,
                createdBy = userId,
                createdAt = now
            )
        }
        inventoryDao.insertStockMovements(movements)
    }

    suspend fun addSupplier(name: String, phone: String, notes: String): SupplierEntity {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val supplier = SupplierEntity(
            id = UUID.randomUUID().toString(),
            companyId = config.companyId,
            name = name.trim(),
            phone = phone.trim(),
            notes = notes.trim(),
            updatedAt = System.currentTimeMillis()
        )
        inventoryDao.upsertSuppliers(listOf(supplier))
        return supplier
    }

    suspend fun queueTestPrintJob() {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val formatter = EscPosFormatter(config.printerWidthMm)
        val now = System.currentTimeMillis()
        val testData = ReceiptPrintData(
            companyName = config.companyName,
            branchName = config.branchName,
            phone = config.phone,
            branchAddress = config.branchAddress,
            taxNumber = config.taxNumber,
            receiptNumber = "${config.branchCode}-${config.terminalCode}-TEST",
            cashierName = "Printer Test",
            soldAtMillis = now,
            currencyCode = config.currencyCode,
            lines = listOf(
                ReceiptLinePrintData("Test Beef Cut (58/80mm)", "1.000 kg", 1000L, 1000L)
            ),
            subtotalCents = 1000L,
            discountCents = 0L,
            taxCents = 0L,
            totalCents = 1000L,
            payments = listOf(
                PaymentEntity("test-pay", "test-sale", "CASH", 1000L, 1000L, 0L, null, now)
            ),
            footerText = config.receiptFooter,
            logoRasterEscPos = ReceiptLogoEncoder.encodeEscPosLogo(config.logoPath, config.printerWidthMm)
        )
        reportsDao.insertPrintJob(
            PrintJobEntity(
                id = UUID.randomUUID().toString(),
                saleId = null,
                jobType = "TEST",
                escposPayload = formatter.formatReceipt(testData),
                status = "QUEUED",
                createdAt = now
            )
        )
    }

    suspend fun requeueSaleReceipt(saleId: String) {
        val existingJob = reportsDao.getReceiptPrintJobForSale(saleId)
        if (existingJob != null) {
            reportsDao.insertPrintJob(
                existingJob.copy(
                    id = UUID.randomUUID().toString(),
                    status = "QUEUED",
                    attempts = 0,
                    lastError = null,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun upsertProduct(product: ProductEntity) {
        catalogDao.upsertProduct(product)
    }

    suspend fun saveProductWithCategory(
        product: ProductEntity,
        newCategoryName: String?
    ): ProductEntity = db.withTransaction {
        val resolvedCatId = if (product.categoryId == null && !newCategoryName.isNullOrBlank()) {
            val cleanCat = newCategoryName.trim()
            val existing = catalogDao.getCategoryByNameIgnoreCase(cleanCat)
            if (existing != null) {
                existing.id
            } else {
                val created = CategoryEntity(
                    id = "cat-${UUID.randomUUID().toString().take(8)}",
                    companyId = product.companyId,
                    name = cleanCat,
                    sortOrder = (catalogDao.getFirstCategory()?.sortOrder ?: 0) + 10,
                    updatedAt = System.currentTimeMillis(),
                    departmentId = catalogDao.getDepartments().firstOrNull()?.id
                )
                catalogDao.upsertCategory(created)
                created.id
            }
        } else {
            product.categoryId
        }
        val existingProduct = catalogDao.getProductById(product.id)
        val finalProd = if (existingProduct != null) {
            product.copy(
                categoryId = resolvedCatId,
                sellPriceCents = existingProduct.sellPriceCents,
                lowStockBaseQty = existingProduct.lowStockBaseQty,
                reorderBaseQty = existingProduct.reorderBaseQty,
                isActive = existingProduct.isActive
            )
        } else {
            product.copy(categoryId = resolvedCatId)
        }
        catalogDao.upsertProduct(finalProd)
        finalProd
    }

    suspend fun upsertCategory(category: CategoryEntity) {
        catalogDao.upsertCategory(category)
    }

    suspend fun deleteCategory(categoryId: String) = db.withTransaction {
        catalogDao.clearCategoryFromProducts(categoryId, System.currentTimeMillis())
        catalogDao.deleteCategoryById(categoryId)
    }

    suspend fun upsertCurrency(currency: CurrencyEntity) {
        catalogDao.upsertCurrency(currency)
    }

    suspend fun upsertMassUnit(unit: MassUnitEntity, makeDefaultPos: Boolean) = db.withTransaction {
        if (makeDefaultPos) {
            catalogDao.clearDefaultPosMassUnits()
        }
        catalogDao.upsertMassUnit(unit.copy(isDefaultPos = makeDefaultPos))
    }

    suspend fun adjustStockFifo(
        productId: String,
        deltaBaseGrams: Long,
        unitCostCents: Long,
        reason: String,
        userId: String
    ) = db.withTransaction {
        if (deltaBaseGrams == 0L) return@withTransaction
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val now = System.currentTimeMillis()

        if (deltaBaseGrams > 0L) {
            val batchSeq = config.nextBatchSeq
            val batchId = UUID.randomUUID().toString()
            val batchCode = "${config.branchCode}-ADJ-${batchSeq.toString().padStart(4, '0')}"
            inventoryDao.insertBatches(
                listOf(
                    InventoryBatchEntity(
                        id = batchId,
                        companyId = config.companyId,
                        branchId = config.branchId,
                        productId = productId,
                        sourceType = "ADJUSTMENT_IN",
                        sourceItemId = null,
                        batchCode = batchCode,
                        receivedAt = now,
                        createdSeq = batchSeq,
                        expiryDate = null,
                        initialBaseQty = deltaBaseGrams,
                        remainingBaseQty = deltaBaseGrams,
                        unitCostCents = unitCostCents.coerceAtLeast(0L),
                        status = "ACTIVE"
                    )
                )
            )
            inventoryDao.insertStockMovement(
                StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    branchId = config.branchId,
                    productId = productId,
                    batchId = batchId,
                    movementType = "ADJUSTMENT",
                    qtyDelta = deltaBaseGrams,
                    unitCostCents = unitCostCents.coerceAtLeast(0L),
                    notes = reason.ifBlank { "Manual stock addition" },
                    createdBy = userId,
                    createdAt = now
                )
            )
            reportsDao.setNextBatchSeq(batchSeq + 1)
        } else {
            val deductQty = kotlin.math.abs(deltaBaseGrams)
            val batches = inventoryDao.getActiveFifoBatches(productId, config.branchId)
            val fifo = FifoAllocator.allocate(deductQty, batches, unitCostCents.coerceAtLeast(0L))
            val movements = fifo.slices.map { slice ->
                if (slice.batchId != null && slice.newRemainingQty != null) {
                    inventoryDao.updateBatchRemaining(slice.batchId, slice.newRemainingQty)
                }
                StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    branchId = config.branchId,
                    productId = productId,
                    batchId = slice.batchId,
                    movementType = "ADJUSTMENT",
                    qtyDelta = -slice.allocatedQty,
                    unitCostCents = slice.unitCostCents,
                    notes = reason.ifBlank { "Manual stock reduction" },
                    createdBy = userId,
                    createdAt = now
                )
            }
            inventoryDao.insertStockMovements(movements)
        }
    }

    suspend fun markBatchExpired(batchId: String, userId: String) = db.withTransaction {
        val batch = inventoryDao.getBatchById(batchId) ?: return@withTransaction
        val config = reportsDao.getDeviceConfig() ?: return@withTransaction
        val remaining = batch.remainingBaseQty
        if (remaining > 0L) {
            inventoryDao.insertStockMovement(
                StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    branchId = config.branchId,
                    productId = batch.productId,
                    batchId = batch.id,
                    movementType = "SPOILAGE",
                    qtyDelta = -remaining,
                    unitCostCents = batch.unitCostCents,
                    notes = "Batch ${batch.batchCode} marked expired",
                    createdBy = userId,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        inventoryDao.updateBatchRemaining(batch.id, 0L)
        inventoryDao.updateBatchStatus(batch.id, "EXPIRED")
    }

    // ─── Departments, Price & Threshold Helpers ───────────────────────────

    suspend fun upsertDepartment(department: DepartmentEntity) {
        catalogDao.upsertDepartment(department)
    }

    suspend fun updateProductPriceAndThresholds(
        productId: String,
        sellPriceCents: Long,
        lowStockBaseQty: Long,
        reorderBaseQty: Long
    ) {
        catalogDao.updateProductPriceAndThresholds(
            productId = productId,
            sellPriceCents = sellPriceCents.coerceAtLeast(0L),
            lowStockBaseQty = lowStockBaseQty.coerceAtLeast(0L),
            reorderBaseQty = reorderBaseQty.coerceAtLeast(0L),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateProductStockSettings(
        productId: String,
        sellPriceCents: Long,
        lowStockBaseQty: Long,
        reorderBaseQty: Long,
        isActive: Boolean
    ) {
        catalogDao.updateProductStockSettings(
            productId = productId,
            sellPriceCents = sellPriceCents.coerceAtLeast(0L),
            lowStockBaseQty = lowStockBaseQty.coerceAtLeast(0L),
            reorderBaseQty = reorderBaseQty.coerceAtLeast(0L),
            isActive = isActive,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateCompanyDetails(
        companyName: String,
        branchName: String,
        branchCode: String,
        branchAddress: String,
        phone: String,
        taxNumber: String,
        receiptFooter: String
    ) = db.withTransaction {
        val existing = reportsDao.getDeviceConfig() ?: error("Device not configured")
        reportsDao.updateCompanyProfileFields(
            companyName = companyName.trim().ifBlank { existing.companyName },
            branchName = branchName.trim().ifBlank { existing.branchName },
            branchCode = branchCode.trim().uppercase().ifBlank { existing.branchCode },
            branchAddress = branchAddress.trim(),
            phone = phone.trim(),
            taxNumber = taxNumber.trim(),
            receiptFooter = receiptFooter.trim()
        )
    }

    suspend fun updateCompanyLogo(logoPath: String) = db.withTransaction {
        reportsDao.getDeviceConfig() ?: error("Device not configured")
        reportsDao.updateCompanyLogoPath(logoPath)
    }

    suspend fun applyMassPriceUpdates(updates: List<Pair<String, Long>>) = db.withTransaction {
        val now = System.currentTimeMillis()
        for ((productId, newPriceCents) in updates) {
            catalogDao.updateProductSellPrice(productId, newPriceCents.coerceAtLeast(0L), now)
        }
    }

    // ─── Batch Adjustments & Audit Reversal ───────────────────────────────

    suspend fun upsertAdjustmentReason(name: String, type: String, description: String): AdjustmentReasonEntity {
        val entity = AdjustmentReasonEntity(
            id = "adj-reason-${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            type = type,
            description = description.trim(),
            createdAt = System.currentTimeMillis()
        )
        inventoryDao.upsertAdjustmentReason(entity)
        return entity
    }

    suspend fun recordBatchAdjustment(
        batchId: String,
        isIncrease: Boolean,
        qtyMilli: Long,
        reasonId: String?,
        reasonName: String,
        notes: String,
        userId: String
    ) = db.withTransaction {
        require(qtyMilli > 0L) { "Adjustment quantity must be positive" }
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val batch = inventoryDao.getBatchById(batchId) ?: error("Batch not found")
        val now = System.currentTimeMillis()

        val actualDelta = if (isIncrease) qtyMilli else -minOf(qtyMilli, batch.remainingBaseQty.coerceAtLeast(0L))
        if (actualDelta == 0L) return@withTransaction

        val newRemaining = (batch.remainingBaseQty + actualDelta).coerceAtLeast(0L)
        inventoryDao.updateBatchRemaining(batch.id, newRemaining)

        inventoryDao.insertBatchAdjustment(
            BatchAdjustmentEntity(
                id = UUID.randomUUID().toString(),
                branchId = config.branchId,
                batchId = batch.id,
                batchCode = batch.batchCode,
                productId = batch.productId,
                reasonId = reasonId,
                reasonName = reasonName.ifBlank { "Manual Batch Adjustment" },
                adjustmentType = if (isIncrease) "INCREASE" else "DECREASE",
                qtyDeltaMilli = actualDelta,
                unitCostCents = batch.unitCostCents,
                notes = notes.trim(),
                createdBy = userId,
                createdAt = now
            )
        )
        inventoryDao.insertStockMovement(
            StockMovementEntity(
                id = UUID.randomUUID().toString(),
                branchId = config.branchId,
                productId = batch.productId,
                batchId = batch.id,
                movementType = "ADJUSTMENT",
                qtyDelta = actualDelta,
                unitCostCents = batch.unitCostCents,
                notes = "${reasonName.ifBlank { "Batch Adj" }}: ${notes.ifBlank { batch.batchCode }}",
                createdBy = userId,
                createdAt = now
            )
        )
    }

    suspend fun reverseBatchAdjustment(adjustmentId: String, userId: String) = db.withTransaction {
        val adj = inventoryDao.getBatchAdjustmentById(adjustmentId) ?: error("Adjustment record not found")
        if (adj.isReversed) return@withTransaction
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val batch = inventoryDao.getBatchById(adj.batchId) ?: error("Target batch not found")
        val now = System.currentTimeMillis()
        val reverseDelta = -adj.qtyDeltaMilli
        val newRemaining = (batch.remainingBaseQty + reverseDelta).coerceAtLeast(0L)
        inventoryDao.updateBatchRemaining(batch.id, newRemaining)
        inventoryDao.markBatchAdjustmentReversed(adj.id, userId, now)
        inventoryDao.insertStockMovement(
            StockMovementEntity(
                id = UUID.randomUUID().toString(),
                branchId = config.branchId,
                productId = adj.productId,
                batchId = batch.id,
                movementType = "ADJUSTMENT_REVERSAL",
                qtyDelta = reverseDelta,
                unitCostCents = adj.unitCostCents,
                referenceId = adj.id,
                notes = "Reversed adjustment on ${batch.batchCode} (${adj.reasonName})",
                createdBy = userId,
                createdAt = now
            )
        )
    }

    // ─── Supplier Returns Out & Credit Notes ──────────────────────────────

    suspend fun upsertReturnReason(name: String): ReturnReasonEntity {
        val entity = ReturnReasonEntity(
            id = "ret-reason-${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            createdAt = System.currentTimeMillis()
        )
        inventoryDao.upsertReturnReason(entity)
        return entity
    }

    suspend fun recordReturnOut(
        batchId: String,
        qtyMilli: Long,
        supplierId: String?,
        reasonId: String?,
        reasonName: String,
        createSupplierCredit: Boolean,
        notes: String,
        userId: String
    ) = db.withTransaction {
        require(qtyMilli > 0L) { "Return quantity must be positive" }
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val batch = inventoryDao.getBatchById(batchId) ?: error("Batch not found")
        val returnQty = minOf(qtyMilli, batch.remainingBaseQty.coerceAtLeast(0L))
        require(returnQty > 0L) { "Batch has zero remaining stock to return" }

        val now = System.currentTimeMillis()
        val refundCents = UomConverter.computeLineTotalCents(returnQty, batch.unitCostCents)
        val newRemaining = (batch.remainingBaseQty - returnQty).coerceAtLeast(0L)
        inventoryDao.updateBatchRemaining(batch.id, newRemaining)

        val retId = UUID.randomUUID().toString()
        inventoryDao.insertReturnOut(
            ReturnOutEntity(
                id = retId,
                branchId = config.branchId,
                batchId = batch.id,
                batchCode = batch.batchCode,
                productId = batch.productId,
                supplierId = supplierId,
                reasonId = reasonId,
                reasonName = reasonName.ifBlank { "Supplier Return" },
                qtyMilli = returnQty,
                unitCostCents = batch.unitCostCents,
                refundAmountCents = refundCents,
                notes = notes.trim(),
                createdBy = userId,
                createdAt = now
            )
        )
        inventoryDao.insertStockMovement(
            StockMovementEntity(
                id = UUID.randomUUID().toString(),
                branchId = config.branchId,
                productId = batch.productId,
                batchId = batch.id,
                movementType = "RETURN_OUT",
                qtyDelta = -returnQty,
                unitCostCents = batch.unitCostCents,
                referenceId = retId,
                notes = "Return to supplier (${reasonName}): ${batch.batchCode}",
                createdBy = userId,
                createdAt = now
            )
        )

        if (createSupplierCredit && refundCents > 0L) {
            val cnId = UUID.randomUUID().toString()
            val cnNum = "SCN-${now.toString().takeLast(6)}"
            val prod = catalogDao.getProductById(batch.productId)
            inventoryDao.insertCreditNote(
                CreditNoteEntity(
                    id = cnId,
                    companyId = config.companyId,
                    branchId = config.branchId,
                    noteNumber = cnNum,
                    noteType = "SUPPLIER_CREDIT",
                    supplierId = supplierId,
                    returnOutId = retId,
                    reasonName = reasonName.ifBlank { "Supplier Return" },
                    totalAmountCents = refundCents,
                    refundedCents = 0L,
                    currencyCode = config.currencyCode,
                    exchangeRate = 1.0,
                    notes = "Auto credit for batch ${batch.batchCode}: ${notes.trim()}",
                    status = "OPEN",
                    createdBy = userId,
                    createdAt = now
                )
            )
            inventoryDao.insertCreditNoteItems(
                listOf(
                    CreditNoteItemEntity(
                        id = UUID.randomUUID().toString(),
                        creditNoteId = cnId,
                        productId = batch.productId,
                        productName = prod?.name ?: batch.batchCode,
                        qtyMilli = returnQty,
                        unitPriceCents = batch.unitCostCents,
                        lineTotalCents = refundCents,
                        restocked = false
                    )
                )
            )
        }
    }

    suspend fun addSupplierCreditNote(
        supplierId: String?,
        invoiceId: String?,
        amountCents: Long,
        reasonName: String,
        notes: String,
        userId: String
    ) = db.withTransaction {
        require(amountCents > 0L) { "Credit amount must be positive" }
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val now = System.currentTimeMillis()
        inventoryDao.insertCreditNote(
            CreditNoteEntity(
                id = UUID.randomUUID().toString(),
                companyId = config.companyId,
                branchId = config.branchId,
                noteNumber = "SCN-${now.toString().takeLast(6)}",
                noteType = "SUPPLIER_CREDIT",
                supplierId = supplierId,
                invoiceId = invoiceId,
                reasonName = reasonName.ifBlank { "Supplier Credit Allowance" },
                totalAmountCents = amountCents,
                refundedCents = 0L,
                currencyCode = config.currencyCode,
                exchangeRate = 1.0,
                notes = notes.trim(),
                status = "OPEN",
                createdBy = userId,
                createdAt = now
            )
        )
    }

    suspend fun markCreditNoteSettled(noteId: String) = db.withTransaction {
        val note = inventoryDao.getCreditNoteById(noteId) ?: return@withTransaction
        inventoryDao.updateCreditNoteRefund(note.id, note.totalAmountCents, "CLEARED")
    }

    // ─── Follow-Up Supplier Invoice Payments ──────────────────────────────

    suspend fun addSupplierInvoicePayment(
        invoiceId: String,
        amountCents: Long,
        method: String,
        reference: String,
        userId: String,
        paidAt: Long = System.currentTimeMillis()
    ) = db.withTransaction {
        require(amountCents > 0L) { "Payment amount must be positive" }
        val inv = inventoryDao.getInvoiceById(invoiceId) ?: error("Invoice not found")
        inventoryDao.insertSupplierPayment(
            SupplierPaymentEntity(
                id = UUID.randomUUID().toString(),
                invoiceId = inv.id,
                amountCents = amountCents,
                method = method,
                reference = reference.trim(),
                paidAt = paidAt,
                createdBy = userId
            )
        )
        val newPaid = inv.amountPaidCents + amountCents
        val newStatus = when {
            newPaid >= inv.totalCostCents -> "PAID"
            newPaid > 0L -> "PARTIAL"
            else -> "UNPAID"
        }
        inventoryDao.updateInvoicePaymentSummary(inv.id, newPaid, newStatus)
    }

    // ─── Customer Sale Return / Credit Note (Line-Level) ──────────────────

    suspend fun recordCustomerCreditNote(
        saleId: String,
        items: List<CustomerReturnItemDraft>,
        reasonName: String,
        notes: String,
        refundPaidImmediately: Boolean,
        userId: String
    ): CreditNoteEntity = db.withTransaction {
        require(items.isNotEmpty()) { "Select at least one item to return" }
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val sale = salesDao.getSaleById(saleId) ?: error("Receipt not found")
        val now = System.currentTimeMillis()
        val cnId = UUID.randomUUID().toString()
        val cnNumber = "CN-${config.branchCode}-${now.toString().takeLast(6)}"
        val totalBaseCents = items.sumOf { it.lineTotalCents }
        var batchSeq = config.nextBatchSeq
        val movements = mutableListOf<StockMovementEntity>()
        val cnItems = mutableListOf<CreditNoteItemEntity>()

        for (item in items) {
            if (item.qtyMilli <= 0L) continue
            val allocs = salesDao.getAllocationsForSaleItem(item.saleItemId)
            val fallbackUnitCost = allocs.firstOrNull()?.unitCostCents ?: 0L

            if (item.restockToFifo) {
                if (allocs.isNotEmpty()) {
                    var leftToRestore = item.qtyMilli
                    for (alloc in allocs) {
                        if (leftToRestore <= 0L) break
                        val restoreHere = minOf(leftToRestore, alloc.allocatedQty)
                        if (alloc.batchId != null) {
                            val b = inventoryDao.getBatchById(alloc.batchId)
                            if (b != null) {
                                inventoryDao.updateBatchRemaining(b.id, b.remainingBaseQty + restoreHere)
                            }
                        }
                        movements.add(
                            StockMovementEntity(
                                id = UUID.randomUUID().toString(),
                                branchId = config.branchId,
                                productId = item.productId,
                                batchId = alloc.batchId,
                                movementType = "RETURN_IN",
                                qtyDelta = restoreHere,
                                unitCostCents = alloc.unitCostCents,
                                referenceId = cnId,
                                notes = "$cnNumber ($reasonName)",
                                createdBy = userId,
                                createdAt = now
                            )
                        )
                        leftToRestore -= restoreHere
                    }
                    if (leftToRestore > 0L) {
                        val bId = UUID.randomUUID().toString()
                        val bCode = "${config.branchCode}-RET-${batchSeq.toString().padStart(4, '0')}"
                        inventoryDao.insertBatches(
                            listOf(
                                InventoryBatchEntity(
                                    id = bId,
                                    companyId = config.companyId,
                                    branchId = config.branchId,
                                    productId = item.productId,
                                    sourceType = "RETURN_IN",
                                    sourceItemId = item.saleItemId,
                                    batchCode = bCode,
                                    receivedAt = now,
                                    createdSeq = batchSeq++,
                                    initialBaseQty = leftToRestore,
                                    remainingBaseQty = leftToRestore,
                                    unitCostCents = fallbackUnitCost,
                                    status = "ACTIVE"
                                )
                            )
                        )
                    }
                } else {
                    val bId = UUID.randomUUID().toString()
                    val bCode = "${config.branchCode}-RET-${batchSeq.toString().padStart(4, '0')}"
                    inventoryDao.insertBatches(
                        listOf(
                            InventoryBatchEntity(
                                id = bId,
                                companyId = config.companyId,
                                branchId = config.branchId,
                                productId = item.productId,
                                sourceType = "RETURN_IN",
                                sourceItemId = item.saleItemId,
                                batchCode = bCode,
                                receivedAt = now,
                                createdSeq = batchSeq++,
                                initialBaseQty = item.qtyMilli,
                                remainingBaseQty = item.qtyMilli,
                                unitCostCents = fallbackUnitCost,
                                status = "ACTIVE"
                            )
                        )
                    )
                    movements.add(
                        StockMovementEntity(
                            id = UUID.randomUUID().toString(),
                            branchId = config.branchId,
                            productId = item.productId,
                            batchId = bId,
                            movementType = "RETURN_IN",
                            qtyDelta = item.qtyMilli,
                            unitCostCents = fallbackUnitCost,
                            referenceId = cnId,
                            notes = "$cnNumber ($reasonName)",
                            createdBy = userId,
                            createdAt = now
                        )
                    )
                }
            } else {
                movements.add(
                    StockMovementEntity(
                        id = UUID.randomUUID().toString(),
                        branchId = config.branchId,
                        productId = item.productId,
                        batchId = allocs.firstOrNull()?.batchId,
                        movementType = "RETURN_CONDEMNED",
                        qtyDelta = 0L,
                        unitCostCents = fallbackUnitCost,
                        referenceId = cnId,
                        notes = "$cnNumber condemned on return ($reasonName)",
                        createdBy = userId,
                        createdAt = now
                    )
                )
            }

            cnItems.add(
                CreditNoteItemEntity(
                    id = UUID.randomUUID().toString(),
                    creditNoteId = cnId,
                    saleItemId = item.saleItemId,
                    productId = item.productId,
                    productName = item.productName,
                    qtyMilli = item.qtyMilli,
                    unitPriceCents = item.unitPriceCents,
                    lineTotalCents = item.lineTotalCents,
                    restocked = item.restockToFifo
                )
            )
        }

        val note = CreditNoteEntity(
            id = cnId,
            companyId = config.companyId,
            branchId = config.branchId,
            noteNumber = cnNumber,
            noteType = "CUSTOMER_RETURN",
            saleId = sale.id,
            receiptNumber = sale.receiptNumber,
            reasonName = reasonName.ifBlank { "Customer Quality Return" },
            totalAmountCents = totalBaseCents,
            refundedCents = if (refundPaidImmediately) totalBaseCents else 0L,
            currencyCode = sale.currencyCode,
            exchangeRate = sale.exchangeRate,
            notes = notes.trim(),
            status = if (refundPaidImmediately) "CLEARED" else "OPEN",
            createdBy = userId,
            createdAt = now
        )
        inventoryDao.insertCreditNote(note)
        inventoryDao.insertCreditNoteItems(cnItems)
        if (movements.isNotEmpty()) inventoryDao.insertStockMovements(movements)
        if (batchSeq != config.nextBatchSeq) {
            reportsDao.setNextBatchSeq(batchSeq)
        }
        note
    }

    // ─── Inter-Branch Stock Transfers ─────────────────────────────────────

    suspend fun dispatchStockTransfer(
        destinationBranchName: String,
        destinationBranchCode: String,
        carrierDriver: String,
        vehicleReg: String,
        notes: String,
        lines: List<TransferDispatchLineDraft>,
        userId: String
    ): StockTransferEntity = db.withTransaction {
        require(lines.isNotEmpty()) { "Select at least one FIFO batch to transfer" }
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val now = System.currentTimeMillis()
        val transferId = UUID.randomUUID().toString()
        val ref = "TR-${config.branchCode}-${now.toString().takeLast(6)}"

        val transferItems = mutableListOf<StockTransferItemEntity>()
        val movements = mutableListOf<StockMovementEntity>()

        for (line in lines) {
            if (line.qtyMilli <= 0L) continue
            val batch = inventoryDao.getBatchById(line.batchId) ?: error("Batch ${line.batchId} not found")
            val prod = catalogDao.getProductById(batch.productId)
            val dispatchQty = minOf(line.qtyMilli, batch.remainingBaseQty.coerceAtLeast(0L))
            if (dispatchQty <= 0L) continue

            inventoryDao.updateBatchRemaining(batch.id, batch.remainingBaseQty - dispatchQty)
            transferItems.add(
                StockTransferItemEntity(
                    id = UUID.randomUUID().toString(),
                    transferId = transferId,
                    productId = batch.productId,
                    productName = prod?.name ?: batch.batchCode,
                    batchId = batch.id,
                    batchCode = batch.batchCode,
                    expiryDate = batch.expiryDate,
                    unitCostCents = batch.unitCostCents,
                    sellPriceCents = prod?.sellPriceCents ?: 0L,
                    qtyDispatchedMilli = dispatchQty
                )
            )
            movements.add(
                StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    branchId = config.branchId,
                    productId = batch.productId,
                    batchId = batch.id,
                    movementType = "TRANSFER_OUT",
                    qtyDelta = -dispatchQty,
                    unitCostCents = batch.unitCostCents,
                    referenceId = transferId,
                    notes = "$ref -> $destinationBranchName (${batch.batchCode})",
                    createdBy = userId,
                    createdAt = now
                )
            )
        }
        require(transferItems.isNotEmpty()) { "No available quantity in selected batches" }

        val transfer = StockTransferEntity(
            id = transferId,
            branchId = config.branchId,
            reference = ref,
            direction = "OUTGOING",
            sourceBranchName = config.branchName,
            sourceBranchCode = config.branchCode,
            destinationBranchName = destinationBranchName.trim(),
            destinationBranchCode = destinationBranchCode.trim(),
            status = "DISPATCHED",
            dispatchedBy = userId,
            dispatchedAt = now,
            carrierDriver = carrierDriver.trim(),
            vehicleReg = vehicleReg.trim(),
            notes = notes.trim()
        )
        inventoryDao.insertStockTransfer(transfer)
        inventoryDao.insertStockTransferItems(transferItems)
        inventoryDao.insertStockMovements(movements)
        transfer
    }

    suspend fun logIncomingStockTransfer(
        sourceBranchName: String,
        sourceBranchCode: String,
        referenceNumber: String,
        carrierDriver: String,
        vehicleReg: String,
        notes: String,
        lines: List<IncomingTransferLineDraft>,
        userId: String
    ): StockTransferEntity = db.withTransaction {
        require(lines.isNotEmpty()) { "Add at least one incoming cut line" }
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val now = System.currentTimeMillis()
        val transferId = UUID.randomUUID().toString()
        val ref = referenceNumber.trim().ifBlank { "TR-IN-${now.toString().takeLast(6)}" }
        var batchSeq = config.nextBatchSeq

        val items = mutableListOf<StockTransferItemEntity>()
        val batches = mutableListOf<InventoryBatchEntity>()
        val movements = mutableListOf<StockMovementEntity>()

        for (line in lines) {
            if (line.qtyReceivedMilli <= 0L) continue
            val prod = catalogDao.getProductById(line.productId) ?: error("Product not found")
            val bId = UUID.randomUUID().toString()
            val bCode = line.batchCode.trim().ifBlank { "${config.branchCode}-TR${batchSeq.toString().padStart(4, '0')}" }
            batches.add(
                InventoryBatchEntity(
                    id = bId,
                    companyId = config.companyId,
                    branchId = config.branchId,
                    productId = prod.id,
                    sourceType = "TRANSFER_IN",
                    sourceItemId = transferId,
                    batchCode = bCode,
                    receivedAt = now,
                    createdSeq = batchSeq++,
                    expiryDate = line.expiryDate,
                    initialBaseQty = line.qtyReceivedMilli,
                    remainingBaseQty = line.qtyReceivedMilli,
                    unitCostCents = line.unitCostCents,
                    status = "ACTIVE"
                )
            )
            items.add(
                StockTransferItemEntity(
                    id = UUID.randomUUID().toString(),
                    transferId = transferId,
                    productId = prod.id,
                    productName = prod.name,
                    batchId = bId,
                    batchCode = bCode,
                    expiryDate = line.expiryDate,
                    unitCostCents = line.unitCostCents,
                    sellPriceCents = prod.sellPriceCents,
                    qtyDispatchedMilli = line.qtyReceivedMilli,
                    qtyReceivedMilli = line.qtyReceivedMilli
                )
            )
            movements.add(
                StockMovementEntity(
                    id = UUID.randomUUID().toString(),
                    branchId = config.branchId,
                    productId = prod.id,
                    batchId = bId,
                    movementType = "TRANSFER_IN",
                    qtyDelta = line.qtyReceivedMilli,
                    unitCostCents = line.unitCostCents,
                    referenceId = transferId,
                    notes = "$ref from $sourceBranchName ($bCode)",
                    createdBy = userId,
                    createdAt = now
                )
            )
        }

        val transfer = StockTransferEntity(
            id = transferId,
            branchId = config.branchId,
            reference = ref,
            direction = "INCOMING",
            sourceBranchName = sourceBranchName.trim(),
            sourceBranchCode = sourceBranchCode.trim(),
            destinationBranchName = config.branchName,
            destinationBranchCode = config.branchCode,
            status = "RECEIVED",
            dispatchedBy = sourceBranchName.trim(),
            dispatchedAt = now,
            receivedBy = userId,
            receivedAt = now,
            carrierDriver = carrierDriver.trim(),
            vehicleReg = vehicleReg.trim(),
            notes = notes.trim(),
            inspectionNotes = "Received & stocked into active FIFO batches"
        )
        inventoryDao.insertStockTransfer(transfer)
        inventoryDao.insertStockTransferItems(items)
        inventoryDao.insertBatches(batches)
        inventoryDao.insertStockMovements(movements)
        reportsDao.setNextBatchSeq(batchSeq)
        transfer
    }

    suspend fun confirmOutgoingTransferDelivery(
        transferId: String,
        receivedLines: List<TransferReceiveLineDraft>,
        inspectionNotes: String,
        userId: String
    ) = db.withTransaction {
        val transfer = inventoryDao.getStockTransferById(transferId) ?: return@withTransaction
        val items = inventoryDao.getStockTransferItems(transferId)
        val itemMap = items.associateBy { it.id }
        var hasDiscrepancy = false
        for (rec in receivedLines) {
            val orig = itemMap[rec.itemId] ?: continue
            if (rec.qtyReceivedMilli != orig.qtyDispatchedMilli) hasDiscrepancy = true
            inventoryDao.updateStockTransferItemReceipt(rec.itemId, rec.qtyReceivedMilli, rec.discrepancyReason.trim())
        }
        inventoryDao.updateStockTransferStatus(
            transferId = transfer.id,
            status = if (hasDiscrepancy) "PARTIAL_RECEIPT" else "RECEIVED",
            receivedBy = userId,
            receivedAt = System.currentTimeMillis(),
            inspectionNotes = inspectionNotes.trim()
        )
    }

    suspend fun cancelStockTransfer(transferId: String, userId: String) = db.withTransaction {
        val transfer = inventoryDao.getStockTransferById(transferId) ?: return@withTransaction
        if (transfer.status != "DISPATCHED") return@withTransaction
        val config = reportsDao.getDeviceConfig() ?: return@withTransaction
        val items = inventoryDao.getStockTransferItems(transferId)
        val now = System.currentTimeMillis()
        val movements = mutableListOf<StockMovementEntity>()

        if (transfer.direction == "OUTGOING") {
            for (item in items) {
                val bId = item.batchId ?: continue
                val batch = inventoryDao.getBatchById(bId) ?: continue
                inventoryDao.updateBatchRemaining(batch.id, batch.remainingBaseQty + item.qtyDispatchedMilli)
                movements.add(
                    StockMovementEntity(
                        id = UUID.randomUUID().toString(),
                        branchId = config.branchId,
                        productId = item.productId,
                        batchId = batch.id,
                        movementType = "TRANSFER_RECALL",
                        qtyDelta = item.qtyDispatchedMilli,
                        unitCostCents = item.unitCostCents,
                        referenceId = transfer.id,
                        notes = "Recalled transfer ${transfer.reference}",
                        createdBy = userId,
                        createdAt = now
                    )
                )
            }
        }
        if (movements.isNotEmpty()) inventoryDao.insertStockMovements(movements)
        inventoryDao.updateStockTransferStatus(
            transferId = transfer.id,
            status = "CANCELLED",
            receivedBy = userId,
            receivedAt = now,
            inspectionNotes = "Cancelled / Recalled at branch"
        )
    }

    // ─── Thermal Stock / Label / Reorder Print Queuing ────────────────────

    suspend fun queueStockSummaryPrint(data: StockSummaryPrintData) {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val bytes = EscPosFormatter(config.printerWidthMm).formatStockSummary(data)
        reportsDao.insertPrintJob(
            PrintJobEntity(
                id = UUID.randomUUID().toString(),
                jobType = "STOCK_SUMMARY",
                escposPayload = bytes,
                status = "QUEUED",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun queueStockReconcilePrint(title: String, items: List<StockReconcileItemData>) {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val bytes = EscPosFormatter(config.printerWidthMm).formatStockReconcileSheet(
            companyName = config.companyName,
            branchName = config.branchName,
            sheetTitle = title,
            items = items
        )
        reportsDao.insertPrintJob(
            PrintJobEntity(
                id = UUID.randomUUID().toString(),
                jobType = "STOCK_RECONCILE",
                escposPayload = bytes,
                status = "QUEUED",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun queueReorderSlipPrint(items: List<ReorderPrintItemData>, totalEstCents: Long, currencyCode: String) {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val bytes = EscPosFormatter(config.printerWidthMm).formatReorderSlip(
            companyName = config.companyName,
            branchName = config.branchName,
            currencyCode = currencyCode,
            items = items,
            totalEstCents = totalEstCents
        )
        reportsDao.insertPrintJob(
            PrintJobEntity(
                id = UUID.randomUUID().toString(),
                jobType = "REORDER_SLIP",
                escposPayload = bytes,
                status = "QUEUED",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun queueProductLabelPrint(data: ProductLabelPrintData) {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val bytes = EscPosFormatter(config.printerWidthMm).formatProductLabel(data)
        reportsDao.insertPrintJob(
            PrintJobEntity(
                id = UUID.randomUUID().toString(),
                jobType = "PRODUCT_LABEL",
                escposPayload = bytes,
                status = "QUEUED",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    // ─── Expenses, Categories, Separate Payments & Recurring Billing ─────

    suspend fun saveExpenseCategory(
        categoryId: String?,
        name: String,
        description: String
    ): ExpenseCategoryEntity = db.withTransaction {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Category name cannot be blank" }
        val config = reportsDao.getDeviceConfig()
        val companyId = config?.companyId ?: "comp-default"
        val now = System.currentTimeMillis()
        val existingById = categoryId?.let { expenseDao.getCategoryById(it) }
        val existingByName = expenseDao.getCategoryByNameIgnoreCase(cleanName)
        if (existingById != null) {
            val updated = existingById.copy(
                name = cleanName,
                description = description.trim(),
                updatedAt = now
            )
            expenseDao.upsertExpenseCategory(updated)
            expenseDao.updateCategoryNameOnExpenses(updated.id, updated.id, cleanName, now)
            updated
        } else if (existingByName != null) {
            val updated = existingByName.copy(
                description = description.trim().ifBlank { existingByName.description },
                isActive = true,
                updatedAt = now
            )
            expenseDao.upsertExpenseCategory(updated)
            updated
        } else {
            val created = ExpenseCategoryEntity(
                id = "exp-cat-${UUID.randomUUID().toString().take(8)}",
                companyId = companyId,
                name = cleanName,
                description = description.trim(),
                isActive = true,
                updatedAt = now
            )
            expenseDao.upsertExpenseCategory(created)
            created
        }
    }

    suspend fun deleteExpenseCategory(categoryId: String) = db.withTransaction {
        val cat = expenseDao.getCategoryById(categoryId) ?: return@withTransaction
        val now = System.currentTimeMillis()
        expenseDao.updateCategoryNameOnExpenses(cat.id, null, cat.name, now)
        expenseDao.deleteExpenseCategory(cat.id)
    }

    suspend fun saveExpense(
        categoryId: String?,
        categoryNameInput: String,
        item: String,
        vendor: String,
        totalAmountCents: Long,
        initialPaidCents: Long,
        paymentMethod: String,
        paymentReference: String,
        expenseDate: Long,
        notes: String,
        isRecurring: Boolean,
        recurrenceFrequency: String,
        recurrenceIntervalDays: Int,
        autoMarkPaid: Boolean,
        userId: String,
        paidAt: Long = expenseDate
    ): ExpenseEntity = db.withTransaction {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val cleanItem = item.trim()
        require(cleanItem.isNotBlank()) { "Expense item description is required" }
        require(totalAmountCents > 0L) { "Expense amount must be positive" }

        val cleanCatName = categoryNameInput.trim().ifBlank { "General" }
        val resolvedCategory = if (!categoryId.isNullOrBlank()) {
            expenseDao.getCategoryById(categoryId) ?: saveExpenseCategory(null, cleanCatName, "")
        } else {
            saveExpenseCategory(null, cleanCatName, "")
        }

        val now = System.currentTimeMillis()
        val clampedPaid = initialPaidCents.coerceIn(0L, totalAmountCents)
        val status = when {
            clampedPaid >= totalAmountCents -> "PAID"
            clampedPaid > 0L -> "PARTIAL"
            else -> "UNPAID"
        }
        val normalizedFreq = if (isRecurring) recurrenceFrequency.uppercase() else "NONE"
        val intervalDays = recurrenceIntervalDays.coerceAtLeast(1)
        val nextDue = if (isRecurring && normalizedFreq != "NONE") {
            computeNextDueDate(expenseDate, normalizedFreq, intervalDays)
        } else {
            null
        }
        val expId = "exp-${UUID.randomUUID().toString().take(8)}"
        val entity = ExpenseEntity(
            id = expId,
            companyId = config.companyId,
            branchId = config.branchId,
            item = cleanItem,
            categoryId = resolvedCategory.id,
            categoryName = resolvedCategory.name,
            vendor = vendor.trim(),
            totalAmountCents = totalAmountCents,
            amountPaidCents = clampedPaid,
            status = status,
            expenseDate = expenseDate,
            notes = notes.trim(),
            isRecurring = isRecurring && normalizedFreq != "NONE",
            recurrenceFrequency = normalizedFreq,
            recurrenceIntervalDays = intervalDays,
            nextDueDate = nextDue,
            autoMarkPaid = autoMarkPaid,
            defaultPaymentMethod = paymentMethod.uppercase(),
            parentExpenseId = null,
            createdBy = userId,
            createdAt = now,
            updatedAt = now
        )
        expenseDao.upsertExpense(entity)

        if (clampedPaid > 0L) {
            expenseDao.insertExpensePayment(
                ExpensePaymentEntity(
                    id = UUID.randomUUID().toString(),
                    expenseId = expId,
                    amountCents = clampedPaid,
                    method = paymentMethod.uppercase(),
                    reference = paymentReference.trim(),
                    paidAt = paidAt,
                    createdBy = userId
                )
            )
        }
        entity
    }

    suspend fun addExpensePayment(
        expenseId: String,
        amountCents: Long,
        method: String,
        reference: String,
        userId: String,
        paidAt: Long = System.currentTimeMillis()
    ) = db.withTransaction {
        require(amountCents > 0L) { "Payment amount must be positive" }
        val exp = expenseDao.getExpenseById(expenseId) ?: error("Expense not found")
        val now = System.currentTimeMillis()
        expenseDao.insertExpensePayment(
            ExpensePaymentEntity(
                id = UUID.randomUUID().toString(),
                expenseId = exp.id,
                amountCents = amountCents,
                method = method.uppercase(),
                reference = reference.trim(),
                paidAt = paidAt,
                createdBy = userId
            )
        )
        val newPaid = exp.amountPaidCents + amountCents
        val newStatus = when {
            newPaid >= exp.totalAmountCents -> "PAID"
            newPaid > 0L -> "PARTIAL"
            else -> "UNPAID"
        }
        expenseDao.updateExpensePaymentSummary(exp.id, newPaid, newStatus, now)
    }

    suspend fun updateExpenseRecurrence(
        expenseId: String,
        isRecurring: Boolean,
        frequency: String,
        intervalDays: Int,
        autoMarkPaid: Boolean,
        defaultMethod: String
    ) = db.withTransaction {
        val exp = expenseDao.getExpenseById(expenseId) ?: error("Expense not found")
        val now = System.currentTimeMillis()
        val freq = if (isRecurring) frequency.uppercase() else "NONE"
        val cleanDays = intervalDays.coerceAtLeast(1)
        val nextDue = if (isRecurring && freq != "NONE") {
            computeNextDueDate(maxOf(exp.expenseDate, now), freq, cleanDays)
        } else {
            null
        }
        expenseDao.updateExpenseRecurrence(
            expenseId = exp.id,
            isRecurring = isRecurring && freq != "NONE",
            frequency = freq,
            intervalDays = cleanDays,
            nextDueDate = nextDue,
            autoMarkPaid = autoMarkPaid,
            defaultMethod = defaultMethod.uppercase(),
            updatedAt = now
        )
    }

    suspend fun processDueRecurringExpenses(userId: String): Int = db.withTransaction {
        val now = System.currentTimeMillis()
        val dueTemplates = expenseDao.getDueRecurringExpenses(now)
        var generated = 0
        for (template in dueTemplates) {
            var cursorDue = template.nextDueDate ?: continue
            var safety = 0
            while (cursorDue <= now && safety < 12) {
                safety++
                val paidAmount = if (template.autoMarkPaid) template.totalAmountCents else 0L
                val status = if (template.autoMarkPaid) "PAID" else "UNPAID"
                val childId = "exp-${UUID.randomUUID().toString().take(8)}"
                val child = ExpenseEntity(
                    id = childId,
                    companyId = template.companyId,
                    branchId = template.branchId,
                    item = template.item,
                    categoryId = template.categoryId,
                    categoryName = template.categoryName,
                    vendor = template.vendor,
                    totalAmountCents = template.totalAmountCents,
                    amountPaidCents = paidAmount,
                    status = status,
                    expenseDate = cursorDue,
                    notes = if (template.notes.isBlank()) "Auto-generated recurring bill" else "${template.notes} (Recurring)",
                    isRecurring = false,
                    recurrenceFrequency = "NONE",
                    recurrenceIntervalDays = template.recurrenceIntervalDays,
                    nextDueDate = null,
                    autoMarkPaid = false,
                    defaultPaymentMethod = template.defaultPaymentMethod,
                    parentExpenseId = template.id,
                    createdBy = userId,
                    createdAt = now,
                    updatedAt = now
                )
                expenseDao.upsertExpense(child)
                if (paidAmount > 0L) {
                    expenseDao.insertExpensePayment(
                        ExpensePaymentEntity(
                            id = UUID.randomUUID().toString(),
                            expenseId = childId,
                            amountCents = paidAmount,
                            method = template.defaultPaymentMethod,
                            reference = "Auto-paid recurring",
                            paidAt = cursorDue,
                            createdBy = userId
                        )
                    )
                }
                generated++
                cursorDue = computeNextDueDate(cursorDue, template.recurrenceFrequency, template.recurrenceIntervalDays)
            }
            expenseDao.updateNextDueDate(template.id, cursorDue, now)
        }
        generated
    }

    internal fun computeNextDueDate(fromMillis: Long, frequency: String, customDays: Int): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = fromMillis }
        when (frequency.uppercase()) {
            "DAILY" -> cal.add(Calendar.DAY_OF_YEAR, 1)
            "WEEKLY" -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            "MONTHLY" -> cal.add(Calendar.MONTH, 1)
            "CUSTOM_DAYS" -> cal.add(Calendar.DAY_OF_YEAR, customDays.coerceAtLeast(1))
            else -> cal.add(Calendar.MONTH, 1)
        }
        return cal.timeInMillis
    }

    // ─── Alert Dismissals ────────────────────────────────────────────────

    suspend fun dismissAlert(alertKey: String, alertType: String) {
        expenseDao.dismissAlert(
            AlertDismissalEntity(
                alertKey = alertKey,
                alertType = alertType,
                dismissedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun restoreDismissedAlerts() {
        expenseDao.clearAllDismissals()
    }

    // ─── Day-End, Month-End & Annual Printout Builders ────────────────────

    suspend fun buildDayEndReportData(dateMillis: Long, generatedBy: String): DayEndReportData {
        val cal = Calendar.getInstance().apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        val endMs = startMs + 86_399_999L
        val dateLabel = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(startMs))
        return buildPeriodReportData(
            startMs = startMs,
            endMs = endMs,
            periodLabel = dateLabel,
            reportTitle = ReportPeriodMode.DAY_END.reportTitle,
            reportFooter = ReportPeriodMode.DAY_END.reportFooter,
            generatedBy = generatedBy
        )
    }

    suspend fun buildMonthEndReportData(year: Int, month1to12: Int, generatedBy: String): DayEndReportData {
        val (startMs, endMs, label) = computeReportPeriodWindow(
            mode = ReportPeriodMode.MONTH_END,
            year = year,
            month1to12 = month1to12,
            dayOfMonth = 1
        )
        return buildPeriodReportData(
            startMs = startMs,
            endMs = endMs,
            periodLabel = label,
            reportTitle = ReportPeriodMode.MONTH_END.reportTitle,
            reportFooter = ReportPeriodMode.MONTH_END.reportFooter,
            generatedBy = generatedBy
        )
    }

    suspend fun buildAnnualReportData(year: Int, generatedBy: String): DayEndReportData {
        val (startMs, endMs, label) = computeReportPeriodWindow(
            mode = ReportPeriodMode.ANNUAL,
            year = year,
            month1to12 = 1,
            dayOfMonth = 1
        )
        return buildPeriodReportData(
            startMs = startMs,
            endMs = endMs,
            periodLabel = label,
            reportTitle = ReportPeriodMode.ANNUAL.reportTitle,
            reportFooter = ReportPeriodMode.ANNUAL.reportFooter,
            generatedBy = generatedBy
        )
    }

    private suspend fun buildPeriodReportData(
        startMs: Long,
        endMs: Long,
        periodLabel: String,
        reportTitle: String,
        reportFooter: String,
        generatedBy: String
    ): DayEndReportData {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")

        val salesTotals = reportsDao.getDayEndSalesTotals(startMs, endMs)
        val invoiceTotals = reportsDao.getDayEndInvoiceTotals(startMs, endMs)
        val invoicePaid = reportsDao.getDayEndSupplierPaymentsTotal(startMs, endMs).totalCents
        val expenseTotals = reportsDao.getDayEndExpenseTotals(startMs, endMs)
        val expensePaid = reportsDao.getDayEndExpensePaymentsTotal(startMs, endMs).totalCents
        val customerReturns = reportsDao.getDayEndCustomerReturnsTotals(startMs, endMs)
        val returnsOut = reportsDao.getDayEndReturnsOutTotals(startMs, endMs)

        val salesByMethod = reportsDao.getDayEndSalesPaymentBreakdown(startMs, endMs)
        val invPayByMethod = reportsDao.getDayEndSupplierPaymentsByMethod(startMs, endMs)
        val expPayByMethod = reportsDao.getDayEndExpensePaymentsByMethod(startMs, endMs)

        val cashflowDetails = mutableListOf<DayEndCashflowDetailRow>()
        for (row in salesByMethod) {
            if (row.baseCents > 0L) {
                cashflowDetails.add(
                    DayEndCashflowDetailRow(
                        category = "POS Sales",
                        method = row.method,
                        isInflow = true,
                        amountCents = row.baseCents
                    )
                )
            }
        }
        if (returnsOut.refundAmountCents > 0L) {
            cashflowDetails.add(
                DayEndCashflowDetailRow(
                    category = "Supplier Returns",
                    method = "CREDIT",
                    isInflow = true,
                    amountCents = returnsOut.refundAmountCents
                )
            )
        }
        if (customerReturns.refundedCents > 0L) {
            cashflowDetails.add(
                DayEndCashflowDetailRow(
                    category = "Customer Refunds",
                    method = "CASH",
                    isInflow = false,
                    amountCents = customerReturns.refundedCents
                )
            )
        }
        for (row in invPayByMethod) {
            if (row.baseCents > 0L) {
                cashflowDetails.add(
                    DayEndCashflowDetailRow(
                        category = "Invoice Payment",
                        method = row.method,
                        isInflow = false,
                        amountCents = row.baseCents
                    )
                )
            }
        }
        for (row in expPayByMethod) {
            if (row.baseCents > 0L) {
                cashflowDetails.add(
                    DayEndCashflowDetailRow(
                        category = "Operating Expense",
                        method = row.method,
                        isInflow = false,
                        amountCents = row.baseCents
                    )
                )
            }
        }

        val totalInflow = salesTotals.netSalesCents + returnsOut.refundAmountCents
        val totalOutflow = customerReturns.refundedCents + invoicePaid + expensePaid
        return DayEndReportData(
            companyName = config.companyName,
            branchName = config.branchName,
            phone = config.phone,
            branchAddress = config.branchAddress,
            taxNumber = config.taxNumber,
            reportDateLabel = periodLabel,
            generatedAtMillis = System.currentTimeMillis(),
            generatedBy = generatedBy,
            currencyCode = config.currencyCode,
            salesCount = salesTotals.txCount,
            salesTotalCents = salesTotals.netSalesCents,
            voidedSalesCount = salesTotals.voidCount,
            voidedSalesCents = salesTotals.voidedSalesCents,
            customerReturnsCount = customerReturns.noteCount,
            customerReturnsCents = customerReturns.refundedCents,
            netSalesCents = (salesTotals.netSalesCents - customerReturns.refundedCents).coerceAtLeast(0L),
            invoicesCount = invoiceTotals.invoiceCount,
            invoicesReceivedCents = invoiceTotals.totalCostCents,
            invoicePaymentsCents = invoicePaid,
            operatingExpensesCount = expenseTotals.expenseCount,
            operatingExpensesCents = expenseTotals.totalIncurredCents,
            expensePaymentsCents = expensePaid,
            returnsOutCents = returnsOut.refundAmountCents,
            cashflowInflowCents = totalInflow,
            cashflowOutflowCents = totalOutflow,
            netCashflowCents = totalInflow - totalOutflow,
            cashflowDetails = cashflowDetails,
            reportTitle = reportTitle,
            reportFooter = reportFooter
        )
    }

    suspend fun queueDayEndPrint(data: DayEndReportData) {
        val config = reportsDao.getDeviceConfig() ?: error("Device not configured")
        val bytes = EscPosFormatter(config.printerWidthMm).formatDayEndReport(data)
        val jobType = when {
            data.reportTitle.contains("ANNUAL", ignoreCase = true) -> "ANNUAL_REPORT"
            data.reportTitle.contains("MONTH", ignoreCase = true) -> "MONTH_END_REPORT"
            else -> "DAY_END_REPORT"
        }
        reportsDao.insertPrintJob(
            PrintJobEntity(
                id = UUID.randomUUID().toString(),
                jobType = jobType,
                escposPayload = bytes,
                status = "QUEUED",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearPrintQueue() {
        reportsDao.clearPrintQueue()
    }
}

fun computeReportPeriodWindow(
    mode: ReportPeriodMode,
    year: Int,
    month1to12: Int,
    dayOfMonth: Int
): Triple<Long, Long, String> {
    val safeYear = year.coerceIn(2000, 2100)
    val safeMonth = month1to12.coerceIn(1, 12)
    val cal = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, safeYear)
        set(Calendar.MONTH, safeMonth - 1)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return when (mode) {
        ReportPeriodMode.DAY_END -> {
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val safeDay = dayOfMonth.coerceIn(1, maxDay)
            cal.set(Calendar.DAY_OF_MONTH, safeDay)
            val startMs = cal.timeInMillis
            val endMs = startMs + 86_399_999L
            val label = "%04d-%02d-%02d".format(Locale.US, safeYear, safeMonth, safeDay)
            Triple(startMs, endMs, label)
        }
        ReportPeriodMode.MONTH_END -> {
            val startMs = cal.timeInMillis
            val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, lastDay)
            val endMs = cal.timeInMillis + 86_399_999L
            val label = "%04d-%02d".format(Locale.US, safeYear, safeMonth)
            Triple(startMs, endMs, label)
        }
        ReportPeriodMode.ANNUAL -> {
            cal.set(Calendar.MONTH, Calendar.JANUARY)
            cal.set(Calendar.DAY_OF_MONTH, 1)
            val startMs = cal.timeInMillis
            cal.set(Calendar.MONTH, Calendar.DECEMBER)
            cal.set(Calendar.DAY_OF_MONTH, 31)
            val endMs = cal.timeInMillis + 86_399_999L
            val label = "%04d".format(Locale.US, safeYear)
            Triple(startMs, endMs, label)
        }
    }
}
