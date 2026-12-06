package com.freshstock.pos.domain.fifo

/**
 * Pure profit & shrinkage arithmetic helpers shared between Room reporting,
 * tablet UI summaries, and cloud sync payloads.
 */
object MeatProfitCalculator {

    fun netShrinkageCostCents(
        spoilageCostCents: Long,
        trimDeductionCostCents: Long,
        reversedShrinkageCostCents: Long
    ): Long = (spoilageCostCents + trimDeductionCostCents - reversedShrinkageCostCents).coerceAtLeast(0L)

    fun grossMeatProfitCents(
        netSalesCents: Long,
        batchCostCents: Long,
        customerReturnsCents: Long = 0L
    ): Long = (netSalesCents - customerReturnsCents) - batchCostCents

    fun netMeatProfitCents(
        netSalesCents: Long,
        batchCostCents: Long,
        shrinkageLossCents: Long = 0L,
        customerReturnsCents: Long = 0L
    ): Long = grossMeatProfitCents(netSalesCents, batchCostCents, customerReturnsCents) - shrinkageLossCents

    fun marginPercent(profitCents: Long, revenueCents: Long): Double =
        if (revenueCents > 0L) (profitCents * 100.0) / revenueCents else 0.0

    fun perKgCents(amountCents: Long, baseGrams: Long): Long =
        if (baseGrams > 0L) (amountCents * 1000L) / baseGrams else 0L
}
