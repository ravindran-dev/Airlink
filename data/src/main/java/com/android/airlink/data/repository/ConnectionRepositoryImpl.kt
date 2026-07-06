package com.android.airlink.data.repository

import com.android.airlink.core.logging.AirLinkLogger
import com.android.airlink.core.wifi.LocalWifiHelper
import com.android.airlink.core.wifi.WifiDirectManager
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.repository.ConnectionRepository
import com.android.airlink.domain.repository.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionRepositoryImpl @Inject constructor(
    private val wifiDirectManager: WifiDirectManager,
    private val localWifiHelper: LocalWifiHelper
) : ConnectionRepository {

    private val _activeDevice = MutableStateFlow<Device?>(null)
    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    companion object {
        private const val TAG = "ConnectionRepositoryImpl"
    }

    init {
        // Observe Wi-Fi Direct connection state changes
        scope.launch {
            wifiDirectManager.state.collect { wifiState ->
                if (wifiState.isConnected) {
                    if (_connectionState.value == ConnectionState.CONNECTING) {
                        _connectionState.value = ConnectionState.CONNECTED
                        AirLinkLogger.i(TAG, "Wi-Fi Direct P2P Connected to GO: ${wifiState.groupOwnerAddress}")
                    }
                } else {
                    if (_connectionState.value != ConnectionState.DISCONNECTED) {
                        _connectionState.value = ConnectionState.DISCONNECTED
                        _activeDevice.value = null
                        AirLinkLogger.d(TAG, "Wi-Fi Direct P2P Disconnected")
                    }
                }
            }
        }
    }

    override fun connectToDevice(device: Device): Flow<ConnectionState> = flow {
        _activeDevice.value = device
        _connectionState.value = ConnectionState.CONNECTING
        emit(ConnectionState.CONNECTING)
        
        // Strategy:
        // 1. If device already has a LAN IP and we're on the same Wi-Fi network, attempt direct socket connection
        if (device.ipAddress != null && localWifiHelper.isWifiConnected()) {
            AirLinkLogger.i(TAG, "Attempting direct LAN connection to IP: ${device.ipAddress}")
            _connectionState.value = ConnectionState.SECURE_CONNECTED
            emit(ConnectionState.SECURE_CONNECTED)
            return@flow
        }

        // 2. Fallback to Wi-Fi Direct Group Connection
        AirLinkLogger.i(TAG, "No LAN path, initiating Wi-Fi Direct P2P connection to MAC: ${device.id}")
        wifiDirectManager.connect(deviceAddress = device.id)
        
        // Wait for connection update
        wifiDirectManager.state
            .filter { it.isConnected }
            .take(1)
            .collect {
                _connectionState.value = ConnectionState.SECURE_CONNECTED
                emit(ConnectionState.SECURE_CONNECTED)
            }
    }.catch { e ->
        AirLinkLogger.e(e, "Connection failed to device: ${device.name}")
        _connectionState.value = ConnectionState.FAILED
        emit(ConnectionState.FAILED)
    }

    override fun disconnect() {
        AirLinkLogger.d(TAG, "Disconnect requested")
        wifiDirectManager.removeGroup()
        _connectionState.value = ConnectionState.DISCONNECTED
        _activeDevice.value = null
    }

    override fun getActiveConnection(): Flow<Device?> = _activeDevice.asStateFlow()
}
