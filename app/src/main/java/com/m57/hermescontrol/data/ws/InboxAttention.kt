package com.m57.hermescontrol.data.ws

import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.ActiveSessionsResponse
import com.m57.hermescontrol.data.ws.contract.ApprovalPendingParams
import com.m57.hermescontrol.data.ws.contract.RpcMethods
import com.m57.hermescontrol.data.ws.contract.SessionActiveListParams
import com.m57.hermescontrol.profilelock.ProfileLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal data class InboxAttentionItem(
    val profile: CronInboxProfile,
    val sessionId: String,
    val title: String?,
    val lastActivity: Double,
    val approvalId: String?,
)

internal data class InboxAttentionSnapshot(
    val items: List<InboxAttentionItem>,
    val incomplete: Boolean = false,
)

internal suspend fun loadInboxAttention(
    profiles: List<CronInboxProfile>,
    list: suspend (profile: String) -> ActiveSessionsResponse?,
    firstApproval: suspend (profile: String, runtimeId: String) -> String?,
): InboxAttentionSnapshot =
    coroutineScope {
        val requests = Semaphore(3)
        val snapshots =
            profiles
                .map { profile ->
                    async {
                        val sessions =
                            requests.withPermit { list(profile.name) }
                                ?: return@async InboxAttentionSnapshot(emptyList(), incomplete = true)
                        val waiting = sessions.sessions.filter { it.status == "waiting" }
                        val items =
                            waiting.mapNotNull { session ->
                                val storedId =
                                    session.sessionKey?.trim()?.takeIf(String::isNotEmpty)
                                        ?: return@mapNotNull null
                                val runtimeId =
                                    session.id?.trim()?.takeIf(String::isNotEmpty)
                                        ?: return@mapNotNull null
                                val approvalId = requests.withPermit { firstApproval(profile.name, runtimeId) }
                                // The replay card exposes the head of the queue. With no approval
                                // id, a waiting row can still open the clarify card restored on resume.
                                InboxAttentionItem(
                                    profile,
                                    storedId,
                                    session.title,
                                    session.lastActive ?: 0.0,
                                    approvalId,
                                )
                            }
                        InboxAttentionSnapshot(items)
                    }
                }.awaitAll()
        InboxAttentionSnapshot(
            items =
                snapshots
                    .flatMap { it.items }
                    .distinctBy { it.profile.name to it.sessionId }
                    .sortedByDescending { it.lastActivity },
            incomplete = snapshots.any { it.incomplete },
        )
    }

internal suspend fun readInboxAttention(
    scope: DataScope,
    generation: Int,
    profiles: List<CronInboxProfile>,
): InboxAttentionSnapshot =
    loadInboxAttention(
        profiles = profiles.filter { ProfileLock.allowsActiveProfile(it.name) },
        list = { profile ->
            quietAttentionRead {
                SessionLiveStatusDecoder.decodeResponse(
                    HermesWsClient.callOnSocket(
                        method = RpcMethods.SESSION_ACTIVE_LIST,
                        params = SessionActiveListParams(profile = profile),
                        expectedOwner = scope,
                        expectedGeneration = generation,
                        timeoutMs = 3_000,
                        suppressErrorEvent = true,
                    ),
                )
            }
        },
        firstApproval = { profile, runtimeId ->
            quietAttentionRead {
                firstApprovalId(
                    HermesWsClient.callOnSocket(
                        method = RpcMethods.APPROVAL_PENDING,
                        params = ApprovalPendingParams(sessionId = runtimeId, profile = profile),
                        expectedOwner = scope,
                        expectedGeneration = generation,
                        timeoutMs = 3_000,
                        suppressErrorEvent = true,
                    ),
                )
            }
        },
    )

internal fun firstApprovalId(result: JsonElement): String? =
    ((result as? JsonObject)?.get("approvals") as? JsonArray).orEmpty().firstNotNullOfOrNull { row ->
        ((row as? JsonObject)?.get("request_id") as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.takeIf(String::isNotBlank)
    }

private suspend fun <T> quietAttentionRead(read: suspend () -> T): T? =
    try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
