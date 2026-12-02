package au.com.usedbydate

import android.content.Context
import android.graphics.BitmapFactory
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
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
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class CameraMode { DATE, BARCODE, PRODUCE }

@Composable
fun CameraPanel(
    mode: CameraMode,
    onText: (String) -> Unit = {},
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
                capture, active, release, { latestReady() }, { latestError() }
            ) { text, code, potentialBarcode ->
                text?.let(latestText)
                code?.let(latestBarcode)
                if (potentialBarcode) latestPotentialBarcode()
            }
            previewView
        }
    )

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
    onReady: () -> Unit,
    onError: () -> Unit,
    onResult: (String?, String?, Boolean) -> Unit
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
            .build()
        val textRecognizer = if (mode == CameraMode.DATE) TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) else null
        val barcodeScanner = if (mode == CameraMode.BARCODE) {
            val options = BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                .enableAllPotentialBarcodes().build()
            BarcodeScanning.getClient(options)
        } else null
        if (mode != CameraMode.PRODUCE) analysis.setAnalyzer(executor) { proxy ->
            if (!active.get()) {
                proxy.close()
                return@setAnalyzer
            }
            analyzeFrame(proxy, mode, textRecognizer, barcodeScanner, mainExecutor) { text, code, potential ->
                if (active.get()) onResult(text, code, potential)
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
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, *useCases)
            onReady()
        } catch (_: Exception) {
            captureState.value = null
            onError()
        }
    }, mainExecutor)
}

private fun analyzeFrame(
    proxy: ImageProxy,
    mode: CameraMode,
    textRecognizer: com.google.mlkit.vision.text.TextRecognizer?,
    barcodeScanner: com.google.mlkit.vision.barcode.BarcodeScanner?,
    mainExecutor: java.util.concurrent.Executor,
    result: (String?, String?, Boolean) -> Unit
) {
    val mediaImage = proxy.image
    if (mediaImage == null) { proxy.close(); return }
    val input = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
    when (mode) {
        CameraMode.DATE -> textRecognizer?.process(input)
            ?.addOnCompleteListener(mainExecutor) { task ->
                proxy.close()
                if (task.isSuccessful) result(task.result.text, null, false)
            } ?: proxy.close()
        CameraMode.BARCODE -> barcodeScanner?.process(input)
            ?.addOnCompleteListener(mainExecutor) { task ->
                proxy.close()
                if (task.isSuccessful) {
                    val codes = task.result
                    val code = codes.firstNotNullOfOrNull { barcode ->
                        barcode.rawValue?.takeIf { value -> value.isNotEmpty() && value.all { it in '0'..'9' } }
                    }
                    result(null, code, code == null && codes.any { it.rawValue == null && it.boundingBox != null })
                }
            } ?: proxy.close()
        CameraMode.PRODUCE -> proxy.close()
    }
}
