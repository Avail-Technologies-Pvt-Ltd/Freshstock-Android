package com.freshstock.pos.domain.subscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionPolicyTest {

    private val baseNowMs = 1_780_000_000_000L

    @Test
    fun active_with_30_days_remaining_is_writable() {
        val expiresAt = baseNowMs + 30L * SubscriptionPolicy.DAY_MS
        val snapshot = SubscriptionPolicy.evaluate(
            subscriptionEndsAtMs = expiresAt,
            gracePeriodDays = 30,
            nowMs = baseNowMs
        )

        assertEquals(SubscriptionStatus.ACTIVE, snapshot.status)
        assertFalse(snapshot.isReadOnly)
        assertEquals(30, snapshot.daysRemaining)
        assertEquals(30, snapshot.graceDaysRemaining)
    }

    @Test
    fun exact_expiry_boundary_remains_active_before_first_ms_past() {
        val snapshot = SubscriptionPolicy.evaluate(
            subscriptionEndsAtMs = baseNowMs,
            gracePeriodDays = 30,
            nowMs = baseNowMs
        )

        assertEquals(SubscriptionStatus.ACTIVE, snapshot.status)
        assertFalse(snapshot.isReadOnly)
        assertEquals(0, snapshot.daysRemaining)
    }

    @Test
    fun one_day_and_thirty_days_after_expiry_stay_writable_in_grace_period() {
        val expiredOneDayAgo = baseNowMs - 1L * SubscriptionPolicy.DAY_MS
        val day1Grace = SubscriptionPolicy.evaluate(
            subscriptionEndsAtMs = expiredOneDayAgo,
            gracePeriodDays = 30,
            nowMs = baseNowMs
        )
        assertEquals(SubscriptionStatus.GRACE, day1Grace.status)
        assertFalse(day1Grace.isReadOnly)
        assertEquals(29, day1Grace.graceDaysRemaining)

        val expiredThirtyDaysAgo = baseNowMs - 30L * SubscriptionPolicy.DAY_MS
        val day30Grace = SubscriptionPolicy.evaluate(
            subscriptionEndsAtMs = expiredThirtyDaysAgo,
            gracePeriodDays = 30,
            nowMs = baseNowMs
        )
        assertEquals(SubscriptionStatus.GRACE, day30Grace.status)
        assertFalse(day30Grace.isReadOnly)
        assertEquals(0, day30Grace.graceDaysRemaining)
    }

    @Test
    fun day_31_after_expiry_locks_app_to_read_only() {
        val expiredThirtyOneDaysAgo = baseNowMs - 31L * SubscriptionPolicy.DAY_MS
        val locked = SubscriptionPolicy.evaluate(
            subscriptionEndsAtMs = expiredThirtyOneDaysAgo,
            gracePeriodDays = 30,
            nowMs = baseNowMs
        )

        assertEquals(SubscriptionStatus.READ_ONLY, locked.status)
        assertTrue(locked.isReadOnly)
        assertEquals(0, locked.daysRemaining)
        assertEquals(0, locked.graceDaysRemaining)
    }
}
