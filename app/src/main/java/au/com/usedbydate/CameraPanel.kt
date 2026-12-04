package au.com.usedbydate

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Observer
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class CameraMode { DATE, BARCODE, PRODUCE }

@Composable
fun CameraPanel(
    mode: CameraMode,
    onText: (DateCameraFrame) -> Unit = {},
    onBarcode: (String) -> Unit = {},
    onPotentialBarcode: () -> Unit = {},
    onReady: () -> Unit = {},
    onError: () -> Unit = {},
    onPhoto: (android.graphics.Bitmap) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestText by rememberUpdatedState(onText)
    val latestBarcode by rememberUpdatedState(onBarcode)
    val latestPotentialBarcode by rememberUpdatedState(onPotentialBarcode)
    val latestReady by rememberUpdatedState(onReady)
    val latestError by rememberUpdatedState(onError)
    val latestPhoto by rememberUpdatedState(onPhoto)
    val capture = remember { mutableStateOf<ImageCapture?>(null) }
    val boundCamera = remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var torchError by remember { mutableStateOf(false) }
    val active = remember { AtomicBoolean(true) }
    val release = remember { arrayOf<() -> Unit>({}) }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(310.dp),
        factory = { viewContext ->
            val previewView = PreviewView(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                scaleType = PreviewView.ScaleType.FILL_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            bindCamera(viewContext, lifecycleOwner, previewView, mode, analysisExecutor, mainExecutor,
                capture, active, release, { camera -> boundCamera.value = camera; latestReady() }, { latestError() }
            ) { text, code, potentialBarcode ->
                text?.let(latestText)
                code?.let(latestBarcode)
                if (potentialBarcode) latestPotentialBarcode()
            }
            previewView
        }
    )

    val camera = boundCamera.value
    if (mode == CameraMode.DATE && camera?.cameraInfo?.hasFlashUnit() == true) {
        DisposableEffect(camera, lifecycleOwner) {
            val observer = Observer<Int> { torchOn = it == TorchState.ON }
            camera.cameraInfo.torchState.observe(lifecycleOwner, observer)
            onDispose { camera.cameraInfo.torchState.removeObserver(observer) }
        }
        OutlinedButton(onClick = {
            torchError = false
            val request = camera.cameraControl.enableTorch(!torchOn)
            request.addListener({ if (active.get()) torchError = runCatching { request.get() }.isFailure }, mainExecutor)
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(if (torchOn) "Turn camera torch off" else "Turn camera torch on")
        }
        if (torchError) Text("Could not change the camera torch.")
    }

    if (mode == CameraMode.PRODUCE) {
        Button(
            onClick = {
                val imageCapture = capture.value ?: return@Button
                val file = File(context.cacheDir, "produce capture.jpg")
                val options = ImageCapture.OutputFileOptions.Builder(file).build()
                imageCapture.takePicture(options, mainExecutor, object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        if (active.get()) BitmapFactory.decodeFile(file.absolutePath)?.let(latestPhoto)
                    }
                    override fun onError(exception: ImageCaptureException) { }
                })
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) { Text("Take produce photo") }
    }

    DisposableEffect(Unit) {
        onDispose {
            active.set(false)
            release[0]()
            analysisExecutor.shutdown()
        }
    }
}

private fun bindCamera(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    mode: CameraMode,
    executor: java.util.concurrent.ExecutorService,
    mainExecutor: java.util.concurrent.Executor,
    captureState: MutableState<ImageCapture?>,
    active: AtomicBoolean,
    release: Array<() -> Unit>,
    onReady: (Camera) -> Unit,
    onError: () -> Unit,
    onResult: (DateCameraFrame?, String?, Boolean) -> Unit
) {
    val providerFuture = ProcessCameraProvider.getInstance(context)
    providerFuture.addListener({
        if (!active.get()) return@addListener
        val provider = runCatching { providerFuture.get() }.getOrElse {
            onError()
            return@addListener
        }
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val imageCapture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        captureState.value = imageCapture
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .apply {
                if (mode == CameraMode.DATE) {
                    setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                            )
                            .build()
                    )
                }
            }
            .build()
        val textRecognizer = if (mode == CameraMode.DATE) TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) else null
        val barcodeScanner = if (mode == CameraMode.BARCODE) {
            val options = BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                .enableAllPotentialBarcodes().build()
            BarcodeScanning.getClient(options)
        } else null
        val readingRotation = AtomicInteger(0)
        val rotations = intArrayOf(0, 180, 90, 270)
        var boundCamera: Camera? = null
        var focus = DateFocus.UNKNOWN
        var lastFocusAt = 0L
        var focusResultAt = 0L
        var focusFailures = 0
        val autoZoom = AutoDateZoom()
        var zoomPending = false
        var zoomAvailable = true
        val frameBusy = AtomicBoolean(false)
        if (mode != CameraMode.PRODUCE) analysis.setAnalyzer(executor) { proxy ->
            if (!active.get()) {
                proxy.close()
                return@setAnalyzer
            }
            if (!frameBusy.compareAndSet(false, true)) {
                proxy.close()
                return@setAnalyzer
            }
            val rotationIndex = readingRotation.get()
            analyzeFrame(proxy, mode, textRecognizer, barcodeScanner, mainExecutor, rotations[rotationIndex], { frameBusy.set(false) }) { text, code, potential ->
                if (!active.get()) return@analyzeFrame
                val parsed = text?.let { DateTextParser.read(it.readingLines) }
                if (text != null && parsed?.candidates?.isEmpty() == true) {
                    readingRotation.set((rotationIndex + 1) % rotations.size)
                }
                val now = SystemClock.elapsedRealtime()
                val zoomState = boundCamera?.cameraInfo?.zoomState?.value
                val currentZoom = zoomState?.zoomRatio ?: 1f
                if (text != null && zoomState != null && zoomAvailable && !zoomPending &&
                    focus != DateFocus.FOCUSING) {
                    val proposed = autoZoom.next(text.copy(focus = if (now - focusResultAt < 4_000) focus else DateFocus.UNKNOWN), currentZoom,
                        zoomState.minZoomRatio, zoomState.maxZoomRatio, now)
                    val camera = boundCamera
                    if (proposed != null && camera != null) {
                        zoomPending = true
                        val request = camera.cameraControl.setZoomRatio(proposed)
                        ScanDiagnostics.record("zoom_request", "requested=$proposed from=$currentZoom")
                        request.addListener({
                            if (active.get()) {
                                zoomPending = false
                                zoomAvailable = runCatching { request.get() }.isSuccess
                                focus = DateFocus.UNKNOWN
                                lastFocusAt = 0L
                                ScanDiagnostics.record("zoom_complete", "success=$zoomAvailable")
                            }
                        }, mainExecutor)
                    }
                }
                if (text != null && parsed?.candidates?.isEmpty() == true &&
                    !zoomPending && focus != DateFocus.FOCUSING && now - lastFocusAt > 4_000) {
                    val camera = boundCamera
                    val target = text.lines.firstOrNull {
                        it.right > it.left && it.bottom > it.top && DateTextParser.read(listOf(it)).hasClue
                    }
                    if (camera != null) {
                        val swapped = text.sensorRotation % 180 != 0
                        val rawWidth = if (swapped) text.height else text.width
                        val rawHeight = if (swapped) text.width else text.height
                        val rawTarget = target?.cameraCoordinates(rawWidth, rawHeight, text.sensorRotation)
                            ?: DateOcrLine("", rawWidth / 2, rawHeight / 2, rawWidth / 2, rawHeight / 2)
                        val factory = SurfaceOrientedMeteringPointFactory(rawWidth.toFloat(), rawHeight.toFloat(), analysis)
                        val point = factory.createPoint(
                            ((rawTarget.left + rawTarget.right) / 2f).coerceIn(0f, rawWidth.toFloat()),
                            ((rawTarget.top + rawTarget.bottom) / 2f).coerceIn(0f, rawHeight.toFloat()))
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                        lastFocusAt = now
                        if (camera.cameraInfo.isFocusMeteringSupported(action)) {
                            focus = DateFocus.FOCUSING
                            ScanDiagnostics.record("focus_request", "auto_focus")
                            val request = camera.cameraControl.startFocusAndMetering(action)
                            request.addListener({
                                if (active.get()) {
                                    focus = runCatching {
                                        if (request.get().isFocusSuccessful) DateFocus.FOCUSED else DateFocus.FAILED
                                    }.getOrDefault(DateFocus.UNKNOWN)
                                    focusResultAt = SystemClock.elapsedRealtime()
                                    if (focus == DateFocus.FOCUSED) focusFailures = 0
                                    if (focus == DateFocus.FAILED) focusFailures++
                                    ScanDiagnostics.record("focus_complete", "result=$focus")
                                }
                            }, mainExecutor)
                        }
                    }
                }
                val recentFocus = if (focus == DateFocus.FOCUSING || now - focusResultAt < 4_000) focus else DateFocus.UNKNOWN
                onResult(text?.copy(focus = recentFocus, focusFailures = focusFailures,
                    zoomRatio = currentZoom, adjustingZoom = zoomPending), code, potential)
            }
        }
        val useCases = if (mode == CameraMode.PRODUCE) arrayOf(preview, imageCapture) else arrayOf(preview, analysis)
        release[0] = {
            analysis.clearAnalyzer()
            provider.unbind(*useCases)
            textRecognizer?.close()
            barcodeScanner?.close()
        }
        try {
            val camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, *useCases)
            boundCamera = camera
            onReady(camera)
        } catch (_: Exception) {
            captureState.value = null
            onError()
        }
    }, mainExecutor)
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analyzeFrame(
    proxy: ImageProxy,
    mode: CameraMode,
    textRecognizer: com.google.mlkit.vision.text.TextRecognizer?,
    barcodeScanner: com.google.mlkit.vision.barcode.BarcodeScanner?,
    mainExecutor: java.util.concurrent.Executor,
    extraRotation: Int,
    finished: () -> Unit,
    result: (DateCameraFrame?, String?, Boolean) -> Unit
) {
    val diagnosticFrameId = SystemClock.elapsedRealtimeNanos()
    val mediaImage = proxy.image
    if (mediaImage == null) { proxy.close(); finished(); return }
    val sensorRotation = proxy.imageInfo.rotationDegrees
    val input = InputImage.fromMediaImage(mediaImage,
        (sensorRotation + if (mode == CameraMode.DATE) extraRotation else 0) % 360)
    val rotated = sensorRotation % 180 != 0
    val width = if (rotated) proxy.height else proxy.width
    val height = if (rotated) proxy.width else proxy.height
    val dark = if (mode == CameraMode.DATE) {
        val plane = proxy.planes[0]
        val buffer = plane.buffer.duplicate()
        var total = 0L
        var count = 0
        for (row in 0 until proxy.height step 32) {
            for (column in 0 until proxy.width step 32) {
                val index = row * plane.rowStride + column * plane.pixelStride
                if (index < buffer.limit()) { total += buffer.get(index).toInt() and 255; count++ }
            }
        }
        count > 0 && total.toDouble() / count < 40
    } else false
    when (mode) {
        CameraMode.DATE -> runCatching { textRecognizer?.process(input) }.onFailure {
            ScanDiagnostics.record("ocr_error", "cameraFrame=$diagnosticFrameId stage=start error=${it.javaClass.simpleName}")
        }.getOrNull()
            ?.addOnCompleteListener(mainExecutor) { task ->
                if (task.isSuccessful) {
                    val lines = task.result.textBlocks.flatMap { block ->
                        block.lines.map { line ->
                            val bounds = line.boundingBox
                            if (bounds == null) DateOcrLine(line.text)
                            else DateOcrLine(line.text, bounds.left, bounds.top, bounds.right, bounds.bottom)
                        }
                    }
                    fun deliver(readings: List<DateOcrLine>) {
                        val cameraLines = readings.map { it.cameraCoordinates(width, height, extraRotation) }
                        try {
                            result(DateCameraFrame(cameraLines, width, height, dark, readings, extraRotation,
                                sensorRotation, frameId = diagnosticFrameId), null, false)
                        } finally { finished() }
                    }
                    ScanDiagnostics.record("ocr_full", "cameraFrame=$diagnosticFrameId rotation=${input.rotationDegrees} lines=$lines")
                    val label = lines.firstOrNull { line ->
                        line.right > line.left && line.bottom > line.top &&
                            DateTextParser.read(listOf(line)).hasClue
                    }
                    val crop = if (!dark && label != null && DateTextParser.read(lines).candidates.isEmpty()) {
                        runCatching { cropDateArea(proxy, label, input.rotationDegrees) }.getOrNull()
                    } else null
                    proxy.close()
                    if (crop == null) deliver(lines)
                    else runCatching { textRecognizer?.process(InputImage.fromBitmap(crop.bitmap, 0)) }.getOrNull()
                        ?.addOnCompleteListener(mainExecutor) { detail ->
                            val extraLines = if (detail.isSuccessful) {
                                detail.result.textBlocks.flatMap { block ->
                                    block.lines.mapNotNull { line ->
                                        val box = line.boundingBox ?: return@mapNotNull null
                                        DateOcrLine(line.text,
                                            crop.left + box.left / 2, crop.top + box.top / 2,
                                            crop.left + box.right / 2, crop.top + box.bottom / 2)
                                    }
                                }
                            } else emptyList()
                            ScanDiagnostics.record("ocr_crop", "cameraFrame=$diagnosticFrameId success=${detail.isSuccessful} error=${detail.exception?.javaClass?.simpleName} lines=$extraLines")
                            crop.bitmap.recycle()
                            deliver((lines + extraLines).distinct())
                        } ?: run { crop.bitmap.recycle(); deliver(lines) }
                } else {
                    ScanDiagnostics.record("ocr_error", "cameraFrame=$diagnosticFrameId stage=full error=${task.exception?.javaClass?.simpleName}")
                    proxy.close(); finished()
                }
            } ?: run { proxy.close(); finished() }
        CameraMode.BARCODE -> runCatching { barcodeScanner?.process(input) }.getOrNull()
            ?.addOnCompleteListener(mainExecutor) { task ->
                proxy.close()
                finished()
                if (task.isSuccessful) {
                    val codes = task.result
                    val code = codes.firstNotNullOfOrNull { barcode ->
                        barcode.rawValue?.takeIf { value -> value.isNotEmpty() && value.all { it in '0'..'9' } }
                    }
                    result(null, code, code == null && codes.any { it.rawValue == null && it.boundingBox != null })
                }
            } ?: run { proxy.close(); finished() }
        CameraMode.PRODUCE -> { proxy.close(); finished() }
    }
}

private data class DateCrop(val bitmap: Bitmap, val left: Int, val top: Int)

/** Re-read the print surrounding the date label without the rest of the package. */
private fun cropDateArea(proxy: ImageProxy, label: DateOcrLine, rotation: Int): DateCrop? {
    val raw = proxy.toBitmap()
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    try {
        val lineWidth = label.right - label.left
        val lineHeight = label.bottom - label.top
        val left = (label.left - lineWidth / 3).coerceIn(0, upright.width)
        val right = (label.right + lineWidth / 3).coerceIn(0, upright.width)
        val top = (label.top - lineHeight * 6).coerceIn(0, upright.height)
        val bottom = (label.bottom + lineHeight * 6).coerceIn(0, upright.height)
        if (right <= left || bottom <= top) return null
        val cropped = Bitmap.createBitmap(upright, left, top, right - left, bottom - top)
        val scaled = Bitmap.createScaledBitmap(cropped, cropped.width * 2, cropped.height * 2, true)
        if (cropped !== upright && cropped !== scaled) cropped.recycle()
        return DateCrop(scaled, left, top)
    } finally {
        if (upright !== raw) upright.recycle()
        raw.recycle()
    }
}
