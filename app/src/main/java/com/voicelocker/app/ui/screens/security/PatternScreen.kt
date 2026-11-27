package com.voicelocker.app.ui.screens.security

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.voicelocker.ads.AppAdaptiveBannerTop
import com.voicelocker.ads.AppNativeAdView
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.ui.components.Muted
import com.voicelocker.app.ui.components.Page
import com.voicelocker.app.ui.components.PatternPad
import com.voicelocker.app.ui.components.StepDots
import com.voicelocker.app.ui.navigation.NavRoutes
import com.voicelocker.app.ui.navigation.go
import com.voicelocker.app.ui.navigation.navigateSafely
import com.voicelocker.app.ui.theme.InterFontFamily
import com.voicelocker.app.util.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PatternScreen(nav: NavHostController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val isReset = Store.hasPattern
    var stage by remember { mutableIntStateOf(1) }
    var first by remember { mutableStateOf(listOf<Int>()) }
    var err by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var resetCounter by remember { mutableIntStateOf(0) }
    var pendingJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    LaunchedEffect(Unit) {
        android.util.Log.d(
            "ADSMANAGER",
            "[set_pattern_lock_screen] Set Pattern Screen opened. Native bottom enabled=${com.voicelocker.ads.AdManager.isNativeEnabled("set_pattern_lock_screen")}, template=1, fallback=small adaptive banner"
        )
    }

    Page(
        title = if (isReset) "Reset Pattern Lock" else "Set Pattern Lock",
        onBack = { nav.popBackStack() },
        scroll = false,
        adScreenKey = "set_pattern_lock_screen",
        nativeTemplate = 1,
        fallbackInlineBanner = false
    ) {
        StepDots(stage, err)
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (err) {
                Text(hint ?: "Incorrect Pattern. Please try again.", color = MaterialTheme.colorScheme.error)
            } else {
                Text(
                    text = if (stage == 1) (if (isReset) "Draw your new pattern" else "Enter your pattern") else (if (isReset) "Confirm your new pattern" else "Confirm your pattern"),
                    fontWeight = FontWeight.Medium
                )
                Muted(
                    hint ?: if (stage == 1) (if (isReset) "Draw a new pattern to reset your pattern lock." else "Draw your pattern. It will be used if voice unlock fails.") else "Redraw your pattern to confirm.",
                    11
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            PatternPad(
                error = err,
                resetKey = resetCounter,
                onStart = {
                    pendingJob?.cancel()
                    err = false
                    hint = null
                },
                onComplete = { p ->
                    pendingJob?.cancel()
                    when {
                        p.size < 4 -> {
                            err = true
                            hint = "Connect at least 4 dots."
                            pendingJob = scope.launch {
                                delay(900)
                                err = false
                                resetCounter++
                            }
                        }
                        stage == 1 -> pendingJob = scope.launch {
                            delay(400)
                            first = p
                            stage = 2
                            hint = null
                            resetCounter++
                        }
                        p == first -> {
                            Store.setPattern(p)
                            com.voicelocker.app.service.LockService.sync(ctx)
                            if (!android.provider.Settings.canDrawOverlays(ctx)) {
                                nav.navigateSafely(NavRoutes.perms("pattern"))
                            } else {
                                nav.go("pattern", "setup")
                            }
                        }
                        else -> pendingJob = scope.launch {
                            err = true
                            hint = "Incorrect Pattern. Please try again."
                            delay(900)
                            err = false
                            resetCounter++
                        }
                    }
                }
            )
        }

        if (stage == 2 || err || isReset) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        pendingJob?.cancel()
                        stage = 1
                        first = emptyList()
                        err = false
                        hint = null
                        resetCounter++
                    }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Reset Pattern",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (isReset && (Store.hasVoice || Store.hasPin || Store.fingerprintEnabled)) {
                    Spacer(Modifier.width(12.dp))
                    TextButton(
                        onClick = {
                            Store.removePattern()
                            com.voicelocker.app.service.LockService.sync(ctx)
                            ctx.toast("Pattern lock removed")
                            nav.popBackStack()
                        }
                    ) {
                        Text(
                            text = "Remove Pattern",
                            color = MaterialTheme.colorScheme.error,
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.height(8.dp))
        }
    }
}
