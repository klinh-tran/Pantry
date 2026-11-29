package app.mypantry.fridge.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.mypantry.fridge.data.backup.photoStore
import app.mypantry.fridge.data.cleanPhotoFile
import app.mypantry.fridge.data.shrinkPhotoInPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import app.mypantry.fridge.domain.Barcodes
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
actual fun rememberCameraAccess(): CameraAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    // shouldShowRequestPermissionRationale is false both before the first ask and after "Don't ask
    // again", so remember whether we've asked on this screen.
    var asked by rememberSaveable { mutableStateOf(false) }
    fun current(): CameraPermission = when {
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) -> CameraPermission.Unavailable
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> CameraPermission.Granted
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true -> CameraPermission.Denied
        asked -> CameraPermission.DeniedForever
        else -> CameraPermission.NotAsked
    }
    var state by remember { mutableStateOf(current()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        asked = true
        state = current()
    }
    // Back from Settings (or the permission changed elsewhere): check again.
    LifecycleResumeEffect(Unit) {
        state = current()
        onPauseOrDispose { }
    }
    return CameraAccess(
        state,
        request = { launcher.launch(Manifest.permission.CAMERA) },
        openSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
    )
}

/** About 1280×960: sharp enough for a thumbnail, ~200–400 KB, so backups stay small. */
private val photoSize = ResolutionSelector.Builder()
    .setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
    .build()

/** Receipts need small print to be sharp: up to about 12 MP. The photo is deleted after reading. */
private val documentSize = ResolutionSelector.Builder()
    .setResolutionStrategy(ResolutionStrategy(Size(4032, 3024), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
    .build()

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
actual fun CameraPreview(
    mode: CameraMode, shutter: Int,
    onBarcode: (String) -> Unit, onPhoto: (String) -> Unit, onError: (String) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val barcodeNow by rememberUpdatedState(onBarcode)
    val photoNow by rememberUpdatedState(onPhoto)
    val errorNow by rememberUpdatedState(onError)
    val previewView = remember { PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE // honours rounded clipping and dialogs
    } }
    val capture = remember(mode) {
        when (mode) {
            CameraMode.Photo -> ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setJpegQuality(85).setResolutionSelector(photoSize).build()
            CameraMode.Document -> ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setJpegQuality(92).setResolutionSelector(documentSize).build()
            CameraMode.Barcode -> null
        }
    }

    DisposableEffect(mode, owner) {
        val main = context.mainExecutor
        val analysisThread = Executors.newSingleThreadExecutor()
        val done = AtomicBoolean(false) // one barcode per camera open (ML Kit reports many frames)
        var scanner: BarcodeScanner? = null
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val useCases = mutableListOf<UseCase>(preview)
        if (mode == CameraMode.Barcode) {
            val s = BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                    .build(),
            )
            scanner = s
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(analysisThread) { proxy ->
                val image = proxy.image
                if (image == null || done.get()) { proxy.close(); return@setAnalyzer }
                s.process(InputImage.fromMediaImage(image, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener(main) { codes ->
                        val code = codes.firstNotNullOfOrNull { c -> c.rawValue?.let(Barcodes::normalise) }
                        if (code != null && done.compareAndSet(false, true)) barcodeNow(code)
                    }
                    .addOnCompleteListener { proxy.close() } // always, or the preview freezes
            }
            useCases += analysis
        }
        capture?.let { useCases += it }

        var provider: ProcessCameraProvider? = null
        var disposed = false
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed) return@addListener
            try {
                val p = future.get()
                provider = p
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, *useCases.toTypedArray())
            } catch (e: Exception) {
                errorNow("Couldn't start the camera. Close other camera apps and try again.")
            }
        }, main)

        onDispose {
            disposed = true
            done.set(true)
            runCatching { provider?.unbind(*useCases.toTypedArray()) }
            analysisThread.shutdown()
            scanner?.close()
        }
    }

    LaunchedEffect(shutter) {
        if (shutter == 0 || capture == null) return@LaunchedEffect
        // Receipts go to their own folder (deleted once read), item photos to the photos folder.
        val file = (if (mode == CameraMode.Document) app.mypantry.fridge.data.backup.receiptStore(context) else photoStore(context)).newFile()
        val main = context.mainExecutor
        // Saved on a background thread, cleaned of EXIF (maker, model, time, location; orientation kept),
        // and only then handed to the screen.
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(), Dispatchers.IO.asExecutor(),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val ok = runCatching { cleanPhotoFile(file) }.getOrDefault(false)
                    // Item photos: at most 1600 px and ~85% JPEG. Receipts stay sharp for reading (deleted after).
                    if (ok && mode == CameraMode.Photo) runCatching { shrinkPhotoInPlace(file) }
                    if (ok) {
                        main.execute { photoNow(file.absolutePath) }
                    } else {
                        file.delete()
                        main.execute { errorNow("Couldn't take the photo. Try again.") }
                    }
                }
                override fun onError(exception: ImageCaptureException) {
                    file.delete()
                    main.execute { errorNow("Couldn't take the photo. Try again.") }
                }
            },
        )
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}
