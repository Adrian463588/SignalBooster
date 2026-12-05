package com.signalbooster.app

import com.signalbooster.app.domain.models.KeepAlivePulse
import com.signalbooster.app.domain.models.KeepAliveStatus
import com.signalbooster.app.domain.models.Transport
import com.signalbooster.app.testdoubles.FakeConnectionStabilizer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionStabilizerTest {

    private lateinit var stabilizer: FakeConnectionStabilizer

    @Before
    fun setup() {
        stabilizer = FakeConnectionStabilizer()
    }

    @Test
    fun testStartAndStopStabilizerLifecycle() = runTest {
        assertEquals(KeepAliveStatus.STOPPED, stabilizer.stabilizerStatus.first())

        stabilizer.startStabilizer()
        assertTrue(stabilizer.startStabilizerCalled)
        assertEquals(KeepAliveStatus.ACTIVE, stabilizer.stabilizerStatus.first())

        stabilizer.stopStabilizer()
        assertTrue(stabilizer.stopStabilizerCalled)
        assertEquals(KeepAliveStatus.STOPPED, stabilizer.stabilizerStatus.first())
    }

    @Test
    fun testTriggerImmediatePulseGeneratesMetrics() = runTest {
        val pulse = stabilizer.triggerImmediatePulse()
        assertNotNull(pulse)
        assertTrue(pulse.isSuccess)
        assertEquals(1L, pulse.pulseCount)
        assertEquals(Transport.CELLULAR, pulse.transport)
    }

    @Test
    fun testPulseEmissionUpdatesStatus() = runTest {
        stabilizer.emitPulse(
            KeepAlivePulse(
                latencyMs = 320, // High latency
                isSuccess = false,
                pulseCount = 5,
                transport = Transport.CELLULAR,
                consecutiveFailures = 2
            )
        )
        stabilizer.emitStatus(KeepAliveStatus.DEGRADED)

        assertEquals(KeepAliveStatus.DEGRADED, stabilizer.stabilizerStatus.first())
        assertEquals(5L, stabilizer.pulseCount.first())
        assertEquals(320L, stabilizer.lastPulse.first()?.latencyMs)
    }
}
