package one.srz.finwatch.mobile.playback

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process

private const val PLAY_STORE = "com.android.vending"

// Preinstalled on most phones, but installed from Play on some.
private val KNOWN_CLIENTS = setOf(
    "com.google.android.projection.gearhead", // Android Auto
    "com.google.android.googlequicksearchbox", // Google Assistant / Gemini voice
)

/**
 * Who may browse the library, control playback and load artwork. Service and
 * provider have to be exported for Android Auto, but any other app on the
 * phone has no business reading the user's media library.
 */
object CallerPolicy {
    fun isAllowed(context: Context, packageName: String, uid: Int): Boolean {
        if (uid == Process.myUid() || uid == Process.SYSTEM_UID) return true
        val packageManager = context.packageManager
        // The package name is only the caller's claim, the uid is not.
        if (packageManager.getPackagesForUid(uid)?.contains(packageName) != true) return false
        val flags = try {
            packageManager.getApplicationInfo(packageName, 0).flags
        } catch (e: PackageManager.NameNotFoundException) {
            return false
        }
        if (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) return true
        return packageName in KNOWN_CLIENTS && installer(packageManager, packageName) == PLAY_STORE
    }

    private fun installer(packageManager: PackageManager, packageName: String): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            packageManager.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstallerPackageName(packageName)
        }
    } catch (e: PackageManager.NameNotFoundException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}
