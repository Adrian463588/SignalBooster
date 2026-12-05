package com.signalbooster.app

import com.signalbooster.app.domain.models.PrivilegedRadioAction
import com.signalbooster.app.presentation.capability.CapabilityViewModel
import com.signalbooster.app.testdoubles.FakePrivilegeGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CapabilityViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakePrivilegeGateway: FakePrivilegeGateway
    private lateinit var viewModel: CapabilityViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakePrivilegeGateway = FakePrivilegeGateway()
        viewModel = CapabilityViewModel(fakePrivilegeGateway)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun capabilityScreenDoesNotExposeUnverifiedExecution() = runTest(testDispatcher) {
        assertTrue(viewModel.uiState.value.capabilityStatus.actions.isEmpty())
    }

    @Test
    fun requestShizukuPermissionProvidesFeedbackWhenServiceStopped() = runTest(testDispatcher) {
        fakePrivilegeGateway.simulateSuccess = false
        viewModel.requestShizukuPermission()

        assertEquals(1, fakePrivilegeGateway.permissionRequestedCount)
        assertNotNull(viewModel.uiState.value.lastActionFeedback)
    }

    @Test
    fun executePrivilegedActionReportsResultToUiState() = runTest(testDispatcher) {
        fakePrivilegeGateway.simulateSuccess = true
        viewModel.executePrivilegedAction(PrivilegedRadioAction.RECONNECT_WIFI)

        assertEquals(PrivilegedRadioAction.RECONNECT_WIFI, fakePrivilegeGateway.lastActionExecuted)
        assertTrue(viewModel.uiState.value.lastActionFeedback?.contains("RECONNECT_WIFI") == true)
    }
}
