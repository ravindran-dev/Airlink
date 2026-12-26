package com.android.airlink.data.connection

import android.net.Network
import com.android.airlink.core.bluetooth.BleAdvertiser
import com.android.airlink.core.bluetooth.BleSignalClient
import com.android.airlink.core.logging.AirLinkLogger
import com.android.airlink.core.wifi.WifiDirectManager
import com.android.airlink.core.wifi.WifiStationConnector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates the AirDrop-style data channel on top of the existing BLE discovery link.
 *
 * Receiver role: whenever a sender writes a connect-request over BLE, this hosts an autonomous
 * Wi-Fi Direct group and publishes its credentials back over BLE.
 *
 * Sender role: [establishOutgoing] asks the peer (over BLE) to host a group, then joins that group
 * as a Wi-Fi station and returns a [Network] whose socket factory routes to the group owner.
 */
@Singleton
class NearbyConnectionCoordinator @Inject constructor(
    private val bleAdvertiser: BleAdvertiser,
    private val bleSignalClient: BleSignalClient,
    private val wifiDirectManager: WifiDirectManager,
    private val wifiStationConnector: WifiStationConnector
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    data class OutgoingConnection(val network: Network, val host: String, val port: Int)

    companion object {
        private const val TAG = "NearbyConnCoordinator"
        private const val PORT = 8888
        private const val GROUP_OWNER_HOST = "192.168.49.1"
        private const val GROUP_READY_TIMEOUT_MS = 20_000L
        // How long a hosted group waits for the sender to join before it is removed.
        private const val GROUP_IDLE_TIMEOUT_MS = 90_000L
    }

    private val incomingSessions = AtomicInteger(0)
    private var idleTimer: Job? = null

    init {
        // Receiver role: react to incoming connect-requests by hosting a group.
        scope.launch {
            bleAdvertiser.connectRequests.collect { request ->
                AirLinkLogger.i(TAG, "Hosting group for incoming sender ${request.senderName}")
                hostGroupAndPublish(request.nonce)
            }
        }
    }

    private suspend fun hostGroupAndPublish(nonce: String) {
        // Drop stale credentials so a sender's fallback read can't pick up an old group.
        bleAdvertiser.clearConnectionInfo()
        startIdleTimer()
        wifiDirectManager.createGroup()
        val ready = withTimeoutOrNull(GROUP_READY_TIMEOUT_MS) {
            wifiDirectManager.state
                .filter { !it.groupSsid.isNullOrEmpty() && !it.groupPassphrase.isNullOrEmpty() }
                .first()
        }
        if (ready == null) {
            AirLinkLogger.e(TAG, "Timed out waiting for Wi-Fi Direct group to form")
            return
        }
        bleAdvertiser.publishConnectionInfo(
            ssid = ready.groupSsid!!,
            passphrase = ready.groupPassphrase!!,
            host = GROUP_OWNER_HOST,
            port = PORT,
            nonce = nonce
        )
    }

    /**
     * Sender role: negotiate and join the receiver's group. Returns null if the peer never
     * responds or the Wi-Fi group cannot be joined.
     */
    suspend fun establishOutgoing(bleAddress: String?, myId: String, myName: String): OutgoingConnection? {
        if (bleAddress.isNullOrEmpty()) {
            AirLinkLogger.e(TAG, "Cannot establish connection: peer has no BLE address")
            return null
        }

        // CRITICAL: make sure we are not hosting a Wi-Fi Direct group ourselves. Every group
        // owner uses 192.168.49.1, so a lingering local group makes the transfer socket loop
        // back to our own server (files get "sent to ourselves") and conflicts with joining
        // the peer's group.
        wifiDirectManager.removeGroup()
        delay(800)

        val creds = bleSignalClient.requestGroup(bleAddress, myId, myName)
        if (creds == null) {
            AirLinkLogger.e(TAG, "Peer did not provide Wi-Fi Direct group credentials")
            return null
        }

        val network = wifiStationConnector.join(creds.ssid, creds.passphrase)
        if (network == null) {
            AirLinkLogger.e(TAG, "Failed to join peer's Wi-Fi Direct group")
            return null
        }

        return OutgoingConnection(network, creds.host, creds.port)
    }

    /** Releases the joined Wi-Fi network after an outgoing transfer completes. */
    fun releaseOutgoing() {
        wifiStationConnector.release()
    }

    /** Call when a sender's socket arrives; pair with [incomingSessionEnded]. */
    fun incomingSessionStarted() {
        incomingSessions.incrementAndGet()
    }

    /** Removes the hosted group once the last sender using it is done. */
    fun incomingSessionEnded() {
        if (incomingSessions.decrementAndGet() == 0) wifiDirectManager.removeGroup()
    }

    /** Removes the group if the sender asked for it but never connected. */
    @Synchronized
    private fun startIdleTimer() {
        idleTimer?.cancel()
        idleTimer = scope.launch {
            delay(GROUP_IDLE_TIMEOUT_MS)
            if (incomingSessions.get() == 0) wifiDirectManager.removeGroup()
        }
    }
}
