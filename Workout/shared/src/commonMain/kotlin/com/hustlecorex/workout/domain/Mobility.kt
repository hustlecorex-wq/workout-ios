package com.hustlecorex.workout.domain

/**
 * THE MOBILITY PLAN (v33 2026-11-22, cut down in v34 2026-11-23). His ask: the
 * most mobile and flexible body he can get, built around his training, with a
 * guide and a video for every move.
 *
 * What he said he has, in his own words: tight psoas and lower back, a straddle
 * fold that is "unimaginable", a left shoulder far worse than the right in the
 * back-scratch reach, a neck that sometimes hurts and feels straight, and a back
 * that arches when the arms go overhead, which stops a straight handstand.
 *
 * v34, his changes: one routine instead of two (Flexibility and Neck & Posture
 * merged into "Mobility"), at most 30 minutes a day, the videos play inside the
 * app instead of the stick figures, no retest, and the primers keep only moves
 * that look normal in a gym (no cat-cow, nothing on all fours).
 *
 * The week, about 1 h 40 min:
 *   - Mobility, Mon, Fri and Sun after the sauna, about 24 min (Routines.kt,
 *     kind "mobility"): neck and shoulder-blade work first, then the stretches
 *   - a 6 min primer inside every lifting day: Upper Primer on the handstand
 *     days, Lower Primer on the leg days (Program.kt)
 * Mon and Fri carry both, 6 + 24 = 30 minutes.
 *
 * The dose comes from Ingram et al. 2024 (Sports Medicine, 189 studies, 6,654
 * adults): static stretching gains topped out at about 4 min per muscle group
 * per session and 10 min per week. Weekly frequency, intensity, age and
 * training status did not change that, and people who started stiff gained the
 * most. The v33 plan sat at that ceiling (about 3.5 min per tight area, three
 * times a week). v34 keeps 2.5 to 3 min per tight area, 7.5 to 9 min a week,
 * which is most of the gain for 14 minutes less a session. The last part of
 * the main stretches is active (pull, press or lift into the range), because
 * strength work through the full range gains range about as well as stretching
 * (Afonso et al. 2021) and builds control at the end of it. Stretches hold a
 * fixed time and never grow (holdSpec): past the dose more time buys nothing,
 * so progress is depth.
 *
 * Neck: studies find only a weak link between neck curve and pain, and exercise
 * helps chronic neck pain, neck plus shoulder-blade work with the best support.
 * Three times a week is the usual dose in those trials (Andersen 2008: 20 min,
 * 3 x a week cut neck muscle pain), and the weighted Neck Session adds three
 * more neck days.
 */
data class MoveGuide(
    val name: String,
    val steps: List<String>,
    /** Where it should be felt. */
    val feel: String,
    val mistakes: List<String>,
    /** The active part at the end of a stretch, when it has one. */
    val activeEnd: String? = null,
    /** Why this move is in HIS plan, when it answers one of his problems. */
    val why: String? = null,
    /** A YouTube video id, checked to exist and to allow embedding. Null opens a YouTube search instead. */
    val videoId: String? = null,
)

private fun g(
    name: String,
    steps: List<String>,
    feel: String,
    mistakes: List<String>,
    activeEnd: String? = null,
    why: String? = null,
    videoId: String? = null,
) = norm(name) to MoveGuide(name, steps, feel, mistakes, activeEnd, why, videoId)

/*
 * LAZY ON PURPOSE (2026-11-23). g() calls norm(), which lives in Program.kt, and
 * Program.kt builds its days with primerNote() from this file. Eager tables made
 * the two files' start-up order decide whether the app ran: loaded Mobility.kt
 * first, the plan read PRIMERS before it existed and the iPhone build crashed
 * (EXC_BAD_ACCESS in primerSteps, caught by the CI video check). Lazy tables are
 * built on first use, whichever file starts first.
 */
private val GUIDES: Map<String, MoveGuide> by lazy { mapOf(
    // ── Mobility: neck and shoulder blades ──────────────────────────────
    g(
        "Chin Tuck Hold",
        listOf(
            "Lie on your back, knees bent, feet flat.",
            "Nod your chin down as if making a double chin. The back of your neck gets long.",
            "Keep the nod and lift your head 2 to 3 cm off the floor.",
            "Hold and breathe normally. The set ends when the chin pokes up or the head drops.",
        ),
        feel = "Deep in the front of the neck, low down. Not in the jaw.",
        mistakes = listOf(
            "Chin poking up toward the ceiling as you tire.",
            "Lifting the head high. Two or three centimetres is enough.",
            "Clenching the jaw or holding your breath.",
        ),
        why = "These muscles hold your head back over your shoulders. The hold time grows a little each session.",
        videoId = "7OgvJ653oxE",
    ),
    g(
        "Chin Tuck and Look Up",
        listOf(
            "Sit tall with your eyes level.",
            "Slide your head straight back, chin level, into a double chin. Hold 2 s.",
            "From the tuck, slowly tip your head back and look up. Only as far as is easy.",
            "Come back to the tuck, then relax. That is one rep.",
        ),
        feel = "A stretch at the front of the neck and work at the back of it, low down.",
        mistakes = listOf(
            "Tipping the head back without the tuck first. The tuck comes first on every rep.",
            "Going fast.",
            "Pushing on through pain, or tingling in an arm. Stop and get it checked.",
        ),
        why = "For the neck you feel is straight: it moves the neck back into its curve under control.",
        videoId = "09kHVqOx1Hs",
    ),
    g(
        "Prone Y Raise",
        listOf(
            "Lie face down, forehead on a folded towel.",
            "Arms overhead in a Y, thumbs up.",
            "Pull your shoulder blades down and back, then lift both arms a few centimetres. Hold 2 s.",
            "Lower slowly.",
        ),
        feel = "Between and below the shoulder blades.",
        mistakes = listOf(
            "Shrugging toward the ears. The shoulders go down first.",
            "Arching the lower back to lift higher. A small lift with a flat back.",
            "Lifting the head.",
        ),
        why = "Sets your shoulders down and back, the posture you asked for.",
        videoId = "T8k5JQsIeIY",
    ),

    // ── Mobility: stretches ─────────────────────────────────────────────
    g(
        "Couch Stretch",
        listOf(
            "Back knee on a pad against the wall, shin up the wall. Front foot flat in front of you.",
            "Tuck your tailbone under and squeeze the back glute hard.",
            "Start leaning forward with your hands on the front knee. When it eases, walk the torso upright.",
            "Sets switch sides: left, right, left, right.",
        ),
        feel = "The front of the back hip and down the thigh.",
        mistakes = listOf(
            "Arching the lower back. That moves the stretch out of the hip.",
            "Letting the glute go soft.",
        ),
        activeEnd = "Last 10 s: press the back shin into the wall for 5 s, relax, then sink a little deeper.",
        why = "Your psoas and quads, the first thing to loosen for the lower-back arch.",
        videoId = "d9pOjXCKGN8",
    ),
    g(
        "Straddle Fold",
        listOf(
            "Sit with your legs as wide as they go, knees pointing up.",
            "Sit tall with your hands on the floor in front.",
            "Walk the hands forward, folding from the hips with a flat back.",
            "Stop at a strong stretch and breathe there.",
        ),
        feel = "The inner thighs and the backs of the legs.",
        mistakes = listOf("The knees rolling forward. Keep them pointing up.", "Rounding the back."),
        activeEnd = "Last 15 s: lift the hands off the floor for 5 s and hold the fold with your hips and stomach.",
        why = "The straddle you called unimaginable. Stiff starters improve the most, so this one should move fastest.",
        videoId = "b0kCd4L20V8",
    ),
    g(
        "Pike Fold",
        listOf(
            "Sit with the legs straight and together, toes up.",
            "Sit tall first, then fold forward from the hips, chest toward the knees.",
            "Hands rest on the shins or feet and the neck relaxes.",
            "Breathe out and let the fold go a little deeper with each breath.",
        ),
        feel = "The backs of the thighs.",
        mistakes = listOf("Rounding the upper back to fake depth. Lead with the chest.", "Bending the knees."),
        activeEnd = "Last 15 s: hands beside the knees, lift both heels off the floor 10 times using the front of the thighs.",
        videoId = "HhEqFa9lT80",
    ),
    g(
        "Bench Lat Stretch",
        listOf(
            "Kneel facing a bench, elbows on the edge, palms together or holding a stick.",
            "Bend the elbows so the hands go behind your head.",
            "Sit the hips back and let the chest sink.",
            "Keep the ribs tucked and breathe into the armpits.",
        ),
        feel = "The armpits and down the sides of the back.",
        mistakes = listOf("Arching the lower back instead of opening the armpits.", "Holding your breath."),
        activeEnd = "Last 10 s: press the elbows into the bench for 5 s, relax, then sink deeper.",
        why = "Tight lats are why your back arches when your arms go overhead.",
        videoId = "6Fc0u9xPkL8",
    ),
    g(
        "Towel Shoulder Stretch",
        listOf(
            "Hold a towel over one shoulder and grab it behind your back with the other hand.",
            "The top hand pulls up gently for 20 s.",
            "Then the bottom hand pulls down for 20 s.",
            "Set 1 has the right arm on top, set 2 the left.",
        ),
        feel = "Top arm: the back of the shoulder and the armpit. Bottom arm: the front of the shoulder.",
        mistakes = listOf("Yanking the towel.", "Leaning to the side."),
        why = "Your left shoulder. Each set stretches both directions, and the sleeper stretch adds more for the left.",
        videoId = "-YFWrYkJVBs",
    ),
    g(
        "Sleeper Stretch",
        listOf(
            "Lie on the side you stretch, a pillow under your head.",
            "That arm out in front at shoulder height, elbow bent 90, fingers up.",
            "With the other hand, push the forearm gently down toward the floor.",
            "Stop at a stretch, never a pinch. Sets 1 and 3 are the left, set 2 the right.",
        ),
        feel = "The back of the shoulder.",
        mistakes = listOf("Rolling onto your back to make it easier.", "Pushing into a pinch at the front of the shoulder."),
        why = "Extra work for your left shoulder.",
        videoId = "FODQxJh5PeI",
    ),
    g(
        "Corner Pec Stretch",
        listOf(
            "Stand in a corner, forearms on the two walls, elbows at shoulder height.",
            "Step one foot forward and let the chest move through.",
            "Keep the shoulders down and back, never rolling forward.",
            "No corner: a doorway, one arm at a time, 30 s each.",
        ),
        feel = "The front of the chest and shoulder.",
        mistakes = listOf("The shoulder rolling forward to fake the stretch.", "An elbow above shoulder height if it pinches."),
        why = "A tight chest pulls the shoulders forward. This lets them sit back.",
        videoId = "Dmm8_S23I74",
    ),

    // ── Upper Primer ────────────────────────────────────────────────────
    g(
        "Band Pull-Apart",
        listOf(
            "Stand tall and hold a light band at shoulder height, arms straight, hands shoulder width.",
            "Pull the band apart until it touches your chest, squeezing the shoulder blades together.",
            "Keep the shoulders down, away from the ears.",
            "Come back slowly, keeping some tension in the band.",
        ),
        feel = "Between the shoulder blades and the back of the shoulders.",
        mistakes = listOf("Shrugging up.", "Bending the elbows to make it easier.", "Arching the lower back as the band comes in."),
        why = "Pulls your shoulders back, the posture you asked for, and wakes up the rear shoulders before pressing.",
        videoId = "bYsgk9SrJ48",
    ),
    g(
        "Band Dislocates",
        listOf(
            "Hold a band or a broom wide, arms straight, in front of your hips.",
            "Squeeze your stomach so the ribs stay down.",
            "Lift the arms over your head and down behind you in one smooth arc.",
            "Come back the same way. Narrow the grip a little as it gets easy.",
        ),
        feel = "The front of the shoulders and the chest.",
        mistakes = listOf("Bending the elbows to get through.", "Arching the lower back as the arms pass overhead.", "A grip so narrow it hurts. Start wide."),
        videoId = "vP8YmmRMz6I",
    ),
    g(
        "Foam Roller T-Spine Extension",
        listOf(
            "Lie on your back with a foam roller across the upper back, under the shoulder blades. Knees bent, feet flat.",
            "Hands behind your head, elbows in, hips on the floor.",
            "Breathe out and let the upper back bend back over the roller. Ribs stay down.",
            "Come up, move the roller a few centimetres higher and repeat. At home a rolled-up towel works.",
        ),
        feel = "The middle of the upper back.",
        mistakes = listOf("Lifting the hips off the floor.", "Bending at the lower back instead of the upper back.", "Rolling up onto the neck."),
        why = "A stiff upper back makes the lower back arch when your arms go overhead. This opens it before the handstand.",
        videoId = "81kPLsMt6wY",
    ),
    g(
        "Wall Slides",
        listOf(
            "Back against a wall, feet a step away, lower back flat on the wall.",
            "Arms in a W, elbows and the backs of the wrists on the wall.",
            "Slide up into a Y while the elbows and wrists stay on the wall.",
            "Slide back down, pulling the shoulder blades down.",
        ),
        feel = "The middle of the back and the back of the shoulders.",
        mistakes = listOf("Wrists or elbows leaving the wall. Stop the slide where they would.", "The lower back peeling off the wall."),
        videoId = "M_ooIhKYs7c",
    ),
    g(
        "Hollow Hold Arms Overhead",
        listOf(
            "On your back, press the lower back into the floor.",
            "Lift your shoulders and legs a little off the floor, arms by your ears.",
            "Make the body a shallow banana and hold.",
            "Bend the knees if the lower back lifts.",
        ),
        feel = "The whole front of the stomach.",
        mistakes = listOf("The lower back lifting off the floor.", "Arms drifting forward away from the ears.", "Holding your breath."),
        why = "The handstand line: arms overhead, ribs down, back flat. Done right before your handstand block.",
        videoId = "LlDNef_Ztsc",
    ),
    g(
        "Wrist Stretch on a Bench",
        listOf(
            "Stand at a bench and put both palms flat on it, fingers pointing toward you, elbows straight.",
            "Lean back slowly until the forearms stretch. 15 s with small rocks.",
            "Turn the hands over: backs of the hands on the bench, fingers toward you.",
            "Lean back gently again. 15 s.",
        ),
        feel = "The inside of the forearms, then the top of the wrists.",
        mistakes = listOf("Bending the elbows.", "Leaning into sharp wrist pain. Go lighter."),
        why = "A handstand puts your whole weight on bent-back wrists. This gets them ready.",
        videoId = "AVo7ZAY3Mag",
    ),

    // ── Lower Primer ────────────────────────────────────────────────────
    g(
        "Leg Swings",
        listOf(
            "Stand side-on to a rack or a wall and hold it with one hand.",
            "Swing the outside leg forward and back, relaxed, a little higher each time. 10 swings.",
            "Face the rack, hold it with both hands and swing the same leg across your body and out to the side. 10 swings.",
            "Switch legs.",
        ),
        feel = "The front of the hip and the hamstring, then the inner and outer thigh.",
        mistakes = listOf("Rounding the back to swing higher. Stay tall.", "Kicking hard from the first swing. Start small."),
        videoId = "naW8u72lOzI",
    ),
    g(
        "Lunge Rocks with Glute Squeeze",
        listOf(
            "Half kneel, back knee on a pad, front foot flat.",
            "Tuck the tailbone under and squeeze the glute of the back leg. Keep it the whole time.",
            "Rock forward 2 s until the front of the back hip stretches, then back. Reps are per side.",
            "Stay tall, never lean back.",
        ),
        feel = "The front of the back hip, high up.",
        mistakes = listOf("Arching the lower back to go further. The tuck is the stretch.", "The front knee caving in."),
        why = "Your psoas, the tightest spot you named.",
        videoId = "gqoPYLUgP48",
    ),
    g(
        "Cossack Squat",
        listOf(
            "Stand with your feet very wide, toes turned out a little.",
            "Sit down over one leg with the heel down while the other leg goes straight, toes up.",
            "Go as low as you can with a flat back. Hold a light weight in front, or the rack, for balance.",
            "Stand up through the middle and go to the other side. Reps are per side.",
        ),
        feel = "The inner thigh of the straight leg and the hip of the bent one.",
        mistakes = listOf("The heel of the bent leg lifting.", "Rounding the back to get lower.", "The bent knee caving in."),
        why = "Opens the inner thighs under control, the range your straddle is missing.",
        videoId = "tpczTeSkHz0",
    ),
    g(
        "Ankle Rocks",
        listOf(
            "Half kneel with the front foot flat.",
            "Drive the front knee forward over the middle toes.",
            "The heel stays down the whole time.",
            "Rock back and repeat. Reps are per side.",
        ),
        feel = "The front of the ankle and the calf.",
        mistakes = listOf("The heel lifting.", "The knee caving in past the big toe."),
        videoId = "33-GE3x-xQM",
    ),
    g(
        "Squat Pry",
        listOf(
            "Hold a light dumbbell or kettlebell at your chest and sit into a deep squat, heels down.",
            "Put your elbows inside your knees and press them out.",
            "Shift your weight slowly side to side and front to back.",
            "Keep the chest up.",
        ),
        feel = "The hips, the groin and the ankles.",
        mistakes = listOf("Heels lifting. A plate under them is fine.", "The back collapsing."),
        videoId = "Tki3D-xMoCY",
    ),
) }

/** The guide for a move, by name. Null for anything that is not a mobility move. */
fun moveGuideFor(name: String): MoveGuide? = GUIDES[norm(name)]

/** Every move with a guide, for the tests and the iPhone port's checks. */
val MOVE_NAMES: List<String> get() = GUIDES.values.map { it.name }

// ─── Primers ──────────────────────────────────────────────────────────────

/** One move inside a primer, with how much of it to do. */
data class PrimerStep(val name: String, val dose: String)

const val UPPER_PRIMER = "Upper Primer"
const val LOWER_PRIMER = "Lower Primer"

/**
 * v34: only moves that look normal in a gym. Standing, with a band, at a wall,
 * on a bench or a foam roller. Nothing on all fours, no cat-cow, no toe sit.
 */
private val PRIMERS: Map<String, List<PrimerStep>> by lazy { mapOf(
    norm(UPPER_PRIMER) to listOf(
        PrimerStep("Band Pull-Apart", "15 reps"),
        PrimerStep("Band Dislocates", "10 reps"),
        PrimerStep("Foam Roller T-Spine Extension", "8 slow reps"),
        PrimerStep("Wall Slides", "10 reps"),
        PrimerStep("Hollow Hold Arms Overhead", "2 x 20 s"),
        PrimerStep("Wrist Stretch on a Bench", "30 s"),
    ),
    norm(LOWER_PRIMER) to listOf(
        PrimerStep("Leg Swings", "10 each way, each leg"),
        PrimerStep("Lunge Rocks with Glute Squeeze", "10 per side"),
        PrimerStep("Cossack Squat", "6 per side"),
        PrimerStep("Ankle Rocks", "10 per side"),
        PrimerStep("Squat Pry", "45 s"),
    ),
) }

/** The moves of a primer, or null when the name is not a primer. */
fun primerSteps(name: String): List<PrimerStep>? = PRIMERS[norm(name)]

/** The one-line summary the plan row shows. */
fun primerNote(name: String): String =
    primerSteps(name).orEmpty().joinToString(" · ") { it.name } + ". Tap the name for each move with its video."

/** True when the runner should open the mobility guide for this exercise. */
fun hasMoveGuide(name: String): Boolean = moveGuideFor(name) != null || primerSteps(name) != null

/** The YouTube link for a move: its checked video, or a search when it has none. */
fun moveVideoUrl(guide: MoveGuide, encode: (String) -> String): String =
    guide.videoId?.let { "https://www.youtube.com/watch?v=$it" }
        ?: ("https://www.youtube.com/results?search_query=" + encode(guide.name + " stretch tutorial"))

// ─── The video inside the app ─────────────────────────────────────────────

/**
 * The page the in-app player loads (v34, 2026-11-23: the video replaced the stick
 * figure). An open-licensed library of stretching videos does not exist for
 * these moves: free-exercise-db is still photos, wger has a few user clips, the
 * GIF sets are copyrighted. So it plays the checked coach and physio videos
 * through YouTube's own embed player, the use YouTube allows.
 *
 * YouTube refuses an embed with error 153 when the request carries no Referer,
 * which is what a web view sends for a page loaded from a string. So the page
 * gets an https base URL named after the app, the form YouTube asks native apps
 * to identify themselves with, and the referrer policy is spelled out.
 */
const val VIDEO_EMBED_BASE = "https://com.hustlecorex.workout/"

private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

/** The embed page for one video, or null when the id is not a YouTube id. */
fun moveEmbedHtml(videoId: String): String? {
    if (!VIDEO_ID.matches(videoId)) return null
    return "<!doctype html><html><head>" +
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1\">" +
        "<meta name=\"referrer\" content=\"strict-origin-when-cross-origin\">" +
        "<style>html,body{margin:0;padding:0;height:100%;background:#000;overflow:hidden}" +
        "iframe{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style>" +
        "</head><body>" +
        "<iframe src=\"https://www.youtube.com/embed/$videoId?playsinline=1&rel=0&fs=0\" title=\"Video\" " +
        "allow=\"autoplay; encrypted-media; picture-in-picture\" referrerpolicy=\"strict-origin-when-cross-origin\"></iframe>" +
        "</body></html>"
}

// ─── Stretches hold a fixed time ──────────────────────────────────────────

/** Holds that are stretches: the time stays, depth is the progress. */
val STRETCH_HOLDS: Set<String> by lazy {
    setOf(
        "Couch Stretch", "Straddle Fold", "Pike Fold", "Bench Lat Stretch",
        "Towel Shoulder Stretch", "Sleeper Stretch", "Corner Pec Stretch",
    ).map { norm(it) }.toSet()
}
