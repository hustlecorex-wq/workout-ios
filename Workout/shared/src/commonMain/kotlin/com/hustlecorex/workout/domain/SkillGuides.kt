package com.hustlecorex.workout.domain

/**
 * SKILL GUIDES (v17) - how to do every level of every skill ladder.
 *
 * A ladder says WHAT the next level is and what number passes it. This file
 * says HOW: the steps, what to check, and the gate before trying it. The runner
 * shows it in a sheet next to the level picker, so nobody has to leave the app
 * or search for a video to know what "Advanced Tuck Front Lever" means.
 *
 * Where the numbers come from (details in docs/skills-v17.md):
 *   - Prerequisite counts and times are coaching-source consensus, not trial
 *     data. When sources disagreed the stricter number is written here.
 *   - Levels where no source gave a gate carry a rule of thumb, marked in the doc.
 *
 * Pure data. Every level of every ladder must have an entry: a test fails when
 * a level is added or renamed without one.
 */

data class LevelGuide(
    /** The steps, in the order they are done. */
    val how: List<String>,
    /** What to check in a mirror or on video. */
    val faults: List<String>,
    /** The gate before trying this level. */
    val ready: String,
)

/** The frame around one skill: how often, why that often, and when to stop. */
data class SkillIntro(
    val title: String,
    val rhythm: String,
    val why: String,
    val stop: String,
)

private val GUIDES: Map<String, LevelGuide> = mapOf(

    // ─── Handstand (balance, three short blocks a week) ───────────────────
    norm("Chest-to-Wall Handstand") to LevelGuide(
        how = listOf(
            "Warm the wrists first: the Wrist Prep routine, or 10 slow wrist rocks each way.",
            "From a plank with the feet at the wall, walk the feet up until the chest and toes touch it. Hands 15 cm from the wall, fingers spread.",
            "Push the floor away so the shoulders open toward the ears. Ribs in, glutes tight, toes pointed, head between the arms.",
            "Walk the feet back down the wall to come out. Rest a full minute between sets.",
        ),
        faults = listOf(
            "Banana back: ribs flared and the lower back arched.",
            "Shoulders sinking into the ears instead of pushing tall.",
            "Elbows bending as the set gets long.",
        ),
        ready = "A 30 s plank with straight arms and no wrist pain. If the wrists hurt, shorten the holds and keep the prep.",
    ),
    norm("Heel-Pull Handstand") to LevelGuide(
        how = listOf(
            "Get into the chest-to-wall handstand and push the floor away.",
            "Peel one heel off the wall, hold, then the other. The toes may keep touching.",
            "Press the fingertips down to hold the lean, so the weight is carried by the hands, not the wall.",
            "End some sets with a cartwheel exit. Do five on each side. You need that before the next level.",
        ),
        faults = listOf(
            "Hips shooting back to the wall: the stack is gone.",
            "Holding the breath.",
            "Elbows bending to catch the lean.",
        ),
        ready = "A clean 30 s chest-to-wall handstand for every set.",
    ),
    norm("Kick-Up Balance") to LevelGuide(
        how = listOf(
            "Place the hands a short distance from the wall, belly toward it, so the toes catch an overbalance.",
            "Step into a lunge, swing the back leg straight up and push off the front leg only as hard as it takes to reach the line.",
            "Arrive stacked: hands, shoulders, hips, ankles in one line. Let the toes brush the wall, then take them off.",
            "Steer with the hands. Falling over the top, press the fingertips down. Drifting back toward the heels, press the heels of the palms and lift the fingers.",
            "Count only the seconds with nothing touching the wall. Bail out by cartwheel when the line goes.",
        ),
        faults = listOf(
            "Kicking too hard and slamming into the wall.",
            "Bailing late. Turn out at the first sign of the drift, not the last.",
            "Shoulders out of the ears as the set goes on.",
        ),
        ready = "Five clean cartwheel exits on each side, a 15 s heel-pull hold, and the chest-to-wall 30 s.",
    ),
    norm("Freestanding Handstand") to LevelGuide(
        how = listOf(
            "Same kick-up, now away from the wall, with space to bail. Rest a full minute between attempts.",
            "Arrive with the legs split (a scissor) and balance there first. Close the legs only after the balance is steady. Do not flick off the toes.",
            "Stack the line: ribs in, glutes tight, toes pointed, push tall through the shoulders.",
            "Make small corrections with the fingertips and heels of the hands. Small and early beats big and late.",
            "Stop the block when the line goes loose. Tired attempts teach the sloppy version.",
        ),
        faults = listOf(
            "Banana back and a sagging stack.",
            "Correcting with the legs or hips instead of the hands.",
            "Riding a collapsing handstand instead of bailing clean.",
        ),
        ready = "The Kick-Up Balance level passed: 3 attempts of 10 s with no wall.",
    ),
    norm("One-Minute Handstand") to LevelGuide(
        how = listOf(
            "Same skill, longer. Pick a spot on the floor between the hands and keep the gaze there.",
            "Breathe slowly in and out. Holding the breath tightens the ribs and starts the arch.",
            "The shoulders tire first. Keep pushing the floor away to hold the height.",
            "Bail out clean at the first bad sign. A fall from a bad line is the injury risk.",
        ),
        faults = listOf(
            "Creeping arch late in the hold.",
            "Shoulders collapsing toward the ears.",
            "Wrist and forearm tension carrying into the next set.",
        ),
        ready = "Freestanding Handstand passed: 3 attempts of 30 s.",
    ),

    // ─── Handstand push-up (bent-arm press, Wednesday) ────────────────────
    norm("Pike Push-Up") to LevelGuide(
        how = listOf(
            "Inverted V: hands shoulder width, hips high, legs nearly straight.",
            "Lower the head toward the floor in front of the hands, elbows about 45 degrees from the body.",
            "Press back up to straight arms with the hips still high.",
        ),
        faults = listOf(
            "Hips drifting back so it turns into a plain push-up.",
            "Elbows flaring wide.",
            "Stopping short of the floor.",
        ),
        ready = "20 strict push-ups.",
    ),
    norm("Elevated Pike Push-Up") to LevelGuide(
        how = listOf(
            "Feet on a bench or chair. Walk the hands back until the hips are over the shoulders and the torso is close to vertical.",
            "Lower the head to the floor between and slightly ahead of the hands. Elbows about 45 degrees.",
            "Press up until the arms are straight. Keep the hips high the whole way.",
        ),
        faults = listOf(
            "Hips falling behind the shoulders.",
            "Head landing behind the hands.",
            "Bouncing off the floor.",
        ),
        ready = "3 sets of 10 clean Pike Push-Ups.",
    ),
    norm("Handstand Push-Up") to LevelGuide(
        how = listOf(
            "Kick up or walk up to the chest-to-wall handstand. Put a folded mat under the head.",
            "Lower slowly until the head touches the mat. Head in front of the hands, forming a triangle.",
            "Press until the arms are locked and the shoulders are pushed tall.",
        ),
        faults = listOf(
            "Kipping with the legs to get out of the bottom.",
            "Arching to cheat the press.",
            "Head landing behind the hands.",
        ),
        ready = "3 sets of 8 Elevated Pike Push-Ups with the feet at hip height or higher, and a 30 s chest-to-wall handstand.",
    ),
    norm("Deficit Handstand Push-Up") to LevelGuide(
        how = listOf(
            "Hands on parallettes or stacked plates, wall behind you.",
            "Lower until the head is below the level of the hands. Keep the elbows close to 45 degrees.",
            "Press to full lockout. Control the way down.",
        ),
        faults = listOf(
            "Dropping fast into the bottom.",
            "Shoulders pinching at the bottom of the range. Stop and drop a level.",
            "Using the legs.",
        ),
        ready = "8 clean wall Handstand Push-Ups in one set.",
    ),
    norm("Ring Handstand Push-Up") to LevelGuide(
        how = listOf(
            "Rings just off the floor, feet on the wall. Turn the rings in at the top.",
            "Lower under control until the head reaches between the rings. The rings stay stable, no wobble.",
            "Press to lockout with the rings turned in.",
        ),
        faults = listOf(
            "Rings drifting wide at the bottom.",
            "Shoulder pinch. Go back to the deficit version and rebuild.",
            "Rushing the reps.",
        ),
        ready = "6 clean Deficit Handstand Push-Ups and a 30 s ring support hold.",
    ),

    // ─── Muscle-up (bent-arm bar skill, Saturday) ──────────────────────────
    norm("Muscle-Up Negative") to LevelGuide(
        how = listOf(
            "Jump or step up so the chest is over the bar with the arms locked, in support.",
            "Pause 2 to 3 s on top.",
            "Lower slowly through the transition, 4 to 5 s: the chest comes down to the bar, then the elbows travel back as you drop into a deep dip.",
            "Finish in a straight-arm hang. Keep the volume low: negatives are hard on the elbows.",
        ),
        faults = listOf(
            "Dropping through the transition in one second.",
            "The chest falling away from the bar.",
            "Letting go of the bar halfway down.",
        ),
        ready = "5 to 10 strict chest-to-bar pull-ups, 5 to 7 deep dips, and a 20 to 30 s hang. The sources differ, so take the stricter end if the elbows complain.",
    ),
    norm("Jumping Muscle-Up") to LevelGuide(
        how = listOf(
            "A low bar, about head height, feet on the floor, grip just outside the shoulders.",
            "A small jump to help the pull, then pull the bar to the lower chest, close to the body.",
            "Lean the chest forward over the bar to turn the elbows back, then press to support.",
            "Lower with a slow negative every time.",
        ),
        faults = listOf(
            "Pulling the bar in front of the body instead of to the chest.",
            "Jumping so hard the transition is not trained.",
            "Elbows flaring in the transition.",
        ),
        ready = "Negatives for sets of 3 to 5, each one taking 4 to 5 s through the transition.",
    ),
    norm("Muscle-Up") to LevelGuide(
        how = listOf(
            "Hang from the bar with the thumbs around it, shoulders active, body in a slight hollow.",
            "Pull the bar to the lower chest as fast as you can control, close to the body.",
            "Lean the chest forward over the bar and press to support. Keep the bar on the body.",
            "Lower slowly. Every rep ends in control.",
        ),
        faults = listOf(
            "Kipping with the legs to get over.",
            "The bar drifting away from the body in the transition.",
            "One arm going over before the other.",
        ),
        ready = "5 clean Jumping Muscle-Ups with a controlled negative.",
    ),
    norm("Strict Muscle-Up") to LevelGuide(
        how = listOf(
            "Dead hang, no kip and no leg drive.",
            "Pull steadily to the chest and take about 2 s through the transition.",
            "Lock out on top with the elbows straight. Lower slowly.",
        ),
        faults = listOf(
            "Any swing in the legs.",
            "Rushing the transition.",
            "Elbows not locked at the top.",
        ),
        ready = "3 clean Muscle-Ups with no kip.",
    ),

    // ─── Support and L-sit (Thursday) ─────────────────────────────────────
    norm("Ring Support Hold") to LevelGuide(
        how = listOf(
            "Rings at hip height. Jump or press up to straight arms with the rings by the hips.",
            "Push the rings down, shoulders away from the ears, ribs in, legs together.",
            "Keep the rings steady. Come down under control.",
        ),
        faults = listOf(
            "Shoulders creeping up toward the ears.",
            "Elbows soft.",
            "Rings drifting wide.",
        ),
        ready = "Ring dips or 20 push-ups. Straight arms are the only requirement.",
    ),
    norm("RTO Support Hold") to LevelGuide(
        how = listOf(
            "Get into support and turn the rings out until the palms face forward.",
            "Lock the elbows and keep the turn-out without wobble.",
            "The hold is the base for the muscle-up.",
        ),
        faults = listOf(
            "Elbows bending to hold the turn.",
            "Shoulders rolling forward.",
            "Rings shaking wide.",
        ),
        ready = "A 40 s Ring Support Hold for every set.",
    ),
    norm("Tuck Ring L-Sit") to LevelGuide(
        how = listOf(
            "From support, press the rings down and lift the knees to the chest.",
            "Keep the hips just off the rings and the back rounded.",
            "Hold, then lower the legs under control.",
        ),
        faults = listOf(
            "Shoulders shrugging up.",
            "Hips sagging back.",
            "Bending the arms to lift the legs.",
        ),
        ready = "A 30 s RTO Support Hold for every set.",
    ),
    norm("Ring L-Sit") to LevelGuide(
        how = listOf(
            "From support, push down hard and lift the legs straight in front.",
            "Toes at hip height or higher. Quads tight, toes pointed.",
            "Hold and lower with control.",
        ),
        faults = listOf(
            "Knees bending.",
            "Legs dropping below the hips.",
            "Shoulders shrugging up.",
        ),
        ready = "A 20 s Tuck Ring L-Sit for every set.",
    ),
    norm("RTO Ring L-Sit") to LevelGuide(
        how = listOf(
            "Ring L-sit with the rings turned out and the elbows locked.",
            "Push the rings down and back, legs straight, toes at hip height.",
            "This is the mastery support. Hold it clean.",
        ),
        faults = listOf(
            "Elbows bending as the legs rise.",
            "Rings drifting wide.",
            "Legs dropping below the hips.",
        ),
        ready = "A 20 s Ring L-Sit for every set.",
    ),

    // ─── Front lever (Thursday) ───────────────────────────────────────────
    norm("Hollow Ring Hang") to LevelGuide(
        how = listOf(
            "Hang from the rings with straight arms. Pull the shoulders down and back, away from the ears.",
            "Bring the knees up to about 90 degrees and tuck the pelvis, so the ribs pull down and the lower back flattens.",
            "Hold the shape without swinging. Every lever starts from this body position, so the hold is the lesson.",
        ),
        faults = listOf(
            "Shoulders shrugged up into the ears.",
            "Ribs flared and the lower back arched.",
            "Elbows soft.",
        ),
        ready = "5 strict pull-ups. If the shoulders feel loose, add 3 sets of 8 scapular pulls first.",
    ),
    norm("Tuck Front Lever") to LevelGuide(
        how = listOf(
            "Hang from the rings. Pull the shoulders down and back into an active hang.",
            "Pull the knees to the chest and lift the hips until they are level with the shoulders.",
            "Back flat and horizontal, arms straight. Press the rings down toward the hips.",
        ),
        faults = listOf(
            "Hips below the shoulders.",
            "Elbows bending.",
            "Back rounding or shoulders shrugging to the ears.",
        ),
        ready = "8 to 10 strict pull-ups, a 30 s Hollow Ring Hang for every set, and 3 sets of 8 scapular pulls. The sources also ask for a 45 s hollow-body hold on the floor.",
    ),
    norm("Advanced Tuck Front Lever") to LevelGuide(
        how = listOf(
            "From the tuck lever, open the hips so the thighs make a right angle with the torso.",
            "Back flat and parallel to the floor. Hips level with the shoulders.",
            "Arms stay straight. Lower under control.",
        ),
        faults = listOf(
            "Hips sagging below the shoulders.",
            "Back rounding.",
            "Elbows bending.",
        ),
        ready = "A 20 s Tuck Front Lever for every set, and not 20 s of shaking.",
    ),
    norm("One-Leg Front Lever") to LevelGuide(
        how = listOf(
            "From the advanced tuck, extend one leg straight and keep the other tucked.",
            "Keep the extended leg in line with the torso. Body horizontal.",
            "Swap legs every set.",
        ),
        faults = listOf(
            "Extended leg dropping.",
            "Hips piking up.",
            "Doing every set on the same leg.",
        ),
        ready = "A 15 s Advanced Tuck Front Lever for every set.",
    ),
    norm("Straddle Front Lever") to LevelGuide(
        how = listOf(
            "Extend both legs wide, toes pointed.",
            "Body horizontal, arms straight.",
            "Shoulders pushing down, ribs in.",
        ),
        faults = listOf(
            "Hips sagging.",
            "Straddle too narrow, which makes it harder.",
            "Bent elbows.",
        ),
        ready = "A 12 s One-Leg Front Lever on each leg.",
    ),
    norm("Full Front Lever") to LevelGuide(
        how = listOf(
            "Legs together, body one straight line from the shoulders to the ankles.",
            "Arms locked, rings by the hips.",
            "This is the mastery lever. Keep it clean.",
        ),
        faults = listOf(
            "Hips piking or sagging.",
            "Shoulders shrugging.",
            "Bent elbows.",
        ),
        ready = "A 10 s Straddle Front Lever for every set.",
    ),

    // ─── Back lever (v21) ─────────────────────────────────────────────────
    norm("German Hang") to LevelGuide(
        how = listOf(
            "Hang from the bar or rings. Tuck the knees and roll backward until the feet pass under the hands (a skin-the-cat).",
            "Keep rolling until the feet point down behind you and the shoulders open. Arms stay straight.",
            "Hold, breathe and let the shoulders sink. Come out the way you went in, slowly.",
            "Start with the toes touching the floor behind you if the stretch is sharp.",
        ),
        faults = listOf(
            "Bending the elbows to make the stretch easier.",
            "Dropping in fast instead of lowering under control.",
            "A sharp pain at the front of the shoulder or the inside of the elbow. Stretch is fine, pain is not.",
        ),
        ready = "10 strict pull-ups and 10 dips, and 3 slow skin-the-cats in and out with no pain.",
    ),
    norm("Tuck Back Lever") to LevelGuide(
        how = listOf(
            "From the German hang, pull the hips up until the back is flat and facing the ceiling.",
            "Knees tucked to the chest, hips level with the shoulders. Arms locked.",
            "Press the bar down toward the hips and keep the shoulders pushed away from the ears.",
        ),
        faults = listOf(
            "Hips sitting below the shoulders.",
            "Elbows bending.",
            "Back rounded like a ball instead of flat.",
        ),
        ready = "A 20 s German Hang for every set, no pain in the elbow or shoulder.",
    ),
    norm("Advanced Tuck Back Lever") to LevelGuide(
        how = listOf(
            "From the tuck back lever, open the hips so the thighs line up with the torso. Knees stay bent.",
            "Back flat and parallel to the floor, glutes squeezed.",
            "Arms locked. Lower out under control.",
        ),
        faults = listOf(
            "Hips piking down.",
            "Elbows bending.",
            "Holding the breath.",
        ),
        ready = "A 20 s Tuck Back Lever for every set.",
    ),
    norm("One-Leg Back Lever") to LevelGuide(
        how = listOf(
            "From the advanced tuck, straighten one leg back in line with the body. The other stays tucked.",
            "Body horizontal, face down, arms locked.",
            "Swap legs every set.",
        ),
        faults = listOf(
            "The straight leg dropping below the line.",
            "Lower back arching.",
            "Every set on the same leg.",
        ),
        ready = "A 15 s Advanced Tuck Back Lever for every set.",
    ),
    norm("Straddle Back Lever") to LevelGuide(
        how = listOf(
            "Both legs straight and wide, toes pointed.",
            "Body horizontal, glutes and lower back tight, arms locked.",
            "The wider the straddle, the easier it is. Narrow it as it gets strong.",
        ),
        faults = listOf(
            "Hips sagging.",
            "Bent elbows.",
            "A narrow straddle too early.",
        ),
        ready = "A 12 s One-Leg Back Lever on each leg.",
    ),
    norm("Full Back Lever") to LevelGuide(
        how = listOf(
            "Legs together, body one straight line from the shoulders to the toes.",
            "Face down, glutes tight, arms locked.",
            "This is the mastery lever. Keep it clean.",
        ),
        faults = listOf(
            "Hips piking or sagging.",
            "Bent elbows.",
            "Head lifting and the back arching.",
        ),
        ready = "A 12 s Straddle Back Lever for every set.",
    ),

)

fun guideFor(levelName: String): LevelGuide? = GUIDES[norm(levelName)]

private val INTROS: Map<String, SkillIntro> = mapOf(
    "handstand" to SkillIntro(
        title = "Handstand",
        rhythm = "Three short blocks a week, Monday, Wednesday and Friday, the first thing after the warm-up. 5 to 10 minutes, never to failure.",
        why = "Balance is learned by frequent short practice, not one long session. In a 63-study review, spaced practice beat massed practice on skill tasks. Handbalancers steer from the wrists more than 75% of the time, so the work is fingertip and heel-of-hand control.",
        stop = "Stop the block when the line goes loose. Practice while tired teaches the sloppy version. Wrist pain: shorten the holds and keep the Wrist Prep.",
    ),
    "hspu" to SkillIntro(
        title = "Handstand push-up",
        rhythm = "Friday, straight after the handstand block and before any other pressing. 3 sets of 3-6.",
        why = "The press is a strength skill. It climbs by reps: the top of the range owned once opens the next level. Once a week for now, so the elbows and shoulders get a day off between hard sessions. The handstand blocks keep the overhead position trained.",
        stop = "A shoulder pinch at the bottom of the range means drop a level, not push through. Neutral head, no arch in the lower back.",
    ),
    "muscleup" to SkillIntro(
        title = "Muscle-up",
        rhythm = "Saturday, first after the warm-up, before any heavy pulling. Thursday's warm-up practises the transition with the feet on the floor.",
        why = "The hard part is the transition over the bar, not the pull. The negative trains the transition, so it comes first. Low reps and many sets keep every rep clean.",
        stop = "Never grind a rep: the transition loads the elbows. Elbow pain means stop and drop a level.",
    ),
    "support" to SkillIntro(
        title = "Support and L-sit",
        rhythm = "Not in the v21 week. Kept for when the L-sit comes back as core work.",
        why = "Straight-arm holds load the biceps tendon, elbow and the front of the shoulder, and tendons adapt slower than muscle. That is why a hold grows 2 s a session and each skill is trained once a week.",
        stop = "A pinch in the front of the shoulder or the elbow is a stop signal. Drop a level.",
    ),
    "frontlever" to SkillIntro(
        title = "Front lever",
        rhythm = "Wednesday and Saturday, first after the warm-up. 4 holds at about 70-80% of your best, 2 minutes apart.",
        why = "Straight-arm holds load the biceps tendon and the shoulder, and tendons adapt slower than muscle. The hold grows 2 s a session and the next level opens only when every set reaches the pass mark. At 186 cm a lever is a long lever: expect the straddle and full to take 1.5 to 2 times the usual time.",
        stop = "If the tendons feel hot, cut the holds by a third for a week and keep the level. Never in the same session as the back lever for its first 8 weeks.",
    ),
    "backlever" to SkillIntro(
        title = "Back lever",
        rhythm = "Monday, straight after the handstand block. German hangs until 20 s holds are easy, then tuck holds. 3 sets. A second day joins in a later block if the elbows stay quiet.",
        why = "The back lever is the easiest lever, but it puts bodyweight through the biceps tendon with the arm straight and the shoulder stretched. The German hang teaches the shoulder that position before any lever loads it, and the tendon sets the pace, not the muscle.",
        stop = "A pinch at the front of the shoulder or the inside of the elbow is a stop signal. Pain up to 2 or 3 out of 10 is fine only if it does not rise during, after, or the next day. Never after curls.",
    ),

)

fun introFor(ladderId: String?): SkillIntro? = ladderId?.let { INTROS[it] }

/** What it takes to leave this hold level, in plain words. */
fun holdPassText(level: HoldLevel): String {
    val n = level.passSets
    return if (n == null) "Every set holds ${level.capSecs} s"
    else "$n of your attempts hold ${level.capSecs} s"
}
