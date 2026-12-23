package fr.fredonne.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import fr.fredonne.core.music.OmrImagePreprocess
import java.nio.FloatBuffer
import kotlin.concurrent.thread
import kotlin.math.max

private const val DETECTOR_ASSET_PATH = "omr/fredonne_staff_detector.int8.onnx"
private const val CRNN_ASSET_PATH = "omr/fredonne_omr_crnn.int8.onnx"

private class AndroidStaffOcrRecognizer(
    private val launchPicker: () -> Unit,
) : StaffOcrRecognizer {
    override fun pickPageImage() {
        launchPicker()
    }
}

private fun assetExists(context: Context, path: String): Boolean =
    runCatching { context.assets.open(path).close(); true }.getOrDefault(false)

private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 2048): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sampleSize = 1
    val largest = max(bounds.outWidth, bounds.outHeight)
    while (largest / sampleSize > maxDim) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: error(tr("Impossible de décoder l'image sélectionnée.", "Unable to decode the selected image."))
}

private fun bitmapToGrayscale(bitmap: Bitmap): ByteArray {
    val w = bitmap.width
    val h = bitmap.height
    val argb = IntArray(w * h)
    bitmap.getPixels(argb, 0, w, 0, 0, w, h)
    return ByteArray(w * h) { i ->
        val px = argb[i]
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255).toByte()
    }
}

private fun runFullPageOnnx(context: Context, uri: Uri): OmrRecognitionResult =
    runFullPageOnnxBitmap(context, decodeScaledBitmap(context, uri))

/** Lit une page déjà décodée (galerie ou prise de vue directe). Recycle [bitmap]. */
internal fun runFullPageOnnxBitmap(context: Context, bitmap: Bitmap): OmrRecognitionResult {
    if (!assetExists(context, DETECTOR_ASSET_PATH) || !assetExists(context, CRNN_ASSET_PATH)) {
        error(
            tr(
                "Modèles OMR introuvables dans assets/omr/. Placez fredonne_staff_detector.int8.onnx et fredonne_omr_crnn.int8.onnx dans app/src/main/assets/omr/.",
                "OMR models not found in assets/omr/. Place fredonne_staff_detector.int8.onnx and fredonne_omr_crnn.int8.onnx in app/src/main/assets/omr/.",
            ),
        )
    }

    val gray = bitmapToGrayscale(bitmap)
    val w = bitmap.width
    val h = bitmap.height
    bitmap.recycle()

    val env = OrtEnvironment.getEnvironment()
    val detBytes = context.assets.open(DETECTOR_ASSET_PATH).use { it.readBytes() }
    val crnnBytes = context.assets.open(CRNN_ASSET_PATH).use { it.readBytes() }

    env.createSession(detBytes, OrtSession.SessionOptions()).use { detSession ->
        env.createSession(crnnBytes, OrtSession.SessionOptions()).use { crnnSession ->
            return runFullPageOmrPipeline(
                grayPixels = gray,
                width = w,
                height = h,
                runDetector = { pageTensor ->
                    val shape = longArrayOf(
                        1L,
                        1L,
                        OmrImagePreprocess.PAGE_INPUT_SIZE.toLong(),
                        OmrImagePreprocess.PAGE_INPUT_SIZE.toLong(),
                    )
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(pageTensor), shape).use { inp ->
                        detSession.run(mapOf("page_image" to inp)).use { outputs ->
                            val raw = outputs[0].value as Array<Array<Array<FloatArray>>>
                            val flat = FloatArray(5 * 40 * 40)
                            var k = 0
                            for (c in 0 until 5) {
                                for (y in 0 until 40) {
                                    for (x in 0 until 40) {
                                        flat[k++] = raw[0][c][y][x]
                                    }
                                }
                            }
                            flat
                        }
                    }
                },
                runCrnn = { staffTensor, staffH, staffW ->
                    val shape = longArrayOf(1L, 1L, staffH.toLong(), staffW.toLong())
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(staffTensor), shape).use { inp ->
                        crnnSession.run(mapOf("staff_image" to inp)).use { outputs ->
                            val raw = outputs[0].value as Array<Array<FloatArray>>
                            val timeSteps = raw[0].size
                            val vocabSize = if (timeSteps > 0) raw[0][0].size else 0
                            val flat = FloatArray(timeSteps * vocabSize)
                            var k = 0
                            for (t in 0 until timeSteps) {
                                for (c in 0 until vocabSize) {
                                    flat[k++] = raw[0][t][c]
                                }
                            }
                            flat to timeSteps
                        }
                    }
                },
            )
        }
    }
}

@Composable
actual fun rememberStaffOcrRecognizer(
    onRecognized: (OmrRecognitionResult) -> Unit,
    onError: (String) -> Unit,
): StaffOcrRecognizer {
    if (LocalInspectionMode.current || LocalActivityResultRegistryOwner.current == null) {
        return remember { AndroidStaffOcrRecognizer(launchPicker = {}) }
    }
    val context = LocalContext.current
    val mainExecutor = remember(context) { context.mainExecutor }
    val currentOnRecognized by rememberUpdatedState(onRecognized)
    val currentOnError by rememberUpdatedState(onError)

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        thread(name = "fredonne-omr") {
            runCatching { runFullPageOnnx(context, uri) }
                .onSuccess { res -> mainExecutor.execute { currentOnRecognized(res) } }
                .onFailure { err ->
                    val msg = err.message ?: tr("Échec de la lecture de partition.", "Failed to read sheet music.")
                    mainExecutor.execute { currentOnError(msg) }
                }
        }
    }

    return remember(launcher) {
        AndroidStaffOcrRecognizer(launchPicker = { launcher.launch("image/*") })
    }
}
