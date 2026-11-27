package com.voicelocker.app.ui.screens.lock

import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.service.LockOverlayManager
import com.voicelocker.app.service.LockService
import com.voicelocker.app.ui.theme.VoiceLockTheme
import com.voicelocker.app.util.biometricAuth
import com.voicelocker.app.util.isBiometricActive
import java.lang.ref.WeakReference

/**
 * Full-screen lock activity displayed securely over keyguard and other apps.
 * Prevents unauthorized bypassing (including Home button presses) while allowing
 * responsive touch interaction, biometric authentication, speech recognition, and pin/pattern unlock.
 */
class LockActivity : FragmentActivity() {

    private var isUnlocked = false
    @Volatile
    private var isResumedState = false
    private var lockSessionId by mutableStateOf(0)
    private var triggerBiometricPending = false
    private var lastBringToFrontTime = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        const val EXTRA_TRIGGER_BIOMETRIC = "extra_trigger_biometric"
        private var instanceRef: WeakReference<LockActivity>? = null

        fun unlockCurrentInstance() {
            instanceRef?.get()?.unlockAndFinish()
        }

        fun launchForBiometric(context: Context) {
            val intent = Intent(context, LockActivity::class.java).apply {
                putExtra(EXTRA_TRIGGER_BIOMETRIC, true)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            val options = if (Build.VERSION.SDK_INT >= 34) {
                ActivityOptions.makeBasic().apply {
                    setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                }
            } else null
            try {
                context.startActivity(intent, options?.toBundle())
            } catch (_: Exception) {}
        }
    }

    private val closeSystemDialogsReceiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_CLOSE_SYSTEM_DIALOGS && !isUnlocked && LockService.isLocked) {
                if (isScreenInteractive() && !isPhoneCalling()) {
                    LockOverlayManager.show(applicationContext)
                    if (!canDrawOverlaysCompat()) {
                        reassertLockDelayed()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instanceRef = WeakReference(this)
        disableTransitions()
        enableEdgeToEdge()
        hideSystemBars()
        Store.init(this)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        @Suppress("DEPRECATION")
        window.decorView.setOnSystemUiVisibilityChangeListener { visibility ->
            if ((visibility and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0 && !isUnlocked) {
                hideSystemBars()
            }
        }

        try {
            @Suppress("DEPRECATION")
            val filter = IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            ContextCompat.registerReceiver(this, closeSystemDialogsReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (e: Exception) {
            Log.e("LockActivity", "Error registering receiver", e)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Back navigation handled by LockScreen BackHandler or ignored on main lock hub
            }
        })

        triggerBiometricPending = intent?.getBooleanExtra(EXTRA_TRIGGER_BIOMETRIC, false) == true

        setContent {
            key(lockSessionId) {
                VoiceLockTheme {
                    LockScreen(
                        themeIndex = Store.themeIndex,
                        onUnlock = {
                            LockService.onLockUnlocked(applicationContext)
                            LockOverlayManager.hide()
                            unlockAndFinish()
                        }
                    )
                }
            }
        }
    }

    fun unlockAndFinish() {
        isUnlocked = true
        isResumedState = false
        LockService.onLockUnlocked(applicationContext)
        disableTransitions()
        finishAndRemoveTask()
    }

    private fun reassertLockDelayed() {
        reassertLock(force = true)
        LockService.startLock(applicationContext)
        mainHandler.postDelayed({
            if (!isUnlocked && isScreenInteractive() && !isPhoneCalling() && !isBiometricActive) {
                reassertLock(force = true)
                LockService.startLock(applicationContext)
            }
        }, 60L)
        mainHandler.postDelayed({
            if (!isUnlocked && isScreenInteractive() && !isPhoneCalling() && !isBiometricActive) {
                reassertLock(force = true)
            }
        }, 160L)
    }

    private fun reassertLock(force: Boolean = false) {
        if (isUnlocked || !LockService.isLocked) return
        val now = SystemClock.uptimeMillis()
        if (!force && (now - lastBringToFrontTime < 400L)) return
        lastBringToFrontTime = now

        collapseStatusBar()
        hideSystemBars()
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.moveTaskToFront(taskId, ActivityManager.MOVE_TASK_NO_USER_ACTION)
        } catch (_: Exception) {}
        try {
            val intent = Intent(this, LockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            val options = if (Build.VERSION.SDK_INT >= 34) {
                ActivityOptions.makeBasic().apply {
                    setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                }
            } else null
            startActivity(intent, options?.toBundle())
        } catch (_: Exception) {}
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        )
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        if (!isUnlocked) {
            hideSystemBars()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(LockService.NOTIF_ID_TRIGGER)
            if (triggerBiometricPending && !isBiometricActive) {
                LockOverlayManager.hide()
                if (hasWindowFocus()) {
                    consumePendingBiometric()
                }
            }
        }
    }

    private fun consumePendingBiometric() {
        if (!triggerBiometricPending || isUnlocked || isBiometricActive) return
        triggerBiometricPending = false
        mainHandler.post {
            if (!isUnlocked && !isFinishing && !isDestroyed && isResumedState) {
                launchBiometricSheet()
            } else if (!isUnlocked && LockService.isLocked && canDrawOverlaysCompat()) {
                LockOverlayManager.show(applicationContext)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        isResumedState = false
        if (!isUnlocked && LockService.isLocked && isScreenInteractive() && !isPhoneCalling() && !isBiometricActive && !triggerBiometricPending) {
            LockOverlayManager.show(applicationContext)
        }
    }

    override fun onStop() {
        super.onStop()
        isResumedState = false
        // If the screen is still interactive (ON) and lock was not unlocked, user pressed Home or minimized
        if (!isUnlocked && LockService.isLocked && isScreenInteractive() && !isPhoneCalling()) {
            LockOverlayManager.show(applicationContext)
            if (!canDrawOverlaysCompat()) {
                LockService.startLock(applicationContext)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isUnlocked = false
        triggerBiometricPending = intent.getBooleanExtra(EXTRA_TRIGGER_BIOMETRIC, false)
        lockSessionId++
        disableTransitions()
        hideSystemBars()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isUnlocked && LockService.isLocked && isScreenInteractive() && !isPhoneCalling()) {
            LockOverlayManager.show(applicationContext)
            if (!canDrawOverlaysCompat()) {
                reassertLockDelayed()
            }
        }
    }

    private fun launchBiometricSheet() {
        biometricAuth(this, "Unlock") { success ->
            if (success) {
                LockService.onLockUnlocked(applicationContext)
                LockOverlayManager.hide()
                unlockAndFinish()
            } else if (!isUnlocked && LockService.isLocked && canDrawOverlaysCompat()) {
                LockOverlayManager.show(applicationContext)
                disableTransitions()
                finish()
            }
        }
    }

    private fun canDrawOverlaysCompat(): Boolean {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            if (triggerBiometricPending && isResumedState && !isUnlocked && !isBiometricActive) {
                LockOverlayManager.hide()
                consumePendingBiometric()
            }
        }
    }

    override fun onDestroy() {
        isResumedState = false
        if (instanceRef?.get() == this) {
            instanceRef = null
        }
        try {
            unregisterReceiver(closeSystemDialogsReceiver)
        } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun isScreenInteractive(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return pm?.isInteractive ?: true
    }

    private fun isPhoneCalling(): Boolean {
        return try {
            val tm = getSystemService(TelephonyManager::class.java)
            @Suppress("DEPRECATION")
            tm?.callState != TelephonyManager.CALL_STATE_IDLE
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun collapseStatusBar() {
        try {
            val statusBarService = getSystemService("statusbar")
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val collapse = statusBarManager.getMethod("collapsePanels")
            collapse.invoke(statusBarService)
        } catch (_: Exception) {}
    }
}
