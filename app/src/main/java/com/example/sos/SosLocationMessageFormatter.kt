package com.example.sos

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class SosLocationSnapshot(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val provider: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Pure-Kotlin formatter for Emergency SOS quick-dial URIs, phone validation,
 * GPS coordinate display, Google Maps deep-links, and caregiver alert messages.
 */
object SosLocationMessageFormatter {

    fun normalizePhoneNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (hasLeadingPlus) "+$digits" else digits
    }

    fun isValidPhoneNumber(raw: String): Boolean {
        val normalized = normalizePhoneNumber(raw)
        val digitCount = normalized.count { it.isDigit() }
        return digitCount in 3..18
    }

    fun buildDialUriString(rawPhone: String): String {
        val normalized = normalizePhoneNumber(rawPhone)
        return "tel:$normalized"
    }

    fun buildSmsUriString(rawPhone: String): String {
        val normalized = normalizePhoneNumber(rawPhone)
        return "smsto:$normalized"
    }

    fun buildGoogleMapsUrl(latitude: Double, longitude: Double): String {
        return String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", latitude, longitude)
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String {
        val latDir = if (latitude >= 0.0) "N" else "S"
        val lonDir = if (longitude >= 0.0) "E" else "W"
        return String.format(
            Locale.US,
            "%.4f° %s, %.4f° %s",
            abs(latitude),
            latDir,
            abs(longitude),
            lonDir
        )
    }

    fun formatLocationBadgeText(snapshot: SosLocationSnapshot): String {
        val coords = formatCoordinates(snapshot.latitude, snapshot.longitude)
        val acc = snapshot.accuracyMeters.takeIf { it > 0f }?.roundToInt()
        return if (acc != null) "$coords (±${acc}m)" else coords
    }

    fun buildEmergencyMessage(
        caregiverName: String,
        location: SosLocationSnapshot?,
        extraNote: String? = null
    ): String {
        val greeting = caregiverName.trim().takeIf { it.isNotEmpty() }?.let { "Hi $it — " } ?: ""
        val header = "${greeting}EMERGENCY SOS from Nayan. I need immediate assistance."

        val locationBlock = if (location != null) {
            val coords = formatCoordinates(location.latitude, location.longitude)
            val mapsUrl = buildGoogleMapsUrl(location.latitude, location.longitude)
            val accText = location.accuracyMeters.takeIf { it > 0f }?.roundToInt()?.let { " (accuracy ±${it}m)" } ?: ""
            "My current location: $coords$accText\nMap: $mapsUrl"
        } else {
            "Location fix is currently unavailable. Please call me right away."
        }

        val noteBlock = extraNote?.trim()?.takeIf { it.isNotEmpty() }?.let { "\nNote: $it" } ?: ""
        return "$header\n$locationBlock$noteBlock"
    }
}
