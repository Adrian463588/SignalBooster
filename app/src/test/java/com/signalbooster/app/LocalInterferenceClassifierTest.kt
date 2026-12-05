package com.signalbooster.app

import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.ConfidenceLevel
import com.signalbooster.app.domain.models.InterferenceFactor
import com.signalbooster.app.domain.models.InterferenceTier
import com.signalbooster.app.privacy.LocalInterferenceClassifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalInterferenceClassifierTest {

    private lateinit var classifier: LocalInterferenceClassifier

    @Before
    fun setup() {
        classifier = LocalInterferenceClassifier()
    }

    @Test
    fun testNominalReadingsProduceNormalTier() = runTest {
        // Establish baseline with steady -75 dBm RSRP
        repeat(10) {
            classifier.updateBaseline(
                CellularMetrics(rsrp = -75, rsrq = -8),
                WifiMetrics(rssi = -60)
            )
        }

        val result = classifier.classifyInterference(
            CellularMetrics(rsrp = -76, rsrq = -8),
            WifiMetrics(rssi = -60)
        )

        assertEquals(InterferenceTier.NORMAL_OR_UNKNOWN, result.tier)
        assertEquals(ConfidenceLevel.LOW, result.confidence)
    }

    @Test
    fun testAbruptAndCrossRadioContrastDetectsInterference() = runTest {
        // 1. Establish steady baseline
        repeat(10) {
            classifier.updateBaseline(
                CellularMetrics(rsrp = -70, rsrq = -8, bands = listOf(1, 3)),
                WifiMetrics(rssi = -55)
            )
            classifier.classifyInterference(
                CellularMetrics(rsrp = -70, rsrq = -8, bands = listOf(1, 3)),
                WifiMetrics(rssi = -55)
            )
        }

        // 2. Simulate sudden cellular collapse (-70 dBm -> -125 dBm drop) while Wi-Fi stays strong (-55 dBm)
        val anomalyResult = classifier.classifyInterference(
            CellularMetrics(rsrp = -125, rsrq = -19, bands = listOf(1, 3)),
            WifiMetrics(rssi = -55)
        )

        assertEquals(InterferenceTier.LIKELY_LOCALIZED_INTERFERENCE, anomalyResult.tier)
        assertEquals(ConfidenceLevel.HIGH, anomalyResult.confidence)
        assertTrue(anomalyResult.reason.contains("cross-radio contrast", ignoreCase = true))
        assertTrue(anomalyResult.observations.isNotEmpty())
        assertTrue(anomalyResult.triggeredFactors.contains(InterferenceFactor.ABRUPT_DROP))
        assertTrue(anomalyResult.triggeredFactors.contains(InterferenceFactor.CROSS_RADIO_CONTRAST))
        assertTrue(anomalyResult.triggeredFactors.contains(InterferenceFactor.MULTI_CARRIER_BREADTH))
        assertTrue(anomalyResult.triggeredFactors.contains(InterferenceFactor.BASELINE_DEVIATION))
    }

    @Test
    fun testSimultaneousWifiAndCellularDropDoesNotClaimCrossRadioContrast() = runTest {
        repeat(10) {
            classifier.updateBaseline(
                CellularMetrics(rsrp = -70, rsrq = -8, bands = listOf(1, 3)),
                WifiMetrics(rssi = -55)
            )
            classifier.classifyInterference(
                CellularMetrics(rsrp = -70, rsrq = -8, bands = listOf(1, 3)),
                WifiMetrics(rssi = -55)
            )
        }

        val result = classifier.classifyInterference(
            CellularMetrics(rsrp = -125, rsrq = -19, bands = listOf(1, 3)),
            WifiMetrics(rssi = -95)
        )

        assertTrue(result.triggeredFactors.contains(InterferenceFactor.ABRUPT_DROP))
        assertTrue(result.triggeredFactors.contains(InterferenceFactor.BASELINE_DEVIATION))
        assertTrue(!result.triggeredFactors.contains(InterferenceFactor.CROSS_RADIO_CONTRAST))
        assertTrue(!result.reason.contains("WLAN remained active", ignoreCase = true))
    }

    @Test
    fun testClearBaselinesResetsHistory() = runTest {
        repeat(10) {
            classifier.updateBaseline(
                CellularMetrics(rsrp = -70),
                WifiMetrics(rssi = -50)
            )
        }

        classifier.clearBaselines()

        val state = classifier.classifyInterference(
            CellularMetrics(rsrp = -70),
            WifiMetrics(rssi = -50)
        )

        assertEquals(InterferenceTier.NORMAL_OR_UNKNOWN, state.tier)
    }
}
