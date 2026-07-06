package com.android.airlink.core.logging

import timber.log.Timber

object AirLinkLogger {
    fun init(isDebug: Boolean) {
        if (isDebug) {
            Timber.plant(Timber.DebugTree())
        }
    }

    fun d(tag: String, message: String, vararg args: Any?) {
        Timber.tag(tag).d(message, *args)
    }

    fun i(tag: String, message: String, vararg args: Any?) {
        Timber.tag(tag).i(message, *args)
    }

    fun w(tag: String, message: String, vararg args: Any?) {
        Timber.tag(tag).w(message, *args)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null, vararg args: Any?) {
        if (throwable != null) {
            Timber.tag(tag).e(throwable, message, *args)
        } else {
            Timber.tag(tag).e(message, *args)
        }
    }

    fun e(throwable: Throwable, message: String, vararg args: Any?) {
        Timber.e(throwable, message, *args)
    }

    fun e(tag: String, throwable: Throwable, message: String, vararg args: Any?) {
        Timber.tag(tag).e(throwable, message, *args)
    }
}
