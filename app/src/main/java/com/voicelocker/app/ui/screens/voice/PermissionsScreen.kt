package com.voicelocker.app.ui.screens.voice

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavHostController
import com.voicelocker.ads.AppOpenAdManager
import com.voicelocker.app.R
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.ui.components.AppButton
import com.voicelocker.app.ui.components.Muted
import com.voicelocker.app.ui.components.Page
import com.voicelocker.app.ui.components.PermissionGuidanceDialog
import com.voicelocker.app.ui.components.RowCard
import com.voicelocker.app.ui.components.SleekSwitch
import com.voicelocker.app.ui.navigation.NavRoutes
import com.voicelocker.app.ui.navigation.go
import com.voicelocker.app.ui.navigation.navigateSafely
import com.voicelocker.app.ui.theme.InterFontFamily
import com.voicelocker.app.util.toast

private fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

@Composable
private fun PermRow(
    iconRes: Int,
    title: String,
    sub: String,
    on: Boolean,
    onToggle: () -> Unit
) = RowCard(pad = 12.dp, onClick = onToggle) {
    Image(
        painter = painterResource(iconRes),
        contentDescription = null,
        modifier = Modifier.size(40.dp),
        contentScale = ContentScale.Fit
    )
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Muted(sub, 11)
    }
    SleekSwitch(
        checked = on,
        onCheckedChange = { onToggle() }
    )
}

@Composable
fun PermissionsScreen(nav: NavHostController, flow: String = "voice") {
    val ctx = LocalContext.current
    val activity = ctx as? Activity

    var mic by remember { mutableStateOf(has(ctx, Manifest.permission.RECORD_AUDIO)) }
    var phone by remember { mutableStateOf(has(ctx, Manifest.permission.READ_PHONE_STATE)) }
    var overlay by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }

    var showDeniedDialogFor by remember { mutableStateOf<String?>(null) } // "mic", "phone", or "overlay"
    var isPermanentDenial by remember { mutableStateOf(false) }

    fun checkPermanentlyDenied(permission: String, requestCount: Int): Boolean {
        if (activity == null) return false
        val granted = ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED
        if (granted) return false
        val rationale = ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        return requestCount >= 1 && !rationale
    }

    fun appSettings() {
        AppOpenAdManager.suppressAppOpenFor(60_000L)
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }

    fun refresh() {
        mic = has(ctx, Manifest.permission.RECORD_AUDIO)
        phone = has(ctx, Manifest.permission.READ_PHONE_STATE)
        overlay = Settings.canDrawOverlays(ctx)
        if (mic && showDeniedDialogFor == "mic") {
            showDeniedDialogFor = null
            Store.micPermissionRequestCount = 0
        }
        if (phone && showDeniedDialogFor == "phone") {
            showDeniedDialogFor = null
            Store.phonePermissionRequestCount = 0
        }
        if (overlay && showDeniedDialogFor == "overlay") {
            showDeniedDialogFor = null
        }
    }

    DisposableEffect(Unit) {
        AppOpenAdManager.setPermissionRequestActive(true)
        onDispose {
            AppOpenAdManager.setPermissionRequestActive(false)
            AppOpenAdManager.suppressAppOpenFor(5000L)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        AppOpenAdManager.suppressAppOpenFor(5000L)
        refresh()
    }

    val micL = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        AppOpenAdManager.suppressAppOpenFor(5000L)
        refresh()
        val granted = results[Manifest.permission.RECORD_AUDIO] == true || has(ctx, Manifest.permission.RECORD_AUDIO)
        if (granted) {
            Store.micPermissionRequestCount = 0
            showDeniedDialogFor = null
        } else {
            val rationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
            isPermanentDenial = !rationale && Store.micPermissionRequestCount >= 1
            showDeniedDialogFor = "mic"
        }
    }

    val phoneL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        AppOpenAdManager.suppressAppOpenFor(5000L)
        refresh()
        if (granted) {
            Store.phonePermissionRequestCount = 0
            showDeniedDialogFor = null
        } else {
            val rationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_PHONE_STATE)
            isPermanentDenial = !rationale && Store.phonePermissionRequestCount >= 1
            showDeniedDialogFor = "phone"
        }
    }

    val launchMicRequest = {
        Store.micPermissionRequestCount++
        micL.launch(buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }

    val launchPhoneRequest = {
        Store.phonePermissionRequestCount++
        phoneL.launch(Manifest.permission.READ_PHONE_STATE)
    }

    Page(
        title = "Permission Required",
        onBack = { nav.popBackStack() },
        adScreenKey = "voice_lock_screen",
        nativeTemplate = 1,
        bottom = {
            AppButton(
                text = "Done",
                onClick = {
                    if (!overlay) {
                        showDeniedDialogFor = "overlay"
                    } else if (flow == "voice" && !mic) {
                        if (checkPermanentlyDenied(Manifest.permission.RECORD_AUDIO, Store.micPermissionRequestCount)) {
                            isPermanentDenial = true
                            showDeniedDialogFor = "mic"
                        } else {
                            isPermanentDenial = false
                            showDeniedDialogFor = "mic"
                        }
                    } else {
                        when (flow) {
                            "voice" -> nav.go("voice", "perms")
                            "pin" -> {
                                if (Store.hasPin) {
                                    nav.go("pin", "setup")
                                } else {
                                    nav.navigateSafely("pin/pin") {
                                        popUpTo(NavRoutes.PERMS) { inclusive = true }
                                    }
                                }
                            }
                            "pattern" -> {
                                if (Store.hasPattern) {
                                    nav.go("pattern", "setup")
                                } else {
                                    nav.navigateSafely("pattern") {
                                        popUpTo(NavRoutes.PERMS) { inclusive = true }
                                    }
                                }
                            }
                            "fp" -> {
                                if (Store.fingerprintEnabled) {
                                    nav.go("fp", "setup")
                                } else {
                                    nav.navigateSafely("fingerprint") {
                                        popUpTo(NavRoutes.PERMS) { inclusive = true }
                                    }
                                }
                            }
                            else -> nav.go(flow, "perms")
                        }
                    }
                },
                height = 56.dp
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.ic_lock2),
                contentDescription = "Permission Required",
                modifier = Modifier.size(80.dp),
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Additional permission required",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Muted(
                text = "Our app needs access to these permissions to work correctly.",
                size = 12,
                align = TextAlign.Center
            )
        }

        if (flow == "voice") {
            PermRow(
                iconRes = R.drawable.ic_mic,
                title = "Microphone Access",
                sub = "To record your voice and create voice lock",
                on = mic
            ) {
                AppOpenAdManager.suppressAppOpenFor(60_000L)
                if (mic) {
                    appSettings()
                } else if (checkPermanentlyDenied(Manifest.permission.RECORD_AUDIO, Store.micPermissionRequestCount)) {
                    isPermanentDenial = true
                    showDeniedDialogFor = "mic"
                } else {
                    launchMicRequest()
                }
            }
        }

        PermRow(
            iconRes = R.drawable.ic_overlay,
            title = "Display over other apps",
            sub = "To display lock screen when you turn on the screen",
            on = overlay
        ) {
            AppOpenAdManager.suppressAppOpenFor(60_000L)
            if (overlay) {
                appSettings()
            } else {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            }
        }

        PermRow(
            iconRes = R.drawable.ic_call,
            title = "Phone Call Access",
            sub = "To detect incoming calls and pause the lock screen",
            on = phone
        ) {
            AppOpenAdManager.suppressAppOpenFor(60_000L)
            if (phone) {
                appSettings()
            } else if (checkPermanentlyDenied(Manifest.permission.READ_PHONE_STATE, Store.phonePermissionRequestCount)) {
                isPermanentDenial = true
                showDeniedDialogFor = "phone"
            } else {
                launchPhoneRequest()
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    // Permission Denied & Permanently Denied Guidance Dialogs
    if (showDeniedDialogFor == "mic") {
        if (isPermanentDenial) {
            PermissionGuidanceDialog(
                title = "Microphone Access Required",
                message = "You have permanently denied microphone permission. Android prevents asking again automatically. Please enable it in Settings to record and create your voice lock.",
                icon = Icons.Default.Mic,
                primaryButtonText = "Open Settings",
                onPrimaryClick = {
                    showDeniedDialogFor = null
                    appSettings()
                },
                secondaryButtonText = "Cancel",
                onDismiss = { showDeniedDialogFor = null }
            )
        } else {
            PermissionGuidanceDialog(
                title = "Microphone Access Needed",
                message = "Microphone access is essential for Voice Screen Lock to record and verify your voice passkey. Please allow access to proceed.",
                icon = Icons.Default.Mic,
                primaryButtonText = "Allow Permission",
                onPrimaryClick = {
                    showDeniedDialogFor = null
                    launchMicRequest()
                },
                secondaryButtonText = "Not Now",
                onDismiss = { showDeniedDialogFor = null }
            )
        }
    }

    if (showDeniedDialogFor == "phone") {
        if (isPermanentDenial) {
            PermissionGuidanceDialog(
                title = "Phone Call Access Required",
                message = "You have permanently denied phone call access. Please enable it in App Settings so the lock screen can detect calls and pause the lock.",
                icon = Icons.Default.Phone,
                primaryButtonText = "Open Settings",
                onPrimaryClick = {
                    showDeniedDialogFor = null
                    appSettings()
                },
                secondaryButtonText = "Cancel",
                onDismiss = { showDeniedDialogFor = null }
            )
        } else {
            PermissionGuidanceDialog(
                title = "Phone Call Access Needed",
                message = "Phone permission allows the app to detect incoming calls and pause the lock screen so you can answer phone calls smoothly.",
                icon = Icons.Default.Phone,
                primaryButtonText = "Allow Permission",
                onPrimaryClick = {
                    showDeniedDialogFor = null
                    launchPhoneRequest()
                },
                secondaryButtonText = "Not Now",
                onDismiss = { showDeniedDialogFor = null }
            )
        }
    }

    if (showDeniedDialogFor == "overlay") {
        PermissionGuidanceDialog(
            title = "Display Over Other Apps Required",
            message = "To display the lock screen whenever your phone screen turns on, please grant 'Display over other apps' in Settings.",
            icon = Icons.Default.Lock,
            primaryButtonText = "Open Settings",
            onPrimaryClick = {
                showDeniedDialogFor = null
                AppOpenAdManager.suppressAppOpenFor(60_000L)
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            },
            secondaryButtonText = "Cancel",
            onDismiss = { showDeniedDialogFor = null }
        )
    }
}
