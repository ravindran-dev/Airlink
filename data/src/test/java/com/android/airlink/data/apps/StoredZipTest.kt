package com.android.airlink.data.apps

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.random.Random

class StoredZipTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val contents = linkedMapOf(
        "base.apk" to Random(1).nextBytes(700_001),
        "split_config.arm64_v8a.apk" to Random(2).nextBytes(33),
        "split_größe.apk" to ByteArray(0)
    )

    private fun zip() = StoredZip(contents.map { (name, bytes) -> name to folder.newFile(name).apply { writeBytes(bytes) } })

    @Test
    fun sizeIsKnownBeforehand() {
        val zip = zip()
        assertEquals(zip.size, zip.open().use { it.readBytes().size.toLong() })
    }

    @Test
    fun canBeReadAsAStream() {
        val read = linkedMapOf<String, ByteArray>()
        ZipInputStream(zip().open()).use { zip ->
            generateSequence { zip.nextEntry }.forEach { read[it.name] = zip.readBytes() }
        }
        assertEquals(contents.keys.toList(), read.keys.toList())
        contents.forEach { (name, bytes) -> assertArrayEquals(name, bytes, read[name]) }
    }

    @Test
    fun canBeReadAsAFile() {
        val file = folder.newFile("app.apks").apply { outputStream().use { zip().open().copyTo(it) } }
        ZipFile(file).use { zip ->
            assertEquals(contents.size, zip.size())
            contents.forEach { (name, bytes) ->
                assertArrayEquals(name, bytes, zip.getInputStream(zip.getEntry(name)).readBytes())
            }
        }
    }
}
