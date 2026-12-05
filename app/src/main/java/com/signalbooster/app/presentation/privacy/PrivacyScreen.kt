package com.signalbooster.app.presentation.privacy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.signalbooster.app.domain.models.AcousticMaskState
import com.signalbooster.app.domain.models.ConfidenceLevel
import com.signalbooster.app.domain.models.InterferenceFactor
import com.signalbooster.app.domain.models.InterferenceTier
import com.signalbooster.app.domain.models.MaskingNoiseType
import com.signalbooster.app.domain.models.Permission
import com.signalbooster.app.domain.models.WifiSecurity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PrivacyScreen(
    viewModel: PrivacyViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var showResetBaselinesDialog by remember { mutableStateOf(false) }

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
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Defensive Privacy & Masking", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("RF anomaly fusion & speech privacy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isTabletOrWide) 32.dp else 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Radio Security Posture Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "LOCAL RADIO POSTURE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val btPosture = uiState.privacyPosture.bluetoothState
                        PostureRow(
                            icon = Icons.Default.Bluetooth,
                            label = "Bluetooth Discoverability",
                            status = when {
                                !btPosture.hasPermission -> "Permission Required (Bluetooth)"
                                btPosture.isDiscoverable -> "Discoverable (Visible to Nearby)"
                                else -> "Protected (Hidden from Scans)"
                            },
                            isSafe = btPosture.hasPermission && !btPosture.isDiscoverable
                        )

                        val wifiSec = uiState.privacyPosture.wifiState.securityLevel
                        val wifiStatusLabel = when (wifiSec) {
                            WifiSecurity.WPA3 -> "WPA3 Personal (SAE Secured)"
                            WifiSecurity.WPA2 -> "WPA2 Personal (AES-CCMP)"
                            WifiSecurity.WPA_ENTERPRISE -> "WPA Enterprise (802.1X)"
                            WifiSecurity.WPA_PERSONAL -> "WPA Personal (Legacy)"
                            WifiSecurity.WEP -> "WEP (Insecure Protocol)"
                            WifiSecurity.OPEN -> "Open Network (Unencrypted)"
                            WifiSecurity.UNKNOWN -> "Wi-Fi Disconnected / Unknown"
                        }
                        PostureRow(
                            icon = Icons.Default.Wifi,
                            label = "Wi-Fi Security Protocol",
                            status = wifiStatusLabel,
                            isSafe = wifiSec == WifiSecurity.WPA3 || wifiSec == WifiSecurity.WPA2 || wifiSec == WifiSecurity.WPA_ENTERPRISE
                        )

                        val granted = uiState.privacyPosture.permissionState.grantedPermissions
                        val hasCellTelemetry = granted.contains(Permission.READ_PHONE_STATE) &&
                            granted.contains(Permission.ACCESS_FINE_LOCATION)
                        PostureRow(
                            icon = Icons.Default.CellTower,
                            label = "Cellular & Spectral Tracking",
                            status = if (hasCellTelemetry) {
                                "Active (Local RF Fusion Engine)"
                            } else {
                                "Permission Required (Limited Telemetry)"
                            },
                            isSafe = hasCellTelemetry
                        )
                    }
                }

                // 2. Confidence-Based Interference & Jamming Observation Card (PRD FR-08)
                val interferenceBgColor by animateColorAsState(
                    targetValue = when (uiState.interferenceConfidence.tier) {
                        InterferenceTier.LIKELY_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        InterferenceTier.POSSIBLE_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    label = "interference_bg"
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = interferenceBgColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = when (uiState.interferenceConfidence.tier) {
                                        InterferenceTier.LIKELY_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.error
                                        InterferenceTier.POSSIBLE_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.tertiary
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "RF INTERFERENCE & ANOMALY",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            // Tier badge
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = when (uiState.interferenceConfidence.tier) {
                                    InterferenceTier.LIKELY_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                                    InterferenceTier.POSSIBLE_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                }
                            ) {
                                Text(
                                    text = when (uiState.interferenceConfidence.tier) {
                                        InterferenceTier.LIKELY_LOCALIZED_INTERFERENCE -> "LIKELY INTERFERENCE"
                                        InterferenceTier.POSSIBLE_LOCALIZED_INTERFERENCE -> "POSSIBLE ANOMALY"
                                        else -> "NORMAL SPECTRUM"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = when (uiState.interferenceConfidence.tier) {
                                        InterferenceTier.LIKELY_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.error
                                        InterferenceTier.POSSIBLE_LOCALIZED_INTERFERENCE -> MaterialTheme.colorScheme.tertiary
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = uiState.interferenceConfidence.reason,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Physical RF Indicators Checklist
                        val factors = uiState.interferenceConfidence.triggeredFactors
                        val isAbrupt = factors.contains(InterferenceFactor.ABRUPT_DROP) ||
                            uiState.interferenceConfidence.observations.any { it.isAbrupt }
                        val isCrossRadio = factors.contains(InterferenceFactor.CROSS_RADIO_CONTRAST)
                        val isDeviated = factors.contains(InterferenceFactor.BASELINE_DEVIATION) ||
                            uiState.interferenceConfidence.observations.any { it.deviation <= -2.5f }
                        val isBreadth = factors.contains(InterferenceFactor.MULTI_CARRIER_BREADTH)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SignalIndicatorRow("Abrupt RF Drop (<10s)", isTriggered = isAbrupt)
                            SignalIndicatorRow("Cross-Radio Contrast (Cellular vs WLAN)", isTriggered = isCrossRadio)
                            SignalIndicatorRow("Location Baseline Deviation (>2.5σ)", isTriggered = isDeviated)
                            SignalIndicatorRow("Multi-Carrier / Breadth Collapse", isTriggered = isBreadth)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (uiState.interferenceConfidence.observations.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                uiState.interferenceConfidence.observations.forEach { obs ->
                                    Text(
                                        text = "• ${obs.signal.name}: ${obs.value.toInt()} dBm (Baseline: ${String.format(java.util.Locale.US, "%.1f", obs.baseline)} dBm, Dev: ${String.format(java.util.Locale.US, "%.1f", obs.deviation)}σ)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Text(
                            text = "Limitation: ${uiState.interferenceConfidence.limitation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showResetBaselinesDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Signal Baselines", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // 3. Defensive Acoustic Masking Card (Speech Privacy Aid per PRD FR-09)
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "ACOUSTIC MASKING",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Local Speech Privacy Aid",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // State badge
                            val stateColor = when (uiState.acousticMaskState) {
                                AcousticMaskState.RUNNING -> MaterialTheme.colorScheme.primary
                                AcousticMaskState.STARTING -> MaterialTheme.colorScheme.tertiary
                                AcousticMaskState.FAILED -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.outline
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = stateColor.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = uiState.acousticMaskState.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = stateColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Generates calibrated synthetic noise through device speaker to raise ambient room noise floor against casual eavesdropping. Zero microphone capture.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Noise Profile Selection
                        Text(text = "Noise Profile", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(6.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                MaskingNoiseType.PINK_NOISE to "Pink Noise (Voice-Band)",
                                MaskingNoiseType.BROWN_NOISE to "Brown Noise (Deep Ambient)",
                                MaskingNoiseType.WHITE_NOISE to "White Noise (Wideband)"
                            ).forEach { (noiseType, label) ->
                                FilterChip(
                                    selected = uiState.selectedNoiseType == noiseType,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.setNoiseType(noiseType)
                                    },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Duration Selection
                        Text(text = "Session Duration", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(6.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(1, 5, 15, 30).forEach { mins ->
                                FilterChip(
                                    selected = uiState.selectedDurationMinutes == mins,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.setDuration(mins)
                                    },
                                    label = { Text("$mins min") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Volume Control Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Masking Volume", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${(uiState.volumeLevel * 100).toInt()}% (Safe Limit ≤ 70%)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.volumeLevel > 0.7f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }

                        Slider(
                            value = uiState.volumeLevel,
                            onValueChange = {
                                viewModel.setVolume(it)
                            },
                            valueRange = 0.05f..0.85f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Acoustic Masking Volume Slider" }
                        )

                        AnimatedVisibility(
                            visible = uiState.acousticMaskState == AcousticMaskState.RUNNING,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(8.dp))

                                // Live Waveform Bars
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val infiniteTransition = rememberInfiniteTransition(label = "waveform")
                                    repeat(16) { index ->
                                        val animHeight by infiniteTransition.animateFloat(
                                            initialValue = 0.2f,
                                            targetValue = 0.9f,
                                            animationSpec = infiniteRepeatable(
                                                animation = tween(
                                                    durationMillis = 350 + (index * 60) % 400,
                                                    easing = FastOutSlowInEasing
                                                ),
                                                repeatMode = RepeatMode.Reverse
                                            ),
                                            label = "bar_$index"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .fillMaxHeight(animHeight)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                val remainingSecs = uiState.remainingSeconds
                                val mins = remainingSecs / 60
                                val secs = remainingSecs % 60
                                Text(
                                    text = "Playback Remaining: %02d:%02d".format(mins, secs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Start / Stop Button
                        val isRunning = uiState.acousticMaskState == AcousticMaskState.RUNNING
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (isRunning) {
                                    viewModel.stopAcousticMasking()
                                } else {
                                    viewModel.startAcousticMasking()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = if (isRunning) {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            } else {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            }
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isRunning) "Stop Acoustic Masking" else "Start Speech Privacy Masking",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showResetBaselinesDialog) {
        AlertDialog(
            onDismissRequest = { showResetBaselinesDialog = false },
            title = { Text("Reset Signal Baselines") },
            text = {
                Text("This will clear all rolling RF baseline history and anomaly counters. New baseline samples will be gathered from your current location.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.clearInterferenceBaselines()
                        showResetBaselinesDialog = false
                    }
                ) {
                    Text("Reset Baselines")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetBaselinesDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PostureRow(
    icon: ImageVector,
    label: String,
    status: String,
    isSafe: Boolean
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSafe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (isSafe) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
            ) {
                Icon(
                    imageVector = if (isSafe) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (isSafe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SignalIndicatorRow(
    label: String,
    isTriggered: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "• $label",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = if (isTriggered) MaterialTheme.colorScheme.error.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = if (isTriggered) "TRIGGERED" else "NOMINAL",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isTriggered) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
