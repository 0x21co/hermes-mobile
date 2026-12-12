package com.m57.hermescontrol.ui.cron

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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.data.local.AgentDisplayName
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.ws.ConnectionStatus
import com.m57.hermescontrol.data.ws.CronInboxProfile
import com.m57.hermescontrol.data.ws.HermesWsClient
import com.m57.hermescontrol.data.ws.InboxAttentionSnapshot
import com.m57.hermescontrol.data.ws.WsEvent
import com.m57.hermescontrol.data.ws.cronInboxRefreshes
import com.m57.hermescontrol.data.ws.readInboxAttention
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.ui.bots.BotsViewModel
import com.m57.hermescontrol.ui.bots.connectionOwner
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

@Composable
internal fun rememberInboxAttention(
    scope: DataScope?,
    refresh: Int = 0,
): InboxAttentionSnapshot? {
    val lock by ProfileLock.state.collectAsStateWithLifecycle()
    if (scope == null || lock.locked) return null
    val connection by HermesWsClient.connectionStatus.collectAsStateWithLifecycle()
    val botsViewModel: BotsViewModel = viewModel { BotsViewModel() }
    val bots by botsViewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val profiles =
        remember(scope.connectionOwner(), bots.connectionOwner, bots.profiles) {
            bots.profiles
                .takeIf { bots.connectionOwner == scope.connectionOwner() }
                .orEmpty()
                .map { CronInboxProfile(it.name, it.effectiveTitle) }
        }
    var snapshot by remember(scope, profiles, connection, lock) { mutableStateOf<InboxAttentionSnapshot?>(null) }
    LaunchedEffect(scope, profiles, connection, lifecycle, lock, refresh) {
        if (connection != ConnectionStatus.CONNECTED) return@LaunchedEffect
        val targets =
            profiles.ifEmpty {
                listOf(
                    CronInboxProfile(
                        scope.activeProfileId,
                        AgentDisplayName.resolve(scope.connectionProfileId, scope.activeProfileId),
                    ),
                )
            }
        val promptChanges =
            HermesWsClient.events
                .filter {
                    it is WsEvent.GatewayReady || it is WsEvent.ApprovalRequest ||
                        it is WsEvent.ClarifyRequest || it is WsEvent.ClarifyExpire ||
                        it is WsEvent.ServerRequestCancelled || it is WsEvent.MessageComplete ||
                        it is WsEvent.MessageDone
                }.map { Unit }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            merge(cronInboxRefreshes(), promptChanges).conflate().collect {
                val generation = HermesWsClient.connectionGeneration
                // Legacy listings may combine profiles without identifying the row's owner.
                val read =
                    if (HermesWsClient.sessionAuthority) {
                        readInboxAttention(scope, generation, targets)
                    } else {
                        InboxAttentionSnapshot(emptyList(), incomplete = true)
                    }
                if (AuthManager.currentDataScope() == scope &&
                    HermesWsClient.connectionGeneration == generation &&
                    !ProfileLock.isLocked
                ) {
                    snapshot = read.copy(incomplete = read.incomplete || profiles.isEmpty())
                }
            }
        }
    }
    return snapshot
}
