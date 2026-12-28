package vn.natfuticket.gate.feature.events

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.checkin.rememberGateOpen

@Composable
fun EventList(events: List<Event>, open: (Event) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    EventSummary(events)
    OrangeField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Tìm theo tên sự kiện") }, singleLine = true,
        trailingIcon = { Symbol(Mark.Search, Muted) })
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf("") + events.map { it.status }.distinct()).forEach { value ->
            Choice(if (value.isBlank()) "Tất cả" else status(value), filter == value) { filter = value }
        }
    }
    val visible = events.filter { it.title.contains(query.trim(), true) && (filter.isBlank() || it.status == filter) }
    if (visible.isEmpty()) Empty(if (events.isEmpty()) "Chưa có sự kiện nào." else "Không tìm thấy sự kiện phù hợp.", Mark.Calendar)
    visible.forEach { event -> EventCard(event) { open(event) } }
}

@Composable
fun EventDetail(s: EventsState, vm: EventsViewModel, gate: () -> Unit) {
    val event = s.event ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (s.section == Section.OVERVIEW && !s.loading && !s.saving && !s.paymentInfoOpen &&
        !event.allowPaymentInfo && event.status in listOf("PUBLISHED", "COMPLETED")) {
        LaunchedEffect(event.id, event.endedAt, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.watchEligibility(event.id) }
        }
    }
    var cancel by remember(event.id, event.allowCancel) { mutableStateOf(false) }
    if (s.order != null) {
        BookingDetail(s.order, s.detail, event)
        return
    }
    if (s.section == Section.STAFF && s.creatingStaff) {
        CreateStaffDialog(event, s.saving, s.staffError,
            dismiss = { vm.showStaffForm(false) }, clearError = { vm.showStaffForm(true) },
            create = vm::createStaff)
    }
    if (s.paymentInfoOpen) {
        PaymentInfoDialog(
            event = event,
            loading = s.paymentInfoLoading,
            saving = s.saving,
            data = s.paymentInfo,
            error = s.paymentInfoError,
            message = s.paymentInfoMessage,
            onDismiss = vm::closePaymentInfo,
            onRetry = vm::reloadPaymentInfo,
            onClearFeedback = vm::clearPaymentInfoFeedback,
            onSave = vm::savePaymentInfo
        )
    }
    if (s.loading || s.error != null || (s.saving && !s.creatingStaff && !s.paymentInfoOpen)) return
    when (s.section) {
        Section.OVERVIEW -> {
            Hero {
                SectionTitle(Mark.Wallet, "Doanh thu sự kiện")
                Text(money(event.revenue), style = MaterialTheme.typography.headlineSmall)
                HorizontalDivider()
                SalesMeter(event.soldTickets, event.totalTickets)
                val gateOpen = rememberGateOpen(event, s.shows)
                Action(if (gateOpen) "Soát vé và xem tiến độ" else "Xem tiến độ check-in",
                    s.shows.isNotEmpty(), gate)
            }
            if (event.missingPaymentInfo) {
                Panel {
                    Notice("Vui lòng bổ sung thông tin tài khoản ngân hàng để NATFU Ticket thực hiện đối soát và thanh toán doanh thu sự kiện.")
                    Action("Bổ sung ngay", !s.saving) { vm.openPaymentInfo() }
                }
            }
            SectionTitle(Mark.Calendar, "Lịch diễn")
            if (s.shows.isEmpty()) Hint("Chưa có suất diễn.")
            s.shows.forEach { show ->
                Panel {
                    ShowHeader(show)
                    show.ticketTypes?.takeIf { it.isNotEmpty() }?.let { types ->
                        HorizontalDivider()
                        SalesMeter(types.sumOf { it.soldQuantity }, types.sumOf { it.totalQuantity }, Green)
                    }
                }
            }
            if (event.allowPaymentInfo) {
                Action("Thông tin nhận tiền", !s.saving) { vm.openPaymentInfo() }
            } else if (event.allowCancel) {
                TextButton({ cancel = true }) {
                    Symbol(Mark.Alert, Red, 17)
                    Spacer(Modifier.width(8.dp))
                    Text("Hủy sự kiện", color = Red)
                }
            }
            if (cancel && event.allowCancel) CancelEvent(event, { cancel = false }) { vm.cancel(it) }
        }
        Section.TICKETS -> TicketSales(s, event)
        Section.REPORT -> Report(s)
        Section.ORDERS -> {
            SectionTitle(Mark.Orders, "Đơn đặt vé")
            var query by remember(s.search) { mutableStateOf(s.search) }
            OrangeField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Tìm đơn vé") },
                singleLine = true, trailingIcon = {
                    TextButton({ vm.open(event, Section.ORDERS, query = query) }) { Text("Tìm") }
                })
            s.orders?.let { orders ->
                BookingPage(orders, vm::detail) { vm.open(event, Section.ORDERS, it, s.search) }
            }
        }
        Section.STAFF -> {
            SectionTitle(Mark.Person, "Nhân sự soát vé (${s.members.size})")
            Action("Tạo tài khoản nhân viên", !s.saving) { vm.showStaffForm(true) }
            if (s.members.isEmpty()) Empty("Chưa có nhân viên được phân công.", Mark.Person)
            s.members.forEach { member ->
                var dialog by remember(member.accountId) { mutableStateOf("") }
                Panel {
                    StatusTag(if (member.active) "ACTIVE" else "INACTIVE", if (member.active) "Đang hoạt động" else "Đã vô hiệu hóa")
                    SectionTitle(Mark.Person, member.fullName)
                    Hint(member.email)
                    if (member.active) {
                        HorizontalDivider()
                        OutlinedButton({ dialog = "reset" }, Modifier.fillMaxWidth()) { Text("Đặt lại mật khẩu") }
                        TextButton({ dialog = "disable" }, Modifier.fillMaxWidth()) { Text("Vô hiệu hóa tài khoản", color = Red) }
                    }
                }
                if (dialog == "reset") ResetStaffPassword(member, { dialog = "" }) { a, b -> vm.reset(member, a, b) }
                if (dialog == "disable") DisableStaff(member, event, { dialog = "" }) { vm.deactivate(member) }
            }
        }
    }
}
