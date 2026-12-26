package com.android.airlink.domain

import com.android.airlink.domain.format.formatDuration
import com.android.airlink.domain.format.formatSize
import com.android.airlink.domain.format.formatTimeLeft
import com.android.airlink.domain.format.summarizeNames
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FormatTest {

    @Test
    fun sizes() {
        val mb = 1024L * 1024
        val expected = mapOf(
            0L to "0 B", 1023L to "1023 B", 860 * 1024L to "860 KB", 1024 * 1024L - 1 to "1 MB",
            4 * mb + mb / 5 to "4.2 MB", 18 * mb to "18 MB", 212 * mb + mb / 3 to "212 MB",
            1024 * mb * 13 / 10 to "1.3 GB", 5000L * 1024 * mb to "4.9 TB"
        )
        expected.forEach { (bytes, text) -> assertEquals(text, formatSize(bytes, Locale.US)) }
    }

    @Test
    fun timeLeft() {
        assertEquals("A few seconds left", formatTimeLeft(0))
        assertEquals("About 20 seconds left", formatTimeLeft(18))
        assertEquals("About a minute left", formatTimeLeft(60))
        assertEquals("About 2 minutes left", formatTimeLeft(120))
        assertEquals("About an hour left", formatTimeLeft(3_600))
        assertEquals("About 3 hours left", formatTimeLeft(3 * 3_600))
    }

    @Test
    fun durations() {
        assertEquals("1 second", formatDuration(3))
        assertEquals("36 seconds", formatDuration(36_200))
        assertEquals("2 min 5 s", formatDuration(125_000))
    }

    @Test
    fun names() {
        assertEquals("a", summarizeNames(listOf("a")))
        assertEquals("a and b", summarizeNames(listOf("a", "b")))
        assertEquals("a and 2 more", summarizeNames(listOf("a", "b", "c")))
    }
}
