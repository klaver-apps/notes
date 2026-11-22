/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.presentation.view.note.document.scan

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5),
// `app/…/ui/components/CameraPermission.kt`:
// the permission is asked when the camera opens (the first scan), a refusal shows the state of the
// design (M11 "Camera refused"), whose button opens the settings of the app once the refusal is for
// good; the toast of FairScan is gone.

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Where the access to the camera stands. */
enum class CameraAccess {
    GRANTED,
    /** Not granted yet, or refused once: the app can ask (again). */
    TO_ASK,
    /** Refused for good ("Don't ask again", or refused twice): only the settings can grant it. */
    REFUSED_FOR_GOOD,
}

/**
 * The access after the answer to the request: refused while the system would no longer show its
 * dialog ([showRationale] `false` after a refusal) is refused for good.
 */
fun cameraAccessAfterAnswer(granted: Boolean, showRationale: Boolean): CameraAccess =
    when {
        granted -> CameraAccess.GRANTED
        showRationale -> CameraAccess.TO_ASK
        else -> CameraAccess.REFUSED_FOR_GOOD
    }

private fun hasCameraPermission(context: Context): Boolean {
    val camera = Manifest.permission.CAMERA
    return ContextCompat.checkSelfPermission(context, camera) == PackageManager.PERMISSION_GRANTED
}

private tailrec fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

@Stable
class CameraPermissionState
internal constructor(
    private val context: Context,
    private val launcher: ManagedActivityResultLauncher<String, Boolean>,
) {
    var access by
        mutableStateOf(
            if (hasCameraPermission(context)) CameraAccess.GRANTED else CameraAccess.TO_ASK
        )
        private set

    /** Whether the answer to a request was received since the camera opened. */
    var answered by mutableStateOf(false)
        private set

    val isGranted: Boolean
        get() = access == CameraAccess.GRANTED

    fun request() {
        launcher.launch(Manifest.permission.CAMERA)
    }

    /** Opens the page of the app in the settings of the system, where the camera is granted. */
    fun openSettings() {
        val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    internal fun update(granted: Boolean) {
        answered = true
        val rationale =
            context.activity()?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) ==
                true
        access = cameraAccessAfterAnswer(granted, rationale)
    }

    /** Read again when the screen comes back (granted in the settings meanwhile). */
    internal fun refresh() {
        if (hasCameraPermission(context)) access = CameraAccess.GRANTED
        else if (access == CameraAccess.GRANTED) access = CameraAccess.TO_ASK
    }
}

/**
 * The access to the camera, asked at once when it is not granted (the camera opens: the first scan
 * asks for it, never the start of the app).
 */
@Composable
fun rememberCameraPermissionState(): CameraPermissionState {
    val context = LocalContext.current
    lateinit var state: CameraPermissionState

    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            state.update(granted)
        }

    state = remember { CameraPermissionState(context, launcher) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state.refresh() }
    LaunchedEffect(Unit) { if (!state.isGranted) state.request() }
    return state
}
