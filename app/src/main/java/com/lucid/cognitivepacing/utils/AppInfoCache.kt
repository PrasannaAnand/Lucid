package com.lucid.cognitivepacing.utils

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import com.lucid.cognitivepacing.config.FeatureFlags
import java.util.concurrent.ConcurrentHashMap

data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val bitmap: Bitmap? = null
)

/**
 * High-performance thread-safe cache for application names and icons.
 * Prevents UI stutter caused by repetitive PackageManager IPC calls during Compose recompositions.
 */
object AppInfoCache {
    private val cache = ConcurrentHashMap<String, AppInfo>()

    fun getAppInfo(context: Context, packageName: String): AppInfo {
        if (packageName.isBlank()) {
            return AppInfo(packageName, "System / Inactive", null, null)
        }

        if (!FeatureFlags.ENABLE_APP_INFO_CACHE) {
            return resolveAppInfo(context, packageName)
        }

        return cache.getOrPut(packageName) {
            resolveAppInfo(context, packageName)
        }
    }

    fun formatPackageName(pkg: String): String {
        if (pkg.isBlank()) return "Unknown"
        val parts = pkg.split('.')
        val meaningfulPart = when {
            parts.size >= 3 && (parts.last() == "android" || parts.last() == "app" || parts.last() == "mobile" || parts.last() == "base") -> parts[parts.size - 2]
            parts.isNotEmpty() -> parts.last()
            else -> pkg
        }
        return meaningfulPart.replaceFirstChar { it.uppercase() }
    }

    private fun resolveAppInfo(context: Context, pkg: String): AppInfo {
        val pm = context.packageManager
        var appName = ""
        var icon: Drawable? = null

        try {
            val appInfo = pm.getApplicationInfo(pkg, 0)
            appName = pm.getApplicationLabel(appInfo).toString()
            icon = pm.getApplicationIcon(appInfo)
        } catch (_: PackageManager.NameNotFoundException) {
            // Package not found or uninstalled
        } catch (_: Exception) {
            // General exception safety
        }

        if (icon == null) {
            try {
                icon = pm.getApplicationIcon(pkg)
            } catch (_: Exception) {
                // Fallback icon unavailable
            }
        }

        val resolvedName = if (appName.isBlank() || appName == pkg || appName.lowercase() == "android") {
            formatPackageName(pkg)
        } else {
            appName
        }

        val bitmap = try {
            icon?.toBitmap(width = 48, height = 48)
        } catch (_: Exception) {
            null
        }

        return AppInfo(
            packageName = pkg,
            appName = resolvedName,
            icon = icon,
            bitmap = bitmap
        )
    }

    fun clearCache() {
        cache.clear()
    }
}
