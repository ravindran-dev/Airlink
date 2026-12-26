package com.android.airlink.core.sockets.protocol

import kotlinx.serialization.Serializable

@Serializable
data class HelloPayload(
    val deviceId: String,
    val deviceName: String,
    val deviceModel: String,
    val publicKeyBase64: String,
    val appVersion: Int
)

@Serializable
data class HelloResponsePayload(
    val deviceId: String,
    val deviceName: String,
    val deviceModel: String,
    val publicKeyBase64: String,
    val accepted: Boolean
)

@Serializable
data class AuthPayload(
    val verificationCode: String
)

@Serializable
data class StartTransferPayload(
    val jobId: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    /** Small picture of the first file. Older versions neither send nor read it. */
    val previewBase64: String? = null
)

@Serializable
data class FileMetadataPayload(
    val jobId: String,
    val fileIndex: Int,
    val fileName: String,
    val fileSize: Long,
    val mimeType: String,
    val sha256Base64: String
)

@Serializable
data class AckPayload(
    val accepted: Boolean,
    val jobId: String,
    val fileIndex: Int = -1,
    val chunkIndex: Int = -1
)

@Serializable
data class CompletePayload(
    val jobId: String
)

@Serializable
data class CancelPayload(
    val jobId: String,
    val reason: String
)

@Serializable
data class ErrorPayload(
    val code: Int,
    val message: String
)

@Serializable
data class HeartbeatPayload(
    val timestamp: Long
)
