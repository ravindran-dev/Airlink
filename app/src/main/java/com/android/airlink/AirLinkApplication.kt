package com.android.airlink

import android.app.Application
import com.android.airlink.core.logging.AirLinkLogger
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AirLinkApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val isDebug = try {
            val clazz = Class.forName("com.android.airlink.BuildConfig")
            clazz.getField("DEBUG").get(null) as Boolean
        } catch (e: Exception) {
            true
        }
        AirLinkLogger.init(isDebug)
    }
}
