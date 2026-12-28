package app.tealspoon.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.MainVm
import app.tealspoon.core.Barcode
import app.tealspoon.data.ScanResult
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode as MlBarcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun hasPermission(name: String): Boolean = ContextCompat.checkSelfPermission(LocalContext.current, name) == PackageManager.PERMISSION_GRANTED

/** Fragt beim Aufruf einmal nach der Erlaubnis für Hinweise (ab Android 13 nötig). */
@Composable
fun rememberNotificationPermission(): () -> Unit {
    val granted = Build.VERSION.SDK_INT < 33 || hasPermission(Manifest.permission.POST_NOTIFICATIONS)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return { if (!granted && Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

/** Nimmt ein kleines Foto mit der Kamera-App auf. */
@Composable
fun rememberCameraLauncher(onPhoto: (Bitmap) -> Unit): () -> Unit {
    val granted = hasPermission(Manifest.permission.CAMERA)
    val shot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { b -> if (b != null) onPhoto(b) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) shot.launch(null) }
    return { if (granted) shot.launch(null) else ask.launch(Manifest.permission.CAMERA) }
}

@Composable
fun ScanScreen(vm: MainVm, back: () -> Unit, open: (String) -> Unit) {
    val state by vm.scan.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(false) }
    val granted = hasPermission(Manifest.permission.CAMERA)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    var typed by remember { mutableStateOf("") }
    var torch by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(Unit) { vm.resetScan(); allowed = granted; if (!granted) ask.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(state.result) {
        when (val r = state.result) {
            is ScanResult.Saved -> { vm.resetScan(); open("product/${r.productId}") }
            is ScanResult.Incomplete -> { vm.resetScan(); vm.draft = r.draft; open("edit/0") }
            else -> {}
        }
    }
    fun submit(code: String) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.onBarcode(code) }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(Color(0xFF041C1D)), contentAlignment = Alignment.Center) {
            if (allowed) {
                CameraView(torch, active = !state.busy && state.result == null, onCode = ::submit)
                Frame()
            }
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundButton(I.Close, "Scanner schließen", back)
                if (allowed) RoundButton(I.Light, if (torch) "Licht aus" else "Licht an", { torch = !torch }, bg = if (torch) C.Teal else C.Surface, fg = if (torch) C.Ink else C.Text)
            }
            if (state.busy) Column(Modifier.background(C.Ground, Corner).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = C.Teal); Gap(10.dp); Txt("Produkt wird gesucht", T.strong)
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (val r = state.result) {
                is ScanResult.NotFound -> {
                    Heading("Noch nicht in der Datenbank")
                    Txt("Zum Barcode ${r.barcode} gibt es keine Daten. Trag die Werte einmal von der Packung ein, danach erkennt die App das Produkt.", T.body, C.Body)
                    MainButton("Werte eintragen", { vm.resetScan(); vm.draft = null; open("edit/0?barcode=${r.barcode}") }, Modifier.fillMaxWidth())
                    LineButton("Anderes Produkt scannen", { vm.resetScan() }, Modifier.fillMaxWidth(), color = C.Outline)
                }
                is ScanResult.Failed -> {
                    Heading(if (r.offline) "Keine Verbindung" else "Datenbank ist gerade überlastet")
                    Txt(if (r.offline) "Für neue Produkte braucht die App Internet. Schon gescannte Produkte findest du auch offline." else "Warte kurz und versuche es dann noch einmal.", T.body, C.Body)
                    MainButton("Noch einmal versuchen", { val c = r.barcode; vm.resetScan(); vm.onBarcode(c) }, Modifier.fillMaxWidth())
                    LineButton("Anderes Produkt scannen", { vm.resetScan() }, Modifier.fillMaxWidth(), color = C.Outline)
                }
                else -> {
                    if (!allowed) {
                        Heading("Kamera ist nicht freigegeben")
                        Txt("Erlaube den Zugriff oder tippe die Zahl unter dem Barcode ein.", T.body, C.Body)
                        MainButton("Kamera erlauben", { ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth())
                    } else Txt("Halte den Barcode in den Rahmen. Oder tippe die Zahl ein:", T.body, C.Body)
                    val code = Barcode.normalize(typed)
                    val complete = typed.length in setOf(8, 12, 13, 14)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        BarcodeField(typed, { typed = it }, if (complete && !Barcode.isValid(typed)) "Zahl stimmt nicht, bitte prüfen" else null, Modifier.weight(1f))
                        MainButton("Suchen", { submit(code) }, enabled = Barcode.isValid(typed) && !state.busy, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun BarcodeField(value: String, onChange: (String) -> Unit, error: String?, modifier: Modifier) =
    androidx.compose.material3.TextField(
        value, { v -> if (v.length <= 14 && v.all { it in '0'..'9' }) onChange(v) }, modifier,
        label = { androidx.compose.material3.Text("Barcode") }, isError = error != null,
        supportingText = error?.let { { androidx.compose.material3.Text(it) } }, singleLine = true, shape = Corner,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface, errorContainerColor = C.Surface,
            focusedIndicatorColor = C.Teal, unfocusedIndicatorColor = Color.Transparent, unfocusedLabelColor = C.Soft, focusedLabelColor = C.Teal,
        ),
    )

/** Vier Ecken als Zielrahmen. */
@Composable
internal fun Frame() = Canvas(Modifier.fillMaxSize()) {
    val w = minOf(size.width * .72f, 340.dp.toPx())
    val h = w * .62f
    val l = (size.width - w) / 2
    val t = (size.height - h) / 2
    val c = 34.dp.toPx()
    val s = 5.dp.toPx()
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(C.Teal, Offset(x1, y1), Offset(x2, y2), s, StrokeCap.Round)
    line(l, t, l + c, t); line(l, t, l, t + c)
    line(l + w, t, l + w - c, t); line(l + w, t, l + w, t + c)
    line(l, t + h, l + c, t + h); line(l, t + h, l, t + h - c)
    line(l + w, t + h, l + w - c, t + h); line(l + w, t + h, l + w, t + h - c)
}

@Composable
internal fun CameraView(torch: Boolean, active: Boolean, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val isActive by rememberUpdatedState(active)
    val callback by rememberUpdatedState(onCode)

    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(MlBarcode.FORMAT_EAN_13, MlBarcode.FORMAT_EAN_8, MlBarcode.FORMAT_UPC_A).build(),
        )
        var provider: ProcessCameraProvider? = null
        var disposed = false
        var last = ""
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed) return@addListener
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { image ->
                scan(image, scanner) { code ->
                    // Erst wenn zwei Bilder hintereinander dasselbe zeigen und die Prüfziffer stimmt.
                    if (code == last && isActive) main.execute { if (isActive) callback(code) }
                    last = code
                }
            }
            runCatching {
                p.unbindAll()
                camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, main)
        onDispose {
            disposed = true
            provider?.unbindAll()
            scanner.close()
            executor.shutdown()
        }
    }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }
    AndroidView({ view }, Modifier.fillMaxSize())
}

@OptIn(ExperimentalGetImage::class)
private fun scan(proxy: ImageProxy, scanner: BarcodeScanner, onCode: (String) -> Unit) {
    val media = proxy.image
    if (media == null) {
        proxy.close()
        return
    }
    scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
        .addOnSuccessListener { list ->
            list.firstNotNullOfOrNull { b -> b.rawValue?.takeIf { Barcode.isValid(it) } }?.let { onCode(Barcode.normalize(it)) }
        }
        .addOnCompleteListener { proxy.close() }
}
