package vn.natfuticket.gate.feature.events

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.natfuticket.gate.core.*

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily

private fun bookingLabel(code: String) = if (code == "PENDING") "Chờ thanh toán" else status(code)

@Composable
internal fun BookingPage(orders: Orders, inspect: (Order) -> Unit, page: (Int) -> Unit) {
    var filter by remember(orders) { mutableStateOf("") }
    val groups = orders.items.groupingBy { it.status }.eachCount()
    if (orders.items.isEmpty()) {
        Empty("Không có đơn vé phù hợp.", Mark.Orders)
    } else {
        if (orders.totalPages > 1) Hint("Lọc trong trang ${orders.page + 1} / ${orders.totalPages}")
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Tất cả (${orders.items.size})", filter.isEmpty()) { filter = "" }
            groups.forEach { (code, n) ->
                Choice("${bookingLabel(code)} ($n)", filter == code) { filter = code }
            }
        }
        orders.items.filter { filter.isEmpty() || it.status == filter }.forEach { order ->
            Surface({ inspect(order) }, Modifier.fillMaxWidth(), color = Color.White,
                shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Line)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(order.bookingCode, Modifier.weight(1f), fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        StatusTag(order.status, bookingLabel(order.status))
                    }
                    Meta(Mark.Person, order.contactName.orEmpty())
                    Meta(Mark.Calendar, date(order.bookingDate))
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Hint("${order.ticketQuantity} vé")
                            Text(money(order.totalAmount), fontWeight = FontWeight.Bold)
                        }
                        Text("Xem chi tiết", style = MaterialTheme.typography.labelMedium, color = Brick)
                        Spacer(Modifier.width(6.dp))
                        Symbol(Mark.Next, Brick, 16)
                    }
                }
            }
        }
    }
    if (orders.totalPages > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton({ page(orders.page - 1) }, enabled = orders.page > 0) { Text("Trước") }
        Text("${orders.page + 1} / ${orders.totalPages}", fontWeight = FontWeight.Bold)
        OutlinedButton({ page(orders.page + 1) }, enabled = orders.page + 1 < orders.totalPages) { Text("Sau") }
    }
}

@Composable
internal fun BookingDetail(order: Order, detail: OrderDetail?, event: Event) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(order.bookingCode) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) { kotlinx.coroutines.delay(1800); copied = false }
    }
    Hero {
        Caption("MÃ ĐƠN")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(order.bookingCode, Modifier.weight(1f), fontWeight = FontWeight.Bold,
                fontSize = 18.sp, fontFamily = FontFamily.Monospace)
            IconButton({
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Mã đơn", order.bookingCode)))
                    copied = true
                }
            }, Modifier.semantics { contentDescription = if (copied) "Đã sao chép" else "Sao chép mã đơn" }) {
                Symbol(if (copied) Mark.Check else Mark.Copy, if (copied) Green else Brick)
            }
        }
        StatusTag(order.status, bookingLabel(order.status))
        HorizontalDivider()
        Hint("Tổng tiền · ${order.ticketQuantity} vé")
        Text(money(order.totalAmount), style = MaterialTheme.typography.headlineSmall)
        detail?.paymentMethod?.let {
            Meta(Mark.Wallet, when (it) {
                "SEPAY" -> "Chuyển khoản (SePay)"
                "FREE" -> "Miễn phí"
                "VNPAY" -> "VNPay"
                else -> it
            })
        }
    }
    Panel {
        SectionTitle(Mark.Person, "Khách hàng")
        Text(order.contactName ?: "—", fontWeight = FontWeight.Bold)
        Meta(Mark.Calendar, "Đặt lúc " + date(order.bookingDate))
        Meta(Mark.Ticket, event.title)
    }
    if (detail == null) return
    SectionTitle(Mark.Ticket, "Danh sách vé (${detail.tickets.size})")
    if (detail.tickets.isEmpty()) Hint("Chưa có vé được phát hành.")
    detail.tickets.forEach { ticket ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ticket.ticketTypeName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                StatusTag(ticket.status)
            }
            Text(ticket.ticketCode, Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(10.dp)).padding(10.dp),
                fontFamily = FontFamily.Monospace, fontSize = 14.sp)
            ticket.checkInTime?.let { Meta(Mark.Check, "Đã soát lúc " + date(it)) }
        }
    }
    if (detail.refunds.isNotEmpty()) Panel {
        SectionTitle(Mark.Wallet, "Hoàn tiền")
        detail.refunds.forEach {
            HorizontalDivider()
            StatusTag(it.status)
            LineItem(it.refundCode, money(it.amount))
        }
    }
}
