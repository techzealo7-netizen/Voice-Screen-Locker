package com.voicelocker.app.ota

import android.content.Context
import android.util.Log
import androidx.work.*
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import com.voicelocker.ads.RemoteConfigManager
import com.voicelocker.app.BuildConfig
import com.voicelocker.app.data.model.LockTheme
import com.voicelocker.app.data.model.lockThemes
import com.voicelocker.app.ota.cache.OtaCacheManager
import com.voicelocker.app.ota.model.OtaBundle
import com.voicelocker.app.ota.security.OtaValidator
import com.voicelocker.app.ota.security.ValidationResult
import com.voicelocker.app.ota.worker.OtaSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Central orchestrator for the Silent OTA Update System.
 * Thread-safe, observable via StateFlow for real-time Jetpack Compose UI updates.
 */
object OtaManager {

    private const val TAG = "OTA_MANAGER"
    const val REMOTE_CONFIG_OTA_KEY = "ota_bundle_json"
    const val REMOTE_CONFIG_OTA_VERSION_KEY = "ota_bundle_version"

    private lateinit var cacheManager: OtaCacheManager
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _otaBundle = MutableStateFlow<OtaBundle>(OtaBundle.createDefault())
    val otaBundle: StateFlow<OtaBundle> = _otaBundle.asStateFlow()

    @Volatile
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            val appContext = context.applicationContext
            cacheManager = OtaCacheManager(appContext)

            // 1. Immediately load local cached bundle for zero-latency offline start
            val cached = cacheManager.loadActiveBundle()
            if (cached != null) {
                val validation = OtaValidator.validateBundle(
                    cached.toJson(),
                    cached,
                    BuildConfig.VERSION_CODE
                )
                if (validation is ValidationResult.Valid) {
                    _otaBundle.value = cached
                    Log.d(TAG, "Loaded active OTA bundle v${cached.bundleVersion}")
                } else {
                    Log.w(TAG, "Cached bundle invalid ($validation), rolling back")
                    _otaBundle.value = cacheManager.performRollback()
                }
            } else {
                Log.d(TAG, "No cached OTA bundle found. Using bundled default v${_otaBundle.value.bundleVersion}")
            }

            // 2. Schedule WorkManager for background periodic silent updates
            schedulePeriodicSync(appContext)

            // 3. Opportunistically check on app startup in background
            scope.launch {
                checkForUpdatesInternal(appContext)
            }

            isInitialized = true
        }
    }

    /**
     * Applies a newly received OTA payload string safely.
     * Validates version compatibility, integrity, and Google Play policy.
     */
    suspend fun applyUpdate(rawJson: String, source: String = "remote"): Boolean = withContext(Dispatchers.IO) {
        try {
            if (rawJson.isBlank()) {
                Log.w(TAG, "Empty OTA payload from $source")
                return@withContext false
            }

            val bundle = OtaBundle.fromJson(rawJson)
            val currentVersion = _otaBundle.value.bundleVersion

            // Ignore older or same bundle versions unless forced
            if (bundle.bundleVersion < currentVersion) {
                Log.d(TAG, "Skipping older OTA bundle v${bundle.bundleVersion} (current v$currentVersion)")
                return@withContext false
            }

            // Validate against security, integrity, and app version
            val validation = OtaValidator.validateBundle(rawJson, bundle, BuildConfig.VERSION_CODE)
            if (validation !is ValidationResult.Valid) {
                Log.w(TAG, "OTA payload validation failed ($validation)")
                return@withContext false
            }

            // Download any remote wallpaper assets
            val updatedThemes = bundle.themes.map { theme ->
                if (!theme.wallpaperUrl.isNullOrBlank()) {
                    val filename = "theme_${theme.id}_${theme.wallpaperUrl.hashCode()}.webp"
                    val file = cacheManager.downloadAsset(theme.wallpaperUrl, filename)
                    if (file != null) {
                        theme.copy(localAssetPath = file.absolutePath)
                    } else {
                        theme
                    }
                } else {
                    theme
                }
            }
            val finalBundle = bundle.copy(themes = updatedThemes)

            // Persist as active (automatically rotating previous active to rollback)
            val saved = cacheManager.saveActiveBundle(finalBundle.toJson())
            if (!saved) {
                Log.e(TAG, "Failed saving bundle to disk cache")
                return@withContext false
            }

            // Update observable StateFlow: UI composables observing this will reactively refresh!
            _otaBundle.value = finalBundle
            Log.d(TAG, "🎉 Successfully applied Silent OTA update v${finalBundle.bundleVersion} from $source")

            // Propagate ad updates to RemoteConfigManager if present
            if (!finalBundle.adsConfigJson.isNullOrBlank()) {
                syncAdsConfig(finalBundle.adsConfigJson)
            }

            true
        } catch (e: Exception) {
            Log.e(TAG, "Error applying OTA bundle from $source", e)
            false
        }
    }

    /**
     * Reverts to the last known good bundle in case of runtime failure.
     */
    fun rollback() {
        if (!::cacheManager.isInitialized) return
        val rollbackBundle = cacheManager.performRollback()
        _otaBundle.value = rollbackBundle
        Log.w(TAG, "Rolled back to bundle v${rollbackBundle.bundleVersion}")
    }

    /**
     * Internal update check using Firebase Remote Config.
     */
    suspend fun checkForUpdatesInternal(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val remoteConfig = Firebase.remoteConfig
            val activated = com.google.android.gms.tasks.Tasks.await(remoteConfig.fetchAndActivate())
            Log.d(TAG, "Firebase Remote Config fetchAndActivate: $activated")

            val candidateKeys = listOf(REMOTE_CONFIG_OTA_KEY, "ota_bundle", "ota_config", "silent_ota", "ota_update")
            var otaJson = ""
            for (key in candidateKeys) {
                val str = remoteConfig.getString(key)
                if (str.isNotBlank() && str != "{}") {
                    otaJson = str
                    Log.d(TAG, "Found OTA configuration under Remote Config key '$key'")
                    break
                }
            }

            if (otaJson.isNotBlank()) {
                return@withContext applyUpdate(otaJson, source = "remote_config")
            }
            false
        } catch (e: Exception) {
            Log.d(TAG, "Silent OTA check skipped: ${e.message}")
            false
        }
    }

    /**
     * Combines static compile-time themes with dynamically received remote themes.
     */
    fun getAllThemes(): List<LockTheme> {
        val current = _otaBundle.value
        if (current.themes.isEmpty()) return lockThemes

        val remoteThemes = current.themes.map { dt ->
            LockTheme(
                name = dt.name,
                c1 = dt.c1,
                c2 = dt.c2
            )
        }
        return lockThemes + remoteThemes
    }

    fun getCachedThemeAsset(wallpaperUrl: String?): File? {
        if (wallpaperUrl.isNullOrBlank() || !::cacheManager.isInitialized) return null
        val filename = "theme_${wallpaperUrl.hashCode()}.webp"
        return cacheManager.getAssetFile(filename)
    }

    fun getString(key: String, fallback: String): String {
        return _otaBundle.value.content.strings[key] ?: fallback
    }

    private fun syncAdsConfig(adsJson: String) {
        try {
            RemoteConfigManager.parseConfig(adsJson)
            Log.d(TAG, "Synchronized AdMob configuration with OTA bundle")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sync AdMob config from OTA", e)
        }
    }

    /**
     * Schedules WorkManager periodic sync to check for updates silently in the background.
     */
    fun schedulePeriodicSync(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val syncRequest = PeriodicWorkRequestBuilder<OtaSyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "SilentOtaSyncWork",
                ExistingPeriodicWorkPolicy.KEEP,
                syncRequest
            )
            Log.d(TAG, "Scheduled background Silent OTA WorkManager task")
        } catch (e: Exception) {
            Log.e(TAG, "Failed scheduling WorkManager task", e)
        }
    }

    /**
     * Triggers an immediate silent background sync.
     */
    fun triggerImmediateSync(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val oneTimeRequest = OneTimeWorkRequestBuilder<OtaSyncWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "ImmediateOtaSyncWork",
                ExistingWorkPolicy.REPLACE,
                oneTimeRequest
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed triggering immediate sync", e)
        }
    }
}
