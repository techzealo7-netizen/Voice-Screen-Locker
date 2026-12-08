package com.voicelocker.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.voicelocker.ads.AdManager
import com.voicelocker.ads.AdsInitializer
import com.voicelocker.ads.AppOpenLifecycleTracker
import com.voicelocker.ads.AppSessionManager
import com.voicelocker.ads.ConsentManager
import com.voicelocker.ads.RemoteConfigManager
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.fcm.AppForegroundTracker
import com.voicelocker.app.fcm.MessagingService
import com.voicelocker.app.ota.OtaManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application(), Application.ActivityLifecycleCallbacks {

    private val interactiveSdksStarted = AtomicBoolean(false)
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        AppSessionManager.init(this)
        registerActivityLifecycleCallbacks(this)
    }

    /**
     * Initializes interactive SDKs (Ads, Billing, Remote Config, OTA sync, FCM)
     * when MainActivity opens, offloading disk I/O, WorkManager, and JSON parsing
     * onto Dispatchers.IO so the main thread never stalls or contends on coarse locks.
     */
    fun ensureInteractiveSdksInitialized() {
        if (!interactiveSdksStarted.compareAndSet(false, true)) return

        val appCtx = applicationContext
        AdManager.init(appCtx)
        com.voicelocker.ads.BillingManager.getInstance(appCtx)

        if (ConsentManager.canRequestAds(appCtx)) {
            Log.d("ADSMANAGER", "[app] Consent already available -> initializing MobileAds on startup")
            AdsInitializer.initializeIfNeeded(appCtx)
        } else {
            Log.d("ADSMANAGER", "[app] Consent not yet available -> MobileAds will initialize after consent flow in Splash")
        }

        appScope.launch {
            OtaManager.init(appCtx)
            RemoteConfigManager.init(appCtx)
            initFCM()
        }
    }

    override fun onActivityStarted(activity: Activity) {
        AppOpenLifecycleTracker.onActivityStarted()
    }

    override fun onActivityResumed(activity: Activity) {
        AppOpenLifecycleTracker.onActivityResumed(activity)
    }

    override fun onActivityStopped(activity: Activity) {
        AppOpenLifecycleTracker.onActivityStopped()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
    private fun initFCM() {
        try {
            MessagingService.createNotificationChannel(this)
            Log.d("FCM", "Current Token: Initializing...")
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                try {
                    if (task.isSuccessful) {
                        val token = task.result
                        Log.d("FCM", "Current Token: $token")
                    } else {
                        Log.w("FCM", "Fetching FCM registration token failed: ${task.exception?.message}")
                    }
                } catch (e: Exception) {
                    Log.e("FCM", "Error retrieving token result: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e("FCM", "Error initializing FCM: ${e.message}")
        }
    }
}

