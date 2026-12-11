package com.m57.hermescontrol.ui.bots

import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.BOT_ICON_META_KEY
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.ProfilesResponse
import com.m57.hermescontrol.data.model.iconClaim
import com.m57.hermescontrol.data.model.iconMetadata
import com.m57.hermescontrol.data.model.iconMetadataFor
import com.m57.hermescontrol.data.model.iconRevision
import com.m57.hermescontrol.data.model.storedIcon
import com.m57.hermescontrol.data.remote.OkHttpProvider
import com.m57.hermescontrol.data.ws.HermesWsClient
import com.m57.hermescontrol.data.ws.contract.ProfilesConfigureParams
import com.m57.hermescontrol.data.ws.contract.ProfilesListParams
import com.m57.hermescontrol.data.ws.contract.RpcMethod
import com.m57.hermescontrol.data.ws.contract.RpcMethods
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import java.util.UUID

/** Resolve cross-profile collisions consistently without replacing an existing claim. */
internal fun iconOwners(profiles: List<ProfileInfo>): Map<BotIcon, ProfileInfo> =
    profiles
        .sortedWith(compareBy<ProfileInfo> { it.iconClaim.orEmpty() }.thenBy { it.name })
        .mapNotNull { profile -> profile.storedIcon?.let { it to profile } }
        .distinctBy { it.first }
        .toMap()

internal fun findIconProfile(
    original: ProfileInfo,
    profiles: List<ProfileInfo>,
): ProfileInfo? {
    val claim = original.iconClaim
    val candidates =
        if (claim == null) {
            profiles.filter { it.name == original.name || original.name in it.previous_names }
        } else {
            profiles.filter { it.iconClaim == claim }.let { matching ->
                if (matching.size <= 1) matching else matching.filter { it.name == original.name }
            }
        }
    return candidates.singleOrNull()
}

internal fun findIconEditTarget(
    original: ProfileInfo,
    profiles: List<ProfileInfo>,
): ProfileInfo? =
    findIconProfile(original, profiles)?.takeIf {
        it.iconRevision == original.iconRevision && it.iconMetadata == original.iconMetadata
    }

internal fun nextSeed(
    profiles: List<ProfileInfo>,
    except: String? = null,
): Pair<ProfileInfo, BotIcon>? {
    val free = BotIcon.entries.firstOrNull { it !in iconOwners(profiles) } ?: return null
    val bot =
        profiles
            .sortedWith(compareByDescending<ProfileInfo> { it.is_default == true }.thenBy { it.name })
            .firstOrNull { it.name != except && it.iconMetadata?.containsKey("icon_id") != true }
            ?: return null
    return bot to free
}

internal object BotIconRoster {
    // All screen ViewModels share the lock. Roster reads and writes in an allocation use the same socket.
    val lock = Mutex()

    private val _changes = MutableSharedFlow<DataScope>(extraBufferCapacity = 1)
    val changes = _changes.asSharedFlow()

    fun changed(owner: DataScope) {
        _changes.tryEmit(owner)
    }
}

internal fun DataScope.connectionOwner(): DataScope = copy(activeProfileId = AuthManager.DEFAULT_PROFILE_ID)

internal class BotIconGateway(
    val owner: DataScope,
    private val generation: Int = HermesWsClient.connectionGeneration,
) {
    suspend fun <P, R> call(
        method: RpcMethod<P, R>,
        params: P,
        timeoutMs: Long = HermesWsClient.REQUEST_TIMEOUT_MS,
    ): R =
        HermesWsClient.callOnSocket(
            method,
            params,
            expectedOwner = owner,
            expectedGeneration = generation,
            timeoutMs = timeoutMs,
            suppressErrorEvent = true,
        )

    suspend fun roster(): ProfilesResponse? =
        try {
            val result = call(RpcMethods.PROFILES_LIST, ProfilesListParams, timeoutMs = 5_000L)
            OkHttpProvider.json.decodeFromJsonElement<ProfilesResponse>(result).takeIf { it.profiles.isNotEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    suspend fun write(
        profile: ProfileInfo,
        icon: BotIcon,
    ): ProfileInfo? {
        val metadata = profile.iconMetadataFor(icon, profile.iconClaim ?: UUID.randomUUID().toString())
        return try {
            val result =
                call(
                    RpcMethods.PROFILES_CONFIGURE,
                    ProfilesConfigureParams(
                        name = profile.name,
                        uiMeta = JsonObject(mapOf(BOT_ICON_META_KEY to metadata)),
                        uiMetaExpectedRevisions = mapOf(BOT_ICON_META_KEY to profile.iconRevision),
                    ),
                ) as? JsonObject
            val applied = result?.get("applied") as? JsonObject
            val success = (applied?.get("ui_meta") as? JsonPrimitive)?.booleanOrNull == true
            if (success) {
                profile.copy(
                    ui_meta = profile.ui_meta.orEmpty() + (BOT_ICON_META_KEY to metadata),
                    ui_meta_revisions =
                        profile.ui_meta_revisions.orEmpty() + (BOT_ICON_META_KEY to profile.iconRevision + 1),
                )
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
