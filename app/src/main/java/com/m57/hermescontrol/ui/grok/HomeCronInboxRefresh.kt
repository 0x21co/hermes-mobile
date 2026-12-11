package com.m57.hermescontrol.ui.grok

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.ws.ConnectionStatus
import com.m57.hermescontrol.data.ws.CronInboxBadgeStore
import com.m57.hermescontrol.data.ws.CronInboxProfile
import com.m57.hermescontrol.data.ws.HermesWsClient
import com.m57.hermescontrol.data.ws.HomeCronInboxStore
import com.m57.hermescontrol.data.ws.WsCronInboxSource
import com.m57.hermescontrol.data.ws.cronInboxRefreshes
import com.m57.hermescontrol.data.ws.isInboxMethodUnsupported
import com.m57.hermescontrol.ui.bots.connectionOwner
import kotlinx.coroutines.CancellationException

@Composable
internal fun HomeCronInboxRefresh(
    rosterOwner: DataScope?,
    profiles: List<CronInboxProfile>,
) {
    val dataScope by AuthManager.dataScopeFlow.collectAsStateWithLifecycle()
    val wsStatus by HermesWsClient.connectionStatus.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(dataScope, wsStatus, rosterOwner, profiles, lifecycle) {
        val scope = dataScope ?: return@LaunchedEffect
        val owner = scope.connectionOwner()
        if (wsStatus != ConnectionStatus.CONNECTED) return@LaunchedEffect
        val roster = profiles.takeIf { rosterOwner == owner }.orEmpty()
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            cronInboxRefreshes().collect {
                val previous =
                    HomeCronInboxStore.state.value
                        .profilesFor(owner)
                        .associateBy { it.name }
                val counts = mutableListOf<CronInboxProfile>()
                for (profile in roster) {
                    if (profile.name == scope.activeProfileId) {
                        counts.add(profile.copy(unreadCount = CronInboxBadgeStore.state.value.unreadCountFor(scope)))
                        continue
                    }
                    val count =
                        try {
                            WsCronInboxSource.list(profile = profile.name, limit = 1).unreadCount.coerceAtLeast(0)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (isInboxMethodUnsupported(e)) {
                                if (AuthManager.currentDataScope() == scope) HomeCronInboxStore.publish(owner, roster)
                                return@collect
                            }
                            previous[profile.name]?.unreadCount ?: 0
                        }
                    counts.add(profile.copy(unreadCount = count))
                }
                if (AuthManager.currentDataScope() == scope) {
                    HomeCronInboxStore.publish(owner, counts)
                }
            }
        }
    }
}
