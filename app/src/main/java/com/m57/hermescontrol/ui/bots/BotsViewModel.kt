package com.m57.hermescontrol.ui.bots

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.local.BotAvatarDiskCache
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.BotRosterMeta
import com.m57.hermescontrol.data.model.CreateProfileRequest
import com.m57.hermescontrol.data.model.GroupChatRoomMeta
import com.m57.hermescontrol.data.model.GroupChatSyncSnapshot
import com.m57.hermescontrol.data.model.ModelProvider
import com.m57.hermescontrol.data.model.PinnedModel
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.UpdateProfileModelRequest
import com.m57.hermescontrol.data.model.storedIcon
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.remote.NetworkResult
import com.m57.hermescontrol.data.remote.safeApiCall
import com.m57.hermescontrol.data.remote.safeApiRead
import com.m57.hermescontrol.data.session.ProfileSwitchCoordinator
import com.m57.hermescontrol.data.ws.ConnectionStatus
import com.m57.hermescontrol.data.ws.HermesHostedRoomsSource
import com.m57.hermescontrol.data.ws.HermesWsClient
import com.m57.hermescontrol.data.ws.HostedCapabilities
import com.m57.hermescontrol.data.ws.HostedRoom
import com.m57.hermescontrol.data.ws.HostedRoomsSource
import com.m57.hermescontrol.data.ws.ProfileAvatarAssets
import com.m57.hermescontrol.data.ws.WsEvent
import com.m57.hermescontrol.data.ws.contract.HermesRpcCaller
import com.m57.hermescontrol.data.ws.contract.PetGalleryEntry
import com.m57.hermescontrol.data.ws.contract.PetGalleryParams
import com.m57.hermescontrol.data.ws.contract.PetThumbParams
import com.m57.hermescontrol.data.ws.contract.ProfilesConfigureParams
import com.m57.hermescontrol.data.ws.contract.ProfilesGetAssetParams
import com.m57.hermescontrol.data.ws.contract.ProfilesSetAssetParams
import com.m57.hermescontrol.data.ws.contract.RpcMethods
import com.m57.hermescontrol.data.ws.contract.TypedRpcCaller
import com.m57.hermescontrol.data.ws.toJsonElement
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.ui.bots.group.canonicalLocalHostedMember
import com.m57.hermescontrol.ui.common.ToastHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID

enum class BotsTab {
    BOTS,
    GROUPS,
}

data class GroupInfo(
    val name: String,
    val members: List<ProfileInfo>,
    val lastActivity: Long = 0L,
)

data class PetAvatarPickerState(
    val isLoading: Boolean = false,
    val pets: List<PetGalleryEntry> = emptyList(),
    val thumbs: Map<String, String> = emptyMap(),
    val pickingSlug: String? = null,
    val error: String? = null,
)

/** Marker returned by a photo lookup that failed (as opposed to "this bot has no photo"); compared by identity. */
private val AVATAR_FETCH_FAILED: String = String(charArrayOf('!'))

/** Drops the in-memory bot photo cache; tests share one process and must not see each other's bots. */
internal fun clearBotAvatarMemoryCache() = AvatarUrlCache.clear()

/**
 * Bot photos fetched over the gateway, kept for the process so the home screen shows them at once
 * when it is entered again. The view model is rebuilt per screen visit and would otherwise show the
 * stock logo until every photo has been downloaded again. Valid for one connection and install.
 */
private object AvatarUrlCache {
    private var owner: DataScope? = null
    private var installId: String? = null
    private var urls: Map<String, String> = emptyMap()
    private var resolved: Set<String> = emptySet()
    private var profiles: List<ProfileInfo> = emptyList()

    @Synchronized
    fun clear() {
        owner = null
        installId = null
        urls = emptyMap()
        resolved = emptySet()
        profiles = emptyList()
    }

    /** After a process restart memory is empty; fall back to the disk copy for this connection. */
    private fun hydrate(connection: DataScope?) {
        if (connection == null || connection == owner) return
        val stored = BotAvatarDiskCache.load(connection.persistentKey()) ?: return
        owner = connection
        installId = stored.installId
        urls = stored.urls
        resolved = stored.resolved
        profiles = stored.profiles
    }

    @Synchronized
    fun profiles(connection: DataScope?): List<ProfileInfo> {
        hydrate(connection)
        return if (connection != null && connection == owner) profiles else emptyList()
    }

    @Synchronized
    fun resolved(
        connection: DataScope?,
        install: String?,
    ): Set<String> {
        hydrate(connection)
        return if (get(connection, install).isNotEmpty() || connection == owner) resolved else emptySet()
    }

    @Synchronized
    fun get(
        connection: DataScope?,
        install: String?,
    ): Map<String, String> {
        hydrate(connection)
        return if (connection != null &&
            connection == owner &&
            (install == null || installId == null || install == installId)
        ) {
            urls
        } else {
            emptyMap()
        }
    }

    @Synchronized
    fun put(
        connection: DataScope?,
        install: String?,
        value: Map<String, String>,
        done: Set<String>,
    ) {
        owner = connection
        installId = install
        urls = value
        resolved = done
    }

    /** Writes the current photos to disk; called once a refresh has fetched them all. */
    fun persist(list: List<ProfileInfo>) {
        val snapshot =
            synchronized(this) {
                val connection = owner ?: return
                profiles = list
                BotAvatarDiskCache.Snapshot(connection.persistentKey(), installId, urls, resolved, list)
            }
        BotAvatarDiskCache.save(snapshot)
    }
}

data class BotsUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val profiles: List<ProfileInfo> = emptyList(),
    val activeProfileName: String? = null,
    val searchQuery: String = "",
    val showHidden: Boolean = false,
    val hiddenProfiles: Set<String> = emptySet(),
    val selectedTab: BotsTab = BotsTab.BOTS,
    val hostedCapabilities: HostedCapabilities? = null,
    val hostedRooms: List<HostedRoom> = emptyList(),
    val hostedRoomsLoading: Boolean = false,
    val hostedRoomsError: String? = null,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    /** Server avatar data URLs, keyed by profile name. Filled from `profiles.get_asset` and bot meta. */
    val avatarDataUrls: Map<String, String> = emptyMap(),
    /** Bots whose photo lookup has finished, so the home screen shows no stock icon while it is pending. */
    val avatarResolved: Set<String> = emptySet(),
    val modelProviders: List<ModelProvider> = emptyList(),
    val isLoadingModelOptions: Boolean = false,
    val modelPickerPinned: List<PinnedModel> = emptyList(),
    internal val connectionOwner: DataScope? = null,
    internal val iconInstallId: String? = null,
    val iconRosterReady: Boolean = false,
    @StringRes val iconRefreshError: Int? = null,
    val creatingBot: Boolean = false,
    val createdBotName: String? = null,
    val createError: String? = null,
    @StringRes val createIconError: Int? = null,
    val savingIcon: Boolean = false,
    @StringRes val editIconError: Int? = null,
) {
    // Lazy + cached per instance: `profiles` is unchanged by most .copy() calls (toggling
    // isLoading, savingIcon, ...), so there is no reason to re-sort/re-map it on every state
    // update. iconByBotName turns iconFor() from an O(n) scan into an O(1) lookup, which
    // otherwise runs once per visible bot row on every recomposition of the bots list.
    internal val iconOwners: Map<BotIcon, ProfileInfo> by lazy { iconOwners(profiles) }
    private val iconByBotName: Map<String, BotIcon> by lazy {
        iconOwners.entries.associate { (icon, profile) -> profile.name to icon }
    }

    /** The bot's pack icon, unless an uploaded photo replaces it: the photo always wins. */
    internal fun iconFor(name: String): BotIcon? =
        if (avatarDataUrls[name].isNullOrBlank()) iconByBotName[name] else null

    val hasHiddenBots: Boolean
        get() = profiles.any { it.isHidden || it.name in hiddenProfiles }

    val activeHostedRooms: List<HostedRoom>
        get() = hostedRooms.filter { it.disbandedAt == null }

    val displayHostedRooms: List<HostedRoom>
        get() {
            val query = searchQuery.trim().lowercase()
            return activeHostedRooms.filter { room ->
                if (query.isBlank()) return@filter true
                room.name.lowercase().contains(query) ||
                    room.members.any { member ->
                        member.displayName?.lowercase()?.contains(query) == true ||
                            member.profile?.lowercase()?.contains(query) == true ||
                            member.handle?.lowercase()?.contains(query) == true
                    }
            }
        }

    val totalGroupsCount: Int
        get() = activeHostedRooms.size + allGroups.size

    val canCreateHostedRooms: Boolean
        get() = hostedCapabilities?.supported == true && hostedCapabilities.createSupported

    val canDisbandHostedRooms: Boolean
        get() = hostedCapabilities?.supported == true && hostedCapabilities.disbandSupported

    val allGroups: List<GroupInfo>
        get() {
            val defaultProfile =
                profiles.find { it.is_default == true || it.name == "default" }
                    ?: profiles.firstOrNull()
            val syncSnapshot = defaultProfile?.groupChatSyncSnapshot()
            val deletedKeys =
                syncSnapshot
                    ?.deleted
                    ?.keys
                    .orEmpty()
                    .map { it.lowercase() }

            val groupNameMap = linkedMapOf<String, String>()

            // 1. Collect from bot metadata (both `groups` array and `group` scalar)
            for (profile in profiles) {
                for (g in profile.botMeta()?.allGroups.orEmpty()) {
                    val trimmed = g.trim()
                    if (trimmed.isNotBlank()) {
                        val lower = trimmed.lowercase()
                        if (!groupNameMap.containsKey(lower)) {
                            groupNameMap[lower] = trimmed
                        }
                    }
                }
            }

            // 2. Collect from cross-device snapshot rooms (Desktop parity)
            val snapshotRooms = syncSnapshot?.rooms.orEmpty()
            for ((key, room) in snapshotRooms) {
                if (room.tombstone == true) continue
                val roomKeyLower = key.lowercase()
                if (deletedKeys.contains(roomKeyLower) ||
                    deletedKeys.contains("name:${room.name?.lowercase()}") ||
                    deletedKeys.contains("id:${room.roomId?.lowercase()}")
                ) {
                    continue
                }
                val roomName =
                    room.name?.trim()?.takeIf { it.isNotBlank() }
                        ?: key.removePrefix("name:").removePrefix("id:").trim()
                if (roomName.isNotBlank()) {
                    val lower = roomName.lowercase()
                    if (!groupNameMap.containsKey(lower)) {
                        groupNameMap[lower] = roomName
                    }
                }
            }

            return groupNameMap.values
                .map { gName ->
                    val lower = gName.lowercase()
                    val matchingRoom =
                        snapshotRooms[gName]
                            ?: snapshotRooms["name:$gName"]
                            ?: snapshotRooms["id:$gName"]
                            ?: snapshotRooms.values.find { it.name.equals(gName, ignoreCase = true) }

                    val roomMemberNames = matchingRoom?.memberNames.orEmpty().map { it.lowercase() }

                    val matchedProfiles =
                        profiles
                            .filter { profile ->
                                val botGroups = profile.botMeta()?.allGroups.orEmpty()
                                botGroups.any { it.equals(gName, ignoreCase = true) } ||
                                    roomMemberNames.contains(profile.name.lowercase()) ||
                                    roomMemberNames.contains(profile.effectiveTitle.lowercase())
                            }.toMutableList()

                    // If room listed members (e.g. remote bots or bots not in local profiles), ensure they are seated
                    if (matchingRoom != null && roomMemberNames.isNotEmpty()) {
                        for (mName in matchingRoom.memberNames) {
                            val exists =
                                matchedProfiles.any {
                                    it.name.equals(mName, ignoreCase = true) ||
                                        it.effectiveTitle.equals(mName, ignoreCase = true)
                                }
                            if (!exists) {
                                val local = profiles.find { it.name.equals(mName, ignoreCase = true) }
                                matchedProfiles.add(local ?: ProfileInfo(name = mName))
                            }
                        }
                    }

                    var groupMembers: List<ProfileInfo> = matchedProfiles

                    // Fallback: If group name was composed from bot names (e.g. "default, scoutbot")
                    if (groupMembers.isEmpty() && gName.contains(",")) {
                        val targetNames = gName.split(",").map { it.trim().lowercase() }
                        groupMembers = profiles.filter { targetNames.contains(it.name.lowercase()) }
                    }

                    val lastAt =
                        matchingRoom?.log?.lastOrNull()?.at
                            ?: matchingRoom?.updatedAt
                            ?: 0L

                    GroupInfo(
                        name = gName,
                        members = groupMembers,
                        lastActivity = lastAt,
                    )
                }.sortedWith(
                    compareByDescending<GroupInfo> { it.lastActivity }
                        .thenBy { it.name },
                )
        }

    val displayGroups: List<GroupInfo>
        get() {
            val query = searchQuery.trim().lowercase()
            return allGroups.filter { group ->
                if (query.isBlank()) return@filter true
                group.name.lowercase().contains(query) ||
                    group.members.any {
                        it.name.lowercase().contains(query) ||
                            it.effectiveTitle.lowercase().contains(query)
                    }
            }
        }

    val activeNowBots: List<ProfileInfo>
        get() {
            val nowSeconds = System.currentTimeMillis() / 1000.0
            return profiles.filter { profile ->
                profile.worker_session != null ||
                    profile.name == activeProfileName ||
                    ((profile.canonical_session?.last_active ?: 0.0) > nowSeconds - 90) ||
                    ((profile.last_session?.last_active ?: 0.0) > nowSeconds - 90)
            }
        }

    val displayProfiles: List<ProfileInfo>
        get() {
            val query = searchQuery.trim().lowercase()
            return profiles
                .filter { profile ->
                    val isHidden = profile.isHidden || profile.name in hiddenProfiles
                    if (!showHidden && isHidden) return@filter false
                    if (query.isBlank()) return@filter true
                    profile.name.lowercase().contains(query) ||
                        profile.effectiveTitle.lowercase().contains(query) ||
                        profile.effectiveDescription.lowercase().contains(query)
                }.sortedWith(
                    compareByDescending<ProfileInfo> { it.name == activeProfileName }
                        .thenByDescending {
                            it.canonical_session?.last_active
                                ?: it.last_session?.last_active
                                ?: 0.0
                        }.thenBy { it.name },
                )
        }
}

class BotsViewModel(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    autoLoad: Boolean = true,
    private val rpcCaller: TypedRpcCaller = HermesRpcCaller,
    private val hostedRoomsSource: HostedRoomsSource = HermesHostedRoomsSource(),
    private val hostedRoomIdFactory: () -> String = { UUID.randomUUID().toString() },
) : ViewModel(),
    ToastHost {
    private val _uiState = MutableStateFlow(BotsUiState())
    val uiState: StateFlow<BotsUiState> = _uiState.asStateFlow()

    private val _petPickerState = MutableStateFlow(PetAvatarPickerState())
    val petPickerState: StateFlow<PetAvatarPickerState> = _petPickerState.asStateFlow()

    private val inflightThumbs = mutableSetOf<String>()
    private var loadJob: Job? = null
    private var saveMetaJob: Job? = null

    @Volatile
    private var pendingCreate: PendingCreate? = null

    private data class PendingCreate(
        val owner: DataScope?,
        val installId: String?,
        val name: String,
        val metadataSynced: Boolean = false,
    )

    init {
        _uiState.update { it.copy(hiddenProfiles = AuthManager.getHiddenProfiles().toSet()) }
        if (autoLoad) {
            viewModelScope.launch {
                combine(AuthManager.dataScopeFlow, HermesWsClient.connectionStatus) { owner, status ->
                    owner to (status == ConnectionStatus.CONNECTED)
                }.distinctUntilChanged().collect { (owner, _) ->
                    val connection = owner?.connectionOwner()
                    if (connection != _uiState.value.connectionOwner) {
                        pendingCreate = null
                        _uiState.update { state ->
                            state.copy(
                                connectionOwner = connection,
                                iconInstallId = null,
                                profiles = AvatarUrlCache.profiles(connection),
                                avatarDataUrls = AvatarUrlCache.get(connection, null),
                                avatarResolved = AvatarUrlCache.resolved(connection, null),
                                activeProfileName = null,
                                iconRosterReady = false,
                                iconRefreshError = null,
                                createdBotName = null,
                                createError = null,
                                createIconError = null,
                                editIconError = null,
                            )
                        }
                    }
                    loadBots()
                }
            }
            viewModelScope.launch {
                BotIconRoster.changes.collect { owner ->
                    if (AuthManager.currentDataScope()?.connectionOwner() == owner) loadBots()
                }
            }
            viewModelScope.launch {
                // The socket can open before the gateway is ready to return assigned icons.
                HermesWsClient.events.filterIsInstance<WsEvent.GatewayReady>().collect {
                    if (!_uiState.value.iconRosterReady && AuthManager.currentDataScope() != null) loadBots()
                }
            }
        }
    }

    @Synchronized
    fun loadBots(isRefresh: Boolean = false) {
        loadJob?.cancel()
        val owner = AuthManager.currentDataScope()
        _uiState.update {
            if (isRefresh) {
                it.copy(isRefreshing = true, errorMessage = null)
            } else {
                it.copy(isLoading = true, errorMessage = null)
            }
        }
        loadJob =
            viewModelScope.launch(ioDispatcher) {
                // Hosted group rooms (#2031) load alongside the bot list.
                val hostedDeferred = async(ioDispatcher) { fetchHostedRoomsState() }
                val gateway = owner?.let(::BotIconGateway)
                val loaded =
                    BotIconRoster.lock.withLock {
                        if (AuthManager.currentDataScope() != owner) return@withLock null
                        val roster = gateway?.roster()
                        val rest = if (roster == null) safeApiRead { ApiClient.hermesApi.getProfiles(owner) } else null
                        if (AuthManager.currentDataScope() != owner) return@withLock null

                        val profiles = roster?.profiles ?: (rest as? NetworkResult.Success)?.data?.profiles
                        val connection = owner?.connectionOwner()
                        if (profiles.isNullOrEmpty()) {
                            _uiState.update {
                                val sameConnection = it.connectionOwner == connection
                                it.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    profiles =
                                        if (sameConnection &&
                                            rest is NetworkResult.Failure
                                        ) {
                                            it.profiles
                                        } else {
                                            emptyList()
                                        },
                                    avatarDataUrls =
                                        if (sameConnection &&
                                            rest is NetworkResult.Failure
                                        ) {
                                            it.avatarDataUrls
                                        } else {
                                            emptyMap()
                                        },
                                    iconRosterReady = false,
                                    errorMessage = (rest as? NetworkResult.Failure)?.error?.message,
                                )
                            }
                            return@withLock null
                        }
                        // Only the gateway roster carries authoritative icon metadata.
                        val visibleProfiles =
                            if (roster !=
                                null
                            ) {
                                profiles.orEmpty()
                            } else {
                                preserveIconMetadata(profiles.orEmpty(), connection)
                            }
                        _uiState.update {
                            it.copy(
                                connectionOwner = owner?.connectionOwner(),
                                iconInstallId =
                                    if (roster != null) {
                                        roster.install_id
                                    } else if (connection == it.connectionOwner) {
                                        it.iconInstallId
                                    } else {
                                        null
                                    },
                                isLoading = false,
                                isRefreshing = false,
                                avatarDataUrls =
                                    if (connection != it.connectionOwner) {
                                        AvatarUrlCache.get(connection, roster?.install_id)
                                    } else if (roster != null && roster.install_id != it.iconInstallId) {
                                        AvatarUrlCache.get(connection, roster.install_id)
                                    } else {
                                        it.avatarDataUrls
                                    },
                                avatarResolved =
                                    if (connection != it.connectionOwner) {
                                        AvatarUrlCache.resolved(connection, roster?.install_id)
                                    } else if (roster != null && roster.install_id != it.iconInstallId) {
                                        AvatarUrlCache.resolved(connection, roster.install_id)
                                    } else {
                                        it.avatarResolved
                                    },
                                profiles = visibleProfiles,
                                activeProfileName = owner?.activeProfileId ?: it.activeProfileName,
                                hiddenProfiles = AuthManager.getHiddenProfiles().toSet(),
                                errorMessage = null,
                                iconRosterReady = roster != null,
                                iconRefreshError = null,
                            )
                        }
                        visibleProfiles
                    }
                if (loaded != null) {
                    launch {
                        loadAvatarUrls(loaded, owner)
                        AvatarUrlCache.persist(loaded)
                    }
                    if (gateway != null && _uiState.value.iconRosterReady && !ProfileLock.isLocked) {
                        seedMissingIcons(gateway, loaded)
                    }
                }
                val hostedResult = hostedDeferred.await()
                if (AuthManager.currentDataScope() == owner) {
                    _uiState.update {
                        it.copy(
                            hostedCapabilities = hostedResult.capabilities ?: it.hostedCapabilities,
                            hostedRooms = hostedResult.rooms ?: it.hostedRooms,
                            hostedRoomsLoading = false,
                            hostedRoomsError = hostedResult.error,
                        )
                    }
                }
            }
    }

    private suspend fun seedMissingIcons(
        gateway: BotIconGateway,
        profiles: List<ProfileInfo>,
    ) {
        BotIconRoster.lock.withLock {
            if (nextSeed(profiles, pendingCreate?.name) == null) return@withLock
            var current = gateway.roster()?.profiles ?: return@withLock
            while (AuthManager.currentDataScope() == gateway.owner && !ProfileLock.isLocked) {
                val (bot, icon) = nextSeed(current, pendingCreate?.name) ?: break
                val saved = gateway.write(bot, icon)
                if (AuthManager.currentDataScope() != gateway.owner) break
                if (saved == null) {
                    _uiState.update { it.copy(iconRefreshError = R.string.bots_icon_refresh_failed) }
                    break
                }
                current = current.map { if (it.name == saved.name) saved else it }
                _uiState.update { it.copy(profiles = current) }
            }
        }
    }

    private fun preserveIconMetadata(
        profiles: List<ProfileInfo>,
        connection: DataScope?,
    ): List<ProfileInfo> {
        val previous =
            _uiState.value
                .takeIf { it.connectionOwner == connection }
                ?.profiles
                .orEmpty()
        // A non-authoritative response cannot release a claim or attach it to a possibly reused name.
        return if (previous.any { it.storedIcon != null }) previous else profiles
    }

    private suspend fun loadAvatarUrls(
        profiles: List<ProfileInfo>,
        owner: DataScope?,
    ) = coroutineScope {
        val fetchLimit = Semaphore(4)
        val gateway = owner?.let(::BotIconGateway)
        for (profile in profiles) {
            launch {
                val url =
                    fetchLimit.withPermit {
                        if (AuthManager.currentDataScope() != owner) return@launch
                        fetchAvatarUrl(gateway, profile)
                    }
                _uiState.update { state ->
                    if (AuthManager.currentDataScope() != owner || state.profiles.none { it.name == profile.name }) {
                        state
                    } else {
                        val urls =
                            if (url === AVATAR_FETCH_FAILED) {
                                state.avatarDataUrls
                            } else if (url == null) {
                                state.avatarDataUrls - profile.name
                            } else {
                                state.avatarDataUrls + (profile.name to url)
                            }
                        val done = state.avatarResolved + profile.name
                        AvatarUrlCache.put(state.connectionOwner, state.iconInstallId, urls, done)
                        state.copy(avatarDataUrls = urls, avatarResolved = done)
                    }
                }
            }
        }
    }

    private suspend fun fetchAvatarUrl(
        gateway: BotIconGateway?,
        profile: ProfileInfo,
    ): String? {
        val fallback =
            profile
                .botMeta()
                ?.avatar
                ?.image_url
                ?.takeIf { it.isNotBlank() }
        if (gateway == null || profile.has_avatar != true) return fallback
        return try {
            val result =
                gateway.call(
                    RpcMethods.PROFILES_GET_ASSET,
                    ProfilesGetAssetParams(name = profile.name, asset = "avatar"),
                )
            val data = result.data?.takeIf { result.found && it.isNotBlank() } ?: return fallback
            if (data.startsWith("data:")) data else "data:${result.mime ?: "image/png"};base64,$data"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A failed lookup must not erase a photo we already have; the caller keeps it.
            AVATAR_FETCH_FAILED
        }
    }

    private data class HostedRoomsFetchResult(
        val capabilities: HostedCapabilities? = null,
        val rooms: List<HostedRoom>? = null,
        val error: String? = null,
    )

    private fun currentHostedProfile(): String =
        AuthManager.currentDataScope()?.activeProfileId
            ?: _uiState.value.activeProfileName
            ?: "default"

    private suspend fun fetchHostedRoomsState(): HostedRoomsFetchResult =
        try {
            val profile = currentHostedProfile()
            val caps = hostedRoomsSource.capabilities(profile)
            if (!caps.supported) {
                HostedRoomsFetchResult(capabilities = caps, rooms = emptyList(), error = null)
            } else {
                val collected = mutableListOf<HostedRoom>()
                var offset = 0
                var pages = 0
                while (pages < 20) {
                    val page = hostedRoomsSource.list(profile = profile, offset = offset)
                    collected += page.rooms
                    val next = page.nextOffset
                    if (next == null || next <= offset) break
                    offset = next
                    pages++
                }
                HostedRoomsFetchResult(
                    capabilities = caps,
                    rooms = collected.filter { it.disbandedAt == null },
                    error = null,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HostedRoomsFetchResult(error = e.message)
        }

    fun refreshHostedRooms() {
        _uiState.update { it.copy(hostedRoomsLoading = true, hostedRoomsError = null) }
        viewModelScope.launch(ioDispatcher) {
            val hostedResult = fetchHostedRoomsState()
            _uiState.update {
                it.copy(
                    hostedCapabilities = hostedResult.capabilities ?: it.hostedCapabilities,
                    hostedRooms = hostedResult.rooms ?: it.hostedRooms,
                    hostedRoomsLoading = false,
                    hostedRoomsError = hostedResult.error,
                )
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSelectedTab(tab: BotsTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleShowHidden() {
        _uiState.update { it.copy(showHidden = !it.showHidden) }
    }

    suspend fun selectBot(bot: ProfileInfo): DataScope? {
        val owner = _uiState.value.connectionOwner ?: return null
        if (AuthManager.currentDataScope()?.connectionOwner() != owner || !ProfileLock.allowsActiveProfile(bot.name)) {
            return null
        }
        val result = ProfileSwitchCoordinator.switchProfile(bot.name, expectedConnection = owner)
        return AuthManager.currentDataScope()?.takeIf {
            result is NetworkResult.Success && it.connectionOwner() == owner && it.activeProfileId == bot.name
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    override fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun loadPetAvatarOptions() {
        if (_petPickerState.value.isLoading) return
        _petPickerState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val res =
                    try {
                        rpcCaller.call(RpcMethods.PET_GALLERY, PetGalleryParams(localOnly = false))
                    } catch (_: Exception) {
                        rpcCaller.call(RpcMethods.PET_GALLERY, PetGalleryParams(localOnly = true))
                    }
                val ranked =
                    res.pets.sortedWith(
                        compareBy<PetGalleryEntry> {
                            when {
                                it.installed -> 0
                                it.curated == true -> 1
                                else -> 2
                            }
                        }.thenBy { it.displayName.lowercase() },
                    )
                _petPickerState.update { it.copy(isLoading = false, pets = ranked, error = null) }
            } catch (e: Exception) {
                _petPickerState.update {
                    it.copy(
                        isLoading = false,
                        error = e.message?.takeIf { msg -> msg.isNotBlank() } ?: PET_LOAD_FAILED_MESSAGE,
                    )
                }
            }
        }
    }

    fun loadPetAvatarThumb(
        slug: String,
        url: String?,
    ) {
        if (slug.isBlank()) return
        if (_petPickerState.value.thumbs.containsKey(slug)) return
        synchronized(inflightThumbs) {
            if (!inflightThumbs.add(slug)) return
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val res =
                    rpcCaller.call(
                        RpcMethods.PET_THUMB,
                        PetThumbParams(slug = slug, url = url?.takeIf { it.isNotBlank() }),
                    )
                val uri = res.dataUri?.takeIf { res.ok && it.isNotBlank() }
                if (uri != null) {
                    _petPickerState.update { state ->
                        state.copy(thumbs = state.thumbs + (slug to uri))
                    }
                }
            } catch (_: Exception) {
                // Never cache a failure so scrolling back or tapping retries.
            } finally {
                synchronized(inflightThumbs) {
                    inflightThumbs.remove(slug)
                }
            }
        }
    }

    fun pickPetAvatar(
        slug: String,
        url: String?,
        onPicked: (String) -> Unit,
    ) {
        val cached = _petPickerState.value.thumbs[slug]
        if (!cached.isNullOrBlank()) {
            onPicked(cached)
            return
        }
        _petPickerState.update { it.copy(pickingSlug = slug, error = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val res =
                    rpcCaller.call(
                        RpcMethods.PET_THUMB,
                        PetThumbParams(slug = slug, url = url?.takeIf { it.isNotBlank() }),
                    )
                val uri = res.dataUri?.takeIf { res.ok && it.isNotBlank() }
                if (uri != null) {
                    _petPickerState.update { state ->
                        state.copy(
                            pickingSlug = null,
                            thumbs = state.thumbs + (slug to uri),
                            error = null,
                        )
                    }
                    onPicked(uri)
                } else {
                    _petPickerState.update { it.copy(pickingSlug = null, error = PET_LOAD_FAILED_MESSAGE) }
                    _uiState.update { it.copy(toastMessage = PET_LOAD_FAILED_MESSAGE) }
                }
            } catch (_: Exception) {
                _petPickerState.update { it.copy(pickingSlug = null, error = PET_LOAD_FAILED_MESSAGE) }
                _uiState.update { it.copy(toastMessage = PET_LOAD_FAILED_MESSAGE) }
            }
        }
    }

    fun dismissCreateBot() {
        pendingCreate = null
        _uiState.update { it.copy(createdBotName = null, createError = null, createIconError = null) }
    }

    fun createBot(
        name: String,
        title: String,
        description: String,
        shape: String,
        color: String,
        imageUrl: String?,
        selection: BotIcon?,
        onSuccess: () -> Unit,
    ) {
        if (_uiState.value.creatingBot) return
        if (ProfileLock.isLocked) {
            failCreateIcon(R.string.profile_lock_card_body)
            return
        }
        val owner = AuthManager.currentDataScope()
        val initialState = _uiState.value
        val expectedInstall = initialState.iconInstallId
        _uiState.update { it.copy(creatingBot = true, createError = null, createIconError = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val success =
                    BotIconRoster.lock.withLock {
                        if (AuthManager.currentDataScope() != owner ||
                            owner?.connectionOwner() != initialState.connectionOwner ||
                            expectedInstall != _uiState.value.iconInstallId
                        ) {
                            return@withLock failCreateIcon(R.string.bots_icon_roster_unavailable)
                        }
                        val gateway = owner?.let(::BotIconGateway)
                        val roster = gateway?.roster()
                        if (expectedInstall != null && roster != null && roster.install_id != expectedInstall) {
                            return@withLock failCreateIcon(R.string.bots_icon_roster_unavailable)
                        }
                        val pending = pendingCreate
                        val createdName = pending?.name ?: name.lowercase()
                        if (pending != null &&
                            (
                                pending.owner != owner?.connectionOwner() ||
                                    (pending.installId != null && pending.installId != roster?.install_id)
                            )
                        ) {
                            return@withLock failCreateIcon(R.string.bots_icon_roster_unavailable)
                        }
                        if (selection != null && roster == null) {
                            return@withLock failCreateIcon(R.string.bots_icon_roster_unavailable)
                        }
                        val occupiedBy = iconOwners(roster?.profiles.orEmpty())[selection]?.name
                        if (occupiedBy != null && (pending == null || occupiedBy != createdName)) {
                            return@withLock failCreateIcon(R.string.bots_icon_taken)
                        }

                        if (pending == null) {
                            val api = ApiClient.hermesApi
                            if (AuthManager.currentDataScope() != owner) {
                                return@withLock failCreateIcon(R.string.bots_icon_roster_unavailable)
                            }
                            val request =
                                CreateProfileRequest(
                                    name = name,
                                    description = description.ifBlank { null },
                                    clone_from_default = false,
                                )
                            val result = safeApiCall { api.createProfile(request, owner) }
                            if (result is NetworkResult.Failure) {
                                _uiState.update { it.copy(createError = result.error.message) }
                                return@withLock false
                            }
                            if (AuthManager.currentDataScope()?.connectionOwner() != owner?.connectionOwner()) {
                                return@withLock failCreateIcon(R.string.bots_icon_roster_unavailable)
                            }
                            pendingCreate = PendingCreate(owner?.connectionOwner(), roster?.install_id, createdName)
                            _uiState.update { it.copy(createdBotName = createdName) }
                        }
                        val draft = pendingCreate ?: return@withLock failCreateIcon(R.string.bots_icon_create_retry)
                        if (!draft.metadataSynced) {
                            if (gateway == null) return@withLock failCreateIcon(R.string.bots_icon_create_retry)
                            val cleanImage = imageUrl?.takeIf { it.isNotBlank() }
                            val botMeta =
                                BotRosterMeta(
                                    title = title.ifBlank { null },
                                    description = description.ifBlank { null },
                                    avatar =
                                        BotAvatarMeta(
                                            shape = shape,
                                            color = color,
                                            image_url = cleanImage?.takeUnless { it.startsWith("data:") },
                                        ),
                                )
                            try {
                                wsClientConfigureBot(
                                    createdName,
                                    botMeta,
                                    soul = composeBotSoul(createdName, title, description),
                                    gateway = gateway,
                                    hasAvatarAsset = cleanImage?.startsWith("data:") == true,
                                )
                                syncAvatarAsset(
                                    createdName,
                                    cleanImage,
                                    hadPreviousImage = false,
                                    gateway = gateway,
                                )
                                if (AuthManager.currentDataScope() != owner) {
                                    return@withLock failCreateIcon(R.string.bots_icon_roster_unavailable)
                                }
                                pendingCreate = draft.copy(metadataSynced = true)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                return@withLock failCreateIcon(R.string.bots_icon_create_retry)
                            }
                        }
                        val current = if (pending == null) gateway?.roster() else roster
                        val profiles =
                            current?.profiles ?: return@withLock failCreateIcon(R.string.bots_icon_create_retry)
                        val target =
                            profiles.singleOrNull { it.name == createdName }
                                ?: return@withLock failCreateIcon(R.string.bots_icon_create_retry)
                        val owners = iconOwners(profiles)
                        val ownIcon = owners.entries.firstOrNull { it.value.name == target.name }?.key
                        val icon = selection ?: ownIcon ?: BotIcon.entries.firstOrNull { it !in owners }
                        if (icon != null && icon != ownIcon) {
                            if (icon in owners) return@withLock failCreateIcon(R.string.bots_icon_taken)
                            if (gateway?.write(target, icon) == null) {
                                return@withLock failCreateIcon(R.string.bots_icon_create_retry)
                            }
                        }
                        dismissCreateBot()
                        true
                    }
                loadBots()
                if (success) {
                    owner?.let { BotIconRoster.changed(it.connectionOwner()) }
                    withContext(Dispatchers.Main.immediate) { onSuccess() }
                }
            } finally {
                _uiState.update { it.copy(creatingBot = false) }
            }
        }
    }

    private fun failCreateIcon(
        @StringRes message: Int,
    ): Boolean {
        _uiState.update { it.copy(createIconError = message) }
        return false
    }

    fun clearEditIconError() {
        _uiState.update { it.copy(editIconError = null) }
    }

    fun changeBotIcon(
        original: ProfileInfo,
        icon: BotIcon,
        onSuccess: () -> Unit,
    ) {
        if (_uiState.value.savingIcon) return
        val owner = AuthManager.currentDataScope()
        val initialState = _uiState.value
        val expectedInstall = initialState.iconInstallId
        _uiState.update { it.copy(savingIcon = true, editIconError = null) }
        viewModelScope.launch(ioDispatcher) {
            try {
                val error =
                    BotIconRoster.lock.withLock {
                        if (AuthManager.currentDataScope() != owner ||
                            owner?.connectionOwner() != initialState.connectionOwner
                        ) {
                            return@withLock R.string.bots_icon_roster_unavailable
                        }
                        val gateway = owner?.let(::BotIconGateway)
                        val roster = gateway?.roster()
                        if (roster == null || roster.install_id != expectedInstall) {
                            return@withLock R.string.bots_icon_roster_unavailable
                        }
                        val target =
                            findIconEditTarget(original, roster.profiles)
                                ?: return@withLock R.string.bots_icon_stale
                        val occupiedBy = iconOwners(roster.profiles)[icon]?.name
                        when {
                            occupiedBy == target.name -> null
                            occupiedBy != null -> R.string.bots_icon_taken
                            gateway.write(target, icon) == null -> R.string.bots_icon_save_failed
                            else -> null
                        }
                    }
                _uiState.update { it.copy(editIconError = error) }
                loadBots()
                if (error == null) {
                    owner?.let { BotIconRoster.changed(it.connectionOwner()) }
                    withContext(Dispatchers.Main.immediate) { onSuccess() }
                }
            } finally {
                _uiState.update { it.copy(savingIcon = false) }
            }
        }
    }

    fun updateBotMeta(
        name: String,
        title: String,
        description: String,
        shape: String,
        color: String,
        imageUrl: String? = null,
        removeAvatar: Boolean = false,
        onSuccess: () -> Unit,
    ) {
        if (saveMetaJob?.isActive == true || ProfileLock.isLocked) return
        val owner = AuthManager.currentDataScope()
        if (owner == null && rpcCaller === HermesRpcCaller) return
        val gateway = owner?.let(::BotIconGateway)
        saveMetaJob =
            viewModelScope.launch(ioDispatcher) {
                if (AuthManager.currentDataScope() != owner) return@launch
                val bot = _uiState.value.profiles.find { it.name == name }
                val existingMeta = bot?.botMeta() ?: BotRosterMeta()
                val hadPreviousImage = bot?.has_avatar == true || !existingMeta.avatar?.image_url.isNullOrBlank()
                val cleanImage = imageUrl?.takeIf { it.isNotBlank() }
                // Saving without a fresh upload keeps the stored photo (gateway asset
                // and any ui_meta image); only an explicit "back to shape" removes it.
                val existingImageUrl = existingMeta.avatar?.image_url?.takeIf { it.isNotBlank() }
                // A new inline photo goes only to the asset store, not to capped ui_meta.
                val effectiveImage =
                    if (cleanImage != null) {
                        cleanImage.takeUnless { it.startsWith("data:") }
                    } else {
                        existingImageUrl?.takeIf { !removeAvatar }
                    }
                val updatedMeta =
                    existingMeta.copy(
                        title = title.ifBlank { null },
                        description = description.ifBlank { null },
                        avatar =
                            BotAvatarMeta(
                                shape = shape,
                                color = color,
                                image_url = effectiveImage,
                            ),
                    )
                try {
                    wsClientConfigureBot(
                        name,
                        updatedMeta,
                        gateway = gateway,
                        hasAvatarAsset =
                            cleanImage?.startsWith("data:") == true || (!removeAvatar && bot?.has_avatar == true),
                    )
                    syncAvatarAsset(
                        name = name,
                        imageUrl = cleanImage,
                        hadPreviousImage = hadPreviousImage && removeAvatar,
                        gateway = gateway,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Previously swallowed outright: onSuccess() ran unconditionally below, closing
                    // the sheet and refreshing from the server as if the save had worked even though
                    // nothing was persisted (visible as an avatar upload/pet-pick that "does nothing").
                    _uiState.update {
                        it.copy(toastMessage = "Failed to update bot: ${e.message ?: e.javaClass.simpleName}")
                    }
                    return@launch
                }
                withContext(Dispatchers.Main.immediate) {
                    if (AuthManager.currentDataScope() == owner) {
                        loadBots()
                        onSuccess()
                    }
                }
            }
    }

    /** Loads the global model catalog for the per-bot model picker (spec point 10). */
    fun loadModelOptions() {
        if (_uiState.value.modelProviders.isNotEmpty() || _uiState.value.isLoadingModelOptions) return
        _uiState.update { it.copy(isLoadingModelOptions = true) }
        viewModelScope.launch(ioDispatcher) {
            val result = safeApiRead { ApiClient.hermesApi.getModelOptions() }
            when (result) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingModelOptions = false,
                            modelProviders = result.data.providers,
                            modelPickerPinned = AuthManager.getPinnedModels(),
                        )
                    }
                }

                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoadingModelOptions = false,
                            toastMessage = "Failed to load models: ${result.error.message}",
                        )
                    }
                }
            }
        }
    }

    fun togglePinModel(
        providerSlug: String,
        modelName: String,
    ) {
        val target = PinnedModel(providerSlug, modelName)
        val current = AuthManager.getPinnedModels().toMutableList()
        if (target in current) current.remove(target) else current.add(target)
        AuthManager.savePinnedModels(current)
        _uiState.update { it.copy(modelPickerPinned = current) }
    }

    /** Persists the bot's default model (name/memory/history untouched, spec point 10). */
    fun updateBotModel(
        name: String,
        provider: String,
        model: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch(ioDispatcher) {
            val result =
                safeApiCall {
                    ApiClient.hermesApi.updateProfileModel(name, UpdateProfileModelRequest(provider, model))
                }
            if (result is NetworkResult.Success) {
                loadBots()
                onSuccess()
            } else {
                val err = (result as? NetworkResult.Failure)?.error?.message ?: "Failed to update model"
                _uiState.update { it.copy(toastMessage = err) }
            }
        }
    }

    fun deleteBot(
        name: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch(ioDispatcher) {
            val owner = AuthManager.currentDataScope()
            val api = ApiClient.hermesApi
            val result =
                BotIconRoster.lock.withLock {
                    if (AuthManager.currentDataScope() != owner) return@launch
                    safeApiCall { api.deleteProfile(name, owner) }
                }
            if (result is NetworkResult.Success) {
                loadBots()
                owner?.let { BotIconRoster.changed(it.connectionOwner()) }
                onSuccess()
            } else {
                val err =
                    (result as? NetworkResult.Failure)?.error?.message
                        ?: "Failed to delete bot"
                _uiState.update { it.copy(errorMessage = err) }
            }
        }
    }

    fun createGroupChat(
        groupName: String,
        botNames: List<String>,
        onSuccess: (createdHostedRoomId: String?) -> Unit,
    ) {
        viewModelScope.launch(ioDispatcher) {
            val trimmedName = groupName.trim()
            if (trimmedName.isBlank()) return@launch
            val currentProfiles = _uiState.value.profiles
            val profile = currentHostedProfile()
            val caps =
                _uiState.value.hostedCapabilities
                    ?: try {
                        hostedRoomsSource.capabilities(profile).also { probed ->
                            _uiState.update { it.copy(hostedCapabilities = probed) }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }

            if (caps?.supported == true && caps.createSupported) {
                try {
                    // The gateway roster check requires member_id, profile and handle for every row;
                    // build them the same way the member editor does.
                    val members =
                        botNames.map { botName ->
                            val bot = currentProfiles.find { it.name == botName } ?: ProfileInfo(botName)
                            canonicalLocalHostedMember(bot)
                                .copy(displayName = bot.effectiveTitle.takeIf { it.isNotBlank() })
                                .toInput()
                        }
                    val receipt =
                        hostedRoomsSource.create(
                            profile = profile,
                            roomId = hostedRoomIdFactory(),
                            name = trimmedName,
                            members = members,
                        )
                    val created = receipt.room
                    _uiState.update { state ->
                        val updated =
                            listOf(created) + state.hostedRooms.filterNot { it.roomId == created.roomId }
                        state.copy(hostedRooms = updated, hostedRoomsError = null)
                    }
                    refreshHostedRooms()
                    withContext(Dispatchers.Main) {
                        onSuccess(created.roomId)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg = e.message ?: "Failed to create hosted room"
                    _uiState.update { it.copy(errorMessage = msg, toastMessage = msg) }
                }
                return@launch
            }

            // Legacy fallback for pre-1.0 gateways without groups.create
            // 1. Update bot metadata on each member bot
            for (name in botNames) {
                val bot = currentProfiles.find { it.name == name } ?: continue
                val existingGroups = bot.botMeta()?.allGroups.orEmpty()
                if (!existingGroups.any { it.equals(trimmedName, ignoreCase = true) }) {
                    val updatedMeta =
                        (bot.botMeta() ?: BotRosterMeta()).copy(
                            groups = existingGroups + trimmedName,
                            group = existingGroups.firstOrNull() ?: trimmedName,
                        )
                    try {
                        wsClientConfigureBot(name, updatedMeta)
                    } catch (_: Exception) {
                    }
                }
            }

            // 2. Also register room in hermes-bots-groups sync snapshot on default profile
            try {
                val defaultProfile =
                    currentProfiles.find { it.is_default == true || it.name == "default" }
                        ?: currentProfiles.firstOrNull()
                if (defaultProfile != null) {
                    val existingSnapshot =
                        defaultProfile.groupChatSyncSnapshot()
                            ?: GroupChatSyncSnapshot(version = 3, rooms = emptyMap())
                    val roomKey = "name:$trimmedName"
                    val newRoom =
                        GroupChatRoomMeta(
                            name = trimmedName,
                            members = botNames.map { JsonPrimitive(it) },
                            updatedAt = System.currentTimeMillis(),
                            createdAt = System.currentTimeMillis(),
                        )
                    val updatedRooms = existingSnapshot.rooms.orEmpty() + (roomKey to newRoom)
                    val updatedDeleted =
                        existingSnapshot.deleted.orEmpty().filterKeys {
                            !it.equals(roomKey, ignoreCase = true) && !it.equals(trimmedName, ignoreCase = true)
                        }
                    val newSnapshot =
                        existingSnapshot.copy(
                            version = 3,
                            updatedAt = System.currentTimeMillis(),
                            rooms = updatedRooms,
                            deleted = updatedDeleted,
                        )
                    HermesWsClient.call(
                        RpcMethods.PROFILES_CONFIGURE,
                        ProfilesConfigureParams(
                            name = defaultProfile.name,
                            uiMeta = mapOf("hermes-bots-groups" to newSnapshot.toMap()).toJsonObject(),
                        ),
                    )
                }
            } catch (_: Exception) {
            }

            loadBots()
            withContext(Dispatchers.Main) {
                onSuccess(null)
            }
        }
    }

    fun disbandHostedRoom(
        roomId: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch(ioDispatcher) {
            try {
                hostedRoomsSource.disband(
                    profile = currentHostedProfile(),
                    roomId = roomId,
                    cancelId = hostedRoomIdFactory(),
                )
                _uiState.update { state ->
                    state.copy(
                        hostedRooms = state.hostedRooms.filterNot { it.roomId == roomId },
                        hostedRoomsError = null,
                    )
                }
                refreshHostedRooms()
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "Failed to disband hosted room"
                _uiState.update { it.copy(errorMessage = msg, toastMessage = msg) }
            }
        }
    }

    fun disbandGroupChat(
        groupName: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch(ioDispatcher) {
            val currentProfiles = _uiState.value.profiles
            // 1. Remove from all member bots' metadata
            for (bot in currentProfiles) {
                val existingGroups = bot.botMeta()?.allGroups.orEmpty()
                if (existingGroups.any { it.equals(groupName, ignoreCase = true) }) {
                    val filtered = existingGroups.filterNot { it.equals(groupName, ignoreCase = true) }
                    val updatedMeta =
                        (bot.botMeta() ?: BotRosterMeta()).copy(
                            groups = filtered,
                            group = filtered.firstOrNull(),
                        )
                    try {
                        wsClientConfigureBot(bot.name, updatedMeta)
                    } catch (_: Exception) {
                    }
                }
            }

            // 2. Remove room from hermes-bots-groups snapshot and register tombstone in deleted map
            try {
                val defaultProfile =
                    currentProfiles.find { it.is_default == true || it.name == "default" }
                        ?: currentProfiles.firstOrNull()
                if (defaultProfile != null) {
                    val existingSnapshot = defaultProfile.groupChatSyncSnapshot()
                    if (existingSnapshot != null) {
                        val updatedRooms =
                            existingSnapshot.rooms.orEmpty().filterKeys { key ->
                                val room = existingSnapshot.rooms?.get(key)
                                !key.equals(groupName, ignoreCase = true) &&
                                    !key.equals("name:$groupName", ignoreCase = true) &&
                                    !key.equals("id:$groupName", ignoreCase = true) &&
                                    !(room?.name.equals(groupName, ignoreCase = true))
                            }
                        val deletedMap =
                            existingSnapshot.deleted.orEmpty() + ("name:$groupName" to System.currentTimeMillis())
                        val newSnapshot =
                            existingSnapshot.copy(
                                version = 3,
                                updatedAt = System.currentTimeMillis(),
                                rooms = updatedRooms,
                                deleted = deletedMap,
                            )
                        HermesWsClient.call(
                            RpcMethods.PROFILES_CONFIGURE,
                            ProfilesConfigureParams(
                                name = defaultProfile.name,
                                uiMeta = mapOf("hermes-bots-groups" to newSnapshot.toMap()).toJsonObject(),
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
            }

            loadBots()
            onSuccess()
        }
    }

    private fun composeBotSoul(
        name: String,
        title: String,
        description: String,
    ): String {
        val displayName = title.ifBlank { name }
        val lines = mutableListOf<String>()
        lines.add("# $displayName")
        lines.add("")
        if (title.isNotBlank()) lines.add("**Role:** $title")
        if (description.isNotBlank()) lines.add("**Mission:** $description")
        lines.add("")
        lines.add("You are $displayName, a persistent named agent (profile `$name`) on this machine.")
        lines.add("You keep your own memory, skills, and conversation history across sessions.")
        return lines.joinToString("\n")
    }

    private suspend fun wsClientConfigureBot(
        name: String,
        meta: BotRosterMeta,
        soul: String? = null,
        gateway: BotIconGateway? = null,
        hasAvatarAsset: Boolean = false,
    ) {
        val metaMap =
            buildMap<String, Any> {
                meta.title?.let { put("title", it) }
                meta.description?.let { put("description", it) }
                meta.avatar?.let { av ->
                    val hasImage = hasAvatarAsset || !av.image_url.isNullOrBlank()
                    put(
                        "avatar",
                        buildMap<String, Any> {
                            av.shape?.let { put("shape", it) }
                            av.color?.let { put("color", it) }
                            av.icon?.let { put("icon", it) }
                            av.image_url?.takeIf { it.isNotBlank() }?.let { put("image_url", it) }
                        },
                    )
                    put("imageKind", if (hasImage) "photo" else "shape")
                }
                if (!meta.groups.isNullOrEmpty()) {
                    put("groups", meta.groups)
                }
            }

        val params =
            ProfilesConfigureParams(
                name = name,
                uiMeta = mapOf("hermes-bots" to metaMap).toJsonObject(),
                soul = soul,
            )
        if (gateway != null) {
            gateway.call(RpcMethods.PROFILES_CONFIGURE, params)
        } else {
            rpcCaller.call(RpcMethods.PROFILES_CONFIGURE, params)
        }
    }

    /** Fetches one bot's gateway-stored avatar (#2040); null when absent, oversized, or the call fails. */
    private suspend fun fetchServerAvatar(name: String): String? {
        val result =
            rpcCaller.call(
                RpcMethods.PROFILES_GET_ASSET,
                ProfilesGetAssetParams(name = name, asset = "avatar"),
            )
        return ProfileAvatarAssets.dataUrlOrNull(result.found, result.mime, result.size, result.data)
    }

    private suspend fun syncAvatarAsset(
        name: String,
        imageUrl: String?,
        hadPreviousImage: Boolean,
        gateway: BotIconGateway? = null,
    ) {
        val params =
            when {
                imageUrl != null && imageUrl.startsWith("data:") -> {
                    ProfilesSetAssetParams(name = name, asset = "avatar", data = imageUrl)
                }

                hadPreviousImage -> {
                    ProfilesSetAssetParams(name = name, asset = "avatar", clear = true)
                }

                else -> {
                    return
                }
            }
        if (gateway != null) {
            gateway.call(RpcMethods.PROFILES_SET_ASSET, params)
        } else {
            rpcCaller.call(RpcMethods.PROFILES_SET_ASSET, params)
        }
        // Keep the shared avatar cache (#2040) in step with what the gateway now stores.
        if (params.clear == true) {
            ProfileAvatarAssets.cacheRemove(name)
        } else {
            params.data?.let { ProfileAvatarAssets.cachePut(name, it) }
        }
    }

    private fun Map<String, Any?>.toJsonObject(): JsonObject = toJsonElement() as JsonObject

    companion object {
        const val PET_LOAD_FAILED_MESSAGE = "Could not load pet"
    }
}
