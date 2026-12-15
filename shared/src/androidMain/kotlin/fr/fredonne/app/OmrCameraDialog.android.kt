package fr.fredonne.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import kotlin.math.max

private const val MAX_PAGE_DIM = 2048

private fun ImageProxy.toUprightBitmap(): Bitmap {
    val raw = toBitmap()
    val rotation = imageInfo.rotationDegrees
    val largest = max(raw.width, raw.height)
    val scale = if (largest > MAX_PAGE_DIM) MAX_PAGE_DIM.toFloat() / largest else 1f
    if (rotation == 0 && scale == 1f) return raw
    val matrix = Matrix().apply {
        if (scale != 1f) postScale(scale, scale)
        if (rotation != 0) postRotate(rotation.toFloat())
    }
    val out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (out !== raw) raw.recycle()
    return out
}

@Composable
actual fun OmrCameraPreview(
    modifier: Modifier,
    handle: OmrCameraHandle,
    onBusyChange: (Boolean) -> Unit,
    onRecognized: (OmrRecognitionResult) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBusy by rememberUpdatedState(onBusyChange)
    val currentOnRecognized by rememberUpdatedState(onRecognized)
    val currentOnError by rememberUpdatedState(onError)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasCameraPermission) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = tr(
                    "Autorisez l'accès à la caméra pour photographier une partition.",
                    "Allow camera access to photograph a score.",
                ),
                fontSize = 13.sp,
                color = Color(0xFF6B655B),
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }

    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    val workExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture,
                    )
                }.onFailure {
                    currentOnError(tr("Caméra indisponible sur cet appareil.", "Camera unavailable on this device."))
                }
            },
            mainExecutor,
        )

        handle.trigger = {
            currentOnBusy(true)
            imageCapture.takePicture(
                workExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val outcome = runCatching {
                            val bitmap = try {
                                image.toUprightBitmap()
                            } finally {
                                image.close()
                            }
                            runFullPageOnnxBitmap(context, bitmap)
                        }
                        mainExecutor.execute {
                            outcome
                                .onSuccess { currentOnRecognized(it) }
                                .onFailure {
                                    currentOnError(
                                        it.message ?: tr("Échec de la lecture de partition.", "Failed to read sheet music."),
                                    )
                                }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        mainExecutor.execute {
                            currentOnError(tr("Échec de la prise de vue.", "Photo capture failed."))
                        }
                    }
                },
            )
        }

        onDispose {
            handle.trigger = null
            runCatching { providerFuture.get().unbindAll() }
            workExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier.fillMaxSize(),
    )
}
