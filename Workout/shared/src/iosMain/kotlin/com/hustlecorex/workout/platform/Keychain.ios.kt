@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.hustlecorex.workout.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreate
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFAllocatorDefault
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessGroup
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlock
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

/**
 * THE KEYCHAIN, for the two kinds of secret the app holds:
 *   - its own (the Supabase project URL and anon key, the Body app token), under
 *     service com.hustlecorex.workout in the app's default access group;
 *   - Tick's device token, which the Tick app writes into the group both apps share,
 *     `<TeamID>.com.mikolas.tick.shared`, service com.mikolas.tick, account token.
 *     Read only, never written from here.
 *
 * The CoreFoundation dictionary plumbing is the pattern multiplatform-settings'
 * KeychainSettings uses: CFDictionaryCreate over retained values, released after.
 */
private const val OWN_SERVICE = "com.hustlecorex.workout"
private const val TICK_SERVICE = "com.mikolas.tick"
private const val TICK_GROUP = "com.mikolas.tick.shared"

/** "ABCDE12345." from Info.plist (AppIdentifierPrefix = $(AppIdentifierPrefix)); null on an unsigned build. */
private fun teamPrefix(): String? =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("AppIdentifierPrefix") as? String)
        ?.takeIf { it.isNotEmpty() && !it.startsWith("$") }

internal actual fun secureRead(key: String): String? = keychainRead(OWN_SERVICE, key, group = null)

internal actual fun secureWrite(key: String, value: String?): Boolean = keychainWrite(OWN_SERVICE, key, value)

/** An Info.plist value CI wrote (Workout/postgen.sh). An unfilled "$(...)" counts as none. */
actual fun buildDefault(key: String): String? =
    (NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String)
        ?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$") }

actual fun tickDeviceToken(): String? {
    val prefix = teamPrefix()
    // With the team prefix the query names the shared group exactly. Without it (a
    // build that lost the Info.plist key) the query searches every group this app
    // is entitled to, which includes the shared one.
    return keychainRead(TICK_SERVICE, "token", group = prefix?.let { it + TICK_GROUP })
        ?.trim()?.takeIf { it.isNotEmpty() }
}

private fun keychainRead(service: String, account: String, group: String?): String? = memScoped {
    val cfService = CFBridgingRetain(service)
    val cfAccount = CFBridgingRetain(account)
    val cfGroup = group?.let { CFBridgingRetain(it) }
    try {
        val items = mutableListOf<Pair<CFStringRef?, CFTypeRef?>>(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to cfService,
            kSecAttrAccount to cfAccount,
            kSecReturnData to kCFBooleanTrue,
            kSecMatchLimit to kSecMatchLimitOne,
        )
        if (cfGroup != null) items.add(kSecAttrAccessGroup to cfGroup)
        val query = cfDictionaryOf(items)
        val result = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(query, result.ptr)
        CFBridgingRelease(query)
        if (status != errSecSuccess) return@memScoped null
        val data = CFBridgingRelease(result.value) as? NSData ?: return@memScoped null
        data.toByteArray().decodeToString()
    } finally {
        CFBridgingRelease(cfService)
        CFBridgingRelease(cfAccount)
        cfGroup?.let { CFBridgingRelease(it) }
    }
}

private fun keychainWrite(service: String, account: String, value: String?): Boolean = memScoped {
    val cfService = CFBridgingRetain(service)
    val cfAccount = CFBridgingRetain(account)
    val cfData = value?.let { CFBridgingRetain(it.encodeToByteArray().toNSData()) }
    try {
        val match = listOf<Pair<CFStringRef?, CFTypeRef?>>(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to cfService,
            kSecAttrAccount to cfAccount,
        )
        if (cfData == null) {
            val query = cfDictionaryOf(match)
            val status = SecItemDelete(query)
            CFBridgingRelease(query)
            return@memScoped status == errSecSuccess || status == errSecItemNotFound
        }
        // AfterFirstUnlock, like Tick: a sync started from the background while the
        // phone is locked can still read the key.
        val attrs = listOf<Pair<CFStringRef?, CFTypeRef?>>(
            kSecValueData to cfData,
            kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlock,
        )
        val query = cfDictionaryOf(match)
        val update = cfDictionaryOf(attrs)
        var status = SecItemUpdate(query, update)
        CFBridgingRelease(query)
        CFBridgingRelease(update)
        if (status == errSecItemNotFound) {
            val add = cfDictionaryOf(match + attrs)
            status = SecItemAdd(add, null)
            CFBridgingRelease(add)
        }
        status == errSecSuccess
    } finally {
        CFBridgingRelease(cfService)
        CFBridgingRelease(cfAccount)
        cfData?.let { CFBridgingRelease(it) }
    }
}

/** A +1 CFDictionary over the pairs. The caller releases it with CFBridgingRelease. */
private fun MemScope.cfDictionaryOf(items: List<Pair<CFStringRef?, CFTypeRef?>>): CFDictionaryRef? {
    val keys = allocArrayOf(*items.map { it.first }.toTypedArray())
    val values = allocArrayOf(*items.map { it.second }.toTypedArray())
    return CFDictionaryCreate(
        kCFAllocatorDefault,
        keys.reinterpret(),
        values.reinterpret(),
        items.size.convert(),
        null,
        null,
    )
}

internal fun NSData.toByteArray(): ByteArray {
    val n = length.toInt()
    if (n == 0) return ByteArray(0)
    val out = ByteArray(n)
    out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

internal fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
}
