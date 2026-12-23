package vn.natfuticket.gate.feature.events

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.checkin.rememberGateOpen

@Composable
fun EventList(events: List<Event>, open: (Event) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    Heading("Sự kiện của tôi")
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Tìm theo tên sự kiện") }, singleLine = true)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf("") + events.map { it.status }.distinct()).forEach { value ->
            FilterChip(filter == value, { filter = value }, { Text(if (value.isBlank()) "Tất cả" else status(value)) })
        }
    }
    val visible = events.filter { it.title.contains(query.trim(), true) && (filter.isBlank() || it.status == filter) }
    if (visible.isEmpty()) Hint(if (events.isEmpty()) "Chưa có sự kiện nào." else "Không tìm thấy sự kiện phù hợp.")
    visible.forEach { event ->
        Panel {
            Caption(status(event.status) + "  ·  " + event.showCount + " suất")
            Heading(event.title)
            Hint(date(event.startDate))
            event.venueName?.let { Hint(listOfNotNull(it, event.city).joinToString(" · ")) }
            LineItem("Vé đã bán", "${event.soldTickets} / ${event.totalTickets}")
            OutlinedButton({ open(event) }, Modifier.fillMaxWidth()) { Text("Quản lý sự kiện") }
        }
    }
}

@Composable
private fun ConfirmAction(title: String, body: String, confirm: String, close: () -> Unit,
    action: (String, String) -> Unit, reason: Boolean = false, password: Boolean = false) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val allowed = when {
        reason -> first.isNotBlank() && first.length <= 500
        password -> first.length in 8..72 && second == first && first.any(Char::isDigit) &&
            first.any(Char::isLowerCase) && first.any(Char::isUpperCase) && first.none(Char::isWhitespace)
        else -> true
    }
    AlertDialog(onDismissRequest = close, title = { Text(title) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(body)
            if (reason) OutlinedTextField(first, { first = it.take(500) }, label = { Text("Lý do hủy") }, maxLines = 4)
            if (password) {
                Hint("8–72 ký tự gồm chữ hoa, chữ thường và số, không có khoảng trắng.")
                OutlinedTextField(first, { first = it }, label = { Text("Mật khẩu mới") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(second, { second = it }, label = { Text("Xác nhận mật khẩu") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation())
            }
        }
    }, confirmButton = { Button({ close(); action(first, second) }, enabled = allowed) { Text(confirm) } },
        dismissButton = { TextButton(close) { Text("Quay lại") } })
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
        Heading(s.order.bookingCode)
        Panel {
            Text(s.order.contactName.orEmpty(), fontWeight = FontWeight.Bold)
            Hint(date(s.order.bookingDate))
            LineItem(status(s.order.status), money(s.order.totalAmount))
            s.detail?.paymentMethod?.let { LineItem("Thanh toán", it) }
            s.detail?.tickets?.forEach { ticket ->
                HorizontalDivider()
                Text(ticket.ticketCode, fontWeight = FontWeight.Bold)
                LineItem(ticket.ticketTypeName, status(ticket.status))
                ticket.checkInTime?.let { Hint(date(it)) }
            }
            s.detail?.refunds?.forEach { LineItem("Hoàn tiền · " + status(it.status), money(it.amount)) }
        }
        return
    }
    Caption(status(event.status))
    Heading(event.title)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Section.entries.forEach { tab ->
            FilterChip(s.section == tab, { vm.open(event, tab) }, { Text(tab.label) }, enabled = !s.saving)
        }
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
            Panel {
                LineItem("Đã bán", "${event.soldTickets} / ${event.totalTickets} vé")
                LineItem("Doanh thu", money(event.revenue))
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
            Text("Lịch diễn", fontWeight = FontWeight.Bold)
            if (s.shows.isEmpty()) Hint("Chưa có suất diễn.")
            s.shows.forEach { show ->
                Panel {
                    Text(show.showName, fontWeight = FontWeight.Bold)
                    Hint(date(show.startTime))
                    show.venueName?.let { Hint(it) }
                }
            }
            if (event.allowPaymentInfo) {
                Action("Thông tin nhận tiền", !s.saving) { vm.openPaymentInfo() }
            } else if (event.allowCancel) {
                TextButton({ cancel = true }) { Text("Hủy sự kiện") }
            }
            if (cancel && event.allowCancel) ConfirmAction("Hủy sự kiện?", "Sự kiện “${event.title}” sẽ ngừng bán vé. Hệ thống sẽ xử lý các khoản hoàn tiền đủ điều kiện.",
                "Xác nhận hủy", { cancel = false }, { reason, _ -> vm.cancel(reason) }, reason = true)
        }
        Section.TICKETS -> {
            if (s.shows.isEmpty()) Hint("Chưa có suất diễn.")
            s.shows.forEach { show ->
                Panel {
                    Text(show.showName, fontWeight = FontWeight.Bold)
                    Hint(date(show.startTime))
                    if (show.ticketTypes.isNullOrEmpty()) Hint("Chưa có loại vé.")
                    show.ticketTypes.orEmpty().forEach { type ->
                        val inventory = s.inventory.find { it.showId == show.showId }?.ticketTypes?.find { it.ticketTypeId == type.ticketTypeId }
                        HorizontalDivider()
                        Text(type.ticketTypeName, fontWeight = FontWeight.SemiBold)
                        Caption(status(type.status))
                        LineItem("Vé đã bán", "${type.soldQuantity} / ${type.totalQuantity}")
                        if (inventory != null) {
                            LineItem("Đang giữ", inventory.heldQuantity.toString())
                            LineItem("Còn trống", inventory.availableQuantity.toString())
                        }
                    }
                }
            }
        }
        Section.REPORT -> {
            s.revenue?.let {
                Panel {
                    LineItem("Doanh thu", money(it.totalRevenue))
                    LineItem("Phí nền tảng", money(it.platformFee))
                    LineItem("Thực nhận", money(it.netRevenue))
                }
            }
            s.stats?.let { stats ->
                Panel {
                    Text("Thống kê vé", fontWeight = FontWeight.Bold)
                    LineItem("Đã phát hành", stats.issuedTickets.toString())
                    LineItem("Đã bán", stats.soldTickets.toString())
                    LineItem("Đã check-in", stats.checkedInTickets.toString())
                    HorizontalDivider()
                    Hint("Ngày có vé bán trong 30 ngày qua")
                    val sales = stats.dailySales.filter { it.ticketsSold > 0 }
                    if (sales.isEmpty()) Hint("Chưa có giao dịch trong kỳ.")
                    val peak = sales.maxOfOrNull { it.ticketsSold } ?: 1L
                    sales.takeLast(30).forEach { day ->
                        LineItem(day.day, "${day.ticketsSold} vé")
                        LinearProgressIndicator(progress = { day.ticketsSold.toFloat() / peak }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        Section.ORDERS -> {
            var query by remember(s.search) { mutableStateOf(s.search) }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Tìm đơn vé") },
                singleLine = true, trailingIcon = {
                    TextButton({ vm.open(event, Section.ORDERS, query = query) }) { Text("Tìm") }
                })
            s.orders?.let { orders ->
                if (orders.items.isEmpty()) Hint("Không có đơn vé phù hợp.")
                orders.items.forEach { order ->
                    Panel {
                        Caption(status(order.status))
                        Text(order.bookingCode, fontWeight = FontWeight.Bold)
                        Hint(order.contactName.orEmpty())
                        LineItem("${order.ticketQuantity} vé", money(order.totalAmount))
                        TextButton({ vm.detail(order) }) { Text("Xem chi tiết") }
                    }
                }
                if (orders.totalPages > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ vm.open(event, Section.ORDERS, orders.page - 1, s.search) }, enabled = orders.page > 0) { Text("Trước") }
                    Text("${orders.page + 1} / ${orders.totalPages}", Modifier.padding(12.dp))
                    TextButton({ vm.open(event, Section.ORDERS, orders.page + 1, s.search) },
                        enabled = orders.page + 1 < orders.totalPages) { Text("Sau") }
                }
            }
        }
        Section.STAFF -> {
            Action("Tạo tài khoản nhân viên", !s.saving) { vm.showStaffForm(true) }
            if (s.members.isEmpty()) Hint("Chưa có nhân viên được phân công.")
            s.members.forEach { member ->
                var dialog by remember(member.accountId) { mutableStateOf("") }
                Panel {
                    Caption(if (member.active) "Đang hoạt động" else "Đã vô hiệu hóa")
                    Text(member.fullName, fontWeight = FontWeight.Bold)
                    Hint(member.email)
                    if (member.active) {
                        OutlinedButton({ dialog = "reset" }) { Text("Đặt lại mật khẩu") }
                        TextButton({ dialog = "disable" }) { Text("Vô hiệu hóa tài khoản") }
                    }
                }
                if (dialog == "reset") ConfirmAction("Đặt lại mật khẩu", member.email, "Lưu mật khẩu",
                    { dialog = "" }, { a,b -> vm.reset(member, a, b) }, password = true)
                if (dialog == "disable") ConfirmAction("Vô hiệu hóa tài khoản?", "Nhân viên ${member.fullName} sẽ mất quyền soát vé tại sự kiện này.",
                    "Vô hiệu hóa", { dialog = "" }, { _,_ -> vm.deactivate(member) })
            }
        }
    }
}
