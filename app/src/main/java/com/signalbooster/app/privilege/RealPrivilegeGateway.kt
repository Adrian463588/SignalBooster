package com.signalbooster.app.privilege

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import com.signalbooster.app.domain.interfaces.PrivilegeGateway
import com.signalbooster.app.domain.models.AllowlistedAction
import com.signalbooster.app.domain.models.BinderStatus
import com.signalbooster.app.domain.models.CapabilityState
import com.signalbooster.app.domain.models.CapabilityStatus
import com.signalbooster.app.domain.models.CapabilityTier
import com.signalbooster.app.domain.models.DeviceSupport
import com.signalbooster.app.domain.models.PrivilegedActionResult
import com.signalbooster.app.domain.models.PrivilegedRadioAction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstraction over system/Shizuku/Root probes so RealPrivilegeGateway is unit-testable on JVM.
 */
internal interface PrivilegeEnvironment {
    val oem: String?
    val model: String?
    val androidVersion: Int

    fun isShizukuInstalled(): Boolean
    fun isShizukuRunning(): Boolean
    fun isShizukuAuthorized(): Boolean
    fun getShizukuUid(): Int?
    fun hasBinderDied(): Boolean
    fun isRootVerified(): Boolean
    fun isModifyPhoneStateGranted(): Boolean
    fun isBluetoothPrivilegedGranted(): Boolean
    fun detectChipsetFamily(): String
    fun requestShizukuPermission(): Boolean
    fun registerShizukuListeners(onUpdate: () -> Unit, onBinderDied: () -> Unit)

    suspend fun executeViaShizuku(action: PrivilegedRadioAction, bitmask: Long? = null): PrivilegedActionResult
    suspend fun executeViaRoot(action: PrivilegedRadioAction, bitmask: Long? = null): PrivilegedActionResult
}

internal class AndroidPrivilegeEnvironment(
    private val context: Context
) : PrivilegeEnvironment {

    @Volatile
    private var binderDied = false

    @Volatile
    private var cachedService: ISignalPrivilegeService? = null

    @Volatile
    private var activeConnection: ServiceConnection? = null

    override val oem: String? get() = Build.MANUFACTURER
    override val model: String? get() = Build.MODEL
    override val androidVersion: Int get() = Build.VERSION.SDK_INT

    override fun isShizukuInstalled(): Boolean {
        return isPackageInstalled("moe.shizuku.privileged.api") ||
            isPackageInstalled("rikka.shizuku") ||
            isPackageInstalled("moe.shizuku.manager")
    }

    override fun isShizukuRunning(): Boolean = try {
        val alive = Shizuku.pingBinder()
        if (alive) binderDied = false
        alive
    } catch (_: Throwable) {
        false
    }

    override fun isShizukuAuthorized(): Boolean {
        if (!isShizukuRunning()) return false
        return try {
            if (Shizuku.isPreV11()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    override fun getShizukuUid(): Int? {
        if (!isShizukuAuthorized()) return null
        return try {
            Shizuku.getUid()
        } catch (_: Throwable) {
            null
        }
    }

    override fun hasBinderDied(): Boolean = binderDied

    override fun isRootVerified(): Boolean {
        val suPaths = arrayOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/data/local/su"
        )
        val binaryPresent = suPaths.any { path ->
            try {
                File(path).exists()
            } catch (_: Exception) {
                false
            }
        }
        if (!binaryPresent) return false

        return try {
            val process = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                false
            } else {
                val output = process.inputStream.bufferedReader().use { it.readText() }
                process.exitValue() == 0 && output.contains("uid=0")
            }
        } catch (_: Exception) {
            false
        }
    }

    override fun isModifyPhoneStateGranted(): Boolean =
        context.checkSelfPermission(Manifest.permission.MODIFY_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    override fun isBluetoothPrivilegedGranted(): Boolean =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_PRIVILEGED) ==
            PackageManager.PERMISSION_GRANTED

    override fun detectChipsetFamily(): String {
        val socHints = buildString {
            append(Build.HARDWARE)
            append(' ')
            append(Build.BOARD)
            append(' ')
            append(Build.SOC_MANUFACTURER)
            append(' ')
            append(Build.SOC_MODEL)
        }.lowercase()

        return when {
            socHints.contains("qcom") || socHints.contains("qualcomm") ||
                socHints.contains("snapdragon") || socHints.contains("sm") -> "Qualcomm"
            socHints.contains("exynos") || socHints.contains("samsung") ||
                socHints.contains("s5e") -> "Exynos"
            socHints.contains("mt") || socHints.contains("mediatek") ||
                socHints.contains("dimensity") || socHints.contains("helio") -> "MediaTek"
            socHints.contains("tensor") || socHints.contains("gs") -> "Google Tensor"
            else -> "Generic"
        }
    }

    override fun requestShizukuPermission(): Boolean {
        if (!isShizukuRunning()) return false
        return try {
            if (Shizuku.isPreV11()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                true
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    override fun registerShizukuListeners(onUpdate: () -> Unit, onBinderDied: () -> Unit) {
        try {
            Shizuku.addBinderReceivedListenerSticky {
                binderDied = false
                onUpdate()
            }
            Shizuku.addBinderDeadListener {
                binderDied = true
                cachedService = null
                onBinderDied()
            }
            Shizuku.addRequestPermissionResultListener { requestCode, _ ->
                if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                    onUpdate()
                }
            }
        } catch (_: Throwable) {
            // Shizuku provider unavailable in unit test or restricted environment.
        }
    }

    override suspend fun executeViaShizuku(
        action: PrivilegedRadioAction,
        bitmask: Long?
    ): PrivilegedActionResult = withContext(Dispatchers.IO) {
        if (!isShizukuRunning() || !isShizukuAuthorized()) {
            return@withContext PrivilegedActionResult.CapabilityUnavailable(
                action,
                "Shizuku service is not running or lacks user authorization."
            )
        }

        if (action == PrivilegedRadioAction.RESET_MODEM_RADIO) {
            val uid = getShizukuUid()
            if (uid != 0) {
                return@withContext PrivilegedActionResult.CapabilityUnavailable(
                    action,
                    "Modem RIL restart requires Sui/Root (UID 0); ADB shell cannot restart ril-daemon."
                )
            }
        }

        val service = obtainUserService() ?: return@withContext PrivilegedActionResult.CapabilityUnavailable(
            action,
            "Unable to bind typed Shizuku UserService."
        )

        return@withContext try {
            when (action) {
                PrivilegedRadioAction.RECONNECT_CELLULAR_DATA -> {
                    if (service.reconnectCellularData()) {
                        PrivilegedActionResult.Success(action, "Cellular data connection cycled via Shizuku UserService.")
                    } else {
                        PrivilegedActionResult.Failed(action, "Shizuku service failed to cycle mobile data.")
                    }
                }
                PrivilegedRadioAction.RECONNECT_WIFI -> {
                    if (service.reconnectWifi()) {
                        PrivilegedActionResult.Success(action, "Wi-Fi interface reconnected via Shizuku UserService.")
                    } else {
                        PrivilegedActionResult.Failed(action, "Shizuku service failed to reconnect Wi-Fi.")
                    }
                }
                PrivilegedRadioAction.SET_RAT_BITMASK -> {
                    val mask = bitmask ?: return@withContext PrivilegedActionResult.Failed(
                        action,
                        "Missing network type bitmask."
                    )
                    when (service.setAllowedNetworkTypes(mask)) {
                        SignalPrivilegeUserService.STATUS_OK ->
                            PrivilegedActionResult.Success(action, "Applied preferred network type via Shizuku telephony Binder.")
                        SignalPrivilegeUserService.STATUS_SECURITY_DENIED ->
                            PrivilegedActionResult.CapabilityUnavailable(
                                action,
                                "OEM blocked MODIFY_PHONE_STATE from Shizuku UID; use Android Settings / Phone Info."
                            )
                        else ->
                            PrivilegedActionResult.Failed(action, "Device telephony rejected network mode update.")
                    }
                }
                PrivilegedRadioAction.RESET_MODEM_RADIO -> {
                    PrivilegedActionResult.CapabilityUnavailable(
                        action,
                        "Modem RIL restart requires direct Root execution."
                    )
                }
            }
        } catch (_: RemoteException) {
            cachedService = null
            binderDied = true
            PrivilegedActionResult.Failed(action, "Shizuku binder disconnected during execution.")
        } catch (_: SecurityException) {
            PrivilegedActionResult.CapabilityUnavailable(action, "Shizuku permission denied for $action.")
        }
    }

    override suspend fun executeViaRoot(
        action: PrivilegedRadioAction,
        bitmask: Long?
    ): PrivilegedActionResult = withContext(Dispatchers.IO) {
        if (!isRootVerified()) {
            return@withContext PrivilegedActionResult.CapabilityUnavailable(
                action,
                "Verified Root (uid=0) shell is not available."
            )
        }

        val fixedCommand = when (action) {
            PrivilegedRadioAction.RECONNECT_CELLULAR_DATA ->
                "svc data disable && sleep 1 && svc data enable"
            PrivilegedRadioAction.RECONNECT_WIFI ->
                "cmd wifi reconnect"
            PrivilegedRadioAction.RESET_MODEM_RADIO ->
                "setprop ctl.restart ril-daemon"
            PrivilegedRadioAction.SET_RAT_BITMASK ->
                return@withContext PrivilegedActionResult.CapabilityUnavailable(
                    action,
                    "RAT bitmask switching requires Shizuku/Sui Telephony Binder or Android Settings."
                )
        }

        val ok = runSuCommand(fixedCommand)
        if (ok) {
            val label = when (action) {
                PrivilegedRadioAction.RECONNECT_CELLULAR_DATA -> "Cellular data bearer reconnected via Root."
                PrivilegedRadioAction.RECONNECT_WIFI -> "Wi-Fi interface reconnected via Root."
                PrivilegedRadioAction.RESET_MODEM_RADIO -> "Radio Interface Layer (ril-daemon) restarted via Root."
                PrivilegedRadioAction.SET_RAT_BITMASK -> ""
            }
            PrivilegedActionResult.Success(action, label)
        } else {
            PrivilegedActionResult.Failed(action, "Root command exited with non-zero status on this OEM.")
        }
    }

    private suspend fun obtainUserService(): ISignalPrivilegeService? {
        cachedService?.let { existing ->
            if (existing.asBinder().pingBinder()) {
                return existing
            }
            cachedService = null
        }

        val deferred = CompletableDeferred<ISignalPrivilegeService?>()
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val appVersionCode = try {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        } catch (_: Exception) {
            1
        }
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, SignalPrivilegeUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("signal_priv")
            .debuggable(isDebuggable)
            .version(appVersionCode)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val iface = ISignalPrivilegeService.Stub.asInterface(binder)
                cachedService = iface
                if (!deferred.isCompleted) deferred.complete(iface)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                cachedService = null
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }
        activeConnection = connection

        return try {
            Shizuku.bindUserService(args, connection)
            withTimeoutOrNull(3000L) { deferred.await() }
        } catch (_: Throwable) {
            null
        }
    }

    private fun runSuCommand(fixedCommand: String): Boolean {
        return try {
            val process = ProcessBuilder("su", "-c", fixedCommand)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(5, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                false
            } else {
                process.exitValue() == 0
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 4201
    }
}

/**
 * Capability detector and fail-closed privileged execution gateway per AGENTS.md Section 5.
 * Never simulates success or parses arbitrary UI shell strings.
 */
@Singleton
class RealPrivilegeGateway internal constructor(
    private val environment: PrivilegeEnvironment
) : PrivilegeGateway {

    @Inject
    constructor(@ApplicationContext context: Context) : this(AndroidPrivilegeEnvironment(context))

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshEpoch = AtomicLong(0L)
    private val commitLock = Any()
    private val _capabilityStatus = MutableStateFlow(CapabilityStatus.DEFAULT)
    override val capabilityStatus: Flow<CapabilityStatus> = _capabilityStatus.asStateFlow()

    init {
        environment.registerShizukuListeners(
            onUpdate = { refreshCapabilities() },
            onBinderDied = { refreshCapabilities() }
        )
        refreshCapabilities()
    }

    override fun refreshCapabilities() {
        val epoch = refreshEpoch.incrementAndGet()
        updateStatus(includeRootProcessCheck = false, epoch = epoch)
        scope.launch {
            updateStatus(includeRootProcessCheck = true, epoch = epoch)
        }
    }

    private fun updateStatus(includeRootProcessCheck: Boolean, epoch: Long) {
        if (refreshEpoch.get() != epoch) return
        val shizukuInstalled = environment.isShizukuInstalled()
        val shizukuRunning = environment.isShizukuRunning()
        val shizukuAuthorized = shizukuRunning && environment.isShizukuAuthorized()
        val shizukuUid = if (shizukuAuthorized) environment.getShizukuUid() else null
        val isSuiAvailable = shizukuRunning && shizukuAuthorized && shizukuUid == 0
        val isRootVerified = isSuiAvailable || (includeRootProcessCheck && environment.isRootVerified())
        val modifyPhoneStateGranted = environment.isModifyPhoneStateGranted()
        val bluetoothPrivilegedGranted = environment.isBluetoothPrivilegedGranted()
        val chipsetFamily = environment.detectChipsetFamily()

        val binderStatus = when {
            shizukuRunning -> BinderStatus.ALIVE
            environment.hasBinderDied() -> BinderStatus.DEAD
            else -> BinderStatus.UNKNOWN
        }

        val tier = when {
            isRootVerified -> CapabilityTier.ROOT_SUI
            shizukuRunning && shizukuAuthorized -> CapabilityTier.SHIZUKU
            else -> CapabilityTier.NORMAL_API
        }

        val state = when {
            tier != CapabilityTier.NORMAL_API || modifyPhoneStateGranted -> CapabilityState.AVAILABLE
            shizukuRunning && !shizukuAuthorized -> CapabilityState.PERMISSION_REQUIRED
            else -> CapabilityState.CAPABILITY_UNAVAILABLE
        }

        val actions = when (tier) {
            CapabilityTier.ROOT_SUI -> setOf(
                AllowlistedAction.NETWORK_MONITOR_START,
                AllowlistedAction.NETWORK_MONITOR_STOP,
                AllowlistedAction.NETWORK_PROBE_START,
                AllowlistedAction.NETWORK_PROBE_STOP,
                AllowlistedAction.WI_FI_SUGGESTION_ADD,
                AllowlistedAction.WI_FI_SUGGESTION_REMOVE,
                AllowlistedAction.WI_FI_RECONNECT,
                AllowlistedAction.CELLULAR_METRICS_READ,
                AllowlistedAction.ACOUSTIC_MASKING_START,
                AllowlistedAction.ACOUSTIC_MASKING_STOP,
                AllowlistedAction.DATA_WIPE
            )
            CapabilityTier.SHIZUKU -> setOf(
                AllowlistedAction.WI_FI_RECONNECT,
                AllowlistedAction.CELLULAR_METRICS_READ
            )
            CapabilityTier.NORMAL_API, CapabilityTier.UNKNOWN -> emptySet()
        }

        val newStatus = CapabilityStatus(
            tier = tier,
            state = state,
            actions = actions,
            deviceSupport = DeviceSupport(
                isShizukuInstalled = shizukuInstalled,
                isShizukuRunning = shizukuRunning,
                isShizukuAuthorized = shizukuAuthorized,
                isRootAvailable = isRootVerified,
                isSuiAvailable = isSuiAvailable,
                oem = environment.oem,
                model = environment.model,
                androidVersion = environment.androidVersion,
                chipsetFamily = chipsetFamily,
                isModifyPhoneStateGranted = modifyPhoneStateGranted,
                isBluetoothPrivilegedGranted = bluetoothPrivilegedGranted
            ),
            binderStatus = binderStatus,
            timestamp = Instant.now()
        )
        synchronized(commitLock) {
            if (refreshEpoch.get() == epoch) {
                _capabilityStatus.value = newStatus
            }
        }
    }

    override fun requestShizukuPermission(): Boolean {
        val dispatched = environment.requestShizukuPermission()
        refreshCapabilities()
        return dispatched
    }

    override suspend fun isActionAvailable(action: AllowlistedAction): Boolean =
        _capabilityStatus.value.actions.contains(action)

    override suspend fun executePrivilegedAction(action: PrivilegedRadioAction): PrivilegedActionResult {
        val status = _capabilityStatus.value
        val support = status.deviceSupport

        return when (action) {
            PrivilegedRadioAction.RECONNECT_CELLULAR_DATA,
            PrivilegedRadioAction.RECONNECT_WIFI -> {
                when {
                    support.isShizukuRunning && support.isShizukuAuthorized ->
                        environment.executeViaShizuku(action)
                    support.isRootAvailable ->
                        environment.executeViaRoot(action)
                    support.isShizukuRunning && !support.isShizukuAuthorized ->
                        PrivilegedActionResult.CapabilityUnavailable(
                            action,
                            "Shizuku is running but permission has not been granted yet."
                        )
                    else ->
                        PrivilegedActionResult.CapabilityUnavailable(
                            action,
                            "Requires active Shizuku or Root access; falling back to Android Settings."
                        )
                }
            }
            PrivilegedRadioAction.RESET_MODEM_RADIO -> {
                if (support.isRootAvailable) {
                    environment.executeViaRoot(action)
                } else {
                    PrivilegedActionResult.CapabilityUnavailable(
                        action,
                        "Modem RIL reset requires verified Root (UID 0) access."
                    )
                }
            }
            PrivilegedRadioAction.SET_RAT_BITMASK -> {
                PrivilegedActionResult.CapabilityUnavailable(
                    action,
                    "Use setAllowedNetworkTypes(bitmask) with an explicit NetworkMode bitmask."
                )
            }
        }
    }

    override suspend fun setAllowedNetworkTypes(bitmask: Long): PrivilegedActionResult {
        val support = _capabilityStatus.value.deviceSupport
        return when {
            support.isShizukuRunning && support.isShizukuAuthorized ->
                environment.executeViaShizuku(PrivilegedRadioAction.SET_RAT_BITMASK, bitmask)
            support.isRootAvailable ->
                environment.executeViaRoot(PrivilegedRadioAction.SET_RAT_BITMASK, bitmask)
            else ->
                PrivilegedActionResult.CapabilityUnavailable(
                    PrivilegedRadioAction.SET_RAT_BITMASK,
                    "Direct RAT mode locking requires authorized Shizuku or Root."
                )
        }
    }

    override suspend fun applyBandFilter(
        lteBands: Set<Int>,
        nrBands: Set<Int>
    ): PrivilegedActionResult {
        val support = _capabilityStatus.value.deviceSupport
        val chipset = support.chipsetFamily ?: "Generic"
        if (!support.isRootAvailable) {
            return PrivilegedActionResult.CapabilityUnavailable(
                PrivilegedRadioAction.SET_RAT_BITMASK,
                "Cellular band locking requires verified Root/Sui and an OEM-specific modem adapter ($chipset)."
            )
        }

        // Fail closed: chipset-specific NV/engineer-mode modem band tables vary by vendor/baseband
        // and cannot be claimed as applied without a verified OEM modem adapter response.
        return PrivilegedActionResult.CapabilityUnavailable(
            PrivilegedRadioAction.SET_RAT_BITMASK,
            "No verified $chipset modem band-lock driver is active on this build; use Phone Info or Operator Settings."
        )
    }
}
