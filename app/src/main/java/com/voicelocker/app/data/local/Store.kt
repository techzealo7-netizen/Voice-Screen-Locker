package com.voicelocker.app.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.voicelocker.app.data.model.Note
import com.voicelocker.app.util.hashSecret
import com.voicelocker.app.util.normalize
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent, Compose-observable store. Secrets are kept only as salted SHA-256 hashes.
 */
object Store {
    private lateinit var p: SharedPreferences
    private var rev by mutableIntStateOf(0)

    fun init(c: Context) {
        if (!::p.isInitialized) p = c.applicationContext.getSharedPreferences("vsl", Context.MODE_PRIVATE)
    }

    private fun <T> r(f: () -> T): T {
        @Suppress("UNUSED_VARIABLE")
        val x = rev
        return f()
    }

    private fun put(k: String, v: Any?) {
        p.edit().apply {
            when (v) {
                is Boolean -> putBoolean(k, v)
                is Int -> putInt(k, v)
                is Long -> putLong(k, v)
                is String -> putString(k, v)
                null -> remove(k)
            }
        }.apply()
        rev++
    }

    var isPremiumUser: Boolean
        get() = r { p.getBoolean("is_premium_user", false) }
        set(v) = put("is_premium_user", v)

    var lastResumeAdTime: Long
        get() = r { p.getLong("last_resume_ad", 0L) }
        set(v) = put("last_resume_ad", v)

    var sessionCount: Int
        get() = r { p.getInt("app_session_count_total", 0) }
        set(v) = put("app_session_count_total", v)

    var lastInterSession: Int
        get() = r { p.getInt("last_inter_session", 0) }
        set(v) = put("last_inter_session", v)

    var counterClicks: Int
        get() = r { p.getInt("counter_clicks", 0) }
        set(v) = put("counter_clicks", v)

    var lastCounterAdTime: Long
        get() = r { p.getLong("last_counter_ad_time", 0L) }
        set(v) = put("last_counter_ad_time", v)

    var backpressClicks: Int
        get() = r { p.getInt("backpress_clicks", 0) }
        set(v) = put("backpress_clicks", v)

    var lastBackpressAdTime: Long
        get() = r { p.getLong("last_backpress_ad_time", 0L) }
        set(v) = put("last_backpress_ad_time", v)

    var notificationPermissionAsked: Boolean
        get() = r { p.getBoolean("notif_perm_asked", false) }
        set(v) = put("notif_perm_asked", v)

    var hasUsedFeature: Boolean
        get() = if (::p.isInitialized) r { p.getBoolean("has_used_feature", false) } else false
        set(v) {
            if (::p.isInitialized) put("has_used_feature", v)
        }

    var lastInAppReviewTime: Long
        get() = if (::p.isInitialized) r { p.getLong("last_in_app_review_time", 0L) } else 0L
        set(v) {
            if (::p.isInitialized) put("last_in_app_review_time", v)
        }

    var micPermissionRequestCount: Int
        get() = r { p.getInt("mic_perm_req_count", 0) }
        set(v) = put("mic_perm_req_count", v)

    var phonePermissionRequestCount: Int
        get() = r { p.getInt("phone_perm_req_count", 0) }
        set(v) = put("phone_perm_req_count", v)

    var onboarded: Boolean
        get() = r { p.getBoolean("ob", false) }
        set(v) = put("ob", v)

    var screenLocked: Boolean
        get() = if (::p.isInitialized) r { p.getBoolean("screen_locked", false) } else false
        set(v) {
            if (::p.isInitialized) put("screen_locked", v)
        }

    var voiceEnabled: Boolean
        get() = r { p.getBoolean("ve", false) }
        set(v) = put("ve", v)

    var fingerprintEnabled: Boolean
        get() = r { p.getBoolean("fp", false) }
        set(v) = put("fp", v)

    var systemLockOff: Boolean
        get() = r { p.getBoolean("sys", false) }
        set(v) = put("sys", v)

    var language: String
        get() = r { p.getString("lang", "English")!! }
        set(v) = put("lang", v)

    var themeIndex: Int
        get() = r { p.getInt("theme", 0) }
        set(v) = put("theme", v)

    @Volatile
    private var oneTimeUnlockedThemeIndex: Int? = null

    fun unlockTheme(index: Int, durationHours: Int) {
        if (oneTimeUnlockedThemeIndex == index) {
            oneTimeUnlockedThemeIndex = null
        }
        val expiry = System.currentTimeMillis() + (durationHours.toLong() * 3600L * 1000L)
        put("theme_unlock_$index", expiry)
    }

    fun grantOneTimeThemeUnlock(index: Int) {
        oneTimeUnlockedThemeIndex = index
    }

    fun hasOneTimeThemeUnlock(index: Int): Boolean = oneTimeUnlockedThemeIndex == index

    fun canApplyTheme(index: Int, isPremium: Boolean = false): Boolean {
        return isThemeUnlocked(index, isPremium) || hasOneTimeThemeUnlock(index)
    }

    fun consumeOneTimeThemeUnlock(index: Int) {
        if (oneTimeUnlockedThemeIndex == index) {
            oneTimeUnlockedThemeIndex = null
        }
    }

    fun clearOneTimeThemeUnlock() {
        oneTimeUnlockedThemeIndex = null
    }

    fun isThemeUnlocked(index: Int, isPremium: Boolean = false): Boolean = r {
        if (isPremium) return@r true
        if (index < 3) return@r true // First three themes are always free
        val expiry = p.getLong("theme_unlock_$index", 0L)
        expiry > System.currentTimeMillis()
    }

    fun getThemeRemainingHours(index: Int): Int = r {
        val expiry = p.getLong("theme_unlock_$index", 0L)
        val remainingMs = expiry - System.currentTimeMillis()
        if (remainingMs <= 0) 0 else ((remainingMs / (3600L * 1000L)) + 1).toInt()
    }

    /** 0 = follow system, 1 = light, 2 = dark */
    var themeMode: Int
        get() = r { p.getInt("mode", 0) }
        set(v) = put("mode", v)

    var preferredLock: String
        get() = r { p.getString("pref_lock", "voice") ?: "voice" }
        set(v) = put("pref_lock", v)

    val hasVoice get() = r { p.contains("vh") }
    fun setVoicePhrase(t: String) {
        put("vh", hashSecret(normalize(t)))
        preferredLock = "voice"
    }
    fun checkVoice(t: String) = normalize(t).isNotEmpty() && p.getString("vh", null) == hashSecret(normalize(t))
    fun removeVoice() {
        put("vh", null)
        voiceEnabled = false
    }

    val hasPin get() = r { p.contains("ph") }
    fun setPin(s: String) {
        put("ph", hashSecret("pin:$s"))
        preferredLock = "pin"
    }
    fun checkPin(s: String) = p.getString("ph", null) == hashSecret("pin:$s")
    fun removePin() {
        put("ph", null)
    }

    val hasPattern get() = r { p.contains("pt") }
    fun setPattern(l: List<Int>) {
        put("pt", hashSecret("pat:${l.joinToString("-")}"))
        preferredLock = "pattern"
    }
    fun checkPattern(l: List<Int>) = p.getString("pt", null) == hashSecret("pat:${l.joinToString("-")}")
    fun removePattern() {
        put("pt", null)
    }

    fun removeFingerprint() {
        fingerprintEnabled = false
    }

    val hasSecurity get() = r { p.contains("sq") }
    val securityQuestion get() = r { p.getString("sq", null) }
    fun setSecurity(q: String, a: String) {
        put("sq", q)
        put("sa", hashSecret(normalize(a)))
    }
    fun checkAnswer(a: String) = p.getString("sa", null) == hashSecret(normalize(a))

    /** The lock screen is shown when at least one lock method and the mandatory security question are configured. */
    val lockEnabled get() = r { hasSecurity && ((voiceEnabled && hasVoice) || hasPin || hasPattern || fingerprintEnabled) }

    val notes: List<Note>
        get() = r {
            val raw = p.getString("notes", null) ?: return@r emptyList()
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Note(
                    o.getString("id"),
                    o.getString("title"),
                    o.getString("text"),
                    o.optString("summary").ifEmpty { null },
                    o.getLong("created")
                )
            }
        }

    fun saveNotes(l: List<Note>) = put(
        "notes",
        JSONArray(l.map {
            JSONObject()
                .put("id", it.id)
                .put("title", it.title)
                .put("text", it.text)
                .put("summary", it.summary ?: "")
                .put("created", it.created)
        }).toString()
    )
}

