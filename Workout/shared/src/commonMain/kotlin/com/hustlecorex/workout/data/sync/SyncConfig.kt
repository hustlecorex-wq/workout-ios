package com.hustlecorex.workout.data.sync

import com.hustlecorex.workout.platform.Context
import com.hustlecorex.workout.platform.SharedPreferences
import com.hustlecorex.workout.platform.secureSharedPreferences
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import com.hustlecorex.workout.platform.System
import kotlin.concurrent.Volatile

/**
 * WHERE THE PROJECT URL AND THE ANON KEY LIVE, and the reason they are not in
 * the source tree.
 *
 * The key itself is already public - it ships in the web bundle at
 * client/src/lib/supabaseClient.ts and any browser devtools shows it - so
 * putting it on this phone is the same exposure, not a new one. What is NOT the
 * same is committing it: git history is permanent and a repo is the one place a
 * credential can never be withdrawn from. So this app ships with no key at all
 * and is typed in once, on the device, from the Sync section of Settings.
 *
 * A build with nothing configured behaves exactly as the app did before sync
 * existed: fully local, no network call, no nag. isConfigured() is what every
 * caller checks first, and it is false until both fields are filled in.
 *
 * ON iPHONE THE ENCRYPTED FILE IS THE KEYCHAIN (secureSharedPreferences): one
 * item in this app's own access group, readable only by this app. Android used
 * EncryptedSharedPreferences over the keystore.
 *
 * WHY A RUNTIME FALLBACK RATHER THAN A CRASH
 * The keystore (Android) or the Keychain (iOS) can refuse a write - a wiped or
 * locked keystore, a Keychain entitlement missing from a test build. There is
 * no way to test for it other than trying. Letting that failure propagate would
 * take out the settings screen on exactly the phones that need it most, so it
 * degrades to plain preferences instead and SAYS SO in the UI. Storing a key
 * that is already public in app-private storage is a much smaller problem than
 * a settings screen that cannot open.
 */
object SyncConfig {

    /** The encrypted file. Only read through a master key. */
    private const val FILE_ENCRYPTED = "sync_config"

    /**
     * The fallback file, deliberately a DIFFERENT name. Reading an encrypted
     * file with plain SharedPreferences does not fail, it silently returns
     * nothing for every key, which would look like "unconfigured" forever and
     * be impossible to diagnose from the screen.
     */
    private const val FILE_PLAIN = "sync_config_plain"

    private const val KEY_BASE_URL = "base_url"
    private const val KEY_ANON_KEY = "anon_key"
    private const val KEY_LAST_SYNC_AT = "last_sync_at"
    private const val KEY_LAST_PULLED = "last_pulled"
    private const val KEY_LAST_PUSHED = "last_pushed"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_PENDING_DELETES = "pending_deletes"

    @Volatile private var storeRef: SharedPreferences? = null
    @Volatile private var encryptedRef: Boolean = true
    private val lock = SynchronizedObject()

    /**
     * Double-checked locking with a @Volatile, the same shape WorkoutGraph uses
     * for Room and for the same reason: a launch sync on AppScope.io and the
     * settings screen can both be first to ask, on different threads. Building
     * the keystore-backed store twice is not a correctness bug on its own, but
     * it does mean two crypto initialisations on a cold start for no gain.
     */
    private fun store(context: Context): SharedPreferences {
        storeRef?.let { return it }
        return synchronized(lock) {
            storeRef ?: open(context.applicationContext).also { storeRef = it }
        }
    }

    private fun open(app: Context): SharedPreferences {
        val encrypted = runCatching { secureSharedPreferences(FILE_ENCRYPTED) }.getOrNull()

        if (encrypted == null) {
            encryptedRef = false
            return app.getSharedPreferences(FILE_PLAIN, Context.MODE_PRIVATE)
        }

        encryptedRef = true

        // A phone whose keystore was broken on first run and works now would
        // otherwise read as unconfigured and make him type the key again. The
        // fallback file is drained into the encrypted one the first time the
        // keystore cooperates, then cleared so there is one copy, not two.
        val plain = app.getSharedPreferences(FILE_PLAIN, Context.MODE_PRIVATE)
        val strandedUrl = plain.getString(KEY_BASE_URL, "").orEmpty()
        val strandedKey = plain.getString(KEY_ANON_KEY, "").orEmpty()
        if (strandedUrl.isNotEmpty() && encrypted.getString(KEY_BASE_URL, "").isNullOrEmpty()) {
            encrypted.edit()
                .putString(KEY_BASE_URL, strandedUrl)
                .putString(KEY_ANON_KEY, strandedKey)
                .apply()
            plain.edit().clear().apply()
        }
        return encrypted
    }

    /**
     * False when the keystore refused and the credentials are sitting in plain
     * app-private storage. Surfaced in Settings rather than swallowed: the user
     * is the only one who can decide whether that is acceptable on their phone.
     */
    fun isEncrypted(context: Context): Boolean {
        store(context)
        return encryptedRef
    }

    fun baseUrl(context: Context): String =
        store(context).getString(KEY_BASE_URL, "").orEmpty()

    fun anonKey(context: Context): String =
        store(context).getString(KEY_ANON_KEY, "").orEmpty()

    /** Both halves or neither. A URL with no key is not a usable connection. */
    fun isConfigured(context: Context): Boolean =
        baseUrl(context).isNotEmpty() && anonKey(context).isNotEmpty()

    /**
     * Saving new credentials clears the stored outcome. The old error belonged
     * to the old key, and leaving it on screen next to a freshly typed one
     * reads as "the new key failed too" before anything has even been tried.
     */
    fun save(context: Context, baseUrl: String, anonKey: String) {
        store(context).edit()
            .putString(KEY_BASE_URL, baseUrl.trim())
            .putString(KEY_ANON_KEY, anonKey.trim())
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun clear(context: Context) {
        store(context).edit().clear().apply()
    }

    /**
     * WORKOUTS DELETED ON THIS PHONE THAT THE SERVER HAS NOT DELETED YET.
     *
     * The pull merges and never wipes, so a session deleted only locally is
     * simply pulled back down on the next launch. The id waits here until the
     * server confirms its DELETE, and the pull skips anything still in here.
     *
     * commit(), not apply(): this is the one write in the file whose loss is
     * visible, as a deleted workout coming back from the dead.
     */
    fun pendingDeletes(context: Context): Set<String> =
        store(context).getStringSet(KEY_PENDING_DELETES, emptySet())?.toSet() ?: emptySet()

    private val deletesLock = SynchronizedObject()

    fun addPendingDelete(context: Context, id: String) = synchronized(deletesLock) {
        val next = pendingDeletes(context) + id
        store(context).edit().putStringSet(KEY_PENDING_DELETES, next).commit()
        Unit
    }

    fun removePendingDelete(context: Context, id: String) = synchronized(deletesLock) {
        val next = pendingDeletes(context) - id
        store(context).edit().putStringSet(KEY_PENDING_DELETES, next).commit()
        Unit
    }

    /**
     * lastSyncAt only moves on a SUCCESS, and lastError always describes the
     * MOST RECENT attempt. That pairing is the honest one: the screen can say
     * "last synced on Tuesday" and "today's attempt failed because the phone is
     * offline" at the same time, which is the actual state. Stamping lastSyncAt
     * on a failure would claim a sync that never happened.
     */
    fun record(context: Context, pulled: Int, pushed: Int, error: String?) {
        val edit = store(context).edit()
        if (error == null) {
            edit.putLong(KEY_LAST_SYNC_AT, System.currentTimeMillis())
                .putInt(KEY_LAST_PULLED, pulled)
                .putInt(KEY_LAST_PUSHED, pushed)
                .remove(KEY_LAST_ERROR)
        } else {
            edit.putString(KEY_LAST_ERROR, error)
        }
        edit.apply()
    }

    fun state(context: Context): SyncState {
        val p = store(context)
        val url = p.getString(KEY_BASE_URL, "").orEmpty()
        val key = p.getString(KEY_ANON_KEY, "").orEmpty()
        return SyncState(
            baseUrl = url,
            anonKey = key,
            configured = url.isNotEmpty() && key.isNotEmpty(),
            encrypted = encryptedRef,
            lastSyncAt = p.getLong(KEY_LAST_SYNC_AT, 0L),
            lastPulled = p.getInt(KEY_LAST_PULLED, 0),
            lastPushed = p.getInt(KEY_LAST_PUSHED, 0),
            lastError = p.getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() },
        )
    }
}

/**
 * Everything the Sync section renders, read in one shot.
 *
 * anonKey is carried so the field can be pre-filled for an edit. Nothing logs
 * it and nothing puts it in a URL.
 */
data class SyncState(
    val baseUrl: String,
    val anonKey: String,
    val configured: Boolean,
    val encrypted: Boolean,
    /** Epoch ms of the last sync that actually worked. 0 = never. */
    val lastSyncAt: Long,
    val lastPulled: Int,
    val lastPushed: Int,
    /** The reason the LAST attempt failed, in words. Null means it worked. */
    val lastError: String?,
)
