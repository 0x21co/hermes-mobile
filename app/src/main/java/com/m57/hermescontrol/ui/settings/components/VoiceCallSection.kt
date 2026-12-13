package com.m57.hermescontrol.ui.settings.components

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.DropdownMenu
import com.m57.hermescontrol.data.model.GeminiLiveModel
import com.m57.hermescontrol.data.model.VoiceLiveStatus
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.voice.gemini.GEMINI_LIVE_VOICES
import com.m57.hermescontrol.data.voice.gemini.GeminiLivePreferences
import com.m57.hermescontrol.data.voice.gemini.StopPhraseMatcher
import com.m57.hermescontrol.theme.LocalHermesStatusColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.m57.hermescontrol.ui.common.ExpressiveOutlinedButton as OutlinedButton

/** What the server says about Gemini Live; never a key, only readiness. */
internal sealed interface GeminiServerStatus {
    data object Loading : GeminiServerStatus

    data object Ready : GeminiServerStatus

    /** The server has no Gemini key for this profile (the session route answers 503). */
    data object NoKey : GeminiServerStatus

    data object Unreachable : GeminiServerStatus
}

internal data class VoiceCallSettingsState(
    val status: GeminiServerStatus = GeminiServerStatus.Loading,
    val models: List<GeminiLiveModel> = emptyList(),
    val serverModel: String? = null,
    val serverVoice: String? = null,
    val model: String? = null,
    val voice: String? = null,
    val stopPhrase: String = "",
)

internal class VoiceCallSettingsViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val prefs = GeminiLivePreferences(application)
    private val _state =
        MutableStateFlow(
            VoiceCallSettingsState(model = prefs.model, voice = prefs.voice, stopPhrase = prefs.stopPhrase.orEmpty()),
        )
    val state: StateFlow<VoiceCallSettingsState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(status = GeminiServerStatus.Loading) }
            try {
                val api = ApiClient.hermesApi
                val status = async { api.getVoiceLiveStatus() }
                val models = async { api.getGeminiLiveModels() }
                val statusBody: VoiceLiveStatus? = status.await().body()
                val modelsResponse = models.await()
                val modelsBody = modelsResponse.body()
                val gemini = statusBody?.gemini
                val available = modelsBody?.available ?: gemini?.available ?: false
                _state.update {
                    it.copy(
                        status =
                            when {
                                modelsBody == null && statusBody == null -> GeminiServerStatus.Unreachable
                                available -> GeminiServerStatus.Ready
                                else -> GeminiServerStatus.NoKey
                            },
                        models = modelsBody?.models.orEmpty().filter { model -> model.conversational },
                        serverModel = gemini?.model ?: modelsBody?.default,
                        serverVoice = gemini?.voice,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(status = GeminiServerStatus.Unreachable) }
            }
        }
    }

    fun selectModel(id: String?) {
        prefs.model = id
        _state.update { it.copy(model = id) }
    }

    fun selectVoice(name: String?) {
        prefs.voice = name
        _state.update { it.copy(voice = name) }
    }

    fun setStopPhrase(text: String) {
        prefs.stopPhrase = text
        _state.update { it.copy(stopPhrase = text) }
    }
}

/** Gemini Live call settings: server readiness, model and voice, and the local stop phrase. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VoiceCallSection(viewModel: VoiceCallSettingsViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val status = LocalHermesStatusColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsGroupHeader(title = stringResource(R.string.voice_call_settings_title))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            SettingsSegmentedCard(index = 0, count = 4) {
                Text(
                    text = stringResource(R.string.voice_call_settings_server),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val (text, color) =
                    when (state.status) {
                        GeminiServerStatus.Loading -> {
                            stringResource(R.string.voice_call_settings_checking) to
                                MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        GeminiServerStatus.Ready -> {
                            stringResource(R.string.voice_call_settings_ready) to status.success
                        }

                        GeminiServerStatus.NoKey -> {
                            stringResource(R.string.voice_live_no_server_key) to status.warning
                        }

                        GeminiServerStatus.Unreachable -> {
                            stringResource(R.string.voice_call_settings_unreachable) to status.error
                        }
                    }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                    modifier = Modifier.testTag("voice_call_server_status"),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.voice_call_settings_keys_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingsSegmentedCard(index = 1, count = 4) {
                val defaultLabel =
                    stringResource(R.string.voice_call_settings_server_default, state.serverModel ?: "-")
                ChoiceDropdown(
                    title = stringResource(R.string.voice_call_settings_model),
                    selectedLabel =
                        state.model?.let { id -> state.models.firstOrNull { it.id == id }?.label ?: id }
                            ?: defaultLabel,
                    options = listOf(null to defaultLabel) + state.models.map { it.id to (it.label ?: it.id) },
                    enabled = state.status == GeminiServerStatus.Ready || state.model != null,
                    onSelect = viewModel::selectModel,
                    tag = "voice_call_model",
                )
            }
            SettingsSegmentedCard(index = 2, count = 4) {
                val defaultLabel =
                    stringResource(R.string.voice_call_settings_server_default, state.serverVoice ?: "-")
                ChoiceDropdown(
                    title = stringResource(R.string.voice_call_settings_voice),
                    selectedLabel = state.voice ?: defaultLabel,
                    options = listOf(null to defaultLabel) + GEMINI_LIVE_VOICES.map { it to it },
                    enabled = true,
                    onSelect = viewModel::selectVoice,
                    tag = "voice_call_voice",
                )
            }
            SettingsSegmentedCard(index = 3, count = 4) {
                Text(
                    text = stringResource(R.string.voice_call_settings_stop_phrase),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text =
                        stringResource(
                            R.string.voice_call_settings_stop_phrase_desc,
                            StopPhraseMatcher.DEFAULT_PHRASES.joinToString(", "),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.stopPhrase,
                    onValueChange = viewModel::setStopPhrase,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.voice_call_settings_stop_phrase_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().testTag("voice_call_stop_phrase"),
                )
            }
        }
    }
}

@Composable
private fun ChoiceDropdown(
    title: String,
    selectedLabel: String,
    options: List<Pair<String?, String>>,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
    tag: String,
) {
    var expanded by remember { mutableStateOf(false) }
    Text(text = title, style = MaterialTheme.typography.bodyLarge)
    Spacer(modifier = Modifier.height(8.dp))
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.testTag(tag),
        ) {
            Text(selectedLabel)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    },
                )
            }
        }
    }
}
