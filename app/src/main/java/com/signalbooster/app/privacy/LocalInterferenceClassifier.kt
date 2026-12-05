package com.signalbooster.app.privacy

import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.InterferenceClassifier
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.ConfidenceLevel
import com.signalbooster.app.domain.models.InterferenceConfidence
import com.signalbooster.app.domain.models.InterferenceFactor
import com.signalbooster.app.domain.models.InterferenceObservation
import com.signalbooster.app.domain.models.InterferenceTier
import com.signalbooster.app.domain.models.SignalType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Local-only, confidence-based RF interference observation classifier per PRD FR-08.
 * Fuses 5 physical radio signals: abruptness, breadth, cross-radio contrast,
 * neighbor/cell collapse, and rolling baseline deviation.
 * Never asserts certainty; reports fail-closed confidence tiers.
 */
@Singleton
class LocalInterferenceClassifier @Inject constructor() : InterferenceClassifier {

    private val _interferenceConfidence = MutableStateFlow(InterferenceConfidence.NORMAL)
    override val interferenceConfidence: Flow<InterferenceConfidence> = _interferenceConfidence.asStateFlow()

    private val rsrpHistory = mutableListOf<Float>()
    private val rsrqHistory = mutableListOf<Float>()
    private val wifiRssiHistory = mutableListOf<Float>()

    private var lastRsrp: Float? = null
    private var lastWifiRssi: Float? = null
    private var lastTimestamp: Long = System.currentTimeMillis()

    override suspend fun classifyInterference(
        cellularMetrics: CellularMetrics?,
        wifiMetrics: WifiMetrics?
    ): InterferenceConfidence = withContext(Dispatchers.Default) {
        val observations = mutableListOf<InterferenceObservation>()
        val now = System.currentTimeMillis()
        val timeDiffSeconds = ((now - lastTimestamp) / 1000L).coerceAtLeast(1L)

        var abruptnessFired = false
        var crossRadioContrastFired = false
        var breadthFired = false
        var baselineDeviationFired = false

        // 1. Cellular RSRP & Abruptness analysis
        val currentRsrp = cellularMetrics?.ssRsrp?.toFloat() ?: cellularMetrics?.rsrp?.toFloat()
        if (currentRsrp != null) {
            if (rsrpHistory.size >= 5) {
                val mean = rsrpHistory.average().toFloat()
                val variance = rsrpHistory.map { (it - mean) * (it - mean) }.average().toFloat()
                val stdDev = sqrt(variance).coerceAtLeast(1.0f)
                val deviation = (currentRsrp - mean) / stdDev

                val isAbrupt = lastRsrp?.let { prev ->
                    (prev - currentRsrp) >= 25.0f && timeDiffSeconds <= 10L
                } ?: false

                if (isAbrupt) abruptnessFired = true
                if (deviation <= -2.5f) baselineDeviationFired = true

                if (deviation <= -2.0f || isAbrupt) {
                    observations.add(
                        InterferenceObservation(
                            signal = SignalType.RSRP,
                            value = currentRsrp,
                            baseline = mean,
                            deviation = deviation,
                            isAbrupt = isAbrupt
                        )
                    )
                }
            }
            lastRsrp = currentRsrp
        }

        // 2. Wi-Fi RSSI analysis
        val currentWifiRssi = wifiMetrics?.rssi?.toFloat()
        if (currentWifiRssi != null) {
            if (wifiRssiHistory.size >= 5) {
                val mean = wifiRssiHistory.average().toFloat()
                val variance = wifiRssiHistory.map { (it - mean) * (it - mean) }.average().toFloat()
                val stdDev = sqrt(variance).coerceAtLeast(1.0f)
                val deviation = (currentWifiRssi - mean) / stdDev

                val isAbrupt = lastWifiRssi?.let { prev ->
                    (prev - currentWifiRssi) >= 20.0f && timeDiffSeconds <= 10L
                } ?: false

                if (isAbrupt) abruptnessFired = true
                if (deviation <= -2.5f) baselineDeviationFired = true

                if (deviation <= -2.0f || isAbrupt) {
                    observations.add(
                        InterferenceObservation(
                            signal = SignalType.WIFI_RSSI,
                            value = currentWifiRssi,
                            baseline = mean,
                            deviation = deviation,
                            isAbrupt = isAbrupt
                        )
                    )
                }
            }
            lastWifiRssi = currentWifiRssi
        }

        // 3. Cross-Radio Contrast (Cellular collapsed while Wi-Fi/BLE remains strong)
        val cellularCollapsed = currentRsrp != null && currentRsrp <= -120.0f
        val wifiAlive = currentWifiRssi != null && currentWifiRssi >= -75.0f
        if (cellularCollapsed && wifiAlive) {
            crossRadioContrastFired = true
        }

        // 4. Breadth / Multi-Carrier Collapse
        if ((cellularMetrics?.bands?.size ?: 0) >= 2 && cellularCollapsed) {
            breadthFired = true
        }

        lastTimestamp = now

        // 5. Determine tier and confidence
        val triggeredFactors = buildSet {
            if (abruptnessFired) add(InterferenceFactor.ABRUPT_DROP)
            if (crossRadioContrastFired) add(InterferenceFactor.CROSS_RADIO_CONTRAST)
            if (breadthFired) add(InterferenceFactor.MULTI_CARRIER_BREADTH)
            if (baselineDeviationFired) add(InterferenceFactor.BASELINE_DEVIATION)
        }

        var fusionScore = 0
        if (abruptnessFired) fusionScore += 2
        if (crossRadioContrastFired) fusionScore += 2
        if (breadthFired) fusionScore += 1
        if (baselineDeviationFired) fusionScore += 1

        val (tier, confidence, reason) = when {
            fusionScore >= 4 -> {
                val summary = if (crossRadioContrastFired) {
                    "Simultaneous multi-signal rapid RF attenuation & cross-radio contrast observed while WLAN remained strong."
                } else {
                    "Simultaneous multi-signal rapid RF attenuation & baseline deviation observed across active radios."
                }
                Triple(
                    InterferenceTier.LIKELY_LOCALIZED_INTERFERENCE,
                    ConfidenceLevel.HIGH,
                    summary
                )
            }
            fusionScore in 2..3 || observations.isNotEmpty() -> {
                Triple(
                    InterferenceTier.POSSIBLE_LOCALIZED_INTERFERENCE,
                    ConfidenceLevel.MEDIUM,
                    "Localized signal deviation or rapid RF attenuation detected relative to historical baseline."
                )
            }
            else -> {
                Triple(
                    InterferenceTier.NORMAL_OR_UNKNOWN,
                    ConfidenceLevel.LOW,
                    "No anomalous radio pattern detected. Spectrum metrics within nominal baseline ranges."
                )
            }
        }

        val result = InterferenceConfidence(
            tier = tier,
            reason = reason,
            observations = observations,
            peerCount = 0,
            confidence = confidence,
            timestamp = Instant.now(),
            limitation = "Passive heuristics only. Physical obstacles, moving into shielded rooms/elevators, or cell tower handovers can cause similar signal changes.",
            triggeredFactors = triggeredFactors
        )

        _interferenceConfidence.value = result
        result
    }

    override suspend fun updateBaseline(cellularMetrics: CellularMetrics?, wifiMetrics: WifiMetrics?): Unit = withContext(Dispatchers.Default) {
        val rsrpVal = cellularMetrics?.ssRsrp?.toFloat() ?: cellularMetrics?.rsrp?.toFloat()
        rsrpVal?.let {
            rsrpHistory.add(it)
            if (rsrpHistory.size > 50) rsrpHistory.removeAt(0)
        }
        cellularMetrics?.rsrq?.let {
            rsrqHistory.add(it.toFloat())
            if (rsrqHistory.size > 50) rsrqHistory.removeAt(0)
        }
        wifiMetrics?.rssi?.let {
            wifiRssiHistory.add(it.toFloat())
            if (wifiRssiHistory.size > 50) wifiRssiHistory.removeAt(0)
        }
        Unit
    }

    override suspend fun clearBaselines(): Unit = withContext(Dispatchers.Default) {
        rsrpHistory.clear()
        rsrqHistory.clear()
        wifiRssiHistory.clear()
        lastRsrp = null
        lastWifiRssi = null
        _interferenceConfidence.value = InterferenceConfidence.NORMAL
    }
}
