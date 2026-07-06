package com.android.airlink.feature.qr

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.airlink.designsystem.components.GlassCard
import com.android.airlink.designsystem.components.GlassBackground
import com.android.airlink.designsystem.theme.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.journeyapps.barcodescanner.CompoundBarcodeView
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrPairingScreen(
    viewModel: QrViewModel,
    onDeviceScanned: (com.android.airlink.domain.model.Device) -> Unit,
    onNavigateBack: () -> Unit
) {
    val localDevice by viewModel.localDevice.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current

    GlassBackground {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "QR Pairing",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back",
                                tint = TextPrimary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = AccentPurple,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = AccentPurple
                        )
                    },
                    divider = { HorizontalDivider(color = GlassBorder) }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("My QR Code", color = if (selectedTab == 0) TextPrimary else TextSecondary) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Scan QR", color = if (selectedTab == 1) TextPrimary else TextSecondary) }
                    )
                }

                Spacer(modifier = Modifier.height(40.dp))

                if (selectedTab == 0) {
                    // Generate and Show local Device QR Code
                    localDevice?.let { profile ->
                        val qrContent = JSONObject().apply {
                            put("id", profile.id)
                            put("name", profile.name)
                            put("model", profile.model)
                            put("pk", profile.publicKeyBase64)
                        }.toString()

                        val qrBitmap = remember(qrContent) {
                            generateQrCodeBitmap(qrContent, 600, 600)
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Scan this code on the other device",
                                color = TextSecondary,
                                fontSize = 16.sp,
                                modifier = Modifier.padding(bottom = 32.dp)
                            )

                            GlassCard(
                                modifier = Modifier
                                    .size(300.dp)
                                    .padding(8.dp),
                                shape = RoundedCornerShape(32.dp),
                                backgroundColor = Color(0x33FFFFFF)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    qrBitmap?.let {
                                        Image(
                                            bitmap = it.asImageBitmap(),
                                            contentDescription = "My QR Code",
                                            modifier = Modifier.size(240.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Scan QR using ZXing compound BarcodeView
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Text(
                            text = "Point camera at the other device's QR code",
                            color = TextSecondary,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(bottom = 32.dp)
                        )

                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(400.dp)
                                .padding(8.dp),
                            shape = RoundedCornerShape(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.Black)
                            ) {
                                AndroidView(
                                    factory = { context ->
                                        CompoundBarcodeView(context).apply {
                                            setStatusText("")
                                            decodeContinuous { result ->
                                                try {
                                                    val json = JSONObject(result.text)
                                                    val scannedDevice = com.android.airlink.domain.model.Device(
                                                        id = json.getString("id"),
                                                        name = json.getString("name"),
                                                        model = json.getString("model"),
                                                        publicKeyBase64 = json.getString("pk"),
                                                        capabilities = "P2P,ENC,WIFI_DIRECT,LAN",
                                                        appVersion = 1,
                                                        connectionType = com.android.airlink.domain.model.ConnectionType.UNKNOWN
                                                    )
                                                    // Pause scanner
                                                    pause()
                                                    onDeviceScanned(scannedDevice)
                                                } catch (e: Exception) {
                                                    // Invalid QR code scan, ignore and keep scanning
                                                }
                                            }
                                            resume()
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun generateQrCodeBitmap(content: String, width: Int, height: Int): Bitmap? {
    return try {
        val writer = MultiFormatWriter()
        val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height)
        val encoder = BarcodeEncoder()
        encoder.createBitmap(bitMatrix)
    } catch (e: Exception) {
        null
    }
}

