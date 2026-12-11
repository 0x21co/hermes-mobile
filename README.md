<h1 align="center">Hermes Mobile</h1>
<p align="center"><strong>Native Android companion app for your Hermes AI agent — chat-first, bot-centric, self-hosted.</strong></p>

<div align="center">
  <br>
  <img src="https://img.shields.io/badge/Android-34DDDD?style=for-the-badge&logo=android&logoColor=black" alt="Android"/>
  <img src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose"/>
  <img src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin"/>
  <img src="https://img.shields.io/badge/Material%20You-6750A4?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material You"/>
  <br><br>
</div>

<p align="center">
  <a href="https://github.com/0x21co/hermes-mobile/releases/latest"><img src="https://img.shields.io/github/v/release/0x21co/hermes-mobile?color=6750A4&label=Latest%20Release&logo=github" alt="Latest Release"></a>
  <img src="https://img.shields.io/github/actions/workflow/status/0x21co/hermes-mobile/android.yml?branch=main&label=CI&logo=githubactions" alt="CI">
  <img src="https://img.shields.io/badge/license-Apache--2.0-blue" alt="License: Apache-2.0">
  <img src="https://img.shields.io/badge/minSdk-26-brightgreen" alt="minSdk 26">
</p>

---

## Overview

Hermes Mobile is a native Android companion for your [Hermes Agent](https://hermes-agent.nousresearch.com). It connects to the Hermes dashboard over its REST API and WebSocket gateway, so the dashboard must run on a host your phone can reach.

This project builds on the open-source [Hy4ri/hermes-mobile](https://github.com/Hy4ri/hermes-mobile) codebase and takes its product direction toward a calm, chat-first home screen, expressive bot identity, and fast, readable conversation views — a personal-assistant feel rather than a control panel.

That visual direction does not mean giving up the broader Hermes portfolio. Chat, sessions, tools, cron jobs, skills, plugins, models, providers, channels, Kanban, analytics, and the rest of the gateway-backed controls remain part of the app.

> **Status:** early-stage fork in active development. Features are being reshaped; expect changes.

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/readme-2026-12/home.png" width="240" alt="Hermes Mobile home screen" />
  <img src="docs/screenshots/readme-2026-12/plugins.png" width="240" alt="Hermes Mobile plugins screen" />
</p>

---

## Features

- Chat with your agent (including an animated in-chat companion synced with your gateway). History is stored locally in Room, and notifications support inline replies.
- Enable **Notify when a cron job completes** for cron results on the selected profile while the app stays connected in the background.
- Manage profiles, skills, plugins, toolsets, and model/provider selections.
- Choose from a set of bot icons when creating a bot or via **Bots → Edit → Change icon**. Hidden bots keep their icons, and bots without a pool icon use their server avatar.
- Stream and filter live logs, manage cron jobs, edit environment keys, test webhooks, and monitor processes.
- Check the WebSocket connection, MCP servers, messaging channels, and OAuth providers.
- Manage tasks on Kanban boards, track agent milestones, and browse session history.
- Long-press the app icon for New Chat, History, and recent conversations (launcher support required).
- See usage analytics and manage billing or subscriptions.
- Pick one of seven theme presets or Material You dynamic colors on supported devices.

---

## Quick start

Releases are coming. Until then, build from source:

1. On the Hermes host, start the dashboard so your phone can reach it:

   ```bash
   hermes dashboard --host 0.0.0.0
   ```

   The dashboard asks for a login when it listens beyond localhost. Set it up with the [Hermes Web Dashboard guide](https://hermes-agent.nousresearch.com/docs/user-guide/features/web-dashboard#usernamepassword-provider-no-oauth-idp).
2. Build a debug APK (JDK 21+ and an Android SDK required):

   ```bash
   git clone https://github.com/0x21co/hermes-mobile.git
   cd hermes-mobile
   ./gradlew assembleDebug
   ```

3. Open the app, tap **Sign in**, enter the dashboard host and port, and log in.

The fork installs as `co.hermes0x21.mobile` and can coexist with upstream Hermes Mobile. Android keeps each app’s settings and credentials separate.

Use HTTPS when the dashboard is reachable outside your local network. Plain HTTP does not encrypt the connection.

For connection setups (token login, SSH tunnels, TLS/mTLS), the [upstream wiki](https://github.com/Hy4ri/hermes-mobile/wiki) is still the best reference — most of it applies to this fork unchanged.

---

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) for the branch workflow, code style, and the PR checklist. Conventions and architecture are in [AGENTS.md](AGENTS.md), visual and interaction rules in [DESIGN.md](DESIGN.md).

---

## Credits & License

This project is a fork of [Hy4ri/hermes-mobile](https://github.com/Hy4ri/hermes-mobile) by M57 (Hy4ri), used under the [Apache License 2.0](LICENSE). Huge thanks for the excellent foundation. Modified files are marked as changed.

It connects to [Hermes Agent](https://github.com/NousResearch/hermes-agent) by [Nous Research](https://nousresearch.com) — not affiliated with, endorsed by, or associated with Nous Research or M57 (Hy4ri).

Copyright © 2026 0x21co. Portions Copyright © 2026 M57 (Hy4ri).

Licensed under the Apache License, Version 2.0. See the [LICENSE](LICENSE) file for details.
