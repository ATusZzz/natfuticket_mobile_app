package vn.natfuticket.gate.core

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.natfuticket.gate.R
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val Brick = Color(0xFFC94932)
val Ink = Color(0xFF20252B)
val Muted = Color(0xFF68727C)
val Line = Color(0xFFE2DED5)
val Cream = Color(0xFFF6F4EF)
val Mint = Color(0xFF126448)
val Peach = Color(0xFFFAE8E1)
val BrandFont = FontFamily(
    Font(R.font.be_vietnam_pro_regular, FontWeight.Normal),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
    Font(R.font.be_vietnam_pro_bold, FontWeight.Bold)
)
val ticketTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontFamily = BrandFont, fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontFamily = BrandFont, fontSize = 20.sp),
        titleMedium = titleMedium.copy(fontFamily = BrandFont, fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontFamily = BrandFont),
        bodyLarge = bodyLarge.copy(fontFamily = BrandFont, fontSize = 15.sp, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(fontFamily = BrandFont, letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(fontFamily = BrandFont),
        labelLarge = labelLarge.copy(fontFamily = BrandFont, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = BrandFont, fontWeight = FontWeight.SemiBold),
        labelSmall = labelSmall.copy(fontFamily = BrandFont, fontWeight = FontWeight.SemiBold)
    )
}
val palette = lightColorScheme(primary = Brick, onPrimary = Color.White, secondary = Brick,
    secondaryContainer = Peach, onSecondaryContainer = Brick, background = Cream, onBackground = Ink,
    surface = Color.White, onSurface = Ink, surfaceVariant = Cream, onSurfaceVariant = Muted,
    surfaceContainer = Cream, surfaceContainerHigh = Color.White, surfaceContainerHighest = Soft,
    surfaceContainerLow = Cream, surfaceContainerLowest = Color.White, surfaceTint = Color.Transparent,
    outline = Color(0xFFD5CFC2), outlineVariant = Line)

@Composable
inline fun <reified T: ViewModel> scopedModel(key: Any, crossinline make: () -> T): T {
    val owner = remember(key) { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    return viewModel(viewModelStoreOwner = owner) { make() }
}

@Composable fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White,
        border = BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
@Composable fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted)
@Composable fun Caption(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = Brick, fontWeight = FontWeight.Bold)
@Composable fun Action(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(12.dp)) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}
@Composable fun Notice(text: String, success: Boolean = false) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        color = if (success) Color(0xFFE2F4EB) else Peach) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Symbol(if (success) Mark.Check else Mark.Alert, if (success) Mint else Red)
            Text(text, color = if (success) Mint else Red, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}
@Composable fun LineItem(label: String, text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(.42f), color = Muted, style = MaterialTheme.typography.bodyMedium)
        Text(text, Modifier.weight(.58f), textAlign = androidx.compose.ui.text.style.TextAlign.End,
            fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    }
}
private val vi = Locale.forLanguageTag("vi-VN")
private val fmt = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy", vi).withZone(ZoneId.of("Asia/Ho_Chi_Minh"))
fun date(value: String?) = runCatching { fmt.format(Instant.parse(value)) }.getOrElse { "Chưa có lịch" }
fun money(value: BigDecimal?) = value?.let { NumberFormat.getCurrencyInstance(vi).format(it) } ?: "—"
fun status(value: String?) = when (value) {
    "DRAFT" -> "Bản nháp"
    "PENDING_REVIEW" -> "Chờ duyệt"
    "REJECTED" -> "Bị từ chối"
    "PUBLISHED" -> "Đã công bố"
    "CANCELLED" -> "Đã hủy"
    "COMPLETED" -> "Đã kết thúc"
    "SCHEDULED" -> "Sắp diễn ra"
    "ONGOING" -> "Đang diễn ra"
    "PENDING" -> "Đang chờ"
    "SUCCESS", "PAID", "CONFIRMED" -> "Đã xác nhận"
    "REFUNDED" -> "Đã hoàn tiền"
    "USED" -> "Đã soát"
    "VALID" -> "Hợp lệ"
    "EXPIRED" -> "Đã hết hạn"
    "OPEN", "ON_SALE" -> "Đang bán"
    "SOLD_OUT" -> "Hết vé"
    "NOT_OPEN", "NOT_STARTED" -> "Chưa mở bán"
    "ENDED" -> "Ngừng bán"
    "WAITING" -> "Chờ xử lý"
    "PROCESSING" -> "Đang xử lý"
    "SUCCEEDED" -> "Đã hoàn thành"
    "FAILED" -> "Thất bại"
    "NEEDS_REVIEW" -> "Cần kiểm tra"
    else -> value.orEmpty()
}
