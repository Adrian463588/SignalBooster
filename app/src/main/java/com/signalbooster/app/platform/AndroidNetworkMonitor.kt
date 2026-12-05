package com.signalbooster.app.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.signalbooster.app.domain.interfaces.NetworkMonitor
import com.signalbooster.app.domain.models.CapabilityState
import com.signalbooster.app.domain.models.DataAvailability
import com.signalbooster.app.domain.models.NetworkSnapshot
import com.signalbooster.app.domain.models.NetworkValidation
import com.signalbooster.app.domain.models.Transport
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android platform implementation of NetworkMonitor using ConnectivityManager.
 * Follows Clean Architecture by translating Android framework objects to domain models.
 */
@Singleton
class AndroidNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) : NetworkMonitor {
    
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    
    private val _networkSnapshot = MutableStateFlow(NetworkSnapshot.EMPTY)
    override val networkSnapshot: Flow<NetworkSnapshot> = _networkSnapshot.asStateFlow()
    
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile
    private var isMonitoringActive = false

    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun startMonitoring(): CapabilityState {
        val cm = connectivityManager ?: return CapabilityState.CAPABILITY_UNAVAILABLE

        return try {
            if (isMonitoringActive) {
                return CapabilityState.RUNNING
            }

            val networkRequest = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .build()

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    coroutineScope.launch {
                        if (!isMonitoringActive) return@launch
                        updateNetworkSnapshot(network)
                    }
                }

                override fun onLost(network: Network) {
                    coroutineScope.launch {
                        if (!isMonitoringActive) return@launch
                        val activeNetwork = cm.activeNetwork
                        if (activeNetwork == null || activeNetwork == network) {
                            _networkSnapshot.value = NetworkSnapshot.EMPTY.copy(
                                availability = DataAvailability.UNAVAILABLE
                            )
                        } else {
                            updateNetworkSnapshot(activeNetwork)
                        }
                    }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    coroutineScope.launch {
                        if (!isMonitoringActive) return@launch
                        updateNetworkSnapshot(network, capabilities = networkCapabilities)
                    }
                }

                override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) {
                    coroutineScope.launch {
                        if (!isMonitoringActive) return@launch
                        updateNetworkSnapshot(network, linkProperties = linkProperties)
                    }
                }
            }

            networkCallback = callback
            isMonitoringActive = true
            cm.registerNetworkCallback(networkRequest, callback)

            // Query initial state
            cm.activeNetwork?.let { network ->
                val capabilities = cm.getNetworkCapabilities(network)
                val linkProperties = cm.getLinkProperties(network)
                updateNetworkSnapshot(network, capabilities, linkProperties)
            } ?: run {
                _networkSnapshot.value = NetworkSnapshot.EMPTY.copy(
                    availability = DataAvailability.UNAVAILABLE
                )
            }

            CapabilityState.RUNNING
        } catch (e: SecurityException) {
            isMonitoringActive = false
            networkCallback = null
            CapabilityState.PERMISSION_REQUIRED
        } catch (e: Exception) {
            isMonitoringActive = false
            networkCallback = null
            CapabilityState.FAILED
        }
    }

    override suspend fun stopMonitoring() {
        isMonitoringActive = false
        networkCallback?.let {
            try {
                connectivityManager?.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
            networkCallback = null
        }
        _networkSnapshot.value = NetworkSnapshot.EMPTY.copy(
            availability = DataAvailability.STOPPED
        )
    }

    override fun isMonitoring(): Boolean = isMonitoringActive

    private fun updateNetworkSnapshot(
        network: Network,
        capabilities: NetworkCapabilities? = null,
        linkProperties: android.net.LinkProperties? = null
    ) {
        if (!isMonitoringActive) return
        val cm = connectivityManager ?: return
        val actualCapabilities = capabilities ?: cm.getNetworkCapabilities(network)
        val actualLinkProperties = linkProperties ?: cm.getLinkProperties(network)
        
        val transport = when {
            actualCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> Transport.WIFI
            actualCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> Transport.CELLULAR
            actualCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> Transport.ETHERNET
            actualCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> Transport.VPN
            else -> Transport.UNKNOWN
        }
        
        val validation = when {
            actualCapabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true -> 
                NetworkValidation.VALIDATED
            actualCapabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true -> 
                NetworkValidation.CAPTIVE_PORTAL
            actualCapabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true ->
                NetworkValidation.UNVALIDATED
            else -> NetworkValidation.UNKNOWN
        }
        
        val isMetered = actualCapabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
        val isVpnActive = actualCapabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val isCaptivePortal = validation == NetworkValidation.CAPTIVE_PORTAL

        // Extract LinkProperties details
        val dnsServers = actualLinkProperties?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList()
        val defaultRoute = actualLinkProperties?.routes?.firstOrNull { it.isDefaultRoute }
            ?: actualLinkProperties?.routes?.firstOrNull { it.gateway != null }
        val gatewayAddress = defaultRoute?.gateway?.hostAddress
        val interfaceName = actualLinkProperties?.interfaceName
        val mtu = actualLinkProperties?.mtu?.takeIf { it > 0 }
        
        _networkSnapshot.value = NetworkSnapshot(
            transport = transport,
            validation = validation,
            isMetered = isMetered,
            isCaptivePortal = isCaptivePortal,
            isVpnActive = isVpnActive,
            gatewayAddress = gatewayAddress,
            dnsServers = dnsServers,
            interfaceName = interfaceName,
            mtu = mtu,
            availability = DataAvailability.AVAILABLE
        )
    }
}
