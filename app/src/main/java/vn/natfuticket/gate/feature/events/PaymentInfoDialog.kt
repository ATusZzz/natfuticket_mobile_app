package vn.natfuticket.gate.feature.events

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(
            dismissOnClickOutside = !saving,
            dismissOnBackPress = !saving,
            usePlatformDefaultWidth = false
        )
    ) {
        val focus = LocalFocusManager.current
        Surface(
            Modifier
                .padding(16.dp)
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(22.dp),
            color = Cream
        ) {
            Column(
                Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Caption("ĐỐI SOÁT & THANH TOÁN")
                        Heading("Thông tin nhận tiền và đối soát")
                        Hint(event.title)
                    }
                    TextButton(onDismiss, enabled = !saving) { Text("Đóng") }
                }

                if (loading || saving) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }

                message?.let { Notice(it, success = true) }
                (localError ?: error)?.let { Notice(it) }

                if (loading && data == null) {
                    Panel {
                        Hint("Đang tải thông tin nhận tiền và trạng thái đối soát...")
                    }
                } else if (data == null) {
                    Panel {
                        Hint("Không thể tải thông tin nhận tiền.")
                        Action("Thử lại", !loading, onRetry)
                    }
                } else {
                    val info = data.paymentInfo
                    val payout = data.payout
                    val editable = data.editable
                    val lockedByPayout = !editable && payout?.status in listOf("PENDING", "PROCESSING", "COMPLETED")

                    // PHẦN 1: THÔNG TIN TÀI KHOẢN NGÂN HÀNG
                    Panel {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Thông tin tài khoản ngân hàng", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            if (!editing && editable) {
                                TextButton(
                                    onClick = {
                                        bankName = info?.bankName.orEmpty()
                                        holderName = info?.accountHolderName.orEmpty()
                                        accountNumber = info?.accountNumber.orEmpty()
                                        localError = null
                                        onClearFeedback()
                                        editing = true
                                    },
                                    enabled = !saving
                                ) {
                                    Text(if (info == null) "Thêm thông tin" else "Chỉnh sửa")
                                }
                            }
                        }

                        if (editing) {
                            if (payout?.status == "REJECTED") {
                                Notice("Phiếu đối soát cần kiểm tra lại. Vui lòng cập nhật lại thông tin tài khoản ngân hàng chính xác.")
                            }

                            OutlinedTextField(
                                value = bankName,
                                onValueChange = {
                                    bankName = it
                                    localError = null
                                    if (error != null) onClearFeedback()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = "Tên ngân hàng" },
                                label = { Text("Tên ngân hàng") },
                                placeholder = { Text("Ví dụ: Vietcombank, Techcombank...") },
                                singleLine = true,
                                enabled = !saving,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                            )

                            OutlinedTextField(
                                value = holderName,
                                onValueChange = {
                                    holderName = it
                                    localError = null
                                    if (error != null) onClearFeedback()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = "Tên chủ tài khoản" },
                                label = { Text("Tên chủ tài khoản") },
                                placeholder = { Text("Ví dụ: NGUYỄN VĂN A") },
                                singleLine = true,
                                enabled = !saving,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                            )

                            OutlinedTextField(
                                value = accountNumber,
                                onValueChange = {
                                    accountNumber = it
                                    localError = null
                                    if (error != null) onClearFeedback()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = "Số tài khoản" },
                                label = { Text("Số tài khoản") },
                                placeholder = { Text("Ví dụ: 001234567890") },
                                singleLine = true,
                                enabled = !saving,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                )
                            )

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        localError = null
                                        onClearFeedback()
                                        if (info == null) {
                                            onDismiss()
                                        } else {
                                            bankName = info.bankName
                                            holderName = info.accountHolderName
                                            accountNumber = info.accountNumber
                                            editing = false
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    enabled = !saving,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Hủy")
                                }
                                Box(Modifier.weight(1f)) {
                                    Action(
                                        text = if (saving) "Đang lưu..." else "Lưu thông tin",
                                        enabled = !saving
                                    ) {
                                        focus.clearFocus()
                                        val form = PaymentInfoForm(bankName, holderName, accountNumber)
                                        val validation = form.validate()
                                        if (validation != null) {
                                            localError = validation
                                        } else {
                                            localError = null
                                            onSave(form)
                                        }
                                    }
                                }
                            }
                        } else if (info != null) {
                            LineItem("Ngân hàng", info.bankName)
                            LineItem("Chủ tài khoản", info.accountHolderName)
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Số tài khoản", Modifier.weight(1f), color = Muted)
                                Text(
                                    text = if (showAccount) info.accountNumber else maskAccountNumber(info.accountNumber),
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = { showAccount = !showAccount },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(if (showAccount) "Ẩn" else "Hiện")
                                }
                            }
                            info.updatedAt?.let { LineItem("Cập nhật gần nhất", date(it)) }
                        } else {
                            Hint("Chưa có thông tin tài khoản ngân hàng cho sự kiện này.")
                        }

                        if (lockedByPayout) {
                            Surface(
                                Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = Cream,
                                border = BorderStroke(1.dp, Line)
                            ) {
                                Text(
                                    text = "Thông tin nhận tiền đã được khóa chỉnh sửa vì phiếu đối soát ở trạng thái ${payoutStatusLabel(payout?.status)}.",
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Muted
                                )
                            }
                        }
                    }

                    // PHẦN 2: TRẠNG THÁI ĐỐI SOÁT
                    Panel {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Trạng thái đối soát", fontWeight = FontWeight.Bold)
                            PayoutStatusBadge(payout?.status)
                        }

                        if (payout == null) {
                            data.endedAt?.let { LineItem("Thời gian kết thúc", date(it)) }
                            data.eligiblePayoutAt?.let { LineItem("Sớm nhất có thể lập phiếu", date(it)) }
                            Hint("Quản trị viên có thể lập phiếu từ thời điểm trên nếu sự kiện đáp ứng đủ điều kiện thanh toán.")
                        } else {
                            if (payout.status == "REJECTED") {
                                Notice("Phiếu đối soát cần kiểm tra lại. Vui lòng rà soát và cập nhật lại thông tin tài khoản ngân hàng.")
                            }
                            LineItem("Mã phiếu", payout.payoutCode ?: "—")
                            val amountLabel = when (payout.status) {
                                "COMPLETED" -> "Số tiền đã thanh toán"
                                "REJECTED" -> "Số tiền cần kiểm tra lại"
                                else -> "Số tiền dự kiến thanh toán"
                            }
                            LineItem(amountLabel, money(payout.netAmount))
                            if (payout.status == "COMPLETED" && payout.transferredAt != null) {
                                LineItem("Thời gian chuyển khoản", date(payout.transferredAt))
                            }
                        }
                    }

                    if (!editing) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            enabled = !saving,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Đóng")
                        }
                    }
                }
            }
        }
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
