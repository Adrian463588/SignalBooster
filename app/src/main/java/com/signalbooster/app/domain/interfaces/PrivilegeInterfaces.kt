package com.signalbooster.app.domain.interfaces

import com.signalbooster.app.domain.models.AllowlistedAction
import com.signalbooster.app.domain.models.CapabilityStatus
import com.signalbooster.app.domain.models.PrivilegedActionResult
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import kotlinx.coroutines.flow.Flow

/**
 * Privilege gateway interface per AGENTS.md section 5.
 * Manages Shizuku and root capability detection and typed, allowlisted execution.
 */
interface PrivilegeGateway {
    /**
     * Current capability status.
     */
    val capabilityStatus: Flow<CapabilityStatus>

    /**
     * Re-evaluates Shizuku, Sui, Root, and permission availability.
     */
    fun refreshCapabilities()

    /**
     * Prompts the user to grant Shizuku authorization when Shizuku is running.
     * Returns true if Shizuku is running and already granted or prompt was requested.
     */
    fun requestShizukuPermission(): Boolean

    /**
     * Check if a specific action is available.
     */
    suspend fun isActionAvailable(action: AllowlistedAction): Boolean

    /**
     * Executes an allowlisted privileged radio action (Shizuku / Root Sui).
     */
    suspend fun executePrivilegedAction(action: PrivilegedRadioAction): PrivilegedActionResult

    /**
     * Applies allowed cellular network types bitmask via Shizuku / Root telephony bridge.
     */
    suspend fun setAllowedNetworkTypes(bitmask: Long): PrivilegedActionResult

    /**
     * Applies chipset-verified cellular band filters via Root / Sui modem adapter.
     * Must fail closed on unsupported OEMs or missing root privileges.
     */
    suspend fun applyBandFilter(lteBands: Set<Int>, nrBands: Set<Int>): PrivilegedActionResult
}
