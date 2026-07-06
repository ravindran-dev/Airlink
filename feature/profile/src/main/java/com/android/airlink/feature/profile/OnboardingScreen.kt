package com.android.airlink.feature.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.R
import androidx.compose.ui.unit.sp
import com.android.airlink.core.permissions.PermissionManager
import com.android.airlink.designsystem.components.GlassButton
import com.android.airlink.designsystem.components.GlassCard
import com.android.airlink.designsystem.components.GlassBackground
import com.android.airlink.designsystem.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    onOnboardingCompleted: () -> Unit
) {
    val context = LocalContext.current
    
    val deviceName by viewModel.deviceName.collectAsState()
    val isBluetoothGranted by viewModel.isBluetoothGranted.collectAsState()
    val isWifiGranted by viewModel.isWifiGranted.collectAsState()
    val isStorageGranted by viewModel.isStorageGranted.collectAsState()
    val isCameraGranted by viewModel.isCameraGranted.collectAsState()
    val isNotificationGranted by viewModel.isNotificationGranted.collectAsState()

    // Refresh permissions on start
    LaunchedEffect(Unit) {
        viewModel.checkPermissions(context)
    }

    // Permission launchers
    val bluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.checkPermissions(context)
    }

    val wifiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.checkPermissions(context)
    }

    val storageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.checkPermissions(context)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.checkPermissions(context)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.checkPermissions(context)
    }

    val mandatoryGranted = isBluetoothGranted && isWifiGranted

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(20.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.icon),
                        contentDescription = "AirLink Logo",
                        modifier = Modifier.size(56.dp).clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "AirLink",
                        color = TextPrimary,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = "Premium Peer-to-Peer sharing",
                    color = TextSecondary,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(40.dp))

                // Rename card
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Customize Profile Name",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "This name will be visible to nearby devices.",
                            color = TextSecondary,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedTextField(
                            value = deviceName,
                            onValueChange = { viewModel.updateDeviceName(it) },
                            textStyle = LocalTextStyle.current.copy(color = TextPrimary),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentPurple,
                                unfocusedBorderColor = GlassBorder,
                                focusedLabelColor = AccentPurple
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Permissions section
                Text(
                    text = "Permissions Required",
                    color = TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.Start)
                        .padding(bottom = 12.dp, start = 4.dp)
                )

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        PermissionRow(
                            title = "Bluetooth Services",
                            description = "Required for scanning and discovery.",
                            icon = Icons.Default.Send,
                            isGranted = isBluetoothGranted,
                            iconTint = AccentBlue,
                            onRequest = {
                                bluetoothLauncher.launch(PermissionManager.bluetoothPermissions.toTypedArray())
                            }
                        )

                        PermissionRow(
                            title = "Wi-Fi & Location",
                            description = "Required for local P2P transfers.",
                            icon = Icons.Default.Person,
                            isGranted = isWifiGranted,
                            iconTint = AccentCyan,
                            onRequest = {
                                wifiLauncher.launch(PermissionManager.wifiPermissions.toTypedArray())
                            }
                        )

                        PermissionRow(
                            title = "Storage Access",
                            description = "Required to send & save received files.",
                            icon = Icons.Default.Info,
                            isGranted = isStorageGranted,
                            iconTint = AccentPurple,
                            onRequest = {
                                storageLauncher.launch(PermissionManager.storagePermissions.toTypedArray())
                            }
                        )

                        PermissionRow(
                            title = "Camera Services",
                            description = "Required for secure QR pairing.",
                            icon = Icons.Default.Search,
                            isGranted = isCameraGranted,
                            iconTint = AccentPink,
                            onRequest = {
                                cameraLauncher.launch(android.Manifest.permission.CAMERA)
                            }
                        )

                        PermissionRow(
                            title = "Notification Alerts",
                            description = "Required to monitor active transfers.",
                            icon = Icons.Default.Notifications,
                            isGranted = isNotificationGranted,
                            iconTint = AccentBlue,
                            onRequest = {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(48.dp))

                // Get Started button
                GlassButton(
                    text = "Get Started",
                    onClick = {
                        viewModel.finishOnboarding(onOnboardingCompleted)
                    },
                    enabled = mandatoryGranted && deviceName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                )
                
                if (!mandatoryGranted) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Please grant Bluetooth and Wi-Fi permissions to continue",
                        color = AccentPink,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    iconTint: Color,
    onRequest: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (isGranted) iconTint.copy(alpha = 0.2f) else GlassSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isGranted) iconTint else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        
        Spacer(modifier = Modifier.width(8.dp))
        
        if (isGranted) {
            Text(
                text = "Active",
                color = iconTint,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        } else {
            Button(
                onClick = onRequest,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0x33FFFFFF),
                    contentColor = TextPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = "Grant", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

