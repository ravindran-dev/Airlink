package com.android.airlink.core.bluetooth

import com.android.airlink.core.bluetooth.model.DiscoveredBluetoothDevice
import com.android.airlink.core.bluetooth.model.latestPerDevice
import org.junit.Assert.assertEquals
import org.junit.Test

class BluetoothHelpersTest {

    @Test
    fun truncationNeverSplitsACharacter() {
        assertEquals("Pixel 9", String(truncateUtf8("Pixel 9", 10)))
        assertEquals("Maya's Pix", String(truncateUtf8("Maya's Pixel", 10)))
        assertEquals("ரவி ", String(truncateUtf8("ரவி போன்", 10))) // 3 bytes each
        assertEquals("ab", String(truncateUtf8("ab😀", 5)))
    }

    @Test
    fun phoneWithTwoAddressesIsListedOnce() {
        val old = device("maya", "AA", rssi = -40, lastSeen = 1)
        val new = device("maya", "BB", rssi = -60, lastSeen = 2)
        val other = device("arjun", "CC", rssi = -50, lastSeen = 1)
        assertEquals(listOf(other, new), latestPerDevice(listOf(old, new, other)))
    }

    private fun device(id: String, address: String, rssi: Int, lastSeen: Long) =
        DiscoveredBluetoothDevice(id, id, "", "", "", 1, address, rssi, lastSeen)
}
