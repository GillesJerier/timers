package com.gorilla.timer.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gorilla.timer.core.formatClock

// ---------------------------------------------------------------------------------------------
// Buttons
// ---------------------------------------------------------------------------------------------

/** One [Primary] per screen: the thing to do now. The others are glass. */
enum class PillStyle { Glass, Primary }

/** The fully rounded button: Start, Skip rest, Done. */
@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Glass,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val (container, onContainer) = when (style) {
        PillStyle.Glass -> Glass2 to Ink
        PillStyle.Primary -> Lime to OnLime
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = onContainer,
            disabledContainerColor = container.copy(alpha = container.alpha * 0.4f),
            disabledContentColor = onContainer.copy(alpha = 0.4f),
        ),
        border = if (style == PillStyle.Glass) BorderStroke(1.dp, GlassBorder) else null,
        contentPadding = contentPadding,
        modifier = modifier.height(height),
        content = content,
    )
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: PillStyle = PillStyle.Glass,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
) {
    PillButton(onClick = onClick, modifier = modifier, style = style, enabled = enabled, height = height, contentPadding = contentPadding) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = ButtonLabelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The round button of the action bar. The lime one shines while the timer runs. */
@Composable
fun RoundButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, glowing: Boolean = false) {
    Box(
        modifier
            .size(64.dp)
            .then(
                if (!glowing) Modifier else Modifier.drawBehind {
                    val r = size.minDimension / 2 + 14.dp.toPx()
                    drawCircle(Brush.radialGradient(0.6f to Lime.copy(alpha = 0.40f), 1f to Lime.copy(alpha = 0f), radius = r), radius = r)
                },
            )
            .then(if (primary) Modifier.clip(CircleShape).background(Lime) else Modifier.glass(CircleShape, fill = Glass2))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (primary) OnLime else Ink, modifier = Modifier.size(28.dp))
    }
}

/** Glass in top bars, [Outlined] to start or undo something, [Bare] for the arrows of the week. */
enum class IconStyle { Glass, Outlined, Bare }

/** A round 44dp icon button, a little larger to the touch. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: IconStyle = IconStyle.Glass,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(2.dp)
            .then(
                when (style) {
                    IconStyle.Glass -> Modifier.glass(CircleShape)
                    IconStyle.Outlined -> Modifier.border(1.dp, LineStrong, CircleShape)
                    IconStyle.Bare -> Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = Ink, modifier = Modifier.size(22.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Selection
// ---------------------------------------------------------------------------------------------

/** A glass track with a few exclusive options. [lime] is for a value set during a workout. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Shares the whole width equally between the options. */
    fill: Boolean = false,
    lime: Boolean = false,
) {
    Row(
        modifier
            .clip(CircleShape)
            .background(Glass1)
            .border(1.dp, GlassBorder, CircleShape)
            .padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                (if (fill) Modifier.weight(1f) else Modifier)
                    .height(44.dp)
                    .clip(CircleShape)
                    .then(if (on) Modifier.background(if (lime) Lime else Glass3) else Modifier)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = if (fill) 4.dp else 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = ButtonLabelStyle.copy(fontSize = 14.sp, lineHeight = 18.sp), maxLines = 1,
                    color = if (!on) InkMuted else if (lime) OnLime else Ink,
                )
            }
        }
    }
}

/** The on/off switch; the row around it handles the tap (see [SwitchRow]). */
@Composable
fun Toggle(checked: Boolean, modifier: Modifier = Modifier) {
    val track by animateColorAsState(if (checked) Lime else Glass1, label = "track")
    val edge by animateColorAsState(if (checked) Lime else LineStrong, label = "edge")
    val knob by animateColorAsState(if (checked) OnLime else InkMuted, label = "knob")
    val x by animateDpAsState(if (checked) 25.dp else 5.dp, label = "x")
    val d by animateDpAsState(if (checked) 20.dp else 18.dp, label = "d")
    Box(
        modifier
            .size(width = 52.dp, height = 32.dp)
            .clip(CircleShape)
            .background(track)
            .border(1.5.dp, edge, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = x).size(d).clip(CircleShape).background(knob))
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, description: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
        Spacer(Modifier.width(12.dp))
        Toggle(checked)
    }
}

// ---------------------------------------------------------------------------------------------
// Values
// ---------------------------------------------------------------------------------------------

/** "Label        25  min  ›". Tapping it opens the editor. */
@Composable
fun SettingRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unit: String = "",
    valueIsWord: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        if (valueIsWord) {
            Text(value, style = MaterialTheme.typography.bodyLarge, color = Ink, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 200.dp))
        } else {
            Text(value, style = ValueStyle.copy(fontSize = 20.sp, lineHeight = 24.sp), color = Ink)
        }
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(unit, style = MaterialTheme.typography.bodyMedium, color = InkMuted)
        }
        Spacer(Modifier.width(10.dp))
        Icon(Glyphs.ChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
    }
}

/** Step used by the − / + buttons, bigger for longer durations. */
private fun durationStep(seconds: Int): Int = when {
    seconds < 60 -> 5
    seconds < 5 * 60 -> 15
    else -> 60
}

/** A duration setting: the row shows it, tapping opens the stepper editor. */
@Composable
fun DurationRow(
    label: String,
    seconds: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    min: Int = 0,
    max: Int = 6 * 60 * 60,
    zeroLabel: String? = null,
) {
    var editing by remember { mutableStateOf(false) }
    val word = seconds == 0 && zeroLabel != null
    SettingRow(
        label = label,
        value = if (word) zeroLabel!! else formatClock(seconds * 1000L),
        valueIsWord = word,
        onClick = { editing = true },
        modifier = modifier,
    )
    if (editing) {
        StepperDialog(
            title = label,
            initial = seconds,
            format = { s -> if (s == 0 && zeroLabel != null) zeroLabel else formatClock(s * 1000L) },
            unit = "min : sec",
            less = { s -> (s - durationStep(s - 1)).coerceIn(min, max) },
            more = { s -> (s + durationStep(s)).coerceIn(min, max) },
            typeIn = { s, onTyped, onCancel -> DurationDialog(label, s, onDismiss = onCancel) { onTyped(it.coerceIn(min, max)) } },
            onDismiss = { editing = false },
            onConfirm = {
                onChange(it)
                editing = false
            },
        )
    }
}

/** A count such as rounds: the row shows it, tapping opens the stepper editor. */
@Composable
fun NumberRow(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    min: Int = 1,
    max: Int = 999,
    suffix: String = "",
) {
    var editing by remember { mutableStateOf(false) }
    SettingRow(label = label, value = "$value", unit = suffix.trim(), onClick = { editing = true }, modifier = modifier)
    if (editing) {
        StepperDialog(
            title = label,
            initial = value,
            format = { "$it" },
            unit = suffix.trim(),
            less = { (it - 1).coerceIn(min, max) },
            more = { (it + 1).coerceIn(min, max) },
            typeIn = { v, onTyped, onCancel -> NumberDialog(label, v, onDismiss = onCancel) { onTyped(it.coerceIn(min, max)) } },
            onDismiss = { editing = false },
            onConfirm = {
                onChange(it)
                editing = false
            },
        )
    }
}

/**
 * The editor for one value: title, big number between outlined − / + squares, unit, an
 * iPod-style click wheel, then CANCEL / OK. Tapping the number lets you type it.
 */
@Composable
internal fun StepperDialog(
    title: String,
    initial: Int,
    format: (Int) -> String,
    unit: String,
    less: (Int) -> Int,
    more: (Int) -> Int,
    typeIn: @Composable (value: Int, onTyped: (Int) -> Unit, onCancel: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var value by remember { mutableIntStateOf(initial) }
    var typing by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(HeroShape)
                .background(DialogGround)
                .border(1.dp, GlassBorder, HeroShape)
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepSquare(Glyphs.Minus, "Less") { value = less(value) }
                val shown = format(value)
                Text(
                    shown,
                    // With hours, smaller: the squares must stay on both sides.
                    style = ClockStyle.copy(fontSize = if (shown.length > 5) 30.sp else 40.sp, lineHeight = 48.sp),
                    color = Mint,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .widthIn(min = 120.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { typing = true }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
                StepSquare(Glyphs.Plus, "More") { value = more(value) }
            }
            if (unit.isNotEmpty()) {
                Text(unit, style = MaterialTheme.typography.bodyLarge, color = InkMuted)
            }
            Spacer(Modifier.height(20.dp))
            ClickWheel(
                onLess = { val v = less(value); (v != value).also { value = v } },
                onMore = { val v = more(value); (v != value).also { value = v } },
                onCenter = { onConfirm(value) },
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                PillButton("Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                PillButton("OK", onClick = { onConfirm(value) }, style = PillStyle.Primary, modifier = Modifier.weight(1f))
            }
        }
    }
    if (typing) {
        typeIn(value, { typed -> value = typed; typing = false }, { typing = false })
    }
}

@Composable
internal fun StepSquare(icon: ImageVector, contentDescription: String, size: Dp = 44.dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .border(1.5.dp, LineStrong, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = Ink, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun NumberDialog(title: String, value: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { t -> text = t.filter(Char::isDigit).take(4) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { text.toIntOrNull()?.let(onConfirm) ?: onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun DurationDialog(title: String, seconds: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var minutes by remember { mutableStateOf((seconds / 60).toString()) }
    var secs by remember { mutableStateOf((seconds % 60).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it.filter(Char::isDigit).take(3) },
                    label = { Text("min") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Text(" : ", fontSize = 24.sp)
                OutlinedTextField(
                    value = secs,
                    onValueChange = { secs = it.filter(Char::isDigit).take(2) },
                    label = { Text("sec") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm((minutes.toIntOrNull() ?: 0) * 60 + (secs.toIntOrNull() ?: 0).coerceAtMost(59))
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
