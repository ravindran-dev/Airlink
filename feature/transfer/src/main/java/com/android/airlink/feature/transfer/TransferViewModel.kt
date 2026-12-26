package com.android.airlink.feature.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.PickedFile
import com.android.airlink.domain.model.Proximity
import com.android.airlink.domain.model.TouchMatch
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.repository.DiscoveryRepository
import com.android.airlink.domain.repository.ProfileRepository
import com.android.airlink.domain.repository.TransferRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/** Waiting for the phones to touch. */
data class BringTogether(
    /** Null until a phone is found, when no phone was chosen beforehand. */
    val target: Device?,
    val proximity: Proximity?,
    /** Other phones are around too, and none was chosen beforehand. */
    val isOneOfMany: Boolean = false,
    /** Phones to pick from when it isn't clear which one was touched. */
    val choices: List<Device> = emptyList(),
    /** The phones touched, or "Send now" was tapped, but no phone was close enough to pick. */
    val missed: Boolean = false
)

@HiltViewModel
class TransferViewModel @Inject constructor(
    private val transferRepository: TransferRepository,
    private val discoveryRepository: DiscoveryRepository,
    profileRepository: ProfileRepository
) : ViewModel() {

    private companion object {
        // How long to listen for the touched phone, which reports the bump over Bluetooth.
        const val REPORT_WAIT_MS = 800L
        // The other phone may feel the bump, or the movement just before it, first.
        const val REPORT_EARLY_MS = 700L
        const val MAX_CHOICES = 4
    }

    val myName: StateFlow<String> = profileRepository.getDeviceName()
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _files = MutableStateFlow<List<PickedFile>>(emptyList())
    val files: StateFlow<List<PickedFile>> = _files.asStateFlow()

    /** A small encoded picture of the first file. */
    private val _preview = MutableStateFlow<ByteArray?>(null)
    val preview: StateFlow<ByteArray?> = _preview.asStateFlow()

    /** Null once sending has started. */
    private val _bringTogether = MutableStateFlow<BringTogether?>(null)
    val bringTogether: StateFlow<BringTogether?> = _bringTogether.asStateFlow()

    private val _currentJob = MutableStateFlow<TransferJob?>(null)
    val currentJob: StateFlow<TransferJob?> = _currentJob.asStateFlow()

    /** True if the current transfer was started by touching the phones. */
    private val _touched = MutableStateFlow(false)
    val touched: StateFlow<Boolean> = _touched.asStateFlow()

    private var uris: List<String> = emptyList()
    private var chosen: Device? = null
    private var watcher: Job? = null
    private var nearby: List<Device> = emptyList()
    /** When each phone last said it was touched. */
    private val touchReports = mutableMapOf<String, Long>()
    /** Signal readings by phone, collected only just after a bump. */
    private var samples: MutableMap<String, MutableList<Int>>? = null
    private var sending: Job? = null

    /**
     * Waits for the phones to touch, then sends. Without a [device], whichever phone is touched
     * receives the files.
     */
    fun prepare(device: Device?, fileUris: List<String>) {
        // Called again after a rotation.
        if (uris.isNotEmpty()) return
        uris = fileUris
        chosen = device
        _bringTogether.value = BringTogether(device, device?.rssi?.let { Proximity.of(it) })
        viewModelScope.launch { _files.value = transferRepository.describeFiles(fileUris) }
        viewModelScope.launch { _preview.value = transferRepository.loadPreview(fileUris.first()) }

        discoveryRepository.startDiscovery()
        watcher = viewModelScope.launch {
            launch { discoveryRepository.observeNearbyDevices().collect(::onNearbyChanged) }
            launch { discoveryRepository.observeTouchedPhones().collect { touchReports[it] = now() } }
            discoveryRepository.observeBumps().collect { onTouch() }
        }
    }

    private fun onNearbyChanged(devices: List<Device>) {
        nearby = devices
        samples?.let { all -> devices.forEach { device -> device.rssi?.let { all.getOrPut(device.id) { mutableListOf() } += it } } }
        val chosenId = chosen?.id
        val found = if (chosenId != null) devices.firstOrNull { it.id == chosenId } else devices.maxByOrNull { it.rssi ?: Int.MIN_VALUE }
        _bringTogether.update { state ->
            when {
                state == null || state.choices.isNotEmpty() -> state
                // Keep showing a chosen phone that has briefly dropped out.
                found == null -> state.copy(target = chosen, proximity = if (chosen != null) state.proximity else null)
                else -> BringTogether(
                    target = found,
                    proximity = Proximity.of(found.rssi, state.proximity.takeIf { state.target?.id == found.id }),
                    isOneOfMany = chosenId == null && devices.size > 1,
                    missed = state.missed && (found.rssi ?: Int.MIN_VALUE) < TouchMatch.CONTACT_DBM
                )
            }
        }
    }

    private suspend fun onTouch() {
        val state = _bringTogether.value ?: return
        if (state.choices.isNotEmpty()) return
        val target = state.target
        if (chosen != null) {
            // With no reading yet, trust the touch rather than leaving the user stuck. Otherwise the
            // phone just needs to come closer, which the screen says anyway.
            val rssi = target?.rssi
            if (target != null && (rssi == null || rssi >= Proximity.VERY_CLOSE_DBM)) start(target, touched = true)
            return
        }

        val touchedAt = now()
        val signals = mutableMapOf<String, MutableList<Int>>()
        samples = signals
        delay(REPORT_WAIT_MS)
        samples = null
        // Averaged, because single readings jump around by more than phones differ.
        val devices = nearby.map { device -> device.copy(rssi = signals[device.id]?.average()?.roundToInt() ?: device.rssi) }
        val touchedIds = touchReports.filterValues { it >= touchedAt - REPORT_EARLY_MS }.keys
        // "Send now" or a choice may have been tapped meanwhile.
        val latest = _bringTogether.value?.takeIf { it.choices.isEmpty() } ?: return
        when (val match = TouchMatch.of(devices, touchedIds)) {
            is TouchMatch.Found -> start(match.device, touched = true)
            is TouchMatch.Unsure -> _bringTogether.value = latest.copy(choices = match.devices, missed = false)
            TouchMatch.NoneClose -> _bringTogether.value = latest.copy(missed = true)
        }
    }

    /** For when touching the phones isn't practical. */
    fun sendNow() {
        val state = _bringTogether.value ?: return
        val target = state.target
        when {
            target == null -> _bringTogether.value = state.copy(missed = true)
            state.isOneOfMany -> _bringTogether.value =
                state.copy(choices = nearby.sortedByDescending { it.rssi ?: Int.MIN_VALUE }.take(MAX_CHOICES), missed = false)
            else -> start(target, touched = false)
        }
    }

    /** Answers "Which phone?". */
    fun choose(device: Device) {
        // Its Bluetooth address may have changed since the question appeared.
        start(nearby.firstOrNull { it.id == device.id } ?: device, touched = false)
    }

    fun noneOfThese() {
        _bringTogether.update { it?.copy(choices = emptyList()) }
    }

    fun tryFindingAgain() {
        _bringTogether.update { it?.copy(missed = false) }
        discoveryRepository.refreshDiscovery()
    }

    /** Sends whatever hasn't arrived yet to the same phone. */
    fun sendRemaining() {
        val job = _currentJob.value?.takeIf { it.status.isFinished } ?: return
        uris = uris.drop(job.filesDone)
        _files.update { it.drop(job.filesDone) }
        start(job.device, touched = false)
    }

    private fun now() = System.nanoTime() / 1_000_000

    private fun start(device: Device, touched: Boolean) {
        watcher?.cancel()
        _touched.value = touched
        _currentJob.value = null
        _bringTogether.value = null
        sending?.cancel()
        sending = viewModelScope.launch {
            transferRepository.sendFiles(device, uris).collect { _currentJob.value = it }
        }
    }

    fun cancelTransfer() {
        _currentJob.value?.let { transferRepository.cancelTransfer(it.id) }
    }

    override fun onCleared() {
        // Leaving the screen stops the transfer; there is no way back to its progress.
        _currentJob.value?.takeIf { !it.status.isFinished }?.let { transferRepository.cancelTransfer(it.id) }
        super.onCleared()
    }
}
