> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# 🎙️ Sprachbefehle (In-App, Gemini & REST-API)

**Loewe Buddy** versteht natürliche deutsche und englische Sprachbefehle. Derselbe Parser (`LoeweVoiceCommandParser`) arbeitet konsistent über alle drei Eingangswege:

1. **In-App-Mikrofon:** Taste **Sprache** auf der Assist-Oberfläche (oder direkt über die Homescreen-Widget-Taste **SPRACHE**).
2. **System-Gemini & Android App Actions:** Native Android-16/17-**AppFunctions** (`LoeweBuddyAppFunctionService`) und Sprach-Shortcuts.
3. **Lokale JSON REST-API:** `POST` / `GET http://<Handy-IP>:8095/api/v1/tvs/{apiId}/voice?q=<Sprachbefehl>` – ideal für Sprachassistenten, Home Assistant Assist, Siri-Kurzbefehle oder Smart-Home-Skripte.

---

## 1. Ein / Aus, Bild aus & Betriebsmodi

| Funktion | Deutsche Beispiele | Englische Beispiele | Ausführung am TV |
| --- | --- | --- | --- |
| **TV einschalten** | *„Fernseher einschalten“*, *„TV an“*, *„Loewe einschalten“* | *„Turn on TV“*, *„Power on“* | Sendet `POWER_ON (22)` bzw. automatisches **Wake-on-LAN** bei Standby |
| **TV ausschalten** | *„Fernseher ausschalten“*, *„TV aus“*, *„Standby“* | *„Turn off TV“*, *„Power off“* | Sendet `POWER_OFF (25)` |
| **Bild aus (Audio-Only)** | *„Bild aus“*, *„Bildschirm aus“*, *„Panel aus“* | *„Screen off“*, *„Audio only“* | Führt das positions- & mehrkanaltonsichere **Bild-aus-Makro** aus (TV, DR+, DLNA & Radio) |
| **Radiomodus** | *„Radio“*, *„Radiomodus“*, *„Radio ein“* | *„Radio“* | Schaltet in den TV-Radiomodus (`RADIO_MODE`) |
| **TV-Status abfragen** | *„Was läuft“*, *„Welcher Sender“*, *„TV Status“*, *„Status“* | *„What is playing“* | Liest aktuellen Sender, Betriebsmodus & Lautstärke live aus |
| **Sprachhilfe & Vorschläge** | *„Hilfe“*, *„Hilf mir“*, *„Was kannst du“*, *„Was kann ich dir sagen“* | *„Help“*, *„What can you do“* | Öffnet das Befehls-Vorschlags-Popup inkl. Link zu dieser Wiki-Seite + TTS-Rückmeldung (*„Das sind ein paar Vorschläge.“*) |

---

## 2. Lautstärke & Ton

| Funktion | Deutsche Beispiele | Englische Beispiele | Ausführung am TV |
| --- | --- | --- | --- |
| **Exakte Lautstärke** | *„Lautstärke 25“*, *„Lautstärke auf 30“*, *„Ton 18“* | *„Volume 25“*, *„Volume 30%“* | Setzt den Zielwert direkt per `SetVolume` (`0–99 %`) |
| **Exakt um Wert erhöhen** | *„Erhöhe die Lautstärke um 5“*, *„Lautstärke um 10 erhöhen“*, *„Mach um 6 lauter“*, *„5 lauter“*, *„Lauter um 4“* | *„Increase volume by 5“*, *„Turn up volume by 8“*, *„Raise volume by 6“* | Liest bei Bedarf den Live-Pegel, berechnet `aktuell + Wert` (begrenzt auf `0..99`) und setzt exakt per `SetVolume` |
| **Exakt um Wert senken** | *„Senke die Lautstärke um 7“*, *„Lautstärke um 8 senken“*, *„Reduziere die Lautstärke um 5“*, *„4 leiser“*, *„Leiser um 3“* | *„Decrease volume by 9“*, *„Lower volume by 5“*, *„Turn down by 4“* | Liest bei Bedarf den Live-Pegel, berechnet `aktuell − Wert` (begrenzt auf `0..99`) und setzt exakt per `SetVolume` |
| **Grobe Änderung** | *„Lauter“*, *„Viel lauter“*, *„Leiser“*, *„Viel leiser“* | *„Volume up“*, *„Louder“*, *„Volume down“*, *„Quieter“* | Ändert um `±3` bzw. `±9` Stufen (bei *„viel“*) |
| **Stummschalten** | *„Ton aus“*, *„Ton an“*, *„Stumm“* | *„Mute“*, *„Unmute“* | Schaltet `MUTE (13)` um |

---

## 3. Senderwechsel & deutsche Sender-Aliase

| Funktion | Deutsche Beispiele | Englische Beispiele | Ausführung am TV |
| --- | --- | --- | --- |
| **Nach Programmplatz** | *„Sender 1“*, *„Kanal 42“*, *„Programm 7“*, *„Sender Nummer 3“* | *„Channel 1“* | Schaltet per `ZapToMedia` auf die Sendernummer (oder Ziffernfolge) |
| **Nach Sendername** | *„Schalte auf ZDF“*, *„Wechsel auf Das Erste“*, *„Schalte um auf ARD“*, *„Zappe auf Pro 7“*, *„Schalte auf Sky Atlantic“* | *„Tune to ZDF“*, *„Watch BBC One“* | Sucht intelligent in der TV-Senderliste (bevorzugt **HD** vor SD) |

### Automatisch erkannte Sender-Aliase (Auswahl)
Die Sprachsteuerung übersetzt gängige gesprochene Sendernamen automatisch auf die echte TV-Senderliste:
- **`ARD` / `Erste`** → *Das Erste HD*
- **`Zweite` / `Das Zweite`** → *ZDF HD*
- **`Pro 7` / `Pro Sieben`** → *ProSieben HD*
- **`Sat 1` / `Sat Eins`** → *SAT.1 HD*
- **`RTL 2` / `RTL Zwei`** → *RTLZWEI HD*
- **`Kabel 1` / `Kabel Eins`** → *Kabel Eins HD*
- **`N24`** → *WELT HD* · **`SRTL`** → *SUPER RTL HD* · **`3Sat` / `Drei Sat`** → *3sat HD* · **`BR`** → *BR Fernsehen*

---

## 4. DR+ Aufnahme & EPG-Timer-Programmierung

| Funktion | Deutsche Beispiele | Englische Beispiele | Ausführung am TV |
| --- | --- | --- | --- |
| **Sofortaufnahme starten** | *„Starte Aufnahme“*, *„Aufnahme starten“*, *„Sofortaufnahme“*, *„Nimm jetzt auf“* | *„Start recording“*, *„Record now“* | Sendet `l2700-hdr REC (#55)` → `OK (#38)` und aktualisiert Status & Timerliste |
| **Laufende Aufnahme stoppen** | *„Stoppe Aufnahme“*, *„Aufnahme stoppen“*, *„Aufnahme beenden“*, *„Aufnahme abbrechen“* | *„Stop recording“*, *„End recording“* | Sendet `l2700-hdr STOP (#54)` → `OK (#38)` (weckt den TV bei Standby-Aufnahme automatisch auf) |
| **Aktuelle Sendung aufnehmen** | *„Nimm die aktuelle Sendung auf“*, *„Aktuelle Sendung aufnehmen“*, *„Nimm diesen Film auf“* | *„Record current show“*, *„Record this program“* | Ermittelt die laufende EPG-Sendung des aktiven Senders und programmiert den exakten DR+-Timer (mit Sofortaufnahme-Fallback, falls kein EPG vorliegt) |
| **EPG-Timer: Sendung + Sender** | *„Nimm Tatort von ARD auf“*, *„Nimm die Sendung Heute Journal auf ZDF auf“*, *„Programmiere Timer für The Blacklist von Sky Atlantic“*, *„Tagesschau von Das Erste aufnehmen“* | *„Record News on BBC One“*, *„Schedule recording for Tatort from ARD“* | Sucht im **TV-EPG** + **Web-EPG** nach dem **chronologisch nächsten laufenden oder kommenden Treffer** auf dem genannten Sender und programmiert direkt den DR+-Timer |
| **EPG-Timer: nur Sendung** | *„Nimm Tagesschau auf“*, *„Programmiere Timer für Terra X“*, *„Tatort aufnehmen“* | *„Record Tagesschau“* | Durchsucht alle Sender im EPG nach dem zeitlich allernächsten Treffer und setzt den DR+-Timer |
| **EPG-Timer mit Uhrzeit, Wochentag oder Datum** | *„Nimm Tagesschau gegen 20 Uhr auf“*, *„Nimm Tagesschau um 20:15 Uhr von ARD auf“*, *„Nimm Tatort am Montag um 20:15 Uhr auf“*, *„Nimm Tagesschau am 11. um 20 Uhr von ARD auf“*, *„Nimm Terra X am 11. Januar um 19:30 Uhr auf“* | *„Record News at 8 pm on BBC One“*, *„Record Tatort on Monday at 20:15“* | Filtert den EPG gezielt nach Uhrzeit (Toleranzfenster bei *„gegen“*), nächstem passenden Wochentag oder Monatstag (inkl. automatischem Monats-/Jahreswechsel) und programmiert den exakten DR+-Timer |

> 💡 **Tipp:** Für mehrtägige EPG-Programmierung empfiehlt sich im Setup unter **Medien & EPG** die Quelle **Auto (TV-DB → Web-EPG)**, damit auch Sendungen der nächsten 7 Tage gefunden werden, deren TV-EPG gerade nicht geladen ist.

---

## 5. Pay-TV / Sky Jugendschutz-PIN (CI+)

| Funktion | Deutsche Beispiele | Englische Beispiele | Ausführung am TV |
| --- | --- | --- | --- |
| **Hinterlegte Jugendschutz-PIN senden** | *„Bestätige den Jugendschutz“*, *„Jugendschutz bestätigen“*, *„Jugendschutz freigeben“*, *„Gib den Jugendschutz frei“*, *„Bestätige die PIN“*, *„PIN bestätigen“*, *„PIN eingeben“*, *„Jugendschutzpin eingeben“*, *„Sky PIN eingeben“*, *„Sky PIN bestätigen“*, *„FSK freigeben“* | *„Confirm PIN“*, *„Enter PIN“*, *„Unlock parental control“*, *„Send Sky PIN“* | Löst die PIN für den aktuellen Sender auf (**Sender-Override → Kartenprofil → eindeutiges Einzelprofil**) und sendet die 4 Ziffern genau **1×** im 360-ms-Takt |
| **Explizite 4-stellige PIN senden** | *„Jugendschutz PIN 1234 eingeben“*, *„Bestätige PIN 1234“* | *„Confirm PIN 1234“* | Sendet die gesprochene 4-stellige PIN einmalig an den TV (Anzeige im Banner immer als `••••` maskiert) |

> 🛡️ **Smartcard-Schutz:** Sind mehrere **unterschiedliche** CI-Kartenprofile hinterlegt und der aktuelle Sender keinem Profil zugeordnet, rät Loewe Buddy **niemals**, sondern bricht mit einem Hinweis ab, um eine Smartcard-Sperre nach 3 Fehleingaben sicher auszuschließen.

---

## 6. Sleep-Timer

| Funktion | Deutsche Beispiele | Englische Beispiele | Ausführung am TV |
| --- | --- | --- | --- |
| **Sleep-Timer setzen** | *„Sleep Timer 30 Minuten“*, *„Schlaftimer 60“*, *„In 45 Minuten aus“*, *„Timer 15 Minuten“* | *„Sleep timer 30“* | Setzt den echten TV-Sleep-Timer (`15–120 Min.`) |
| **Sleep-Timer löschen** | *„Sleep Timer aus“*, *„Sleep Timer löschen“*, *„Schlaftimer abbrechen“* | *„Sleep timer off“*, *„Cancel sleep timer“* | Löscht den aktiven TV-Sleep-Timer per Makro |

---

## 7. DR+ Archiv, DLNA-Suche & TV-Apps

| Funktion | Deutsche Beispiele | Englische Beispiele | Ausführung am TV / in der App |
| --- | --- | --- | --- |
| **DR+ Archiv durchsuchen** | *„Suche im DR+ Archiv nach Tatort“*, *„DR+ Suche Tagesschau“*, *„Finde Aufnahme James Bond“* | *„Search DR+ Tatort“* | Öffnet das DR+-Archiv und filtert nach dem Suchbegriff |
| **DLNA-Medien durchsuchen** | *„DLNA Suche Musik“*, *„Suche auf NAS nach Urlaub“*, *„Medienserver Suche Jazz“* | *„Search DLNA Jazz“* | Durchsucht den aktiven DLNA-/NAS-Server rekursiv nach Treffern |
| **YouTube öffnen / suchen** | *„YouTube öffnen“*, *„YouTube Loewe Reference“*, *„Suche auf YouTube nach 4K Demo“* | *„Open YouTube“*, *„YouTube 4K Demo“* | Öffnet YouTube am TV oder startet das Video ohne App-Neustart (Lounge/DIAL) |
| **Mediatheken & Browser** | *„ARD Mediathek“*, *„ZDF Mediathek“*, *„Browser öffnen“* | *„Open browser“* | Startet die jeweilige TV-App bzw. den TV-Browser |

---

## 8. Sprachbefehle über die lokale REST-API nutzen

Alle oben genannten Sprachbefehle funktionieren direkt über den Endpunkt `/api/v1/tvs/{apiId}/voice` (siehe auch **[REST-API-Dokumentation](./REST-API-Dokumentation.md)**):

```bash
# Lautstärke exakt um 5 erhöhen
curl -X POST "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/voice?q=Erh%C3%B6he+die+Lautst%C3%A4rke+um+5"

# EPG-Timer für die nächste Ausstrahlung von „Tatort“ auf ARD setzen
curl -X POST "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/voice" \
  -H "Content-Type: application/json" \
  -d '{"q":"Nimm Tatort von ARD auf"}'

# Sky- / Pay-TV-Jugendschutz-PIN per REST bestätigen
curl -X POST "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/voice" \
  -H "Content-Type: application/json" \
  -d '{"q":"Bestätige den Jugendschutz"}'
```
