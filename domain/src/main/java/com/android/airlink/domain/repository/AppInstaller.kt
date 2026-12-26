package com.android.airlink.domain.repository

interface AppInstaller {
    /** Installs received apps one after another. Android asks the user about each one. */
    fun install(uris: List<String>)
}
