package vn.natfuticket.gate.core

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.natfuticket.gate.R

val Soft = Color(0xFFF0EEE8)
val Green = Color(0xFF276545)
val Amber = Color(0xFF92400E)
val Sky = Color(0xFF075985)
val Red = Color(0xFFA32621)

// 24-unit outline grid. Labels and buttons provide the accessible names.
enum class Mark(val outline: String) {
    Calendar("M5 5H19Q21 5 21 7V19Q21 21 19 21H5Q3 21 3 19V7Q3 5 5 5ZM3 10H21M8 3V7M16 3V7M8 15H10M14 15H16"),
    Pin("M12 22Q4 14 4 10A8 8 0 1 1 20 10Q20 14 12 22ZM9 10A3 3 0 1 0 15 10A3 3 0 1 0 9 10"),
    Person("M8 7A4 4 0 1 0 16 7A4 4 0 1 0 8 7M4 21V19Q4 14 12 14Q20 14 20 19V21Z"),
    Ticket("M2 5H22V9A3 3 0 0 0 22 15V19H2V15A3 3 0 0 0 2 9ZM15 5V8M15 11V13M15 16V19"),
    Chart("M3 3V21H22M8 16V11M13 16V5M18 16V8"),
    Wallet("M21 10V7H5A2 2 0 0 1 5 3H18V7M3 5V18Q3 21 6 21H21V16M22 11H16A2.5 2.5 0 0 0 16 16H22ZM17 13.5H17.3"),
    Bank("M2 9L12 3L22 9ZM5 12V18M10 12V18M14 12V18M19 12V18M2 21H22"),
    Back("M20 12H4M11 5L4 12L11 19"),
    Chevron("M9 5L16 12L9 19"),
    Next("M4 12H20M13 5L20 12L13 19"),
    Reload("M21 4V10H15M21 10A9 9 0 1 0 20 17"),
    Logout("M10 4H4V20H10M10 12H22M17 7L22 12L17 17"),
    Search("M3 10A7 7 0 1 0 17 10A7 7 0 1 0 3 10M15 15L21 21"),
    Copy("M9 9H21V21H9ZM5 15H3V3H15V5"),
    Check("M4 12L10 18L20 6"),
    Alert("M12 3L22 21H2ZM12 10V14M12 17V17.3"),
    Orders("M5 3H19V22L15 19L12 22L9 19L5 22ZM9 8H15M9 12H15"),
    Grid("M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z"),
    Scan("M2 7V2H7M17 2H22V7M2 17V22H7M17 22H22V17M6 6H10V10H6ZM14 6H18V10H14ZM6 14H10V18H6ZM14 14H16V16H18V18M14 18H14.2"),
    Lock("M5 10H19V21H5ZM8 10V7A4 4 0 0 1 16 7V10M12 14V17"),
    Disable("M6 7A4 4 0 1 0 14 7A4 4 0 1 0 6 7M2 21V19Q2 14 10 14Q12 14 13 15M16 16L22 22M16 22L22 16"),
    Close("M6 6L18 18M6 18L18 6"),
    Plus("M4 12H20M12 4V20")
}

@Composable
fun Symbol(mark: Mark, tint: Color = Brick, size: Int = 20) {
    val path = remember(mark) { PathParser().parsePathString(mark.outline).toPath() }
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, tint, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Brand(large: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Image(painterResource(R.drawable.ic_ticket), null,
            Modifier.size(if (large) 42.dp else 32.dp).clip(RoundedCornerShape(10.dp)))
        Text("NATFU Ticket", color = Brick, fontWeight = FontWeight.Bold,
            fontSize = if (large) 23.sp else 18.sp, letterSpacing = (-0.5).sp)
    }
}

@Composable
fun SectionTitle(mark: Mark, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Symbol(mark)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Ink)
    }
}

@Composable
fun Meta(mark: Mark, value: String) {
    if (value.isBlank()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Symbol(mark, Muted, 16)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
fun Hero(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, Line)) {
        Column(Modifier.background(Brush.linearGradient(listOf(Color.White, Soft))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

fun tone(code: String?) = when (code) {
    "CONFIRMED", "SUCCESS", "SUCCEEDED", "VALID", "PAID", "ON_SALE", "OPEN", "PUBLISHED", "ONGOING", "ACTIVE" -> Green
    "PENDING", "PENDING_REVIEW", "WAITING", "SOLD_OUT", "NEEDS_REVIEW" -> Amber
    "CANCELLED", "FAILED", "REJECTED", "INACTIVE" -> Red
    "SCHEDULED", "USED", "PROCESSING" -> Sky
    else -> Color(0xFF525B65)
}

@Composable
fun StatusTag(code: String?, text: String = status(code)) {
    if (text.isBlank()) return
    val color = tone(code)
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = .075f),
        border = BorderStroke(1.dp, color.copy(alpha = .23f))) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(color, RoundedCornerShape(50)))
            Text(text, color = color, style = MaterialTheme.typography.labelMedium, letterSpacing = 0.sp)
        }
    }
}

@Composable
fun Meter(fraction: Float, color: Color = Brick) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFFE7E2D8))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color, RoundedCornerShape(50)))
    }
}

@Composable
fun Choice(label: String, selected: Boolean, click: () -> Unit) {
    FilterChip(selected, click, { Text(label, fontWeight = FontWeight.SemiBold) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(containerColor = Color.White, labelColor = Ink,
            selectedContainerColor = Ink, selectedLabelColor = Color.White),
        border = BorderStroke(1.dp, if (selected) Ink else Line))
}

@Composable
fun Empty(message: String, mark: Mark) {
    Panel {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Symbol(mark, Muted, 28)
            Hint(message)
        }
    }
}
