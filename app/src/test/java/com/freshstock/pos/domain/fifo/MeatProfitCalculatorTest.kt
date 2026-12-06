package com.freshstock.pos.domain.fifo

import org.junit.Assert.assertEquals
import org.junit.Test

class MeatProfitCalculatorTest {

    @Test
    fun `computes net shrinkage cost offsetting reversed trim adjustments`() {
        val loss = MeatProfitCalculator.netShrinkageCostCents(
            spoilageCostCents = 1850L,
            trimDeductionCostCents = 1400L,
            reversedShrinkageCostCents = 600L
        )
        assertEquals(2650L, loss)
    }

    @Test
    fun `clamps shrinkage loss at zero if reversals exceed deductions`() {
        val loss = MeatProfitCalculator.netShrinkageCostCents(
            spoilageCostCents = 0L,
            trimDeductionCostCents = 400L,
            reversedShrinkageCostCents = 900L
        )
        assertEquals(0L, loss)
    }

    @Test
    fun `computes gross and net meat profit with returns and shrinkage`() {
        val gross = MeatProfitCalculator.grossMeatProfitCents(
            netSalesCents = 100_000L,
            batchCostCents = 62_000L,
            customerReturnsCents = 3_000L
        )
        val net = MeatProfitCalculator.netMeatProfitCents(
            netSalesCents = 100_000L,
            batchCostCents = 62_000L,
            shrinkageLossCents = 5_000L,
            customerReturnsCents = 3_000L
        )
        assertEquals(35_000L, gross)
        assertEquals(30_000L, net)
    }

    @Test
    fun `guards zero revenue and zero mass for margin and per-kg calculations`() {
        assertEquals(0.0, MeatProfitCalculator.marginPercent(1000L, 0L), 0.0001)
        assertEquals(25.0, MeatProfitCalculator.marginPercent(2500L, 10_000L), 0.0001)
        assertEquals(0L, MeatProfitCalculator.perKgCents(500L, 0L))
        assertEquals(1150L, MeatProfitCalculator.perKgCents(2300L, 2000L))
    }
}
