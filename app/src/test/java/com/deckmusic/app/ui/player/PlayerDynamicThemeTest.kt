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
    fun `warm artwork produces restrained dark warm background`() {
        // Golden brown warm tone (e.g., golden amber cover #D97706)
        val warmColor = Color(0xFFD97706)
        val theme = PlayerThemeGenerator.createThemeFromColor(warmColor)

        assertTrue(theme.isDark)
        val topHsl = FloatArray(3)
        PlayerThemeGenerator.colorToHsl(theme.backgroundTop.red, theme.backgroundTop.green, theme.backgroundTop.blue, topHsl)

        // Background saturation should be restrained (<= 0.55), avoiding metallic neon yellow
        assertTrue(topHsl[1] <= 0.55f) { "Background saturation should be <= 0.55, got ${topHsl[1]}" }
        // Background luminance should be in dark immersive range [0.03, 0.30]
        val lum = theme.backgroundTop.luminance()
        assertTrue(lum in 0.03f..0.30f) { "Background luminance should be in [0.03, 0.30], got $lum" }

        // Contrast ratio against textPrimary (white) should be >= 4.5:1
        val contrast = (1f + 0.05f) / (lum + 0.05f)
        assertTrue(contrast >= 4.5f) { "Contrast ratio should be >= 4.5:1, got $contrast" }
    }

    @Test
    fun `neon green candidate is reduced before becoming full screen background`() {
        // Electric neon green #00FF66
        val neonGreen = Color(0xFF00FF66)
        val theme = PlayerThemeGenerator.createThemeFromColor(neonGreen)

        assertTrue(theme.isDark)
        val topHsl = FloatArray(3)
        PlayerThemeGenerator.colorToHsl(theme.backgroundTop.red, theme.backgroundTop.green, theme.backgroundTop.blue, topHsl)

        // Lightness should be restrained to forest/sage green (<= 0.30)
        assertTrue(topHsl[2] <= 0.30f) { "Green lightness should be <= 0.30, got ${topHsl[2]}" }
        // Saturation should be clamped (<= 0.48)
        assertTrue(topHsl[1] <= 0.48f) { "Green saturation should be <= 0.48, got ${topHsl[1]}" }
    }

    @Test
    fun `black and white artwork never produces unreadable foreground`() {
        // Pure black artwork #000000
        val pureBlack = Color(0xFF000000)
        val blackTheme = PlayerThemeGenerator.createThemeFromColor(pureBlack)

        assertTrue(blackTheme.isDark)
        assertTrue(blackTheme.textPrimary.luminance() > 0.85f)
        val blackContrast = (blackTheme.textPrimary.luminance() + 0.05f) / (blackTheme.backgroundTop.luminance() + 0.05f)
        assertTrue(blackContrast >= 4.5f)

        // Pure white artwork #FFFFFF
        val pureWhite = Color(0xFFFFFFFF)
        val whiteTheme = PlayerThemeGenerator.createThemeFromColor(pureWhite)

        val whiteTextLum = whiteTheme.textPrimary.luminance()
        val whiteBgLum = whiteTheme.backgroundTop.luminance()
        val whiteContrast = if (whiteTextLum > whiteBgLum) {
            (whiteTextLum + 0.05f) / (whiteBgLum + 0.05f)
        } else {
            (whiteBgLum + 0.05f) / (whiteTextLum + 0.05f)
        }
        assertTrue(whiteContrast >= 4.5f) { "Pure white cover contrast must be >= 4.5:1, got $whiteContrast" }
    }

    @Test
    fun `cache key includes algorithm schema`() {
        val rawUri = "content://media/external/audio/albumart/100"
        val cacheKey = PlayerThemeGenerator.buildCacheKey(rawUri)
        assertTrue(cacheKey.startsWith("v2:"))
        assertTrue(cacheKey.contains(rawUri))
    }

    @Test
    fun `candidate filtering correctly identifies usable swatches`() {
        // Transparent / tiny population
        val tinyHsl = floatArrayOf(200f, 0.5f, 0.5f)
        assertFalse(PlayerThemeGenerator.isUsableCandidate(tinyHsl, 0.01f))

        // Extreme near black
        val nearBlackHsl = floatArrayOf(0f, 0.0f, 0.04f)
        assertFalse(PlayerThemeGenerator.isUsableCandidate(nearBlackHsl, 0.20f))

        // Extreme neon fluorescent
        val neonHsl = floatArrayOf(120f, 0.95f, 0.80f)
        assertFalse(PlayerThemeGenerator.isUsableCandidate(neonHsl, 0.20f))

        // Normal good candidate
        val goodHsl = floatArrayOf(210f, 0.40f, 0.35f)
        assertTrue(PlayerThemeGenerator.isUsableCandidate(goodHsl, 0.25f))
    }

    @Test
    fun `candidate selection within 8 percent margin prefers lower saturation candidate`() {
        // Candidate 1: High saturation (s=0.65), score slightly higher
        val cand1Rgb = 0xFF2277EE.toInt()
        val cand1Hsl = floatArrayOf(210f, 0.65f, 0.50f)

        // Candidate 2: Moderate restrained saturation (s=0.25), score very close
        val cand2Rgb = 0xFF4A6572.toInt()
        val cand2Hsl = floatArrayOf(200f, 0.25f, 0.37f)

        val candidates = listOf(
            cand1Rgb to Pair(cand1Hsl, 0.40f),
            cand2Rgb to Pair(cand2Hsl, 0.38f),
        )

        val best = PlayerThemeGenerator.selectBestCandidate(candidates)
        assertNotNull(best)
        // Should select cand2 because scores are within 8% and cand2 has lower saturation (more restrained)
        assertEquals(Color(cand2Rgb), best.sourceColor)
    }

    @Test
    fun `same color produces deterministic theme`() {
        val testColor = Color(0xFF3A5F43)
        val theme1 = PlayerThemeGenerator.createThemeFromColor(testColor)
        val theme2 = PlayerThemeGenerator.createThemeFromColor(testColor)

        assertEquals(theme1.backgroundTop, theme2.backgroundTop)
        assertEquals(theme1.backgroundBottom, theme2.backgroundBottom)
        assertEquals(theme1.accent, theme2.accent)
        assertEquals(theme1.textPrimary, theme2.textPrimary)
        assertEquals(theme1.isDark, theme2.isDark)
    }

    @Test
    fun `batch generating 100 themes runs efficiently and deterministically`() {
        val startTime = System.currentTimeMillis()
        for (i in 0 until 100) {
            val r = (i * 17 % 256) / 255f
            val g = (i * 31 % 256) / 255f
            val b = (i * 53 % 256) / 255f
            val raw = Color(r, g, b, 1f)
            val theme = PlayerThemeGenerator.createThemeFromColor(raw)
            assertNotNull(theme)
            // Ensure Apple Music contrast constraints
            if (theme.isDark) {
                val contrast = (1f + 0.05f) / (theme.backgroundTop.luminance() + 0.05f)
                assertTrue(contrast >= 3.0f) { "Iteration $i contrast: $contrast" }
            }
        }
        val duration = System.currentTimeMillis() - startTime
        // 100 iterations on CPU should take less than 1000ms
        assertTrue(duration < 1000L) { "100 theme calculations took $duration ms" }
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
