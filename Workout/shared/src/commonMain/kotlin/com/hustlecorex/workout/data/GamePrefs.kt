package com.hustlecorex.workout.data

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.domain.todayISO

/**
 * The few things the game has to REMEMBER rather than derive.
 *
 *   epoch        the day scoring started. Set once, on the first launch of the
 *                build that introduced the game. Nothing before it can cost XP.
 *   seenBadges   badge ids already celebrated, so an unlock pops once.
 *   seenLevel    the level last shown, so a level-up (or a drop) pops once.
 *
 * Preferences, not Room: three small values, and the database is version 1
 * with real history in it.
 */
object GamePrefs {
    private const val PREFS = "game"
    private const val K_EPOCH = "epoch"
    private const val K_SEEN_BADGES = "seen_badges"
    private const val K_SEEN_LEVEL = "seen_level"

    private fun p(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun epoch(context: Context): String {
        val prefs = p(context)
        prefs.getString(K_EPOCH, null)?.let { return it }
        val today = todayISO()
        prefs.edit().putString(K_EPOCH, today).apply()
        return today
    }

    fun seenBadges(context: Context): Set<String> =
        p(context).getStringSet(K_SEEN_BADGES, null)?.toSet() ?: emptySet()

    /** Null on the very first read: everything already unlocked then is history, not news. */
    fun seenBadgesOrNull(context: Context): Set<String>? =
        p(context).getStringSet(K_SEEN_BADGES, null)?.toSet()

    fun markBadgesSeen(context: Context, ids: Collection<String>) {
        val merged = seenBadges(context) + ids
        p(context).edit().putStringSet(K_SEEN_BADGES, merged).apply()
    }

    /**
     * Bump when the XP rules change. A rule change re-scores the whole history,
     * and the level that moves because of it is not news: it must not pop a
     * "level lost" or a fake level up.
     */
    const val RULES_VERSION = 2
    private const val K_RULES = "rules_version"

    /** True once per rules change: the caller re-baselines what was seen. */
    fun rulesChanged(context: Context): Boolean {
        val prefs = p(context)
        if (prefs.getInt(K_RULES, 0) == RULES_VERSION) return false
        prefs.edit().putInt(K_RULES, RULES_VERSION).apply()
        return true
    }

    fun seenLevel(context: Context): Int = p(context).getInt(K_SEEN_LEVEL, 0)

    fun markLevelSeen(context: Context, level: Int) {
        p(context).edit().putInt(K_SEEN_LEVEL, level).apply()
    }
}
