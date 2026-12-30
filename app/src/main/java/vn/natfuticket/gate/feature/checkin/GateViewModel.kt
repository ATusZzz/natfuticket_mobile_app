package vn.natfuticket.gate.feature.checkin

import java.time.Instant
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.*
import vn.natfuticket.gate.feature.events.*

data class Progress(val validTickets: Long, val checkedInTickets: Long, val remainingTickets: Long, val percentage: Int)
data class Admitted(val holderName: String, val ticketTypeName: String, val showName: String, val checkInTime: String)

data class GateState(val selected: Show?, val wholeEvent: Boolean, val code: String = "", val qr: Boolean = false,
    val progress: Progress? = null, val sending: Boolean = false, val result: Admitted? = null,
    val outcome: GateOutcome? = null, val error: String? = null, val progressError: String? = null, val blocked: Boolean = false) {
    fun canScan(role: Role, event: Event, now: Instant = Instant.now()) =
        !blocked && !sending && event.gateOpen(now = now)
            && (selected?.canScanAt(now) ?: (role == Role.ORGANIZER))
    fun select(show: Show?, role: Role) = if (sending || blocked) this else GateState(show, role == Role.ORGANIZER || show == null)
}

class GateRepository(private val session: Session, private val event: Event) {
    private val api = session.api
    suspend fun progress(show: Long?): Progress {
        val path = when (session.role) {
            Role.STAFF -> "/api/staff/event/check-in-progress" + (show?.let { "?showId=$it" } ?: "")
            Role.ORGANIZER -> "/api/organizer/events/${event.id}/check-in-progress"
        }
        return api.read(path)
    }
    suspend fun submit(state: GateState): Admitted {
        require(state.canScan(session.role, event) && state.code.isNotBlank())
        if (session.role == Role.STAFF) {
            require(event.shows.orEmpty().any { it.showId == state.selected?.showId && it.canScanAt(Instant.now()) })
        }
        val data = mapOf("eventId" to event.id, "showId" to state.selected?.showId,
            (if (state.qr) "qrToken" else "ticketCode") to state.code.trim())
        val body = api.post("/api/check-in", data)
        return api.gson.fromJson(body, Admitted::class.java)?.also {
            check(!it.checkInTime.isNullOrBlank() && !it.showName.isNullOrBlank() && !it.ticketTypeName.isNullOrBlank())
        } ?: throw ApiFailure(0, "Thiếu kết quả soát vé.")
    }
}

class GateViewModel(session: Session, private val event: Event, private val shows: List<Show>) : ViewModel() {
    private val gateEvent = event.copy(shows = shows)
    private val repo = GateRepository(session, gateEvent)
    private val role = session.role
    private val state = MutableStateFlow(GateState(shows.singleOrNull(), role == Role.ORGANIZER || shows.size != 1))
    val ui = state.asStateFlow()
    private val signals = MutableSharedFlow<GateOutcome>(extraBufferCapacity = 1)
    val feedback = signals.asSharedFlow()
    private val refresh = MutableStateFlow(0)
    suspend fun observeProgress() {
        refresh.collectLatest {
            while (currentCoroutineContext().isActive && !state.value.blocked) {
                val snapshot = state.value
                try {
                    val totals = repo.progress(if (snapshot.wholeEvent) null else snapshot.selected?.showId)
                    currentCoroutineContext().ensureActive()
                    state.update { it.copy(progress = totals, progressError = null) }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    val denied = e is ApiFailure && e.status in listOf(401, 403, 404)
                    state.update { it.copy(progress = null, progressError = e.userMessage(), blocked = denied || it.blocked) }
                }
                delay(15_000)
            }
        }
    }
    fun select(show: Show?) {
        if (show == null && role == Role.STAFF || show != null && show !in shows) return
        state.update { it.select(show, role) }
        refresh.update { it + 1 }
    }
    fun scope(whole: Boolean) {
        state.update { it.copy(wholeEvent = whole, progress = null, progressError = null) }
        refresh.update { it + 1 }
    }
    fun enter(text: String, qr: Boolean = false) {
        state.update { if (it.sending) it else it.copy(code = text, qr = qr, result = null, error = null, outcome = null) }
    }
    fun cameraError() { state.update { it.copy(error = "Không mở được camera. Bạn có thể nhập mã in trên vé.") } }
    fun acceptQr(token: String, continuous: Boolean) {
        if (token.isBlank() || !state.value.canScan(role, gateEvent)) return
        enter(token, true)
        if (continuous) submit()
    }

    fun submit() {
        val initial = state.value
        if (!initial.canScan(role, gateEvent) || initial.code.isBlank() || shows.isEmpty()) return
        state.value = initial.copy(sending = true, error = null, result = null, outcome = null)
        viewModelScope.launch {
            try {
                val result = repo.submit(initial)
                signals.tryEmit(GateOutcome.ACCEPTED)
                state.update { it.copy(sending = false, outcome = GateOutcome.ACCEPTED, result = result, code = "", qr = false) }
                refresh.update { it + 1 }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val outcome = GateOutcome.failure(e)
                signals.tryEmit(outcome)
                state.update { it.copy(sending = false, outcome = outcome, code = if (it.qr) "" else it.code, qr = false,
                    error = if (outcome == GateOutcome.UNCERTAIN)
                        "Chưa rõ kết quả. Kiểm tra kết nối và trạng thái vé trước khi tiếp tục."
                    else e.userMessage(), blocked = it.blocked || (e is ApiFailure && e.status in listOf(401, 403))) }
                refresh.update { it + 1 }
            }
        }
    }
}
