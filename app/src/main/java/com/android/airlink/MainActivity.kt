package com.android.airlink

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.android.airlink.core.notification.FileTransferService
import com.android.airlink.core.permissions.PermissionManager
import com.android.airlink.designsystem.components.TouchRippleHost
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.ThemeMode
import com.android.airlink.domain.repository.ProfileRepository
import com.android.airlink.feature.discovery.DiscoveryViewModel
import com.android.airlink.feature.discovery.FilesTab
import com.android.airlink.feature.discovery.FilesViewModel
import com.android.airlink.feature.discovery.HomeScreen
import com.android.airlink.feature.discovery.SendTab
import com.android.airlink.feature.history.HistoryTab
import com.android.airlink.feature.history.HistoryViewModel
import com.android.airlink.feature.profile.OnboardingScreen
import com.android.airlink.feature.profile.OnboardingViewModel
import com.android.airlink.feature.qr.QrPairingScreen
import com.android.airlink.feature.qr.QrViewModel
import com.android.airlink.feature.receive.ReceiveSheet
import com.android.airlink.feature.receive.ReceiveViewModel
import com.android.airlink.feature.settings.SettingsScreen
import com.android.airlink.feature.settings.SettingsViewModel
import com.android.airlink.feature.settings.UpdateSheet
import com.android.airlink.feature.settings.UpdateViewModel
import com.android.airlink.feature.transfer.TransferProgressScreen
import com.android.airlink.feature.transfer.TransferViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var profileRepository: ProfileRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Start foreground service for receiving background sockets
        FileTransferService.start(this)

        setContent {
            val mode by profileRepository.getThemeMode().collectAsState()
            val isDark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            AirLinkTheme(isDark) {
                TouchRippleHost {
                    Box(Modifier.fillMaxSize().background(AirLinkTheme.colors.background)) {
                        AirLinkAppNavigation(profileRepository)
                    }
                }
            }
        }
    }
}

private object Route {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val QR = "qr"
    const val TRANSFER = "transfer"
}

@Composable
fun AirLinkAppNavigation(profileRepository: ProfileRepository) {
    val navController = rememberNavController()
    val receiveViewModel: ReceiveViewModel = hiltViewModel()
    val updateViewModel: UpdateViewModel = hiltViewModel()

    // Holds the phone and files chosen on other screens while the transfer screen opens.
    val selection: SendSelectionViewModel = viewModel()

    fun openTransfer(uris: List<String>) {
        selection.uris = uris
        // Every transfer starts from the home screen, so that is where it returns to.
        navController.navigate(Route.TRANSFER) { popUpTo(Route.HOME) }
    }

    // With a phone already chosen, the transfer screen waits for that one to be touched. Without,
    // it sends to whichever phone is touched.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) openTransfer(uris.map { it.toString() }) else selection.clear()
    }
    fun pickFiles(device: Device?, mimeTypes: Array<String> = arrayOf("*/*")) {
        selection.device = device
        filePicker.launch(mimeTypes)
    }

    val context = LocalContext.current
    // Permissions can be revoked in system settings, and nothing works without them.
    val startDestination = remember {
        val ready = profileRepository.isOnboardingCompleted() && PermissionManager.arePermissionsGranted(
            context, PermissionManager.bluetoothPermissions + PermissionManager.wifiPermissions
        )
        if (ready) Route.HOME else Route.ONBOARDING
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { fadeIn(tween(150)) },
        exitTransition = { fadeOut(tween(150)) }
    ) {
        composable(Route.ONBOARDING) {
            val viewModel: OnboardingViewModel = hiltViewModel()
            OnboardingScreen(
                viewModel = viewModel,
                logo = painterResource(R.drawable.airlink_logo),
                onOnboardingCompleted = {
                    navController.navigate(Route.HOME) { popUpTo(Route.ONBOARDING) { inclusive = true } }
                }
            )
        }

        composable(Route.HOME) {
            // Created here rather than in the tab, so that scanning carries on in the other tabs.
            val discoveryViewModel: DiscoveryViewModel = hiltViewModel()
            HomeScreen(
                send = {
                    SendTab(
                        viewModel = discoveryViewModel,
                        onPhoneSelected = { pickFiles(it) },
                        onPickFiles = { pickFiles(null) },
                        onOpenQr = { navController.navigate(Route.QR) },
                        onOpenSettings = { navController.navigate(Route.SETTINGS) }
                    )
                },
                history = {
                    val viewModel: HistoryViewModel = hiltViewModel()
                    HistoryTab(viewModel)
                },
                files = { setBarVisible ->
                    val viewModel: FilesViewModel = hiltViewModel()
                    FilesTab(
                        viewModel = viewModel,
                        onSend = { uris ->
                            selection.device = null
                            openTransfer(uris)
                        },
                        onPickFiles = { mimeTypes -> pickFiles(null, mimeTypes) },
                        setBarVisible = setBarVisible
                    )
                }
            )
        }

        composable(Route.SETTINGS) {
            val viewModel: SettingsViewModel = hiltViewModel()
            SettingsScreen(viewModel = viewModel, updateViewModel = updateViewModel, onNavigateBack = { navController.popBackStack() })
        }

        composable(Route.QR) {
            val viewModel: QrViewModel = hiltViewModel()
            QrPairingScreen(
                viewModel = viewModel,
                onDeviceScanned = { pickFiles(it) },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Route.TRANSFER) {
            val viewModel: TransferViewModel = hiltViewModel()
            LaunchedEffect(Unit) {
                if (selection.uris.isNotEmpty()) {
                    viewModel.prepare(selection.device, selection.uris)
                } else {
                    // Android restarted the app and the picked files are gone.
                    navController.popBackStack()
                }
            }
            TransferProgressScreen(
                viewModel = viewModel,
                onClose = {
                    selection.clear()
                    navController.popBackStack()
                },
                onSendMore = { device ->
                    navController.popBackStack()
                    pickFiles(device)
                }
            )
        }
    }

    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    UpdateSheet(updateViewModel, canShow = route == Route.HOME || route == Route.SETTINGS)

    // On top of whatever is open, so that a request is never missed.
    ReceiveSheet(viewModel = receiveViewModel)
}
