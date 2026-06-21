package com.deckmusic.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.deckmusic.app.data.model.PlaybackSettings
import com.deckmusic.app.di.IoDispatcher
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlaybackSettingsRepositoryImpl @Inject constructor(
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
    private val preferences: DataStore<Preferences>,
) : PlaybackSettingsRepository {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _settings = MutableStateFlow(PlaybackSettings())
    override val settings: StateFlow<PlaybackSettings> = _settings.asStateFlow()

    init {
        scope.launch {
            _settings.value = readSettings()
        }
    }

    override suspend fun setGaplessPlaybackEnabled(enabled: Boolean) {
        update { it.copy(gaplessPlaybackEnabled = enabled) }
    }

    override suspend fun setFadeDurationSeconds(seconds: Int) {
        update { it.copy(fadeDurationSeconds = seconds.coerceIn(MIN_FADE_SECONDS, MAX_FADE_SECONDS)) }
    }

    override suspend fun setVolume(volume: Float) {
        update { it.copy(volume = volume.coerceIn(0f, 1f)) }
    }

    override suspend fun setPlayModeName(name: String) {
        update { it.copy(playModeName = name) }
    }

    override suspend fun setDuckOnTransientLoss(enabled: Boolean) {
        update { it.copy(duckOnTransientLoss = enabled) }
    }

    override suspend fun setLastPlaybackState(songId: Long, positionMs: Long) {
        update { it.copy(lastSongId = songId, lastPositionMs = positionMs.coerceAtLeast(0L)) }
    }

    private suspend fun update(transform: (PlaybackSettings) -> PlaybackSettings) {
        withContext(dispatcher) {
            val next = transform(_settings.value)
            preferences.edit { prefs ->
                prefs[KEY_GAPLESS] = next.gaplessPlaybackEnabled
                prefs[KEY_FADE_SECONDS] = next.fadeDurationSeconds
                prefs[KEY_VOLUME] = next.volume
                prefs[KEY_PLAY_MODE] = next.playModeName
                prefs[KEY_DUCK_ON_TRANSIENT_LOSS] = next.duckOnTransientLoss
                next.lastSongId?.let { prefs[KEY_LAST_SONG_ID] = it }
                prefs[KEY_LAST_POSITION_MS] = next.lastPositionMs
            }
            _settings.value = next
        }
    }

    private suspend fun readSettings(): PlaybackSettings {
        val prefs = preferences.data.first()
        return PlaybackSettings(
            gaplessPlaybackEnabled = prefs[KEY_GAPLESS] ?: true,
            fadeDurationSeconds = (prefs[KEY_FADE_SECONDS] ?: 0)
            .coerceIn(MIN_FADE_SECONDS, MAX_FADE_SECONDS),
            volume = (prefs[KEY_VOLUME] ?: 1.0f).coerceIn(0f, 1f),
            playModeName = prefs[KEY_PLAY_MODE] ?: "LOOP",
            duckOnTransientLoss = prefs[KEY_DUCK_ON_TRANSIENT_LOSS] ?: false,
            lastSongId = prefs[KEY_LAST_SONG_ID],
            lastPositionMs = (prefs[KEY_LAST_POSITION_MS] ?: 0L).coerceAtLeast(0L),
        )
    }

    private companion object {
        val KEY_GAPLESS = booleanPreferencesKey("playback_gapless")
        val KEY_FADE_SECONDS = intPreferencesKey("playback_fade_seconds")
        val KEY_VOLUME = floatPreferencesKey("playback_volume")
        val KEY_PLAY_MODE = stringPreferencesKey("playback_play_mode")
        val KEY_DUCK_ON_TRANSIENT_LOSS = booleanPreferencesKey("playback_duck_on_transient_loss")
        val KEY_LAST_SONG_ID = longPreferencesKey("playback_last_song_id")
        val KEY_LAST_POSITION_MS = longPreferencesKey("playback_last_position_ms")
        const val MIN_FADE_SECONDS = 0
        const val MAX_FADE_SECONDS = 12
    }
}
