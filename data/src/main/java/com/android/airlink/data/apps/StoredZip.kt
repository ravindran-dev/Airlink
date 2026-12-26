package com.android.airlink.data.apps

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections
import java.util.zip.CRC32

/**
 * An uncompressed zip of [files], made while it is read. Its exact size is known beforehand and no
 * copy is written to storage, which matters for large apps.
 */
internal class StoredZip(private val files: List<Pair<String, File>>) {

    val size: Long = files.sumOf { (name, file) ->
        LOCAL_HEADER + CENTRAL_HEADER + 2L * name.toByteArray().size + file.length()
    } + END_RECORD

    init {
        // Beyond this the format needs extensions that some readers lack.
        require(size <= 0xFFFFFFFFL) { "Too large for a zip file" }
    }

    fun open(): InputStream {
        val directory = mutableListOf<ByteArray>()
        var offset = 0L
        val parts = sequence {
            for ((name, file) in files) {
                val nameBytes = name.toByteArray()
                val length = file.length()
                val crc = file.crc32()
                val header = header(LOCAL_HEADER, 0x04034b50, nameBytes, crc, length)
                directory += header(CENTRAL_HEADER, 0x02014b50, nameBytes, crc, length, offset)
                offset += header.size + length
                yield(ByteArrayInputStream(header))
                yield(file.inputStream())
            }
            directory.forEach { yield(ByteArrayInputStream(it)) }
            val end = little(END_RECORD).putInt(0x06054b50).putInt(0)
                .putShort(files.size.toShort()).putShort(files.size.toShort())
                .putInt(directory.sumOf { it.size }).putInt(offset.toInt()).putShort(0)
            yield(ByteArrayInputStream(end.array()))
        }
        return SequenceInputStream(Collections.enumeration(LazyParts(parts)))
    }

    /** Lets each part be made only when the one before it has been read. */
    private class LazyParts(private val parts: Sequence<InputStream>) : AbstractCollection<InputStream>() {
        override val size get() = throw UnsupportedOperationException()
        override fun iterator() = parts.iterator()
    }

    private fun header(size: Int, signature: Int, name: ByteArray, crc: Long, length: Long, offset: Long? = null): ByteArray {
        val buffer = little(size + name.size).putInt(signature)
        if (offset != null) buffer.putShort(VERSION)
        buffer.putShort(VERSION).putShort(UTF8_NAMES).putShort(0) // stored
            .putShort(0).putShort(JANUARY_1980)
            .putInt(crc.toInt()).putInt(length.toInt()).putInt(length.toInt())
            .putShort(name.size.toShort()).putShort(0)
        // No comment, first disk, no attributes.
        if (offset != null) buffer.putShort(0).putShort(0).putShort(0).putInt(0).putInt(offset.toInt())
        return buffer.put(name).array()
    }

    private fun little(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

    private fun File.crc32(): Long = inputStream().use { input ->
        val crc = CRC32()
        val buffer = ByteArray(256 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            crc.update(buffer, 0, read)
        }
        crc.value
    }

    private companion object {
        const val LOCAL_HEADER = 30
        const val CENTRAL_HEADER = 46
        const val END_RECORD = 22
        const val VERSION: Short = 20
        const val UTF8_NAMES: Short = 0x0800
        const val JANUARY_1980: Short = 0x21
    }
}
