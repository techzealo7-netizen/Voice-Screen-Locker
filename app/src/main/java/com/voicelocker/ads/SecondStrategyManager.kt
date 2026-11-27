package com.voicelocker.ads

import android.util.Log
import com.voicelocker.app.data.local.Store

object SecondStrategyManager {
    private const val TAG = "ADSMANAGER"

    /** Runtime flag indicating if an interstitial ad was already shown in the current session. */
    @Volatile
    var hasShownInterInCurrentSession: Boolean = false

    /**
     * Dashboard and ahead screens that are governed by the Second Strategy when enabled.
     * Screens before the dashboard (splash, onboarding, language) are excluded.
     */
    fun isDashboardOrAheadScreen(screenKey: String): Boolean {
        return screenKey !in listOf("splash", "onboarding_screen", "onboardings_screen", "language_screen", "in_app_screen", "premium")
    }

    /**
     * Checks if an interstitial ad is eligible to show under Second Strategy.
     * Rule:
     * - Only 1 interstitial ad across dashboard and ahead screens in a session.
     * - Only after app_session_count sessions have elapsed (e.g. 1 per 3-5 sessions).
     */
    fun canShowInterstitial(): Boolean {
        if (!RemoteConfigManager.allAdsEnabled) {
            Log.d(TAG, "[SecondStrategy] all_ads is disabled -> canShowInterstitial = false")
            return false
        }

        if (hasShownInterInCurrentSession) {
            Log.d(
                TAG,
                "[SecondStrategy] Already showed 1 interstitial in current session (sessionCount=${Store.sessionCount}) -> canShowInterstitial = false"
            )
            return false
        }

        val targetSessionCount = RemoteConfigManager.getAppSessionCount().coerceAtLeast(1)
        val currentSession = Store.sessionCount
        val lastInterSession = Store.lastInterSession
        val sessionsSinceLastAd = currentSession - lastInterSession

        // Gap-based eligibility:
        // - First-time user / session (lastInterSession == 0): eligible to show 1 ad in Session 1.
        // - After that, eligible only after a gap of `targetSessionCount` sessions has elapsed.
        val eligible = (lastInterSession == 0) || (sessionsSinceLastAd >= targetSessionCount)

        Log.d(
            TAG,
            "[SecondStrategy] Eligibility check: currentSession=$currentSession, lastInterSession=$lastInterSession, " +
                    "sessionsSinceLastAd=$sessionsSinceLastAd, sessionGap=$targetSessionCount -> eligible=$eligible"
        )
        return eligible
    }

    /**
     * Called when an interstitial ad successfully displays full screen on a dashboard or ahead screen.
     * Marks the single ad for this session as consumed and records the session.
     */
    fun onInterstitialShown(screenKey: String, adKey: String) {
        hasShownInterInCurrentSession = true
        Store.lastInterSession = Store.sessionCount
        val targetSessionCount = RemoteConfigManager.getAppSessionCount()
        Log.d(
            TAG,
            "🎉 [SecondStrategy] Interstitial shown on [$screenKey][$adKey]! " +
                    "Recorded lastInterSession=${Store.lastInterSession}. Max 1 inter per session reached. " +
                    "Next inter eligible after $targetSessionCount sessions (at session ${Store.sessionCount + targetSessionCount})."
        )
    }
}

