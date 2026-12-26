package com.notes.handwriting.billing

import kotlin.math.ceil

sealed class EntitlementState {
    object Unlocked : EntitlementState()
    data class TrialActive(val daysRemaining: Int) : EntitlementState()
    object TrialExpired : EntitlementState()

    val canEdit: Boolean
        get() = this !is TrialExpired
}

/**
 * Pure-Kotlin 30-day free trial & lifetime unlock evaluator.
 * Uses a monotonic high-water timestamp so minor clock rollbacks cannot reset an expired trial.
 */
object TrialEntitlementEvaluator {
    const val TRIAL_DAYS = 30
    const val DAY_MS = 24L * 60L * 60L * 1000L
    const val TRIAL_DURATION_MS = TRIAL_DAYS * DAY_MS

    fun evaluate(
        isLifetimeUnlocked: Boolean,
        trialStartMs: Long,
        lastSeenWallTimeMs: Long,
        nowMs: Long
    ): EntitlementState {
        if (isLifetimeUnlocked) return EntitlementState.Unlocked
        if (trialStartMs <= 0L) return EntitlementState.TrialActive(TRIAL_DAYS)

        val effectiveNow = maxOf(nowMs, lastSeenWallTimeMs, trialStartMs)
        val elapsedMs = (effectiveNow - trialStartMs).coerceAtLeast(0L)
        if (elapsedMs >= TRIAL_DURATION_MS) {
            return EntitlementState.TrialExpired
        }
        val remainingMs = TRIAL_DURATION_MS - elapsedMs
        val daysRemaining = ceil(remainingMs.toDouble() / DAY_MS.toDouble())
            .toInt()
            .coerceIn(1, TRIAL_DAYS)
        return EntitlementState.TrialActive(daysRemaining)
    }
}
