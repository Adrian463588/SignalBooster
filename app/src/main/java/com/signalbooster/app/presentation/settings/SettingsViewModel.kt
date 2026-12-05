package com.signalbooster.app.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.signalbooster.app.domain.interfaces.InterferenceClassifier
import com.signalbooster.app.domain.interfaces.PermissionChecker
import com.signalbooster.app.domain.interfaces.PrivilegeGateway
import com.signalbooster.app.domain.interfaces.RadioTelemetrySource
import com.signalbooster.app.domain.interfaces.SettingsRepository
import com.signalbooster.app.domain.models.AllowedProbeEndpoints
import com.signalbooster.app.domain.models.CapabilityStatus
import com.signalbooster.app.domain.models.Permission
import com.signalbooster.app.domain.models.PrivacyPosture
import com.signalbooster.app.domain.models.ProbeEndpointSpec
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

typealias ProbeEndpointOption = ProbeEndpointSpec

data class PermissionItemState(
    val permission: Permission,
    val title: String,
    val category: String,
    val description: String,
    val isGranted: Boolean
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val radioTelemetrySource: RadioTelemetrySource,
    private val privilegeGateway: PrivilegeGateway,
    private val interferenceClassifier: InterferenceClassifier,
    private val permissionChecker: PermissionChecker
) : ViewModel() {

    val availableEndpoints: List<ProbeEndpointSpec> = AllowedProbeEndpoints.options

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.probeTimeoutMs.collect { timeout ->
                _uiState.update { it.copy(probeTimeoutMs = timeout) }
            }
        }
        viewModelScope.launch {
            settingsRepository.probeByteBudget.collect { budget ->
                _uiState.update { it.copy(probeByteBudget = budget) }
            }
        }
        viewModelScope.launch {
            settingsRepository.probeEndpoint.collect { endpoint ->
                _uiState.update { it.copy(probeEndpoint = endpoint) }
            }
        }
        viewModelScope.launch {
            settingsRepository.isAdaptiveMonitoringEnabled.collect { adaptive ->
                _uiState.update { it.copy(isAdaptiveMonitoring = adaptive) }
            }
        }
        viewModelScope.launch {
            radioTelemetrySource.privacyPosture.collect { posture ->
                _uiState.update { it.copy(privacyPosture = posture) }
            }
        }
        viewModelScope.launch {
            privilegeGateway.capabilityStatus.collect { status ->
                _uiState.update { it.copy(capabilityStatus = status) }
            }
        }

        refreshPermissions()
    }

    fun refreshPermissions() {
        val permissions = listOf(
            PermissionItemState(
                permission = Permission.READ_PHONE_STATE,
                title = "Cellular Telephony",
                category = "Signal Metrics",
                description = "Required for RSRP, RSRQ, SINR, and carrier band reading.",
                isGranted = permissionChecker.isPermissionGranted(Permission.READ_PHONE_STATE)
            ),
            PermissionItemState(
                permission = Permission.ACCESS_FINE_LOCATION,
                title = "Radio Geometry",
                category = "Cell / Wi-Fi ID",
                description = "Required by Android OS to query active cell tower & Wi-Fi channel IDs.",
                isGranted = permissionChecker.isPermissionGranted(Permission.ACCESS_FINE_LOCATION)
            ),
            PermissionItemState(
                permission = Permission.ACCESS_WIFI_STATE,
                title = "Wi-Fi Telemetry",
                category = "WLAN Diagnostics",
                description = "Enables Wi-Fi RSSI, frequency (2.4/5/6 GHz), and link speed metrics.",
                isGranted = permissionChecker.isPermissionGranted(Permission.ACCESS_WIFI_STATE)
            ),
            PermissionItemState(
                permission = Permission.POST_NOTIFICATIONS,
                title = "Background Stabilizer",
                category = "Foreground Notification",
                description = "Enables Keep-Alive stabilizer status notification while in background.",
                isGranted = permissionChecker.isPermissionGranted(Permission.POST_NOTIFICATIONS)
            )
        )
        _uiState.update { it.copy(permissionItems = permissions) }
    }

    fun setProbeTimeout(timeoutMs: Long) {
        viewModelScope.launch {
            settingsRepository.setProbeTimeoutMs(timeoutMs)
        }
    }

    fun setByteBudget(budgetBytes: Long) {
        viewModelScope.launch {
            settingsRepository.setProbeByteBudget(budgetBytes)
        }
    }

    fun setProbeEndpoint(endpoint: String) {
        viewModelScope.launch {
            settingsRepository.setProbeEndpoint(endpoint)
        }
    }

    fun toggleAdaptiveMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAdaptiveMonitoringEnabled(enabled)
        }
    }

    fun wipeAllLocalData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isWipingData = true) }
            val success = settingsRepository.wipeLocalData()
            if (success) {
                interferenceClassifier.clearBaselines()
            }
            _uiState.update {
                it.copy(
                    isWipingData = false,
                    wipeMessage = if (success) "All local baselines and data successfully erased." else "Failed to erase data."
                )
            }
        }
    }

    fun clearWipeMessage() {
        _uiState.update { it.copy(wipeMessage = null) }
    }
}

data class SettingsUiState(
    val probeTimeoutMs: Long = 10000L,
    val probeByteBudget: Long = 1048576L,
    val probeEndpoint: String = AllowedProbeEndpoints.DEFAULT_URL,
    val isAdaptiveMonitoring: Boolean = true,
    val privacyPosture: PrivacyPosture = PrivacyPosture.DEFAULT,
    val capabilityStatus: CapabilityStatus = CapabilityStatus.DEFAULT,
    val permissionItems: List<PermissionItemState> = emptyList(),
    val isWipingData: Boolean = false,
    val wipeMessage: String? = null
)
