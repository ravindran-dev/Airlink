package com.android.airlink.domain

import com.android.airlink.domain.model.Proximity
import com.android.airlink.domain.model.Proximity.FURTHER_AWAY
import com.android.airlink.domain.model.Proximity.NEARBY
import com.android.airlink.domain.model.Proximity.VERY_CLOSE
import org.junit.Assert.assertEquals
import org.junit.Test

class ProximityTest {

    @Test
    fun firstReadingDecides() {
        assertEquals(VERY_CLOSE, Proximity.of(-55))
        assertEquals(NEARBY, Proximity.of(-56))
        assertEquals(FURTHER_AWAY, Proximity.of(-71))
        assertEquals(FURTHER_AWAY, Proximity.of(null))
    }

    @Test
    fun smallChangesAroundALimitAreIgnored() {
        assertEquals(VERY_CLOSE, Proximity.of(-58, VERY_CLOSE))
        assertEquals(NEARBY, Proximity.of(-53, NEARBY))
        assertEquals(NEARBY, Proximity.of(null, NEARBY))
    }

    @Test
    fun clearChangesAreFollowed() {
        assertEquals(NEARBY, Proximity.of(-62, VERY_CLOSE))
        assertEquals(VERY_CLOSE, Proximity.of(-45, NEARBY))
        assertEquals(VERY_CLOSE, Proximity.of(-45, FURTHER_AWAY))
        assertEquals(FURTHER_AWAY, Proximity.of(-90, VERY_CLOSE))
    }
}
