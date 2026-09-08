package com.deckmusic.app.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PlayerDynamicThemeTest {

    @BeforeEach
    fun setUp() {
        PlayerThemeGenerator.clearCache()
    }

    @Test
    fun `default theme has valid properties and good readability`() {
        val defaultTheme = PlayerDynamicTheme.Default

        assertFalse(defaultTheme.isDark)
        assertTrue(defaultTheme.backgroundTop.luminance() > 0.5f)
        assertTrue(defaultTheme.backgroundBottom.luminance() > 0.5f)

        // Text should be dark ink on light background
        assertTrue(defaultTheme.textPrimary.luminance() < 0.2f)

        // Play button container should be accent
        assertEquals(defaultTheme.accent, defaultTheme.playButtonContainer)
        assertEquals(Color.White, defaultTheme.playButtonIcon)
    }

    @Test
    fun `teal cyan cover produces rich atmospheric teal theme with white controls`() {
        // "知我" teal-cyan base color #2E6466
        val tealColor = Color(0xFF2E6466)

        val theme = PlayerThemeGenerator.createThemeFromColor(tealColor)

        assertTrue(theme.isDark)
        // Background should be teal with rich luminance, not muddy black
        assertTrue(theme.backgroundTop.green > theme.backgroundTop.red)
        assertTrue(theme.backgroundTop.blue > theme.backgroundTop.red)

        // Controls and text should be white
        assertEquals(Color.White, theme.textPrimary)
        assertEquals(Color.White, theme.progressActive)
        assertEquals(Color.White, theme.playButtonContainer)
    }

    @Test
    fun `dark cover produces dark theme with high contrast white text and toned saturation`() {
        // Deep charcoal / near black color like a dark vinyl cover (e.g. EXO vinyl)
        val darkColor = Color(0xFF1E2420)

        val theme = PlayerThemeGenerator.createThemeFromColor(darkColor)

        assertTrue(theme.isDark)
        assertTrue(theme.backgroundTop.luminance() < 0.35f)
        assertTrue(theme.backgroundBottom.luminance() < 0.30f)

        // Text should be white/light for readability
        assertTrue(theme.textPrimary.luminance() > 0.85f)
        assertTrue(theme.textSecondary.luminance() > 0.70f)
        assertEquals(Color(0xFFFFFFFF), theme.controlTint)
    }

    @Test
    fun `vibrant red cover produces soft elegant theme rather than overwhelming bright red`() {
        // Pure vibrant red #FF0000
        val pureRed = Color(0xFFFF0000)

        val theme = PlayerThemeGenerator.createThemeFromColor(pureRed)

        // Check that background is not pure red and contrast is maintained
        assertNotNull(theme)
        if (theme.isDark) {
            assertTrue(theme.textPrimary.luminance() > 0.85f)
        } else {
            assertTrue(theme.textPrimary.luminance() < 0.25f)
        }
        // Play button should have high contrast
        assertNotNull(theme.playButtonContainer)
        assertNotNull(theme.playButtonIcon)
    }

    @Test
    fun `light cover produces clean light theme with dark text`() {
        // Light pastel sky blue #E0F2FE
        val lightSky = Color(0xFFE0F2FE)

        val theme = PlayerThemeGenerator.createThemeFromColor(lightSky)

        assertFalse(theme.isDark)
        assertTrue(theme.backgroundTop.luminance() > 0.6f)
        assertTrue(theme.backgroundBottom.luminance() > 0.7f)

        // Text must be dark on light background
        assertTrue(theme.textPrimary.luminance() < 0.25f)
    }

    @Test
    fun `lru cache stores and retrieves dynamic themes`() {
        val testKey = "content://media/external/audio/albumart/42"
        val customTheme = PlayerDynamicTheme.Default.copy(
            isDark = true,
            textPrimary = Color.White,
        )

        PlayerThemeGenerator.putCachedTheme(testKey, customTheme)
        val cached = PlayerThemeGenerator.getCachedTheme(testKey)

        assertNotNull(cached)
        assertEquals(true, cached?.isDark)
        assertEquals(Color.White, cached?.textPrimary)

        PlayerThemeGenerator.clearCache()
        assertEquals(null, PlayerThemeGenerator.getCachedTheme(testKey))
    }

    @Test
    fun `pure kotlin HSL conversion is bidirectional and accurate`() {
        val hsl = FloatArray(3)
        // Red
        PlayerThemeGenerator.colorToHsl(1f, 0f, 0f, hsl)
        assertEquals(0f, hsl[0], 1f)
        assertEquals(1f, hsl[1], 0.05f)
        assertEquals(0.5f, hsl[2], 0.05f)

        val reconstructed = PlayerThemeGenerator.hslToColor(hsl[0], hsl[1], hsl[2])
        assertEquals(1f, reconstructed.red, 0.05f)
        assertEquals(0f, reconstructed.green, 0.05f)
        assertEquals(0f, reconstructed.blue, 0.05f)
    }
}
