package com.m57.hermescontrol.ui.bots

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.AlertDialog
import com.m57.hermescontrol.data.voice.gemini.GEMINI_LIVE_VOICES
import com.m57.hermescontrol.data.voice.gemini.GeminiLivePreferences
import com.m57.hermescontrol.data.voice.gemini.GeminiVoicePreview

/**
 * Picks the Gemini Live voice a bot speaks with in calls, with a spoken sample per voice.
 * The choice is stored on this device per bot; "default" removes it again.
 */
@Composable
internal fun BotVoiceDialog(
    botId: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { GeminiLivePreferences(context) }
    val preview = remember { GeminiVoicePreview(context) }
    DisposableEffect(preview) { onDispose { preview.stop() } }
    val playing by preview.playing.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(prefs.botVoice(botId)) }
    val sample = stringResource(R.string.bots_voice_sample)
    val defaultLabel = stringResource(R.string.bots_voice_default)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bots_voice_title)) },
        text = {
            LazyColumn(modifier = Modifier.testTag("bot_voice_list")) {
                items(listOf<String?>(null) + GEMINI_LIVE_VOICES) { voice ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = voice
                                    prefs.setBotVoice(botId, voice)
                                }.padding(vertical = 2.dp),
                    ) {
                        RadioButton(selected = selected == voice, onClick = null)
                        Text(
                            text = voice ?: defaultLabel,
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        if (voice != null) {
                            val active = playing == voice
                            IconButton(
                                onClick = { if (active) preview.stop() else preview.play(voice, sample) },
                                modifier = Modifier.testTag("bot_voice_play_$voice"),
                            ) {
                                Icon(
                                    imageVector = if (active) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.bots_voice_preview, voice),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.bots_voice_done)) } },
    )
}
