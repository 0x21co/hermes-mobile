package com.m57.hermescontrol.ui.bots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.SessionInfo
import com.m57.hermescontrol.data.model.SessionListResponse
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.remote.NetworkResult
import com.m57.hermescontrol.data.remote.safeApiRead
import com.m57.hermescontrol.ui.sessions.activityEpochSeconds

private const val RECENT_BOT_CHATS_LIMIT = 25

internal suspend fun loadRecentBotChats(scope: DataScope): NetworkResult<List<SessionInfo>> {
    val result: NetworkResult<SessionListResponse?> =
        safeApiRead(retries = 0) {
            ApiClient.hermesApi.getSessions(
                limit = RECENT_BOT_CHATS_LIMIT,
                order = "recent",
                excludeSources = "cron",
                archived = "include",
                scope = scope,
            )
        }
    return when (result) {
        is NetworkResult.Success -> NetworkResult.Success(recentBotChats(result.data?.sessions.orEmpty()))
        is NetworkResult.Failure -> result
    }
}

internal fun recentBotChats(sessions: List<SessionInfo>): List<SessionInfo> =
    sessions
        .asSequence()
        .filter { it.hidden != true && it.source != "cron" && it.id.isNotBlank() }
        .sortedByDescending { it.activityEpochSeconds() ?: 0.0 }
        .distinctBy { it.id }
        .take(RECENT_BOT_CHATS_LIMIT)
        .toList()

@Composable
internal fun rememberRecentBotChats(
    scope: DataScope,
    refresh: Int,
): State<NetworkResult<List<SessionInfo>>?> =
    produceState(null, scope, refresh) {
        value = null
        value = loadRecentBotChats(scope)
    }

internal val SessionInfo.botChatTitle: String?
    get() = display_name?.takeIf { it.isNotBlank() } ?: title?.takeIf { it.isNotBlank() }

@Composable
internal fun SessionInfo.botChatLabel(): String =
    botChatTitle ?: preview?.takeIf { it.isNotBlank() } ?: stringResource(R.string.bot_settings_untitled_chat)
