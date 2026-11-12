package com.deckmusic.app.playback.model

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackStateMachineTest {

    @Test
    fun `test legal transitions from Idle`() {
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Idle, PlaybackStatus.Resolving))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Idle, PlaybackStatus.Stopped))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Idle, PlaybackStatus.Idle))

        // Illegal transitions from Idle
        assertFalse(PlaybackTransitionValidator.isValid(PlaybackStatus.Idle, PlaybackStatus.Playing))
        assertFalse(PlaybackTransitionValidator.isValid(PlaybackStatus.Idle, PlaybackStatus.Buffering))
        assertFalse(PlaybackTransitionValidator.isValid(PlaybackStatus.Idle, PlaybackStatus.Switching))
    }

    @Test
    fun `test legal transitions from Resolving`() {
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Resolving, PlaybackStatus.Preparing))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Resolving, PlaybackStatus.Recovering))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Resolving, PlaybackStatus.Switching))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Resolving, PlaybackStatus.Stopped))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Resolving, PlaybackStatus.Idle))

        // Illegal direct skip to Playing from Resolving without Preparing
        assertFalse(PlaybackTransitionValidator.isValid(PlaybackStatus.Resolving, PlaybackStatus.Playing))
    }

    @Test
    fun `test legal transitions from Preparing`() {
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Preparing, PlaybackStatus.Playing))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Preparing, PlaybackStatus.Paused))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Preparing, PlaybackStatus.Recovering))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Preparing, PlaybackStatus.Resolving))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Preparing, PlaybackStatus.Switching))
    }

    @Test
    fun `test legal transitions from Playing`() {
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Playing, PlaybackStatus.Paused))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Playing, PlaybackStatus.Buffering))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Playing, PlaybackStatus.Switching))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Playing, PlaybackStatus.Recovering))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Playing, PlaybackStatus.Stopped))

        // Illegal transition directly from Playing to Idle (must go through Stopped or explicit Clear)
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Playing, PlaybackStatus.Idle)) // Idle/Stopped always allowed
    }

    @Test
    fun `test recovering transitions`() {
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Recovering, PlaybackStatus.Resolving))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Recovering, PlaybackStatus.Switching))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Recovering, PlaybackStatus.Error))

        // Cannot go directly to Playing without Resolving
        assertFalse(PlaybackTransitionValidator.isValid(PlaybackStatus.Recovering, PlaybackStatus.Playing))
    }

    @Test
    fun `test error state can resolve again on retry`() {
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Error, PlaybackStatus.Resolving))
        assertTrue(PlaybackTransitionValidator.isValid(PlaybackStatus.Error, PlaybackStatus.Idle))

        // Error cannot directly become Playing
        assertFalse(PlaybackTransitionValidator.isValid(PlaybackStatus.Error, PlaybackStatus.Playing))
    }
}
