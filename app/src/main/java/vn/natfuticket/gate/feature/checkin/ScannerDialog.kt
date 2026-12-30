package vn.natfuticket.gate.feature.checkin

import android.content.pm.PackageManager
import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.*
import kotlinx.coroutines.delay
import vn.natfuticket.gate.R

internal class ScanGuard {
    private var last: String? = null
    var pending by mutableStateOf(false)
        private set
    fun take(token: String): Boolean {
        if (pending || token.isBlank() || token.trim() == last) return false
        last = token.trim()
        pending = true
        return true
    }
    fun next() { pending = false }
    fun reset() { last = null; next() }
}

@Composable
internal fun ScannerDialog(title: String, s: GateState, continuous: Boolean, sound: Boolean,
    vibrate: Boolean, onSound: () -> Unit, onVibrate: () -> Unit, close: () -> Unit,
    cameraError: () -> Unit, onCode: (String) -> Unit) {
    val guard = remember { ScanGuard() }
    var cleared by remember { mutableStateOf(false) }
    val uncertain = s.outcome == GateOutcome.UNCERTAIN && !cleared
    LaunchedEffect(guard.pending, s.sending, s.outcome) {
        if (guard.pending && !s.sending && s.outcome != null && !uncertain) {
            delay(1500)
            guard.next()
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false,
        dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
        val context = LocalContext.current
        val flash = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
        var torch by remember { mutableStateOf(false) }
        val scanner = remember(context) {
            (LayoutInflater.from(context).inflate(R.layout.natfu_capture, null) as DecoratedBarcodeView).apply {
                barcodeView.decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                barcodeView.addStateListener(object : CameraPreview.StateListener {
                    override fun previewSized() {}
                    override fun previewStarted() {}
                    override fun previewStopped() {}
                    override fun cameraClosed() {}
                    override fun cameraError(error: Exception) { if (keepScreenOn) cameraError.invoke() }
                })
            }
        }
        val read by rememberUpdatedState<(String) -> Unit> { code ->
            if (!s.sending && !uncertain && guard.take(code)) {
                cleared = false
                onCode(code)
            }
        }
        LifecycleResumeEffect(scanner) {
            var active = true
            scanner.keepScreenOn = true
            scanner.resume()
            scanner.decodeContinuous(object : BarcodeCallback {
                override fun barcodeResult(result: BarcodeResult) {
                    if (active) result.text?.let(read)
                }
            })
            onPauseOrDispose {
                active = false
                scanner.keepScreenOn = false
                scanner.barcodeView.stopDecoding()
                scanner.setTorchOff()
                torch = false
                scanner.pause()
            }
        }
        val accent = Color(0xFFFFAD75)
        Column(Modifier.fillMaxSize().background(Color(0xFF111827)).safeDrawingPadding()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (continuous) "QUÉT LIÊN TỤC  ·  TỰ XÁC NHẬN" else "QUÉT QR  ·  XÁC NHẬN TỪNG VÉ",
                    color = accent, style = MaterialTheme.typography.labelLarge)
                Text(title, color = Color.White, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                Text((s.selected?.showName ?: "Tất cả suất diễn") + (s.progress?.let {
                    "  ·  ${it.checkedInTickets}/${it.validTickets} vé" + if (s.wholeEvent) " toàn sự kiện" else ""
                } ?: ""), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            AndroidView(factory = { scanner }, modifier = Modifier.fillMaxWidth().weight(1f))
            val (color, label) = when {
                s.sending -> Color(0xFF284269) to "Đang xác nhận…"
                cleared || s.outcome == null -> Color(0xFF253146) to "Đưa một mã QR vào khung"
                s.outcome == GateOutcome.ACCEPTED -> Color(0xFF086444) to "Check-in thành công"
                s.outcome == GateOutcome.USED -> Color(0xFFA44604) to "Vé đã sử dụng"
                uncertain -> Color(0xFF475569) to "Tạm dừng · Chưa rõ kết quả"
                else -> Color(0xFFAA202C) to "Không chấp nhận vé"
            }
            Column(Modifier.fillMaxWidth().padding(12.dp).background(color, RoundedCornerShape(14.dp))
                .padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(label, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                if (!cleared && !s.sending) {
                    val detail = s.result?.let { "${it.holderName} · ${it.ticketTypeName} · ${it.showName}" } ?: s.error
                    if (detail != null) Text(detail, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                @Composable fun control(name: String, enabled: Boolean, action: () -> Unit, supported: Boolean = true) {
                    TextButton(action, enabled = supported) {
                        Text(if (supported) name + if (enabled) " bật" else " tắt" else "Không đèn",
                            color = if (enabled) accent else Color.LightGray)
                    }
                }
                control("Đèn", torch, {
                    torch = !torch
                    if (torch) scanner.setTorchOn() else scanner.setTorchOff()
                }, flash)
                control("Âm", sound, onSound)
                control("Rung", vibrate, onVibrate)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(close) { Text("Nhập mã vé", color = Color.White) }
                if (continuous && s.outcome != null && !cleared && (!guard.pending || uncertain)) {
                    TextButton({ guard.reset(); cleared = true }) {
                        Text(if (uncertain) "Đã kiểm tra · Tiếp tục" else "Quét lại cùng mã", color = accent)
                    }
                } else TextButton(close) { Text("Đóng", color = accent) }
            }
        }
    }
}
