package com.android.airlink

import androidx.lifecycle.ViewModel
import com.android.airlink.domain.model.Device

/**
 * The phone and files chosen for the next transfer. Kept in a ViewModel so the choice survives a
 * rotation while the system file picker is open.
 */
class SendSelectionViewModel : ViewModel() {
    var device: Device? = null
    var uris: List<String> = emptyList()

    fun clear() {
        device = null
        uris = emptyList()
    }
}
