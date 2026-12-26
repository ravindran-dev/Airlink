package com.android.airlink

import android.app.Application
import android.content.pm.ApplicationInfo
import com.android.airlink.core.logging.AirLinkLogger
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AirLinkApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val isDebug = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        AirLinkLogger.init(isDebug)
    }
}
