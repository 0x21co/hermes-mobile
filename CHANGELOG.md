# Hermes 0x21 – Changelog

## 4.6.1 · 11. Dezember 2026

Hermes 0x21 rückt auf Android die Agenten und ihre Chats in den Mittelpunkt. Dieser Changelog fasst die Änderungen gegenüber dem in den Fork übernommenen Stand von Hermes Mobile zusammen. [Upstream-Vergleichsstand `7199d2f`](https://github.com/Hy4ri/hermes-mobile/commit/7199d2f147e11003e6b56fd8338a825259a874c0)

### Startseite, Agenten und Suche

- **Neue Startseite.** Der Default-Agent steht groß in der Mitte. Darunter erscheinen die anderen Agenten mit einer Vorschau und der Uhrzeit ihrer letzten Aktivität. Ein Tippen öffnet den zuletzt genutzten Chat. Über **+** lässt sich ein Agent anlegen.
- **Eigene Agenten-Icons.** 18 Motive in drei Sets lassen sich dauerhaft zuweisen. Im Avatar-Editor stehen auch eigene Fotos und Pet-Avatare zur Verfügung. Die kleinen Icons auf der Startseite kippen und blinzeln gelegentlich. Das große Default-Bild und die runden Symbole in der Chat-Kopfzeile bleiben ruhig.
- **Aktivität auf einen Blick.** Drei nacheinander aufleuchtende Punkte zeigen, wenn ein Agent arbeitet. Bei den kleinen Agenten stehen sie hinter dem Namen, beim Default-Agenten darunter.
- **Chats durchsuchen.** Die Suchleiste unten findet Inhalte in den Chats aller zugänglichen Agenten. Sie zeigt bis zu fünf Treffer je Agent mit Textausschnitt. Ein Tippen führt zum passenden Chat. Die Suche läuft auf dem Hermes-Server, ohne komplette Verläufe auf das Telefon zu laden.
- **Cron-Posteingang auf der Startseite.** Ein orangefarbener Punkt zeigt ungelesene Ergebnisse über die Agenten der aktuellen Verbindung hinweg an. Im Posteingang lässt sich über den Agentennamen das Profil wechseln. Die Einträge sind dem jeweiligen Agentenprofil zugeordnet.

<img src="docs/screenshots/changelog-4.6.1/startseite.png" width="360" alt="Startseite von Hermes 0x21 mit dem Default-Agenten, dem Cron-Briefkasten und der Schaltfläche zum Anlegen eines Agenten">

### Bot Settings und Chat-Menü

- **Bot Settings** ist im Drei-Punkte-Menü des Chats erreichbar. **Chats** zeigt bis zu 25 kürzlich genutzte Unterhaltungen des Agenten. Unter **Routinen** lassen sich seine Zeitpläne verwalten, unter **Skills** die Skills seines Profils.
- **Erweiterte Einstellungen** bündelt die Suche im aktuellen Chat, Zeitleiste, Sitzungsintegrationen, Chat-Export, Chat-Verwaltung, **Bildschirm eingeschaltet lassen** und **Im Hintergrund verbunden bleiben**. Der Verbindungswechsel bleibt auf der ersten Menüebene.

<img src="docs/screenshots/changelog-4.6.1/bot-settings.png" width="260" alt="Bot Settings mit Chats, Routinen und Skills"> <img src="docs/screenshots/changelog-4.6.1/erweiterte-einstellungen.png" width="260" alt="Drei-Punkte-Menü im Chat mit geöffneten erweiterten Einstellungen">

### Lesen, Schreiben und Diktieren

- **Neue Chat-Ansicht.** Die dunkle Gestaltung, die blauen eigenen Nachrichten und die kompaktere Eingabeleiste greifen den Stil der Startseite auf. Das Modell lässt sich direkt im Chat auswählen.
- **Feinere Schriftgröße.** Unter **Einstellungen → Chat → Lesen & Typografie** lässt sich die Textgröße in kleinen Stufen anpassen, etwa von 1,0× über 1,1× auf 1,2× oder 1,3×.
- **Kompakte Chat-Aktivität.** Der optionale Schalter blendet Denk- und gewöhnliche Werkzeugschritte im Verlauf aus. Rückfragen und Freigaben bleiben sichtbar. Drei Punkte zeigen die Aktivität, bis die Antwort erscheint. Auch in der normalen Ansicht verschwinden erfolgreiche Terminal- und Code-Ausgaben nach Abschluss.
- **Diktat automatisch senden.** Der optionale Schalter unter **Einstellungen → Chat → Eingabe & Streaming** sendet fertigen Text vom Chat-Mikrofon direkt, wenn noch kein Text oder Anhang vorbereitet ist. Ein vorhandener Entwurf kann ergänzt und anschließend manuell gesendet werden.

<img src="docs/screenshots/changelog-4.6.1/chat-eingabe.png" width="260" alt="Chat-Einstellungen mit dem Schalter Diktat automatisch senden und der fein einstellbaren Schriftgröße"> <img src="docs/screenshots/changelog-4.6.1/chat-aktivitaet.png" width="260" alt="Schalter für kompakte Chat-Aktivität unter Nachrichtendetails und Tools">

### Alltag und Installation

- Chatwechsel, Nachladen und Scrollen bei laufenden Antworten wurden überarbeitet. Fehlermeldungen für optionale Abfragen bleiben bei älteren Servern im Hintergrund. Fehler beim Speichern von Bots werden angezeigt.
- Die App heißt auf Android **Hermes 0x21** und hat ein eigenes App-Symbol. Sie kann parallel zu Hermes Mobile installiert werden. Beide Apps verwalten ihre Verbindungen und Einstellungen getrennt. Die Update-Suche ist auf die Veröffentlichungen von Hermes 0x21 ausgerichtet.

*Die Bilder zeigen den installierten Build auf einem Pixel. Der Ausschnitt der Startseite endet oberhalb der Chatvorschauen.*
