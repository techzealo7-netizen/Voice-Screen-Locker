package com.voicelocker.app.ota.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voicelocker.app.ota.OtaManager
import com.voicelocker.app.ota.model.NoticeBannerConfig
import com.voicelocker.app.ota.model.OtaBundle
import com.voicelocker.app.ui.theme.InterFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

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

private data class CachedBitmap(val image: ImageBitmap, val sizeKb: Int)

private object WallpaperBitmapCache {
    private val maxCacheKb: Int = ((Runtime.getRuntime().maxMemory() / 1024L) / 10L)
        .toInt()
        .coerceIn(4 * 1024, 18 * 1024)

    val lru = object : LruCache<String, CachedBitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: CachedBitmap): Int = value.sizeKb.coerceAtLeast(1)
    }
}

private fun decodeSampledImageBitmap(filePath: String, maxDimPx: Int): CachedBitmap? {
    val file = File(filePath)
    if (!file.exists() || file.length() <= 0L) return null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (
        bounds.outWidth / (sampleSize * 2) >= maxDimPx ||
        bounds.outHeight / (sampleSize * 2) >= maxDimPx
    ) {
        sampleSize *= 2
    }

    for (attempt in 0..1) {
        try {
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize shl attempt
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            if (bmp != null) {
                return CachedBitmap(bmp.asImageBitmap(), (bmp.allocationByteCount / 1024).coerceAtLeast(1))
            }
        } catch (_: OutOfMemoryError) {
            WallpaperBitmapCache.lru.evictAll()
            System.gc()
        }
    }
    return null
}

private fun decodeSampledResourceBitmap(res: Resources, @DrawableRes resId: Int, maxDimPx: Int): CachedBitmap? {
    val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inScaled = false
    }
    BitmapFactory.decodeResource(res, resId, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (
        bounds.outWidth / (sampleSize * 2) >= maxDimPx ||
        bounds.outHeight / (sampleSize * 2) >= maxDimPx
    ) {
        sampleSize *= 2
    }

    for (attempt in 0..1) {
        try {
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize shl attempt
                inScaled = false
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeResource(res, resId, decodeOpts)
            if (bmp != null) {
                return CachedBitmap(bmp.asImageBitmap(), (bmp.allocationByteCount / 1024).coerceAtLeast(1))
            }
        } catch (_: OutOfMemoryError) {
            WallpaperBitmapCache.lru.evictAll()
            System.gc()
        }
    }
    return null
}

/**
 * Loads dynamic wallpaper from a local file path asynchronously with downsampling and LRU caching.
 */
@Composable
fun DynamicLocalImage(
    filePath: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val targetMaxPx = remember(maxWidth, maxHeight, density.density) {
            val wPx = if (maxWidth.value.isFinite()) with(density) { maxWidth.toPx() }.roundToInt() else 1080
            val hPx = if (maxHeight.value.isFinite()) with(density) { maxHeight.toPx() }.roundToInt() else 1920
            maxOf(wPx, hPx).coerceIn(280, 1280)
        }
        val bucketPx = if (targetMaxPx <= 600) 384 else 1280
        val cacheKey = remember(filePath, bucketPx) {
            filePath?.takeIf { it.isNotBlank() }?.let { "$it@$bucketPx" }
        }
        val cached = remember(cacheKey) { cacheKey?.let { WallpaperBitmapCache.lru.get(it)?.image } }
        val bitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = cacheKey) {
            if (cacheKey == null || filePath.isNullOrBlank()) {
                value = null
                return@produceState
            }
            WallpaperBitmapCache.lru.get(cacheKey)?.let {
                value = it.image
                return@produceState
            }
            val decoded = withContext(Dispatchers.IO) {
                decodeSampledImageBitmap(filePath, bucketPx)
            }
            if (decoded != null) {
                WallpaperBitmapCache.lru.put(cacheKey, decoded)
                value = decoded.image
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        }
    }
}

/**
 * Loads a drawable wallpaper asynchronously with downsampling and bounded LRU caching to prevent OOM.
 */
@Composable
fun DynamicDrawableImage(
    @DrawableRes resId: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val targetMaxPx = remember(maxWidth, maxHeight, density.density) {
            val wPx = if (maxWidth.value.isFinite()) with(density) { maxWidth.toPx() }.roundToInt() else 1080
            val hPx = if (maxHeight.value.isFinite()) with(density) { maxHeight.toPx() }.roundToInt() else 1920
            maxOf(wPx, hPx).coerceIn(280, 1280)
        }
        val bucketPx = if (targetMaxPx <= 600) 384 else 1280
        val cacheKey = remember(resId, bucketPx) { "res:$resId@$bucketPx" }
        val cached = remember(cacheKey) { WallpaperBitmapCache.lru.get(cacheKey)?.image }
        val bitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = cacheKey) {
            WallpaperBitmapCache.lru.get(cacheKey)?.let {
                value = it.image
                return@produceState
            }
            val decoded = withContext(Dispatchers.IO) {
                decodeSampledResourceBitmap(context.resources, resId, bucketPx)
            }
            if (decoded != null) {
                WallpaperBitmapCache.lru.put(cacheKey, decoded)
                value = decoded.image
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        }
    }
}
