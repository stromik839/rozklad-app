package rozklad.app.o.share

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import rozklad.app.o.core.tr
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The app's own QR scanner. The camera gives big pictures (1920×1080 and more, not the screen-sized
 * preview of the old scanner): the code of a long schedule is dense – about 177 squares a side –
 * and needs them. Every picture is read with zxing, trying harder, normal and inverted.
 */
class QrScanActivity : ComponentActivity() {
    object Contract : ActivityResultContract<Unit, String?>() {
        override fun createIntent(context: android.content.Context, input: Unit) = Intent(context, QrScanActivity::class.java)
        override fun parseResult(resultCode: Int, intent: Intent?): String? =
            intent?.getStringExtra("text")?.takeIf { resultCode == Activity.RESULT_OK }
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val done = AtomicBoolean(false)
    private val joiner = rozklad.app.o.core.Codes.Joiner()
    /** Parts of a long code gathered so far (have, total); null — a single code. */
    private val progress = androidx.compose.runtime.mutableStateOf<Pair<Int, Int>?>(null)
    private var camera: Camera? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Scanner() }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun found(text: String) {
        if (!done.compareAndSet(false, true)) return
        runOnUiThread {
            setResult(Activity.RESULT_OK, Intent().putExtra("text", text))
            finish()
        }
    }

    @Composable
    private fun Scanner() {
        var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
        var denied by remember { mutableStateOf(false) }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> allowed = ok; denied = !ok }
        LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
        var torch by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (allowed) {
                AndroidView({ ctx -> PreviewView(ctx).also { bind(it) } }, Modifier.fillMaxSize())
                // the square to aim at (the whole picture is read, the square only helps to aim)
                Box(
                    Modifier.align(Alignment.Center).fillMaxWidth(0.86f).aspectRatio(1f)
                        .border(3.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp)),
                )
            }
            Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(20.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(14.dp),
            ) {
                val p = progress.value
                if (p != null) Text(
                    tr("Зібрано %1 з %2", p.first, p.second),
                    color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (denied) tr("Без доступу до камери сканувати не вийде. Можна відкрити скриншот QR-коду через «Файл».")
                    else tr("Наведіть камеру на QR-код розкладу. Великий код — ближче, щоб він заповнив рамку."),
                    color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (allowed) OutlinedButton(onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) }) {
                    Text(if (torch) tr("Вимкнути ліхтарик") else tr("Ліхтарик"), color = Color.White)
                }
                Button(onClick = { setResult(Activity.RESULT_CANCELED); finish() }) { Text(tr("Скасувати")) }
            }
        }
    }

    private fun bind(view: PreviewView) {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val big = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(2560, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(big)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            val reader = QRCodeReader()
            val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
            analysis.setAnalyzer(worker) { image ->
                runCatching {
                    if (done.get()) return@runCatching
                    val y = image.planes[0]
                    val buf = y.buffer
                    val data = ByteArray(buf.remaining()).also { buf.get(it) }
                    val src = PlanarYUVLuminanceSource(data, y.rowStride, image.height, 0, 0, image.width, image.height, false)
                    val text = runCatching { reader.decode(BinaryBitmap(HybridBinarizer(src)), hints).text }.getOrNull()
                        ?: runCatching { reader.decode(BinaryBitmap(HybridBinarizer(src.invert())), hints).text }.getOrNull()
                    reader.reset()
                    if (text != null) {
                        if (!rozklad.app.o.core.Codes.isPart(text)) found(text)
                        else synchronized(joiner) {
                            val full = joiner.add(text)
                            runOnUiThread { progress.value = joiner.have to joiner.total }
                            if (full != null) found(full)
                        }
                    }
                }
                image.close()
            }
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(this))
    }
}
