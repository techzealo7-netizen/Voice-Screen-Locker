package com.voicelocker.app.data.model

private const val GITHUB_WALLPAPER_BASE_URL =
    "https://raw.githubusercontent.com/techzealo7-netizen/Voice-Screen-Locker-wallpapers/main/"

class LockTheme(
    val name: String,
    val c1: Long,
    val c2: Long,
    val localAssetPath: String? = null,
    val drawableResId: Int = 0,
    val drawableName: String? = null,
    val wallpaperUrl: String? = null
)

/**
 * All wallpapers: 8 remote themes (theme1.webp to theme8.webp) + 2 gradients
 * followed by 14 remote wallpapers (wallpaper_1.png to wallpaper_14.png),
 * hosted on GitHub (techzealo7-netizen/Voice-Screen-Locker-wallpapers).
 * The first 3 themes (indices 0, 1, 2) are free for all users.
 * All subsequent themes/wallpapers are unlockable via Rewarded Ad (24 hours) or Premium.
 */
val lockThemes = listOf(
    // Original 10 Themes (8 remote WebP themes + 2 gradients)
    LockTheme("Neon Wave", 0xFF0D023B, 0xFF0072FF, drawableName = "theme1", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme1.webp"),
    LockTheme("Luxury Gold", 0xFF0B0B0D, 0xFFE5A93C, drawableName = "theme2", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme2.webp"),
    LockTheme("Pastel Gradient", 0xFFE070D7, 0xFF6DB3F2, drawableName = "theme3", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme3.webp"),
    LockTheme("Purple Flame", 0xFF0A0214, 0xFFE52055, drawableName = "theme4", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme4.webp"),
    LockTheme("Cyber Voice", 0xFF031026, 0xFF00A2FF, drawableName = "theme5", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme5.webp"),
    LockTheme("Full Moon Lake", 0xFF051336, 0xFF1C6FD8, drawableName = "theme6", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme6.webp"),
    LockTheme("Blue Lily", 0xFF050B17, 0xFF1B64E8, drawableName = "theme7", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme7.webp"),
    LockTheme("Ocean Sunset", 0xFF1A1A3A, 0xFFFF7A18, drawableName = "theme8", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}theme8.webp"),
    LockTheme("Blue Moon Cabin", 0xFF061A44, 0xFF1D6FD8),
    LockTheme("Underwater", 0xFF0B3C5D, 0xFF3CC4B0),

    // 14 Remote Wallpapers (GitHub repository)
    LockTheme("Wallpaper 1", 0xFF8D4720, 0xFF37090D, drawableName = "wallpaper_1", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_1.png"),
    LockTheme("Wallpaper 2", 0xFFEBC4C5, 0xFF7F787F, drawableName = "wallpaper_2", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_2.png"),
    LockTheme("Wallpaper 3", 0xFF031F2F, 0xFF07060E, drawableName = "wallpaper_3", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_3.png"),
    LockTheme("Wallpaper 4", 0xFF0B0B37, 0xFF070709, drawableName = "wallpaper_4", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_4.png"),
    LockTheme("Wallpaper 5", 0xFF0B0E13, 0xFF0B0E13, drawableName = "wallpaper_5", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_5.png"),
    LockTheme("Wallpaper 6", 0xFF4A5352, 0xFF030303, drawableName = "wallpaper_6", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_6.png"),
    LockTheme("Wallpaper 7", 0xFF0D0D0D, 0xFF262F38, drawableName = "wallpaper_7", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_7.png"),
    LockTheme("Wallpaper 8", 0xFF6E403F, 0xFF381E10, drawableName = "wallpaper_8", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_8.png"),
    LockTheme("Wallpaper 9", 0xFFFF57EF, 0xFF002F4E, drawableName = "wallpaper_9", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_9.png"),
    LockTheme("Wallpaper 10", 0xFF180303, 0xFF2C0305, drawableName = "wallpaper_10", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_10.png"),
    LockTheme("Wallpaper 11", 0xFF0B1218, 0xFF08090B, drawableName = "wallpaper_11", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_11.png"),
    LockTheme("Wallpaper 12", 0xFF697D7C, 0xFF3F4140, drawableName = "wallpaper_12", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_12.png"),
    LockTheme("Wallpaper 13", 0xFF071623, 0xFF9A2B09, drawableName = "wallpaper_13", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_13.png"),
    LockTheme("Wallpaper 14", 0xFF817CB2, 0xFF303C70, drawableName = "wallpaper_14", wallpaperUrl = "${GITHUB_WALLPAPER_BASE_URL}wallpaper_14.png")
)
