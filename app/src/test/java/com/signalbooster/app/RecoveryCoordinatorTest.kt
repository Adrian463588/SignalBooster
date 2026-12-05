package com.signalbooster.app

import com.signalbooster.app.domain.interfaces.RecoveryResultStatus
import com.signalbooster.app.domain.models.DataAvailability
import com.signalbooster.app.domain.models.NetworkSnapshot
import com.signalbooster.app.domain.models.NetworkValidation
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import com.signalbooster.app.domain.models.SettingsDestination
import com.signalbooster.app.domain.models.Transport
import com.signalbooster.app.platform.RealRecoveryCoordinator
import com.signalbooster.app.testdoubles.FakePrivilegeGateway
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryCoordinatorTest {

    private lateinit var fakePrivilegeGateway: FakePrivilegeGateway
    private lateinit var recoveryCoordinator: RealRecoveryCoordinator

    @Before
    fun setup() {
        fakePrivilegeGateway = FakePrivilegeGateway(simulateSuccess = true)
        recoveryCoordinator = RealRecoveryCoordinator(fakePrivilegeGateway)
    }

    @Test
    fun testPrivilegedCellularRecoverySuccess() = runTest {
        val cellularSnapshot = NetworkSnapshot(
            transport = Transport.CELLULAR,
            validation = NetworkValidation.FAILED,
            isMetered = true,
            isCaptivePortal = false,
            isVpnActive = false,
            availability = DataAvailability.AVAILABLE
        )

        val result = recoveryCoordinator.attemptRecovery(cellularSnapshot)

        assertEquals(RecoveryResultStatus.NO_ACTION_REQUIRED, result.status)
        assertEquals(PrivilegedRadioAction.RECONNECT_CELLULAR_DATA, fakePrivilegeGateway.lastActionExecuted)
        assertTrue(result.actionTaken.contains("Cellular Data Reconnected"))
        assertNull(result.settingsDestination)
    }

    @Test
    fun testPrivilegedWifiRecoverySuccess() = runTest {
        val wifiSnapshot = NetworkSnapshot(
            transport = Transport.WIFI,
            validation = NetworkValidation.FAILED,
            isMetered = false,
            isCaptivePortal = false,
            isVpnActive = false,
            availability = DataAvailability.AVAILABLE
        )

        val result = recoveryCoordinator.attemptRecovery(wifiSnapshot)

        assertEquals(RecoveryResultStatus.NO_ACTION_REQUIRED, result.status)
        assertEquals(PrivilegedRadioAction.RECONNECT_WIFI, fakePrivilegeGateway.lastActionExecuted)
        assertTrue(result.actionTaken.contains("Wi-Fi Reconnected"))
        assertNull(result.settingsDestination)
    }

    @Test
    fun testFallbackToSettingsWhenPrivilegeUnavailable() = runTest {
        fakePrivilegeGateway.simulateSuccess = false

        val cellularSnapshot = NetworkSnapshot(
            transport = Transport.CELLULAR,
            validation = NetworkValidation.FAILED,
            isMetered = true,
            isCaptivePortal = false,
            isVpnActive = false,
            availability = DataAvailability.AVAILABLE
        )

        val result = recoveryCoordinator.attemptRecovery(cellularSnapshot)

        assertEquals(RecoveryResultStatus.SETTINGS_HANDOFF_READY, result.status)
        assertEquals(SettingsDestination.NETWORK_OPERATOR, result.settingsDestination)
        assertTrue(result.actionTaken.contains("Android Settings"))
    }
}
