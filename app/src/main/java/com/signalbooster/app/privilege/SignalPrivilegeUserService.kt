package com.signalbooster.app.privilege

import android.content.Context
import android.os.Build
import android.os.Process
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.annotation.Keep
import java.util.concurrent.TimeUnit

/**
 * Typed Shizuku UserService running in Shizuku's privileged process (ADB shell UID 2000 or Sui UID 0).
 * Accepts no arbitrary shell strings from the UI; exposes only fixed allowlisted operations.
 */
@Keep
class SignalPrivilegeUserService : ISignalPrivilegeService.Stub {

    private val serviceContext: Context?

    constructor() {
        this.serviceContext = null
    }

    @Keep
    constructor(context: Context) {
        this.serviceContext = context
    }

    override fun getUid(): Int = Process.myUid()

    override fun reconnectCellularData(): Boolean {
        return runFixedCommand("svc", "data", "disable") &&
            run {
                try {
                    Thread.sleep(600L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
                runFixedCommand("svc", "data", "enable")
            }
    }

    override fun reconnectWifi(): Boolean {
        return runFixedCommand("cmd", "wifi", "reconnect")
    }

    override fun setAllowedNetworkTypes(bitmask: Long): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return STATUS_UNSUPPORTED
        }
        val ctx = serviceContext ?: return STATUS_UNSUPPORTED
        val baseTm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return STATUS_UNSUPPORTED

        val subId = SubscriptionManager.getActiveDataSubscriptionId()
        val tm = if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            baseTm.createForSubscriptionId(subId)
        } else {
            baseTm
        }

        return try {
            tm.setAllowedNetworkTypesForReason(
                TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER,
                bitmask
            )
            STATUS_OK
        } catch (_: SecurityException) {
            STATUS_SECURITY_DENIED
        } catch (_: Exception) {
            STATUS_UNSUPPORTED
        }
    }

    private fun runFixedCommand(vararg args: String): Boolean {
        return try {
            val process = ProcessBuilder(*args)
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

    companion object {
        const val STATUS_OK = 0
        const val STATUS_SECURITY_DENIED = -1
        const val STATUS_UNSUPPORTED = -2
    }
}
