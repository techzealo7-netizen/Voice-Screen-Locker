package com.voicelocker.app.ui.components

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voicelocker.ads.AdLoadingSpinner
import com.voicelocker.ads.AdManager
import com.voicelocker.ads.RewardedAdManager
import com.voicelocker.app.R
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.data.model.lockThemes
import com.voicelocker.app.ui.theme.Blue
import com.voicelocker.app.ui.theme.InterFontFamily
import com.voicelocker.app.util.toast

@Composable
fun ThemeUnlockDialog(
    themeIndex: Int,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit,
    onFallbackUnlockOnce: () -> Unit = onUnlocked,
    onBuyPremium: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val c = MaterialTheme.colorScheme
    var loadingAd by remember { mutableStateOf(false) }

    val configVersion by com.voicelocker.ads.RemoteConfigManager.configVersion.collectAsState()
    val rewardHours = remember(configVersion) { AdManager.getRewardTimeHr().coerceAtLeast(1) }
    val allThemes = com.voicelocker.app.ota.OtaManager.getAllThemes()
    val safeIdx = if (allThemes.isNotEmpty()) ((themeIndex % allThemes.size) + allThemes.size) % allThemes.size else 0
    val theme = allThemes.getOrNull(safeIdx) ?: lockThemes[0]
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        RewardedAdManager.preload()
    }

    val handleDismiss = {
        if (!loadingAd && !isDismissing) {
            isDismissing = true
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = handleDismiss,
        properties = DialogProperties(
            dismissOnBackPress = !loadingAd,
            dismissOnClickOutside = !loadingAd,
            usePlatformDefaultWidth = false
        )
    ) {
        if (loadingAd) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                AdLoadingSpinner(
                    size = 64.dp,
                    strokeWidth = 10.dp,
                    color = Color(0xFF3D7BF6)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(24.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top close button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(
                                onClick = handleDismiss,
                                enabled = !isDismissing,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = c.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Mini Theme Preview with Crown
                        Box(
                            modifier = Modifier.size(width = 80.dp, height = 110.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ThemeBg(
                                i = themeIndex,
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(14.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xCC000000)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_premium),
                                    contentDescription = "Premium",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "Unlock ${theme.name}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = InterFontFamily,
                            color = c.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(6.dp))

                        Text(
                            text = "Watch a video ad to unlock this theme free for $rewardHours hours, or get unlimited access with Premium.",
                            fontSize = 13.sp,
                            fontFamily = InterFontFamily,
                            color = c.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )

                        Spacer(Modifier.height(20.dp))

                        // Button 1: Watch Ad
                        Button(
                            onClick = {
                                if (activity != null) {
                                    RewardedAdManager.show(
                                        activity = activity,
                                        onLoading = { loadingAd = it },
                                        onRewardEarned = {
                                            Store.unlockTheme(themeIndex, rewardHours)
                                            context.toast("${theme.name} unlocked for $rewardHours hours!")
                                            onUnlocked()
                                            onDismiss()
                                        },
                                        onAdFailed = {
                                            loadingAd = false
                                            Store.grantOneTimeThemeUnlock(themeIndex)
                                            context.toast("${theme.name} unlocked for one-time use")
                                            onFallbackUnlockOnce()
                                            onDismiss()
                                        },
                                        onDismissed = {
                                            loadingAd = false
                                        }
                                    )
                                } else {
                                    Store.grantOneTimeThemeUnlock(themeIndex)
                                    onFallbackUnlockOnce()
                                    onDismiss()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = "Watch Ad",
                                modifier = Modifier.size(20.dp),
                                tint = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Watch Ad (Free $rewardHours hrs)",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = InterFontFamily
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // Button 2: Buy Premium
                        Button(
                            onClick = {
                                onDismiss()
                                onBuyPremium()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Blue,
                                contentColor = Color.White
                            )
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_premium),
                                contentDescription = "Premium",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Buy Premium (Unlock All)",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = InterFontFamily
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Maybe Later",
                                fontSize = 13.sp,
                                color = Color(0xFF94A3B8),
                                fontFamily = InterFontFamily
                            )
                        }
                    }
                }
            }
        }
    }
}

