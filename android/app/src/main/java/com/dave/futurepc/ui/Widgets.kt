package com.dave.futurepc.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dave.futurepc.engine.formatAmd
import com.dave.futurepc.model.Status

/** Кнопка: чёрная или контурная, без скруглений. */
@Composable
fun FButton(text: String, modifier: Modifier = Modifier, ghost: Boolean = false, enabled: Boolean = true, height: Dp = 42.dp, onClick: () -> Unit) {
    val bg by animateColorAsState(if (ghost) Paper else Ink, label = "btn")
    Box(
        modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .border(1.5.dp, Ink)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (ghost) Ink else Paper, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
fun FChip(text: String, on: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Ink else Paper, label = "chip")
    val fg by animateColorAsState(if (on) Paper else Ink, label = "chipFg")
    Box(
        modifier.height(32.dp).border(1.dp, Ink).background(bg).clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** Сегментированный переключатель. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, value: T, modifier: Modifier = Modifier, height: Dp = 40.dp, onChange: (T) -> Unit) {
    Row(modifier.border(1.5.dp, Ink)) {
        options.forEachIndexed { i, (v, label) ->
            val on = v == value
            val bg by animateColorAsState(if (on) Ink else Paper, tween(250), label = "seg")
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .background(bg)
                    .clickable { onChange(v) },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Paper else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center) }
            if (i < options.size - 1) Box(Modifier.size(1.5.dp, height).background(Ink))
        }
    }
}

/** Квадрат с кодом детали — заливка по статусу. */
@Composable
fun CodeBox(code: String, status: Status, size: Dp = 44.dp) {
    val bg by animateColorAsState(if (status == Status.BOUGHT) Ink else Paper, tween(400), label = "code")
    Box(Modifier.size(size).background(bg), contentAlignment = Alignment.Center) {
        if (status == Status.NONE) DashedBorder() else Box(Modifier.fillMaxSize().border(1.5.dp, Ink))
        Text(code, style = T.code.copy(color = when (status) { Status.BOUGHT -> Paper; Status.NONE -> Mute; else -> Ink }, fontSize = if (code.length > 4) 8.sp else 10.sp))
    }
}

@Composable
private fun DashedBorder() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Dashed, style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
    }
}

/** Поле ввода в стиле приложения. */
@Composable
fun FField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    number: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = 15.sp, color = Ink),
        cursorBrush = SolidColor(Ink),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Number else KeyboardType.Text,
            imeAction = if (onDone != null) ImeAction.Search else ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onSearch = { onDone?.invoke() }),
        modifier = modifier.height(46.dp).border(1.5.dp, Ink).background(Paper),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, color = Mute, fontSize = 15.sp, maxLines = 1)
                inner()
            }
        },
    )
}

/** Число с плавной «прокруткой» при изменении. */
@Composable
fun AnimatedAmount(value: Double?, style: TextStyle, currency: String = "AMD") {
    val anim by animateFloatAsState((value ?: 0.0).toFloat(), tween(900, easing = FastOutSlowInEasing), label = "amount")
    Text(if (value == null) "—" else formatAmd(anim.toDouble(), currency), style = style, maxLines = 1)
}

@Composable
fun Tag(text: String, filled: Boolean = false) {
    Box(
        Modifier.border(1.dp, Ink).background(if (filled) Ink else Paper).padding(horizontal = 5.dp, vertical = 2.dp),
    ) { Text(text, style = T.code.copy(fontSize = 9.sp, color = if (filled) Paper else Ink)) }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable RowScope.() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text, style = T.h2)
        if (action != null) Row(verticalAlignment = Alignment.CenterVertically, content = action)
    }
}

@Composable
fun Divider(color: Color = Line, thickness: Dp = 1.dp) {
    Box(Modifier.fillMaxWidth().height(thickness).background(color))
}

/** Кликабельно без ряби (минимализм). */
@Composable
fun Modifier.plainClick(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    return this.clickable(interactionSource = src, indication = null, onClick = onClick)
}
