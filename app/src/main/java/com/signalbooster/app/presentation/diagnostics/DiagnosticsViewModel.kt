package com.signalbooster.app.presentation.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.PermissionChecker
import com.signalbooster.app.domain.interfaces.ProbeType
import com.signalbooster.app.domain.interfaces.QualityProbe
import com.signalbooster.app.domain.interfaces.RadioTelemetrySource
import com.signalbooster.app.domain.interfaces.SettingsRepository
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.Permission
import com.signalbooster.app.domain.models.QualityMetrics
import com.signalbooster.app.domain.models.SignalQuality
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val radioTelemetrySource: RadioTelemetrySource,
    private val qualityProbe: QualityProbe,
    private val settingsRepository: SettingsRepository,
    private val permissionChecker: PermissionChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            radioTelemetrySource.cellularMetrics.collect { cellular ->
                _uiState.update { it.copy(cellularMetrics = cellular) }
            }
        }
        viewModelScope.launch {
            radioTelemetrySource.wifiMetrics.collect { wifi ->
                _uiState.update { it.copy(wifiMetrics = wifi) }
            }
        }
        refreshPermissionsAndTelemetry()
    }

    fun checkPermissions() {
        val phoneGranted = permissionChecker.isPermissionGranted(Permission.READ_PHONE_STATE)
        val locGranted = permissionChecker.isPermissionGranted(Permission.ACCESS_FINE_LOCATION) ||
                         permissionChecker.isPermissionGranted(Permission.ACCESS_COARSE_LOCATION)
        val hasCellular = phoneGranted && locGranted
        val hasWifi = permissionChecker.isPermissionGranted(Permission.ACCESS_WIFI_STATE)

        _uiState.update {
            it.copy(
                hasCellularPermissions = hasCellular,
                hasWifiPermissions = hasWifi
            )
        }
    }

    fun refreshPermissionsAndTelemetry() {
        checkPermissions()
        startTelemetry()
    }

    fun startTelemetry() {
        viewModelScope.launch {
            radioTelemetrySource.startCollection()
            _uiState.update { it.copy(isCollectingTelemetry = true) }
        }
    }

    fun stopTelemetry() {
        viewModelScope.launch {
            radioTelemetrySource.stopCollection()
            _uiState.update { it.copy(isCollectingTelemetry = false) }
        }
    }

    fun runProbe(probeType: ProbeType) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbing = true, lastProbeType = probeType) }
            var latestMetrics: QualityMetrics? = null
            try {
                val timeout = settingsRepository.probeTimeoutMs.first()
                val budget = settingsRepository.probeByteBudget.first()
                qualityProbe.startProbe(probeType, timeout, budget).collect { metrics ->
                    latestMetrics = metrics
                    _uiState.update { it.copy(qualityMetrics = metrics) }
                }
                val finalMetrics = latestMetrics
                if (finalMetrics != null && finalMetrics.hasMeasuredValues()) {
                    val entry = ProbeHistoryEntry(
                        probeType = probeType,
                        latencyRttMs = finalMetrics.latencyRttMs,
                        jitterMs = finalMetrics.jitterMs,
                        lossRatio = finalMetrics.lossRatio,
                        throughputMbps = finalMetrics.throughputMbps,
                        signalQuality = finalMetrics.signalQuality,
                        timestamp = finalMetrics.timestamp
                    )
                    _uiState.update { state ->
                        state.copy(
                            probeHistory = (listOf(entry) + state.probeHistory).take(MAX_PROBE_HISTORY)
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(isProbing = false) }
            }
        }
    }

    fun clearMetrics() {
        _uiState.update {
            it.copy(
                qualityMetrics = QualityMetrics(),
                lastProbeType = null,
                probeHistory = emptyList()
            )
        }
    }

    companion object {
        private const val MAX_PROBE_HISTORY = 10
    }
}

data class ProbeHistoryEntry(
    val probeType: ProbeType,
    val latencyRttMs: Int?,
    val jitterMs: Int?,
    val lossRatio: Float?,
    val throughputMbps: Float?,
    val signalQuality: SignalQuality?,
    val timestamp: Instant = Instant.now()
)

data class DiagnosticsUiState(
    val cellularMetrics: CellularMetrics = CellularMetrics(),
    val wifiMetrics: WifiMetrics = WifiMetrics(),
    val qualityMetrics: QualityMetrics = QualityMetrics(),
    val probeHistory: List<ProbeHistoryEntry> = emptyList(),
    val isCollectingTelemetry: Boolean = false,
    val isProbing: Boolean = false,
    val lastProbeType: ProbeType? = null,
    val hasCellularPermissions: Boolean = true,
    val hasWifiPermissions: Boolean = true
)