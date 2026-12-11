package com.m57.hermescontrol.ui.grok

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.LiveSessionSnapshot
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.SessionLiveStatus
import com.m57.hermescontrol.data.ws.ConnectionStatus
import com.m57.hermescontrol.data.ws.HermesWsClient
import com.m57.hermescontrol.data.ws.SessionLiveStatusDecoder
import com.m57.hermescontrol.data.ws.WsEvent
import com.m57.hermescontrol.data.ws.contract.RpcMethods
import com.m57.hermescontrol.data.ws.contract.SessionActiveListParams
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.ui.bots.connectionOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val BOT_STATUS_REFRESH_MS = 5_000L
private const val BOT_STATUS_TIMEOUT_MS = 3_000L

@Composable
internal fun rememberWorkingHomeBots(
    rosterOwner: DataScope?,
    profiles: List<ProfileInfo>,
): Set<String> {
    val dataScope by AuthManager.dataScopeFlow.collectAsStateWithLifecycle()
    val connection by HermesWsClient.connectionStatus.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var workingBots by remember(dataScope, connection, rosterOwner, profiles) { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(dataScope, connection, rosterOwner, profiles, lifecycle) {
        val scope = dataScope ?: return@LaunchedEffect
        if (connection != ConnectionStatus.CONNECTED || rosterOwner != scope.connectionOwner() || profiles.isEmpty()) {
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            workingBots = emptySet()
            val ticks =
                flow {
                    while (true) {
                        emit(Unit)
                        delay(BOT_STATUS_REFRESH_MS)
                    }
                }
            val turnChanges =
                HermesWsClient.events
                    .filter {
                        it is WsEvent.GatewayReady || it is WsEvent.MessageStart ||
                            it is WsEvent.MessageComplete || it is WsEvent.MessageDone
                    }.map { Unit }
            merge(ticks, turnChanges).conflate().collect {
                val generation = HermesWsClient.connectionGeneration

                suspend fun fetch(profile: String?): LiveSessionSnapshot? =
                    SessionLiveStatusDecoder.decodeSnapshot(
                        HermesWsClient.callOnSocket(
                            method = RpcMethods.SESSION_ACTIVE_LIST,
                            params = SessionActiveListParams(profile = profile),
                            expectedOwner = scope,
                            expectedGeneration = generation,
                            timeoutMs = BOT_STATUS_TIMEOUT_MS,
                            suppressErrorEvent = true,
                        ),
                    )

                val working =
                    if (HermesWsClient.sessionAuthority) {
                        fetchWorkingHomeBots(profiles.map { it.name }) { profile ->
                            if (ProfileLock.allowsActiveProfile(profile)) fetch(profile) else null
                        }
                    } else {
                        workingHomeBotsFromUnscopedSnapshot(profiles, quietSnapshot { fetch(null) })
                    }
                if (AuthManager.currentDataScope() == scope &&
                    HermesWsClient.connectionGeneration == generation &&
                    HermesWsClient.connectionStatus.value == ConnectionStatus.CONNECTED
                ) {
                    workingBots = working.filterTo(mutableSetOf(), ProfileLock::allowsActiveProfile)
                }
            }
        }
    }
    return workingBots
}

/** One live turn is enough to mark its owning profile as working, even in an older chat. */
internal suspend fun fetchWorkingHomeBots(
    profiles: List<String>,
    fetch: suspend (profile: String) -> LiveSessionSnapshot?,
): Set<String> =
    coroutineScope {
        val requests = Semaphore(4)
        profiles
            .map { profile ->
                async {
                    requests.withPermit {
                        val snapshot = quietSnapshot { fetch(profile) }
                        profile.takeIf { snapshot?.statusByStoredId?.containsValue(SessionLiveStatus.WORKING) == true }
                    }
                }
            }.awaitAll()
            .filterNotNull()
            .toSet()
    }

/** Legacy gateways may return a process-wide list. Match stored IDs before attributing work. */
internal fun workingHomeBotsFromUnscopedSnapshot(
    profiles: List<ProfileInfo>,
    snapshot: LiveSessionSnapshot?,
): Set<String> {
    val working = snapshot?.statusByStoredId.orEmpty().filterValues { it == SessionLiveStatus.WORKING }
    return profiles
        .filter { profile ->
            listOfNotNull(
                profile.canonical_session?.id,
                profile.canonical_session?.resolved_id,
                profile.last_session?.id,
                profile.worker_session?.id,
            ).any(working::containsKey)
        }.mapTo(mutableSetOf()) { it.name }
}

private suspend fun quietSnapshot(fetch: suspend () -> LiveSessionSnapshot?): LiveSessionSnapshot? =
    try {
        fetch()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
