package com.voicelocker.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.voicelocker.ads.AdLoadingDialog
import com.voicelocker.ads.AppOpenBlackOverlay
import com.voicelocker.ads.AppOpenLifecycleTracker
import com.voicelocker.ads.BillingManager
import com.voicelocker.ads.RemoteConfigManager
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.data.model.lockThemes
import com.voicelocker.app.service.LockService
import com.voicelocker.app.ui.components.SuccessDialog
import com.voicelocker.app.ui.screens.home.MainScreen
import com.voicelocker.app.ui.screens.language.LanguageScreen
import com.voicelocker.app.ui.screens.lock.LockActivity
import com.voicelocker.app.ui.screens.lock.LockScreen
import com.voicelocker.app.ui.screens.notes.NoteDetailScreen
import com.voicelocker.app.ui.screens.notes.NoteEditorScreen
import com.voicelocker.app.ui.screens.onboarding.OnboardingScreen
import com.voicelocker.app.ui.screens.onboarding.SplashScreen
import com.voicelocker.app.ui.screens.premium.PremiumScreen
import com.voicelocker.app.ui.screens.premium.StartPaywallScreen
import com.voicelocker.app.ui.screens.security.FingerprintScreen
import com.voicelocker.app.ui.screens.security.PatternScreen
import com.voicelocker.app.ui.screens.security.PinScreen
import com.voicelocker.app.ui.screens.security.SecurityScreen
import com.voicelocker.app.ui.screens.themes.ThemePreviewScreen
import com.voicelocker.app.ui.screens.themes.ThemesScreen
import com.voicelocker.app.ui.screens.voice.PermissionsScreen
import com.voicelocker.app.ui.screens.voice.RecordScreen
import com.voicelocker.app.ui.screens.voice.VoiceIntroScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.voicelocker.app.util.toast

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val navBackStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    LaunchedEffect(currentRoute) {
        AppOpenLifecycleTracker.currentScreenRoute = currentRoute
        if (currentRoute == NavRoutes.SPLASH) {
            AppOpenLifecycleTracker.isSplashScreenActive = true
        }
    }
    LaunchedEffect(Store.lockEnabled) {
        LockService.sync(ctx)
    }

    val isServiceLocked by LockService.isLockedFlow.collectAsStateWithLifecycle()
    val isAppLocked = Store.lockEnabled && isServiceLocked

    Surface(
        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        if (isAppLocked) {
            LockScreen(
                themeIndex = Store.themeIndex,
                onUnlock = {
                    LockService.onLockUnlocked(ctx)
                    LockActivity.unlockCurrentInstance()
                }
            )
        } else {
        NavHost(nav, startDestination = NavRoutes.SPLASH) {
        composable(NavRoutes.SPLASH) {
            SplashScreen {
                if (nav.currentDestination?.route != NavRoutes.SPLASH) return@SplashScreen
                val currentEntry = nav.currentBackStackEntry
                if (currentEntry != null && !currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    return@SplashScreen
                }
                val isPremium = BillingManager.getInstance(ctx).isPremiumUser()
                val nextRoute = if (!Store.onboarded) {
                    when {
                        RemoteConfigManager.isLanguageScreenEnabled() -> NavRoutes.LANGUAGE
                        RemoteConfigManager.isOnboardingScreenEnabled() -> NavRoutes.ONBOARDING
                        !isPremium && RemoteConfigManager.isStartFlowPaywallEnabled() && RemoteConfigManager.isInAppScreenEnabled() -> NavRoutes.START_PAYWALL
                        else -> {
                            Store.onboarded = true
                            NavRoutes.MAIN
                        }
                    }
                } else {
                    if (!isPremium && RemoteConfigManager.isStartFlowPaywallEnabled() && RemoteConfigManager.isInAppScreenEnabled()) {
                        NavRoutes.START_PAYWALL
                    } else {
                        NavRoutes.MAIN
                    }
                }
                nav.navigateSafely(nextRoute, debounce = false) {
                    popUpTo(NavRoutes.SPLASH) { inclusive = true }
                }
            }
        }
        composable(NavRoutes.LANGUAGE) {
            LanguageScreen(
                onBack = null,
                onConfirm = {
                    if (nav.currentDestination?.route != NavRoutes.LANGUAGE) return@LanguageScreen
                    val isPremium = BillingManager.getInstance(ctx).isPremiumUser()
                    val nextRoute = when {
                        RemoteConfigManager.isOnboardingScreenEnabled() -> NavRoutes.ONBOARDING
                        !isPremium && RemoteConfigManager.isStartFlowPaywallEnabled() && RemoteConfigManager.isInAppScreenEnabled() -> NavRoutes.START_PAYWALL
                        else -> {
                            Store.onboarded = true
                            NavRoutes.MAIN
                        }
                    }
                    nav.navigateSafely(nextRoute, debounce = false) {
                        popUpTo(NavRoutes.LANGUAGE) { inclusive = true }
                    }
                }
            )
        }
        composable(NavRoutes.ONBOARDING) {
            OnboardingScreen {
                if (nav.currentDestination?.route != NavRoutes.ONBOARDING) return@OnboardingScreen
                val isPremium = BillingManager.getInstance(ctx).isPremiumUser()
                val nextRoute = when {
                    !isPremium && RemoteConfigManager.isStartFlowPaywallEnabled() && RemoteConfigManager.isInAppScreenEnabled() -> NavRoutes.START_PAYWALL
                    else -> {
                        Store.onboarded = true
                        NavRoutes.MAIN
                    }
                }
                nav.navigateSafely(nextRoute, debounce = false) {
                    popUpTo(NavRoutes.ONBOARDING) { inclusive = true }
                }
            }
        }
        composable(NavRoutes.START_PAYWALL) {
            StartPaywallScreen(nav) {
                if (nav.currentDestination?.route != NavRoutes.START_PAYWALL) return@StartPaywallScreen
                Store.onboarded = true
                nav.navigateSafely(NavRoutes.MAIN, debounce = false) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
        composable(NavRoutes.MAIN) {
            MainScreen(nav)
        }
        composable(NavRoutes.VOICE_INTRO) {
            VoiceIntroScreen(nav)
        }
        composable(
            route = NavRoutes.PERMS_FLOW,
            arguments = listOf(androidx.navigation.navArgument("flow") { defaultValue = "voice" })
        ) { backStackEntry ->
            val flow = backStackEntry.arguments?.getString("flow") ?: "voice"
            PermissionsScreen(nav, flow)
        }
        composable(NavRoutes.PERMS) {
            PermissionsScreen(nav, "voice")
        }
        composable(NavRoutes.RECORD) {
            RecordScreen(nav)
        }
        composable(NavRoutes.SECURITY) {
            SecurityScreen(nav, it.arguments?.getString("flow") ?: "edit")
        }
        composable(NavRoutes.PIN) {
            PinScreen(nav, it.arguments?.getString("flow") ?: "pin")
        }
        composable(NavRoutes.PATTERN) {
            PatternScreen(nav)
        }
        composable(NavRoutes.FINGERPRINT) {
            FingerprintScreen(nav)
        }
        composable(NavRoutes.THEMES) {
            ThemesScreen(nav)
        }
        composable(
            NavRoutes.THEME_PREVIEW,
            listOf(navArgument("i") { type = NavType.IntType })
        ) {
            ThemePreviewScreen(nav, it.arguments?.getInt("i") ?: 0)
        }
        composable(
            NavRoutes.LOCK_PREVIEW,
            listOf(navArgument("i") { type = NavType.IntType })
        ) { e ->
            val i = e.arguments?.getInt("i") ?: 0
            LockScreen(
                themeIndex = i,
                preview = true,
                onBack = { nav.popBackStack() },
                onApply = {
                    Store.themeIndex = i
                    Store.consumeOneTimeThemeUnlock(i)
                    com.voicelocker.app.util.InAppReviewManager.markFeatureUsed(ctx)
                    val allThemes = com.voicelocker.app.ota.OtaManager.getAllThemes()
                    val themeName = allThemes.getOrNull(i)?.name ?: "Wallpaper ${i + 1}"
                    UiBus.success = "$themeName applied successfully."
                    val popped = nav.popBackStack(NavRoutes.MAIN, false)
                    if (!popped) {
                        nav.navigate(NavRoutes.MAIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }
        composable(NavRoutes.TEST_LOCK) {
            LockScreen(
                themeIndex = Store.themeIndex,
                onBack = { nav.popBackStack() },
                onUnlock = {
                    com.voicelocker.app.util.InAppReviewManager.markFeatureUsed(ctx)
                    nav.popBackStack()
                }
            )
        }
        composable(
            NavRoutes.NOTE_EDIT,
            listOf(navArgument("id") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) {
            NoteEditorScreen(nav, it.arguments?.getString("id"))
        }
        composable(
            NavRoutes.NOTE_DETAIL,
            listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("tab") {
                    type = NavType.IntType
                    defaultValue = 0
                }
            )
        ) {
            NoteDetailScreen(
                nav = nav,
                id = it.arguments?.getString("id") ?: "",
                initialTab = it.arguments?.getInt("tab") ?: 0
            )
        }
        composable(
            route = NavRoutes.PREMIUM,
            arguments = listOf(
                navArgument("from") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "inapp"
                }
            )
        ) { entry ->
            val from = entry.arguments?.getString("from") ?: "inapp"
            PremiumScreen(nav = nav, from = from)
        }
    }
    }
    }
    UiBus.success?.let {
        SuccessDialog(it) {
            UiBus.success = null
            val onDismiss = UiBus.onDismissSuccess
            UiBus.onDismissSuccess = null
            onDismiss?.invoke()
        }
    }
    AppOpenBlackOverlay()
    val isResumeAdLoading by AppOpenLifecycleTracker.isAdLoading.collectAsStateWithLifecycle()
    AdLoadingDialog(isVisible = isResumeAdLoading)
}

