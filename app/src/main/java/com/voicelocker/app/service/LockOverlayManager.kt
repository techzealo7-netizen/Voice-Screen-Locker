package com.voicelocker.app.service

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.voicelocker.app.R
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.ui.screens.lock.LockActivity
import com.voicelocker.app.ui.screens.lock.LockScreen
import com.voicelocker.app.ui.theme.VoiceLockTheme

/**
 * Displays a persistent TYPE_APPLICATION_OVERLAY lock screen window above the system
 * Launcher, Recents, and all other apps whenever [Settings.canDrawOverlays] is granted.
 *
 * Unlike an Activity alone, a WindowManager overlay cannot be dismissed or bypassed by the
 * device's Home button or bottom navigation swipe-up gesture on Android 10-15+.
 */
object LockOverlayManager {
    private const val TAG = "LockOverlayManager"
    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var overlayContainer: LockOverlayContainer? = null
    private var treeOwner: OverlayTreeOwner? = null
    private var sessionCounter by mutableIntStateOf(0)
    private var biometricAttemptCounter = 0

    @Volatile
    var isShowing = false
        private set

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun show(context: Context, resetMode: Boolean = false, resume: Boolean = true) {
        val appCtx = context.applicationContext
        Store.init(appCtx)
        if (!Store.lockEnabled || !LockService.isLocked) return
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(appCtx)) return
        if (isPhoneCalling(appCtx)) return

        runOnMain {
            if (!Store.lockEnabled || !LockService.isLocked) return@runOnMain
            if (isPhoneCalling(appCtx)) return@runOnMain

            val existing = overlayContainer
            if (existing != null && existing.isAttachedToWindow) {
                if (resetMode) {
                    sessionCounter++
                }
                if (resume) {
                    treeOwner?.onResume()
                } else {
                    treeOwner?.onPause()
                }
                applyImmersiveFlags(existing)
                isShowing = true
                return@runOnMain
            }

            // Clean up any stale detached instance before creating a fresh overlay
            removeInternal()

            try {
                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@runOnMain
                windowManager = wm

                val owner = OverlayTreeOwner()
                owner.onCreate()

                val themedCtx = ContextThemeWrapper(appCtx, R.style.Theme_VoiceLocker_LockScreen)
                val container = LockOverlayContainer(themedCtx, owner.onBackPressedDispatcher).apply {
                    setViewTreeLifecycleOwner(owner)
                    setViewTreeViewModelStoreOwner(owner)
                    setViewTreeSavedStateRegistryOwner(owner)
                    setViewTreeOnBackPressedDispatcherOwner(owner)
                    @Suppress("DEPRECATION")
                    setOnSystemUiVisibilityChangeListener { visibility ->
                        if ((visibility and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0 && isShowing) {
                            applyImmersiveFlags(this)
                        }
                    }
                }

                val composeView = ComposeView(themedCtx).apply {
                    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                    setViewTreeLifecycleOwner(owner)
                    setViewTreeViewModelStoreOwner(owner)
                    setViewTreeSavedStateRegistryOwner(owner)
                    setViewTreeOnBackPressedDispatcherOwner(owner)
                    setContent {
                        val currentSession = sessionCounter
                        key(currentSession) {
                            VoiceLockTheme {
                                LockScreen(
                                    themeIndex = Store.themeIndex,
                                    onUnlock = {
                                        LockService.onLockUnlocked(appCtx)
                                        hide()
                                        LockActivity.unlockCurrentInstance()
                                    },
                                    onRequestBiometric = {
                                        val attemptId = ++biometricAttemptCounter
                                        LockActivity.launchForBiometric(appCtx)
                                        // Keep the overlay visible until LockActivity actually resumes!
                                        // If OS blocks background Activity start (e.g. MIUI background pop-up policy),
                                        // the lock screen remains securely locked on screen.
                                        mainHandler.postDelayed({
                                            if (isShowing && LockService.isLocked && biometricAttemptCounter == attemptId) {
                                                android.widget.Toast.makeText(
                                                    appCtx,
                                                    "Use PIN, Pattern, or Voice — or enable background pop-up permission in Settings for Fingerprint.",
                                                    android.widget.Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }, 700L)
                                    }
                                )
                            }
                        }
                    }
                }
                container.addView(
                    composeView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )

                val type = if (Build.VERSION.SDK_INT >= 26) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                @Suppress("DEPRECATION")
                val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN or
                    WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    flags,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    screenOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    if (Build.VERSION.SDK_INT >= 28) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }

                wm.addView(container, lp)
                applyImmersiveFlags(container)
                if (resume) {
                    owner.onResume()
                } else {
                    owner.onPause()
                }

                treeOwner = owner
                overlayContainer = container
                isShowing = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to show lock overlay", e)
                removeInternal()
            }
        }
    }

    fun onScreenOff() {
        runOnMain {
            if (isShowing) {
                treeOwner?.onPause()
            }
        }
    }

    fun onScreenWake(context: Context) {
        val appCtx = context.applicationContext
        if (!Store.lockEnabled || !LockService.isLocked) return
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive == false) return
        show(appCtx, resetMode = true, resume = true)
    }

    fun hide() {
        runOnMain {
            removeInternal()
        }
    }

    private fun removeInternal() {
        try {
            overlayContainer?.let { container ->
                if (container.isAttachedToWindow) {
                    windowManager?.removeViewImmediate(container)
                } else {
                    windowManager?.removeView(container)
                }
            }
        } catch (_: Exception) {
        }
        try {
            treeOwner?.onDestroy()
        } catch (_: Exception) {
        }
        treeOwner = null
        overlayContainer = null
        isShowing = false
    }

    @Suppress("DEPRECATION")
    private fun applyImmersiveFlags(view: View) {
        view.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    private fun isPhoneCalling(context: Context): Boolean {
        return try {
            val tm = context.getSystemService(TelephonyManager::class.java)
            @Suppress("DEPRECATION")
            tm?.callState != TelephonyManager.CALL_STATE_IDLE
        } catch (_: Exception) {
            false
        }
    }

    private class LockOverlayContainer(
        context: Context,
        private val backDispatcher: OnBackPressedDispatcher
    ) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    backDispatcher.onBackPressed()
                }
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_HOME || event.keyCode == KeyEvent.KEYCODE_APP_SWITCH) {
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private class OverlayTreeOwner :
        LifecycleOwner,
        ViewModelStoreOwner,
        SavedStateRegistryOwner,
        OnBackPressedDispatcherOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()
        private val backDispatcher = OnBackPressedDispatcher {}

        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
        override val onBackPressedDispatcher: OnBackPressedDispatcher get() = backDispatcher

        fun onCreate() {
            savedStateController.performRestore(null)
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }

        fun onResume() {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }

        fun onPause() {
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                lifecycleRegistry.currentState = Lifecycle.State.STARTED
            }
        }

        fun onDestroy() {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
            store.clear()
        }
    }
}
