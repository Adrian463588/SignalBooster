package com.signalbooster.app.platform

import android.content.Context
import android.net.ConnectivityManager
import com.signalbooster.app.domain.interfaces.ConnectionStabilizer
import com.signalbooster.app.domain.interfaces.NetworkMonitor
import com.signalbooster.app.domain.interfaces.SettingsRepository
import com.signalbooster.app.domain.models.AllowedProbeEndpoints
import com.signalbooster.app.domain.models.KeepAlivePulse
import com.signalbooster.app.domain.models.KeepAliveStatus
import com.signalbooster.app.domain.models.Transport
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adaptive keep-alive stabilizer that executes bounded HTTP 204 pulses against
 * the user-selected allowlisted endpoint on the active Android network.
 */
@Singleton
class RealConnectionStabilizer internal constructor(
    private val networkMonitor: NetworkMonitor,
    private val settingsRepository: SettingsRepository,
    private val endpointOverrideForTest: (() -> String)? = null,
    private val connectionOpener: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    }
) : ConnectionStabilizer {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        networkMonitor: NetworkMonitor,
        settingsRepository: SettingsRepository
    ) : this(
        networkMonitor = networkMonitor,
        settingsRepository = settingsRepository,
        endpointOverrideForTest = null,
        connectionOpener = { url ->
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val bound = cm?.activeNetwork?.openConnection(url) as? HttpURLConnection
            bound ?: (url.openConnection() as HttpURLConnection)
        }
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var stabilizerJob: Job? = null

    private val _stabilizerStatus = MutableStateFlow(KeepAliveStatus.STOPPED)
    override val stabilizerStatus: Flow<KeepAliveStatus> = _stabilizerStatus.asStateFlow()

    private val _lastPulse = MutableStateFlow<KeepAlivePulse?>(null)
    override val lastPulse: Flow<KeepAlivePulse?> = _lastPulse.asStateFlow()

    private val _pulseCount = MutableStateFlow(0L)
    override val pulseCount: Flow<Long> = _pulseCount.asStateFlow()

    private val pulseCounter = AtomicLong(0L)
    private val consecutiveFailures = AtomicInteger(0)

    override suspend fun startStabilizer(adaptive: Boolean): Boolean {
        if (stabilizerJob?.isActive == true) return true

        _stabilizerStatus.value = KeepAliveStatus.ACTIVE
        consecutiveFailures.set(0)

        stabilizerJob = scope.launch {
            var currentBackoffMs = 1000L
            val maxBackoffMs = 30000L

            while (isActive) {
                val pulse = executePulse()
                _lastPulse.value = pulse
                _pulseCount.value = pulse.pulseCount

                val nextStatus = evaluatePulseStatus(pulse)
                _stabilizerStatus.value = nextStatus

                if (pulse.isSuccess) {
                    currentBackoffMs = 1000L
                }

                val useAdaptive = try {
                    adaptive && settingsRepository.isAdaptiveMonitoringEnabled.first()
                } catch (_: Exception) {
                    adaptive
                }

                val delayMs = if (!useAdaptive) {
                    20000L
                } else when (nextStatus) {
                    KeepAliveStatus.ACTIVE -> 25000L
                    KeepAliveStatus.DEGRADED -> 8000L
                    KeepAliveStatus.RECOVERING -> {
                        val next = currentBackoffMs
                        currentBackoffMs = (currentBackoffMs * 2).coerceAtMost(maxBackoffMs)
                        next.coerceAtLeast(2000L)
                    }
                    KeepAliveStatus.STOPPED -> 25000L
                }

                delay(delayMs)
            }
        }
        return true
    }

    override suspend fun stopStabilizer() {
        stabilizerJob?.cancel()
        stabilizerJob = null
        consecutiveFailures.set(0)
        _stabilizerStatus.value = KeepAliveStatus.STOPPED
    }

    override suspend fun triggerImmediatePulse(): KeepAlivePulse {
        val pulse = executePulse()
        _lastPulse.value = pulse
        _pulseCount.value = pulse.pulseCount
        if (_stabilizerStatus.value != KeepAliveStatus.STOPPED) {
            _stabilizerStatus.value = evaluatePulseStatus(pulse)
        }
        return pulse
    }

    private fun evaluatePulseStatus(pulse: KeepAlivePulse): KeepAliveStatus {
        return when {
            !pulse.isSuccess -> KeepAliveStatus.RECOVERING
            (pulse.latencyMs ?: 0L) > 250L -> KeepAliveStatus.DEGRADED
            else -> KeepAliveStatus.ACTIVE
        }
    }

    private suspend fun executePulse(): KeepAlivePulse = withContext(Dispatchers.IO) {
        val currentTransport = try {
            networkMonitor.networkSnapshot.first().transport
        } catch (_: Exception) {
            Transport.UNKNOWN
        }

        val targetEndpoint = endpointOverrideForTest?.invoke() ?: try {
            AllowedProbeEndpoints.resolveOrDefault(settingsRepository.probeEndpoint.first())
        } catch (_: Exception) {
            AllowedProbeEndpoints.DEFAULT_URL
        }

        val timeoutMs = try {
            settingsRepository.probeTimeoutMs.first().coerceIn(1500L, 10000L).toInt()
        } catch (_: Exception) {
            3500
        }

        val startTime = System.currentTimeMillis()
        var isSuccess: Boolean
        var latency: Long?

        try {
            val url = URL(targetEndpoint)
            val connection = connectionOpener(url).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                useCaches = false
                requestMethod = "GET"
                setRequestProperty("Connection", "close")
                setRequestProperty("User-Agent", "SignalBooster-Stabilizer/1.0")
            }

            try {
                val responseCode = connection.responseCode
                isSuccess = responseCode in 200..204
                latency = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            isSuccess = false
            latency = null
        }

        val failures = if (isSuccess) {
            consecutiveFailures.set(0)
            0
        } else {
            consecutiveFailures.incrementAndGet()
        }

        KeepAlivePulse(
            timestamp = Instant.now(),
            latencyMs = latency,
            isSuccess = isSuccess,
            pulseCount = pulseCounter.incrementAndGet(),
            transport = currentTransport,
            consecutiveFailures = failures
        )
    }
}
