package com.signalbooster.app

import com.signalbooster.app.domain.interfaces.CellularMetrics
import com.signalbooster.app.domain.interfaces.ProbeType
import com.signalbooster.app.domain.interfaces.WifiMetrics
import com.signalbooster.app.domain.models.Permission
import com.signalbooster.app.domain.models.QualityMetrics
import com.signalbooster.app.presentation.diagnostics.DiagnosticsViewModel
import com.signalbooster.app.testdoubles.FakePermissionChecker
import com.signalbooster.app.testdoubles.FakeQualityProbe
import com.signalbooster.app.testdoubles.FakeRadioTelemetrySource
import com.signalbooster.app.testdoubles.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakeTelemetrySource: FakeRadioTelemetrySource
    private lateinit var fakeQualityProbe: FakeQualityProbe
    private lateinit var fakeSettingsRepository: FakeSettingsRepository
    private lateinit var fakePermissionChecker: FakePermissionChecker
    private lateinit var viewModel: DiagnosticsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeTelemetrySource = FakeRadioTelemetrySource()
        fakeQualityProbe = FakeQualityProbe()
        fakeSettingsRepository = FakeSettingsRepository()
        fakePermissionChecker = FakePermissionChecker()

        viewModel = DiagnosticsViewModel(
            radioTelemetrySource = fakeTelemetrySource,
            qualityProbe = fakeQualityProbe,
            settingsRepository = fakeSettingsRepository,
            permissionChecker = fakePermissionChecker
        )
    }

    @After
    fun tearDown() {
        viewModel.stopTelemetry()
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialStateHasTelemetryActiveAndPermissionsChecked() = runTest(testDispatcher) {
        val state = viewModel.uiState.value
        assertTrue("Telemetry collection should be initiated", state.isCollectingTelemetry)
        assertTrue("Cellular permissions should be granted with default fake", state.hasCellularPermissions)
        assertTrue("Wi-Fi permissions should be granted with default fake", state.hasWifiPermissions)
    }

    @Test
    fun testMissingPermissionsUpdatesState() = runTest(testDispatcher) {
        fakePermissionChecker.grantedPermissions = emptySet()
        viewModel.checkPermissions()

        val state = viewModel.uiState.value
        assertFalse("Cellular permissions should be false when missing", state.hasCellularPermissions)
        assertFalse("Wi-Fi permissions should be false when missing", state.hasWifiPermissions)
    }

    @Test
    fun testCellularMetricsEmissionUpdatesUiState() = runTest(testDispatcher) {
        val updatedCellular = CellularMetrics(
            rsrp = -85,
            rsrq = -10,
            rssnr = 15,
            operator = "Telkomsel",
            technology = "5G NSA"
        )
        fakeTelemetrySource.emitCellularMetrics(updatedCellular)

        val state = viewModel.uiState.value
        assertEquals(-85, state.cellularMetrics.rsrp)
        assertEquals(-10, state.cellularMetrics.rsrq)
        assertEquals("Telkomsel", state.cellularMetrics.operator)
        assertEquals("5G NSA", state.cellularMetrics.technology)
    }

    @Test
    fun testWifiMetricsEmissionUpdatesUiState() = runTest(testDispatcher) {
        val updatedWifi = WifiMetrics(
            rssi = -60,
            frequency = 5240,
            channel = 48,
            ssid = "Office_5G"
        )
        fakeTelemetrySource.emitWifiMetrics(updatedWifi)

        val state = viewModel.uiState.value
        assertEquals(-60, state.wifiMetrics.rssi)
        assertEquals(5240, state.wifiMetrics.frequency)
        assertEquals(48, state.wifiMetrics.channel)
        assertEquals("Office_5G", state.wifiMetrics.ssid)
    }

    @Test
    fun testRunProbeUpdatesMetricsAndResetsLoading() = runTest(testDispatcher) {
        fakeQualityProbe.defaultMetricsToEmit = QualityMetrics(
            latencyRttMs = 28,
            jitterMs = 4,
            lossRatio = 0.0f,
            throughputMbps = 55.4f
        )

        viewModel.runProbe(ProbeType.DNS)

        val state = viewModel.uiState.value
        assertEquals(28, state.qualityMetrics.latencyRttMs)
        assertEquals(4, state.qualityMetrics.jitterMs)
        assertFalse("isProbing should be false after probe completion", state.isProbing)
        assertEquals(1, state.probeHistory.size)
        assertEquals(ProbeType.DNS, state.probeHistory.first().probeType)
        assertEquals(28, state.probeHistory.first().latencyRttMs)
    }

    @Test
    fun testClearMetricsResetsQualityMetricsAndProbeHistory() = runTest(testDispatcher) {
        fakeQualityProbe.defaultMetricsToEmit = QualityMetrics(
            latencyRttMs = 35,
            jitterMs = 6
        )
        viewModel.runProbe(ProbeType.TCP)
        assertEquals(35, viewModel.uiState.value.qualityMetrics.latencyRttMs)
        assertEquals(1, viewModel.uiState.value.probeHistory.size)

        viewModel.clearMetrics()
        assertEquals(null, viewModel.uiState.value.qualityMetrics.latencyRttMs)
        assertEquals(null, viewModel.uiState.value.lastProbeType)
        assertTrue(viewModel.uiState.value.probeHistory.isEmpty())
    }

    @Test
    fun testProbeHistoryCapsAtTenMostRecentEntries() = runTest(testDispatcher) {
        for (i in 1..12) {
            fakeQualityProbe.defaultMetricsToEmit = QualityMetrics(latencyRttMs = i * 10, jitterMs = 2)
            viewModel.runProbe(ProbeType.HTTP)
        }

        val history = viewModel.uiState.value.probeHistory
        assertEquals(10, history.size)
        assertEquals(120, history.first().latencyRttMs)
        assertEquals(30, history.last().latencyRttMs)
    }
}
