package com.hustlecorex.workout.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.domain.roundToPlate
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.NumberLarge
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import com.hustlecorex.workout.platform.Math

/**
 * THE SHARED KIT. Every screen is built from these.
 *
 * THREE RULES RUN THROUGH ALL OF IT:
 *
 *   1. NOTHING THAT MATTERS IS HIDDEN BEHIND A GESTURE. Long-press only ever
 *      speeds up something a tap already does (hold + to climb fast).
 *
 *   2. 44dp MINIMUM ON ANYTHING TAPPABLE. Smaller targets test fine on a desk
 *      and fail standing up holding a barbell.
 *
 *   3. EVERY STEP IS THE SMALLEST REAL ONE. Weight moves 1 kg, time 1 s, reps
 *      1. Holding the button repeats and speeds up, so 40 to 60 kg is one hold
 *      rather than twenty taps or a coarse 5 kg button that skips the number
 *      you wanted.
 */

private val TAP = 44.dp

val CardShape = RoundedCornerShape(22.dp)

// ─── Motion ───────────────────────────────────────────────────────────────

/**
 * A tap target that sinks a little under the finger. No ripple: on near-black
 * glass a grey ripple reads as a smudge, a 3% scale reads as a press.
 */
fun Modifier.pressable(enabled: Boolean = true, scaleTo: Float = 0.97f, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(
        if (pressed && enabled) scaleTo else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "press",
    )
    this
        .graphicsLayer { scaleX = k; scaleY = k }
        .clickable(interactionSource = source, indication = null, enabled = enabled) { onClick() }
}

/**
 * Tap once for one step. Hold and it repeats, faster the longer it is held:
 * 380 ms before the first repeat, then every 110 ms, tightening to 30 ms. A
 * light haptic tick on each step so the count can be felt without looking.
 */
fun Modifier.repeatingClick(enabled: Boolean = true, onStep: () -> Unit): Modifier = composed {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val k by animateFloatAsState(if (pressed) 0.92f else 1f, tween(90), label = "rep")
    this
        .graphicsLayer { scaleX = k; scaleY = k }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                pressed = true
                step()
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val job: Job = scope.launch {
                    delay(380)
                    var interval = 110L
                    var n = 0
                    while (isActive) {
                        step()
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        n++
                        delay(interval)
                        if (n % 5 == 0) interval = max(30L, (interval * 0.65).toLong())
                    }
                }
                waitForUpOrCancellation()
                job.cancel()
                pressed = false
            }
        }
}

// ─── Surfaces ─────────────────────────────────────────────────────────────

/** The glass card. Every block on every screen sits in one of these. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier
        .fillMaxWidth()
        .clip(CardShape)
        .background(Hcx.CardBrush)
        .border(1.dp, accent ?: Hcx.BorderSoft, CardShape)
    Column(
        modifier = (if (onClick != null) base.pressable(onClick = onClick) else base).padding(padding),
        content = content,
    )
}

/** A recessed block inside a Panel. */
@Composable
fun Well(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0C0E))
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(16.dp))
            .padding(12.dp),
        content = content,
    )
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
            if (subtitle != null) {
                Text(subtitle, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        if (trailing != null) trailing()
    }
}

/** Small caps label over a block: "TODAY", "CORE LIFTS". */
@Composable
fun Eyebrow(text: String, color: Color = Hcx.Muted, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        modifier = modifier,
    )
}

// ─── Chips and tiles ──────────────────────────────────────────────────────

@Composable
fun Chip(
    text: String,
    color: Color = Hcx.Muted,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (filled) color.copy(alpha = 0.15f) else Color.Transparent)
            .border(1.dp, color.copy(alpha = if (filled) 0.32f else 0.22f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The solid lime pill used for a delta: "+6 cm", "+2 kg". */
@Composable
fun DeltaPill(text: String, color: Color = Hcx.Primary, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(text, color = Hcx.OnPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    sub: String? = null,
    accent: Color = Hcx.Primary,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Hcx.CardBrush)
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(18.dp))
            .padding(horizontal = 13.dp, vertical = 12.dp),
    ) {
        Eyebrow(label)
        Spacer(Modifier.height(6.dp))
        Text(
            value,
            color = accent,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (sub != null) {
            Text(sub, color = Hcx.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A round icon on a tinted disc. Leads a row so the eye can scan by kind. */
@Composable
fun IconDisc(icon: ImageVector, tint: Color, size: Dp = 38.dp, faded: Boolean = false) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.copy(alpha = if (faded) 0.07f else 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (faded) tint.copy(alpha = 0.45f) else tint, modifier = Modifier.size(size * 0.5f))
    }
}

// ─── Buttons ──────────────────────────────────────────────────────────────

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tall: Boolean = false,
    color: Color = Hcx.Primary,
    icon: ImageVector? = null,
) {
    val bg by animateColorAsState(if (enabled) color else Hcx.SurfaceRaised, tween(200), label = "pbg")
    Row(
        modifier = modifier
            .heightIn(min = if (tall) 58.dp else 48.dp)
            .clip(RoundedCornerShape(if (tall) 20.dp else 16.dp))
            .background(bg)
            .pressable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (enabled) Hcx.OnPrimary else Hcx.Muted
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(if (tall) 22.dp else 19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            color = fg,
            fontSize = if (tall) 17.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
        )
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Hcx.Foreground,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .heightIn(min = TAP)
            .clip(RoundedCornerShape(14.dp))
            .background(Hcx.SurfaceRaised.copy(alpha = 0.6f))
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(14.dp))
            .pressable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (enabled) color else Hcx.Muted, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = if (enabled) color else Hcx.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A square icon button, 44dp. */
@Composable
fun IconTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Hcx.Foreground,
    size: Dp = 44.dp,
    shape: Shape = RoundedCornerShape(14.dp),
) {
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Hcx.SurfaceRaised)
            .border(1.dp, Hcx.BorderSoft, shape)
            .pressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.45f))
    }
}

// ─── Segmented control ────────────────────────────────────────────────────

/**
 * Horizontally scrollable on purpose. Five filters with counts do not fit
 * across a 375dp phone, and squeezing them makes every label unreadable.
 */
@Composable
fun Segmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(999.dp))
            .background(Hcx.Surface)
            .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(999.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selectedIndex
            val bg by animateColorAsState(if (on) Hcx.Primary else Color.Transparent, tween(180), label = "segbg")
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (on) Hcx.OnPrimary else Hcx.Muted,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

// ─── NumberField ──────────────────────────────────────────────────────────

/**
 * Minus, a tap-to-type value, plus. Every step is the smallest real one (1 kg,
 * 1 s, 1 rep) and holding a button repeats with acceleration.
 *
 * `onChange` receives the already-clamped value, so a caller can never be
 * handed a negative weight or a rep count above the cap.
 */
@Composable
fun NumberField(
    value: Double,
    onChange: (Double) -> Unit,
    step: Double,
    modifier: Modifier = Modifier,
    label: String? = null,
    accent: Color = Hcx.Primary,
    min: Double = 0.0,
    max: Double = 9999.0,
    decimals: Boolean = false,
    /** Snaps every result to a whole kilo and moves 1 kg per step. */
    weightMode: Boolean = false,
    @Suppress("UNUSED_PARAMETER") onTapValue: (() -> Unit)? = null,
) {
    var typing by remember { mutableStateOf(false) }
    val activeStep = if (weightMode) 1.0 else step
    val current by rememberUpdatedState(value)

    fun settle(raw: Double): Double {
        val bounded = raw.coerceIn(min, max)
        return if (weightMode) roundToPlate(bounded).coerceIn(min, max) else bounded
    }

    Column(modifier) {
        if (label != null) {
            Eyebrow(label, modifier = Modifier.padding(bottom = 5.dp))
        }
        Row(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Hcx.Surface)
                .border(1.dp, Hcx.BorderSoft, RoundedCornerShape(16.dp))
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton(minus = true, accent = accent) { onChange(settle(current - activeStep)) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 52.dp)
                    .heightIn(min = TAP)
                    .clickable { typing = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (decimals && !weightMode) trimNumber(value) else value.toInt().toString(),
                    color = Hcx.Foreground,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            StepButton(minus = false, accent = accent) { onChange(settle(current + activeStep)) }
        }
    }

    if (typing) {
        NumberEntryDialog(
            initial = value,
            label = label ?: "Value",
            accent = accent,
            allowDecimal = decimals && !weightMode,
            onDismiss = { typing = false },
            onConfirm = { typed ->
                typing = false
                onChange(settle(typed))
            },
        )
    }
}

/**
 * Type an exact number. Opens with the current value SELECTED, so typing "60"
 * over "40" gives 60, not 4060. An empty entry CANCELS rather than writing 0.
 */
@Composable
internal fun NumberEntryDialog(
    initial: Double,
    label: String,
    accent: Color,
    allowDecimal: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    val start = remember {
        val text = if (initial % 1.0 == 0.0) initial.toInt().toString() else trimNumber(initial)
        TextFieldValue(text = text, selection = TextRange(0, text.length))
    }
    var field by remember { mutableStateOf(start) }
    val focus = remember { FocusRequester() }

    fun commit() {
        val parsed = field.text.trim().replace(',', '.').toDoubleOrNull()
        if (parsed == null || !parsed.isFinite()) onDismiss() else onConfirm(parsed)
    }

    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hcx.Surface,
        shape = RoundedCornerShape(26.dp),
        title = { Text(label, color = Hcx.Foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            BasicTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Hcx.Foreground,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = com.hustlecorex.workout.ui.Inter,
                ),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Hcx.Background)
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { commit() }, modifier = Modifier.heightIn(min = TAP)) {
                Text("Set", color = accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = TAP)) {
                Text("Cancel", color = Hcx.Muted)
            }
        },
    )
}

@Composable
private fun StepButton(minus: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(TAP)
            .clip(RoundedCornerShape(12.dp))
            .background(Hcx.SurfaceRaised)
            .repeatingClick(onStep = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (minus) Icons.Filled.Remove else Icons.Filled.Add,
            contentDescription = if (minus) "Less" else "More",
            tint = accent,
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * 40.0 renders "40", 42.5 renders "42.5". A trailing .0 on every load is noise.
 * Rounded to two places, never truncated.
 */
fun trimNumber(d: Double): String {
    val r = Math.round(d * 100.0) / 100.0
    if (r % 1.0 == 0.0) return r.toLong().toString()
    return r.toString()
}

// ─── Progress shapes ──────────────────────────────────────────────────────

@Composable
fun Meter(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Hcx.Primary,
    height: Dp = 6.dp,
    track: Color = Hcx.SurfaceHigh,
) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(520), label = "meter")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(track),
    ) {
        if (f > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(f)
                    .height(height)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color))),
            )
        }
    }
}

/**
 * The activity ring. Drawn rather than composed so the sweep animates without
 * recomposing anything around it. A ring past 100% keeps going round with a
 * brighter second lap, the way a closed ring reads on a watch.
 */
@Composable
fun Ring(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Hcx.Primary,
    stroke: Dp = 4.dp,
    track: Color = Hcx.SurfaceHigh,
    center: @Composable (() -> Unit)? = null,
) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 2f), tween(700), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = Size(size.width - w, size.height - w)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = w, cap = StrokeCap.Round),
            )
            val first = f.coerceAtMost(1f)
            if (first > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color, color)),
                    startAngle = -90f,
                    sweepAngle = 360f * first,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = w, cap = StrokeCap.Round),
                )
            }
            if (f > 1f) {
                drawArc(
                    color = Color.White.copy(alpha = 0.35f),
                    startAngle = -90f,
                    sweepAngle = 360f * (f - 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = w, cap = StrokeCap.Round),
                )
            }
        }
        if (center != null) center()
    }
}

/** The big elapsed / remaining figure. Tabular so digits do not jitter. */
@Composable
fun BigClock(text: String, color: Color = Hcx.Foreground, @Suppress("UNUSED_PARAMETER") glow: Boolean = false) {
    Text(text, color = color, style = NumberLarge, textAlign = TextAlign.Center)
}

// ─── Trend ────────────────────────────────────────────────────────────────

@Composable
fun Sparkline(
    points: List<Double>,
    modifier: Modifier = Modifier,
    color: Color = Hcx.Primary,
    fill: Boolean = true,
) {
    if (points.size < 2) {
        Spacer(modifier)
        return
    }
    val lo = points.min()
    val hi = points.max()
    val span = (hi - lo).takeIf { it > 0.0 } ?: 1.0
    androidx.compose.foundation.Canvas(modifier) {
        val stepX = size.width / (points.size - 1)
        val pad = 2.dp.toPx()
        val h = size.height - pad * 2
        val pts = points.mapIndexed { i, v ->
            Offset(i * stepX, pad + h - ((v - lo) / span).toFloat() * h)
        }
        if (fill) {
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(pts.first().x, size.height)
                pts.forEach { lineTo(it.x, it.y) }
                lineTo(pts.last().x, size.height)
                close()
            }
            drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
        }
        for (i in 1 until pts.size) {
            drawLine(color, pts[i - 1], pts[i], strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
        drawCircle(color, radius = 2.6.dp.toPx(), center = pts.last())
    }
}

@Composable
fun TrendChip(
    direction: com.hustlecorex.workout.domain.TrendDirection,
    deltaPct: Double,
    modifier: Modifier = Modifier,
) {
    val (color, text) = when (direction) {
        com.hustlecorex.workout.domain.TrendDirection.UP -> Hcx.Primary to "+" + trimNumber(deltaPct) + "%"
        com.hustlecorex.workout.domain.TrendDirection.DOWN -> Hcx.Pink to trimNumber(deltaPct) + "%"
        com.hustlecorex.workout.domain.TrendDirection.FLAT -> Hcx.Muted to "flat"
        // "new" is an absence of data, not a judgement.
        com.hustlecorex.workout.domain.TrendDirection.NEW -> Hcx.Faint to "new"
    }
    Chip(text, color, filled = true, modifier = modifier)
}

// ─── Empty state ──────────────────────────────────────────────────────────

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 26.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Hcx.Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        Text(body, color = Hcx.Muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
    }
}

/** Standard page padding for a scrolling screen with the floating tab bar under it. */
val PagePadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp)
