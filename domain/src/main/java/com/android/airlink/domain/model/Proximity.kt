package com.android.airlink.domain.model

/** Roughly how far away a phone is. Bluetooth signal strength is too noisy for anything finer. */
enum class Proximity {
    VERY_CLOSE, NEARBY, FURTHER_AWAY;

    companion object {
        const val VERY_CLOSE_DBM = -55
        const val NEARBY_DBM = -70
        private const val MARGIN_DB = 5

        /**
         * A phone keeps its [previous] value until the signal is clearly past the limit, so phones
         * near a limit don't jump back and forth.
         */
        fun of(rssi: Int?, previous: Proximity? = null): Proximity {
            if (rssi == null) return previous ?: FURTHER_AWAY
            val next = fromSignal(rssi)
            if (previous == null || next == previous) return next
            val steadied = if (next < previous) fromSignal(rssi - MARGIN_DB) else fromSignal(rssi + MARGIN_DB)
            return if (steadied == previous) previous else next
        }

        private fun fromSignal(rssi: Int) = when {
            rssi >= VERY_CLOSE_DBM -> VERY_CLOSE
            rssi >= NEARBY_DBM -> NEARBY
            else -> FURTHER_AWAY
        }
    }
}
