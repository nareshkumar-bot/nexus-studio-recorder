package com.nexus.studiorecorder.security

import android.content.Context

object AppIntegrityGuard {
    private const val EXPECTED_PKG = "com.nexus.studiorecorder"
    fun isAppGenuine(context: Context): Boolean = context.packageName == EXPECTED_PKG
}
