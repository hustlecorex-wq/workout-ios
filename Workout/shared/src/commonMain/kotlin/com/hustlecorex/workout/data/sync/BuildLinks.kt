package com.hustlecorex.workout.data.sync

import com.hustlecorex.workout.data.BodySync
import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.buildDefault

/**
 * A TESTFLIGHT BUILD COMES CONNECTED.
 *
 * Android has the Supabase URL and anon key typed once in Settings and the Body token
 * baked into BuildConfig. On the iPhone, CI writes all three into Info.plist from
 * GitHub secrets (Workout/postgen.sh), so the first launch already syncs with nothing
 * typed, instead of "Sync is not set up. The app is running fully local."
 *
 * Copied into the Keychain once per install, and only into an empty slot: a value
 * typed in Settings always wins, and a link cleared in Settings stays cleared until
 * the app is reinstalled.
 */
object BuildLinks {
    const val SUPABASE_URL = "WorkoutSupabaseURL"
    const val SUPABASE_KEY = "WorkoutSupabaseKey"
    const val BODY_TOKEN = "WorkoutBodyToken"

    private const val PREFS = "build_links"
    private const val SEEDED = "seeded_v1"

    /** Runs first in onAppStart, before the launch sync reads the config. */
    fun seed(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(SEEDED, false)) return

        val url = buildDefault(SUPABASE_URL)
        val key = buildDefault(SUPABASE_KEY)
        if (url != null && key != null && !SyncConfig.isConfigured(context)) {
            SyncConfig.save(context, url, key)
        }

        val body = buildDefault(BODY_TOKEN)
        if (body != null && BodySync.token().isEmpty()) {
            BodySync.save(BodySync.url(), body)
        }

        // Only a build that carried values uses up the one-time copy. A local build
        // without them leaves it for the next TestFlight build.
        if ((url != null && key != null) || body != null) {
            prefs.edit().putBoolean(SEEDED, true).apply()
        }
    }
}
