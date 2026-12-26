package com.android.airlink.domain.model

data class AppUpdate(
    val versionName: String,
    val notes: String,
    val sizeBytes: Long
)

sealed interface UpdateState {
    /** No check has finished since the app started. */
    data object Unknown : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateState
    data class Ready(val update: AppUpdate, val apkPath: String) : UpdateState
    data class Failed(val update: AppUpdate, val message: String) : UpdateState
}
