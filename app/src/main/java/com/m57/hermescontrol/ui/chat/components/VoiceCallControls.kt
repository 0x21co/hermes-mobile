package com.m57.hermescontrol.ui.chat.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.model.VoiceLiveHistoryTurn
import com.m57.hermescontrol.data.model.VoiceLiveSessionError
import com.m57.hermescontrol.data.voice.gemini.GeminiCallError
import com.m57.hermescontrol.data.voice.gemini.GeminiCloseReason
import com.m57.hermescontrol.data.voice.gemini.GeminiLiveCallManager
import com.m57.hermescontrol.data.voice.gemini.VoiceCallChatBridge
import com.m57.hermescontrol.data.voice.gemini.VoiceCallChatMessage
import com.m57.hermescontrol.data.voice.gemini.VoiceCallPhase
import com.m57.hermescontrol.data.voice.gemini.VoiceCallUiState
import com.m57.hermescontrol.data.voice.gemini.VoiceSpeaker
import com.m57.hermescontrol.data.voice.gemini.VoiceTurnSnapshot
import com.m57.hermescontrol.data.voice.gemini.collapseForVoice
import com.m57.hermescontrol.data.ws.contract.VoicePromptExtras
import com.m57.hermescontrol.theme.LocalHermesStatusColors
import com.m57.hermescontrol.ui.chat.ChatMessage
import com.m57.hermescontrol.ui.chat.ChatViewModel
import com.m57.hermescontrol.ui.chat.MessageRole
import com.m57.hermescontrol.ui.common.HermesTooltip
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import com.m57.hermescontrol.ui.common.ExpressiveIconButton as IconButton

/** The chat side of a Gemini Live call: delegations become this chat's turns. */
internal class ChatVoiceCallBridge(
    private val viewModel: ChatViewModel,
) : VoiceCallChatBridge {
    override fun submit(
        text: String,
        extras: VoicePromptExtras,
        steer: Boolean,
    ): Boolean = viewModel.submitVoiceDelegation(text, extras, steer)

    override fun cancel() = viewModel.interruptSession()

    override val sessionId: String?
        get() = viewModel.uiState.value.currentSessionId

    override fun showCallRecord(
        sessionId: String,
        messages: List<VoiceCallChatMessage>,
    ) = viewModel.showVoiceCallRecord(sessionId, messages)

    override val turns: Flow<VoiceTurnSnapshot> =
        viewModel.uiState
            .map { state ->
                val last = state.messages.lastOrNull { it.role == MessageRole.ASSISTANT && it.content.isNotBlank() }
                VoiceTurnSnapshot(state.isAgentTyping, last?.id, last?.content)
            }.distinctUntilChanged()
}

/** The chat's recent text turns, as the voice model's startup history (newest 12, clipped). */
internal fun chatLiveHistory(messages: List<ChatMessage>): List<VoiceLiveHistoryTurn> =
    messages
        .filter { (it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT) && it.content.isNotBlank() }
        .takeLast(12)
        .map {
            VoiceLiveHistoryTurn.of(
                role = if (it.role == MessageRole.USER) "user" else "assistant",
                text = collapseForVoice(it.content),
            )
        }

/**
 * Starts a call for this chat, asking for the mic first when needed, and keeps the running
 * call's delegations pointed at this chat while it is on screen.
 */
@Composable
internal fun rememberVoiceCallStarter(
    viewModel: ChatViewModel,
    onMessage: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val bridge = remember(viewModel) { ChatVoiceCallBridge(viewModel) }
    val currentOnMessage by rememberUpdatedState(onMessage)
    val deniedMessage = stringResource(R.string.voice_call_mic_denied)
    DisposableEffect(bridge) {
        GeminiLiveCallManager.attachBridge(bridge)
        onDispose { GeminiLiveCallManager.detachBridge(bridge) }
    }
    val start = {
        GeminiLiveCallManager.start(
            context,
            bridge,
            chatLiveHistory(viewModel.uiState.value.messages),
            botId = AuthManager.activeProfileId.value,
        )
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) start() else currentOnMessage(deniedMessage)
        }
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            start()
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

/** The running (or just-ended) call: status, mic level, mute, hang-up and the live transcript. */
@Composable
internal fun VoiceCallPill(
    state: VoiceCallUiState,
    onToggleMute: () -> Unit,
    onHangUp: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.phase == VoiceCallPhase.IDLE) return
    val status = LocalHermesStatusColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("voice_call_pill"),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dot =
                    when {
                        !state.active -> MaterialTheme.colorScheme.outline
                        state.phase == VoiceCallPhase.CONNECTING -> status.info
                        state.phase == VoiceCallPhase.RECONNECTING || state.muted -> status.warning
                        state.delegating -> status.info
                        else -> status.success
                    }
                val label =
                    if (!state.active) {
                        endedLabel(state)
                    } else {
                        stringResource(
                            when {
                                state.phase == VoiceCallPhase.CONNECTING -> R.string.voice_call_connecting
                                state.phase == VoiceCallPhase.RECONNECTING -> R.string.voice_call_reconnecting
                                state.muted -> R.string.voice_call_muted
                                state.delegating -> R.string.voice_call_hermes_working
                                state.modelSpeaking -> R.string.voice_call_speaking
                                else -> R.string.voice_call_listening
                            },
                        )
                    }
                Box(
                    modifier =
                        Modifier
                            .size(10.dp)
                            .background(dot, CircleShape),
                )
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (state.active) {
                    IconToggleButton(
                        checked = state.muted,
                        onCheckedChange = { onToggleMute() },
                        modifier = Modifier.testTag("voice_call_mute"),
                    ) {
                        Icon(
                            imageVector = if (state.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription =
                                stringResource(
                                    if (state.muted) R.string.voice_call_unmute else R.string.voice_call_mute,
                                ),
                        )
                    }
                    val hangUpLabel = stringResource(R.string.voice_call_hang_up)
                    HermesTooltip(hangUpLabel) {
                        FilledIconButton(
                            onClick = onHangUp,
                            colors =
                                IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                ),
                            modifier = Modifier.testTag("voice_call_hang_up"),
                        ) {
                            Icon(Icons.Filled.CallEnd, contentDescription = hangUpLabel)
                        }
                    }
                } else {
                    val dismissLabel = stringResource(R.string.voice_call_dismiss)
                    HermesTooltip(dismissLabel) {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("voice_call_dismiss")) {
                            Icon(Icons.Filled.Close, contentDescription = dismissLabel)
                        }
                    }
                }
            }
            if (state.active) LevelMeter(level = state.level, muted = state.muted)
            val lines = state.transcript.takeLast(2)
            if (lines.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(top = 6.dp, end = 8.dp),
                ) {
                    lines.forEach { line ->
                        Text(
                            text =
                                stringResource(
                                    if (line.speaker == VoiceSpeaker.USER) {
                                        R.string.voice_call_transcript_user
                                    } else {
                                        R.string.voice_call_transcript_voice
                                    },
                                    line.text.trim(),
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Level below this (linear RMS) is treated as room noise: no flicker while nobody speaks. */
private const val SPEECH_GATE = 0.02f
private const val METER_STROKES = 21

/**
 * Horizontal stroke meter: strokes are longest in the centre and follow the input level.
 * Muted = flat, dim dots; listening without speech = small neutral dots; speech = primary strokes.
 */
@Composable
private fun LevelMeter(
    level: Float,
    muted: Boolean,
) {
    val raw = if (muted || level < SPEECH_GATE) 0f else level
    // Speech RMS sits low on the linear scale; a square root spreads it across the range.
    val target = sqrt(raw * 4f).coerceIn(0f, 1f)
    val shown = remember { Animatable(0f) }
    LaunchedEffect(target) {
        // Fast attack (< 100 ms), slower decay so the strokes do not twitch.
        shown.animateTo(target, tween(durationMillis = if (target > shown.value) 50 else 140))
    }
    val speaking = !muted && target > 0f
    val color =
        when {
            muted -> MaterialTheme.colorScheme.outlineVariant
            speaking -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    Canvas(
        modifier =
            Modifier
                .padding(top = 6.dp, end = 8.dp)
                .fillMaxWidth()
                .height(24.dp)
                .clearAndSetSemantics { },
    ) {
        val strokeW = 3.dp.toPx()
        val dot = strokeW
        val step = size.width / METER_STROKES
        val mid = (METER_STROKES - 1) / 2f
        val level = shown.value
        for (i in 0 until METER_STROKES) {
            val envelope = 1f - 0.75f * abs(i - mid) / mid
            val wobble = 0.8f + 0.2f * sin(i * 1.7f + level * 9f)
            val h = if (level <= 0f) dot else maxOf(dot, size.height * level * envelope * wobble)
            val x = step * (i + 0.5f)
            drawLine(
                color = color,
                start = Offset(x, (size.height - h) / 2f),
                end = Offset(x, (size.height + h) / 2f),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun endedLabel(state: VoiceCallUiState): String {
    if (state.startError != null) return stringResource(R.string.voice_call_error_audio)
    return when (val error = state.error) {
        is GeminiCallError.Mint -> {
            when (val mint = error.error) {
                VoiceLiveSessionError.NoServerKey -> {
                    stringResource(R.string.voice_live_no_server_key)
                }

                is VoiceLiveSessionError.KeyRejected -> {
                    stringResource(R.string.voice_call_error_key_rejected)
                }

                is VoiceLiveSessionError.Failed -> {
                    stringResource(R.string.voice_call_error_failed, mint.message ?: mint.code.toString())
                }
            }
        }

        GeminiCallError.SetupTimeout -> {
            stringResource(R.string.voice_call_error_setup_timeout)
        }

        is GeminiCallError.Closed -> {
            if (error.quota) {
                stringResource(R.string.voice_call_error_quota)
            } else {
                stringResource(R.string.voice_call_error_connection)
            }
        }

        is GeminiCallError.Network -> {
            stringResource(R.string.voice_call_error_connection)
        }

        null -> {
            when (state.closeReason) {
                GeminiCloseReason.STOP_PHRASE -> stringResource(R.string.voice_call_ended_stop_phrase)
                GeminiCloseReason.CONNECTION_LOST -> stringResource(R.string.voice_call_error_connection)
                GeminiCloseReason.FAILED -> stringResource(R.string.voice_call_error_audio)
                else -> stringResource(R.string.voice_call_ended)
            }
        }
    }
}
