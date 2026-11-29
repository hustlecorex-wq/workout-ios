package com.hustlecorex.workout.ui.progress

import com.hustlecorex.workout.platform.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.hustlecorex.workout.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hustlecorex.workout.data.MeasureStore
import com.hustlecorex.workout.data.ScaleReading
import com.hustlecorex.workout.domain.FAT_RANGE
import com.hustlecorex.workout.domain.MUSCLE_RANGE
import com.hustlecorex.workout.domain.SCALE_RULES
import com.hustlecorex.workout.domain.dueThisMonth
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.Eyebrow
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.trimNumber
import com.hustlecorex.workout.platform.Math

/**
 * THE SMART SCALE CARD on the Body tab: the latest body fat % and muscle mass,
 * the change since the reading before, and the button that opens the guide and
 * the two fields. Monthly, the same morning as the photos and the tape.
 */
@Composable
internal fun ScaleCard() {
    val context = LocalContext.current
    remember { MeasureStore.load(context); 0 }
    val readings by MeasureStore.scale.collectAsState()
    var open by remember { mutableStateOf(false) }

    val dates = readings.keys.sorted()
    val latestDate = dates.lastOrNull()
    val latest = latestDate?.let { readings[it] }
    val previous = dates.getOrNull(dates.size - 2)?.let { readings[it] }

    Panel(padding = 16.dp) {
        Eyebrow("Smart scale")
        Text(
            when {
                latestDate == null -> "No scale readings yet"
                dueThisMonth(latestDate, todayISO()) -> "Last read $latestDate. Due this month"
                else -> "Read this month, on $latestDate"
            },
            color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            "Once a month with the photos and the tape. Muscle mass is the number that matters most.",
            color = Hcx.Muted, fontSize = 11.sp, lineHeight = 15.sp,
        )
        if (latest != null) {
            Spacer(Modifier.height(12.dp))
            ScaleRow("Muscle mass", latest.muscleKg, previous?.muscleKg, "kg")
            ScaleRow("Body fat", latest.fatPct, previous?.fatPct, "%")
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (latestDate == null) "Add a scale reading" else "Add this month's reading",
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (open) {
        ScaleDialog(
            last = latest,
            onDismiss = { open = false },
            onSave = { r ->
                MeasureStore.saveScale(context, todayISO(), r)
                open = false
                Toast.makeText(context, "Scale reading saved", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun ScaleRow(label: String, now: Double?, before: Double?, unit: String) {
    if (now == null) return
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Hcx.Foreground, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(trimNumber(now) + " " + unit, color = Hcx.Foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        val d = if (before == null) null else Math.round((now - before) * 10) / 10.0
        Text(
            when {
                d == null -> "-"
                d > 0 -> "+" + trimNumber(d)
                else -> trimNumber(d)
            },
            color = if (d == null || d == 0.0) Hcx.Muted else Hcx.Foreground,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(62.dp),
        )
    }
}

/** The guide and the two fields. Either may stay blank; both blank saves nothing. */
@Composable
internal fun ScaleDialog(last: ScaleReading?, onDismiss: () -> Unit, onSave: (ScaleReading) -> Unit) {
    var fat by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf("") }
    fun parse(s: String, range: ClosedFloatingPointRange<Double>) = s.replace(',', '.').toDoubleOrNull()?.takeIf { it in range }
    val fatV = parse(fat, FAT_RANGE)
    val muscleV = parse(muscle, MUSCLE_RANGE)
    val bad = (fat.isNotBlank() && fatV == null) || (muscle.isNotBlank() && muscleV == null)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Hcx.Surface).statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Smart scale reading", color = Hcx.Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close", color = Hcx.Muted) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                    Text(SCALE_RULES, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(16.dp))
                    Field(
                        title = "Muscle mass",
                        where = "The muscle mass number on the scale, in kilograms. Not the percentage.",
                        value = muscle, onValue = { muscle = it }, unit = "kg",
                        hint = last?.muscleKg?.let { trimNumber(it) + " last time" },
                        error = muscle.isNotBlank() && muscleV == null,
                    )
                    Spacer(Modifier.height(12.dp))
                    Field(
                        title = "Body fat",
                        where = "The body fat percentage on the scale.",
                        value = fat, onValue = { fat = it }, unit = "%",
                        hint = last?.fatPct?.let { trimNumber(it) + " last time" },
                        error = fat.isNotBlank() && fatV == null,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    if (bad) Text("A number is outside what is possible. Check it.", color = Hcx.Pink, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                    PrimaryButton(
                        text = "Save the reading",
                        onClick = { onSave(ScaleReading(fatV, muscleV)) },
                        enabled = (fatV != null || muscleV != null) && !bad,
                        modifier = Modifier.fillMaxWidth(),
                        tall = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(title: String, where: String, value: String, onValue: (String) -> Unit, unit: String, hint: String?, error: Boolean) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Hcx.SurfaceRaised.copy(alpha = 0.55f)).padding(14.dp)) {
        Text(title, color = Hcx.Foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        GuideLine("Where", where)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = { v -> onValue(v.filter { it.isDigit() || it == '.' || it == ',' }.take(5)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            suffix = { Text(unit, color = Hcx.Muted) },
            placeholder = hint?.let { h -> { Text(h, color = Hcx.Muted) } },
            isError = error,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Hcx.Foreground,
                unfocusedTextColor = Hcx.Foreground,
                focusedBorderColor = Hcx.Primary,
                unfocusedBorderColor = Hcx.Border,
                cursorColor = Hcx.Primary,
            ),
        )
    }
}
