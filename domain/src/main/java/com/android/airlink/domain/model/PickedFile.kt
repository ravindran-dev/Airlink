package com.android.airlink.domain.model

/** A file chosen for sending. [sizeBytes] is null if the app that provides it doesn't say. */
data class PickedFile(val name: String, val sizeBytes: Long?)
