package vn.natfuticket.gate.feature.checkin

import android.Manifest
import java.time.Instant
import java.time.Duration
import kotlinx.coroutines.delay
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.Role
import vn.natfuticket.gate.feature.events.*

@Composable
internal fun rememberGateOpen(event: Event, shows: List<Show>): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val clock by produceState(Instant.now(), event, shows, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = Instant.now()
                value = now
                val next = (shows.mapNotNull { it.deadline } + listOfNotNull(event.gateDeadline()))
                    .filter { it.isAfter(now) }.minOrNull() ?: break
                delay(Duration.between(now, next).toMillis().coerceAtLeast(1))
            }
        }
    }
    return event.gateOpen(shows, clock)
}

@Composable
private fun Counts(data: Progress) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Đã check-in", fontWeight = FontWeight.SemiBold)
        Text("${data.percentage}%", fontWeight = FontWeight.Bold, color = Brick)
    }
    LinearProgressIndicator(progress = { data.percentage / 100f },
        modifier = Modifier.fillMaxWidth().height(8.dp), trackColor = Peach)
    LineItem("Vé đã soát / hợp lệ", "${data.checkedInTickets} / ${data.validTickets}")
    LineItem("Chưa check-in", data.remainingTickets.toString())
}

@Composable
fun GateScreen(event: Event, shows: List<Show>, role: Role, vm: GateViewModel, busy: (Boolean) -> Unit) {
    val s by vm.ui.collectAsStateWithLifecycle()
    val gateOpen = rememberGateOpen(event, shows)
    val gateEvent = remember(event, shows) { event.copy(shows = shows) }
    LaunchedEffect(s.sending) { busy(s.sending) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.observeProgress() }
    }
    val context = LocalContext.current
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        if (gateOpen) result.contents?.let { vm.enter(it, true) }
    }
    fun launch() {
        runCatching {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Đưa mã QR của vé vào khung").setBeepEnabled(false).setOrientationLocked(false))
        }.onFailure { vm.cameraError() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it && gateOpen) launch() else if (!it) vm.cameraError()
    }
    var pick by remember { mutableStateOf(false) }
    if (pick && (gateOpen || role == Role.STAFF)) AlertDialog(onDismissRequest = { pick = false }, title = { Text("Chọn suất diễn") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (role == Role.ORGANIZER) TextButton({ vm.select(null); pick = false }) { Text("Tất cả suất diễn") }
                shows.forEach { show ->
                    TextButton({ vm.select(show); pick = false }) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(show.showName)
                            Hint(date(show.startTime) + if (show.closed) " · " + show.closedLabel else "")
                        }
                    }
                }
            }
        }, confirmButton = { TextButton({ pick = false }) { Text("Đóng") } })
    Panel {
        Caption(if (role == Role.STAFF) "SỰ KIỆN ĐƯỢC PHÂN CÔNG" else if (gateOpen) "SOÁT VÉ" else "TIẾN ĐỘ CHECK-IN")
        Heading(event.title)
        val chosen = s.selected
        if (chosen != null) {
            Text(chosen.showName, fontWeight = FontWeight.Bold)
            Hint(date(chosen.startTime))
            Hint(listOfNotNull(chosen.venueName, chosen.city).joinToString(" · "))
        } else if (role == Role.ORGANIZER) Hint("Tất cả suất diễn")
        if (shows.size > 1 && (gateOpen || role == Role.STAFF)) OutlinedButton({ pick = true }, Modifier.fillMaxWidth(), enabled = !s.sending && !s.blocked) {
            Text(if (chosen == null) "Chọn suất diễn" else if (gateOpen) "Chuyển suất soát vé" else "Chuyển suất xem tiến độ")
        }
        when {
            shows.isEmpty() -> Hint("Sự kiện chưa có suất diễn.")
            event.status != "PUBLISHED" -> Hint("Sự kiện không mở soát vé · " + status(event.status))
            chosen?.closed == true -> Hint("Suất diễn " + chosen.closedLabel.lowercase())
            !gateOpen -> Hint("Đã đóng soát vé")
        }
    }
    if (gateOpen && (s.canScan(role, gateEvent) || s.sending)) {
        Panel {
            if (s.qr) {
                Text("Đã đọc mã QR", fontWeight = FontWeight.Bold)
                TextButton({ vm.enter("") }, enabled = !s.sending) { Text("Bỏ mã") }
            } else {
                Action("Quét mã QR", !s.sending) {
                    vm.enter("")
                    if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                        launch() else permission.launch(Manifest.permission.CAMERA)
                }
                OutlinedTextField(s.code, { vm.enter(it) }, Modifier.fillMaxWidth(), enabled = !s.sending,
                    singleLine = true, label = { Text("Mã vé") }, placeholder = { Text("Nhập mã in trên vé") })
            }
            Action(if (s.sending) "Đang xác nhận…" else "Xác nhận check-in", !s.sending && s.code.isNotBlank()) { vm.submit() }
        }
    }
    s.error?.let { Notice(it) }
    s.result?.let { Notice("Check-in thành công\n${it.holderName} · ${it.ticketTypeName}\n${it.showName} · ${date(it.checkInTime)}", true) }
    Panel {
        Text("Tiến độ check-in", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (role == Role.STAFF && s.selected != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!s.wholeEvent, { vm.scope(false) }, { Text("Suất đã chọn") })
                FilterChip(s.wholeEvent, { vm.scope(true) }, { Text("Toàn sự kiện") })
            }
        } else Hint("Toàn sự kiện")
        s.progress?.let { Counts(it) }
        s.progressError?.let { Notice(it) }
        if (s.progress == null && s.progressError == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        Hint("Tự cập nhật mỗi 15 giây")
    }
}
