package com.nexus.studiorecorder.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Debug
import com.nexus.studiorecorder.BuildConfig

object AppIntegrityGuard {
    private val expectedPkg = charArrayOf(
        'c','o','m','.','n','e','x','u','s','.','s','t','u','d','i','o','r','e','c','o','r','d','e','r'
    ).concatToString()

    fun isAppGenuine(context: Context): Boolean {
        if (BuildConfig.DEBUG) return true
        if (context.packageName != expectedPkg) return false
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggable || Debug.isDebuggerConnected()) return false
        return !hasTamperFramework()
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
}
