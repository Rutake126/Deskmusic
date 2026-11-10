package com.deckmusic.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color.TRANSPARENT
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Internal helper that returns a Material You dynamic [ColorScheme]. This is
 * factored out behind [RequiresApi] so the API-level guard in
 * [chooseColorScheme] is honored at compile time. Callers must ensure
 * `Build.VERSION.SDK_INT >= Build.VERSION_CODES.S` (API 31).
 */
@RequiresApi(Build.VERSION_CODES.S)
private fun dynamicScheme(context: Context, darkTheme: Boolean): ColorScheme =
    if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

/**
 * Selects the appropriate Material 3 [ColorScheme] for the given runtime
 * conditions.
 *
 * This is a pure function of its inputs (no Composable state, no side effects)
 * so it can be exercised directly by Property 17 without spinning up a Compose
 * tree. The selection follows Requirement 10:
 *
 * - When `sdkInt >= 31` AND `dynamicEnabled`: returns the Material You dynamic
 *   scheme (`dynamicDarkColorScheme` / `dynamicLightColorScheme`) selected by
 *   [darkTheme] (Requirement 10.2).
 * - Otherwise: returns the built-in [DarkColorScheme] / [LightColorScheme]
 *   selected by [darkTheme] (Requirement 10.1, 10.3, 10.4, 10.5).
 *
 * @param sdkInt the API level to check against (typically `Build.VERSION.SDK_INT`)
 * @param dynamicEnabled whether dynamic color is allowed by the caller
 * @param darkTheme whether the dark variant should be used
 * @param context the [Context] required by the dynamic-color factories; only
 *   used when the dynamic branch is selected
 */
fun chooseColorScheme(
    sdkInt: Int,
    dynamicEnabled: Boolean,
    darkTheme: Boolean,
    accentColor: Color = AccentColorPreset.ROYAL_BLUE.color,
    context: Context,
): ColorScheme {
    if (sdkInt >= Build.VERSION_CODES.S && dynamicEnabled) {
        val scheme = dynamicScheme(context, darkTheme)
        return if (darkTheme) {
            scheme
        } else {
            scheme.copy(
                background = Color(0xFFFFFFFF),
                surface = Color(0xFFFFFFFF),
                surfaceContainer = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFFFFFFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerHigh = Color(0xFFFFFFFF),
                surfaceContainerHighest = Color(0xFFFFFFFF),
                surfaceTint = Color.Transparent,
            )
        }
    }
    return if (darkTheme) {
        darkDeckmusicColorScheme(accentColor)
    } else {
        lightDeckmusicColorScheme(accentColor)
    }
}

fun chooseMonetColorScheme(
    sdkInt: Int,
    monetColorSource: MonetColorSource,
    darkTheme: Boolean,
    seedColor: Color,
    fallbackAccentColor: Color,
    context: Context,
): ColorScheme {
    if (sdkInt >= Build.VERSION_CODES.S && monetColorSource == MonetColorSource.WALLPAPER) {
        val scheme = dynamicScheme(context, darkTheme)
        return if (darkTheme) {
            scheme
        } else {
            scheme.copy(
                background = Color(0xFFFFFFFF),
                surface = Color(0xFFFFFFFF),
                surfaceContainer = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFFFFFFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerHigh = Color(0xFFFFFFFF),
                surfaceContainerHighest = Color(0xFFFFFFFF),
                surfaceTint = Color.Transparent,
            )
        }
    }
    val accent = when (monetColorSource) {
        MonetColorSource.SEED,
        MonetColorSource.IMAGE -> seedColor
        MonetColorSource.WALLPAPER,
        MonetColorSource.OFF -> fallbackAccentColor
    }
    return if (darkTheme) {
        darkDeckmusicColorScheme(accent)
    } else {
        lightDeckmusicColorScheme(accent)
    }
}

/**
 * Walks up a possibly wrapped [Context] chain to find the hosting [Activity].
 * Returns `null` when the [Context] is detached from any activity (for example
 * in `@Preview` rendering).
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Root theme wrapper for Deckmusic.
 *
 * Resolves a [ColorScheme] via [chooseColorScheme], wires it into a
 * [MaterialTheme] together with the Deckmusic [Typography], and synchronizes
 * the system bar appearance with [darkTheme] so status- and navigation-bar
 * icons remain legible against the chosen surface (Requirement 10.7).
 *
 * @param darkTheme follows the system setting by default (Requirement 10.4, 10.5)
 * @param dynamicColor opt-in switch for Material You dynamic color
 * @param content the Compose content to render under this theme
 */
@Composable
fun DeckmusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    accentColor: Color = AccentColorPreset.ROYAL_BLUE.color,
    monetColorSource: MonetColorSource = if (dynamicColor) MonetColorSource.WALLPAPER else MonetColorSource.OFF,
    seedColor: Color = accentColor,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = chooseMonetColorScheme(
        sdkInt = Build.VERSION.SDK_INT,
        monetColorSource = monetColorSource,
        darkTheme = darkTheme,
        seedColor = seedColor,
        fallbackAccentColor = accentColor,
        context = context,
    )
    val useDarkStatusBarIcons = colorScheme.background.luminance() > 0.5f
    val useDarkNavigationBarIcons = colorScheme.background.luminance() > 0.5f

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = context.findActivity()
            if (activity != null) {
                val window = activity.window
                window.statusBarColor = TRANSPARENT
                window.navigationBarColor = TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = useDarkStatusBarIcons
                    isAppearanceLightNavigationBars = useDarkNavigationBarIcons
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
