> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# 🚀 Installation & Ersteinrichtung

Diese Anleitung führt dich Schritt für Schritt von der ersten Verbindung mit deinem Loewe TV bis zur individuellen Anpassung von Skins, Themes, Hinweis-Icons, Pay-TV-PINs und Widgets.

---

## 1. Voraussetzungen am Loewe TV

- Smartphone/Tablet und Loewe TV befinden sich im **selben lokalen Netzwerk (LAN/WLAN)**.
- Am Loewe TV (`SL3xx`–`SL5xx`) sollte unter **System-Einstellungen → Bedienung → Weitere → Mobile Anwendungen / Smart Assist** der Netzwerkzugriff erlaubt sein.
- Für **Wake-on-LAN** sollte am TV *Schnellstart* bzw. *Netzwerk-Standby / Wake-on-LAN* aktiviert sein (ideal per LAN-Kabel).
- Für die **positions- & mehrkanaltonsichere „Bild aus“-Funktion** muss am TV die Standard-Einstellung **„Seitenweise blättern mit P+/P−“** aktiv sein.

---

## 2. Erster Start & TV hinzufügen

1. Beim ersten Start ohne gespeicherten TV bietet Loewe Buddy direkt zwei Schnellaktionen:
   - **„Im WLAN suchen“** – wechselt direkt ins TV-Menü und startet sofort die automatische Heimnetz-Erkennung (SSDP + UPnP/DIAL-Probes).
   - **„Meine Loewe TVs“** – öffnet direkt die TV-Übersicht (auch zum manuellen Hinzufügen per IP-Adresse).
2. Wähle deinen gefundenen Loewe TV über **„Übernehmen“** aus. Modellname (z. B. *Loewe Reference 85*), Chassis, Softwareversion, Artikel-/Seriennummer und MAC-Adresse werden automatisch erkannt.
3. Tippe auf **„Koppeln“** und bestätige die **Ja/Nein-Abfrage** direkt auf dem Bildschirm deines eingeschalteten Loewe TVs.
   - Wird die Kopplung am TV abgelehnt (**Nein** / **Back** / Timeout), bleibt der TV dennoch sauber in deiner Geräteliste gespeichert und kann später jederzeit erneut gekoppelt werden.

### Sitzungs-Freigabe & Dauerzugriff am TV
- **Standard-Sitzungsschutz:** Bei jeder frischen Verbindung fragt der TV am Bildschirm per Ja/Nein-Dialog, ob Loewe Buddy die Steuerung übernehmen darf:
  - **Ja** → sofortiger **Vollzugriff** für diese Sitzung.
  - **Nein / Abbruch** → sicherer **Lesemodus & Timer-Programmierung** (Status, EPG, Senderlisten, DR+-Übersicht & Timer setzen bleiben verfügbar; aktive Steuerbefehle bleiben gesperrt). Über das obere Hinweisbanner kannst du die Steuerung jederzeit erneut anfragen.
- **Dauerzugriff anfragen:** Im oberen Banner oder unter *Setup → Komfort → TV, Sprache & PIN → TV-Kopplungsdialog & Verbindungs-OSD* kannst du per Dialog **dauerhaften Vollzugriff** am TV anfragen und dort einmalig mit **Ja** bestätigen. Danach entfällt die Sitzungs-Abfrage für diesen TV und jede frische Verbindung meldet sich lediglich dezent per Kurz-OSD (*„Loewe Buddy von `<Gerät>` verbunden“*).

### Multi-TV & TV entfernen
- Du kannst beliebig viele Loewe TVs verwalten und oben in der Kopfzeile blitzschnell zwischen ihnen wechseln.
- Jeder gespeicherte TV (auch das letzte verbleibende Gerät) lässt sich über das Lösch-Symbol in der TV-Übersicht nach Rückfrage sauber entfernen.

---

## 3. Design, Fernbedienungs-Skins, Formfaktoren & Hinweis-Iconsets

Unter **Setup → Oberfläche & UI** passt du die App vollständig an deinen Geschmack an:

### App-Farbthema (*Hell / Dunkel / System*)
- **System:** Folgt automatisch dem Android-Systemmodus.
- **Dunkel:** Klassischer dunkler Loewe-os4-Stil (*Obsidian/Anthrazit*).
- **Hell:** Kontrastreiches helles Design (WCAG-AA) mit automatisch geschützten dunklen Senderlogo-Kacheln.

### 4 Originalgetreue Fernbedienungs-Skins
1. **Classic Assist** – Im Dunkelmodus graue/anthrazit *Reference Assist*; im Hellmodus originale **silberne Loewe Assist** (mattschwarzer Kopf, silberweiße Power-Taste & gebürsteter Aluminium-Korpus).
2. **Assist Media (OLED)** – Mit interaktivem 1:1 OLED-Display (bis zu 8 frei konfigurierbare Live-Zeilen, dynamischem Cover, Live-Sekundenticker & 12 saisonalen Animationen).
3. **Assist Easy** – Reduzierte Großtasten-Oberfläche (im Hellmodus im originalen hellgrauen Assist-Easy-Look).
4. **Loewe Remote (SL7)** – Moderner, kompakter Aufbau.

### 3 Hinweis-Iconsets
Im Setup unter **Hinweis-Icons & Animationen** stehen drei Stile mit Live-Vorschau zur Wahl:
1. **Buddy** – Animiertes Loewe-Buddy-Maskottchen (schraubend bei Arbeit, Daumen hoch bei OK, Hinweiszeichen, traurig bei Fehler).
2. **Schlicht farbig** – Minimalistische, farbige Loewe-os4-Geometrie-Indikatoren.
3. **Schlicht** – Puristische, rein **weiße** Zentral-Icons im Geräterahmen (drehende Sanduhr als einziges animiertes Zentral-Icon; statischer OK-Haken, Info-`i` und `X`) mit schlichtem, flachem Akzentbalken (bei Arbeit fließend links ↔ rechts gleitend, bei OK/Hinweis/Fehler von links nach rechts aufbauend).

### Navigation, Formfaktoren (Foldable & Tablet) & Scroll-Komfort
- **2-stufiges feststehendes Setup-Unterband:** Die Setup-Kategorien und das zweite Unterband für lange Themenbereiche (*Oberfläche & UI*, *Komfort*, *Verbindung & Diagnose*) sind oben fixiert und scrollen bei langen Listen nicht mit.
- **Foldables, Tablets & Querformat:** Auf aufgeklappten Foldables (inkl. **Tabletop-Modus** mit Scharnier-Trennung) und Tablets wechselt die App automatisch auf die seitliche **SL420-Navigationsleiste (`Navigation Rail`)**, 2-Pane-Ansichten sowie Mehrspalten-Raster (`2–4` Spalten für Sender & DR+, `1–3` Spalten für Timer & DLNA). Im Smartphone-Querformat spart eine kompakte Kopfzeile Höhe; Listentitel unterstützen mehrzeilige Darstellung.
- **Auto-Hide-Scrollbalken:** Ein dezenter vertikaler Scrollbalken am rechten Rand in der aktuellen App-Akzentfarbe zeigt beim vertikalen Scrollen die Position an und blendet sich im Ruhezustand vollständig aus.

---

## 4. Pay-TV & Sky Jugendschutz-PIN (CI+)

Unter **Setup → Komfort → *Pay-TV & Sky Jugendschutz-PIN (CI+)*** kannst du Pay-TV- und CI-Karten-PINs komfortabel hinterlegen:
- **Kartenprofile:** Lege z. B. per **`+ Sky-Profil`** (vorbelegt für das komplette Sky-Paket über DVB-ONID `133`, `FSK 16+`, ohne `OK`, `2,5 s` Wartezeit) oder **`+ CI-Karte / Anbieter`** ein oder mehrere Kartenprofile an.
- **Individuelle Sender-PINs:** Ist am Sender nichts hinterlegt, greift automatisch das passende Kartenprofil. Über die Taste **`PIN`** direkt am Sender (in der Senderliste oder im Sender-EPG-Popup) kannst du einzelnen Sendern bei Bedarf eine andere CI-Karte, eine eigene 4-stellige PIN oder *Deaktiviert* zuweisen.
- **1-Tipp-Banner & optionale Vollautomatik:** Auf Assist & Senderliste erscheint bei passenden Sendern ein kompakter **„PIN senden“**-Banner. Bei aktivierter **Vollautomatik** sendet die App die 4 Ziffern nach dem Umschalten automatisch – maximal **1× pro Sendung** und ohne automatischen Retry (Schutz vor Smartcard-Sperre durch 3 Fehleingaben).

---

## 5. Homescreen-Widget, Sprachantworten (TTS) & Sprachen

- **Natives Android-Widget:** Unter *Setup → Komfort → Widgets & REST-API* konfigurierst du Layout (*Kompakt / Standard / Erweitert mit EPG*), 5 Haupttasten und 2 Schnellaktions-Slots in einer **1:1-Live-Vorschau**.
- **Lokale Sprachantworten (TTS):** Unter *Setup → Komfort → TV, Sprache & PIN* lassen sich kurze, flüssige Sprachbestätigungen direkt auf dem Gerät aktivieren – wählbar aus **3 weiblichen und 3 männlichen Stimmenmustern** mit direkter Hörprobe.
- **7 Sprachen:** Deutsch (`DE`), Englisch (`EN`), Spanisch (`ES`), Französisch (`FR`), Italienisch (`IT`), Niederländisch (`NL`) & Japanisch (`JA`) – vollständig lokalisiert inklusive integriertem **Lokalisierungseditor** für eigene Begriffsanpassungen.
