package com.m57.hermescontrol.ui.chat.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.SessionInfo
import com.m57.hermescontrol.data.remote.NetworkResult
import com.m57.hermescontrol.ui.bots.botChatLabel
import com.m57.hermescontrol.ui.bots.botChatTitle
import com.m57.hermescontrol.ui.bots.rememberRecentBotChats

@Composable
internal fun ChatRecentSessionsMenu(
    scope: DataScope,
    currentSessionId: String?,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var refresh by remember { mutableIntStateOf(0) }
    val result by rememberRecentBotChats(scope, refresh)
    ChatRecentSessionsMenuContent(result, currentSessionId, onBack, onRetry = { refresh++ }, onSelect = onSelect)
}

@Composable
private fun ChatRecentSessionsMenuContent(
    result: NetworkResult<List<SessionInfo>>?,
    currentSessionId: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (String) -> Unit,
) {
    Column(modifier = Modifier.widthIn(max = 320.dp)) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.bot_settings_chats)) },
            leadingIcon = {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.content_desc_back),
                )
            },
            onClick = onBack,
            modifier = Modifier.testTag("chat_recent_sessions_back"),
        )
        HorizontalDivider()
        when (result) {
            null -> {
                RecentChatsMenuMessage(stringResource(R.string.chat_recent_sessions_loading))
            }

            is NetworkResult.Failure -> {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_recent_sessions_retry)) },
                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    onClick = onRetry,
                )
            }

            is NetworkResult.Success -> {
                if (result.data.isEmpty()) {
                    RecentChatsMenuMessage(stringResource(R.string.history_empty_title))
                }
                result.data.forEach { session ->
                    RecentChatMenuItem(
                        session = session,
                        selected = session.id == currentSessionId,
                        onClick = { onSelect(session.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentChatMenuItem(
    session: SessionInfo,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val title = session.botChatLabel()
    val preview = session.preview?.takeIf { it.isNotBlank() && session.botChatTitle != null && it != title }
    DropdownMenuItem(
        text = {
            Column {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (preview != null) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        trailingIcon =
            if (selected) {
                {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = stringResource(R.string.chat_recent_sessions_current),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                null
            },
        onClick = onClick,
        modifier = Modifier.testTag("chat_recent_session_${session.id}"),
    )
}

@Composable
private fun RecentChatsMenuMessage(message: String) {
    Text(
        text = message,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
