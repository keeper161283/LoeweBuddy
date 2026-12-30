# Known Issues & Offene Punkte – Loewe Buddy

Stand: **v1.5.2** (`de.community.tvbuddy`, Dezember 2026)

Dieses Dokument listet bekannte Einschränkungen, ungetestete Hardware-Plattformen, Firmware-Grenzen der Fernseher sowie geplante Verbesserungen für kommende Versionen transparent auf.

---

## 1. Bekannte Fehler & offene Baustellen (für spätere Releases geplant)

### DLNA-Wiedergabe auf MB180-Geräten
- **Status:** Offen (für späteres Release eingeplant)
- **Beschreibung:** Das Streamen lokaler Medien vom Smartphone-DLNA-Server (DMS) auf **MB180-Fernseher** (z. B. Loewe Connect 22) funktioniert derzeit noch nicht zuverlässig. MB180-Geräte arbeiten als reine DMP-Clients ohne DMR-Steuerung und stellen sehr strikte Anforderungen an den UPnP-MediaHome-Handshake.

### Löschen von DR+-Aufnahmen
- **Status:** Offen
- **Beschreibung:** Das direkte Löschen von DR+-Archivaufnahmen über Loewe Buddy funktioniert noch nicht zuverlässig. Weder die offizielle Loewe SOAP Remote API (v1.0.47) noch der UPnP-ContentDirectory-Dienst bieten eine direkte Lösch-Operation für DR+-Aufnahmen; die bisherige OSD-Tastenfolge am TV reagiert je nach Menü-Kontext unterschiedlich.

### Wake-on-LAN & TV-Steuerung über VPN
- **Status:** Spätere Evaluierung
- **Beschreibung:** Klassisches Layer-2-Wake-on-LAN wird aktuell bewusst nur angeboten, wenn das Zielgerät im selben lokalen WLAN-IPv4-Subnetz wie das Smartphone liegt (Mobilfunk- und VPN-Tunnel-Interfaces werden ausgefiltert). In einer späteren Version wird geprüft, inwieweit TV-Steuerung bzw. Router-/VPN-basiertes Aufwecken über VPN (z. B. WireGuard / FRITZ!Box) abgebildet werden kann.

---

## 2. Fehlende bzw. noch ungetestete Plattform- & Geräteunterstützung

### VIDAA OS & Tizen (neuere Loewe Generationen)
- **Status:** Noch nicht unterstützt
- **Beschreibung:** Neuere Loewe-Fernseher auf Basis von **VIDAA OS** (z. B. SL7xx / SL8xx – bild c, bild i, inspire, we. SEE) sowie **Tizen** (z. B. Loewe stellar) nutzen völlig andere Steuerungsprotokolle und werden aktuell noch nicht unterstützt.

### Chassis SL5xx
- **Status:** Ungetestet / eingeschränkt
- **Beschreibung:** Modellprofile und Artikelnummern für SL5xx-Geräte (z. B. bild v) sind hinterlegt, konnten jedoch mangels Testgerät noch nicht gegen reale Hardware verifiziert werden. Spezifische SL5xx-Schnittstellendokumentationen liegen derzeit nicht vor, sodass einzelne SOAP-Funktionen abweichen können.

### Klassische Loewe Audio-/Medien-Geräte
- **Status:** Teilweise ungetestet
- **Beschreibung:** Erkennungs- und DLNA-/Multiroom-Profile für **MediaVision 3D**, **SoundVision**, **MediaCenter** und **AirSpeaker** sind integriert, aber noch nicht auf allen Hardware- und Softwareständen im Detail getestet.

---

## 3. Technische Grenzen durch TV-Firmware (nicht durch die App lösbar)

### Amazon Prime Video / Amazon Video App (SL3xx / SL4xx)
- **Ursache:** Fehlende Firmware-/API-Unterstützung am Fernseher.
- **Details:** Die offizielle Loewe SOAP-Operation `ZapToApplication` unterstützt laut Spezifikation (v1.0.47, S. 44) ausschließlich den TV-Browser (`browser`). Der DIAL-Dienst (Port `3333`) stellt ausschließlich `YouTube` bereit. Ein Aufruf über den integrierten TV-Browser scheitert an der veralteten Browser-Engine der SL3xx/SL4xx-Geräte (u. a. nicht bestätigbare Cookie-Banner). Die Amazon-Steuerung wird daher bewusst nicht angeboten.

### PIP (Bild-in-Bild) während DLNA-Wiedergabe (SL3xx / SL4xx)
- **Ursache:** Bekannter Firmware-Bug auf SL420.
- **Details:** Läuft am TV eine DLNA-Wiedergabe, lässt sich ein geöffnetes PIP-Fenster am Gerät nicht mehr deaktivieren, bis die DLNA-Wiedergabe beendet wird (über die IR-Fernbedienung ist PIP während DLNA ebenfalls gesperrt). Loewe Buddy blockiert daher PIP während laufender DLNA-Wiedergabe präventiv; bei DR+-Wiedergaben funktioniert PIP normal.

### Löschen geplanter Timer nur über TV-OSD-Sequenz
- **Ursache:** Die Loewe SOAP Remote API v1.0.47 bietet keine direkte `DeleteTimer`-Aktion.
- **Details:** Das Löschen geplanter Timer erfolgt automatisiert über Fernbedienungsimpulse im TV-OSD (`DR+ lang → STOP → OK → BACK`). Gleichzeitige Eingaben über die physische Fernbedienung oder eine zweite App können diesen Ablauf stören.

---

## Feedback & Fehlerberichte
Fehler, Log-Berichte (über *Setup → Diagnose → Report per E-Mail*) oder Testergebnisse zu weiteren Loewe-Chassis (insbesondere **SL5xx**, **SL1xx/SL2xx** oder **MB180**) bitte gerne an:
**`keeper161283@gmail.com`**
