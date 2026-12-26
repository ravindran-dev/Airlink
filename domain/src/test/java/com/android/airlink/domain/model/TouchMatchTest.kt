package com.android.airlink.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TouchMatchTest {

    private fun phone(id: String, rssi: Int?) = Device(id, id, "", "", "", 1, rssi = rssi)

    private fun match(vararg phones: Device, touched: Set<String> = emptySet()) = TouchMatch.of(phones.toList(), touched)

    private val a = phone("a", -42)
    private val b = phone("b", -45)
    private val far = phone("far", -68)

    @Test
    fun onePhoneAgainstThisOne() = assertEquals(TouchMatch.Found(a), match(a))

    @Test
    fun aClearlyCloserPhoneWins() = assertEquals(TouchMatch.Found(a), match(far, a))

    @Test
    fun asksWhenTwoAreEquallyClose() = assertEquals(TouchMatch.Unsure(listOf(a, b)), match(b, a, far))

    @Test
    fun thePhoneThatFeltTheTouchWinsOverASlightlyStrongerOne() =
        assertEquals(TouchMatch.Found(b), match(a, b, far, touched = setOf("b")))

    @Test
    fun asksWhenTwoFeltATouch() =
        assertEquals(TouchMatch.Unsure(listOf(a, b)), match(a, b, touched = setOf("a", "b")))

    @Test
    fun aKnockFurtherAwayDoesNotBeatThePhoneHeldHere() =
        assertEquals(TouchMatch.Unsure(listOf(a, far)), match(a, far, touched = setOf("far")))

    @Test
    fun aReportedTouchNeedsLessSignal() {
        val weak = phone("weak", -60)
        assertEquals(TouchMatch.NoneClose, match(weak))
        assertEquals(TouchMatch.Found(weak), match(weak, touched = setOf("weak")))
    }

    @Test
    fun ignoresAKnockAcrossTheRoom() =
        assertEquals(TouchMatch.NoneClose, match(phone("x", -85), touched = setOf("x")))

    @Test
    fun noPhones() {
        assertEquals(TouchMatch.NoneClose, match())
        assertEquals(TouchMatch.NoneClose, match(phone("a", null), touched = setOf("a")))
    }

    @Test
    fun offersAtMostFour() {
        val many = (1..6).map { phone("$it", -40 - it) }
        assertEquals(TouchMatch.Unsure(many.take(4)), TouchMatch.of(many, emptySet()))
    }
}
