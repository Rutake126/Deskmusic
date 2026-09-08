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
            backgroundTop = Color(0xFFD0E9D4),       // PlayerPanelMint
            backgroundBottom = Color(0xFFF4FBF3),    // PlayerBackgroundSage
            ambientGlow = Color(0xFF849B89).copy(alpha = 0.22f),
            surface = Color(0xFFD0E9D4),
            accent = Color(0xFF4E6354),              // PlayerAccentGreen
            onAccent = Color.White,
            textPrimary = Color(0xFF171D18),         // PlayerTextInk
            textSecondary = Color(0xFF171D18).copy(alpha = 0.65f),
            textTertiary = Color(0xFF171D18).copy(alpha = 0.45f),
            controlTint = Color(0xFF171D18),
            progressTrack = Color(0xFF171D18).copy(alpha = 0.16f),
            progressActive = Color(0xFF4E6354),
            playButtonContainer = Color(0xFF4E6354),
            playButtonIcon = Color.White,
            isDark = false,
        )

        val DarkDefault = PlayerDynamicTheme(
            backgroundTop = Color(0xFF18221A),       // Deep muted sage charcoal
            backgroundBottom = Color(0xFF0C0F0C),    // PlayerBackgroundDark
            ambientGlow = Color(0xFF354B3B).copy(alpha = 0.25f),
            surface = Color(0xFF18221A),
            accent = Color(0xFFB5CCB9),              // DarkPrimary
            onAccent = Color(0xFF1C3322),
            textPrimary = Color(0xFFE4EAE3),
            textSecondary = Color(0xFFE4EAE3).copy(alpha = 0.65f),
            textTertiary = Color(0xFFE4EAE3).copy(alpha = 0.42f),
            controlTint = Color(0xFFE4EAE3),
            progressTrack = Color.White.copy(alpha = 0.18f),
            progressActive = Color(0xFFB5CCB9),
            playButtonContainer = Color(0xFFB5CCB9),
            playButtonIcon = Color(0xFF1C3322),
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
