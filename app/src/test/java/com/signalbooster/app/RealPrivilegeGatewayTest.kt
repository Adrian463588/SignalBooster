package com.signalbooster.app

import com.signalbooster.app.domain.models.AllowlistedAction
import com.signalbooster.app.domain.models.BinderStatus
import com.signalbooster.app.domain.models.CapabilityState
import com.signalbooster.app.domain.models.CapabilityTier
import com.signalbooster.app.domain.models.NetworkMode
import com.signalbooster.app.domain.models.PrivilegedActionResult
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import com.signalbooster.app.privilege.PrivilegeEnvironment
import com.signalbooster.app.privilege.RealPrivilegeGateway
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RealPrivilegeGatewayTest {

    @Test
    fun installedButStoppedShizukuRemainsNormalApiAndFailsClosed() = runTest {
        val env = FakePrivilegeEnvironment(
            shizukuInstalled = true,
            shizukuRunning = false,
            shizukuAuthorized = false
        )
        val gateway = RealPrivilegeGateway(env)

        val status = gateway.capabilityStatus.first()
        assertEquals(CapabilityTier.NORMAL_API, status.tier)
        assertEquals(CapabilityState.CAPABILITY_UNAVAILABLE, status.state)
        assertTrue(status.deviceSupport.isShizukuInstalled)
        assertFalse(status.deviceSupport.isShizukuRunning)
        assertFalse(status.deviceSupport.isShizukuAuthorized)
        assertEquals(BinderStatus.UNKNOWN, status.binderStatus)
        assertTrue(status.actions.isEmpty())

        val result = gateway.executePrivilegedAction(PrivilegedRadioAction.RECONNECT_CELLULAR_DATA)
        assertTrue(result is PrivilegedActionResult.CapabilityUnavailable)
        val ratResult = gateway.setAllowedNetworkTypes(NetworkMode.LTE_ONLY.bitmask)
        assertTrue(ratResult is PrivilegedActionResult.CapabilityUnavailable)
    }

    @Test
    fun runningUnauthorizedShizukuReportsBinderAliveAndPermissionRequired() = runTest {
        val env = FakePrivilegeEnvironment(
            shizukuInstalled = true,
            shizukuRunning = true,
            shizukuAuthorized = false
        )
        val gateway = RealPrivilegeGateway(env)

        val status = gateway.capabilityStatus.first()
        assertEquals(CapabilityTier.NORMAL_API, status.tier)
        assertEquals(CapabilityState.PERMISSION_REQUIRED, status.state)
        assertEquals(BinderStatus.ALIVE, status.binderStatus)
        assertTrue(status.actions.isEmpty())
    }

    @Test
    fun authorizedShizukuAdbExposesShizukuTierWithoutClaimingRoot() = runTest {
        val env = FakePrivilegeEnvironment(
            shizukuInstalled = true,
            shizukuRunning = true,
            shizukuAuthorized = true,
            shizukuUid = 2000
        )
        val gateway = RealPrivilegeGateway(env)

        val status = gateway.capabilityStatus.first()
        assertEquals(CapabilityTier.SHIZUKU, status.tier)
        assertEquals(CapabilityState.AVAILABLE, status.state)
        assertEquals(BinderStatus.ALIVE, status.binderStatus)
        assertFalse(status.deviceSupport.isRootAvailable)
        assertFalse(status.deviceSupport.isSuiAvailable)
        assertTrue(status.actions.contains(AllowlistedAction.WI_FI_RECONNECT))

        // Modem RIL restart still requires root UID 0
        val rilReset = gateway.executePrivilegedAction(PrivilegedRadioAction.RESET_MODEM_RADIO)
        assertTrue(rilReset is PrivilegedActionResult.CapabilityUnavailable)
    }

    @Test
    fun suiUidZeroExposesRootSuiTierAndHonestChipsetBandFailClosed() = runTest {
        val env = FakePrivilegeEnvironment(
            shizukuInstalled = true,
            shizukuRunning = true,
            shizukuAuthorized = true,
            shizukuUid = 0,
            chipsetFamily = "Qualcomm"
        )
        val gateway = RealPrivilegeGateway(env)

        val status = gateway.capabilityStatus.first()
        assertEquals(CapabilityTier.ROOT_SUI, status.tier)
        assertTrue(status.deviceSupport.isRootAvailable)
        assertTrue(status.deviceSupport.isSuiAvailable)
        assertEquals("Qualcomm", status.deviceSupport.chipsetFamily)

        // Band lock without an active OEM modem NV hook must fail closed, never fake success
        val bandResult = gateway.applyBandFilter(setOf(3), emptySet())
        assertTrue(bandResult is PrivilegedActionResult.CapabilityUnavailable || bandResult is PrivilegedActionResult.Failed)
    }

    @Test
    fun binderDeathTransitionsStatusToDeadAndRevokesTier() = runTest {
        val env = FakePrivilegeEnvironment(
            shizukuInstalled = true,
            shizukuRunning = true,
            shizukuAuthorized = true,
            shizukuUid = 2000
        )
        val gateway = RealPrivilegeGateway(env)
        assertEquals(CapabilityTier.SHIZUKU, gateway.capabilityStatus.first().tier)

        env.shizukuRunning = false
        env.binderDiedOnce = true
        gateway.refreshCapabilities()

        val afterDeath = gateway.capabilityStatus.first()
        assertEquals(BinderStatus.DEAD, afterDeath.binderStatus)
        assertEquals(CapabilityTier.NORMAL_API, afterDeath.tier)
        assertTrue(afterDeath.actions.isEmpty())
    }

    private class FakePrivilegeEnvironment(
        var shizukuInstalled: Boolean = false,
        var shizukuRunning: Boolean = false,
        var shizukuAuthorized: Boolean = false,
        var shizukuUid: Int = 2000,
        var binderDiedOnce: Boolean = false,
        var rootVerified: Boolean = false,
        var chipsetFamily: String = "Generic",
        var modifyPhoneState: Boolean = false,
        var bluetoothPrivileged: Boolean = false
    ) : PrivilegeEnvironment {
        override val oem: String = "TestOEM"
        override val model: String = "TestModel"
        override val androidVersion: Int = 34

        override fun isShizukuInstalled(): Boolean = shizukuInstalled
        override fun isShizukuRunning(): Boolean = shizukuRunning
        override fun isShizukuAuthorized(): Boolean = shizukuAuthorized
        override fun getShizukuUid(): Int? = if (shizukuRunning && shizukuAuthorized) shizukuUid else null
        override fun hasBinderDied(): Boolean = binderDiedOnce
        override fun isRootVerified(): Boolean = rootVerified
        override fun isModifyPhoneStateGranted(): Boolean = modifyPhoneState
        override fun isBluetoothPrivilegedGranted(): Boolean = bluetoothPrivileged
        override fun detectChipsetFamily(): String = chipsetFamily
        override fun requestShizukuPermission(): Boolean = shizukuRunning
        override fun registerShizukuListeners(onUpdate: () -> Unit, onBinderDied: () -> Unit) {}

        override suspend fun executeViaShizuku(action: PrivilegedRadioAction, bitmask: Long?): PrivilegedActionResult =
            PrivilegedActionResult.CapabilityUnavailable(action, "Not wired in test double")

        override suspend fun executeViaRoot(action: PrivilegedRadioAction, bitmask: Long?): PrivilegedActionResult =
            PrivilegedActionResult.CapabilityUnavailable(action, "Not wired in test double")
    }
}
