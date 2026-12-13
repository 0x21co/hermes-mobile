package com.m57.hermescontrol.ui.home

import androidx.compose.animation.core.InfiniteTransition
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.CronInboxScreen
import com.m57.hermescontrol.GroupListKey
import com.m57.hermescontrol.NavigationController
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.remote.NetworkResult
import com.m57.hermescontrol.data.ws.CronInboxBadgeStore
import com.m57.hermescontrol.data.ws.CronInboxProfile
import com.m57.hermescontrol.data.ws.HomeCronInboxStore
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.theme.HomeInboxUnread
import com.m57.hermescontrol.theme.homeBot
import com.m57.hermescontrol.ui.bots.BotsViewModel
import com.m57.hermescontrol.ui.bots.CreateBotDialog
import com.m57.hermescontrol.ui.bots.connectionOwner
import com.m57.hermescontrol.ui.bots.loadRecentBotChats
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.DisableDrawerGestures
import com.m57.hermescontrol.ui.common.EmptyState
import com.m57.hermescontrol.ui.common.ErrorState
import com.m57.hermescontrol.ui.common.HermesIconButton
import com.m57.hermescontrol.ui.common.HoodieBotLogo
import com.m57.hermescontrol.ui.common.LoadingState
import com.m57.hermescontrol.ui.common.ToastEffect
import com.m57.hermescontrol.ui.common.mostRecentBotSession
import com.m57.hermescontrol.ui.common.rememberHapticClick
import com.m57.hermescontrol.ui.common.resolvedBotAvatar
import com.m57.hermescontrol.ui.common.resolvedOpenSessionId
import com.m57.hermescontrol.ui.cron.rememberInboxAttention
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

/**
 * Bot home: the default bot in the center, the other bots underneath,
 * each painted with its assigned icon or its server avatar.
 */
@Composable
fun BotHome(
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BotsViewModel = viewModel { BotsViewModel() },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lockState by ProfileLock.state.collectAsStateWithLifecycle()
    val dataScope by AuthManager.dataScopeFlow.collectAsStateWithLifecycle()
    val connectionOwner = dataScope?.connectionOwner()
    var searchText by rememberSaveable(connectionOwner?.inMemoryKey()) { mutableStateOf("") }
    val searchQuery = searchText.trim()
    val focusManager = LocalFocusManager.current
    val haptic = rememberHapticClick()
    var openingSearchResult by remember { mutableStateOf(false) }
    val petPickerState by viewModel.petPickerState.collectAsStateWithLifecycle()
    var showCreate by remember(state.connectionOwner) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val openError = stringResource(R.string.bots_open_profile_failed)
    ToastEffect(toastMessage = state.toastMessage, onClearToast = viewModel::clearToast)
    val avatarMotion = rememberHomeBotAvatarMotion()
    val center =
        state.profiles.firstOrNull { it.is_default == true }
            ?: state.profiles.firstOrNull { it.name.equals("default", ignoreCase = true) }
            ?: state.profiles.firstOrNull()
    val others =
        state.displayProfiles.filter { profile ->
            profile.name != center?.name
        }
    val profilesOnHome =
        remember(center, others, lockState) {
            (listOfNotNull(center) + others).filter { ProfileLock.allowsActiveProfile(it.name) }
        }
    val workingBots = rememberWorkingHomeBots(state.connectionOwner, profilesOnHome)
    val workPhase = rememberHomeBotWorkPhase(avatarMotion, workingBots.isNotEmpty())
    val centerIsWorking = center != null && center.name in workingBots
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.loadBots() }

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

    MaterialTheme(colorScheme = MaterialTheme.colorScheme.homeBot()) {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .imePadding(),
        ) {
            if (!lockState.locked) {
                val inboxProfiles =
                    remember(state.profiles) {
                        state.profiles.map { CronInboxProfile(it.name, it.effectiveTitle) }
                    }
                HomeCronInboxRefresh(state.connectionOwner, inboxProfiles)
            }
            if (searchQuery.isNotEmpty()) {
                val searchScope = dataScope
                val searchableBots =
                    state.profiles
                        .takeIf { state.connectionOwner == connectionOwner }
                        .orEmpty()
                        .filter { ProfileLock.allowsActiveProfile(it.name) }
                        .associateBy { it.name }
                if (searchableBots.isEmpty() && state.isLoading) {
                    LoadingState(modifier = Modifier.weight(1f))
                } else {
                    HomeChatSearch(
                        scope = searchScope,
                        profiles = searchableBots.mapValues { it.value.effectiveTitle },
                        query = searchQuery,
                        onOpenChat = { profileName, sessionId ->
                            val profile = searchableBots[profileName]
                            if (!openingSearchResult && profile != null) {
                                focusManager.clearFocus()
                                openingSearchResult = true
                                scope.launch {
                                    try {
                                        if (AuthManager.currentDataScope() != searchScope) return@launch
                                        val owner = viewModel.selectBot(profile)
                                        if (owner == null || owner.connectionOwner() != connectionOwner) {
                                            viewModel.showToast(openError)
                                        } else {
                                            NavigationController.openChatSession(sessionId, scope = owner)
                                        }
                                    } finally {
                                        openingSearchResult = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!lockState.locked) CronInboxButton()
                    Spacer(Modifier.weight(1f))
                    if (!lockState.locked) {
                        if (state.hasHiddenBots) {
                            HermesIconButton(
                                imageVector =
                                    if (state.showHidden) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                label =
                                    stringResource(
                                        if (state.showHidden) R.string.bots_hide_hidden else R.string.bots_show_hidden,
                                    ),
                                onClick = viewModel::toggleShowHidden,
                            )
                        }
                        Box(
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable {
                                        haptic()
                                        showCreate = true
                                    },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.bots_action_create),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 28.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (center != null) {
                        val centerAvatar = center.resolvedBotAvatar(state.avatarDataUrls)
                        val centerImageUrl = centerAvatar?.image_url?.takeIf { it.isNotBlank() }
                        val centerIcon = state.iconFor(center.name)
                        val workDescription =
                            if (centerIsWorking) {
                                stringResource(
                                    R.string.bots_status_working,
                                )
                            } else {
                                null
                            }
                        Box(
                            modifier =
                                Modifier
                                    // Round like the avatar, so the tap ripple is not a square.
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic()
                                        openBot(scope, viewModel, center, openError)
                                    }.semantics { workDescription?.let { stateDescription = it } },
                        ) {
                            if (centerAvatar != null && centerImageUrl != null) {
                                BotAvatar(
                                    name = center.effectiveTitle,
                                    // Match the round default avatar even if the stored shape differs.
                                    avatar = centerAvatar.copy(shape = "circle"),
                                    size = 128.dp,
                                    showPresence = false,
                                    animateImage = false,
                                )
                            } else if (centerIcon != null) {
                                // The bot's chosen pack icon wins over the stock hoodie, like in the bot rows.
                                BotAvatar(
                                    name = center.effectiveTitle,
                                    avatar = centerAvatar?.copy(shape = "circle"),
                                    size = 128.dp,
                                    showPresence = false,
                                    mobileIcon = centerIcon,
                                    mobileIconDescription = center.effectiveTitle,
                                    animateImage = false,
                                    // Pack icons carry transparent padding, so they draw larger than photos.
                                    packIconSize = 200.dp,
                                )
                            } else {
                                HoodieBotLogo(
                                    size = 128.dp,
                                    contentDescription = stringResource(R.string.bots_default_logo_description),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = center.effectiveTitle,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier.height(12.dp).padding(top = 4.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (centerIsWorking) HomeBotWorkDots(workPhase)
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
                                    avatarMotion = avatarMotion,
                                    isWorking = profile.name in workingBots,
                                    workPhase = workPhase,
                                    onClick = {
                                        haptic()
                                        openBot(scope, viewModel, profile, openError)
                                    },
                                )
                            }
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
                            .clickable {
                                haptic()
                                onOpenDrawer()
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GridView,
                        contentDescription = stringResource(R.string.content_desc_open_drawer),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    modifier = Modifier.weight(1f).testTag("home_chat_search"),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(24.dp),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.home_search),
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
                    trailingIcon = {
                        if (searchText.isNotEmpty()) {
                            HermesIconButton(
                                imageVector = Icons.Filled.Close,
                                label = stringResource(R.string.chat_action_close_search),
                                onClick = {
                                    searchText = ""
                                    focusManager.clearFocus()
                                },
                            )
                        }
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
                // Group chats sit opposite the drawer button, as an icon in the same style.
                val groupScope = dataScope
                if (!lockState.locked && groupScope != null) {
                    Box(
                        modifier =
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    haptic()
                                    if (AuthManager.currentDataScope() == groupScope) {
                                        NavigationController.navigateTo(GroupListKey(groupScope.inMemoryKey()))
                                    }
                                }.testTag("home_group_chats"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = stringResource(R.string.group_list_title),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
    DisableDrawerGestures()
}

@Composable
private fun CronInboxButton() {
    val dataScope by AuthManager.dataScopeFlow.collectAsStateWithLifecycle()
    val badgeState by CronInboxBadgeStore.state.collectAsStateWithLifecycle()
    val homeInbox by HomeCronInboxStore.state.collectAsStateWithLifecycle()
    val attention = rememberInboxAttention(dataScope)
    val unreadCount =
        badgeState.unreadCountFor(dataScope) +
            homeInbox.otherProfilesUnread(dataScope?.connectionOwner(), dataScope?.activeProfileId)
    val unreadDescription =
        if (unreadCount > 0) {
            pluralStringResource(R.plurals.cron_inbox_unread_count, unreadCount, unreadCount)
        } else {
            null
        }
    val attentionCount = attention?.items?.size ?: 0
    val attentionDescription =
        if (attentionCount > 0) {
            pluralStringResource(R.plurals.cron_inbox_attention_count, attentionCount, attentionCount)
        } else {
            null
        }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(role = Role.Button) { NavigationController.navigateTo(CronInboxScreen) }
                .semantics {
                    val descriptions = listOfNotNull(attentionDescription, unreadDescription)
                    if (descriptions.isNotEmpty()) stateDescription = descriptions.joinToString(". ")
                }.testTag("home_cron_inbox"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_home_cron_inbox),
            contentDescription = stringResource(R.string.cron_inbox_title),
            tint = MaterialTheme.colorScheme.onSurface,
        )
        if (unreadCount > 0 || attentionCount > 0) {
            Badge(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 7.dp).size(8.dp),
                containerColor = HomeInboxUnread,
            )
        }
    }
}

@Composable
private fun BotRow(
    profile: ProfileInfo,
    avatar: BotAvatarMeta?,
    mobileIcon: BotIcon?,
    avatarMotion: InfiniteTransition?,
    isWorking: Boolean,
    workPhase: State<Float>?,
    onClick: () -> Unit,
) {
    val recentSession = profile.mostRecentBotSession()
    val preview = recentSession?.preview?.takeIf { it.isNotBlank() } ?: profile.effectiveDescription
    val stamp = formatBotTime(recentSession?.lastActivity ?: 0.0)
    val workDescription = if (isWorking) stringResource(R.string.bots_status_working) else null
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
                .semantics { workDescription?.let { stateDescription = it } }
                .padding(horizontal = 16.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeBotAvatar(
            profile = profile,
            avatar = avatar,
            mobileIcon = mobileIcon,
            motion = avatarMotion,
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .offset(x = (-6).dp)
                    .padding(end = 12.dp),
        ) {
            HomeBotName(name = profile.effectiveTitle, isWorking = isWorking, workPhase = workPhase)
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
        if (stamp.isNotEmpty()) {
            Text(
                text = stamp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun HomeBotName(
    name: String,
    isWorking: Boolean,
    workPhase: State<Float>?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            modifier = Modifier.weight(1f, fill = false),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isWorking) HomeBotWorkDots(workPhase)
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
        val recentChats = withTimeoutOrNull(1_500) { loadRecentBotChats(owner) }
        if (AuthManager.currentDataScope() != owner) return@launch
        val sessionId =
            when (recentChats) {
                is NetworkResult.Success -> recentChats.data.firstOrNull()?.id
                else -> profile.resolvedOpenSessionId()
            }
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
