package com.deckmusic.app.service

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Application-scoped holder that owns the lifecycle of a Media3
 * [MediaController] bound to [MusicService].
 *
 * Bridges the gap between the asynchronous `MediaController.Builder.buildAsync()`
 * API (which returns a Guava [ListenableFuture]) and Kotlin coroutines /
 * callers that just want to register a [Player.Listener]:
 *
 * - The async connection is created lazily by [awaitController], so launching
 *   the app does not start [MusicService] before the user interacts with
 *   playback.
 * - [awaitController] returns the connected controller, suspending until the
 *   future completes. Subsequent calls return the cached instance immediately.
 * - [addListener] attaches a [Player.Listener] right away when the controller
 *   is connected, otherwise queues it and flushes the queue once the
 *   connection succeeds.
 * - [release] disposes the controller (or cancels the in-flight future).
 *
 * The async future is bridged to a coroutine via [suspendCancellableCoroutine] +
 * `ListenableFuture.addListener(...)` with [MoreExecutors.directExecutor], so we
 * avoid pulling in the optional `kotlinx-coroutines-guava` artifact.
 *
 * Thread-safety: all mutable state ([controller], [pendingListeners],
 * [released]) is guarded by the holder's intrinsic lock. Listener attachment
 * and `MediaController` release calls happen on the holder's lock too — Media3
 * normally expects calls on the application looper, but since this class is
 * constructed on the main thread by Hilt and `directExecutor` runs the future
 * callback on whichever thread completes the future, callers wanting strict
 * main-thread semantics should still invoke [addListener] from the main
 * thread; the holder remains internally consistent regardless.
 *
 * Requirements: 9.6
 */
@Singleton
class PlayerControllerHolder @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private var future: ListenableFuture<MediaController>? = null

    /** Cached connected controller, populated once the future succeeds. */
    @Volatile
    var controller: MediaController? = null
        private set

    /** Listeners registered before the controller became available. */
    private val pendingListeners: MutableList<Player.Listener> = mutableListOf()

    /** Set to true once [release] has been invoked; further work is a no-op. */
    private var released: Boolean = false

    private fun buildFutureLocked(): ListenableFuture<MediaController> {
        future?.let { return it }
        val token = SessionToken(
            context,
            ComponentName(context, MusicService::class.java),
        )
        val created = MediaController.Builder(context, token).buildAsync()
        future = created

        // Attach a completion listener up-front so any pending listeners queued
        // before someone calls awaitController() still get flushed onto the
        // controller as soon as it connects.
        created.addListener(
            {
                handleFutureCompletion(created)
            },
            MoreExecutors.directExecutor(),
        )
        return created
    }

    /**
     * Returns the connected [MediaController], suspending until the underlying
     * `ListenableFuture` completes.
     *
     * If the controller is already connected, returns the cached instance
     * without suspending. If [release] has been called, throws
     * [IllegalStateException].
     */
    suspend fun awaitController(): MediaController {
        synchronized(this) {
            if (released) {
                throw IllegalStateException("PlayerControllerHolder has been released")
            }
            controller?.let { existing ->
                if (existing.isConnected) return existing
            }
        }

        val activeFuture = synchronized(this) {
            if (released) {
                throw IllegalStateException("PlayerControllerHolder has been released")
            }
            controller?.let { existing ->
                if (existing.isConnected) return existing
            }
            buildFutureLocked()
        }

        return suspendCancellableCoroutine { cont ->
            activeFuture.addListener(
                {
                    try {
                        val c = activeFuture.get()
                        // Make sure pending listeners are flushed before we
                        // hand the controller to the caller. handleFutureCompletion
                        // is idempotent.
                        handleFutureCompletion(activeFuture)
                        cont.resume(c)
                    } catch (t: Throwable) {
                        cont.resumeWithException(t)
                    }
                },
                MoreExecutors.directExecutor(),
            )
            cont.invokeOnCancellation {
                // Cancelling the coroutine should not tear down the shared
                // future; other callers may still be awaiting it. We
                // intentionally do nothing here.
            }
        }
    }

    /**
     * Registers a [Player.Listener] on the controller.
     *
     * If the controller is already connected, the listener is attached
     * immediately. Otherwise the listener is buffered and attached once a later
     * [awaitController] call opens the connection. Calling this after [release]
     * is a no-op.
     */
    fun addListener(listener: Player.Listener) {
        val attachNow: MediaController? = synchronized(this) {
            if (released) return
            val c = controller
            if (c != null && c.isConnected) {
                c
            } else {
                pendingListeners += listener
                null
            }
        }
        attachNow?.addListener(listener)
    }

    /**
     * Releases the underlying [MediaController]. Safe to call multiple times.
     * After release, [awaitController] will throw and [addListener] becomes a
     * no-op. Intended to be invoked by the application lifecycle owner on
     * shutdown.
     */
    fun release() {
        val (toRelease, toCancel) = synchronized(this) {
            if (released) return
            released = true
            pendingListeners.clear()
            val connected = controller
            val inFlight = future
            controller = null
            future = null
            connected to inFlight
        }
        if (toRelease != null) {
            toRelease.release()
        } else {
            // Future may still be in flight — cancel it so the controller is
            // not leaked when it eventually connects.
            toCancel?.cancel(/* mayInterruptIfRunning = */ false)
        }
    }

    /**
     * Idempotent: caches the controller, flushes pending listeners. Invoked
     * from the future's completion listener and (defensively) from
     * [awaitController] right before resuming the coroutine.
     */
    private fun handleFutureCompletion(completedFuture: ListenableFuture<MediaController>) {
        val (c, listenersToAttach) = synchronized(this) {
            if (released) return
            if (future !== completedFuture) return
            if (controller != null) return
            val resolved = try {
                completedFuture.get()
            } catch (t: Throwable) {
                Log.e(TAG, "MediaController connection failed", t)
                return
            }
            controller = resolved
            val drained = pendingListeners.toList()
            pendingListeners.clear()
            resolved to drained
        }
        listenersToAttach.forEach(c::addListener)
    }

    private companion object {
        private const val TAG = "PlayerControllerHolder"
    }
}
