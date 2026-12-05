package com.signalbooster.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManifestSafetyInstrumentedTest {

    @Test
    fun version1ManifestDoesNotRequestRecordAudioPermission() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = packageInfo.requestedPermissions?.toSet() ?: emptySet()

        assertFalse(
            "Version 1 must not request RECORD_AUDIO",
            requested.contains(Manifest.permission.RECORD_AUDIO)
        )
    }

    @Test
    fun foregroundServicesAreNonExportedWithExpectedTypes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SERVICES
        )
        val services = packageInfo.services?.associateBy { it.name } ?: emptyMap()

        val maskingService = services["com.signalbooster.app.privacy.AcousticMaskingService"]
        assertNotNull("AcousticMaskingService must be declared", maskingService)
        assertFalse("AcousticMaskingService must not be exported", maskingService?.exported ?: true)
        assertTrue(
            "AcousticMaskingService must declare mediaPlayback FGS type",
            ((maskingService?.foregroundServiceType ?: 0) and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) != 0
        )

        val stabilizerService = services["com.signalbooster.app.platform.ConnectionStabilizerService"]
        assertNotNull("ConnectionStabilizerService must be declared", stabilizerService)
        assertFalse("ConnectionStabilizerService must not be exported", stabilizerService?.exported ?: true)
        assertTrue(
            "ConnectionStabilizerService must declare dataSync FGS type",
            ((stabilizerService?.foregroundServiceType ?: 0) and ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) != 0
        )

        val userService = services["com.signalbooster.app.privilege.SignalPrivilegeUserService"]
        assertNull("Shizuku UserService must not be exposed as a manifest Service component", userService)
    }
}
