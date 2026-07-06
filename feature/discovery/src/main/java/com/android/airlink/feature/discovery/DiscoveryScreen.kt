package com.android.airlink.feature.discovery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.airlink.designsystem.components.*
import com.android.airlink.designsystem.theme.*
import com.android.airlink.domain.model.Device

@Composable
fun DiscoveryScreen(
    viewModel: DiscoveryViewModel,
    onDeviceSelected: (Device) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToQr: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToFiles: () -> Unit,
    // Files-first (NameDrop-style): tapping the orb picks files with no device chosen — the
    // transfer screen then waits for physical contact with any nearby device.
    onOrbClick: () -> Unit = {}
) {
    val devices by viewModel.nearbyDevices.collectAsState()
    val localDevice by viewModel.localDevice.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        viewModel.startDiscovery()
        onDispose { /* keep scanning */ }
    }

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                GlassBottomBar(
                    selectedTab = selectedTab,
                    onTabSelected = { tab ->
                        selectedTab = tab
                        when (tab) {
                            1 -> onNavigateToHistory()
                            2 -> onNavigateToFiles()
                        }
                    }
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar — profile button on left
                GlassTopBar(
                    title = "AirLink",
                    onProfileClick = onNavigateToSettings,
                    onShareClick = onNavigateToQr,
                    onSettingsClick = onNavigateToSettings
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Profile Card
                localDevice?.let { profile ->
                    GlassProfileCard(
                        username = profile.name,
                        status = "Visible to everyone",
                        onClick = onNavigateToSettings,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Center Discovery Orb — tap to pick files first, then choose a device below
                GlassRipple(
                    color = AccentPurple,
                    modifier = Modifier.size(210.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .glass(
                                shape = CircleShape,
                                backgroundColor = AccentPurple.copy(alpha = 0.6f),
                                borderColor = Color(0x80FFFFFF),
                                blurRadius = 80f
                            )
                            .clickable(onClick = onOrbClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Tap to Send",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Share files with nearby devices",
                    color = TextSecondary,
                    fontSize = 13.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Nearby Devices — the height bound lives on this inner Column itself (not the
                // GlassCard's Box) so it's guaranteed regardless of how the outer screen Column
                // (which has its own weighted Spacer above) happens to allocate space to us.
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Nearby Devices",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            GlassIconButton(
                                icon = Icons.Default.Refresh,
                                onClick = { viewModel.startDiscovery() }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (devices.isEmpty()) {
                            // Compact searching state — small standard spinner, single line
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = AccentBlue,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Searching for nearby devices…",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            // Explicit, non-ambiguous bound — guaranteed non-zero regardless of
                            // how any parent happens to distribute space, so the list scrolls
                            // once it has more devices than fit instead of collapsing to nothing.
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 340.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(devices, key = { device -> device.id }) { device ->
                                    GlassDeviceCard(
                                        deviceName = device.name,
                                        deviceSubtitle = device.model,
                                        rssi = device.rssi,
                                        onClick = { onDeviceSelected(device) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
