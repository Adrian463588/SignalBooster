package com.signalbooster.app.testdoubles

import com.signalbooster.app.domain.interfaces.PrivilegeGateway
import com.signalbooster.app.domain.models.AllowlistedAction
import com.signalbooster.app.domain.models.CapabilityStatus
import com.signalbooster.app.domain.models.PrivilegedActionResult
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakePrivilegeGateway(
    var simulateSuccess: Boolean = true
) : PrivilegeGateway {
    private val _status = MutableStateFlow(CapabilityStatus.DEFAULT)
    override val capabilityStatus: Flow<CapabilityStatus> = _status.asStateFlow()

    var lastActionExecuted: PrivilegedRadioAction? = null
    var lastNetworkTypesBitmask: Long? = null
    var permissionRequestedCount: Int = 0
    var refreshCount: Int = 0

    override fun refreshCapabilities() {
        refreshCount += 1
    }

    override fun requestShizukuPermission(): Boolean {
        permissionRequestedCount += 1
        return simulateSuccess
    }

    override suspend fun isActionAvailable(action: AllowlistedAction): Boolean =
        _status.value.actions.contains(action)

    override suspend fun executePrivilegedAction(action: PrivilegedRadioAction): PrivilegedActionResult {
        lastActionExecuted = action
        return if (simulateSuccess) {
            PrivilegedActionResult.Success(action, "Executed $action successfully in fake.")
        } else {
            PrivilegedActionResult.CapabilityUnavailable(action, "Simulated failure/unavailable.")
        }
    }

    override suspend fun setAllowedNetworkTypes(bitmask: Long): PrivilegedActionResult {
        lastNetworkTypesBitmask = bitmask
        return if (simulateSuccess) {
            PrivilegedActionResult.Success(
                PrivilegedRadioAction.SET_RAT_BITMASK,
                "Applied bitmask $bitmask in fake."
            )
        } else {
            PrivilegedActionResult.CapabilityUnavailable(
                PrivilegedRadioAction.SET_RAT_BITMASK,
                "Simulated Shizuku/Root unavailable."
            )
        }
    }

    override suspend fun applyBandFilter(lteBands: Set<Int>, nrBands: Set<Int>): PrivilegedActionResult {
        return PrivilegedActionResult.CapabilityUnavailable(
            PrivilegedRadioAction.SET_RAT_BITMASK,
            "Band filter unsupported in fake."
        )
    }

    fun emitStatus(status: CapabilityStatus) {
        _status.value = status
    }
}
