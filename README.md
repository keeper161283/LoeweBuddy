<p align="center">
  <img src="./docs/assets/feature_graphic_1024x500.png" alt="Loewe Buddy – TV Companion" width="100%" />
</p>

# Loewe Buddy – TV Companion (`de.community.tvbuddy`)

Unabhängige, werbefreie Heimnetz-Companion-App für klassische und moderne **Loewe Fernseher** (`SL1xx`–`SL5xx` & `MB180`) – **100 % lokal, kein Konto, kein Tracking**.

🌐 **Live-Webseite (GitHub Pages mit interaktiver Galerie & Video-Player):**  
https://keeper161283.github.io/LoeweBuddy/

🔒 **Datenschutzerklärung / Privacy Policy (Play-Store-URL):**  
https://keeper161283.github.io/LoeweBuddy/privacy-policy.html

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
- **Cloud- & Lokal-Backup (optional AES-256-GCM):** Android Cloud Auto-Backup (Google One) + portables ZIP-Komplett-Backup für Google Drive, OneDrive, Nextcloud oder Lokal (inkl. aller TV-Profile, Widget-/OLED-Editoren, Sprache/i18n-Overrides, Sender-Backups, eigener Logos & Gerätebilder).
- **Interaktiver 1:1 Homescreen-Widget-Editor & EPG-Widget:** Natives Fernbedienungs- & EPG-Widget mit 5 frei belegbaren Haupttasten und 2 Schnellaktions-Slots.
- **Interaktiver 1:1 Assist-Media-OLED-Editor:** Original 2×-Displayhöhe (bis 8 Zeilen), dynamisches Cover-Wachstum, 1-Sekunden-Live-Spielzeitticker & 12 saisonale/weltweite Animationen (inkl. Neujahrs-Feuerwerk & Sektflasche).
- **Multi-Datenbank Online-Cover-Matching & Jellyfin/Emby LAN-Poster:** Gestaffelte Cover-Suche (Jellyfin/Emby, Deezer, iTunes, MusicBrainz, TVMaze, Wikipedia DE→EN) inkl. Cover-Diagnose-Trace.
- **Integrierte JSON REST-API & System-Gemini App Actions:** HTTP/JSON-Webserver auf Port `8095` für Hausautomatisierung (Home Assistant / ioBroker) + 13 native Android-AppFunctions.
- **Komfort & 7 Sprachen:** *Bild aus / Audio-Only*-Makro, 1.-Ebene-Sleep-Timer, Sprachsteuerung, globale EPG-Suche, Headless Streaming-Modus, App-Akzentfarben, **Niederländisch (`NL`)** als 7. Sprache & verbesserte `SL4xx`-Modellerkennung.

### Neue Screenshots – Beta `v1.8.13+`

| Bild aus, Sleep & Sprache | 7 Sprachen, Tabs & Akzente | Buddy vs. Schlicht (os4) |
| :---: | :---: | :---: |
| <img src="./docs/assets/beta/01_beta_assist_quick_actions.png" width="220" alt="Bild aus, Sleep & Sprache" /> | <img src="./docs/assets/beta/02_beta_setup_languages_accent.png" width="220" alt="7 Sprachen & Akzentfarbe" /> | <img src="./docs/assets/beta/03_beta_skins_and_buddy_style.png" width="220" alt="Skins & Hinweis-Stil" /> |

| Audio-Only & Widget-Setup | 1:1 Widget-Editor & REST-API | TV-Apps konfigurieren |
| :---: | :---: | :---: |
| <img src="./docs/assets/beta/04_beta_audio_only_and_widgets.png" width="220" alt="Audio-Only & Widget-Setup" /> | <img src="./docs/assets/beta/05_beta_widget_preview_rest_api.png" width="220" alt="1:1 Widget-Editor & REST-API" /> | <img src="./docs/assets/beta/06_beta_tv_apps_config.png" width="220" alt="TV-Apps konfigurieren" /> |

---

## 🎬 Demo-Videos

### 1. DLNA-Wiedergabe & DLNA Request
- **▶ Direkt im Browser abspielen (HTML5-Player auf GitHub Pages):**  
  [DLNA Request Video im Web-Player öffnen](https://keeper161283.github.io/LoeweBuddy/#dlna-demo)
- **📹 Direkt-Stream (MP4 / H.264):**  
  [docs/DLNA Request.mp4 direkt abspielen](https://keeper161283.github.io/LoeweBuddy/docs/DLNA%20Request.mp4)
- **⬇️ Datei im Repository:**  
  [`docs/DLNA Request.mp4`](./docs/DLNA%20Request.mp4)

### 2. Cloud- & Lokal-Backup (CloudSync)
- **▶ Direkt im Browser abspielen (HTML5-Player auf GitHub Pages):**  
  [CloudSync Video im Web-Player öffnen](https://keeper161283.github.io/LoeweBuddy/#cloudsync-demo)
- **📹 Direkt-Stream (MP4 / H.264):**  
  [docs/CloudSync.mp4 direkt abspielen](https://keeper161283.github.io/LoeweBuddy/docs/CloudSync.mp4)
- **⬇️ Datei im Repository:**  
  [`docs/CloudSync.mp4`](./docs/CloudSync.mp4)

---

## 📄 Weitere Dokumente
- [CHANGELOG.md](./CHANGELOG.md)
- [PLAY_STORE_LISTING.md](./PLAY_STORE_LISTING.md)
- [docs/KNOWN_ISSUES.md](./docs/KNOWN_ISSUES.md)
- [Datenschutzerklärung / Privacy Policy (Webseite)](https://keeper161283.github.io/LoeweBuddy/privacy-policy.html)
