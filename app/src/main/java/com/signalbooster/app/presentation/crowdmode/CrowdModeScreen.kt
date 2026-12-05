package com.signalbooster.app.presentation.crowdmode

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.signalbooster.app.domain.models.BandSteeringAction
import com.signalbooster.app.domain.models.BandSteeringAdvice
import com.signalbooster.app.domain.models.NetworkMode
import com.signalbooster.app.domain.models.SettingsDestination

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CrowdModeScreen(
    viewModel: CrowdModeViewModel,
    onOpenSettings: (SettingsDestination) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.rescanSpectrum()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is CrowdModeEffect.OpenSettings -> onOpenSettings(effect.destination)
            }
        }
    }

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
                                imageVector = Icons.Default.Group,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Crowd Mode & Radio Optimizer",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.rescanSpectrum()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Rescan Radio Spectrum",
                            tint = MaterialTheme.colorScheme.primary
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
                // Adaptive 2-Column Layout for Tablets
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Left Column: Congestion Assessment & RAT Locking
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CongestionAssessmentCard(uiState = uiState)
                        NetworkModeLockingCard(
                            uiState = uiState,
                            onSelectMode = { mode ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.selectNetworkMode(mode)
                            },
                            onOpenRadioInfo = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.openRadioInfo()
                            }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Right Column: Band Steering & Radio Reset
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        uiState.bandSteeringAdvice?.let { advice ->
                            BandSteeringAdviceCard(
                                advice = advice,
                                onApply = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    when (advice.actionType) {
                                        BandSteeringAction.FORCE_LTE -> viewModel.selectNetworkMode(NetworkMode.LTE_ONLY)
                                        BandSteeringAction.OPEN_WIRELESS_SETTINGS -> viewModel.openWirelessSettings()
                                        BandSteeringAction.NONE -> Unit
                                    }
                                }
                            )
                        }
                        RadioBandObservationsCard(
                            uiState = uiState,
                            onToggleBand = { band ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleBandLock(band)
                            }
                        )
                        RadioResetCard(
                            isOperating = uiState.isOperatingRadio,
                            onReset = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.resetRadio()
                            },
                            onOpenOperator = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.openOperatorSettings()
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
                    CongestionAssessmentCard(uiState = uiState)

                    uiState.bandSteeringAdvice?.let { advice ->
                        BandSteeringAdviceCard(
                            advice = advice,
                            onApply = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                when (advice.actionType) {
                                    BandSteeringAction.FORCE_LTE -> viewModel.selectNetworkMode(NetworkMode.LTE_ONLY)
                                    BandSteeringAction.OPEN_WIRELESS_SETTINGS -> viewModel.openWirelessSettings()
                                    BandSteeringAction.NONE -> Unit
                                }
                            }
                        )
                    }

                    NetworkModeLockingCard(
                        uiState = uiState,
                        onSelectMode = { mode ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.selectNetworkMode(mode)
                        },
                        onOpenRadioInfo = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.openRadioInfo()
                        }
                    )

                    RadioBandObservationsCard(
                        uiState = uiState,
                        onToggleBand = { band ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleBandLock(band)
                        }
                    )

                    RadioResetCard(
                        isOperating = uiState.isOperatingRadio,
                        onReset = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.resetRadio()
                        },
                        onOpenOperator = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.openOperatorSettings()
                        }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CongestionAssessmentCard(uiState: CrowdModeUiState) {
    val severity = uiState.congestionSeverity
    val cell = uiState.cellularMetrics

    val statusTitle = when (severity) {
        CongestionSeverity.SEVERE_CONGESTION -> "Severe Cell Congestion"
        CongestionSeverity.MODERATE_CONGESTION -> "Moderate Channel Load"
        CongestionSeverity.WEAK_COVERAGE -> "Edge Cell Coverage"
        CongestionSeverity.OPTIMAL -> "Optimal Radio Conditions"
        CongestionSeverity.AWAITING_TELEMETRY -> "Awaiting Radio Telemetry"
    }

    val statusColor = when (severity) {
        CongestionSeverity.SEVERE_CONGESTION -> MaterialTheme.colorScheme.error
        CongestionSeverity.MODERATE_CONGESTION -> MaterialTheme.colorScheme.tertiary
        CongestionSeverity.WEAK_COVERAGE -> MaterialTheme.colorScheme.tertiary
        CongestionSeverity.OPTIMAL -> MaterialTheme.colorScheme.primary
        CongestionSeverity.AWAITING_TELEMETRY -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val containerColor = when (severity) {
        CongestionSeverity.SEVERE_CONGESTION -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
        CongestionSeverity.MODERATE_CONGESTION -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
        CongestionSeverity.WEAK_COVERAGE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
        CongestionSeverity.OPTIMAL -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        CongestionSeverity.AWAITING_TELEMETRY -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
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
                        imageVector = if (severity == CongestionSeverity.SEVERE_CONGESTION) Icons.Default.Warning else Icons.Default.CellTower,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "CONGESTION ASSESSMENT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = statusColor
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = uiState.congestionSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Metric Indicators
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 3
            ) {
                val sinr = cell.ssSinr ?: cell.rssnr
                val rsrq = cell.ssRsrq ?: cell.rsrq
                val cqi = cell.cqi

                QuickChip(
                    label = "SINR",
                    value = sinr?.let { "${it} dB" } ?: "—",
                    isWarning = sinr != null && sinr <= 2,
                    modifier = Modifier.weight(1f)
                )
                QuickChip(
                    label = "RSRQ",
                    value = rsrq?.let { "${it} dB" } ?: "—",
                    isWarning = rsrq != null && rsrq <= -15,
                    modifier = Modifier.weight(1f)
                )
                QuickChip(
                    label = "CQI",
                    value = cqi?.let { "$it / 15" } ?: "—",
                    isWarning = cqi != null && cqi <= 3,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun QuickChip(
    label: String,
    value: String,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (isWarning) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BandSteeringAdviceCard(
    advice: BandSteeringAdvice,
    onApply: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.AltRoute,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "BAND STEERING RECOMMENDATION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Target: ${advice.recommendedRat}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = advice.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (advice.actionType != BandSteeringAction.NONE) {
                Spacer(modifier = Modifier.height(12.dp))

                FilledTonalButton(
                    onClick = onApply,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (advice.actionType == BandSteeringAction.FORCE_LTE) {
                            Icons.Default.Lock
                        } else {
                            Icons.AutoMirrored.Filled.OpenInNew
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (advice.actionType) {
                            BandSteeringAction.FORCE_LTE -> "Apply ${advice.recommendedRat}"
                            BandSteeringAction.OPEN_WIRELESS_SETTINGS -> "Open Wi-Fi / Wireless Settings"
                            BandSteeringAction.NONE -> ""
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun NetworkModeLockingCard(
    uiState: CrowdModeUiState,
    onSelectMode: (NetworkMode) -> Unit,
    onOpenRadioInfo: () -> Unit
) {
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
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "RAT & NETWORK MODE LOCKING",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Locks modem to a specific radio technology. In crowded venues, locking to LTE Only prevents 5G NSA stall and continuous RAT oscillation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 4 Network Mode Cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkModeItem(
                    mode = NetworkMode.LTE_ONLY,
                    isSelected = uiState.selectedNetworkMode == NetworkMode.LTE_ONLY,
                    isRecommended = uiState.bandSteeringAdvice != null,
                    onClick = { onSelectMode(NetworkMode.LTE_ONLY) }
                )
                NetworkModeItem(
                    mode = NetworkMode.NR_ONLY,
                    isSelected = uiState.selectedNetworkMode == NetworkMode.NR_ONLY,
                    isRecommended = false,
                    onClick = { onSelectMode(NetworkMode.NR_ONLY) }
                )
                NetworkModeItem(
                    mode = NetworkMode.NR_LTE,
                    isSelected = uiState.selectedNetworkMode == NetworkMode.NR_LTE,
                    isRecommended = false,
                    onClick = { onSelectMode(NetworkMode.NR_LTE) }
                )
                NetworkModeItem(
                    mode = NetworkMode.AUTOMATIC,
                    isSelected = uiState.selectedNetworkMode == NetworkMode.AUTOMATIC,
                    isRecommended = false,
                    onClick = { onSelectMode(NetworkMode.AUTOMATIC) }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RadioInfo Secret Menu Direct Launcher (Like Force LTE Only / NetMonster)
            FilledTonalButton(
                onClick = onOpenRadioInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Radio / Network Settings", fontWeight = FontWeight.SemiBold)
            }

            AnimatedVisibility(
                visible = uiState.lastOperationMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                uiState.lastOperationMessage?.let { msg ->
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkModeItem(
    mode: NetworkMode,
    isSelected: Boolean,
    isRecommended: Boolean,
    onClick: () -> Unit
) {
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isRecommended -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    }

    val backgroundColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.5.dp, borderColor, RoundedCornerShape(12.dp))
            .semantics(mergeDescendants = true) {
                selected = isSelected
            }
            .clickable(role = Role.RadioButton) { onClick() },
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = mode.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    if (isRecommended) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "RECOMMENDED",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = mode.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RadioBandObservationsCard(
    uiState: CrowdModeUiState,
    onToggleBand: (Int) -> Unit
) {
    val commonLteBands = listOf(1, 3, 5, 7, 8, 20, 28, 38, 40, 41)
    val commonNrBands = listOf(1, 3, 28, 40, 77, 78)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "BAND OBSERVATIONS & FILTERING",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Active serving carriers and band capability filters. High frequency bands (B1/B3/B40/n78) typically offer higher bandwidth in crowded areas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Active Observations List
            if (uiState.bandObservations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.bandObservations.forEach { obs ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = obs.bandName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = obs.congestionRisk,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (obs.congestionRisk.contains("HIGH")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                                obs.signalRssi?.let { rssi ->
                                    Text(
                                        text = "Signal: $rssi dBm | ${obs.recommendation}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            Text(
                text = "Cellular Band Filters:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))

            // LTE Band Chips
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                commonLteBands.forEach { band ->
                    val isLocked = uiState.lockedBands.contains(band)
                    FilterChip(
                        selected = isLocked,
                        onClick = { onToggleBand(band) },
                        label = { Text("B$band", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = if (isLocked) {
                            { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 5G NR Band Chips
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                commonNrBands.forEach { band ->
                    val isLocked = uiState.lockedBands.contains(band)
                    FilterChip(
                        selected = isLocked,
                        onClick = { onToggleBand(band) },
                        label = { Text("n$band", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = if (isLocked) {
                            { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun RadioResetCard(
    isOperating: Boolean,
    onReset: () -> Unit,
    onOpenOperator: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "RADIO RECOVERY & RESET",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Flushes overloaded bearer contexts to force modem to disconnect from congested sectors and re-attach to the cleanest tower.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onReset,
                    enabled = !isOperating,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isOperating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Radio Session")
                    }
                }

                OutlinedButton(
                    onClick = onOpenOperator,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Operator Settings")
                }
            }
        }
    }
}
