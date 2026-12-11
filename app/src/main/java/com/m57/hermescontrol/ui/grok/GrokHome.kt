package com.m57.hermescontrol.ui.grok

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.NavigationController
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.theme.grokBot
import com.m57.hermescontrol.ui.bots.BotsViewModel
import com.m57.hermescontrol.ui.bots.CreateBotDialog
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.DisableDrawerGestures
import com.m57.hermescontrol.ui.common.EmptyState
import com.m57.hermescontrol.ui.common.ErrorState
import com.m57.hermescontrol.ui.common.HoodieBotLogo
import com.m57.hermescontrol.ui.common.LoadingState
import com.m57.hermescontrol.ui.common.ToastEffect
import com.m57.hermescontrol.ui.common.resolvedBotAvatar
import com.m57.hermescontrol.ui.common.resolvedOpenSessionId
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

/**
 * Grok Bot home: the default bot in the center, the other bots underneath,
 * each painted with its assigned icon or its server avatar.
 */
@Composable
fun GrokHome(
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BotsViewModel = viewModel { BotsViewModel() },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val petPickerState by viewModel.petPickerState.collectAsStateWithLifecycle()
    var showCreate by remember(state.connectionOwner) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val openError = stringResource(R.string.bots_open_profile_failed)
    ToastEffect(toastMessage = state.toastMessage, onClearToast = viewModel::clearToast)
    val center =
        state.profiles.firstOrNull { it.is_default == true }
            ?: state.profiles.firstOrNull { it.name.equals("default", ignoreCase = true) }
            ?: state.profiles.firstOrNull()
    val others =
        state.displayProfiles.filter { profile ->
            profile.name != center?.name
        }

    if (showCreate) {
        CreateBotDialog(
            state = state,
            onDismiss = {
                viewModel.dismissCreateBot()
                showCreate = false
            },
            onCreate = { name, title, description, shape, color, imageUrl, icon ->
                viewModel.createBot(name, title, description, shape, color, imageUrl, icon) {
                    showCreate = false
                }
            },
            petPickerState = petPickerState,
            onLoadPetOptions = viewModel::loadPetAvatarOptions,
            onRequestPetThumb = viewModel::loadPetAvatarThumb,
            onPickPet = { pet, onPicked ->
                viewModel.pickPetAvatar(pet.slug, pet.spritesheetUrl, onPicked)
            },
        )
    }

    MaterialTheme(colorScheme = MaterialTheme.colorScheme.grokBot()) {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .imePadding(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { showCreate = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.bots_action_create),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 28.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (center != null) {
                    val centerAvatar = center.resolvedBotAvatar(state.avatarDataUrls)
                    val centerImageUrl = centerAvatar?.image_url?.takeIf { it.isNotBlank() }
                    if (centerAvatar != null && centerImageUrl != null) {
                        BotAvatar(
                            name = center.effectiveTitle,
                            // GrokHome's center slot is always a circle (matches HoodieBotLogo's
                            // forced CircleShape clip below) — ignore any stored shape so a bot
                            // whose avatar metadata says "square"/"rounded" (set via the normal
                            // bot-edit sheet) doesn't look different here than the round default did.
                            avatar = centerAvatar.copy(shape = "circle"),
                            size = 128.dp,
                            showPresence = false,
                            modifier =
                                Modifier.clickable {
                                    openBot(scope, viewModel, center, openError)
                                },
                        )
                    } else {
                        HoodieBotLogo(
                            size = 128.dp,
                            contentDescription = stringResource(R.string.bots_default_logo_description),
                            modifier =
                                Modifier.clickable {
                                    openBot(scope, viewModel, center, openError)
                                },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = center.effectiveTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            val error = state.errorMessage
            when {
                state.profiles.isEmpty() && state.isLoading -> {
                    LoadingState(modifier = Modifier.weight(1f))
                }

                state.profiles.isEmpty() && error != null -> {
                    ErrorState(
                        error,
                        onRetry = { viewModel.loadBots(isRefresh = true) },
                        modifier = Modifier.weight(1f),
                    )
                }

                state.profiles.isEmpty() -> {
                    EmptyState(stringResource(R.string.bots_empty_title), modifier = Modifier.weight(1f))
                }

                else -> {
                    LazyColumn(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        contentPadding =
                            androidx.compose.foundation.layout
                                .PaddingValues(bottom = 8.dp),
                    ) {
                        state.iconRefreshError?.let { error ->
                            item {
                                TextButton(onClick = { viewModel.loadBots(isRefresh = true) }) {
                                    Text(stringResource(error))
                                }
                            }
                        }
                        items(others, key = { it.name }) { profile ->
                            BotRow(
                                profile = profile,
                                avatar = profile.resolvedBotAvatar(state.avatarDataUrls),
                                mobileIcon = state.iconFor(profile.name),
                                onClick = { openBot(scope, viewModel, profile, openError) },
                            )
                        }
                    }
                }
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(onClick = onOpenDrawer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GridView,
                        contentDescription = stringResource(R.string.content_desc_open_drawer),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.grok_search),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.onSurface,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                )
            }
        }
    }
    DisableDrawerGestures()
}

@Composable
private fun BotRow(
    profile: ProfileInfo,
    avatar: BotAvatarMeta?,
    mobileIcon: BotIcon?,
    onClick: () -> Unit,
) {
    val preview =
        profile.canonical_session?.preview?.takeIf { it.isNotBlank() }
            ?: profile.last_session?.preview?.takeIf { it.isNotBlank() }
            ?: profile.effectiveDescription
    val whenActive =
        profile.canonical_session?.last_active
            ?: profile.last_session?.last_active
            ?: 0.0
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    // Icons carry transparent padding, so trim row pitch by ~1/4 of the visible gap.
                    val placeable = measurable.measure(constraints)
                    val trim = 12.dp.roundToPx()
                    layout(placeable.width, placeable.height - trim) { placeable.place(0, -trim / 2) }
                }.clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BotAvatar(
            name = profile.effectiveTitle,
            avatar = avatar,
            size = 88.dp,
            showPresence = false,
            mobileIcon = mobileIcon,
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .offset(x = (-6).dp)
                    .padding(start = 0.dp, end = 12.dp),
        ) {
            Text(
                text = profile.effectiveTitle,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (preview.isNotBlank()) {
                Text(
                    text = preview,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val stamp = formatBotTime(whenActive)
        if (stamp.isNotEmpty()) {
            Text(
                text = stamp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    }
}

private fun openBot(
    scope: kotlinx.coroutines.CoroutineScope,
    viewModel: BotsViewModel,
    profile: ProfileInfo,
    openError: String,
) {
    scope.launch {
        val owner = viewModel.selectBot(profile)
        if (owner == null) {
            viewModel.showToast(openError)
            return@launch
        }
        val sessionId = profile.resolvedOpenSessionId()
        if (!sessionId.isNullOrBlank()) {
            NavigationController.openChatSession(sessionId, scope = owner)
        } else {
            NavigationController.openNewChat(returnToList = true, scope = owner)
        }
    }
}

private fun formatBotTime(epochSeconds: Double): String {
    if (epochSeconds <= 0.0) return ""
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli((epochSeconds * 1000).toLong()).atZone(zone)
    val pattern = if (dateTime.toLocalDate() == LocalDate.now(zone)) "HH:mm" else "dd.MM."
    return dateTime.format(DateTimeFormatter.ofPattern(pattern))
}
