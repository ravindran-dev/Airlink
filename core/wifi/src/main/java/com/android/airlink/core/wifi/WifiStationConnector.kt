package com.android.airlink.core.wifi

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import com.android.airlink.core.logging.AirLinkLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Joins a specific Wi-Fi network (the receiver's hosted Wi-Fi Direct group) as a station,
 * without disturbing the device's primary Wi-Fi connection.
 *
 * On Android 10+ this uses [WifiNetworkSpecifier], which returns a dedicated [Network] handle.
 * All transfer sockets must be created from this network (via [Network.getSocketFactory]) so
 * traffic is routed over the peer-to-peer link and reaches 192.168.49.1.
 */
@Singleton
class WifiStationConnector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var activeCallback: ConnectivityManager.NetworkCallback? = null

    companion object {
        private const val TAG = "WifiStationConnector"
        private const val JOIN_TIMEOUT_MS = 25_000L
    }

    /**
     * Suspends until the given Wi-Fi network is joined, returning the bound [Network] or null on
     * failure/timeout. The connection is kept alive until [release] is called.
     */
    @SuppressLint("MissingPermission")
    suspend fun join(ssid: String, passphrase: String): Network? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            AirLinkLogger.w(TAG, "WifiNetworkSpecifier requires Android 10+; cannot join $ssid programmatically")
            return null
        }

        release() // Drop any previous request first.

        val specifier = WifiNetworkSpecifier.Builder()
            .setSsid(ssid)
            .setWpa2Passphrase(passphrase)
            .build()

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            // Peer-to-peer group has no internet; don't require it or the request never resolves.
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()

        AirLinkLogger.i(TAG, "Requesting to join Wi-Fi Direct group SSID=$ssid")

        return withTimeoutOrNull(JOIN_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        AirLinkLogger.i(TAG, "Joined Wi-Fi Direct group, network available")
                        if (!cont.isCompleted) cont.resume(network)
                    }

                    override fun onUnavailable() {
                        AirLinkLogger.e(TAG, "Failed to join Wi-Fi Direct group (unavailable)")
                        if (!cont.isCompleted) cont.resume(null)
                    }
                }
                activeCallback = callback
                connectivityManager.requestNetwork(request, callback)

                cont.invokeOnCancellation { release() }
            }
        }
    }

    fun release() {
        activeCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (e: Exception) {
                AirLinkLogger.w(TAG, "Error releasing Wi-Fi station callback: ${e.message}")
            }
        }
        activeCallback = null
    }
}
