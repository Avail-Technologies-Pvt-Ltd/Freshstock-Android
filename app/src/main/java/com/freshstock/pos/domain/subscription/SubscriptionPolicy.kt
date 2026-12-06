package com.freshstock.pos.domain.subscription

import kotlin.math.ceil

enum class SubscriptionStatus {
    ACTIVE,
    GRACE,
    READ_ONLY
}

data class SubscriptionSnapshot(
    val status: SubscriptionStatus,
    val isReadOnly: Boolean,
    val expiresAtMs: Long,
    val graceEndsAtMs: Long,
    val gracePeriodDays: Int,
    val daysRemaining: Int,
    val graceDaysRemaining: Int
)

/**
 * Pure domain policy evaluating offline subscription & 1-month grace period windows.
 *
 * Lifecycle:
 * - ACTIVE: now <= subscriptionEndsAtMs -> full POS read/write access
 * - GRACE: subscriptionEndsAtMs < now <= subscriptionEndsAtMs + gracePeriodDays -> full access with renewal warning
 * - READ_ONLY: now > graceEndsAtMs -> catalog & history remain viewable, all write operations are blocked until renewed
 */
object SubscriptionPolicy {
    const val DAY_MS: Long = 86_400_000L
    const val DEFAULT_TRIAL_DAYS: Int = 30
    const val DEFAULT_GRACE_DAYS: Int = 30

    fun evaluate(
        subscriptionEndsAtMs: Long,
        gracePeriodDays: Int = DEFAULT_GRACE_DAYS,
        nowMs: Long = System.currentTimeMillis()
    ): SubscriptionSnapshot {
        val safeGraceDays = gracePeriodDays.coerceAtLeast(1)
        if (subscriptionEndsAtMs <= 0L) {
            val defaultExpires = nowMs + DEFAULT_TRIAL_DAYS * DAY_MS
            return SubscriptionSnapshot(
                status = SubscriptionStatus.ACTIVE,
                isReadOnly = false,
                expiresAtMs = defaultExpires,
                graceEndsAtMs = defaultExpires + safeGraceDays * DAY_MS,
                gracePeriodDays = safeGraceDays,
                daysRemaining = DEFAULT_TRIAL_DAYS,
                graceDaysRemaining = safeGraceDays
            )
        }

        val graceEndsAtMs = subscriptionEndsAtMs + safeGraceDays * DAY_MS
        return when {
            nowMs <= subscriptionEndsAtMs -> {
                val remaining = ceil((subscriptionEndsAtMs - nowMs).toDouble() / DAY_MS).toInt().coerceAtLeast(0)
                SubscriptionSnapshot(
                    status = SubscriptionStatus.ACTIVE,
                    isReadOnly = false,
                    expiresAtMs = subscriptionEndsAtMs,
                    graceEndsAtMs = graceEndsAtMs,
                    gracePeriodDays = safeGraceDays,
                    daysRemaining = remaining,
                    graceDaysRemaining = safeGraceDays
                )
            }
            nowMs <= graceEndsAtMs -> {
                val graceLeft = ceil((graceEndsAtMs - nowMs).toDouble() / DAY_MS).toInt().coerceAtLeast(0)
                SubscriptionSnapshot(
                    status = SubscriptionStatus.GRACE,
                    isReadOnly = false,
                    expiresAtMs = subscriptionEndsAtMs,
                    graceEndsAtMs = graceEndsAtMs,
                    gracePeriodDays = safeGraceDays,
                    daysRemaining = 0,
                    graceDaysRemaining = graceLeft
                )
            }
            else -> {
                SubscriptionSnapshot(
                    status = SubscriptionStatus.READ_ONLY,
                    isReadOnly = true,
                    expiresAtMs = subscriptionEndsAtMs,
                    graceEndsAtMs = graceEndsAtMs,
                    gracePeriodDays = safeGraceDays,
                    daysRemaining = 0,
                    graceDaysRemaining = 0
                )
            }
        }
    }
}
