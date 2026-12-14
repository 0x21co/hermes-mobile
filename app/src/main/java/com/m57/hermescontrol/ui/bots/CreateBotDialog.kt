package com.m57.hermescontrol.ui.bots

import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.ExternalActivityLifecycleGuard
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.AlertDialog
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.ws.contract.PetGalleryEntry
import com.m57.hermescontrol.launchExternalActivityWithLease
import com.m57.hermescontrol.theme.parseHexColor
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.MobileBotIcon
import com.m57.hermescontrol.ui.pet.create.ReferenceImageEncoder
import kotlinx.coroutines.launch
import com.m57.hermescontrol.ui.common.ExpressiveButton as Button
import com.m57.hermescontrol.ui.common.ExpressiveCircularProgressIndicator as CircularProgressIndicator
import com.m57.hermescontrol.ui.common.ExpressiveOutlinedButton as OutlinedButton
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

private val AVAILABLE_SHAPES = listOf("circle", "square", "rounded", "hexagon")
private val PALETTE_COLORS =
    listOf(
        "#4F46E5", // Indigo
        "#2563EB", // Blue
        "#0D9488", // Teal
        "#16A34A", // Green
        "#D97706", // Amber
        "#EA580C", // Orange
        "#DC2626", // Red
        "#DB2777", // Pink
        "#9333EA", // Purple
        "#4B5563", // Gray
    )

@Composable
fun CreateBotDialog(
    state: BotsUiState,
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        title: String,
        description: String,
        shape: String,
        color: String,
        imageUrl: String?,
        icon: BotIcon?,
    ) -> Unit,
    petPickerState: PetAvatarPickerState = PetAvatarPickerState(),
    onLoadPetOptions: () -> Unit = {},
    onRequestPetThumb: (slug: String, url: String?) -> Unit = { _, _ -> },
    onPickPet: (PetGalleryEntry, (String) -> Unit) -> Unit = { _, _ -> },
) {
    var name by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedShape by remember { mutableStateOf("circle") }
    var selectedColor by remember { mutableStateOf(PALETTE_COLORS[0]) }
    var selectedImageUrl by remember { mutableStateOf<String?>(null) }
    var showPetPicker by remember { mutableStateOf(false) }
    var isUploadingImage by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uploadFailedMessage = stringResource(R.string.bots_avatar_upload_failed)
    val photoPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            ExternalActivityLifecycleGuard.externalActivityReturned()
            if (uri != null) {
                isUploadingImage = true
                uploadError = null
                scope.launch {
                    runCatching { ReferenceImageEncoder.encodeUri(context, uri) }
                        .onSuccess { selectedImageUrl = it.dataUri }
                        .onFailure { e ->
                            Log.e("CreateBotDialog", "Avatar photo upload failed", e)
                            uploadError = uploadFailedMessage
                        }
                    isUploadingImage = false
                }
            }
        }

    var selectedIcon by remember { mutableStateOf<BotIcon?>(null) }
    var showIconPicker by remember { mutableStateOf(false) }
    val owners = state.iconOwners
    val suggested = state.createdBotName?.let(state::iconFor) ?: BotIcon.entries.firstOrNull { it !in owners }

    if (showIconPicker) {
        BotIconPickerDialog(
            state = state,
            ownName = state.createdBotName,
            selected = selectedIcon,
            automatic = true,
            onSelect = {
                selectedIcon = it
                showIconPicker = false
            },
            onDismiss = { showIconPicker = false },
        )
    }

    if (showPetPicker) {
        BotPetAvatarPickerDialog(
            state = petPickerState,
            onLoadPets = onLoadPetOptions,
            onRequestThumb = onRequestPetThumb,
            onSelectPet = { pet ->
                onPickPet(pet) { dataUri ->
                    selectedImageUrl = dataUri
                    showPetPicker = false
                }
            },
            onDismiss = { showPetPicker = false },
        )
    }

    val isValid = name.isNotBlank() && name.trim().matches(Regex("^[a-zA-Z0-9_-]+$"))

    AlertDialog(
        onDismissRequest = { if (!state.creatingBot) onDismiss() },
        title = {
            Text(
                text = stringResource(R.string.bots_create_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    (selectedIcon ?: suggested)?.let { MobileBotIcon(it, Modifier, 48.dp) }
                    TextButton(onClick = { showIconPicker = true }, enabled = !state.creatingBot) {
                        Text(stringResource(R.string.bots_icon_change))
                    }
                }
                state.createError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val iconMessage =
                    state.createIconError ?: when {
                        !state.iconRosterReady -> R.string.bots_icon_roster_unavailable
                        suggested == null -> R.string.bots_icon_exhausted
                        else -> null
                    }
                iconMessage?.let { Text(stringResource(it)) }
                if (state.createdBotName != null) {
                    // The form below (name/title/avatar/...) only applies before creation —
                    // make it clear this is a second, smaller step, not a lost form.
                    Text(
                        text = stringResource(R.string.bots_create_icon_step_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    return@Column
                }

                // Live Avatar Preview Header
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BotAvatar(
                            name = name.ifBlank { "bot" },
                            avatar =
                                BotAvatarMeta(
                                    shape = selectedShape,
                                    color = selectedColor,
                                    image_url = selectedImageUrl,
                                ),
                            size = 64.dp,
                            showPresence = false,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    launchExternalActivityWithLease(context) {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    }
                                },
                                enabled = !isUploadingImage && !state.creatingBot,
                            ) {
                                if (isUploadingImage) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                                } else {
                                    Text(stringResource(R.string.bots_avatar_upload_photo))
                                }
                            }
                            OutlinedButton(onClick = { showPetPicker = true }, enabled = !state.creatingBot) {
                                Text(stringResource(R.string.bots_avatar_pick_pet))
                            }
                            if (selectedImageUrl != null) {
                                TextButton(onClick = { selectedImageUrl = null }, enabled = !state.creatingBot) {
                                    Text(stringResource(R.string.bots_avatar_back_to_shape))
                                }
                            }
                        }
                        uploadError?.let { error ->
                            Text(
                                text = error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' } },
                    label = { Text(stringResource(R.string.bots_create_name_label)) },
                    placeholder = { Text(stringResource(R.string.bots_create_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.bots_create_title_label)) },
                    placeholder = { Text(stringResource(R.string.bots_create_title_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.bots_create_desc_label)) },
                    placeholder = { Text(stringResource(R.string.bots_create_desc_placeholder)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.bots_create_avatar_shape),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AVAILABLE_SHAPES.forEach { shape ->
                        FilterChip(
                            selected = selectedShape == shape,
                            onClick = { selectedShape = shape },
                            label = { Text(shape.replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.bots_create_avatar_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PALETTE_COLORS.take(5).forEach { hex ->
                        val color = parseHexColor(hex, Color.Unspecified)
                        Box(
                            modifier =
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .clickable { selectedColor = hex }
                                    .then(
                                        if (selectedColor == hex) {
                                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PALETTE_COLORS.drop(5).forEach { hex ->
                        val color = parseHexColor(hex, Color.Unspecified)
                        Box(
                            modifier =
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .clickable { selectedColor = hex }
                                    .then(
                                        if (selectedColor == hex) {
                                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isValid) {
                        onCreate(
                            name.trim(),
                            title.trim(),
                            description.trim(),
                            selectedShape,
                            selectedColor,
                            selectedImageUrl,
                            selectedIcon,
                        )
                    }
                },
                enabled = isValid && !state.creatingBot && !isUploadingImage,
            ) {
                Text(
                    stringResource(
                        if (state.createdBotName != null) R.string.bots_icon_retry else R.string.bots_create_button,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.creatingBot) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
