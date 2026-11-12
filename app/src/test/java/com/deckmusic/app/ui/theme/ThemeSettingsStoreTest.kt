package com.deckmusic.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.unit.dp
import com.deckmusic.app.ui.components.AlbumArtShapeTokens
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ThemeSettingsStoreTest {

    private val sharedPrefsMap = mutableMapOf<String, Any?>()
    private lateinit var mockPrefs: SharedPreferences
    private lateinit var mockEditor: SharedPreferences.Editor
    private lateinit var mockContext: Context

    @BeforeEach
    fun setUp() {
        sharedPrefsMap.clear()
        mockPrefs = mockk(relaxed = true)
        mockEditor = mockk(relaxed = true)
        mockContext = mockk(relaxed = true)

        every { mockContext.applicationContext } returns mockContext
        every { mockContext.getSharedPreferences(any(), any()) } returns mockPrefs

        every { mockPrefs.edit() } returns mockEditor

        every { mockPrefs.getString(any(), any()) } answers {
            val key = firstArg<String>()
            val fallback = secondArg<String?>()
            (sharedPrefsMap[key] as? String) ?: fallback
        }
        every { mockPrefs.getBoolean(any(), any()) } answers {
            val key = firstArg<String>()
            val fallback = secondArg<Boolean>()
            (sharedPrefsMap[key] as? Boolean) ?: fallback
        }
        every { mockPrefs.getInt(any(), any()) } answers {
            val key = firstArg<String>()
            val fallback = secondArg<Int>()
            (sharedPrefsMap[key] as? Int) ?: fallback
        }

        every { mockEditor.putString(any(), any()) } answers {
            sharedPrefsMap[firstArg()] = secondArg<String?>()
            mockEditor
        }
        every { mockEditor.putBoolean(any(), any()) } answers {
            sharedPrefsMap[firstArg()] = secondArg<Boolean>()
            mockEditor
        }
        every { mockEditor.putInt(any(), any()) } answers {
            sharedPrefsMap[firstArg()] = secondArg<Int>()
            mockEditor
        }
        every { mockEditor.apply() } answers { }
    }

    @Test
    fun `default appleMusicStyleCoverEnabled is false on fresh install`() {
        val store = ThemeSettingsStore(mockContext)
        val initialSettings = store.settings.value

        assertFalse(initialSettings.appleMusicStyleCoverEnabled)
    }

    @Test
    fun `enabling apple music style cover updates state flow and persists in shared preferences`() {
        val store = ThemeSettingsStore(mockContext)

        store.setAppleMusicStyleCoverEnabled(true)
        assertTrue(store.settings.value.appleMusicStyleCoverEnabled)
        assertEquals(true, sharedPrefsMap["apple_music_style_cover"])

        store.setAppleMusicStyleCoverEnabled(false)
        assertFalse(store.settings.value.appleMusicStyleCoverEnabled)
        assertEquals(false, sharedPrefsMap["apple_music_style_cover"])
    }

    @Test
    fun `reconstructing ThemeSettingsStore preserves persisted apple music style cover setting`() {
        val store1 = ThemeSettingsStore(mockContext)
        store1.setAppleMusicStyleCoverEnabled(true)

        // Simulate app restart by creating a new store instance with existing preferences
        val store2 = ThemeSettingsStore(mockContext)
        assertTrue(store2.settings.value.appleMusicStyleCoverEnabled)
    }

    @Test
    fun `legacy preferences without apple_music_style_cover key safely defaults to false`() {
        sharedPrefsMap["theme_mode"] = AppThemeMode.DARK.name
        sharedPrefsMap["lock_screen"] = true
        // Note: "apple_music_style_cover" key is absent

        val store = ThemeSettingsStore(mockContext)
        assertFalse(store.settings.value.appleMusicStyleCoverEnabled)
        assertEquals(AppThemeMode.DARK, store.settings.value.themeMode)
    }

    @Test
    fun `default blurredPlayerBackgroundEnabled is false on fresh install`() {
        val store = ThemeSettingsStore(mockContext)
        val initialSettings = store.settings.value

        assertFalse(initialSettings.blurredPlayerBackgroundEnabled)
    }

    @Test
    fun `enabling blurred player background updates state flow and persists in shared preferences`() {
        val store = ThemeSettingsStore(mockContext)

        store.setBlurredPlayerBackgroundEnabled(true)
        assertTrue(store.settings.value.blurredPlayerBackgroundEnabled)
        assertEquals(true, sharedPrefsMap["blurred_player_background_enabled"])

        store.setBlurredPlayerBackgroundEnabled(false)
        assertFalse(store.settings.value.blurredPlayerBackgroundEnabled)
        assertEquals(false, sharedPrefsMap["blurred_player_background_enabled"])
    }

    @Test
    fun `reconstructing ThemeSettingsStore preserves persisted blurred player background setting`() {
        val store1 = ThemeSettingsStore(mockContext)
        store1.setBlurredPlayerBackgroundEnabled(true)

        val store2 = ThemeSettingsStore(mockContext)
        assertTrue(store2.settings.value.blurredPlayerBackgroundEnabled)
    }

    @Test
    fun `album art shape tokens match Apple Music visual specification`() {
        assertEquals(24.dp, AlbumArtShapeTokens.FullPlayerCornerRadius)
        assertEquals(12.dp, AlbumArtShapeTokens.MiniPlayerCornerRadius)
        assertEquals(0.dp, AlbumArtShapeTokens.FullPlayerElevation)
        assertEquals(0.dp, AlbumArtShapeTokens.MiniPlayerElevation)
    }
}
