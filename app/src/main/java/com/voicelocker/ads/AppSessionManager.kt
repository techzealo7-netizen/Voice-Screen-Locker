package com.voicelocker.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.voicelocker.app.data.local.Store

object AppSessionManager : Application.ActivityLifecycleCallbacks {
    private const val TAG = "ADSMANAGER"
    private const val SESSION_TIMEOUT_MS = 15 * 60 * 1000L // 15 mins background inactivity = new session

    private var startedActivityCount = 0
    private var backgroundTimestamp = 0L
    private var isInitialized = false

    fun init(app: Application) {
        if (!isInitialized) {
            isInitialized = true
            // Increment session count on cold start
            Store.sessionCount = Store.sessionCount + 1
            SecondStrategyManager.hasShownInterInCurrentSession = false
            CounterAdManager.resetSession()
            BackPressAdManager.reset()
            Log.d(
                TAG,
                "📱 [Session] New session started (Cold Start): sessionCount=${Store.sessionCount}, " +
                        "lastInterSession=${Store.lastInterSession}, targetSessionCount=${RemoteConfigManager.getAppSessionCount()}, " +
                        "second_strategy=${RemoteConfigManager.isSecondStrategyEnabled()}"
            )
            app.registerActivityLifecycleCallbacks(this)
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (startedActivityCount == 0 && backgroundTimestamp > 0L) {
            val backgroundDuration = System.currentTimeMillis() - backgroundTimestamp
            if (backgroundDuration >= SESSION_TIMEOUT_MS) {
                Store.sessionCount = Store.sessionCount + 1
                SecondStrategyManager.hasShownInterInCurrentSession = false
                CounterAdManager.resetSession()
                BackPressAdManager.reset()
                Log.d(
                    TAG,
                    "📱 [Session] New session started (Resumed after ${backgroundDuration / 60000}m): " +
                            "sessionCount=${Store.sessionCount}, lastInterSession=${Store.lastInterSession}"
                )
            }
        }
        startedActivityCount++
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
        if (startedActivityCount == 0) {
            backgroundTimestamp = System.currentTimeMillis()
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}

