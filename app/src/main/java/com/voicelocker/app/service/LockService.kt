package com.voicelocker.app.service

import android.app.ActivityOptions
import android.app.ForegroundServiceStartNotAllowedException
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.ui.screens.lock.LockActivity

/**
 * Foreground service that ensures the lock screen (either via [LockOverlayManager]
 * or full-screen [LockActivity]) is reliably displayed whenever the phone is locked
 * or unlocked, on all attempts.
 */
class LockService : Service() {

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            Store.init(c)
            if (!Store.lockEnabled) return
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isLocked = true
                    Store.screenLocked = true
                    lastUnlock = 0L
                    LockOverlayManager.onScreenOff()
                    startLock(c, screenOn = false)
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (isLocked || Store.screenLocked || (System.currentTimeMillis() - lastUnlock >= 1000L)) {
                        isLocked = true
                        Store.screenLocked = true
                        startLock(c, screenOn = true)
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    if (isLocked || Store.screenLocked) {
                        isLocked = true
                        Store.screenLocked = true
                        startLock(c, screenOn = true)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        isLocked = Store.lockEnabled && Store.screenLocked
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(rx, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(rx, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this)
        if (!Store.lockEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannels(this)

        val lockIntent = Intent(this, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        val n = NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Voice lock is active")
            .setContentText("Your screen is protected")
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIF_ID_SERVICE, n, fgsType)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= 31 && e is ForegroundServiceStartNotAllowedException) {
                Log.w("LockService", "startForeground not allowed in background (intent=$intent)", e)
                // If started via startForegroundService (non-null intent), stopping avoids
                // ForegroundServiceDidNotStartInTimeException; for null START_STICKY restarts,
                // keep the receiver-backed service alive while permitted.
                if (intent != null) {
                    stopSelf()
                }
            } else {
                Log.e("LockService", "Failed to promote LockService to foreground", e)
                if (intent != null) {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        LockOverlayManager.hide()
        runCatching { unregisterReceiver(rx) }
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_SERVICE = "lock_service_channel"
        const val CHANNEL_FULLSCREEN = "lock_fullscreen_channel"
        const val NOTIF_ID_SERVICE = 1
        const val NOTIF_ID_TRIGGER = 2

        @Volatile
        var lastUnlock = 0L

        @Volatile
        private var channelsCreated = false

        private val _isLockedFlow = MutableStateFlow(Store.screenLocked)
        val isLockedFlow: StateFlow<Boolean> = _isLockedFlow.asStateFlow()

        var isLocked: Boolean
            get() = _isLockedFlow.value
            set(value) {
                _isLockedFlow.value = value
            }

        fun onLockUnlocked(c: Context? = null) {
            isLocked = false
            c?.let { Store.init(it) }
            Store.screenLocked = false
            lastUnlock = System.currentTimeMillis()
            LockOverlayManager.hide()
            c?.let { ctx ->
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIF_ID_TRIGGER)
            }
        }

        fun createNotificationChannels(c: Context) {
            if (channelsCreated) return
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = c.getSystemService(NotificationManager::class.java) ?: return
                // Channel 1: Foreground Service persistent notification (low importance, silent)
                val serviceChannel = NotificationChannel(
                    CHANNEL_SERVICE,
                    "Screen Lock Service",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps voice screen lock active in background"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(serviceChannel)

                // Channel 2: High importance full-screen intent trigger channel
                val fullscreenChannel = NotificationChannel(
                    CHANNEL_FULLSCREEN,
                    "Screen Lock Trigger",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Displays the lock screen when device wakes"
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(fullscreenChannel)
                channelsCreated = true
            } else {
                channelsCreated = true
            }
        }

        fun startLock(c: Context, screenOn: Boolean = true) {
            Store.init(c)
            if (!Store.lockEnabled) return
            if (!isLocked && !Store.screenLocked && (System.currentTimeMillis() - lastUnlock < 1000L)) return

            val km = c.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val keyguardLocked = km?.isKeyguardLocked == true
            val canOverlay = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)

            // When screen just turned OFF, do not acquire a WakeLock or launch LockActivity;
            // pre-attach the overlay shield in PAUSED state so CPU/Compose can sleep immediately.
            if (!screenOn) {
                if (canOverlay && !keyguardLocked && !com.voicelocker.app.util.isBiometricActive) {
                    LockOverlayManager.show(c, resetMode = true, resume = false)
                }
                return
            }

            // 1. Brief WakeLock only while waking & attaching UI when needed
            val wl = if (!LockOverlayManager.isShowing) {
                try {
                    val pm = c.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voicelocker:lock_wake")?.apply {
                        acquire(1500L)
                    }
                } catch (_: Exception) {
                    null
                }
            } else null

            try {
                // 2. Attach un-bypassable WindowManager overlay shield whenever overlay permission is granted
                //    and the system keyguard is not currently covering the screen.
                if (canOverlay && !keyguardLocked && !com.voicelocker.app.util.isBiometricActive) {
                    LockOverlayManager.onScreenWake(c)
                }

                // 3. Launch LockActivity (needed above system keyguard when keyguardLocked == true,
                //    and keeps top-app mic capability behind the overlay on Android 14/15 when awake).
                try {
                    val intent = Intent(c, LockActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                        )
                    }

                    val options = if (Build.VERSION.SDK_INT >= 34) {
                        ActivityOptions.makeBasic().apply {
                            setPendingIntentBackgroundActivityStartMode(
                                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                            )
                        }
                    } else null

                    if (canOverlay && !keyguardLocked && LockOverlayManager.isShowing) {
                        // Overlay is already visibly protecting the screen; cancel banner & silently raise backing activity if allowed
                        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        nm?.cancel(NOTIF_ID_TRIGGER)
                        try {
                            c.startActivity(intent, options?.toBundle())
                        } catch (_: Exception) {}
                        return
                    }

                    createNotificationChannels(c)

                    val pi = PendingIntent.getActivity(
                        c,
                        1001,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
                    )

                    // Post high-priority full-screen intent notification
                    val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    val triggerNotif = NotificationCompat.Builder(c, CHANNEL_FULLSCREEN)
                        .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                        .setContentTitle("Screen Locked")
                        .setContentText("Tap to unlock")
                        .setPriority(NotificationCompat.PRIORITY_MAX)
                        .setCategory(NotificationCompat.CATEGORY_ALARM)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setFullScreenIntent(pi, true)
                        .setAutoCancel(true)
                        .setOngoing(false)
                        .build()
                    nm?.notify(NOTIF_ID_TRIGGER, triggerNotif)

                    try {
                        c.startActivity(intent, options?.toBundle())
                    } catch (_: Exception) {
                        try {
                            pi.send(c, 0, null, null, null, null, options?.toBundle())
                        } catch (_: Exception) {}
                    }
                } catch (e: Exception) {
                    android.util.Log.e("LockService", "Failed to start LockActivity", e)
                }
            } finally {
                try {
                    if (wl?.isHeld == true) wl.release()
                } catch (_: Exception) {}
            }
        }

        fun reopenIfLocked(c: Context) {
            if (!Store.lockEnabled) return
            if (!isLocked && !Store.screenLocked && (System.currentTimeMillis() - lastUnlock < 1000L)) return
            startLock(c, screenOn = true)
        }

        fun sync(c: Context) {
            Store.init(c)
            val i = Intent(c, LockService::class.java)
            if (Store.lockEnabled) {
                isLocked = Store.screenLocked
                try {
                    ContextCompat.startForegroundService(c, i)
                } catch (e: Exception) {
                    if (Build.VERSION.SDK_INT >= 31 && e is ForegroundServiceStartNotAllowedException) {
                        Log.w("LockService", "Background startForegroundService blocked; falling back safely", e)
                    } else {
                        Log.w("LockService", "startForegroundService failed: ${e.message}")
                    }
                }
            } else {
                isLocked = false
                Store.screenLocked = false
                c.stopService(i)
                LockOverlayManager.hide()
            }
        }
    }
}
