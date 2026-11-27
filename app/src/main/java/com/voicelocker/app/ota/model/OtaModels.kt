package com.voicelocker.app.ota.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Complete declarative OTA payload model.
 * Note: Only data, UI specifications, theme configurations, content, and feature parameters are included.
 * Absolutely NO executable code (dex, jar, so) is supported, conforming strictly to Google Play policy.
 */
data class OtaBundle(
    val bundleVersion: Int,
    val minAppVersion: Int,
    val maxAppVersion: Int = Int.MAX_VALUE,
    val checksum: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val uiLayouts: Map<String, ScreenLayoutConfig> = emptyMap(),
    val themes: List<DynamicThemeConfig> = emptyList(),
    val content: OtaContentConfig = OtaContentConfig(),
    val features: OtaFeaturesConfig = OtaFeaturesConfig(),
    val adsConfigJson: String? = null
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("bundle_version", bundleVersion)
        root.put("min_app_version", minAppVersion)
        root.put("max_app_version", maxAppVersion)
        root.put("checksum", checksum)
        root.put("updated_at", updatedAt)

        val layoutsObj = JSONObject()
        uiLayouts.forEach { (key, layout) ->
            layoutsObj.put(key, layout.toJson())
        }
        root.put("ui_layouts", layoutsObj)

        val themesArray = JSONArray()
        themes.forEach { themesArray.put(it.toJson()) }
        root.put("themes", themesArray)

        root.put("content", content.toJson())
        root.put("features", features.toJson())
        if (adsConfigJson != null) {
            root.put("ads_config", JSONObject(adsConfigJson))
        }

        return root.toString()
    }

    companion object {
        fun fromJson(jsonStr: String): OtaBundle {
            val root = JSONObject(jsonStr)
            val bundleVersion = root.optInt("bundle_version", 1)
            val minAppVersion = root.optInt("min_app_version", 1)
            val maxAppVersion = root.optInt("max_app_version", Int.MAX_VALUE)
            val checksum = root.optString("checksum", "")
            val updatedAt = root.optLong("updated_at", System.currentTimeMillis())

            val layoutsMap = mutableMapOf<String, ScreenLayoutConfig>()
            val layoutsObj = root.optJSONObject("ui_layouts")
            if (layoutsObj != null) {
                val keys = layoutsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val layoutObj = layoutsObj.optJSONObject(key)
                    if (layoutObj != null) {
                        layoutsMap[key] = ScreenLayoutConfig.fromJson(layoutObj)
                    }
                }
            }

            val themesList = mutableListOf<DynamicThemeConfig>()
            val themesArray = root.optJSONArray("themes")
            if (themesArray != null) {
                for (i in 0 until themesArray.length()) {
                    val themeObj = themesArray.optJSONObject(i)
                    if (themeObj != null) {
                        themesList.add(DynamicThemeConfig.fromJson(themeObj))
                    }
                }
            }

            val content = root.optJSONObject("content")?.let { OtaContentConfig.fromJson(it) }
                ?: OtaContentConfig()

            val features = root.optJSONObject("features")?.let { OtaFeaturesConfig.fromJson(it) }
                ?: OtaFeaturesConfig()

            val adsConfigJson = root.optJSONObject("ads_config")?.toString()

            return OtaBundle(
                bundleVersion = bundleVersion,
                minAppVersion = minAppVersion,
                maxAppVersion = maxAppVersion,
                checksum = checksum,
                updatedAt = updatedAt,
                uiLayouts = layoutsMap,
                themes = themesList,
                content = content,
                features = features,
                adsConfigJson = adsConfigJson
            )
        }

        fun createDefault(): OtaBundle = OtaBundle(
            bundleVersion = 1,
            minAppVersion = 1,
            maxAppVersion = Int.MAX_VALUE,
            checksum = "default_bundle",
            updatedAt = System.currentTimeMillis(),
            uiLayouts = mapOf(
                "home" to ScreenLayoutConfig(
                    sections = listOf(
                        LayoutSection(id = "header", order = 0, visible = true),
                        LayoutSection(id = "banner_top", order = 1, visible = true),
                        LayoutSection(id = "voice_mic_card", order = 2, visible = true),
                        LayoutSection(id = "native_center", order = 3, visible = true),
                        LayoutSection(id = "lock_tiles", order = 4, visible = true),
                        LayoutSection(id = "themes_row", order = 5, visible = true),
                        LayoutSection(id = "native_bottom", order = 6, visible = true)
                    )
                ),
                "lock" to ScreenLayoutConfig(
                    sections = listOf(
                        LayoutSection(id = "top_bar", order = 0, visible = true),
                        LayoutSection(id = "clock", order = 1, visible = true),
                        LayoutSection(id = "center_action", order = 2, visible = true),
                        LayoutSection(id = "shortcuts_bar", order = 3, visible = true),
                        LayoutSection(id = "forgot_password", order = 4, visible = true)
                    )
                )
            ),
            themes = emptyList(),
            content = OtaContentConfig(
                noticeBanner = null,
                strings = mapOf(
                    "home_title" to "Voice Lock Screen",
                    "lock_subtitle_voice" to "Private Voice Diary, Only yours",
                    "lock_subtitle_options" to "Choose an unlock option below",
                    "other_unlock_options" to "Other unlock options"
                )
            ),
            features = OtaFeaturesConfig(
                enableBiometrics = true,
                enablePattern = true,
                enablePin = true,
                enableVoice = true,
                autoListenVoiceOnWake = true
            )
        )
    }
}

/**
 * Server-Driven UI layout configuration for an individual screen.
 */
data class ScreenLayoutConfig(
    val sections: List<LayoutSection> = emptyList(),
    val properties: Map<String, String> = emptyMap()
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        val sectionsArray = JSONArray()
        sections.forEach { sectionsArray.put(it.toJson()) }
        obj.put("sections", sectionsArray)

        val propsObj = JSONObject()
        properties.forEach { (k, v) -> propsObj.put(k, v) }
        obj.put("properties", propsObj)
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): ScreenLayoutConfig {
            val sectionsList = mutableListOf<LayoutSection>()
            val sectionsArray = obj.optJSONArray("sections")
            if (sectionsArray != null) {
                for (i in 0 until sectionsArray.length()) {
                    val secObj = sectionsArray.optJSONObject(i)
                    if (secObj != null) {
                        sectionsList.add(LayoutSection.fromJson(secObj))
                    }
                }
            }

            val props = mutableMapOf<String, String>()
            val propsObj = obj.optJSONObject("properties")
            if (propsObj != null) {
                val keys = propsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    props[key] = propsObj.optString(key, "")
                }
            }

            return ScreenLayoutConfig(
                sections = sectionsList.sortedBy { it.order },
                properties = props
            )
        }
    }
}

/**
 * Server-Driven UI section component.
 */
data class LayoutSection(
    val id: String,
    val order: Int,
    val visible: Boolean = true,
    val title: String? = null,
    val subtitle: String? = null,
    val actionUrl: String? = null,
    val customData: Map<String, String> = emptyMap()
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("id", id)
        obj.put("order", order)
        obj.put("visible", visible)
        if (title != null) obj.put("title", title)
        if (subtitle != null) obj.put("subtitle", subtitle)
        if (actionUrl != null) obj.put("action_url", actionUrl)

        val dataObj = JSONObject()
        customData.forEach { (k, v) -> dataObj.put(k, v) }
        obj.put("custom_data", dataObj)
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): LayoutSection {
            val customData = mutableMapOf<String, String>()
            val dataObj = obj.optJSONObject("custom_data")
            if (dataObj != null) {
                val keys = dataObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    customData[key] = dataObj.optString(key, "")
                }
            }

            return LayoutSection(
                id = obj.optString("id", ""),
                order = obj.optInt("order", 0),
                visible = obj.optBoolean("visible", true),
                title = if (obj.has("title")) obj.optString("title") else null,
                subtitle = if (obj.has("subtitle")) obj.optString("subtitle") else null,
                actionUrl = if (obj.has("action_url")) obj.optString("action_url") else null,
                customData = customData
            )
        }
    }
}

/**
 * Declarative theme definition that can be added or modified dynamically over-the-air.
 */
data class DynamicThemeConfig(
    val id: String,
    val name: String,
    val c1: Long,
    val c2: Long,
    val wallpaperUrl: String? = null,
    val localAssetPath: String? = null,
    val isPremium: Boolean = false,
    val isUnlockedByDefault: Boolean = false
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("id", id)
        obj.put("name", name)
        obj.put("c1", c1)
        obj.put("c2", c2)
        if (wallpaperUrl != null) obj.put("wallpaper_url", wallpaperUrl)
        if (localAssetPath != null) obj.put("local_asset_path", localAssetPath)
        obj.put("is_premium", isPremium)
        obj.put("is_unlocked_by_default", isUnlockedByDefault)
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): DynamicThemeConfig {
            return DynamicThemeConfig(
                id = obj.optString("id", ""),
                name = obj.optString("name", "Custom Theme"),
                c1 = obj.optLong("c1", 0xFF0D023BL),
                c2 = obj.optLong("c2", 0xFF0072FFL),
                wallpaperUrl = if (obj.has("wallpaper_url")) obj.optString("wallpaper_url") else null,
                localAssetPath = if (obj.has("local_asset_path")) obj.optString("local_asset_path") else null,
                isPremium = obj.optBoolean("is_premium", false),
                isUnlockedByDefault = obj.optBoolean("is_unlocked_by_default", false)
            )
        }
    }
}

data class OtaContentConfig(
    val noticeBanner: NoticeBannerConfig? = null,
    val strings: Map<String, String> = emptyMap()
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        if (noticeBanner != null) {
            obj.put("notice_banner", noticeBanner.toJson())
        }
        val stringsObj = JSONObject()
        strings.forEach { (k, v) -> stringsObj.put(k, v) }
        obj.put("strings", stringsObj)
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): OtaContentConfig {
            val banner = obj.optJSONObject("notice_banner")?.let { NoticeBannerConfig.fromJson(it) }
            val stringsMap = mutableMapOf<String, String>()
            val stringsObj = obj.optJSONObject("strings")
            if (stringsObj != null) {
                val keys = stringsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    stringsMap[key] = stringsObj.optString(key, "")
                }
            }
            return OtaContentConfig(noticeBanner = banner, strings = stringsMap)
        }
    }
}

data class NoticeBannerConfig(
    val enabled: Boolean = true,
    val title: String = "",
    val message: String = "",
    val badge: String? = null,
    val actionRoute: String? = null,
    val actionUrl: String? = null,
    val bgGradientStart: Long = 0xFF1E3A8AL,
    val bgGradientEnd: Long = 0xFF3B82F6L
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("enabled", enabled)
        obj.put("title", title)
        obj.put("message", message)
        if (badge != null) obj.put("badge", badge)
        if (actionRoute != null) obj.put("action_route", actionRoute)
        if (actionUrl != null) obj.put("action_url", actionUrl)
        obj.put("bg_gradient_start", bgGradientStart)
        obj.put("bg_gradient_end", bgGradientEnd)
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): NoticeBannerConfig {
            return NoticeBannerConfig(
                enabled = obj.optBoolean("enabled", true),
                title = obj.optString("title", ""),
                message = obj.optString("message", ""),
                badge = if (obj.has("badge")) obj.optString("badge") else null,
                actionRoute = if (obj.has("action_route")) obj.optString("action_route") else null,
                actionUrl = if (obj.has("action_url")) obj.optString("action_url") else null,
                bgGradientStart = obj.optLong("bg_gradient_start", 0xFF1E3A8AL),
                bgGradientEnd = obj.optLong("bg_gradient_end", 0xFF3B82F6L)
            )
        }
    }
}

data class OtaFeaturesConfig(
    val enableBiometrics: Boolean = true,
    val enablePattern: Boolean = true,
    val enablePin: Boolean = true,
    val enableVoice: Boolean = true,
    val autoListenVoiceOnWake: Boolean = true,
    val extraToggles: Map<String, Boolean> = emptyMap()
) {
    fun toJson(): JSONObject {
        val obj = JSONObject()
        obj.put("enable_biometrics", enableBiometrics)
        obj.put("enable_pattern", enablePattern)
        obj.put("enable_pin", enablePin)
        obj.put("enable_voice", enableVoice)
        obj.put("auto_listen_voice_on_wake", autoListenVoiceOnWake)

        val togglesObj = JSONObject()
        extraToggles.forEach { (k, v) -> togglesObj.put(k, v) }
        obj.put("extra_toggles", togglesObj)
        return obj
    }

    companion object {
        fun fromJson(obj: JSONObject): OtaFeaturesConfig {
            val toggles = mutableMapOf<String, Boolean>()
            val togglesObj = obj.optJSONObject("extra_toggles")
            if (togglesObj != null) {
                val keys = togglesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    toggles[key] = togglesObj.optBoolean(key, false)
                }
            }

            return OtaFeaturesConfig(
                enableBiometrics = obj.optBoolean("enable_biometrics", true),
                enablePattern = obj.optBoolean("enable_pattern", true),
                enablePin = obj.optBoolean("enable_pin", true),
                enableVoice = obj.optBoolean("enable_voice", true),
                autoListenVoiceOnWake = obj.optBoolean("auto_listen_voice_on_wake", true),
                extraToggles = toggles
            )
        }
    }
}
