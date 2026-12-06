package com.klaver.notes.presentation.view.note.document.scan

// TEMPORARY, A33 of 21b: variants of the closing of the camera read from files/camera-variant.
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.camera.core.Camera
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object NativeLogFilter {
    @JvmStatic external fun install()
}

internal object CameraVariant {
    var flags: Set<String> = emptySet()
    var unbindBeforeClose: (() -> Unit)? = null
    private var silenced = false

    fun load(context: Context) {
        flags =
            runCatching {
                    File(context.filesDir, "camera-variant")
                        .readText()
                        .trim()
                        .split(",")
                        .filter { it.isNotBlank() }
                        .toSet()
                }
                .getOrDefault(emptySet())
        CameraLog.d { "VARIANT flags $flags" }
        if (has("silence") && !silenced) {
            System.load(File(context.filesDir, "libsilence.so").absolutePath)
            NativeLogFilter.install()
            silenced = true
            CameraLog.d("VARIANT native log filter installed")
        }
    }

    fun has(flag: String) = flag in flags

    /** The closing of the camera in the variant asked for. */
    fun unbind(
        provider: ProcessCameraProvider,
        controller: CameraCaptureController,
        executor: java.util.concurrent.ExecutorService,
    ) {
        if (has("clearanalyzer")) {
            controller.analysis?.clearAnalyzer()
            CameraLog.d("VARIANT clearAnalyzer done")
        }
        if (has("analyzerwait")) {
            executor.shutdown()
            val done = executor.awaitTermination(1500, TimeUnit.MILLISECONDS)
            CameraLog.d { "VARIANT analyzer executor terminated: $done" }
        }
        when {
            has("persistent") -> PersistentCamera.close()
            has("unbindfirst") -> CameraLog.d("VARIANT already unbound before the close")
            has("unbindeach") -> {
                controller.analysis?.let { provider.unbind(it) }
                CameraLog.d("VARIANT analysis unbound")
                controller.imageCapture?.let { provider.unbind(it) }
                CameraLog.d("VARIANT capture unbound")
                controller.preview?.let { provider.unbind(it) }
                CameraLog.d("VARIANT preview unbound")
            }
            has("unbindlate") ->
                Handler(Looper.getMainLooper())
                    .postDelayed(
                        {
                            CameraLog.d("VARIANT late unbindAll begin")
                            provider.unbindAll()
                            CameraLog.d("VARIANT late unbindAll end")
                        },
                        1500,
                    )
            has("ownowner") -> {
                controller.ownRegistry?.currentState = Lifecycle.State.DESTROYED
                CameraLog.d("VARIANT own owner destroyed")
            }
            else -> provider.unbindAll()
        }
        if (has("shutdown")) {
            provider.shutdownAsync()
            CameraLog.d("VARIANT shutdownAsync called")
        }
        if (has("gc")) {
            System.gc()
            System.runFinalization()
            System.gc()
            CameraLog.d("VARIANT gc done")
        }
    }
}

/** The use cases kept bound to an owner of their own that is only paused when the camera closes. */
internal object PersistentCamera {
    private var registry: LifecycleRegistry? = null
    val owner =
        object : LifecycleOwner {
            override val lifecycle: Lifecycle
                get() = registry!!
        }
    var camera: Camera? = null
    var preview: Preview? = null
    var analysis: ImageAnalysis? = null
    var capture: ImageCapture? = null
    var controller: CameraCaptureController? = null
    @Volatile var onAnalyze: ((ImageProxy) -> Unit)? = null
    val executor by lazy { Executors.newSingleThreadExecutor() }

    fun ensureRegistry() {
        if (registry == null) registry = LifecycleRegistry(owner)
    }

    fun resume() {
        registry!!.currentState = Lifecycle.State.RESUMED
        CameraLog.d("PERSISTENT owner RESUMED")
    }

    /**
     * The use cases follow the editor: the camera stops when it stops and starts when it starts.
     */
    fun follow(event: Lifecycle.Event) {
        val registry = registry ?: return
        when (event) {
            Lifecycle.Event.ON_STOP -> {
                registry.currentState = Lifecycle.State.CREATED
                CameraLog.d("PERSISTENT owner CREATED (editor stopped)")
            }
            Lifecycle.Event.ON_START ->
                if (preview?.surfaceProvider != null) {
                    registry.currentState = Lifecycle.State.RESUMED
                    CameraLog.d("PERSISTENT owner RESUMED (editor started)")
                }
            else -> Unit
        }
    }

    fun close() {
        CameraLog.d("PERSISTENT close begin")
        registry?.currentState = Lifecycle.State.CREATED
        CameraLog.d("PERSISTENT owner CREATED")
        onAnalyze = null
        preview?.surfaceProvider = null
        CameraLog.d("PERSISTENT preview surface provider cleared")
    }
}
