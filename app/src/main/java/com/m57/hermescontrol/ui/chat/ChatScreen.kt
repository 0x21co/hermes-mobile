package com.m57.hermescontrol.ui.chat

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.BotSettingsKey
import com.m57.hermescontrol.BuildConfig
import com.m57.hermescontrol.ExternalActivityLifecycleGuard
import com.m57.hermescontrol.HistoryScreen
import com.m57.hermescontrol.LogsScreen
import com.m57.hermescontrol.NavigationController
import com.m57.hermescontrol.PendingChatNavigation
import com.m57.hermescontrol.PetScreen
import com.m57.hermescontrol.R
import com.m57.hermescontrol.SettingsConnection
import com.m57.hermescontrol.SettingsScreen
import com.m57.hermescontrol.applock.AlertDialog
import com.m57.hermescontrol.applock.DropdownMenu
import com.m57.hermescontrol.data.local.AgentDisplayName
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.model.Attachment
import com.m57.hermescontrol.data.model.AttachmentSource
import com.m57.hermescontrol.data.model.reasoningSupport
import com.m57.hermescontrol.data.session.ActiveSessionHolder
import com.m57.hermescontrol.data.session.SessionAttentionStore
import com.m57.hermescontrol.data.session.SessionReadMarker
import com.m57.hermescontrol.data.session.sessionAttentionScopeKey
import com.m57.hermescontrol.data.voice.gemini.GeminiLiveCallManager
import com.m57.hermescontrol.data.ws.ConnectionStatus
import com.m57.hermescontrol.data.ws.HermesWsClient
import com.m57.hermescontrol.data.ws.contract.RpcMethods
import com.m57.hermescontrol.data.ws.contract.SessionExportParams
import com.m57.hermescontrol.launchExternalActivityWithLease
import com.m57.hermescontrol.profilelock.ProfileLock
import com.m57.hermescontrol.share.ShareInbox
import com.m57.hermescontrol.theme.HomeBotTheme
import com.m57.hermescontrol.theme.HomeChatCanvas
import com.m57.hermescontrol.theme.LocalChatFontScale
import com.m57.hermescontrol.theme.LocalHermesStatusColors
import com.m57.hermescontrol.theme.chatFontScaleForIndex
import com.m57.hermescontrol.theme.chatFontScaleIndex
import com.m57.hermescontrol.theme.parseHexColor
import com.m57.hermescontrol.ui.bots.BotsViewModel
import com.m57.hermescontrol.ui.bots.connectionOwner
import com.m57.hermescontrol.ui.chat.artifacts.ArtifactModel
import com.m57.hermescontrol.ui.chat.artifacts.ArtifactPreviewDialog
import com.m57.hermescontrol.ui.chat.components.ChatAdvancedSettingsMenuContent
import com.m57.hermescontrol.ui.chat.components.ChatAppUpdateSection
import com.m57.hermescontrol.ui.chat.components.ChatConnectionBanner
import com.m57.hermescontrol.ui.chat.components.ChatFooterRow
import com.m57.hermescontrol.ui.chat.components.ChatHistoryWindowBanner
import com.m57.hermescontrol.ui.chat.components.ChatInputBar
import com.m57.hermescontrol.ui.chat.components.ChatLifecycleEffects
import com.m57.hermescontrol.ui.chat.components.ChatLoadingOverlay
import com.m57.hermescontrol.ui.chat.components.ChatOverflowMenuContent
import com.m57.hermescontrol.ui.chat.components.ChatResumeErrorOverlay
import com.m57.hermescontrol.ui.chat.components.ChatScrollToBottomFab
import com.m57.hermescontrol.ui.chat.components.ChatSessionActions
import com.m57.hermescontrol.ui.chat.components.ChatTimelineSheet
import com.m57.hermescontrol.ui.chat.components.ConnectionQuickSwitcherSheet
import com.m57.hermescontrol.ui.chat.components.ConnectionSetupSheet
import com.m57.hermescontrol.ui.chat.components.ContextDetailSheet
import com.m57.hermescontrol.ui.chat.components.ContextUsageChip
import com.m57.hermescontrol.ui.chat.components.McpQuickToggleSheet
import com.m57.hermescontrol.ui.chat.components.MediaViewerDialog
import com.m57.hermescontrol.ui.chat.components.PendingSendRecovery
import com.m57.hermescontrol.ui.chat.components.ProjectBadge
import com.m57.hermescontrol.ui.chat.components.ProjectPickerChip
import com.m57.hermescontrol.ui.chat.components.ProjectPickerSheet
import com.m57.hermescontrol.ui.chat.components.ProviderUsageChip
import com.m57.hermescontrol.ui.chat.components.ReactionHeartsOverlay
import com.m57.hermescontrol.ui.chat.components.ReloginDialog
import com.m57.hermescontrol.ui.chat.components.ReplyErrorCard
import com.m57.hermescontrol.ui.chat.components.SearchBarRow
import com.m57.hermescontrol.ui.chat.components.SessionIntegrationsSheet
import com.m57.hermescontrol.ui.chat.components.SideQuestionSheet
import com.m57.hermescontrol.ui.chat.components.SpeechRequest
import com.m57.hermescontrol.ui.chat.components.SpeechText
import com.m57.hermescontrol.ui.chat.components.SubagentInspectionSheet
import com.m57.hermescontrol.ui.chat.components.TaskProgressChip
import com.m57.hermescontrol.ui.chat.components.VoiceCallPill
import com.m57.hermescontrol.ui.chat.components.activeConnectionProfile
import com.m57.hermescontrol.ui.chat.components.appendSharedComposerDraft
import com.m57.hermescontrol.ui.chat.components.appendSpeechComposerDraft
import com.m57.hermescontrol.ui.chat.components.connectionDisplayName
import com.m57.hermescontrol.ui.chat.components.dictationTargetKey
import com.m57.hermescontrol.ui.chat.components.pinchToChatFontScale
import com.m57.hermescontrol.ui.chat.components.rememberChatImagePaste
import com.m57.hermescontrol.ui.chat.components.rememberChatMediaLaunchers
import com.m57.hermescontrol.ui.chat.components.rememberChatScrollController
import com.m57.hermescontrol.ui.chat.components.rememberChatSpeech
import com.m57.hermescontrol.ui.chat.components.rememberChatTimelineListState
import com.m57.hermescontrol.ui.chat.components.rememberPersistentComposerDraft
import com.m57.hermescontrol.ui.chat.components.rememberVoiceCallStarter
import com.m57.hermescontrol.ui.chat.components.replaceComposerDraft
import com.m57.hermescontrol.ui.chat.components.restoreRejectedComposerDraft
import com.m57.hermescontrol.ui.chat.components.shouldShowProgressChip
import com.m57.hermescontrol.ui.chat.components.tailContentKey
import com.m57.hermescontrol.ui.chat.fullbleed.FullBleedChatList
import com.m57.hermescontrol.ui.chat.fullbleed.TranscriptActions
import com.m57.hermescontrol.ui.common.ActionProgressDialog
import com.m57.hermescontrol.ui.common.AutoScrollingTitleText
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.CredentialWarningBanner
import com.m57.hermescontrol.ui.common.FloatingCircleButton
import com.m57.hermescontrol.ui.common.HermesScaffold
import com.m57.hermescontrol.ui.common.HermesUpdateConfirmationDialog
import com.m57.hermescontrol.ui.common.NavIcon
import com.m57.hermescontrol.ui.common.ReadableContentMaxWidth
import com.m57.hermescontrol.ui.common.rememberHapticClick
import com.m57.hermescontrol.ui.common.resolvedBotAvatar
import com.m57.hermescontrol.ui.model.components.ModelPickerDialog
import com.m57.hermescontrol.ui.pet.ChatPetCompanion
import com.m57.hermescontrol.ui.pet.PetBubble
import com.m57.hermescontrol.ui.pet.PetViewModel
import com.m57.hermescontrol.ui.settings.SettingsViewModel
import com.m57.hermescontrol.util.ConnectorUrlValidator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.m57.hermescontrol.ui.common.ExpressiveButton as Button
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

private const val SESSION_SYNC_INTERVAL_MS = 30_000L

/** Desktop-parity cadence for `process.list` polling (issue #1503). */
private const val BACKGROUND_PROCESS_POLL_MS = 5_000L

internal fun acceptedSaveDestination(
    resultCode: Int,
    destination: Uri?,
): Uri? = destination.takeIf { resultCode == Activity.RESULT_OK }

internal fun canStartAttachmentSave(
    pendingSavePath: String?,
    savingAttachmentPath: String?,
): Boolean = pendingSavePath == null && savingAttachmentPath == null

/**
 * Chat screen — the primary conversation surface of Hermes Control.
 *
 * This file is a thin compositor that delegates all UI rendering to focused
 * composable components under `ui/chat/components/`. See issue #621 for the
 * rationale behind the split and the full file→content mapping.
 *
 * The original 2,267-line god file was split into 11 single-purpose files;
 * this entry point handles only state hoisting, scaffold wiring, and the
 * remembered launchers that need to be activity-scoped.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    modifier: Modifier = Modifier,
    onOpenDrawer: (() -> Unit)? = null,
    sessionId: String? = null,
    viewModel: ChatViewModel = viewModel(),
    onOpenPetSettings: (() -> Unit)? = null,
    onOpenPetCreate: ((initialPrompt: String) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profileLocked =
        ProfileLock.state
            .collectAsStateWithLifecycle()
            .value.locked
    val streamingState by viewModel.streamingState.collectAsStateWithLifecycle()
    val timelineState by viewModel.timelineState.collectAsStateWithLifecycle()
    val transcriptState by viewModel.transcriptState.collectAsStateWithLifecycle()
    val credentialWarning by HermesWsClient.credentialWarning.collectAsStateWithLifecycle()
    val connectorsViewModel: ChatConnectorsViewModel = viewModel()
    val connectorsState by connectorsViewModel.uiState.collectAsStateWithLifecycle()
    val actionProgressState by viewModel.serverUpdate.progress.state
        .collectAsStateWithLifecycle()
    val updateConfirmation by viewModel.serverUpdate.confirmation.collectAsStateWithLifecycle()
    val connectionOperationState by viewModel.connectionOperationState.collectAsStateWithLifecycle()
    val settingsViewModel: SettingsViewModel = viewModel()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    ChatKeepScreenAwakeEffect(enabled = settingsState.keepScreenAwake)
    androidx.lifecycle.compose.LifecycleResumeEffect(settingsViewModel) {
        settingsViewModel.refreshKeepScreenAwake()
        onPauseOrDispose { }
    }
    // Issue #1642: the open session is "seen". Clear its Done/Failed mark and suppress new ones while it is
    // on screen; leaving Chat or backgrounding the app lets later completions mark it again.
    androidx.lifecycle.compose.LifecycleResumeEffect(state.currentSessionId) {
        SessionAttentionStore.setViewing(
            sessionAttentionScopeKey(AuthManager.currentDataScope()),
            state.currentSessionId,
        )
        // Shared read watermark: mark read now and again on leaving, so every device clears the Done badge.
        val markReadOnLeave = SessionReadMarker.shared.chatOpened(state.currentSessionId)
        onPauseOrDispose {
            SessionAttentionStore.setViewing(null, null)
            markReadOnLeave()
        }
    }
    // Snapshot-backed search state — read directly so only the scopes that
    // read its fields recompose on search changes (bar, matched bubbles).
    val searchState = viewModel.searchState
    val localeTag = LocalConfiguration.current.locales.toLanguageTags()
    LaunchedEffect(localeTag) { viewModel.onLocaleObserved(localeTag) }
    val displayedMessages = transcriptState.messages
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                        connectorsViewModel.browserPaused()
                        viewModel.connectionBrowserPaused()
                        connectorsViewModel.onPause()
                    }

                    Lifecycle.Event.ON_RESUME -> {
                        viewModel.refreshSettings()
                        connectorsViewModel.onResume()
                        val legacyBrowserReturned = connectorsViewModel.browserReturned()
                        val operationId = viewModel.connectionBrowserReturned()
                        if (legacyBrowserReturned || operationId != null) {
                            ExternalActivityLifecycleGuard.externalActivityReturned()
                        }
                        operationId?.let(viewModel::wakeConnectionOperation)
                    }

                    else -> {}
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val activity =
                generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                    .filterIsInstance<Activity>()
                    .firstOrNull()
            val isChangingConfigs = activity?.isChangingConfigurations == true
            if (!isChangingConfigs) {
                val legacyOutstanding = connectorsViewModel.abandonBrowser()
                val connectionOutstanding = viewModel.abandonConnectionBrowser()
                if (legacyOutstanding || connectionOutstanding) {
                    ExternalActivityLifecycleGuard.externalActivityReturned()
                }
                connectorsViewModel.onPause()
                connectorsViewModel.hide()
            }
        }
    }

    val browserEvent = connectorsState.browserLaunchEvent
    val speechController = rememberChatSpeech()
    val speakingMessageId by speechController.speakingId.collectAsStateWithLifecycle()
    val preparingSpeechId by speechController.preparingId.collectAsStateWithLifecycle()
    val dataScope by AuthManager.dataScopeFlow.collectAsStateWithLifecycle()
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val petViewModel: PetViewModel = viewModel(factory = remember(context) { PetViewModel.factory(context) })
    val petInfo by petViewModel.petInfo.collectAsStateWithLifecycle()
    val petPendingScale by petViewModel.pendingScale.collectAsStateWithLifecycle()
    val petShowOnDevice by petViewModel.showOnDevice.collectAsStateWithLifecycle()
    val petShowBubble by petViewModel.showBubble.collectAsStateWithLifecycle()
    val petRoamEnabled by petViewModel.roamEnabled.collectAsStateWithLifecycle()
    val petState by viewModel.petState.collectAsStateWithLifecycle()
    val petUnread by viewModel.petUnread.collectAsStateWithLifecycle()

    LaunchedEffect(dataScope) {
        petViewModel.onScopeChanged(dataScope)
    }

    DisposableEffect(lifecycleOwner, petViewModel, viewModel) {
        val petLifecycleObserver =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        petViewModel.setChatVisible(true)
                        viewModel.setPetChatVisible(true)
                    }

                    Lifecycle.Event.ON_PAUSE -> {
                        petViewModel.setChatVisible(false)
                        viewModel.setPetChatVisible(false)
                    }

                    else -> {}
                }
            }
        lifecycleOwner.lifecycle.addObserver(petLifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(petLifecycleObserver)
            petViewModel.setChatVisible(false)
            viewModel.setPetChatVisible(false)
        }
    }
    val activeSessionId by ActiveSessionHolder.activeSessionId.collectAsStateWithLifecycle()
    val listState = rememberChatTimelineListState()
    val scrollScope = rememberCoroutineScope()
    val scrollController = rememberChatScrollController(listState, scrollScope)
    var showContextSheet by remember { mutableStateOf(false) }
    var pendingSavePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSaveName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSaveMimeType by rememberSaveable { mutableStateOf<String?>(null) }
    val saveAttachmentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            try {
                ExternalActivityLifecycleGuard.externalActivityReturned()
                val path = pendingSavePath
                val destination = acceptedSaveDestination(result.resultCode, result.data?.data)
                if (destination != null && path != null) {
                    viewModel.saveAttachment(
                        Attachment(
                            uri = "gateway:$path",
                            name = pendingSaveName ?: "download",
                            mimeType = pendingSaveMimeType ?: "application/octet-stream",
                            size = 0,
                            source = AttachmentSource.GATEWAY,
                        ),
                        destination,
                    )
                }
            } finally {
                pendingSavePath = null
                pendingSaveName = null
                pendingSaveMimeType = null
            }
        }

    // Periodic session sync while connected.
    LaunchedEffect(lifecycleOwner, state.currentSessionId, state.connectionStatus) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (state.currentSessionId != null && state.connectionStatus == ConnectionStatus.CONNECTED) {
                viewModel.syncCurrentSession()
                viewModel.fetchContextUsage()
            }
            while (state.currentSessionId != null && state.connectionStatus == ConnectionStatus.CONNECTED) {
                delay(SESSION_SYNC_INTERVAL_MS)
                viewModel.syncCurrentSession()
                viewModel.fetchContextUsage()
            }
        }
    }

    // /resume · /history (issue #864): open the session history tab so the
    // user picks a past session — client-side, no gateway round-trip.
    LaunchedEffect(state.openHistoryRequested) {
        if (state.openHistoryRequested) {
            NavigationController.navigateTo(HistoryScreen)
            viewModel.consumeOpenHistoryRequest()
        }
    }

    // /pet (issue #2005): open Pet settings.
    LaunchedEffect(state.openPetSettingsRequested) {
        if (state.openPetSettingsRequested) {
            if (onOpenPetSettings != null) {
                onOpenPetSettings()
            } else {
                NavigationController.navigateTo(PetScreen)
            }
            viewModel.consumeOpenPetSettingsRequest()
        }
    }

    // /hatch [prompt] (issue #2005): open Pet creation screen with prefilled prompt.
    LaunchedEffect(state.openPetCreatePrompt) {
        val prompt = state.openPetCreatePrompt
        if (prompt != null) {
            if (onOpenPetCreate != null) {
                onOpenPetCreate(prompt)
            } else {
                NavigationController.navigateToPetCreate(prompt)
            }
            viewModel.consumeOpenPetCreateRequest()
        }
    }

    // FullBleedChatList preserves the live lazy row key and pixel offset on prepend.
    // Never restore a message index captured before an asynchronous fetch: it is not
    // a lazy row index and the reader may have moved in the meantime.

    // Continuous bottom-follow tracking from LazyListState (issue #682).
    LaunchedEffect(Unit) {
        scrollController.observeUserScrollPosition()
    }

    // Drive follow + unseen tracking from a stable tail-content key covering
    // messages, streaming, thinking, subagent cards, and clarify prompts
    // (issue #682). Replaces the old item-count heuristic that ignored the
    // streaming tail.
    val displayedMessagesSize = displayedMessages.size
    val displayedMessagesLastMessage = displayedMessages.lastOrNull()
    val displayedMessagesLastId = displayedMessagesLastMessage?.id
    // Completed ephemeral terminal/code output drops out of the rendered transcript
    // (FullBleedTurns.isCompletedEphemeralTerminal) without the message count or the
    // last id changing, so the tool status of the last raw message is its own key —
    // otherwise follow/unseen tracking can go stale exactly when that row disappears.
    val displayedMessagesLastToolStatus = displayedMessagesLastMessage?.toolStatus
    LaunchedEffect(
        timelineState.isHistorical,
        displayedMessagesSize,
        displayedMessagesLastId,
        displayedMessagesLastToolStatus,
        streamingState.streamingMessage,
        streamingState.isThinking,
        state.subagentIndicators,
        state.todos,
        state.clarifyRequest,
    ) {
        if (timelineState.isHistorical) {
            scrollController.pauseFollowing()
            return@LaunchedEffect
        }
        scrollController.onTailChanged(
            tailKey =
                tailContentKey(
                    messages = displayedMessages,
                    streamingMessage = streamingState.streamingMessage,
                    isThinking = streamingState.isThinking,
                    subagentIndicators = state.subagentIndicators,
                    clarifyRequest = state.clarifyRequest,
                ),
            messageCount = displayedMessagesSize,
        )
    }
    LaunchedEffect(timelineState.historyAnchorRowId) {
        if (timelineState.isHistorical && displayedMessages.isNotEmpty()) {
            scrollController.jumpToHistoryStart()
        }
    }
    val showScrollToBottom by remember(timelineState.isHistorical, displayedMessagesSize) {
        derivedStateOf {
            !timelineState.isHistorical && scrollController.showFab(displayedMessages.isNotEmpty())
        }
    }
    val composerDraft =
        rememberPersistentComposerDraft(
            scope = state.composerScope,
            generation = state.composerGeneration,
            // Unsaved gateway sessions disappear on restart; retain the new-chat slot until a send.
            sessionId = state.composerDraftSessionId,
            onFailure = viewModel::reportComposerDraftFailure,
        )
    val inputState = composerDraft.input

    LaunchedEffect(inputState, state.pendingPrefillText) {
        val prefill = state.pendingPrefillText
        if (prefill != null) {
            inputState.replaceComposerDraft(prefill)
            viewModel.consumePendingPrefill()
        }
    }
    // #1601: stage shared-in content once the session is usable, so a cold-start restore or
    // a reconnect cannot reset the new chat out from under it. Nothing is ever auto-sent.
    val shareDestination = ShareInbox.destination
    val chatNavigationPending =
        NavigationController.pendingChatNavigation != null || NavigationController.pendingNewChatNavigation != null
    // A new-chat draft also accepts shared content. The first message creates the session.
    val shareTargetReady = state.isSessionReady || state.isDraftSession
    LaunchedEffect(
        shareDestination,
        state.composerScope,
        shareTargetReady,
        state.connectionStatus,
        chatNavigationPending,
    ) {
        if (shareDestination != null &&
            !chatNavigationPending &&
            shareDestination == state.composerScope &&
            shareDestination == AuthManager.currentDataScope() &&
            ProfileLock.allowsConnection(shareDestination.connectionProfileId) &&
            ProfileLock.allowsActiveProfile(shareDestination.activeProfileId) &&
            shareTargetReady &&
            state.connectionStatus == ConnectionStatus.CONNECTED
        ) {
            ShareInbox.takeFor(shareDestination)?.let(viewModel::stageSharedContent)
        }
    }
    LaunchedEffect(inputState, state.pendingSharedText, composerDraft.isRestoreComplete) {
        if (!composerDraft.isRestoreComplete || state.composerScope != AuthManager.currentDataScope()) {
            return@LaunchedEffect
        }
        state.pendingSharedText?.let { shared ->
            inputState.appendSharedComposerDraft(shared)
            viewModel.consumePendingSharedText()
        }
    }
    LaunchedEffect(inputState, state.composerTextToRestore) {
        state.composerTextToRestore?.let { text ->
            inputState.restoreRejectedComposerDraft(text)
            viewModel.consumeComposerTextRestore()
        }
    }
    val reloginState by viewModel.reloginState.collectAsStateWithLifecycle()
    var showSubagentInspectionSheet by rememberSaveable { mutableStateOf(false) }
    var showConnectionSwitcher by rememberSaveable { mutableStateOf(false) }
    var showMcpToggle by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showSubagentInspectionSheet) {
        if (showSubagentInspectionSheet) {
            viewModel.hydrateSubagents()
        }
    }
    LaunchedEffect(showMcpToggle) {
        if (showMcpToggle) {
            viewModel.openMcpToggle()
        }
    }
    // Issue #1503: the gateway has no push event for background process start/exit,
    // so poll process.list (desktop uses 5s) while the chat is on screen.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refreshBackgroundProcesses()
                delay(BACKGROUND_PROCESS_POLL_MS)
            }
        }
    }
    var viewingImage by rememberSaveable { mutableStateOf<ImageViewerModel?>(null) }
    var viewingArtifact by remember { mutableStateOf<ArtifactModel?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val voiceCall by GeminiLiveCallManager.state.collectAsStateWithLifecycle()
    val startVoiceCall =
        rememberVoiceCallStarter(viewModel) { message ->
            scrollScope.launch { snackbarHostState.showSnackbar(message) }
        }
    val imagePaste =
        rememberChatImagePaste(viewModel) { message ->
            scrollScope.launch { snackbarHostState.showSnackbar(message) }
        }

    fun submitComposer() {
        if (!imagePaste.isReceiving && viewModel.sendMessage(inputState.text.toString())) {
            composerDraft.accepted()
            scrollController.jumpToBottom(animated = true)
        }
    }

    val launchExternalActivity: (() -> Unit) -> Unit = { launch ->
        launchExternalActivityWithLease(context, launch)
    }

    val invalidResponseError = stringResource(R.string.session_integrations_err_invalid_response)
    val browserLaunchError = stringResource(R.string.session_integrations_err_browser_launch)

    LaunchedEffect(browserEvent) {
        if (browserEvent != null) {
            val eventId = browserEvent.eventId
            val taken = connectorsViewModel.takeBrowserEvent(eventId)
            if (taken != null) {
                if (!ConnectorUrlValidator.isValidHttpsUrl(taken.url)) {
                    connectorsViewModel.launchError(invalidResponseError)
                    return@LaunchedEffect
                }
                try {
                    val intent =
                        Intent(Intent.ACTION_VIEW, Uri.parse(taken.url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    launchExternalActivity {
                        connectorsViewModel.browserLaunched()
                        context.startActivity(intent)
                    }
                } catch (_: ActivityNotFoundException) {
                    connectorsViewModel.browserLaunchFailed()
                    connectorsViewModel.launchError(browserLaunchError)
                } catch (_: SecurityException) {
                    connectorsViewModel.browserLaunchFailed()
                    connectorsViewModel.launchError(browserLaunchError)
                } catch (_: Exception) {
                    connectorsViewModel.browserLaunchFailed()
                    connectorsViewModel.launchError(browserLaunchError)
                }
            }
        }
    }

    val dictationTarget = state.dictationTargetKey()
    val mediaLaunchers =
        rememberChatMediaLaunchers(
            dictationTarget = dictationTarget,
            onDictation = { target, text ->
                val latest = viewModel.uiState.value
                if (latest.dictationTargetKey() == target && latest.composerScope == AuthManager.currentDataScope()) {
                    val autoSend =
                        composerDraft.isRestored &&
                            latest.pendingAttachments.isEmpty() &&
                            !viewModel.timelineState.value.isHistorical &&
                            AuthManager.isAutoSendDictationEnabled()
                    if (inputState.appendSpeechComposerDraft(text, autoSend)) submitComposer()
                }
            },
            onAddAttachment = { uri, name, mimeType, size ->
                viewModel.addAttachment(uri, name, mimeType, size)
            },
            onAddAttachments = { attachments ->
                viewModel.addAttachments(attachments)
            },
            onVoiceNoteRecorded = { file ->
                viewModel.sendVoiceNote(file)
            },
            onShowMessage = { msg ->
                scrollScope.launch {
                    snackbarHostState.showSnackbar(msg)
                }
            },
            launchExternalActivity = launchExternalActivity,
            isTranscribingVoiceNote = state.isTranscribingVoiceNote,
            context = context,
        )

    val isChatContentReadable =
        !reloginState.visible &&
            updateConfirmation == null &&
            !actionProgressState.visible &&
            !state.showModelPicker &&
            state.modelSwitchConfirmMessage == null &&
            state.sudoPrompt == null &&
            state.secretPrompt == null &&
            !showContextSheet &&
            !showSubagentInspectionSheet &&
            !showConnectionSwitcher &&
            !showMcpToggle &&
            state.btwState == null &&
            viewingImage == null &&
            !connectorsState.isVisible &&
            !timelineState.isOpen &&
            connectionOperationState.operation == null

    var attentionJump by remember(dataScope) { mutableStateOf<PendingChatNavigation?>(null) }
    val approvalUnavailable = stringResource(R.string.cron_inbox_attention_approval_unavailable)
    LaunchedEffect(attentionJump) {
        val request = attentionJump ?: return@LaunchedEffect
        delay(15_000)
        attentionJump = null
        if (request.attention?.approvalId != null &&
            request.scope == AuthManager.currentDataScope() &&
            request.sessionId == viewModel.uiState.value.currentSessionId
        ) {
            scrollScope.launch { snackbarHostState.showSnackbar(approvalUnavailable) }
        }
    }
    val attentionKey =
        attentionJump
            ?.takeIf {
                it.scope == dataScope && it.sessionId == state.currentSessionId && state.isSessionReady &&
                    !timelineState.isHistorical
            }?.attention
            ?.let { target ->
                when {
                    target.approvalId != null -> {
                        displayedMessages
                            .lastOrNull {
                                it.approvalInfo?.requestId == target.approvalId
                            }?.let { "sys-${it.id}" }
                    }

                    state.clarifyRequest != null -> {
                        "clarify_bubble"
                    }

                    else -> {
                        displayedMessages.lastOrNull { it.approvalInfo != null }?.let { "sys-${it.id}" }
                    }
                }
            }

    // Lifecycle effects, permissions, session switching, auto-scroll, errors
    ChatLifecycleEffects(
        sessionId = sessionId,
        connectionStatus = state.connectionStatus,
        currentSessionId = state.currentSessionId,
        messages = state.messages,
        errorMessage = state.errorMessage,
        backgroundCompleteMessage = state.backgroundCompleteMessage,
        openError = state.openError,
        clarifyRequest = state.clarifyRequest,
        sudoPrompt = state.sudoPrompt,
        secretPrompt = state.secretPrompt,
        listState = listState,
        scrollController = scrollController,
        snackbarHostState = snackbarHostState,
        viewModel = viewModel,
        isOverlayActive = !isChatContentReadable,
        hasUnsentWork =
            inputState.text.isNotEmpty() || state.pendingAttachments.isNotEmpty() ||
                state.pendingSends.isNotEmpty() || state.pendingPrefillText != null ||
                state.pendingSharedText != null || state.composerTextToRestore != null || shareDestination != null,
        deferTileNavigation =
            state.isLoading || mediaLaunchers.isListening || state.isTranscribingVoiceNote,
        onClearDraft = { inputState.replaceComposerDraft("") },
        onOpenAttention = { attentionJump = it },
    )

    val savedSessionId =
        state.currentSessionId?.takeIf {
            dataScope != null && state.isConnected && !state.isDraftSession && state.hasConversation
        }
    var showTitleActions by remember(dataScope, savedSessionId) { mutableStateOf(false) }
    val canCloseSession = !state.isMainTurnBusy && !state.isAgentTyping && !state.isSending

    val botsViewModel: BotsViewModel = viewModel { BotsViewModel() }
    val botsState by botsViewModel.uiState.collectAsStateWithLifecycle()
    val selectedBot by AuthManager.activeProfileId.collectAsStateWithLifecycle()
    val profileName = selectedBot ?: botsState.activeProfileName
    val ownerMatches = dataScope?.connectionOwner() == botsState.connectionOwner
    val headerBot =
        if (ownerMatches) {
            botsState.profiles.firstOrNull {
                if (profileName == null) it.is_default == true else it.name == profileName
            }
        } else {
            null
        }
    val agentName by AgentDisplayName.current.collectAsStateWithLifecycle()
    val haptic = rememberHapticClick()
    // Shared by the bot name in the header and the overflow menu, so both open the same Bot Settings.
    val openBotSettings: (() -> Unit)? =
        dataScope?.takeUnless { profileLocked }?.let { scope ->
            {
                if (AuthManager.currentDataScope() == scope) {
                    NavigationController.navigateTo(BotSettingsKey(scope.inMemoryKey()))
                }
            }
        }
    HomeBotTheme(
        canvas = HomeChatCanvas,
        userBubbleColor =
            parseHexColor(headerBot?.displayAvatarMeta?.color, Color.Unspecified).takeIf { it.isSpecified },
    ) {
        HermesScaffold(
            showConnectionBanner = false,
            modifier = modifier,
            // Floating controls over the chat: content scrolls beneath them.
            floatingTopBar = true,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // #1747: an untitled chat shows the active profile's agent name.
                    // The header shows the bot icon and name only, never the chat title or summary.
                    if (headerBot != null && headerBot.name !in botsState.avatarResolved) {
                        // Photo lookup pending: leave the spot empty so no stock icon shows during the transition.
                        Spacer(modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                    } else if (headerBot != null) {
                        BotAvatar(
                            name = headerBot.effectiveTitle,
                            avatar = headerBot.resolvedBotAvatar(botsState.avatarDataUrls)?.copy(shape = "circle"),
                            mobileIcon = botsState.iconFor(headerBot.name),
                            size = 40.dp,
                            showPresence = false,
                            animateImage = false,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        val botName = headerBot?.effectiveTitle ?: agentName
                        Column {
                            AutoScrollingTitleText(
                                text = botName,
                                modifier = Modifier.testTag("chat_bot_settings"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                onClick =
                                    openBotSettings?.let { open ->
                                        {
                                            haptic()
                                            open()
                                        }
                                    },
                                onLongClickLabel = stringResource(R.string.chat_session_actions_open),
                                onLongClick = if (savedSessionId == null) null else ({ showTitleActions = true }),
                            )
                        }
                        ChatSessionActions(
                            owner = dataScope,
                            sessionId = savedSessionId,
                            expanded = showTitleActions,
                            onDismiss = { showTitleActions = false },
                            canCloseSession = canCloseSession,
                            snackbar = snackbarHostState,
                            onRenamed = viewModel::onChatTitleRenamed,
                            onArchived = viewModel::onChatArchived,
                        )
                    }
                    // The model picker lives in the composer toolbar, between the
                    // attach (+) and voice-call buttons (issue #589).
                    // Connection status dot — red when offline, hidden when connected
                    if (!state.isConnected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier =
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(LocalHermesStatusColors.current.error),
                        )
                    }
                    // Terminal backend chip (issue #860) — ssh/docker/... next to the
                    // title; hidden when local (default) or absent.
                    val terminalBackend = state.terminalBackend
                    if (!terminalBackend.isNullOrBlank() && terminalBackend != "local") {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(max = 48.dp),
                        ) {
                            Text(
                                text = terminalBackend,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            navigationIcon =
                NavIcon.Back {
                    val pending = NavigationController.chatReturnScreen
                    if (pending != null) {
                        NavigationController.consumeChatReturnScreen()
                        NavigationController.navigateTo(pending)
                    } else {
                        NavigationController.navigateTo(com.m57.hermescontrol.BotHomeScreen)
                    }
                },
            snackbarHost = {
                SnackbarHost(snackbarHostState, modifier = Modifier.imePadding()) { data ->
                    val statusColors = LocalHermesStatusColors.current
                    val isSuccess = data.visuals is SuccessSnackbarVisuals || data.visuals.message.startsWith("Saved ")
                    Snackbar(
                        snackbarData = data,
                        containerColor =
                            if (isSuccess) statusColors.success else MaterialTheme.colorScheme.errorContainer,
                        contentColor =
                            if (isSuccess) statusColors.onSuccess else MaterialTheme.colorScheme.onErrorContainer,
                        actionColor =
                            if (isSuccess) statusColors.onSuccess else MaterialTheme.colorScheme.onErrorContainer,
                        dismissActionContentColor =
                            if (isSuccess) statusColors.onSuccess else MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            },
            actions = {
                FloatingCircleButton(
                    imageVector = Icons.Filled.Add,
                    label = stringResource(R.string.content_desc_new_chat),
                    onClick = {
                        haptic()
                        viewModel.createNewSession()
                    },
                )
                // Session actions overflow menu (issue #1091, #1886)
                var showSessionMenu by remember(dataScope) { mutableStateOf(false) }
                var showAdvancedSettings by remember(dataScope) { mutableStateOf(false) }
                val sessionMenuScroll = key(showAdvancedSettings) { rememberScrollState() }
                Box {
                    FloatingCircleButton(
                        imageVector = Icons.Filled.MoreHoriz,
                        label = stringResource(R.string.content_desc_session_options),
                        onClick = {
                            settingsViewModel.refreshConnectionProfiles()
                            settingsViewModel.refreshKeepScreenAwake()
                            settingsViewModel.refreshKeepConnectedInBackground()
                            showAdvancedSettings = false
                            showSessionMenu = true
                        },
                        modifier = Modifier.testTag("chat_session_menu_button"),
                    )
                    DropdownMenu(
                        expanded = showSessionMenu,
                        onDismissRequest = {
                            if (showAdvancedSettings) showAdvancedSettings = false else showSessionMenu = false
                        },
                        scrollState = sessionMenuScroll,
                        offset = DpOffset(0.dp, 12.dp),
                    ) {
                        if (!showAdvancedSettings) {
                            ChatOverflowMenuContent(
                                onOpenBotSettings =
                                    openBotSettings?.let { open ->
                                        {
                                            showSessionMenu = false
                                            open()
                                        }
                                    },
                                onOpenAdvancedSettings = { showAdvancedSettings = true },
                            )
                            return@DropdownMenu
                        }

                        val exportShareTitle = stringResource(R.string.chat_export_share_chooser)
                        val exportFailedMessage = stringResource(R.string.chat_export_failed)

                        val activeConnection =
                            activeConnectionProfile(settingsState.profiles, settingsState.selectedProfileId)
                        ChatAdvancedSettingsMenuContent(
                            profileLocked = profileLocked,
                            activeConnectionName = connectionDisplayName(activeConnection, settingsState.baseUrl),
                            onOpenConnectionSwitcher = {
                                showSessionMenu = false
                                showConnectionSwitcher = true
                            },
                            hasCurrentSession = state.currentSessionId != null,
                            isSearchActive = searchState.isActive,
                            isHistoricalTimeline = timelineState.isHistorical,
                            canManageSession = savedSessionId != null,
                            keepScreenAwake = settingsState.keepScreenAwake,
                            keepConnectedInBackground = settingsState.keepConnectedInBackground,
                            onBack = { showAdvancedSettings = false },
                            onOpenMcpToggle = {
                                showSessionMenu = false
                                showMcpToggle = true
                            },
                            onOpenTimeline = {
                                showSessionMenu = false
                                viewModel.openTimeline()
                            },
                            onToggleSearch = {
                                showSessionMenu = false
                                viewModel.toggleSearch()
                            },
                            onOpenIntegrations = {
                                showSessionMenu = false
                                connectorsViewModel.show()
                            },
                            onExportChat = {
                                showSessionMenu = false
                                val sessionId = state.currentSessionId
                                if (sessionId != null) {
                                    scrollScope.launch {
                                        try {
                                            val result =
                                                HermesWsClient.call(
                                                    RpcMethods.SESSION_EXPORT,
                                                    SessionExportParams(
                                                        sessionId = sessionId,
                                                        format = "md",
                                                        redact = true,
                                                    ),
                                                )
                                            val text = result.content ?: result.file ?: "Chat export completed"
                                            val sendIntent =
                                                Intent().apply {
                                                    action = Intent.ACTION_SEND
                                                    putExtra(Intent.EXTRA_TEXT, text)
                                                    type = "text/plain"
                                                }
                                            launchExternalActivity {
                                                context.startActivity(
                                                    Intent.createChooser(sendIntent, exportShareTitle),
                                                )
                                            }
                                        } catch (e: Exception) {
                                            val msg = e.message ?: "Unknown error"
                                            Toast
                                                .makeText(
                                                    context,
                                                    String.format(exportFailedMessage, msg),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                        }
                                    }
                                }
                            },
                            onManageSession = {
                                showSessionMenu = false
                                showTitleActions = true
                            },
                            onKeepScreenAwakeChange = settingsViewModel::onKeepScreenAwakeChange,
                            onKeepConnectedInBackgroundChange = settingsViewModel::onKeepConnectedInBackgroundChange,
                        )
                    }
                }
            },
        ) { scaffoldPadding ->
            @Composable
            fun ChatComposerBar() {
                ChatInputBar(
                    inputState = inputState,
                    receiveContentListener = imagePaste,
                    isReceivingContent = imagePaste.isReceiving,
                    onSend = ::submitComposer,
                    onMicTap = mediaLaunchers.onMicTap,
                    onMicHoldStart = mediaLaunchers.onMicHoldStart,
                    onMicHoldEnd = mediaLaunchers.onMicHoldEnd,
                    onMicHoldCancel = mediaLaunchers.onMicHoldCancel,
                    onMicLock = mediaLaunchers.onMicLock,
                    isListening = mediaLaunchers.isListening || state.isTranscribingVoiceNote,
                    isRecordingVoice = mediaLaunchers.isRecordingVoice,
                    isVoiceNoteLocked = mediaLaunchers.isVoiceNoteLocked,
                    amplitudeProvider = mediaLaunchers.amplitudeProvider,
                    onStopGeneration = { viewModel.interruptSession() },
                    isAgentTyping = state.isAgentTyping,
                    canInterrupt = state.canInterrupt,
                    isConnected = state.isConnected,
                    isSessionReady = (state.isSessionReady || state.isDraftSession) && !timelineState.isHistorical,
                    sessionPreparationFailed = state.resumeError != null,
                    commandCatalog = state.commandCatalog,
                    slashUsageCounts = state.slashUsageCounts,
                    pendingAttachments = state.pendingAttachments,
                    onCameraTap = mediaLaunchers.onCameraTap,
                    onImageTap = mediaLaunchers.onImageTap,
                    onFileTap = mediaLaunchers.onFileTap,
                    onRemoveAttachment = viewModel::removeAttachment,
                    onSendOriginalChange = viewModel::setAttachmentSendOriginal,
                    onPreviewAttachment = { attachment ->
                        if (attachment.isImage) {
                            viewingImage =
                                ImageViewerModel(
                                    model = attachment.uri,
                                    name = attachment.name,
                                    mimeType = attachment.mimeType,
                                )
                        }
                    },
                    currentSessionModel = state.currentSessionModel,
                    showModelProvider = state.showModelProvider,
                    reasoningLevel = state.reasoningLevel,
                    reasoningWireLevel = state.reasoningWireLevel,
                    pendingReasoningLevel = state.pendingReasoningLevel,
                    onModelTap = { viewModel.openModelPicker() },
                    onReasoningTap = { level -> viewModel.setReasoningLevel(level) },
                    canDisableReasoning = state.currentModelCapabilities?.can_disable_reasoning,
                    supportsReasoning = state.currentModelCapabilities?.reasoningSupport,
                    reasoningEfforts = state.currentModelCapabilities?.reasoning_efforts,
                    fastMode = state.fastMode,
                    fastSupported = state.currentModelCapabilities?.fast == true,
                    isFastModeChanging = state.isFastModeChanging,
                    onToggleFastMode = { viewModel.toggleFastMode() },
                    homeBar = true,
                    onVoiceCallTap = startVoiceCall,
                    voiceCallActive = voiceCall.active,
                    askLabel = stringResource(R.string.home_ask_bot, agentName),
                )
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .imePadding()
                        .wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = ReadableContentMaxWidth),
            ) {
                // Banners float under the top bar so the transcript can scroll beneath both.
                val topBanners: @Composable ColumnScope.() -> Unit = {
                    ChatConnectionBanner(
                        connectionStatus = state.connectionStatus,
                        onReconnect = viewModel::reconnect,
                        onReloginClick = viewModel.relogin::open,
                    )

                    // Issue #942: compact glanceable progress strip while work is active.
                    // Bound to the same hydrated todos / subagentIndicators state.
                    // Auto-hides when all todos complete/cancel and no subagent is running.
                    val workActive =
                        shouldShowProgressChip(state.todos, state.subagentIndicators, state.backgroundProcesses)
                    TaskProgressChip(
                        visible = workActive,
                        todos = state.todos,
                        indicators = state.subagentIndicators,
                        processes = state.backgroundProcesses,
                        onClick = {
                            showSubagentInspectionSheet = true
                            scrollController.resumeFollowing()
                        },
                    )

                    credentialWarning?.let { warning ->
                        CredentialWarningBanner(
                            warning = warning,
                            onFix =
                                {
                                    NavigationController.navigateTo(com.m57.hermescontrol.ProvidersScreen)
                                }.takeUnless { profileLocked },
                            onDismiss = { HermesWsClient.clearCredentialWarning() },
                        )
                    }

                    // Issue #890: launch update check — non-blocking banner when a
                    // newer release exists. Tapping "Update" opens the in-place dialog.
                    ChatAppUpdateSection()

                    AnimatedVisibility(
                        visible = searchState.isActive,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 2.dp,
                            border =
                                BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                                ),
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                SearchBarRow(
                                    searchQuery = searchState.query,
                                    onQueryChange = { viewModel.setSearchQuery(it) },
                                    searchMatchCount = searchState.matchTotal,
                                    searchMatchCapped = searchState.matchCapped,
                                    currentMatchIndex = searchState.currentIndex,
                                    onNavigateUp = { viewModel.navigateSearchMatch(-1) },
                                    onNavigateDown = { viewModel.navigateSearchMatch(1) },
                                    onClose = { viewModel.clearSearch() },
                                )
                            }
                        }
                    }

                    if (timelineState.isHistorical) {
                        ChatHistoryWindowBanner(
                            hasOlder = timelineState.historyHasOlder,
                            hasNewer = timelineState.historyHasNewer,
                            onReturnToLatest = {
                                viewModel.returnToLatestMessages()
                                scrollController.jumpToBottom()
                            },
                        )
                    }
                }
                val floatingTop = scaffoldPadding.calculateTopPadding()
                val density = LocalDensity.current
                var topBannersHeight by remember { mutableStateOf(0.dp) }

                // Pinch-to-zoom uses larger steps. Render the saved scale directly
                // so finer values set by the slider carry through to the transcript.
                val pinchZoomEnabled by AuthManager.chatPinchZoomEnabledFlow.collectAsStateWithLifecycle()
                val savedChatFontScale = LocalChatFontScale.current
                val savedChatFontIndex = chatFontScaleIndex(savedChatFontScale)
                var pinchChatFontIndex by remember { mutableStateOf<Int?>(null) }
                val chatFontIndex = pinchChatFontIndex ?: savedChatFontIndex
                // pointerInput captures its first composition; read the live index
                // and callback through updated state so a second pinch continues
                // from the current size instead of snapping back.
                val currentChatFontIndex = rememberUpdatedState(chatFontIndex)
                val onChatFontIndexChange =
                    rememberUpdatedState<(Int) -> Unit>({ index ->
                        pinchChatFontIndex = index
                        AuthManager.setChatFontScale(chatFontScaleForIndex(index))
                    })
                // Release the pinch override only once the persisted scale arrives
                // through LocalChatFontScale (a recomposition later); clearing it
                // immediately would flash the old size for a frame.
                LaunchedEffect(savedChatFontScale, pinchChatFontIndex) {
                    val pinched = pinchChatFontIndex
                    if (pinched != null && chatFontScaleForIndex(pinched) == savedChatFontScale) {
                        pinchChatFontIndex = null
                    }
                }
                val chatFontScale = pinchChatFontIndex?.let(::chatFontScaleForIndex) ?: savedChatFontScale
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pinchToChatFontScale(
                                enabled = pinchZoomEnabled,
                                currentIndex = { currentChatFontIndex.value },
                                onIndexChange = { onChatFontIndexChange.value(it) },
                            ),
                ) {
                    val onSaveAttachment: (com.m57.hermescontrol.data.model.Attachment) -> Unit = { attachment ->
                        if (canStartAttachmentSave(pendingSavePath, state.savingAttachmentPath)) {
                            pendingSavePath = viewModel.gatewayPathFor(attachment)
                            pendingSaveName = attachment.name
                            pendingSaveMimeType = attachment.mimeType
                            launchExternalActivity {
                                saveAttachmentLauncher.launch(
                                    Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type =
                                            attachment.mimeType
                                                .substringBefore(';')
                                                .trim()
                                                .takeIf { it.isNotBlank() } ?: "application/octet-stream"
                                        putExtra(
                                            Intent.EXTRA_TITLE,
                                            attachment.name
                                                .substringAfterLast('/')
                                                .substringAfterLast('\\')
                                                .ifBlank { "download" },
                                        )
                                    },
                                )
                            }
                        }
                    }

                    // Memoized against its real inputs (instead of a fresh .copy() on every
                    // ChatScreen recomposition) so FullBleedChatList — now that
                    // TranscriptUiState is @Immutable — can actually skip recomposing while
                    // unrelated state (todos, subagent indicators, streaming ticks, account
                    // usage polling, ...) churns during an active chat. That churn is exactly
                    // what made scrolling feel janky in busy chats but not quiet ones.
                    val transcriptForList =
                        remember(transcriptState, pendingSavePath, speakingMessageId, preparingSpeechId) {
                            transcriptState.copy(
                                savingAttachmentPath = pendingSavePath ?: transcriptState.savingAttachmentPath,
                                speakingMessageId = speakingMessageId,
                                preparingSpeechId = preparingSpeechId,
                            )
                        }
                    // TranscriptActions is a plain class (identity equals), so it must keep a
                    // stable instance across recompositions too, or the memoized transcript
                    // above buys nothing: FullBleedChatList would still see a "changed"
                    // parameter every time. Captures that legitimately vary while the actions
                    // object stays put are read through rememberUpdatedState.
                    val currentOnSaveAttachment = rememberUpdatedState(onSaveAttachment)
                    val currentDataScope = rememberUpdatedState(dataScope)
                    val currentActiveSessionId = rememberUpdatedState(activeSessionId)
                    val transcriptActions =
                        remember(viewModel, scrollScope, snackbarHostState, speechController) {
                            TranscriptActions(
                                onLoadOlder = viewModel::loadOlderMessages,
                                onOpenAttachment = viewModel::openAttachment,
                                onSaveAttachment = { attachment -> currentOnSaveAttachment.value(attachment) },
                                onImageClick = { viewingImage = it },
                                onArtifactClick = { viewingArtifact = it },
                                onRespondApproval = { action, requestId, reason ->
                                    viewModel.respondToApproval(action, requestId, reason)
                                },
                                onRespondClarify = viewModel::respondToClarify,
                                onRespondClarifyBatch = viewModel::respondToClarifyBatch,
                                onDismissClarify = viewModel::dismissClarify,
                                onShowMessage = { message ->
                                    scrollScope.launch { snackbarHostState.showSnackbar(message) }
                                },
                                onRespondVaultUnlock = viewModel::respondToVaultUnlock,
                                onDismissVaultUnlock = viewModel::dismissVaultUnlock,
                                onRespondVaultSaveLogin = viewModel::respondToVaultSaveLogin,
                                onDismissVaultSaveLogin = viewModel::dismissVaultSaveLogin,
                                onRespondVaultCode = viewModel::respondToVaultCode,
                                onDismissVaultCode = viewModel::dismissVaultCode,
                                onToggleSpeak = { message ->
                                    val owner = currentDataScope.value
                                    val sessionId = currentActiveSessionId.value ?: "none"
                                    val scopeKey = "${owner?.inMemoryKey(localKey = sessionId)}"
                                    speechController.toggle(
                                        SpeechRequest(
                                            scopeKey = scopeKey,
                                            messageId = message.id,
                                            text = SpeechText.stripMarkdownForSpeech(message.content),
                                        ),
                                    )
                                },
                            )
                        }

                    // Full-bleed chat renderer (issue #866) — the single chat
                    // surface since the bubble renderer was removed.
                    FullBleedChatList(
                        transcript = transcriptForList,
                        actions = transcriptActions,
                        searchState = searchState,
                        listState = listState,
                        scrollController = scrollController,
                        attentionKey = attentionKey,
                        onAttentionShown = { attentionJump = null },
                        // Pinch-to-zoom text scale: live value while pinching,
                        // persisted value otherwise.
                        chatFontScale = chatFontScale,
                        topContentPadding = floatingTop + topBannersHeight,
                        replyErrorContent =
                            state.replyFailure?.takeUnless { timelineState.isHistorical }?.let { failure ->
                                {
                                    @Suppress("DEPRECATION")
                                    val clipboard = LocalClipboardManager.current
                                    val copiedMessage = stringResource(R.string.chat_reply_failed_copied)
                                    val shareTitle = stringResource(R.string.chat_reply_failed_share)
                                    val shareUnavailable =
                                        stringResource(R.string.chat_reply_failed_share_unavailable)
                                    ReplyErrorCard(
                                        failure = failure,
                                        onDismiss = { viewModel.dismissReplyFailure(failure.id) },
                                        onOpenLogs =
                                            {
                                                NavigationController.navigateTo(
                                                    LogsScreen,
                                                )
                                            }.takeUnless { profileLocked },
                                        onCopy = { details ->
                                            clipboard.setText(AnnotatedString(details))
                                            scrollScope.launch { snackbarHostState.showSnackbar(copiedMessage) }
                                        },
                                        onShare = { details ->
                                            val report = "Hermes 0x21 ${BuildConfig.VERSION_NAME}\n\n$details"
                                            val intent =
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, report)
                                                }
                                            try {
                                                launchExternalActivity {
                                                    context.startActivity(
                                                        Intent.createChooser(intent, shareTitle),
                                                    )
                                                }
                                            } catch (_: ActivityNotFoundException) {
                                                scrollScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        shareUnavailable,
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                            },
                    )

                    // Loading overlay
                    ChatLoadingOverlay(
                        isLoading = state.isLoading && state.resumeError == null && !timelineState.isHistorical,
                    )

                    // Resume-exhausted overlay — explicit error + Retry instead
                    // of an infinite spinner (desktop parity).
                    if (!timelineState.isHistorical) {
                        ChatResumeErrorOverlay(
                            errorMessage = state.resumeError,
                            onRetry = viewModel::retryResumeSession,
                        )
                    }

                    // Scroll-to-bottom FAB (issue #682): shows while follow is
                    // paused and renders the unseen-message badge.
                    ChatScrollToBottomFab(
                        show = showScrollToBottom,
                        pendingCount = scrollController.pendingCount,
                        onScrollToBottom = scrollController::resumeFollowing,
                    )

                    // Reaction heartsanimation (purely cosmetic — fades out
                    // automatically after the ViewModel clears the state)
                    if (!timelineState.isHistorical) {
                        key(state.reactionTriggerId) {
                            ReactionHeartsOverlay(
                                reactionKind = state.reactionKind,
                            )
                        }
                    }

                    // In-chat Petdex companion (issue #2005).
                    val petOverlayVisible =
                        petShowOnDevice &&
                            !timelineState.isHistorical &&
                            !searchState.isActive &&
                            viewingImage == null &&
                            viewingArtifact == null &&
                            !state.showSessionPicker &&
                            !state.showModelPicker
                    ChatPetCompanion(
                        info = if (petPendingScale != null) petInfo.copy(scale = petPendingScale!!) else petInfo,
                        state = petState,
                        preferences = petViewModel.preferences,
                        unread = petUnread,
                        visible = petOverlayVisible,
                        roamEnabled = petRoamEnabled,
                        onTap = {
                            if (petUnread) {
                                viewModel.clearPetUnread()
                                scrollController.resumeFollowing()
                            } else {
                                petViewModel.toggleBubble()
                            }
                        },
                        onLongPress = {
                            if (onOpenPetSettings != null) {
                                onOpenPetSettings()
                            } else {
                                NavigationController.navigateTo(PetScreen)
                            }
                        },
                        onScaleCommit = petViewModel::onScalePreviewChanged,
                        bubbleContent =
                            if (petShowBubble) {
                                { PetBubble(state = petState) }
                            } else {
                                null
                            },
                    )

                    Column(
                        modifier =
                            Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(top = floatingTop)
                                .onSizeChanged { topBannersHeight = with(density) { it.height.toDp() } },
                    ) {
                        topBanners()
                    }
                }

                VoiceCallPill(
                    state = voiceCall,
                    onToggleMute = { GeminiLiveCallManager.setMuted(!voiceCall.muted) },
                    onHangUp = GeminiLiveCallManager::hangUp,
                    onDismiss = GeminiLiveCallManager::dismiss,
                )

                // Workspace: pickable until the first message, then a read-only badge (#1527).
                LaunchedEffect(state.isConnected, state.hasConversation) {
                    if (state.isConnected && !state.hasConversation) viewModel.loadStartableProjects()
                }
                LaunchedEffect(
                    state.isConnected,
                    state.isSessionReady,
                    state.isAgentTyping,
                    state.currentSessionId,
                    state.currentSessionModel,
                    state.sessionUsage,
                    timelineState.isHistorical,
                ) {
                    if (state.isConnected && state.isSessionReady && !state.isAgentTyping &&
                        !timelineState.isHistorical
                    ) {
                        viewModel.refreshAccountUsage()
                    }
                }
                // #2030: equal weighted shares so the long provider chip cannot starve
                // the workspace label into a per-character vertical wrap.
                ChatFooterRow(
                    workspace = {
                        if (!state.hasConversation && !timelineState.isHistorical) {
                            ProjectPickerChip(
                                projects = state.startableProjects,
                                selected = state.stagedProject,
                                onSelect = viewModel::selectStagedProject,
                            )
                        } else {
                            val sessionProject =
                                remember(state.sessionProjectId, state.stagedProject, state.startableProjects) {
                                    state.startableProjects.firstOrNull { it.id == state.sessionProjectId }
                                        ?: state.stagedProject
                                }
                            var showMoveSheet by remember { mutableStateOf(false) }
                            if (state.startableProjects.isNotEmpty() && !timelineState.isHistorical) {
                                ProjectBadge(
                                    project = sessionProject,
                                    onLongClick = { showMoveSheet = true },
                                )
                            } else {
                                sessionProject?.let { ProjectBadge(it) }
                            }
                            if (showMoveSheet) {
                                ProjectPickerSheet(
                                    title = stringResource(R.string.chat_project_move_title),
                                    projects = state.startableProjects,
                                    selected = sessionProject,
                                    allowDefault = false,
                                    onSelect = { it?.let(viewModel::moveSessionToProject) },
                                    onDismiss = { showMoveSheet = false },
                                )
                            }
                        }
                    },
                    providerUsage = {
                        ProviderUsageChip(
                            accountUsage = state.accountUsage,
                            sessionUsage = state.sessionUsage,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    },
                )

                // Context-window meter (used / full) — sits above the composer so it
                // stays visible while the session is active, grouped with the model
                // it belongs to without crowding the title or the control row.
                ContextUsageChip(
                    usedTokens = state.usedContextTokens,
                    fullTokens = state.fullContextTokens,
                    compressionCount = state.compressionCount,
                    onClick = {
                        showContextSheet = true
                        viewModel.fetchSessionDetailBreakdown()
                    },
                )

                if (!timelineState.isHistorical) {
                    PendingSendRecovery(
                        sends = state.pendingSends,
                        canSend = state.isConnected && state.isSessionReady,
                        mainTurnBusy = state.isMainTurnBusy,
                        onSendAgain = viewModel::sendQueuedNow,
                        onNewConversation = viewModel::sendPendingInNewConversation,
                        onDiscard = viewModel::discardPendingSend,
                        onAcknowledge = viewModel::acknowledgePendingSend,
                        onRemoveAcknowledged = viewModel::removeAcknowledgedPendingSend,
                        onOpenAttachment = viewModel::openAttachment,
                        onImageClick = { viewingImage = it },
                        queueHeld = state.queueHeld,
                        onResumeQueue = viewModel::resumeQueue,
                    )
                }

                if (state.isReadOnlyTranscript) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 2.dp,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("chat_read_only_transcript_banner"),
                    ) {
                        Text(
                            text = stringResource(R.string.chat_cron_running_read_only_banner),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                } else {
                    ChatComposerBar()
                }
            }

            ChatTimelineSheet(
                state = timelineState,
                onDismiss = viewModel::closeTimeline,
                onJump = viewModel::jumpToTimelineEntry,
                onLoadMore = viewModel::loadMoreTimeline,
                onRetry = viewModel::retryTimeline,
            )

            if (reloginState.visible) {
                ReloginDialog(
                    state = reloginState,
                    onDismiss = viewModel.relogin::dismiss,
                    onRetry = viewModel.relogin::retry,
                    onSelectProvider = viewModel.relogin::selectProvider,
                    onSubmitPassword = viewModel.relogin::submitPassword,
                    onStartBrowser = viewModel.relogin::startBrowser,
                )
            }

            // /update from chat (issue #862): confirm, then the shared progress
            // popup tracks the background update (live log tail + final state).
            updateConfirmation?.let {
                HermesUpdateConfirmationDialog(
                    confirmation = it,
                    onDismiss = viewModel.serverUpdate::closeConfirmation,
                    onConfirm = viewModel.serverUpdate::applyConfirmedUpdate,
                    onOpenChat = NavigationController::openChatSession,
                )
            }
            ActionProgressDialog(
                controller = viewModel.serverUpdate.progress,
                title = stringResource(R.string.system_update_progress_title),
                onOpenChat = NavigationController::openChatSession,
            )

            // In-session model picker (issue #589) — opens on "/model".
            if (state.showModelPicker) {
                ModelPickerDialog(
                    providers = state.modelPickerProviders,
                    title = stringResource(R.string.chat_switch_model_title),
                    isLoading = state.modelPickerLoading && state.modelPickerProviders.isEmpty(),
                    pinnedModels = state.modelPickerPinned,
                    onPinToggle = { provider, model -> viewModel.togglePinModel(provider, model) },
                    showUseDefaultOption = state.modelPickerCanUseDefault,
                    useDefaultEnabled = !state.isModelResetPending,
                    onUseDefault = { viewModel.resetSessionModel() },
                    daybreakEnabled = state.daybreakEnabled,
                    daybreakPending = state.daybreakPending,
                    onDaybreakToggle = { viewModel.setDaybreak(it) },
                    onSelect = { provider, model ->
                        viewModel.sendSlashModel(provider, model)
                    },
                    onDismiss = { viewModel.closeModelPicker() },
                )
            }

            // Expensive / Data-policy model confirmation dialog (issue #589 follow-up)
            if (state.modelSwitchConfirmMessage != null) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissModelSwitchConfirm() },
                    title = { Text(stringResource(R.string.model_expensive_title)) },
                    text = { Text(state.modelSwitchConfirmMessage!!) },
                    confirmButton = {
                        Button(onClick = { viewModel.confirmModelSwitchExpensive() }) {
                            Text(stringResource(R.string.model_confirm_continue))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissModelSwitchConfirm() }) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    },
                )
            }

            // #1588: multi-turn /undo N archives history; confirm before dispatching.
            state.undoConfirmCount?.let { turns ->
                AlertDialog(
                    onDismissRequest = viewModel::dismissUndoConfirm,
                    title = { Text(stringResource(R.string.chat_undo_confirm_title, turns)) },
                    text = { Text(stringResource(R.string.chat_undo_confirm_desc)) },
                    confirmButton = {
                        Button(onClick = viewModel::confirmUndo) {
                            Text(stringResource(R.string.chat_undo_confirm_action))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = viewModel::dismissUndoConfirm) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    },
                )
            }

            if (showContextSheet) {
                ContextDetailSheet(
                    breakdown = state.contextBreakdown,
                    isLoading = state.isContextDetailLoading,
                    errorMessage = state.contextDetailError,
                    usedTokens = state.usedContextTokens,
                    fullTokens = state.fullContextTokens,
                    onRetry = viewModel::fetchSessionDetailBreakdown,
                    onDismiss = { showContextSheet = false },
                )
            }

            if (showSubagentInspectionSheet) {
                SubagentInspectionSheet(
                    indicators = state.subagentIndicators,
                    todos = state.todos,
                    processes = state.backgroundProcesses,
                    killingProcessId = state.killingProcessId,
                    onKillProcess = { id -> viewModel.killBackgroundProcess(id) },
                    inspectingSubagentId = state.inspectingSubagentId,
                    subagentTranscript = state.subagentTranscript,
                    onToggleTranscript = { subagentId -> viewModel.toggleSubagentTranscript(subagentId) },
                    onRetryTranscript = { viewModel.retrySubagentTranscript() },
                    onSteerSubagent = { indicator, msg -> viewModel.steerSubagent(indicator, msg) },
                    onStopSubagent = { indicator -> viewModel.stopSubagent(indicator) },
                    onDismiss = {
                        showSubagentInspectionSheet = false
                        viewModel.closeSubagentTranscript()
                    },
                )
            }

            state.btwState?.let { btw ->
                SideQuestionSheet(
                    state = btw,
                    onDismiss = { viewModel.dismissBtw() },
                )
            }

            viewingImage?.let { image ->
                MediaViewerDialog(
                    mediaUri = image.model,
                    onDismissRequest = { viewingImage = null },
                    title = image.name.ifBlank { null },
                    mimeType = image.mimeType,
                )
            }

            viewingArtifact?.let { artifact ->
                ArtifactPreviewDialog(
                    artifact = artifact,
                    onDismissRequest = { viewingArtifact = null },
                )
            }

            if (connectionOperationState.operation != null) {
                ConnectionSetupSheet(
                    state = connectionOperationState,
                    onRespond = viewModel::respondToConnection,
                    onContinue = viewModel::continueConnectionOperation,
                    onOpenBrowser = { operationId, url ->
                        if (ConnectorUrlValidator.isValidHttpsUrl(url)) {
                            try {
                                launchExternalActivity {
                                    viewModel.connectionBrowserLaunched(operationId)
                                    val intent =
                                        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    context.startActivity(intent)
                                }
                            } catch (_: Exception) {
                                viewModel.connectionBrowserLaunchFailed()
                                scrollScope.launch { snackbarHostState.showSnackbar(browserLaunchError) }
                            }
                        }
                    },
                    onDismiss = viewModel::continueConnectionOperation,
                    locked = profileLocked,
                )
            }

            SessionIntegrationsSheet(
                uiState = connectorsState,
                sessionId = connectorsState.sessionId,
                onDismiss = connectorsViewModel::hide,
                onRefresh = { connectorsViewModel.refresh(force = true) },
                onConnect = { slug, reconnect -> connectorsViewModel.connect(slug, reconnect) },
                onClearError = connectorsViewModel::clearError,
            )

            if (showConnectionSwitcher && !profileLocked) {
                ConnectionQuickSwitcherSheet(
                    profiles = settingsState.profiles,
                    selectedProfileId = settingsState.selectedProfileId,
                    fallbackBaseUrl = settingsState.baseUrl,
                    onSelectProfile = { profileId ->
                        showConnectionSwitcher = false
                        if (profileId != settingsState.selectedProfileId) {
                            settingsViewModel.selectProfile(profileId)
                        }
                    },
                    onOpenConnectionSettings = {
                        showConnectionSwitcher = false
                        NavigationController.navigateTo(SettingsConnection)
                    },
                    onDismiss = { showConnectionSwitcher = false },
                )
            }
        }

        if (showMcpToggle && !profileLocked) {
            McpQuickToggleSheet(
                toolsets = mcpState.toolsets,
                mcpServers = mcpState.mcpServers,
                isLoading = mcpState.isLoading,
                errorMessage = mcpState.errorMessage,
                onToggleToolset = viewModel::toggleMcpToolset,
                onToggleMcpServer = viewModel::toggleMcpServer,
                onDismiss = {
                    showMcpToggle = false
                },
            )
        }
    }
}

@Composable
internal fun ChatBackgroundConnectionMenuItem(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.settings_keep_connected_in_background_title)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.CloudSync,
                contentDescription = null,
            )
        },
        trailingIcon = {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = onToggle,
                        modifier = Modifier.testTag("chat_menu_keep_connected_checkbox"),
                    )
                }
            }
        },
        onClick = { onToggle(!checked) },
        modifier = Modifier.testTag("chat_menu_keep_connected"),
    )
}

/** Marks a snackbar as a confirmation, so the host picks the success colours without guessing from its action. */
internal class SuccessSnackbarVisuals(
    override val message: String,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
) : SnackbarVisuals
