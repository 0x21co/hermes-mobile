package com.m57.hermescontrol.ui.grok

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MarkunreadMailbox
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Badge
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.CronInboxScreen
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
import com.m57.hermescontrol.theme.GrokCanvas
import com.m57.hermescontrol.theme.GrokChip
import com.m57.hermescontrol.theme.GrokInboxUnread
import com.m57.hermescontrol.theme.GrokInk
import com.m57.hermescontrol.theme.GrokMuted
import com.m57.hermescontrol.theme.grokBot
import com.m57.hermescontrol.ui.bots.BotsViewModel
import com.m57.hermescontrol.ui.bots.CreateBotDialog
import com.m57.hermescontrol.ui.bots.connectionOwner
import com.m57.hermescontrol.ui.bots.loadRecentBotChats
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.DisableDrawerGestures
import com.m57.hermescontrol.ui.common.HoodieBotLogo
import com.m57.hermescontrol.ui.common.StatusBadge
import com.m57.hermescontrol.ui.common.StatusBadgeType
import com.m57.hermescontrol.ui.common.mostRecentBotSession
import com.m57.hermescontrol.ui.common.resolvedBotAvatar
import com.m57.hermescontrol.ui.common.resolvedOpenSessionId
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    val lockState by ProfileLock.state.collectAsStateWithLifecycle()
    val petPickerState by viewModel.petPickerState.collectAsStateWithLifecycle()
    var showCreate by remember(state.connectionOwner) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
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

    MaterialTheme(colorScheme = MaterialTheme.colorScheme.grokBot()) {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(GrokCanvas)
                    .statusBarsPadding(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!lockState.locked) {
                    val inboxProfiles =
                        remember(state.profiles) {
                            state.profiles.map { CronInboxProfile(it.name, it.effectiveTitle) }
                        }
                    HomeCronInboxRefresh(state.connectionOwner, inboxProfiles)
                    CronInboxButton()
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GrokChip)
                            .clickable { showCreate = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.bots_action_create),
                        tint = GrokInk,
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
                                    openBot(scope, viewModel, center)
                                },
                        )
                    } else {
                        HoodieBotLogo(
                            size = 128.dp,
                            contentDescription = stringResource(R.string.bots_default_logo_description),
                            modifier =
                                Modifier.clickable {
                                    openBot(scope, viewModel, center)
                                },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = center.effectiveTitle,
                            color = GrokInk,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (center.name in workingBots) WorkingBotBadge()
                    }
                }
            }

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
                        onClick = { openBot(scope, viewModel, profile) },
                    )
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
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(GrokChip)
                            .clickable(onClick = onOpenDrawer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GridView,
                        contentDescription = stringResource(R.string.content_desc_open_drawer),
                        tint = GrokInk,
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
                            color = GrokMuted,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = GrokMuted,
                        )
                    },
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = GrokChip,
                            unfocusedContainerColor = GrokChip,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = GrokInk,
                            focusedTextColor = GrokInk,
                            unfocusedTextColor = GrokInk,
                        ),
                )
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
    val unreadCount =
        badgeState.unreadCountFor(dataScope) +
            homeInbox
                .profilesFor(dataScope?.connectionOwner())
                .filter { it.name != dataScope?.activeProfileId }
                .sumOf { it.unreadCount }
    val unreadDescription =
        if (unreadCount > 0) {
            pluralStringResource(R.plurals.cron_inbox_unread_count, unreadCount, unreadCount)
        } else {
            null
        }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(GrokChip)
                .clickable(role = Role.Button) { NavigationController.navigateTo(CronInboxScreen) }
                .semantics { unreadDescription?.let { stateDescription = it } }
                .testTag("home_cron_inbox"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.MarkunreadMailbox,
            contentDescription = stringResource(R.string.cron_inbox_title),
            tint = if (unreadCount > 0) GrokInboxUnread else GrokInk,
        )
        if (unreadCount > 0) {
            Badge(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 7.dp),
                containerColor = GrokInboxUnread,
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
    onClick: () -> Unit,
) {
    val recentSession = profile.mostRecentBotSession()
    val preview = recentSession?.preview?.takeIf { it.isNotBlank() } ?: profile.effectiveDescription
    val whenActive = recentSession?.lastActivity ?: 0.0
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeBotAvatar(
            botId = profile.name,
            name = profile.effectiveTitle,
            avatar = avatar,
            mobileIcon = mobileIcon,
            motion = avatarMotion,
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 6.dp, end = 12.dp),
        ) {
            Text(
                text = profile.effectiveTitle,
                color = GrokInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (preview.isNotBlank()) {
                Text(
                    text = preview,
                    color = GrokMuted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isWorking) {
            WorkingBotBadge()
        } else {
            val stamp = formatBotTime(whenActive)
            if (stamp.isNotEmpty()) {
                Text(
                    text = stamp,
                    color = GrokMuted,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun WorkingBotBadge() {
    StatusBadge(text = stringResource(R.string.bots_status_working), status = StatusBadgeType.SUCCESS)
}

private fun openBot(
    scope: kotlinx.coroutines.CoroutineScope,
    viewModel: BotsViewModel,
    profile: ProfileInfo,
) {
    scope.launch {
        if (!viewModel.selectBot(profile)) return@launch
        val botScope = AuthManager.currentDataScope() ?: return@launch
        if (botScope.activeProfileId != profile.name) return@launch

        val recentChats = withTimeoutOrNull(1_500) { loadRecentBotChats(botScope) }
        if (AuthManager.currentDataScope() != botScope) return@launch
        val sessionId =
            when (recentChats) {
                is NetworkResult.Success -> recentChats.data.firstOrNull()?.id
                else -> profile.resolvedOpenSessionId()
            }
        if (!sessionId.isNullOrBlank()) {
            NavigationController.openChatSession(sessionId, scope = botScope)
        } else {
            NavigationController.openNewChat(returnToList = true)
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
