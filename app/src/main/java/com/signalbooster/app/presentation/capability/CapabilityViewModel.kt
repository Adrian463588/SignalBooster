package com.signalbooster.app.presentation.capability

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.signalbooster.app.domain.interfaces.PrivilegeGateway
import com.signalbooster.app.domain.models.CapabilityStatus
import com.signalbooster.app.domain.models.PrivilegedActionResult
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CapabilityViewModel @Inject constructor(
    private val privilegeGateway: PrivilegeGateway
) : ViewModel() {

    private val _uiState = MutableStateFlow(CapabilityUiState())
    val uiState: StateFlow<CapabilityUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            privilegeGateway.capabilityStatus.collect { status ->
                _uiState.update { it.copy(capabilityStatus = status) }
            }
        }
    }

    fun refreshCapabilities() {
        privilegeGateway.refreshCapabilities()
    }

    fun requestShizukuPermission() {
        val dispatched = privilegeGateway.requestShizukuPermission()
        if (!dispatched) {
            _uiState.update {
                it.copy(lastActionFeedback = "Start the Shizuku service first before requesting permission.")
            }
        }
    }

    fun executePrivilegedAction(action: PrivilegedRadioAction) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExecuting = true, lastActionFeedback = null) }
            val feedback = when (val result = privilegeGateway.executePrivilegedAction(action)) {
                is PrivilegedActionResult.Success -> result.message
                is PrivilegedActionResult.Failed -> "Failed: ${result.reason}"
                is PrivilegedActionResult.CapabilityUnavailable -> "Unavailable: ${result.reason}"
            }
            _uiState.update { it.copy(isExecuting = false, lastActionFeedback = feedback) }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(lastActionFeedback = null) }
    }
}

data class CapabilityUiState(
    val capabilityStatus: CapabilityStatus = CapabilityStatus.DEFAULT,
    val isExecuting: Boolean = false,
    val lastActionFeedback: String? = null
)
