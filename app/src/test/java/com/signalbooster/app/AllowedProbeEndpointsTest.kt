package com.signalbooster.app

import com.signalbooster.app.domain.models.AllowedProbeEndpoints
import com.signalbooster.app.domain.models.NetworkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowedProbeEndpointsTest {

    @Test
    fun resolveOrDefaultAcceptsAllConfiguredEndpointsIncludingCloudflareEdge() {
        val expectedUrls = listOf(
            "https://connectivitycheck.gstatic.com/generate_204",
            "https://www.google.com/generate_204",
            "https://1.1.1.1",
            "https://www.cloudflare.com/generate_204"
        )

        expectedUrls.forEach { url ->
            assertTrue("Expected $url to be allowlisted", AllowedProbeEndpoints.isAllowed(url))
            assertEquals(url, AllowedProbeEndpoints.resolveOrDefault(url))
        }
    }

    @Test
    fun resolveOrDefaultRejectsArbitraryOrUnverifiedUrls() {
        val untrusted = listOf(
            "http://connectivitycheck.gstatic.com/generate_204",
            "https://evil.example.com/probe",
            "https://www.cloudflare.com/other-path",
            ""
        )

        untrusted.forEach { url ->
            assertFalse("Unexpectedly allowed $url", AllowedProbeEndpoints.isAllowed(url))
            assertEquals(AllowedProbeEndpoints.DEFAULT_URL, AllowedProbeEndpoints.resolveOrDefault(url))
        }
    }

    @Test
    fun networkModeBitmasksMatchAndroidTelephonyManagerConstants() {
        val lte = 1L shl 12       // NETWORK_TYPE_BITMASK_LTE (4096)
        val lteCa = 1L shl 18     // NETWORK_TYPE_BITMASK_LTE_CA (262144)
        val nr = 1L shl 19        // NETWORK_TYPE_BITMASK_NR (524288)
        val umts = 1L shl 2       // NETWORK_TYPE_BITMASK_UMTS (4)
        val hsdpa = 1L shl 7      // NETWORK_TYPE_BITMASK_HSDPA (128)
        val hsupa = 1L shl 8      // NETWORK_TYPE_BITMASK_HSUPA (256)
        val hspa = 1L shl 9       // NETWORK_TYPE_BITMASK_HSPA (512)
        val hspap = 1L shl 14     // NETWORK_TYPE_BITMASK_HSPAP (16384)
        val gprs = 1L shl 0       // NETWORK_TYPE_BITMASK_GPRS (1)
        val edge = 1L shl 1       // NETWORK_TYPE_BITMASK_EDGE (2)
        val gsm = 1L shl 15       // NETWORK_TYPE_BITMASK_GSM (32768)

        assertEquals(lte or lteCa, NetworkMode.LTE_ONLY.bitmask)
        assertEquals(nr, NetworkMode.NR_ONLY.bitmask)
        assertEquals(nr or lte or lteCa, NetworkMode.NR_LTE.bitmask)
        assertEquals(umts or hsdpa or hsupa or hspa or hspap, NetworkMode.WCDMA_ONLY.bitmask)
        assertEquals(gsm or gprs or edge, NetworkMode.GSM_ONLY.bitmask)
        assertTrue(NetworkMode.AUTOMATIC.bitmask != 0L)
    }
}
