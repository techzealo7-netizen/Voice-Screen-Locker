package com.voicelocker.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAd
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

object SplashAdPreloader {
    private const val TAG = "SplashAdPreloader"
    private const val AD_TAG = "ADSMANAGER"

    private var loadedInterstitial: InterstitialAd? = null
    private var loadedAppOpen: AppOpenAd? = null

    @Volatile
    var isPreloading: Boolean = false
        private set

    @Volatile
    var isAdReady: Boolean = false
        private set

    @Volatile
    private var isShowing: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val preloadGeneration = AtomicInteger(0)

    fun reset() {
        preloadGeneration.incrementAndGet()
        loadedInterstitial = null
        loadedAppOpen = null
        isPreloading = false
        isAdReady = false
        isShowing = false
    }

    fun startPreload(context: Context) {
        if (BillingManager.getInstance(context).isPremiumUser()) {
            Log.d(TAG, "👑 Premium user — skipping splash ad preload")
            return
        }

        if (isPreloading || isAdReady) {
            Log.d(TAG, "🔄 Preload already in progress or ready")
            return
        }

        reset()
        val generation = preloadGeneration.get()
        isPreloading = true

        CoroutineScope(Dispatchers.Main).launch {
            val sdkReady = AdsInitializer.awaitReady(context)
            if (generation != preloadGeneration.get()) return@launch
            if (!sdkReady) {
                Log.w(TAG, "⚠️ MobileAds not initialized — aborting Splash preload")
                isPreloading = false
                isAdReady = false
                return@launch
            }

            val isInterEnabled = AdManager.isInterstitialEnabled("splash", "interstitial")
            val isAppOpenEnabled = AdManager.isAppOpenEnabled()

            Log.d(TAG, "🚀 Starting Splash preload: interEnabled=$isInterEnabled, appOpenEnabled=$isAppOpenEnabled")

            fun getFallbackAppOpenIds(): List<String> =
                AdManager.getAppOpenAdIds().ifEmpty { AdManager.getRawAppOpenAdIds("splash") }

            when {
                // Journey A / Primary: App Open is enabled (preferred on splash)
                isAppOpenEnabled -> {
                    val appOpenIds = getFallbackAppOpenIds()
                    if (appOpenIds.isNotEmpty()) {
                        preloadAppOpenWaterfall(appOpenIds, index = 0, generation = generation) { success ->
                            if (generation != preloadGeneration.get()) return@preloadAppOpenWaterfall
                            if (!success) {
                                Log.w(TAG, "⚠️ Splash primary App Open failed to load. Falling back to Interstitial...")
                                val interIds = AdManager.getRawInterstitialIds("splash", "interstitial")
                                if (interIds.isNotEmpty()) {
                                    preloadInterstitialWaterfall(interIds, index = 0, generation = generation) { interSuccess ->
                                        if (generation != preloadGeneration.get()) return@preloadInterstitialWaterfall
                                        isPreloading = false
                                        isAdReady = interSuccess
                                        Log.d(TAG, "🏁 Splash preload finished: hasAd=$isAdReady (type=${if (isAdReady) "InterFallback" else "None"})")
                                    }
                                } else {
                                    isPreloading = false
                                    isAdReady = false
                                }
                            } else {
                                isPreloading = false
                                isAdReady = true
                                Log.d(TAG, "✅ Splash primary App Open preloaded successfully")
                            }
                        }
                    } else {
                        // App Open ID was blank -> fallback to Interstitial immediately
                        val interIds = AdManager.getRawInterstitialIds("splash", "interstitial")
                        if (interIds.isNotEmpty()) {
                            preloadInterstitialWaterfall(interIds, index = 0, generation = generation) { interSuccess ->
                                if (generation != preloadGeneration.get()) return@preloadInterstitialWaterfall
                                isPreloading = false
                                isAdReady = interSuccess
                            }
                        } else {
                            isPreloading = false
                            isAdReady = false
                        }
                    }
                }

                // Journey B: Interstitial is enabled (and App Open disabled)
                isInterEnabled -> {
                    val interIds = AdManager.getInterstitialIds("splash", "interstitial").ifEmpty {
                        AdManager.getRawInterstitialIds("splash", "interstitial")
                    }
                    if (interIds.isNotEmpty()) {
                        preloadInterstitialWaterfall(interIds, index = 0, generation = generation) { success ->
                            if (generation != preloadGeneration.get()) return@preloadInterstitialWaterfall
                            if (!success) {
                                Log.w(TAG, "⚠️ Splash primary Interstitial failed to load. Falling back to App Open...")
                                val appOpenIds = getFallbackAppOpenIds()
                                if (appOpenIds.isNotEmpty()) {
                                    preloadAppOpenWaterfall(appOpenIds, index = 0, generation = generation) { appOpenSuccess ->
                                        if (generation != preloadGeneration.get()) return@preloadAppOpenWaterfall
                                        isPreloading = false
                                        isAdReady = appOpenSuccess
                                        Log.d(TAG, "🏁 Splash preload finished: hasAd=$isAdReady (type=${if (isAdReady) "AppOpenFallback" else "None"})")
                                    }
                                } else {
                                    isPreloading = false
                                    isAdReady = false
                                }
                            } else {
                                isPreloading = false
                                isAdReady = true
                                Log.d(TAG, "✅ Splash primary Interstitial preloaded successfully")
                            }
                        }
                    } else {
                        // Interstitial IDs blank -> fallback to App Open immediately
                        val appOpenIds = getFallbackAppOpenIds()
                        if (appOpenIds.isNotEmpty()) {
                            preloadAppOpenWaterfall(appOpenIds, index = 0, generation = generation) { appOpenSuccess ->
                                if (generation != preloadGeneration.get()) return@preloadAppOpenWaterfall
                                isPreloading = false
                                isAdReady = appOpenSuccess
                            }
                        } else {
                            isPreloading = false
                            isAdReady = false
                        }
                    }
                }

                else -> {
                    Log.d(TAG, "ℹ️ Neither interstitial nor app open enabled on splash")
                    isPreloading = false
                    isAdReady = false
                }
            }
        }
    }

    private fun preloadInterstitialWaterfall(
        ids: List<String>,
        index: Int,
        generation: Int = preloadGeneration.get(),
        onFinished: (Boolean) -> Unit
    ) {
        if (generation != preloadGeneration.get()) return
        val effectiveIds = AdManager.resolveInterstitialIds(ids)
        if (index >= effectiveIds.size) {
            Log.e(AD_TAG, "[splash][interstitial] All waterfall IDs exhausted, failed to load ad")
            Log.d(TAG, "❌ All splash interstitial waterfall IDs exhausted")
            mainHandler.post { onFinished(false) }
            return
        }

        val adUnitId = effectiveIds[index]
        Log.d(AD_TAG, "[splash][interstitial] Interstitial ad request sent: adUnitId=$adUnitId, index=$index")
        Log.d(TAG, "📡 [Splash:Interstitial] Request sent: adUnitId=$adUnitId, priority=$index")

        val request = AdRequest.Builder(adUnitId).build()
        try {
            InterstitialAd.load(
                request,
                object : AdLoadCallback<InterstitialAd> {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        if (generation != preloadGeneration.get()) return
                        Log.d(AD_TAG, "[splash][interstitial] Interstitial ad loaded: adUnitId=$adUnitId")
                        Log.d(TAG, "✅ [Splash:Interstitial] Ad loaded successfully: adUnitId=$adUnitId, priority=$index")
                        loadedInterstitial = ad
                        mainHandler.post { onFinished(true) }
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        if (generation != preloadGeneration.get()) return
                        Log.e(AD_TAG, "[splash][interstitial] Interstitial ad failed to load: code=${error.code}, message='${error.message}', adUnitId=$adUnitId")
                        Log.w(TAG, "❌ [Splash:Interstitial] Failed to load: adUnitId=$adUnitId, priority=$index, code=${error.code}, message='${error.message}'")
                        preloadInterstitialWaterfall(ids, index + 1, generation, onFinished)
                    }
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "❌ [Splash:Interstitial] Exception calling InterstitialAd.load: ${e.message}", e)
            mainHandler.post { onFinished(false) }
        }
    }

    private fun preloadAppOpenWaterfall(
        ids: List<String>,
        index: Int,
        generation: Int = preloadGeneration.get(),
        onFinished: (Boolean) -> Unit
    ) {
        if (generation != preloadGeneration.get()) return
        val effectiveIds = AdManager.resolveAppOpenIds(ids)
        if (index >= effectiveIds.size) {
            Log.w(TAG, "❌ All splash App Open waterfall IDs exhausted")
            mainHandler.post { onFinished(false) }
            return
        }

        val adUnitId = effectiveIds[index]
        Log.d(TAG, "📡 [Splash:AppOpen] Request sent: adUnitId=$adUnitId, priority=$index")
        val request = AdRequest.Builder(adUnitId).build()
        try {
            AppOpenAd.load(
                request,
                object : AdLoadCallback<AppOpenAd> {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        if (generation != preloadGeneration.get()) return
                        Log.d(TAG, "✅ [Splash:AppOpen] Ad loaded successfully: adUnitId=$adUnitId")
                        loadedAppOpen = ad
                        mainHandler.post { onFinished(true) }
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        if (generation != preloadGeneration.get()) return
                        Log.w(TAG, "❌ [Splash:AppOpen] Failed to load: adUnitId=$adUnitId, priority=$index, code=${error.code}, message='${error.message}'")
                        preloadAppOpenWaterfall(ids, index + 1, generation, onFinished)
                    }
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "❌ [Splash:AppOpen] Exception calling AppOpenAd.load: ${e.message}", e)
            mainHandler.post { onFinished(false) }
        }
    }

    private fun preloadAppOpen(adUnitId: String, onFinished: (Boolean) -> Unit) {
        preloadAppOpenWaterfall(listOf(adUnitId), 0, onFinished = onFinished)
    }

    fun show(
        activity: Activity,
        waitIfPreloading: Boolean = true,
        onLoading: (Boolean) -> Unit = {},
        onComplete: () -> Unit
    ) {
        val finished = AtomicBoolean(false)
        val safeComplete: () -> Unit = {
            if (finished.compareAndSet(false, true)) {
                onComplete()
            }
        }

        if (BillingManager.getInstance(activity).isPremiumUser()) {
            safeComplete()
            return
        }

        if (isShowing) {
            safeComplete()
            return
        }

        // Prefer App Open if App Open is enabled in remote config
        val preferAppOpen = AdManager.isAppOpenEnabled()

        if (preferAppOpen) {
            // Case 1: App Open ready
            if (loadedAppOpen != null) {
                val ad = loadedAppOpen!!
                loadedAppOpen = null
                showAppOpen(activity, ad, isFallback = false, onComplete = safeComplete)
                return
            }
            // Case 2: Interstitial ready as fallback
            if (loadedInterstitial != null) {
                val ad = loadedInterstitial!!
                loadedInterstitial = null
                showInterstitial(activity, ad, isFallback = true, onComplete = safeComplete)
                return
            }
        } else {
            // Case 1: Interstitial ready
            if (loadedInterstitial != null) {
                val ad = loadedInterstitial!!
                loadedInterstitial = null
                showInterstitial(activity, ad, isFallback = false, onComplete = safeComplete)
                return
            }
            // Case 2: App Open ready as fallback
            if (loadedAppOpen != null) {
                val ad = loadedAppOpen!!
                loadedAppOpen = null
                showAppOpen(activity, ad, isFallback = true, onComplete = safeComplete)
                return
            }
        }

        // Case 3: Still preloading — only wait if waitIfPreloading is explicitly true
        if (isPreloading && waitIfPreloading) {
            Log.d(TAG, "⏳ Splash ad still preloading — waiting briefly...")
            onLoading(true)

            CoroutineScope(Dispatchers.Main).launch {
                val startTime = System.currentTimeMillis()
                while (isPreloading && System.currentTimeMillis() - startTime < 2500L) {
                    delay(100L)
                }

                onLoading(false)

                if (preferAppOpen) {
                    when {
                        loadedAppOpen != null -> {
                            val ad = loadedAppOpen!!
                            loadedAppOpen = null
                            showAppOpen(activity, ad, isFallback = false, onComplete = safeComplete)
                        }
                        loadedInterstitial != null -> {
                            val ad = loadedInterstitial!!
                            loadedInterstitial = null
                            showInterstitial(activity, ad, isFallback = true, onComplete = safeComplete)
                        }
                        else -> {
                            Log.d(TAG, "⚠️ Splash ad preload timed out or failed — proceeding")
                            reset()
                            safeComplete()
                        }
                    }
                } else {
                    when {
                        loadedInterstitial != null -> {
                            val ad = loadedInterstitial!!
                            loadedInterstitial = null
                            showInterstitial(activity, ad, isFallback = false, onComplete = safeComplete)
                        }
                        loadedAppOpen != null -> {
                            val ad = loadedAppOpen!!
                            loadedAppOpen = null
                            showAppOpen(activity, ad, isFallback = true, onComplete = safeComplete)
                        }
                        else -> {
                            Log.d(TAG, "⚠️ Splash ad preload timed out or failed — proceeding")
                            reset()
                            safeComplete()
                        }
                    }
                }
            }
            return
        }

        // Case 4: No ad ready or wait not requested — proceed immediately without extra loading time
        Log.d(TAG, "ℹ️ No splash fullscreen ad ready — proceeding immediately (no extra loading time)")
        safeComplete()
    }

    private fun showInterstitial(
        activity: Activity,
        ad: InterstitialAd,
        isFallback: Boolean = false,
        onComplete: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            Log.w(TAG, "⚠️ Host activity finishing or destroyed — skipping show")
            cleanupAndFinish(onComplete)
            return
        }

        isShowing = true
        AdActivityGuard.beginShowingAd()

        ad.adEventCallback = object : InterstitialAdEventCallback {
            override fun onAdShowedFullScreenContent() {
                Log.d(AD_TAG, "[splash][interstitial] Interstitial ad show success")
                Log.d(TAG, "🎉 [Splash:Interstitial] Show success (fullscreen displayed)")
            }

            override fun onAdDismissedFullScreenContent() {
                Log.d(AD_TAG, "[splash][interstitial] Interstitial ad dismissed")
                Log.d(TAG, "👋 [Splash:Interstitial] Ad dismissed")
                cleanupAndFinish(onComplete)
            }

            override fun onAdFailedToShowFullScreenContent(error: FullScreenContentError) {
                Log.e(AD_TAG, "[splash][interstitial] Interstitial ad failed to show: code=${error.code}, message='${error.message}'")
                Log.e(TAG, "❌ [Splash:Interstitial] Failed to show: code=${error.code}, message='${error.message}'")
                if (!isFallback) {
                    Log.w(TAG, "🔄 [Splash:Interstitial] Falling back to App Open...")
                    fallbackToAppOpen(activity, onComplete)
                } else {
                    cleanupAndFinish(onComplete)
                }
            }
        }

        Log.d(AD_TAG, "[splash][interstitial] Interstitial ad show requested: activity=${activity.localClassName}")
        Log.d(TAG, "▶️ [Splash:Interstitial] Show requested: activity=${activity.localClassName}")
        try {
            ad.show(activity)
        } catch (e: Exception) {
            Log.e(TAG, "❌ [Splash:Interstitial] Exception calling ad.show: ${e.message}", e)
            if (!isFallback) {
                fallbackToAppOpen(activity, onComplete)
            } else {
                cleanupAndFinish(onComplete)
            }
        }
    }

    private fun showAppOpen(
        activity: Activity,
        ad: AppOpenAd,
        isFallback: Boolean = false,
        onComplete: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            Log.w(TAG, "⚠️ Host activity finishing or destroyed — skipping show")
            cleanupAndFinish(onComplete)
            return
        }

        isShowing = true
        AdActivityGuard.beginShowingAd()
        AppOpenAdManager.showOverlay()

        ad.adEventCallback = object : AppOpenAdEventCallback {
            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "🎉 [Splash:AppOpen] Show success (fullscreen displayed)")
            }

            override fun onAdDismissedFullScreenContent() {
                Log.d(TAG, "👋 [Splash:AppOpen] Ad dismissed")
                cleanupAndFinish(onComplete)
            }

            override fun onAdFailedToShowFullScreenContent(error: FullScreenContentError) {
                Log.e(TAG, "❌ [Splash:AppOpen] Failed to show: code=${error.code}, message='${error.message}'")
                if (!isFallback) {
                    Log.w(TAG, "🔄 [Splash:AppOpen] Falling back to Interstitial...")
                    fallbackToInterstitial(activity, onComplete)
                } else {
                    cleanupAndFinish(onComplete)
                }
            }
        }

        Log.d(TAG, "▶️ [Splash:AppOpen] Show requested: activity=${activity.localClassName}")
        try {
            ad.show(activity)
        } catch (e: Exception) {
            Log.e(TAG, "❌ [Splash:AppOpen] Exception calling ad.show: ${e.message}", e)
            if (!isFallback) {
                fallbackToInterstitial(activity, onComplete)
            } else {
                cleanupAndFinish(onComplete)
            }
        }
    }

    private fun fallbackToInterstitial(activity: Activity, onComplete: () -> Unit) {
        val inter = loadedInterstitial
        if (inter != null) {
            loadedInterstitial = null
            showInterstitial(activity, inter, isFallback = true, onComplete = onComplete)
            return
        }

        val interIds = AdManager.resolveInterstitialIds(
            AdManager.getRawInterstitialIds("splash", "interstitial"),
            activity
        )
        if (interIds.isNotEmpty() && !activity.isFinishing && !activity.isDestroyed && AdsInitializer.isSdkInitialized) {
            val adUnitId = if (AdManager.isTestMode(activity)) AdManager.TestIds.INTERSTITIAL else interIds.first()
            Log.d(AD_TAG, "[splash][interstitial] Interstitial ad request sent (fallback): adUnitId=$adUnitId")
            val request = AdRequest.Builder(adUnitId).build()
            try {
                InterstitialAd.load(
                    request,
                    object : AdLoadCallback<InterstitialAd> {
                        override fun onAdLoaded(loadedAd: InterstitialAd) {
                            Log.d(AD_TAG, "[splash][interstitial] Interstitial ad loaded (fallback): adUnitId=$adUnitId")
                            showInterstitial(activity, loadedAd, isFallback = true, onComplete = onComplete)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            Log.e(AD_TAG, "[splash][interstitial] Interstitial ad failed to load (fallback): code=${error.code}, message='${error.message}'")
                            Log.w(TAG, "❌ [Splash:InterstitialFallback] Failed to load on-demand: code=${error.code}, message='${error.message}'")
                            cleanupAndFinish(onComplete)
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "❌ [Splash:InterstitialFallback] Exception calling InterstitialAd.load: ${e.message}", e)
                cleanupAndFinish(onComplete)
            }
        } else {
            cleanupAndFinish(onComplete)
        }
    }

    private fun fallbackToAppOpen(activity: Activity, onComplete: () -> Unit) {
        val appOpen = loadedAppOpen
        if (appOpen != null) {
            loadedAppOpen = null
            showAppOpen(activity, appOpen, isFallback = true, onComplete = onComplete)
            return
        }

        val appOpenIds = AdManager.resolveAppOpenIds(
            AdManager.getAppOpenAdIds().ifEmpty { AdManager.getRawAppOpenAdIds("splash") },
            activity
        )
        if (appOpenIds.isNotEmpty() && !activity.isFinishing && !activity.isDestroyed && AdsInitializer.isSdkInitialized) {
            val generation = preloadGeneration.get()
            preloadAppOpenWaterfall(appOpenIds, index = 0, generation = generation) { success ->
                val loadedAd = loadedAppOpen
                loadedAppOpen = null
                if (success && loadedAd != null) {
                    showAppOpen(activity, loadedAd, isFallback = true, onComplete = onComplete)
                } else {
                    Log.w(TAG, "❌ [Splash:AppOpenFallback] All fallback waterfall IDs failed")
                    cleanupAndFinish(onComplete)
                }
            }
        } else {
            cleanupAndFinish(onComplete)
        }
    }

    private fun cleanupAndFinish(onComplete: () -> Unit) {
        loadedInterstitial = null
        loadedAppOpen = null
        isShowing = false
        isAdReady = false
        AdActivityGuard.endShowingAd()
        AppOpenAdManager.hideOverlay()
        mainHandler.post { onComplete() }
    }
}

