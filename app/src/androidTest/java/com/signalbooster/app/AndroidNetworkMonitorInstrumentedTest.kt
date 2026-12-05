package com.signalbooster.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.signalbooster.app.domain.models.CapabilityState
import com.signalbooster.app.domain.models.DataAvailability
import com.signalbooster.app.platform.AndroidNetworkMonitor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidNetworkMonitorInstrumentedTest {

    @Test
    fun networkCallbackLifecycleSupportsStartIdempotencyStopAndRestart() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val monitor = AndroidNetworkMonitor(context)

        try {
            val firstStart = monitor.startMonitoring()
            assertEquals(CapabilityState.RUNNING, firstStart)
            assertTrue(monitor.isMonitoring())

            // Starting a second time must stay idempotent without throwing duplicate callback error
            val secondStart = monitor.startMonitoring()
            assertEquals(CapabilityState.RUNNING, secondStart)
            assertTrue(monitor.isMonitoring())

            monitor.stopMonitoring()
            assertFalse(monitor.isMonitoring())
            val stoppedSnapshot = monitor.networkSnapshot.first()
            assertEquals(DataAvailability.STOPPED, stoppedSnapshot.availability)

            val restarted = monitor.startMonitoring()
            assertEquals(CapabilityState.RUNNING, restarted)
            assertTrue(monitor.isMonitoring())
        } finally {
            monitor.stopMonitoring()
        }
    }
}
