package com.deckmusic.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Built-in color palettes for Deckmusic.
 *
 * The palette follows the Serene Audio design system: desaturated sage surfaces,
 * deep green-charcoal text, and tonal containers instead of high-saturation
 * brand color blocks.
 */

private val SerenePrimary = Color(0xFF4E6354)
private val SereneOnPrimary = Color(0xFFFFFFFF)
private val SerenePrimaryContainer = Color(0xFF849B89)
private val SereneOnPrimaryContainer = Color(0xFF1E3225)
private val SereneInversePrimary = Color(0xFFB5CCB9)

private val SereneSecondary = Color(0xFF5B5F5C)
private val SereneOnSecondary = Color(0xFFFFFFFF)
private val SereneSecondaryContainer = Color(0xFFDDE0DC)
private val SereneOnSecondaryContainer = Color(0xFF606460)

private val SereneTertiary = Color(0xFF5B5F5C)
private val SereneOnTertiary = Color(0xFFFFFFFF)
private val SereneTertiaryContainer = Color(0xFF929692)
private val SereneOnTertiaryContainer = Color(0xFF2B2F2C)

private val SereneBackground = Color(0xFFF4FBF3)
private val SereneOnBackground = Color(0xFF171D18)
private val SereneSurface = Color(0xFFF4FBF3)
private val SereneOnSurface = Color(0xFF171D18)
private val SereneSurfaceVariant = Color(0xFFDDE4DC)
private val SereneOnSurfaceVariant = Color(0xFF434843)
private val SereneSurfaceDim = Color(0xFFD5DCD4)
private val SereneSurfaceBright = Color(0xFFF4FBF3)
private val SereneSurfaceContainerLowest = Color(0xFFFFFFFF)
private val SereneSurfaceContainerLow = Color(0xFFEFF5ED)
private val SereneSurfaceContainer = Color(0xFFE9F0E8)
private val SereneSurfaceContainerHigh = Color(0xFFE3EAE2)
private val SereneSurfaceContainerHighest = Color(0xFFDDE4DC)
private val SereneInverseSurface = Color(0xFF2B322D)
private val SereneInverseOnSurface = Color(0xFFECF3EA)
private val SereneOutline = Color(0xFF737873)
private val SereneOutlineVariant = Color(0xFFC3C8C1)
private val SereneError = Color(0xFFBA1A1A)
private val SereneOnError = Color(0xFFFFFFFF)
private val SereneErrorContainer = Color(0xFFFFDAD6)
private val SereneOnErrorContainer = Color(0xFF93000A)

val LightColorScheme = lightColorScheme(
    primary = SerenePrimary,
    onPrimary = SereneOnPrimary,
    primaryContainer = SerenePrimaryContainer,
    onPrimaryContainer = SereneOnPrimaryContainer,
    inversePrimary = SereneInversePrimary,
    secondary = SereneSecondary,
    onSecondary = SereneOnSecondary,
    secondaryContainer = SereneSecondaryContainer,
    onSecondaryContainer = SereneOnSecondaryContainer,
    tertiary = SereneTertiary,
    onTertiary = SereneOnTertiary,
    tertiaryContainer = SereneTertiaryContainer,
    onTertiaryContainer = SereneOnTertiaryContainer,
    background = SereneBackground,
    onBackground = SereneOnBackground,
    surface = SereneSurface,
    onSurface = SereneOnSurface,
    surfaceVariant = SereneSurfaceVariant,
    onSurfaceVariant = SereneOnSurfaceVariant,
    surfaceTint = SerenePrimary,
    inverseSurface = SereneInverseSurface,
    inverseOnSurface = SereneInverseOnSurface,
    surfaceDim = SereneSurfaceDim,
    surfaceBright = SereneSurfaceBright,
    surfaceContainerLowest = SereneSurfaceContainerLowest,
    surfaceContainerLow = SereneSurfaceContainerLow,
    surfaceContainer = SereneSurfaceContainer,
    surfaceContainerHigh = SereneSurfaceContainerHigh,
    surfaceContainerHighest = SereneSurfaceContainerHighest,
    outline = SereneOutline,
    outlineVariant = SereneOutlineVariant,
    error = SereneError,
    onError = SereneOnError,
    errorContainer = SereneErrorContainer,
    onErrorContainer = SereneOnErrorContainer,
)

// ============================================================================
// 2. 最终精炼深色主题色彩 (Serene Nocturnal Palette)
// ============================================================================

private val DarkPrimary = Color(0xFFB5CCB9)              // Tone 75 柔和鼠尾绿
private val DarkOnPrimary = Color(0xFF1C3322)            // 墨绿深字色
private val DarkPrimaryContainer = Color(0xFF2D382F)     // 选中底色
private val DarkOnPrimaryContainer = Color(0xFFD4E6D6)   // 选中亮字

private val DarkSecondary = Color(0xFFC2CBC1)
private val DarkOnSecondary = Color(0xFF2B332B)
private val DarkSecondaryContainer = Color(0xFF3B453C)
private val DarkOnSecondaryContainer = Color(0xFFD9E2D8)

// 4 层纯粹暗阶（去微小无感阶梯，确保卡片自然浮起）
private val DarkBackground = Color(0xFF121512)           // L0: 底层视窗
private val DarkOnBackground = Color(0xFFE4EAE3)         // 90% 暖白文字
private val DarkSurface = Color(0xFF181C18)              // L1: 视窗表面、底部导航栏
private val DarkOnSurface = Color(0xFFE4EAE3)
private val DarkSurfaceVariant = Color(0xFF2A312B)       // L3: 搜索框、分段外壳
private val DarkOnSurfaceVariant = Color(0xFF96A095)     // 62% 灰绿次要文字
private val DarkSurfaceDim = Color(0xFF121512)
private val DarkSurfaceBright = Color(0xFF2A312B)

private val DarkSurfaceContainerLowest = Color(0xFF0C0F0C)
private val DarkSurfaceContainerLow = Color(0xFF181C18)
private val DarkSurfaceContainer = Color(0xFF202520)       // L2: 核心卡片容器（无边框自然区分）
private val DarkSurfaceContainerHigh = Color(0xFF2A312B)   // L3: 浮层、MiniPlayer 基底
private val DarkSurfaceContainerHighest = Color(0xFF333B34)

private val DarkInverseSurface = Color(0xFFE4EAE3)
private val DarkInverseOnSurface = Color(0xFF171D18)
private val DarkOutline = Color(0xFF7C877B)
private val DarkOutlineVariant = Color(0xFF2B342C)        // 极弱分割线

private val DarkError = Color(0xFFE58B88)
private val DarkOnError = Color(0xFF5E1616)
private val DarkErrorContainer = Color(0xFF802323)
private val DarkOnErrorContainer = Color(0xFFFFD4D2)

val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    inversePrimary = SerenePrimary,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkSecondary,
    onTertiary = DarkOnSecondary,
    tertiaryContainer = DarkSecondaryContainer,
    onTertiaryContainer = DarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceTint = DarkPrimary,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
)

// ============================================================================
// 3. 动态强调色调和引擎 (基于 HSL 色相保真与 W3C 相对亮度)
// ============================================================================

fun lightDeckmusicColorScheme(accent: Color) = LightColorScheme.copy(
    primary = accent,
    onPrimary = readableOnColor(accent),
    primaryContainer = tonalContainer(accent, SereneSurfaceContainerHigh, 0.34f),
    onPrimaryContainer = readableContainerText(accent, dark = false),
    secondary = tonalNeutral(accent, SereneSecondary, 0.18f),
    onSecondary = readableOnColor(tonalNeutral(accent, SereneSecondary, 0.18f)),
    secondaryContainer = tonalContainer(accent, SereneSecondaryContainer, 0.16f),
    onSecondaryContainer = SereneOnSecondaryContainer,
    surfaceTint = accent,
)

fun darkDeckmusicColorScheme(accent: Color): androidx.compose.material3.ColorScheme {
    val adjustedAccent = if (accent.luminance() < 0.35f) {
        harmonizeDarkAccent(accent)
    } else {
        accent
    }

    return DarkColorScheme.copy(
        primary = adjustedAccent,
        onPrimary = if (adjustedAccent.luminance() > 0.45f) Color(0xFF1C3322) else Color.White,
        primaryContainer = tonalContainer(adjustedAccent, DarkSurfaceContainerHighest, 0.20f),
        onPrimaryContainer = DarkOnPrimaryContainer,
        secondary = tonalNeutral(adjustedAccent, DarkSecondary, 0.14f),
        onSecondary = readableOnColor(tonalNeutral(adjustedAccent, DarkSecondary, 0.14f)),
        secondaryContainer = tonalContainer(adjustedAccent, DarkSecondaryContainer, 0.16f),
        onSecondaryContainer = DarkOnSecondaryContainer,
        surfaceTint = adjustedAccent,
    )
}

/**
 * 动态 Accent 调和函数：使用 HSL 保留原始色相，同时提升暗光下可见性
 */
fun harmonizeDarkAccent(accent: Color): Color {
    val hsl = FloatArray(3)
    com.deckmusic.app.ui.player.PlayerThemeGenerator.colorToHsl(accent.red, accent.green, accent.blue, hsl)
    val h = hsl[0]
    val rawS = hsl[1]

    val targetL = when (h) {
        in 45f..70f -> 0.65f   // 黄色区间：适度压低明度，保留金黄色调，防止变亮白
        in 340f..360f, in 0f..20f -> 0.68f // 红色区间：控制明度，防止退色成粉红
        in 200f..260f -> 0.74f // 蓝色区间：提升明度补偿视觉
        else -> 0.72f          // 绿色/青色/橙色
    }

    val maxS = if (h in 0f..45f || h in 340f..360f) 0.55f else 0.46f
    val targetS = rawS.coerceIn(0.24f, maxS)

    return com.deckmusic.app.ui.player.PlayerThemeGenerator.hslToColor(h, targetS, targetL)
}

private fun tonalContainer(accent: Color, base: Color, amount: Float): Color =
    lerp(base, accent, amount)

private fun tonalNeutral(accent: Color, neutral: Color, amount: Float): Color =
    lerp(neutral, accent, amount)

private fun readableContainerText(accent: Color, dark: Boolean): Color =
    if (dark) {
        if (accent.luminance() > 0.45f) Color(0xFF1C3322) else DarkOnPrimaryContainer
    } else {
        if (accent.luminance() > 0.45f) Color(0xFF1E3225) else Color.White
    }

private fun readableOnColor(color: Color): Color =
    if (color.luminance() > 0.45f) Color(0xFF1C3322) else Color.White
