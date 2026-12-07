package com.freshstock.pos.domain.fifo

import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FifoInventoryEngineTest {

    @Test
    fun `allocates oldest batch first and spans into second batch`() {
        val batch1 = InventoryBatchEntity(
            id = "b1",
            companyId = "c1",
            branchId = "br1",
            productId = "p1",
            sourceType = "SUPPLIER_INVOICE",
            batchCode = "B001",
            receivedAt = 1000L,
            createdSeq = 1L,
            initialBaseQty = 1000L, // 1.000 kg
            remainingBaseQty = 1000L,
            unitCostCents = 600L // $6.00/kg
        )
        val batch2 = InventoryBatchEntity(
            id = "b2",
            companyId = "c1",
            branchId = "br1",
            productId = "p1",
            sourceType = "SUPPLIER_INVOICE",
            batchCode = "B002",
            receivedAt = 2000L,
            createdSeq = 2L,
            initialBaseQty = 5000L, // 5.000 kg
            remainingBaseQty = 5000L,
            unitCostCents = 700L // $7.00/kg
        )

        // Customer buys 2.500 kg (2500g)
        val result = FifoAllocator.allocate(2500L, listOf(batch1, batch2))

        assertEquals(2, result.slices.size)
        assertEquals("b1", result.slices[0].batchId)
        assertEquals(1000L, result.slices[0].allocatedQty)
        assertEquals(0L, result.slices[0].newRemainingQty)
        assertEquals(600L, result.slices[0].costTotalCents)

        assertEquals("b2", result.slices[1].batchId)
        assertEquals(1500L, result.slices[1].allocatedQty)
        assertEquals(3500L, result.slices[1].newRemainingQty)
        assertEquals(1050L, result.slices[1].costTotalCents)

        assertEquals(1650L, result.totalFifoCostCents)
        assertEquals(0L, result.unallocatedDeficitQty)
    }

    @Test
    fun `records unallocated deficit without blocking checkout when stock is short`() {
        val batch1 = InventoryBatchEntity(
            id = "b1",
            companyId = "c1",
            branchId = "br1",
            productId = "p1",
            sourceType = "SUPPLIER_INVOICE",
            batchCode = "B001",
            receivedAt = 1000L,
            createdSeq = 1L,
            initialBaseQty = 500L,
            remainingBaseQty = 500L,
            unitCostCents = 800L
        )

        val result = FifoAllocator.allocate(1000L, listOf(batch1))
        assertEquals(2, result.slices.size)
        assertEquals("b1", result.slices[0].batchId)
        assertNull(result.slices[1].batchId)
        assertEquals(500L, result.unallocatedDeficitQty)
    }

    @Test(expected = IllegalStateException::class)
    fun `rejects sale allocation when requireFullStock is true and stock is insufficient`() {
        val batch1 = InventoryBatchEntity(
            id = "b1",
            companyId = "c1",
            branchId = "br1",
            productId = "p1",
            sourceType = "SUPPLIER_INVOICE",
            batchCode = "B001",
            receivedAt = 1000L,
            createdSeq = 1L,
            initialBaseQty = 500L,
            remainingBaseQty = 500L,
            unitCostCents = 800L
        )

        FifoAllocator.allocate(1000L, listOf(batch1), requireFullStock = true)
    }

    @Test
    fun `converts boxes and grams cleanly into kilogram base units`() {
        // 2 boxes of 20kg each -> 40,000 grams
        val baseGrams = UomConverter.toBaseQty(inputQtyMilli = 2000L, factorToBase = 20_000L)
        assertEquals(40_000L, baseGrams)
        assertEquals("40.000 kg", UomConverter.formatBaseQty(baseGrams, "KG"))
    }

    @Test
    fun `converts dollar amount to exact grams for weighed meats`() {
        // $5.00 worth of beef priced at $10.00/kg -> 500g (0.500 kg)
        val grams = UomConverter.baseQtyForAmountCents(amountCents = 500L, unitPriceCents = 1000L)
        assertEquals(500L, grams)
        assertEquals(500L, UomConverter.computeLineTotalCents(grams, 1000L))
    }

    @Test
    fun `converts custom mass units like LBS and G accurately to grams`() {
        val lbsGrams = MassUnitConverter.toBaseGrams(inputQty = 2.0, gramsPerUnit = 453.59237)
        assertEquals(907L, lbsGrams)
        val backToLbs = MassUnitConverter.fromBaseGrams(baseGrams = 907L, gramsPerUnit = 453.59237)
        assertEquals(2.0, backToLbs, 0.005)
        assertEquals(500L, MassUnitConverter.toBaseGrams(inputQty = 500.0, gramsPerUnit = 1.0))
    }

    @Test
    fun `converts multi-currency cents cleanly to and from USD base`() {
        // USD 10.00 (1000 cents) at ZWG rate 27.50 -> ZWG 275.00 (27500 cents)
        val zwgCents = CurrencyConverter.toDisplayCents(usdCents = 1000L, ratePerUsd = 27.50)
        assertEquals(27_500L, zwgCents)
        val usdBack = CurrencyConverter.toBaseUsdCents(displayCents = zwgCents, ratePerUsd = 27.50)
        assertEquals(1000L, usdBack)
    }

    @Test
    fun `computes mass price formulas accurately across percentage, fixed, cost, and direct modes`() {
        // +15% on $10.00 selling price -> $11.50
        assertEquals(
            1150L,
            MassPriceCalculator.computeNewPriceCents(
                currentSellCents = 1000L,
                costCents = 650L,
                direction = PriceFormulaDirection.INCREASE,
                mode = PriceFormulaValueMode.PERCENTAGE,
                base = PriceFormulaBase.SELLING_PRICE,
                rawValue = 15.0
            )
        )
        // +30% markup on $7.00 buying cost -> $9.10
        assertEquals(
            910L,
            MassPriceCalculator.computeNewPriceCents(
                currentSellCents = 1000L,
                costCents = 700L,
                direction = PriceFormulaDirection.INCREASE,
                mode = PriceFormulaValueMode.PERCENTAGE,
                base = PriceFormulaBase.COST_PRICE,
                rawValue = 30.0
            )
        )
        // Fixed $20.00 decrease on $10.00 price floors at 0
        assertEquals(
            0L,
            MassPriceCalculator.computeNewPriceCents(
                currentSellCents = 1000L,
                costCents = 650L,
                direction = PriceFormulaDirection.DECREASE,
                mode = PriceFormulaValueMode.FIXED_CENTS,
                base = PriceFormulaBase.SELLING_PRICE,
                rawValue = 20.0
            )
        )
        // Set Direct to $12.75
        assertEquals(
            1275L,
            MassPriceCalculator.computeNewPriceCents(
                currentSellCents = 1000L,
                costCents = 650L,
                direction = PriceFormulaDirection.SET_DIRECT,
                mode = PriceFormulaValueMode.FIXED_CENTS,
                base = PriceFormulaBase.SELLING_PRICE,
                rawValue = 12.75
            )
        )
    }

    @Test
    fun `computes reorder target order quantities accurately`() {
        // Target 25.000kg, on hand 7.500kg -> order 17.500kg
        assertEquals(
            17_500L,
            ReorderCalculator.recommendedOrderBaseQty(
                onHandMilli = 7_500L,
                lowAlertMilli = 10_000L,
                reorderTargetMilli = 25_000L
            )
        )
        // Over-stocked (30.000kg vs 25.000kg) -> 0
        assertEquals(
            0L,
            ReorderCalculator.recommendedOrderBaseQty(
                onHandMilli = 30_000L,
                lowAlertMilli = 10_000L,
                reorderTargetMilli = 25_000L
            )
        )
        // Low-alert-only mode: target doubles lowAlertMilli (10kg * 2 - 4kg = 16kg)
        assertEquals(
            16_000L,
            ReorderCalculator.recommendedOrderBaseQty(
                onHandMilli = 4_000L,
                lowAlertMilli = 10_000L
            )
        )
    }
}
