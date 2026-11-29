package com.hustlecorex.workout.data

import com.hustlecorex.workout.data.db.ActivityTemplateEntity
import com.hustlecorex.workout.data.db.RopeSkillEntity

/**
 * THE SEED DATA, transcribed from the dashboard rather than reinvented.
 *
 * WEEK_SEED is server/api/training.ts, the rope ladder is server/api/cardio.ts.
 * Titles, kinds, weekdays, durations and notes are all copied exactly, because
 * the phone and the dashboard have to be describing the same week. A title that
 * drifts here shows up as a second, near-identical row the first time anything
 * reconciles the two.
 *
 * IDS ARE DETERMINISTIC, not random, and that is load-bearing. A template id is
 * the refId a completion is ticked against, so a re-seed that minted fresh ids
 * would orphan every tick made today: the sauna would come back unticked while
 * the history still says it was done. Deriving the id from (weekday, kind,
 * title) means re-seeding the same plan produces the same ids and the ticks
 * still line up. It also makes the rope seed idempotent for free.
 */

/**
 * The 1 km fast effort. The timer runs it as a single effort. Since v22 it
 * goes after the lifting on Friday, so Home lists it with everything else.
 */
fun isOneKmFast(t: ActivityTemplateEntity): Boolean =
    t.kind == "run" && t.title.contains("1 km", ignoreCase = true)

/**
 * [weekday (0 = Sunday), kind, title, durationMin, note]
 *
 * v10: the extras follow their lifting day. Lower moved Monday to Friday, so
 * its sauna and mobility moved with it. The vertical and full-body days swapped
 * Saturday and Sunday, so Saturday carries the upper day's boxing and neck, and
 * Sunday the full-body day's rope, boxing, neck, sauna and mobility. Neck is a
 * 10 minute guided routine now and mobility a 15 minute one (Routines.kt):
 * tapping either on Home opens it in the runner.
 */
// 2026-11-22: the mobility plan (domain/Mobility.kt). v34 (2026-11-23): the
// Flexibility block and the daily Neck & Posture block are one routine,
// "Mobility", about 24 min on Mon, Fri and Sun. The row keeps the id the old
// 15 minute "Mobility" item had (idKey), so every tick made on it still lines up.
private const val MOBILITY = "Mobility"
private const val MOBILITY_NOTE = "Straight after the sauna, while still warm. Neck and shoulder blades first, then the stretches"

private val WEEK_SEED: List<WeekSeedRow> = listOf(
    // Monday (v23: Upper C moved here from Sunday, and its rope, boxing, neck,
    // sauna and mobility moved with it)
    WeekSeedRow(1, "rope", "Jump rope", 10, ""),
    WeekSeedRow(1, "boxing", "Bag and Shadow Boxing", 10, ""),
    WeekSeedRow(1, "neck", "Neck Session", 10, "Flexion, extension, sides"),
    WeekSeedRow(1, "sauna", "Sauna", 20, ""),
    WeekSeedRow(1, "mobility", MOBILITY, 24, MOBILITY_NOTE, idKey = "Mobility"),

    // Tuesday (rest) and Wednesday: nothing beside Wednesday's lifting.

    // Thursday
    WeekSeedRow(4, "neck", "Neck Session", 10, "Flexion, extension, sides"),

    // Friday (v21: the 1 km fast moved here from Thursday, which became a leg
    // day. v22: it comes AFTER the session, so the all-out run does not blunt
    // the handstand and the incline press)
    WeekSeedRow(5, "run", "1 km fast on the machine", 25, "After the lifting. All out for the 1 km, then easy until your breathing settles"),
    WeekSeedRow(5, "sauna", "Sauna", 20, "Hot enough that it is work"),
    WeekSeedRow(5, "mobility", MOBILITY, 24, MOBILITY_NOTE, idKey = "Mobility"),

    // Saturday
    WeekSeedRow(6, "boxing", "Bag and Shadow Boxing", 10, "Shadow and bag rounds"),
    WeekSeedRow(6, "neck", "Neck Session", 10, "Flexion, extension, sides"),

    // Sunday (v23: the conditioning day moved here from Monday)
    WeekSeedRow(0, "run", "Easy run", 30, "Conversational pace, keep it genuinely easy"),
    WeekSeedRow(0, "rope", "Jump rope", 10, ""),
    WeekSeedRow(0, "boxing", "Muay Thai Session", 10, "Technique, pad work, drilling"),
    WeekSeedRow(0, "sauna", "Sauna", 20, "Hot enough that it is work"),
    WeekSeedRow(0, "mobility", MOBILITY, 24, MOBILITY_NOTE, idKey = "Mobility"),
)

private data class WeekSeedRow(
    val weekday: Int,
    val kind: String,
    val title: String,
    val durationMin: Int,
    val note: String,
    /** The title the row id is built from. Only differs when an item was renamed. */
    val idKey: String = title,
)

/**
 * The non-lifting half of the Full-Stack Athlete week, as rows.
 *
 * Everything here sits AROUND the four lifting days in the program blob
 * (Wed, Fri, Sat, Sun since v11):
 *   rope              Mon, Sun
 *   boxing            Mon, Sat, Sun
 *   neck              Thu, Sat, Sun
 *   sauna + mobility  Mon, Fri, Sun
 *   running           Mon easy, Thu 1 km fast on the machine (v13)
 *
 * NO CLOCK TIME, on purpose. The day is the commitment, the hour never was. A
 * seeded 17:30 only ever made the rope look overdue from 17:31. The list order
 * below is still the order these make sense in (sauna before mobility, because
 * mobility is done while still warm) and that survives as sortOrder.
 */
fun weekSeedRows(): List<ActivityTemplateEntity> = WEEK_SEED.mapIndexed { i, row ->
    ActivityTemplateEntity(
        id = seedId("act", row.weekday.toString(), row.kind, row.idKey),
        weekday = row.weekday,
        kind = row.kind,
        title = row.title,
        timeOfDay = "",
        durationMin = row.durationMin,
        note = row.note,
        active = true,
        sortOrder = i.toDouble(),
    )
}

/**
 * THE STANDARD ROPE PROGRESSION, easiest first. The order IS the syllabus, so
 * sortOrder is the seed index and not the alphabet.
 *
 * EVERY SKILL LINKS ONE SPECIFIC TUTORIAL, picked on 2026-09-13 for actually
 * teaching the move (drills, breakdown, common mistakes) rather than demoing
 * it, and each id was checked against YouTube's oEmbed endpoint the same day:
 * all 19 answered 200 with the title below. These replaced YouTube searches,
 * which the owner asked to swap for the best guide per skill.
 *
 * Two names were wrong and are fixed: the move described as a cross with one
 * arm behind the back is an EB (a crougar hooks the arm under the same-side
 * leg), and the cross under a raised leg is a Toad (a TS has both arms behind
 * the back). `idKey` keeps their OLD names so the row ids, and the status
 * already set on them, survive the rename.
 */
private val ROPE_SEED: List<RopeSeedRow> = listOf(
    RopeSeedRow(
        "Basic bounce", "beginner", "knhqqXCtoEU",
        "Both feet together, a low bounce off the balls of the feet, wrists doing the turning.",
    ),
    RopeSeedRow(
        "Alternate foot step", "beginner", "s_nuLdHYmBY",
        "Land on one foot per turn, like jogging on the spot under the rope.",
    ),
    RopeSeedRow(
        "Boxer step", "beginner", "1-KvIEU03yc",
        "Shift weight side to side, two turns per side, staying light and rhythmic.",
    ),
    RopeSeedRow(
        "High knees", "beginner", "MII0QvoM9M8",
        "Alternate foot step with the knee driven up to hip height each turn.",
    ),
    RopeSeedRow(
        "Side swing", "beginner", "bGGKtCPH_Sc",
        "Bring both hands to one hip so the rope passes beside you and you skip the jump.",
    ),
    RopeSeedRow(
        "Heel taps", "beginner", "SNdFh0WUUsI",
        "Alternate tapping each heel out in front while the other foot takes the landing.",
    ),
    RopeSeedRow(
        "Toe taps", "beginner", "QAM9ab9nd0w",
        "Same as heel taps but tapping the toe out, front or behind, on each turn.",
    ),
    RopeSeedRow(
        "Scissors", "beginner", "fgS9Cibl0Kg",
        "One foot forward, one back, swapping which is in front on every jump.",
    ),
    RopeSeedRow(
        "Bell", "beginner", "z2ktpARV1qE",
        "Feet together, hopping a few inches forward and back like a swinging bell.",
    ),
    RopeSeedRow(
        "Skier", "beginner", "pwChCKLLwN8",
        "Feet together, hopping side to side over an imaginary line.",
    ),
    RopeSeedRow(
        "Backwards", "intermediate", "TYB5b8wJlH0",
        "The whole basic bounce with the rope turning the other way, which resets your timing.",
    ),
    RopeSeedRow(
        "Mummy kicks", "intermediate", "_uPN3Al-jbQ",
        "Alternate straight-leg kicks out in front, arms loose, fast turnover.",
    ),
    RopeSeedRow(
        "Criss-cross", "intermediate", "DxfWDlDSzU8",
        "Cross the arms in front on the down-swing, jump through the loop, uncross on the next turn.",
    ),
    RopeSeedRow(
        "Side swing to cross", "intermediate", "K6F-C6XU80w",
        "Side swing on one side then open straight into a criss-cross, no bounce in between.",
    ),
    RopeSeedRow(
        "Double under", "intermediate", "pQRnSYfliEc",
        "One jump, two rope turns. Higher hop, faster wrists, arms staying by the hips.",
    ),
    RopeSeedRow(
        "EB", "advanced", "T3NlWQr1ilk",
        "A cross with one arm in front and the other behind the back at hip level.",
        idKey = "EB (crougar)",
    ),
    RopeSeedRow(
        "Toad", "advanced", "xvMOKkZBsu8",
        "A cross made under one raised leg, the lower hand of the cross passing beneath it.",
        idKey = "TS (toad)",
    ),
    RopeSeedRow(
        "Release moves", "advanced", "rg1BA59uizE",
        "Let one handle go mid-turn and catch it again without breaking the rhythm. Start with the mic release.",
    ),
    RopeSeedRow(
        "Triple under", "advanced", "P52bMIWTcWo",
        "Three rope turns in a single jump. Needs the double under to be effortless first.",
    ),
)

private data class RopeSeedRow(
    val name: String,
    val difficulty: String,
    /** YouTube video id, verified to exist. */
    val videoId: String,
    val description: String,
    /** The name the row id is built from. Only differs when a skill was renamed. */
    val idKey: String = name,
)

/**
 * Every skill starts at "cant". Status is the one field the seed must never
 * overwrite on a re-run, which is why the repository matches on name and only
 * inserts what is missing rather than upserting the whole list.
 */
fun ropeSkillRows(): List<RopeSkillEntity> = ROPE_SEED.mapIndexed { i, row ->
    RopeSkillEntity(
        id = seedId("rope", row.idKey),
        name = row.name,
        difficulty = row.difficulty,
        status = "cant",
        videoUrl = "https://www.youtube.com/watch?v=" + row.videoId,
        description = row.description,
        sortOrder = (i * 10).toDouble(),
    )
}

/**
 * A stable id built out of the row's own content. Not a hash: a readable id is
 * worth a great deal when the only debugging tool on a phone is a row dump.
 */
private fun seedId(prefix: String, vararg parts: String): String =
    (listOf(prefix) + parts).joinToString("-") { part ->
        part.lowercase()
            .map { if (it.isLetterOrDigit()) it else '-' }
            .joinToString("")
            .trim('-')
            .replace(Regex("-+"), "-")
    }
