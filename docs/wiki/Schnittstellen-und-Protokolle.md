> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# 🧩 Schnittstellen & Protokolle

Diese Seite dokumentiert sämtliche Netzwerk-, TV-, Medien- und Android-System-Schnittstellen, über die **Loewe Buddy** mit Loewe Fernsehern, Medienservern und Android zusammenarbeitet.

---

## 1. Loewe SOAP / XML Remote API (Port `905`)

Die primäre Steuerungsschnittstelle für Loewe Chassis **`SL1xx`–`SL5xx`** (Loewe Remote API v1.0.47):

- **Endpunkt:** `http://<TV-IP>:905/loewe_tablet_0001`
- **Transport:** HTTP/1.1 `POST` mit `Content-Type: application/soap+xml; charset=utf-8` (UTF-8 XML-Envelope).
- **Sequentielle Verarbeitung:** Ältere und klassische Loewe-Chassis (`SL1xx`–`SL5xx`) verarbeiten parallele SOAP-Verbindungen empfindlich; Loewe Buddy serialisiert SOAP-Aufrufe deshalb prozessweit über einen Per-Host-Mutex pro TV (gemeinsam für App-UI, Widget, REST-API und AppFunctions).

### Kopplung (Pairing), Sitzungs-Freigabe & Dauerzugriff
1. **Gerätezugriff anfordern (`RequestAccess`):** Die App sendet ihre eindeutige `ClientId` und einen Anzeigenamen (*Loewe Buddy*). Der TV liefert `AccessStatus = Accepted` (oder `Pending`) samt `fcid`/`ClientId`-Kontext.
2. **Echter Ja/Nein-Bestätigungsdialog am TV (`SetActionField` / `GetActionField`, API v1.0.47 Kap. 9.17):** Ist der Fernseher eingeschaltet, blendet Loewe Buddy direkt eine Ja/Nein-Abfrage auf dem TV-Bildschirm ein (`Selectors = Yes, No`) und pollt `GetActionField(RequestId)` auf die explizite Bedienerentscheidung (`ConsumedPositive` = Ja, `ConsumedNegative` = Nein, `ConsumedEscape` = Abbruch/Back, `Timeout` = Zeitüberschreitung). Auch bei abgelehnter Kopplung wird das gefundene Gerät in der TV-Übersicht gespeichert, sodass jederzeit erneut gekoppelt werden kann.
3. **Sitzungs-Freigabe (Vollzugriff vs. Lesemodus & Timer):** Nach der Erstkopplung fragt Loewe Buddy beim Start jeder neuen Sitzung per TV-OSD (`SetActionField` mit Ja/Nein), ob die Steuerung übernommen werden darf:
   - **Ja (`ConsumedPositive`):** Voller Steuerungszugriff (Fernbedienung, Umschalten, Lautstärke, DR+, Live-Settings).
   - **Nein / Back / Timeout:** Sicherer **Lesemodus & Timer-Programmierung** – Status, Senderlisten, EPG, DR+-Übersicht sowie das Setzen von Timern bleiben nutzbar, während aktive TV-Steuerbefehle blockiert sind.
4. **Dauerzugriff & Sitzungshinweis:** Über den App-Dialog (*Dauerzugriff anfragen*) kann am TV eine einmalige Ja/Nein-Bestätigung für dauerhaften Vollzugriff eingeholt werden (pro TV-Profil gespeichert). Ist Dauerzugriff aktiv, entfällt die Sitzungs-Abfrage und der TV zeigt bei jeder frischen Verbindung lediglich einen dezenten Kurz-Hinweis (*„Loewe Buddy von `<Gerät>` verbunden“*, `IsTimeout = 1`).

### Wichtige SOAP-Operationen
| Bereich | SOAP-Methoden / Protokoll-Details |
| --- | --- |
| **Fernbedienung (IR/RC)** | `InjectRCKey` mit Alphabet `l2700` (Standard-Tasten) und `l2700-hdr` (Transport/DR+: Play, Pause, Stop, Record, FF/RW); unterstützt `press`, `repeat`, `delayed` und `release` (z. B. Langdruck `63`/`11`/`91`) |
| **Tastatureingabe** | `InjectKeyboardKey` (ab `SL2xx`/`SL3xx`–`SL5xx` für Texteingabe in TV-Suchfeldern & Browser) |
| **Live-Status & Lautstärke** | `GetCurrentStatus`, `GetVolume` (Skalierungsfaktor `× 10.000` auf `SL2xx`–`SL5xx`, d. h. `0..990.000` für `0..99 %`), `SetVolume`, `GetMute`, `SetMute` |
| **Senderlisten & Umschalten** | `GetListOfChannelLists`, `GetChannelList`, `ZapToMedia` (`channel://...`, inkl. PIP-Kanalwahl), Favoritenlisten-Bearbeitung |
| **EPG (TV-Datenbank)** | `GetCurrentEvent`, `GetNextEvent` sowie `CreateIterator` / `GetNextItems` auf der internen EPG-Datenbank `de.loewe.sl2.epg` (`SL3xx`–`SL5xx`, inkl. **DVB-SI Feld `2011`** für numerische FSK-Altersfreigabe `16`/`18`), optional angereichert durch freie Web-EPG-Quellen (`Auto`-Modus) |
| **Pay-TV / CI+ & Sky-Erkennung** | `GetChannelList` / `GetMediaItem` liefern pro Sender die Attribut-Bitmaske (`Bit 1` = Encrypted, `Bit 2` = CI+, `Bit 16` = Parental Lock, `Bit 2048` = Assigned CI Slot) sowie die `MediaItemUuid` (`chl0:00-00080085ffff…` → **DVB-ONID `0x0085` = `133` = Sky Deutschland**). In Kombination mit DVB-SI Feld `2011` & `ExtendedInfo` erkennt Loewe Buddy FSK-16+/18-Abfragen zuverlässig |
| **DR+ Archiv & Timer** | `GetDRPlusList` / Archiv-Abfrage, `GetTimerList`, `ProgramTimer`, `DeleteTimer`, DR+ Follow Me & DR+ Share |
| **OSD, ActionFields & Live-Systemeinstellungen** | `SetActionField` / `GetActionField` für interaktive Ja/Nein-Bestätigungen (`ConsumedPositive`/`ConsumedNegative`/`ConsumedEscape`/`Timeout`) und Kurz-Meldungen (`IsTimeout`); vollständiges `GetSettings` / `SetSetting` (Kap. 9.19: `NetworkHostName`, `WolEnable`, `WolInteractive`, `MultiroomActive`, `RendererState`, `StreamingShareServer`, Ton-/Untertitelspur & Mobile-Recording-Details `POP3`/`IMAP` + Abruf-Zeitfenster), Speicher-Volumes (`GetVolumes`), komplette TV-Kindersicherung (`GetParentalLock` / `ParentalLock`, Kap. 9.21: `LockAll`, `LockAllDaily`, `LockAgeRelated` `3..18`, `LockSingle` + `LocatorSequence` mit im Diagnoselog maskierter TV-PIN), Feature-Upgrades (`GetFeature`, `ActivateFeaturePackage`, `DeactivateFeaturePackage`, Kap. 9.18) sowie `ExportServiceLists` (`settings.txt`-Prüfung) |

---

## 2. UPnP / DLNA & lokaler Medienserver (DMS)

Loewe Buddy implementiert eine eigenständige UPnP/DLNA-Schicht für Medienwiedergabe und Geräteerkennung:

- **SSDP-Erkennung (`239.255.255.250:1900`):** Automatisches Auffinden von Loewe TVs, MediaRenderern (DMR), DLNA-Medienservern (DMS, z. B. NAS, FRITZ!Box, Jellyfin, Emby, Twonky, Loewe DR+ Share) und DIAL-Geräten.
- **Direkte HTTP-Fallback-Probes:** Falls ein Router Multicast/SSDP filtert, prüft die App zusätzlich bekannte Loewe-UPnP-/DIAL-XML-Pfade (Ports `:1543`, `:1545`, `:3333`, `/happy`), um Modellname, Chassis, Artikelnummer, Seriennummer und MAC-Adresse zuverlässig auszulesen.
- **DLNA MediaRenderer-Steuerung (DMR):** `AVTransport` (`SetAVTransportURI`, `Play`, `Pause`, `Stop`, `Seek` via `REL_TIME` / `ABS_TIME`, `GetPositionInfo`, `GetTransportInfo`) und `RenderingControl` (`GetVolume`, `SetVolume`, `GetMute`).
- **Hintergrund-Medienserver (DMS / MediaHome):** Stellt Fotos, Videos und Musik vom Android-Gerät per lokalem HTTP-Server als UPnP `ContentDirectory` bereit – so können sowohl `SL3xx`–`SL5xx` (DMR) als auch klassische **`MB180` / `SL1xx`** (DMP / MediaHome) lokale Medien direkt abspielen.
- **Jellyfin / Emby Optimierung:** Erkennt Jellyfin-/Emby-Stream-URIs automatisch, lädt lokale Original-Poster (`/Items/<id>/Images/Primary`) und liest fehlende MKV-Gesamtlaufzeiten (`RunTimeTicks`) über `/Items/<id>/PlaybackInfo` aus.

---

## 3. Wake-on-LAN (WOL) & Netzwerk-Erkennung

- **Protokoll:** Standard-Magic-Packet (`6× 0xFF` + `16× MAC-Adresse`) per UDP-Broadcast auf Port `9` (und Fallback Port `7`).
- **LAN vs. WLAN-Erkennung:** Über UPnP-Attribute (`MAC-Address`, `MAC-Address-WLAN`), lokale ARP-Tabelle und OUI erkennt Loewe Buddy, ob ein TV per Kabel-LAN oder WLAN angebunden ist, und weist bei WLAN-Verbindung auf mögliche WoWLAN-Einschränkungen im Standby hin.

---

## 4. Android-System-Schnittstellen

| Schnittstelle | Beschreibung |
| --- | --- |
| **JSON REST-API (Port `8095`)** | Vollständige Smart-Home-Bridge inkl. HTML-Konsole – siehe **[REST-API-Dokumentation](./REST-API-Dokumentation.md)** |
| **Android AppFunctions (Gemini) & Sprachbefehle** | 13 native System-AppFunctions (`androidx.appfunctions`) & natürlicher Deutsch-/Englisch-Parser inkl. exakter Lautstärke `±Wert`, Aufnahme/EPG-Timer & Pay-TV-PIN – siehe **[Sprachbefehle](./Sprachbefehle.md)** |
| **RS-232C Steuerung (`L27xx` / `SL1xx`–`SL4xx` & MediaCenter)** | Serielle Hausautomatisierungs-Referenz (RJ12-Pinout, Befehle, `dmenu` & Praxisbeispiele) – siehe **[RS-232 Schnittstellendefinition](./RS232-Schnittstelle.md)** |
| **Android Share & Open Target** | Eingehende YouTube-Links (`text/plain`, inkl. `?t=`) direkt an TV/OLED übergeben **sowie** `.zip`-Backups per *Teilen / Öffnen mit → Loewe Buddy* (`ACTION_SEND` / `ACTION_VIEW`) direkt aus OneDrive, Google Drive, Nextcloud oder Eigene Dateien wiederherstellen |
| **Homescreen-Widgets** | Natives Fernbedienungs- & EPG-Widget (*Kompakt / Standard / Erweitert*) mit 1:1-Live-Editor im Setup |
| **Backup-Archiv (`.zip` / `AES-256-GCM`)** | Portables Komplett-Backup über Android Storage Access Framework (SAF) für Cloud-Speicher & Lokal sowie Android Auto-Backup (Google One) – siehe **[Backup & Wiederherstellung](./Backup-und-Wiederherstellung.md)** |

---

## 5. Chassis-Kompatibilitätsmatrix

| Chassis-Familie | Typische Modelle / Sub-Chassis | SOAP `905` | Live-TV Stream | DR+ Archiv & Stream | TV-EPG DB | DLNA / UPnP | Wake-on-LAN | Hinweise |
| --- | --- | :---: | :---: | :---: | :---: | :---: | :---: | --- |
| **`SL5xx`** | `SL520` (Dual-Tuner DR+), `SL510` (USB-DR+) · *bild v, bild s* | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Voller Funktionsumfang (os5/os6) |
| **`SL4xx`** | `SL420` (Dual-Tuner DR+), `SL410/412/415` · *Reference, bild 5/7/9* | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Voller Funktionsumfang (os4/os5) |
| **`SL3xx`** | `SL320` (Dual-Tuner DR+), `SL302/310/312` · *Connect, Art, Reference* | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Voller Funktionsumfang (os3/os4) |
| **`SL2xx`** | `SL220`, `SL221` · *Individual Slim Frame, Reference ID, Connect ID* | ✅ | Teilw. | ✅ | Now/Next + Web | ✅ | ✅ | Klassische SOAP-API, sequentielle Abfragen |
| **`SL1xx`** | `SL150`, `SL151`, `SL155`, `SL190` | Teilw. | ❌ | Eingeschr. | Web-EPG | ✅ | Teilw. | Grundsteuerung & DLNA/MediaHome |
| **`MB180`** | *Connect 22/26 SL, Xelos* | ❌ | ❌ | ❌ | ❌ | ✅ (DMP) | ❌ | Kein SOAP Port 905; Nutzung über **DLNA / MediaHome-Tab** |
| **`SL7xx / SL8xx`** | Moderne VIDAA / os7 / os8 Geräte | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ | Keine klassische Port-905-SOAP-API; DLNA & WOL nutzbar |
| **Audio / Media** | *MediaVision 3D, SoundVision, MediaCenter, AirSpeaker, klang mr* | ❌ | ❌ | ❌ | ❌ | ✅ | Teilw. | Als DLNA-/Heimnetzgeräte integrierbar |

> Du hast ein weiteres Loewe-Modell oder Sub-Chassis getestet? Melde deine Ergebnisse gerne über unsere **[TV-Kompatibilitäts-Vorlage](https://github.com/keeper161283/LoeweBuddy/issues/new?template=tv_compatibility.yml)**!
