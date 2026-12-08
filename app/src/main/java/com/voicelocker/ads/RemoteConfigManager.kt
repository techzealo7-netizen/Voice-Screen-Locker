package com.voicelocker.ads

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import com.voicelocker.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.coroutines.resume

data class AdUnitIds(val list: List<String> = emptyList()) {
    fun toWaterfallList(): List<String> = list
}

data class AdUnitConfig(
    val isEnabled: Boolean,
    val id: String? = null,
    val ids: AdUnitIds = AdUnitIds(),
    val nativeTemplate: Int = 1
)

object RemoteConfigManager {
    private const val TAG = "ADSMANAGER"
    const val KEY_ADS_CONFIG = "ads_config"

    val DEFAULT_ADS_CONFIG_JSON = """
    {
      "all_ads": true,
      "second_strategy": false,
      "app_session_count": 0,
      "screens": {
        "splash": {
          "splash_loader_sec": 6,
          "continue_button_enabled": false,
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 3,
              "id": "ca-app-pub-1598295239024402/7284676103"
            },
            "inline_banner": {
              "enabled": true,
              "id": "ca-app-pub-1598295239024402/9232503391"
            },
            "app_open": {
              "enabled": false,
              "high_id": "",
              "medium_id": "",
              "low_id": ""
            },
            "interstitial": {
              "enabled": true,
              "high_id": "ca-app-pub-1598295239024402/4746142676",
              "medium_id": "ca-app-pub-1598295239024402/8406186082",
              "low_id": ""
            }
          }
        },
        "start_flow_paywall_screen": {
          "screen_enabled": true,
          "cross_visible": false,
          "cross_icon_position_right": false,
          "continue_button_text": "Continue for Free"
        },
        "in_app_screen": {
          "ads": {
            "interstitial": {
              "enabled": false,
              "ids": ""
            }
          }
        },
        "language_screen": {
          "ads": {
            "interstitial": {
              "enabled": true,
              "high_id": "ca-app-pub-1598295239024402/5676080963",
              "medium_id": "ca-app-pub-1598295239024402/4362999297",
              "low_id": ""
            },
            "native": {
              "enabled": true,
              "native_template": 3,
              "id": "ca-app-pub-1598295239024402/7117475942"
            },
            "inline_banner": {
              "enabled": true,
              "id": "ca-app-pub-1598295239024402/6434628860"
            }
          }
        },
        "onboarding_screen": {
          "ads": {
            "interstitial": {
              "enabled": false,
              "high_id": "ca-app-pub-1598295239024402/4985815820",
              "medium_id": "ca-app-pub-1598295239024402/3122390613",
              "low_id": ""
            },
            "native": {
              "enabled": true,
              "native_template": 3,
              "id": "ca-app-pub-1598295239024402/7855842540"
            },
            "inline_banner": {
              "enabled": true,
              "id": "ca-app-pub-1598295239024402/4461850453"
            }
          }
        },
        "home_screen": {
          "enabled": false,
          "ads": {
            "native": {
              "native_centre_enabled": true,
              "native_bottom_enabled": false,
              "native_template": 3,
              "id": "ca-app-pub-1598295239024402/2547675542"
            },
            "adaptive_banner": {
              "enabled": true,
              "id": "ca-app-pub-1598295239024402/4266409335"
            },
            "inter_pin_lock": {
              "enabled": true,
              "high_id": "ca-app-pub-1598295239024402/8729940512",
              "medium_id": "ca-app-pub-1598295239024402/9907290814",
              "low_id": ""
            },
            "inter_fingerprint_lock": {
              "enabled": true,
              "high_id": "ca-app-pub-1598295239024402/5532610730",
              "medium_id": "ca-app-pub-1598295239024402/8649728667",
              "low_id": ""
            },
            "inter_pattern_lock": {
              "enabled": false,
              "high_id": "ca-app-pub-1598295239024402/1593365727",
              "medium_id": "ca-app-pub-1598295239024402/8944020940",
              "low_id": ""
            },
            "inter_see_more": {
              "enabled": false,
              "high_id": "ca-app-pub-1598295239024402/4463392440",
              "medium_id": "",
              "low_id": ""
            },
            "interstitial_nth_click": {
              "enabled": false,
              "ids": {
                "high_id": "",
                "medium_id": "",
                "low_id": ""
              },
              "click_threshold": 3
            }
          }
        },
        "voice_lock_screen": {
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "voice_record_screen": {
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "set_pin_lock_screen": {
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "finger_print_screen": {
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "set_pattern_lock_screen": {
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "theme_screen": {
          "ads": {
            "inter_apply": {
              "enabled": true,
              "high_id": "",
              "medium_id": "",
              "low_id": ""
            },
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "voice_note_screen": {
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "settings_screen": {
          "ads": {
            "native": {
              "enabled": true,
              "native_template": 1,
              "id": ""
            },
            "adaptive_banner_top": {
              "enabled": false,
              "id": ""
            }
          }
        },
        "app_open_resume": {
          "enabled": true,
          "cooldown_hours": 4,
          "high_id": "",
          "medium_id": "",
          "low_id": ""
        },
        "rewarded": {
          "enabled": true,
          "reward_time": 4,
          "id": ""
        },
        "backpress": {
          "back_inter_interval_sec": 24,
          "back_clicks": 3,
          "inter": {
            "enabled": true,
            "ids": {
              "high": "",
              "medium": "",
              "low": ""
            }
          }
        },
        "counter": {
          "clicks_count": 4,
          "time_interval_second": 6
        }
      }
    }
    """.trimIndent()

    private val _configVersion = MutableStateFlow(0)
    val configVersion: StateFlow<Int> = _configVersion.asStateFlow()

    private val _isFetched = MutableStateFlow(false)
    val isFetched: StateFlow<Boolean> = _isFetched.asStateFlow()

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val configLock = Any()

    @Volatile
    private var currentConfigJson: JSONObject = JSONObject(DEFAULT_ADS_CONFIG_JSON)

    fun init(context: Context) {
        try {
            val remoteConfig: FirebaseRemoteConfig = Firebase.remoteConfig
            val configSettings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = 0L
            }
            remoteConfig.setConfigSettingsAsync(configSettings)
            remoteConfig.setDefaultsAsync(mapOf(
                KEY_ADS_CONFIG to DEFAULT_ADS_CONFIG_JSON,
                "ads_control" to DEFAULT_ADS_CONFIG_JSON,
                "in_app_screen" to true,
                "language_screen" to true,
                "onboardings_screen" to true,
                "onboarding_screen" to true,
                "second_strategy" to false,
                "app_session_count" to 0,
                "all_ads" to false,
                "splash_loader_sec" to 6,
                "back_clicks" to 3,
                "back_inter_interval_sec" to 24L,
                "counter_clicks_count" to 4,
                "counter_time_interval_second" to 6L,
                "time_interval_second" to 6L,
                "clicks_count" to 4
            ))

            // Activate cached config and parse off the main thread
            remoteConfig.activate().addOnCompleteListener(ioExecutor) {
                loadConfigFromRemote(remoteConfig)
            }

            fetchAndActivate()
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing FirebaseRemoteConfig: ${e.message}")
        }
    }

    suspend fun awaitFetch(timeoutMs: Long = 2500L): Boolean {
        if (_isFetched.value) return true
        return withTimeoutOrNull(timeoutMs) {
            _isFetched.first { it }
        } ?: false
    }

    suspend fun fetchFreshConfig(timeoutMs: Long = 3000L): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                try {
                    val remoteConfig = Firebase.remoteConfig
                    Log.d(TAG, "[RemoteConfig] fetchFreshConfig: starting fetchAndActivate...")
                    remoteConfig.fetchAndActivate().addOnCompleteListener(ioExecutor) { task ->
                        val success = task.isSuccessful
                        Log.d(TAG, "[RemoteConfig] fetchFreshConfig: completed with success=$success")
                        if (success) {
                            loadConfigFromRemote(remoteConfig)
                        }
                        _isFetched.value = true
                        if (cont.isActive) {
                            cont.resume(success)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "[RemoteConfig] fetchFreshConfig error: ${e.message}")
                    _isFetched.value = true
                    if (cont.isActive) {
                        cont.resume(false)
                    }
                }
            }
        } ?: run {
            Log.w(TAG, "[RemoteConfig] fetchFreshConfig timed out after ${timeoutMs}ms, using cached/default values")
            false
        }
    }

    fun fetchAndActivate(onComplete: ((Boolean) -> Unit)? = null) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val remoteConfig = Firebase.remoteConfig
                remoteConfig.fetchAndActivate().addOnCompleteListener(ioExecutor) { task ->
                    if (task.isSuccessful) {
                        loadConfigFromRemote(remoteConfig)
                    }
                    _isFetched.value = true
                    onComplete?.invoke(task.isSuccessful)
                }
            } catch (e: Exception) {
                Log.e(TAG, "fetchAndActivate exception: ${e.message}")
                _isFetched.value = true
                onComplete?.invoke(false)
            }
        }
    }

    fun loadConfigFromRemote(remoteConfig: FirebaseRemoteConfig): Boolean = synchronized(configLock) {
        val candidateKeys = listOf(
            "ads_control",
            "ads_config",
            "ads_configuration",
            "ads",
            "ads_json",
            "ads_controller",
            "ad_config",
            "ad_control"
        )

        // 1. Check candidate keys from REMOTE source
        for (key in candidateKeys) {
            val valObj = remoteConfig.getValue(key)
            if (valObj.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = valObj.asString()
                if (isValidAdsJson(str)) {
                    Log.d(TAG, "[RemoteConfig] Found remote ads JSON in parameter '$key'")
                    parseConfig(str)
                    return true
                }
            }
        }

        // 2. Scan all remote parameters for JSON structure
        for ((key, valObj) in remoteConfig.all) {
            if (valObj.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = valObj.asString()
                if (isValidAdsJson(str)) {
                    Log.d(TAG, "[RemoteConfig] Found remote ads JSON in parameter '$key'")
                    parseConfig(str)
                    return true
                }
            }
        }

        // 3. Fallback: Check candidate keys even if from local default
        for (key in candidateKeys) {
            val str = remoteConfig.getString(key)
            if (isValidAdsJson(str)) {
                Log.d(TAG, "[RemoteConfig] Using ads JSON from parameter '$key'")
                parseConfig(str)
                return true
            }
        }

        Log.d(TAG, "[RemoteConfig] No valid remote JSON found in candidate keys, using default config")
        return false
    }

    private fun isValidAdsJson(str: String?): Boolean {
        if (str.isNullOrBlank()) return false
        val trimmed = str.trim()
        return (trimmed.startsWith("{") && trimmed.endsWith("}")) &&
                (trimmed.contains("\"screens\"") || trimmed.contains("\"all_ads\"") || trimmed.contains("splash_loader_sec"))
    }

    fun parseConfig(jsonStr: String) = synchronized(configLock) {
        try {
            currentConfigJson = JSONObject(jsonStr)
            _configVersion.value = _configVersion.value + 1
            val splashSec = currentConfigJson.optJSONObject("screens")
                ?.optJSONObject("splash")
                ?.optInt("splash_loader_sec", -1)
            val clicks = getCounterClicksCount()
            val interval = getCounterTimeIntervalSeconds()
            val bpEnabled = isBackpressInterEnabled()
            val bpClicks = getBackpressClicksThreshold()
            val bpInterval = getBackpressInterIntervalSec()
            Log.d(
                TAG,
                "[RemoteConfig] Parsed config successfully (version=${_configVersion.value}, splash_loader_sec=$splashSec, all_ads=$allAdsEnabled, counter: clicks=$clicks, interval=${interval}s, backpress: enabled=$bpEnabled, clicks=$bpClicks, interval=${bpInterval}s, second_strategy=${isSecondStrategyEnabled()})"
            )
        } catch (e: Exception) {
            Log.e(TAG, "[RemoteConfig] Failed to parse remote config JSON: ${e.message}")
        }
    }

    val allAdsEnabled: Boolean
        get() {
            try {
                val remoteConfig = Firebase.remoteConfig
                val topVal = remoteConfig.getValue("all_ads")
                if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                    return topVal.asBoolean()
                }
            } catch (_: Exception) {}
            return currentConfigJson.optBoolean("all_ads", true)
        }

    private fun getScreenObject(screenKey: String): JSONObject? {
        val screens = currentConfigJson.optJSONObject("screens")
        return screens?.optJSONObject(screenKey) ?: currentConfigJson.optJSONObject(screenKey)
    }

    private fun getScreenAdsObject(screenKey: String): JSONObject? {
        val screen = getScreenObject(screenKey) ?: return null
        return screen.optJSONObject("ads") ?: screen
    }

    private fun getAppOpenResumeObject(): JSONObject? {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("app_open_resume")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = topVal.asString().trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    return JSONObject(str)
                }
            }
            if (remoteConfig.all.containsKey("app_open_resume")) {
                val str = remoteConfig.getString("app_open_resume").trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    return JSONObject(str)
                }
            }
        } catch (_: Exception) {}
        return getScreenObject("app_open_resume")
    }

    fun isScreenEnabled(screenKey: String): Boolean {
        return when (screenKey) {
            "start_flow_paywall_screen" -> isStartFlowPaywallEnabled()
            "in_app_screen" -> isInAppScreenEnabled()
            "language_screen" -> isLanguageScreenEnabled()
            "onboarding_screen", "onboardings_screen" -> isOnboardingScreenEnabled()
            "app_open_resume" -> getAppOpenResumeObject()?.optBoolean("enabled", true) ?: true
            else -> {
                try {
                    val remoteConfig = Firebase.remoteConfig
                    val topVal = remoteConfig.getValue(screenKey)
                    if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                        return topVal.asBoolean()
                    }
                } catch (_: Exception) {}
                val screen = getScreenObject(screenKey) ?: return true
                screen.optBoolean("enabled", true)
            }
        }
    }

    fun isStartFlowPaywallEnabled(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("start_flow_paywall_screen")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = topVal.asString().trim()
                if (str.equals("true", ignoreCase = true) || str.equals("false", ignoreCase = true)) {
                    return str.toBoolean()
                }
                if (str.startsWith("{") && str.endsWith("}")) {
                    val obj = JSONObject(str)
                    if (obj.has("screen_enabled")) return obj.getBoolean("screen_enabled")
                    if (obj.has("enabled")) return obj.getBoolean("enabled")
                }
            }
            if (remoteConfig.all.containsKey("start_flow_paywall_screen")) {
                val str = remoteConfig.getString("start_flow_paywall_screen").trim()
                if (str.equals("true", ignoreCase = true) || str.equals("false", ignoreCase = true)) {
                    return str.toBoolean()
                }
                if (str.startsWith("{") && str.endsWith("}")) {
                    val obj = JSONObject(str)
                    if (obj.has("screen_enabled")) return obj.getBoolean("screen_enabled")
                    if (obj.has("enabled")) return obj.getBoolean("enabled")
                }
            }
        } catch (_: Exception) {}
        val screen = getScreenObject("start_flow_paywall_screen") ?: return true
        if (screen.has("screen_enabled")) return screen.optBoolean("screen_enabled", true)
        return screen.optBoolean("enabled", true)
    }

    fun isStartFlowPaywallCrossVisible(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("start_flow_paywall_screen")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = topVal.asString().trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    val obj = JSONObject(str)
                    if (obj.has("cross_visible")) return obj.getBoolean("cross_visible")
                }
            }
            if (remoteConfig.all.containsKey("cross_visible")) {
                return remoteConfig.getBoolean("cross_visible")
            }
        } catch (_: Exception) {}
        val screen = getScreenObject("start_flow_paywall_screen") ?: return false
        return screen.optBoolean("cross_visible", false)
    }

    fun isStartFlowPaywallCrossPositionRight(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("start_flow_paywall_screen")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = topVal.asString().trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    val obj = JSONObject(str)
                    if (obj.has("cross_icon_position_right")) return obj.getBoolean("cross_icon_position_right")
                }
            }
            if (remoteConfig.all.containsKey("cross_icon_position_right")) {
                return remoteConfig.getBoolean("cross_icon_position_right")
            }
        } catch (_: Exception) {}
        val screen = getScreenObject("start_flow_paywall_screen") ?: return false
        return screen.optBoolean("cross_icon_position_right", false)
    }

    fun getStartFlowPaywallContinueButtonText(): String {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("start_flow_paywall_screen")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = topVal.asString().trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    val obj = JSONObject(str)
                    if (obj.has("continue_button_text")) {
                        val txt = obj.getString("continue_button_text")
                        if (txt.isNotBlank()) return txt
                    }
                }
            }
            if (remoteConfig.all.containsKey("continue_button_text")) {
                val txt = remoteConfig.getString("continue_button_text")
                if (txt.isNotBlank()) return txt
            }
        } catch (_: Exception) {}
        val screen = getScreenObject("start_flow_paywall_screen") ?: return "Continue for Free"
        return screen.optString("continue_button_text", "Continue for Free")
    }

    fun isInAppScreenEnabled(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("in_app_screen")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val v = topVal.asBoolean()
                Log.d(TAG, "[RemoteConfig] in_app_screen resolved to $v from remote parameter")
                return v
            }
            if (remoteConfig.all.containsKey("in_app_screen")) {
                val v = remoteConfig.getBoolean("in_app_screen")
                val screen = getScreenObject("in_app_screen")
                if (screen != null) {
                    if (screen.has("screen_enabled")) return screen.optBoolean("screen_enabled", true)
                    if (screen.has("enabled")) return screen.optBoolean("enabled", true)
                }
                return v
            }
        } catch (_: Exception) {}
        val screen = getScreenObject("in_app_screen") ?: return true
        if (screen.has("screen_enabled")) return screen.optBoolean("screen_enabled", true)
        return screen.optBoolean("enabled", true)
    }

    fun isLanguageScreenEnabled(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("language_screen")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val v = topVal.asBoolean()
                Log.d(TAG, "[RemoteConfig] language_screen resolved to $v from remote parameter")
                return v
            }
            if (remoteConfig.all.containsKey("language_screen")) {
                val v = remoteConfig.getBoolean("language_screen")
                val screen = getScreenObject("language_screen")
                if (screen != null && screen.has("enabled")) {
                    return screen.optBoolean("enabled", true)
                }
                return v
            }
        } catch (_: Exception) {}
        val screen = getScreenObject("language_screen") ?: return true
        return screen.optBoolean("enabled", true)
    }

    fun isOnboardingScreenEnabled(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topValPlural = remoteConfig.getValue("onboardings_screen")
            if (topValPlural.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val v = topValPlural.asBoolean()
                Log.d(TAG, "[RemoteConfig] onboardings_screen resolved to $v from remote parameter")
                return v
            }
            val topValSingular = remoteConfig.getValue("onboarding_screen")
            if (topValSingular.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val v = topValSingular.asBoolean()
                Log.d(TAG, "[RemoteConfig] onboarding_screen resolved to $v from remote parameter")
                return v
            }
            if (remoteConfig.all.containsKey("onboardings_screen")) {
                return remoteConfig.getBoolean("onboardings_screen")
            }
            if (remoteConfig.all.containsKey("onboarding_screen")) {
                return remoteConfig.getBoolean("onboarding_screen")
            }
        } catch (_: Exception) {}
        val screen = getScreenObject("onboarding_screen")
            ?: getScreenObject("onboardings_screen")
            ?: return true
        return screen.optBoolean("enabled", true)
    }

    fun isAdEnabled(screenKey: String, adKey: String): Boolean {
        if (!allAdsEnabled) return false
        if (!isScreenEnabled(screenKey)) return false
        if (screenKey == "app_open_resume" || adKey == "app_open_resume") {
            val aor = getAppOpenResumeObject() ?: return false
            return aor.optBoolean("enabled", true)
        }
        if (screenKey == "backpress") {
            return isBackpressInterEnabled()
        }
        val ads = getScreenAdsObject(screenKey) ?: return false
        val adObj = ads.optJSONObject(adKey) ?: return false
        return adObj.optBoolean("enabled", false)
    }

    fun getAdConfig(screenKey: String, adKey: String): AdUnitConfig? {
        val ads = getScreenAdsObject(screenKey) ?: return null
        val adObj = ads.optJSONObject(adKey) ?: return null
        val enabled = allAdsEnabled && isAdEnabled(screenKey, adKey)
        val singleId = adObj.optString("id", "").takeIf { it.isNotBlank() }
        val rawIds = parseIds(adObj.opt("ids"))

        val directWaterfall = mutableListOf<String>()
        val high = adObj.optString("high_id", "").ifBlank { adObj.optString("high", "") }.trim()
        val medium = adObj.optString("medium_id", "").ifBlank { adObj.optString("medium", "") }.trim()
        val low = adObj.optString("low_id", "").ifBlank { adObj.optString("low", "") }.trim()
        if (high.isNotBlank()) directWaterfall.add(high)
        if (medium.isNotBlank()) directWaterfall.add(medium)
        if (low.isNotBlank()) directWaterfall.add(low)

        val idsList = when {
            rawIds.isNotEmpty() -> rawIds
            directWaterfall.isNotEmpty() -> directWaterfall
            !singleId.isNullOrBlank() -> listOf(singleId)
            else -> emptyList()
        }
        val finalId = singleId ?: directWaterfall.firstOrNull() ?: idsList.firstOrNull()
        val template = adObj.optInt("native_template", 1)
        return AdUnitConfig(
            isEnabled = enabled,
            id = finalId,
            ids = AdUnitIds(idsList),
            nativeTemplate = template
        )
    }

    private fun parseIds(rawIds: Any?): List<String> {
        fun splitAndTrim(s: String): List<String> =
            s.split(",").map { it.trim() }.filter { it.isNotBlank() }

        return when (rawIds) {
            is String -> splitAndTrim(rawIds)
            is JSONArray -> (0 until rawIds.length()).flatMap {
                splitAndTrim(rawIds.optString(it))
            }
            is JSONObject -> {
                val list = mutableListOf<String>()
                val high = rawIds.optString("high_id", "").ifBlank { rawIds.optString("high", "") }.trim()
                if (high.isNotBlank()) list.addAll(splitAndTrim(high))

                val medium = rawIds.optString("medium_id", "").ifBlank { rawIds.optString("medium", "") }.trim()
                if (medium.isNotBlank()) list.addAll(splitAndTrim(medium))

                val low = rawIds.optString("low_id", "").ifBlank { rawIds.optString("low", "") }.trim()
                if (low.isNotBlank()) list.addAll(splitAndTrim(low))

                val allVal = rawIds.optString("all", "").trim()
                if (allVal.isNotBlank() && !list.contains(allVal)) list.addAll(splitAndTrim(allVal))

                val keys = rawIds.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k !in listOf("high", "high_id", "medium", "medium_id", "low", "low_id", "all")) {
                        val v = rawIds.optString(k, "").trim()
                        if (v.isNotBlank() && !list.contains(v)) list.addAll(splitAndTrim(v))
                    }
                }
                list
            }
            else -> emptyList()
        }
    }

    fun getBannerAdId(screenKey: String): String? {
        val config = getAdConfig(screenKey, "inline_banner")
            ?: getAdConfig(screenKey, "adaptive_banner")
            ?: getAdConfig(screenKey, "adaptive_banner_top")
        return config?.id
    }

    fun isBannerEnabled(screenKey: String): Boolean {
        return isAdEnabled(screenKey, "inline_banner") ||
                isAdEnabled(screenKey, "adaptive_banner") ||
                isAdEnabled(screenKey, "adaptive_banner_top")
    }

    fun isAdaptiveBannerTopEnabled(screenKey: String): Boolean {
        return isAdEnabled(screenKey, "adaptive_banner_top")
    }

    fun getAdaptiveBannerTopId(screenKey: String): String? {
        return getAdConfig(screenKey, "adaptive_banner_top")?.id
    }

    fun getInterstitialIds(screenKey: String, adKey: String = "interstitial"): List<String> {
        val config = getAdConfig(screenKey, adKey) ?: return emptyList()
        return if (config.isEnabled) config.ids.toWaterfallList() else emptyList()
    }

    fun getInterstitialClickThreshold(screenKey: String = "home_screen"): Int {
        val ads = getScreenAdsObject(screenKey) ?: return 3
        val interNth = ads.optJSONObject("interstitial_nth_click") ?: return 3
        return interNth.optInt("click_threshold", 3)
    }

    fun getAppOpenAdId(): String? {
        return getAdConfig("splash", "app_open")?.id
    }

    fun getAppOpenAdIds(): List<String> {
        val config = getAdConfig("splash", "app_open") ?: return emptyList()
        return if (config.isEnabled) config.ids.toWaterfallList() else emptyList()
    }

    fun getAppOpenResumeAdId(): String? {
        val aor = getAppOpenResumeObject() ?: return null
        val direct = aor.optString("id", "").takeIf { it.isNotBlank() }
        if (direct != null) return direct
        val high = aor.optString("high_id", "").ifBlank { aor.optString("high", "") }.takeIf { it.isNotBlank() }
        if (high != null) return high
        val medium = aor.optString("medium_id", "").ifBlank { aor.optString("medium", "") }.takeIf { it.isNotBlank() }
        if (medium != null) return medium
        val low = aor.optString("low_id", "").ifBlank { aor.optString("low", "") }.takeIf { it.isNotBlank() }
        if (low != null) return low
        return null
    }

    fun getAppOpenResumeAdIds(): List<String> {
        val aor = getAppOpenResumeObject() ?: return emptyList()
        val list = mutableListOf<String>()
        val high = aor.optString("high_id", "").ifBlank { aor.optString("high", "") }.trim()
        val medium = aor.optString("medium_id", "").ifBlank { aor.optString("medium", "") }.trim()
        val low = aor.optString("low_id", "").ifBlank { aor.optString("low", "") }.trim()
        val single = aor.optString("id", "").trim()
        if (high.isNotBlank()) list.add(high)
        if (medium.isNotBlank()) list.add(medium)
        if (low.isNotBlank()) list.add(low)
        if (single.isNotBlank() && !list.contains(single)) list.add(single)
        val rawIds = parseIds(aor.opt("ids"))
        for (id in rawIds) {
            if (!list.contains(id)) list.add(id)
        }
        return list
    }

    fun getBackpressObject(): JSONObject? {
        return getScreenObject("backpress") ?: currentConfigJson.optJSONObject("backpress")
    }

    fun isBackpressInterEnabled(): Boolean {
        if (!allAdsEnabled) return false
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("backpress_inter_enabled")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                return topVal.asBoolean()
            }
        } catch (_: Exception) {}
        val bp = getBackpressObject() ?: return false
        val inter = bp.optJSONObject("inter") ?: return bp.optBoolean("enabled", false)
        return inter.optBoolean("enabled", true)
    }

    fun getBackpressClicksThreshold(): Int {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("back_clicks")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val c = topVal.asLong().toInt()
                if (c > 0) return c
            }
        } catch (_: Exception) {}
        val bp = getBackpressObject() ?: return 3
        return bp.optInt("back_clicks", 3).coerceAtLeast(1)
    }

    fun getBackpressInterIntervalSec(): Long {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("back_inter_interval_sec")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val s = topVal.asLong()
                if (s >= 0L) return s
            }
        } catch (_: Exception) {}
        val bp = getBackpressObject() ?: return 24L
        return bp.optLong("back_inter_interval_sec", 24L).coerceAtLeast(0L)
    }

    fun getBackpressInterstitialIds(): List<String> {
        val bp = getBackpressObject() ?: return emptyList()
        val inter = bp.optJSONObject("inter") ?: return emptyList()
        val rawIds = parseIds(inter.opt("ids"))
        val directWaterfall = mutableListOf<String>()
        val high = inter.optString("high_id", "").ifBlank { inter.optString("high", "") }.trim()
        val medium = inter.optString("medium_id", "").ifBlank { inter.optString("medium", "") }.trim()
        val low = inter.optString("low_id", "").ifBlank { inter.optString("low", "") }.trim()
        if (high.isNotBlank()) directWaterfall.add(high)
        if (medium.isNotBlank()) directWaterfall.add(medium)
        if (low.isNotBlank()) directWaterfall.add(low)
        val singleId = inter.optString("id", "").trim()
        if (singleId.isNotBlank()) directWaterfall.add(singleId)
        return if (rawIds.isNotEmpty()) rawIds else directWaterfall
    }

    fun getAppOpenResumeCooldownHours(): Int {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("app_open_resume_cooldown_hours")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val h = topVal.asLong().toInt()
                if (h >= 0) return h
            }
        } catch (_: Exception) {}
        val aor = getAppOpenResumeObject() ?: return 4
        return aor.optInt("cooldown_hours", 4).coerceAtLeast(0)
    }

    fun isNativeEnabled(screenKey: String): Boolean {
        return isAdEnabled(screenKey, "native")
    }

    fun getNativeAdId(screenKey: String): String? {
        return getAdConfig(screenKey, "native")?.id
    }

    fun getNativeTemplate(screenKey: String): Int {
        val config = getAdConfig(screenKey, "native")
        return config?.nativeTemplate ?: 1
    }

    fun isNativeCentreEnabled(screenKey: String = "home_screen"): Boolean {
        if (!allAdsEnabled || !isScreenEnabled(screenKey)) return false
        val ads = getScreenAdsObject(screenKey) ?: return false
        val nativeObj = ads.optJSONObject("native") ?: return false
        return nativeObj.optBoolean("native_centre_enabled", true)
    }

    fun isNativeBottomEnabled(screenKey: String = "home_screen"): Boolean {
        if (!allAdsEnabled || !isScreenEnabled(screenKey)) return false
        val ads = getScreenAdsObject(screenKey) ?: return false
        val nativeObj = ads.optJSONObject("native") ?: return false
        return nativeObj.optBoolean("native_bottom_enabled", false)
    }

    fun getSplashLoaderSec(): Int {
        try {
            val remoteConfig = Firebase.remoteConfig

            // Priority 1: Top-level parameter 'splash_loader_sec' from Firebase remote
            val topVal = remoteConfig.getValue("splash_loader_sec")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val sec = topVal.asLong().toInt()
                if (sec > 0) {
                    Log.d(TAG, "[RemoteConfig] splash_loader_sec resolved to $sec from remote top-level parameter 'splash_loader_sec'")
                    return sec
                }
            }

            // Priority 2: Inside screens.splash.splash_loader_sec in the ads JSON
            val splash = getScreenObject("splash")
            if (splash != null && splash.has("splash_loader_sec")) {
                val sec = splash.optInt("splash_loader_sec", 0)
                if (sec > 0) {
                    Log.d(TAG, "[RemoteConfig] splash_loader_sec resolved to $sec from splash JSON object")
                    return sec
                }
            }

            // Priority 3: Check if direct getLong returned a positive number
            val directLong = remoteConfig.getLong("splash_loader_sec").toInt()
            if (directLong > 0) {
                Log.d(TAG, "[RemoteConfig] splash_loader_sec resolved to $directLong from remoteConfig.getLong")
                return directLong
            }
        } catch (e: Exception) {
            Log.e(TAG, "[RemoteConfig] Error reading splash_loader_sec: ${e.message}")
        }

        Log.d(TAG, "[RemoteConfig] splash_loader_sec fallback to default 6")
        return 6
    }

    fun isSplashContinueButtonEnabled(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig

            // Priority 1: Top-level parameter 'continue_button_enabled' from Firebase remote
            val topVal = remoteConfig.getValue("continue_button_enabled")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val enabled = topVal.asBoolean()
                Log.d(TAG, "[RemoteConfig] continue_button_enabled resolved to $enabled from remote top-level parameter")
                return enabled
            }

            // Priority 2: Inside screens.splash.continue_button_enabled in the ads JSON
            val splash = getScreenObject("splash")
            if (splash != null && splash.has("continue_button_enabled")) {
                val enabled = splash.optBoolean("continue_button_enabled", false)
                Log.d(TAG, "[RemoteConfig] continue_button_enabled resolved to $enabled from splash JSON object")
                return enabled
            }
        } catch (e: Exception) {
            Log.e(TAG, "[RemoteConfig] Error reading continue_button_enabled: ${e.message}")
        }
        return false
    }

    fun getPremiumDialogCrossInterId(): String? {
        return getAdConfig("in_app_screen", "interstitial")?.id
    }

    fun getRewardedObject(): JSONObject? {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("rewarded")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = topVal.asString().trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    return JSONObject(str)
                }
            }
        } catch (_: Exception) {}

        val themeAds = getScreenAdsObject("theme_screen")
        themeAds?.optJSONObject("rewarded")?.let { return it }

        getScreenObject("theme_screen")?.optJSONObject("rewarded")?.let { return it }

        getScreenObject("rewarded")?.let { return it }

        return currentConfigJson.optJSONObject("rewarded")
    }

    fun isRewardedEnabled(): Boolean {
        if (!allAdsEnabled) return false
        val obj = getRewardedObject() ?: return true
        return obj.optBoolean("enabled", true)
    }

    fun getRewardedAdId(): String? {
        val obj = getRewardedObject() ?: return null
        val directId = obj.optString("id", "").takeIf { it.isNotBlank() }
        if (directId != null) return directId

        listOf("high_id", "medium_id", "low_id").forEach { key ->
            val candidate = obj.optString(key, "").takeIf { it.isNotBlank() }
            if (candidate != null) return candidate
        }

        val idsObj = obj.optJSONObject("ids")
        if (idsObj != null) {
            listOf("high", "medium", "low").forEach { key ->
                val candidate = idsObj.optString(key, "").takeIf { it.isNotBlank() }
                if (candidate != null) return candidate
            }
        }
        return null
    }

    fun getRewardTimeHr(): Int {
        val obj = getRewardedObject() ?: return 4
        return if (obj.has("reward_time")) obj.optInt("reward_time", 4)
        else obj.optInt("reward_time_hr", 4)
    }

    fun isSecondStrategyEnabled(): Boolean {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("second_strategy")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                return topVal.asBoolean()
            }
        } catch (_: Exception) {}
        return currentConfigJson.optBoolean("second_strategy", false)
    }

    fun getAppSessionCount(): Int {
        try {
            val remoteConfig = Firebase.remoteConfig
            val topVal = remoteConfig.getValue("app_session_count")
            if (topVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val count = topVal.asLong().toInt()
                if (count >= 0) return count
            }
        } catch (_: Exception) {}
        return currentConfigJson.optInt("app_session_count", 0).coerceAtLeast(0)
    }

    fun getCounterClicksCount(): Int {
        try {
            val remoteConfig = Firebase.remoteConfig
            val directKeys = listOf(
                "clicks_count",
                "counter_clicks_count",
                "click_count",
                "counter_click_count"
            )
            for (key in directKeys) {
                val valObj = remoteConfig.getValue(key)
                if (valObj.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                    val str = valObj.asString().trim()
                    val parsed = str.toIntOrNull() ?: try { valObj.asLong().toInt() } catch (_: Exception) { null }
                    if (parsed != null && parsed > 0) return parsed
                }
            }

            val counterVal = remoteConfig.getValue("counter")
            if (counterVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = counterVal.asString().trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    try {
                        val obj = JSONObject(str)
                        if (obj.has("clicks_count")) {
                            return obj.getInt("clicks_count").coerceAtLeast(1)
                        }
                        if (obj.has("click_count")) {
                            return obj.getInt("click_count").coerceAtLeast(1)
                        }
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}

        val counterObj = currentConfigJson.optJSONObject("counter")
            ?: getScreenObject("counter")
        if (counterObj != null) {
            if (counterObj.has("clicks_count")) {
                return counterObj.optInt("clicks_count", 4).coerceAtLeast(1)
            }
            if (counterObj.has("click_count")) {
                return counterObj.optInt("click_count", 4).coerceAtLeast(1)
            }
        }

        if (currentConfigJson.has("clicks_count")) {
            return currentConfigJson.optInt("clicks_count", 4).coerceAtLeast(1)
        }

        return 4
    }

    fun getCounterTimeIntervalSeconds(): Long {
        try {
            val remoteConfig = Firebase.remoteConfig
            val directKeys = listOf(
                "time_interval_second",
                "time_interval_seconds",
                "counter_time_interval_second",
                "counter_time_interval_seconds",
                "time_interval"
            )
            for (key in directKeys) {
                val valObj = remoteConfig.getValue(key)
                if (valObj.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                    val str = valObj.asString().trim()
                    val parsed = str.toLongOrNull() ?: try { valObj.asLong() } catch (_: Exception) { null }
                    if (parsed != null && parsed >= 0L) {
                        return parsed
                    }
                }
            }

            val counterVal = remoteConfig.getValue("counter")
            if (counterVal.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE) {
                val str = counterVal.asString().trim()
                if (str.startsWith("{") && str.endsWith("}")) {
                    try {
                        val obj = JSONObject(str)
                        if (obj.has("time_interval_second")) {
                            return obj.getLong("time_interval_second").coerceAtLeast(0L)
                        }
                        if (obj.has("time_interval_seconds")) {
                            return obj.getLong("time_interval_seconds").coerceAtLeast(0L)
                        }
                        if (obj.has("time_interval")) {
                            return obj.getLong("time_interval").coerceAtLeast(0L)
                        }
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}

        val counterObj = currentConfigJson.optJSONObject("counter")
            ?: getScreenObject("counter")
        if (counterObj != null) {
            if (counterObj.has("time_interval_second")) {
                return counterObj.optLong("time_interval_second", 6L).coerceAtLeast(0L)
            }
            if (counterObj.has("time_interval_seconds")) {
                return counterObj.optLong("time_interval_seconds", 6L).coerceAtLeast(0L)
            }
            if (counterObj.has("time_interval")) {
                return counterObj.optLong("time_interval", 6L).coerceAtLeast(0L)
            }
        }

        if (currentConfigJson.has("time_interval_second")) {
            return currentConfigJson.optLong("time_interval_second", 6L).coerceAtLeast(0L)
        }
        if (currentConfigJson.has("time_interval_seconds")) {
            return currentConfigJson.optLong("time_interval_seconds", 6L).coerceAtLeast(0L)
        }

        return 6L
    }
}

