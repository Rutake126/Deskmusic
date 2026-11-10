package com.deckmusic.app.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 播放器全屏界面的动态色彩主题模型。
 *
 * 统一管理背景微渐变、环境光、三级文字颜色、进度条、播放按钮与控制图标颜色，
 * 避免在 UI 组件中写死颜色，并支持新旧歌曲切换时的平滑色值过渡。
 */
@Immutable
data class PlayerDynamicTheme(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val ambientGlow: Color,
    val surface: Color,
    val accent: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val controlTint: Color,
    val progressTrack: Color,
    val progressActive: Color,
    val playButtonContainer: Color,
    val playButtonIcon: Color,
    val isDark: Boolean,
) {
    companion object {
        val Default = PlayerDynamicTheme(
            backgroundTop = Color(0xFFEFF1F4),       // Light gray top
            backgroundBottom = Color(0xFFF0F2F5),    // Light gray bottom
            ambientGlow = Color(0xFF2563EB).copy(alpha = 0.16f), // Vibrant Royal blue glow
            surface = Color(0xFFFFFFFF),             // Pure white card
            accent = Color(0xFF2563EB),              // Royal blue
            onAccent = Color.White,
            textPrimary = Color(0xFF111827),         // Deep black
            textSecondary = Color(0xFF6B7280),       // Medium gray
            textTertiary = Color(0xFF9CA3AF),
            controlTint = Color(0xFF111827),
            progressTrack = Color(0xFF111827).copy(alpha = 0.12f),
            progressActive = Color(0xFF2563EB),      // Royal blue
            playButtonContainer = Color(0xFF2563EB), // Royal blue
            playButtonIcon = Color.White,
            isDark = false,
        )

        val DarkDefault = PlayerDynamicTheme(
            backgroundTop = Color(0xFF161F2E),       // Deep slate charcoal
            backgroundBottom = Color(0xFF0B0F17),    // High contrast night
            ambientGlow = Color(0xFF3B82F6).copy(alpha = 0.20f),
            surface = Color(0xFF161F2E),
            accent = Color(0xFF3B82F6),              // Luminous royal blue
            onAccent = Color.White,
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            textTertiary = Color(0xFF64748B),
            controlTint = Color(0xFFF8FAFC),
            progressTrack = Color.White.copy(alpha = 0.18f),
            progressActive = Color(0xFF3B82F6),
            playButtonContainer = Color(0xFF3B82F6),
            playButtonIcon = Color.White,
            isDark = true,
        )
    }
}

/**
 * 对 [PlayerDynamicTheme] 的所有颜色属性应用平滑过渡动画 (默认 400ms)，
 * 确保切歌或主题变化时不发生突兀跳色或闪屏。
 */
@Composable
fun animatePlayerDynamicTheme(
    targetTheme: PlayerDynamicTheme,
    durationMillis: Int = 400,
): PlayerDynamicTheme {
    val animSpec = tween<Color>(
        durationMillis = durationMillis,
        easing = FastOutSlowInEasing,
    )

    val animatedBgTop = animateColorAsState(
        targetValue = targetTheme.backgroundTop,
        animationSpec = animSpec,
        label = "animBgTop",
    ).value

    val animatedBgBottom = animateColorAsState(
        targetValue = targetTheme.backgroundBottom,
        animationSpec = animSpec,
        label = "animBgBottom",
    ).value

    val animatedAmbientGlow = animateColorAsState(
        targetValue = targetTheme.ambientGlow,
        animationSpec = animSpec,
        label = "animAmbientGlow",
    ).value

    val animatedSurface = animateColorAsState(
        targetValue = targetTheme.surface,
        animationSpec = animSpec,
        label = "animSurface",
    ).value

    val animatedAccent = animateColorAsState(
        targetValue = targetTheme.accent,
        animationSpec = animSpec,
        label = "animAccent",
    ).value

    val animatedOnAccent = animateColorAsState(
        targetValue = targetTheme.onAccent,
        animationSpec = animSpec,
        label = "animOnAccent",
    ).value

    val animatedTextPrimary = animateColorAsState(
        targetValue = targetTheme.textPrimary,
        animationSpec = animSpec,
        label = "animTextPrimary",
    ).value

    val animatedTextSecondary = animateColorAsState(
        targetValue = targetTheme.textSecondary,
        animationSpec = animSpec,
        label = "animTextSecondary",
    ).value

    val animatedTextTertiary = animateColorAsState(
        targetValue = targetTheme.textTertiary,
        animationSpec = animSpec,
        label = "animTextTertiary",
    ).value

    val animatedControlTint = animateColorAsState(
        targetValue = targetTheme.controlTint,
        animationSpec = animSpec,
        label = "animControlTint",
    ).value

    val animatedProgressTrack = animateColorAsState(
        targetValue = targetTheme.progressTrack,
        animationSpec = animSpec,
        label = "animProgressTrack",
    ).value

    val animatedProgressActive = animateColorAsState(
        targetValue = targetTheme.progressActive,
        animationSpec = animSpec,
        label = "animProgressActive",
    ).value

    val animatedPlayButtonContainer = animateColorAsState(
        targetValue = targetTheme.playButtonContainer,
        animationSpec = animSpec,
        label = "animPlayButtonContainer",
    ).value

    val animatedPlayButtonIcon = animateColorAsState(
        targetValue = targetTheme.playButtonIcon,
        animationSpec = animSpec,
        label = "animPlayButtonIcon",
    ).value

    return PlayerDynamicTheme(
        backgroundTop = animatedBgTop,
        backgroundBottom = animatedBgBottom,
        ambientGlow = animatedAmbientGlow,
        surface = animatedSurface,
        accent = animatedAccent,
        onAccent = animatedOnAccent,
        textPrimary = animatedTextPrimary,
        textSecondary = animatedTextSecondary,
        textTertiary = animatedTextTertiary,
        controlTint = animatedControlTint,
        progressTrack = animatedProgressTrack,
        progressActive = animatedProgressActive,
        playButtonContainer = animatedPlayButtonContainer,
        playButtonIcon = animatedPlayButtonIcon,
        isDark = animatedBgTop.luminance() <= 0.5f,
    )
}
