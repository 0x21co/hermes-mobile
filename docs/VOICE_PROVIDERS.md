# Concept: supporting more voice-call providers

Status: proposal. Today Hermes 0x21 supports one live voice engine, Gemini Live. This document describes what to
change so that other providers (for example OpenAI Realtime, xAI voice, a self-hosted speech stack) can be added
without rewriting the call UI.

## How it works today

1. The phone button in the composer calls `GeminiLiveCallManager.start()`.
2. The app asks the Hermes server for a session: `POST /api/audio/voice-live/session` with `engine = "gemini-live"`.
   The server returns a single-use token and a WebSocket URL. The app never holds a vendor API key.
3. `GeminiLiveSession` and `GeminiLiveSocket` stream microphone PCM to the vendor endpoint and play back the audio
   that returns. Tool calls from the model (`ask_hermes`, steer, cancel) become `GeminiDelegation` events and are sent
   into the chat as normal prompts through `VoiceCallChatBridge`.
4. `GET /api/audio/voice-live/status` reports `engines{}` with `available` and `reason` per engine, so the app knows
   what the server can do.

The server side lives in Hermes Agent (`hermes_cli/web_routers/audio.py`). This repository owns only the client.

## What is Gemini-specific and what is generic

| Layer | Files | Generic? |
| --- | --- | --- |
| Audio I/O (mic capture, ring buffer, playback, barge-in) | `data/voice/PcmMicCapture`, `LivePcmPlayer`, `PcmRingBuffer`, `BargeInDetector` | Yes. Only the sample rates are provider-specific. |
| Call state, foreground service, notification | `GeminiLiveCallManager`, `VoiceCallService`, `VoiceCallUiState` | Mostly. The manager object is named after Gemini and builds a `GeminiLiveSession` directly. |
| Chat bridge (delegate work to the agent) | `VoiceCallChatBridge`, `VoiceCallTranscript` | Yes. |
| Wire protocol (frames, setup message, resumption, tool calls) | `GeminiLiveFrames`, `GeminiLiveSocket`, `GeminiLiveSession` | No. Every provider has its own protocol. |
| REST models | `data/model/VoiceLive.kt` | Partly. `engine` is already a field, `GeminiLiveModels` is Gemini-only. |
| Settings | `VoiceCallSection`, `GeminiLivePreferences` | No. Model and voice lists differ per provider. |
| UI strings | `voice_call_*` | Mostly generic. A few mention Gemini by name. |

## Target design

### 1. A provider interface

Introduce a small contract in `data/voice/`:

```kotlin
interface LiveVoiceProvider {
    val id: String                       // "gemini-live", "openai-realtime", ...
    val displayName: String              // shown in settings and the call pill
    val inputSampleRate: Int
    val outputSampleRate: Int
    suspend fun mint(request: LiveMintRequest): LiveMinted
    fun newSession(minted: LiveMinted, listener: LiveVoiceListener): LiveVoiceSession
}

interface LiveVoiceSession {
    fun start()
    fun sendAudio(pcm: ByteArray)
    fun setMuted(muted: Boolean)
    fun relayResult(text: String)        // tool result back to the model
    fun hangUp(reason: LiveCloseReason)
}
```

`GeminiLiveListener`, `GeminiPhase`, `GeminiCloseReason`, `GeminiCallError` and `GeminiDelegation` become
provider-neutral (`LiveVoiceListener`, `LivePhase`, ...). Gemini keeps its own frame parsing behind the interface.

### 2. A registry and engine selection

- `LiveVoiceProviders` maps `engine id -> provider`. The call manager asks the registry instead of creating
  `GeminiLiveSession` itself.
- The server decides which engines are usable: `status.engines[id].available`. The app shows only providers the
  server reports as available.
- The profile's server-side `selected` engine is the default. A client preference (`LiveVoicePreferences.engine`) can
  override it.

### 3. Server contract

No new route is needed if the server follows the existing shape:

- `GET /api/audio/voice-live/status` lists each engine with `available`, `reason`, `model`, `voice`.
- `POST /api/audio/voice-live/session` accepts `engine`, `model`, `voice`, `resume_handle`, `history` and returns
  `token`, `ws_url`, `model`, `voice`, `expires_at`.
- A provider-specific models route (like `.../gemini/models`) may exist per engine, or a generic
  `.../{engine}/models`. Add it to `rest-routes.json` through the existing contract sync so
  `VoiceLiveRouteContractTest` guards it.

Rule: keys never reach the app. A provider that cannot use short-lived tokens needs a server-side relay, not a key on
the phone.

### 4. UI

- The phone button stays one tap: it starts the call with the selected provider.
- Settings → Voice call gets an **Engine** picker above Model and Voice. Model and voice lists come from the
  selected provider.
- The call pill and notification show the provider's display name instead of a hard-coded "Gemini Live".
- Error messages stay generic (`voice_call_error_*`) with the provider name as an argument.

### 5. Migration steps

1. Extract the neutral types and rename `GeminiLiveCallManager` to `LiveCallManager` without behavior change. The
   existing Gemini tests must stay green.
2. Wrap Gemini in `GeminiProvider : LiveVoiceProvider`. Add the registry with one entry.
3. Add the engine picker and make status-driven availability generic (`engines[id]`).
4. Add the second provider behind the same interface, with its own frame tests (see below).
5. Update the privacy policy and README for each provider: audio leaves the phone for that vendor.

### 6. Testing

- Keep `GeminiLiveSessionTest` and `GeminiLiveFramesTest`. Each new provider needs equivalent frame, resume and
  barge-in tests.
- Add a provider-contract test that runs the same scenario (connect, audio in, audio out, tool call, hang up) against
  every registered provider with a fake socket.
- Extend `VoiceLiveRouteContractTest` for new routes.

## Risks and open questions

- Protocol differences: sample rates, turn-taking, interruption and tool-call semantics differ. The interface must
  stay small and push those details into each provider.
- Privacy: each provider changes who receives the audio. `docs/privacy.html` must name them.
- Server support: the app cannot offer a provider the Hermes server does not mint sessions for. Check the server's
  `engines` table before building the client side.
- Cost and quota errors are provider-specific. Map them to the existing generic error kinds.
