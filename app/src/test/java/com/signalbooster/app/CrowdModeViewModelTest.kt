package com.signalbooster.app

import app.cash.turbine.test
import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.BandSteeringAction
import com.signalbooster.app.domain.models.NetworkMode
import com.signalbooster.app.domain.models.SettingsDestination
import com.signalbooster.app.presentation.crowdmode.CongestionSeverity
import com.signalbooster.app.presentation.crowdmode.CrowdModeEffect
import com.signalbooster.app.presentation.crowdmode.CrowdModeViewModel
import com.signalbooster.app.testdoubles.FakeRadioController
import com.signalbooster.app.testdoubles.FakeRadioTelemetrySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CrowdModeViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakeRadioTelemetrySource: FakeRadioTelemetrySource
    private lateinit var fakeRadioController: FakeRadioController
    private lateinit var viewModel: CrowdModeViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRadioTelemetrySource = FakeRadioTelemetrySource()
        fakeRadioController = FakeRadioController()

        viewModel = CrowdModeViewModel(
            radioTelemetrySource = fakeRadioTelemetrySource,
            radioController = fakeRadioController
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialStateHasNominalDefaults() = runTest(testDispatcher) {
        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(NetworkMode.AUTOMATIC, state.selectedNetworkMode)
        assertTrue(state.lockedBands.isEmpty())
    }

    @Test
    fun testCongested5gGenerates4gBandSteeringAdvice() = runTest(testDispatcher) {
        fakeRadioTelemetrySource.emitCellularMetrics(
            CellularMetrics(
                technology = "5G NR",
                displayNetworkType = "5G NSA",
                ssRsrp = -80,
                ssSinr = 1, // Degraded SINR under heavy cell load
                ssRsrq = -16, // Poor RSRQ
                cqi = 3,
                bands = listOf(1, 3, 7),
                isCongested = true,
                hasCongestionEvidence = true
            )
        )

        val state = viewModel.uiState.value
        assertEquals(CongestionSeverity.SEVERE_CONGESTION, state.congestionSeverity)
        assertNotNull(state.bandSteeringAdvice)
        assertEquals("Force LTE Only (4G)", state.bandSteeringAdvice?.recommendedRat)
        assertEquals(BandSteeringAction.FORCE_LTE, state.bandSteeringAdvice?.actionType)
    }

    @Test
    fun testSelectNetworkModeDelegatesToRadioController() = runTest(testDispatcher) {
        viewModel.selectNetworkMode(NetworkMode.LTE_ONLY)

        val state = viewModel.uiState.value
        assertEquals(NetworkMode.LTE_ONLY, state.selectedNetworkMode)
        assertEquals(NetworkMode.LTE_ONLY, fakeRadioController.lastModeSet)
    }

    @Test
    fun testToggleBandLockUpdatesLockedBands() = runTest(testDispatcher) {
        viewModel.toggleBandLock(3)
        assertTrue(viewModel.uiState.value.lockedBands.contains(3))

        viewModel.toggleBandLock(3)
        assertFalse(viewModel.uiState.value.lockedBands.contains(3))
    }

    @Test
    fun testResetRadioCallsController() = runTest(testDispatcher) {
        viewModel.resetRadio()
        assertTrue(fakeRadioController.lastResetCalled)
    }

    @Test
    fun testOpenRadioInfoEmitsSettingsEffect() = runTest(testDispatcher) {
        viewModel.effects.test {
            viewModel.openRadioInfo()
            val effect = awaitItem()
            assertTrue(effect is CrowdModeEffect.OpenSettings)
            assertEquals(SettingsDestination.RADIO_INFO, (effect as CrowdModeEffect.OpenSettings).destination)
        }
    }

    @Test
    fun testCrowded24GhzWifiSteersTo5Ghz() = runTest(testDispatcher) {
        fakeRadioTelemetrySource.emitWifiMetrics(
            WifiMetrics(
                frequency = 2412, // 2.4 GHz
                rssi = -75,
                channel = 1,
                ssid = "Concert_WiFi"
            )
        )

        val state = viewModel.uiState.value
        val wifiObs = state.bandObservations.firstOrNull { it.frequencyMhz == 2412 }
        assertNotNull(wifiObs)
        assertEquals("HIGH INTERFERENCE", wifiObs?.congestionRisk)
        assertEquals(BandSteeringAction.OPEN_WIRELESS_SETTINGS, state.bandSteeringAdvice?.actionType)
    }

    @Test
    fun testOptimal5GhzWifiAdviceRequiresNoRadioModeOverride() = runTest(testDispatcher) {
        fakeRadioTelemetrySource.emitWifiMetrics(
            WifiMetrics(
                frequency = 5240,
                rssi = -52,
                channel = 48,
                linkSpeed = 866,
                ssid = "Studio_5G"
            )
        )

        val state = viewModel.uiState.value
        assertEquals(BandSteeringAction.NONE, state.bandSteeringAdvice?.actionType)
    }
}
