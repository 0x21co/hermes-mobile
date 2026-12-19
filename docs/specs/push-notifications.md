# Anforderungen: Push-Benachrichtigungen für Homie (Mobile Connector + eigener Relay)

Status: Entwurf · Stand: 19.12.2026 · Owner: Thomas (0x21)

## 1. Ziel

Homie soll Push-Benachrichtigungen aufs Handy bekommen, **auch wenn die App geschlossen ist** und keine
WebSocket-Verbindung zum Hermes-Gateway besteht. Das Handy wird **einmal** in der App registriert
(„gekoppelt“), danach kommen Benachrichtigungen automatisch.

Das Verfahren entspricht dem der offiziellen Hermes-Mobile-App („Mobile Connector“). Der Unterschied:
Statt des Push-Relays von Nous Research nutzen wir einen **eigenen Relay auf dem Hetzner-Server**.

## 2. Ausgangslage (bereits vorhanden)

Die meiste Arbeit ist schon erledigt. Mit Upstream-PR #2011 (in `main` enthalten) hat Homie:

| Baustein | Ort | Stand |
|---|---|---|
| Kopplung über `hermes-mobile-app-connector` (`/setup`, `/pair`) | `notification/push/ConnectorPushManager.kt` | fertig |
| Empfang über **UnifiedPush** (ohne Google/Firebase) | `notification/push/HermesUnifiedPushService.kt` | fertig |
| Entschlüsselung der Vorschau (AES-256-GCM) | `notification/push/ConnectorPreviewCrypto.kt` | fertig |
| Doppelte Alarme vermeiden (WebSocket + Push) | `ConnectorPushDeliveryHandler.kt` | fertig |
| Einstellungen → Benachrichtigungen → „Hermes Mobile Connector“ | `ui/settings/components/ConnectorPushSection.kt` | fertig |
| Referenz-Relay (Python, ohne Abhängigkeiten) | `scripts/push-relay/relay.py` | Prototyp |

**Was fehlt:** ein produktiv laufender Relay mit HTTPS, ein Push-Dienst (Distributor) für das Handy,
die Konfiguration auf dem Hermes-Host und ein durchgängig getesteter Ablauf.

## 3. Architektur

```
Hermes-Gateway (Host)                 Hetzner-Server                       Handy
┌───────────────────────┐   HTTPS   ┌──────────────────────┐  HTTPS   ┌────────────────────────┐
│ hermes-mobile-app-     │──/notify─▶│ Homie Push-Relay      │─────────▶│ ntfy (UnifiedPush-     │
│ connector (Plugin)     │  Bearer   │ (relay.py hinter      │ Endpoint │ Distributor)           │
│ verschlüsselt Vorschau │           │  Caddy)               │          │   │                    │
└───────────────────────┘           │                       │          │   ▼                    │
          ▲                          │ ntfy-Server (selbst   │          │ Homie: entschlüsselt,  │
          │ /pair (über bestehende   │  gehostet, optional)  │          │ zeigt Benachrichtigung │
          │  Dashboard-Verbindung)   └──────────────────────┘          └────────────────────────┘
          └──────────────────────────── Homie-App ◀───────── /register ─────────┘
```

Rollen:

- **Plugin `hermes-mobile-app-connector`** (offiziell, auf dem Hermes-Host): erzeugt die Ereignisse,
  verschlüsselt die Vorschau und schickt sie an `POST {relay}/notify`.
- **Relay** (neu, Hetzner): ordnet Install-Key und registrierte Handys zu und leitet die verschlüsselte
  Nachricht unverändert an den UnifiedPush-Endpoint jedes Handys weiter.
- **Distributor** (ntfy-App auf dem Handy und ntfy-Server): stellt die Nachricht zu, auch wenn Homie
  nicht läuft.
- **Homie**: koppelt, registriert den Endpoint beim Relay, entschlüsselt die Nachricht und zeigt sie an.

## 4. Ablauf

### 4.1 Einmalige Kopplung

1. Der Nutzer installiert die ntfy-App (F-Droid/Play). Optional trägt er dort den eigenen ntfy-Server ein.
2. In Homie: Einstellungen → Benachrichtigungen → Hermes Mobile Connector. Die App prüft
   `GET /api/plugins/hermes-mobile-app-connector/setup`.
3. Der Nutzer gibt die Relay-URL ein (Vorbelegung siehe A-6) und tippt „Profil koppeln“.
4. Die App ruft `POST …/pair` mit der `relay_url` auf. Das Gateway liefert `install_key`, `install_id` und `preview_key`.
   Die Schlüssel werden verschlüsselt auf dem Gerät gespeichert.
5. Die App meldet sich bei ntfy an (UnifiedPush) und erhält eine Endpoint-URL.
6. Die App ruft `POST {relay}/register` mit dem Endpoint und der `device_id` auf (Bearer = Install-Key).
7. Die Statuskarte zeigt „Gekoppelt“. „Test senden“ löst eine Testbenachrichtigung aus (siehe A-7).

### 4.2 Zustellung

1. Ein Ereignis tritt im Hermes-Gateway ein, zum Beispiel eine fertige Antwort.
2. Das Plugin schickt `POST {relay}/notify` mit einem Umschlag (Envelope): Titel, Body und `sealed` (verschlüsselt).
3. Der Relay leitet die Nachricht unverändert an alle Endpoints dieser `install_id` weiter.
4. ntfy weckt Homie. Homie prüft die Kopplung, entschlüsselt die Nachricht, vermeidet Duplikate und zeigt sie an.
5. Ein Tipp öffnet die passende Session.

### 4.3 Entkoppeln

Beim Abmelden, Entfernen des Profils, Ändern des Tokens oder über „Entkoppeln“ passiert Folgendes:

- `DELETE {relay}/register`
- `DELETE …/pair`
- UnifiedPush-Abmeldung
- Löschen der lokalen Schlüssel

Die App deckt das schon ab. Hier ist nur ein Test nötig.

## 5. Anforderungen

### 5.1 Relay-Server (Hetzner) – neu

| ID | Anforderung | Priorität |
|---|---|---|
| R-1 | Er läuft als systemd-Dienst und startet nach einem Reboot oder Absturz automatisch neu. | Muss |
| R-2 | Er ist nur über HTTPS erreichbar (Caddy mit Let's-Encrypt-Zertifikat, z. B. `push.0x21.sh`) und lauscht intern nur auf 127.0.0.1. | Muss |
| R-3 | Er bietet die Endpunkte `GET /health`, `POST/DELETE /register` und `POST /notify` an, kompatibel mit `scripts/push-relay/relay.py`. | Muss |
| R-4 | `POST /activity` (Live-Activity-Snapshots, nur für iOS) antwortet mit `204`, damit das Plugin keine Fehler protokolliert. | Muss |
| R-5 | `POST /wake` bzw. Geräte-Weckrufe werden angenommen und als Data-Push weitergeleitet. Kommt erst mit der Geräte-Zugriffsfunktion. | Kann (später) |
| R-6 | Er speichert nur `SHA-256(install_key)`, keine Klartext-Schlüssel. Datei mit Rechten `0600` und eigenem Systemnutzer. | Muss |
| R-7 | Er liest und protokolliert keine Nachrichteninhalte. Das Log enthält nur Statuscodes und gekürzte IDs. | Muss |
| R-8 | Weiterleitungen nur an erlaubte Endpoint-Hosts (Allowlist, standardmäßig eigener ntfy-Server plus `ntfy.sh`). Kein offener Proxy. | Muss |
| R-9 | Endpoints, die mit `404`/`410` antworten, werden automatisch entfernt. | Soll |
| R-10 | Rate-Limit pro `install_id` (z. B. 60 Nachrichten/min) und eine Größenbegrenzung (4 KB, ntfy-Limit). | Soll |
| R-11 | Er hat ein Deploy-Skript oder eine Anleitung (`scripts/push-relay/deploy/`) mit systemd-Unit und Caddy-Snippet. | Muss |

### 5.2 Push-Dienst (Distributor)

| ID | Anforderung | Priorität |
|---|---|---|
| D-1 | Distributor ist **ntfy**. Variante A: eigener ntfy-Server auf Hetzner (`ntfy.0x21.sh`), mit UnifiedPush-Unterstützung (`upstream-base-url` für schnelle Zustellung). Variante B: öffentliches `ntfy.sh`. **Empfehlung: A**, weil alle Daten unter eigener Kontrolle bleiben. | Muss |
| D-2 | ntfy-Themen werden automatisch von UnifiedPush vergeben (zufällige `up…`-Namen). Kein manuelles Anlegen. | Muss |
| D-3 | Bei einem eigenen ntfy-Server: Zugriff standardmäßig sperren, nur `up*`-Themen anonym schreibbar (ntfy-Standard für UnifiedPush). | Soll |

### 5.3 Hermes-Host (Gateway)

| ID | Anforderung | Priorität |
|---|---|---|
| H-1 | Das Plugin `hermes-mobile-app-connector` ist installiert und aktiviert, und zwar in jedem Profil, das Push senden soll. Prüfen mit `hermes plugins list`. | Muss |
| H-2 | Das Gateway ist vom Handy aus erreichbar (wie bisher), damit `/pair` funktioniert. | Muss |
| H-3 | Der Hermes-Host erreicht den Relay ausgehend per HTTPS. | Muss |
| H-4 | Optional wird die Relay-URL fest über `platforms.push.relay_url` gesetzt. **Empfehlung: nicht setzen**, sondern über die App koppeln. | Kann |
| H-5 | Konflikte mit dem eigenen ntfy-Info-Push (`hermes-notify`) sind ausgeschlossen. Das sind getrennte Themen, und `NTFY_TOPIC` wird nicht gesetzt. | Muss |

### 5.4 Homie-App

| ID | Anforderung | Priorität |
|---|---|---|
| A-1 | Der vorhandene Ablauf (Abschnitt 2) bleibt unverändert. Upstream-Dateien werden nicht umgebaut (Fork-Regel). | Muss |
| A-2 | Einstellung „Benachrichtige mich bei“ mit den Arten Antworten, Rückfragen/Freigaben, Automationen/Zustellungen und Gateway-Status, wie in der offiziellen App. Erst prüfen, ob das Plugin Filter pro Gerät unterstützt; sonst filtert die App lokal. | Soll |
| A-3 | Eigene Android-Benachrichtigungskanäle pro Art, damit der Nutzer sie im System einzeln stummschalten kann. | Soll |
| A-4 | Statuskarte mit Angaben zu Gerät gekoppelt, Plugin-Version, Relay erreichbar (`/health`) und Distributor. | Soll |
| A-5 | Fehlt ein Distributor: Hinweis mit Link zur ntfy-App (F-Droid/Play). | Soll |
| A-6 | Die Relay-URL ist mit der eigenen Adresse vorbelegt (Build-Konfiguration oder `strings.xml` im Fork), damit nichts getippt werden muss. | Soll |
| A-7 | Schaltfläche „Test senden“, die über das Gateway eine echte Testbenachrichtigung über den Relay auslöst. Erst prüfen, ob das Plugin einen Test-Endpunkt anbietet; sonst testet der Relay direkt (`POST /test`, nur für registrierte Geräte). | Soll |
| A-8 | Neue Fork-Teile kommen in eigene Dateien (z. B. `notification/push/fork/…`), alle Texte in `strings.xml` mit deutscher Übersetzung. | Muss |
| A-9 | Hinweis zum Akku-Sparen: ntfy und Homie von der Akku-Optimierung ausnehmen (Link in die Systemeinstellungen). | Kann |

### 5.5 Sicherheit und Datenschutz

- S-1: Vorschauen bleiben Ende-zu-Ende verschlüsselt. Relay und ntfy sehen nur `sealed` und den allgemeinen Titel.
- S-2: Der Install-Key wird nur als Bearer an den Relay gesendet. Weiterleitungen (Redirects) sind abgeschaltet (schon so umgesetzt).
- S-3: Auf dem Sperrbildschirm erscheint nur eine allgemeine Vorschau (`VISIBILITY_PRIVATE`).
- S-4: Keine Schlüssel in Logs, Crash-Reports oder im Repository. Die Relay-Konfiguration liegt in `/etc/homie-relay/` und nicht im Git.

## 6. Nicht im Umfang (vorerst)

- Firebase/FCM und die Variante mit Google Play Services
- iOS und Live Activities
- Geräte-Zugriff (Kalender, Standort, Wecker), also die `mobile_*`-Tools des Plugins
- Mehrere Nutzer auf einem Relay (Mandantenfähigkeit). Der Relay ist für 0x21 allein gedacht.

## 7. Abnahmekriterien

1. Die App ist vollständig geschlossen (nicht zwangsbeendet). Eine Nachricht von einem anderen Client an Hermes führt innerhalb von **5 Sekunden** zu einer Benachrichtigung mit lesbarer Vorschau.
2. Eine Rückfrage oder Freigabe (`clarify`/`approval`) erzeugt eine Benachrichtigung. Ein Tipp öffnet die richtige Session.
3. Ein Cron-Job mit `deliver: push` kommt als Benachrichtigung an.
4. Ist die App offen und per WebSocket verbunden, kommt **genau eine** Benachrichtigung (keine Duplikate).
5. Nach dem Entkoppeln oder Abmelden kommen keine Benachrichtigungen mehr. Der Relay liefert für das Gerät `delivered: 0`.
6. Nach einem Reboot des Hetzner-Servers funktioniert alles ohne Eingriff.
7. Relay-Log und ntfy-Log enthalten keine Nachrichteninhalte.
8. CI ist grün (ktlint, Lint, Tests). Neue Relay-Tests decken Authentifizierung, Allowlist, Bereinigung bei 410 und Größenlimit ab.

## 8. Umsetzungsplan

| Phase | Inhalt | Ergebnis |
|---|---|---|
| 0 | Klären: Wo läuft der Hermes-Gateway, ist das Plugin aktiv, Domain für Relay/ntfy, ntfy selbst hosten ja/nein | ✅ Abschnitt 9 |
| 1 | Relay härten (R-4, R-6 bis R-10), Tests, Deploy-Paket (R-11) | ✅ Branch `feat/push-relay-hardening` |
| 2 | Hetzner einrichten: ntfy (D-1), Relay, nginx, TLS, systemd | ✅ 19.12.: `push.0x21.sh/health` und `ntfy.0x21.sh/v1/health` ok, E2E Relay→ntfy getestet |
| 3 | Hermes-Host: Plugin prüfen und aktivieren (H-1, H-3) | ✅ v2.0.3 in allen fünf Profilen aktiv, Hermes erreicht den Relay |
| 4 | Ende-zu-Ende-Test mit der vorhandenen App (ohne Codeänderung) | Abnahmekriterien 1 bis 5 erfüllt |
| 5 | App-Komfort: A-2 bis A-7, Übersetzungen | PR `feat(notifications): …` |
| 6 | Dokumentation in `FORK.md` (neues Fork-Feature, Hotspot-Dateien) | PR |

Phase 4 ist der wichtigste Meilenstein. Danach funktioniert Push grundsätzlich, und alles Weitere ist Komfort.

## 9. Entscheidungen (19.12.2026)

| # | Frage | Entscheidung |
|---|---|---|
| E-1 | Wo läuft der Hermes-Gateway? | **Heute** auf dem Hetzner-Server `ai.0x21.sh` (167.233.162.212). **Später** auf einem Rechner im Heimnetz. |
| E-2 | Domains | `push.0x21.sh` (Relay) und `ntfy.0x21.sh` (ntfy). DNS zeigt bereits auf 167.233.162.212; TLS-Zertifikate fehlen noch. |
| E-3 | ntfy selbst hosten? | **Ja**, auf dem Hetzner-Server. |
| E-4 | ntfy-App auf dem Handy? | Ist installiert und wurde bisher mit dem öffentlichen `ntfy.sh` genutzt (für `hermes-notify`). |

Folgen daraus:

- **Relay und ntfy bleiben dauerhaft auf Hetzner**, auch nach dem Umzug von Hermes ins Heimnetz. Das Handy
  muss beide unterwegs erreichen. Hermes braucht dagegen nur ausgehendes HTTPS zum Relay. Deshalb ist beim
  Umzug nichts umzubauen, kein Port im Heimrouter muss geöffnet werden, und `/pair` läuft weiter über die
  bestehende Gateway-Verbindung der App.
- Solange Hermes auf dem Hetzner-Server läuft, ist **keine** feste Relay-URL in der Hermes-Konfiguration
  gesetzt. Die Relay-URL wird erst bei der Kopplung aus der App an das Plugin übergeben.
- In der ntfy-App muss unter Einstellungen → Allgemein der **Standard-Server auf `https://ntfy.0x21.sh`**
  gestellt werden, bevor Homie gekoppelt wird. Sonst landen die Push-Themen auf `ntfy.sh`. Bestehende
  Abos auf `ntfy.sh` (z. B. `hermes-notify`) laufen parallel weiter.
- Optional später: `hermes-notify` ebenfalls auf den eigenen ntfy-Server umziehen.

## 10. Offene Fragen

1. Welche Homie-Variante ist installiert, die F-Droid/GitHub-Version oder `playDistribution`? UnifiedPush funktioniert in beiden; das ist nur zur Einordnung.
2. Läuft auf `ai.0x21.sh` schon ein Reverse-Proxy (Caddy/Nginx) auf Port 443? Dann kommen Relay und ntfy dort als weitere Sites dazu.
