package com.android.airlink.domain.model

/** Which phone was touched, as far as this phone can tell. */
sealed interface TouchMatch {
    data class Found(val device: Device) : TouchMatch
    /** Too close to call, closest first. */
    data class Unsure(val devices: List<Device>) : TouchMatch
    data object NoneClose : TouchMatch

    companion object {
        /** Signal of a phone held against this one. */
        const val CONTACT_DBM = -50
        /** Two signals nearer to each other than this say nothing about which phone is closer. */
        private const val CLEAR_LEAD_DB = 10
        private const val MAX_CHOICES = 4

        /**
         * [devices] carry their signal around the moment of the touch. [touchedIds] are the phones
         * that said they were touched at that moment. Sending to the wrong phone is worse than
         * asking, so anything short of a clear answer is [Unsure].
         */
        fun of(devices: List<Device>, touchedIds: Set<String>): TouchMatch {
            val byStrength = devices.filter { it.rssi != null }.sortedByDescending { it.rssi }
            val strongest = byStrength.firstOrNull()?.rssi ?: return NoneClose
            val touched = byStrength.filter { it.id in touchedIds && it.rssi!! >= Proximity.NEARBY_DBM }
            val rivals = byStrength.filter { strongest - it.rssi!! < CLEAR_LEAD_DB }

            touched.singleOrNull()?.let { if (it in rivals) return Found(it) }
            if (touched.isEmpty()) {
                if (strongest < CONTACT_DBM) return NoneClose
                if (rivals.size == 1) return Found(rivals.first())
            }
            return Unsure(byStrength.filter { it in touched || it in rivals }.take(MAX_CHOICES))
        }
    }
}
