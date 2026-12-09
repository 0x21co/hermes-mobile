package com.m57.hermescontrol.ui.bots

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.AlertDialog
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.storedIcon
import com.m57.hermescontrol.ui.common.MobileBotIcon
import com.m57.hermescontrol.ui.common.botIconLabel
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

@Composable
internal fun BotIconPickerDialog(
    state: BotsUiState,
    ownName: String?,
    selected: BotIcon?,
    onSelect: (BotIcon?) -> Unit,
    onDismiss: () -> Unit,
    automatic: Boolean = false,
) {
    val owners = state.iconOwners
    val enabled = state.iconRosterReady && !state.savingIcon && !state.creatingBot
    AlertDialog(
        onDismissRequest = { if (!state.savingIcon) onDismiss() },
        title = { Text(stringResource(R.string.bots_icon_change)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                val claimedIcon = state.profiles.firstOrNull { it.name == ownName }?.storedIcon
                val error =
                    state.editIconError ?: when {
                        !state.iconRosterReady -> R.string.bots_icon_roster_unavailable
                        claimedIcon != null && owners[claimedIcon]?.name != ownName -> R.string.bots_icon_conflict
                        owners.size == BotIcon.entries.size -> R.string.bots_icon_exhausted
                        else -> null
                    }
                error?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.onSurface)
                }
                if (automatic) {
                    ListItem(
                        trailingContent = {
                            RadioButton(
                                selected = selected == null,
                                onClick = null,
                                enabled = enabled,
                            )
                        },
                        modifier =
                            Modifier.selectable(
                                selected = selected == null,
                                enabled = enabled,
                                role = Role.RadioButton,
                                onClick = { onSelect(null) },
                            ),
                    ) {
                        Text(stringResource(R.string.bots_icon_automatic))
                    }
                }
                for (icon in BotIcon.entries) {
                    val owner = owners[icon]
                    val occupied = owner != null && owner.name != ownName
                    val available = enabled && !occupied
                    ListItem(
                        supportingContent =
                            if (occupied) {
                                { Text(stringResource(R.string.bots_icon_occupied, owner.effectiveTitle)) }
                            } else {
                                null
                            },
                        leadingContent = { MobileBotIcon(icon, Modifier, 40.dp) },
                        trailingContent = {
                            RadioButton(selected = selected == icon, onClick = null, enabled = available)
                        },
                        modifier =
                            Modifier.selectable(
                                selected = selected == icon,
                                enabled = available,
                                role = Role.RadioButton,
                                onClick = { onSelect(icon) },
                            ),
                    ) {
                        Text(
                            text = stringResource(botIconLabel(icon)),
                            color =
                                if (occupied) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !state.savingIcon) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}
