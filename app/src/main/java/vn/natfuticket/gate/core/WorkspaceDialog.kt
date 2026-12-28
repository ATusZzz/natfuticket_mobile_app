package vn.natfuticket.gate.core

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics


@Composable
internal fun WorkspaceDialog(
    title: String, icon: Mark, dismiss: () -> Unit,
    subtitle: String? = null, danger: Boolean = false, busy: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = { if (!busy) dismiss() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, dismissOnBackPress = !busy, dismissOnClickOutside = !busy
    )) {
        Surface(Modifier.imePadding().padding(16.dp).widthIn(max = 520.dp).fillMaxWidth(),
            color = Color.White, shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().background(Cream).padding(start = 18.dp, end = 6.dp, top = 16.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(if (danger) Color(0xFFFCE2DF) else Peach, RoundedCornerShape(13.dp))
                        .padding(11.dp)) { Symbol(icon, if (danger) Red else Brick, 22) }
                    Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(title, color = Ink, style = MaterialTheme.typography.titleMedium.copy(lineBreak = LineBreak.Heading),
                            fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp)
                        subtitle?.let { Hint(it) }
                    }
                    IconButton(dismiss, Modifier.semantics { contentDescription = "Đóng" }, enabled = !busy) {
                        Symbol(Mark.Close, Ink)
                    }
                }
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
                if (footer != null) {
                    HorizontalDivider()
                    Box(Modifier.fillMaxWidth().background(Cream).padding(horizontal = 18.dp, vertical = 14.dp)) { footer() }
                }
            }
        }
    }
}

@Composable
internal fun DialogActions(
    secondary: String, back: () -> Unit, primary: String, enabled: Boolean,
    danger: Boolean = false, busy: Boolean = false, submit: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val padding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(back, Modifier.heightIn(min = 48.dp), shape = shape, enabled = !busy,
            contentPadding = padding, colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Ink)) {
            Text(secondary)
        }
        Button(submit, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled && !busy, shape = shape,
            contentPadding = padding, colors = ButtonDefaults.buttonColors(containerColor = if (danger) Red else Brick)) {
            Text(primary, fontWeight = FontWeight.Bold)
        }
    }
}
