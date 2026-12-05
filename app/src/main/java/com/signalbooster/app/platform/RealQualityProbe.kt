package com.signalbooster.app.platform

import com.signalbooster.app.domain.interfaces.NetworkMonitor
import com.signalbooster.app.domain.interfaces.ProbeType
import com.signalbooster.app.domain.interfaces.QualityProbe
import com.signalbooster.app.domain.interfaces.SettingsRepository
import com.signalbooster.app.domain.models.AllowedProbeEndpoints
import com.signalbooster.app.domain.models.MeasurementConfidence
import com.signalbooster.app.domain.models.ProbeScope
import com.signalbooster.app.domain.models.QualityMetrics
import com.signalbooster.app.domain.models.SignalQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Real platform implementation of QualityProbe using standard Java/Android networking APIs.
 * Uses dynamic user-configured endpoints and budgets from SettingsRepository.
 * Bounded by timeout and byte budget per AGENTS.md section 8 and PRD FR-02.
 */
@Singleton
class RealQualityProbe internal constructor(
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: NetworkMonitor? = null,
    private val gatewayPorts: List<Int> = DEFAULT_GATEWAY_PORTS,
    private val throughputUrlOverride: String? = null
) : QualityProbe {

    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        networkMonitor: NetworkMonitor
    ) : this(
        settingsRepository = settingsRepository,
        networkMonitor = networkMonitor,
        gatewayPorts = DEFAULT_GATEWAY_PORTS,
        throughputUrlOverride = null
    )

    @Volatile
    private var isCancelled = false

    @Volatile
    private var activeConnection: HttpURLConnection? = null

    @Volatile
    private var activeSocket: Socket? = null

    override suspend fun startProbe(
        probeType: ProbeType,
        timeoutMillis: Long,
        byteBudget: Long
    ): Flow<QualityMetrics> = flow {
        isCancelled = false

        // Read configured endpoint and budgets
        val configuredEndpoint = try {
            AllowedProbeEndpoints.resolveOrDefault(settingsRepository.probeEndpoint.first())
        } catch (_: Exception) {
            AllowedProbeEndpoints.DEFAULT_URL
        }
        val targetHost = try {
            URL(configuredEndpoint).host
        } catch (_: Exception) {
            "connectivitycheck.gstatic.com"
        }

        val effectiveTimeout = timeoutMillis.coerceIn(1000L, 30000L).toInt()
        val effectiveByteBudget = byteBudget.coerceIn(102400L, 10485760L)

        emit(
            QualityMetrics(
                probeScope = when (probeType) {
                    ProbeType.DNS -> ProbeScope.DNS
                    ProbeType.TCP -> ProbeScope.TCP
                    ProbeType.HTTP -> ProbeScope.HTTP
                    ProbeType.THROUGHPUT -> ProbeScope.THROUGHPUT
                    ProbeType.GATEWAY -> ProbeScope.GATEWAY
                },
                measurementConfidence = MeasurementConfidence.LOW
            )
        )

        val samples = mutableListOf<Long>()
        var failedAttempts = 0
        val totalAttempts = when (probeType) {
            ProbeType.THROUGHPUT -> 1
            else -> 3
        }

        var throughputCalculatedMbps: Float? = null
        var idleLatencyCalculatedMs: Int? = null
        var bufferbloatDeltaCalculatedMs: Int? = null

        for (i in 0 until totalAttempts) {
            if (isCancelled) break
            currentCoroutineContext().ensureActive()

            try {
                when (probeType) {
                    ProbeType.DNS -> {
                        val duration = measureDnsLatency(targetHost)
                        samples.add(duration)
                    }
                    ProbeType.TCP -> {
                        val duration = measureTcpLatency(targetHost, 443, effectiveTimeout)
                        samples.add(duration)
                    }
                    ProbeType.HTTP -> {
                        val duration = measureHttpLatency(configuredEndpoint, effectiveTimeout)
                        samples.add(duration)
                    }
                    ProbeType.GATEWAY -> {
                        val activeGateway = try {
                            networkMonitor?.networkSnapshot?.first()?.gatewayAddress
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        val duration = measureGatewayLatency(activeGateway, effectiveTimeout)
                        samples.add(duration)
                    }
                    ProbeType.THROUGHPUT -> {
                        val throughputTarget = throughputUrlOverride
                            ?: resolveThroughputUrl(configuredEndpoint, effectiveByteBudget)
                        val idleTargetUrl = throughputUrlOverride?.let { URL(it) }
                        val idleHost = idleTargetUrl?.host ?: targetHost
                        val idlePort = idleTargetUrl?.port?.takeIf { it > 0 } ?: 443

                        val idleRtt = try {
                            measureTcpLatency(idleHost, idlePort, 3000).toInt()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        if (isCancelled) break
                        idleLatencyCalculatedMs = idleRtt

                        val result = measureThroughput(
                            throughputTarget,
                            effectiveTimeout,
                            effectiveByteBudget
                        )
                        samples.add(result.latencyMs)
                        throughputCalculatedMbps = result.speedMbps

                        if (idleRtt != null) {
                            bufferbloatDeltaCalculatedMs = (result.latencyMs.toInt() - idleRtt).coerceAtLeast(0)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (isCancelled) break
                failedAttempts++
            }
        }

        if (isCancelled) {
            return@flow
        }

        val lossRatio = if (totalAttempts > 0) failedAttempts.toFloat() / totalAttempts.toFloat() else 0f
        val avgLatency = if (samples.isNotEmpty()) samples.average().toInt() else null

        val jitter = if (samples.size >= 2) {
            var diffSum = 0L
            for (j in 0 until samples.size - 1) {
                diffSum += abs(samples[j + 1] - samples[j])
            }
            (diffSum / (samples.size - 1)).toInt()
        } else {
            0
        }

        val signalQuality = when {
            lossRatio > 0.5f || (avgLatency != null && avgLatency > 500) -> SignalQuality.POOR
            avgLatency != null && avgLatency > 200 -> SignalQuality.FAIR
            avgLatency != null && avgLatency > 80 -> SignalQuality.GOOD
            avgLatency != null -> SignalQuality.EXCELLENT
            else -> SignalQuality.NONE
        }

        val confidence = when {
            samples.size >= 3 && lossRatio == 0f -> MeasurementConfidence.HIGH
            samples.isNotEmpty() -> MeasurementConfidence.MEDIUM
            else -> MeasurementConfidence.LOW
        }

        val isGatewayReachable = if (probeType == ProbeType.GATEWAY) failedAttempts == 0 else null

        val finalMetrics = QualityMetrics(
            latencyRttMs = avgLatency,
            idleLatencyMs = idleLatencyCalculatedMs,
            bufferbloatDeltaMs = bufferbloatDeltaCalculatedMs,
            jitterMs = jitter,
            lossRatio = lossRatio,
            throughputMbps = throughputCalculatedMbps,
            signalQuality = signalQuality,
            isGatewayReachable = isGatewayReachable,
            probeScope = when (probeType) {
                ProbeType.DNS -> ProbeScope.DNS
                ProbeType.TCP -> ProbeScope.TCP
                ProbeType.HTTP -> ProbeScope.HTTP
                ProbeType.THROUGHPUT -> ProbeScope.THROUGHPUT
                ProbeType.GATEWAY -> ProbeScope.GATEWAY
            },
            measurementConfidence = confidence
        )

        emit(finalMetrics)
    }.flowOn(Dispatchers.IO)

    override suspend fun stopProbe() {
        isCancelled = true
        try {
            activeConnection?.disconnect()
        } catch (_: Exception) {
        } finally {
            activeConnection = null
        }
        try {
            activeSocket?.close()
        } catch (_: Exception) {
        } finally {
            activeSocket = null
        }
    }

    private fun measureDnsLatency(host: String): Long {
        val start = System.currentTimeMillis()
        InetAddress.getAllByName(host)
        return (System.currentTimeMillis() - start).coerceAtLeast(1L)
    }

    private fun measureTcpLatency(host: String, port: Int, timeoutMs: Int): Long {
        val socket = Socket()
        activeSocket = socket
        val start = System.currentTimeMillis()
        try {
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            return (System.currentTimeMillis() - start).coerceAtLeast(1L)
        } finally {
            if (activeSocket === socket) activeSocket = null
            try {
                socket.close()
            } catch (_: Exception) {}
        }
    }

    private fun measureHttpLatency(endpointUrl: String, timeoutMs: Int): Long {
        val url = URL(endpointUrl)
        val conn = url.openConnection() as HttpURLConnection
        activeConnection = conn
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.requestMethod = "HEAD"
        conn.instanceFollowRedirects = false
        val start = System.currentTimeMillis()
        try {
            conn.connect()
            conn.responseCode
            return (System.currentTimeMillis() - start).coerceAtLeast(1L)
        } finally {
            if (activeConnection === conn) activeConnection = null
            conn.disconnect()
        }
    }

    private data class ThroughputResult(val latencyMs: Long, val speedMbps: Float)

    private fun measureThroughput(urlString: String, timeoutMs: Int, byteBudget: Long): ThroughputResult {
        val url = URL(urlString)
        val conn = url.openConnection() as HttpURLConnection
        activeConnection = conn
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.requestMethod = "GET"
        val start = System.currentTimeMillis()
        var bytesReadTotal = 0L
        try {
            conn.connect()
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val inputStream: InputStream = conn.inputStream
            val buffer = ByteArray(8192)
            var bytes = 0
            val downloadStart = System.currentTimeMillis()
            while (!isCancelled && inputStream.read(buffer).also { bytes = it } != -1) {
                bytesReadTotal += bytes
                if (isCancelled || bytesReadTotal >= byteBudget || (System.currentTimeMillis() - downloadStart) > timeoutMs) {
                    break
                }
            }
            val downloadDuration = (System.currentTimeMillis() - downloadStart).coerceAtLeast(1L)
            val speedMbps = (bytesReadTotal * 8f) / (downloadDuration / 1000f) / 1_000_000f
            return ThroughputResult(latency, speedMbps)
        } finally {
            if (activeConnection === conn) activeConnection = null
            conn.disconnect()
        }
    }

    private fun measureGatewayLatency(gatewayIp: String?, timeoutMs: Int): Long {
        // 1. Direct subnet router probe if gateway IP is known
        if (!gatewayIp.isNullOrBlank()) {
            for (port in gatewayPorts) {
                if (isCancelled) break
                try {
                    return measureTcpLatency(gatewayIp, port, timeoutMs.coerceAtMost(2000))
                } catch (_: Exception) {}
            }
        }

        // 2. Fallback to upstream authoritative DNS resolvers
        val fallbackTargets = listOf(
            Pair("1.1.1.1", 53),
            Pair("8.8.8.8", 53),
            Pair("connectivitycheck.gstatic.com", 80)
        )
        for ((host, port) in fallbackTargets) {
            if (isCancelled) break
            try {
                return measureTcpLatency(host, port, timeoutMs.coerceAtMost(3000))
            } catch (_: Exception) {}
        }
        throw java.io.IOException("Default gateway and fallback DNS resolvers unreachable")
    }

    companion object {
        private val DEFAULT_GATEWAY_PORTS = listOf(53, 80, 443)

        internal fun resolveThroughputUrl(probeEndpoint: String, byteBudget: Long): String {
            return if (
                probeEndpoint.contains("generate_204") ||
                probeEndpoint.contains("1.1.1.1") ||
                probeEndpoint in AllowedProbeEndpoints.options.map { it.url }
            ) {
                "https://speed.cloudflare.com/__down?bytes=$byteBudget"
            } else {
                probeEndpoint
            }
        }
    }
}
