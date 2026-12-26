package com.android.airlink.feature.history

import com.android.airlink.domain.model.TransferDirection
import com.android.airlink.domain.model.TransferRecord
import com.android.airlink.domain.model.TransferStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

class GroupByDateTest {

    @Test
    fun yesterdayWorksAcrossNewYear() {
        val now = GregorianCalendar(2027, Calendar.JANUARY, 1, 9, 0)
        val records = listOf(
            record("older", GregorianCalendar(2026, Calendar.JANUARY, 1, 12, 0)),
            record("yesterday", GregorianCalendar(2026, Calendar.DECEMBER, 31, 23, 0)),
            record("today", GregorianCalendar(2027, Calendar.JANUARY, 1, 8, 0))
        )
        val groups = groupByDate(records, now) { "Older" }.map { (header, items) -> header to items.map { it.id } }
        assertEquals(
            listOf("Today" to listOf("today"), "Yesterday" to listOf("yesterday"), "Older" to listOf("older")),
            groups
        )
    }

    private fun record(id: String, time: Calendar) = TransferRecord(
        id, "a.txt", 1, TransferDirection.SEND, TransferStatus.SUCCESS, "d", "Maya", time.timeInMillis, 0, 0.0, ""
    )
}
