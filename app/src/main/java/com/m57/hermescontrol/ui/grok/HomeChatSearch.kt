package com.m57.hermescontrol.ui.grok

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.SessionSearchResult
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.remote.NetworkResult
import com.m57.hermescontrol.data.remote.safeApiRead
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.ui.common.EmptyState
import com.m57.hermescontrol.ui.common.ErrorState
import com.m57.hermescontrol.ui.common.LoadingState
import com.m57.hermescontrol.ui.sessions.cleanSearchSnippet
import com.m57.hermescontrol.ui.sessions.highlightSearchText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

private const val SEARCH_DELAY_MS = 400L
private const val SEARCH_TIMEOUT_MS = 4_000L
private const val SEARCH_CONCURRENCY = 3
private const val RESULTS_PER_BOT = 5

internal data class HomeBotSearchResult(
    val profile: String,
    val matches: List<SessionSearchResult>?,
)

internal fun searchHomeChats(
    profiles: Set<String>,
    search: suspend (profile: String) -> List<SessionSearchResult>?,
): Flow<HomeBotSearchResult> =
    channelFlow {
        val permits = Semaphore(SEARCH_CONCURRENCY)
        for (profile in profiles) {
            launch {
                val matches =
                    permits.withPermit {
                        withTimeoutOrNull(SEARCH_TIMEOUT_MS) { search(profile) }
                    }
                val accepted =
                    matches
                        ?.takeIf { rows -> rows.none { it.profile != null && it.profile != profile } }
                        ?.filter { it.session_id.isNotBlank() }
                        ?.distinctBy { it.session_id }
                        ?.take(RESULTS_PER_BOT)
                send(HomeBotSearchResult(profile, accepted))
            }
        }
    }

private suspend fun searchBot(
    scope: DataScope,
    profile: String,
    query: String,
): List<SessionSearchResult>? {
    if (AuthManager.currentDataScope() != scope || !ProfileLock.allowsActiveProfile(profile)) return null
    val result =
        safeApiRead(retries = 0) {
            ApiClient.hermesApi.searchSessions(
                q = query,
                profile = profile,
                excludeSources = "cron",
                limit = RESULTS_PER_BOT,
                scope = scope,
            )
        }
    return (result as? NetworkResult.Success)?.data?.results?.takeIf {
        AuthManager.currentDataScope() == scope && ProfileLock.allowsActiveProfile(profile)
    }
}

@Composable
internal fun HomeChatSearch(
    scope: DataScope?,
    profiles: Map<String, String>,
    query: String,
    onOpenChat: (profile: String, sessionId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val profileNames = profiles.keys
    var retry by remember { mutableIntStateOf(0) }
    val results =
        remember(scope, profileNames, query, retry) {
            mutableStateMapOf<String, HomeBotSearchResult>()
        }
    LaunchedEffect(scope, profileNames, query, retry) {
        if (scope == null || query.length < 2 || profileNames.isEmpty()) return@LaunchedEffect
        delay(SEARCH_DELAY_MS)
        searchHomeChats(profileNames) { profile -> searchBot(scope, profile, query) }
            .collect { result -> results[result.profile] = result }
    }

    val matches =
        results.values
            .flatMap { result -> result.matches.orEmpty().map { result.profile to it } }
            .sortedWith(
                compareByDescending<Pair<String, SessionSearchResult>> { (_, hit) ->
                    hit.last_active ?: hit.session_started ?: 0.0
                }.thenBy { (profile, _) -> profile }.thenBy { (_, hit) -> hit.session_id },
            )
    val isSearching = scope != null && results.size < profiles.size
    val failed = scope == null || results.values.any { it.matches == null }
    when {
        query.length < 2 -> {
            EmptyState(stringResource(R.string.grok_search_minimum), icon = Icons.Filled.Search, modifier = modifier)
        }

        matches.isEmpty() && isSearching -> {
            LoadingState(modifier = modifier)
        }

        matches.isEmpty() && failed -> {
            ErrorState(stringResource(R.string.grok_search_unavailable), onRetry = { retry++ }, modifier = modifier)
        }

        matches.isEmpty() -> {
            EmptyState(
                title = stringResource(R.string.sessions_search_empty_title),
                subtitle = stringResource(R.string.sessions_search_empty_desc, query),
                icon = Icons.Filled.Search,
                modifier = modifier,
            )
        }

        else -> {
            LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 8.dp)) {
                items(matches, key = { (profile, hit) -> "$profile:${hit.session_id}" }) { (profile, hit) ->
                    HomeChatSearchRow(
                        botTitle = profiles.getValue(profile),
                        hit = hit,
                        query = query,
                        onClick = { onOpenChat(profile, hit.session_id) },
                    )
                }
                if (isSearching) {
                    item { LoadingState(modifier = Modifier.padding(vertical = 12.dp)) }
                } else if (failed) {
                    item {
                        TextButton(onClick = { retry++ }) {
                            Text(stringResource(R.string.grok_search_partial))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeChatSearchRow(
    botTitle: String,
    hit: SessionSearchResult,
    query: String,
    onClick: () -> Unit,
) {
    val snippet = remember(hit.snippet) { hit.snippet?.let(::cleanSearchSnippet).orEmpty() }
    val colors = MaterialTheme.colorScheme
    ListItem(
        onClick = onClick,
        content = {
            Text(
                text = hit.title?.takeIf(String::isNotBlank) ?: stringResource(R.string.grok_search_untitled),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        overlineContent = { Text(botTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent =
            snippet.takeIf(String::isNotBlank)?.let {
                {
                    Text(
                        text = highlightSearchText(snippet, query, colors.primaryContainer, colors.onPrimaryContainer),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        colors = ListItemDefaults.colors(containerColor = colors.background),
    )
}
