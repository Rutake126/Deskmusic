package com.deckmusic.app.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
}

enum class AccentColorPreset(val color: Color, val label: String = "") {
    ROYAL_BLUE(Color(0xFF000000), "经典黑"),
    BLUE(Color(0xFF000000), "经典黑"),
    CYAN(Color(0xFF0284C7), "天青蓝"),
    PURPLE(Color(0xFF7C3AED), "极光紫"),
    GREEN(Color(0xFF059669), "薄荷绿"),
    ORANGE(Color(0xFFEA580C), "活力橙"),
    SILVER(Color(0xFF64748B), "高级灰"),
}

enum class NotificationBarStyle {
    FULL,
    COMPACT,
}

enum class MonetColorSource {
    OFF,
    WALLPAPER,
    SEED,
    IMAGE,
}

data class AppThemeSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val accentColor: AccentColorPreset = AccentColorPreset.ROYAL_BLUE,
    val monetColorSource: MonetColorSource = MonetColorSource.OFF,
    val customSeedColorArgb: Int = 0xFF000000.toInt(),
    val imageSeedColorArgb: Int? = null,
    val lockScreenEnabled: Boolean = true,
    val notificationStyle: NotificationBarStyle = NotificationBarStyle.FULL,
    val appleMusicStyleCoverEnabled: Boolean = false,
    val blurredPlayerBackgroundEnabled: Boolean = false,
) {
    val dynamicColor: Boolean
        get() = monetColorSource == MonetColorSource.WALLPAPER
}

class ThemeSettingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )
    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppThemeSettings> = _settings.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        update { copy(themeMode = mode) }
    }

    fun setAccentColor(accent: AccentColorPreset) {
        update {
            copy(
                accentColor = accent,
                customSeedColorArgb = accent.color.toArgb(),
                monetColorSource = MonetColorSource.OFF,
            )
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        update { copy(monetColorSource = if (enabled) MonetColorSource.WALLPAPER else MonetColorSource.OFF) }
    }

    fun setMonetColorSource(source: MonetColorSource) {
        update { copy(monetColorSource = source) }
    }

    fun setCustomSeedColor(colorArgb: Int) {
        update {
            copy(
                customSeedColorArgb = colorArgb,
                monetColorSource = MonetColorSource.SEED,
            )
        }
    }

    fun setImageSeedColor(colorArgb: Int) {
        update {
            copy(
                imageSeedColorArgb = colorArgb,
                monetColorSource = MonetColorSource.IMAGE,
            )
        }
    }

    fun setLockScreenEnabled(enabled: Boolean) {
        update { copy(lockScreenEnabled = enabled) }
    }

    fun setNotificationStyle(style: NotificationBarStyle) {
        update { copy(notificationStyle = style) }
    }

    fun setAppleMusicStyleCoverEnabled(enabled: Boolean) {
        update { copy(appleMusicStyleCoverEnabled = enabled) }
    }

    fun setBlurredPlayerBackgroundEnabled(enabled: Boolean) {
        update { copy(blurredPlayerBackgroundEnabled = enabled) }
    }

    private fun update(transform: AppThemeSettings.() -> AppThemeSettings) {
        val next = _settings.value.transform()
        preferences.edit()
            .putString(KEY_THEME_MODE, next.themeMode.name)
            .putString(KEY_ACCENT_COLOR, next.accentColor.name)
            .putString(KEY_MONET_COLOR_SOURCE, next.monetColorSource.name)
            .putBoolean(KEY_DYNAMIC_COLOR, next.dynamicColor)
            .putInt(KEY_CUSTOM_SEED_COLOR, next.customSeedColorArgb)
            .putInt(KEY_IMAGE_SEED_COLOR, next.imageSeedColorArgb ?: NO_COLOR)
            .putBoolean(KEY_LOCK_SCREEN, next.lockScreenEnabled)
            .putString(KEY_NOTIFICATION_STYLE, next.notificationStyle.name)
            .putBoolean(KEY_APPLE_MUSIC_STYLE_COVER, next.appleMusicStyleCoverEnabled)
            .putBoolean(KEY_BLURRED_PLAYER_BACKGROUND, next.blurredPlayerBackgroundEnabled)
            .apply()
        _settings.value = next
    }

    private fun readSettings(): AppThemeSettings = AppThemeSettings(
        themeMode = preferences.enumValue(KEY_THEME_MODE, AppThemeMode.SYSTEM),
        accentColor = preferences.enumValue(KEY_ACCENT_COLOR, AccentColorPreset.ROYAL_BLUE),
        monetColorSource = readMonetSource(),
        customSeedColorArgb = preferences.getInt(KEY_CUSTOM_SEED_COLOR, 0xFF2563EB.toInt()),
        imageSeedColorArgb = preferences.getInt(KEY_IMAGE_SEED_COLOR, NO_COLOR)
            .takeUnless { it == NO_COLOR },
        lockScreenEnabled = preferences.getBoolean(KEY_LOCK_SCREEN, true),
        notificationStyle = preferences.enumValue(KEY_NOTIFICATION_STYLE, NotificationBarStyle.FULL),
        appleMusicStyleCoverEnabled = preferences.getBoolean(KEY_APPLE_MUSIC_STYLE_COVER, false),
        blurredPlayerBackgroundEnabled = preferences.getBoolean(KEY_BLURRED_PLAYER_BACKGROUND, false),
    )

    private fun readMonetSource(): MonetColorSource {
        val explicit = preferences.enumValueOrNull<MonetColorSource>(KEY_MONET_COLOR_SOURCE)
        if (explicit != null) return explicit
        return if (preferences.getBoolean(KEY_DYNAMIC_COLOR, false)) {
            MonetColorSource.WALLPAPER
        } else {
            MonetColorSource.OFF
        }
    }

    private inline fun <reified T : Enum<T>> android.content.SharedPreferences.enumValue(
        key: String,
        fallback: T,
    ): T {
        val raw = getString(key, null) ?: return fallback
        return enumValues<T>().firstOrNull { it.name == raw } ?: fallback
    }

    private inline fun <reified T : Enum<T>> android.content.SharedPreferences.enumValueOrNull(
        key: String,
    ): T? {
        val raw = getString(key, null) ?: return null
        return enumValues<T>().firstOrNull { it.name == raw }
    }

    private companion object {
        const val PREFS_NAME = "deckmusic_theme_settings"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_ACCENT_COLOR = "accent_color"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_MONET_COLOR_SOURCE = "monet_color_source"
        const val KEY_CUSTOM_SEED_COLOR = "custom_seed_color"
        const val KEY_IMAGE_SEED_COLOR = "image_seed_color"
        const val KEY_LOCK_SCREEN = "lock_screen"
        const val KEY_NOTIFICATION_STYLE = "notification_style"
        const val KEY_APPLE_MUSIC_STYLE_COVER = "apple_music_style_cover"
        const val KEY_BLURRED_PLAYER_BACKGROUND = "blurred_player_background_enabled"
        const val NO_COLOR = 0
    }
}

private fun Color.toArgb(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(),
    (red * 255).toInt(),
    (green * 255).toInt(),
    (blue * 255).toInt(),
)
