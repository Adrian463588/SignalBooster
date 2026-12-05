package com.signalbooster.app.domain.interfaces

import com.signalbooster.app.domain.models.CapabilityState
import com.signalbooster.app.domain.models.NetworkRecommendation
import com.signalbooster.app.domain.models.NetworkSnapshot
import com.signalbooster.app.domain.models.QualityMetrics
import com.signalbooster.app.domain.models.RecoveryState
import com.signalbooster.app.domain.models.SettingsDestination
import kotlinx.coroutines.flow.Flow

/**
 * Network monitoring interface.
 * Observes network changes and provides state snapshots.
 */
interface NetworkMonitor {
    /**
     * Current network snapshot observable.
     */
    val networkSnapshot: Flow<NetworkSnapshot>
    
    /**
     * Start monitoring network changes.
     * @return CapabilityState indicating if monitoring started successfully.
     */
    suspend fun startMonitoring(): CapabilityState
    
    /**
     * Stop monitoring network changes.
     */
    suspend fun stopMonitoring()
    
    /**
     * Check if monitoring is active.
     */
    fun isMonitoring(): Boolean
}

/**
 * Quality probing interface.
 * Runs bounded network probes to measure quality metrics.
 */
interface QualityProbe {
    /**
     * Start a bounded quality probe.
     * @param probeType Type of probe to run
     * @param timeoutMillis Maximum time for the probe
     * @param byteBudget Maximum bytes to use for throughput test
     * @return Flow of quality metrics as they become available
     */
    suspend fun startProbe(
        probeType: ProbeType,
        timeoutMillis: Long = 10000L,
        byteBudget: Long = 1048576L // 1 MB
    ): Flow<QualityMetrics>
    
    /**
     * Stop any ongoing probe.
     */
    suspend fun stopProbe()
}

enum class ProbeType {
    DNS,        // DNS resolution latency
    TCP,        // TCP connection latency
    HTTP,       // HTTP request/response latency & status
    THROUGHPUT, // Download speed (bounded by byte budget)
    GATEWAY     // Local hop / default router reachability
}

/**
 * Recovery coordination interface.
 * Manages network recovery actions and recommendations.
 */
interface RecoveryCoordinator {
    /**
     * Observable recovery state machine state.
     */
    val recoveryState: Flow<RecoveryState>

    /**
     * Attempt network recovery based on current state.
     * @param currentState Current network snapshot
     * @return Result of recovery attempt
     */
    suspend fun attemptRecovery(currentState: NetworkSnapshot): RecoveryResult
    
    /**
     * Get recommended action for current network state.
     */
    suspend fun getRecommendation(currentState: NetworkSnapshot, qualityMetrics: QualityMetrics? = null): NetworkRecommendation
}

enum class RecoveryResultStatus {
    SETTINGS_HANDOFF_READY,
    NO_ACTION_REQUIRED,
    FAILED,
    CAPABILITY_UNAVAILABLE
}

data class RecoveryResult(
    val status: RecoveryResultStatus,
    val actionTaken: String,
    val details: String? = null,
    val newState: NetworkSnapshot,
    val settingsDestination: SettingsDestination? = null
) {
    val isSuccessful: Boolean
        get() = status == RecoveryResultStatus.SETTINGS_HANDOFF_READY ||
            status == RecoveryResultStatus.NO_ACTION_REQUIRED
}

/**
 * Radio controller interface for RAT selection, band locking, and radio refresh per Docs1.md.
 */
interface RadioController {
    /**
     * Currently active or selected network mode.
     */
    val currentNetworkMode: Flow<com.signalbooster.app.domain.models.NetworkMode>

    /**
     * Currently locked LTE/NR bands (empty if automatic/all).
     */
    val lockedBands: Flow<Set<Int>>

    /**
     * Set or request cellular network mode (e.g. LTE Only, NR Only, Auto).
     */
    suspend fun setNetworkMode(mode: com.signalbooster.app.domain.models.NetworkMode): com.signalbooster.app.domain.models.RadioOperationResult

    /**
     * Lock cellular radio to specific LTE or 5G NR bands.
     */
    suspend fun lockBands(lteBands: Set<Int>, nrBands: Set<Int>): com.signalbooster.app.domain.models.RadioOperationResult

    /**
     * Reset cellular radio session to force cell re-attachment / tower refresh.
     */
    suspend fun resetRadio(): com.signalbooster.app.domain.models.RadioOperationResult

    /**
     * Get available capabilities on this device and privilege tier.
     */
    fun getAvailableCapabilities(): Set<com.signalbooster.app.domain.models.RadioCapability>
}

/**
 * Connection stabilizer and keep-alive engine interface per Docs1.md Section 3 & 5.
 */
interface ConnectionStabilizer {
    /**
     * Observable stabilizer status (STOPPED, ACTIVE, DEGRADED, RECOVERING).
     */
    val stabilizerStatus: Flow<com.signalbooster.app.domain.models.KeepAliveStatus>

    /**
     * Most recent keep-alive pulse record.
     */
    val lastPulse: Flow<com.signalbooster.app.domain.models.KeepAlivePulse?>

    /**
     * Total pulses transmitted since stabilizer started.
     */
    val pulseCount: Flow<Long>

    /**
     * Start the keep-alive stabilizer engine.
     */
    suspend fun startStabilizer(adaptive: Boolean = true): Boolean

    /**
     * Stop the keep-alive stabilizer engine.
     */
    suspend fun stopStabilizer()

    /**
     * Transmit an immediate single keep-alive pulse.
     */
    suspend fun triggerImmediatePulse(): com.signalbooster.app.domain.models.KeepAlivePulse
}


