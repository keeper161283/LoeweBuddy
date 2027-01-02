# Changelog – Loewe Buddy

Alle nennenswerten Änderungen an **Loewe Buddy** (`de.community.tvbuddy`) orientieren sich an [Semantic Versioning](https://semver.org/).

## [1.8.15-beta] – 2027-01-01 *(Beta – Build 10815)*
### Hinzugefügt
- **Vollständige TV-Systemeinstellungen & Kindersicherung (Loewe Remote API v1.0.47):** Neuer 4-Reiter-Dialog (*System, Kindersicherung, Upgrades, TV-Export*) direkt über das Live-Status-Popup sowie *Setup → Komfort*:
  - **System & Netzwerk:** Bearbeitbarer **TV-Netzwerkname (`NetworkHostName`)**, Live-Schalter (`WolEnable`, `WolInteractive`, `MultiroomActive`, `RendererState`, `StreamingShareServer`), Ton-/Untertitelspur, ausklappbare Rohwerte sowie vollständige **Mobile-Recording**-Auslesung (`POP3`/`IMAP`, Abruf-Zeitfenster `HH:mm–HH:mm`, E-Mail, maskierte PIN + Übernehmen).
  - **TV-Kindersicherung (`GetParentalLock` / `ParentalLock`):** 4-stellige TV-PIN (flüchtig im RAM, im SOAP-Diagnoselog automatisch als `pin="****"` maskiert), Komplettsperre (`LockAll`), tägliches Zeitfenster (`LockAllDaily`), Altersfreigabe (`LockAgeRelated` / FSK `6/12/16/18`) sowie **Einzelsender sperren/entsperren** (`LockSingle`).
  - **Feature-Upgrades & TV-Export:** Aktivieren/Deaktivieren von Feature-Paketen per Artikelnummer (`ActivateFeaturePackage` / `DeactivateFeaturePackage`) sowie Prüfung von `ExportServiceLists` auf eingebettete `settings.txt`-Daten.
- **Erweiterte Sprachsteuerung (Hilfe-Popup & Datum/Wochentag/Uhrzeit für EPG-Aufnahmen):**
  - Fragen wie *„Hilfe“*, *„Hilf mir“*, *„Was kannst du“* oder *„Was kann ich dir sagen“* öffnen ein kompaktes Befehls-Popup mit Direktlink zum Sprachbefehle-Wiki und kurzer TTS-Antwort (*„Das sind ein paar Vorschläge.“*).
  - EPG-Timer-Sprachbefehle unterstützen nun Zeit- & Datumsangaben (*„Nimm Tagesschau gegen/um 20 Uhr auf“*, *„am Montag um 20:15 Uhr“*, *„am 11. um 20 Uhr“*, *„am 11. Januar“*) über In-App-Sprache, Gemini AppFunctions und REST-API `/voice`.
- **Kompakteres Querformat, Assist-Schnellleiste & Kopfzeilen-Mikrofon:** Sender-, EPG- und DR+-Listen sind im Querformat deutlich kompakter mit einklappbaren Filter-/Listen-Leisten; die Spaltenanzahl lässt sich im Setup anpassen. Im Querformat & Tabletop-Modus steht die Assist-Schnellleiste (*Bild aus, Sleep, Sprache, Streaming*) direkt bereit; ein optionaler Mikrofon-Schnellbutton in der Kopfzeile startet die Sprachsteuerung von jedem Reiter. Ungekoppelte TVs lassen sich nun auch ohne sofortige Kopplungsanfrage einbinden.

### Optimiert & Behoben
- **120-FPS EPG-Zeitleiste (GPU-Canvas & Viewport-Culling):** Neu implementiertes GPU-`drawWithCache`-Rendering mit `O(log N)`-Suche und fixierter Zeitachse sorgt für flüssiges horizontales Scrollen auch bei großen Senderlisten.
- **Stabilität, Thread-Sicherheit & Crash-Resilienz gehärtet:** Prozessweiter Per-Host-Mutex für TV-Port `905` (verhindert Parallelkollisionen zwischen App, Widget, REST-API & AppFunctions), abgesicherte TTS-Initialisierung & AudioFocus-Synchronisation, Thread-sicheres externes EPG-Repository (`ConcurrentHashMap` + Cache-Generation), synchronisierte Start-/Stop-Lifecycles für DLNA- & REST-Server, TV-Wechsel-Generation (`activeTvEpoch`) gegen veraltete Antworten, gehärteter Pay-TV-Auto-PIN-Guard, Reference-Counter für `isBusy`, sicherer WOL-Job-Cleanup sowie atomares, absturzsicheres Dateischreiben (`AtomicFileWriter`) für Backups, Verlauf und Einstellungen.

## [1.8.14-beta] – 2026-12-31 *(Beta – Build 10814)*
### Hinzugefügt
- **Echter TV-Kopplungsdialog, Sitzungs-Freigabe & Dauerzugriff am TV-Bildschirm:** Bei der Erstkopplung blendet der eingeschaltete Loewe TV nun eine echte Ja/Nein-Abfrage (`SetActionField` / `GetActionField`) ein; auch bei abgelehnter Kopplung bleibt der TV sauber in der Geräteliste erhalten. Bei jeder neuen Sitzung fragt der TV per Ja/Nein-Dialog, ob Loewe Buddy die Steuerung übernehmen darf (**Ja** = Vollzugriff, **Nein** = sicherer **Lesemodus & Timer-Programmierung**). Für maximalen Komfort lässt sich per App-Dialog ein **dauerhafter Vollzugriff** am TV anfragen und mit Ja bestätigen; frische Sitzungen melden sich dann dezent per Kurz-OSD (*„Loewe Buddy von `<Gerät>` verbunden“*).
- **Neue Formfaktoren für Foldables & Tablets sowie Querformat-Feinschliff:** Vollständige Unterstützung für aufgeklappte **Foldables** (inkl. **Tabletop-Modus** mit echter Scharnier-Trennung über Jetpack WindowManager) und **Tablets** mit seitlicher SL420-Navigationsleiste (`Navigation Rail`), 2-Pane-Cockpit und dynamischen Mehrspalten-Rastern (`2–4` Spalten für Sender & DR+, `1–3` Spalten für Timer & DLNA, `1–2` Spalten für TVs). Im Smartphone-Querformat spart eine kompakte Kopfzeile wertvolle Höhe; Listentitel unterstützen nun mehrzeilige Darstellung.
- **Setup-Unterband (2-stufig fixiert):** Lange Themenbereiche im Setup (*Oberfläche & UI*, *Komfort*, *Verbindung & Diagnose*) sind über ein zweites feststehendes Unterband übersichtlich gegliedert.
- **Lokale Sprachantworten (TTS) mit 6 Stimmenmustern:** Kurze, flüssige Sprachbestätigungen direkt auf dem Gerät (3 weibliche & 3 männliche Stimmenmuster mit sofortiger Hörprobe, geroutet über Medien-Audio).
- **Loxone Miniserver & Google Home / Gemini REST-API-Erweiterung:** Direkte Endpunkte für relative Lautstärke (`/volume-delta`), Aufnahme- & EPG-Timer-Steuerung (`/recording/*`, `/record-epg`) und Pay-TV-PIN (`/pin`), inkl. fertiger Loxone-Config-Vorlagen (`VO_LoeweBuddy.xml` / `VI_LoeweBuddy.xml`).
- **Vollständige 7-Sprachen-Lokalisierung (`DE`, `EN`, `ES`, `FR`, `IT`, `NL`, `JA`):** Alle neuen Funktionen (Pay-TV-PIN, TTS-Stimmen & Sprachantworten, Hinweis-Icons, OLED-Standby, Setup-Unterband sowie TV-Steuerungsfreigabe & Dauerzugriff) sind komplett in allen 7 App-Sprachen übersetzt.
- **Erweiterte Sprachbefehle (In-App, Gemini AppFunctions & REST-API `/voice`):** Exakte Lautstärkeänderung (*„Erhöhe/senke die Lautstärke um 5“*), **Aufnahme starten/stoppen**, **aktuelle Sendung aufnehmen**, **EPG-Timer-Suche** nach dem chronologisch nächsten Treffer inkl. deutscher Sender-Aliase (*„Nimm Tatort von ARD auf“*, *„Programmiere Timer für The Blacklist von Sky Atlantic“*) sowie **Pay-TV-/Sky-Jugendschutz-PIN-Freigabe** (*„Bestätige den Jugendschutz“*, *„Bestätige die PIN“*, *„Jugendschutzpin eingeben“*).
- **Pay-TV & Sky Jugendschutz-PIN (CI+):** Automatische Erkennung des gesamten Sky-Pakets über DVB-ONID `133` (`0x0085` in `MediaItemUuid`) sowie verschlüsselter/CI+-Sender (`Attributes` Bit 1/2) samt FSK-16+/18-Altersfreigabe direkt aus `de.loewe.sl2.epg` (Feld `2011`) und `ExtendedInfo`. Konfigurierbare **CI-Kartenprofile** im Komfort-Setup, individuelle **Sender-PINs / Karten-Overrides** in der Senderliste, sicherer **1-Tipp-Banner** und optionale **Vollautomatik** (max. 1× pro Sendung, kein Retry gegen Smartcard-Sperre, ohne `OK` bei Sky CI+, vollständig im AES-256-Backup gesichert).

### Behoben
- **Assist-Media-OLED & Mini-OLED bei Standby und Standby-Aufnahme:** Im Standby sowie bei laufender DR+-Aufnahme im Standby zeigt das OLED keine veralteten Sender-, EPG-, Logo- oder Lautstärkedaten mehr an, sondern eindeutig den **Standby- bzw. Standby-Aufnahmezustand** mit aktivem Aufnahmetitel, aufgenommenem Sender/Logo, Endzeit, Aufnahmefortschrittsbalken sowie im reinen Standby einem sauberen Standby-Emblem und dem nächsten geplanten Timer.
- **Feststehende Setup-Unterkategorien & Auto-Hide-Scrollbalken:** Die Setup-Unterkategorien-Leiste ist fest oben fixiert und scrollt bei langen Listen nicht mit; alle vertikalen Listen zeigen beim Scrollen am rechten Rand einen dezenten Scrollbalken in der aktuellen App-Akzentfarbe, der im Ruhezustand vollständig unsichtbar wird.
- **Hell-/Dunkel-/System-Design (`AppThemeMode`) & authentische helle Assist-Skins:** App-weites Farbschema (*System / Hell / Dunkel*) mit WCAG-AA-Kontrasten, originalgetreuer **silberner Classic Assist** (mattschwarzer Kopf, silberweiße Power-Taste & gebürsteter Aluminium-Korpus) sowie **grauer Assist Easy** im Hellmodus; Senderlogo-Kacheln bleiben für weiße Logos automatisch dunkel geschützt.
- **Drittes Hinweis-Iconset „Schlicht“ & einheitliche Benennung:** Im Setup stehen nun **Buddy**, **Schlicht farbig** und **Schlicht** zur Wahl – das neue Set *Schlicht* nutzt rein weiße Geräte-Zentralicons (nur drehende Sanduhr animiert; OK-Haken, Info-`i` und `X` statisch) mit schlichtem flachem Akzentbalken (bei Arbeit links ↔ rechts gleitend, sonst von links nach rechts aufbauend).
- **Cloud- & Lokal-Backup / Wiederherstellen verbessert:** Sichern & Wiederherstellen gleichberechtigt nebeneinander ohne Redundanzen; Wiederherstellen nutzt jetzt einen expliziten App-Chooser (`ACTION_GET_CONTENT`) für OneDrive (via Samsung Eigene Dateien), Google Drive, WEB.DE, Nextcloud & Total Commander und unterstützt zusätzlich direktes **Teilen / Öffnen mit → Loewe Buddy** für `.zip`-Backups.
- **Verbessertes Erstverwendungs-Onboarding & TV-Verwaltung:** Ohne eingerichteten TV bieten die Ansichten jetzt direkt **„Im WLAN suchen“** (wechselt ins TV-Menü und startet den Scan) und **„Meine Loewe TVs“** an; außerdem lässt sich jeder gespeicherte TV inkl. des letzten Profils sauber mit Bestätigungsdialog löschen.

## [1.8.13] – 2026-12-30 *(Release – Build 10813)*
### Hinzugefügt
- **App-Einstellungen Backup & Restore (Cloud + lokal):** Vollständige Sicherung & Wiederherstellung aller TV-Profile, OLED-, Widget-, Sprach-, Senderlogo-, Gerätebild-, Sendertabellen- und Verlaufseinstellungen – wahlweise automatisch über **Android Cloud Auto-Backup** oder als portables Archiv (Google Drive, OneDrive, Nextcloud oder Lokal, optional **AES-256-GCM**-verschlüsselt) inkl. sofortiger Widget-Synchronisation.

### Behoben
- **Positions- & mehrkanaltonsicheres „Bild aus“-Makro:** Im Live-TV und bei DR+-Wiedergabe synchronisiert eine deterministische `P-/HOCH`-Sequenz die gemerkte Menüposition immer sicher auf den letzten Eintrag (*Weitere Einstellungen*) und fährt von unten direkt auf „Bild aus“ (`3× HOCH` im Live-TV, `1× HOCH` bei DR+, `2× HOCH` bei DLNA) – unabhängig von gemerkter Position, Kanalwechsel oder fehlenden Mehrkanalton-/Untertitel-Einträgen.
- **Zuverlässige Aktualisierung von Cover & Senderlogo im Assist-Media-OLED:** Veraltete AwoX-DLNA-`PLAYING`-Standbilder blockieren Live-TV nicht mehr, EPG-Sendungswechsel aktualisieren das OLED-Cover automatisch im 30s-Takt, TV-Senderlogos dienen als direkter Fallback und fehlgeschlagene Cover-Lookups werden nicht mehr dauerhaft blockiert.
- **TV-Modellerkennung & Geräte-Edit-Karte:** Chassis-Namen (z. B. `SL420` über DIAL) überschreiben erkannte Modellnamen (z. B. *Loewe Reference 85*) bei Neuanlage nicht mehr; korrigierte UPnP-`/happy`-Abfragen, bereinigte synthetische UPnP-Seriennummern und Schnell-Chips für Artikelnummern-Präfixe.

## [1.8.12] – 2026-12-30 (Build 10812 – Neujahrs-Raketenfeuerwerk & aufploppende Sektflasche im Assist-Media-OLED)
### Hinzugefügt
- **Dynamische Neujahrs-Animationen erweitert:** In den interaktiven OLED-Choreografien zündet die Silvester-Rakete nun zwischendurch mehrfarbige **Feuerwerks-Explosionen** quer über das Display und an den Party-/Sekt-Stationen **ploppt eine dunkelgrün-goldene Sektflasche auf** (mit Wackeln, Druckring, fliegendem Korken & sprudelnder Champagner-Bläschenfontäne).
- **Neujahrs-Balken & Gruß veredelt:** Auf dem dynamischen Wiedergabebalken startet die Neujahrs-Rakete zwischendurch eine Mini-Feuerwerkskrone über dem Fortschrittspunkt; im Vollbild-Neujahrsgruß ploppt ebenfalls eine Sektflasche mit auf.

## [1.8.11] – 2026-12-30 (Build 10811 – OLED-Spielzeitinformationen, Live-Sekundenticker & Jellyfin-Gesamtlaufzeit)
### Hinzugefügt
- **Spielzeitinformationen direkt am OLED-Wiedergabebalken:** Zeigt jetzt bei **DLNA**, **DR+** und **Live-TV (EPG)** direkt über dem Balken die laufende Spielzeit inkl. **1-Sekunden-Live-Ticker** (`▶ 1:31:18`), Restlaufzeit & Gesamtlaufzeit (`−25:13 / 1:56:31`), bzw. bei EPG-Sendungen Startzeit, verstrichene Minuten & Endzeit (`20:15 · 34m` / `21:45`) sowie im Lautstärkemodus `Lautstärke` / `XX%`.
- **Automatische Jellyfin-/Emby-Gesamtlaufzeit (`RunTimeTicks`):** Meldet der Loewe TV bei MKV-Streams `TrackDuration = 00:00:00`, ermittelt Loewe Buddy einmalig gecacht über `/Items/<id>/PlaybackInfo` die exakte Gesamtdauer des Films/Titels für Fortschrittsbalken & Restzeit.

## [1.8.10] – 2026-12-30 (Build 10810 – Cover-Match Diagnose-Trace, Jellyfin/Emby LAN-Poster & Wikipedia DE→EN Kinoposter)
### Hinzugefügt
- **Cover-Match Diagnose-Trace (gekoppelt an Setup → Diagnose):** Zeichnet bei aktivierter Diagnose live jeden Cover-Lookup auf (Roh-Titel, bereinigter Suchbegriff, jede abgefragte Datenbank inkl. HTTP-Status & Treffer/Fallback, finale Cover-URL & Laufzeit in ms) — sichtbar im Diagnose-Reiter inkl. **Cover-Cache leeren** & **Trace kopieren** sowie im Full-Stack-Report (`[8]`).
- **Direkte Jellyfin-/Emby-LAN-Poster-Erkennung (`deriveMediaServerArtworkUrl`):** Erkennt Jellyfin/Emby DLNA-Stream-URIs (`/videos/<id>/...`, `/Audio/<id>/...`) und lädt sofort das hochauflösende lokale Original-Poster (`/Items/<id>/Images/Primary?maxWidth=500`).

### Behoben
- **Online-Cover-Trefferquote für deutsche Filmtitel massiv erhöht:** Nutzt jetzt `de.wikipedia.org` `langlinks` (`DE → EN`, z. B. *„Star Trek II - Der Zorn des Khan“* → *„Star Trek II: The Wrath of Khan“*) kombiniert mit `en.wikipedia.org` `pilicense=any` (lädt offizielle Kinoposter & Albencover) sowie bereinigte iTunes-Suchanfragen ohne Bindestrich-Rauschen.

## [1.8.9] – 2026-12-30 (Build 10809 – Original-OLED +2 Zeilen, dynamisches Cover-Wachstum & Live-EPG-Sendung Bugfix)
### Hinzugefügt
- **Original Assist-Media-OLED um 2 Zeilen erweitert (`356 dp` Höhe):** Unterstützt nun bis zu **8 frei anpinnbare Live-Zeilen** (bzw. bis zu **6 Zeilen** im *Cover groß mittig*-Modus) + neue Schnell-Vorlage **Maxi-Cover (2 Zeilen)**.
- **Dynamisches Cover-Wachstum bei ausgeblendeten Zeilen:** Neue Option **„Cover bei ausgeblendeten Zeilen automatisch vergrößern“** (`assistOledGrowCoverOnHiddenRows`) im 1:1 OLED-Editor — blendet der Nutzer einzelne Zeilen aus (`Zeile ausblenden`), nutzt das Cover/EPG-Bild den freien Raum automatisch (bis `216 dp` im zentrierten Original-OLED).

### Behoben
- **EPG „Aktuelle Sendung“ zeigte Sendername statt Sendungstitel:** In `LoeweSoapClient.getCurrentStatus` wurde `currentEventTitle` zuvor beim Auflösen der Sender-`MediaItemUuid` mit dem Sendernamen vorbelegt, wodurch `GetCurrentEvent` übersprungen wurde. Jetzt wird der Sendername nicht mehr fälschlich als Sendungstitel eingetragen, `GetCurrentEvent` zuverlässig abgefragt und im OLED zusätzlich gegen normalisierte EPG-Sendernamen (`Das Erste HD` ↔ `Das Erste`) abgeglichen.

## [1.8.8] – 2026-12-30 (Build 10808 – DLNA Multi-Datenbank Online-Cover-Matching vor generischen Icons)
### Hinzugefügt
- **Freie Multi-Datenbank Online-Cover-Kaskade (vor jedem generischen Icon):** Für DLNA-Videos, -Serien, -Musik und DR+-Aufnahmen ohne eigenes NAS-/TV-Thumbnail sucht Loewe Buddy jetzt gestaffelt und dauerhaft disk-gecacht (`media_cover_url_cache_v1.tsv`) in mehreren freien, schlüsselfreien Online-Datenbanken:
  - **Audio / Musik / Radio:** *Deezer Public API* → *iTunes Store (DE/US)* → *MusicBrainz + Cover Art Archive* → *Wikipedia*.
  - **Video / Filme / Serien:** *iTunes Store (DE/US, Movie & TVShow)* → *TVMaze Open API* → *Wikipedia / Wikimedia (DE/EN)*.
  - **URI-Dateiname-Fallback:** Fehlt der DLNA-Titel in den Metadaten, extrahiert der Resolver den Dateinamen automatisch aus der Stream-URL.
- **DLNA-Browser & DLNA-Player mit Live-Cover-Matching:** Sowohl alle abspielbaren Medien-Einträge in der DLNA-Dateiliste als auch die aktive DLNA-Wiedergabe-Karte zeigen nun automatisch das gematchte Online-Cover (bzw. das LAN-Foto) und greifen erst bei fehlendem Treffer auf die puristischen Loewe-os4 Medien-Icons zurück.

## [1.8.7] – 2026-12-30 (Build 10807 – Assist Media Original-OLED-Größe 2×, großes zentriertes Cover & DLNA Film-/Musik-Cover)
### Hinzugefügt
- **Original Assist-Media-Displaygröße (2× Höhe, 312 dp):** Im OLED-Editor lässt sich nun zwischen *Kompakt (3 Zeilen)* und *Original Assist Media (2× Höhe)* — exakt nach den Proportionen der offiziellen Loewe Assist-Media-Anleitung — umschalten.
- **Bis zu 6 frei anpinnbare OLED-Zeilen & großes zentriertes Cover:** Neue Layout-Option **Cover groß mittig** (wie im Assist-Media-Handbuch S. 3: Sendungs-/Album-Cover bzw. Senderlogo groß und zentral gerahmt in der Display-Mitte) oder **Cover links** mit bis zu **6 anpinnbaren Live-Zeilen** im Original-Modus + **5 Schnell-Vorlagen** (*Original Hero-Cover 2×*, *Original 6 Zeilen 2×*, *Kompakt Media & Cover*, *Audio & Radio Original*, *Minimal*).
- **DLNA Film-, Serien- & Musik-Identifikation + Loewe-os4 Medien-Icons:** Bereinigt DLNA-Dateinamen (`1080p`, `BluRay`, `x264`, Tracknummern, Dateiendungen), erkennt automatisch den Medientyp (*Video*, *Musik*, *Fotos*), lädt gecacht das passende Film-, Serien- oder Album-Cover (bzw. direkt das LAN-Foto) und fällt ohne Treffer auf puristische, scharfkantige **Loewe-os4 Video-, Musik- und Bild-Icons** (`Sl420LoeweMediaFallbackIcon`) zurück.

## [1.8.6] – 2026-12-30 (Build 10806 – App-weite Akzentfarben, interaktiver 1:1 OLED-Inhalts-Editor & Live-EPG-/Radio-Cover)
### Hinzugefügt
- **App-weite Akzentfarbe (6 Loewe-os4 Farbwelten):** Neue eigenständige Kachel **App-Akzentfarbe (Design)** unter *Setup → Oberfläche & Darstellung* (Eisblau, Platin-Weiß, Bernstein Warm, Smaragd, Loewe Rubinrot, Saphir-Blau). Wirkt sofort einheitlich auf die gesamte App (Menübänder, Kachel-Markierungen, Schieberegler, Badges, Dialoge) **und** auf das Assist-Media-OLED.
- **Interaktiver 1:1 OLED-Inhalts-Editor + 4 Schnell-Vorlagen:** Analog zum Homescreen-Widget-Editor lassen sich im Assist-Media-OLED nun alle Elemente (Vorschaubild/Cover links, alle 3 Inhaltszeilen, Fortschritts-/Lautstärkebalken und Fußzeile) **direkt durch Antippen in der 1:1-Live-Vorschau** austauschen + 4 Schnell-Vorlagen (*Media & Cover*, *TV & EPG-Vorschau*, *Audio & Radio-Cover*, *Technik & Minimal*).
- **Erweiterte OLED-Informationen inkl. Live-Cover & EPG-Sendungsbild:**
  - **TV-Betrieb:** Zeigt das **EPG-Sendungsbild** der aktuellen Sendung sowie optional die **nächste Sendung (`Danach: ...`)** inkl. Startzeit (mit Fallback auf das Senderlogo).
  - **DVB- & Internetradio:** Zeigt den aktuellen Musiktitel/Interpreten inkl. automatisch geladenem & gecachtem **Album-Cover** (mit Fallback auf das Radiosender-Logo).
  - **DR+ & DLNA:** Zeigt Aufnahme-Thumbnails / DLNA-Cover, dynamischen Wiedergabe-Zeitbalken sowie neue frei wählbare Module (*PIP & Timer*, *DR+ Festplatten-Speicher*, *LAN-Ping & TV-IP*, *TV-Modell & Chassis*).

## [1.8.5] – 2026-12-30 (Build 10805 – Visueller Widget- & OLED-Editor, separates EPG-Widget, direkte Widget-Aktionen & Makro-Hinweis)
### Hinzugefügt
- **Interaktiver Widget-Editor mit 1:1-Live-Vorschau:** Im Setup (*Komfort → Homescreen-Widgets*) lassen sich jetzt **alle 5 Haupt-Fernbedienungstasten sowie die 2 Schnellaktions-Slots** direkt per Tipp in der Live-Vorschau aus 26 kategorisierten Aktionen (inkl. `P−/P+`, `TV`, `Radio`, `TV EPG`, `TV DR+`, `YouTube am TV`, `HDMI 1/2`, `Home`, `Info`, `PIP`, `OK`, `Back`, `Sleep 30m`, `Sprache`) belegen + 3 Schnell-Vorlagen (*Standard*, *TV-Zapping*, *Audio & Schlafzimmer*).
- **Eigenständiges EPG- & Live-Status-Widget (`LoeweBuddyEpgWidgetReceiver`):** Separat im Android Widget-Picker wählbar (eigene scharfkantige Vektor-Symbole & 1:1-Picker-Vorschau für beide Widgets!) — zeigt aktuelle & nächste Sendung, Timer-Status sowie 4 Direkt-Buttons (`TV EPG`, `TV DR+`, `EPG APP`, `SPRACHE`).
- **Direkte Widget-Ausführung:** `TV EPG`, `TV DR+`, `YouTube am TV`, `P+/P-`, `HDMI 1/2`, `Radio`, `Bild aus` und `Sleep 30m` werden direkt im Hintergrund am TV ausgelöst; `SPRACHE` startet beim Antippen sofort die Android-Spracherkennung (`VOICE_DIRECT`).
- **Assist-Media OLED-Display-Editor mit 1:1-Live-Vorschau:** Konfigurierbare Hauptansicht, 4 OLED-Akzentfarben (*Loewe Eisblau*, *Platin-Weiß*, *Bernstein Warm*, *Smaragd*) sowie einzeln schaltbare OLED-Module (*EPG-Zeile*, *Lautstärke-/DR+-Balken*, *Uhrzeit & Akku*, *LAN-Info*).
- **Makro-Aktiv-Hinweis (Sleep-Timer & Bild aus):** Blendet während laufender TV-Makros ein klares Warn-Popup mit animiertem Buddy ein, dass parallele Bedienung das Ergebnis beeinträchtigt.

### Behoben & Optimiert
- **Modusabhängiges Bild-aus-Makro inkl. DVB-Radio (`ExportServiceLists` `MediaType="2"`) & Internetradio:** TV (`63 lang → 11 → 11× 33 → 38`), DR+ (`63 lang → 11 → 9× 33 → 38`), DLNA (`63 lang → 11 → 7× 33 → 38`), DVB-Radio & Internetradio (`11 → 7× 33 → 38` ohne `63`, damit der Radioplayer aktiv bleibt).
- **Sleep-Button & Komfortleiste bereinigt:** Einheitliche, unbeschnittene Beschriftung (`Bild aus` | `Sleep` | `Sprache`) mit eigener Kopfzeile für das `(i)`-Info-Icon sowie gezielte Scrolltexte (`basicMarquee`) für lange Medien-Titel & Ordnerpfade.

## [1.8.4] – 2026-12-29 (Build 10804 – System-Gemini-Anbindung, DR+/DLNA-Sprachsuche, REST-API HTML-Doku & Bugfixes)
### Hinzugefügt
- **System-Gemini & Google Assistant Anbindung:** Neben den 13 nativen Android-16/17-**AppFunctions** (`LoeweBuddyAppFunctionService`: neu `playYouTubeOnTv`, `searchDrPlusArchive`, `searchDlnaMedia`, `cancelTvSleepTimer`) bindet Loewe Buddy jetzt **Android App Actions (`res/xml/shortcuts.xml`)** (`OPEN_APP_FEATURE`, `GET_THING`), statische Sprach-Shortcuts, `loewebuddy://`-Deep-Links sowie `MEDIA_PLAY_FROM_SEARCH` ein.
- **Sprachsuche im DR+-Archiv & DLNA-Medienbrowser:** Neuer geometrischer 40-dp-Mikrofon-Button (`Sl420VoiceMicIconButton`) direkt neben dem Suchfeld im DR+-Archiv und im DLNA-Browser sowie direkte Sprachbefehle (*„DR+ Suche Tatort“*, *„DLNA Suche Musik“*, *„Sleep Timer aus“*).
- **REST-API massiv ausgebaut + bebilderte Offline-HTML-Dokumentation (`GET /`):**
  - Neue Endpunkte: `GET /api/v1/tvs/{apiId}/channels`, `POST|GET /api/v1/tvs/{apiId}/channel/{nrOderName}`, `POST|GET /api/v1/tvs/{apiId}/sleep/{15..120|off}`, `POST|GET /api/v1/tvs/{apiId}/voice?q=...`, `GET /api/v1/rc-codes`.
  - Interaktive, bebilderte Loewe-os4 **HTML-Dokumentations- & Live-Testseite** unter `GET /`, `/docs` und `/ui` mit inline **SVG-Architekturdiagramm**, klickbarer **SVG-Assist-Fernbedienung**, Live-Testkonsole sowie fertigen **cURL-, Home-Assistant-, ioBroker- und Node-RED-Beispielen**.
- **Vollständige Hinweis-Popups & Loewe RC-Code-Tabelle:** Neue `(i)`-Hilfe-Popups für *Bild aus / Audio-Only* (inkl. vollständiger **Loewe RC-Code-Tabelle** `11–122`), *Hinweis-Icons & Animationen*, *Homescreen-Widget*, *DLNA-Verlauf („Zuletzt abgespielt“)* und die *Assist-Komfortleiste (Sprachbefehle & Gemini)*.
- **Impressum-Versionsverlauf aktualisiert:** Alle Releases von `v1.0.0` bis `v1.8.4` im *Info & Impressum*-Dialog nachgepflegt.

### Behoben & Optimiert
- **YouTube-Sprachaufruf ohne App-Neustart:** Befehle wie *„YouTube öffnen“* / *„YouTube starten“* werden vor der Such-Regex erkannt (kein Fehlstart mehr); laufende YouTube-TV-Apps wechseln Videos zuverlässig über Lounge/MDX (`screenId`/Live-Session) statt über DIAL-Neustart, und neue Suchbegriffe überschreiben alte Suchtreffer sauber.
- **DLNA-Wiedergabe aus Verlauf / Favoriten behoben:** Entfernt das restriktive SD-`DLNA.ORG_PN`-Profil bei Video-Streams (verhinderte UPnP-Error-714 auf SL420), ergänzt einen automatischen Empty-DIDL-Retry sowie einen sofortigen TV-DMR-Fallback (`Port 1545`), sodass *„▶ Fortsetzen / Start“* auch unmittelbar nach App-Start vor dem SSDP-Scan funktioniert.

## [1.8.3] – 2026-12-29 (Build 10803 – Synchronisierte Versionierung, Setup-Komfort, anpassbares Widget & DLNA-Seek-Fix)
### Hinzugefügt
- **Anpassbares Homescreen-Widget (Layout & Funktionen):** Im neuen Setup-Reiter **Komfort** lässt sich das Widget zwischen *Kompakt*, *Standard* und *Erweitert (EPG & Timer)* umschalten; beide Schnellaktions-Slots sind frei belegbar (*Favorit 1/2*, *EPG öffnen*, *Aktive Timer/DR+*, *YouTube*, *TV-Sleep 30 Min.*, *Radio*, *Sprachbefehl*). Die Kopfzeile zeigt stets den aktuellen Live-Status inkl. Sender, Lautstärke, MUTE, REC & DLNA.
- **Setup-Kategorie „Komfort“:** Obsolete Sammelgruppe *Alle* entfernt und durch *Komfort* ersetzt (*Bild aus*, *Homescreen-Widget*, *REST-API-Webserver* dauerhaft sichtbar außerhalb der Diagnose, *TV-Apps*). **Hinweis-Icons & Animationen** erhielten ein eigenes UI-Tile (getrennt vom Assist-Skin).
- **TV-Sleep-Timer löschen per Makro:** Navigiert von der zuletzt gesetzten Einstellung um `(steps + 1)` nach links über 15 Min. hinaus auf „Aus“, bestätigt mit `OK` und schließt sauber mit **2× `BACK`**.

### Behoben & Optimiert
- **TV-Sleep-Timer-Abschluss:** Sendet am Ende der Sleep-Timer-Kette jetzt **2× `BACK`** zum vollständigen Schließen des TV-Menüs; „Bild aus“ nutzt strikt kurze Tastendrücke ohne langen Menü-Druck.
- **DLNA-Filmwiedergabe-Positionsübergabe behoben:** `resumeRecentDlnaPlayback` wartet per Polling (bis 9 Sek.) aktiv auf den echten `PLAYING`-Zustand nach dem Buffern (`TRANSITIONING`), springt per `REL_TIME` (mit automatischem `ABS_TIME`-Fallback) zur gespeicherten Sekunde und verifiziert/wiederholt den Zeitsprung.
- **REST-API-URLs klickbar & URL-sichere/eindeutige TV-IDs:** Basis-URL (`/api/v1/health`) und `/api/v1/docs` öffnen beim Antippen direkt im Browser; die TV-REST-API-ID wird live URL-sicher bereinigt (z. B. `Küche` → `kueche`) und blockiert Duplikate bereits im Editor.
- **Skalierungs-Button-Rahmen synchron:** Gleiche Rahmenhöhe (`IntrinsicSize.Min` + `fillMaxHeight`) für alle Skalierungs- & Auswahl-Chips (inkl. *Groß* / *Sehr groß*).
- **Buildnummer & Version 100 % synchron (`1.8.3` / `10803`):** `app/build.gradle.kts` berechnet `versionCode` ab sofort zwingend synchron aus `MAJOR * 10000 + MINOR * 100 + PATCH`.

## [1.6.2] – 2026-12-29 (Build 10802 – REST-API-Fix, YouTube-Share, Gemini-Sprachbefehle & Hardware-Schutz)
### Hinzugefügt
- **Native Gemini AppFunctions (`androidx.appfunctions 1.0.0`, Android 16/17) & In-App-Sprachsteuerung:** Loewe Buddy stellt jetzt native System-AppFunctions (`LoeweBuddyAppFunctionService` + `app_metadata.xml`) für Gemini-Sprachbefehle (Ein/Aus, Lautstärke, Mute, Senderwechsel, Bild aus, TV-Sleep-Timer, TV-Status, Geräteliste) bereit – zusätzlich gibt es eine direkte **Sprache**-Mikrofon-Taste auf der Assist-Oberfläche mit natürlichem Deutsch-/Englisch-Parser (`LoeweVoiceCommandParser`).
- **YouTube-Wiedergabe per Link-Teilen (eingehend & ausgehend):** YouTube-Links aus der YouTube-App oder dem Browser lassen sich per Android *Teilen → Loewe Buddy* direkt (inkl. `?t=`-Zeitstempel!) an den TV, die Warteschlange oder das Assist-OLED übergeben; Suchergebnisse & YouTube-Historie bieten zudem einen direkten Teilen-Button.
- **YouTube „Weitere Suchergebnisse laden“:** Suchtreffer lassen sich schrittweise (+8 bis 40 Ergebnisse) direkt im Suchdialog nachladen.
- **MAC-basierte LAN-/WLAN-Erkennung & WLAN-WOL-Hinweis-Popup:** Erkennt anhand von `MAC-Address`, `MAC-Address-WLAN`, ARP & OUI automatisch, ob ein TV per Kabel-LAN oder WLAN verbunden ist, zeigt die Verbindungsart in der TV-Übersicht an und warnt vor Wake-on-LAN über WLAN (WoWLAN) mit klarem Hinweis-Popup zu möglichen Übertragungs-/Standby-Fehlern.
- **Sat-PIP Single-Tuner-Schutz (`LoeweSatPipGuard`):** Prüft vor dem Starten eines zweiten Satelliten-Senders im PIP Chassis/DR+-Tuner-Ausstattung, optionales Profil-Override (*Auto / 1 Sat-Tuner / Dual-Tuner*) sowie Transponder (`onid:tsid`) und unterbindet konfliktbehaftetes Sat-PIP bei nur einem Sat-Tuner/einer Sat-Leitung mit klarer Warnung.

### Behoben & Optimiert
- **REST-API App-Crash vollständig behoben:** `LoeweRestApiForegroundService` ruft `startForeground()` jetzt sofort vor jeglichem Netzwerk-I/O mit `NotificationCompat` auf, startet den `ServerSocket` ausschließlich auf `Dispatchers.IO`, hält `PARTIAL_WAKE_LOCK` + `WifiLock` und cached den API-Token ohne blockierendes `runBlocking`.
- **Zuletzt ausgewählte DLNA-Quelle merken & automatischer Fallback:** Die zuletzt genutzte DLNA-Quelle wird dauerhaft gespeichert (`lastDlnaServerKey`) und beim nächsten Scan automatisch vorausgewählt; ist sie offline, erfolgt ein sauberer Fallback auf den nächsten verfügbaren Server inkl. Statusmeldung.
- **Artikelnummer & Seriennummer automatisch ausfüllen:** Direkte HTTP-Probes bekannter Loewe-UPnP/DIAL-XML-Pfade (`:1543`, `:1545`, `:3333`) als Fallback bei gefiltertem SSDP, erweiterte 5- & 8-stellige Loewe-Artikelnummern-Erkennung sowie automatisches Vorbelegen im TV-Bearbeiten-Dialog.

## [1.6.1] – 2026-12-29 (Build 10801 – Natives Widget, TV-Sleep-Makro & Loewe-os4-Stil)
### Hinzugefügt
- **Schlichter Loewe-os4-Animationsstil (`UiVisualStyle.LOEWE_MINIMAL`):** Im Setup (*Oberfläche & UI*) kann ab sofort mit Live-Vorschau zwischen dem klassischen **Loewe Buddy**-Maskottchen und schlichten, architektonischen **Loewe-os4**-Animationen (rotierendes Loewe-Auge, gezeichneter Haken, Hinweis-Dreieck, Diagnose-Kreuz) gewechselt werden.
- **Einheitliche Loewe-os4-Vektor-Icons statt Emojis:** Neue maßgefertigte Canvas-Icons (`LoeweScreenOffIcon`, `LoeweSleepMoonIcon`, `LoeweClockIcon`, `LoeweDlnaStreamIcon`) auf den neuen Komfort-, Sleep-Timer- und Streaming-Buttons.
- **Niederländische EPG-Quellen (`NL`):** `epgshare01 / open-epg (NL)` und `open-epg.com (NL)` unter *Nederland (NL)* für die neue niederländische Lokalisierung ergänzt.
- **Erweiterter Full-Stack-Diagnosereport & Stacktrace-Sammler (`LoeweDiagnosticCrashCollector`):** Zeichnet Exceptions & ungefangene Abstürze persistent auf (`diagnostic_traces_v1.log`, max. 20 Einträge) und ergänzt den E-Mail-Diagnosebericht um Endgerät/RAM, Akku-Optimierungs-Status, Widget-Anzahl, REST-API-Status & TV-`apiId`s, `GetSettings`, `FullCharacterKeyboard`, aktive DLNA-Wiedergabe sowie Stacktraces.

### Behoben & Optimiert
- **Natives Android Homescreen-Widget (`LoeweBuddyWidgetReceiver`):** Ersetzt den unter Samsung Freecess einfrierenden Glance-`SessionWorker` durch einen sofort (< 2 ms) gerenderten nativen `AppWidgetProvider` mit reinen Loewe-os4-XML-`RemoteViews` (0 Bitmaps, sofort einsatzbereit ohne „Widget wird aktualisiert…“).
- **Samsung-Akku-Optimierung direkt erreichbar:** Öffnet direkt die App-Info-Seite (`ACTION_APPLICATION_DETAILS_SETTINGS`), da Samsung nicht-befreite Apps in der allgemeinen Optimierungsliste ausblendet (*App-Info → Akku → Nicht eingeschränkt*).
- **DLNA-Neustart-Synchronisation & automatischer 5er-Cache:** Nach einem App-Neustart wird eine laufende TV-DLNA-Wiedergabe auf Port 1545 automatisch mit Spielzeit, Lautstärke & TV-DMR synchronisiert und direkt in den 5er-Resume-Cache übernommen.
- **Modusabhängiges „Bild aus“-Makro mit `BACK`-Reset:** Sendet immer zuerst `BACK (63)` zurück in die Normalansicht und führt danach die modusabhängige Sequenz aus (TV/DR+/DLNA: `SOUND → DOWN → OK`, Radio: `GREEN`).
- **Direktes TV-Sleep-Timer-Makro (15–120 Min.):** Setzt den echten TV-Sleep-Timer per Makro (`BACK → Timer lang → 1–6× Rechts → OK → BACK`) für 15, 30, 45, 60, 90 und 120 Minuten.
- **Tonspur- & Untertitel-Umschaltung behoben:** `SetSetting` nutzt jetzt die spezifikationskonformen `ltv:`-Tags (Remote API v1.0.47 S. 63); `cycleTvAudioTrack` verifiziert den neuen Index gegen `GetSettings` und springt am Ende der verfügbaren Tonspuren sauber zurück auf `#0`.
- **Saison-Optionen aufgeräumt:** Der Hauptschalter *Saison-Animationen im OLED aktivieren* bleibt immer sichtbar, während die direkten Testbuttons für Jahreszeiten & weltweite Feste nur noch bei aktiver Diagnoseansicht angezeigt werden.
- **Kompaktere Patch-Versionierung (`v1.6.1`, Build `10801`):** Rückkehr zur kompakten `v1.6.x`-Reihe bei streng monoton steigendem `versionCode` (kein Datenverlust / kein Deinstallieren nötig).

## [1.8.0] – 2026-12-29 (Widget-Fix, TV-Bild-aus, DLNA/YouTube-Resume & REST-API)
### Hinzugefügt
- **Integrierter JSON REST-API-Webserver für Hausautomatisierung (`LoeweRestApiServer` + Foreground-Service):** Steuert alle Loewe TVs im Heimnetz per HTTP/JSON (Home Assistant, ioBroker, Node-RED, openHAB, FHEM) auf konfigurierbarem Port (Standard `8095`) inkl. optionalem Bearer-/Query-API-Token, `/api/v1/docs`-Endpunktkatalog sowie klaren Hinweisen zu Dauerbetrieb, Netzversorgung, Akku-Optimierung und fester Router-IP.
- **Frei editierbare, eindeutige TV-REST-API-IDs (`apiId`):** Jeder TV erhält eine nachträglich bearbeitbare, eindeutige Kurz-ID (z. B. `wohnzimmer`, `reference85`) unter *TVs → Edit*, sodass Smart-Home-Regeln unabhängig von der Einlernreihenfolge dauerhaft stabil bleiben.
- **DLNA 5er-Wiedergabe-Cache & Live-Zeitbalken-Seek:** Die letzten 5 DLNA-Wiedergaben werden inkl. exaktem Wiedergabezeitpunkt lokal gecacht und lassen sich mit 1 Tipp exakt an derselben Stelle per `AVTransport:Seek` fortsetzen; während aktiver Wiedergabe synchronisiert der interaktive Zeitbalken alle 2 Sek. live mit dem Gerät.
- **YouTube 5er-Wiedergabe-Cache:** Die letzten 5 YouTube-Videos werden inkl. gespeicherter Zeitposition gecacht und direkt im YouTube-Dialog zum Fortsetzen am TV oder im Assist-OLED angeboten.

### Behoben & Optimiert
- **Android Homescreen-Widget (Glance) sofort reaktiv & live synchron:** `provideGlance` rendert verzögerungsfrei aus lokalen Daten ohne Netzwerk-Timeout; App-Starts und Status-Updates pushen TV-Name, Status, Lautstärke & Favoriten aktiv in alle Widget-Instanzen.
- **Kein App-Reset mehr bei Versionssprüngen:** DataStore-`ReplaceFileCorruptionHandler`, redundante lokale Spiegeldatei (`loewe_settings_mirror_v1.json`) mit automatischer Notfall-Wiederherstellung sowie aktivierte Android-Backup-/Transfer-Regeln (`backup_rules.xml`, `data_extraction_rules.xml`).
- **Echtes SL3xx/SL4xx „Bild aus“ & echtes TV-Timer-Menü:** Standard-Aktion für *Bild aus* nutzt jetzt die echte Loewe `Ton`-Menü-Sequenz (`SOUND 64 → DOWN 33 → OK 38`, optional Radio/Grün `RC 26`/Custom-Makro); im Sleep-Bereich gibt es jetzt einen direkten Button für das **echte TV-Timer-Menü** am TV neben dem klar getrennten App-Standby-Countdown.
- **DLNA-Lautstärkeregler synchron mit TV-Lautstärke:** Beim aktiven Loewe TV als DLNA-Renderer synchronisiert der Lautstärkeregler in beide Richtungen direkt mit der realen TV-SOAP-Lautstärke.

## [1.7.0] – 2026-12-29 (Multi-TV & Ökosystem + Komfort-Paket v1.6.0)
### Hinzugefügt (v1.7.0 – Multi-TV & Ökosystem)
- **Android Homescreen-Widget (Jetpack Glance 1.2.0, Android 17 konform):** Authentisches Loewe-OS-4-Widget für **Power, Mute, Vol−/+, Audio-Only/Radio** sowie **2 Lieblingssender** direkt vom Homescreen (0 Bitmaps, responsive Größen, R8-gesicherte `ActionCallback`s).
- **Wear-OS-Basis ohne doppelte Netzwerklogik (`LoeweQuickActionDispatcher`):** Zentrale, UI-unabhängige SOAP-/Präferenz-Aktionsschicht mit Data-Layer-kompatiblen Aktions-IDs (`/loewe/quick_action/<id>`) für Widget und künftige Wear-OS-Kacheln.
- **Multi-TV-Sender-Spiegelung & ZIP-Backups:** Sendertabellen können jetzt als **JSON oder ZIP** exportiert/importiert und über `MultiTvChannelMirrorMatcher` (Locator → exakter Name → Basisname/HD) mit 1 Tipp auf einen anderen gekoppelten Loewe TV im Heimnetz gespiegelt werden.
- **Follow-Me-Schnellübergabe im Status-Popup:** 1-Tipp-Übergabe laufender Live-TV-/DR+-Wiedergaben an erkannte Multiroom-Ziele direkt aus dem Status-Popup.

### Hinzugefügt (v1.6.0 – Komfort-Paket)
- **Globale EPG-Volltextsuche über alle geladenen Sender:** Sofortige Mehrfachwort-Suche über Sendungstitel, Beschreibung und Sendernamen inkl. direktem Umschalten, Aufnehmen, Timer-Planung & E-Mail-Timer aus den Treffern.
- **`FullCharacterKeyboard`-Probing & Tastatur-Komfort:** Automatische Erkennung des Chassis-Features `FullCharacterKeyboard` (`UNICODE` vs. automatischer Umlaut-/ASCII-Fallback bei älteren Chassis) sowie `⇥ Tab`- und `⎋ Esc`-Sondertasten.
- **Headless „Streaming-Modus“ (WOL → Handy-Stream ohne Panel):** Dedizierter 1-Tipp-Start im WOL-Dialog und in der Assist-Leiste – weckt den TV nur in den Netzwerk-/DLNA-Standby (Bildschirm bleibt aus) und zieht bei Bereitschaft automatisch den Live-TV-/DR+-Stream aufs Smartphone.
- **„Audio-Only / Bild aus“-Makro & 1.-Ebene-Sleep-Timer:** Konfigurierbare Audio-Only-Aktion (sicherer Radio-Standard, Grüne Taste oder eigenes `InjectRCKey`-CSV-Makro) sowie 1.-Ebene-Sleep-Timer (`15–120 min`) mit Live-Countdown und automatischem Standby-Befehl.

### UI-Feinschliff & Lokalisierung (7 Sprachen)
- **Niederländisch (`NL`)** als 7. App-Sprache ergänzt; alle 7 Sprachen (`DE`, `EN`, `ES`, `FR`, `IT`, `NL`, `JA`) bei 100 % und 115 % Skalierung auf Überläufe geprüft.
- **Kein Text-Clipping & entschlacktes Status-/OSD-Popup:** Alle Filter-Chip-Leisten horizontal scrollbar mit sauberem End-Padding, 2-zeilige Buttons/Chips bei enger Breite, ungekürzte DR+-Speicherzeile (`464,1 GB / 1,0 TB · 536 GB frei`), `--:-- / --:--` bei inaktivem DLNA-Renderer (`NO_MEDIA_PRESENT`) und zentral kapselbares Skin-Branding (`RemoteBrandingConfig`).

## [1.5.2] – 2026-12-29
### Hinzugefügt & Optimiert
- **EPG-Erstinitialisierung beruhigt:** Single-Flight-Entprellung für parallele EPG-Ladevorgänge und stabile Listen-Signaturen in der EPG-Timeline verhindern wiederholtes Auslösen der Lade-Buddy-Animation während Hintergrund-Polls.
- **Erweiterte EPG-Cache-Optionen (Loewe-Maximum):** Senderlimit im Setup jetzt bis **1.000 Sender** (`15 / 30 / 50 / 100 / 250 / 500 / 1000 (Max)`), Speicherlimit bis **200 MB** (Cache bis 250 MB) und Zeitvorschau bis **7 Tage / Max. Anbieter** (unbegrenzte Anbieter-Vorschau).
- **Subnetz-plausibles Wake-on-LAN bei Fehlschlägen:** Exakte IPv4-CIDR-Prüfung ([LoeweLanTools.isIpv4InSameSubnet](method://de.loewe.remote.data.network.LoeweLanTools.Companion#isIpv4InSameSubnet)) gegen aktive lokale WLAN-Interfaces (ohne Mobilfunk/VPN). Bei Timeout- oder Netzwerkfehlern wird Wake-on-LAN proaktiv direkt im Fehler-Popup angeboten – aber nur, wenn das Ziel-TV-Subnetz zum aktuellen WLAN passt.
- **Lokalisierung (6 Sprachen) nachgepflegt:** Vollständige Übersetzungen für DE, EN, ES, FR, IT und JA inkl. 2-Tab-Status-Popup (`Status` / `Steuerung & OSD`), EPG-Max-Optionen, Fehlerbanner und WOL-Hinweisen.

## [1.5.1] – 2026-12-29
### Behoben & Play-Store-Release
- **Release-Start-Absturz (`IllegalAccessError` durch experimentelles R8-`packageScope`) behoben:** Umstellung auf vollständige, stabile R8-Release-Optimierung (`isMinifyEnabled = true`, `isShrinkResources = true`) inkl. eingebetteter Debug-Symbole (`debugSymbolLevel = "FULL"`).
- **Zuverlässiges Wake-on-LAN mit Direkteinschalten:** Automatische stille Session-Erneuerung bei nach Deep-Standby abgelaufener `ClientId`, echte `<Power>`-Verifizierung statt verfrühtem DLNA-Abbruch und sicherer Fallback auf `POWER (12)` bei bestätigtem Standby.
- **Keine falsche PIP-Anzeige beim Neustart:** Erkennt den SL3xx/SL4xx-Null-Sentinel `chl0:00-00000000ffff00000000` für geschlossene PIP-Tuner.
- **Offizielle Stationslogos:** 1.854 verifizierte Senderlogos (`tv-logo/tv-logos`) + dynamische EPG-Anbieter-Logos (`open-epg.com`) mit automatischer Kontrast-Hinterlegung und Cache-Bereinigung.
- **Google-Play-Konformität:** Eigenständiger Paketname `de.community.tvbuddy`, Entfernung von `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, zweisprachige Datenschutzerklärung (`docs/privacy-policy.html`).

## [1.5.0] – 2026-12-29
### Hinzugefügt
- **Loewe Art (SL3xx / SL4xx) & Werks-Artikelnummern-Datenbank:** Vollständige Unterstützung für Loewe Art 40/48/55 UHD (`SL310`/`SL410`) und Art 40 Full HD (`SL310F`, `54450`) inkl. eigenem ikonischem Gerätebild (`ART_UHD`) sowie werksverifizierte Artikelnummern für Reference, Connect, bild 1–9 und bild v (`60411`) inkl. neuer Sub-Chassis (`SL415`, `SL320F`, `SL310F`, `SL190`).
- **Offizielle Loewe Remote API v1.0.47 Erweiterungen (2-Tab-Status-Popup `STATUS` | `STEUERUNG & OSD`):**
  - **OSD-Nachrichten an den TV senden** (`SetActionField` / `GetActionField`) inkl. Auto-Ausblenden, OK-/Ja-Nein-Abfrage und TV-Rückmeldung.
  - **Live-TV-Einstellungen (`GetSettings` / `SetSetting`):** Wake-on-LAN, **WOL Direkt-Start (`WolInteractive`)**, DR+ Streaming-Server, DLNA-Renderer, Multiroom, Ton- & Untertitelspur direkt umschalten sowie **1-Tipp-Sync** für Mobile Recording (E-Mail & PIN) vom TV.
  - **Speicher-Volumes (`GetVolumes`), Kindersicherung (`GetParentalLock` / `SystemLocked`) & aktive Loewe Feature-Upgrades (`GetFeature`)**.
- **Exklusive PIP-Steuerung (Bild-in-Bild) mit DLNA-Firmware-Schutz:** `PIP`-Toggle direkt in der Senderliste (aktiver Sender wird mit `PIP ●` markiert, Wechsel gibt den vorherigen frei, erneuter Klick beendet PIP via offiziellem SL3xx/SL4xx-Code `88` / `PIP_HASH`) sowie automatischer Schutz während laufender DLNA-Wiedergaben.
- **4 kontextuelle animierte Meldungs-Buddys:** Eigene animierte Stimmungen für **Fehler** (traurig/Träne), **Warnung & Hinweis** (Zeigefinger + pulsierendes `!`-Schild), **In Arbeit** (schraubend) und **OK / Abgeschlossen** (beide Daumen hoch) – durchgängig in Benachrichtigungen, Hilfe-, WOL-, Reset-, Erststart- und Status-Popups.

### Optimiert & Behoben
- **Einheitlicher Wiedergabe- & PIP-Status** (TV-Live, HDMI-Eingänge, Radio, DR+, DLNA & PIP) konsistent in Kopfzeile, Status-Popup, Remote-Ansicht und Assist-Media-OLED.
- **Korrekte Timer-Bitmaske** nach Spec v1.0.47 S. 51 (`Mo–Fr`, `Serie`, `Erinnerung`, `Entschlüsseln`, `Kopieren`, `Multiroom`) und `ResumePos`-Auswertung im DR+-Archiv.

## [1.4.0] – 2026-12-28
### Hinzugefügt
- **Streaming-Untermenüs (`DLNA` & `Loewe DR+`):** Klare Trennung zwischen lokalem/NAS-DLNA-Streaming und Loewe-Multiroom-Funktionen (**DR+ Follow Me** & **DR+ Share** inkl. direktem Archiv-Browser).
- **Live-Status für DLNA-Wiedergaben (`TvOperatingMode.DLNA_PLAYBACK`):** Laufende DLNA-Streams am TV werden über AVTransport (Port 1545) inkl. Titel, Status & Position im Header oben rechts, im TV-Status-Popup, im Assist-Media-OLED und in der Remote-Ansicht angezeigt.
- **Tiefe DLNA-Suche für große NAS-Server:** Serverseitige UPnP-Suche (`ContentDirectory:1#Search`) mit tiefem DFS-Fallback (`maxDepth = 8`, `250` Ordner, 400 Einträge/Ordner).

### Optimiert & Behoben
- **Vollständige automatische TV-Kopplung & MAC-Adresse:** Bei neu hinzugefügten TVs startet `RequestAccess` ohne Race-Condition; direkt nach `Accepted` werden MAC-Adresse (LAN/WLAN), Chassis, SW-Version & Modellname automatisch mit gültiger `ClientId` eingelesen und gespeichert.
- **Kein Dauer-Polling unerreichbarer TVs:** Lautloser TCP-Vorab-Check + adaptives Backoff (`30 s → 300 s` für aktive TVs, Pause ab 2. Fehlschlag für inaktive Fremdnetz-TVs) halten Diagnose-Logs und Akku sauber.
- **YouTube rein nativ & automatischer Status-Reset:** YouTube startet ausschließlich über DIAL/Lounge (niemals TV-Browser); der Aktiv-Indikator setzt sich beim Verlassen von YouTube am TV automatisch zurück.
- **Aufgeräumte Oberfläche & Loewe-os4-Vektor-Icons:** Entschlacktes DR+-Archiv ohne obsoleten Einleitungstext, schlanke `40 dp` Filter-/URL-Felder (`Sl420CompactSearchField`), reine geometrische Vektor-Symbole statt System-Emojis im DLNA-/DR+-Bereich, entfernte inkompatible Amazon-Kachel und bereinigter Erststart-Hinweis ohne persönliche Anbieterdaten (diese verbleiben im Impressum).

## [1.3.0] – 2026-12-28
### Hinzugefügt
- **Zwei weitere 1:1 Fernbedienungs-Skins im Setup:** Klassische **Loewe Assist Easy** (kompakte silberne Fernbedienung inkl. LED-Indikatoren, 4-Quadranten-Rahmen & Farbbalken) sowie moderne **Loewe Remote (SL7)** (gebürstetes Aluminium, schwarzer Kopf, Streaming-Direkttasten Netflix / Prime Video / Rakuten TV / Deezer / YouTube / Media).
- **Verbindlicher Erststart-Unabhängigkeitshinweis:** Beim allerersten App-Start erscheint ein klarer Hinweis zur Unabhängigkeit von Loewe Technology GmbH, der aktiv mit *„Habe ich verstanden“* bestätigt werden muss.
- **App komplett zurücksetzen im Setup:** Sicherheitsbestätigter Komplett-Reset, der alle TV-Profile, Einstellungen, EPG-Caches, Sendertabellen-Backups, eigenen Logos/Gerätebilder, Sprach-Überschreibungen und den Erststart-Hinweis sauber auf Werkseinstellungen zurücksetzt.
- **DR+ Festplatten-Kapazität:** Anzeige von belegtem/freiem Speicher, Prozentbalken, Aufnahmenanzahl und Gesamtlaufzeit im DR+-Status und im TV-Status-Popup.
- **Vollständiges Impressum & Play-Store-Anbieterdaten** (Michael Loth, Öfingen, Kontakt-E-Mail) im Setup und unter `docs/PLAY_STORE_LISTING.md`.
- **Querformat-2-Spalten-Layout** im Assist-Reiter ohne Unterbrechung laufender OLED-YouTube-Wiedergaben (`movableContentOf`) sowie **Swipe-to-Dismiss** für Benachrichtigungs-Popups.

### Optimiert & Behoben
- **Performance & Polling:** Einsparung unnötiger `GetVolumes`-SOAP-Anfragen (~25–30 % weniger Netzwerklast), automatisches Pausieren des Pollings im Hintergrund (`ON_STOP`) und memoisiertes Filtern/Sortieren von Sender- und DR+-Listen.
- **MB180 DLNA/MediaHome-Hinweiskacheln** statt Kopplungs-Warnungen, reine Vektor-Icons statt System-Emojis, vollständige 6-Sprachen-Lokalisierung (DE/EN/ES/FR/IT/JA) und **R8/ProGuard-Release-Härtung** (`app/proguard-rules.pro`).

## [1.2.0] – 2026-12-28
### Hinzugefügt
- **Zentrale Versionierung:** `version.properties` mit automatischer `versionName`/`versionCode`-Erzeugung und Anzeige unter *Setup → Info & Impressum* sowie in der Full-Stack-Diagnose.
- **Info & Impressum im Setup:** Rechtlicher Unabhängigkeitshinweis, Datenschutz-Übersicht, Open-Source-Bibliotheken und Versionsstand.
- **Loewe Assist Media Skin (1:1 Fotovorlage):** Klavierlack-Schwarz mit vertikaler gebürsteter Silberleiste, blau-schwarzem OLED-Display (inkl. interaktivem `ROOM`-TV-Wechsler & Statusleiste) und ikonischem silbernem Navigationsring.
- **DR+ Follow Me & DR+ Share im Streaming-Reiter:** Aktuelle Wiedergabe/Aufnahme per 1-Tap auf einen anderen Loewe TV im Heimnetz übergeben (inkl. exakter Position) und DR+-Archive direkt zwischen TVs teilen.
- **Ältere Loewe Audio/Video-Hardware integriert:** Profile & Geräteerkennung für **Loewe MediaVision 3D**, **Loewe SoundVision**, **Loewe MediaCenter (Multiroom)**, **Loewe AirSpeaker** und **Loewe Klang** (DLNA/UPnP DMR/DMS & Multiroom-Steuerung).
- **Play-Store-Funktionsbeschreibung:** Vollständige Store-Texte (DE/EN) unter `docs/PLAY_STORE_LISTING.md`.
- **Full-Stack-Diagnose mit E-Mail-Report**, **6 Sprachen (DE, EN, ES, FR, IT, JA)** inkl. **Lokalisierungseditor & JSON-Export**, **Sendertabellen-Backup/-Restore**, **DMS-Hintergrunddienst (Foreground Service)**, **rekursive DLNA-Unterordnersuche**, **HDMI-CEC (`STB`/`VIDEO`)** und **Eigene Web-Apps**.

### Behoben
- **MB180 DLNA-Streaming komplett korrigiert:** Strikte DLNA-1.50-`protocolInfo` (`DLNA.ORG_PN` & `DLNA.ORG_FLAGS`), echte `ContentDirectory:1#Browse`-Paginierung (`StartingIndex`/`RequestedCount`), kategorisierte MediaHome-Ordner (`Videos`/`Fotos`/`Musik`/`Alle Medien`), periodischer SSDP-`alive`-Heartbeat (25 s) auf WLAN-Interface sowie saubere Bereitstellung für reine DMP-Clients (MB180).
- **Wake-on-LAN:** Nach 10 s Wartezeit echte Statusprüfung mit bis zu 2 `POWER_ON`-Wiederholungen.
- **Loewe OS 4 Schieberegler & UI-Skalierung:** Ruckelfreies Ziehen mit Commit beim Loslassen.

## [1.1.0] – 2026-12-27
### Hinzugefügt
- Multi-TV-Verwaltung inkl. LAN-Scanner, Chassis-Fähigkeitsmatrix (`SL1xx`–`SL5xx`, `MB180`), Wake-on-LAN-Dialog und Status-Popup.
- Sendertabellen- & Favoritenlisten-Editor direkt am Loewe TV (`AddFavoriteList`, `MoveServicesFavoriteList`, `ExportServiceLists`).
- EPG-Zeitleiste, Web-EPG-Quellen mit Offline-Puffer, E-Mail-Timer (Mobile Recording), TV-Apps (YouTube DIAL/Lounge, Prime Video, Mediatheken), Logo- & Gerätebild-Editor.

## [1.0.0] – 2026-12-26
### Hinzugefügt
- Erstversion von **Loewe Buddy**: Fehlertoleranter SOAP-Client (`LoeweSoapClient`), Assist-Fernbedienung im Loewe-SL420-Design, Senderliste, DR+-Archiv, Timer-Planung und Roh-XML-Diagnose.
