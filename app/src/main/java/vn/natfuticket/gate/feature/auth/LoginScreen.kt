package vn.natfuticket.gate.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.Locale
import vn.natfuticket.gate.R
import vn.natfuticket.gate.core.*

@Composable
fun LoginScreen(state: AuthState, vm: AuthViewModel) {
    var email by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(24.dp)
    val recovering = state.step != AuthStep.LOGIN
    val back = { focus.clearFocus(); vm.returnToLogin() }
    BackHandler(enabled = recovering, onBack = back)
    key(state.step) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Surface(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().shadow(5.dp, shape,
                    ambientColor = Ink.copy(alpha = 0.24f), spotColor = Ink.copy(alpha = 0.28f)),
                shape = shape, color = Color.White, border = BorderStroke(1.dp, Line)
            ) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Brand(large = true)
                    Spacer(Modifier.height(20.dp))
                    if (!recovering) {
                        Heading("Đăng nhập")
                        Spacer(Modifier.height(6.dp))
                    }
                    if (recovering) {
                        Text(if (state.pending == null) "Quên mật khẩu" else "Đặt lại mật khẩu",
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                    }
                    val intro = when (state.step) {
                        AuthStep.LOGIN -> "Nhà tổ chức và Nhân viên soát vé"
                        AuthStep.REQUEST_CODE -> "Nhập email đã xác thực để nhận mã OTP đặt lại mật khẩu."
                        AuthStep.RESET -> "Nhập mã OTP đã gửi đến " + state.pending?.email
                    }
                    Text(intro, color = Muted, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp, lineHeight = 20.sp, lineBreak = LineBreak.Heading))
                    Spacer(Modifier.height(22.dp))
                    if (state.step != AuthStep.RESET) {
                        val send = { focus.clearFocus(); vm.requestCode(email) }
                        AuthField("Địa chỉ Email", "Nhập địa chỉ email của bạn", R.drawable.ic_mail,
                            email, { email = it; vm.clearMessage() }, !state.busy, KeyboardType.Email,
                            if (recovering) send else null)
                        Spacer(Modifier.height(16.dp))
                        if (recovering) {
                            Message(state)
                            AuthSubmit("Gửi mã OTP", state.busy, submit = send)
                        } else {
                            var password by remember { mutableStateOf("") }
                            val login = { focus.clearFocus(); vm.login(email, password) }
                            AuthField("Mật khẩu", "Nhập mật khẩu của bạn", R.drawable.ic_lock,
                                password, { password = it; vm.clearMessage() }, !state.busy, KeyboardType.Password, login)
                            TextButton({ focus.clearFocus(); vm.startRecovery() },
                                Modifier.align(Alignment.End), enabled = !state.busy,
                                contentPadding = PaddingValues(start = 12.dp)) {
                                Text("Quên mật khẩu?", fontSize = 13.sp, letterSpacing = 0.3.sp)
                            }
                            Message(state)
                            AuthSubmit(if (state.busy) "Đang đăng nhập…" else "Đăng Nhập", state.busy, submit = login)
                        }
                    } else {
                        ResetForm(state, vm, requireNotNull(state.pending))
                    }
                    if (recovering) TextButton(back, enabled = !state.busy) { Text("Quay lại đăng nhập") }
                }
            }
        }
    }
}

@Composable
private fun Message(state: AuthState) {
    val message = state.error ?: state.notice ?: return
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Notice(message, success = state.error == null)
    }
    Spacer(Modifier.height(14.dp))
}

private fun countdown(seconds: Long) = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)

@Composable
private fun ResetForm(state: AuthState, vm: AuthViewModel, pending: PendingReset) {
    var otp by remember(pending) { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    var now by remember(pending) { mutableLongStateOf(Instant.now().epochSecond) }
    LaunchedEffect(pending) {
        while (now < maxOf(pending.expiresAt.epochSecond, pending.resendAt.epochSecond)) {
            delay(1000)
            now = Instant.now().epochSecond
        }
    }
    val expiresIn = pending.expiresAt.epochSecond - now
    val resendIn = pending.resendAt.epochSecond - now
    val enabled = !state.blocked && expiresIn > 0
    val submit = { focus.clearFocus(); vm.resetPassword(otp, password, confirmation) }
    AuthField("Mã OTP", "Nhập 6 số OTP", R.drawable.ic_otp, otp,
        { otp = it.filter { c -> c in '0'..'9' }.take(6); vm.clearMessage() }, !state.busy, KeyboardType.Number)
    Text(if (expiresIn > 0) "Mã còn hiệu lực " + countdown(expiresIn) else "Mã đã hết hạn. Vui lòng gửi lại mã.",
        color = if (expiresIn > 0) Muted else Brick, style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 6.dp))
    TextButton({ focus.clearFocus(); vm.requestCode(pending.email) }, enabled = !state.busy && resendIn <= 0) {
        Text(if (resendIn > 0) "Gửi lại mã (" + countdown(resendIn) + ")" else "Gửi lại mã")
    }
    AuthField("Mật khẩu mới", "Nhập mật khẩu mới", R.drawable.ic_lock, password,
        { password = it; vm.clearMessage() }, !state.busy, KeyboardType.Password, newPassword = true)
    if (password.isNotEmpty()) {
        val requirements = listOf(
            "Từ 8 đến 72 ký tự" to (password.length in 8..72 && password.toByteArray().size <= 72),
            "Có chữ hoa" to password.any { it in 'A'..'Z' },
            "Có chữ thường" to password.any { it in 'a'..'z' },
            "Có chữ số" to password.any { it in '0'..'9' }
        )
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            requirements.forEach { (label, met) ->
                Text((if (met) "✓ " else "• ") + label,
                    color = if (met) androidx.compose.ui.graphics.Color(0xFF217A50) else Muted,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    } else Spacer(Modifier.height(10.dp))
    AuthField("Xác nhận mật khẩu mới", "Nhập lại mật khẩu mới", R.drawable.ic_lock, confirmation,
        { confirmation = it; vm.clearMessage() }, !state.busy, KeyboardType.Password,
        if (enabled) submit else null, newPassword = true)
    Spacer(Modifier.height(16.dp))
    Message(state)
    AuthSubmit("Đặt lại mật khẩu", state.busy, enabled, submit)
}
