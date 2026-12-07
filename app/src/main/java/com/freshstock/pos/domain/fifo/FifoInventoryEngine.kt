package com.freshstock.pos.domain.fifo

import com.freshstock.pos.data.local.entity.InventoryBatchEntity
import kotlin.math.min
import kotlin.math.roundToLong

data class BatchSlice(
    val batchId: String?,
    val allocatedQty: Long,
    val unitCostCents: Long,
    val costTotalCents: Long,
    val newRemainingQty: Long?
)

data class FifoAllocationResult(
    val slices: List<BatchSlice>,
    val totalFifoCostCents: Long,
    val unallocatedDeficitQty: Long
)

object UomConverter {
    /**
     * Converts an input quantity in milli-units (e.g. 1500 = 1.500 kg, or 2000 = 2 boxes)
     * into canonical base units (grams when baseUom == "KG", milli-pieces when "PIECE").
     * Example: 2.000 boxes * factorToBase(20000g per box) / 1000 = 40000 grams (40.000 kg).
     */
    fun toBaseQty(inputQtyMilli: Long, factorToBase: Long): Long {
        require(inputQtyMilli >= 0) { "Quantity cannot be negative" }
        require(factorToBase > 0) { "Conversion factor must be positive" }
        return (inputQtyMilli * factorToBase) / 1000L
    }

    /**
     * Computes line total in cents with HALF_UP rounding.
     * unitPriceCents is per 1000 base units (i.e. per 1.000 kg or 1.000 piece).
     */
    fun computeLineTotalCents(baseQty: Long, unitPriceCents: Long): Long {
        val raw = baseQty.toDouble() * unitPriceCents.toDouble() / 1000.0
        return raw.roundToLong()
    }

    /**
     * Converts a desired monetary spend (e.g. $5.00 = 500 cents) into base units (grams or milli-pieces)
     * given the product's price per 1000 base units (e.g. per kg).
     */
    fun baseQtyForAmountCents(amountCents: Long, unitPriceCents: Long): Long {
        require(amountCents > 0L) { "Amount must be positive" }
        require(unitPriceCents > 0L) { "Unit price must be positive" }
        return ((amountCents.toDouble() * 1000.0) / unitPriceCents.toDouble()).roundToLong().coerceAtLeast(1L)
    }

    fun formatBaseQty(baseQty: Long, baseUom: String): String {
        return if (baseUom.equals("KG", ignoreCase = true)) {
            val wholeKg = baseQty / 1000L
            val grams = kotlin.math.abs(baseQty % 1000L)
            String.format("%d.%03d kg", wholeKg, grams)
        } else {
            val whole = baseQty / 1000L
            val frac = kotlin.math.abs(baseQty % 1000L)
            if (frac == 0L) "$whole pcs" else String.format("%d.%03d pcs", whole, frac)
        }
    }
}

object MassUnitConverter {
    /**
     * Converts a user-entered quantity (e.g. 3.34 LBS or 500 G or 1.500 KGS) into
     * canonical base grams/milli-units using exact decimal gramsPerUnit.
     */
    fun toBaseGrams(inputQty: Double, gramsPerUnit: Double): Long {
        if (inputQty <= 0.0 || gramsPerUnit <= 0.0) return 0L
        return (inputQty * gramsPerUnit).roundToLong().coerceAtLeast(1L)
    }

    /**
     * Converts base grams/milli-units back into the display mass unit (e.g. 1000g -> 2.205 LBS).
     */
    fun fromBaseGrams(baseGrams: Long, gramsPerUnit: Double): Double {
        if (baseGrams <= 0L || gramsPerUnit <= 0.0) return 0.0
        return baseGrams.toDouble() / gramsPerUnit
    }
}

object CurrencyConverter {
    /**
     * Converts USD base cents to display currency cents (e.g. ratePerUsd = 27.50 for ZWG).
     */
    fun toDisplayCents(usdCents: Long, ratePerUsd: Double): Long {
        if (ratePerUsd <= 0.0) return usdCents
        return (usdCents.toDouble() * ratePerUsd).roundToLong()
    }

    /**
     * Converts display currency cents back into internal base USD cents.
     */
    fun toBaseUsdCents(displayCents: Long, ratePerUsd: Double): Long {
        if (ratePerUsd <= 0.0) return displayCents
        return (displayCents.toDouble() / ratePerUsd).roundToLong()
    }
}

/**
 * Pure FIFO allocator operating on batches already sorted by (receivedAt ASC, createdSeq ASC).
 */
object FifoAllocator {
    fun allocate(
        requestedBaseQty: Long,
        sortedActiveBatches: List<InventoryBatchEntity>,
        fallbackCostCents: Long = 0L,
        requireFullStock: Boolean = false
    ): FifoAllocationResult {
        require(requestedBaseQty > 0) { "Requested quantity must be positive" }

        var remainingToAllocate = requestedBaseQty
        val slices = mutableListOf<BatchSlice>()
        var totalCost = 0L

        for (batch in sortedActiveBatches) {
            if (remainingToAllocate <= 0L) break
            if (batch.remainingBaseQty <= 0L) continue

            val take = min(remainingToAllocate, batch.remainingBaseQty)
            val sliceCost = UomConverter.computeLineTotalCents(take, batch.unitCostCents)
            val newRemaining = batch.remainingBaseQty - take

            slices.add(
                BatchSlice(
                    batchId = batch.id,
                    allocatedQty = take,
                    unitCostCents = batch.unitCostCents,
                    costTotalCents = sliceCost,
                    newRemainingQty = newRemaining
                )
            )
            totalCost += sliceCost
            remainingToAllocate -= take
        }

        if (remainingToAllocate > 0L) {
            if (requireFullStock) {
                val availableQty = sortedActiveBatches.sumOf { it.remainingBaseQty.coerceAtLeast(0L) }
                error(
                    "Insufficient FIFO batch stock: requested ${UomConverter.formatBaseQty(requestedBaseQty, "KG")}, " +
                        "available ${UomConverter.formatBaseQty(availableQty, "KG")}."
                )
            }
            val fallbackUnitCost = sortedActiveBatches.lastOrNull()?.unitCostCents ?: fallbackCostCents
            val deficitCost = UomConverter.computeLineTotalCents(remainingToAllocate, fallbackUnitCost)
            slices.add(
                BatchSlice(
                    batchId = null,
                    allocatedQty = remainingToAllocate,
                    unitCostCents = fallbackUnitCost,
                    costTotalCents = deficitCost,
                    newRemainingQty = null
                )
            )
            totalCost += deficitCost
        }

        return FifoAllocationResult(
            slices = slices,
            totalFifoCostCents = totalCost,
            unallocatedDeficitQty = remainingToAllocate
        )
    }
}

enum class PriceFormulaDirection { INCREASE, DECREASE, SET_DIRECT }
enum class PriceFormulaValueMode { PERCENTAGE, FIXED_CENTS }
enum class PriceFormulaBase { SELLING_PRICE, COST_PRICE }

object MassPriceCalculator {
    /**
     * Applies Clarity Retail's bulk price adjustment formula in USD cents:
     * - SET_DIRECT: fixed direct value (in cents) or % of base
     * - INCREASE / DECREASE: delta applied to chosen base (selling or cost)
     * Guarantees >= 0 cents.
     */
    fun computeNewPriceCents(
        currentSellCents: Long,
        costCents: Long,
        direction: PriceFormulaDirection,
        mode: PriceFormulaValueMode,
        base: PriceFormulaBase,
        rawValue: Double
    ): Long {
        val baseCents = when (base) {
            PriceFormulaBase.SELLING_PRICE -> currentSellCents.coerceAtLeast(0L)
            PriceFormulaBase.COST_PRICE -> if (costCents > 0L) costCents else currentSellCents.coerceAtLeast(0L)
        }
        val delta = when (mode) {
            PriceFormulaValueMode.PERCENTAGE -> (baseCents.toDouble() * (rawValue / 100.0)).roundToLong()
            PriceFormulaValueMode.FIXED_CENTS -> (rawValue * 100.0).roundToLong()
        }
        val result = when (direction) {
            PriceFormulaDirection.INCREASE -> baseCents + delta
            PriceFormulaDirection.DECREASE -> baseCents - delta
            PriceFormulaDirection.SET_DIRECT -> when (mode) {
                PriceFormulaValueMode.FIXED_CENTS -> (rawValue * 100.0).roundToLong()
                PriceFormulaValueMode.PERCENTAGE -> delta
            }
        }
        return result.coerceAtLeast(0L)
    }
}

object ReorderCalculator {
    /**
     * Suggests reorder quantity in canonical milli-units (grams / milli-pieces).
     */
    fun recommendedOrderBaseQty(
        onHandMilli: Long,
        lowAlertMilli: Long,
        reorderTargetMilli: Long = 0L
    ): Long {
        val target = if (reorderTargetMilli > 0L && reorderTargetMilli != lowAlertMilli) {
            reorderTargetMilli
        } else {
            (lowAlertMilli * 2L).coerceAtLeast(10_000L)
        }
        return (target - onHandMilli).coerceAtLeast(0L)
    }
}
