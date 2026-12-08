package com.voicelocker.ads

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.voicelocker.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

object AdsInitializer {
    private const val TAG = "AdsInitializer"
    private const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"

    @Volatile
    private var cachedAppContext: Context? = null
    @Volatile
    private var isInitialized = false
    @Volatile
    private var isInitializing = false

    // True only once MobileAds.initialize()'s callback has actually fired (or SDK reports initialized)
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady

    private val _initInProgress = MutableStateFlow(false)

    private fun safeMobileAdsInitialized(): Boolean {
        return try {
            MobileAds.isInitialized
        } catch (_: Exception) {
            false
        }
    }

    val isSdkInitialized: Boolean
        get() = safeMobileAdsInitialized()

    fun rememberContext(context: Context) {
        cachedAppContext = context.applicationContext
    }

    fun initializeIfNeeded(context: Context) {
        val appContext = context.applicationContext
        cachedAppContext = appContext
        AdManager.init(appContext)

        synchronized(this) {
            if (isSdkInitialized) {
                isInitialized = true
                _isReady.value = true
                isInitializing = false
                _initInProgress.value = false
                return
            }
            if (isInitializing) return
            isInitializing = true
            _initInProgress.value = true
        }

        // Google Next-Gen SDK requires MobileAds.initialize to be called on a @WorkerThread
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Dynamically read the application ID from AndroidManifest metadata to guarantee 100% match
                val manifestAppId = try {
                    val appInfo = appContext.packageManager.getApplicationInfo(
                        appContext.packageName,
                        PackageManager.GET_META_DATA
                    )
                    appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
                } catch (_: Exception) {
                    null
                }

                val appId = manifestAppId?.takeIf { it.isNotBlank() } ?: TEST_APP_ID
                Log.d(TAG, "Initializing MobileAds on WorkerThread with appId: $appId (DEBUG=${BuildConfig.DEBUG})")

                MobileAds.initialize(
                    appContext,
                    InitializationConfig.Builder(appId).build()
                ) {
                    Log.d(TAG, "✅ MobileAds initialized successfully (sdkReady=${safeMobileAdsInitialized()})")
                    isInitialized = true
                    _isReady.value = true
                    isInitializing = false
                    _initInProgress.value = false
                }
            } catch (t: Throwable) {
                Log.e(TAG, "❌ MobileAds initialization failed: ${t.message}", t)
                isInitializing = false
                _initInProgress.value = false
            }
        }
    }

    /**
     * Suspends until MobileAds.initialize() actually completes or times out.
     * Returns true ONLY when MobileAds.isInitialized is genuinely true.
     */
    suspend fun awaitReady(context: Context? = null, timeoutMs: Long = 5000L): Boolean {
        val ctx = (context ?: cachedAppContext)?.applicationContext
        if (context != null) {
            cachedAppContext = context.applicationContext
        }
        if (isSdkInitialized) {
            isInitialized = true
            _isReady.value = true
            return true
        }
        if (ctx != null && !isInitializing) {
            if (ConsentManager.canRequestAds(ctx)) {
                initializeIfNeeded(ctx)
            } else {
                Log.w(TAG, "⚠️ Consent not granted yet (canRequestAds=false) — skipping auto-init in awaitReady")
                return false
            }
        }
        if (!isSdkInitialized && isInitializing) {
            withTimeoutOrNull(timeoutMs) {
                combine(_isReady, _initInProgress) { ready, inProgress ->
                    isSdkInitialized || ready || !inProgress
                }.first { it }
            }
        }
        // Next-Gen MobileAds SDK may fire the initialize callback slightly before MobileAds.isInitialized flips true.
        if (isInitialized && !isSdkInitialized) {
            withTimeoutOrNull(1000L) {
                while (!isSdkInitialized) {
                    delay(16L)
                }
            }
        }
        val ready = isSdkInitialized
        if (!ready) {
            Log.w(TAG, "⚠️ awaitReady returning false: MobileAds.isInitialized=false (isInitialized=$isInitialized, isInitializing=$isInitializing, hasCtx=${ctx != null})")
        }
        return ready
    }
}
