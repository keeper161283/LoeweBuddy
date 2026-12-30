> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# 📟 Loewe RS-232 Schnittstellendefinition (`L27xx` / `SL1xx`–`SL4xx` & MediaCenter)

Diese Referenz fasst die offiziellen **Loewe Control Interface Specifications** (*Chassis SL3xx/SL4xx V4.1.1*, *L27xx V2.0.1* sowie *Loewe MediaCenter LMCX*) kompakt zusammen und ergänzt sie um **praxisnahe, direkt lauffähige Beispiele** für Terminal, Python, Node-RED, Home Assistant, KNX/Crestron/AMX und interaktive OSD-Menüs (`dmenu`).

> **Hinweis:** Loewe Buddy selbst steuert Fernseher rein über das Heimnetz (IP/SOAP Port `905` & UPnP/DLNA). Diese Wiki-Seite dient als technische Gemeinschaftsreferenz für Integratoren, die Loewe TVs zusätzlich oder alternativ über die **serielle RS-232C-Schnittstelle** in Hausautomatisierungen (KNX, Loxone, Crestron, Control4, AMX, Home Assistant via `ser2net`) einbinden.

---

## 1. Chassis-Generationen & Protokollversionen im Überblick

| Chassis / Gerät | RS-232 Protokollversion | Buchse am Gerät | Max. Baudrate | Besonderheiten |
| --- | --- | --- | --- | --- |
| **`SL3xx / SL4xx`** (ab FW `PV1.1.14`) | **`V4.1.1`** | **RJ12** (6-polig) | `57.600 bps` | Favoritenlisten per Namen (`"DVB-C"`), `epg`, `browser`, `status active busy`, Kurzform `ir 0 0 1` (ab `PV2.1.22`), `dmenu` mit `F1–F4` statt Farbtasten |
| **`SL2xx`** | `V4.0.x` | **RJ12** | `115.200 bps` | Neues Favoritenlisten-Konzept wie SL3xx/SL4xx |
| **`SL1xx`** | `V3.1.0` | **RJ12** | `115.200 bps` | Block-Programmliste, `epg`, `browser`, `time`-Offset in **Stunden** (SL3xx/SL4xx: **Minuten**) |
| **`L27xx`** (ab TV `V2.2`, I2CUART `V3.1`) | **`V2.0.1`** | D-Sub 9 / RJ12 | `115.200 bps` | `data favourite` (`-1..5`), `timer` auch auf `av1`/`av2`, `dmenu` mit Farbtasten (`red/green/yellow/blue`), max. Zeilenlänge `128 Byte` |
| **Loewe MediaCenter (`LMCX`)** | `v0.9` | **RS-232** + **TCP Port `1276`** | `9.600 bps` | Eigenes `LMCX`-Protokoll (Abschnitt [9](#9-loewe-mediacenter-lmcx-protokoll-rs-232--tcp-port-1276)) |

---

## 2. Hardware-Anschluss & RJ12-Pinbelegung (`SL1xx`–`SL4xx`)

Die serielle Schnittstelle ist als **6-polige RJ12-Buchse** am TV ausgeführt. Offizielles Loewe-Adapterkabel auf D-Sub 9: **Art.-Nr. `70499 001`**.

```text
   RJ12 Buchse am Loewe TV                 D-Sub 9 (PC / USB-Seriell / Steuerung)
  ┌─────────────────────────┐
  │ 1: IR-Link (36 kHz mod.)│
  │ 2: GND ─────────────────┼─────────────► Pin 5 (GND)
  │ 3: TxD (Daten VOM TV) ──┼─────────────► Pin 2 (RxD am PC)
  │ 4: NC (nicht belegt)    │
  │ 5: RxD (Daten ZUM TV) ◄─┼────────────── Pin 3 (TxD am PC)
  │ 6: IR from TV (5 V TTL) │   (erfordert 4,7 kΩ Pull-up im Gegengerät)
  └─────────────────────────┘
```

| RJ12 Pin (TV) | D-Sub 9 Pin (PC) | Signal | Beschreibung |
| :---: | :---: | --- | --- |
| `1` | – | `IR-Link` | Moduliertes RSIG-Signal (36 kHz) |
| **`2`** | **`5`** | **`GND`** | Signalmasse |
| **`3`** | **`2`** | **`TxD`** | RS-232 Daten **vom TV** zum Controller |
| `4` | – | `NC` | Nicht belegt |
| **`5`** | **`3`** | **`RxD`** | RS-232 Daten **zum TV** vom Controller |
| `6` | – | `IR from TV` | 5-V-Pegel (`VoL < 1,5 V`, `VoH > 3,5 V`, 4,7 kΩ Pull-up im Empfänger) |

### Serielle Port-Einstellungen
- **Werkseinstellung:** **`9600 Baud`, `8 Datenbits`, `keine Parität (N)`, `1 Stoppbit`, `kein Flow-Control (None)`** (`9600 8N1`).
- **Unterstützte Baudraten (`SL3xx/SL4xx`):** `2400`, `4800`, `9600`, `19200`, `28800`, `38400`, `57600` bps *(76800 & 115200 werden ab SL3xx nicht mehr unterstützt)*.
- **Service-Menü am TV öffnen:** Funktionstaste `M` (Nahbedienung am TV) gedrückt halten und gleichzeitig Taste **`7`** auf der Fernbedienung drücken → Menüpunkt **`RS232 → port settings`** (dort lässt sich auch **`AMX = on`** aktivieren).

---

## 3. Protokoll-Grundregeln (Data Link & Application Layer)

- **Reines ASCII (8-Bit, UTF-8 für Sendernamen/Texte):** Keine Binärdaten, **Groß-/Kleinschreibung beachten** (Befehle kleingeschrieben).
- **Zeilenabschluss:**
  - **Zum TV:** `CR` (`0x0D`, `\r`) oder `LF` (`0x0A`, `\n`). Ein `LF` direkt nach `CR` wird ignoriert.
  - **Vom TV:** Jede Antwort endet mit `CR/LF` und dem Prompt-Zeichen **`>`** (`RCI_PROMPT_CHAR`).
  - **Maximale Zeilenlänge:** `256 Byte` (`SL3xx/SL4xx`), `128 Byte` (`L27xx`).
- **Kein Echo:** Weder der TV noch die Steuerung dürfen empfangene Zeichen zurückspiegeln.
- **Werte abfragen:** Ein Fragezeichen `?` anstelle eines Werts fragt den aktuellen Wert ab (z. B. `data volume ?`).
- **Fehlerantwort:** Ungültige Befehle oder Parameter quittiert der TV mit **`?`** gefolgt von `CR/LF` und `>`.
- **Strings mit Leerzeichen:** In doppelte ASCII-Anführungszeichen `"..."` setzen. Unterstützte Escape-Sequenzen: `\n`, `\r`, `\t`, `\\`, `\"`.
- **Standby-Verhalten (3 Befehlsklassen):**
  - `standby`: Wird direkt vom Standby-Prozessor ohne Verzögerung beantwortet (`status`, `ident`, `version`, `help`, `ir`, `config`).
  - `wakeup`: Weckt den Hauptprozessor kurz ohne Bild/Ton (einige Sekunden Bootzeit; legt sich nach 5 s Inaktivität wieder schlafen: `power`, `proglist`, `timer`, `notify`).
  - `none`: Nur im eingeschalteten Zustand verfügbar (`data`, `prog`, `epg`, `msg`, `dmenu`, `browser`, `time`, `range`).

---

## 4. Befehlsreferenz (`SL3xx / SL4xx` V4.1.1)

### 4.1 Übersicht aller Befehle

| Befehl | Syntax | Standby-Typ | Zweck |
| --- | --- | :---: | --- |
| `ident` | `ident` | `standby` | Chassis-Typ & TV-Softwareversion auslesen (z. B. `ident SL320 V4.1.0`) |
| `version` | `version` | `standby` | RS-232-Protokollversion auslesen (z. B. `version 4.1.1`) |
| `help` | `help` | `standby` | Listet alle im aktuellen Zustand verfügbaren Befehle auf |
| `status` | `status` | `standby` | Liest Betriebsmodus, Submodus, PIP & DR+-Aufnahme aus |
| `power` | `power [off\|tv\|audio\|radio\|init] {progNr}` | `wakeup` | TV ein-/ausschalten, optional direkt auf Kanal oder HDMI-Eingang (`power tv -6`) |
| `data` | `data [param] [?\|+\|-\|wert] ...` | `none` | Lautstärke, Mute, Kopfhörer, Ton- & Bildeinstellungen lesen/setzen |
| `range` | `range [param]` | `none` | Zulässigen Wertebereich eines `data`-Parameters abfragen |
| `prog` | `prog {nr} {"Listenname"}` | `none` | Aktuellen Kanal abfragen oder auf Kanal / AV-Eingang umschalten |
| `proglist` | `proglist [tvlist\|radiolist\|tv\|radio\|av\|paging\|page]` | `wakeup` | Favoritenlisten & Senderlisten komplett oder seitenweise auslesen |
| `ir` | `ir [sys] [sub] [code] {status}` | `standby` | IR-Fernbedienungstasten emulieren oder IR-Empfänger sperren |
| `notify` | `notify [0\|1] {ids...}` / `notify format ...` | `wakeup` | Push-Benachrichtigungen für Status, Kanal, Lautstärke, EPG, IR aktivieren |
| `epg` | `epg s [nr]` | `none` | Aktuelle Sendung („Now“) eines Senders abfragen (+ Push via `notify 1 epg`) |
| `timer` | `timer add hdr [nr] [dauer\|datum start stop] {"Liste"}` | `wakeup` | DR+-Aufnahmetimer (sofort oder zeitgesteuert) programmieren |
| `msg` | `msg "Text"` / `msg` | `none` | Einfache OSD-Meldung am TV einblenden / ohne Parameter schließen |
| `dmenu` | `dmenu [define\|content\|status\|entry\|undefine] ...` | `none` | Interaktive OSD-Menüs, Türkamera-PIP-Meldungen & Smart-Home-Listen |
| `browser` | `browser 0 <URL>` | `none` | TV-Webbrowser mit einer URL öffnen |
| `time` | `time ?` / `time yyyy-mm-dd hh:mm:ss {ltoMin}` | `none` | Systemzeit & Zeitzonen-Offset (SL3xx/SL4xx in **Minuten**, z. B. `60`) |
| `config` | `config [ir\|localkeys] [0\|1\|?]` | `standby` | IR-Empfänger / Nahbedienung dauerhaft (EEPROM) sperren/freigeben |

---

### 4.2 `status` – Betriebs- & Übergangszustände (wichtig für `busy`!)

Antwortformat: `status <powerMode> <subMode> <pipMode> <recordMode>`

| Position | Werte | Bedeutung |
| :---: | --- | --- |
| 1 (`powerMode`) | `standby` · `active` · `audio` · `radio` · `tv` | Tief-Standby · Aktiver Standby (Aufnahme/EPG/Schnellstart) · Radio ohne Bild · Radio mit Bild · TV-Betrieb |
| 2 (`subMode`) | Bei `standby`: `off`, `wakeup`, `on` <br> Bei `active`: `off`, `epg`, **`busy`** <br> Bei `tv`: `off`, `ttx`, `photo`, `music`, `video` | **`busy`** (ab `V4.1.0`): TV befindet sich im Abschalt-/Übergangszustand. **Während `busy` darf kein `power tv` gesendet werden!** Erst einschalten, wenn `subMode != busy`. |
| 3 (`pipMode`) | `pipoff` · `pipon` | Bild-in-Bild aus / aktiv |
| 4 (`recordMode`) | `recoff` · `rechdr` | Keine Aufnahme / DR+-Aufnahme aktiv |

**Typische Status-Antworten:**
```text
status tv off pipoff recoff         # TV läuft normal, kein PIP, keine Aufnahme
status active off pipoff rechdr     # TV im Standby, aber DR+-Aufnahme läuft!
status active busy pipoff recoff    # TV fährt gerade herunter -> kurz warten vor power tv!
status standby off pipoff recoff    # TV im Tief-Standby
```

---

### 4.3 `data` – Lautstärke, Kopfhörer, Ton & Bild

Syntax: `data <name> <?|+|-|wert>` (mehrere Parameter in einer Zeile kombinierbar, z. B. `data volume ? mute ?`)

| Parameter | Bereich | Hinweise |
| --- | --- | --- |
| `volume` | `0..99` | Berücksichtigt das am TV gesetzte `maxvolume`; unterstützt `+` und `-` |
| `maxvolume` | `10..99` | Maximallautstärke (z. B. für Hotel-/Kinderzimmerbetrieb) |
| `hpvolume` | `0..99` | Kopfhörer-Lautstärke (ab `SL3xx V2.2.18` / `SL4xx V3.1.2`) |
| `mute` | `0` / `1` | `0` = Ton an, `1` = Stumm (`+`/`-` nicht unterstützt) |
| `bass0` / `bass1` | `-12..+12` | Bass für Musik (`bass0`) bzw. Film (`bass1`) |
| `treble0` / `treble1` | `-12..+12` | Höhen für Musik (`treble0`) bzw. Film (`treble1`) |
| `brightness` / `contrast` / `color` | `0..20` | Bildparameter des aktuellen Bildmodus |
| `sharpness` | `1..5` | Bildschärfe |
| `3Dmode` | `off` / `auto` / `sbs` / `tb` | 3D-Modus (Aus / Auto / Side-by-Side / Top-Bottom) |

---

### 4.4 `prog` & AV-Eingangsnummern

- **TV-Kanal in aktueller Liste:** `prog 1`
- **TV-Kanal aus bestimmter Favoritenliste (ab SL2xx/SL3xx Pflicht beim Wechsel aus AV/HDMI!):** `prog 1 "DVB-S"` oder `prog 2 "Meine Favoriten"`
- **Direkt auf AV/HDMI einschalten (ab `V4.0.1` / `PV2.0.17`):** `power tv -6` (startet TV direkt auf HDMI 1!)

| Nummer | Eingang / Modus | Schreibbar (`prog`)? | SL3xx / SL4xx |
| :---: | --- | :---: | :---: |
| `-1` | **AV1** | ✅ | ✅ |
| `-4` | **AVS** (Front/Side) | ✅ | ✅ |
| `-5` | **VGA / PC-In** | ✅ | ✅ |
| **`-6`** | **HDMI 1** | ✅ | ✅ |
| **`-7`** | **HDMI 2** | ✅ | ✅ |
| `-10` | **Audio-In 1** | ✅ | ✅ |
| **`-13`** | **HDMI 3** | ✅ | ✅ |
| **`-14`** | **HDMI 4** | ✅ | ✅ |
| `-20`..`-25` | `HDR` (`-20`), `Photo` (`-21`), `Music` (`-22`), `Video` (`-23`), `Media` (`-24`), `Browser` (`-25`) | ❌ *(nur lesbar)* | ✅ |

> ⚠️ **Häufiger Stolperstein bei `SL3xx/SL4xx`:** Ist ein HDMI-Eingang aktiv, ist intern die `"<AVlist>"` aktiv. Ein simples `prog 2` schaltet dann auf den 2. AV-Eingang statt auf ZDF! Beim Wechsel von HDMI zurück auf Live-TV daher **immer den Namen der Favoritenliste mitgeben**, z. B. `prog 2 "DVB-S"`.

---

### 4.5 `ir` – Fernbedienungstasten emulieren (RC5-Tabelle)

Syntax: `ir <system> <subsystem> <command> {<status>}`

- **Empfohlene vollständige Tastenfolge (funktioniert auf allen Chassis & auch im Standby):**
  1. Taste drücken (`status = 3` = `first + auto-repeat`): `ir 0 0 1 3`
  2. Taste loslassen (`status = 8` = `released`): `ir 0 0 1 8`
- **Kurzform für kurzen Tastendruck (ab `SL3xx PV2.1.22`, nur wenn TV an ist):** `ir 0 0 1`
- **Langer Tastendruck (> 600 ms, z. B. erweiterte Senderliste oder Lesezeichen):**
  `ir 0 0 38 3` → nach 550 ms `ir 0 0 38 2` → nach 660 ms `ir 0 0 38 6` → beim Loslassen `ir 0 0 38 8`
- **IR-Empfänger temporär sperren (bis Netzschalter Aus/Ein):** `ir 0 0 0 16` (freigeben: `ir 0 0 0 0`).

| Subsystem | Code | Funktion | Subsystem | Code | Funktion |
| :---: | :---: | --- | :---: | :---: | --- |
| `0` | `0..9` | Zifferntasten `0`–`9` | `0` | `63` | **BACK / END** |
| `0` | `11` | **MENU** | `0` | `64` | **WEB / Quellen** |
| `0` | `12` | Power Toggle | `0` | `78` | **EPG** |
| `0` | `13` | **Mute** | `0` | `79` | **INFO** |
| `0` | `16` / `17` | Cursor Rechts / Links | `0` | `88` | **PIP** |
| `0` | `20` / `21` | **Volume − / +** | `0` | `90` | **Favoriten (★)** |
| `0` | `22` / `25` | **TV Ein** *(diskret)* / **TV Aus** *(diskret)* | `0` | `91` | **DR+ Archiv** |
| `0` | `23` / `24` | **Programm − / +** | `0` | `114` / `117` / `118` | AV1 / AVS / PC-IN |
| `0` | `26` / `27` | Grün / Rot | `0` | `119` / `121` / `122` / `123` | **HDMI 1 / 2 / 3 / 4** |
| `0` | `32` / `33` | Cursor Hoch / Runter | **`6`** | `41` / `50` / `52` | **HDR:** Pause / Rücklauf / Vorlauf |
| `0` | `38` | **OK** | **`6`** | `53` / `54` / `55` | **HDR:** Play / Stop / **Record** |
| `0` | `40` / `43` | Blau / Gelb | **`27`** | `16` / `17` / `32` / `33` | Nahbedienung am TV: `+` / `−` / `M` / `R` |
| `0` | `49` | **HOME** | `0` | `53` / `60` | Radio Ein/Aus · Teletext |

---

## 5. Praxisbeispiel 1: Interaktive Terminal-Sitzung (PuTTY / `picocom`)

Verbindung unter Linux/macOS (z. B. USB-RS232-Adapter an `/dev/ttyUSB0`):
```bash
picocom -b 9600 -d 8 -p n -s 1 --omap crcrlf /dev/ttyUSB0
```

Typischer Dialog (`→` gesendet, `←` Antwort vom TV):
```text
→ ident
← ident SL420 V5.4.6.0
← >

→ status
← status tv off pipoff recoff
← >

→ data volume ? mute ?
← data volume 22 mute 0
← >

→ data volume 28
← >

→ proglist tvlist
← proglist tvlist 2 "DVB-S" "Favoriten"
← >

→ prog 2 "DVB-S"
← >
← prog 2
← >

→ epg s 2
← >
← epg s 2 20:15 21:45 "heute journal" "Nachrichten aus Deutschland und der Welt"
← >

→ timer add hdr 1 2026-12-31 20:15 21:45 "DVB-S"
← >

→ msg "Waschmaschine ist fertig!\nBitte Wäsche aufhängen."
← >

→ msg
← >
```

---

## 6. Praxisbeispiel 2: Python-Skript (`pyserial`) inkl. `busy`-Schutz & Live-Events

```python
import time
import serial

class LoeweRS232:
    def __init__(self, port: str = "/dev/ttyUSB0", baudrate: int = 9600, timeout: float = 2.0):
        self.ser = serial.Serial(
            port=port,
            baudrate=baudrate,
            bytesize=serial.EIGHTBITS,
            parity=serial.PARITY_NONE,
            stopbits=serial.STOPBITS_ONE,
            timeout=timeout,
            xonxoff=False,
            rtscts=False,
        )

    def send(self, command: str) -> list[str]:
        """Sendet eine ASCII-Befehlszeile und liest alle Antwortzeilen bis zum Prompt '>'."""
        self.ser.reset_input_buffer()
        self.ser.write((command.strip() + "\r").encode("utf-8"))
        self.ser.flush()

        lines: list[str] = []
        deadline = time.monotonic() + 3.0
        buf = b""
        while time.monotonic() < deadline:
            chunk = self.ser.read(1)
            if not chunk:
                continue
            buf += chunk
            if buf.endswith(b">"):
                text = buf[:-1].decode("utf-8", errors="replace").strip()
                if text:
                    lines.extend(line.strip() for line in text.splitlines() if line.strip())
                break
        return lines

    def power_on_safely(self, input_or_prog: int | None = None) -> None:
        """Wartet falls nötig, bis der Sub-Status 'busy' beendet ist, und schaltet dann ein."""
        for _ in range(15):
            st = " ".join(self.send("status"))
            if " busy " not in f" {st} ":
                break
            time.sleep(0.5)
        cmd = f"power tv {input_or_prog}" if input_or_prog is not None else "power tv"
        self.send(cmd)

    def close(self) -> None:
        self.ser.close()


if __name__ == "__main__":
    tv = LoeweRS232(port="COM5")  # Windows: COM5 · Linux: /dev/ttyUSB0
    print("Gerät:", tv.send("ident"))
    print("Status:", tv.send("status"))

    # TV sicher direkt auf HDMI 1 (-6) einschalten und Lautstärke auf 25 setzen
    tv.power_on_safely(input_or_prog=-6)
    time.sleep(2.0)
    tv.send("data volume 25")

    # Vollständigen IR-Tastendruck (INFO = Code 79) senden
    tv.send("ir 0 0 79 3")
    time.sleep(0.08)
    tv.send("ir 0 0 79 8")

    # Echtzeit-Benachrichtigungen mit eindeutigem Präfix '!' aktivieren
    tv.send('notify format 2 "!"')
    tv.send("notify 1 status prog data epg")
    tv.close()
```

---

## 7. Praxisbeispiel 3: Interaktive OSD-Menüs (`dmenu`) – Türklingel mit PIP & Smart-Home-Steuerung

> 💡 **Praxistipp:** In der offiziellen PDF-Dokumentation sind versehentlich typografische Anführungszeichen (`“...”`) abgedruckt – über RS-232 müssen **immer gerade ASCII-Anführungszeichen (`"..."`)** verwendet werden! Außerdem nutzen `SL3xx/SL4xx` die Tasten **`F1`–`F4`** (statt `red/green/yellow/blue` bei `L27xx`).

### 7.1 Besucher-Meldung mit Türkamera im PIP + Türöffner per `OK`-Taste
*(Beispiel: Türkamera liegt an HDMI 1 = `-6`; bei SCART AV1 wäre `pipProg -1`)*

```text
# 1. Dialog als "message" mit Info-Header, OK-Taste und PIP definieren
dmenu define type message info 1 key ok 1 pip 1

# 2. Text, OK-Beschriftung und PIP-Quelle setzen
dmenu content info "Haustuer" "Es hat geklingelt! Mit OK die Tuer oeffnen."
dmenu content keyinfo ok "Tuer oeffnen" pipProg -6

# 3. Dialog am TV anzeigen
dmenu status open
```

Drückt der Nutzer auf der Loewe Assist **`OK`**, sendet der TV sofort folgende Notification über RS-232:
```text
dmenu event onKey ok
```
Nach dem Auslösen des Türöffners den Dialog sauber schließen und Speicher freigeben:
```text
dmenu status close
dmenu undefine
```

### 7.2 Interaktive Smart-Home-Statusliste im TV-Menü (*System-Einstellungen → Extras → Home Automation*)

**Schritt 1 – Menüeintrag nach jedem TV-Start registrieren** *(Entry Points gehen im Standby verloren → bei `status tv ...` neu setzen!)*:
```text
dmenu entry 0 1 "Smart Home" "Licht, Rolllaeden und Klima steuern"
```

**Schritt 2 – Wenn der Nutzer den Eintrag öffnet, sendet der TV:**
```text
dmenu event onEntry 0
```

**Schritt 3 – 2-spaltige Liste mit 4 Einträgen + OK- und F1-Taste öffnen:**
```text
dmenu d type list subtitle 1 info 1 rows 5 cols 2 items 4 selected 0
dmenu d key ok 1 key F1 1
dmenu c title "Smart Home" subtitle "Wohnzimmer"
dmenu c info "Status" "Zeile waehlen und OK zum Umschalten druecken."
dmenu c keyinfo ok "Umschalten" keyinfo F1 "Alle aus"
dmenu c i 0 "Deckenlicht" "EIN" i 1 "Stehlampe" "AUS"
dmenu c i 2 "Rollladen" "Offen" i 3 "Temperatur" "21.4 C"
dmenu s open
```

**Rückmeldungen vom TV bei Bedienung mit der Fernbedienung:**
```text
dmenu event onOpen       # Menue sichtbar
dmenu event onSelect 1   # Cursor auf Zeile 1 ("Stehlampe") bewegt
dmenu event onKey ok     # OK gedrueckt -> Steuerung schaltet Stehlampe um
# Wert live im offenen Menue aktualisieren:
dmenu c i 1 "Stehlampe" "EIN"
dmenu s update
```

---

## 8. Praxisbeispiel 4: Home Assistant / Node-RED über `ser2net` (RS-232 over IP)

Wenn der Loewe TV weit vom Smart-Home-Server entfernt steht, genügt ein kleiner Raspberry Pi / ESP32 mit USB-RS232-Adapter und **`ser2net`** (`/etc/ser2net.yaml`):

```yaml
connection: &loewe-tv
  accepter: tcp,4001
  connector: serialdev,/dev/ttyUSB0,9600n81,local
  options:
    kickolduser: true
```

Danach lässt sich der TV von jedem Gerät im LAN per TCP-Socket testen:
```bash
printf 'status\r' | nc -w 2 192.168.178.60 4001
printf 'data volume 25\r' | nc -w 2 192.168.178.60 4001
printf 'power tv -6\r' | nc -w 2 192.168.178.60 4001
```

---

## 9. Loewe MediaCenter (`LMCX`-Protokoll · RS-232 & TCP Port `1276`)

Für klassische **Loewe MediaCenter** (Individual / Reference Mediacenter) existiert ein eigenes ASCII-Protokoll (`LMCX`), das identisch über **RS-232 (`9600 8N1`)** und **LAN/WLAN (TCP Port `1276`)** funktioniert:

### Rahmenaufbau
```text
LMCX <Gruppe:2> <Sub:2> <Anzahl:3> [<Länge:4><Daten> ...] <CR>
```
- **Befehlsgruppen:** `01` = Quittung (`LMCX0101yyzz` = OK), `02` = Unsolicited Push-Events, `10` = Fernbedienungstasten, `30` = Set-Befehle, `50` = Get-Befehle.

### Wichtigste Praxisbefehle (Telnet / RS-232)

| Aktion | Befehl (mit `\r` abschließen) | Typische Antwort |
| --- | --- | --- |
| **Verbindungstest (Telnet)** | `telnet 192.168.178.80 1276` | – |
| **Einschalten / Ausschalten** | `LMCX3001001000201` / `LMCX3001001000200` | `LMCX01013001` |
| **Lautstärke auf 35 setzen** | `LMCX3002001000235` | `LMCX01013002` |
| **Stumm ein / aus** | `LMCX3003001000201` / `LMCX3003001000200` | `LMCX01013003` |
| **Quelle wählen** *(01=CD, 02=DVD, 03=Music, 04=FM, 05=Internetradio, 06=DVB-Radio, 07=HDMI, 08=Line-In, 09=Digital-In)* | `LMCX3004001000205` *(Internetradio)* | `LMCX01013004` |
| **Power-Status abfragen** | `LMCX5001` | `LMCX5001001000201` *(00=Off, 01=On, 02=Active Standby)* |
| **Lautstärke abfragen** | `LMCX5002` | `LMCX5002001000235` |
| **Aktuelle Wiedergabe (Metadaten)** | `LMCX5013` | `LMCX5013...` *(Medientyp, Status, Interpret, Album, Titel, Cover-URL)* |
| **Fernbedienungstasten** | `LMCX1031` (Play) · `LMCX1032` (Stop) · `LMCX1033` (Pause) · `LMCX1043` (Vol+) · `LMCX1044` (Vol−) · `LMCX1045` (Mute) | `LMCX01011031` |
