# FORK.md — Hermes 0x21

Bewusste Abweichungen dieses Forks vom Upstream (`Hy4ri/hermes-mobile`).
Bei jedem Upstream-Merge: Punkt für Punkt prüfen, dass nichts verloren geht.

## Remotes & Sync-Stand

- `upstream` = Hy4ri/hermes-mobile, `origin` = 0x21co/hermes-mobile
- Letzter Sync-Stand: Tag `fork-sync-v5.0.1` (nach jedem Merge neuen Tag `fork-sync-vX.Y.Z` setzen)
- `git rerere` ist aktiviert (gelöste Konflikte werden wiederverwendet)

## Merge-Regeln

1. Immer mergen (kein Rebase), Branch `chore/merge-upstream-X.Y.Z`, PR gegen `main`.
2. Konflikte: Fork-Layout und Fork-Features behalten, neue Upstream-Logik/Bugfixes einbauen.
3. Vorab: `git diff --stat fork-sync-vOLD..upstream/main` und Überschneidungen mit
   `comm -12 <(git diff --name-only fork-sync-vOLD upstream/main | sort) <(git diff --name-only fork-sync-vOLD HEAD | sort)`.
4. Nach dem Merge: `git diff fork-sync-vOLD HEAD -- <Hotspot-Dateien>` auf stille Verluste prüfen.
5. Neue Fork-Features in eigene Dateien; in Upstream-Dateien nur kleine Einhängepunkte.

## Hotspots (Upstream-Dateien mit starken Fork-Änderungen)

`ui/chat/ChatScreen.kt`, `ui/chat/ChatViewModel.kt`, `ui/bots/BotsViewModel.kt`, `ui/bots/BotsScreen.kt`,
`ui/bots/EditBotBottomSheet.kt`, `ui/cron/CronInboxContent.kt`, `ui/cron/CronJobsScreen.kt`,
`ui/cron/CronJobsViewModel.kt`, `ui/common/BotAvatar.kt`, `ui/common/HermesScaffold.kt`,
`Navigation.kt`, alle `res/values*/strings.xml`.

## Fork-Features (Checkliste)

### Home / Bots
- [ ] Bot-Home (`ui/home/BotHome.kt`): Bot-Liste, Suche in Bot-Chats, Gruppenchats als Icon in der unteren Leiste
- [ ] Aktive Bots auf Home (Avatar-Glow, drei animierte Punkte), wartende Chats im Inbox
- [ ] Bot-Icons: animierte/persistente exklusive Icon-Packs, größere Augen, Foto-Upload und Pet-Auswahl im Avatar-Editor
- [ ] Bot-Settings: Profil- und Gruppennavigation konsolidiert, im Chat-Menü erreichbar
- [ ] Share-Intent: Bot auswählen beim Teilen nach Hermes
- [ ] Launcher-Icon (Hoodie-Character)

### Cron Inbox
- [ ] Cron Inbox auf Home, Outlined-Icon, Swipe-links zum Löschen

### Chat
- [ ] Schwebender Chat-Header (nur Bot-Name), Text blendet hinter der Leiste aus
- [ ] Modell-Picker in der Composer-Toolbar
- [ ] Feinere Schriftgrößen-Stufen, kompakter Aktivitätsmodus, abgeschlossene Terminal-Ausgabe ausgeblendet
- [ ] Diktat mit automatischem Senden
- [ ] Haptisches Feedback in Menüs, Home, Bot Settings
- [ ] Komfort-Einstellungen im Login-Screen

### Gemini Live (Voice)
- [ ] `data/voice/gemini/*` (CallManager, Session, Support, Transcript, Preview)
- [ ] `ui/bots/BotVoiceDialog.kt`, `ui/chat/components/VoiceCallControls.kt`
- [ ] Voice-live REST-Routen + `voice-live`-Kontext bei `prompt.submit`
- [ ] Phone-Button im Composer startet Gemini Live

### i18n
- [ ] Fork-Strings in 12 Locales übersetzt (Ziel: in `strings_fork.xml` auslagern)

## Backlog (Konfliktreduzierung)

- [ ] `ChatScreen.kt`: Fork-Teile in eigene Composables/Dateien auslagern
- [ ] Fork-Strings pro Locale in `strings_fork.xml` trennen
- [ ] Allgemein nützliche Fixes als PR an Upstream schicken
