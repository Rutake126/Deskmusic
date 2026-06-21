package com.deckmusic.app.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves which runtime permission must be requested in order to read local
 * audio media on the current device.
 *
 * On API 33 (Tiramisu) and above, the granular [Manifest.permission.READ_MEDIA_AUDIO]
 * permission is required (Requirement 2.5). On earlier devices the legacy
 * [Manifest.permission.READ_EXTERNAL_STORAGE] permission is requested instead
 * (Requirement 2.6).
 *
 * This class is a stateless utility and is provided as a Hilt [Singleton] so it
 * can be injected into ViewModels or Composable factories without creating a new
 * instance per call.
 */
@Singleton
class PermissionHandler @Inject constructor() {

    /**
     * Returns the manifest permission string that must be granted in order to
     * read local audio on the device whose SDK level is [sdkInt].
     *
     * The parameter is exposed (rather than always reading [Build.VERSION.SDK_INT])
     * so the function remains a pure mapping that can be exercised by property
     * tests across the full range of plausible SDK levels.
     */
    fun requiredAudioPermission(sdkInt: Int = Build.VERSION.SDK_INT): String =
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
}

/**
 * Compose-friendly holder describing the current state of the audio read
 * permission and exposing the actions a UI layer needs in order to request it
 * or send the user to system settings.
 *
 * Instances should be obtained through [rememberAudioPermissionState] rather
 * than being constructed directly. The mutable backing fields are driven by
 * `mutableStateOf` so reads inside Composables participate in recomposition.
 *
 * @property isGranted whether the permission is currently granted to the app.
 * @property shouldShowRationale whether the system recommends showing a
 *  rationale before re-requesting the permission. This is `false` both before
 *  the first prompt and after the user has selected "don't ask again", so it
 *  cannot be used on its own to detect permanent denial.
 */
class AudioPermissionState internal constructor(
    isGranted: Boolean,
    shouldShowRationale: Boolean,
) {
    var isGranted: Boolean by mutableStateOf(isGranted)
        internal set

    var shouldShowRationale: Boolean by mutableStateOf(shouldShowRationale)
        internal set

    internal var requestPermissionAction: () -> Unit = {}
    internal var openAppSettingsAction: () -> Unit = {}

    /**
     * Triggers the system permission prompt for the audio-read permission
     * (Requirement 2.4). When the prompt resolves, the result is dispatched to
     * the `onResult` callback supplied to [rememberAudioPermissionState] and
     * [isGranted] / [shouldShowRationale] are updated accordingly.
     */
    fun requestPermission() = requestPermissionAction()

    /**
     * Sends the user to the application's details page in system settings so
     * they can grant the permission manually after a permanent denial
     * (Requirement 2.9).
     */
    fun openAppSettings() = openAppSettingsAction()
}

class NotificationPermissionState internal constructor(
    isGranted: Boolean,
    shouldShowRationale: Boolean,
) {
    var isGranted: Boolean by mutableStateOf(isGranted)
        internal set

    var shouldShowRationale: Boolean by mutableStateOf(shouldShowRationale)
        internal set

    internal var requestPermissionAction: () -> Unit = {}

    fun requestPermission() = requestPermissionAction()
}

/**
 * Creates and remembers an [AudioPermissionState] bound to the current
 * Composable's lifecycle.
 *
 * The returned state is initialised by querying [ContextCompat.checkSelfPermission]
 * for the permission resolved by [handler] and (when an [Activity] is
 * available) [ActivityCompat.shouldShowRequestPermissionRationale]. Calling
 * [AudioPermissionState.requestPermission] launches the
 * [ActivityResultContracts.RequestPermission] contract; when the user responds,
 * the holder's flags are refreshed and [onResult] is invoked with the granted
 * boolean.
 *
 * @param handler resolves which permission string to request.
 * @param onResult callback invoked once the system prompt resolves; defaults to
 *  a no-op so callers that only care about reading [AudioPermissionState] don't
 *  need to pass anything.
 */
@Composable
fun rememberAudioPermissionState(
    handler: PermissionHandler,
    onResult: (Boolean) -> Unit = {},
): AudioPermissionState {
    val context = LocalContext.current
    val permission = handler.requiredAudioPermission()

    val state = remember(permission) {
        AudioPermissionState(
            isGranted = ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED,
            shouldShowRationale = context.findActivity()?.let { activity ->
                ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
            } ?: false,
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        state.isGranted = granted
        state.shouldShowRationale = context.findActivity()?.let { activity ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        } ?: false
        onResult(granted)
    }

    state.requestPermissionAction = { launcher.launch(permission) }
    state.openAppSettingsAction = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    return state
}

@Composable
fun rememberNotificationPermissionState(
    onResult: (Boolean) -> Unit = {},
): NotificationPermissionState {
    val context = LocalContext.current
    val permission = Manifest.permission.POST_NOTIFICATIONS
    val needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val state = remember(needsRuntimePermission) {
        NotificationPermissionState(
            isGranted = !needsRuntimePermission ||
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED,
            shouldShowRationale = if (needsRuntimePermission) {
                context.findActivity()?.let { activity ->
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
                } ?: false
            } else {
                false
            },
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        state.isGranted = !needsRuntimePermission || granted
        state.shouldShowRationale = if (needsRuntimePermission) {
            context.findActivity()?.let { activity ->
                ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
            } ?: false
        } else {
            false
        }
        onResult(state.isGranted)
    }

    state.requestPermissionAction = {
        if (needsRuntimePermission) launcher.launch(permission) else onResult(true)
    }
    return state
}

/**
 * Walks up the [Context] wrapper chain to locate the hosting [Activity], if any.
 *
 * `LocalContext.current` inside a Composable is typically a `ContextWrapper`
 * around the activity, so a direct cast is unsafe.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
