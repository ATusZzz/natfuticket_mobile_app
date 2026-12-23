package vn.natfuticket.gate.feature.events

import java.time.Instant
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.*

enum class Section(val label: String) {
    OVERVIEW("Tổng quan"), TICKETS("Vé"), ORDERS("Đơn vé"), REPORT("Doanh thu"), STAFF("Nhân viên")
}
data class EventsState(
    val events: List<Event> = emptyList(), val event: Event? = null, val section: Section = Section.OVERVIEW,
    val loading: Boolean = true, val saving: Boolean = false, val error: String? = null,
    val shows: List<Show> = emptyList(), val inventory: List<Show> = emptyList(),
    val revenue: Revenue? = null, val stats: Stats? = null, val orders: Orders? = null,
    val search: String = "", val order: Order? = null, val detail: OrderDetail? = null,
    val members: List<Member> = emptyList(), val message: String? = null,
    val creatingStaff: Boolean = false, val staffError: String? = null,
    val actionError: String? = null,
    val paymentInfoOpen: Boolean = false, val paymentInfoLoading: Boolean = false,
    val paymentInfo: OrganizerPaymentInfo? = null, val paymentInfoError: String? = null,
    val paymentInfoMessage: String? = null
)
class EventsViewModel(private val session: Session) : ViewModel() {
    private val repo = EventRepository(session)
    private val state = MutableStateFlow(EventsState())
    val ui = state.asStateFlow()
    private var request: Job? = null
    private var paymentRequest: Job? = null
    init { list() }

    private fun load(initial: EventsState, read: suspend () -> EventsState) {
        if (state.value.saving) return
        request?.cancel()
        state.value = initial.copy(loading = true, error = null)
        request = viewModelScope.launch {
            try {
                val result = read()
                ensureActive()
                state.value = result.copy(loading = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.value = initial.copy(loading = false, error = e.userMessage())
            }
        }
    }

    fun list(message: String? = null) {
        load(EventsState()) {
            val events = repo.events()
            if (session.role == Role.STAFF) {
                val event = events.single()
                EventsState(event = event, shows = event.shows.orEmpty())
            } else EventsState(events = events, message = message)
        }
    }
    fun open(event: Event, section: Section = Section.OVERVIEW, page: Int = 0, query: String = "", message: String? = null) {
        if (session.role != Role.ORGANIZER) return
        paymentRequest?.cancel()
        val base = EventsState(events = state.value.events, event = event, section = section, search = query, message = message)
        load(base) {
            val id = event.id
            when (section) {
                Section.OVERVIEW -> base.copy(shows = repo.shows(id))
                Section.TICKETS -> base.copy(shows = repo.shows(id), inventory = repo.inventory(id))
                Section.ORDERS -> base.copy(orders = repo.orders(id, page, query))
                Section.REPORT -> base.copy(revenue = repo.revenue(id), stats = repo.stats(id))
                Section.STAFF -> base.copy(members = repo.staff(id))
            }
        }
    }
    fun detail(order: Order) {
        val current = state.value
        val event = current.event ?: return
        val initial = current.copy(order = order, detail = null, error = null)
        load(initial) { initial.copy(detail = repo.detail(event.id, order.bookingId)) }
    }
    fun back() {
        if (state.value.saving) return
        request?.cancel()
        paymentRequest?.cancel()
        state.update { if (it.order != null) it.copy(order = null, detail = null, error = null, loading = false)
            else EventsState(events = it.events, loading = false) }
    }
    // Refresh only the event flags. Leave the current section, scroll state and form intact.
    internal suspend fun watchEligibility(eventId: Long) {
        if (session.role != Role.ORGANIZER) return
        var first = true
        while (currentCoroutineContext().isActive) {
            val current = state.value
            val event = current.event ?: return
            if (event.id != eventId || event.allowPaymentInfo || current.saving || current.loading) return
            val end = event.endedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: return
            val left = end - System.currentTimeMillis()
            if (left > 0) delay(left + 300) else if (!first) delay(30_000)
            first = false
            try {
                val items = repo.events()
                currentCoroutineContext().ensureActive()
                val updated = items.firstOrNull { it.id == eventId } ?: return
                state.update {
                    if (it.event?.id == eventId && !it.saving && !it.loading && !it.paymentInfoOpen)
                        it.copy(events = items, event = updated)
                    else it
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Retry after a transient network error. Never grant access from the device clock.
            }
        }
    }

    fun reload() {
        val s = state.value
        when {
            session.role == Role.STAFF || s.event == null -> list()
            s.order != null -> detail(s.order)
            s.section == Section.OVERVIEW -> load(s) {
                val items = repo.events()
                val updated = items.firstOrNull { it.id == s.event.id }
                    ?: return@load EventsState(events = items)
                s.copy(event = updated, events = items, shows = repo.shows(updated.id), error = null)
            }
            else -> open(s.event, s.section, s.orders?.page ?: 0, s.search)
        }
    }
    private fun change(cancel: Boolean, success: String, action: suspend (Long) -> Unit) {
        val current = state.value
        val event = current.event ?: return
        if (current.saving || session.role != Role.ORGANIZER) return
        state.value = current.copy(saving = true, message = null, error = null)
        viewModelScope.launch {
            try {
                action(event.id)
                state.value = current.copy(saving = false)
                if (cancel) list(success) else open(event, Section.STAFF, message = success)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.value = current.copy(saving = false, error = e.userMessage())
                if (cancel && e is ApiFailure && e.status == 409) {
                    load(state.value) {
                        val items = repo.events()
                        current.copy(events = items, event = items.firstOrNull { it.id == event.id },
                            saving = false, error = null, message = null, actionError = e.userMessage())
                    }
                }
            }
        }
    }
    fun showStaffForm(show: Boolean) {
        val s = state.value
        if (session.role != Role.ORGANIZER || s.event == null || s.section != Section.STAFF ||
            s.loading || s.saving) return
        state.value = s.copy(creatingStaff = show, staffError = null, message = null)
    }

    internal fun createStaff(registration: StaffRegistration) {
        val current = state.value
        val event = current.event ?: return
        if (session.role != Role.ORGANIZER || current.section != Section.STAFF ||
            !current.creatingStaff || current.saving || current.loading) return
        state.value = current.copy(saving = true, staffError = null)
        viewModelScope.launch {
            try {
                repo.createStaff(event.id, registration)
                state.value = current.copy(creatingStaff = false, staffError = null)
                open(event, Section.STAFF, message = "Đã tạo tài khoản nhân viên cho " + registration.fullName + ".")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.value = current.copy(staffError = e.userMessage())
            }
        }
    }

    fun cancel(reason: String) = change(true, "Đã hủy sự kiện.") { repo.cancel(it, reason) }
    fun deactivate(member: Member) = change(false, "Đã vô hiệu hóa tài khoản.") { repo.deactivate(it, member.accountId) }
    fun reset(member: Member, password: String, confirm: String) =
        change(false, "Đã đặt lại mật khẩu.") { repo.resetPassword(it, member.accountId, password, confirm) }

    fun openPaymentInfo() {
        val current = state.value
        val event = current.event ?: return
        if (session.role != Role.ORGANIZER || !event.allowPaymentInfo || current.saving) return
        paymentRequest?.cancel()
        state.value = current.copy(
            paymentInfoOpen = true,
            paymentInfoLoading = true,
            paymentInfo = null,
            paymentInfoError = null,
            paymentInfoMessage = null
        )
        fetchPaymentInfo(event.id)
    }

    fun reloadPaymentInfo() {
        val current = state.value
        val event = current.event ?: return
        if (session.role != Role.ORGANIZER || !current.paymentInfoOpen || current.saving) return
        paymentRequest?.cancel()
        state.value = current.copy(paymentInfoLoading = true, paymentInfoError = null, paymentInfoMessage = null)
        fetchPaymentInfo(event.id)
    }

    fun closePaymentInfo() {
        if (state.value.saving) return
        paymentRequest?.cancel()
        state.update {
            it.copy(
                paymentInfoOpen = false,
                paymentInfo = null,
                paymentInfoLoading = false,
                paymentInfoError = null,
                paymentInfoMessage = null
            )
        }
    }

    fun clearPaymentInfoFeedback() {
        state.update { it.copy(paymentInfoError = null, paymentInfoMessage = null) }
    }

    private fun fetchPaymentInfo(eventId: Long, keepError: String? = null) {
        paymentRequest = viewModelScope.launch {
            try {
                val info = repo.paymentInfo(eventId)
                ensureActive()
                applyPaymentInfoResult(info, error = keepError?.takeIf { info.editable }, message = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.update { current ->
                    if (current.event?.id != eventId || !current.paymentInfoOpen) current
                    else current.copy(paymentInfoLoading = false, paymentInfo = null, paymentInfoError = e.userMessage())
                }
            }
        }
    }

    private fun applyPaymentInfoResult(info: OrganizerPaymentInfo, error: String?, message: String?) {
        state.update { current ->
            if (current.event?.id != info.eventId) return@update current
            val updatedEvent = current.event.copy(
                status = info.eventStatus,
                endedAt = info.endedAt ?: current.event.endedAt,
                canCancel = false,
                canAccessPaymentInfo = true,
                hasPaymentInfo = info.paymentInfo != null,
                payoutStatus = info.payout?.status
            )
            val updatedList = current.events.map { if (it.id == info.eventId) updatedEvent else it }
            current.copy(
                events = updatedList,
                event = updatedEvent,
                saving = false,
                paymentInfoLoading = false,
                paymentInfo = info,
                paymentInfoError = error,
                paymentInfoMessage = message
            )
        }
    }

    fun savePaymentInfo(form: PaymentInfoForm) {
        val current = state.value
        val event = current.event ?: return
        if (session.role != Role.ORGANIZER || !current.paymentInfoOpen || current.saving || current.paymentInfoLoading) return
        if (current.paymentInfo?.editable != true || current.paymentInfo.eventId != event.id) return
        val validationError = form.validate()
        if (validationError != null) {
            state.value = current.copy(paymentInfoError = validationError, paymentInfoMessage = null)
            return
        }
        state.value = current.copy(saving = true, paymentInfoError = null, paymentInfoMessage = null)
        viewModelScope.launch {
            try {
                val updated = repo.savePaymentInfo(event.id, form)
                applyPaymentInfoResult(
                    updated,
                    error = null,
                    message = "Đã lưu thông tin tài khoản nhận tiền thành công."
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val message = e.userMessage()
                if (e is ApiFailure && e.status == 409) {
                    state.update { it.copy(saving = false, paymentInfoLoading = true, paymentInfoError = message) }
                    fetchPaymentInfo(event.id, keepError = message)
                } else {
                    state.update { it.copy(saving = false, paymentInfoError = message) }
                }
            }
        }
    }
}
