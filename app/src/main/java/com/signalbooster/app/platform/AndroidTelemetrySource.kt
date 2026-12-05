package com.signalbooster.app.platform

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiInfo
import android.os.Build
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.signalbooster.app.domain.interfaces.BluetoothScanResults
import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.RadioTelemetrySource
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.BleCorroborationState
import com.signalbooster.app.domain.models.BluetoothConnectionState
import com.signalbooster.app.domain.models.BluetoothPosture
import com.signalbooster.app.domain.models.CellularPosture
import com.signalbooster.app.domain.models.NetworkValidation
import com.signalbooster.app.domain.models.Permission
import com.signalbooster.app.domain.models.PermissionState
import com.signalbooster.app.domain.models.PrivacyPosture
import com.signalbooster.app.domain.models.WifiPosture
import com.signalbooster.app.domain.models.WifiSecurity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android platform implementation of RadioTelemetrySource.
 * Extracts LTE/5G cellular metrics, Wi-Fi link parameters, and Bluetooth radio posture.
 * Complies with least-privilege principles and zero-identifier persistence.
 */
@Singleton
class AndroidTelemetrySource @Inject constructor(
    @ApplicationContext private val context: Context
) : RadioTelemetrySource {

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val _cellularMetrics = MutableStateFlow(CellularMetrics())
    override val cellularMetrics: Flow<CellularMetrics> = _cellularMetrics.asStateFlow()

    private val _wifiMetrics = MutableStateFlow(WifiMetrics())
    override val wifiMetrics: Flow<WifiMetrics> = _wifiMetrics.asStateFlow()

    private val _bluetoothScanResults = MutableStateFlow(BluetoothScanResults(deviceCount = null))
    override val bluetoothScanResults: Flow<BluetoothScanResults> = _bluetoothScanResults.asStateFlow()

    private val _privacyPosture = MutableStateFlow(PrivacyPosture.DEFAULT)
    override val privacyPosture: Flow<PrivacyPosture> = _privacyPosture.asStateFlow()

    private var telephonyCallback: TelephonyCallback? = null
    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null
    @Volatile
    private var latestWifiInfo: WifiInfo? = null
    private var isCollecting = false
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        coroutineScope.launch {
            updateWifiMetrics()
            updateBluetoothPosture()
            updatePermissionPosture()
        }
        registerNetworkObserver()
    }

    private fun registerNetworkObserver() {
        if (networkCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return
        try {
            val request = android.net.NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
                .build()

            val callback = object : android.net.ConnectivityManager.NetworkCallback(
                android.net.ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO
            ) {
                override fun onAvailable(network: android.net.Network) {
                    val caps = cm.getNetworkCapabilities(network)
                    if (caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true) {
                        (caps.transportInfo as? WifiInfo)?.let { latestWifiInfo = it }
                    }
                    coroutineScope.launch {
                        updateWifiMetrics()
                        updatePermissionPosture()
                    }
                }

                override fun onCapabilitiesChanged(network: android.net.Network, networkCapabilities: android.net.NetworkCapabilities) {
                    if (networkCapabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) {
                        (networkCapabilities.transportInfo as? WifiInfo)?.let { latestWifiInfo = it }
                    }
                    coroutineScope.launch {
                        updateWifiMetrics()
                    }
                }

                override fun onLost(network: android.net.Network) {
                    val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                    if (activeCaps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) != true) {
                        latestWifiInfo = null
                    }
                    coroutineScope.launch {
                        updateWifiMetrics()
                    }
                }
            }
            networkCallback = callback
            cm.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            networkCallback = null
        }
    }

    override suspend fun startCollection() {
        isCollecting = true
        registerNetworkObserver()
        coroutineScope.launch {
            updateWifiMetrics()
            updateBluetoothPosture()
            updatePermissionPosture()
            startCellularTelemetry()
        }
    }

    private fun hasPhonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private var currentDisplayOverride: String? = null

    private fun startCellularTelemetry() {
        val tm = telephonyManager ?: return

        if (hasPhonePermission() && hasLocationPermission()) {
            try {
                telephonyCallback?.let {
                    try {
                        tm.unregisterTelephonyCallback(it)
                    } catch (_: Exception) {}
                    telephonyCallback = null
                }

                abstract class MultiTelephonyCallback : TelephonyCallback(), 
                    TelephonyCallback.CellInfoListener,
                    TelephonyCallback.DisplayInfoListener,
                    TelephonyCallback.SignalStrengthsListener

                telephonyCallback = object : MultiTelephonyCallback() {
                    override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                        coroutineScope.launch {
                            processCellInfo(cellInfo)
                        }
                    }

                    override fun onDisplayInfoChanged(telephonyDisplayInfo: android.telephony.TelephonyDisplayInfo) {
                        currentDisplayOverride = when (telephonyDisplayInfo.overrideNetworkType) {
                            android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> "5G NSA"
                            android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "5G+"
                            android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO,
                            android.telephony.TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> "LTE+"
                            else -> null
                        }
                        tm.allCellInfo?.let { processCellInfo(it) }
                    }

                    override fun onSignalStrengthsChanged(signalStrength: android.telephony.SignalStrength) {
                        coroutineScope.launch {
                            processSignalStrengths(signalStrength)
                        }
                    }
                }
                tm.registerTelephonyCallback(context.mainExecutor, telephonyCallback as TelephonyCallback)

                tm.allCellInfo?.let { cellInfo ->
                    processCellInfo(cellInfo)
                }
            } catch (_: SecurityException) {
                fallbackCellularMetrics()
            }
        } else {
            fallbackCellularMetrics()
        }
    }

    private fun processSignalStrengths(signalStrength: android.telephony.SignalStrength) {
        var rsrp: Int? = null
        var rsrq: Int? = null
        var rssnr: Int? = null
        var ssRsrp: Int? = null
        var ssRsrq: Int? = null
        var ssSinr: Int? = null
        var cqi: Int? = null

        for (strength in signalStrength.cellSignalStrengths) {
            if (strength is CellSignalStrengthNr) {
                ssRsrp = strength.ssRsrp.takeIf { it != CellInfo.UNAVAILABLE }
                ssRsrq = strength.ssRsrq.takeIf { it != CellInfo.UNAVAILABLE }
                ssSinr = strength.ssSinr.takeIf { it != CellInfo.UNAVAILABLE }
                cqi = strength.csiCqiTableIndex.takeIf { it != CellInfo.UNAVAILABLE }
            } else if (strength is CellSignalStrengthLte) {
                rsrp = strength.rsrp.takeIf { it != CellInfo.UNAVAILABLE }
                rsrq = strength.rsrq.takeIf { it != CellInfo.UNAVAILABLE }
                rssnr = strength.rssnr.takeIf { it != CellInfo.UNAVAILABLE }
                cqi = strength.cqi.takeIf { it != CellInfo.UNAVAILABLE }
            }
        }

        val current = _cellularMetrics.value
        val updatedRsrp = ssRsrp ?: rsrp ?: current.ssRsrp ?: current.rsrp
        val updatedSinr = ssSinr ?: rssnr ?: current.ssSinr ?: current.rssnr
        val updatedRsrq = ssRsrq ?: rsrq ?: current.ssRsrq ?: current.rsrq

        val hasEvidence = updatedRsrp != null && updatedSinr != null && updatedRsrq != null
        val isCongested = if (hasEvidence) {
            (updatedRsrp ?: -100) > -100 && ((updatedSinr ?: 10) < 5 || (updatedRsrq ?: 0) < -14)
        } else {
            false
        }

        _cellularMetrics.value = current.copy(
            rsrp = rsrp ?: current.rsrp,
            rsrq = rsrq ?: current.rsrq,
            rssnr = rssnr ?: current.rssnr,
            ssRsrp = ssRsrp ?: current.ssRsrp,
            ssRsrq = ssRsrq ?: current.ssRsrq,
            ssSinr = ssSinr ?: current.ssSinr,
            cqi = cqi ?: current.cqi,
            isCongested = isCongested,
            hasCongestionEvidence = hasEvidence
        )
    }

    private fun processCellInfo(cellInfoList: List<CellInfo>) {
        var rsrp: Int? = null
        var rsrq: Int? = null
        var rssnr: Int? = null
        var ssRsrp: Int? = null
        var ssRsrq: Int? = null
        var ssSinr: Int? = null
        var cqi: Int? = null
        var earfcn: Int? = null
        var nrarfcn: Int? = null
        var bands = mutableListOf<Int>()
        var bandwidthKhz: Int? = null
        var technology: String? = null
        var cellId: Long? = null
        var pci: Int? = null

        for (info in cellInfoList) {
            if (info.isRegistered) {
                if (info is CellInfoNr) {
                    val signalStrength = info.cellSignalStrength as? CellSignalStrengthNr
                    signalStrength?.let {
                        ssRsrp = it.ssRsrp.takeIf { v -> v != CellInfo.UNAVAILABLE }
                        ssRsrq = it.ssRsrq.takeIf { v -> v != CellInfo.UNAVAILABLE }
                        ssSinr = it.ssSinr.takeIf { v -> v != CellInfo.UNAVAILABLE }
                        cqi = it.csiCqiTableIndex.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    }
                    val identity = info.cellIdentity as? CellIdentityNr
                    identity?.let {
                        pci = it.pci.takeIf { v -> v != CellInfo.UNAVAILABLE }
                        cellId = it.nci.takeIf { v -> v != CellInfo.UNAVAILABLE_LONG }
                        nrarfcn = it.nrarfcn.takeIf { v -> v != CellInfo.UNAVAILABLE }
                        bands.addAll(it.bands.toList())
                    }
                    technology = currentDisplayOverride ?: "5G SA"
                } else if (info is CellInfoLte) {
                    val signalStrength = info.cellSignalStrength
                    rsrp = signalStrength.rsrp.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    rsrq = signalStrength.rsrq.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    rssnr = signalStrength.rssnr.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    cqi = signalStrength.cqi.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    
                    val identity = info.cellIdentity
                    pci = identity.pci.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    cellId = identity.ci.takeIf { v -> v != CellInfo.UNAVAILABLE }?.toLong()
                    earfcn = identity.earfcn.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    bandwidthKhz = identity.bandwidth.takeIf { v -> v != CellInfo.UNAVAILABLE }
                    bands.addAll(identity.bands.toList())
                    technology = currentDisplayOverride ?: "LTE"
                }
            }
        }

        val operatorName = telephonyManager?.networkOperatorName?.takeIf { it.isNotBlank() }

        // 3GPP congestion inference is only available when all required
        // measurements are exposed by the platform. Missing values remain
        // unknown instead of being converted into nominal signal values.
        val effectiveRsrp = ssRsrp ?: rsrp
        val effectiveSinr = ssSinr ?: rssnr
        val effectiveRsrq = ssRsrq ?: rsrq
        val hasCongestionEvidence = effectiveRsrp != null && effectiveSinr != null && effectiveRsrq != null
        val isCongested = if (effectiveRsrp != null && effectiveSinr != null && effectiveRsrq != null) {
            effectiveRsrp > -100 && (effectiveSinr < 5 || effectiveRsrq < -14)
        } else {
            false
        }

        val newMetrics = CellularMetrics(
            rsrp = rsrp,
            rsrq = rsrq,
            rssnr = rssnr,
            ssRsrp = ssRsrp,
            ssRsrq = ssRsrq,
            ssSinr = ssSinr,
            cqi = cqi,
            earfcn = earfcn,
            nrarfcn = nrarfcn,
            bands = bands.distinct(),
            bandwidthKhz = bandwidthKhz,
            technology = technology ?: getNetworkTypeLabel(),
            displayNetworkType = currentDisplayOverride ?: technology ?: getNetworkTypeLabel(),
            operator = operatorName,
            cellId = cellId,
            pci = pci,
            isCongested = isCongested,
            hasCongestionEvidence = hasCongestionEvidence
        )
        _cellularMetrics.value = newMetrics
    }

    private fun fallbackCellularMetrics() {
        val operatorName = telephonyManager?.networkOperatorName?.takeIf { it.isNotBlank() }
        _cellularMetrics.value = CellularMetrics(
            technology = getNetworkTypeLabel(),
            displayNetworkType = getNetworkTypeLabel(),
            operator = operatorName
        )
    }

    private fun getNetworkTypeLabel(): String? {
        val tm = telephonyManager ?: return null
        return try {
            when (tm.dataNetworkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP,
                TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
                TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
                else -> null
            }
        } catch (_: SecurityException) {
            null
        }
    }

    private fun updateWifiMetrics() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isWifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true

        val wifiInfo = if (isWifi) {
            (caps?.transportInfo as? WifiInfo) ?: latestWifiInfo
        } else {
            null
        }

        if (isWifi) {
            val rawSsid = wifiInfo?.ssid?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                ?.removePrefix("\"")?.removeSuffix("\"")
            
            val redactedSsid = rawSsid?.let {
                if (it.length > 3) it.take(2) + "***" + it.takeLast(1) else "***"
            }

            val rssi = wifiInfo?.rssi?.takeIf { it in -120..0 }
                ?: caps?.signalStrength?.takeIf { it in -120..0 }
            val freq = wifiInfo?.frequency?.takeIf { it > 0 }
            val speed = wifiInfo?.linkSpeed?.takeIf { it > 0 }
                ?: (caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }?.let { it / 1000 })

            val securityLevel = if (wifiInfo != null) {
                when (wifiInfo.currentSecurityType) {
                    android.net.wifi.WifiInfo.SECURITY_TYPE_OPEN -> WifiSecurity.OPEN
                    android.net.wifi.WifiInfo.SECURITY_TYPE_WEP -> WifiSecurity.WEP
                    android.net.wifi.WifiInfo.SECURITY_TYPE_PSK -> WifiSecurity.WPA2
                    android.net.wifi.WifiInfo.SECURITY_TYPE_EAP,
                    android.net.wifi.WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> WifiSecurity.WPA_ENTERPRISE
                    android.net.wifi.WifiInfo.SECURITY_TYPE_SAE,
                    android.net.wifi.WifiInfo.SECURITY_TYPE_OWE -> WifiSecurity.WPA3
                    else -> WifiSecurity.UNKNOWN
                }
            } else {
                WifiSecurity.UNKNOWN
            }

            val isValidated = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val isCaptive = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true

            _wifiMetrics.value = WifiMetrics(
                rssi = rssi,
                frequency = freq,
                channel = freq?.let { wifiFrequencyToChannel(it) },
                linkSpeed = speed,
                ssid = redactedSsid ?: if (isWifi) "Wi-Fi Connected" else null
            )

            _privacyPosture.value = _privacyPosture.value.copy(
                wifiState = WifiPosture(
                    securityLevel = securityLevel,
                    validationState = if (isValidated) NetworkValidation.VALIDATED else NetworkValidation.UNKNOWN,
                    isCaptivePortal = isCaptive
                ),
                timestamp = Instant.now()
            )
        } else {
            _wifiMetrics.value = WifiMetrics()
            _privacyPosture.value = _privacyPosture.value.copy(
                wifiState = WifiPosture(
                    securityLevel = WifiSecurity.UNKNOWN,
                    validationState = NetworkValidation.UNKNOWN,
                    isCaptivePortal = false
                ),
                timestamp = Instant.now()
            )
        }
    }

    private fun updateBluetoothPosture() {
        val adapter: BluetoothAdapter? = bluetoothManager?.adapter
        val hasConnectPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
        val isEnabled = if (hasConnectPermission) {
            try {
                adapter?.isEnabled == true
            } catch (_: SecurityException) {
                false
            }
        } else {
            false
        }
        val isDiscoverable = if (hasConnectPermission) {
            try {
                adapter?.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE
            } catch (_: SecurityException) {
                false
            }
        } else {
            false
        }
        val isConnected = try {
            hasConnectPermission && isEnabled && (
                adapter?.getProfileConnectionState(android.bluetooth.BluetoothProfile.HEADSET) == BluetoothAdapter.STATE_CONNECTED ||
                adapter?.getProfileConnectionState(android.bluetooth.BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
            )
        } catch (_: SecurityException) {
            false
        }

        _bluetoothScanResults.value = BluetoothScanResults(
            deviceCount = null,
            isEnabled = isEnabled,
            isDiscoverable = isDiscoverable,
            isConnected = isConnected
        )

        val btPosture = BluetoothPosture(
            isEnabled = isEnabled,
            isDiscoverable = isDiscoverable,
            connectionState = when {
                !hasConnectPermission -> BluetoothConnectionState.UNKNOWN
                isConnected -> BluetoothConnectionState.CONNECTED
                else -> BluetoothConnectionState.DISCONNECTED
            },
            hasPermission = hasConnectPermission
        )

        _privacyPosture.value = _privacyPosture.value.copy(
            bluetoothState = btPosture,
            timestamp = Instant.now()
        )
    }

    private fun updatePermissionPosture() {
        val granted = mutableSetOf<Permission>()
        val required = setOf(
            Permission.INTERNET,
            Permission.ACCESS_NETWORK_STATE,
            Permission.ACCESS_WIFI_STATE,
            Permission.READ_PHONE_STATE,
            Permission.ACCESS_FINE_LOCATION,
            Permission.POST_NOTIFICATIONS
        )

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED) {
            granted.add(Permission.INTERNET)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_NETWORK_STATE) == PackageManager.PERMISSION_GRANTED) {
            granted.add(Permission.ACCESS_NETWORK_STATE)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_WIFI_STATE) == PackageManager.PERMISSION_GRANTED) {
            granted.add(Permission.ACCESS_WIFI_STATE)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            granted.add(Permission.READ_PHONE_STATE)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            granted.add(Permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            granted.add(Permission.POST_NOTIFICATIONS)
        }

        _privacyPosture.value = _privacyPosture.value.copy(
            permissionState = PermissionState(
                requiredPermissions = required,
                grantedPermissions = granted,
                lastCheckTime = Instant.now()
            )
        )
    }

    private fun wifiFrequencyToChannel(frequency: Int): Int {
        return when {
            frequency in 2412..2484 -> (frequency - 2412) / 5 + 1 // 2.4 GHz
            frequency in 5170..5825 -> (frequency - 5170) / 5 + 34 // 5 GHz
            frequency in 5945..7125 -> (frequency - 5940) / 5     // 6 GHz (Wi-Fi 6E)
            else -> 0
        }
    }

    override suspend fun stopCollection() {
        isCollecting = false

        telephonyCallback?.let { callback ->
            try {
                telephonyManager?.unregisterTelephonyCallback(callback)
            } catch (_: Exception) {}
            telephonyCallback = null
        }

        networkCallback?.let { callback ->
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                cm?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {}
            networkCallback = null
        }

        latestWifiInfo = null
        _cellularMetrics.value = CellularMetrics()
        _wifiMetrics.value = WifiMetrics()
    }
}
