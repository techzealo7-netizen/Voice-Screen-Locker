package com.voicelocker.app.ui.screens.themes

import android.app.Activity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavHostController
import com.voicelocker.app.ui.navigation.navigateSafely
import com.voicelocker.ads.AppAdaptiveBannerTop
import com.voicelocker.ads.AppNativeAdView
import com.voicelocker.ads.BillingManager
import com.voicelocker.ads.CounterAdManager
import com.voicelocker.ads.RemoteConfigManager
import com.voicelocker.ads.RewardedAdManager
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.data.model.lockThemes
import com.voicelocker.app.ui.components.Page
import com.voicelocker.app.ui.components.ThemeGrid
import com.voicelocker.app.ui.components.ThemeUnlockDialog

@Composable
fun ThemesScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val isPremium = BillingManager.getInstance(ctx).isPremiumUser()
    var unlockDialogThemeIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        android.util.Log.d(
            "ADSMANAGER",
            "[theme_screen] Themes Screen opened. Native top enabled=${com.voicelocker.ads.AdManager.isNativeEnabled("theme_screen")}, template=1, fallback=small adaptive banner on top"
        )
        RewardedAdManager.preload()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (unlockDialogThemeIndex == null && !com.voicelocker.ads.AdActivityGuard.isAdActiveOrJustDismissed()) {
            Store.clearOneTimeThemeUnlock()
        }
        if (!RewardedAdManager.hasPreloadedAd()) {
            RewardedAdManager.preload()
        }
    }

    Page(
        title = "Themes",
        onBack = { nav.popBackStack() },
        adScreenKey = "theme_screen",
        nativeAdOnTop = true,
        fallbackInlineBanner = false
    ) {
        ThemeGrid(com.voicelocker.app.ota.OtaManager.getAllThemes().indices.toList()) { it ->
            CounterAdManager.onAction(
                activity = ctx as? Activity,
                screenKey = "theme_screen",
                adKey = "interstitial"
            ) {
                if (Store.isThemeUnlocked(it, isPremium)) {
                    nav.navigateSafely("themePreview/$it")
                } else {
                    unlockDialogThemeIndex = it
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        unlockDialogThemeIndex?.let { themeIdx ->
            ThemeUnlockDialog(
                themeIndex = themeIdx,
                onDismiss = { unlockDialogThemeIndex = null },
                onUnlocked = {
                    Store.themeIndex = themeIdx
                    nav.navigateSafely("themePreview/$themeIdx")
                },
                onFallbackUnlockOnce = {
                    nav.navigateSafely("themePreview/$themeIdx")
                },
                onBuyPremium = {
                    nav.navigateSafely("premium")
                }
            )
        }
    }
}


