package com.deckmusic.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

object MotionDuration {
    const val PageEnter = 260
    const val PageExit = 180
    const val BottomSheetEnter = 340
    const val BottomSheetExit = 240
    const val ScrimEnter = 180
    const val ScrimExit = 140
    const val PlayPauseFeedback = 160
    const val ListSelection = 220
    const val LyricsLineSwitch = 320
    const val ModeSwitch = 220
    const val AmbientLoop = 20_000
}

object MotionEasing {
    val Page: Easing = FastOutSlowInEasing
    val ListSelection: Easing = FastOutSlowInEasing
    val LyricsLineSwitch: Easing = FastOutSlowInEasing
    val PlayPauseFeedback: Easing = LinearOutSlowInEasing
    val Ambient: Easing = LinearEasing

    // Material emphasized decelerate approximation: strong start, soft arrival.
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
}

object MotionSpec {
    fun <T> pageEnter(delayMillis: Int = 0): TweenSpec<T> = tween(
        durationMillis = MotionDuration.PageEnter,
        delayMillis = delayMillis,
        easing = MotionEasing.Page,
    )

    fun <T> pageExit(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.PageExit,
        easing = MotionEasing.Page,
    )

    fun <T> bottomSheetEnter(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.BottomSheetEnter,
        easing = MotionEasing.EmphasizedDecelerate,
    )

    fun <T> bottomSheetExit(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.BottomSheetExit,
        easing = MotionEasing.EmphasizedDecelerate,
    )

    fun <T> scrimEnter(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.ScrimEnter,
        easing = MotionEasing.Page,
    )

    fun <T> scrimExit(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.ScrimExit,
        easing = MotionEasing.Page,
    )

    fun <T> playPauseFeedback(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.PlayPauseFeedback,
        easing = MotionEasing.PlayPauseFeedback,
    )

    fun <T> listSelection(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.ListSelection,
        easing = MotionEasing.ListSelection,
    )

    fun <T> lyricsLineSwitch(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.LyricsLineSwitch,
        easing = MotionEasing.LyricsLineSwitch,
    )

    fun <T> modeSwitch(): TweenSpec<T> = tween(
        durationMillis = MotionDuration.ModeSwitch,
        easing = MotionEasing.Page,
    )
}
