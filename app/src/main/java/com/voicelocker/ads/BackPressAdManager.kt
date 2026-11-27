package com.voicelocker.ads

import android.app.Activity
import android.util.Log
import com.voicelocker.app.data.local.Store

object BackPressAdManager {
    private const val TAG = "ADSMANAGER"

    @Volatile
    private var isAdShowing = false

    /**
     * Resets backpress session tracking on cold start or timeout if needed.
     */
    fun reset() {
        Store.backpressClicks = 0
        Log.d(TAG, "🔄 [BackPressAdManager] Reset backpress clicks")
    }

    /**
     * Handles back press action:
     * - Checks premium status and all_ads master toggle.
     * - Checks if backpress inter is enabled in Remote Config.
     * - Evaluates back_clicks threshold and back_inter_interval_sec cooldown.
     * - If eligible, displays the interstitial and resets clicks / updates time.
     * - Otherwise increments clicks and invokes onProceed().
     */
    fun onBackAction(
        activity: Activity?,
        onLoading: ((Boolean) -> Unit)? = null,
        onProceed: () -> Unit
    ) {
        if (activity == null) {
            onProceed()
            return
        }

        if (BillingManager.getInstance(activity).isPremiumUser()) {
            Log.d(TAG, "[BackPressAdManager] Premium user — skipping backpress ad")
            onProceed()
            return
        }

        if (!RemoteConfigManager.allAdsEnabled) {
            Log.d(TAG, "[BackPressAdManager] all_ads is false — skipping backpress ad")
            onProceed()
            return
        }

        if (!RemoteConfigManager.isBackpressInterEnabled()) {
            Log.d(TAG, "[BackPressAdManager] backpress inter is disabled in Remote Config — proceeding")
            onProceed()
            return
        }

        if (isAdShowing) {
            Log.d(TAG, "[BackPressAdManager] Already showing an ad — proceeding")
            onProceed()
            return
        }

        val targetClicks = RemoteConfigManager.getBackpressClicksThreshold().coerceAtLeast(1)
        val targetIntervalSec = RemoteConfigManager.getBackpressInterIntervalSec().coerceAtLeast(0L)

        Store.backpressClicks = Store.backpressClicks + 1
        val currentClicks = Store.backpressClicks

        val elapsedMs = System.currentTimeMillis() - Store.lastBackpressAdTime
        val elapsedSec = elapsedMs / 1000L
        val isTimeIntervalMet = (Store.lastBackpressAdTime == 0L) || (elapsedSec >= targetIntervalSec)
        val isClicksMet = currentClicks >= targetClicks

        Log.d(
            TAG,
            "🔙 [BackPressAdManager] Back press: clicks=$currentClicks/$targetClicks (met=$isClicksMet), " +
                    "elapsed=${elapsedSec}s/${targetIntervalSec}s (met=$isTimeIntervalMet)"
        )

        if (isClicksMet && isTimeIntervalMet) {
            Log.d(TAG, "🎉 [BackPressAdManager] Both conditions met -> showing Backpress Interstitial")
            isAdShowing = true
            onLoading?.invoke(true)

            InterstitialAdManager.show(
                activity = activity,
                screenKey = "backpress",
                adKey = "inter",
                onLoading = { onLoading?.invoke(it) }
            ) {
                isAdShowing = false
                Store.backpressClicks = 0
                Store.lastBackpressAdTime = System.currentTimeMillis()
                Log.d(
                    TAG,
                    "👋 [BackPressAdManager] Backpress ad flow completed -> reset backpressClicks=0, next ad requires $targetClicks clicks and ${targetIntervalSec}s"
                )
                onLoading?.invoke(false)
                onProceed()
            }
        } else {
            if (currentClicks >= targetClicks - 1) {
                InterstitialAdManager.preload("backpress", "inter")
            }
            onProceed()
        }
    }
}
