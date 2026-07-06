package com.android.airlink

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.content.Intent
import com.android.airlink.feature.discovery.FilesScreen
import com.android.airlink.domain.model.Device
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.android.airlink.core.notification.FileTransferService
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.feature.discovery.DiscoveryScreen
import com.android.airlink.feature.discovery.DiscoveryViewModel
import com.android.airlink.feature.qr.QrPairingScreen
import com.android.airlink.feature.qr.QrViewModel
import com.android.airlink.feature.receive.ReceiveDialog
import com.android.airlink.feature.receive.ReceiveViewModel
import com.android.airlink.feature.settings.SettingsScreen
import com.android.airlink.feature.settings.SettingsViewModel
import com.android.airlink.feature.transfer.TransferProgressScreen
import com.android.airlink.feature.transfer.TransferViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.android.airlink.domain.repository.ProfileRepository
import com.android.airlink.feature.profile.OnboardingScreen
import com.android.airlink.feature.profile.OnboardingViewModel
import com.android.airlink.feature.history.HistoryScreen
import com.android.airlink.feature.history.HistoryViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var profileRepository: ProfileRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Start foreground service for receiving background sockets
        FileTransferService.start(this)

        setContent {
            AirLinkTheme {
                Surface(
                    modifier = Modifier.fillMaxSize()
                ) {
                    AirLinkAppNavigation(profileRepository)
                }
            }
        }
    }
}

@Composable
fun AirLinkAppNavigation(profileRepository: ProfileRepository) {
    val navController = rememberNavController()
    
    // Inject root-level VMs
    val receiveViewModel: ReceiveViewModel = hiltViewModel()

    // Holds the device + files selected on the discovery screen while we navigate to the
    // transfer screen (avoids serialising a Device/URIs through nav route arguments).
    var pendingDevice by remember { mutableStateOf<Device?>(null) }
    var pendingUris by remember { mutableStateOf<List<String>>(emptyList()) }

    // System file picker. Always goes straight to the transfer screen once files are chosen:
    //  - Device-first: a device was tapped already (pendingDevice set) -> bump-confirm that device.
    //  - Files-first (NameDrop-style): no device chosen (pendingDevice null) -> the transfer
    //    screen waits for physical contact with ANY nearby device, which both identifies the
    //    peer (strongest BLE signal at that instant) and starts the send in one gesture.
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingUris = uris.map { it.toString() }
            navController.navigate("transfer")
        } else {
            pendingDevice = null
        }
    }

    val startDestination = if (profileRepository.isOnboardingCompleted()) "discovery" else "onboarding"
    
    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(navController = navController, startDestination = startDestination) {
            composable("onboarding") {
                val onboardingViewModel: OnboardingViewModel = hiltViewModel()
                OnboardingScreen(
                    viewModel = onboardingViewModel,
                    onOnboardingCompleted = {
                        navController.navigate("discovery") {
                            popUpTo("onboarding") { inclusive = true }
                        }
                    }
                )
            }

            composable("discovery") {
                val discoveryViewModel: DiscoveryViewModel = hiltViewModel()
                DiscoveryScreen(
                    viewModel = discoveryViewModel,
                    onDeviceSelected = { device ->
                        // Device-first flow: pick files now for this specific device.
                        pendingDevice = device
                        filePicker.launch(arrayOf("*/*"))
                    },
                    onNavigateToSettings = { navController.navigate("settings") },
                    onNavigateToQr = { navController.navigate("qr") },
                    onNavigateToHistory = { navController.navigate("history") },
                    onNavigateToFiles = { navController.navigate("files") },
                    onOrbClick = {
                        // Files-first (NameDrop-style): no device chosen — touch phones to send.
                        pendingDevice = null
                        filePicker.launch(arrayOf("*/*"))
                    }
                )
            }
            
            composable("settings") {
                val settingsViewModel: SettingsViewModel = hiltViewModel()
                val discoveryViewModel: DiscoveryViewModel = hiltViewModel()
                val localDeviceState = discoveryViewModel.localDevice.value
                val deviceName = localDeviceState?.name ?: "Android Device"
                
                SettingsScreen(
                    viewModel = settingsViewModel,
                    initialDeviceName = deviceName,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            
            composable("qr") {
                val qrViewModel: QrViewModel = hiltViewModel()
                QrPairingScreen(
                    viewModel = qrViewModel,
                    onDeviceScanned = { scannedDevice ->
                        pendingDevice = scannedDevice
                        filePicker.launch(arrayOf("*/*"))
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            
            composable("history") {
                val historyViewModel: HistoryViewModel = hiltViewModel()
                HistoryScreen(
                    viewModel = historyViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable("files") {
                FilesScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable("transfer") {
                val transferViewModel: TransferViewModel = hiltViewModel()
                val device = pendingDevice
                val uris = pendingUris

                // Arm the AirDrop-style flow: transfer starts when the phones are brought together
                // (or via the on-screen "Send Now" fallback). With no pre-chosen device, physical
                // contact with any nearby device both identifies and confirms the recipient.
                LaunchedEffect(device, uris) {
                    if (uris.isNotEmpty()) {
                        if (device != null) {
                            transferViewModel.armBumpToSend(device, uris)
                        } else {
                            transferViewModel.armContactToSend(uris)
                        }
                    }
                }

                TransferProgressScreen(
                    viewModel = transferViewModel,
                    onNavigateBack = {
                        pendingDevice = null
                        pendingUris = emptyList()
                        // Pop back to the existing discovery entry (don't recreate it — that
                        // restarts BLE advertising/scanning and trips Android's scan throttle).
                        navController.popBackStack()
                    }
                )
            }
        }

        // Overlay Receive dialog on top of active screen if transfer is incoming
        ReceiveDialog(viewModel = receiveViewModel)
    }
}
