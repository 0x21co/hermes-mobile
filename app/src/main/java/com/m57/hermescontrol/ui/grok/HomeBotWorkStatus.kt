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
import com.m57.hermescontrol.data.model.SessionInfo
import com.m57.hermescontrol.data.model.SessionLiveStatus
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.remote.NetworkResult
import com.m57.hermescontrol.data.remote.safeApiRead
import com.m57.hermescontrol.data.session.sharedStatusOf
import com.m57.hermescontrol.data.ws.ChangeEventHub
import com.m57.hermescontrol.data.ws.ChangeEvents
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
import kotlinx.coroutines.withTimeoutOrNull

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
        if (rosterOwner != scope.connectionOwner() || profiles.isEmpty()) {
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
            val sharedChanges = ChangeEventHub.events.filter { it.type == ChangeEvents.SESSIONS }.map { Unit }
            merge(ticks, turnChanges, sharedChanges).conflate().collect {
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

                val haveSocket = connection == ConnectionStatus.CONNECTED
                val scopedSocket = haveSocket && HermesWsClient.sessionAuthority
                val legacy = if (haveSocket && !scopedSocket) quietSnapshot { fetch(null) } else null
                val legacyWorking = workingHomeBotsFromUnscopedSnapshot(profiles, legacy)
                val working =
                    fetchWorkingHomeBots(profiles.map { it.name }) { profile ->
                        if (!ProfileLock.allowsActiveProfile(profile)) return@fetchWorkingHomeBots false
                        val snapshot = if (scopedSocket) quietSnapshot { fetch(profile) } else legacy
                        val socketWorking =
                            if (scopedSocket) {
                                snapshot?.statusByStoredId?.containsValue(SessionLiveStatus.WORKING) == true
                            } else {
                                profile in legacyWorking
                            }
                        socketWorking || hasSharedBotWork(readSharedBotSessions(scope, profile), snapshot)
                    }
                if (AuthManager.currentDataScope() == scope &&
                    (!haveSocket || HermesWsClient.connectionGeneration == generation)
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
    isWorking: suspend (profile: String) -> Boolean,
): Set<String> =
    coroutineScope {
        val requests = Semaphore(4)
        profiles
            .map { profile ->
                async {
                    requests.withPermit {
                        profile.takeIf { isWorking(profile) }
                    }
                }
            }.awaitAll()
            .filterNotNull()
            .toSet()
    }

private suspend fun readSharedBotSessions(
    scope: DataScope,
    profile: String,
): List<SessionInfo> {
    val result =
        withTimeoutOrNull(BOT_STATUS_TIMEOUT_MS) {
            safeApiRead(retries = 0) {
                ApiClient.hermesApi.getSessions(limit = 8, scope = scope, profile = profile)
            }
        }
    return (result as? NetworkResult.Success)?.data?.sessions.orEmpty()
}

/** Includes work visible to the shared session database, such as a turn on another surface. */
internal fun hasSharedBotWork(
    sessions: List<SessionInfo>,
    snapshot: LiveSessionSnapshot?,
    nowSeconds: Double = System.currentTimeMillis() / 1_000.0,
): Boolean =
    sessions.any { session ->
        snapshot?.statusByStoredId?.get(session.id)?.isWaiting != true &&
            sharedStatusOf(session, localReadAt = null, nowSeconds = nowSeconds) == SessionLiveStatus.WORKING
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
