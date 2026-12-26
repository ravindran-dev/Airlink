package com.android.airlink.core.wifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.*
import android.net.wifi.p2p.WifiP2pManager.*
import com.android.airlink.core.logging.AirLinkLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WifiDirectManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val manager: WifiP2pManager? = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: Channel? = null
    
    private val _state = MutableStateFlow(WifiDirectState())
    val state: StateFlow<WifiDirectState> = _state.asStateFlow()

    private var receiver: BroadcastReceiver? = null
    private var isReceiverRegistered = false

    companion object {
        private const val TAG = "WifiDirectManager"
    }

    init {
        manager?.let {
            channel = it.initialize(context, context.mainLooper, null)
        }
    }

    @SuppressLint("MissingPermission")
    fun registerReceiver() {
        if (isReceiverRegistered) return
        
        val intentFilter = IntentFilter().apply {
            addAction(WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }

        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val stateVal = intent.getIntExtra(EXTRA_WIFI_STATE, WIFI_P2P_STATE_DISABLED)
                        val isEnabled = stateVal == WIFI_P2P_STATE_ENABLED
                        _state.update { it.copy(isEnabled = isEnabled) }
                        AirLinkLogger.d(TAG, "Wi-Fi Direct State Changed: enabled=$isEnabled")
                    }
                    WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        requestPeers()
                    }
                    WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        requestConnectionInfo()
                    }
                    WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                        // Details of this device changed
                    }
                }
            }
        }

        context.registerReceiver(receiver, intentFilter)
        isReceiverRegistered = true
        AirLinkLogger.i(TAG, "Wi-Fi Direct BroadcastReceiver registered")
    }

    fun unregisterReceiver() {
        if (!isReceiverRegistered) return
        try {
            context.unregisterReceiver(receiver)
        } catch (e: Exception) {
            AirLinkLogger.w(TAG, "Error unregistering receiver: ${e.message}")
        }
        receiver = null
        isReceiverRegistered = false
        AirLinkLogger.i(TAG, "Wi-Fi Direct BroadcastReceiver unregistered")
    }

    @SuppressLint("MissingPermission")
    fun startPeerDiscovery() {
        registerReceiver()
        val ch = channel ?: return
        manager?.discoverPeers(ch, object : ActionListener {
            override fun onSuccess() {
                AirLinkLogger.i(TAG, "Peer discovery initiated successfully")
            }

            override fun onFailure(reasonCode: Int) {
                AirLinkLogger.e(TAG, "Failed to initiate peer discovery: $reasonCode")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun stopPeerDiscovery() {
        val ch = channel ?: return
        manager?.stopPeerDiscovery(ch, object : ActionListener {
            override fun onSuccess() {
                AirLinkLogger.i(TAG, "Peer discovery stopped")
            }

            override fun onFailure(reasonCode: Int) {
                AirLinkLogger.w(TAG, "Failed to stop peer discovery: $reasonCode")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connect(deviceAddress: String, groupOwnerIntent: Int = 3) {
        val ch = channel ?: return
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            this.groupOwnerIntent = groupOwnerIntent
        }

        manager?.connect(ch, config, object : ActionListener {
            override fun onSuccess() {
                AirLinkLogger.i(TAG, "Connecting to peer: $deviceAddress")
            }

            override fun onFailure(reasonCode: Int) {
                AirLinkLogger.e(TAG, "Failed connecting to peer: $reasonCode")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun createGroup() {
        registerReceiver()
        val ch = channel ?: return
        // If a group already exists, refresh its info instead of failing with BUSY.
        manager?.createGroup(ch, object : ActionListener {
            override fun onSuccess() {
                AirLinkLogger.i(TAG, "Wi-Fi P2P Group creation initiated")
                requestGroupInfo()
            }

            override fun onFailure(reasonCode: Int) {
                AirLinkLogger.e(TAG, "Failed to create Wi-Fi P2P Group: $reasonCode")
                // reasonCode == BUSY (2) usually means a group already exists; reuse it.
                if (reasonCode == BUSY) requestGroupInfo()
            }
        })
    }

    /**
     * Reads the credentials (SSID + passphrase) of the group this device is hosting.
     * These are handed to the sender over BLE so it can join the group as a Wi-Fi station.
     */
    @SuppressLint("MissingPermission")
    fun requestGroupInfo() {
        val ch = channel ?: return
        manager?.requestGroupInfo(ch) { group ->
            if (group != null) {
                AirLinkLogger.i(TAG, "Hosting Wi-Fi P2P Group: ssid=${group.networkName}")
                _state.update {
                    it.copy(
                        groupSsid = group.networkName,
                        groupPassphrase = group.passphrase,
                        isGroupOwner = true
                    )
                }
            } else {
                AirLinkLogger.w(TAG, "requestGroupInfo returned null (no group hosted)")
            }
        }
    }

    fun removeGroup() {
        val ch = channel ?: return
        manager?.removeGroup(ch, object : ActionListener {
            override fun onSuccess() {
                AirLinkLogger.i(TAG, "Wi-Fi P2P Group removed")
                _state.update {
                    it.copy(
                        isConnected = false,
                        connectionInfo = null,
                        groupOwnerAddress = null,
                        isGroupOwner = false,
                        groupSsid = null,
                        groupPassphrase = null
                    )
                }
            }

            override fun onFailure(reasonCode: Int) {
                AirLinkLogger.w(TAG, "Failed to remove Wi-Fi P2P Group: $reasonCode")
            }
        })
    }

    @SuppressLint("MissingPermission")
    private fun requestPeers() {
        val ch = channel ?: return
        manager?.requestPeers(ch) { peersList ->
            val peers = peersList.deviceList.toList()
            AirLinkLogger.d(TAG, "Discovered peers updated: count=${peers.size}")
            _state.update { it.copy(peers = peers) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestConnectionInfo() {
        val ch = channel ?: return
        manager?.requestConnectionInfo(ch) { info ->
            if (info.groupFormed) {
                val groupOwnerAddress = info.groupOwnerAddress?.hostAddress
                val isGroupOwner = info.isGroupOwner
                AirLinkLogger.i(TAG, "Wi-Fi P2P Connection formed. GroupOwner=$groupOwnerAddress, IsGO=$isGroupOwner")
                
                _state.update {
                    it.copy(
                        isConnected = true,
                        connectionInfo = info,
                        groupOwnerAddress = groupOwnerAddress,
                        isGroupOwner = isGroupOwner
                    )
                }
                // If we are the group owner, fetch the SSID/passphrase to share over BLE.
                if (isGroupOwner) requestGroupInfo()
            } else {
                AirLinkLogger.d(TAG, "Wi-Fi P2P Connection released")
                _state.update {
                    it.copy(
                        isConnected = false,
                        connectionInfo = null,
                        groupOwnerAddress = null,
                        isGroupOwner = false,
                        // The group is gone, so its credentials must not be handed out again.
                        groupSsid = null,
                        groupPassphrase = null
                    )
                }
            }
        }
    }
}
