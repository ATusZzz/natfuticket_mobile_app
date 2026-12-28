package vn.natfuticket.gate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.*
import vn.natfuticket.gate.feature.events.*
import vn.natfuticket.gate.feature.checkin.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = palette, typography = ticketTypography) {
                Surface(Modifier.fillMaxSize(), color = Cream) {
                    Box(Modifier.safeDrawingPadding()) {
                        val vm: AuthViewModel = viewModel()
                        val s by vm.ui.collectAsStateWithLifecycle()
                        val session = s.session
                        if (session == null) LoginScreen(s, vm)
                        else key(session) { Workspace(session, vm::logout) }
                    }
                }
            }
        }
    }
}

@Composable
fun Workspace(session: Session, logout: () -> Unit) {
    val vm = scopedModel(session) { EventsViewModel(session) }
    val s by vm.ui.collectAsStateWithLifecycle()
    val staff = session.role == Role.STAFF
    var gate by remember { mutableStateOf(staff) }
    var submitting by remember { mutableStateOf(false) }
    val busy = submitting || s.saving
    val canBack = !staff && s.event != null
    val back = { if (!busy) { if (gate) gate = false else vm.back() } }
    BackHandler(canBack || busy, back)
    Column(Modifier.fillMaxSize().background(Cream), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(Modifier.fillMaxWidth(), color = androidx.compose.ui.graphics.Color.White) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canBack) IconButton(back, enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = "Quay lại" }) { Symbol(Mark.Back, Ink) }
                Box(Modifier.weight(1f).padding(start = 6.dp)) {
                    if (!canBack) Brand()
                    else Text(when {
                        gate -> "Soát vé"
                        s.order != null -> "Chi tiết đơn đặt vé"
                        else -> "Quản lý sự kiện"
                    }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton({ vm.reload() }, enabled = !busy && !s.loading,
                    modifier = Modifier.semantics { contentDescription = "Làm mới" }) { Symbol(Mark.Reload, Muted) }
                Box {
                    var menu by remember { mutableStateOf(false) }
                    IconButton({ menu = true }, enabled = !busy,
                        modifier = Modifier.semantics { contentDescription = "Tài khoản" }) {
                        Box(Modifier.size(36.dp).background(Peach, androidx.compose.foundation.shape.CircleShape),
                            contentAlignment = Alignment.Center) { Symbol(Mark.Person) }
                    }
                    DropdownMenu(menu, { menu = false }) {
                        Column(Modifier.widthIn(max = 260.dp).padding(16.dp)) {
                            Caption(if (staff) "NHÂN VIÊN SOÁT VÉ" else "NHÀ TỔ CHỨC")
                            session.profile.fullName?.let { Text(it, fontWeight = FontWeight.Bold) }
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Đăng xuất", color = Red) },
                            leadingIcon = { Symbol(Mark.Logout, Red) }, enabled = !busy,
                            onClick = { menu = false; logout() })
                    }
                }
            }
        }
        HorizontalDivider()
        val current = s.event
        val tabs = current != null && !staff && !gate && s.order == null
        if (tabs) {
            Surface(color = androidx.compose.ui.graphics.Color.White, tonalElevation = 0.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(current.title, Modifier.weight(1f), fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    StatusTag(current.status)
                }
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
            key(s.event?.id, s.section, s.order?.bookingId, gate) {
                Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (s.loading || s.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    s.message?.let { Notice(it, true) }
                    s.error?.let { Notice(it) }
                    s.actionError?.let { Notice(it) }
                    val event = s.event
                    when {
                        event == null && !staff && !s.loading && s.error == null -> EventList(s.events) { vm.open(it) }
                        event != null && gate && !s.loading && s.error == null -> {
                            val check = scopedModel(event) { GateViewModel(session, event, s.shows) }
                            GateScreen(event, s.shows, session.role, check) { submitting = it }
                        }
                        event != null && !staff && !gate -> EventDetail(s, vm) { gate = true }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        if (tabs) {
            EventNavigation(s.section, !busy) { vm.open(current, it) }
        }
    }
}
