package com.android.airlink.core.bluetooth

import java.security.MessageDigest
import java.util.UUID

/**
 * What a phone briefly advertises after feeling a bump, so that the sender can tell which phone it
 * touched. It has its own service UUID, which versions without this feature don't scan for.
 */
internal data class BumpBeacon(val phoneKey: String, val sequence: Byte) {

    /** Small enough to fit in one advertising packet next to the 128-bit service UUID. */
    fun toBytes(): ByteArray = phoneKey.chunked(2).map { it.toInt(16).toByte() }.toByteArray() + sequence

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("8f3d0005-cafe-4b35-86f1-ec46ffb088b9")
        /** Reserved by the Bluetooth SIG for use without a company ID. */
        const val MANUFACTURER_ID = 0xFFFF
        private const val KEY_BYTES = 5

        /** Advertised packets have no room for the whole device ID. */
        fun keyFor(deviceId: String): String =
            MessageDigest.getInstance("SHA-256").digest(deviceId.toByteArray())
                .take(KEY_BYTES).joinToString("") { "%02x".format(it) }

        fun parse(bytes: ByteArray?): BumpBeacon? {
            if (bytes == null || bytes.size != KEY_BYTES + 1) return null
            return BumpBeacon(bytes.take(KEY_BYTES).joinToString("") { "%02x".format(it) }, bytes.last())
        }
    }
}
