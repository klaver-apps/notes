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
// `app/…/ui/screens/camera/CameraPreview.kt`:
// the binding of CameraX (preview, analysis, capture in 4:3, 4400 × 3300 at most) and the
// controller
// of the capture are those of FairScan; the photo is kept as the JPEG the camera gave (D31) instead
// of a bitmap, the torch is restored here each time the camera opens (FairScan does it in its
// screen), the preview is a TextureView (A22 of 21b, `scanPreviewView`), and the camera is behind
// [ScanCamera] so that the tests on the JVM replace it.

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.util.Log
import android.util.Size
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.klaver.notes.data.document.scan.CapturedPhoto
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fairscan.imageprocessing.CameraIntrinsics
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.cameraIntrinsics

/** What the screen of the camera asks of it: the camera of the phone, or a fake in the tests. */
interface ScanCamera {
    /**
     * The preview, bound while it is shown. Its frames go to [onFrame] (one at a time: the next one
     * comes once it returned), [control] takes the photos and the torch.
     */
    @Composable
    fun Preview(
        control: ScanCameraControl,
        onFrame: suspend (frame: Bitmap, rotationDegrees: Int) -> Unit,
        onError: (Throwable) -> Unit,
        modifier: Modifier,
    )

    /** A control for [Preview], kept by the screen. */
    fun newControl(): ScanCameraControl
}

/** What the screen does with the camera while it is shown. */
interface ScanCameraControl {
    /** Takes a photo; [onTaken] gets it, `null` if it failed, on a thread of the camera. */
    fun takePicture(onTaken: (CapturedPhoto?) -> Unit)

    /** Turns the torch on or off, now and each time the camera opens again. */
    fun setTorch(on: Boolean)

    /** Focuses on the point [offset] of the preview. */
    fun focus(offset: Offset)

    /** The preview as it shows now, kept on screen while the photo is taken. */
    fun frozenPreview(): Bitmap?

    /** Called when the screen leaves. */
    fun shutdown()
}

/** The camera of the phone (CameraX), back lens. */
object CameraXScanCamera : ScanCamera {

    override fun newControl(): ScanCameraControl = CameraCaptureController()

    @Composable
    override fun Preview(
        control: ScanCameraControl,
        onFrame: suspend (frame: Bitmap, rotationDegrees: Int) -> Unit,
        onError: (Throwable) -> Unit,
        modifier: Modifier,
    ) {
        val captureController = control as CameraCaptureController
        val context = LocalContext.current
        val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
        val lifecycleOwner = LocalLifecycleOwner.current
        remember { CameraVariant.load(context) }

        DisposableEffect(lifecycleOwner) {
            CameraVariant.unbindBeforeClose = {
                if (CameraVariant.has("unbindfirst") && cameraProviderFuture.isDone) {
                    CameraLog.d("VARIANT unbindAll before the close, begin")
                    cameraProviderFuture.get().unbindAll()
                    CameraLog.d("VARIANT unbindAll before the close, end")
                }
            }
            CameraLog.d {
                "Preview effect on: lifecycle ${CameraLog.ref(lifecycleOwner)} " +
                    "${lifecycleOwner.lifecycle.currentState}, provider ready " +
                    "${cameraProviderFuture.isDone}, executor ${CameraLog.ref(analysisExecutor)}"
            }
            val lifecycleLog = LifecycleEventObserver { _, event ->
                CameraLog.d { "lifecycle of the owner: $event" }
                if (CameraVariant.has("persistent")) PersistentCamera.follow(event)
            }
            lifecycleOwner.lifecycle.addObserver(lifecycleLog)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(lifecycleLog)
                CameraLog.d {
                    "Preview onDispose: lifecycle ${lifecycleOwner.lifecycle.currentState}, " +
                        "frames analysed ${analysisFrames.get()}, provider ready " +
                        "${cameraProviderFuture.isDone}"
                }
                if (cameraProviderFuture.isDone) {
                    CameraLog.d("onDispose: unbind begin")
                    CameraVariant.unbind(
                        cameraProviderFuture.get(),
                        captureController,
                        analysisExecutor,
                    )
                    CameraLog.d("onDispose: unbind end")
                }
                captureController.camera = null
                if (!CameraVariant.has("persistent")) {
                    CameraLog.d("onDispose: analysis executor shutdown")
                    analysisExecutor.shutdown()
                }
                CameraLog.d("onDispose: done")
            }
        }

        BoundPreviewView(
            modifier,
            create = { context ->
                scanPreviewView(context).also {
                    captureController.previewView = it
                    CameraLog.d { "preview view made: ${CameraLog.ref(it)}" }
                    it.addOnAttachStateChangeListener(
                        object : android.view.View.OnAttachStateChangeListener {
                            override fun onViewAttachedToWindow(v: android.view.View) =
                                CameraLog.d {
                                    "preview view attached ${CameraLog.ref(v)}"
                                }

                            override fun onViewDetachedFromWindow(v: android.view.View) =
                                CameraLog.d {
                                    "preview view detached ${CameraLog.ref(v)}"
                                }
                        }
                    )
                }
            },
            bind = { view ->
                CameraLog.d { "bind: begin for ${CameraLog.ref(view)}" }
                val provider = withContext(Dispatchers.IO) { cameraProviderFuture.get() }
                CameraLog.d { "bind: provider ${CameraLog.ref(provider)} obtained" }
                if (CameraVariant.has("persistent") && PersistentCamera.camera != null) {
                    CameraLog.d("PERSISTENT reopen: only the preview surface")
                    val cam = PersistentCamera
                    cam.onAnalyze = { proxy -> analyze(proxy, onFrame) }
                    cam.controller = captureController
                    captureController.imageCapture = cam.capture
                    captureController.analysis = cam.analysis
                    captureController.preview = cam.preview
                    captureController.camera = cam.camera
                    attachPreviewSurface(cam.preview!!, view)
                    cam.resume()
                    CameraLog.d("bind: end (persistent reopen)")
                    return@BoundPreviewView
                }
                runCatching {
                    bindCameraUseCases(
                        lifecycleOwner,
                        provider,
                        analysisExecutor,
                        view,
                        { proxy -> analyze(proxy, onFrame) },
                        captureController,
                    )
                }
                    .onFailure {
                        CameraLog.d { "bind: failed $it" }
                        onError(it)
                    }
                CameraLog.d("bind: end")
                if (CameraVariant.has("previewbitmap") || CameraVariant.has("smallbitmap")) {
                    var n = 0
                    var nulls = 0
                    var bitmapMs = 0L
                    var scaleMs = 0L
                    var frameMs = 0L
                    while (true) {
                        kotlinx.coroutines.delay(100)
                        val t0 = android.os.SystemClock.uptimeMillis()
                        val tv = findTextureView(view)
                        val full =
                            if (CameraVariant.has("smallbitmap")) tv?.getBitmap(480, 640)
                            else view.bitmap
                        if (full == null) {
                            if (++nulls % 10 == 1)
                                CameraLog.d("previewbitmap: null bitmap ($nulls)")
                            continue
                        }
                        val t1 = android.os.SystemClock.uptimeMillis()
                        val small =
                            if (full.width == 480) full
                            else Bitmap.createScaledBitmap(full, 480, 640, true)
                        val t2 = android.os.SystemClock.uptimeMillis()
                        withContext(Dispatchers.Default) { onFrame(small, 0) }
                        val t3 = android.os.SystemClock.uptimeMillis()
                        bitmapMs += t1 - t0
                        scaleMs += t2 - t1
                        frameMs += t3 - t2
                        if (++n % 3 == 0) {
                            CameraLog.d {
                                "previewbitmap: $n frames, avg getBitmap ${bitmapMs / n} ms " +
                                    "(main thread), scale ${scaleMs / n} ms, analysis ${frameMs / n} ms, " +
                                    "view ${full.width}x${full.height}"
                            }
                        }
                    }
                }
            },
        )
    }

    /**
     * The view of the preview of the camera: a `TextureView` ("compatible" mode), whose surface
     * CameraX keeps until the camera is done with it. A `SurfaceView` (the "performance" mode, of
     * FairScan) loses its surface with its view: the camera, hidden with the editor's view before
     * CameraX has stopped it, still sent frames to it ("BufferQueue has been abandoned" in the
     * journal, A22 of 21b).
     */
    internal fun scanPreviewView(context: Context): PreviewView =
        PreviewView(context).apply {
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }

    /**
     * The view of the preview made by [create], and the camera bound to it by [bind] once it is
     * made: once each time the camera opens (A24 of 21b). The effect binds the view it was started
     * for, never the one made since: the view is made by the first composition, after the effect
     * started for no view; reading the state there bound it, then the effect started again for the
     * view bound it again (the first binding thrown away at once, its three readers of CameraX
     * closed: "ConsumerBase is abandoned!" in the journal of Android 17).
     */
    @Composable
    internal fun BoundPreviewView(
        modifier: Modifier,
        create: (Context) -> PreviewView,
        bind: suspend (PreviewView) -> Unit,
    ) {
        var previewView: PreviewView? by remember { mutableStateOf(null) }
        AndroidView(
            modifier = modifier,
            factory = { create(it).also { view -> previewView = view } },
        )
        val view = previewView
        LaunchedEffect(view) {
            CameraLog.d { "effect for the view ${CameraLog.ref(view)}" }
            if (view != null) bind(view)
        }
        DisposableEffect(Unit) {
            CameraLog.d("BoundPreviewView entered the composition")
            onDispose { CameraLog.d("BoundPreviewView left the composition") }
        }
    }

    /** The images of the analysis received since the process started (journal only). */
    private val analysisFrames = AtomicInteger()

    private fun analyze(
        imageProxy: ImageProxy,
        onFrame: suspend (frame: Bitmap, rotationDegrees: Int) -> Unit,
    ) {
        val count = analysisFrames.incrementAndGet()
        val logged = count <= 2 || count % 50 == 0
        if (logged) {
            CameraLog.d {
                "analysis: frame $count received ${imageProxy.width}x${imageProxy.height} " +
                    "format ${imageProxy.format}"
            }
        }
        imageProxy.use { proxy ->
            val frame = proxy.toBitmap()
            // On the thread of the analysis: the next frame waits (STRATEGY_KEEP_ONLY_LATEST)
            kotlinx.coroutines.runBlocking { onFrame(frame, proxy.imageInfo.rotationDegrees) }
        }
        if (logged) CameraLog.d { "analysis: frame $count closed" }
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun bindCameraUseCases(
    lifecycleOwner: LifecycleOwner,
    cameraProvider: ProcessCameraProvider,
    executor: ExecutorService,
    previewView: PreviewView,
    onImageAnalyzed: (ImageProxy) -> Unit,
    captureController: CameraCaptureController,
) {
    CameraLog.d {
        "bindCameraUseCases: unbindAll before binding, lifecycle ${lifecycleOwner.lifecycle.currentState}"
    }
    val persistent = CameraVariant.has("persistent")
    if (!persistent) cameraProvider.unbindAll()
    val owner: LifecycleOwner =
        when {
            persistent -> {
                PersistentCamera.ensureRegistry()
                PersistentCamera.owner
            }
            CameraVariant.has("ownowner") -> {
                val registry = androidx.lifecycle.LifecycleRegistry.createUnsafe(lifecycleOwner)
                object : LifecycleOwner {
                        override val lifecycle: androidx.lifecycle.Lifecycle
                            get() = registry
                    }
                    .also {
                        registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
                        captureController.ownRegistry = registry
                    }
            }
            else -> lifecycleOwner
        }

    val ratio_4_3 =
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
    val preview: Preview = Preview.Builder().setResolutionSelector(ratio_4_3).build()
    attachPreviewSurface(preview, previewView)
    CameraLog.d { "preview: use case ${CameraLog.ref(preview)}" }
    previewView.previewStreamState.observe(owner) { CameraLog.d { "preview: stream state $it" } }

    val cameraSelector: CameraSelector =
        CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK).build()
    val noAnalysis =
        CameraVariant.has("noanalysis") ||
            CameraVariant.has("previewbitmap") ||
            CameraVariant.has("smallbitmap")
    val imageAnalysis =
        ImageAnalysis.Builder()
            .setResolutionSelector(ratio_4_3)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .apply {
                if (!CameraVariant.has("yuv"))
                    setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            }
            .build()
    if (persistent) {
        PersistentCamera.onAnalyze = onImageAnalyzed
        imageAnalysis.setAnalyzer(PersistentCamera.executor) { proxy ->
            val target = PersistentCamera.onAnalyze
            if (target != null) target(proxy) else proxy.close()
        }
    } else {
        imageAnalysis.setAnalyzer(executor, onImageAnalyzed)
    }
    captureController.analysis = imageAnalysis
    captureController.preview = preview
    CameraLog.d { "analysis: use case ${CameraLog.ref(imageAnalysis)}, analyzer set" }

    val imageCaptureBuilder =
        ImageCapture.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(4400, 3300),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                        )
                    )
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
            )
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)

    Camera2Interop.Extender(imageCaptureBuilder)
        .setSessionCaptureCallback(
            object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult,
                ) {
                    result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.let {
                        captureController.lastFocusDistanceDiopters = it
                    }
                }
            }
        )

    val imageCapture = imageCaptureBuilder.build()
    captureController.imageCapture = imageCapture
    CameraLog.d { "capture: use case ${CameraLog.ref(imageCapture)}" }

    CameraLog.d { "bindToLifecycle: begin, lifecycle ${owner.lifecycle.currentState}" }
    if (persistent) PersistentCamera.resume()
    val useCases =
        listOfNotNull(imageAnalysis.takeUnless { noAnalysis }, preview, imageCapture).toTypedArray()
    val camera = cameraProvider.bindToLifecycle(owner, cameraSelector, *useCases)
    if (persistent) {
        PersistentCamera.camera = camera
        PersistentCamera.preview = preview
        PersistentCamera.analysis = imageAnalysis
        PersistentCamera.capture = imageCapture
        PersistentCamera.controller = captureController
    }
    CameraLog.d { "bindToLifecycle: end, camera ${CameraLog.ref(camera)}" }
    camera.cameraInfo.cameraState.observe(owner) {
        CameraLog.d { "camera state: ${it.type} ${it.error ?: ""}" }
    }
    captureController.camera = camera
    captureController.setCameraCharacteristics(Camera2CameraInfo.from(camera.cameraInfo))
    captureController.followCameraState(owner)
}

/** The preview of CameraX shown by [previewView] (its surface requests are logged). */
private fun attachPreviewSurface(preview: Preview, previewView: PreviewView) {
    val viewSurfaceProvider = previewView.surfaceProvider
    preview.surfaceProvider = Preview.SurfaceProvider { request ->
        CameraLog.d {
            "preview: surface requested ${request.resolution}, ${CameraLog.ref(request)}"
        }
        request.addRequestCancellationListener(ContextCompat.getMainExecutor(previewView.context)) {
            CameraLog.d { "preview: request ${CameraLog.ref(request)} cancelled" }
        }
        viewSurfaceProvider.onSurfaceRequested(request)
    }
}

/** The photos and the torch of the camera of the phone (FairScan's `CameraCaptureController`). */
class CameraCaptureController : ScanCameraControl {
    var camera: Camera? = null
    val cameraControl
        get() = camera?.cameraControl

    var imageCapture: ImageCapture? = null
    var analysis: ImageAnalysis? = null
    var preview: Preview? = null
    var ownRegistry: androidx.lifecycle.LifecycleRegistry? = null
    private val executor = Executors.newSingleThreadExecutor()
    var previewView: PreviewView? = null
    var cameraIntrinsics: CameraIntrinsics? = null
    var canUseFocusDistance = false

    @Volatile var lastFocusDistanceDiopters: Float? = null

    private var torch = false

    override fun shutdown() {
        CameraLog.d("control: shutdown (the executor of the photos)")
        executor.shutdown()
    }

    override fun frozenPreview(): Bitmap? = previewView?.bitmap

    override fun setTorch(on: Boolean) {
        torch = on
        cameraControl?.enableTorch(on)
    }

    /** CameraX turns the torch off when the camera stops: it is turned on again when it opens. */
    fun followCameraState(lifecycleOwner: LifecycleOwner) {
        val camera = camera ?: return
        val observer =
            Observer<CameraState> { state ->
                if (state.type == CameraState.Type.OPEN && torch)
                    camera.cameraControl.enableTorch(true)
            }
        camera.cameraInfo.cameraState.observe(lifecycleOwner, observer)
    }

    override fun takePicture(onTaken: (CapturedPhoto?) -> Unit) {
        val capture = imageCapture
        if (capture == null || executor.isShutdown) {
            CameraLog.d("takePicture: no capture use case or executor shut down")
            onTaken(null)
            return
        }
        CameraLog.d { "takePicture: begin ${CameraLog.ref(capture)}" }
        capture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(imageProxy: ImageProxy) {
                    CameraLog.d {
                        "takePicture: success ${imageProxy.width}x${imageProxy.height} " +
                            "format ${imageProxy.format}"
                    }
                    val diopters = lastFocusDistanceDiopters
                    val subjectDistanceInMm =
                        if (canUseFocusDistance && diopters != null && diopters != 0.0f) {
                            1000 / diopters
                        } else {
                            null
                        }
                    val photo =
                        try {
                            imageProxy.use {
                                CapturedPhoto(
                                    it.jpegBytes(),
                                    it.imageInfo.rotationDegrees,
                                    cameraIntrinsics?.let { intrinsics ->
                                        OpticalMeasures(intrinsics, subjectDistanceInMm)
                                    },
                                )
                            }
                        } catch (e: RuntimeException) {
                            Log.e(TAG, "Could not read the photo", e)
                            null
                        }
                    CameraLog.d("takePicture: image proxy closed")
                    onTaken(photo)
                }

                override fun onError(exception: ImageCaptureException) {
                    CameraLog.d { "takePicture: error $exception" }
                    Log.e(TAG, "Image capture failed", exception)
                    onTaken(null)
                }
            },
        )
    }

    override fun focus(offset: Offset) {
        val view = previewView ?: return
        val control = cameraControl ?: return

        val factory = view.meteringPointFactory
        val point = factory.createPoint(offset.x, offset.y)

        val action =
            FocusMeteringAction.Builder(point).setAutoCancelDuration(5, TimeUnit.SECONDS).build()

        control.startFocusAndMetering(action)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun setCameraCharacteristics(cameraInfo: Camera2CameraInfo) {
        val focalLengths =
            cameraInfo.getCameraCharacteristic(
                CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
            )
        val sensorSize =
            cameraInfo.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        cameraIntrinsics =
            if (focalLengths == null || focalLengths.size != 1 || sensorSize == null) {
                null
            } else {
                cameraIntrinsics(focalLengths[0], max(sensorSize.width, sensorSize.height))
            }
        val calibration =
            cameraInfo.getCameraCharacteristic(
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION
            )
        canUseFocusDistance =
            calibration == CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED ||
                calibration == CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE
    }

    companion object {
        private const val TAG = "CameraCapture"
    }
}

/**
 * The bytes of the JPEG the camera gave, as they are (D31); a camera that gives another format is
 * encoded in JPEG at quality 95.
 */
private fun ImageProxy.jpegBytes(): ByteArray {
    if (format == ImageFormat.JPEG) {
        val buffer = planes[0].buffer
        buffer.rewind()
        return ByteArray(buffer.remaining()).also { buffer.get(it) }
    }
    val bitmap = toBitmap()
    return java.io
        .ByteArrayOutputStream()
        .also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        .toByteArray()
}

private fun findTextureView(view: android.view.View): android.view.TextureView? {
    if (view is android.view.TextureView) return view
    if (view is android.view.ViewGroup) {
        for (i in 0 until view.childCount) findTextureView(view.getChildAt(i))?.let {
            return it
        }
    }
    return null
}
