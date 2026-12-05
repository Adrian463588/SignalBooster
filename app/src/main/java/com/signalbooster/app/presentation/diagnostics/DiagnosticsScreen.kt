package com.signalbooster.app.presentation.diagnostics

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.signalbooster.app.domain.interfaces.ProbeType

@Composable
fun DiagnosticsScreen(
    viewModel: DiagnosticsViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndTelemetry()
    }

    DiagnosticsContent(
        uiState = uiState,
        onRequestPermissions = {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        },
        onRunProbe = { probeType -> viewModel.runProbe(probeType) },
        onClearMetrics = { viewModel.clearMetrics() }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DiagnosticsContent(
    uiState: DiagnosticsUiState,
    onRequestPermissions: () -> Unit = {},
    onRunProbe: (ProbeType) -> Unit = {},
    onClearMetrics: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Diagnostics & Metrics",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val isTabletOrWide = maxWidth > 600.dp
            val horizontalPadding = if (isTabletOrWide) 24.dp else 16.dp

            if (isTabletOrWide) {
                // Adaptive 2-Column Tablet Layout
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Left Column: Telemetry Cards
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (!uiState.hasCellularPermissions) {
                            TelemetryPermissionBanner(
                                onRequestPermissions = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRequestPermissions()
                                }
                            )
                        }
                        CellularTelemetryCard(uiState = uiState, isTabletOrWide = isTabletOrWide)
                        WifiTelemetryCard(uiState = uiState, isTabletOrWide = isTabletOrWide)
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Right Column: Quality Probes & Measured Metrics
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        QualityProbesCard(
                            uiState = uiState,
                            isTabletOrWide = isTabletOrWide,
                            onRunProbe = onRunProbe,
                            onClearMetrics = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClearMetrics()
                            }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            } else {
                // Phone Single-Column Layout
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPadding, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!uiState.hasCellularPermissions) {
                        TelemetryPermissionBanner(
                            onRequestPermissions = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRequestPermissions()
                            }
                        )
                    }
                    CellularTelemetryCard(uiState = uiState, isTabletOrWide = isTabletOrWide)
                    WifiTelemetryCard(uiState = uiState, isTabletOrWide = isTabletOrWide)
                    QualityProbesCard(
                        uiState = uiState,
                        isTabletOrWide = isTabletOrWide,
                        onRunProbe = onRunProbe,
                        onClearMetrics = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onClearMetrics()
                        }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TelemetryPermissionBanner(
    onRequestPermissions: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "TELEMETRY PERMISSIONS REQUIRED",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Android treats detailed cellular towers and signal metrics as location-sensitive. Observations are processed 100% locally and never uploaded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onRequestPermissions,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Grant Telemetry Permissions", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellularTelemetryCard(
    uiState: DiagnosticsUiState,
    isTabletOrWide: Boolean
) {
    val cellMetrics = uiState.cellularMetrics
    val displayRat = cellMetrics.displayNetworkType ?: cellMetrics.technology ?: "Cellular"
    val operatorName = cellMetrics.operator ?: "No Operator / Standby"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CellTower,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "CELLULAR TELEMETRY",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = operatorName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = displayRat,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RSRP Signal Visual Bar (if present)
            val effectiveRsrp = cellMetrics.ssRsrp ?: cellMetrics.rsrp
            effectiveRsrp?.let { rsrp ->
                SignalBar(
                    label = if (cellMetrics.ssRsrp != null) "5G Signal (SS-RSRP)" else "LTE Signal (RSRP)",
                    currentDbm = rsrp,
                    minDbm = -130,
                    maxDbm = -60
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Structured FlowRow Metric Tiles (Level 3 Hierarchy per DESIGN.md)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (isTabletOrWide) 4 else 2
            ) {
                MetricTile(
                    label = "LTE RSRP",
                    value = cellMetrics.rsrp?.toString() ?: "—",
                    unit = if (cellMetrics.rsrp != null) "dBm" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "LTE RSRQ",
                    value = cellMetrics.rsrq?.toString() ?: "—",
                    unit = if (cellMetrics.rsrq != null) "dB" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "LTE RSSNR / SINR",
                    value = cellMetrics.rssnr?.toString() ?: "—",
                    unit = if (cellMetrics.rssnr != null) "dB" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "5G SS-RSRP",
                    value = cellMetrics.ssRsrp?.toString() ?: "—",
                    unit = if (cellMetrics.ssRsrp != null) "dBm" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "5G SS-RSRQ",
                    value = cellMetrics.ssRsrq?.toString() ?: "—",
                    unit = if (cellMetrics.ssRsrq != null) "dB" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "5G SS-SINR",
                    value = cellMetrics.ssSinr?.toString() ?: "—",
                    unit = if (cellMetrics.ssSinr != null) "dB" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Channel Quality (CQI)",
                    value = cellMetrics.cqi?.toString() ?: "—",
                    unit = if (cellMetrics.cqi != null) "/ 15" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Channel (ARFCN)",
                    value = cellMetrics.nrarfcn?.let { "NR $it" } ?: cellMetrics.earfcn?.let { "EAR $it" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Operating Bands",
                    value = if (cellMetrics.bands.isNotEmpty()) cellMetrics.bands.joinToString(", ", prefix = "B") else "—",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Bandwidth",
                    value = cellMetrics.bandwidthKhz?.let { "${it / 1000}" } ?: "—",
                    unit = if (cellMetrics.bandwidthKhz != null) "MHz" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Physical Cell (PCI)",
                    value = cellMetrics.pci?.toString() ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Honest Cell Sector State (No Fake "Nominal" when data is missing)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = when {
                    cellMetrics.hasCongestionEvidence && cellMetrics.isCongested -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                    cellMetrics.hasCongestionEvidence && !cellMetrics.isCongested -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cell Sector State",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = when {
                            cellMetrics.hasCongestionEvidence && cellMetrics.isCongested -> "High Congestion / Saturated"
                            cellMetrics.hasCongestionEvidence && !cellMetrics.isCongested -> "Nominal / Clear"
                            else -> "— (Awaiting Signal Telemetry)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            cellMetrics.hasCongestionEvidence && cellMetrics.isCongested -> MaterialTheme.colorScheme.error
                            cellMetrics.hasCongestionEvidence && !cellMetrics.isCongested -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiTelemetryCard(
    uiState: DiagnosticsUiState,
    isTabletOrWide: Boolean
) {
    val wifi = uiState.wifiMetrics
    val isConnected = wifi.ssid != null || wifi.rssi != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "WI-FI TELEMETRY",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isConnected) wifi.ssid ?: "Connected Wi-Fi" else "Wi-Fi Standby",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isConnected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isConnected) "Active" else "Standby",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isConnected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            wifi.rssi?.let { rssi ->
                SignalBar(
                    label = "Wi-Fi Signal Strength (RSSI)",
                    currentDbm = rssi,
                    minDbm = -95,
                    maxDbm = -30
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Structured Metric Tiles for Wi-Fi
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (isTabletOrWide) 4 else 2
            ) {
                MetricTile(
                    label = "Signal (RSSI)",
                    value = wifi.rssi?.toString() ?: "—",
                    unit = if (wifi.rssi != null) "dBm" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Frequency",
                    value = wifi.frequency?.toString() ?: "—",
                    unit = if (wifi.frequency != null) "MHz" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Channel",
                    value = wifi.channel?.toString() ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Link Speed",
                    value = wifi.linkSpeed?.toString() ?: "—",
                    unit = if (wifi.linkSpeed != null) "Mbps" else null,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityProbesCard(
    uiState: DiagnosticsUiState,
    isTabletOrWide: Boolean,
    onRunProbe: (ProbeType) -> Unit,
    onClearMetrics: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "MANUAL NETWORK PROBES",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Runs isolated network quality probes to benchmark latency, jitter, loss, and throughput.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Responsive FlowRow for 4 Probe Buttons
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (isTabletOrWide) 4 else 2
            ) {
                ProbeButton("DNS", uiState.isProbing, modifier = Modifier.weight(1f)) {
                    onRunProbe(ProbeType.DNS)
                }
                ProbeButton("TCP", uiState.isProbing, modifier = Modifier.weight(1f)) {
                    onRunProbe(ProbeType.TCP)
                }
                ProbeButton("HTTP", uiState.isProbing, modifier = Modifier.weight(1f)) {
                    onRunProbe(ProbeType.HTTP)
                }
                ProbeButton("Speed", uiState.isProbing, modifier = Modifier.weight(1f)) {
                    onRunProbe(ProbeType.THROUGHPUT)
                }
            }

            AnimatedVisibility(
                visible = uiState.isProbing,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Executing ${uiState.lastProbeType?.name ?: "Quality"} probe...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Structured FlowRow Metric Tiles for Quality Metrics
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (isTabletOrWide) 4 else 2
            ) {
                MetricTile(
                    label = "Latency (RTT)",
                    value = uiState.qualityMetrics.latencyRttMs?.toString() ?: "—",
                    unit = if (uiState.qualityMetrics.latencyRttMs != null) "ms" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Jitter",
                    value = uiState.qualityMetrics.jitterMs?.toString() ?: "—",
                    unit = if (uiState.qualityMetrics.jitterMs != null) "ms" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Packet Loss",
                    value = uiState.qualityMetrics.lossRatio?.let { "${(it * 100).toInt()}" } ?: "—",
                    unit = if (uiState.qualityMetrics.lossRatio != null) "%" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Throughput",
                    value = uiState.qualityMetrics.throughputMbps?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "—",
                    unit = if (uiState.qualityMetrics.throughputMbps != null) "Mbps" else null,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Signal Quality",
                    value = uiState.qualityMetrics.signalQuality?.name ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "RECENT PROBE HISTORY (${uiState.probeHistory.size})",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.probeHistory.isEmpty()) {
                Text(
                    text = "No completed probes recorded in this session yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.probeHistory.forEach { entry ->
                        ProbeHistoryRow(entry = entry)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = onClearMetrics,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear Probe History")
            }
        }
    }
}

@Composable
private fun ProbeHistoryRow(entry: ProbeHistoryEntry) {
    val timeLabel = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
        .withZone(java.time.ZoneId.systemDefault())
        .format(entry.timestamp)
    val summaryParts = buildList {
        entry.latencyRttMs?.let { add("${it}ms RTT") }
        entry.jitterMs?.let { add("${it}ms jitter") }
        entry.lossRatio?.let { add("${(it * 100).toInt()}% loss") }
        entry.throughputMbps?.let { add("${String.format(java.util.Locale.US, "%.1f", it)} Mbps") }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${entry.probeType.name} • ${entry.signalQuality?.name ?: "MEASURED"}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (summaryParts.isNotEmpty()) summaryParts.joinToString(" · ") else "Completed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (value == "—") MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface
                )
                if (unit != null && value != "—") {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalBar(
    label: String,
    currentDbm: Int,
    minDbm: Int,
    maxDbm: Int
) {
    val progress = ((currentDbm - minDbm).toFloat() / (maxDbm - minDbm).toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow
        ),
        label = "signal_bar"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$currentDbm dBm",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        when {
                            progress >= 0.7f -> MaterialTheme.colorScheme.primary
                            progress >= 0.4f -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
            )
        }
    }
}

@Composable
private fun ProbeButton(
    label: String,
    isProbing: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    FilledTonalButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = !isProbing,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}