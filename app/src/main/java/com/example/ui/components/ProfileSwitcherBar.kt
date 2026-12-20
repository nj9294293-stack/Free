package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.LoanEntity
import com.example.data.local.ProfileEntity
import com.example.ui.theme.LocalLedgerColors

/**
 * Clean profile switcher rendered at the top of the Home Dashboard:
 * `[ Profile 1 ]  [ Profile 2 ]  [ All ]` plus an edit button to rename both profiles.
 */
@Composable
fun ProfileSwitcherBar(
    profiles: List<ProfileEntity>,
    selectedProfileId: Long?,
    onSelectProfile: (Long?) -> Unit,
    onRenameProfilesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            profiles.forEach { profile ->
                val isSelected = selectedProfileId == profile.id
                ProfilePillChip(
                    label = profile.name,
                    icon = Icons.Outlined.Person,
                    selected = isSelected,
                    onClick = { onSelectProfile(profile.id) },
                    modifier = Modifier.testTag("profile_chip_${profile.id}")
                )
            }

            ProfilePillChip(
                label = stringResource(R.string.profile_all),
                icon = Icons.Outlined.Groups,
                selected = selectedProfileId == null,
                onClick = { onSelectProfile(null) },
                modifier = Modifier.testTag("profile_chip_all")
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        IconButton(
            onClick = onRenameProfilesClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("rename_profiles_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.cd_rename_profiles),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ProfilePillChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else ledgerColors.cardBorder
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dialog allowing users to rename both profiles to custom names
 * (e.g., "Personal" & "Shop", or family member names).
 */
@Composable
fun RenameProfilesDialog(
    profiles: List<ProfileEntity>,
    onDismiss: () -> Unit,
    onSave: (profile1Name: String, profile2Name: String) -> Unit
) {
    val initialName1 = profiles.firstOrNull { it.id == LoanEntity.DEFAULT_PROFILE_1_ID }?.name
        ?: "Profile 1"
    val initialName2 = profiles.firstOrNull { it.id == LoanEntity.DEFAULT_PROFILE_2_ID }?.name
        ?: "Profile 2"

    var name1 by remember(initialName1) { mutableStateOf(initialName1) }
    var name2 by remember(initialName2) { mutableStateOf(initialName2) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_profiles_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.rename_profiles_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name1,
                    onValueChange = {
                        name1 = it.take(24)
                        showError = false
                    },
                    label = { Text(stringResource(R.string.rename_profile_1_label)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Person, contentDescription = null)
                    },
                    singleLine = true,
                    isError = showError && name1.isBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_profile_1_input")
                )

                OutlinedTextField(
                    value = name2,
                    onValueChange = {
                        name2 = it.take(24)
                        showError = false
                    },
                    label = { Text(stringResource(R.string.rename_profile_2_label)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Person, contentDescription = null)
                    },
                    singleLine = true,
                    isError = showError && name2.isBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_profile_2_input")
                )

                if (showError) {
                    Text(
                        text = stringResource(R.string.error_profile_name_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed1 = name1.trim()
                    val trimmed2 = name2.trim()
                    if (trimmed1.isEmpty() || trimmed2.isEmpty()) {
                        showError = true
                    } else {
                        onSave(trimmed1, trimmed2)
                    }
                },
                modifier = Modifier.testTag("save_profile_names_button")
            ) {
                Text(stringResource(R.string.rename_profiles_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.form_cancel))
            }
        }
    )
}
