package com.voicelocker.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.voicelocker.ads.AppOpenLifecycleTracker
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.service.LockService
import com.voicelocker.app.ui.navigation.AppRoot
import com.voicelocker.app.ui.theme.VoiceLockTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            AppOpenLifecycleTracker.onMainActivityCreated()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        (application as? App)?.ensureInteractiveSdksInitialized()
        setContent {
            VoiceLockTheme {
                AppRoot()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Store.init(this)
        if (Store.lockEnabled) {
            LockService.sync(this)
        }
        if (Store.lockEnabled && LockService.isLocked) {
            LockService.startLock(this, screenOn = true)
        }
    }
}
