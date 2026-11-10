package com.deckmusic.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Built-in color palettes for Deckmusic.
 *
 * Modern Visual Identity System:
 * - Background: 清爽的浅灰白色 (Light grayish-white background #F6F8FA)
 * - Container: 带轻微阴影的纯白色圆角矩形卡片 (Pure white rounded-rectangle cards with subtle shadows #FFFFFF)
 * - Typography: 深黑色主标题文字 (#111827)，中灰色辅助说明文字 (#6B7280)
 * - Accent: 鲜艳的皇家蓝 (Royal Blue #2563EB)，用于当前激活的底部导航栏及交互元素
 * - Design Aesthetics: 高对比度、充足的留白、扁平化设计、高保真度
 */

// ============================================================================
// 1. 浅色主题色彩 (Light Color Scheme)
// ============================================================================

// 极简纯黑主色系 (Pure Black & Monochrome Aesthetics - 无任何浅蓝)
private val MonoPrimary = Color(0xFF000000)                   // 纯黑主强调色与所有按键图标色
private val MonoOnPrimary = Color(0xFFFFFFFF)                 // 纯白主字色
private val MonoPrimaryContainer = Color(0xFFFFFFFF)          // 纯白卡片容器 (删去原有微蓝高亮)
private val MonoOnPrimaryContainer = Color(0xFF000000)        // 黑色文字
private val MonoInversePrimary = Color(0xFFFFFFFF)

private val MonoSecondary = Color(0xFF1F2937)                 // 次级黑灰
private val MonoOnSecondary = Color(0xFFFFFFFF)
private val MonoSecondaryContainer = Color(0xFFF0F2F5)        // 浅灰色容器 (删去原有浅蓝色)
private val MonoOnSecondaryContainer = Color(0xFF000000)      // 黑色文字

private val MonoTertiary = Color(0xFF111827)
private val MonoOnTertiary = Color(0xFFFFFFFF)
private val MonoTertiaryContainer = Color(0xFFF0F2F5)
private val MonoOnTertiaryContainer = Color(0xFF000000)

// 纯白一体全局背景与容器 (Pure White Unified Background & Containers)
private val LightAppBackground = Color(0xFFFFFFFF)            // 纯白底层背景 (Pure White background)
private val LightAppOnBackground = Color(0xFF000000)          // 黑色主标题文字与默认图标 (Black primary text & icons)
private val LightAppSurface = Color(0xFFFFFFFF)               // 纯白表面容器 (Pure white surface)
private val LightAppOnSurface = Color(0xFF000000)             // 黑色主文字与默认图标 (Black on surface)
private val LightAppSurfaceVariant = Color(0xFFF3F4F6)        // 极浅输入框/分段底色
private val LightAppOnSurfaceVariant = Color(0xFF6B7280)      // 次级文字
private val LightAppSurfaceDim = Color(0xFFF9FAFB)
private val LightAppSurfaceBright = Color(0xFFFFFFFF)         // 纯白表面

// 纯白圆角卡片层级容器 (Pure White Container Hierarchy)
private val LightAppSurfaceContainerLowest = Color(0xFFFFFFFF)
private val LightAppSurfaceContainerLow = Color(0xFFFFFFFF)
private val LightAppSurfaceContainer = Color(0xFFFFFFFF)      // 纯白卡片容器 (Card container)
private val LightAppSurfaceContainerHigh = Color(0xFFFFFFFF)
private val LightAppSurfaceContainerHighest = Color(0xFFFFFFFF)

private val LightAppInverseSurface = Color(0xFF1F2937)
private val LightAppInverseOnSurface = Color(0xFFF9FAFB)
private val LightAppOutline = Color(0xFFD1D5DB)               // 边框中灰
private val LightAppOutlineVariant = Color(0xFFE5E7EB)        // 极浅微分割线/微卡片边线
private val LightAppError = Color(0xFFDC2626)                 // 醒目错误红
private val LightAppOnError = Color(0xFFFFFFFF)
private val LightAppErrorContainer = Color(0xFFFEE2E2)
private val LightAppOnErrorContainer = Color(0xFF991B1B)

val LightColorScheme = lightColorScheme(
    primary = MonoPrimary,
    onPrimary = MonoOnPrimary,
    primaryContainer = MonoPrimaryContainer,
    onPrimaryContainer = MonoOnPrimaryContainer,
    inversePrimary = MonoInversePrimary,
    secondary = MonoSecondary,
    onSecondary = MonoOnSecondary,
    secondaryContainer = MonoSecondaryContainer,
    onSecondaryContainer = MonoOnSecondaryContainer,
    tertiary = MonoTertiary,
    onTertiary = MonoOnTertiary,
    tertiaryContainer = MonoTertiaryContainer,
    onTertiaryContainer = MonoOnTertiaryContainer,
    background = LightAppBackground,
    onBackground = LightAppOnBackground,
    surface = LightAppSurface,
    onSurface = LightAppOnSurface,
    surfaceVariant = LightAppSurfaceVariant,
    onSurfaceVariant = LightAppOnSurfaceVariant,
    surfaceTint = Color.Transparent,
    inverseSurface = LightAppInverseSurface,
    inverseOnSurface = LightAppInverseOnSurface,
    surfaceDim = LightAppSurfaceDim,
    surfaceBright = LightAppSurfaceBright,
    surfaceContainerLowest = LightAppSurfaceContainerLowest,
    surfaceContainerLow = LightAppSurfaceContainerLow,
    surfaceContainer = LightAppSurfaceContainer,
    surfaceContainerHigh = LightAppSurfaceContainerHigh,
    surfaceContainerHighest = LightAppSurfaceContainerHighest,
    outline = LightAppOutline,
    outlineVariant = LightAppOutlineVariant,
    error = LightAppError,
    onError = LightAppOnError,
    errorContainer = LightAppErrorContainer,
    onErrorContainer = LightAppOnErrorContainer,
)

// ============================================================================
// 2. 深色主题色彩 (Dark Theme Palette - High Contrast Night Slate & Royal Blue)
// ============================================================================

private val DarkPrimary = Color(0xFF3B82F6)                  // 鲜明皇家蓝 (Luminous Royal Blue, Blue-500)
private val DarkOnPrimary = Color(0xFFFFFFFF)
private val DarkPrimaryContainer = Color(0xFF1E3A8A)         // 沉稳蓝容器 (Blue-900)
private val DarkOnPrimaryContainer = Color(0xFFDBEAFE)       // 浅蓝高亮字 (Blue-100)

private val DarkSecondary = Color(0xFF60A5FA)
private val DarkOnSecondary = Color(0xFF0F172A)
private val DarkSecondaryContainer = Color(0xFF1E293B)
private val DarkOnSecondaryContainer = Color(0xFFBFDBFE)

// 4 层纯粹暗阶（去微小无感阶梯，确保卡片自然浮起）
private val DarkBackground = Color(0xFF0B0F17)               // L0: 深邃视窗底色
private val DarkOnBackground = Color(0xFFF8FAFC)             // 95% 高对比明亮主文字
private val DarkSurface = Color(0xFF111827)                  // L1: 视窗表面、底部导航栏
private val DarkOnSurface = Color(0xFFF8FAFC)
private val DarkSurfaceVariant = Color(0xFF1F2937)           // L3: 搜索框、分段外壳
private val DarkOnSurfaceVariant = Color(0xFF94A3B8)         // 中灰辅助说明文字 (Slate-400)
private val DarkSurfaceDim = Color(0xFF0B0F17)
private val DarkSurfaceBright = Color(0xFF1F2937)

private val DarkSurfaceContainerLowest = Color(0xFF080B10)
private val DarkSurfaceContainerLow = Color(0xFF111827)
private val DarkSurfaceContainer = Color(0xFF161F2E)         // L2: 核心卡片容器
private val DarkSurfaceContainerHigh = Color(0xFF1E293B)     // L3: 浮层、MiniPlayer 基底
private val DarkSurfaceContainerHighest = Color(0xFF283548)

private val DarkInverseSurface = Color(0xFFF8FAFC)
private val DarkInverseOnSurface = Color(0xFF0B0F17)
private val DarkOutline = Color(0xFF64748B)                  // 轮廓中灰
private val DarkOutlineVariant = Color(0xFF1E293B)           // 极弱分割线

private val DarkError = Color(0xFFF87171)
private val DarkOnError = Color(0xFF450A0A)
private val DarkErrorContainer = Color(0xFF7F1D1D)
private val DarkOnErrorContainer = Color(0xFFFECACA)

val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    inversePrimary = MonoInversePrimary,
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
    primary = MonoPrimary,
    onPrimary = MonoOnPrimary,
    primaryContainer = MonoPrimaryContainer,
    onPrimaryContainer = MonoOnPrimaryContainer,
    secondary = MonoSecondary,
    onSecondary = MonoOnSecondary,
    secondaryContainer = MonoSecondaryContainer,
    onSecondaryContainer = MonoOnSecondaryContainer,
    surfaceTint = Color.Transparent,
)

fun darkDeckmusicColorScheme(accent: Color): androidx.compose.material3.ColorScheme {
    val adjustedAccent = if (accent.luminance() < 0.35f) {
        harmonizeDarkAccent(accent)
    } else {
        accent
    }

    return DarkColorScheme.copy(
        primary = adjustedAccent,
        onPrimary = if (adjustedAccent.luminance() > 0.45f) Color(0xFF0B0F17) else Color.White,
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
        if (accent.luminance() > 0.45f) Color(0xFF0B0F17) else DarkOnPrimaryContainer
    } else {
        Color(0xFF000000)
    }

private fun readableOnColor(color: Color): Color =
    if (color.luminance() > 0.45f) Color(0xFF111827) else Color.White
