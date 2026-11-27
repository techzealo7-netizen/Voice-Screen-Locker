package com.voicelocker.ads

import android.content.Context
import android.content.res.Configuration
import com.voicelocker.app.data.local.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ThemeManager {
    private val _isDarkMode = MutableStateFlow(false)
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    fun isDark(context: Context? = null): Boolean {
        return try {
            when (Store.themeMode) {
                1 -> false
                2 -> true
                else -> {
                    if (context != null) {
                        val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                        nightMode == Configuration.UI_MODE_NIGHT_YES
                    } else {
                        _isDarkMode.value
                    }
                }
            }
        } catch (e: Exception) {
            _isDarkMode.value
        }
    }

    fun setDarkMode(dark: Boolean) {
        _isDarkMode.value = dark
    }
}

