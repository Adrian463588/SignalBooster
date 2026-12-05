package com.signalbooster.app

import com.signalbooster.app.domain.models.NetworkMode
import com.signalbooster.app.domain.models.PrivilegedActionResult
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import com.signalbooster.app.domain.models.RadioOperationResult
import com.signalbooster.app.domain.models.SettingsDestination
import com.signalbooster.app.privilege.RealRadioController
import com.signalbooster.app.testdoubles.FakePrivilegeGateway
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RealRadioControllerTest {

    private lateinit var fakePrivilegeGateway: FakePrivilegeGateway
    private lateinit var controller: RealRadioController

    @Before
    fun setup() {
        fakePrivilegeGateway = FakePrivilegeGateway(simulateSuccess = false)
        controller = RealRadioController(fakePrivilegeGateway)
    }

    @Test
    fun setNetworkModeDoesNotMutateConfirmedModeWhenPrivilegedCallUnavailable() = runTest {
        val result = controller.setNetworkMode(NetworkMode.LTE_ONLY)

        assertTrue(result is RadioOperationResult.HandOffRequired)
        assertEquals(SettingsDestination.RADIO_INFO, (result as RadioOperationResult.HandOffRequired).destination)
        assertEquals(NetworkMode.AUTOMATIC, controller.currentNetworkMode.first())
    }

    @Test
    fun setNetworkModeUpdatesModeOnlyWhenPrivilegedCallSucceeds() = runTest {
        fakePrivilegeGateway.simulateSuccess = true

        val result = controller.setNetworkMode(NetworkMode.LTE_ONLY)

        assertTrue(result is RadioOperationResult.Success)
        assertEquals(NetworkMode.LTE_ONLY, controller.currentNetworkMode.first())
        assertEquals(NetworkMode.LTE_ONLY.bitmask, fakePrivilegeGateway.lastNetworkTypesBitmask)
    }

    @Test
    fun lockBandsFailsClosedWithoutMutatingLockedBandsWhenUnsupported() = runTest {
        val result = controller.lockBands(setOf(3, 40), emptySet())

        assertTrue(result is RadioOperationResult.HandOffRequired || result is RadioOperationResult.Unavailable)
        assertTrue(controller.lockedBands.first().isEmpty())
    }

    @Test
    fun resetRadioUsesRootResetWhenAvailableAndFallsBackOtherwise() = runTest {
        val fallbackResult = controller.resetRadio()
        assertTrue(fallbackResult is RadioOperationResult.HandOffRequired)
        assertEquals(SettingsDestination.WIRELESS, (fallbackResult as RadioOperationResult.HandOffRequired).destination)

        fakePrivilegeGateway.simulateSuccess = true
        val privResult = controller.resetRadio()
        assertTrue(privResult is RadioOperationResult.Success)
        assertEquals(PrivilegedRadioAction.RESET_MODEM_RADIO, fakePrivilegeGateway.lastActionExecuted)
    }
}
