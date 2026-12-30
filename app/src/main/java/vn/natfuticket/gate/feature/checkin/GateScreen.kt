package vn.natfuticket.gate.feature.checkin

import android.Manifest
import java.time.Instant
import java.time.Duration
import kotlinx.coroutines.delay
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.Role
import vn.natfuticket.gate.feature.events.*

@Composable
internal fun rememberGateOpen(event: Event, shows: List<Show>): Boolean =
    event.gateOpen(shows, rememberGateClock(event, shows))

@Composable
private fun rememberGateClock(event: Event, shows: List<Show>): Instant {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val clock by produceState(Instant.now(), event, shows, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = Instant.now()
                value = now
                val next = (shows.flatMap { listOfNotNull(it.opensAt, it.deadline) }
                    + listOfNotNull(event.gateDeadline(), event.nextGateChange))
                    .filter { it.isAfter(now) }.minOrNull() ?: break
                delay(Duration.between(now, next).toMillis().coerceAtLeast(1))
            }
        }
    }
    return clock
}

@Composable
private fun Counts(data: Progress) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Đã check-in", fontWeight = FontWeight.SemiBold)
        Text("${data.percentage}%", fontWeight = FontWeight.Bold, color = Brick)
    }
    Meter(data.percentage / 100f, Green)
    LineItem("Vé đã soát / hợp lệ", "${data.checkedInTickets} / ${data.validTickets}")
    LineItem("Chưa check-in", data.remainingTickets.toString())
}

@Composable
fun GateScreen(event: Event, shows: List<Show>, role: Role, vm: GateViewModel, busy: (Boolean) -> Unit) {
    val s by vm.ui.collectAsStateWithLifecycle()
    val now = rememberGateClock(event, shows)
    val gateOpen = event.gateOpen(shows, now)
    val nextOpening = (s.selected?.let { listOf(it) } ?: shows)
        .mapNotNull { it.opensAt }.filter { it.isAfter(now) }.minOrNull()
    val gateEvent = remember(event, shows) { event.copy(shows = shows) }
    LaunchedEffect(s.sending) { busy(s.sending) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.observeProgress() }
    }
    val context = LocalContext.current
    var continuous by remember(event.id, s.selected?.showId) { mutableStateOf(false) }
    var scanning by remember(event.id, s.selected?.showId) { mutableStateOf(false) }
    var sound by rememberSaveable { mutableStateOf(true) }
    var vibrate by rememberSaveable { mutableStateOf(true) }
    val soundOn by rememberUpdatedState(sound)
    val vibrateOn by rememberUpdatedState(vibrate)
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val feedback = GateFeedback(context)
            try {
                vm.feedback.collect { feedback.play(it, soundOn, vibrateOn) }
            } finally {
                feedback.release()
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it && vm.ui.value.canScan(role, gateEvent)) scanning = true else if (!it) vm.cameraError()
    }
    val available = gateOpen && (s.canScan(role, gateEvent, now) || s.sending)
    LaunchedEffect(available) { if (!available) scanning = false }
    if (scanning && available) {
        ScannerDialog(event.title, s, continuous, sound, vibrate,
            onSound = { sound = !sound }, onVibrate = { vibrate = !vibrate },
            close = { scanning = false },
            cameraError = { scanning = false; vm.cameraError() },
            onCode = { token ->
                if (scanning && vm.ui.value.canScan(role, gateEvent)) {
                    vm.acceptQr(token, continuous)
                    if (!continuous) scanning = false
                }
            })
    }
    var pick by remember { mutableStateOf(false) }
    if (pick && (gateOpen || role == Role.STAFF)) {
        WorkspaceDialog("Chọn suất diễn", Mark.Calendar, { pick = false }, subtitle = event.title) {
            if (role == Role.ORGANIZER) ShowOption(null, s.selected == null) { vm.select(null); pick = false }
            shows.forEach { show ->
                ShowOption(show, s.selected?.showId == show.showId) { vm.select(show); pick = false }
            }
        }
    }
    Hero {
        if (role == Role.STAFF) Caption("SỰ KIỆN ĐƯỢC PHÂN CÔNG")
        else if (!gateOpen) Caption("TIẾN ĐỘ CHECK-IN")
        Heading(event.title)
        val chosen = s.selected
        if (chosen != null) {
            ShowHeader(chosen)
        } else if (role == Role.ORGANIZER) Hint("Tất cả suất diễn")
        if (shows.size > 1 && (gateOpen || role == Role.STAFF)) OutlinedButton({ pick = true }, Modifier.fillMaxWidth(), enabled = !s.sending && !s.blocked) {
            Text(if (chosen == null) "Chọn suất diễn" else if (gateOpen) "Chuyển suất soát vé" else "Chuyển suất xem tiến độ")
        }
        when {
            shows.isEmpty() -> Hint("Sự kiện chưa có suất diễn.")
            event.status != "PUBLISHED" -> Hint("Sự kiện không mở soát vé · " + status(event.status))
            chosen?.isClosed(now) == true -> Hint("Suất diễn " + chosen.closedLabel.lowercase())
            nextOpening != null && (!gateOpen || chosen != null) ->
                Hint("Mở soát vé từ " + date(nextOpening.toString()))
            !gateOpen || (chosen != null && !chosen.canScanAt(now)) -> Hint("Đã đóng soát vé")
        }
    }
    if (available) {
        Panel {
            if (s.qr) {
                SectionTitle(Mark.Scan, "Đã đọc mã QR")
                TextButton({ vm.enter("") }, enabled = !s.sending) { Text("Bỏ mã") }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Quét liên tục", fontWeight = FontWeight.Bold)
                        Hint(if (continuous) "Tự xác nhận từng vé khi quét" else "Xác nhận từng vé sau khi quét")
                    }
                    Switch(checked = continuous, onCheckedChange = { continuous = it }, enabled = !s.sending,
                        colors = SwitchDefaults.colors(checkedTrackColor = Brick))
                }
                Button(onClick = {
                    vm.enter("")
                    if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                        scanning = true else permission.launch(Manifest.permission.CAMERA)
                }, enabled = !s.sending, modifier = Modifier.fillMaxWidth().heightIn(min = 78.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827), contentColor = Color.White)) {
                    Symbol(Mark.Scan, Color.White, 34)
                    Spacer(Modifier.width(14.dp))
                    Text(if (continuous) "Quét QR liên tục" else "Quét mã QR", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(Modifier.weight(1f))
                    Hint("Hoặc nhập mã vé")
                    HorizontalDivider(Modifier.weight(1f))
                }
                OrangeField(s.code, { vm.enter(it) }, Modifier.fillMaxWidth(), enabled = !s.sending,
                    singleLine = true, label = { Text("Mã vé") }, placeholder = { Text("Nhập mã in trên vé") })
            }
            Action(if (s.sending) "Đang xác nhận…" else "Xác nhận check-in", !s.sending && s.code.isNotBlank()) { vm.submit() }
        }
    }
    s.error?.let {
        if (s.outcome == GateOutcome.USED || s.outcome == GateOutcome.UNCERTAIN) {
            Surface(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                color = if (s.outcome == GateOutcome.USED) Color(0xFFFFEAD0) else Color(0xFFE2E8F0),
                shape = RoundedCornerShape(16.dp)) {
                Text(it, Modifier.padding(16.dp), color = if (s.outcome == GateOutcome.USED)
                    Color(0xFF873807) else Color(0xFF334155), fontWeight = FontWeight.SemiBold)
            }
        } else Notice(it)
    }
    s.result?.let {
        Surface(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            color = Color(0xFFE2F4EB), shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Symbol(Mark.Check, Green, 30)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Check-in thành công", style = MaterialTheme.typography.titleLarge, color = Green, fontWeight = FontWeight.Bold)
                    Text("${it.holderName} · ${it.ticketTypeName}", fontWeight = FontWeight.SemiBold)
                    Text("${it.showName} · ${date(it.checkInTime)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    Panel {
        SectionTitle(Mark.Chart, "Tiến độ check-in")
        if (role == Role.STAFF && s.selected != null) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("Suất đã chọn", !s.wholeEvent) { vm.scope(false) }
                Choice("Toàn sự kiện", s.wholeEvent) { vm.scope(true) }
            }
        } else Hint("Toàn sự kiện")
        s.progress?.let { Counts(it) }
        s.progressError?.let { Notice(it) }
        if (s.progress == null && s.progressError == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        Meta(Mark.Reload, "Tự cập nhật mỗi 15 giây")
    }
}


@Composable
private fun ShowOption(show: Show?, selected: Boolean, choose: () -> Unit) {
    Surface(selected = selected, onClick = choose, modifier = Modifier.fillMaxWidth(),
        color = if (selected) Peach else Color.White, shape = RoundedCornerShape(14.dp),
        border = if (selected) BorderStroke(2.dp, Brick) else BorderStroke(1.dp, Line)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(show?.showName ?: "Tất cả suất diễn", Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Bold)
                    if (selected) {
                        Symbol(Mark.Check, Brick, 18)
                        Text("Đang chọn", color = Brick, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (show != null) {
                    Meta(Mark.Calendar, date(show.startTime))
                    Meta(Mark.Pin, listOfNotNull(show.venueName, show.city).joinToString(" · "))
                    if (show.closed) StatusTag(show.status, show.closedLabel)
                }
            }
            if (!selected) Symbol(Mark.Chevron, Muted)
        }
    }
}
