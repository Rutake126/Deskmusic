package com.deckmusic.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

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

private val DarkPrimary = Color(0xFFB5CCB9)
private val DarkOnPrimary = Color(0xFF203527)
private val DarkPrimaryContainer = Color(0xFF374C3D)
private val DarkOnPrimaryContainer = Color(0xFFD0E9D4)

private val DarkSecondary = Color(0xFFC4C7C3)
private val DarkOnSecondary = Color(0xFF2E322F)
private val DarkSecondaryContainer = Color(0xFF444844)
private val DarkOnSecondaryContainer = Color(0xFFE0E3DF)

private val DarkBackground = Color(0xFF101611)
private val DarkOnBackground = Color(0xFFECF3EA)
private val DarkSurface = Color(0xFF101611)
private val DarkOnSurface = Color(0xFFECF3EA)
private val DarkSurfaceVariant = Color(0xFF434843)
private val DarkOnSurfaceVariant = Color(0xFFC3C8C1)
private val DarkSurfaceDim = Color(0xFF101611)
private val DarkSurfaceBright = Color(0xFF363D37)
private val DarkSurfaceContainerLowest = Color(0xFF0B100C)
private val DarkSurfaceContainerLow = Color(0xFF171D18)
private val DarkSurfaceContainer = Color(0xFF1B211C)
private val DarkSurfaceContainerHigh = Color(0xFF252B26)
private val DarkSurfaceContainerHighest = Color(0xFF303631)
private val DarkInverseSurface = Color(0xFFECF3EA)
private val DarkInverseOnSurface = Color(0xFF2B322D)
private val DarkOutline = Color(0xFF8D938C)
private val DarkOutlineVariant = Color(0xFF434843)
private val DarkError = Color(0xFFFFB4AB)
private val DarkOnError = Color(0xFF690005)
private val DarkErrorContainer = Color(0xFF93000A)
private val DarkOnErrorContainer = Color(0xFFFFDAD6)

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

fun darkDeckmusicColorScheme(accent: Color) = DarkColorScheme.copy(
    primary = accent,
    onPrimary = readableOnColor(accent),
    primaryContainer = tonalContainer(accent, DarkSurfaceContainerHighest, 0.30f),
    onPrimaryContainer = readableContainerText(accent, dark = true),
    secondary = tonalNeutral(accent, DarkSecondary, 0.14f),
    onSecondary = readableOnColor(tonalNeutral(accent, DarkSecondary, 0.14f)),
    secondaryContainer = tonalContainer(accent, DarkSecondaryContainer, 0.16f),
    onSecondaryContainer = DarkOnSecondaryContainer,
    surfaceTint = accent,
)

private fun tonalContainer(accent: Color, base: Color, amount: Float): Color =
    lerp(base, accent, amount)

private fun tonalNeutral(accent: Color, neutral: Color, amount: Float): Color =
    lerp(neutral, accent, amount)

private fun readableContainerText(accent: Color, dark: Boolean): Color =
    if (dark) {
        if (accent.luma() > 0.62f) Color(0xFF0B1F13) else DarkOnPrimaryContainer
    } else {
        if (accent.luma() > 0.62f) Color(0xFF1E3225) else Color.White
    }

private fun readableOnColor(color: Color): Color =
    if (color.luma() > 0.62f) Color.Black else Color.White

private fun Color.luma(): Float = 0.299f * red + 0.587f * green + 0.114f * blue
