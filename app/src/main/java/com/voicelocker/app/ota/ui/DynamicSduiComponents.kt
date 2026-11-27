package com.voicelocker.app.ota.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voicelocker.app.ota.OtaManager
import com.voicelocker.app.ota.model.NoticeBannerConfig
import com.voicelocker.app.ota.model.OtaBundle
import com.voicelocker.app.ui.theme.InterFontFamily
import java.io.File

/**
 * Convenience helper to collect the live OTA bundle state in any Composable.
 */
@Composable
fun rememberOtaBundle(): State<OtaBundle> {
    return OtaManager.otaBundle.collectAsStateWithLifecycle()
}

/**
 * Server-Driven Notice / Announcement Banner.
 * Remotely injected via OTA updates to broadcast alerts, promos, or update highlights.
 */
@Composable
fun DynamicNoticeBanner(
    banner: NoticeBannerConfig?,
    modifier: Modifier = Modifier,
    onAction: (String) -> Unit = {}
) {
    AnimatedVisibility(
        visible = banner != null && banner.enabled && banner.title.isNotBlank(),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        if (banner == null) return@AnimatedVisibility

        val gradient = Brush.horizontalGradient(
            listOf(Color(banner.bgGradientStart), Color(banner.bgGradientEnd))
        )

        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(gradient)
                .clickable {
                    val action = banner.actionRoute ?: banner.actionUrl
                    if (!action.isNullOrBlank()) onAction(action)
                }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Campaign,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = banner.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = InterFontFamily
                    )
                    if (!banner.badge.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.3f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = banner.badge,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = InterFontFamily
                            )
                        }
                    }
                }
                if (banner.message.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = banner.message,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontFamily = InterFontFamily
                    )
                }
            }

            if (!banner.actionRoute.isNullOrBlank() || !banner.actionUrl.isNullOrBlank()) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Loads dynamic wallpaper from a local file path if present.
 */
@Composable
fun DynamicLocalImage(
    filePath: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bitmap = remember(filePath) {
        if (!filePath.isNullOrBlank()) {
            val file = File(filePath)
            if (file.exists() && file.length() > 0) {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            } else null
        } else null
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}
