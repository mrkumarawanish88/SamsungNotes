package com.notes.handwriting.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrialEntitlementTest {

    private val dayMs = TrialEntitlementEvaluator.DAY_MS
    private val baseTime = 1_700_000_000_000L

    @Test
    fun freshInstallHasFull30DayTrial() {
        val state = TrialEntitlementEvaluator.evaluate(
            isLifetimeUnlocked = false,
            trialStartMs = baseTime,
            lastSeenWallTimeMs = baseTime,
            nowMs = baseTime
        )
        assertEquals(EntitlementState.TrialActive(30), state)
        assertTrue(state.canEdit)
    }

    @Test
    fun midTrialReportsRemainingDaysAccurately() {
        val state = TrialEntitlementEvaluator.evaluate(
            isLifetimeUnlocked = false,
            trialStartMs = baseTime,
            lastSeenWallTimeMs = baseTime + 15 * dayMs,
            nowMs = baseTime + 15 * dayMs
        )
        assertEquals(EntitlementState.TrialActive(15), state)
        assertTrue(state.canEdit)
    }

    @Test
    fun finalDayStillAllowsEditing() {
        val state = TrialEntitlementEvaluator.evaluate(
            isLifetimeUnlocked = false,
            trialStartMs = baseTime,
            lastSeenWallTimeMs = baseTime + 29 * dayMs + (12 * 3600 * 1000L),
            nowMs = baseTime + 29 * dayMs + (12 * 3600 * 1000L)
        )
        assertEquals(EntitlementState.TrialActive(1), state)
        assertTrue(state.canEdit)
    }

    @Test
    fun trialExpiresAfter30DaysAndBlocksEditing() {
        val state = TrialEntitlementEvaluator.evaluate(
            isLifetimeUnlocked = false,
            trialStartMs = baseTime,
            lastSeenWallTimeMs = baseTime + 30 * dayMs,
            nowMs = baseTime + 30 * dayMs
        )
        assertEquals(EntitlementState.TrialExpired, state)
        assertFalse(state.canEdit)
    }

    @Test
    fun clockRollbackCannotResetExpiredTrial() {
        val state = TrialEntitlementEvaluator.evaluate(
            isLifetimeUnlocked = false,
            trialStartMs = baseTime,
            lastSeenWallTimeMs = baseTime + 31 * dayMs,
            nowMs = baseTime + 5 * dayMs
        )
        assertEquals(EntitlementState.TrialExpired, state)
        assertFalse(state.canEdit)
    }

    @Test
    fun lifetimePurchaseUnlocksEvenPast30Days() {
        val state = TrialEntitlementEvaluator.evaluate(
            isLifetimeUnlocked = true,
            trialStartMs = baseTime,
            lastSeenWallTimeMs = baseTime + 365 * dayMs,
            nowMs = baseTime + 365 * dayMs
        )
        assertEquals(EntitlementState.Unlocked, state)
        assertTrue(state.canEdit)
    }
}
