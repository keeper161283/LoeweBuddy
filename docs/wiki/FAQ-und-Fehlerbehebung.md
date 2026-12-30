> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# ❓ FAQ & Fehlerbehebung

---

## 📺 „Bild aus / Audio-Only“ trifft im TV-Menü den falschen Eintrag

**Hintergrund:** Loewe TVs (`SL3xx`–`SL5xx`) merken sich im Seitenmenü die zuletzt markierte Zeile, und bei Sendungen mit Mehrkanalton entfällt ggf. ein Menüeintrag.  
**Lösung:** Loewe Buddy nutzt seit `v1.8.13` eine **positions- & mehrkanaltonsichere Synchronisation** über `P− / HOCH` ans Listenende (*Weitere Einstellungen*) und navigiert von unten exakt auf *Bild aus*.
- Prüfe am Loewe TV, dass **„Seitenweise blättern mit P+/P−“** aktiviert ist (Loewe Werkseinstellung).
- Alternativ kannst du im Setup unter **Bild aus / Audio-Only** auch **Radio (`RC 73`)**, **Grün (`RC 26`)** oder ein eigenes RC-Makro konfigurieren.

---

## ⚡ Wake-on-LAN weckt meinen TV nicht auf

1. Prüfe am Loewe TV die Einstellung **Schnellstart / Wake-on-LAN / Netzwerk-Standby** (auch direkt über das 2-Tab-Status-Popup in der App prüfbar).
2. Prüfe im TV-Profil (**TV → Bearbeiten**), ob die korrekte **MAC-Adresse** eingetragen ist.
3. **WLAN vs. Kabel-LAN:** Viele Loewe-Chassis schalten im tiefen Standby das WLAN-Modul ab (*WoWLAN* nicht zuverlässig). Eine **LAN-Kabelverbindung** weckt den TV deutlich zuverlässiger auf.

---

## 📡 Mein Loewe TV (MB180 oder SL7xx/SL8xx) lässt sich nicht koppeln

- **`MB180`-Chassis:** Unterstützt kein SOAP-Steuerungsprotokoll auf Port `905`. Nutze für dein MB180 den **DLNA-Reiter (MediaHome)** zum Abspielen von Fotos, Videos & Musik.
- **`SL7xx / SL8xx` (VIDAA / os7 / os8):** Diese Plattform besitzt nicht mehr die klassische SL2xx–SL5xx SOAP-Schnittstelle auf Port `905`. DLNA-Wiedergabe und Wake-on-LAN bleiben nutzbar.

---

## 🖼️ Senderlogos im Hellmodus kaum sichtbar?

Loewe Buddy erkennt den Hellmodus automatisch und legt Senderlogo-Kacheln (weiße/transparente PNG-Logos) stets auf eine kontraststarke dunkle Fläche, damit alle Logos sauber lesbar bleiben.

---

## 🛰️ Warum blockiert die App Sat-PIP beim zweiten Sender?

Bei Loewe TVs mit **nur einem Sat-Tuner / einer Sat-Leitung** führt ein zweiter Satellitensender auf einem anderen Transponder zum Signalverlust. Der integrierte **Sat-PIP-Schutz** prüft Chassis, Tuner-Ausstattung und Transponder (`onid:tsid`).  
Falls du eine **Dual-Tuner- / Unicable-Anlage** betreibst, kannst du das Verhalten im TV-Profil unter **TV → Bearbeiten** entsprechend umstellen (*Auto / 1 Sat-Tuner / Dual-Tuner*).

---

## 🎵 Cover oder Senderlogo im Assist-Media-OLED aktualisiert nicht

- Bei Live-TV prüft die App EPG-Sendungswechsel automatisch alle 30 Sekunden und nutzt TV-Senderlogos als direkten Fallback.
- Bei DLNA-Medien ohne NAS-Thumbnail durchsucht Loewe Buddy automatisch freie Online-Datenbanken (*Jellyfin/Emby LAN, Deezer, iTunes, MusicBrainz, TVMaze, Wikipedia DE→EN*).
- Bei Problemen: Aktiviere kurz im Setup die Diagnose, öffne den **Diagnose-Tab** und prüfe den **Cover-Match Diagnose-Trace** (dort kannst du auch den Cover-Cache mit einem Tipp leeren).

---

## 🔐 Wie schützt die Pay-TV-/Sky-PIN-Automatik meine Smartcard vor Sperre?

Sky-Smartcards sperren sich nach 3 Fehleingaben. Loewe Buddy schützt deine Karte mehrfach:
- Es werden nur exakt **4-stellige numerische PINs** akzeptiert.
- Die Vollautomatik greift **nur**, wenn Sender (Sky ONID `133` / CI+) **und** FSK-16+/18-Freigabe aus dem TV-EPG (`de.loewe.sl2.epg` Feld `2011` / `ExtendedInfo`) bestätigt sind.
- Pro `(Sender, Sendung)` wird die PIN **maximal 1×** gesendet – es gibt **niemals** automatische Wiederholungen (Retries).
- Bei Sky CI+ wird nach der 4. Ziffer standardmäßig **kein `OK`** gesendet (optional pro Karte umschaltbar).

---

## ☁️ Wie stelle ich ein Backup aus OneDrive, Google Drive oder WEB.DE wieder her?

- **Weg 1 (In-App):** Unter *Setup → Backup & Wiederherstellung* auf **„Wiederherstellen“** tippen → im App-Auswahldialog **Samsung Eigene Dateien (mit OneDrive & Google Drive)**, **Google Drive**, **WEB.DE Cloud** oder **Total Commander** wählen.
- **Weg 2 (Direkt aus der Cloud-App):** Die `.zip`-Backup-Datei direkt in **OneDrive, Google Drive, WEB.DE** oder **Eigene Dateien** antippen → **Teilen** oder **Öffnen mit → Loewe Buddy**.

---

## 🐛 Wie erstelle ich einen hilfreichen Fehlerbericht?

1. Öffne in Loewe Buddy den **Diagnose-Tab** (sofern im Setup nicht ausgeblendet) und kopiere bei Bedarf die relevanten Zeilen aus dem *Full-Stack-Report*.
2. **Wichtig:** Entferne vor dem Posten persönliche Daten (E-Mail-Adresse, PIN, REST-API-Token).
3. Erstelle ein Issue mit unserer **[Fehlerbericht-Vorlage](https://github.com/keeper161283/LoeweBuddy/issues/new?template=bug_report.yml)**.
