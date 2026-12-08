package com.voicelocker.app.ui.screens.lock

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.voicelocker.app.R
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.data.model.langByName
import com.voicelocker.app.ui.components.NumPad
import com.voicelocker.app.ui.components.PatternPad
import com.voicelocker.app.ui.components.PinDots
import com.voicelocker.app.ui.components.ThemeBg
import com.voicelocker.app.ui.theme.Blue
import com.voicelocker.app.ui.theme.InterFontFamily
import com.voicelocker.app.util.biometricAuth
import com.voicelocker.app.util.findActivity
import com.voicelocker.app.util.rememberSpeech
import com.voicelocker.app.util.toast
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LockMode { Voice, Pin, Pattern }

/**
 * The lock screen. Used by LockActivity (real), by "Test lock screen", and with preview=true by the Themes flow
 * (matches the design mockup with white home icons inside a frosted glass bar and an Apply button).
 */
@Composable
fun LockScreen(
    themeIndex: Int,
    preview: Boolean = false,
    onUnlock: () -> Unit = {},
    onApply: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onRequestBiometric: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val act = ctx.findActivity()
    val speech = rememberSpeech()
    val hasVoice = preview || (Store.voiceEnabled && Store.hasVoice)
    var mode by remember { mutableStateOf(LockMode.Voice) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(Date()) }
    DisposableEffect(ctx, lifecycleOwner) {
        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                now = Date()
            }
        }
        var receiverRegistered = false
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        fun registerTimeReceiver() {
            if (!receiverRegistered) {
                runCatching {
                    ContextCompat.registerReceiver(
                        ctx,
                        timeReceiver,
                        filter,
                        ContextCompat.RECEIVER_EXPORTED
                    )
                    receiverRegistered = true
                }
            }
        }
        fun unregisterTimeReceiver() {
            if (receiverRegistered) {
                runCatching { ctx.unregisterReceiver(timeReceiver) }
                receiverRegistered = false
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            now = Date()
            registerTimeReceiver()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    now = Date()
                    registerTimeReceiver()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    unregisterTimeReceiver()
                    speech.cancel()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregisterTimeReceiver()
        }
    }
    var msg by remember { mutableStateOf("Private Voice Diary, Only yours") }
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    val compact = LocalConfiguration.current.screenHeightDp < 680

    BackHandler(enabled = forgot || mode != LockMode.Voice) {
        if (forgot) {
            forgot = false
        } else {
            mode = LockMode.Voice
            pin = ""
            err = false
        }
    }

    fun listen() {
        if (preview) return
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ctx.toast("Microphone permission is required for voice unlock")
            return
        }
        msg = "Listening… say your voice password"
        speech.start(
            langByName(Store.language).tag,
            onPartial = {
                if (Store.checkVoice(it)) {
                    speech.cancel()
                    onUnlock()
                }
            },
            onFinal = {
                if (Store.checkVoice(it)) onUnlock()
                else msg = "Voice not recognized. Tap the mic to try again."
            },
            onError = { msg = "Could not hear you. Tap the mic to try again." }
        )
    }

    LaunchedEffect(pin) {
        if (pin.length == 4) {
            if (preview) {
                delay(300)
                pin = ""
            } else if (Store.checkPin(pin)) {
                onUnlock()
            } else {
                err = true
                delay(600)
                pin = ""
                err = false
            }
        }
    }

    ThemeBg(themeIndex, Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.25f)))
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar: Back
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (mode != LockMode.Voice) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.25f))
                            .clickable {
                                mode = LockMode.Voice
                                pin = ""
                                err = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to lock options",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            Icons.Filled.ChevronLeft,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.size(38.dp))
                }
                Spacer(Modifier.weight(1f))
            }

            // Clock Area (Tall bold condensed numbers + date)
            val big = if (compact) 60.sp else 74.sp
            Text(
                text = SimpleDateFormat("HH", Locale.getDefault()).format(now),
                color = Color.White,
                fontSize = big,
                fontWeight = FontWeight.Bold,
                fontFamily = InterFontFamily,
                lineHeight = big * 0.9f
            )
            Text(
                text = SimpleDateFormat("mm", Locale.getDefault()).format(now),
                color = Color.White,
                fontSize = big,
                fontWeight = FontWeight.Bold,
                fontFamily = InterFontFamily,
                lineHeight = big * 0.9f
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(now),
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 14.sp,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Normal
            )

            // Middle Content: Mic & Shortcuts, or PIN / Pattern pad
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (mode) {
                        LockMode.Voice -> {
                            // Circular Frosted Mic or Lock Icon
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 82.dp else 96.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                                    .clickable {
                                        if (hasVoice) listen()
                                        else ctx.toast("Voice lock is not set")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (hasVoice) Icons.Filled.Mic else Icons.Filled.Lock,
                                    contentDescription = if (hasVoice) "Microphone" else "Lock",
                                    tint = Color.White,
                                    modifier = Modifier.size(if (compact) 40.dp else 48.dp)
                                )
                            }

                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = if (hasVoice) msg
                                else "Choose an unlock option below",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontFamily = InterFontFamily,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(28.dp))

                            // Frosted glass card with the home screen icons in solid white
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 24.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(28.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Pin Lock Icon (White)
                                IconButton(
                                    onClick = {
                                        if (preview || Store.hasPin) {
                                            mode = LockMode.Pin
                                        } else {
                                            ctx.toast("PIN lock is not set")
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_lock),
                                        contentDescription = "Pin Lock",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }

                                // Fingerprint Lock Icon (White)
                                IconButton(
                                    onClick = {
                                        if (!preview) {
                                            if (act != null) {
                                                biometricAuth(act, "Unlock") { if (it) onUnlock() }
                                            } else {
                                                onRequestBiometric?.invoke()
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_fingerprint),
                                        contentDescription = "Fingerprint Lock",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }

                                // Pattern Lock Icon (White)
                                IconButton(
                                    onClick = {
                                        if (preview || Store.hasPattern) {
                                            mode = LockMode.Pattern
                                        } else {
                                            ctx.toast("Pattern lock is not set")
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_pattern),
                                        contentDescription = "Pattern Lock",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        LockMode.Pin -> {
                            Text(
                                if (err) "Wrong PIN" else "Enter your pin",
                                color = if (err) Color(0xFFFF8A8A) else Color.White,
                                fontSize = 13.sp,
                                fontFamily = InterFontFamily
                            )
                            PinDots(pin.length, err, glass = true)
                            NumPad({ if (pin.length < 4) pin += it }, { pin = pin.dropLast(1) }, glass = true)
                        }

                        LockMode.Pattern -> {
                            Text(
                                if (err) "Wrong pattern" else "Enter your pattern",
                                color = if (err) Color(0xFFFF8A8A) else Color.White,
                                fontSize = 13.sp,
                                fontFamily = InterFontFamily
                            )
                            Spacer(Modifier.height(14.dp))
                            PatternPad(
                                glass = true,
                                error = err,
                                onStart = { err = false },
                                onComplete = { p ->
                                    if (!preview) {
                                        if (p.size >= 4 && Store.checkPattern(p)) {
                                            onUnlock()
                                        } else {
                                            err = true
                                        }
                                    }
                                }
                            )
                            LaunchedEffect(err) {
                                if (err) {
                                    delay(900)
                                    err = false
                                }
                            }
                        }
                    }
                }
            }

            // Return to all lock options if currently in Pin or Pattern
            if (mode != LockMode.Voice) {
                TextButton(
                    onClick = {
                        mode = LockMode.Voice
                        pin = ""
                        err = false
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = Color.White.copy(alpha = 0.15f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Other unlock options",
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Forgot password
            if (!preview && Store.hasSecurity) {
                TextButton(onClick = { forgot = true }) {
                    Text("Forgot password?", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontFamily = InterFontFamily)
                }
            }

            // Preview Mode Apply Button (Matches Screenshot 3)
            if (preview && onApply != null) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onApply,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Blue,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = "Apply",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = InterFontFamily,
                        color = Color.White
                    )
                }
            }
        }
    }

    // Security question recovery modal (works inside both Activity and WindowManager overlay)
    if (forgot) {
        var ans by remember { mutableStateOf("") }
        var ansError by remember { mutableStateOf<String?>(null) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { forgot = false }
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Security Question Recovery",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = InterFontFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Question",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = InterFontFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = Store.securityQuestion ?: "No security question set",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = InterFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = "Enter your answer",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = InterFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))

                    OutlinedTextField(
                        value = ans,
                        onValueChange = {
                            ans = it
                            ansError = null
                        },
                        singleLine = true,
                        isError = ansError != null,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text(
                                text = "Type your recovery answer...",
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
                            errorBorderColor = MaterialTheme.colorScheme.error,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            errorContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = MaterialTheme.colorScheme.primary,
                            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        ),
                        textStyle = TextStyle(
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )

                    if (ansError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = ansError!!,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = InterFontFamily,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { forgot = false },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                fontFamily = InterFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                when {
                                    ans.isBlank() -> ansError = "Please enter your answer."
                                    Store.checkAnswer(ans) -> {
                                        forgot = false
                                        onUnlock()
                                    }
                                    else -> ansError = "Incorrect answer. Please try again."
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text("Unlock", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
