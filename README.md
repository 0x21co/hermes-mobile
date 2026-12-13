# Hermes 0x21

Hermes 0x21 is a native Android app for chatting with and managing your self-hosted Hermes agents. Open the latest chat with an agent, search across conversations, check scheduled results, or manage the server from your phone. The app connects to a compatible Hermes Agent gateway and runs alongside upstream Hermes Mobile with its own connections and settings. [Hermes Agent](https://github.com/NousResearch/hermes-agent) · [Upstream Hermes Mobile](https://github.com/Hy4ri/hermes-mobile)

[Features](#features) · [Screenshots](#screenshots) · [Getting started](#getting-started) · [Build from source](#build-from-source) · [Changelog](CHANGELOG.md)

<p align="center">
  <img src="docs/screenshots/changelog-4.6.1/startseite.png" width="360" alt="Hermes 0x21 home with the default agent, Cron Inbox and the add-agent button" />
</p>

## Features

### Agents and conversations

- **Agent home.** The default agent has a fixed portrait above the other agents and their recent chat previews. Tap an agent to reopen its most recently used chat or use **+** to create an agent. Three animated dots show which agents are working.
- **Avatars and identity.** Pick from 18 built-in icons in three sets, upload a photo, or select a Pet avatar. Small home icons occasionally tilt and blink. The default portrait and the round icons in chat headers stay still.
- **Search across chats.** Use the home search field to find message content across accessible agents. It shows up to five results per agent with excerpts and opens the corresponding chat. The search uses the server index.
- **Bot Settings.** Open a chat’s three-dot menu to revisit up to 25 recent chats or manage that agent’s routines and skills. **Advanced settings** groups in-chat search, the timeline, session integrations, Markdown export, chat management, and screen and background connection controls.
- **Conversation organization.** Browse session history and projects or use hosted group chats with multiple agents. Android launcher shortcuts can open a new chat, history, or recent conversations on supported launchers.

### Reading, writing, and voice

- **Streaming chat.** Follow replies as they arrive, attach files or photos, use an in-chat Pet companion, and select the model or reasoning level from the composer where the server supports it. The app keeps local chat history and drafts and supports replies from Android notifications.
- **Compact chat activity.** Optionally hide reasoning and routine tool rows while keeping progress dots, questions, and approval requests visible. Open **Settings → Chat → Message Details & Tools** to enable it.
- **Chat text size.** Adjust the transcript in small increments such as 1.0×, 1.1×, and 1.2× under **Settings → Chat → Reading & Typography**. Pinch-to-zoom is also available.
- **Voice calls.** Start a hands-free Gemini Live call from the chat composer. Your Hermes server issues a single-use token per call, so the app stores no vendor key. This needs a Hermes Agent version that serves the `api/audio/voice-live` routes and a configured Gemini key on the server. Audio goes to Google while a call runs. See the [privacy policy](docs/privacy.html).
- **Voice input.** Use the app microphone to dictate text or hold it to record a voice note for server transcription. **Settings → Chat → Input & Streaming → Send dictation automatically** can send a finished dictation directly when the composer is empty and has no attachments. The option starts off.

### Routines and server management

- **Cron Inbox.** An orange dot on the home screen’s inbox icon signals unread routine results across agents on the current connection. Open the inbox and tap the agent name to switch profiles. The selector shows unread counts by agent. Routine completion notifications are available while the app stays connected in the background.
- **Automations and work.** Schedule and edit routines, manage webhooks, and track work on Kanban boards.
- **Agent configuration.** Manage profiles, memory, skills and their hub, plugins, toolsets, account connectors, models, providers, environment keys, channels, and device pairing.
- **Server inspection.** Browse files, follow logs, inspect gateway and system status, and view usage analytics and achievements. Billing is available where supported by the build and server.

### Android and connectivity

- Save multiple server connections, switch between them, and protect access with app or profile locks. Connection options include SSH tunnels, TLS and client certificates, and custom headers.
- Choose from seven theme presets or use Android dynamic colors on supported devices. Wider layouts can show a persistent sidebar next to the chat. Server-backed features depend on the gateway version, active profile, and configured providers.

## Screenshots

The gallery shows Hermes 0x21 **4.6.1** on a Pixel. The device uses German labels. The home image is cropped above the conversation previews.

| Bot Settings | Advanced chat settings |
| :---: | :---: |
| <img src="docs/screenshots/changelog-4.6.1/bot-settings.png" width="240" alt="Bot Settings with Chats, Routines and Skills" /> | <img src="docs/screenshots/changelog-4.6.1/erweiterte-einstellungen.png" width="240" alt="Chat menu opened to advanced settings" /> |

| Chat input and text size | Compact chat activity |
| :---: | :---: |
| <img src="docs/screenshots/changelog-4.6.1/chat-eingabe.png" width="240" alt="Automatic dictation sending and the chat text size slider" /> | <img src="docs/screenshots/changelog-4.6.1/chat-aktivitaet.png" width="240" alt="Compact chat activity switch in the chat settings" /> |

<p align="center">
  <img src="docs/screenshots/readme-2026-12/chat-wide.png" width="720" alt="Wide Android chat layout with the navigation sidebar beside an empty conversation" />
</p>

## Getting started

1. **Install Hermes 0x21.** It runs on Android 8.0 and newer. Check GitHub for published APKs or build a local APK using the steps below. [GitHub Releases](https://github.com/0x21co/hermes-mobile/releases) · [Build from source](#build-from-source)
2. **Prepare the Hermes host.** Use the gateway Webapp on current Hermes Agent installs and configure sign-in for access from your phone. Existing installs that still serve the legacy dashboard can use their configured dashboard URL. [Webapp authentication](https://hermesagent.com/docs/user-guide/features/webapp-auth) · [Legacy dashboard guide](https://hermesagent.com/docs/user-guide/features/web-dashboard)
3. **Connect from Android.** Open Hermes 0x21, choose **Sign in**, and enter the server URL with its port, if required. Follow the sign-in flow offered by the server. Use HTTPS for remote connections and limit plain HTTP to a trusted local network. [Connection guide](https://github.com/Hy4ri/hermes-mobile/wiki/Connecting-to-Hermes)

On the sign-in screen, **Enable comfort features** is optional. It sets the chat text size to **1.2×** and turns on **Group consecutive tool calls**, **Compact chat activity**, and **Dynamic colors**. You can adjust the settings individually later under **Settings → Chat** and **Settings → Appearance**.

The release app uses the Android package `co.hermes0x21.mobile`. The standard debug build uses `co.hermes0x21.mobile.dev` and keeps its settings separate.

## Build from source

The app is built with Kotlin, Jetpack Compose, Material 3, and Room. Use JDK 21, the Android SDK 37.1 platform, and Android Build Tools 37.0.0. Set `ANDROID_HOME` to the SDK location or configure it through Android Studio.

```sh
git clone https://github.com/0x21co/hermes-mobile.git
cd hermes-mobile
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Build and release verification are documented in the repository. [Build and test commands](AGENTS.md#build--test-commands) · [Release workflow](AGENTS.md#releasing-githubworkflowsreleaseyml)

## Contributing

See the [contribution guide](CONTRIBUTING.md) for pull requests and checks, the [design system](DESIGN.md) for UI changes, and the [changelog](CHANGELOG.md) for the differences from upstream Hermes Mobile. Security issues go through [SECURITY.md](SECURITY.md).

## Credits and license

Hermes 0x21 is independently maintained by 0x21co. It builds on Hermes Mobile by M57 (Hy4ri) and connects to Hermes Agent by Nous Research. [Upstream Hermes Mobile](https://github.com/Hy4ri/hermes-mobile) · [Hermes Agent](https://github.com/NousResearch/hermes-agent)

Hermes 0x21 is not affiliated with, endorsed by, or sponsored by Nous Research or Google. "Hermes" and "Gemini" are names of their respective owners and are used only to describe compatibility.

Copyright © 2026 0x21co. Portions copyright © 2026 M57 (Hy4ri). Licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for attribution and a statement of changes, and [THIRD_PARTY.md](THIRD_PARTY.md) for bundled components.
