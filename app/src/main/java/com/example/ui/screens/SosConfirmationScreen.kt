package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sos.SosLocationMessageFormatter
import com.example.sos.SosLocationProvider
import com.example.sos.SosLocationSnapshot
import com.example.sos.SosLocationState
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SosConfirmationScreen(
    caregiverName: String,
    caregiverPhone: String,
    autoShareLocationOnSos: Boolean,
    onAnnounce: (String) -> Unit,
    onCancel: () -> Unit,
    onCallTriggered: () -> Unit,
    onLocationShared: (viaSms: Boolean, hasCoordinates: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var secondsRemaining by remember { mutableIntStateOf(5) }
    var countdownActive by remember { mutableStateOf(true) }
    var dialerOpened by remember { mutableStateOf(false) }
    var locationSharedFeedback by remember { mutableStateOf<String?>(null) }
    var locationState by remember {
        mutableStateOf<SosLocationState>(
            if (autoShareLocationOnSos) {
                if (SosLocationProvider.hasLocationPermission(context)) {
                    SosLocationState.Locating
                } else {
                    SosLocationState.PermissionRequired
                }
            } else {
                SosLocationState.Idle
            }
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }

    fun refreshLocation() {
        scope.launch {
            locationState = SosLocationState.Locating
            locationState = SosLocationProvider.fetchCurrentLocation(context)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            refreshLocation()
        } else {
            locationState = SosLocationState.PermissionRequired
        }
    }

    fun triggerQuickDial() {
        countdownActive = false
        secondsRemaining = 0
        dialerOpened = true
        SosLocationProvider.triggerSosHapticPulse(context, strong = true)
        onCallTriggered()
        onAnnounce("Opening dialer for $caregiverName")
        SosLocationProvider.launchEmergencyDialer(context, caregiverPhone)
    }

    fun triggerLocationShare(viaSms: Boolean) {
        countdownActive = false
        val snapshot: SosLocationSnapshot? = (locationState as? SosLocationState.Ready)?.snapshot
        val message = SosLocationMessageFormatter.buildEmergencyMessage(
            caregiverName = caregiverName,
            location = snapshot
        )
        SosLocationProvider.triggerSosHapticPulse(context, strong = false)
        val launched = if (viaSms) {
            SosLocationProvider.launchSmsLocationMessage(context, caregiverPhone, message)
        } else {
            SosLocationProvider.launchGeneralShareSheet(context, message)
        }
        if (launched) {
            onLocationShared(viaSms, snapshot != null)
            locationSharedFeedback = if (snapshot != null) {
                "Location message prepared for $caregiverName"
            } else {
                "SOS message prepared (GPS fix pending)"
            }
            onAnnounce("Opening emergency location message")
        }
    }

    // Request or fetch live GPS coordinates immediately on entering SOS screen
    LaunchedEffect(autoShareLocationOnSos) {
        if (!autoShareLocationOnSos) return@LaunchedEffect
        if (SosLocationProvider.hasLocationPermission(context)) {
            refreshLocation()
        } else if (!permissionRequested) {
            permissionRequested = true
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // 5-second accessible countdown before auto-opening cellular dialer
    LaunchedEffect(countdownActive) {
        if (!countdownActive || dialerOpened) return@LaunchedEffect
        if (secondsRemaining == 5) {
            onAnnounce("Emergency SOS. Calling $caregiverName in 5 seconds. Tap cancel to stop.")
        }
        while (countdownActive && secondsRemaining > 0) {
            SosLocationProvider.triggerSosHapticPulse(context, strong = false)
            delay(1_000L)
            if (!countdownActive) return@LaunchedEffect
            secondsRemaining -= 1
            if (secondsRemaining in 1..3) {
                onAnnounce("$secondsRemaining")
            }
        }
        if (countdownActive && secondsRemaining == 0 && !dialerOpened) {
            triggerQuickDial()
        }
    }

    val normalizedPhone = SosLocationMessageFormatter.normalizePhoneNumber(caregiverPhone)
        .ifBlank { caregiverPhone }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NayanColors.SosScrim),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top 4dp red SOS border accent matching border-t-4 border-sos
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(NayanColors.Sos)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.sos_label),
                        style = NayanTextStyles.LabelSm,
                        color = NayanColors.Sos
                    )
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.Sos
                    ) {
                        Text(
                            text = stringResource(R.string.badge_offline_cellular),
                            style = NayanTextStyles.LabelSm,
                            color = NayanColors.OnSos,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Giant Fraunces Countdown + Caregiver Contact + Live GPS Location Card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (dialerOpened) "✓" else secondsRemaining.toString(),
                        style = NayanTextStyles.DisplayLg,
                        color = NayanColors.OnSosScrim,
                        modifier = Modifier.testTag("sos_countdown_text")
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 10.dp)
                    ) {
                        Text(
                            text = when {
                                dialerOpened -> "Dialer opened for $caregiverName"
                                !countdownActive -> "Emergency SOS paused"
                                else -> "Calling $caregiverName"
                            },
                            style = NayanTextStyles.ScreenTitle,
                            color = NayanColors.OnSosScrim,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = when {
                                locationSharedFeedback != null -> locationSharedFeedback.orEmpty()
                                dialerOpened -> "Caregiver number: $normalizedPhone"
                                !countdownActive -> "Use Call Now or Text Location below."
                                else -> stringResource(R.string.sos_subtitle)
                            },
                            style = NayanTextStyles.BodyLg,
                            color = NayanColors.OnSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (!dialerOpened) {
                            Text(
                                text = normalizedPhone,
                                style = NayanTextStyles.LabelLg,
                                color = NayanColors.Sos
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Live GPS Location Status Card
                    SosLocationStatusCard(
                        locationState = locationState,
                        onRequestPermission = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        onRefreshLocation = { refreshLocation() }
                    )
                }

                // Quick Dial + Location Sharing Actions + Giant 72dp Cancel CTA
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Immediate Quick Dial Button
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.Sos,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { triggerQuickDial() }
                                .testTag("sos_call_now_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Call,
                                    contentDescription = null,
                                    tint = NayanColors.OnSos,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Call Now",
                                    style = NayanTextStyles.LabelLg,
                                    color = NayanColors.OnSos
                                )
                            }
                        }

                        // Text Live Location via SMS
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer,
                            border = BorderStroke(2.dp, NayanColors.Sos),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { triggerLocationShare(viaSms = true) }
                                .testTag("sos_text_location_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Sms,
                                    contentDescription = null,
                                    tint = NayanColors.Sos,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Text Location",
                                    style = NayanTextStyles.LabelLg,
                                    color = NayanColors.Sos
                                )
                            }
                        }
                    }

                    // Secondary Share Sheet Option (WhatsApp, Messaging apps, Email)
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.SurfaceContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { triggerLocationShare(viaSms = false) }
                                .testTag("sos_share_other_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = null,
                                    tint = NayanColors.OnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Share GPS via other app",
                                    style = NayanTextStyles.LabelLg,
                                    color = NayanColors.OnSurface
                                )
                            }
                        }
                    }

                    // Giant 72dp Dark Pill Cancel / Return CTA
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.Primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                countdownActive = false
                                onCancel()
                            }
                            .testTag("sos_cancel_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                        ) {
                            Text(
                                text = if (dialerOpened || !countdownActive) "Return" else stringResource(R.string.action_cancel),
                                style = NayanTextStyles.HeadlineMd,
                                color = NayanColors.OnPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SosLocationStatusCard(
    locationState: SosLocationState,
    onRequestPermission: () -> Unit,
    onRefreshLocation: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NayanColors.SurfaceContainer,
        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sos_location_status_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        when (locationState) {
                            is SosLocationState.Ready -> NayanColors.OfflineContainer
                            is SosLocationState.PermissionRequired,
                            is SosLocationState.Unavailable -> NayanColors.WarningContainer
                            else -> NayanColors.SurfacePeach
                        }
                    )
            ) {
                if (locationState is SosLocationState.Locating) {
                    CircularProgressIndicator(
                        color = NayanColors.Sos,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = null,
                        tint = when (locationState) {
                            is SosLocationState.Ready -> NayanColors.OnOfflineContainer
                            is SosLocationState.PermissionRequired,
                            is SosLocationState.Unavailable -> NayanColors.OnWarningContainer
                            else -> NayanColors.OnSurface
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = when (locationState) {
                        is SosLocationState.Ready -> "LIVE GPS LOCATION READY"
                        is SosLocationState.Locating -> "LOCATING GPS…"
                        is SosLocationState.PermissionRequired -> "LOCATION PERMISSION NEEDED"
                        is SosLocationState.Unavailable -> "GPS SIGNAL UNAVAILABLE"
                        SosLocationState.Idle -> "GPS LOCATION SHARING OFF"
                    },
                    style = NayanTextStyles.LabelSm,
                    color = when (locationState) {
                        is SosLocationState.Ready -> NayanColors.OnOfflineContainer
                        is SosLocationState.PermissionRequired -> NayanColors.Sos
                        else -> NayanColors.OnSurfaceMuted
                    }
                )
                Text(
                    text = when (locationState) {
                        is SosLocationState.Ready -> SosLocationMessageFormatter.formatLocationBadgeText(locationState.snapshot)
                        is SosLocationState.Locating -> "Acquiring satellite coordinates for caregiver…"
                        is SosLocationState.PermissionRequired -> "Tap Enable to attach live coordinates to SOS text."
                        is SosLocationState.Unavailable -> locationState.reason
                        SosLocationState.Idle -> "Tap Text Location to alert caregiver without GPS."
                    },
                    style = NayanTextStyles.BodyMd,
                    color = NayanColors.OnSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when (locationState) {
                is SosLocationState.PermissionRequired -> {
                    Surface(
                        shape = CircleShape,
                        color = NayanColors.Sos,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onRequestPermission)
                            .testTag("sos_enable_location_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Enable",
                                style = NayanTextStyles.LabelSm,
                                color = NayanColors.OnSos
                            )
                        }
                    }
                }

                is SosLocationState.Ready,
                is SosLocationState.Unavailable -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onRefreshLocation)
                            .testTag("sos_refresh_location_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh GPS location",
                            tint = NayanColors.OnSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                else -> Unit
            }
        }
    }
}
