package com.voicelocker.app.fcm

import com.voicelocker.ads.AppOpenLifecycleTracker

object AppForegroundTracker {
    fun isAppInForeground(): Boolean = AppOpenLifecycleTracker.isAppInForeground()
}
