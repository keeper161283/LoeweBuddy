> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# ☁️ Backup & Wiederherstellung (Cloud & Lokal)

Loewe Buddy bietet eine durchgängige Backup- und Wiederherstellungs-Engine unter **Setup → Backup & Wiederherstellung (Cloud & Lokal)** – komplett ohne eigene Server und ohne Benutzerkonto.

---

## 1. Was wird gesichert?

Ein vollständiges Backup umfasst sämtliche individuellen App-Daten:
- Alle **Loewe TV-Profile** (Name, IP, Chassis, MAC, Pairing-`ClientId`, `apiId`, TV-E-Mail/PIN, Artikel-/Seriennummer)
- Sämtliche **App-Einstellungen** (Theme *Hell/Dunkel/System*, Akzentfarbe, Assist-Skin, Hinweis-Iconset, Tab-Anordnung, *Bild aus*-Modus, REST-API-Konfiguration)
- **Homescreen-Widget-Editor** & **Assist-Media-OLED-Editor** (alle benutzerdefinierten Zeilen, Tasten & Favoriten)
- **Sprache & eigene Lokalisierungs-Overrides** (i18n-Editor)
- **Sendertabellen-Backups** (SOAP-Favoritenlisten-Sicherungen)
- **Eigene Senderlogos** & **eigene Gerätebilder**
- **Wiedergabe- & DLNA-Verlauf**

---

## 2. Cloud- & Lokal-Archiv (Sofort sichern & wiederherstellen)

Im oberen Bereich stehen zwei direkte Hauptaktionen nebeneinander:

### Sichern (`Sichern (Cloud / Lokal)`)
1. Wähle im Dialog, ob das Archiv mit **AES-256-GCM-Passwortverschlüsselung** geschützt werden soll *(empfohlen für Cloud-Speicher wie Google Drive, OneDrive oder Nextcloud, um Pairing-IDs, REST-API-Token, E-Mail & PIN zu schützen)*.
2. Wähle anschließend:
   - **„In Cloud / Lokal…“** – öffnet den Android-Speicherdialog (SAF), über den du direkt in **Google Drive, OneDrive, Nextcloud** oder einen lokalen Ordner speicherst.
   - **„Teilen…“** – übergibt die `.zip`-Datei direkt an eine andere App (z. B. E-Mail, Messenger, Cloud-App).

### Wiederherstellen (`Wiederherstellen`)
1. Tippe auf **„Wiederherstellen“** – es öffnet sich der Android-Dateiwähler mit direktem Zugriff auf **Google Drive, OneDrive, Nextcloud** und den lokalen Gerätespeicher.
2. Wähle dein `.zip`-Archiv aus.
3. Loewe Buddy zeigt eine **Vorschau** des Archivs (Erstellungsdatum, App-Version, Quellgerät, enthaltene TVs/Backups/Logos/Bilder sowie Verschlüsselungsstatus).
4. Bei geschützten Archiven gibst du das Backup-Passwort ein und bestätigst mit **„Jetzt wiederherstellen“**. Alle Einstellungen und Homescreen-Widgets werden sofort synchronisiert.

---

## 3. Technisches Archivformat

- **Container:** Standard-`.zip`-Archiv (`loewe-buddy-backup-YYYYMMDD-HHMM.zip` bzw. `-enc.zip`) mit `manifest.json` im Klartext für die Vorschau.
- **Verschlüsselung (optional):**
  - Schlüsselableitung: **PBKDF2-HMAC-SHA256** mit zufälligem Salt
  - Nutzdaten-Verschlüsselung: **AES-256-GCM** (authentifizierte Verschlüsselung inkl. Integritätsprüfung gegen Manipulation oder falsches Passwort)

---

## 4. Android Auto-Backup (Google One)

Zusätzlich zum manuellen Cloud-/Lokal-Archiv unterstützt Loewe Buddy das systemseitige **Android Cloud Auto-Backup**:
- Android sichert App-Daten automatisch verschlüsselt in deinem Google-Konto und stellt sie bei einer **Neuinstallation** oder einem **Gerätewechsel** automatisch wieder her.
- Über **„Google-Sync anstoßen“** meldet die App Änderungen aktiv an den Android-`BackupManager`.
- Über **„Android-Status“** öffnest du direkt die Android-Systemeinstellungen zur Kontrolle deines Google-Backups.
- **Wichtig:** Wenn du sofort einen bestimmten Stand manuell einspielen möchtest, nutze immer die Schaltfläche **„Wiederherstellen“** im oberen Bereich.
