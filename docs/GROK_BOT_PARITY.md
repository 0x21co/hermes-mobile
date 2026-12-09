# Grok-Bot-Funktionsparität — Bestandsaufnahme

Stand: 2026-12-09. Diese Bestandsaufnahme vergleicht den tatsächlichen Code in
`hermes-mobile` (nicht die Absicht aus Issues/PRs) mit dem Produkt-Prompt
„Entwicklungsprompt: Android-Chat-Client „Hermes Bot"" (Version 1.0,
2026-12-09). Jede Aussage ist an konkrete Dateien/Klassen/RPC-Methoden
gebunden, die tatsächlich gelesen wurden.

## 1. Kurzüberblick

Die App hat bereits eine solide Grundlage für Punkt 1–3 und 10 der Spezifikation:
persistente Bots mit Avatar/Titel/Beschreibung (`BotsScreen.kt`,
`BotsViewModel.kt`), Gruppen-Chats auf Basis gehosteter Multi-Bot-Räume
(`groups.*`-RPCs, `ui/bots/group/`), ein granulares Modell-System mit
Pinning/Usage-Anzeige (`ui/model/`) und ein Approval-System mit
Allow-once/Always/Deny-Karten (`SandboxApprovalCard.kt`, `SystemBubble.kt`).
Skills und Cron-Routinen existieren als eigenständige REST-gestützte Screens
(`ui/skills/`, `ui/cron/`), aber ohne die vom Spec geforderte strukturierte
6-Felder-Form bzw. ohne Bot-Besitz/50er-Limit/Timezone-aus-Settings. Eine
**separate, aktuell unfertige Umbau-Baustelle** ("Grok"-Skin: `ui/grok/GrokHome.kt`,
`ui/chat/components/GrokChatEntrance.kt`, `theme/GrokBotScheme.kt`, plus Diffs in
`ChatScreen.kt`, `ComposerToolbar.kt`, `ComposerPalette.kt`, `UserBubble.kt`,
`Navigation.kt`, `NavigationController.kt`, `NavigationKeys.kt`) liefert laut
`git status` ausschließlich eine visuelle/Navigations-Überarbeitung (dunkles
Grok-Farbschema, Home-Screen mit zentralem Default-Bot, Chat-Entrance mit
Starter-Prompts) — **keine neue Backend-Funktionalität**. Diese Arbeit sollte
nicht mit echtem Fortschritt bei Skills/Approvals/Drafts verwechselt werden.
Global fehlen: Draft-Karten, eine strukturierte Skill-Erstellung mit den
sechs Pflichtfeldern, eine 5-Kategorien-Suche, und eine klare Routine-Besitz-
Zuordnung pro Bot.

## 2. Status je Spec-Punkt

### 1. Bots als persistente Teammates — 🟡 teilweise

**Vorhanden:**
- Bot-Liste mit Avatar, Name/Titel, letzter Nachrichtenauszug, Zeitstempel:
  `app/src/main/java/com/m57/hermescontrol/ui/bots/BotsScreen.kt` (`BotCard`,
  Zeilen 494–614), gespeist von `ProfileInfo.canonical_session?.preview` /
  `last_active`.
- „+"-Button → `CreateBotDialog.kt`: Name, Titel, Beschreibung, Avatar-Form,
  Avatar-Farbe (Palette), Bild-Upload (`BotPetAvatarPickerDialog.kt` für
  Pet-Avatare) oder eigenes Bild (`imageUrl`).
- Gruppen (2–6 Bots) über `CreateGroupChatDialog.kt` (erzwingt `selectedBots.size >= 2`,
  aber **kein Maximum von 6** — `isValid = selectedBots.size >= 2 && ...` in Zeile 52).
- Bot-Profil bearbeiten: `EditBotBottomSheet.kt` — Titel, Beschreibung, Avatar
  Form/Farbe/Bild editierbar; aufgerufen über den Stift-Button auf der
  `BotCard`, **nicht** über Antippen des Namens im Chat-Header (Spec verlangt
  Öffnen über den Chat-Header-Namen — dafür wurde keine entsprechende
  Navigation gefunden).
- @-Mention eines Bots im Composer: `ChatInputPolicy.kt`
  (`extractMentionQuery`, `applyMention`, Zeilen 76–101).
- Reply auf einzelne Nachrichten: `ReplyErrorCard` in `ChatScreen.kt` (Zeilen
  1169–1180) — Fehlerpfad für gescheiterte Replies ist vorhanden, was auf
  eine funktionierende Reply-Funktion hindeutet.
- "Reaktionen": `ReactionHeartsOverlay` in `ChatScreen.kt` (Zeile 1232–1236) —
  laut Kommentar „purely cosmetic — fades out", also ein Doppel-Tap-Herz-Effekt,
  **keine persistenten, pro Nachricht gespeicherten Emoji-Reaktionen** wie im
  Spec gemeint.

**Fehlt / nicht verifiziert:**
- Hartes 6er-Limit für Gruppenmitglieder.
- Bot-Profil-Öffnen per Tap auf den Namen im Chat-Header.
- Thread-Funktion für Nebenthemen innerhalb einer Bot-Konversation (nicht gefunden;
  `SESSION_BRANCH`/`SESSION_BRANCH_WHOLE` in `RpcMethods` könnten als Basis dienen,
  sind aber als Branch/Fork, nicht als Chat-Thread, implementiert).
- Mention einer Routine im Chat (nur Bot-Mentions in `ChatInputPolicy.kt` gefunden).

### 2. Briefing per Chat statt Formular — ✅ vorhanden

**Vorhanden:**
- Bots werden ohne Pflicht-Formular erstellt: `CreateBotDialog` erzeugt beim
  Anlegen lediglich einen Namen + eine generierte "Soul" (`composeBotSoul()`
  in `BotsViewModel.kt`, Zeilen 737–752) und schreibt alles direkt per Chat-
  unabhängigem RPC (`PROFILES_CONFIGURE`). Dauerhafte Anweisungen landen im
  Bot-"Soul"/Memory über `wsClientConfigureBot(..., soul = ...)`.
  Einmalige Chat-Anfragen laufen normal über `PROMPT_SUBMIT`. Das deckt den
  Kern der Spec-Anforderung ab (kein Pflicht-Setup-Screen vor dem ersten Chat).

### 3. Skills und Routinen — 🟡 teilweise, größte strukturelle Lücke

**Skills — vorhanden:**
- Eigener Screen `app/src/main/java/com/m57/hermescontrol/ui/skills/SkillsScreen.kt`
  mit zwei Tabs: „Installed" und „Hub" (Marktplatz-Suche/-Scan/-Install über
  `ApiClient.hermesApi.searchSkillsHub/installHubSkill/scanHubSkill`).
- Manuelles Bearbeiten in der App: `SkillEditorDialog.kt` — **aber nur als
  freier Markdown-Volltext-Editor** (`OutlinedTextField` über den gesamten
  Skill-Inhalt), keine strukturierte Eingabe der sechs Pflichtfelder
  (wann einsetzen / Inputs/Zugriffe / Ablauf / Validierung / Rückgabeformat /
  Freigabe-Bedarf). Die sechs Felder existieren nirgends als eigene
  UI-Komponenten oder Datenmodell-Felder in `data/model/` — vermutlich sind
  sie, falls überhaupt vorhanden, nur Freitext-Abschnitte innerhalb des
  Markdown-Inhalts.
- Skill-Lock/Sperren pro Profil (`SkillsViewModel.lockSkill`, `LockSkillRequest`)
  und Enable/Disable-Toggle (`toggleSkill`).
- **Kein Bot-Besitz-Feld sichtbar**: `Skill`-Datenmodell wird nicht mit einem
  Profil/Bot-Namen assoziiert angezeigt — Skills wirken global/pro aktiver
  Verbindung, nicht klar "pro Bot" zugeordnet wie im Spec gefordert.
- „/" Referenzierung im Chat: nicht verifiziert in dieser Untersuchung
  (`SLASH_EXEC` RPC existiert, aber ob Skills darüber adressierbar sind, wurde
  nicht geprüft).
- Skills laufen komplett über REST (`ApiClient.hermesApi.getSkills/...`), **nicht**
  über RPC/`RpcMethods` — es gibt keinen `RpcMethods.SKILL_*`-Eintrag.

**Routinen (Cron) — vorhanden:**
- `app/src/main/java/com/m57/hermescontrol/ui/cron/CronJobsScreen.kt` +
  `CronJobsViewModel.kt`: Name, Cron-Schedule (Freitext + Blueprint-Picker),
  Prompt, Deliver-Ziel, Skills-Liste (Freitext, zeilenweise), Model/Provider/
  Base-URL/Script/Workdir, **Timezone als freies Textfeld** (`state.timezone`,
  `cron_edit_field_timezone`) — **nicht aus den App-Settings übernommen/
  vorbefüllt**, kein zentraler App-Settings-Timezone-Wert gefunden.
- Active/Pause-Switch: `viewModel.pauseCronJob(id)` / `resumeCronJob(id)`
  über REST (`ApiClient.hermesApi.pauseCronJob/resumeCronJob`), UI-Icons
  `Icons.Filled.Pause`/`PlayArrow` in `CronJobsScreen.kt` (Zeilen 351–381).
- Run-Status mit Badges: `CronJobDisplayState.kt` kennt `ACTIVE/PAUSED/
  COMPLETED/ERROR`; zusätzliche Status-Badges für `blocked_config` und
  `no_change` sowie einen "Dispatch error"-Badge (`last_fire_error`) in
  `CronJobsScreen.kt` (Zeilen 264–296). Ein Run-Detail-Dialog zeigt
  `last_run_at`, `last_error`, `last_fire_error.detail/at`, Timezone, Grace-
  Minuten, Catch-up-Policy (Zeilen 432–520) — **das deckt "Run History mit
  Fehlergrund" ab, allerdings nur für den letzten Lauf, nicht als Liste
  mehrerer vergangener Läufe** (keine `List<Run>`-Historie gefunden, nur
  Singular-Felder `last_run_at`/`last_status`/`last_error` auf `CronJob`).
- Löschen per Formular: `requestDeleteJob`/`confirmDeleteJob` mit
  Bestätigungsdialog.
- Löschen/Bearbeiten per Chat-Prefix ("Set up a routine to …"): **nicht
  gefunden** — es gibt keinen Hinweis auf eine Chat-Text-Erkennung für
  Routinen-Erstellung; nur das direkte Formular (`CronJobEditorDialog`).
- **Kein 50-pro-Bot-Limit** als Konfigurationswert gefunden (`CronJobsViewModel`
  prüft keine Obergrenze beim Erstellen).
- **Keine klare 1:1-Zuordnung Routine→Bot**: Cron-Jobs werden pro
  `DataScope`/aktives Profil geladen (`ApiClient.hermesApi.getCronJobs()`),
  aber die Spec verlangt, dass jede Routine im Profil ihres Bots vollständig
  editierbar ist (siehe Punkt 11) — aktuell ist der Cron-Screen ein globaler
  Screen, keine Unteransicht im Bot-Profil.
- Serverseitiges Weiterlaufen bei geschlossener App: architektonisch plausibel
  (Server-seitige Cron-Engine, App ist nur Client), aber nicht separat
  verifizierbar aus dem Mobile-Code.

### 4. Group Chats / Multi-Bot-Koordination — ✅ weitgehend vorhanden

**Vorhanden:**
- Vollwertiges "Hosted Rooms"-Feature: `app/src/main/java/com/m57/hermescontrol/ui/bots/group/`
  (`GroupChatScreen.kt`, `GroupChatViewModel.kt`, `HostedRoomsScreen.kt`,
  `HostedRoomsViewModel.kt`, `HostedRoomMembersDraft.kt`, `HostedRoomPolling.kt`).
- RPC-Backbone: `GROUPS_CAPABILITIES/LIST/STATE/CONTEXT/MEMBERS_UPDATE/LOG/
  SEND/STOP/RETRY/APPROVE` in `RpcMethod.kt` (Zeilen 685–753), typisierte
  Receipts `HostedSendReceipt`, `HostedStopReceipt`, `HostedRetryReceipt`,
  `HostedApproveReceipt` in `data/ws/`.
- Mitglieder-Verwaltung: `HostedRoomMembersDialog.kt`, `GROUPS_MEMBERS_UPDATE`.
- Freigabe-Pfad direkt im Gruppen-RPC-Set (`GROUPS_APPROVE`) — der Nutzer
  bleibt Endpunkt der Freigabe, wie gefordert.
- Lokale Gruppen-Verwaltung ohne Hosted-Backend: `BotsViewModel.createGroupChat/
  disbandGroupChat` schreibt Gruppen-Metadaten direkt in `hermes-bots-groups`
  UI-Meta via `PROFILES_CONFIGURE` — ein zweiter, einfacherer Gruppenpfad neben
  den Hosted Rooms.

**Fehlt:**
- Explizite Kontext-Weitergabe/Task-Ownership zwischen Bots im UI nicht separat
  geprüft (vorhanden als `GROUPS_CONTEXT`-RPC, aber UI-Darstellung nicht
  verifiziert).

### 5. Approval-System — 🟡 teilweise

**Vorhanden:**
- Freigabekarten mit Allow once / Always allow / Deny:
  `app/src/main/java/com/m57/hermescontrol/ui/chat/SandboxApprovalCard.kt`
  (Zeilen 37–134) und `SystemBubble.kt` (Zeilen 187–279, inkl. Bestätigungs-
  Dialog "Always allow this command?" vor permanentem Allow).
  RPCs: `APPROVAL_PENDING`, `APPROVAL_RECEIVED`, `APPROVAL_RESPOND` in
  `RpcMethod.kt` (Zeilen 224–245); `WsMethods.APPROVAL_RECEIVED`-Kommentar
  (Zeile 79–80) bestätigt: der Client meldet "card is on screen, so its
  timeout clock starts" — **der Server führt also bereits einen
  Timeout-Mechanismus**, aber die App zeigt keinen Countdown/Ablauf-Hinweis an
  (nicht gefunden).
- Freigaben für Hosted-Group-Aktionen: `GROUPS_APPROVE`.
- Connector-/Tool-Policy: `CONNECTORS_POLICY_GET`/`CONNECTORS_POLICY_SET`
  (`ConnectorsPolicyGetParams`/`ConnectorsPolicySetParams` in
  `data/ws/contract/Connectors.kt`, Zeilen 58–67) — ein generisches
  Policy-`JsonObject` pro Connector, mit `expected_revision` (CAS). Das ist die
  einzige im Code gefundene Form eines "Auto-Review-Regelwerks", aber pro
  Connector/Tool, **nicht** als zentrales "Ask first"-Regelwerk mit
  Konfliktauflösung ("strengere Regel gewinnt") — eine solche Konfliktlogik
  wurde im Mobile-Code nicht gefunden (sie könnte serverseitig liegen).

**Fehlt:**
- **Draft-Karten** (Vorschau + Senden/Discard für ausgehende Bot-Nachrichten/
  E-Mails/Posts) — keine Entsprechung gefunden (kein `DraftCard`, kein
  `draft`-Flag in Chat-Message-Modellen durchsucht).
- Pro-Bot abschaltbare Drafts — nicht vorhanden, da Drafts selbst fehlen.
- Sichtbarer 10-Minuten-Ablauf-Countdown für Routinen-Approvals.
- Explizite "aufklappbare" Detailansicht der Approval-Karte mit
  Empfänger/Inhalt/Ziel wurde nicht im Detail geprüft (nur grundlegende
  Felder in `SandboxApprovalCard`).

### 6. Anhangs- und Medien-Flow — ✅ weitgehend vorhanden

**Vorhanden:**
- Text-Composer mit Diktat: `SpeechInputHelper.kt` (Android Speech-Recognizer-
  Intent, editierbar vor Senden, da Transkript ins Eingabefeld geschrieben wird).
- Datei-Upload: `FILE_ATTACH`-RPC (`data.attach`-Flow), Datei-Picker in
  `ChatMediaDelegate.kt`.
- Bild-Upload/Kamera: `IMAGE_ATTACH_BYTES` / `IMAGE_ATTACH`-RPCs.
- Voice Memos (Hold-to-talk): `VoiceNoteRecorder.kt` (MPEG-4/AAC-Aufnahme),
  `ChatViewModel.sendVoiceNote()` (Zeilen 4229–4284) lädt die Aufnahme über
  den Dashboard-STT-Relay hoch (`POST /api/audio/transcribe`,
  `VoiceNoteRepository`) und liefert ein Transkript — **der Bot antwortet
  textuell**, eine eigene Voice-Memo-Antwort des Bots wurde nicht gefunden.
- Mic-Hold-UI direkt im Composer: `ComposerToolbar.kt` (`onMicHoldStart/End/
  Cancel/Lock`, `isRecordingVoice`, `isVoiceNoteLocked`).

**Fehlt / unklar:**
- Bot-seitige Sprach-Antwort (nur Text-Antwort auf Voice-Memo verifiziert).

### 7. Live-Arbeit sichtbar machen — 🟡 teilweise

**Vorhanden:**
- Tool-Aktivität, Datei-Erstellung, Rückfragen als separate Ereigniskarten im
  Transkript: `FullBleedToolRow.kt`, `ExpandedToolContent.kt`,
  `CodeTerminalCard.kt`, `DiffViewCard.kt`, `CodeBlockCard.kt`,
  `SubagentInspectionSheet.kt` — reichhaltiges Set aufklappbarer Tool-/
  Subagent-Karten im Chat-Transkript.
- Remote-Fernzugriff: `SshTunnelButton.kt` + `data/tunnel/SshTunnelController.kt`
  (SSH-Tunnel zum Gateway) — das ist die technische Grundlage für "laufende
  Serverarbeit live ansehen", aber es handelt sich um einen SSH-Tunnel-Aufbau
  für Terminal-/Port-Zugriff, nicht um eine dedizierte "Take over"-UI im Chat.

**Fehlt:**
- Keine "Take over"-Funktion mit Rückgabe-Button ("Ich bin fertig") im
  Chat-Kontext gefunden (keine Treffer für "take over"/"handback" im gesamten
  `ui/`-Baum).
- Kein explizites Mapping auf Port 10443 im Mobile-Code gefunden (Prüfung via
  Grep ergab keinen Treffer) — die Kopplung ans Remote-Gateway dürfte über die
  Server-URL-Konfiguration erfolgen, nicht über einen hartkodierten Port.

### 8. Globale Suche & Navigation — ❌ fehlt (nur Teil-Suchen)

**Vorhanden, aber fragmentiert:**
- Bot-/Gruppen-Suche: `BotsViewModel.displayProfiles`/`displayGroups`
  (Namensfilter in `BotsScreen.kt`).
- Session-/Verlaufs-Suche: `SessionsViewModel.kt` + `SessionSearchFormatting.kt`
  + `SearchResultCard.kt`, gestützt auf REST `ApiClient.hermesApi.searchSessions`.
- In-Chat-Volltextsuche über die aktuelle Konversation:
  `ChatSearchController.kt`/`ChatSearchDelegate.kt` (`SearchResult`,
  `MAX_SEARCH_MATCHES`).
- Skill-Hub-Suche: `SkillsViewModel.searchHub()`.

**Fehlt:**
- **Eine einzige Such-UI über die fünf Kategorien Messages/Bots/Groups/Files/
  Routines existiert nicht.** Jede Kategorie hat ihre eigene, isolierte
  Such-Implementierung; es gibt keinen gemeinsamen Endpunkt/Screen, der über
  alle fünf gleichzeitig sucht.

### 9. Settings (App-weit) — 🟡 teilweise

**Vorhanden:**
- Account/Server: `ui/settings/ConnectionsPage.kt`, `ConnectionSection.kt`,
  Gateway-URL/Server-Trust (`ServerTrustSection.kt`), Client-Zertifikate
  (`ClientCertificatesPage.kt`).
- API-Keys: separater Screen `ui/keys/KeysScreen.kt` +
  `KeysViewModel.kt` — verwaltet Umgebungsvariablen/API-Keys serverseitig
  (`EnvVarConfig`, `EnvVarRevealRequest`, `EnvVarUpdate`) mit Reveal/Edit/
  Delete/Reset — das deckt den Spec-Punkt „API-Keys" ab, allerdings als
  eigener Screen, nicht als Unterseite von „Account/Server".
- Theme: `AppearanceSection.kt`, preset-basiertes Theme-System
  (`THEMES.md`, 7 Presets + Dynamic Color).
- Benachrichtigungen: `ConnectorPushSection.kt` (UnifiedPush-Konfiguration),
  aber **keine Pro-Bot-Benachrichtigungseinstellung** gefunden (nur
  globale Push-Einstellungen).
- Datenspeicherung/Privatsphäre: `ui/settings/SettingsVaultViewModel.kt` +
  `VaultSection.kt`/`VaultEdit.kt` (Credential-Vault), `privacy.html` in `docs/`.

**Fehlt:**
- **Zeitzone als zentrale App-Einstellung** — es gibt kein
  `TimezoneSection.kt` / keinen Zeitzonen-Eintrag unter `ui/settings/`; die
  Cron-Job-Editor-Zeitzone ist ein isoliertes Freitextfeld pro Job
  (`CronJobEditorState.timezone`), nicht aus einer globalen Einstellung
  vorbefüllt.
- **Auto-Review-Defaults** als eigener Settings-Abschnitt — nur die
  Connector-Policy (`CONNECTORS_POLICY_GET/SET`) existiert, erreichbar
  vermutlich nur über den Connectors-Screen, nicht als "Auto-Review Defaults"
  in den App-Settings.
- Pro-Bot-Benachrichtigungen (siehe oben).

### 10. Modellauswahl pro Bot (Hermes-Erweiterung) — ✅ UX-Integration ergänzt, Nutzungszähler offen

**Update:** Model-Dropdown im Bot-Profil und Modell-Label im Chat-Header
wurden ergänzt (siehe Abschnitt 4, M2). Der folgende Befund beschreibt den
Stand davor und bleibt für den Nutzungszähler-Punkt relevant.

**Vorhanden:**
- Globaler Model-Screen `ui/model/ModelScreen.kt` mit Provider-Liste
  (Gemini/API-Key, Grok/OAuth, weitere), Capability-Anzeige
  (`ModelCapabilitySummary.kt`), Pinning (max. 15 Modelle,
  `ModelViewModel.MAX_PINNED_MODELS`), Nutzung/Quota pro Provider
  (`ProviderUsageChip.kt`: "Limited"/"Low quota"-Badges aus
  `ProviderUsageStatus`).
- **Modell ist tatsächlich pro Bot (Profil) speicherbar**:
  `ModelViewModel.selectModel(providerSlug, modelName)` ruft
  `ApiClient.hermesApi.updateProfileModel(activeProfileName, ...)` —
  das Modell wird also pro aktivem Profil/Bot persistiert, Name/Memory/
  History bleiben über den Wechsel hinweg erhalten (serverseitig, da nur
  das Modellfeld des Profils geändert wird).
- In-Session-Hot-Swap: Kommentar in `ModelPickerDialog.kt` (Zeile 56–58)
  verweist auf "`/model` hot-swap (issue #589)" — der gleiche Picker wird
  laut Kommentar auch für einen Session-Slash-Command verwendet.

**Fehlt:**
- **Kein Model-Dropdown direkt im Bot-Profil** (`EditBotBottomSheet.kt`
  enthält kein Modell-Feld) — die Modellwahl ist ausschließlich über den
  separaten, globalen `ModelScreen` erreichbar, nicht integriert in die
  "Bot-Profil"-UX wie im Spec gefordert.
- **Keine Anzeige des aktuell antwortenden Modells im Chat-Header oder im
  Composer** — in `ChatScreen.kt`/`ComposerToolbar.kt` wurde keine
  Modellnamen-Anzeige gefunden (kein "Gemini 3.5 Flash Light"-Label o.ä.).
- Token/Request-Counter pro Bot: `SESSION_ACCOUNT_USAGE`-RPC liefert
  Account-Nutzung pro **Session**, nicht klar pro **Bot aggregiert** über
  Zeit; `ProviderUsageChip` zeigt Rate-Limit-Status pro **Provider**, nicht
  pro Bot.

### 11. Routinen pro Agent individuell änderbar (Hermes-Erweiterung) — ❌ fehlt strukturell

**Befund:**
- Cron-Jobs werden aktuell über einen einzigen globalen `CronJobsScreen`
  verwaltet, gefiltert implizit über den aktiven `DataScope`/Profil-Kontext,
  **nicht** als Unterbereich im Bot-Profil (`EditBotBottomSheet.kt` hat keinen
  Routinen-Tab/-Link). Es gibt keine erkennbare 1:1-Datenbindung
  "Routine gehört zu Bot X", die im Bot-Profil editierbar wäre — das
  widerspricht Punkt 11 der Spec direkt.
- Pausieren ist vorhanden (Punkt 3), aber nicht im Kontext "pro Bot".
- Approval-Grenze und Missing-Source-Policy pro Routine: `catch_up`
  (Missing-Source-Policy: run/skip/default) ist vorhanden
  (`CronJobEditorState.catch_up`), eine **Approval-Grenze pro Routine**
  wurde nicht gefunden.

## 3. API-Appendix

### 3.1 Bestehende relevante RPC-Methoden (aus `RpcMethods` / `WsMethods`)

| Feature | RPC-Methode(n) | Quelle |
|---|---|---|
| Bot-/Profil-Liste | `profiles.list` (`PROFILES_LIST`) | `RpcMethod.kt:570` |
| Bot anlegen/bearbeiten (Meta, Soul) | `profiles.configure` (`PROFILES_CONFIGURE`) | `RpcMethod.kt:578` |
| Bot-Avatar lesen/schreiben | `profiles.get_asset` / `profiles.set_asset` | `RpcMethod.kt:585,592` |
| Modell-Katalog | `model.options` (`MODEL_OPTIONS`) | `RpcMethod.kt:616` |
| Gruppen (Hosted Rooms) | `groups.capabilities/list/state/context/members.update/log/send/stop/retry/approve` | `RpcMethod.kt:685-753` |
| Freigaben | `approval.pending/received/respond` | `RpcMethod.kt:224-245` |
| Connector-Policy ("Auto-Review" pro Tool) | `connectors.policy.get/set` | `RpcMethod.kt:389,397` |
| Connector-Katalog/Accounts | `connectors.list/connect/catalog/accounts/accounts.remove/tools` | `RpcMethod.kt:341-410` |
| Cron-Inbox (abgeschlossene Routinen-Läufe) | `inbox.list/read` | `RpcMethod.kt:756,763` |
| Datei-/Bild-Anhänge | `file.attach`, `image.attach`, `image.attach_bytes` | `RpcMethod.kt:670,870,678` |
| Session-/Chat-Kern | `prompt.submit/cancel/receipt`, `session.create/resume/list/...` | `RpcMethod.kt:60-213` |
| Account-/Session-Nutzung | `session.account_usage`, `session.usage` | `RpcMethod.kt:166,173` |
| Pet-Avatare | `pet.*` (Galerie, Auswahl, Thumb, Hatch, …) | `RpcMethod.kt:771-867` |
| Slash-Befehle/Katalog | `commands.catalog`, `command.dispatch`, `slash.exec` | `RpcMethod.kt:646-667` |

Cron-Jobs, Skills und Achievements laufen **nicht** über `RpcMethods`, sondern
ausschließlich über REST (`ApiClient.hermesApi.*`), z. B.
`getCronJobs/createCronJob/updateCronJob/pauseCronJob/resumeCronJob/
cancelCronJob/getCronBlueprints`, `getSkills/toggleSkill/lockSkill/
saveSkillContent/searchSkillsHub/installHubSkill`.

### 3.2 Für die Spec fehlende oder zu erweiternde Backend-Fähigkeiten

Diese Punkte haben **keine** Entsprechung im aktuellen `openrpc.json`-Vertrag
bzw. in `RpcMethods`/den REST-Modellen und müssten serverseitig neu entworfen
werden, bevor die App sie abbilden kann:

1. **Draft-Queue** — kein `draft.*`-RPC, kein `draft`-Flag an Chat-Nachrichten.
   Nötig: Serverseitige Markierung einer ausgehenden Bot-Nachricht als Draft +
   Client-RPC `draft.send` / `draft.discard`, plus ein Profil-Flag
   "Drafts deaktivieren" (analog zu `catch_up` am Cron-Job).
2. **Run-History mit Fehlergrund als Liste** — `CronJob` trägt nur
   `last_run_at/last_status/last_error/last_fire_error` (Singular). Für eine
   echte Run-History bräuchte es einen `cron.job.runs`-artigen RPC/REST-
   Endpunkt mit paginierter Liste historischer Läufe.
3. **Skill mit 6 Pflichtfeldern** — aktuell ist ein Skill reiner Markdown-
   Blob (`getSkillContent`/`saveSkillContent`). Für eine strukturierte Eingabe
   bräuchte es entweder serverseitige Felder (`when_to_use`,
   `inputs_required`, `workflow`, `result_validation`, `return_format`,
   `approval_needed`) oder eine vom Client erzwungene Markdown-Konvention mit
   Parser/Serializer auf beiden Seiten.
4. **Auto-Review-Konfliktregeln** ("strengere Regel gewinnt") — die
   bestehende `connectors.policy.*`-API ist pro Connector/Tool, nicht ein
   zentrales Regelwerk mit Prioritäts-/Konfliktlogik über mehrere Quellen
   (Bot-Default, Routine-Override, Nutzer-Override). Müsste um eine explizite
   Rangfolge/Resolution serverseitig erweitert werden.
5. **10-Minuten-Ablauf für Routinen-Approvals** — `approval.received` startet
   laut Kommentar bereits eine Timeout-Uhr serverseitig, aber weder Dauer noch
   ein Client-sichtbares Countdown-Feld sind im Vertrag ersichtlich. Nötig:
   ein `expires_at`/`ttl_seconds`-Feld im Approval-Payload (ähnlich
   `ttl_seconds`/`status_ttl_seconds`, die an anderer Stelle im
   `openrpc.json` für andere Flows existieren, z. B. Zeilen 9436/9441) plus
   Client-UI für den Countdown.
6. **Globale Suche über 5 Kategorien** — kein `search.global`-RPC. Jede
   Kategorie hat ihren eigenen Suchpfad (`session.search`/REST,
   `profiles.list`-Filterung im Client, Skill-Hub-Suche). Nötig: ein
   aggregierender Endpunkt (oder paralleles Client-Fan-out mit einheitlichem
   Ergebnis-Schema) über Messages/Bots/Groups/Files/Routines.
7. **Model-Usage-Counter pro Bot** — vorhanden ist `session.account_usage`
   (pro Session) und providerweite Rate-Limit-Felder
   (`ProviderUsageStatus`), aber kein nach Bot/Profil aggregierter
   Token-/Request-Zähler über die Zeit. Nötig: ein `profile.usage`-artiger
   RPC, der Nutzung je Bot statt je Session oder je Provider liefert.
8. **UnifiedPush/FCM-freie Push-Anbindung** — **bereits erfüllt**, nicht
   offen: `notification/push/HermesUnifiedPushService.kt` implementiert
   `org.unifiedpush.android.connector.PushService` vollständig ohne
   Firebase/Play-Services-Abhängigkeit (`onNewEndpoint`, `onMessage`,
   `onRegistrationFailed`, `onUnregistered`). Dieser Punkt braucht **keine**
   neue Backend-Arbeit, nur Sorgfalt, ihn bei künftigen Push-Payloads
   (z. B. Draft-Benachrichtigungen) weiter zu nutzen statt FCM einzuführen.
9. **Bot-/Routinen-Zuordnung** — kein RPC liefert "alle Routinen für Bot X" als
   gefilterte Teilmenge; der Cron-REST-Layer kennt nur den aktiven
   `DataScope`. Für Punkt 11 der Spec wäre ein `cron.list?profile=X`-Filter
   oder eine serverseitige Bot→Routine-Relation nötig.

## 4. Priorisierte Lückenliste nach Meilenstein

### M1: Bot-Liste + Chat + Uploads — **größtenteils erledigt**
- ✅ Bot-Liste, Erstellen/Bearbeiten/Löschen, Avatare, Gruppen-Liste.
- ✅ Chat mit @-Mention, Reply, Diktat, Datei-/Bild-Upload, Voice-Memo (Hold-to-talk).
- 🟡 Offen: Bot-Profil über Chat-Header-Namen öffnen (aktuell nur über
  Stift-Icon in der Liste); 6er-Obergrenze für Gruppen erzwingen; echte
  persistente Emoji-Reaktionen statt des kosmetischen Herz-Overlays klären
  (ggf. ist das bereits die gewünschte Lösung — Rücksprache mit Produktseite
  empfohlen, da Spec "Reaktionen auf Nachrichten" verlangt, aktuell aber nur
  ein transientes visuelles Feedback existiert).

### M2: Modellwahl + Sichtbarkeit — **UX-Integration jetzt erledigt, Nutzungsstatistik offen**
- ✅ Modell ist pro Bot/Profil persistierbar (`updateProfileModel`), Pinning,
  Provider-Usage-Chips.
- ✅ Model-Dropdown **im Bot-Profil** (`EditBotBottomSheet.kt`): Zeile zeigt
  das aktuelle Modell, öffnet den geteilten `ModelPickerDialog`, speichert über
  `BotsViewModel.updateBotModel` → `updateProfileModel` (Name/Memory/History
  bleiben unverändert, da nur das Modellfeld geändert wird).
- ✅ Aktuelles Modell im Chat-Header sichtbar (kleines, tippbares Label neben
  dem Titel, `ChatScreen.kt`, wiederverwendet `composerModelLabel`); im
  Composer war das Label bereits vorhanden (`currentSessionModel`/
  `onModelTap`). Beide öffnen denselben In-Session-Picker — Wechsel ist also
  jederzeit möglich, ohne den Chat zu verlassen.
- ❌ Offen: Pro-Bot-Nutzungsstatistik (Token/Request) statt nur Provider- oder
  Session-Ebene — braucht wahrscheinlich neuen Server-Endpunkt (siehe
  API-Appendix Punkt 7).

### M3: Skills/Routinen inkl. History — **größte verbleibende Arbeit**
- ❌ Strukturierte 6-Felder-Skill-Form (UI + ggf. Backend-Schema) statt freier
  Markdown-Editor.
- ❌ Routinen-Tab im Bot-Profil (aktuell nur globaler `CronJobsScreen`); klare
  Bot→Routine-Zuordnung.
- ❌ Mehrfache Run-History pro Routine (aktuell nur letzter Lauf verfügbar).
- ❌ 50-Routinen-pro-Bot-Limit als konfigurierbarer Wert.
- ❌ Zeitzone aus App-Settings statt Freitextfeld pro Job.
- 🟡 "Set up a routine to …"-Chat-Prefix-Erkennung — nicht vorhanden, aber
  wahrscheinlich reiner Client-Parsing-Aufwand, kein Backend-Blocker.

### M4: Approvals + Drafts — **Approvals gut, Drafts komplett offen**
- ✅ Allow once/Always/Deny-Karten inkl. Bestätigungsdialog für "Always".
- 🟡 Backend-Timeout existiert (`approval.received`-Kommentar), aber kein
  sichtbarer Countdown/kein bestätigtes 10-Minuten-Intervall.
- ❌ Draft-Karten (Vorschau + Senden/Discard) — vollständig neu zu bauen,
  inkl. Server-Support (siehe API-Appendix Punkt 1).
- ❌ Pro-Bot "Drafts deaktivieren"-Schalter.
- 🟡 Zentrales Auto-Review-Regelwerk mit Konfliktauflösung — nur
  Connector-Policy vorhanden, kein bot-/routinenübergreifendes Regelwerk.

### M5: Group Chats + Suche + Take-over — **Group Chats fertig, Rest fehlt**
- ✅ Hosted-Group-Chats mit vollem RPC-Backbone (`groups.*`) plus einfacherer
  lokaler Gruppenpfad über `profiles.configure`.
- ❌ Einheitliche 5-Kategorien-Suche (Messages/Bots/Groups/Files/Routines) —
  nur isolierte Einzel-Suchen pro Screen vorhanden; braucht entweder einen
  aggregierenden Server-Endpunkt oder Client-Fan-out mit gemeinsamem
  Ergebnis-Schema.
- ❌ "Take over"/"Ich bin fertig"-Interaktion im Chat — nicht gefunden; nur
  ein allgemeiner SSH-Tunnel-Mechanismus (`SshTunnelButton.kt`) als
  technische Basis für Fernzugriff, aber ohne dedizierte Chat-UI-Anbindung.

## Wichtigster architektonischer Befund

Die Trennung zwischen **RPC-gestützten** Features (Bots, Gruppen, Approvals,
Connectors, Pets) und **rein REST-gestützten** Features (Skills, Cron/Routinen,
Keys, Achievements, Webhooks, Channels) ist der auffälligste strukturelle
Unterschied. Für Punkt 11 der Spec (Routinen individuell pro Bot editierbar,
im Bot-Profil) und Punkt 3 (strukturierte Skills) reicht eine reine Client-
UI-Erweiterung nicht aus — es braucht entweder neue, bot-gescopte REST-
Endpunkte/Felder oder eine Migration dieser Features in den RPC-Vertrag
(`RpcMethods`/`openrpc.json`), damit Bot-Profil, Skill und Routine serverseitig
dieselbe Besitz-Relation abbilden, die die Spec UI-seitig voraussetzt.
