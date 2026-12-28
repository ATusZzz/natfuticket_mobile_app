package vn.natfuticket.gate.feature.auth

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.natfuticket.gate.R
import vn.natfuticket.gate.core.*

private val fieldShape = RoundedCornerShape(12.dp)

@Composable
internal fun AuthField(
    label: String, hint: String, @DrawableRes icon: Int,
    value: String, change: (String) -> Unit, enabled: Boolean,
    keyboard: KeyboardType, done: (() -> Unit)? = null, newPassword: Boolean = false
) {
    val accent = Brick
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val password = keyboard == KeyboardType.Password
    var reveal by remember { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyMedium.copy(color = Ink, lineHeight = 21.sp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.35.sp), color = Ink)
        BasicTextField(
            value = value, onValueChange = change, enabled = enabled, singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                contentType = when {
                    newPassword -> ContentType.NewPassword
                    password -> ContentType.Password
                    keyboard == KeyboardType.Email -> ContentType.EmailAddress
                    keyboard == KeyboardType.Phone -> ContentType.PhoneNumber
                    keyboard == KeyboardType.Number -> ContentType.SmsOtpCode
                    else -> ContentType.PersonFullName
                }
            }.drawBehind {
                if (focused) {
                    val inset = 3.dp.toPx()
                    drawRoundRect(accent.copy(alpha = 0.15f), Offset(-inset, -inset),
                        size.copy(width = size.width + 2 * inset, height = size.height + 2 * inset),
                        CornerRadius(15.dp.toPx()))
                    drawRoundRect(Color.White, cornerRadius = CornerRadius(12.dp.toPx()))
                }
            }.border(if (focused) 1.5.dp else 1.dp,
                if (focused) accent else Line, fieldShape),
            interactionSource = source, textStyle = style, cursorBrush = SolidColor(accent),
            visualTransformation = if (password && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false,
                imeAction = if (done == null) ImeAction.Next else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { done?.invoke() }),
            decorationBox = { input ->
                Row(Modifier.heightIn(min = 48.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(icon), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f).padding(vertical = 9.dp), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            val measure = rememberTextMeasurer()
                            BoxWithConstraints {
                                val prompt = if (measure.measure(hint, style).size.width <= constraints.maxWidth)
                                    hint else hint.removeSuffix(" của bạn")
                                Text(prompt, style = style, color = Muted,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        input()
                    }
                    if (password) {
                        IconButton({ reveal = !reveal }, enabled = enabled) {
                            Icon(painterResource(if (reveal) R.drawable.ic_eye_off else R.drawable.ic_eye),
                                if (reveal) "Ẩn mật khẩu" else "Hiện mật khẩu", tint = Muted)
                        }
                    } else Spacer(Modifier.width(14.dp))
                }
            }
        )
    }
}

@Composable
internal fun AuthSubmit(label: String, busy: Boolean, enabled: Boolean = true, submit: () -> Unit) {
    Button(submit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .shadow(if (enabled && !busy) 6.dp else 0.dp, fieldShape, ambientColor = Brick, spotColor = Brick),
        enabled = enabled && !busy, shape = fieldShape,
        colors = ButtonDefaults.buttonColors(containerColor = Brick, contentColor = Color.White)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Muted, strokeWidth = 2.dp)
        else Icon(painterResource(R.drawable.ic_forward), null)
    }
}
