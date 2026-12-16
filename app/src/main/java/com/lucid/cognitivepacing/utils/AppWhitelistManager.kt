package com.lucid.cognitivepacing.utils

import android.content.Context

/**
 * Manages user-defined custom application whitelist.
 * Apps in this whitelist are bypassed during heuristic evaluation and overlay triggers.
 */
object AppWhitelistManager {
    private const val PREFS_NAME = "lucid_whitelist_prefs"
    private const val KEY_WHITELIST = "key_whitelisted_packages"

    fun getWhitelistedApps(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_WHITELIST, emptySet()) ?: emptySet()
    }

    fun isWhitelisted(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return getWhitelistedApps(context).contains(packageName)
    }

    fun setWhitelisted(context: Context, packageName: String, isWhitelisted: Boolean) {
        val current = getWhitelistedApps(context).toMutableSet()
        if (isWhitelisted) {
            current.add(packageName)
        } else {
            current.remove(packageName)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_WHITELIST, current)
            .apply()
    }

    fun clearWhitelist(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_WHITELIST)
            .apply()
    }
}
