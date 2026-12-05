package com.signalbooster.app.presentation.capability

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.signalbooster.app.domain.models.CapabilityState
import com.signalbooster.app.domain.models.PrivilegedRadioAction

@Composable
fun CapabilityScreen(
    viewModel: CapabilityViewModel,
    onNavigateBack: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCapabilities()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    CapabilityContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onRefresh = { viewModel.refreshCapabilities() },
        onRequestShizukuPermission = { viewModel.requestShizukuPermission() },
        onExecutePrivilegedAction = { viewModel.executePrivilegedAction(it) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CapabilityContent(
    uiState: CapabilityUiState,
    onNavigateBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onRequestShizukuPermission: () -> Unit = {},
    onExecutePrivilegedAction: (PrivilegedRadioAction) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    var pendingAction by remember { mutableStateOf<PrivilegedRadioAction?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate Back"
                        )
                    }
                },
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
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Privilege & Capabilities", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRefresh()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Capability Status"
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
            val support = uiState.capabilityStatus.deviceSupport

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isTabletOrWide) 32.dp else 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Status Overview Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "CAPABILITY TIER STATUS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Active Tier: ${uiState.capabilityStatus.tier.name}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        CapabilityFactRow(
                            label = "Shizuku Package",
                            value = if (support.isShizukuInstalled) "Installed" else "Not Installed"
                        )
                        CapabilityFactRow(
                            label = "Shizuku Service",
                            value = if (support.isShizukuRunning) "Running" else "Stopped"
                        )
                        CapabilityFactRow(
                            label = "Shizuku Permission",
                            value = when {
                                support.isShizukuAuthorized -> "Granted"
                                support.isShizukuRunning -> "Permission Required"
                                else -> "Unavailable"
                            }
                        )
                        CapabilityFactRow(
                            label = "Binder Lifecycle",
                            value = uiState.capabilityStatus.binderStatus.name
                        )
                        CapabilityFactRow(
                            label = "Root / Sui",
                            value = when {
                                support.isSuiAvailable -> "Sui Active (UID 0)"
                                support.isRootAvailable -> "Root Verified (su)"
                                else -> "Unavailable"
                            }
                        )
                        CapabilityFactRow(
                            label = "Device & Modem SoC",
                            value = "${support.oem ?: "Android"} ${support.model ?: ""} • ${support.chipsetFamily ?: "Generic"} (API ${support.androidVersion})"
                        )
                        CapabilityFactRow(
                            label = "Capability Gate",
                            value = when (uiState.capabilityStatus.state) {
                                CapabilityState.AVAILABLE -> "Available"
                                CapabilityState.PERMISSION_REQUIRED -> "Permission Required"
                                else -> "Unavailable (fail-closed)"
                            }
                        )

                        if (support.isShizukuRunning && !support.isShizukuAuthorized) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRequestShizukuPermission()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Authorize Shizuku Access", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 2. Allowlisted Privileged Actions Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "ALLOWLISTED PRIVILEGED CONTROLS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Fail-closed typed actions. Every action states what it does and requires confirmation before execution.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        if (uiState.capabilityStatus.actions.isEmpty()) {
                            Text(
                                text = "No verified privileged actions are available. RAT switching and recovery remain in Android Settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PrivilegedActionRow(
                                    title = "Reconnect Wi-Fi Interface",
                                    description = "Requests Wi-Fi re-association via Shizuku or Root.",
                                    enabled = !uiState.isExecuting && (support.isShizukuAuthorized || support.isRootAvailable),
                                    onTrigger = { pendingAction = PrivilegedRadioAction.RECONNECT_WIFI }
                                )
                                PrivilegedActionRow(
                                    title = "Cycle Cellular Data Bearer",
                                    description = "Disables and re-enables mobile data via typed Shizuku/Root bridge.",
                                    enabled = !uiState.isExecuting && (support.isShizukuAuthorized || support.isRootAvailable),
                                    onTrigger = { pendingAction = PrivilegedRadioAction.RECONNECT_CELLULAR_DATA }
                                )
                                PrivilegedActionRow(
                                    title = "Restart Modem RIL Daemon",
                                    description = "Requires verified Root (UID 0). Temporarily drops all cellular calls/data.",
                                    enabled = !uiState.isExecuting && support.isRootAvailable,
                                    onTrigger = { pendingAction = PrivilegedRadioAction.RESET_MODEM_RADIO }
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = uiState.lastActionFeedback != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            uiState.lastActionFeedback?.let { msg ->
                                Column {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    pendingAction?.let { action ->
        val actionDescription = when (action) {
            PrivilegedRadioAction.RECONNECT_WIFI -> "Runs `cmd wifi reconnect` through the active privileged bridge to refresh WLAN association."
            PrivilegedRadioAction.RECONNECT_CELLULAR_DATA -> "Temporarily toggles cellular data off and back on via the privileged bridge."
            PrivilegedRadioAction.RESET_MODEM_RADIO -> "Restarts `ril-daemon` using Root (UID 0). Active voice calls and mobile data will drop briefly."
            PrivilegedRadioAction.SET_RAT_BITMASK -> "Updates allowed cellular network types."
        }
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text("Confirm Privileged Action", fontWeight = FontWeight.Bold) },
            text = { Text(actionDescription) },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onExecutePrivilegedAction(action)
                        pendingAction = null
                    }
                ) {
                    Text("Run Action")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CapabilityFactRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PrivilegedActionRow(
    title: String,
    description: String,
    enabled: Boolean,
    onTrigger: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (enabled) {
            FilledTonalButton(
                onClick = onTrigger,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Run")
            }
        } else {
            OutlinedButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Locked")
            }
        }
    }
}
