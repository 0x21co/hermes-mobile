# Homie – Changelog

Homie (formerly Hermes 0x21) is an independently maintained Android fork of
[Hermes Mobile](https://github.com/Hy4ri/hermes-mobile) by M57 (Hy4ri). This changelog lists everything the fork
adds or changes compared with upstream Hermes Mobile. Upstream's own history stays in its repository.

Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versioning: [Semantic Versioning](https://semver.org/).

## [1.0.2] – 2026-12-14

- Choose a profile photo when creating a bot.
- Keep the existing photo visible in the editor and preserve it when saving other profile changes.
- Update the Gradle wrapper to 9.9.4.

## [1.0.1] – 2026-12-14

- Message menu (copy / select text) stays clear of the bot name and the composer
- Bot photos on the home screen are always round
- Repository links point at the new owner `0x21sh`

## [1.0.0] – 2026-12-14

First release as **Homie**. The app was renamed from Hermes 0x21, with a new app ID (`co.homie.app`), a new
repository (`0x21co/homie`) and new release file names. It installs next to the old app and does not update it;
version numbers start again at 1.0.

What's new since 5.1.0:

- Gemini Live voice calls with mute and barge-in
- Calls keep running with the screen off
- Haptics on taps, menus and bots
- Swipe left to delete in the Cron Inbox
- Floating chat header, text fades behind it
- Share from any app straight into a bot
- "Call ended" closes on hang-up
- Tap a message to copy or select
- Text 1.2x larger, grouped tool calls, compact activity
- New look: lighter greys, rounder menu corners

## [5.1.5] – 2026-12-14

### Added

- **Tap menu on messages.** Tapping a message offers "Copy message" and "Select text".
- **Bubble color from the bot profile.** Your own chat bubbles use the color picked in the bot profile.

### Fixed

- **Cold start on Home.** Bot photos and the last bot list are kept on disk, so the big logo and the rows show at
  once after the app is restarted. A failed photo lookup keeps the cached photo.

## [5.1.4] – 2026-12-13

### Fixed

- **Photo replaces the icon.** An uploaded bot photo now wins over the pack icon everywhere, and the chat header no
  longer flashes the stock icon while the photo loads during the home/chat transition.

### Changed

- **Haptic click on the call button.** The voice call button in the chat composer gives the same short click as the
  other buttons.

## [5.1.3] – 2026-12-13

### Fixed

- **Voice call banner.** After a normal hang-up or stop phrase the "Call ended" window closes at once. Failures still
  keep it up to explain what went wrong. The conversation still lands in the chat.

### Changed

- **Comfort settings are the default.** Chat text at 1.2x, grouped tool calls, compact chat activity and dynamic colors
  are on for new installs, and the login button that enabled them is gone. Existing installs keep their settings.

## [5.1.2] – 2026-12-13

### Fixed

- **Sharing into a bot, second part.** The share picker closed itself while it was still opening the bot's chat, which
  cancelled the step and left the app on the home screen. The chat now opens first, then the content is handed over.
- **Home logo flicker.** Returning to the home screen no longer shows the stock logo before the uploaded bot photo;
  photos are kept for the session, and the centre logo stays empty until the photo lookup finishes.
- **Voice calls in standby.** A running call keeps the gateway connection open, so the voice agent can still hand tasks
  to the chat while the screen is off.

### Changed

- **Home and chat look.** Chips, the search field and the inbox/+ buttons use a lighter gray; menus have larger
  rounded corners and the chat overflow menu sits lower.

## [5.1.1] – 2026-12-13

### Fixed

- **Sharing into a bot.** After picking a bot in the share picker, its chat now opens and the shared content lands in
  the composer. Before, the app ended up on the home screen and nothing was posted.

## [5.1.0] – 2026-12-13

### Added

- **Gemini Live voice calls.** Talk to an agent hands-free from the chat. A call pill in the composer starts and ends
  the call, shows the live transcript, and supports mute and barge-in (speaking interrupts the reply). The call keeps
  the microphone open with the screen off through a foreground service of type `microphone`. Configure it under
  **Settings → Voice call**. The app never holds a vendor API key: the Hermes server mints a single-use token per call.
  Requires a Hermes server that exposes the `api/audio/voice-live/*` routes.
- **Swipe to delete in the Cron Inbox.** Swipe an item to the left to delete it. Running items show feedback instead of
  being removed.
- **Haptic feedback** on taps, menus, home bots and Bot Settings (switchable under Settings → General).
- **Floating chat header.** The header floats above the conversation, and chat text fades out behind it while you scroll.

### Changed

- Merged upstream Hermes Mobile 5.0.1 (widget sizing and session picker fixes, Custom theme integrated into the theme
  presets, extended gateway contract checks). The gateway contract snapshot now uses upstream's REST route list.
- The app's own name replaces "Hermes Mobile" in all screens and strings. The support button now opens this project's
  GitHub page, and the About page, privacy policy, security policy and store text point to this repository.
- New strings of this fork are translated into Arabic, Chinese (Simplified and Traditional), English, French, German,
  Indonesian, Italian, Japanese, Korean, Lithuanian, Portuguese (Brazil), Russian and Spanish.
- Internal: the home screen code was renamed from `ui/grok` to `ui/home`.
- The model picker stays between *Attach* and *Voice call* in the composer.
- Dependency updates: Coil 3.7.0 (Kotlin stays on 2.4.21, the version upstream uses and CodeQL supports).
- Debug builds can be installed over the release app (`-PinstallOverRelease=true`), and release candidates build on
  `release/**` branches for quick on-device testing.

### Fixed

- Creating a group chat sent incomplete member rows.
- The chat froze after scrolling up during a running answer.
- The Cron Inbox delete button and the feedback for running items.
- Gemini Live UI paths now go through the guarded wrappers, and the call engine compiles cleanly on all variants.

## [5.0.x] – 2026-12-12

### Added

- **Share into Hermes with a bot picker.** Sharing text or files from another app lets you choose the target agent.
  The picker respects the app lock (#1604).
- **Chats waiting for a reply** appear in the Cron Inbox.
- **Group chats** moved to an icon in the bottom bar of the home screen.
- **Bot Settings** now also consolidates profile and group navigation.
- Merge of upstream Hermes Mobile 5.0.0.

### Changed

- The model picker lives in the composer toolbar. The chat header shows only the bot, and **Bot Settings** is back in
  the overflow menu.
- Locked navigation is preserved while the app lock is active, and the bot name takes priority over other header items.

### Fixed

- Launcher shortcuts resolve to the correct app variant (#1602).
- The share picker is localized for Arabic.
- The chat list stays available inside Bot Settings.

## [4.6.1] – 2026-12-11

### Home, agents and search

- **New home screen.** The default agent is shown large in the centre. Other agents follow with a message preview and
  the time of their last activity. Tapping one opens its most recently used chat (not the pinned one). **+** creates an
  agent.
- **Agent icons.** 18 motifs in three sets can be assigned permanently. The avatar editor also accepts your own photos
  and pet avatars. Small icons on the home screen tilt and blink now and then. The large default image and the round
  header icons stay still.
- **Activity at a glance.** Three pulsing dots show that an agent is working, replacing the earlier avatar glow.
- **Chat search.** The bottom search bar searches the chats of all accessible agents on the server, showing up to five
  matches per agent with a text snippet. Full histories are never loaded onto the phone.
- **Cron Inbox on home.** An orange dot marks unread results across the agents of the current connection. The agent
  name in the inbox switches the profile. Entries belong to their agent profile.

### Bot Settings and chat menu

- **Bot Settings** in the chat overflow menu: **Chats** (up to 25 recent conversations), **Routines** (the agent's
  schedules) and **Skills** (its profile's skills). Failed bot saves are now reported instead of swallowed.
- **Advanced settings** groups in-chat search, timeline, session integrations, chat export, chat management, *Keep
  screen on* and *Stay connected in background*. Switching connection stays on the first menu level.
- Switch between an agent's chats from the overflow menu.

### Reading, writing and dictation

- **New chat look.** Dark styling, solid blue user bubbles and a more compact composer carry the home screen style into
  the chat. The model can be selected directly in the chat, per bot.
- **Finer text size.** **Settings → Chat → Reading & typography** adjusts the size in small steps (1.0×, 1.1×, 1.2×,
  1.3× and between).
- **Compact chat activity.** An optional switch hides thinking and routine tool steps. Questions and approvals stay
  visible. Successful terminal and code output collapses after it finishes, in both views.
- **Send dictation automatically.** An optional switch (Settings → Chat → Input & streaming) sends finished microphone
  text right away when the composer is empty. It is off by default.
- Comfort settings are available on the sign-in screen.

### Performance and reliability

- Smoother chat switching, loading and scrolling during streaming; fewer recompositions on unrelated state changes.
- Optional RPC errors from older servers (`session.usage`, context breakdown) stay quiet instead of surfacing.
- Fixed: image uploads failing because of an inverted bounds check on image references.
- Fixed: tapping outside the navigation drawer now closes it.
- Fixed: the text selection toolbar leaked `MainActivity`.
- Fixed: bot icons are restored after the gateway starts.

### Distribution

- The app is named **Hermes 0x21**, uses the package `co.hermes0x21.mobile` and its own launcher icon. It installs next
  to Hermes Mobile; both keep separate connections and settings. The in-app update check follows this repository's
  releases.
- Removed the Play testing banner and the previous Grok-style chat entrance.

[5.1.4]: https://github.com/0x21co/hermes-mobile/releases/tag/v5.1.4
[5.1.3]: https://github.com/0x21co/hermes-mobile/releases/tag/v5.1.3
[5.1.2]: https://github.com/0x21co/hermes-mobile/releases/tag/v5.1.2
[5.1.1]: https://github.com/0x21co/hermes-mobile/releases/tag/v5.1.1
[5.1.0]: https://github.com/0x21co/hermes-mobile/releases/tag/v5.1.0
