package com.m57.hermescontrol.ui.bots

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.BuildConfig
import com.m57.hermescontrol.ChatScreen
import com.m57.hermescontrol.NavigationController
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.AlertDialog
import com.m57.hermescontrol.data.local.AgentDisplayName
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.share.ShareInbox
import com.m57.hermescontrol.theme.HermesControlTheme
import com.m57.hermescontrol.theme.LocalSpacing
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.ExpressiveLinearProgressIndicator
import com.m57.hermescontrol.ui.common.resolvedBotAvatar
import kotlinx.coroutines.launch
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

@Composable
internal fun ShareBotPickerEffect(hasToken: Boolean) {
    val scope by AuthManager.dataScopeFlow.collectAsStateWithLifecycle()
    val destination = ShareInbox.destination
    LaunchedEffect(scope, destination) {
        ShareInbox.releaseIfScopeChanged(AuthManager.currentDataScope())
    }

    val owner = scope ?: return
    if (hasToken && ShareInbox.pending != null && destination == null) {
        ShareBotPicker(owner, onDismiss = ShareInbox::discardPending)
    }
}

@Composable
private fun ShareBotPicker(
    owner: DataScope,
    onDismiss: () -> Unit,
) {
    val lock by ProfileLock.state.collectAsStateWithLifecycle()
    val botsViewModel = if (lock.locked) null else viewModel { BotsViewModel() }
    val connection = owner.connectionOwner()
    val bots =
        botsViewModel
            ?.uiState
            ?.collectAsStateWithLifecycle()
            ?.value
            ?.takeIf { it.connectionOwner == connection }
    val activeBot =
        ProfileInfo(
            name = owner.activeProfileId,
            display_name = AgentDisplayName.resolve(owner.connectionProfileId, owner.activeProfileId),
        )
    val profiles =
        bots
            ?.profiles
            ?.filterNot { it.isHidden || it.name in bots.hiddenProfiles }
            .orEmpty()
            .sortedWith(
                compareByDescending<ProfileInfo> { it.is_default == true || it.name == AuthManager.DEFAULT_PROFILE_ID }
                    .thenBy { it.effectiveTitle.lowercase() },
            )
    val choices = profiles.ifEmpty { listOf(activeBot) }.filter { ProfileLock.allowsActiveProfile(it.name) }
    val scope = rememberCoroutineScope()
    var opening by remember(connection) { mutableStateOf(false) }
    var openFailed by remember(connection) { mutableStateOf(false) }

    ShareBotPickerDialog(
        choices = choices,
        bots = bots,
        loading = bots?.isLoading == true || bots?.isRefreshing == true,
        loadError = bots?.errorMessage,
        opening = opening,
        openFailed = openFailed,
        onRetry = { botsViewModel?.loadBots(isRefresh = true) },
        onDismiss = onDismiss,
        onSelect = { bot ->
            if (!opening) {
                opening = true
                openFailed = false
                scope.launch {
                    try {
                        val current = AuthManager.currentDataScope()
                        val target =
                            when {
                                current?.connectionOwner() != connection -> null
                                !ProfileLock.allowsConnection(connection.connectionProfileId) -> null
                                !ProfileLock.allowsActiveProfile(bot.name) -> null
                                current.activeProfileId == bot.name -> current
                                else -> botsViewModel?.selectBot(bot)
                            }
                        fun usable(candidate: DataScope?): Boolean =
                            candidate != null &&
                                candidate == AuthManager.currentDataScope() &&
                                ProfileLock.allowsConnection(candidate.connectionProfileId) &&
                                ProfileLock.allowsActiveProfile(candidate.activeProfileId)
                        if (target != null && usable(target)) {
                            // Open the chat first: addressTo hides this dialog, which cancels this coroutine, so
                            // anything suspending after it never runs. A bare ChatScreen after a bot switch has
                            // no session to stage into, so open the bot's chat like the home screen does.
                            val alreadyThere =
                                current?.activeProfileId == bot.name &&
                                    NavigationController.backStack?.lastOrNull() == ChatScreen
                            if (BuildConfig.DEBUG) {
                                android.util.Log.i("ShareDbg", "picker alreadyThere=$alreadyThere")
                            }
                            if (!alreadyThere) openBotChat(target, bot)
                            if (!usable(target) || !ShareInbox.addressTo(target)) openFailed = true
                        } else {
                            openFailed = true
                        }
                    } finally {
                        opening = false
                    }
                }
            }
        },
    )
}

@Preview(name = "German large text", widthDp = 360, heightDp = 640, fontScale = 1.4f, locale = "de")
@Preview(name = "Arabic RTL", widthDp = 360, heightDp = 640, locale = "ar")
@Composable
private fun ShareBotPickerPreview() {
    HermesControlTheme {
        ShareBotPickerDialog(
            choices = listOf(ProfileInfo("default", display_name = "Default"), ProfileInfo("research")),
            bots = null,
            loading = false,
            loadError = null,
            opening = false,
            openFailed = false,
            onRetry = {},
            onDismiss = {},
            onSelect = {},
        )
    }
}

@Composable
private fun ShareBotPickerDialog(
    choices: List<ProfileInfo>,
    bots: BotsUiState?,
    loading: Boolean,
    loadError: String?,
    opening: Boolean,
    openFailed: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onSelect: (ProfileInfo) -> Unit,
) {
    val spacing = LocalSpacing.current
    AlertDialog(
        onDismissRequest = { if (!opening) onDismiss() },
        title = { Text(stringResource(R.string.share_choose_bot)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.share_open_as_draft), modifier = Modifier.padding(bottom = spacing.md))
                choices.forEach { bot ->
                    ListItem(
                        modifier = Modifier.clickable(enabled = !opening, role = Role.Button) { onSelect(bot) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            BotAvatar(
                                name = bot.effectiveTitle,
                                avatar = bot.resolvedBotAvatar(bots?.avatarDataUrls.orEmpty()),
                                modifier = Modifier.clearAndSetSemantics {},
                                mobileIcon = bots?.iconFor(bot.name),
                                showPresence = false,
                            )
                        },
                    ) {
                        Text(bot.effectiveTitle)
                    }
                }
                if (loading || opening) {
                    ExpressiveLinearProgressIndicator()
                }
                if (loadError != null) {
                    Text(loadError, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetry, enabled = !opening) { Text(stringResource(R.string.action_retry)) }
                }
                if (openFailed) {
                    Text(stringResource(R.string.bots_open_profile_failed), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !opening) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
