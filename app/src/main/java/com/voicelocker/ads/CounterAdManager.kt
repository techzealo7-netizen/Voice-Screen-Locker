package com.voicelocker.ads

import android.app.Activity
import android.util.Log
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.util.SingleClickHelper

object CounterAdManager {
    private const val TAG = "ADSMANAGER"

    @Volatile
    private var isAdShowing = false

    @Volatile
    private var hasShownFirstInterInSession = false

    @Volatile
    private var lastActionTime = 0L

    @Synchronized
    private fun canPerformAction(intervalMs: Long = 600L): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastActionTime < intervalMs) {
            return false
        }
        lastActionTime = now
        return true
    }

    /**
     * Resets session tracking on cold start or session timeout.
     */
    fun resetSession() {
        hasShownFirstInterInSession = false
        Log.d(TAG, "🔄 [CounterAdManager] Session reset: hasShownFirstInterInSession=false")
    }

    /**
     * Called whenever an interstitial has actually been displayed on screen.
     */
    fun onInterstitialDisplayed() {
        hasShownFirstInterInSession = true
        Store.lastCounterAdTime = System.currentTimeMillis()
        Store.counterClicks = 0
        Log.d(
            TAG,
            "🎯 [CounterAdManager] Interstitial displayed on screen. hasShownFirstInterInSession=true, lastCounterAdTime=${Store.lastCounterAdTime}"
        )
    }

    /**
     * Handles any user action: button click, bottom navigation tab switch, or back press.
     *
     * - If second_strategy == true:
     *   Second Strategy governs (1 ad per app_session_count sessions across dashboard/ahead screens).
     *
     * - If second_strategy == false (First/Counter Strategy):
     *   1. The FIRST interstitial in the session is shown without waiting for the counter.
     *   2. From then on, the counter attributes apply to the 2nd interstitial, 3rd, and so on:
     *      - clicks_count >= RemoteConfig.counter.clicks_count (default 4)
     *      - (currentTime - lastAdTime) >= RemoteConfig.counter.time_interval_second (default 6s)
     *   3. When an ad displays: resets counterClicks to 0 and updates lastCounterAdTime.
     */
    fun onAction(
        activity: Activity?,
        screenKey: String = "home_screen",
        adKey: String = "interstitial",
        onLoading: ((Boolean) -> Unit)? = null,
        onProceed: () -> Unit
    ) {
        if (!canPerformAction(600L)) {
            Log.d(TAG, "[CounterAdManager] Dropped simultaneous/rapid action on [$screenKey][$adKey]")
            return
        }

        if (activity == null) {
            onProceed()
            return
        }

        if (BillingManager.getInstance(activity).isPremiumUser()) {
            Log.d(TAG, "[CounterAdManager] Premium user — skipping interstitial on [$screenKey][$adKey]")
            onProceed()
            return
        }

        if (!RemoteConfigManager.allAdsEnabled) {
            Log.d(TAG, "[CounterAdManager] all_ads is disabled — skipping interstitial on [$screenKey][$adKey]")
            onProceed()
            return
        }

        if (isAdShowing) {
            Log.d(TAG, "[CounterAdManager] Already showing an ad — proceeding without ad")
            onProceed()
            return
        }

        if (screenKey == "backpress") {
            BackPressAdManager.onBackAction(activity, onLoading, onProceed)
            return
        }

        // ==============================================================
        // 1. SECOND STRATEGY BRANCH
        // ==============================================================
        if (RemoteConfigManager.isSecondStrategyEnabled()) {
            if (SecondStrategyManager.isDashboardOrAheadScreen(screenKey)) {
                if (SecondStrategyManager.canShowInterstitial()) {
                    Log.d(TAG, "🎯 [SecondStrategy] Triggering session interstitial on [$screenKey][$adKey]")
                    isAdShowing = true
                    onLoading?.invoke(true)
                    InterstitialAdManager.show(
                        activity = activity,
                        screenKey = screenKey,
                        adKey = adKey,
                        onLoading = { onLoading?.invoke(it) }
                    ) {
                        isAdShowing = false
                        onLoading?.invoke(false)
                        onProceed()
                    }
                    return
                } else {
                    Log.d(TAG, "⏭️ [SecondStrategy] Not eligible (already shown or session count not reached) -> proceeding")
                    onProceed()
                    return
                }
            } else {
                onProceed()
                return
            }
        }

        // Check if interstitial is enabled for this screen/action
        if (!AdManager.isInterstitialEnabled(screenKey, adKey)) {
            Log.d(TAG, "[CounterAdManager] Interstitial disabled in config for [$screenKey][$adKey] — proceeding")
            onProceed()
            return
        }

        // ==============================================================
        // 2. FIRST STRATEGY (COUNTER STRATEGY) BRANCH
        // ==============================================================
        val targetClicks = RemoteConfigManager.getCounterClicksCount().coerceAtLeast(1)
        val targetIntervalSec = RemoteConfigManager.getCounterTimeIntervalSeconds().coerceAtLeast(0L)

        // Case A: First interstitial in session
        // Shows immediately without waiting for counter criteria (clicks / interval).
        // The counter criteria (clicks_count & time_interval_second) apply from the 2nd interstitial onwards.
        if (!hasShownFirstInterInSession) {
            Log.d(
                TAG,
                "🎉 [CounterStrategy] FIRST interstitial show triggered on [$screenKey][$adKey] (bypassing counter)"
            )
            isAdShowing = true
            onLoading?.invoke(true)

            InterstitialAdManager.show(
                activity = activity,
                screenKey = screenKey,
                adKey = adKey,
                onLoading = { onLoading?.invoke(it) }
            ) {
                isAdShowing = false
                hasShownFirstInterInSession = true
                Store.counterClicks = 0
                Store.lastCounterAdTime = System.currentTimeMillis()
                Log.d(
                    TAG,
                    "👋 [CounterStrategy] First interstitial flow completed. Counter now active: $targetClicks clicks and ${targetIntervalSec}s interval required for subsequent ads."
                )
                onLoading?.invoke(false)
                onProceed()
            }
            return
        }

        // Case B: 2nd, 3rd, and subsequent interstitials
        Store.counterClicks = Store.counterClicks + 1
        val currentClicks = Store.counterClicks

        val elapsedMs = System.currentTimeMillis() - Store.lastCounterAdTime
        val elapsedSec = elapsedMs / 1000L
        val isTimeIntervalMet = elapsedSec >= targetIntervalSec
        val isClicksCountMet = currentClicks >= targetClicks

        Log.d(
            TAG,
            "📊 [CounterStrategy] Action on [$screenKey][$adKey]: " +
                    "clicks=$currentClicks/$targetClicks (met=$isClicksCountMet), " +
                    "elapsed=${elapsedSec}s/${targetIntervalSec}s (met=$isTimeIntervalMet)"
        )

        if (isClicksCountMet && isTimeIntervalMet) {
            Log.d(
                TAG,
                "🎉 [CounterStrategy] BOTH conditions met (clicks=$currentClicks/$targetClicks, elapsed=${elapsedSec}s/${targetIntervalSec}s) -> showing Interstitial ad on [$screenKey][$adKey]"
            )
            isAdShowing = true
            onLoading?.invoke(true)

            InterstitialAdManager.show(
                activity = activity,
                screenKey = screenKey,
                adKey = adKey,
                onLoading = { onLoading?.invoke(it) }
            ) {
                isAdShowing = false
                Store.counterClicks = 0
                Store.lastCounterAdTime = System.currentTimeMillis()
                Log.d(
                    TAG,
                    "👋 [CounterStrategy] Ad flow completed -> Reset counterClicks=0, lastCounterAdTime=${Store.lastCounterAdTime}. Next ad requires $targetClicks clicks and ${targetIntervalSec}s."
                )
                onLoading?.invoke(false)
                onProceed()
            }
        } else {
            // Preload ahead if getting close to threshold
            if (currentClicks >= targetClicks - 1) {
                InterstitialAdManager.preload(screenKey, adKey)
            }
            onProceed()
        }
    }
}
