package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles

@Composable
fun OfflineStatusPill(
    text: String = stringResource(R.string.badge_offline_on_device),
    containerColor: Color = NayanColors.OfflineContainer,
    contentColor: Color = NayanColors.OnOfflineContainer,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor
    ) {
        Text(
            text = text,
            style = NayanTextStyles.LabelSm,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SosPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cd = stringResource(R.string.cd_emergency_sos)
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = cd }
            .testTag("sos_button"),
        shape = CircleShape,
        color = NayanColors.Sos
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = stringResource(R.string.action_sos),
                style = NayanTextStyles.LabelLg,
                color = NayanColors.OnSos
            )
        }
    }
}

/**
 * Shared Top Bar for secondary screens:
 * [Circular Back Arrow + "Change mode"] — ["Offline • On-Device"] — [Red "SOS" pill]
 */
@Composable
fun NayanModeTopBar(
    onBackClick: () -> Unit,
    onSosClick: () -> Unit,
    modifier: Modifier = Modifier,
    translucentOverlay: Boolean = false
) {
    val barModifier = if (translucentOverlay) {
        modifier
            .fillMaxWidth()
            .background(NayanColors.SurfacePeach.copy(alpha = 0.92f))
    } else {
        modifier.fillMaxWidth()
    }

    Box(modifier = barModifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (translucentOverlay) 16.dp else 0.dp,
                    vertical = if (translucentOverlay) 8.dp else 0.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onBackClick)
                    .padding(end = 4.dp)
                    .testTag("change_mode_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = NayanColors.SurfaceContainer,
                    border = BorderStroke(1.dp, NayanColors.OutlineVariant),
                    shadowElevation = 1.dp,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_change_mode),
                            tint = NayanColors.OnSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_change_mode),
                    style = NayanTextStyles.LabelLg,
                    color = NayanColors.OnSurface,
                    maxLines = 1
                )
            }

            OfflineStatusPill(modifier = Modifier.padding(horizontal = 4.dp))

            SosPillButton(onClick = onSosClick)
        }
    }
}

/**
 * Shared Top Bar for Home (Mode Selection):
 * ["Nayan" Fraunces] — ["Offline • On-Device"] — [Red "SOS" pill]
 */
@Composable
fun NayanHomeTopBar(
    onSosClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = NayanTextStyles.TitleFrauncesMd,
            color = NayanColors.OnSurface
        )
        OfflineStatusPill()
        SosPillButton(onClick = onSosClick)
    }
}

@Composable
fun NayanPrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeightDp: Int = 56,
    testTagName: String = "primary_pill_button"
) {
    Surface(
        modifier = modifier
            .heightIn(min = minHeightDp.dp)
            .clip(CircleShape)
            .then(
                if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
            )
            .testTag(testTagName),
        shape = CircleShape,
        color = if (enabled) NayanColors.Primary else NayanColors.SurfaceContainerHighest
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = text,
                style = NayanTextStyles.LabelLg,
                color = if (enabled) NayanColors.OnPrimary else NayanColors.OnSurfaceVariant
            )
        }
    }
}

@Composable
fun NayanOutlinedPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    testTagName: String = "outlined_pill_button"
) {
    Surface(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTagName),
        shape = CircleShape,
        color = NayanColors.SurfaceContainer,
        border = BorderStroke(2.dp, NayanColors.Primary)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = NayanTextStyles.LabelLg,
                color = NayanColors.OnSurface
            )
        }
    }
}
