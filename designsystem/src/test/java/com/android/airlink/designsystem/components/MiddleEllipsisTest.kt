package com.android.airlink.designsystem.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MiddleEllipsisTest {

    @Test
    fun keepsBothEnds() {
        assertEquals("short.txt", middleEllipsis("short.txt") { it.length <= 20 })
        assertEquals("Semeste…e.docx", middleEllipsis("Semester-5_Machine-guide.docx") { it.length <= 14 }.also { assertEquals(14, it.length) })
    }

    @Test
    fun neverCutsAnEmojiInHalf() {
        val name = "😀".repeat(20)
        for (limit in 1..40) {
            val short = middleEllipsis(name) { it.length <= limit }
            val halves = short.indices.filter { i ->
                (short[i].isHighSurrogate() && short.getOrNull(i + 1)?.isLowSurrogate() != true) ||
                    (short[i].isLowSurrogate() && short.getOrNull(i - 1)?.isHighSurrogate() != true)
            }
            assertFalse("limit $limit: $short", halves.isNotEmpty())
        }
    }
}
