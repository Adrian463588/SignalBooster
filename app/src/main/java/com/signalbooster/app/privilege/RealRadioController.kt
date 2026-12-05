package com.signalbooster.app.privilege

import com.signalbooster.app.domain.interfaces.PrivilegeGateway
import com.signalbooster.app.domain.interfaces.RadioController
import com.signalbooster.app.domain.models.NetworkMode
import com.signalbooster.app.domain.models.PrivilegedActionResult
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import com.signalbooster.app.domain.models.RadioCapability
import com.signalbooster.app.domain.models.RadioOperationResult
import com.signalbooster.app.domain.models.SettingsDestination
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates cellular RAT selection, band filters, and radio refresh across Normal API,
 * Shizuku, and Root/Sui tiers without mutating confirmed state on unverified hand-offs.
 */
@Singleton
class RealRadioController @Inject constructor(
    private val privilegeGateway: PrivilegeGateway
) : RadioController {

    private val _currentNetworkMode = MutableStateFlow(NetworkMode.AUTOMATIC)
    override val currentNetworkMode: Flow<NetworkMode> = _currentNetworkMode.asStateFlow()

    private val _lockedBands = MutableStateFlow<Set<Int>>(emptySet())
    override val lockedBands: Flow<Set<Int>> = _lockedBands.asStateFlow()

    override suspend fun setNetworkMode(mode: NetworkMode): RadioOperationResult {
        return when (val result = privilegeGateway.setAllowedNetworkTypes(mode.bitmask)) {
            is PrivilegedActionResult.Success -> {
                _currentNetworkMode.value = mode
                RadioOperationResult.Success(result.message)
            }
            is PrivilegedActionResult.Failed -> {
                RadioOperationResult.Failed(result.reason)
            }
            is PrivilegedActionResult.CapabilityUnavailable -> {
                RadioOperationResult.HandOffRequired(
                    destination = SettingsDestination.RADIO_INFO,
                    instructions = "${result.reason} In Phone Info (*#*#4636#*#*), set Preferred Network Type to [${mode.radioInfoName}]."
                )
            }
        }
    }

    override suspend fun lockBands(lteBands: Set<Int>, nrBands: Set<Int>): RadioOperationResult {
        val combinedBands = lteBands + nrBands
        return when (val result = privilegeGateway.applyBandFilter(lteBands, nrBands)) {
            is PrivilegedActionResult.Success -> {
                _lockedBands.value = combinedBands
                RadioOperationResult.Success(result.message)
            }
            is PrivilegedActionResult.Failed -> {
                RadioOperationResult.Failed(result.reason)
            }
            is PrivilegedActionResult.CapabilityUnavailable -> {
                if (combinedBands.isEmpty() && _lockedBands.value.isEmpty()) {
                    RadioOperationResult.Success("No cellular band lock is active (Automatic).")
                } else {
                    RadioOperationResult.HandOffRequired(
                        destination = SettingsDestination.NETWORK_OPERATOR,
                        instructions = result.reason
                    )
                }
            }
        }
    }

    override suspend fun resetRadio(): RadioOperationResult {
        return when (val result = privilegeGateway.executePrivilegedAction(PrivilegedRadioAction.RESET_MODEM_RADIO)) {
            is PrivilegedActionResult.Success -> RadioOperationResult.Success(result.message)
            is PrivilegedActionResult.Failed -> RadioOperationResult.Failed(result.reason)
            is PrivilegedActionResult.CapabilityUnavailable -> {
                RadioOperationResult.HandOffRequired(
                    destination = SettingsDestination.WIRELESS,
                    instructions = "Toggle Airplane Mode briefly in Wireless Settings to force modem cell re-attachment."
                )
            }
        }
    }

    override fun getAvailableCapabilities(): Set<RadioCapability> {
        return setOf(
            RadioCapability.RADIO_INFO_SECRET_MENU,
            RadioCapability.SETTINGS_NETWORK_OPERATOR,
            RadioCapability.WIFI_NETWORK_SUGGESTION
        )
    }

    suspend fun getVerifiedCapabilities(): Set<RadioCapability> {
        val support = privilegeGateway.capabilityStatus.first().deviceSupport
        return buildSet {
            addAll(getAvailableCapabilities())
            if (support.isShizukuRunning && support.isShizukuAuthorized) {
                add(RadioCapability.SHIZUKU_ALLOWED_NETWORK_TYPES)
            }
            if (support.isRootAvailable) {
                add(RadioCapability.ROOT_MODEM_BAND_LOCK)
            }
        }
    }
}
