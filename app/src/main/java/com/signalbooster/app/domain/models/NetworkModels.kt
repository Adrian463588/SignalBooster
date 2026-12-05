package com.signalbooster.app.domain.models

import java.time.Instant

/**
 * Domain contract for network state snapshot.
 * Framework-independent representation of network state.
 */
data class NetworkSnapshot(
    val transport: Transport,
    val validation: NetworkValidation,
    val isMetered: Boolean,
    val isCaptivePortal: Boolean,
    val isVpnActive: Boolean,
    val identifiers: NetworkIdentifiers? = null,
    val gatewayAddress: String? = null,
    val dnsServers: List<String> = emptyList(),
    val interfaceName: String? = null,
    val mtu: Int? = null,
    val isGatewayReachable: Boolean? = null,
    val timestamp: Instant = Instant.now(),
    val availability: DataAvailability = DataAvailability.INSUFFICIENT_DATA
) {
    companion object {
        val EMPTY = NetworkSnapshot(
            transport = Transport.UNKNOWN,
            validation = NetworkValidation.UNKNOWN,
            isMetered = false,
            isCaptivePortal = false,
            isVpnActive = false
        )
    }
}

data class NetworkIdentifiers(
    val ssid: String? = null,
    val bssid: String? = null, // Redacted in UI for privacy
    val operatorName: String? = null,
    val operatorId: String? = null, // MCC-MNC
    val frequency: Int? = null,
    val channel: Int? = null
)

/**
 * Inferred spectrum and congestion state per Docs1.md & Docs2.md.
 */
enum class CongestionState {
    NOMINAL,
    WEAK_COVERAGE,
    SPECTRUM_CONGESTION,
    BUFFERBLOAT_DETECTED,
    UNKNOWN
}

/**
 * Recommended action type associated with band steering advice.
 */
enum class BandSteeringAction {
    FORCE_LTE,
    OPEN_WIRELESS_SETTINGS,
    NONE
}

/**
 * 4G vs 5G Band Steering & RAT transition recommendation per Docs1.md Section 11.
 */
data class BandSteeringAdvice(
    val currentRat: String,
    val recommendedRat: String,
    val targetBand: String? = null,
    val reason: String,
    val confidence: ConfidenceLevel,
    val actionType: BandSteeringAction = BandSteeringAction.NONE,
    val timestamp: Instant = Instant.now()
)

/**
 * Android Settings destination used for user-controlled network recovery.
 * The domain exposes a destination, not an Android Intent, so UI and platform
 * side effects remain outside the domain layer.
 */
enum class SettingsDestination {
    NETWORK_OPERATOR,
    WIFI,
    WIRELESS,
    RADIO_INFO
}

/**
 * Multi-stage recovery state machine states per Docs1.md lines 598-642.
 */
enum class RecoveryState {
    HEALTHY,
    DEGRADED,
    VERIFYING,
    RECOVERING,
    VALIDATING
}

/**
 * Network transport types.
 */
enum class Transport {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    UNKNOWN
}

/**
 * Network validation states.
 */
enum class NetworkValidation {
    VALIDATED,      // Internet is reachable and validated
    CAPTIVE_PORTAL, // Captive portal login page detected
    UNVALIDATED,    // Connected but not yet validated
    FAILED,         // Validation failed (no internet access)
    UNKNOWN
}

/**
 * Data availability states per AGENTS.md section 6.
 */
enum class DataAvailability {
    AVAILABLE,
    UNAVAILABLE,
    PERMISSION_REQUIRED,
    CAPABILITY_UNAVAILABLE,
    INSUFFICIENT_DATA,
    RUNNING,
    STOPPED,
    FAILED
}

/**
 * Quality metrics for network performance measurement.
 */
data class QualityMetrics(
    val latencyRttMs: Int? = null,
    val idleLatencyMs: Int? = null,
    val bufferbloatDeltaMs: Int? = null, // Loaded RTT - Idle RTT
    val jitterMs: Int? = null,
    val lossRatio: Float? = null, // 0.0 to 1.0
    val throughputMbps: Float? = null,
    val signalStrengthDbm: Int? = null,
    val signalQuality: SignalQuality? = null,
    val isGatewayReachable: Boolean? = null,
    val probeScope: ProbeScope = ProbeScope.UNKNOWN,
    val measurementConfidence: MeasurementConfidence = MeasurementConfidence.LOW,
    val timestamp: Instant = Instant.now()
) {
    /** Returns true only when at least one quality field came from a probe. */
    fun hasMeasuredValues(): Boolean =
        latencyRttMs != null || jitterMs != null || lossRatio != null ||
            throughputMbps != null || bufferbloatDeltaMs != null

    /**
     * Calculates a composite Quality of Experience score (0 - 100).
     *
     * Returns null when no measured quality value exists. An absent probe must
     * never be rendered as a fabricated score.
     */
    fun calculateQoEScore(): Int? {
        if (!hasMeasuredValues()) {
            return null
        }

        var score = 70.0
        
        latencyRttMs?.let { latency ->
            score += when {
                latency < 50 -> 15.0
                latency < 100 -> 10.0
                latency < 200 -> 0.0
                latency < 400 -> -15.0
                else -> -30.0
            }
        }
        
        jitterMs?.let { jitter ->
            score += when {
                jitter < 10 -> 5.0
                jitter < 30 -> 0.0
                jitter < 60 -> -5.0
                else -> -10.0
            }
        }
        
        lossRatio?.let { loss ->
            score += when {
                loss <= 0.01f -> 10.0
                loss <= 0.05f -> 0.0
                loss <= 0.15f -> -15.0
                else -> -30.0
            }
        }
        
        throughputMbps?.let { speed ->
            score += when {
                speed >= 25.0f -> 10.0
                speed >= 10.0f -> 5.0
                speed >= 2.0f -> 0.0
                else -> -10.0
            }
        }

        bufferbloatDeltaMs?.let { delta ->
            if (delta > 200) {
                score -= 15.0
            } else if (delta > 100) {
                score -= 5.0
            }
        }
        
        return score.toInt().coerceIn(0, 100)
    }
}

enum class SignalQuality {
    EXCELLENT,
    GOOD,
    FAIR,
    POOR,
    NONE
}

enum class ProbeScope {
    DNS,
    TCP,
    TLS,
    HTTP,
    THROUGHPUT,
    GATEWAY,
    UNKNOWN
}

enum class MeasurementConfidence {
    HIGH,
    MEDIUM,
    LOW
}

/**
 * Network recommendation per FR-04.
 */
data class NetworkRecommendation(
    val action: NetworkAction,
    val evidence: List<RecommendationEvidence>,
    val confidence: ConfidenceLevel,
    val limitation: String? = null,
    val timestamp: Instant = Instant.now()
)

enum class NetworkAction {
    STAY,
    TRY_ALTERNATIVE,
    OPEN_SETTINGS,
    RETRY_CONNECTION,
    SWITCH_TO_WIFI,
    SWITCH_TO_CELLULAR
}

data class RecommendationEvidence(
    val metric: String,
    val value: String,
    val impact: EvidenceImpact
)

enum class EvidenceImpact {
    POSITIVE,
    NEGATIVE,
    NEUTRAL
}

enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

/**
 * Allowlisted HTTP 204 probe endpoint metadata shared across Settings and probe engines.
 */
data class ProbeEndpointSpec(
    val url: String,
    val title: String,
    val provider: String,
    val description: String,
    val isRecommended: Boolean = false,
    val badge: String = "HTTP 204"
)

/**
 * Single authoritative allowlist for disclosed network quality and keep-alive probes.
 */
object AllowedProbeEndpoints {
    const val DEFAULT_URL = "https://connectivitycheck.gstatic.com/generate_204"

    val options: List<ProbeEndpointSpec> = listOf(
        ProbeEndpointSpec(
            url = DEFAULT_URL,
            title = "Google Global Anycast",
            provider = "Google Cloud CDN",
            description = "Zero-payload HTTP 204 validation. Fast global edge routing with minimal data usage.",
            isRecommended = true,
            badge = "RECOMMENDED"
        ),
        ProbeEndpointSpec(
            url = "https://www.google.com/generate_204",
            title = "Google Web Core",
            provider = "Google Edge",
            description = "Direct HTTP 204 ping to Google core web infrastructure.",
            badge = "LOW LATENCY"
        ),
        ProbeEndpointSpec(
            url = "https://1.1.1.1",
            title = "Cloudflare Privacy DNS",
            provider = "Cloudflare Anycast",
            description = "Privacy-first DNS edge probe endpoint with no client activity logging.",
            badge = "PRIVACY FIRST"
        ),
        ProbeEndpointSpec(
            url = "https://www.cloudflare.com/generate_204",
            title = "Cloudflare Edge Ping",
            provider = "Cloudflare CDN",
            description = "Independent Cloudflare 204 server for vendor-neutral connectivity testing.",
            badge = "INDEPENDENT"
        )
    )

    private val allowedUrls: Set<String> = options.map { it.url }.toSet()

    fun isAllowed(url: String): Boolean = url in allowedUrls

    fun resolveOrDefault(url: String): String = if (isAllowed(url)) url else DEFAULT_URL
}

private const val BITMASK_GPRS = 1L shl 0
private const val BITMASK_EDGE = 1L shl 1
private const val BITMASK_UMTS = 1L shl 2
private const val BITMASK_HSDPA = 1L shl 7
private const val BITMASK_HSUPA = 1L shl 8
private const val BITMASK_HSPA = 1L shl 9
private const val BITMASK_LTE = 1L shl 12
private const val BITMASK_HSPAP = 1L shl 14
private const val BITMASK_GSM = 1L shl 15
private const val BITMASK_LTE_CA = 1L shl 18
private const val BITMASK_NR = 1L shl 19

private const val BITMASK_WCDMA_FAMILY =
    BITMASK_UMTS or BITMASK_HSDPA or BITMASK_HSUPA or BITMASK_HSPA or BITMASK_HSPAP
private const val BITMASK_GSM_FAMILY = BITMASK_GSM or BITMASK_GPRS or BITMASK_EDGE
private const val BITMASK_LTE_FAMILY = BITMASK_LTE or BITMASK_LTE_CA
private const val BITMASK_ALL_FAMILY =
    BITMASK_NR or BITMASK_LTE_FAMILY or BITMASK_WCDMA_FAMILY or BITMASK_GSM_FAMILY

/**
 * Supported cellular RAT & network locking modes (Force LTE / 5G / Auto).
 */
enum class NetworkMode(
    val title: String,
    val subtitle: String,
    val radioInfoName: String,
    val bitmask: Long
) {
    AUTOMATIC(
        title = "Automatic (Default)",
        subtitle = "System auto-selects 5G / 4G / 3G / 2G based on operator policy",
        radioInfoName = "NR/LTE/GSM/WCDMA",
        bitmask = BITMASK_ALL_FAMILY
    ),
    LTE_ONLY(
        title = "Force LTE Only (4G)",
        subtitle = "Eliminates 5G NSA flapping & high jitter in crowded concerts / stadiums",
        radioInfoName = "LTE only",
        bitmask = BITMASK_LTE_FAMILY
    ),
    NR_ONLY(
        title = "Force 5G Only (NR SA)",
        subtitle = "Locks to pure 5G Standalone carriers for maximum throughput",
        radioInfoName = "NR only",
        bitmask = BITMASK_NR
    ),
    NR_LTE(
        title = "5G / 4G LTE Dynamic",
        subtitle = "Combines 5G & LTE while completely blocking 2G/3G legacy drops",
        radioInfoName = "NR/LTE",
        bitmask = BITMASK_NR or BITMASK_LTE_FAMILY
    ),
    WCDMA_ONLY(
        title = "3G (WCDMA) Only",
        subtitle = "Fallback for legacy rural areas or voice-only emergency zones",
        radioInfoName = "WCDMA only",
        bitmask = BITMASK_WCDMA_FAMILY
    ),
    GSM_ONLY(
        title = "2G (GSM) Only",
        subtitle = "Minimum power emergency voice fallback",
        radioInfoName = "GSM only",
        bitmask = BITMASK_GSM_FAMILY
    )
}

/**
 * Cellular frequency band definition for band locking & filtering.
 */
data class RadioBandInfo(
    val bandNumber: Int,
    val name: String,
    val frequencyMhz: Int,
    val is5gNr: Boolean = false,
    val duplexMode: String = "FDD"
)

/**
 * Result of a radio locking or steering operation.
 */
sealed interface RadioOperationResult {
    data class Success(val message: String) : RadioOperationResult
    data class HandOffRequired(val destination: SettingsDestination, val instructions: String) : RadioOperationResult
    data class Failed(val reason: String) : RadioOperationResult
    object Unavailable : RadioOperationResult
}

/**
 * Radio controller capability levels.
 */
enum class RadioCapability {
    RADIO_INFO_SECRET_MENU,
    SETTINGS_NETWORK_OPERATOR,
    SHIZUKU_ALLOWED_NETWORK_TYPES,
    ROOT_MODEM_BAND_LOCK,
    WIFI_NETWORK_SUGGESTION
}

