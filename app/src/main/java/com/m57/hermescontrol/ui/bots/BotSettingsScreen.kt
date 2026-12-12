package com.m57.hermescontrol.ui.bots

import android.app.Application
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.BotSettingsKey
import com.m57.hermescontrol.BotSettingsPage
import com.m57.hermescontrol.NavigationController
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.AgentDisplayName
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.SessionInfo
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.remote.NetworkResult
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.theme.HermesControlTheme
import com.m57.hermescontrol.theme.LocalSpacing
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.EmptyState
import com.m57.hermescontrol.ui.common.ErrorState
import com.m57.hermescontrol.ui.common.HermesScaffold
import com.m57.hermescontrol.ui.common.LoadingState
import com.m57.hermescontrol.ui.common.NavIcon
import com.m57.hermescontrol.ui.common.resolvedBotAvatar
import com.m57.hermescontrol.ui.cron.CronJobsScreen
import com.m57.hermescontrol.ui.cron.CronJobsViewModel
import com.m57.hermescontrol.ui.skills.SkillsScreen
import com.m57.hermescontrol.ui.skills.SkillsViewModel

@Composable
internal fun BotSettingsDestination(destination: BotSettingsKey) {
    val dataScope by AuthManager.dataScopeFlow.collectAsStateWithLifecycle()
    val lock by ProfileLock.state.collectAsStateWithLifecycle()
    val scope = dataScope
    val onBack: () -> Unit = { NavigationController.goBack() }
    if (scope == null || scope.inMemoryKey() != destination.scopeKey || lock.locked) {
        val title =
            if (destination.page == BotSettingsPage.CHATS) R.string.bot_settings_chats else R.string.bot_settings_title
        BotSettingsScaffold(title, onBack) {
            ErrorState(message = stringResource(R.string.bot_settings_scope_changed))
        }
        return
    }

    when (destination.page) {
        BotSettingsPage.OVERVIEW -> {
            val botsViewModel: BotsViewModel = viewModel { BotsViewModel() }
            val bots by botsViewModel.uiState.collectAsStateWithLifecycle()
            val names by AgentDisplayName.names.collectAsStateWithLifecycle()
            val bot =
                bots.profiles
                    .firstOrNull { it.name == scope.activeProfileId }
                    ?.takeIf { bots.connectionOwner == scope.connectionOwner() }
            val name =
                bot?.effectiveTitle ?: AgentDisplayName.resolve(scope.connectionProfileId, scope.activeProfileId, names)
            BotSettingsScaffold(R.string.bot_settings_title, onBack) {
                BotSettingsOverview(
                    name = name,
                    avatar = bot?.resolvedBotAvatar(bots.avatarDataUrls),
                    mobileIcon = bot?.let { bots.iconFor(it.name) },
                    onOpenPage = { NavigationController.navigateTo(destination.copy(page = it)) },
                )
            }
        }

        BotSettingsPage.CHATS -> {
            BotRecentChats(scope = scope, onBack = onBack)
        }

        BotSettingsPage.ROUTINES -> {
            val application = LocalContext.current.applicationContext as Application
            val routines: CronJobsViewModel =
                viewModel(viewModelStoreOwner = rememberBotSettingsOwner(scope)) {
                    CronJobsViewModel(application, ApiClient.hermesApiForScope(scope))
                }
            CronJobsScreen(viewModel = routines, onBack = onBack)
        }

        BotSettingsPage.SKILLS -> {
            val application = LocalContext.current.applicationContext as Application
            val skills: SkillsViewModel =
                viewModel(viewModelStoreOwner = rememberBotSettingsOwner(scope)) {
                    SkillsViewModel(application, ApiClient.hermesApiForScope(scope))
                }
            SkillsScreen(viewModel = skills, onBack = onBack)
        }
    }
}

@Composable
private fun rememberBotSettingsOwner(scope: DataScope): ViewModelStoreOwner {
    val owner =
        remember(scope) {
            object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
        }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }
    return owner
}

@Composable
private fun BotSettingsScaffold(
    @StringRes title: Int,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    HermesScaffold(
        title = { Text(stringResource(title)) },
        navigationIcon = NavIcon.Back(onBack),
        drawerGesturesEnabled = false,
    ) {
        content()
    }
}

@Composable
private fun BotSettingsOverview(
    name: String,
    avatar: BotAvatarMeta?,
    mobileIcon: BotIcon?,
    onOpenPage: (BotSettingsPage) -> Unit,
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.xl),
    ) {
        Column(
            modifier = Modifier.padding(vertical = spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            BotAvatar(
                name = name,
                avatar = avatar?.copy(shape = "circle"),
                size = 88.dp,
                showPresence = false,
                mobileIcon = mobileIcon,
            )
            Text(text = name, style = MaterialTheme.typography.headlineSmall)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            Column {
                BotSettingsRow(stringResource(R.string.bot_settings_chats), Icons.AutoMirrored.Filled.Chat) {
                    onOpenPage(BotSettingsPage.CHATS)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                BotSettingsRow(stringResource(R.string.bot_settings_routines), Icons.Filled.Schedule) {
                    onOpenPage(BotSettingsPage.ROUTINES)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                BotSettingsRow(stringResource(R.string.screen_skills), Icons.AutoMirrored.Filled.MenuBook) {
                    onOpenPage(BotSettingsPage.SKILLS)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BotSettingsRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    ListItem(
        onClick = onClick,
        content = { Text(title) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    )
}

@Composable
private fun BotRecentChats(
    scope: DataScope,
    onBack: () -> Unit,
) {
    var refresh by remember { mutableIntStateOf(0) }
    val result by rememberRecentBotChats(scope, refresh)
    BotSettingsScaffold(R.string.bot_settings_chats, onBack) {
        when (val loaded = result) {
            null -> {
                LoadingState()
            }

            is NetworkResult.Failure -> {
                ErrorState(message = loaded.error.message, onRetry = { refresh++ })
            }

            is NetworkResult.Success -> {
                val sessions = loaded.data
                if (sessions.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.history_empty_title),
                        subtitle = stringResource(R.string.history_empty_desc),
                        icon = Icons.AutoMirrored.Filled.Chat,
                    )
                } else {
                    val spacing = LocalSpacing.current
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(spacing.md),
                    ) {
                        items(sessions, key = { it.id }) { session ->
                            BotRecentChatRow(session) {
                                if (AuthManager.currentDataScope() == scope && !ProfileLock.isLocked) {
                                    NavigationController.openChatSession(session.id, scope = scope)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BotRecentChatRow(
    session: SessionInfo,
    onClick: () -> Unit,
) {
    val preview = session.preview?.takeIf { it.isNotBlank() }
    val title = session.botChatTitle
    ListItem(
        onClick = onClick,
        content = {
            Text(
                session.botChatLabel(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent =
            preview?.takeIf { title != null && it != title }?.let { text ->
                { Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            },
        leadingContent = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}

@Preview(
    name = "Bot Settings",
    widthDp = 360,
    heightDp = 590,
    locale = "de",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BotSettingsPreview() {
    HermesControlTheme {
        BotSettingsScaffold(R.string.bot_settings_title, onBack = {}) {
            BotSettingsOverview(
                name = "Jacky",
                avatar = BotAvatarMeta(shape = "circle", color = "#285D77", icon = "smart_toy"),
                mobileIcon = null,
                onOpenPage = {},
            )
        }
    }
}
