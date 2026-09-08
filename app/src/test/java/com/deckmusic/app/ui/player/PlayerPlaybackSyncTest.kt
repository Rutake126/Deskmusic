package com.deckmusic.app.ui.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlayerPlaybackSyncTest {

    @Test
    fun `nextPlayMode cycles correctly through LOOP SINGLE SHUFFLE`() {
        assertEquals(PlayMode.SINGLE, PlayerViewModel.nextPlayMode(PlayMode.LOOP))
        assertEquals(PlayMode.SHUFFLE, PlayerViewModel.nextPlayMode(PlayMode.SINGLE))
        assertEquals(PlayMode.LOOP, PlayerViewModel.nextPlayMode(PlayMode.SHUFFLE))
    }
}
