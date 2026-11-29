package com.hustlecorex.workout.ui.progress

import com.hustlecorex.workout.platform.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateMapOf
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
import com.hustlecorex.workout.domain.MEASURE_RULES
import com.hustlecorex.workout.domain.Site
import com.hustlecorex.workout.domain.dueThisMonth
import com.hustlecorex.workout.domain.shoulderWaistRatio
import com.hustlecorex.workout.domain.todayISO
import com.hustlecorex.workout.ui.Hcx
import com.hustlecorex.workout.ui.components.Eyebrow
import com.hustlecorex.workout.ui.components.Panel
import com.hustlecorex.workout.ui.components.PrimaryButton
import com.hustlecorex.workout.ui.components.trimNumber
import com.hustlecorex.workout.platform.Math

/**
 * THE TAPE CARD on the Body tab: the latest numbers, the change since the set
 * before and since the first, the shoulder-to-waist ratio, when the next set
 * is due, and the button that opens the guide and the entry form.
 */
@Composable
internal fun MeasureCard() {
    val context = LocalContext.current
    remember { MeasureStore.load(context); 0 }
    val sets by MeasureStore.sets.collectAsState()
    var open by remember { mutableStateOf(false) }

    val dates = sets.keys.sorted()
    val latestDate = dates.lastOrNull()
    val latest = latestDate?.let { sets[it] }.orEmpty()
    val previous = dates.getOrNull(dates.size - 2)?.let { sets[it] }.orEmpty()
    val first = dates.firstOrNull()?.takeIf { dates.size > 1 }?.let { sets[it] }.orEmpty()
    val due = dueThisMonth(latestDate, todayISO())

    Panel(padding = 16.dp) {
        Eyebrow("Body measurements")
        Text(
            when {
                latestDate == null -> "No measurements yet"
                due -> "Last taken $latestDate. Due this month"
                else -> "Taken this month, on $latestDate"
            },
            color = Hcx.Foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            "Once a month, the same morning as the progress photos and the scale. The tape shows where the weight went.",
            color = Hcx.Muted, fontSize = 11.sp, lineHeight = 15.sp,
        )
        if (latest.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Site.ORDER.forEach { s ->
                val now = latest[s] ?: return@forEach
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.label, color = Hcx.Foreground, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(trimNumber(now) + " cm", color = Hcx.Foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                    DeltaText(now - (previous[s] ?: now), previous[s] != null, Modifier.width(62.dp))
                    DeltaText(now - (first[s] ?: now), first[s] != null, Modifier.width(62.dp))
                }
            }
            if (previous.isNotEmpty() || first.isNotEmpty()) {
                Text(
                    "Columns: this set, change since the last set, change since the first.",
                    color = Hcx.Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp),
                )
            }
            shoulderWaistRatio(latest)?.let { r ->
                Spacer(Modifier.height(8.dp))
                Text(
                    "Shoulders to waist: " + trimNumber(r) + ". About 1.6 is the classic V shape, higher is better.",
                    color = Hcx.Cyan, fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (latestDate == null) "Take measurements" else "Take new measurements",
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (open) {
        MeasureDialog(
            last = latest,
            onDismiss = { open = false },
            onSave = { values ->
                MeasureStore.save(context, todayISO(), values)
                open = false
                Toast.makeText(context, if (values.size == 1) "Saved 1 measurement" else "Saved " + values.size + " measurements", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun DeltaText(d: Double, known: Boolean, modifier: Modifier) {
    val r = Math.round(d * 10) / 10.0
    val text = if (!known) "-" else if (r > 0) "+" + trimNumber(r) else trimNumber(r)
    Text(
        text,
        color = if (!known || r == 0.0) Hcx.Muted else Hcx.Foreground,
        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = modifier,
    )
}

/**
 * The guide and the form in one screen: the rules once at the top, then each
 * site with where and how to measure it, the mistake to avoid, and a field.
 * A blank field is left out of the saved set.
 */
@Composable
internal fun MeasureDialog(last: Map<Site, Double>, onDismiss: () -> Unit, onSave: (Map<Site, Double>) -> Unit) {
    val texts = remember { mutableStateMapOf<Site, String>() }
    fun value(s: Site): Double? = texts[s]?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in s.min..s.max }
    val parsed = Site.ORDER.mapNotNull { s -> value(s)?.let { s to it } }.toMap()
    val bad = Site.ORDER.any { s -> !texts[s].isNullOrBlank() && value(s) == null }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Hcx.Surface).statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Take your measurements", color = Hcx.Foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close", color = Hcx.Muted) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                    Text(MEASURE_RULES, color = Hcx.Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(16.dp))
                    Site.ORDER.forEach { s ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Hcx.SurfaceRaised.copy(alpha = 0.55f)).padding(14.dp),
                        ) {
                            Text(s.label, color = Hcx.Foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            GuideLine("Where", s.where)
                            GuideLine("How", s.how)
                            GuideLine("Avoid", s.avoid)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = texts[s] ?: "",
                                onValueChange = { v -> texts[s] = v.filter { it.isDigit() || it == '.' || it == ',' }.take(5) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                suffix = { Text("cm", color = Hcx.Muted) },
                                placeholder = last[s]?.let { l -> { Text(trimNumber(l) + " last time", color = Hcx.Muted) } },
                                isError = !texts[s].isNullOrBlank() && value(s) == null,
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
                        Spacer(Modifier.height(12.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    if (bad) Text("A number is outside what is possible. Check it.", color = Hcx.Pink, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                    PrimaryButton(
                        text = if (parsed.size == 1) "Save 1 measurement" else "Save " + parsed.size + " measurements",
                        onClick = { onSave(parsed) },
                        enabled = parsed.isNotEmpty() && !bad,
                        modifier = Modifier.fillMaxWidth(),
                        tall = true,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GuideLine(label: String, text: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label.uppercase(), color = Hcx.Primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.width(52.dp).padding(top = 2.dp))
        Text(text, color = Hcx.Foreground, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}
