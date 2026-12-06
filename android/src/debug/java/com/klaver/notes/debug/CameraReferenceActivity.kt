package com.klaver.notes.debug

import android.annotation.SuppressLint
import android.graphics.ImageFormat
import android.media.ImageReader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.util.concurrent.Executors

/**
 * A reference for A33 of 21b, debug builds only, driven by adb: the same use cases as the camera of
 * the documents (preview, analysis, capture, in 4:3) bound the plainest way, or an `ImageReader`
 * alone, opened and closed, to see whether the `ConsumerBase … abandonLocked: ConsumerBase is
 * abandoned!` lines of the journal come from Notes or from the system.
 *
 * ```
 * adb shell am start -n com.klaver.notes/.debug.CameraReferenceActivity \
 *   --es mode camerax --es use preview,analysis,capture --es close unbindAll --ei hold 3000
 * ```
 *
 * `mode`: `camerax` (default) or `reader` (three `ImageReader`s of the sizes of CameraX, closed);
 * `use`: the use cases among `preview`, `analysis`, `capture`; `close`: `finish` (the owner is
 * destroyed, CameraX unbinds), `unbindAll`, `unbind-each`, `shutdown` (unbindAll then
 * `shutdownAsync`), `clear-analyzer` (clearAnalyzer, then unbindAll), `own-owner` (bound to an
 * owner of its own, destroyed by hand); `owner`: `activity` (default) or `own`; `analysis-format`:
 * `rgba` (default) or `yuv`; `photo`: `true` takes one photo before closing; `hold`: milliseconds
 * the camera stays open; `settle`: milliseconds kept after the close before the activity ends.
 */
class CameraReferenceActivity : ComponentActivity() {

    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var preview: Preview? = null
    private var capture: ImageCapture? = null
    private val ownOwner =
        object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle
                get() = registry
        }

    private fun log(message: String) {
        Log.d(
            TAG,
            "up=${SystemClock.uptimeMillis()} tid=${Process.myTid()} [${Thread.currentThread().name}] $message",
        )
    }

    private fun extra(name: String, default: String) = intent.getStringExtra(name) ?: default

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        log("onCreate ${intent.extras?.keySet()?.joinToString { "$it=${intent.extras?.get(it)}" }}")
        lifecycle.addObserver(
            androidx.lifecycle.LifecycleEventObserver { _, event -> log("lifecycle $event") }
        )
        val hold = intent.getIntExtra("hold", 3000).toLong()
        if (extra("mode", "camerax") == "reader") {
            main.postDelayed(::readerMode, 500)
            return
        }
        val view =
            PreviewView(this).apply {
                layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FIT_CENTER
            }
        setContentView(view)
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            {
                provider = future.get()
                bind(view)
                main.postDelayed(::beforeClose, hold)
            },
            ContextCompat.getMainExecutor(this),
        )
    }

    private fun owner(): LifecycleOwner =
        if (extra("owner", "activity") == "own" || extra("close", "") == "own-owner") {
            ownOwner.registry.currentState = Lifecycle.State.RESUMED
            ownOwner
        } else this

    private fun bind(view: PreviewView) {
        val ratio =
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build()
        val uses = extra("use", "preview,analysis,capture").split(",")
        val cases = mutableListOf<androidx.camera.core.UseCase>()
        if ("preview" in uses) {
            preview =
                Preview.Builder().setResolutionSelector(ratio).build().also {
                    it.surfaceProvider = view.surfaceProvider
                    cases += it
                }
        }
        if ("analysis" in uses) {
            analysis =
                ImageAnalysis.Builder()
                    .setResolutionSelector(ratio)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .apply {
                        if (extra("analysis-format", "rgba") == "rgba")
                            setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    }
                    .build()
                    .also {
                        it.setAnalyzer(executor) { proxy -> proxy.use { frames++ } }
                        cases += it
                    }
        }
        if ("capture" in uses) {
            capture =
                ImageCapture.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(
                                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                            )
                            .build()
                    )
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                    .also { cases += it }
        }
        val selector =
            CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK).build()
        log("bindToLifecycle begin: $uses")
        provider!!.bindToLifecycle(owner(), selector, *cases.toTypedArray())
        log("bindToLifecycle end")
    }

    @Volatile private var frames = 0

    private fun beforeClose() {
        if (extra("photo", "false") == "true" && capture != null) {
            log("photo: begin")
            capture!!.takePicture(
                executor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        log("photo: success")
                        image.close()
                        log("photo: closed")
                        main.post(::close)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        log("photo: error $exception")
                        main.post(::close)
                    }
                },
            )
        } else close()
    }

    private fun close() {
        log("close: ${extra("close", "finish")}, frames analysed $frames")
        val provider = provider
        when (extra("close", "finish")) {
            "unbindAll" -> provider?.unbindAll()
            "unbind-each" -> {
                analysis?.let { provider?.unbind(it) }
                log("unbind-each: analysis unbound")
                capture?.let { provider?.unbind(it) }
                log("unbind-each: capture unbound")
                preview?.let { provider?.unbind(it) }
                log("unbind-each: preview unbound")
            }
            "shutdown" -> {
                provider?.unbindAll()
                log("shutdown: unbindAll returned")
                provider?.shutdownAsync()
            }
            "clear-analyzer" -> {
                analysis?.clearAnalyzer()
                log("clear-analyzer: cleared")
                provider?.unbindAll()
            }
            "own-owner" -> ownOwner.registry.currentState = Lifecycle.State.DESTROYED
            else -> Unit
        }
        log("close: done")
        main.postDelayed(
            {
                log("finishing")
                finishAndRemoveTask()
            },
            intent.getIntExtra("settle", 2500).toLong(),
        )
    }

    @SuppressLint("WrongConstant")
    private fun readerMode() {
        // The three readers of CameraX: analysis (YUV), its RGBA conversion, the JPEG of the photo
        val sizes =
            listOf(
                Triple(640, 480, ImageFormat.YUV_420_888),
                Triple(640, 480, 1 /* RGBA_8888 */),
                Triple(4080, 3072, ImageFormat.JPEG),
            )
        val small = intent.getBooleanExtra("small", false)
        var readers: List<ImageReader>? = sizes.map { (w, h, f) ->
            if (small) ImageReader.newInstance(64, 64, f, 1)
            else ImageReader.newInstance(w, h, f, 4)
        }
        log("readers made: ${readers!!.map { it.surface.isValid }}")
        val how = extra("close", "close")
        main.postDelayed(
            {
                when (how) {
                    "gc" -> {
                        // Never closed: dropped, then collected and finalized
                        readers = null
                        System.gc()
                        System.runFinalization()
                        System.gc()
                        log("gc done")
                    }
                    "close" ->
                        readers!!.forEach {
                            log("reader.close() begin")
                            it.close()
                            log("reader.close() end")
                        }
                    "thread" ->
                        Executors.newSingleThreadExecutor().execute {
                            readers!!.forEach {
                                log("reader.close() begin")
                                it.close()
                                log("reader.close() end")
                            }
                        }
                    "surface-then-close" ->
                        readers!!.forEach {
                            log("surface.release() begin")
                            it.surface.release()
                            log("surface.release() end")
                            it.close()
                            log("reader.close() end")
                        }
                    else -> Unit
                }
                main.postDelayed({ finishAndRemoveTask() }, 1500)
            },
            intent.getIntExtra("hold", 1000).toLong(),
        )
    }

    override fun onDestroy() {
        log("onDestroy")
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        const val TAG = "NotesCameraRef"
    }
}
