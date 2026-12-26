package com.android.airlink.core.bluetooth

/** Encodes as much of [text] as fits in [maxBytes] without splitting a character. */
internal fun truncateUtf8(text: String, maxBytes: Int): ByteArray {
    val bytes = text.toByteArray(Charsets.UTF_8)
    if (bytes.size <= maxBytes) return bytes
    var end = maxBytes
    // Bytes 10xxxxxx continue a character; step back to where one starts.
    while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
    return bytes.copyOf(end)
}
