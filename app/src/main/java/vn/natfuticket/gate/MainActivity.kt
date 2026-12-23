package vn.natfuticket.gate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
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
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canBack) TextButton(back, enabled = !busy) { Text("‹ Quay lại") }
                else Text("NATFU Ticket", Modifier.padding(start = 6.dp), color = Brick,
                    fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                TextButton(logout, enabled = !busy) { Text("Đăng xuất") }
            }
        }
        HorizontalDivider()
        key(s.event?.id, s.section, s.order?.bookingId, gate) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Caption(if (staff) "NHÂN VIÊN SOÁT VÉ" else "NHÀ TỔ CHỨC")
                        session.profile.fullName?.let { Hint(it) }
                    }
                    TextButton({ vm.reload() }, enabled = !busy && !s.loading) { Text("Làm mới") }
                }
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
}
