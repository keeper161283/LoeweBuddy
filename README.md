<p align="center">
  <img src="./docs/assets/feature_graphic_1024x500.png" alt="Loewe Buddy – TV Companion" width="100%" />
</p>

# Loewe Buddy – TV Companion (`de.community.tvbuddy`)

Unabhängige, werbefreie Heimnetz-Companion-App für klassische und moderne **Loewe Fernseher** (`SL1xx`–`SL5xx` & `MB180`) – **100 % lokal, kein Konto, kein Tracking**.

🌐 **Projekt-Webseite (GitHub Pages):**  
https://keeper161283.github.io/LoeweBuddy/

📚 **Wiki & Technische Dokumentation (REST-API, Schnittstellen, Protokolle & FAQ):**  
https://github.com/keeper161283/LoeweBuddy/wiki

🔒 **Datenschutzerklärung / Privacy Policy (Play-Store-URL):**  
https://keeper161283.github.io/LoeweBuddy/privacy-policy.html

---

## 📚 Dokumentation im Wiki

Die ausführliche technische Dokumentation ist strukturiert im **[GitHub Wiki](https://github.com/keeper161283/LoeweBuddy/wiki)** gepflegt:
- **[Startseite (Home)](https://github.com/keeper161283/LoeweBuddy/wiki)** – Überblick, Architektur & Schnellstart
- **[REST-API-Dokumentation](https://github.com/keeper161283/LoeweBuddy/wiki/REST-API-Dokumentation)** – Alle HTTP/JSON-Endpunkte (Port `8095`), Bearer-Token-Auth, RC-Code-Tabelle & fertige Beispiele für **Home Assistant, ioBroker, Node-RED & cURL**
- **[Schnittstellen & Protokolle](https://github.com/keeper161283/LoeweBuddy/wiki/Schnittstellen-und-Protokolle)** – Loewe SOAP/XML (Port `905`), UPnP/DLNA, DIAL, Wake-on-LAN, Backup-Archivformat (`AES-256-GCM`), Android AppFunctions & **Chassis-Kompatibilitätsmatrix (`SL1xx`–`SL5xx`, `MB180`, `SL7xx+`)**
- **[Installation & Ersteinrichtung](https://github.com/keeper161283/LoeweBuddy/wiki/Installation-und-Ersteinrichtung)** – WLAN-Suche, Kopplung, Multi-TV-Verwaltung, Themes, Skins & Hinweis-Iconsets
- **[Backup & Wiederherstellung](https://github.com/keeper161283/LoeweBuddy/wiki/Backup-und-Wiederherstellung)** – Cloud- & Lokal-Backup (Google Drive, OneDrive, Nextcloud, Lokal) & Google One Auto-Backup
- **[FAQ & Fehlerbehebung](https://github.com/keeper161283/LoeweBuddy/wiki/FAQ-und-Fehlerbehebung)** – Antworten zu *Bild aus*, Wake-on-LAN, MB180, EPG & Diagnose

---

## 🚀 Release `v1.5.0` *(Google Play eingereicht)*

Offizieller Play-Store-Release-Stand:
- **4 originalgetreue Fernbedienungs-Skins (1:1):** *Classic Assist*, *Assist Media (OLED)*, *Assist Easy* & *Loewe Remote (SL7)* inkl. HDMI-CEC & Querformat.
- **Multi-TV & klassische Loewe-Hardware:** `SL1xx`–`SL5xx`, `MB180` (*Reference, Connect, Art, bild 1–9, bild v*) sowie *MediaVision 3D, SoundVision, MediaCenter, AirSpeaker* inkl. Wake-on-LAN.
- **2-Tab-Status- & OSD-Popup (Loewe Remote API v1.0.47):** OSD-Nachrichten direkt auf dem TV anzeigen, Live-TV-Systemeinstellungen (*WOL, WolInteractive, Multiroom, Ton-/Untertitelspur*), Speicher-Volumes, Kindersicherung & Feature-Upgrades.
- **Senderlisten, PIP & EPG-Zeitleiste:** Live-TV-Stream aufs Handy, exklusive Bild-in-Bild-Steuerung (`PIP`) mit DLNA-Schutz, Favoriten-Editor am TV, Sendertabellen-Backup & Mobile-Recording-Timer.
- **DR+ Archiv, Follow Me & DR+ Share:** HDD-Kapazitätsbalken, Archiv-Streaming und Übergabe an andere Loewe TVs im Haus.
- **DLNA / UPnP Streaming & 6 Sprachen:** Hintergrund-DMS (Fotos/Videos/Musik), MB180 MediaHome, 6 Sprachen (`DE`, `EN`, `ES`, `FR`, `IT`, `JA`) + Lokalisierungseditor.

### Screenshots – Release `v1.5.0`

| Assist Media OLED | Loewe Remote SL7 | Senderliste, Logos & PIP | EPG-Zeitleiste |
| :---: | :---: | :---: | :---: |
| <img src="./docs/assets/release-1.5.0/01_remote_assist_media_1080x1920.png" width="190" alt="Assist Media OLED" /> | <img src="./docs/assets/release-1.5.0/02_remote_sl7_1080x1920.png" width="190" alt="Loewe Remote SL7" /> | <img src="./docs/assets/release-1.5.0/03_channels_and_pip_1080x1920.png" width="190" alt="Senderliste & PIP" /> | <img src="./docs/assets/release-1.5.0/04_epg_timeline_1080x1920.png" width="190" alt="EPG Zeitleiste" /> |

| DR+ Archiv & HDD | DR+ Follow Me & Share | OSD & Live-Settings | Multi-TV & Wake-on-LAN |
| :---: | :---: | :---: | :---: |
| <img src="./docs/assets/release-1.5.0/05_dr_plus_archive_1080x1920.png" width="190" alt="DR+ Archiv" /> | <img src="./docs/assets/release-1.5.0/06_dr_plus_follow_me_share_1080x1920.png" width="190" alt="DR+ Follow Me & Share" /> | <img src="./docs/assets/release-1.5.0/07_tv_control_osd_settings_1080x1920.png" width="190" alt="OSD & Live-Settings" /> | <img src="./docs/assets/release-1.5.0/08_multi_tv_overview_1080x1920.png" width="190" alt="Multi-TV & WOL" /> |

---

## 🧪 Beta / Vorschau `v1.8.13+` *(Aktueller Entwicklungsstand)*

Alle neuen Funktionen in Entwicklung für das nächste große Update nach `v1.5.0`:
- **Helles / Dunkles / System-Design & authentische helle Assist-Skins:** Umschaltbares App-Theme (*Hell / Dunkel / System*), originale **silberne Classic Assist** (mattschwarzer Kopf, silberweiße Power-Taste & gebürsteter Aluminium-Korpus) sowie **graue Assist Easy** im Hellmodus.
- **3 Hinweis-Iconsets:** Wählbar im Setup zwischen **Buddy**, **Schlicht farbig** (Loewe-os4) und dem neuen puristischen Set **Schlicht** (weiße Geräte-Zentralicons mit animierter Sanduhr und farbigem, von links nach rechts aufsteigendem Statusbalken).
- **Cloud- & Lokal-Backup / Wiederherstellen (optional AES-256-GCM):** Übersichtliche Sichern-&-Wiederherstellen-Steuerung direkt über Google Drive, OneDrive, Nextcloud oder lokalen Speicher (inkl. TV-Profilen, Widget-/OLED-Editoren, Sprache/i18n-Overrides, Sender-Backups, eigener Logos & Gerätebilder) plus Android Auto-Backup (Google One).
- **Verbessertes Onboarding & TV-Verwaltung:** Direkte WLAN-Suche & Sprung ins TV-Menü beim Erststart; jeder gespeicherte TV (inkl. letztem Profil) lässt sich sauber mit Bestätigungsdialog entfernen.
- **Positions- & mehrkanaltonsicheres „Bild aus / Audio-Only“:** Deterministische `P-/HOCH`-Synchronisation am Menüende für Live-TV (Stereo & Mehrkanalton), DR+, DLNA und Radio.
- **Interaktiver 1:1 Homescreen-Widget-Editor & Assist-Media-OLED-Editor:** Bis 8 frei belegbare OLED-Zeilen, dynamisches Cover-Wachstum, 1-Sekunden-Live-Spielzeitticker, Multi-Datenbank Cover-Matching (Jellyfin/Emby, Deezer, iTunes, MusicBrainz, TVMaze, Wikipedia DE→EN) & 12 saisonale Animationen.
- **Integrierte JSON REST-API & System-Gemini App Actions:** HTTP/JSON-Webserver auf Port `8095` für Hausautomatisierung (Home Assistant / ioBroker / Node-RED) + 13 native Android-AppFunctions – vollständig dokumentiert im [Wiki](https://github.com/keeper161283/LoeweBuddy/wiki/REST-API-Dokumentation).
- **7 Sprachen:** Deutsch (`DE`), Englisch (`EN`), Spanisch (`ES`), Französisch (`FR`), Italienisch (`IT`), **Niederländisch (`NL`)** & Japanisch (`JA`).

### Neue Screenshots – Beta `v1.8.13+`

| Bild aus, Sleep & Sprache | 7 Sprachen, Tabs & Akzente | Skins & Hinweis-Iconsets |
| :---: | :---: | :---: |
| <img src="./docs/assets/beta/01_beta_assist_quick_actions.png" width="220" alt="Bild aus, Sleep & Sprache" /> | <img src="./docs/assets/beta/02_beta_setup_languages_accent.png" width="220" alt="7 Sprachen & Akzentfarbe" /> | <img src="./docs/assets/beta/03_beta_skins_and_buddy_style.png" width="220" alt="Skins & Hinweis-Stil" /> |

| Audio-Only & Widget-Setup | 1:1 Widget-Editor & REST-API | TV-Apps konfigurieren |
| :---: | :---: | :---: |
| <img src="./docs/assets/beta/04_beta_audio_only_and_widgets.png" width="220" alt="Audio-Only & Widget-Setup" /> | <img src="./docs/assets/beta/05_beta_widget_preview_rest_api.png" width="220" alt="1:1 Widget-Editor & REST-API" /> | <img src="./docs/assets/beta/06_beta_tv_apps_config.png" width="220" alt="TV-Apps konfigurieren" /> |

---

## 🤝 Community, Sicherheit & Weitere Dokumente

- [📚 GitHub Wiki (REST-API, Schnittstellen & FAQ)](https://github.com/keeper161283/LoeweBuddy/wiki)
- [📋 CHANGELOG.md](./CHANGELOG.md)
- [⚠️ Bekannte Hinweise (`docs/KNOWN_ISSUES.md`)](./docs/KNOWN_ISSUES.md)
- [🤝 Mitwirken (`CONTRIBUTING.md`)](./CONTRIBUTING.md)
- [💬 Verhaltenskodex (`CODE_OF_CONDUCT.md`)](./CODE_OF_CONDUCT.md)
- [🛡️ Sicherheitsrichtlinie (`SECURITY.md`)](./SECURITY.md)
- [⚖️ Lizenz (`LICENSE`)](./LICENSE) *(gilt für dieses öffentliche Dokumentations- & Community-Repository; die Android-App wird über Google Play bereitgestellt)*
- [🔒 Datenschutzerklärung / Privacy Policy](https://keeper161283.github.io/LoeweBuddy/privacy-policy.html)
