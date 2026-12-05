package com.signalbooster.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.signalbooster.app.domain.interfaces.ProbeType
import com.signalbooster.app.domain.models.AllowlistedAction
import com.signalbooster.app.domain.models.BinderStatus
import com.signalbooster.app.domain.models.CapabilityState
import com.signalbooster.app.domain.models.CapabilityStatus
import com.signalbooster.app.domain.models.CapabilityTier
import com.signalbooster.app.domain.models.DeviceSupport
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import com.signalbooster.app.domain.models.SignalQuality
import com.signalbooster.app.presentation.capability.CapabilityContent
import com.signalbooster.app.presentation.capability.CapabilityUiState
import com.signalbooster.app.presentation.diagnostics.DiagnosticsContent
import com.signalbooster.app.presentation.diagnostics.DiagnosticsUiState
import com.signalbooster.app.presentation.diagnostics.ProbeHistoryEntry
import com.signalbooster.app.ui.theme.SignalBoosterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComposeScreenStateInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun capabilityScreenDisplaysFailClosedStateWhenUnavailable() {
        composeRule.setContent {
            SignalBoosterTheme {
                CapabilityContent(
                    uiState = CapabilityUiState(
                        capabilityStatus = CapabilityStatus(
                            tier = CapabilityTier.NORMAL_API,
                            state = CapabilityState.CAPABILITY_UNAVAILABLE,
                            actions = emptySet(),
                            deviceSupport = DeviceSupport(
                                isShizukuInstalled = false,
                                isShizukuRunning = false,
                                isShizukuAuthorized = false,
                                isRootAvailable = false,
                                isSuiAvailable = false,
                                oem = "Samsung",
                                model = "SM-G988B",
                                androidVersion = 33,
                                chipsetFamily = "Exynos"
                            ),
                            binderStatus = BinderStatus.UNKNOWN
                        )
                    )
                )
            }
        }

        composeRule.onNodeWithText("Active Tier: NORMAL_API").assertIsDisplayed()
        composeRule.onNodeWithText("Unavailable (fail-closed)").assertIsDisplayed()
        composeRule.onNodeWithText(
            "No verified privileged actions are available. RAT switching and recovery remain in Android Settings."
        ).assertIsDisplayed()
    }

    @Test
    fun capabilityScreenShowsAuthorizeActionWhenShizukuPermissionRequired() {
        var requestedPermission = false

        composeRule.setContent {
            SignalBoosterTheme {
                CapabilityContent(
                    uiState = CapabilityUiState(
                        capabilityStatus = CapabilityStatus(
                            tier = CapabilityTier.NORMAL_API,
                            state = CapabilityState.PERMISSION_REQUIRED,
                            actions = emptySet(),
                            deviceSupport = DeviceSupport(
                                isShizukuInstalled = true,
                                isShizukuRunning = true,
                                isShizukuAuthorized = false,
                                isRootAvailable = false,
                                isSuiAvailable = false,
                                oem = "Samsung",
                                model = "SM-G988B",
                                androidVersion = 33,
                                chipsetFamily = "Exynos"
                            ),
                            binderStatus = BinderStatus.ALIVE
                        )
                    ),
                    onRequestShizukuPermission = { requestedPermission = true }
                )
            }
        }

        composeRule.onNodeWithText("Authorize Shizuku Access").assertIsDisplayed().performClick()
        assertTrue(requestedPermission)
    }

    @Test
    fun capabilityScreenRequiresConfirmationDialogBeforeRunningPrivilegedAction() {
        var executedAction: PrivilegedRadioAction? = null

        composeRule.setContent {
            SignalBoosterTheme {
                CapabilityContent(
                    uiState = CapabilityUiState(
                        capabilityStatus = CapabilityStatus(
                            tier = CapabilityTier.SHIZUKU,
                            state = CapabilityState.AVAILABLE,
                            actions = setOf(AllowlistedAction.WI_FI_RECONNECT),
                            deviceSupport = DeviceSupport(
                                isShizukuInstalled = true,
                                isShizukuRunning = true,
                                isShizukuAuthorized = true,
                                isRootAvailable = false,
                                isSuiAvailable = false,
                                oem = "Samsung",
                                model = "SM-G988B",
                                androidVersion = 33,
                                chipsetFamily = "Exynos"
                            ),
                            binderStatus = BinderStatus.ALIVE
                        )
                    ),
                    onExecutePrivilegedAction = { executedAction = it }
                )
            }
        }

        composeRule.onNodeWithText("Active Tier: SHIZUKU").assertIsDisplayed()
        composeRule.onAllNodesWithText("Run")[0].performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm Privileged Action").assertIsDisplayed()
        composeRule.onNodeWithText("Run Action").performClick()

        assertEquals(PrivilegedRadioAction.RECONNECT_WIFI, executedAction)
    }

    @Test
    fun diagnosticsScreenShowsPermissionPromptAndProbeHistoryEntries() {
        composeRule.setContent {
            SignalBoosterTheme {
                DiagnosticsContent(
                    uiState = DiagnosticsUiState(
                        hasCellularPermissions = false,
                        hasWifiPermissions = false,
                        probeHistory = listOf(
                            ProbeHistoryEntry(
                                probeType = ProbeType.HTTP,
                                latencyRttMs = 42,
                                jitterMs = 5,
                                lossRatio = 0.0f,
                                throughputMbps = null,
                                signalQuality = SignalQuality.EXCELLENT
                            )
                        )
                    )
                )
            }
        }

        composeRule.onNodeWithText("TELEMETRY PERMISSIONS REQUIRED").assertIsDisplayed()
        composeRule.onNodeWithText("Grant Telemetry Permissions").assertIsDisplayed()
        composeRule.onNodeWithText("RECENT PROBE HISTORY (1)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("HTTP • EXCELLENT").performScrollTo().assertIsDisplayed()
    }
}
