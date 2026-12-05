package com.signalbooster.app.testdoubles

import com.signalbooster.app.domain.interfaces.BluetoothScanResults
import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.InterferenceClassifier
import com.signalbooster.app.domain.interfaces.RadioTelemetrySource
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.BleCorroborationState
import com.signalbooster.app.domain.models.BluetoothConnectionState
import com.signalbooster.app.domain.models.BluetoothPosture
import com.signalbooster.app.domain.models.CellularPosture
import com.signalbooster.app.domain.models.ConfidenceLevel
import com.signalbooster.app.domain.models.InterferenceConfidence
import com.signalbooster.app.domain.models.InterferenceTier
import com.signalbooster.app.domain.models.NetworkValidation
import com.signalbooster.app.domain.models.PermissionState
import com.signalbooster.app.domain.models.PrivacyPosture
import com.signalbooster.app.domain.models.WifiPosture
import com.signalbooster.app.domain.models.WifiSecurity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

class FakeRadioTelemetrySource : RadioTelemetrySource {
    private val _posture = MutableStateFlow(
        PrivacyPosture(
            bluetoothState = BluetoothPosture(
                isEnabled = true,
                isDiscoverable = false,
                connectionState = BluetoothConnectionState.DISCONNECTED
            ),
            wifiState = WifiPosture(
                securityLevel = WifiSecurity.WPA2,
                validationState = NetworkValidation.VALIDATED,
                isCaptivePortal = false
            ),
            cellularState = CellularPosture(
                availabilityChanges = emptyList(),
                multiSignalAnomalies = emptyList()
            ),
            permissionState = PermissionState(
                requiredPermissions = emptySet(),
                grantedPermissions = emptySet(),
                lastCheckTime = Instant.now()
            ),
            bleCorroboration = BleCorroborationState(
                isEnabled = false,
                isActive = false,
                peerCount = 0,
                uptimeSeconds = 0
            )
        )
    )
    override val privacyPosture: Flow<PrivacyPosture> = _posture.asStateFlow()

    private val _cellular = MutableStateFlow(CellularMetrics(rsrp = -75, operator = "TestNet"))
    override val cellularMetrics: Flow<CellularMetrics> = _cellular.asStateFlow()

    private val _wifi = MutableStateFlow(WifiMetrics(rssi = -55, ssid = "TestWiFi"))
    override val wifiMetrics: Flow<WifiMetrics> = _wifi.asStateFlow()

    private val _bluetooth = MutableStateFlow(BluetoothScanResults(deviceCount = 3, isEnabled = true))
    override val bluetoothScanResults: Flow<BluetoothScanResults> = _bluetooth.asStateFlow()

    fun emitCellularMetrics(metrics: CellularMetrics) {
        _cellular.value = metrics
    }

    fun emitWifiMetrics(metrics: WifiMetrics) {
        _wifi.value = metrics
    }

    override suspend fun startCollection() {}
    override suspend fun stopCollection() {}
}

class FakeInterferenceClassifier : InterferenceClassifier {
    private val _confidence = MutableStateFlow(
        InterferenceConfidence(
            tier = InterferenceTier.NORMAL_OR_UNKNOWN,
            reason = "Radio baselines operating in nominal range",
            observations = emptyList(),
            confidence = ConfidenceLevel.HIGH,
            limitation = "Passive heuristics only"
        )
    )
    override val interferenceConfidence: Flow<InterferenceConfidence> = _confidence.asStateFlow()

    var wasBaselinesCleared: Boolean = false

    override suspend fun classifyInterference(
        cellularMetrics: CellularMetrics?,
        wifiMetrics: WifiMetrics?
    ): InterferenceConfidence = _confidence.value

    override suspend fun updateBaseline(cellularMetrics: CellularMetrics?, wifiMetrics: WifiMetrics?) {}

    override suspend fun clearBaselines() {
        wasBaselinesCleared = true
    }
}

class FakePermissionChecker(
    var grantedPermissions: Set<com.signalbooster.app.domain.models.Permission> = setOf(
        com.signalbooster.app.domain.models.Permission.READ_PHONE_STATE,
        com.signalbooster.app.domain.models.Permission.ACCESS_FINE_LOCATION,
        com.signalbooster.app.domain.models.Permission.ACCESS_WIFI_STATE
    )
) : com.signalbooster.app.domain.interfaces.PermissionChecker {
    override fun isPermissionGranted(permission: com.signalbooster.app.domain.models.Permission): Boolean {
        return grantedPermissions.contains(permission)
    }
}

class FakeRadioController : com.signalbooster.app.domain.interfaces.RadioController {
    private val _currentMode = MutableStateFlow(com.signalbooster.app.domain.models.NetworkMode.AUTOMATIC)
    override val currentNetworkMode: Flow<com.signalbooster.app.domain.models.NetworkMode> = _currentMode.asStateFlow()

    private val _lockedBands = MutableStateFlow<Set<Int>>(emptySet())
    override val lockedBands: Flow<Set<Int>> = _lockedBands.asStateFlow()

    var lastModeSet: com.signalbooster.app.domain.models.NetworkMode? = null
    var lastResetCalled: Boolean = false

    override suspend fun setNetworkMode(mode: com.signalbooster.app.domain.models.NetworkMode): com.signalbooster.app.domain.models.RadioOperationResult {
        lastModeSet = mode
        _currentMode.value = mode
        return com.signalbooster.app.domain.models.RadioOperationResult.Success("Mode applied: ${mode.title}")
    }

    override suspend fun lockBands(lteBands: Set<Int>, nrBands: Set<Int>): com.signalbooster.app.domain.models.RadioOperationResult {
        _lockedBands.value = lteBands + nrBands
        return com.signalbooster.app.domain.models.RadioOperationResult.Success("Bands locked")
    }

    override suspend fun resetRadio(): com.signalbooster.app.domain.models.RadioOperationResult {
        lastResetCalled = true
        return com.signalbooster.app.domain.models.RadioOperationResult.Success("Radio reset")
    }

    override fun getAvailableCapabilities(): Set<com.signalbooster.app.domain.models.RadioCapability> {
        return setOf(
            com.signalbooster.app.domain.models.RadioCapability.RADIO_INFO_SECRET_MENU,
            com.signalbooster.app.domain.models.RadioCapability.SETTINGS_NETWORK_OPERATOR
        )
    }
}

class FakeConnectionStabilizer : com.signalbooster.app.domain.interfaces.ConnectionStabilizer {
    private val _status = MutableStateFlow(com.signalbooster.app.domain.models.KeepAliveStatus.STOPPED)
    override val stabilizerStatus: Flow<com.signalbooster.app.domain.models.KeepAliveStatus> = _status.asStateFlow()

    private val _lastPulse = MutableStateFlow<com.signalbooster.app.domain.models.KeepAlivePulse?>(null)
    override val lastPulse: Flow<com.signalbooster.app.domain.models.KeepAlivePulse?> = _lastPulse.asStateFlow()

    private val _pulseCount = MutableStateFlow(0L)
    override val pulseCount: Flow<Long> = _pulseCount.asStateFlow()

    var startStabilizerCalled = false
    var stopStabilizerCalled = false

    override suspend fun startStabilizer(adaptive: Boolean): Boolean {
        startStabilizerCalled = true
        _status.value = com.signalbooster.app.domain.models.KeepAliveStatus.ACTIVE
        return true
    }

    override suspend fun stopStabilizer() {
        stopStabilizerCalled = true
        _status.value = com.signalbooster.app.domain.models.KeepAliveStatus.STOPPED
    }

    override suspend fun triggerImmediatePulse(): com.signalbooster.app.domain.models.KeepAlivePulse {
        _pulseCount.value += 1
        val pulse = com.signalbooster.app.domain.models.KeepAlivePulse(
            latencyMs = 25L,
            isSuccess = true,
            pulseCount = _pulseCount.value,
            transport = com.signalbooster.app.domain.models.Transport.CELLULAR
        )
        _lastPulse.value = pulse
        return pulse
    }

    fun emitStatus(status: com.signalbooster.app.domain.models.KeepAliveStatus) {
        _status.value = status
    }

    fun emitPulse(pulse: com.signalbooster.app.domain.models.KeepAlivePulse) {
        _lastPulse.value = pulse
        _pulseCount.value = pulse.pulseCount
    }
}



