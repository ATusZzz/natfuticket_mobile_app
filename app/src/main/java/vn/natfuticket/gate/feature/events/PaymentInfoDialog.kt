package vn.natfuticket.gate.feature.events

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.natfuticket.gate.core.*

@Composable
internal fun PaymentInfoDialog(
    event: Event,
    loading: Boolean,
    saving: Boolean,
    data: OrganizerPaymentInfo?,
    error: String?,
    message: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onClearFeedback: () -> Unit,
    onSave: (PaymentInfoForm) -> Unit
) {
    var editing by remember(event.id) { mutableStateOf(false) }
    var initializedForData by remember(event.id) { mutableStateOf(false) }
    var showAccount by remember(event.id) { mutableStateOf(false) }
    var bankName by remember(event.id) { mutableStateOf("") }
    var holderName by remember(event.id) { mutableStateOf("") }
    var accountNumber by remember(event.id) { mutableStateOf("") }
    var localError by remember(event.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(data?.eventId, data?.paymentInfo, data?.editable, message) {
        if (data == null) return@LaunchedEffect
        val info = data.paymentInfo
        if (!initializedForData || message != null || !data.editable) {
            bankName = info?.bankName.orEmpty()
            holderName = info?.accountHolderName.orEmpty()
            accountNumber = info?.accountNumber.orEmpty()
            localError = null
            showAccount = false
            editing = if (!data.editable) false else (info == null && message == null)
            initializedForData = true
        }
    }

    val info = data?.paymentInfo
    val payout = data?.payout
    val focus = LocalFocusManager.current
    fun edited() {
        localError = null
        if (error != null) onClearFeedback()
    }
    fun cancelEdit() {
        localError = null
        onClearFeedback()
        if (info == null) onDismiss() else {
            bankName = info.bankName
            holderName = info.accountHolderName
            accountNumber = info.accountNumber
            editing = false
        }
    }
    WorkspaceDialog(
        title = if (editing && info != null) "Cập nhật thông tin nhận tiền" else "Thông tin nhận tiền và đối soát",
        icon = Mark.Wallet, dismiss = onDismiss, subtitle = event.title, busy = saving,
        footer = if (data == null) null else ({
            if (editing) {
                DialogActions("Hủy", ::cancelEdit, if (saving) "Đang lưu..." else "Lưu thông tin",
                    enabled = true, busy = saving) {
                    focus.clearFocus()
                    val form = PaymentInfoForm(bankName, holderName, accountNumber)
                    localError = form.validate()
                    if (localError == null) onSave(form)
                }
            } else if (data.editable) {
                DialogActions("Đóng", onDismiss, if (info == null) "Thêm thông tin" else "Chỉnh sửa",
                    enabled = true, busy = saving) {
                    bankName = info?.bankName.orEmpty()
                    holderName = info?.accountHolderName.orEmpty()
                    accountNumber = info?.accountNumber.orEmpty()
                    localError = null
                    onClearFeedback()
                    editing = true
                }
            } else {
                Action("Đóng", !saving, onDismiss)
            }
        })
    ) {
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Notice(it, success = true) }
        error?.takeIf { localError == null }?.let { Notice(it) }
        if (data == null) {
            if (loading) Hint("Đang tải thông tin nhận tiền và trạng thái đối soát...") else {
                Hint("Không thể tải thông tin nhận tiền.")
                Action("Thử lại", !loading, onRetry)
            }
            return@WorkspaceDialog
        }
        SectionTitle(Mark.Bank, "Tài khoản ngân hàng")
        if (payout?.status == "REJECTED") {
            Notice("Phiếu đối soát cần kiểm tra lại. Vui lòng rà soát và cập nhật thông tin tài khoản ngân hàng.")
        }
        if (editing) {
            BankField("Tên ngân hàng", "Ví dụ: Vietcombank", bankName, !saving) { bankName = it; edited() }
            BankField("Tên chủ tài khoản", "Ví dụ: NGUYỄN VĂN A", holderName, !saving) { holderName = it; edited() }
            BankField("Số tài khoản", "Ví dụ: 001234567890", accountNumber, !saving, true) { accountNumber = it; edited() }
            localError?.let { Notice(it) }
        } else if (info != null) {
            Surface(color = Cream, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Line)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Caption(info.bankName)
                    Text(info.accountHolderName, fontWeight = FontWeight.Bold)
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Hint("Số tài khoản")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (showAccount) info.accountNumber else maskAccountNumber(info.accountNumber),
                            Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton({ showAccount = !showAccount }) { Text(if (showAccount) "Ẩn" else "Hiện") }
                    }
                    info.updatedAt?.let { Hint("Cập nhật " + date(it)) }
                }
            }
        } else Hint("Chưa có thông tin tài khoản ngân hàng cho sự kiện này.")
        HorizontalDivider()
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(Mark.Orders, "Trạng thái đối soát")
            PayoutStatusBadge(payout?.status)
        }
        if (payout == null) {
            data.endedAt?.let { LineItem("Kết thúc", date(it)) }
            data.eligiblePayoutAt?.let { LineItem("Lập phiếu từ", date(it)) }
            Hint("Quản trị viên có thể lập phiếu từ thời điểm trên nếu sự kiện đủ điều kiện thanh toán.")
        } else {
            val label = when (payout.status) {
                "COMPLETED" -> "Số tiền đã thanh toán"
                "REJECTED" -> "Số tiền cần kiểm tra lại"
                else -> "Số tiền dự kiến thanh toán"
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Hint(label)
                Text(money(payout.netAmount), style = MaterialTheme.typography.headlineSmall,
                    color = if (payout.status == "COMPLETED") Green else Ink)
            }
            LineItem("Mã phiếu", payout.payoutCode ?: "—")
            if (payout.status == "COMPLETED" && payout.transferredAt != null) {
                LineItem("Chuyển khoản", date(payout.transferredAt))
            }
            if (!data.editable && payout.status in listOf("PENDING", "PROCESSING", "COMPLETED")) {
                Meta(Mark.Lock, "Thông tin nhận tiền đã được khóa chỉnh sửa vì phiếu đối soát ở trạng thái ${payoutStatusLabel(payout.status)}.")
            }
        }
    }
}

@Composable
private fun BankField(label: String, hint: String, value: String, enabled: Boolean,
    numeric: Boolean = false, change: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OrangeField(value, change, Modifier.fillMaxWidth().semantics { contentDescription = label },
            placeholder = { Text(hint, color = Muted) }, singleLine = true, enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                imeAction = if (numeric) ImeAction.Done else ImeAction.Next))
    }
}

@Composable
private fun PayoutStatusBadge(status: String?) {
    val (bg, fg) = when (status) {
        "PENDING" -> Color(0xFFFEF3C7) to Color(0xFF92400E)
        "PROCESSING" -> Color(0xFFE0F2FE) to Color(0xFF075985)
        "COMPLETED" -> Color(0xFFE2F4EB) to Mint
        "REJECTED" -> Peach to Color(0xFF922C1E)
        else -> Cream to Muted
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
    ) {
        Text(
            text = payoutStatusLabel(status),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}
