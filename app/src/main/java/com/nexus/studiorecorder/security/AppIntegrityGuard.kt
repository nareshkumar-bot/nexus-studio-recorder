package com.nexus.studiorecorder.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.nexus.studiorecorder.BuildConfig
import java.security.MessageDigest

object AppIntegrityGuard {
    private const val EXPECTED_PKG = "com.nexus.studiorecorder"
    private const val RELEASE_SHA1 = "68FEB8451D60C4402ECC49F04737F56389D489C7"

    fun isAppGenuine(context: Context): Boolean {
        if (context.packageName != EXPECTED_PKG) return false
        if (BuildConfig.DEBUG) return true
        return try {
            val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val sha1 = sigs?.firstOrNull()?.let { sig ->
                MessageDigest.getInstance("SHA-1").digest(sig.toByteArray())
                    .joinToString("") { "%02X".format(it) }
            }
            sha1 == RELEASE_SHA1
        } catch (_: Exception) { false }
    }
}
