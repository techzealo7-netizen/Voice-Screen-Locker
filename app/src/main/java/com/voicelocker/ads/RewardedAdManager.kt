package com.voicelocker.ads

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAd
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object RewardedAdManager {
    private const val TAG = "RewardedAdManager"
    private const val LOAD_TIMEOUT_MS = 8000L

    @Volatile
    private var isShowing = false

    @Volatile
    private var preloadedAd: RewardedAd? = null

    @Volatile
    private var isPreloading = false

    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasPreloadedAd(): Boolean = preloadedAd != null

    fun preload() {
        if (!AdManager.isRewardedEnabled()) {
            Log.d(TAG, "ℹ️ Rewarded ad disabled — skipping preload")
            return
        }

        if (preloadedAd != null || isPreloading) {
            Log.d(TAG, "🔄 Rewarded ad already preloaded or in flight")
            return
        }

        val adUnitId = AdManager.getRewardedAdId()
        if (adUnitId.isNullOrBlank()) {
            Log.w(TAG, "⚠️ [Rewarded:Preload] Missing rewarded ad unit ID — skipping preload")
            return
        }
        isPreloading = true
        Log.d(TAG, "🚀 [Rewarded:Preload] Starting preload: adUnitId=$adUnitId")

        CoroutineScope(Dispatchers.Main).launch {
            val sdkReady = AdsInitializer.awaitReady()
            if (!sdkReady) {
                Log.w(TAG, "⚠️ [Rewarded:Preload] MobileAds not initialized — skipping preload")
                isPreloading = false
                return@launch
            }
            val request = AdRequest.Builder(adUnitId).build()
            try {
                RewardedAd.load(
                    request,
                    object : AdLoadCallback<RewardedAd> {
                        override fun onAdLoaded(ad: RewardedAd) {
                            Log.d(TAG, "✅ [Rewarded:Preload] Ad preloaded fresh: adUnitId=$adUnitId")
                            preloadedAd = ad
                            isPreloading = false
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            Log.w(TAG, "❌ [Rewarded:Preload] Failed to load: code=${error.code}, message='${error.message}'")
                            preloadedAd = null
                            isPreloading = false
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "❌ [Rewarded:Preload] Failed to call RewardedAd.load: ${e.message}", e)
                preloadedAd = null
                isPreloading = false
            }
        }
    }

    fun show(
        activity: Activity,
        onLoading: (Boolean) -> Unit = {},
        onRewardEarned: () -> Unit,
        onAdFailed: () -> Unit = {},
        onDismissed: () -> Unit = {}
    ) {
        if (BillingManager.getInstance(activity).isPremiumUser()) {
            Log.d(TAG, "👑 Premium user — granting reward directly")
            onRewardEarned()
            onDismissed()
            return
        }

        if (!AdManager.isRewardedEnabled()) {
            Log.d(TAG, "ℹ️ Rewarded ad disabled — invoking fallback failure callback")
            onAdFailed()
            onDismissed()
            return
        }

        if (isShowing) {
            Log.w(TAG, "⚠️ Already showing an ad")
            onAdFailed()
            onDismissed()
            return
        }

        val readyAd = preloadedAd
        if (readyAd != null) {
            preloadedAd = null
            Log.d(TAG, "⚡ Showing fresh preloaded rewarded ad")
            showLoadedAd(activity, readyAd, onRewardEarned, onAdFailed, onDismissed)
            return
        }

        val adUnitId = AdManager.getRewardedAdId()
        if (adUnitId.isNullOrBlank()) {
            Log.w(TAG, "⚠️ [Rewarded:Runtime] Missing adUnitId — invoking fallback failure callback")
            onAdFailed()
            onDismissed()
            return
        }

        // If not preloaded, load and show with timeout protection so user never gets stuck
        mainHandler.post { onLoading(true) }
        Log.d(TAG, "📡 [Rewarded:Runtime] Loading and showing: adUnitId=$adUnitId")

        var settled = false
        val timeoutRunnable = Runnable {
            if (!settled) {
                settled = true
                Log.w(TAG, "⏱️ [Rewarded:Runtime] Load timed out after ${LOAD_TIMEOUT_MS}ms — invoking fallback failure callback")
                onLoading(false)
                onAdFailed()
                onDismissed()
            }
        }
        mainHandler.postDelayed(timeoutRunnable, LOAD_TIMEOUT_MS)

        CoroutineScope(Dispatchers.Main).launch {
            val sdkReady = AdsInitializer.awaitReady(activity)
            if (settled) return@launch
            if (!sdkReady) {
                Log.w(TAG, "⚠️ [Rewarded:Runtime] MobileAds not initialized — invoking fallback failure callback")
                mainHandler.post {
                    if (settled) return@post
                    settled = true
                    mainHandler.removeCallbacks(timeoutRunnable)
                    onLoading(false)
                    onAdFailed()
                    onDismissed()
                }
                return@launch
            }
            val request = AdRequest.Builder(adUnitId).build()
            try {
                RewardedAd.load(
                    request,
                    object : AdLoadCallback<RewardedAd> {
                        override fun onAdLoaded(ad: RewardedAd) {
                            Log.d(TAG, "✅ [Rewarded:Runtime] Loaded successfully")
                            mainHandler.post {
                                if (settled) {
                                    preloadedAd = ad
                                    return@post
                                }
                                settled = true
                                mainHandler.removeCallbacks(timeoutRunnable)
                                onLoading(false)
                                showLoadedAd(activity, ad, onRewardEarned, onAdFailed, onDismissed)
                            }
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            Log.e(TAG, "❌ [Rewarded:Runtime] Failed to load: code=${error.code}, message='${error.message}'")
                            mainHandler.post {
                                if (settled) return@post
                                settled = true
                                mainHandler.removeCallbacks(timeoutRunnable)
                                onLoading(false)
                                onAdFailed()
                                onDismissed()
                            }
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "❌ [Rewarded:Runtime] Exception calling RewardedAd.load: ${e.message}", e)
                mainHandler.post {
                    if (settled) return@post
                    settled = true
                    mainHandler.removeCallbacks(timeoutRunnable)
                    onLoading(false)
                    onAdFailed()
                    onDismissed()
                }
            }
        }
    }

    private fun showLoadedAd(
        activity: Activity,
        ad: RewardedAd,
        onRewardEarned: () -> Unit,
        onAdFailed: () -> Unit,
        onDismissed: () -> Unit
    ) {
        if (isShowing || activity.isFinishing || activity.isDestroyed) {
            onAdFailed()
            onDismissed()
            return
        }

        isShowing = true
        var earnedReward = false
        AdActivityGuard.beginShowingAd()

        ad.adEventCallback = object : RewardedAdEventCallback {
            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "🎉 [Rewarded] Fullscreen content displayed")
            }

            override fun onAdDismissedFullScreenContent() {
                Log.d(TAG, "👋 [Rewarded] Ad dismissed. earnedReward=$earnedReward")
                isShowing = false
                AdActivityGuard.endShowingAd()
                mainHandler.post {
                    if (earnedReward) {
                        onRewardEarned()
                    }
                    onDismissed()
                    preload()
                }
            }

            override fun onAdFailedToShowFullScreenContent(error: FullScreenContentError) {
                Log.e(TAG, "❌ [Rewarded] Failed to show: code=${error.code}, message='${error.message}'")
                isShowing = false
                AdActivityGuard.endShowingAd()
                mainHandler.post {
                    onAdFailed()
                    onDismissed()
                    preload()
                }
            }

            override fun onAdClicked() {
                Log.d(TAG, "👆 [Rewarded] Ad clicked")
            }

            override fun onAdImpression() {
                Log.d(TAG, "👁️ [Rewarded] Impression recorded")
            }

            override fun onAdPaid(value: com.google.android.libraries.ads.mobile.sdk.common.AdValue) {
                Log.d(TAG, "💰 [Rewarded] Ad paid: ${value.valueMicros} ${value.currencyCode}")
            }
        }

        ad.show(activity) { rewardItem ->
            Log.d(TAG, "🎁 [Rewarded] User earned reward: ${rewardItem.amount} ${rewardItem.type}")
            earnedReward = true
        }
    }
}

