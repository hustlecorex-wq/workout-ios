package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.domain.Equipment

/**
 * His kit, set once in Settings: the heaviest dumbbell, what the vest holds,
 * the vest's smallest step, and how far apart vest loads may sit in one
 * session. Every suggestion reads it.
 */
object EquipmentPrefs {
    private const val PREFS = "equipment"

    fun get(context: Context): Equipment {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val d = Equipment()
        return Equipment(
            dumbbellMaxKg = p.getFloat("db_max", d.dumbbellMaxKg.toFloat()).toDouble(),
            vestMaxKg = p.getFloat("vest_max", d.vestMaxKg.toFloat()).toDouble(),
            vestStepKg = p.getFloat("vest_step", d.vestStepKg.toFloat()).toDouble(),
            vestSpreadKg = p.getFloat("vest_spread", d.vestSpreadKg.toFloat()).toDouble(),
            // v32: the gym's kit.
            gymDumbbellStepKg = p.getFloat("gym_db_step", d.gymDumbbellStepKg.toFloat()).toDouble(),
            gymDumbbellMaxKg = p.getFloat("gym_db_max", d.gymDumbbellMaxKg.toFloat()).toDouble(),
            gymPlateKg = p.getFloat("gym_plate", d.gymPlateKg.toFloat()).toDouble(),
            cableStepKg = p.getFloat("cable_step", d.cableStepKg.toFloat()).toDouble(),
        )
    }

    fun set(context: Context, eq: Equipment) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("db_max", eq.dumbbellMaxKg.toFloat())
            .putFloat("vest_max", eq.vestMaxKg.toFloat())
            .putFloat("vest_step", eq.vestStepKg.toFloat())
            .putFloat("vest_spread", eq.vestSpreadKg.toFloat())
            .putFloat("gym_db_step", eq.gymDumbbellStepKg.toFloat())
            .putFloat("gym_db_max", eq.gymDumbbellMaxKg.toFloat())
            .putFloat("gym_plate", eq.gymPlateKg.toFloat())
            .putFloat("cable_step", eq.cableStepKg.toFloat())
            .apply()
    }
}
