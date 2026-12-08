package com.voicelocker.ads

import android.app.Activity
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

object AppOpenLifecycleTracker {

    private const val TAG = "ADSMANAGER"
    private const val SAFETY_TIMEOUT_MS = 8000L

    private var startedActivityCount = 0
    private var isFirstLaunch = true
    private var isHandlingResume = false

    // ✅ Stays false for the ENTIRE first-launch journey (splash/onboarding/
    // premium/etc). Nothing in that chain — including its own ads — can
    // trigger a resume ad until this is explicitly flipped on.
    @Volatile
    private var isJourneyReady = false

    private val _isAdLoading = MutableStateFlow(false)
    val isAdLoading: StateFlow<Boolean> = _isAdLoading
    val showWelcomeBack: StateFlow<Boolean> get() = _isAdLoading

    private val scope = CoroutineScope(Dispatchers.Main)

    @Volatile
    var isSplashScreenActive: Boolean = true

    @Volatile
    var currentScreenRoute: String? = "splash"

    /**
     * Resets splash/journey tracking when MainActivity launches fresh (even if the
     * Application process stayed alive via LockService), so app_open_resume never
     * fires on the Splash screen.
     */
    fun onMainActivityCreated() {
        isSplashScreenActive = true
        isJourneyReady = false
        currentScreenRoute = "splash"
        if (isHandlingResume) {
            isHandlingResume = false
        }
        _isAdLoading.value = false
    }

    /** Call once, from your home/main screen's first composition. */
    fun markJourneyReady() {
        isSplashScreenActive = false
        isFirstLaunch = false
        if (!isJourneyReady) {
            isJourneyReady = true
            Log.d(TAG, "✅ [app_open_resume] Journey reached main — resume ads now enabled")
        }
    }

    /** Silently preloads an App Open Resume ad so returning to the app shows it immediately. */
    fun preloadResumeAd(context: android.content.Context) {
        val appCtx = context.applicationContext
        if (BillingManager.getInstance(appCtx).isPremiumUser()) return
        if (!AdManager.isAppOpenResumeEnabled()) return
        if (AppOpenAdManager.isAdAvailable()) return
        val resumeIds = AdManager.getAppOpenResumeAdIds().ifEmpty {
            listOfNotNull(AdManager.getAppOpenResumeAdId())
        }
        if (resumeIds.isEmpty()) return
        AppOpenAdManager.loadAdWaterfall(
            context = appCtx,
            adUnitIds = resumeIds,
            onLoaded = {
                AppOpenAdManager.cancelPendingShow()
                Log.d(TAG, "✅ [app_open_resume] Preloaded resume ad ready for instant show")
            }
        )
    }

    fun onActivityStarted() {
        startedActivityCount++
    }

    fun onActivityStopped() {
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
    }

    val isAppForeground: Boolean get() = startedActivityCount > 0
    fun isAppInForeground(): Boolean = startedActivityCount > 0

    fun onActivityResumed(activity: Activity) {
        val activityName = activity.javaClass.name
        // 1. Ignore if resumed activity is full screen AdActivity (AdMob fullscreen)
        if (activityName.contains("AdActivity", ignoreCase = true)) {
            Log.d(TAG, "🎯 [app_open_resume] Full screen AdActivity ($activityName) resumed — skipping resume ad")
            return
        }

        // 2. Ignore if lock activity
        if (activity.javaClass.simpleName == "LockActivity") {
            Log.d(TAG, "🔒 [app_open_resume] LockActivity resumed — skipping resume ad")
            return
        }

        // 3. NEVER show if splash screen is currently active
        if (isSplashScreenActive || currentScreenRoute == "splash") {
            Log.d(TAG, "🚫 [app_open_resume] SplashScreen is active — skipping resume ad")
            return
        }

        // 4. Ignore resumes caused by ANY full screen ad showing or just closed (interstitial, rewarded, app open)
        if (AdActivityGuard.isAdActiveOrJustDismissed() || AdActivityGuard.consumeIfShowingAd()) {
            Log.d(TAG, "🎯 [app_open_resume] Resume caused by full screen ad — skipping resume ad")
            return
        }

        if (isFirstLaunch) {
            isFirstLaunch = false
            Log.d(TAG, "🚀 [app_open_resume] Cold launch — Splash owns App Open, skipping")
            return
        }

        // 5. Whole first-launch journey (splash → onboarding → premium → main)
        // is off-limits until markJourneyReady() has been called once
        if (!isJourneyReady) {
            Log.d(TAG, "⏳ [app_open_resume] Journey not yet complete — skipping resume ad")
            return
        }
        if (isHandlingResume) return
        if (startedActivityCount != 1) return

        maybeShowResumeAd(activity)
    }

    private fun maybeShowResumeAd(activity: Activity) {
        if (!AppOpenAdManager.shouldShowOnResume()) {
            Log.d(TAG, "🔇 [app_open_resume] Suppressed (e.g. locale/permission/settings-triggered resume)")
            return
        }
        if (BillingManager.getInstance(activity).isPremiumUser()) {
            Log.d(TAG, "👑 [app_open_resume] Premium user — skipping resume ad")
            return
        }
        if (!AdManager.isAppOpenResumeEnabled()) {
            Log.d(TAG, "⚠️ [app_open_resume] Disabled in Remote Config — skipping")
            return
        }

        val cooldownHours = RemoteConfigManager.getAppOpenResumeCooldownHours().coerceAtLeast(0)
        val cooldownMs = cooldownHours.toLong() * 60L * 60L * 1000L
        val elapsed = System.currentTimeMillis() - com.voicelocker.app.data.local.Store.lastResumeAdTime
        if (cooldownMs > 0L && com.voicelocker.app.data.local.Store.lastResumeAdTime > 0L && elapsed < cooldownMs) {
            val remainingMins = (cooldownMs - elapsed) / 60000L
            val remH = remainingMins / 60
            val remM = remainingMins % 60
            Log.d(TAG, "⏳ [app_open_resume] In cooldown: ${remH}h ${remM}m remaining (cooldown=${cooldownHours}h) -> skipping resume ad")
            return
        }

        val resumeIds = AdManager.getAppOpenResumeAdIds().ifEmpty {
            listOfNotNull(AdManager.getAppOpenResumeAdId())
        }
        if (resumeIds.isEmpty()) {
            Log.d(TAG, "⚠️ [app_open_resume] No valid resume ad ID — skipping")
            return
        }

        val alreadyLoaded = AppOpenAdManager.isAdAvailable()
        Log.d(TAG, "🔄 [app_open_resume] Returning from background -> ${if (alreadyLoaded) "showing preloaded ad immediately" else "loading ad"} (${resumeIds.size} IDs, cooldown=${cooldownHours}h)")
        isHandlingResume = true
        if (!alreadyLoaded) {
            _isAdLoading.value = true
        }

        var responded = false

        AppOpenAdManager.loadAdWaterfall(
            context = activity,
            adUnitIds = resumeIds,
            onLoaded = {
                responded = true
                Log.d(TAG, "✅ [app_open_resume] Ad loaded successfully -> presenting ad")

                AppOpenAdManager.showAdIfAvailable(
                    activity = activity,
                    onShow = {
                        Log.d(TAG, "🎉 [app_open_resume] Ad displayed on screen -> dismissing loader")
                        _isAdLoading.value = false
                    },
                    onComplete = {
                        com.voicelocker.app.data.local.Store.lastResumeAdTime = System.currentTimeMillis()
                        Log.d(TAG, "👋 [app_open_resume] Ad dismissed -> Cooldown=${cooldownHours}h")
                        _isAdLoading.value = false
                        isHandlingResume = false
                        if (cooldownHours == 0) {
                            preloadResumeAd(activity.applicationContext)
                        }
                    }
                )
            },
            onFailed = {
                responded = true
                Log.d(TAG, "❌ [app_open_resume] Ad failed to load -> dismissing loader")
                _isAdLoading.value = false
                isHandlingResume = false
            }
        )

        scope.launch {
            delay(SAFETY_TIMEOUT_MS)
            if (!responded) {
                Log.d(TAG, "⏰ [app_open_resume] Load timed out after ${SAFETY_TIMEOUT_MS}ms -> force dismissing loader")
                _isAdLoading.value = false
                isHandlingResume = false
            }
        }
    }
}