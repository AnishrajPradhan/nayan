package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.sos.SosLocationMessageFormatter
import com.example.ui.theme.NayanColors
import com.example.ui.theme.NayanTextStyles

@Composable
fun CaregiverSosContactCard(
    caregiverName: String,
    caregiverPhone: String,
    autoShareLocationOnSos: Boolean,
    onSaveContact: (name: String, phone: String, autoShareLocation: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf(caregiverName) }
    var draftPhone by remember { mutableStateOf(caregiverPhone) }
    var draftAutoLocation by remember { mutableStateOf(autoShareLocationOnSos) }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(caregiverName, caregiverPhone, autoShareLocationOnSos) {
        draftName = caregiverName
        draftPhone = caregiverPhone
        draftAutoLocation = autoShareLocationOnSos
    }

    val isPhoneValid = SosLocationMessageFormatter.isValidPhoneNumber(draftPhone)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NayanColors.SurfaceContainer,
        border = BorderStroke(1.dp, NayanColors.OutlineVariant),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(vertical = 2.dp)
                    .testTag("caregiver_sos_contact_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(NayanColors.SosScrim)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Call,
                            contentDescription = null,
                            tint = NayanColors.Sos,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "EMERGENCY SOS CONTACT",
                            style = NayanTextStyles.LabelSm,
                            color = NayanColors.Sos
                        )
                        Text(
                            text = "$caregiverName • $caregiverPhone",
                            style = NayanTextStyles.BodyMd,
                            color = NayanColors.OnSurface
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse SOS contact" else "Edit SOS contact",
                    tint = NayanColors.OnSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            if (expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "CAREGIVER NAME",
                            style = NayanTextStyles.LabelSm,
                            color = NayanColors.OnSurfaceMuted
                        )
                        OutlinedTextField(
                            value = draftName,
                            onValueChange = {
                                draftName = it
                                feedback = null
                            },
                            placeholder = {
                                Text(
                                    text = "e.g., Maya (Daughter)",
                                    style = NayanTextStyles.BodyLg,
                                    color = NayanColors.OnSurfaceMuted
                                )
                            },
                            singleLine = true,
                            textStyle = NayanTextStyles.BodyLg.copy(color = NayanColors.OnSurface),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NayanColors.SurfaceContainerLow,
                                unfocusedContainerColor = NayanColors.SurfaceContainerLow,
                                focusedBorderColor = NayanColors.Primary,
                                unfocusedBorderColor = NayanColors.OutlineVariant,
                                cursorColor = NayanColors.Primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("caregiver_sos_name_input")
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "EMERGENCY PHONE",
                            style = NayanTextStyles.LabelSm,
                            color = NayanColors.OnSurfaceMuted
                        )
                        OutlinedTextField(
                            value = draftPhone,
                            onValueChange = {
                                draftPhone = it
                                feedback = null
                            },
                            placeholder = {
                                Text(
                                    text = "+15550199",
                                    style = NayanTextStyles.BodyLg,
                                    color = NayanColors.OnSurfaceMuted
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            isError = draftPhone.isNotBlank() && !isPhoneValid,
                            textStyle = NayanTextStyles.BodyLg.copy(color = NayanColors.OnSurface),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = NayanColors.SurfaceContainerLow,
                                unfocusedContainerColor = NayanColors.SurfaceContainerLow,
                                focusedBorderColor = NayanColors.Primary,
                                unfocusedBorderColor = NayanColors.OutlineVariant,
                                errorBorderColor = NayanColors.Sos,
                                cursorColor = NayanColors.Primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("caregiver_sos_phone_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Include GPS location in SOS",
                                style = NayanTextStyles.LabelLg,
                                color = NayanColors.OnSurface
                            )
                            Text(
                                text = "Prepares live coordinates and map link to share",
                                style = NayanTextStyles.LabelSm,
                                color = NayanColors.OnSurfaceMuted
                            )
                        }
                        Switch(
                            checked = draftAutoLocation,
                            onCheckedChange = {
                                draftAutoLocation = it
                                feedback = null
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NayanColors.OnPrimary,
                                checkedTrackColor = NayanColors.Sos,
                                uncheckedThumbColor = NayanColors.OnSurfaceVariant,
                                uncheckedTrackColor = NayanColors.SurfaceContainerHighest
                            ),
                            modifier = Modifier.testTag("caregiver_sos_location_switch")
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isPhoneValid) NayanColors.Sos else NayanColors.SurfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = isPhoneValid, role = Role.Button) {
                                val normalized = SosLocationMessageFormatter.normalizePhoneNumber(draftPhone)
                                onSaveContact(
                                    draftName.trim().ifBlank { "Primary Caregiver" },
                                    normalized,
                                    draftAutoLocation
                                )
                                feedback = "Saved SOS contact offline"
                            }
                            .testTag("caregiver_sos_save_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Save SOS contact",
                                style = NayanTextStyles.LabelLg,
                                color = if (isPhoneValid) NayanColors.OnSos else NayanColors.OnSurfaceMuted
                            )
                        }
                    }

                    if (feedback != null) {
                        Surface(
                            shape = CircleShape,
                            color = NayanColors.OfflineContainer
                        ) {
                            Text(
                                text = feedback.orEmpty(),
                                style = NayanTextStyles.LabelSm,
                                color = NayanColors.OnOfflineContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
