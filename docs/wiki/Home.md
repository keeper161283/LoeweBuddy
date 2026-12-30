> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# Willkommen im Loewe Buddy Wiki

**Loewe Buddy** (`de.community.tvbuddy`) ist eine unabhängige, werbefreie Android-Companion-App für klassische und moderne **Loewe Fernseher** (`SL1xx`–`SL5xx`, `MB180`) sowie klassische Loewe Audio-/Mediageräte – **100 % lokal im Heimnetz, ohne Benutzerkonto und ohne Tracking**.

---

## 🧭 Inhaltsverzeichnis

| Bereich | Inhalt |
| --- | --- |
| **[🎙️ Sprachbefehle](./Sprachbefehle.md)** | Vollständige Liste aller deutschen & englischen Sprachbefehle (In-App, Gemini & REST-API): Lautstärke `±Wert`, Aufnahme Start/Stopp, EPG-Timer-Suche, **Pay-TV/Sky Jugendschutz-PIN**, Sender-Aliase, Sleep-Timer, DR+/DLNA & YouTube |
| **[🔌 REST-API-Dokumentation](./REST-API-Dokumentation.md)** | Integrierter HTTP/JSON-Server (Port `8095`), Authentifizierung, alle Endpunkte, RC-Codes sowie fertige Beispiele für **Home Assistant, ioBroker, Node-RED, openHAB & Loxone** |
| **[🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md)** | Loewe SOAP/XML (Port `905`), UPnP/DLNA, DIAL, Wake-on-LAN, Android AppFunctions, Backup-Archivformat (`AES-256-GCM`) & **Chassis-Kompatibilitätsmatrix** |
| **[📟 RS-232 Schnittstellendefinition](./RS232-Schnittstelle.md)** | Offizielle Loewe RS-232-Referenz (`L27xx` V2.0.1, `SL3xx/SL4xx` V4.1.1 & MediaCenter `LMCX`): RJ12-Pinout, alle Befehle, RC5-Tabelle & Praxisbeispiele (Terminal, Python, `dmenu`-Türklingel-PIP & `ser2net`) |
| **[🚀 Installation & Ersteinrichtung](./Installation-und-Ersteinrichtung.md)** | Erststart mit direkter WLAN-Suche, Kopplung am TV, Multi-TV-Verwaltung, Themes (*Hell/Dunkel/System*), Skins & die 3 Hinweis-Iconsets (*Buddy*, *Schlicht farbig*, *Schlicht*) |
| **[☁️ Backup & Wiederherstellung](./Backup-und-Wiederherstellung.md)** | Komplett-Backup & Restore über Cloud-Speicher (Google Drive, OneDrive, Nextcloud) oder Lokal mit optionalem AES-256-Passwortschutz + Android Auto-Backup (Google One) |
| **[❓ FAQ & Fehlerbehebung](./FAQ-und-Fehlerbehebung.md)** | Lösungen zu *Bild aus / Audio-Only*, Wake-on-LAN, MB180, Sat-PIP, EPG-Quellen, Cover-Matching & Diagnose-Tab |

---

## 🏗️ Systemarchitektur im Überblick

```text
┌────────────────────────────────────────────────────────────────────┐
│                    Smartphone / Tablet (Android)                   │
│                         Loewe Buddy App                            │
│                                                                    │
│  ┌──────────────┐  ┌────────────────┐  ┌────────────────────────┐  │
│  │ Assist Skins │  │  Homescreen-   │  │ Lokale JSON REST-API   │  │
│  │ & OLED/EPG   │  │ Widgets & App- │  │ http://<Handy-IP>:8095 │  │
│  │ & DR+ / DLNA │  │   Functions    │  │ (HA / ioBroker / etc.) │  │
│  └──────┬───────┘  └───────┬────────┘  └───────────┬────────────┘  │
│         └──────────────────┴───────────────────────┘               │
└────────────────────────────┬───────────────────────────────────────┘
                             │ 100 % lokales Heimnetz (LAN / WLAN)
       ┌─────────────────────┼─────────────────────┐
       ▼                     ▼                     ▼
┌──────────────┐     ┌──────────────┐      ┌──────────────┐
│ Loewe SOAP   │     │ UPnP / DLNA  │      │ Wake-on-LAN  │
│ Port 905/XML │     │ & DIAL / DMS │      │ UDP Port 9/7 │
└──────────────┘     └──────────────┘      └──────────────┘
       └─────────────────────┼─────────────────────┘
                             ▼
               ┌───────────────────────────┐
               │   Loewe TV (SL1xx–SL5xx   │
               │   / MB180 / Audio-Gerät)  │
               └───────────────────────────┘
```

---

## 🔗 Wichtige Projekt-Links

- **GitHub Repository:** https://github.com/keeper161283/LoeweBuddy
- **Projekt-Webseite (GitHub Pages):** https://keeper161283.github.io/LoeweBuddy/
- **Changelog:** https://github.com/keeper161283/LoeweBuddy/blob/main/CHANGELOG.md
- **Datenschutzerklärung (Privacy Policy):** https://keeper161283.github.io/LoeweBuddy/privacy-policy.html
- **Fehler oder Kompatibilität melden:** https://github.com/keeper161283/LoeweBuddy/issues
