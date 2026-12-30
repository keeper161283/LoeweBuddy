# Mitwirken an Loewe Buddy (Contributing Guide)

Vielen Dank für dein Interesse an **Loewe Buddy** (`de.community.tvbuddy`)!  
Dieses öffentliche Repository dient als zentrale Anlaufstelle für **Dokumentation, Wiki, Release-Informationen, Fehlerberichte, Feature-Wünsche, Übersetzungs-Feedback und TV-Chassis-Kompatibilität**.

> **Hinweis zum Quellcode:** Die eigentliche Android-App ist ein unabhängiges Community-Projekt und wird signiert über Google Play verteilt. Dieses Repository enthält ausschließlich öffentliche Dokumentation, Assets, Community-Vorlagen und Smart-Home-Beispiele.

---

## Wie du helfen kannst

### 1. Fehler melden (Bug Report)
Bitte prüfe vorab die [bekannten Hinweise (`docs/KNOWN_ISSUES.md`)](./docs/KNOWN_ISSUES.md) und das [Wiki](https://github.com/keeper161283/LoeweBuddy/wiki).  
Nutze anschließend die Vorlage **[Fehlerbericht (Bug Report)](https://github.com/keeper161283/LoeweBuddy/issues/new?template=bug_report.yml)** und gib möglichst folgende Angaben mit an:
- **App-Version** (z. B. `v1.5.0` oder `v1.8.13`)
- **Loewe TV-Modell, Chassis & Software-Version** (z. B. *Reference 85, SL420, FW 5.4.6.0*)
- **Verbindungsart** (LAN vs. WLAN) und Android-Version / Smartphone-Modell
- **Schritte zum Nachstellen** sowie ggf. anonymisierter Auszug aus dem Diagnose-Tab (*Full-Stack-Report*, bitte **ohne** persönliche E-Mail/PIN/API-Tokens!)

### 2. Feature-Vorschläge & Verbesserungen
Du hast eine Idee für einen weiteren Skin, ein Smart-Home-Beispiel (Home Assistant, ioBroker, Node-RED, Loxone) oder eine Komfortfunktion?  
Erstelle einfach ein Issue mit der Vorlage **[Feature-Wunsch](https://github.com/keeper161283/LoeweBuddy/issues/new?template=feature_request.yml)**.

### 3. TV-Chassis- & Geräte-Kompatibilität melden
Loewe Buddy unterstützt eine große Bandbreite an Geräten (`SL1xx`–`SL5xx`, `MB180`, *MediaVision 3D, SoundVision, MediaCenter, AirSpeaker*).  
Erfahrungsberichte zu einzelnen Sub-Chassis und Firmware-Ständen kannst du über **[TV-Kompatibilitätsmeldung](https://github.com/keeper161283/LoeweBuddy/issues/new?template=tv_compatibility.yml)** teilen – damit verbessern wir die Wiki-Kompatibilitätsmatrix für alle Nutzer.

### 4. Dokumentation, Übersetzungen & Smart-Home-Beispiele
Pull Requests für dieses Dokumentations-Repository sind jederzeit willkommen:
- Ergänzungen in `docs/`, `README.md` oder Smart-Home-Integrationsbeispielen
- Korrekturen an den Übersetzungshinweisen (`DE`, `EN`, `ES`, `FR`, `IT`, `NL`, `JA`)

#### Ablauf für Pull Requests
1. Repository forken und einen sprechenden Branch anlegen (z. B. `docs/home-assistant-example`).
2. Änderungen klar und kompakt halten (keine persönlichen Zugangsdaten, Tokens, Seriennummern oder privaten IP-Dumps einchecken).
3. Pull Request mit kurzer Beschreibung anhand der PR-Vorlage eröffnen.

---

## Verhaltenskodex

Bitte beachte unseren [Verhaltenskodex (`CODE_OF_CONDUCT.md`)](./CODE_OF_CONDUCT.md). Ein respektvoller, konstruktiver Umgang ist die Grundlage unserer Community.
