package com.lucid.cognitivepacing.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import com.lucid.cognitivepacing.config.FeatureFlags

/**
 * Filter utility for UI displays.
 * Filters system UI, launchers, screenshot tools, keyboards, and Lucid from UI displays only.
 * Stored raw telemetry records remain untouched.
 */
object UiIgnoreList {
    @Volatile
    private var cachedDefaultLauncherPackage: String? = null
    @Volatile
    private var defaultLauncherResolvedAt: Long = -60_000L

    private val ALWAYS_IGNORED_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.sec.android.app.launcher",
        "com.mi.android.globallauncher",
        "com.miui.home",
        "com.oppo.launcher",
        "com.vivo.launcher",
        "com.oneplus.launcher"
    )

    fun isIgnoredForUi(context: Context, packageName: String): Boolean {
        if (!FeatureFlags.ENABLE_UI_IGNORE_FILTERING) {
            return false
        }

        if (packageName.isBlank() || packageName == "Initializing..." || packageName == "Detecting...") {
            return true
        }

        if (packageName in ALWAYS_IGNORED_PACKAGES || packageName == context.packageName) {
            return true
        }

        if (packageName == getDefaultLauncherPackage(context) || isScreenshotUtility(context, packageName)) {
            return true
        }

        val defaultIme = getDefaultImePackage(context)
        if (defaultIme != null && packageName == defaultIme) {
            return true
        }

        return false
    }

    fun getCleanActiveAppName(context: Context, rawPackageName: String): String {
        if (isIgnoredForUi(context, rawPackageName)) {
            return "No monitored app active"
        }
        val appInfo = AppInfoCache.getAppInfo(context, rawPackageName)
        return appInfo.appName
    }

    private fun getDefaultLauncherPackage(context: Context): String? {
        val now = SystemClock.elapsedRealtime()
        if (now - defaultLauncherResolvedAt < 60_000L) {
            return cachedDefaultLauncherPackage
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolvedPackage = context.packageManager.resolveActivity(
            homeIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        cachedDefaultLauncherPackage = resolvedPackage
        defaultLauncherResolvedAt = now
        return resolvedPackage
    }

    private fun isScreenshotUtility(context: Context, packageName: String): Boolean {
        val normalizedPackage = packageName.lowercase()
        if (listOf("screenshot", "screen_shot", "screen-shot", "screencapture", "screen_capture")
                .any(normalizedPackage::contains)
        ) {
            return true
        }
        val label = AppInfoCache.getAppInfo(context, packageName).appName.lowercase()
        return listOf("screenshot", "screen capture", "screen-capture", "screen_capture")
            .any(label::contains)
    }

    private fun getDefaultImePackage(context: Context): String? {
        return try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')
        } catch (_: Exception) {
            null
        }
    }
}
