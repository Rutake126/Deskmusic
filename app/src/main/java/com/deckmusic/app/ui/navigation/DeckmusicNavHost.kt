package com.deckmusic.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navOptions
import com.deckmusic.app.ui.library.LibraryScreen
import com.deckmusic.app.ui.library.LibraryViewModel
import com.deckmusic.app.ui.player.PlayerViewModel
import com.deckmusic.app.ui.settings.SettingsScreen
import com.deckmusic.app.ui.theme.AccentColorPreset
import com.deckmusic.app.ui.theme.AppThemeMode
import com.deckmusic.app.ui.theme.AppThemeSettings
import com.deckmusic.app.ui.theme.MonetColorSource
import com.deckmusic.app.ui.theme.NotificationBarStyle
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.sources.emptyGlassSource

/**
 * Top-level navigation host for Deckmusic.
 *
 * Defines the primary routes used by the bottom navigation bar.
 *
 * Library and Player ViewModels are provided by the app root so the library list, mini player,
 * and full player share the same scanned songs and playback queue.
 */
@Composable
fun DeckmusicNavHost(
    navController: NavHostController,
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    themeSettings: AppThemeSettings,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAccentColorChange: (AccentColorPreset) -> Unit,
    onMonetColorSourceChange: (MonetColorSource) -> Unit,
    onCustomSeedColorChange: (Int) -> Unit,
    onImageSeedColorChange: (Int) -> Unit,
    onLockScreenEnabledChange: (Boolean) -> Unit,
    onNotificationStyleChange: (NotificationBarStyle) -> Unit,
    onAppleMusicStyleCoverChange: (Boolean) -> Unit = {},
    onBlurredPlayerBackgroundChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    onSettingsSubPageChange: (Boolean) -> Unit = {},
) {
    NavHost(
        navController = navController,
        startDestination = NavRoutes.LIBRARY,
        modifier = modifier,
    ) {
        composable(NavRoutes.LIBRARY) {
            LibraryScreen(
                viewModel = libraryViewModel,
                playerViewModel = playerViewModel,
            )
        }
        composable(NavRoutes.EXPLORE) {
            com.deckmusic.app.ui.explore.ExploreScreen(
                playerViewModel = playerViewModel,
            )
        }
        composable(NavRoutes.SETTINGS) {
            SettingsScreen(
                themeSettings = themeSettings,
                onThemeModeChange = onThemeModeChange,
                onAccentColorChange = onAccentColorChange,
                onMonetColorSourceChange = onMonetColorSourceChange,
                onCustomSeedColorChange = onCustomSeedColorChange,
                onImageSeedColorChange = onImageSeedColorChange,
                onLockScreenEnabledChange = onLockScreenEnabledChange,
                onNotificationStyleChange = onNotificationStyleChange,
                onAppleMusicStyleCoverChange = onAppleMusicStyleCoverChange,
                onBlurredPlayerBackgroundChange = onBlurredPlayerBackgroundChange,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(NavRoutes.LIBRARY) {
                            launchSingleTop = true
                        }
                    }
                },
                onSubPageChange = onSettingsSubPageChange,
            )
        }
    }
}
