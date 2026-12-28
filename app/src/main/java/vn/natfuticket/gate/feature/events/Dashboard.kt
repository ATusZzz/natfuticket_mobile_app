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

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import java.text.NumberFormat
import java.util.Locale

private val icons = mapOf(Section.OVERVIEW to Mark.Grid, Section.TICKETS to Mark.Ticket,
    Section.ORDERS to Mark.Orders, Section.REPORT to Mark.Chart, Section.STAFF to Mark.Person)

@Composable
internal fun EventNavigation(current: Section, enabled: Boolean, choose: (Section) -> Unit) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().background(Color.White)) {
        Section.entries.forEach { tab ->
            val active = current == tab
            val tint = if (active) Brick else Muted
            Column(Modifier.weight(1f).selectable(active, enabled, Role.Tab) { choose(tab) }
                .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.background(if (active) Peach else Color.Transparent, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 5.dp)) { Symbol(icons.getValue(tab), tint) }
                Text(tab.label, color = tint, fontWeight = FontWeight.SemiBold, fontSize = 11.sp,
                    lineHeight = 15.sp, letterSpacing = 0.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

internal fun count(value: Long): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(value)

@Composable
internal fun SalesMeter(sold: Long, total: Long, color: Color = Brick) {
    val ratio = if (total > 0) sold.toFloat() / total else 0f
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Đã bán ${count(sold)} / ${count(total)} vé", Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        if (total > 0) Text(NumberFormat.getPercentInstance(Locale.forLanguageTag("vi-VN")).format(ratio),
            color = color, fontWeight = FontWeight.Bold)
    }
    Meter(ratio, color)
}

@Composable
internal fun EventSummary(events: List<Event>) {
    Hero {
        Caption("BÀN LÀM VIỆC  /  NHÀ TỔ CHỨC")
        Heading("Sự kiện của tôi")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Sự kiện", count(events.size.toLong()), Mark.Calendar)
            Metric("Vé đã bán", count(events.sumOf { it.soldTickets }), Mark.Ticket)
        }
    }
}

@Composable
private fun RowScope.Metric(label: String, amount: String, mark: Mark) {
    Column(Modifier.weight(1f).background(Color.White, RoundedCornerShape(14.dp))
        .border(1.dp, Line, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Meta(mark, label)
        Heading(amount)
    }
}

@Composable
internal fun EventCard(event: Event, open: () -> Unit) {
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            StatusTag(event.status)
            Hint("${event.showCount} suất")
        }
        Heading(event.title)
        Meta(Mark.Calendar, date(event.startDate))
        Meta(Mark.Pin, listOfNotNull(event.venueName, event.city).joinToString(" · "))
        HorizontalDivider()
        SalesMeter(event.soldTickets, event.totalTickets)
        Button(open, Modifier.fillMaxWidth().heightIn(min = 46.dp), shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Peach, contentColor = Brick)) {
            Text("Quản lý sự kiện")
            Spacer(Modifier.width(8.dp))
            Symbol(Mark.Next, Brick, 18)
        }
    }
}

@Composable
internal fun ShowHeader(show: Show) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.background(Peach, RoundedCornerShape(12.dp)).padding(11.dp)) { Symbol(Mark.Calendar) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(show.showName, fontWeight = FontWeight.Bold)
            Hint(date(show.startTime))
            Meta(Mark.Pin, listOfNotNull(show.venueName, show.city).joinToString(" · "))
        }
    }
}

@Composable
internal fun TicketSales(s: EventsState, event: Event) {
    Hero {
        SectionTitle(Mark.Ticket, "Tình trạng bán vé")
        Hint("Toàn sự kiện · ${event.showCount} suất")
        SalesMeter(event.soldTickets, event.totalTickets)
    }
    if (s.shows.isEmpty()) Empty("Chưa có suất diễn.", Mark.Calendar)
    s.shows.forEach { show ->
        Panel {
            ShowHeader(show)
            if (show.ticketTypes.isNullOrEmpty()) Hint("Chưa có loại vé.")
            show.ticketTypes.orEmpty().forEach { type ->
                val inventory = s.inventory.find { it.showId == show.showId }?.ticketTypes?.find { it.ticketTypeId == type.ticketTypeId }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(type.ticketTypeName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    StatusTag(type.status)
                }
                SalesMeter(type.soldQuantity, type.totalQuantity, tone(type.status))
                if (inventory != null) {
                    Row(Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(10.dp)).padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Đang giữ  ${count(inventory.heldQuantity)}", Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge, color = Amber)
                        Text("Còn trống  ${count(inventory.availableQuantity)}", Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge, color = Green)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Report(s: EventsState) {
    s.revenue?.let {
        Hero {
            SectionTitle(Mark.Wallet, "Doanh thu")
            Text(money(it.totalRevenue), style = MaterialTheme.typography.headlineSmall)
            HorizontalDivider()
            LineItem("Phí nền tảng", money(it.platformFee))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Thực nhận", Modifier.weight(.4f), color = Green, fontWeight = FontWeight.SemiBold)
                Text(money(it.netRevenue), Modifier.weight(.6f), fontWeight = FontWeight.Bold, color = Green,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
    s.stats?.let { stats ->
        Panel {
            SectionTitle(Mark.Ticket, "Thống kê vé")
            LineItem("Đã phát hành", count(stats.issuedTickets))
            LineItem("Đã bán", count(stats.soldTickets))
            LineItem("Đã check-in", count(stats.checkedInTickets))
        }
        Panel {
            SectionTitle(Mark.Chart, "Vé bán theo ngày")
            Hint("Ngày có vé bán trong 30 ngày qua")
            val sales = stats.dailySales.filter { it.ticketsSold > 0 }
            if (sales.isEmpty()) Hint("Chưa có giao dịch trong kỳ.")
            val peak = sales.maxOfOrNull { it.ticketsSold } ?: 1L
            sales.takeLast(30).forEach { day ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val label = runCatching { java.time.LocalDate.parse(day.day)
                        .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(day.day)
                    Text(label, style = MaterialTheme.typography.bodySmall, color = Muted)
                    Box(Modifier.weight(1f)) { Meter(day.ticketsSold.toFloat() / peak, if (day.ticketsSold == peak) Green else Brick) }
                    Text("${count(day.ticketsSold)} vé", Modifier.widthIn(min = 58.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
