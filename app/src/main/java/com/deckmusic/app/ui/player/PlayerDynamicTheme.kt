package com.deckmusic.app.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 播放器全屏界面的动态色彩主题模型（遵循 Apple Music 受控低对比度环境色规范）。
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
    val backgroundScrim: Color = Color.Black.copy(alpha = 0.35f),
    val statusBarColor: Color = Color.Transparent,
    val navigationBarColor: Color = Color.Transparent,
    val contentContrast: Float = 1.0f,
) {
    companion object {
        val Default = PlayerDynamicTheme(
            backgroundTop = Color(0xFFEFF1F4),       // Light gray top
            backgroundBottom = Color(0xFFF0F2F5),    // Light gray bottom
            ambientGlow = Color(0xFF2563EB).copy(alpha = 0.10f), // Soft ambient glow
            surface = Color(0xFFFFFFFF),             // Pure white card
            accent = Color(0xFF2563EB),              // Royal blue
            onAccent = Color.White,
            textPrimary = Color(0xFF111827),         // Deep black
            textSecondary = Color(0xFF111827).copy(alpha = 0.72f),
            textTertiary = Color(0xFF111827).copy(alpha = 0.45f),
            controlTint = Color(0xFF111827),
            progressTrack = Color(0xFF111827).copy(alpha = 0.28f),
            progressActive = Color(0xFF2563EB),
            playButtonContainer = Color(0xFF2563EB),
            playButtonIcon = Color.White,
            isDark = false,
            backgroundScrim = Color.White.copy(alpha = 0.35f),
            statusBarColor = Color.Transparent,
            navigationBarColor = Color.Transparent,
            contentContrast = 1.0f,
        )

        val DarkDefault = PlayerDynamicTheme(
            backgroundTop = Color(0xFF1E242B),       // Restrained dark slate slate
            backgroundBottom = Color(0xFF12171E),    // Harmonious subtle gradient bottom
            ambientGlow = Color(0xFF3B82F6).copy(alpha = 0.10f),
            surface = Color(0xFF1E242B),
            accent = Color(0xFF3B82F6),              // Luminous accent
            onAccent = Color.White,
            textPrimary = Color.White,
            textSecondary = Color.White.copy(alpha = 0.72f),
            textTertiary = Color.White.copy(alpha = 0.45f),
            controlTint = Color.White,
            progressTrack = Color.White.copy(alpha = 0.28f),
            progressActive = Color.White,
            playButtonContainer = Color.White,
            playButtonIcon = Color(0xFF171D18),
            isDark = true,
            backgroundScrim = Color.Black.copy(alpha = 0.35f),
            statusBarColor = Color.Transparent,
            navigationBarColor = Color.Transparent,
            contentContrast = 1.0f,
        )
    }
}

/**
 * 对 [PlayerDynamicTheme] 的所有颜色属性应用平滑过渡动画 (默认 420ms，推荐 360~460ms 区间)，
 * 确保切歌或主题变化时不发生突兀跳色或闪屏。
 */
@Composable
fun animatePlayerDynamicTheme(
    targetTheme: PlayerDynamicTheme,
    durationMillis: Int = 420,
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

    val animatedBackgroundScrim = animateColorAsState(
        targetValue = targetTheme.backgroundScrim,
        animationSpec = animSpec,
        label = "animBackgroundScrim",
    ).value

    val animatedStatusBarColor = animateColorAsState(
        targetValue = targetTheme.statusBarColor,
        animationSpec = animSpec,
        label = "animStatusBarColor",
    ).value

    val animatedNavigationBarColor = animateColorAsState(
        targetValue = targetTheme.navigationBarColor,
        animationSpec = animSpec,
        label = "animNavigationBarColor",
    ).value

    val animatedContentContrast = animateFloatAsState(
        targetValue = targetTheme.contentContrast,
        animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
        label = "animContentContrast",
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
        backgroundScrim = animatedBackgroundScrim,
        statusBarColor = animatedStatusBarColor,
        navigationBarColor = animatedNavigationBarColor,
        contentContrast = animatedContentContrast,
    )
}
