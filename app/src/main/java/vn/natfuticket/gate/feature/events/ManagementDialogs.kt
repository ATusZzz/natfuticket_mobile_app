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

import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import vn.natfuticket.gate.R
import vn.natfuticket.gate.feature.auth.AuthField

@Composable
private fun MemberIdentity(member: Member) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).background(Soft, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center) {
            Text(member.fullName.trim().split(" ").last().take(1).uppercase(), color = Ink, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(member.fullName, fontWeight = FontWeight.Bold)
            Hint(member.email)
        }
    }
    HorizontalDivider()
}

@Composable
internal fun ResetStaffPassword(member: Member, close: () -> Unit, reset: (String, String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val valid = password.length in 8..72 && password.any(Char::isDigit) && password.any(Char::isLowerCase) &&
        password.any(Char::isUpperCase) && password.none(Char::isWhitespace)
    val matches = confirmation == password
    WorkspaceDialog("Đặt lại mật khẩu", Mark.Lock, close, footer = {
        DialogActions("Quay lại", close, "Lưu mật khẩu", valid && matches) {
            close()
            reset(password, confirmation)
        }
    }) {
        MemberIdentity(member)
        AuthField("Mật khẩu mới", "Nhập mật khẩu mới", R.drawable.ic_lock, password,
            { password = it }, true, KeyboardType.Password, newPassword = true)
        Text("8–72 ký tự, có chữ hoa, chữ thường và số, không có khoảng trắng.",
            color = if (valid) Green else Muted, style = MaterialTheme.typography.bodySmall)
        AuthField("Xác nhận mật khẩu", "Nhập lại mật khẩu mới", R.drawable.ic_lock, confirmation,
            { confirmation = it }, true, KeyboardType.Password, newPassword = true)
        if (confirmation.isNotEmpty()) {
            Text(if (matches) "Mật khẩu trùng khớp." else "Mật khẩu chưa khớp.",
                color = if (matches) Green else Red, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun DisableStaff(member: Member, event: Event, close: () -> Unit, disable: () -> Unit) {
    WorkspaceDialog("Vô hiệu hóa tài khoản?", Mark.Disable, close, danger = true, footer = {
        DialogActions("Quay lại", close, "Vô hiệu hóa", enabled = true, danger = true) {
            close()
            disable()
        }
    }) {
        MemberIdentity(member)
        Text("Nhân viên này sẽ mất quyền soát vé tại sự kiện sau.", style = MaterialTheme.typography.bodyMedium)
        SectionTitle(Mark.Ticket, event.title)
    }
}

@Composable
internal fun CancelEvent(event: Event, close: () -> Unit, cancel: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    WorkspaceDialog("Hủy sự kiện?", Mark.Alert, close, danger = true, footer = {
        DialogActions("Quay lại", close, "Xác nhận hủy", reason.isNotBlank() && reason.length <= 500, danger = true) {
            close()
            cancel(reason)
        }
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(event.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Meta(Mark.Calendar, date(event.startDate))
        }
        Surface(color = Color(0xFFFFF6E6), shape = RoundedCornerShape(12.dp)) {
            Text("Sự kiện sẽ ngừng bán vé. Hệ thống sẽ xử lý các khoản hoàn tiền đủ điều kiện.",
                Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = Amber)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Lý do hủy *", style = MaterialTheme.typography.labelLarge)
                Text("${reason.length}/500", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            OrangeField(reason, { reason = it.take(500) }, Modifier.fillMaxWidth().heightIn(min = 108.dp)
                .semantics { contentDescription = "Lý do hủy" }, maxLines = 4,
                placeholder = { Text("Nhập lý do hủy sự kiện") })
        }
    }
}
