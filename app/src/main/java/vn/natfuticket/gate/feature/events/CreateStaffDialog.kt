package vn.natfuticket.gate.feature.events

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import vn.natfuticket.gate.R
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.AuthField

@Composable
internal fun CreateStaffDialog(
    event: Event, busy: Boolean, error: String?,
    dismiss: () -> Unit, clearError: () -> Unit, create: (StaffRegistration) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf<String?>(null) }
    fun edited() {
        invalid = null
        if (error != null) clearError()
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(
        dismissOnClickOutside = false, dismissOnBackPress = !busy, usePlatformDefaultWidth = false
    )) {
        val focus = LocalFocusManager.current
        val submit = {
            focus.clearFocus()
            val form = StaffRegistration(name, email, phone, password)
            invalid = form.error(confirmation)
            if (invalid == null && !busy) create(form)
        }
        Surface(Modifier.padding(16.dp).widthIn(max = 500.dp).fillMaxWidth(),
            shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Caption("NHÂN SỰ SOÁT VÉ")
                    SectionTitle(Mark.Person, "Tạo tài khoản nhân viên")
                    Meta(Mark.Ticket, event.title)
                }
                HorizontalDivider()
                AuthField("Họ tên", "Họ và tên nhân viên", R.drawable.ic_person, name,
                    { name = it; edited() }, !busy, KeyboardType.Text)
                AuthField("Email", "Email nhân viên", R.drawable.ic_mail, email,
                    { email = it; edited() }, !busy, KeyboardType.Email)
                AuthField("Số điện thoại", "0912345678", R.drawable.ic_phone, phone,
                    { phone = it; edited() }, !busy, KeyboardType.Phone)
                HorizontalDivider()
                Caption("BẢO MẬT")
                AuthField("Mật khẩu", "Mật khẩu ban đầu", R.drawable.ic_lock, password,
                    { password = it; edited() }, !busy, KeyboardType.Password, newPassword = true)
                Text("8–72 ký tự, có chữ hoa, chữ thường và số, không có khoảng trắng.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                AuthField("Xác nhận mật khẩu", "Nhập lại mật khẩu", R.drawable.ic_lock, confirmation,
                    { confirmation = it; edited() }, !busy, KeyboardType.Password, submit, newPassword = true)
                (invalid ?: error)?.let { Notice(it) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(dismiss, Modifier.heightIn(min = 48.dp), enabled = !busy,
                        shape = RoundedCornerShape(12.dp)) { Text("Hủy") }
                    Box(Modifier.weight(1f)) {
                        Action(if (busy) "Đang tạo…" else "Tạo tài khoản", !busy, submit)
                    }
                }
            }
        }
    }
}
