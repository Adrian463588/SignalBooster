package com.signalbooster.app.domain.models

import java.time.Instant

/**
 * Status of the connection keep-alive stabilizer engine per Docs1.md Section 3 & 5.
 */
enum class KeepAliveStatus {
    STOPPED,
    ACTIVE,
    DEGRADED,
    RECOVERING
}

/**
 * Snapshot of a single keep-alive pulse transmitted by the stabilizer.
 */
data class KeepAlivePulse(
    val timestamp: Instant = Instant.now(),
    val latencyMs: Long? = null,
    val isSuccess: Boolean = true,
    val pulseCount: Long = 0L,
    val transport: Transport = Transport.UNKNOWN,
    val consecutiveFailures: Int = 0
)

/**
 * Allowlisted privileged network operations for Shizuku and Root/Sui adapters per AGENTS.md Section 5.
 */
enum class PrivilegedRadioAction {
    RECONNECT_CELLULAR_DATA,
    RECONNECT_WIFI,
    RESET_MODEM_RADIO,
    SET_RAT_BITMASK
}

/**
 * Typed result of a privileged radio execution.
 */
sealed interface PrivilegedActionResult {
    data class Success(val action: PrivilegedRadioAction, val message: String) : PrivilegedActionResult
    data class Failed(val action: PrivilegedRadioAction, val reason: String) : PrivilegedActionResult
    data class CapabilityUnavailable(val action: PrivilegedRadioAction, val reason: String) : PrivilegedActionResult
}
