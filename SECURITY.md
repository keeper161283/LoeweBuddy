# Sicherheitsrichtlinie (Security Policy)

## Sicherheitsarchitektur von Loewe Buddy

**Loewe Buddy** ist konsequent nach dem Prinzip **Privacy & Security by Design** aufgebaut:
- **100 % lokale Kommunikation im Heimnetz:** Die Steuerung deiner Loewe TVs erfolgt direkt lokal über SOAP/XML (Port `905`), UPnP/DLNA, DIAL und Wake-on-LAN – ohne zentrale Cloud-Server, ohne Benutzerkonto und ohne Telemetrie/Tracking.
- **Lokale JSON REST-API (optional, standardmäßig deaktiviert):** Der integrierte HTTP-Server (Standardport `8095`) ist nur aktiv, wenn er ausdrücklich im Setup eingeschaltet wird, und unterstützt optionalen **Bearer-Token-Schutz** (`Authorization: Bearer <token>`).
- **Backup-Verschlüsselung (AES-256-GCM):** Portables Komplett-Backup (`.zip`) für Cloud-Speicher (Google Drive, OneDrive, Nextcloud) oder lokalen Speicher unterstützt optionale **AES-256-GCM-Passwortverschlüsselung** (PBKDF2-HMAC-SHA256) zum Schutz sensibler Daten wie TV-Pairing-IDs, REST-API-Token, TV-E-Mail & PIN.

---

## Unterstützte Versionen

Sicherheitsrelevante Korrekturen werden für den aktuellen Release- und Beta-Zweig bereitgestellt:

| Version / Kanal | Sicherheitsupdates |
| --- | :---: |
| `v1.8.14+` (Aktuelle Beta / Entwicklung) | ✅ Aktiv unterstützt |
| `v1.8.13` (Aktuelles Google Play Release) | ✅ Aktiv unterstützt |
| `< v1.8.13` | ❌ Nicht mehr unterstützt |

---

## Sicherheitslücke melden

Bitte melde vermutete Sicherheitslücken **nicht** öffentlich in einem regulären GitHub Issue.

Nutze stattdessen einen der folgenden sicheren Wege:
1. **GitHub Private Vulnerability Reporting** (sofern im Reiter *Security → Advisories* aktiviert), oder
2. **Direkter Kontakt an den Maintainer** (siehe Kontaktdaten in der [Datenschutzerklärung](https://keeper161283.github.io/LoeweBuddy/privacy-policy.html)).

Bitte nenne nach Möglichkeit:
- Betroffene App-Version und Android-Version
- Genaue Beschreibung des Problems und der Reproduktionsschritte
- Mögliche Auswirkungen (z. B. REST-API, Backup-Format, DLNA-Medienserver, Netzwerk-Parser)

Wir bestätigen den Eingang in der Regel innerhalb von **72 Stunden** und stimmen eine verantwortungsvolle Behebung sowie Veröffentlichung (*Coordinated Disclosure*) mit dir ab.
