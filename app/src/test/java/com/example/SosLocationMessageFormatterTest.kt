package com.example

import com.example.sos.SosLocationMessageFormatter
import com.example.sos.SosLocationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SosLocationMessageFormatterTest {

    @Test
    fun normalizesAndValidatesPhoneNumbersAndUris() {
        assertEquals("+15550199", SosLocationMessageFormatter.normalizePhoneNumber(" +1 (555) 0199 "))
        assertEquals("911", SosLocationMessageFormatter.normalizePhoneNumber("911"))
        assertEquals("", SosLocationMessageFormatter.normalizePhoneNumber("   "))

        assertTrue(SosLocationMessageFormatter.isValidPhoneNumber("+1 (555) 0199"))
        assertTrue(SosLocationMessageFormatter.isValidPhoneNumber("112"))
        assertFalse(SosLocationMessageFormatter.isValidPhoneNumber("12"))
        assertFalse(SosLocationMessageFormatter.isValidPhoneNumber("abc"))

        assertEquals("tel:+15550199", SosLocationMessageFormatter.buildDialUriString("+1 555-0199"))
        assertEquals("smsto:+15550199", SosLocationMessageFormatter.buildSmsUriString("+1 555-0199"))
    }

    @Test
    fun formatsCoordinatesMapsUrlAndBadgeForHemispheres() {
        assertEquals(
            "37.4220° N, 122.0840° W",
            SosLocationMessageFormatter.formatCoordinates(37.421998, -122.084000)
        )
        assertEquals(
            "33.8688° S, 151.2093° E",
            SosLocationMessageFormatter.formatCoordinates(-33.8688, 151.2093)
        )
        assertEquals(
            "https://maps.google.com/?q=37.421998,-122.084000",
            SosLocationMessageFormatter.buildGoogleMapsUrl(37.421998, -122.084000)
        )

        val snapshot = SosLocationSnapshot(
            latitude = 37.421998,
            longitude = -122.084000,
            accuracyMeters = 11.6f,
            provider = "gps"
        )
        assertEquals(
            "37.4220° N, 122.0840° W (±12m)",
            SosLocationMessageFormatter.formatLocationBadgeText(snapshot)
        )
    }

    @Test
    fun buildsCompleteEmergencyMessageWithAndWithoutLocation() {
        val snapshot = SosLocationSnapshot(
            latitude = 28.613939,
            longitude = 77.209021,
            accuracyMeters = 8.2f,
            provider = "fused"
        )
        val withGps = SosLocationMessageFormatter.buildEmergencyMessage(
            caregiverName = "Maya",
            location = snapshot
        )
        assertTrue(withGps.contains("Hi Maya — EMERGENCY SOS from Nayan."))
        assertTrue(withGps.contains("28.6139° N, 77.2090° E"))
        assertTrue(withGps.contains("±8m"))
        assertTrue(withGps.contains("https://maps.google.com/?q=28.613939,77.209021"))

        val withoutGps = SosLocationMessageFormatter.buildEmergencyMessage(
            caregiverName = "Primary Caregiver",
            location = null
        )
        assertTrue(withoutGps.contains("EMERGENCY SOS from Nayan."))
        assertTrue(withoutGps.contains("Location fix is currently unavailable"))
    }
}
