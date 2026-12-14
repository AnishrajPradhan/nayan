package com.example.sos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed class SosLocationState {
    data object Idle : SosLocationState()
    data object PermissionRequired : SosLocationState()
    data object Locating : SosLocationState()
    data class Ready(val snapshot: SosLocationSnapshot) : SosLocationState()
    data class Unavailable(val reason: String) : SosLocationState()
}

/**
 * Fetches on-device GPS / network location using FusedLocationProviderClient with automatic
 * offline LocationManager fallback, and launches zero-permission Android system intents for
 * quick dialing and location sharing.
 */
object SosLocationProvider {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): SosLocationState {
        if (!hasLocationPermission(context)) {
            return SosLocationState.PermissionRequired
        }

        val appContext = context.applicationContext
        val hasFine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        // 1. Try FusedLocationProviderClient current location (up to 4.5s)
        val fusedCurrent = withTimeoutOrNull(4_500L) {
            fetchFusedCurrentLocation(appContext, hasFine)
        }
        if (fusedCurrent != null) {
            return SosLocationState.Ready(fusedCurrent.toSnapshot())
        }

        // 2. Try FusedLocationProviderClient last known location (fast cached fix)
        val fusedLast = withTimeoutOrNull(1_500L) {
            fetchFusedLastLocation(appContext)
        }
        if (fusedLast != null) {
            return SosLocationState.Ready(fusedLast.toSnapshot())
        }

        // 3. Offline pure-Android LocationManager fallback (works without Play Services / network)
        val managerLocation = withContext(Dispatchers.Main) {
            fetchBestLocationManagerFix(appContext, hasFine)
        }
        if (managerLocation != null) {
            return SosLocationState.Ready(managerLocation.toSnapshot())
        }

        return SosLocationState.Unavailable("GPS signal unavailable indoors. You can still call or text caregiver.")
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFusedCurrentLocation(
        context: Context,
        hasFine: Boolean
    ): Location? = suspendCancellableCoroutine { cont ->
        try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val tokenSource = CancellationTokenSource()
            cont.invokeOnCancellation { tokenSource.cancel() }
            val priority = if (hasFine) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }
            client.getCurrentLocation(priority, tokenSource.token)
                .addOnSuccessListener { location ->
                    if (cont.isActive) cont.resume(location)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFusedLastLocation(context: Context): Location? =
        suspendCancellableCoroutine { cont ->
            try {
                val client = LocationServices.getFusedLocationProviderClient(context)
                client.lastLocation
                    .addOnSuccessListener { location ->
                        if (cont.isActive) cont.resume(location)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

    @SuppressLint("MissingPermission")
    private suspend fun fetchBestLocationManagerFix(
        context: Context,
        hasFine: Boolean
    ): Location? {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = buildList {
            if (hasFine && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
            if (locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) {
                add(LocationManager.PASSIVE_PROVIDER)
            }
        }

        // Check active current fix with short timeout on primary enabled provider
        val primaryProvider = providers.firstOrNull()
        if (primaryProvider != null) {
            val fresh = withTimeoutOrNull(2_500L) {
                suspendCancellableCoroutine { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    try {
                        LocationManagerCompat.getCurrentLocation(
                            locationManager,
                            primaryProvider,
                            signal,
                            ContextCompat.getMainExecutor(context)
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (fresh != null) return fresh
        }

        // Fall back to freshest last known fix across providers
        return providers.mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }

    private fun Location.toSnapshot(): SosLocationSnapshot = SosLocationSnapshot(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracy,
        provider = provider ?: "gps",
        timestampMs = time.takeIf { it > 0L } ?: System.currentTimeMillis()
    )

    fun launchEmergencyDialer(context: Context, rawPhone: String): Boolean {
        val uriString = SosLocationMessageFormatter.buildDialUriString(rawPhone)
        return try {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse(uriString)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchSmsLocationMessage(
        context: Context,
        rawPhone: String,
        message: String
    ): Boolean {
        val smsUri = Uri.parse(SosLocationMessageFormatter.buildSmsUriString(rawPhone))
        return try {
            val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
            true
        } catch (_: Exception) {
            launchGeneralShareSheet(context, message)
        }
    }

    fun launchGeneralShareSheet(context: Context, message: String): Boolean {
        return try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Emergency SOS Location")
                putExtra(Intent.EXTRA_TEXT, message)
            }
            val chooser = Intent.createChooser(shareIntent, "Share SOS location").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun triggerSosHapticPulse(context: Context, strong: Boolean = false) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() != true) return

            val durationMs = if (strong) 220L else 60L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (strong) VibrationEffect.DEFAULT_AMPLITUDE else 140
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }
}
