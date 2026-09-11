package com.deckmusic.app.playback.policy

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.deckmusic.app.playback.model.ResolveFailureCause
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class PlaybackFailureClassifierTest {

    @Test
    fun `test network timeout maps to NetworkTimeout`() {
        val timeoutEx = SocketTimeoutException("Read timed out")
        val error = PlaybackException(
            "Playback failed",
            timeoutEx,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )

        val cause = PlaybackFailureClassifier.classifyPlayerError(error)
        assertTrue(cause is ResolveFailureCause.NetworkTimeout)
    }

    @Test
    fun `test dns failure maps to NetworkTemporary`() {
        val dnsEx = UnknownHostException("Unable to resolve host")
        val error = PlaybackException(
            "Playback failed",
            dnsEx,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )

        val cause = PlaybackFailureClassifier.classifyPlayerError(error)
        assertTrue(cause is ResolveFailureCause.NetworkTemporary)
    }

    @Test
    fun `test 403 with token and not yet re-resolved maps to StaleUrl`() {
        val httpEx = HttpDataSource.InvalidResponseCodeException(
            403,
            null,
            null,
            emptyMap(),
            DataSpec(android.net.Uri.EMPTY),
            ByteArray(0),
        )
        val error = PlaybackException(
            "HTTP 403 Forbidden",
            httpEx,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )

        val signedUri = "https://m10.music.126.net/20231010/sign=abcdef12345/song.mp3"
        val cause = PlaybackFailureClassifier.classifyPlayerError(
            error = error,
            currentPlayableUri = signedUri,
            isFromCache = true,
            alreadyReResolvedInThisAttempt = false,
        )

        assertTrue(cause is ResolveFailureCause.StaleUrl)
        assertEquals(signedUri, (cause as ResolveFailureCause.StaleUrl).url)
        assertEquals(403, cause.statusCode)
    }

    @Test
    fun `test 403 when already re-resolved does not map to StaleUrl preventing loop`() {
        val httpEx = HttpDataSource.InvalidResponseCodeException(
            403,
            null,
            null,
            emptyMap(),
            DataSpec(android.net.Uri.EMPTY),
            ByteArray(0),
        )
        val error = PlaybackException(
            "HTTP 403 Forbidden",
            httpEx,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )

        val signedUri = "https://m10.music.126.net/20231010/sign=abcdef12345/song.mp3"
        val cause = PlaybackFailureClassifier.classifyPlayerError(
            error = error,
            currentPlayableUri = signedUri,
            isFromCache = false,
            alreadyReResolvedInThisAttempt = true, // 已经重新解析过一次了
        )

        // 绝不循环标记为 StaleUrl，避免死循环
        assertEquals(ResolveFailureCause.HttpForbidden, cause)
    }

    @Test
    fun `test server 503 maps to ServerError`() {
        val httpEx = HttpDataSource.InvalidResponseCodeException(
            503,
            null,
            null,
            emptyMap(),
            DataSpec(android.net.Uri.EMPTY),
            ByteArray(0),
        )
        val error = PlaybackException(
            "HTTP 503 Service Unavailable",
            httpEx,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )

        val cause = PlaybackFailureClassifier.classifyPlayerError(error)
        assertTrue(cause is ResolveFailureCause.ServerError)
        assertEquals(503, (cause as ResolveFailureCause.ServerError).statusCode)
    }
}
