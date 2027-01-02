<p align="center">
  <img src="./docs/assets/feature_graphic_1024x500.png" alt="Loewe Buddy – TV Companion" width="100%" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Google%20Play-Release%20v1.8.13-3fb950?style=flat-square" alt="Release v1.8.13" />
  <img src="https://img.shields.io/badge/Beta-v1.8.15--beta-f0b429?style=flat-square" alt="Beta v1.8.15-beta" />
  <img src="https://img.shields.io/badge/Heimnetz-100%25%20Lokal-6cb4ee?style=flat-square" alt="100% Lokal" />
  <a href="./docs/wiki/Home.md"><img src="https://img.shields.io/badge/Wiki-REST--API%20%26%20Schnittstellen-1f6feb?style=flat-square" alt="Wiki" /></a>
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-MIT%20(Docs)-lightgrey?style=flat-square" alt="License MIT" /></a>
</p>

# Loewe Buddy – TV Companion (`de.community.tvbuddy`)

Unabhängige, werbefreie Heimnetz-Companion-App für klassische und moderne **Loewe Fernseher** (`SL1xx`–`SL5xx` & `MB180`) – **100 % lokal, kein Konto, kein Tracking**.

🌐 **Projekt-Webseite (GitHub Pages):**  
https://keeper161283.github.io/LoeweBuddy/

📚 **Wiki & Technische Dokumentation (REST-API, Schnittstellen, Protokolle & FAQ):**  
[Wiki-Startseite öffnen (`docs/wiki/Home.md`)](./docs/wiki/Home.md)

🔒 **Datenschutzerklärung / Privacy Policy (Play-Store-URL):**  
https://keeper161283.github.io/LoeweBuddy/privacy-policy.html

---

## 📚 Dokumentation im Wiki

Die vollständige technische Dokumentation ist direkt und ohne Umwege im **[Wiki (`docs/wiki/`)](./docs/wiki/Home.md)** verlinkt:

| Wiki-Seite | Inhalt |
| --- | --- |
| **[🏠 Startseite (Home)](./docs/wiki/Home.md)** | Überblick, Architektur & Schnellstart |
| **[🎙️ Sprachbefehle](./docs/wiki/Sprachbefehle.md)** | Komplette Befehlsliste (In-App, Gemini & REST-API): Lautstärke `±Wert`, Aufnahme Start/Stopp, EPG-Timer-Suche, **Pay-TV/Sky Jugendschutz-PIN**, Sender-Aliase, Sleep-Timer, DR+/DLNA & YouTube |
| **[🔌 REST-API-Dokumentation](./docs/wiki/REST-API-Dokumentation.md)** | Alle HTTP/JSON-Endpunkte (Port `8095`), Bearer-Token-Auth, RC-Code-Tabelle & fertige Beispiele für **Home Assistant, ioBroker, Node-RED, Loxone & cURL** |
| **[🧩 Schnittstellen & Protokolle](./docs/wiki/Schnittstellen-und-Protokolle.md)** | Loewe SOAP/XML (Port `905`), UPnP/DLNA/DMS, DIAL, Wake-on-LAN, Android AppFunctions, Backup-Format (`AES-256-GCM`) & **Chassis-Kompatibilitätsmatrix (`SL1xx`–`SL5xx`, `MB180`, `SL7xx+`)** |
| **[📟 RS-232 Schnittstellendefinition](./docs/wiki/RS232-Schnittstelle.md)** | Offizielle Loewe RS-232-Referenz (`L27xx` V2.0.1, `SL3xx/SL4xx` V4.1.1 & MediaCenter `LMCX`): RJ12-Pinout, Befehle, RC5-Tabelle & Praxisbeispiele (Terminal, Python, `dmenu`-Türklingel-PIP & `ser2net`) |
| **[🚀 Installation & Ersteinrichtung](./docs/wiki/Installation-und-Ersteinrichtung.md)** | Direkte WLAN-Suche beim Erststart, Kopplung, Multi-TV-Verwaltung, Themes (*Hell/Dunkel/System*), Skins & 3 Hinweis-Iconsets |
| **[☁️ Backup & Wiederherstellung](./docs/wiki/Backup-und-Wiederherstellung.md)** | Cloud- & Lokal-Backup (Google Drive, OneDrive, Nextcloud, Lokal) & Google One Auto-Backup |
| **[❓ FAQ & Fehlerbehebung](./docs/wiki/FAQ-und-Fehlerbehebung.md)** | Lösungen zu *Bild aus / Audio-Only*, Wake-on-LAN, MB180, Sat-PIP, EPG & Diagnose |

---

## 🚀 Release `v1.8.13` *(Aktueller Google-Play-Release-Stand)*

Vollständiger Funktionsumfang des aktuellen Releases **`v1.8.13` (Build `10813`)**:
- **4 originalgetreue Fernbedienungs-Skins (1:1):** *Classic Assist*, *Assist Media (OLED)*, *Assist Easy* & *Loewe Remote (SL7)* inkl. HDMI-CEC & Querformat.
- **Multi-TV & klassische Loewe-Hardware:** `SL1xx`–`SL5xx`, `MB180` (*Reference, Connect, Art, bild 1–9, bild v*) sowie *MediaVision 3D, SoundVision, MediaCenter, AirSpeaker* inkl. Wake-on-LAN, verbesserter `SL4xx`-Modellerkennung & Sat-PIP Single-Tuner-Schutz.
- **Positions- & mehrkanaltonsicheres „Bild aus / Audio-Only“:** Deterministische `P−/HOCH`-Synchronisation am Menüende für Live-TV (Stereo & Mehrkanalton), DR+, DLNA und Radio, plus 1.-Ebene-Sleep-Timer & In-App-Sprachsteuerung.
- **Cloud- & Lokal-Backup (optional AES-256-GCM):** Android Cloud Auto-Backup (Google One) + portables ZIP-Komplett-Backup für Google Drive, OneDrive, Nextcloud oder Lokal (inkl. TV-Profilen, Widget-/OLED-Editoren, Sprache/i18n-Overrides, Sender-Backups, eigener Logos & Gerätebilder).
- **Interaktiver 1:1 Homescreen-Widget- & Assist-Media-OLED-Editor:** Natives Fernbedienungs- & EPG-Widget (5 Haupttasten, 2 Slots), 8-zeiliges OLED-Display mit dynamischem Cover-Wachstum, 1-Sekunden-Live-Spielzeitticker, Multi-Datenbank Cover-Matching (*Jellyfin/Emby LAN, Deezer, iTunes, MusicBrainz, TVMaze, Wikipedia DE→EN*) & 12 saisonale Animationen (inkl. Neujahrs-Feuerwerk & Sektflasche).
- **Integrierte JSON REST-API & System-Gemini App Actions:** Lokaler HTTP/JSON-Webserver (Port `8095`) für Home Assistant, ioBroker, Node-RED & Loxone + 13 native Android-AppFunctions – vollständig dokumentiert im [Wiki](./docs/wiki/REST-API-Dokumentation.md).
- **2-Tab-Status & OSD, Senderlisten/PIP/EPG, DR+ & DLNA:** OSD-Nachrichten, Live-Settings, Live-TV-Stream aufs Handy, exklusive PIP-Steuerung, DR+ Follow Me & Share, Hintergrund-DMS, MB180 MediaHome, App-Akzentfarben & **7 Sprachen** (`DE`, `EN`, `ES`, `FR`, `IT`, `NL`, `JA`).

### Screenshots – Release `v1.8.13`

| Assist Media OLED | Loewe Remote SL7 | Senderliste, Logos & PIP | EPG-Zeitleiste |
| :---: | :---: | :---: | :---: |
| <img src="./docs/assets/release-1.5.0/01_remote_assist_media_1080x1920.png" width="185" alt="Assist Media OLED" /> | <img src="./docs/assets/release-1.5.0/02_remote_sl7_1080x1920.png" width="185" alt="Loewe Remote SL7" /> | <img src="./docs/assets/release-1.5.0/03_channels_and_pip_1080x1920.png" width="185" alt="Senderliste & PIP" /> | <img src="./docs/assets/release-1.5.0/04_epg_timeline_1080x1920.png" width="185" alt="EPG Zeitleiste" /> |

| DR+ Archiv & HDD | DR+ Follow Me & Share | OSD & Live-Settings | Multi-TV & Wake-on-LAN |
| :---: | :---: | :---: | :---: |
| <img src="./docs/assets/release-1.5.0/05_dr_plus_archive_1080x1920.png" width="185" alt="DR+ Archiv" /> | <img src="./docs/assets/release-1.5.0/06_dr_plus_follow_me_share_1080x1920.png" width="185" alt="DR+ Follow Me & Share" /> | <img src="./docs/assets/release-1.5.0/07_tv_control_osd_settings_1080x1920.png" width="185" alt="OSD & Live-Settings" /> | <img src="./docs/assets/release-1.5.0/08_multi_tv_overview_1080x1920.png" width="185" alt="Multi-TV & WOL" /> |

| Bild aus, Sleep & Sprache | 7 Sprachen, Tabs & Akzente | Audio-Only & Widget-Setup | 1:1 Widget-Editor & REST-API |
| :---: | :---: | :---: | :---: |
| <img src="./docs/assets/beta/01_beta_assist_quick_actions.png" width="185" alt="Bild aus, Sleep & Sprache" /> | <img src="./docs/assets/beta/02_beta_setup_languages_accent.png" width="185" alt="7 Sprachen & Akzentfarbe" /> | <img src="./docs/assets/beta/04_beta_audio_only_and_widgets.png" width="185" alt="Audio-Only & Widget-Setup" /> | <img src="./docs/assets/beta/05_beta_widget_preview_rest_api.png" width="185" alt="1:1 Widget-Editor & REST-API" /> |

---

## 🧪 Beta / Vorschau `v1.8.15-beta` *(Entwicklungsstand nach Release `v1.8.13`)*

Neue Funktionen in aktiver Entwicklung für das nächste Update oberhalb von `v1.8.13`:
- **Vollständige TV-Systemeinstellungen & Kindersicherung (Loewe Remote API v1.0.47):** Neuer 4-Reiter-Dialog (*System, Kindersicherung, Upgrades, TV-Export*) direkt aus dem Live-Status-Popup und *Setup → Komfort*: bearbeitbarer **TV-Netzwerkname (`NetworkHostName`)**, Live-Schalter (*Wake-on-LAN, WolInteractive, Multiroom, DLNA-Renderer, DR+ Streaming-Server*), vollständige **Mobile-Recording**-Auslesung (`POP3`/`IMAP`, Abruf-Zeitfenster, E-Mail, maskierte PIN), komplette **TV-Kindersicherung** (`LockAll`, tägliches Zeitfenster `LockAllDaily`, FSK `6/12/16/18` & **Einzelsender sperren/entsperren** mit im Diagnoselog maskierter TV-PIN), **Feature-Upgrades** per Artikelnummer sowie **TV-Export-Prüfung** (`ExportServiceLists` / `settings.txt`).
- **120-FPS EPG-Zeitleiste (GPU-Canvas & Viewport-Culling):** Neu aufgebaute EPG-Zeitleiste mit GPU-`drawWithCache`-Rendering, `O(log N)`-Suche und fixierter Zeitachse für flüssiges horizontales Scrollen auch bei großen Senderlisten.
- **Sprachhilfe-Popup & zeit-/datumsbasierte EPG-Aufnahmen:** Fragen wie *„Hilfe“*, *„Hilf mir“*, *„Was kannst du“* oder *„Was kann ich dir sagen“* öffnen ein kompaktes Vorschlags-Popup mit Wiki-Direktlink & TTS-Antwort (*„Das sind ein paar Vorschläge.“*). EPG-Timer-Befehle unterstützen nun Uhrzeit, Wochentag & Monatstag (*„Nimm Tagesschau gegen 20 Uhr auf“*, *„am Montag um 20:15 Uhr“*, *„am 11. um 20 Uhr“*).
- **Kompakteres Querformat, Assist-Schnellleiste & Kopfzeilen-Mikrofon:** Einklappbare Filter-/Listen-Leisten im Querformat, einstellbare Spaltenanzahl im Setup, Assist-Schnellleiste (*Bild aus, Sleep, Sprache, Streaming*) im Querformat & Tabletop-Modus, optionaler Mikrofon-Schnellbutton in der Kopfzeile sowie Einbinden ungekoppelter TVs ohne sofortige Kopplungsanfrage.
- **Stabilitäts- & Concurrency-Härtung:** Prozessweiter Per-Host-Mutex für TV-Port `905` (App, Widget, REST-API & AppFunctions kollidieren nicht mehr), gehärtete TTS- & EPG-Caches, TV-Wechsel-Generation (`activeTvEpoch`), abgesicherter Pay-TV-Auto-PIN-Guard sowie atomares, absturzsicheres Dateischreiben für Backups und Einstellungen.
- **Echter TV-Kopplungsdialog, Sitzungs-Freigabe & Dauerzugriff am TV:** Bei der Erstkopplung blendet der eingeschaltete Loewe TV eine echte Ja/Nein-Abfrage (`SetActionField` / `GetActionField`) ein; auch bei abgelehnter Kopplung bleibt der TV sauber in der Geräteliste. Bei jeder neuen Sitzung fragt der TV am Bildschirm nach Steuerungsfreigabe (**Ja** = Vollzugriff, **Nein** = sicherer **Lesemodus & Timer-Programmierung**). Für maximalen Komfort lässt sich per App-Dialog ein **dauerhafter Vollzugriff** am TV anfragen und mit Ja bestätigen; frische Sitzungen melden sich dann dezent per Kurz-OSD (*„Loewe Buddy von `<Gerät>` verbunden“*).
- **Neue Formfaktoren (Foldables & Tablets) & Querformat-Feinschliff:** Adaptive Layouts für aufgeklappte **Foldables** (inkl. **Tabletop-Modus** mit echter Scharnier-Trennung über Jetpack WindowManager) und **Tablets** mit seitlicher SL420-Navigationsleiste (`Navigation Rail`), 2-Pane-Cockpit sowie dynamischen Mehrspalten-Rastern (`2–4` Spalten für Sender & DR+, `1–3` Spalten für Timer & DLNA). Im Querformat spart eine kompakte Kopfzeile Höhe; Listentitel unterstützen mehrzeilige Darstellung.
- **Lokale Sprachantworten (TTS) mit 6 Stimmenmustern & Loxone-Vorlagen:** Kurze, flüssige Sprachbestätigungen direkt auf dem Gerät (3 weibliche & 3 männliche Stimmenmuster mit sofortiger Hörprobe) sowie fertige **Loxone-Config-Vorlagen** (`VO_LoeweBuddy.xml` / `VI_LoeweBuddy.xml`) für die REST-API.
- **Erweiterte Sprachsteuerung (In-App, Gemini & REST-API):** Exakte Lautstärkeänderung (*„Erhöhe/senke die Lautstärke um 5“*), **Aufnahme starten/stoppen**, **aktuelle Sendung aufnehmen**, **EPG-Timer-Suche** (*„Nimm Tatort von ARD auf“* – sucht chronologisch nächsten Treffer im TV-/Web-EPG inkl. deutscher Sender-Aliase) sowie **Jugendschutz-PIN-Freigabe** (*„Bestätige den Jugendschutz“*, *„Bestätige die PIN“*, *„Jugendschutzpin eingeben“*) – vollständig gelistet im [Sprachbefehle-Wiki](./docs/wiki/Sprachbefehle.md).
- **Korrigierte Assist-Media-OLED-Anzeige bei Standby & Standby-Aufnahme:** Im Standby und bei laufender DR+-Aufnahme im Hintergrund/Standby zeigt das OLED keine veralteten Sender-, EPG-, Logo- oder Lautstärkedaten mehr an, sondern klar den **Standby- bzw. Standby-Aufnahmestatus** inkl. aktivem Aufnahmetitel, aufgenommenem Sender, Restzeit, Fortschrittsbalken und nächstem geplanten Timer.
- **Pay-TV & Sky Jugendschutz-PIN (CI+):** Erkennt das komplette Sky-Paket über **DVB-ONID `133` (`0x0085`)** sowie verschlüsselte / CI+-Sender samt **FSK-16+/18-Altersfreigabe** direkt aus der TV-EPG-Datenbank (`de.loewe.sl2.epg` Feld `2011` + `ExtendedInfo`). Bietet **CI-Kartenprofile** im Komfort-Setup, individuelle **Sender-PINs / Karten-Zuordnungen** (für mehrere CI-Karten), einen sicheren **1-Tipp-Banner** auf Assist & Senderliste sowie eine optionale **Vollautomatik** (max. 1× pro Sendung, kein Retry gegen Smartcard-Sperre, ohne `OK` bei Sky CI+, im AES-256-Backup gesichert).
- **Helles / Dunkles / System-Design (`AppThemeMode`) & authentische helle Assist-Skins:** App-weites Farbschema (*System / Hell / Dunkel*) mit WCAG-AA-Kontrasten, originalgetreuer **silberner Classic Assist** (mattschwarzer Kopf, silberweiße Power-Taste & gebürsteter Aluminium-Korpus), **grauer Assist Easy** im Hellmodus sowie dunklem Hintergrundschutz für weiße Senderlogos.
- **3 Hinweis-Iconsets (neu: „Schlicht“):** Einheitliche Auswahl zwischen **Buddy**, **Schlicht farbig** (Loewe-os4) und dem puristischen Set **Schlicht** (rein weiße Geräte-Zentralicons mit animierter drehender Sanduhr, statischem OK-Haken, Info-`i` & `X` sowie schlichtem flachem Akzentbalken – bei Arbeit links ↔ rechts gleitend, sonst von links nach rechts aufbauend).
- **2-stufiges feststehendes Setup-Unterband & Auto-Hide-Scrollbalken:** Lange Setup-Bereiche (*Oberfläche & UI*, *Komfort*, *Verbindung & Diagnose*) sind über ein zweites feststehendes Unterband gegliedert (scrollt nicht mit); alle vertikalen Listen zeigen beim Scrollen am rechten Rand einen dezenten Scrollbalken in App-Akzentfarbe, der im Ruhezustand unsichtbar wird.
- **Vollständige 7-Sprachen-Lokalisierung (`DE`, `EN`, `ES`, `FR`, `IT`, `NL`, `JA`):** Sämtliche neuen Bereiche (TV-Kopplungsdialog & Dauerzugriff, Pay-TV-PIN, TTS-Stimmen, Hinweis-Icons, OLED-Standby & Setup-Unterband) sind komplett in allen 7 App-Sprachen übersetzt.
- **Cloud- & Lokal-Backup / Wiederherstellen (OneDrive, Google Drive & Co.):** Sichern & Wiederherstellen gleichberechtigt nebeneinander ohne Redundanzen – Wiederherstellen öffnet gezielt alle Cloud- & Datei-Apps (Samsung Eigene Dateien inkl. OneDrive & Google Drive, Google Drive, WEB.DE, Nextcloud, Total Commander) und unterstützt zusätzlich direktes **Teilen / Öffnen mit → Loewe Buddy** aus jeder Cloud-App.
- **Verbessertes Erstverwendungs-Onboarding & TV-Löschen:** Direkte WLAN-Suche & Sprung ins TV-Menü beim Erststart ohne eingerichteten TV; jeder gespeicherte TV (inkl. letztem Profil) lässt sich mit Bestätigungsdialog sauber entfernen.

### Vorschau – Beta `v1.8.15-beta`

| Classic Assist Silber (Hellmodus) | Neues Hinweis-Iconset „Schlicht“ |
| :---: | :---: |
| <img src="./docs/assets/beta/07_beta_classic_assist_silver_light.png" width="240" alt="Classic Assist Silber (Hellmodus)" /> | <img src="./docs/assets/beta/08_beta_iconset_schlicht.png" width="320" alt="Hinweis-Iconset Schlicht" /> |

---

## 🤝 Community, Sicherheit & Weitere Dokumente

- [📚 Wiki & Technische Dokumentation (REST-API, Schnittstellen & FAQ)](./docs/wiki/Home.md)
- [📋 CHANGELOG.md](./CHANGELOG.md)
- [⚠️ Bekannte Hinweise (`docs/KNOWN_ISSUES.md`)](./docs/KNOWN_ISSUES.md)
- [🤝 Mitwirken (`CONTRIBUTING.md`)](./CONTRIBUTING.md)
- [💬 Verhaltenskodex (`CODE_OF_CONDUCT.md`)](./CODE_OF_CONDUCT.md)
- [🛡️ Sicherheitsrichtlinie (`SECURITY.md`)](./SECURITY.md)
- [⚖️ Lizenz (`LICENSE`)](./LICENSE) *(gilt für dieses öffentliche Dokumentations- & Community-Repository; die Android-App wird über Google Play bereitgestellt)*
- [🔒 Datenschutzerklärung / Privacy Policy](https://keeper161283.github.io/LoeweBuddy/privacy-policy.html)
