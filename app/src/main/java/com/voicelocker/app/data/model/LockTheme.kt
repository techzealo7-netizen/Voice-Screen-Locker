package com.voicelocker.app.data.model

import com.voicelocker.app.R

class LockTheme(
    val name: String,
    val c1: Long,
    val c2: Long,
    val localAssetPath: String? = null,
    val drawableResId: Int = 0,
    val drawableName: String? = null
)

/**
 * All wallpapers: original 10 wallpapers (theme1 to theme8 + gradients)
 * followed by 14 new wallpapers in res/drawable (wallpaper_1 to wallpaper_14).
 * The first 3 wallpapers (indices 0, 1, 2) are free for all users.
 * All subsequent wallpapers are unlockable via Rewarded Ad (24 hours) or Premium.
 */
val lockThemes = listOf(
    // Original 10 Wallpapers
    LockTheme("Neon Wave", 0xFF0D023B, 0xFF0072FF, drawableResId = R.drawable.theme1, drawableName = "theme1"),
    LockTheme("Luxury Gold", 0xFF0B0B0D, 0xFFE5A93C, drawableResId = R.drawable.theme2, drawableName = "theme2"),
    LockTheme("Pastel Gradient", 0xFFE070D7, 0xFF6DB3F2, drawableResId = R.drawable.theme3, drawableName = "theme3"),
    LockTheme("Purple Flame", 0xFF0A0214, 0xFFE52055, drawableResId = R.drawable.theme4, drawableName = "theme4"),
    LockTheme("Cyber Voice", 0xFF031026, 0xFF00A2FF, drawableResId = R.drawable.theme5, drawableName = "theme5"),
    LockTheme("Full Moon Lake", 0xFF051336, 0xFF1C6FD8, drawableResId = R.drawable.theme6, drawableName = "theme6"),
    LockTheme("Blue Lily", 0xFF050B17, 0xFF1B64E8, drawableResId = R.drawable.theme7, drawableName = "theme7"),
    LockTheme("Ocean Sunset", 0xFF1A1A3A, 0xFFFF7A18, drawableResId = R.drawable.theme8, drawableName = "theme8"),
    LockTheme("Blue Moon Cabin", 0xFF061A44, 0xFF1D6FD8),
    LockTheme("Underwater", 0xFF0B3C5D, 0xFF3CC4B0),

    // 14 New Wallpapers
    LockTheme("Wallpaper 1", 0xFF8D4720, 0xFF37090D, drawableResId = R.drawable.wallpaper_1, drawableName = "wallpaper_1"),
    LockTheme("Wallpaper 2", 0xFFEBC4C5, 0xFF7F787F, drawableResId = R.drawable.wallpaper_2, drawableName = "wallpaper_2"),
    LockTheme("Wallpaper 3", 0xFF031F2F, 0xFF07060E, drawableResId = R.drawable.wallpaper_3, drawableName = "wallpaper_3"),
    LockTheme("Wallpaper 4", 0xFF0B0B37, 0xFF070709, drawableResId = R.drawable.wallpaper_4, drawableName = "wallpaper_4"),
    LockTheme("Wallpaper 5", 0xFF0B0E13, 0xFF0B0E13, drawableResId = R.drawable.wallpaper_5, drawableName = "wallpaper_5"),
    LockTheme("Wallpaper 6", 0xFF4A5352, 0xFF030303, drawableResId = R.drawable.wallpaper_6, drawableName = "wallpaper_6"),
    LockTheme("Wallpaper 7", 0xFF0D0D0D, 0xFF262F38, drawableResId = R.drawable.wallpaper_7, drawableName = "wallpaper_7"),
    LockTheme("Wallpaper 8", 0xFF6E403F, 0xFF381E10, drawableResId = R.drawable.wallpaper_8, drawableName = "wallpaper_8"),
    LockTheme("Wallpaper 9", 0xFFFF57EF, 0xFF002F4E, drawableResId = R.drawable.wallpaper_9, drawableName = "wallpaper_9"),
    LockTheme("Wallpaper 10", 0xFF180303, 0xFF2C0305, drawableResId = R.drawable.wallpaper_10, drawableName = "wallpaper_10"),
    LockTheme("Wallpaper 11", 0xFF0B1218, 0xFF08090B, drawableResId = R.drawable.wallpaper_11, drawableName = "wallpaper_11"),
    LockTheme("Wallpaper 12", 0xFF697D7C, 0xFF3F4140, drawableResId = R.drawable.wallpaper_12, drawableName = "wallpaper_12"),
    LockTheme("Wallpaper 13", 0xFF071623, 0xFF9A2B09, drawableResId = R.drawable.wallpaper_13, drawableName = "wallpaper_13"),
    LockTheme("Wallpaper 14", 0xFF817CB2, 0xFF303C70, drawableResId = R.drawable.wallpaper_14, drawableName = "wallpaper_14")
)
