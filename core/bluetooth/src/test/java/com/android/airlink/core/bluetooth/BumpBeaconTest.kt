package com.android.airlink.core.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BumpBeaconTest {

    @Test
    fun survivesTheTrip() {
        for (sequence in listOf<Byte>(0, 1, 127, -128, -1)) {
            val beacon = BumpBeacon(BumpBeacon.keyFor("phone-1"), sequence)
            assertEquals(beacon, BumpBeacon.parse(beacon.toBytes()))
        }
    }

    @Test
    fun fitsInOnePacket() {
        // 31 bytes, less flags (3), the service UUID (18) and the manufacturer data header (4).
        assertTrue(BumpBeacon(BumpBeacon.keyFor("phone-1"), 1).toBytes().size <= 31 - 3 - 18 - 4)
    }

    @Test
    fun phonesHaveDifferentKeys() = assertNotEquals(BumpBeacon.keyFor("phone-1"), BumpBeacon.keyFor("phone-2"))

    @Test
    fun ignoresOtherData() {
        assertNull(BumpBeacon.parse(null))
        assertNull(BumpBeacon.parse(ByteArray(0)))
        assertNull(BumpBeacon.parse(ByteArray(7)))
    }
}
