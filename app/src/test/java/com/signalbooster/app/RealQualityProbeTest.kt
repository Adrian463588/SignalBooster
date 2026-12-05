package com.signalbooster.app

import com.signalbooster.app.domain.interfaces.ProbeType
import com.signalbooster.app.domain.models.AllowedProbeEndpoints
import com.signalbooster.app.domain.models.NetworkSnapshot
import com.signalbooster.app.domain.models.Transport
import com.signalbooster.app.platform.RealQualityProbe
import com.signalbooster.app.testdoubles.FakeNetworkMonitor
import com.signalbooster.app.testdoubles.FakeSettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger

class RealQualityProbeTest {

    @Test
    fun resolveThroughputUrlRoutesAllAllowlistedConnectivityEndpointsToDownloadTarget() {
        val byteBudget = 262_144L
        val expected = "https://speed.cloudflare.com/__down?bytes=$byteBudget"

        AllowedProbeEndpoints.options.forEach { spec ->
            assertEquals(
                "Throughput target for ${spec.url} should use download endpoint",
                expected,
                RealQualityProbe.resolveThroughputUrl(spec.url, byteBudget)
            )
        }
    }

    @Test
    fun gatewayProbeUsesActiveNetworkMonitorGatewayAddressFirst() = runBlocking {
        val acceptCount = AtomicInteger(0)
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val acceptThread = Thread {
            repeat(3) {
                try {
                    val client = server.accept()
                    acceptCount.incrementAndGet()
                    client.close()
                } catch (_: Exception) {
                }
            }
        }.apply { start() }

        try {
            val networkMonitor = FakeNetworkMonitor()
            networkMonitor.emitSnapshot(
                NetworkSnapshot.EMPTY.copy(
                    transport = Transport.WIFI,
                    gatewayAddress = "127.0.0.1"
                )
            )
            val probe = RealQualityProbe(
                settingsRepository = FakeSettingsRepository(),
                networkMonitor = networkMonitor,
                gatewayPorts = listOf(server.localPort)
            )

            val emissions = probe.startProbe(ProbeType.GATEWAY, 2000L, 102_400L).toList()
            val finalResult = emissions.last()

            assertEquals(3, acceptCount.get())
            assertEquals(true, finalResult.isGatewayReachable)
            assertEquals(0.0f, finalResult.lossRatio)
            assertNotNull(finalResult.latencyRttMs)
        } finally {
            server.close()
            acceptThread.join(1000L)
        }
    }

    @Test
    fun stopProbeAbortsStreamingThroughputMidTransfer() = runBlocking {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val serverThread = Thread {
            try {
                // Connection 1: idle RTT TCP connect probe
                server.accept().close()
                // Connection 2: streams slow chunks up to ~1 MB over ~5 seconds unless stopped early
                val client = server.accept()
                val out = client.getOutputStream()
                out.write("HTTP/1.1 200 OK\r\nContent-Length: 1048576\r\n\r\n".toByteArray())
                val chunk = ByteArray(4096) { 'A'.code.toByte() }
                repeat(256) {
                    out.write(chunk)
                    out.flush()
                    Thread.sleep(25L)
                }
                client.close()
            } catch (_: Exception) {
            }
        }.apply { start() }

        try {
            val probe = RealQualityProbe(
                settingsRepository = FakeSettingsRepository(),
                networkMonitor = FakeNetworkMonitor(),
                throughputUrlOverride = "http://127.0.0.1:${server.localPort}/__down"
            )

            val startMs = System.currentTimeMillis()
            val stopper = launch {
                delay(150L)
                probe.stopProbe()
            }

            probe.startProbe(ProbeType.THROUGHPUT, 10_000L, 1_048_576L).toList()
            stopper.join()
            val elapsedMs = System.currentTimeMillis() - startMs

            assertTrue(
                "stopProbe should abort streaming transfer well before full transfer (took ${elapsedMs}ms)",
                elapsedMs < 2000L
            )
        } finally {
            server.close()
            serverThread.join(1000L)
        }
    }
}
