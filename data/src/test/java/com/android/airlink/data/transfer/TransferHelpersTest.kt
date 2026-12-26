package com.android.airlink.data.transfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TransferHelpersTest {

    @get:Rule val folder = TemporaryFolder()

    @Test
    fun senderCannotEscapeTheDownloadsFolder() {
        assertEquals("passwd", safeFileName("../../etc/passwd"))
        assertEquals("evil.exe", safeFileName("C:\\Windows\\evil.exe"))
        assertEquals("file", safeFileName(".."))
        assertEquals("file", safeFileName(""))
        assertEquals("a_b.txt", safeFileName("a:b.txt"))
    }

    @Test
    fun longNamesKeepTheirExtension() {
        val name = safeFileName("x".repeat(300) + ".pdf")
        assertEquals(80, name.length)
        assertTrue(name.endsWith(".pdf"))
    }

    @Test
    fun existingFilesAreNotOverwritten() {
        folder.newFile("a.txt")
        folder.newFile("a (1).txt")
        assertEquals("a (2).txt", uniqueFile(folder.root, "a.txt").name)
        assertEquals("b", uniqueFile(folder.root, "b").name)
    }

    @Test
    fun progressIsPacedButAlwaysReportsTheEnd() {
        var time = 1_000L
        val progress = TransferProgress(totalBytes = 300, now = { time })
        assertTrue(progress.add(100))
        time += 10
        assertFalse(progress.add(100))
        assertTrue(progress.add(100))
        assertEquals(300, progress.bytes)
    }
}
