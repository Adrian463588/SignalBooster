package com.signalbooster.app.presentation.crowdmode

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.RadioController
import com.signalbooster.app.domain.interfaces.RadioTelemetrySource
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.BandSteeringAction
import com.signalbooster.app.domain.models.BandSteeringAdvice
import com.signalbooster.app.domain.models.ConfidenceLevel
import com.signalbooster.app.domain.models.NetworkMode
import com.signalbooster.app.domain.models.RadioOperationResult
import com.signalbooster.app.domain.models.SettingsDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CrowdModeViewModel @Inject constructor(
    private val radioTelemetrySource: RadioTelemetrySource,
    private val radioController: RadioController
) : ViewModel() {

    private val _uiState = MutableStateFlow(CrowdModeUiState())
    val uiState: StateFlow<CrowdModeUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<CrowdModeEffect>(extraBufferCapacity = 1)
    val effects = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            radioTelemetrySource.startCollection()
        }
        observeRadioState()
        observeTelemetry()
    }

    fun rescanSpectrum() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            radioTelemetrySource.startCollection()
        }
    }

    private fun observeRadioState() {
        viewModelScope.launch {
            radioController.currentNetworkMode.collect { mode ->
                _uiState.update { it.copy(selectedNetworkMode = mode) }
            }
        }
        viewModelScope.launch {
            radioController.lockedBands.collect { bands ->
                _uiState.update { it.copy(lockedBands = bands) }
            }
        }
    }

    private fun observeTelemetry() {
        viewModelScope.launch {
            combine(
                radioTelemetrySource.wifiMetrics,
                radioTelemetrySource.cellularMetrics
            ) { wifi, cellular ->
                analyze(wifi, cellular)
            }.collect { analysis ->
                _uiState.update { current ->
                    current.copy(
                        cellularMetrics = analysis.cellularMetrics,
                        wifiMetrics = analysis.wifiMetrics,
                        congestionSeverity = analysis.congestionSeverity,
                        congestionSummary = analysis.congestionSummary,
                        bandSteeringAdvice = analysis.bandSteeringAdvice,
                        bandObservations = analysis.bandObservations,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun selectNetworkMode(mode: NetworkMode) {
        viewModelScope.launch {
            _uiState.update { it.copy(isOperatingRadio = true, lastOperationMessage = null) }
            when (val result = radioController.setNetworkMode(mode)) {
                is RadioOperationResult.Success -> {
                    _uiState.update { it.copy(isOperatingRadio = false, lastOperationMessage = result.message) }
                }
                is RadioOperationResult.HandOffRequired -> {
                    _uiState.update { it.copy(isOperatingRadio = false, lastOperationMessage = result.instructions) }
                    _effects.tryEmit(CrowdModeEffect.OpenSettings(result.destination))
                }
                is RadioOperationResult.Failed -> {
                    _uiState.update { it.copy(isOperatingRadio = false, lastOperationMessage = result.reason) }
                }
                RadioOperationResult.Unavailable -> {
                    _uiState.update { it.copy(isOperatingRadio = false, lastOperationMessage = "RAT locking unavailable on this device.") }
                }
            }
        }
    }

    fun toggleBandLock(bandNumber: Int) {
        viewModelScope.launch {
            val currentLocked = _uiState.value.lockedBands
            val newLocked = if (currentLocked.contains(bandNumber)) {
                currentLocked - bandNumber
            } else {
                currentLocked + bandNumber
            }
            when (val result = radioController.lockBands(newLocked, emptySet())) {
                is RadioOperationResult.Success -> {
                    _uiState.update { it.copy(lastOperationMessage = result.message) }
                }
                is RadioOperationResult.HandOffRequired -> {
                    _uiState.update { it.copy(lastOperationMessage = result.instructions) }
                    _effects.tryEmit(CrowdModeEffect.OpenSettings(result.destination))
                }
                else -> Unit
            }
        }
    }

    fun resetRadio() {
        viewModelScope.launch {
            _uiState.update { it.copy(isOperatingRadio = true) }
            when (val result = radioController.resetRadio()) {
                is RadioOperationResult.Success -> {
                    _uiState.update { it.copy(isOperatingRadio = false, lastOperationMessage = result.message) }
                }
                is RadioOperationResult.HandOffRequired -> {
                    _uiState.update { it.copy(isOperatingRadio = false, lastOperationMessage = result.instructions) }
                    _effects.tryEmit(CrowdModeEffect.OpenSettings(result.destination))
                }
                else -> {
                    _uiState.update { it.copy(isOperatingRadio = false) }
                }
            }
        }
    }

    fun openRadioInfo() {
        _effects.tryEmit(CrowdModeEffect.OpenSettings(SettingsDestination.RADIO_INFO))
    }

    fun openOperatorSettings() {
        _effects.tryEmit(CrowdModeEffect.OpenSettings(SettingsDestination.NETWORK_OPERATOR))
    }

    fun openWirelessSettings() {
        _effects.tryEmit(CrowdModeEffect.OpenSettings(SettingsDestination.WIRELESS))
    }

    private fun analyze(wifi: WifiMetrics, cellular: CellularMetrics): AnalysisResult {
        val rsrp = cellular.ssRsrp ?: cellular.rsrp
        val sinr = cellular.ssSinr ?: cellular.rssnr
        val rsrq = cellular.ssRsrq ?: cellular.rsrq
        val cqi = cellular.cqi
        val technology = cellular.displayNetworkType ?: cellular.technology

        val hasCellularEvidence = rsrp != null || sinr != null || rsrq != null || cellular.bands.isNotEmpty() || (cellular.technology != null && cellular.technology != "Unknown")
        val hasWifiEvidence = wifi.rssi != null || wifi.frequency != null || wifi.linkSpeed != null || wifi.ssid != null

        // 1. Congestion Severity Evaluation
        val severity: CongestionSeverity = when {
            !hasCellularEvidence && !hasWifiEvidence -> CongestionSeverity.AWAITING_TELEMETRY
            cellular.hasCongestionEvidence && cellular.isCongested -> CongestionSeverity.SEVERE_CONGESTION
            sinr != null && sinr <= 2 -> CongestionSeverity.SEVERE_CONGESTION
            rsrq != null && rsrq <= -15 -> CongestionSeverity.SEVERE_CONGESTION
            cqi != null && cqi <= 3 -> CongestionSeverity.SEVERE_CONGESTION
            sinr != null && sinr in 3..7 -> CongestionSeverity.MODERATE_CONGESTION
            rsrq != null && rsrq in -14..-12 -> CongestionSeverity.MODERATE_CONGESTION
            cqi != null && cqi in 4..6 -> CongestionSeverity.MODERATE_CONGESTION
            rsrp != null && rsrp < -115 -> CongestionSeverity.WEAK_COVERAGE
            hasWifiEvidence && (wifi.frequency != null && wifi.frequency < 3000) && (wifi.rssi ?: -100) < -70 -> CongestionSeverity.MODERATE_CONGESTION
            else -> CongestionSeverity.OPTIMAL
        }

        val summary = when (severity) {
            CongestionSeverity.SEVERE_CONGESTION -> "High radio interference & PRB saturation detected. Carrier capacity is constrained by crowd density."
            CongestionSeverity.MODERATE_CONGESTION -> "Moderate channel congestion observed. Signal quality is degrading under radio load."
            CongestionSeverity.WEAK_COVERAGE -> "Serving cell signal is near edge boundary. Low RSRP may cause sudden disconnects."
            CongestionSeverity.OPTIMAL -> if (hasWifiEvidence && !hasCellularEvidence) "Wi-Fi link operating in nominal quality ranges." else "Serving radio carriers operating in nominal quality ranges."
            CongestionSeverity.AWAITING_TELEMETRY -> "Awaiting active cellular or Wi-Fi telemetry observations."
        }

        // 2. Band Steering Advice
        val advice = when {
            technology?.contains("5G", ignoreCase = true) == true && (severity == CongestionSeverity.SEVERE_CONGESTION || severity == CongestionSeverity.MODERATE_CONGESTION) -> {
                BandSteeringAdvice(
                    currentRat = technology,
                    recommendedRat = "Force LTE Only (4G)",
                    targetBand = "LTE High Band (B1/B3/B40)",
                    reason = "5G NSA is congested (SINR ${sinr ?: "low"} dB, RSRQ ${rsrq ?: "poor"} dB). Locking to LTE Only prevents 5G anchor stalls.",
                    confidence = ConfidenceLevel.HIGH,
                    actionType = BandSteeringAction.FORCE_LTE
                )
            }
            wifi.frequency != null && wifi.frequency < 3000 -> {
                BandSteeringAdvice(
                    currentRat = "2.4 GHz Wi-Fi",
                    recommendedRat = "5 GHz Wi-Fi or Mobile Data",
                    targetBand = "5 GHz (Ch 36-165) / 6 GHz",
                    reason = "2.4 GHz spectrum experiences high contention in crowded areas. Steering to 5 GHz AP improves throughput and jitter.",
                    confidence = ConfidenceLevel.HIGH,
                    actionType = BandSteeringAction.OPEN_WIRELESS_SETTINGS
                )
            }
            wifi.frequency != null && wifi.frequency >= 5000 -> {
                BandSteeringAdvice(
                    currentRat = if (wifi.frequency >= 5945) "Wi-Fi 6E (6 GHz)" else "Wi-Fi 5/6 (5 GHz)",
                    recommendedRat = "Active High-Band WLAN",
                    targetBand = "${wifi.frequency} MHz (${wifi.channel?.let { "Ch $it" } ?: "Wideband"})",
                    reason = "Connected to high-bandwidth channel with minimal co-channel interference. Link speed (${wifi.linkSpeed ?: "--"} Mbps) is optimal.",
                    confidence = ConfidenceLevel.HIGH,
                    actionType = BandSteeringAction.NONE
                )
            }
            else -> null
        }

        // 3. Band Observations list
        val observations = buildList {
            if (hasCellularEvidence) {
                val bandStr = if (cellular.bands.isNotEmpty()) "Bands: " + cellular.bands.joinToString(", ", prefix = "B") else "Primary Serving Cell"
                add(
                    BandObservation(
                        bandName = "${technology ?: "Cellular"} ($bandStr)",
                        frequencyMhz = cellular.bandwidthKhz?.let { it / 1000 },
                        channel = cellular.pci ?: cellular.earfcn ?: cellular.nrarfcn,
                        signalRssi = rsrp,
                        congestionRisk = when (severity) {
                            CongestionSeverity.SEVERE_CONGESTION -> "HIGH CONGESTION"
                            CongestionSeverity.MODERATE_CONGESTION -> "MODERATE"
                            CongestionSeverity.WEAK_COVERAGE -> "WEAK SIGNAL"
                            else -> "CLEAR"
                        },
                        recommendation = if (severity == CongestionSeverity.SEVERE_CONGESTION) {
                            "Lock to LTE Only or switch to high capacity mid-band (B3/B40) via RadioInfo."
                        } else {
                            "Serving sector quality nominal."
                        }
                    )
                )
            }
            if (hasWifiEvidence) {
                val wifiFreqStr = wifi.frequency?.let {
                    when {
                        it >= 5945 -> "Wi-Fi 6E (6 GHz)"
                        it >= 5000 -> "Wi-Fi 5/6 (5 GHz)"
                        else -> "Wi-Fi 4 (2.4 GHz)"
                    }
                } ?: "Wi-Fi"
                add(
                    BandObservation(
                        bandName = "$wifiFreqStr - ${wifi.ssid ?: "Connected"}",
                        frequencyMhz = wifi.frequency,
                        channel = wifi.channel,
                        signalRssi = wifi.rssi,
                        congestionRisk = if (wifi.frequency != null && wifi.frequency < 3000) "HIGH INTERFERENCE" else "LOW RISK",
                        recommendation = if (wifi.frequency != null && wifi.frequency < 3000) "Steer connection to 5 GHz AP." else "5 GHz link speed nominal."
                    )
                )
            }
        }

        return AnalysisResult(
            cellularMetrics = cellular,
            wifiMetrics = wifi,
            congestionSeverity = severity,
            congestionSummary = summary,
            bandSteeringAdvice = advice,
            bandObservations = observations
        )
    }

    private data class AnalysisResult(
        val cellularMetrics: CellularMetrics,
        val wifiMetrics: WifiMetrics,
        val congestionSeverity: CongestionSeverity,
        val congestionSummary: String,
        val bandSteeringAdvice: BandSteeringAdvice?,
        val bandObservations: List<BandObservation>
    )
}

sealed interface CrowdModeEffect {
    data class OpenSettings(val destination: SettingsDestination) : CrowdModeEffect
}

enum class CongestionSeverity {
    SEVERE_CONGESTION,
    MODERATE_CONGESTION,
    WEAK_COVERAGE,
    OPTIMAL,
    AWAITING_TELEMETRY
}

data class CrowdModeUiState(
    val isLoading: Boolean = false,
    val isOperatingRadio: Boolean = false,
    val lastOperationMessage: String? = null,
    val selectedNetworkMode: NetworkMode = NetworkMode.AUTOMATIC,
    val lockedBands: Set<Int> = emptySet(),
    val cellularMetrics: CellularMetrics = CellularMetrics(),
    val wifiMetrics: WifiMetrics = WifiMetrics(),
    val congestionSeverity: CongestionSeverity = CongestionSeverity.AWAITING_TELEMETRY,
    val congestionSummary: String = "Awaiting active cellular or Wi-Fi telemetry observations.",
    val bandSteeringAdvice: BandSteeringAdvice? = null,
    val bandObservations: List<BandObservation> = emptyList()
)

data class BandObservation(
    val bandName: String,
    val frequencyMhz: Int?,
    val channel: Int?,
    val signalRssi: Int?,
    val congestionRisk: String,
    val recommendation: String
)
