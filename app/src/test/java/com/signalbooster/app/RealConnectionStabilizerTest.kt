package com.signalbooster.app

import com.signalbooster.app.domain.models.DataAvailability
import com.signalbooster.app.domain.models.KeepAliveStatus
import com.signalbooster.app.domain.models.NetworkSnapshot
import com.signalbooster.app.domain.models.NetworkValidation
import com.signalbooster.app.domain.models.Transport
import com.signalbooster.app.platform.RealConnectionStabilizer
import com.signalbooster.app.testdoubles.FakeNetworkMonitor
import com.signalbooster.app.testdoubles.FakeSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class RealConnectionStabilizerTest {

    private lateinit var fakeNetworkMonitor: FakeNetworkMonitor
    private lateinit var fakeSettingsRepository: FakeSettingsRepository
    private lateinit var serverSocket: ServerSocket
    private lateinit var executor: ExecutorService
    private val requestHits = AtomicInteger(0)

    @Before
    fun setup() {
        fakeNetworkMonitor = FakeNetworkMonitor()
        fakeSettingsRepository = FakeSettingsRepository()
        requestHits.set(0)

        serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        executor = Executors.newSingleThreadExecutor()
        executor.submit {
            while (!serverSocket.isClosed) {
                try {
                    serverSocket.accept().use { client ->
                        val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        requestHits.incrementAndGet()
                        val response = "HTTP/1.1 204 No Content\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        client.getOutputStream().write(response.toByteArray(Charsets.US_ASCII))
                        client.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    if (serverSocket.isClosed) break
                }
            }
        }
    }

    @After
    fun tearDown() {
        try {
            serverSocket.close()
        } catch (_: Exception) {}
        executor.shutdownNow()
    }

    @Test
    fun triggerImmediatePulseUsesConfiguredEndpointAndReportsLatencyAndTransport() = runTest {
        fakeNetworkMonitor.emitSnapshot(
            NetworkSnapshot(
                transport = Transport.WIFI,
                validation = NetworkValidation.VALIDATED,
                isMetered = false,
                isCaptivePortal = false,
                isVpnActive = false,
                availability = DataAvailability.AVAILABLE
            )
        )

        val localUrl = "http://127.0.0.1:${serverSocket.localPort}/generate_204"
        val stabilizer = RealConnectionStabilizer(
            networkMonitor = fakeNetworkMonitor,
            settingsRepository = fakeSettingsRepository,
            endpointOverrideForTest = { localUrl }
        )

        val pulse = stabilizer.triggerImmediatePulse()

        assertTrue("Pulse should succeed against local 204 endpoint", pulse.isSuccess)
        assertNotNull(pulse.latencyMs)
        assertEquals(1L, pulse.pulseCount)
        assertEquals(Transport.WIFI, pulse.transport)
        assertEquals(0, pulse.consecutiveFailures)
        assertEquals(1, requestHits.get())
        assertEquals(KeepAliveStatus.STOPPED, stabilizer.stabilizerStatus.first())
    }

    @Test
    fun triggerImmediatePulseHandlesFailureWithoutCrashingAndIncrementsFailureCount() = runTest {
        val deadPort = serverSocket.localPort
        serverSocket.close()
        val deadUrl = "http://127.0.0.1:$deadPort/generate_204"

        val stabilizer = RealConnectionStabilizer(
            networkMonitor = fakeNetworkMonitor,
            settingsRepository = fakeSettingsRepository,
            endpointOverrideForTest = { deadUrl }
        )

        val pulse = stabilizer.triggerImmediatePulse()

        assertFalse(pulse.isSuccess)
        assertEquals(1, pulse.consecutiveFailures)
        assertEquals(1L, stabilizer.pulseCount.first())
    }

    @Test
    fun startAndStopStabilizerUpdatesLifecycleStateCleanly() = runTest {
        val localUrl = "http://127.0.0.1:${serverSocket.localPort}/generate_204"
        val stabilizer = RealConnectionStabilizer(
            networkMonitor = fakeNetworkMonitor,
            settingsRepository = fakeSettingsRepository,
            endpointOverrideForTest = { localUrl }
        )

        assertTrue(stabilizer.startStabilizer(adaptive = true))
        assertEquals(KeepAliveStatus.ACTIVE, stabilizer.stabilizerStatus.first())

        stabilizer.stopStabilizer()
        assertEquals(KeepAliveStatus.STOPPED, stabilizer.stabilizerStatus.first())
    }
}
