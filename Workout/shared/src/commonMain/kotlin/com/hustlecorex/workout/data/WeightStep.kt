package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.Volatile

/**
 * HOW MUCH THE KG BUTTONS MOVE (v25).
 *
 * Plates are not all whole kilos: a 1.25 kg plate a side is +2.5 kg, a 0.5 kg
 * fractional plate is +1. The runner's kg stepper used to move 1 kg and snap to
 * a whole kilo; now it moves by the step he picks (0.5, 1, 2.5 or 5) and keeps
 * the quarter kilo. One choice for every lift, remembered between sessions, and
 * 1 kg until he changes it, so nothing moves differently until he asks.
 *
 * Typing the weight needs no step: the keyboard takes any decimal.
 */
object WeightStep {
    val OPTIONS: List<Double> = listOf(0.5, 1.0, 2.5, 5.0)

    private const val PREFS = "weight_step"
    private const val KEY = "kg"

    private val _value = MutableStateFlow(1.0)
    val value: StateFlow<Double> = _value

    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(KEY, 1f).toDouble()
        _value.value = OPTIONS.firstOrNull { it == saved } ?: 1.0
    }

    fun set(context: Context, kg: Double) {
        val pick = OPTIONS.firstOrNull { it == kg } ?: return
        load(context)
        _value.value = pick
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat(KEY, pick.toFloat()).apply()
    }
}
