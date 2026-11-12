package com.deckmusic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.deckmusic.app.ui.DeckmusicRoot
import com.deckmusic.app.ui.theme.AppThemeMode
import com.deckmusic.app.ui.theme.DeckmusicTheme
import com.deckmusic.app.ui.theme.ThemeSettingsStore
import dagger.hilt.android.AndroidEntryPoint
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Single activity that hosts the entire Compose UI tree (Requirement 14.1, 14.2).
 *
 * Annotated with [AndroidEntryPoint] so Hilt can inject dependencies into this
 * activity and any [androidx.lifecycle.ViewModel] obtained via `hiltViewModel()`
 * within its Compose tree (Requirement 1.8).
 *
 * Edge-to-edge layout is enabled in [onCreate] via
 * `WindowCompat.setDecorFitsSystemWindows(window, false)` (Requirement 10.6); the
 * Compose tree is responsible for applying the appropriate window-insets padding.
 *
 * The Compose content is the [DeckmusicRoot] composable wrapped in
 * [DeckmusicTheme], which together provide navigation, theming, and the
 * persistent mini-player (Requirement 14.2).
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Enable edge-to-edge layout; the Compose tree handles window insets.
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            val themeSettingsStore = remember { ThemeSettingsStore(applicationContext) }
            val themeSettings by themeSettingsStore.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (themeSettings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }
            DeckmusicTheme(
                darkTheme = useDarkTheme,
                dynamicColor = themeSettings.dynamicColor,
                accentColor = themeSettings.accentColor.color,
                monetColorSource = themeSettings.monetColorSource,
                seedColor = Color(themeSettings.imageSeedColorArgb ?: themeSettings.customSeedColorArgb),
            ) {
                DeckmusicRoot(
                    themeSettings = themeSettings,
                    onThemeModeChange = themeSettingsStore::setThemeMode,
                    onAccentColorChange = themeSettingsStore::setAccentColor,
                    onMonetColorSourceChange = themeSettingsStore::setMonetColorSource,
                    onCustomSeedColorChange = themeSettingsStore::setCustomSeedColor,
                    onImageSeedColorChange = themeSettingsStore::setImageSeedColor,
                    onLockScreenEnabledChange = themeSettingsStore::setLockScreenEnabled,
                    onNotificationStyleChange = themeSettingsStore::setNotificationStyle,
                    onAppleMusicStyleCoverChange = themeSettingsStore::setAppleMusicStyleCoverEnabled,
                    onBlurredPlayerBackgroundChange = themeSettingsStore::setBlurredPlayerBackgroundEnabled,
                )
            }
        }
    }
}
