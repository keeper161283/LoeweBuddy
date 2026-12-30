> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# ☁️ Backup & Wiederherstellung (Cloud & Lokal)

Loewe Buddy bietet eine durchgängige Backup- und Wiederherstellungs-Engine unter **Setup → Backup & Wiederherstellung (Cloud & Lokal)** – komplett ohne eigene Server und ohne Benutzerkonto.

---

## 1. Was wird gesichert?

Ein vollständiges Backup umfasst sämtliche individuellen App-Daten:
- Alle **Loewe TV-Profile** (Name, IP, Chassis, MAC, Pairing-`ClientId`, `apiId`, TV-E-Mail/PIN, Artikel-/Seriennummer)
- Sämtliche **App-Einstellungen** (Theme *Hell/Dunkel/System*, Akzentfarbe, Assist-Skin, Hinweis-Iconset, Tab-Anordnung, *Bild aus*-Modus, **Pay-TV-/Sky-Kartenprofile & Sender-PIN-Zuordnungen**, REST-API-Konfiguration)
- **Homescreen-Widget-Editor** & **Assist-Media-OLED-Editor** (alle benutzerdefinierten Zeilen, Tasten & Favoriten)
- **Sprache & eigene Lokalisierungs-Overrides** (i18n-Editor)
- **Sendertabellen-Backups** (SOAP-Favoritenlisten-Sicherungen)
- **Eigene Senderlogos** & **eigene Gerätebilder**
- **Wiedergabe- & DLNA-Verlauf**

---

## 2. Cloud- & Lokal-Archiv (Sofort sichern & wiederherstellen)

Im oberen Bereich stehen zwei direkte Hauptaktionen nebeneinander:

### Sichern (`Sichern (Cloud / Lokal)`)
1. Wähle im Dialog, ob das Archiv mit **AES-256-GCM-Passwortverschlüsselung** geschützt werden soll *(empfohlen für Cloud-Speicher wie OneDrive, Google Drive, WEB.DE oder Nextcloud, um Pairing-IDs, Pay-TV-PINs, REST-API-Token, E-Mail & PIN zu schützen)*.
2. Wähle anschließend:
   - **„Cloud-App / Teilen…“** – übergibt die `.zip`-Datei direkt an **OneDrive, Google Drive, WEB.DE Cloud, Nextcloud**, Mail oder andere Apps.
   - **„Ordner wählen…“** – öffnet den Android-Speicherdialog (SAF) für Google Drive oder lokale Ordner.

### Wiederherstellen (`Wiederherstellen` – 2 direkte Wege)
1. **Direkt aus Loewe Buddy:** Tippe auf **„Wiederherstellen“** – es öffnet sich ein App-Auswahldialog (`ACTION_GET_CONTENT`) mit direktem Zugriff auf **Samsung Eigene Dateien (inkl. OneDrive & Google Drive), Google Drive, WEB.DE Cloud, Nextcloud, Total Commander** und lokalen Speicher.
2. **Direkt aus deiner Cloud-App:** Tippe deine `LoeweBuddy_Backup_….zip`-Datei direkt in **OneDrive, Google Drive, WEB.DE oder Eigene Dateien** an und wähle **Teilen → Loewe Buddy** oder **Öffnen mit → Loewe Buddy**.
3. Loewe Buddy zeigt sofort eine **Vorschau** des Archivs (Erstellungsdatum, App-Version, Quellgerät, enthaltene TVs/Backups/Logos/Bilder sowie Verschlüsselungsstatus).
4. Bei geschützten Archiven gibst du das Backup-Passwort ein und bestätigst mit **„Jetzt wiederherstellen“**. Alle Einstellungen und Homescreen-Widgets werden sofort synchronisiert.

---

## 3. Technisches Archivformat

- **Container:** Standard-`.zip`-Archiv (`LoeweBuddy_Backup_YYYY-MM-DD_HHmm.zip` bzw. `_encrypted.zip`) mit `manifest.json` im Klartext für die Vorschau (ohne sensible Daten).
- **Verschlüsselung (optional):**
  - Schlüsselableitung: **PBKDF2-HMAC-SHA256** (`120.000` Iterationen) mit zufälligem Salt
  - Nutzdaten-Verschlüsselung: **AES-256-GCM** (authentifizierte Verschlüsselung inkl. Integritätsprüfung gegen Manipulation oder falsches Passwort)

---

## 4. Android Auto-Backup (Google One)

Zusätzlich zum manuellen Cloud-/Lokal-Archiv unterstützt Loewe Buddy das systemseitige **Android Cloud Auto-Backup**:
- Android sichert App-Daten automatisch verschlüsselt in deinem Google-Konto und stellt sie bei einer **Neuinstallation** oder einem **Gerätewechsel** automatisch wieder her.
- Über **„Google-Sync anstoßen“** meldet die App Änderungen aktiv an den Android-`BackupManager`.
- Über **„Android-Status“** öffnest du direkt die Android-Systemeinstellungen zur Kontrolle deines Google-Backups.
- **Wichtig:** Android erlaubt Drittanbieter-Apps technisch keinen manuellen Google-One-Restore-Button – für sofortiges Wiederherstellen nutze jederzeit die Cloud-/Lokal-Wiederherstellung oben (OneDrive, Google Drive, WEB.DE, Nextcloud & Lokal).
