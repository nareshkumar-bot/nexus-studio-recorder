package com.nexus.studiorecorder.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.nexus.studiorecorder.BuildConfig
import java.security.MessageDigest

object AppIntegrityGuard {
    private val expectedPkg = charArrayOf(
        'c','o','m','.','n','e','x','u','s','.','s','t','u','d','i','o','r','e','c','o','r','d','e','r'
    ).concatToString()

    private const val UPLOAD_SHA1 = "68FEB8451D60C4402ECC49F04737F56389D489C7"
    private const val PLAY_INSTALLER = "com.android.vending"

    fun isAppGenuine(context: Context): Boolean {
        if (BuildConfig.DEBUG) return true
        if (context.packageName != expectedPkg) return false
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggable || Debug.isDebuggerConnected()) return false
        if (hasTamperFramework()) return false

        val installer = getInstaller(context)
        val certSha1 = getSigningSha1(context)
        return installer == PLAY_INSTALLER || certSha1.equals(UPLOAD_SHA1, ignoreCase = true)
    }

    private fun hasTamperFramework(): Boolean {
        val suspects = listOf(
            "de.robv.android.xposed.XposedBridge",
            "de.robv.android.xposed.XposedHelpers",
            "com.saurik.substrate.MS"
        )
        return suspects.any { cls ->
            try { Class.forName(cls); true } catch (_: Throwable) { false }
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstaller(context: Context): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        else context.packageManager.getInstallerPackageName(context.packageName)
    } catch (_: Exception) { null }

    @Suppress("DEPRECATION")
    private fun getSigningSha1(context: Context): String = try {
        val bytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = context.packageManager.getPackageInfo(
                context.packageName, PackageManager.GET_SIGNING_CERTIFICATES
            )
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            context.packageManager.getPackageInfo(
                context.packageName, PackageManager.GET_SIGNATURES
            ).signatures?.firstOrNull()?.toByteArray()
        }
        if (bytes == null) "" else MessageDigest.getInstance("SHA-1")
            .digest(bytes).joinToString("") { "%02X".format(it) }
    } catch (_: Exception) { "" }
}
