> 📚 **Wiki-Navigation:** [🏠 Startseite](./Home.md) · [🎙️ Sprachbefehle](./Sprachbefehle.md) · [🔌 REST-API](./REST-API-Dokumentation.md) · [🧩 Schnittstellen & Protokolle](./Schnittstellen-und-Protokolle.md) · [📟 RS-232](./RS232-Schnittstelle.md) · [🚀 Einrichtung](./Installation-und-Ersteinrichtung.md) · [☁️ Backup](./Backup-und-Wiederherstellung.md) · [❓ FAQ](./FAQ-und-Fehlerbehebung.md)

# 🔌 REST-API-Dokumentation (Hausautomatisierung)

Loewe Buddy bringt einen schlanken, vollständig lokalen **HTTP/1.1 JSON REST-API-Webserver** mit (Standardport **`8095`**). Damit lassen sich beliebig viele gekoppelte Loewe TVs direkt aus **Home Assistant, ioBroker, Node-RED, openHAB, FHEM, Loxone** oder per Skript (`cURL`) steuern und auslesen – inklusive einer **eingebauten interaktiven HTML-Dokumentation & Live-Testkonsole** direkt im Browser (`http://<Smartphone-IP>:8095/`).

---

## 1. Aktivierung & Einrichtung in der App

1. Öffne in Loewe Buddy **Setup → Komfort, Widget & Hausautomatisierung → Lokale JSON REST-API**.
2. Aktiviere den Schalter **REST-API-Server aktivieren** (läuft als stabiler Android-Foreground-Service mit `PARTIAL_WAKE_LOCK` + `WifiLock`).
3. Optional:
   - **Port anpassen** (Standard: `8095`, zulässig `1024–65535`).
   - **API-Token setzen** (empfohlen für gemeinsam genutzte Heimnetze).
4. **Eindeutige TV-API-ID (`apiId`) prüfen/anpassen:**  
   Unter **TV → Bearbeiten** besitzt jeder TV eine URL-sichere `apiId` (z. B. `wohnzimmer`, `schlafzimmer`, `reference85`). Sonderzeichen/Umlaute werden automatisch bereinigt (z. B. `Küche` → `kueche`) und Duplikate verhindert.
5. **Live-Konsole öffnen:** Tippe im Setup auf die angezeigte Basis-URL oder öffne im Browser `http://<Smartphone-IP>:8095/`.

---

## 2. Authentifizierung & CORS

Ist im Setup ein **API-Token** hinterlegt, verlangen alle Endpunkte (außer `/`, `/docs`, `/ui` und `/api/v1/health`) den Token über eine der beiden Methoden:

1. **HTTP-Header (empfohlen):**
   ```http
   Authorization: Bearer DEIN_TOKEN
   ```
2. **Query-Parameter (praktisch für einfache Webhooks / Loxone):**
   ```text
   ?token=DEIN_TOKEN
   ```

- Bei fehlendem oder falschem Token antwortet der Server mit **`HTTP 401 Unauthorized`** und `{"ok":false,"error":"Unauthorized: API token required"}`.
- **CORS:** `Access-Control-Allow-Origin: *` (`GET`, `POST`, `OPTIONS`) ist aktiv, sodass auch lokale Browser-Dashboards direkt abfragen können.

---

## 3. Vollständige Endpunkt-Referenz

> **Hinweis:** Alle Steuerungs-Endpunkte akzeptieren sowohl **`POST`** (empfohlen) als auch **`GET`** (für einfache Smart-Home-Trigger wie Loxone Virtual Output).

### System- & Übersichtsendpunkte

| Methode | Pfad | Auth nötig? | Beschreibung |
| --- | --- | :---: | --- |
| `GET` | `/` · `/docs` · `/ui` | Nein | Interaktive HTML-Dokumentation & Live-Testkonsole im Loewe-os4-Design |
| `GET` | `/api/v1/health` | Nein | Server-Gesundheitsstatus (`version`, `port`, `tvCount`) |
| `GET` | `/api/v1/docs` | Ja* | Maschinenlesbare JSON-Liste aller Endpunkte |
| `GET` | `/api/v1/rc-codes` | Ja* | Vollständige JSON-Referenz der wichtigsten Loewe RC-Tastencodes |
| `GET` | `/api/v1/tvs` | Ja* | Alle konfigurierten TV-Profile inkl. `apiId`, `name`, `ip`, `mac`, `chassis`, `paired` |

*\* Nur wenn im Setup ein API-Token gesetzt wurde.*

### TV-Steuerungs- & Statusendpunkte (`/api/v1/tvs/{apiId}/...`)

| Methode | Pfad | Parameter / Werte | Beschreibung |
| --- | --- | --- | --- |
| `GET` | `/api/v1/tvs/{apiId}/status` | – | Aktueller Live-Status (Power, Sender, Sendung, Lautstärke, Mute) |
| `GET` | `/api/v1/tvs/{apiId}/channels` | – | Gecachte Senderliste (bis 200 Sender inkl. `number`, `name`, `locator`) |
| `POST\|GET` | `/api/v1/tvs/{apiId}/channel/{query}` | Kanalnummer oder Name (auch `?q=` oder JSON `{"q":"..."}`) | Direkter Senderwechsel (z. B. `1`, `ZDF`, `Das%20Erste`) |
| `POST\|GET` | `/api/v1/tvs/{apiId}/action/{name}` | Siehe Aktions-Tabelle unten | Ausführen einer vordefinierten Schnellaktion |
| `POST\|GET` | `/api/v1/tvs/{apiId}/volume/{level}` | `0..99` (auch `?level=`, akzeptiert Loxone `<v>` wie `25.0`) | Direkte Lautstärke in Prozent setzen |
| `POST\|GET` | `/api/v1/tvs/{apiId}/volume-delta/{delta}` | `-50..+50` (z. B. `5`, `-5`, `<v.0>`) | Exakte relative Lautstärkeänderung |
| `POST\|GET` | `/api/v1/tvs/{apiId}/recording/{mode}` | `start` \| `stop` \| `current` | DR+-Sofortaufnahme starten, beenden oder aktuelle EPG-Sendung programmieren |
| `POST\|GET` | `/api/v1/tvs/{apiId}/record-epg` | `?program=...&channel=...` | Nächsten EPG-Treffer suchen & DR+-Timer programmieren |
| `POST\|GET` | `/api/v1/tvs/{apiId}/pin` | optional `?code=1234` | Hinterlegte Pay-TV-/Sky-Jugendschutz-PIN einmalig sicher bestätigen |
| `POST\|GET` | `/api/v1/tvs/{apiId}/sleep/{minutes}` | `15..120` oder `off`/`aus`/`0`/`cancel` | Echten TV-Sleep-Timer setzen oder abbrechen |
| `POST\|GET` | `/api/v1/tvs/{apiId}/key/{rcCode}` | Ganzzahl (z. B. `64`, `73`, `88`) | Beliebigen Loewe RC-Tastencode (`l2700`) injizieren |
| `POST\|GET` | `/api/v1/tvs/{apiId}/wol` | – | Wake-on-LAN Magic Packet an die hinterlegte MAC senden |
| `POST\|GET` | `/api/v1/tvs/{apiId}/osd?text=...` | `text` per Query oder JSON `{"text":"..."}` | Textnachricht direkt als TV-OSD-Einblendung anzeigen |
| `POST\|GET` | `/api/v1/tvs/{apiId}/zap?locator=...` | `channel://...` per Query oder JSON `{"locator":"..."}` | Direkt auf einen exakten Loewe-Media-Locator umschalten |
| `POST\|GET` | `/api/v1/tvs/{apiId}/voice?q=...` | Freitext (`DE`/`EN`) per Query, Pfad oder JSON `{"q":"..."}` | Natürlichen Sprachbefehl ausführen (z. B. *„Schalte auf ZDF“*) |

#### Unterstützte Werte für `/action/{name}`

| Action-Name | Funktion |
| --- | --- |
| `power_toggle` | Ein / Standby umschalten (`RC 12`) |
| `power_on` | Diskretes Einschalten (`RC 22`) |
| `power_off` | Diskretes Standby (`RC 25`) |
| `mute_toggle` | Stummschalten / Ton ein (`RC 13`) |
| `volume_up` / `volume_down` | Lautstärke + / − (`RC 21` / `RC 20`) |
| `screen_off` / `audio_only` | **Bild aus / Audio-Only** (positions- & mehrkanaltonsicheres Makro!) |
| `radio_mode` | Direkt in den Radiomodus (`RC 73`) |
| `tv_timer_menu` | TV-Timer- / Sleep-Menü öffnen |
| `tune_fav_1` / `tune_fav_2` | Favoriten-Slot 1 oder 2 aus den Widget-Einstellungen starten |

---

## 4. Beispiel-Antworten (JSON)

### `GET /api/v1/health`
```json
{
  "ok": true,
  "app": "Loewe Buddy",
  "version": "1.8.13",
  "port": 8095,
  "tvCount": 2,
  "htmlDocs": "/",
  "docs": "/api/v1/docs"
}
```

### `GET /api/v1/tvs`
```json
{
  "ok": true,
  "tvs": [
    {
      "apiId": "reference85",
      "id": "tv-1",
      "name": "Reference 85",
      "ip": "192.168.178.121",
      "mac": "00:09:82:XX:XX:XX",
      "chassis": "SL420",
      "paired": true
    }
  ]
}
```

---

## 5. Integrationsbeispiele

### cURL (Terminal / Shell-Skripte)
```bash
BASE="http://192.168.178.50:8095/api/v1/tvs/wohnzimmer"
AUTH="Authorization: Bearer DEIN_TOKEN"

# Live-Status abfragen
curl -s -H "$AUTH" "$BASE/status"

# Lautstärke auf 25 % setzen
curl -X POST -H "$AUTH" "$BASE/volume/25"

# Bild aus (Audio-Only)
curl -X POST -H "$AUTH" "$BASE/action/screen_off"

# Auf ZDF umschalten & Sleep-Timer auf 30 Min
curl -X POST -H "$AUTH" "$BASE/channel/ZDF"
curl -X POST -H "$AUTH" "$BASE/sleep/30"

# OSD-Hinweis auf dem TV einblenden
curl -X POST -H "$AUTH" "$BASE/osd?text=Waschmaschine%20fertig"
```

### Home Assistant (`configuration.yaml`)
```yaml
rest_command:
  loewe_screen_off:
    url: "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/action/screen_off"
    method: POST
    headers:
      Authorization: "Bearer DEIN_TOKEN"
  loewe_volume:
    url: "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/volume/{{ level }}"
    method: POST
    headers:
      Authorization: "Bearer DEIN_TOKEN"
  loewe_sleep_30:
    url: "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/sleep/30"
    method: POST
    headers:
      Authorization: "Bearer DEIN_TOKEN"
  loewe_osd:
    url: "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/osd?text={{ msg | urlencode }}"
    method: POST
    headers:
      Authorization: "Bearer DEIN_TOKEN"

rest:
  - resource: "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/status"
    scan_interval: 15
    headers:
      Authorization: "Bearer DEIN_TOKEN"
    sensor:
      - name: "Loewe TV Sender"
        value_template: "{{ value_json.channel | default('Standby') }}"
        json_attributes:
          - poweredOn
          - volume
          - muted
          - status
```

### ioBroker (JavaScript-Adapter)
```javascript
const base = "http://192.168.178.50:8095/api/v1/tvs/wohnzimmer";
const token = "DEIN_TOKEN";

// Türklingel als TV-OSD-Einblendung anzeigen
httpPost(
  `${base}/osd?text=${encodeURIComponent("Es klingelt an der Haustür!")}&token=${token}`,
  "",
  (err, res) => {
    if (!err) log("Loewe OSD Antwort: " + res.data);
  }
);
```

### Node-RED (HTTP-Request-Node)
- **Method:** `POST`
- **URL:** `http://192.168.178.50:8095/api/v1/tvs/wohnzimmer/voice?q={{payload}}`
- **Header:** `Authorization: Bearer DEIN_TOKEN`
- **Return:** *a parsed JSON object*
- Beispiel `msg.payload`: `"Schalte auf Das Erste"` oder `"Lautstärke 20"` oder `"Bild aus"`

### Loxone Miniserver (inkl. Google Home / Gemini Sprachsteuerung!)

Für **Loxone Config** stehen zwei fertige, direkt importierbare XML-Vorlagen bereit (*Peripherie → Virtuelle Ausgänge / Virtuelle Eingänge → Vorlage importieren*):

- 📥 **[VO_LoeweBuddy.xml](../templates/loxone/VO_LoeweBuddy.xml)** *(Virtueller Ausgang – alle TV-Befehle inkl. `<v.0>` Lautstärke, ±5, Bild aus, Aufnahme, Jugendschutz-PIN & Türklingel-OSD)*
- 📥 **[VI_LoeweBuddy.xml](../templates/loxone/VI_LoeweBuddy.xml)** *(Virtueller HTTP-Eingang – Live-Status alle 15 s über die Loxone-optimierten Zahlenfelder `"poweredOnNum":\v`, `"volume":\v`, `"mutedNum":\v`, `"recordingNum":\v`)*

#### Schritt-für-Schritt: *„Hey Google, …“* (Gemini) über Loxone einrichten
1. **Loewe Buddy REST-API aktivieren** (*Setup → Komfort → Lokale JSON REST-API*, feste IP im Router vergeben, z. B. `192.168.178.50:8095`).
2. **Vorlagen in Loxone Config importieren** (`VO_LoeweBuddy.xml` und `VI_LoeweBuddy.xml`) und darin IP-Adresse, TV-`apiId` (`wohnzimmer`) sowie ggf. `?token=DEIN_TOKEN` anpassen.
3. **Bausteine für Google Home / Gemini freigeben** (im Raum *Wohnzimmer*, Option *Visualisierung / Sprachsteuerung → Google Home* aktivieren):
   - **Lautstärke (`0–99 %`):** Einen **Dimmer** (oder analogen Schieberegler) namens **`Loewe Lautstärke`** anlegen und `AQ` (`0–99`) auf **`VO: Lautstärke setzen (0-99)`** (`/volume/<v.0>`) legen → *„Hey Google, stell Loewe Lautstärke auf 25 Prozent“*.
   - **Ein / Aus:** Einen **Schalter** **`Loewe Fernseher`** mit **`VO: TV Ein (WOL + Power On)`** (`Ein`: `/voice?q=Fernseher+einschalten`, `Aus`: `/action/power_off`) verbinden → *„Hey Google, schalte Loewe Fernseher ein / aus“*.
   - **Bild aus / Jugendschutz / Aufnahme:** Jeweils als Schalter/Taster mit **`VO: Bild aus`** (`/action/screen_off`), **`VO: Jugendschutz-PIN bestätigen`** (`/pin`) und **`VO: Aufnahme starten / stoppen`** (`/recording/start` & `/recording/stop`) verknüpfen.
4. **Bonus-Automationen:**
   - **Loxone Intercom / Türklingel:** Klingel-Eingang → `VO: OSD Türklingel-Hinweis` (`/osd?text=Es+klingelt+an+der+Haustuer`) + optional Mute.
   - **Abwesenheit / Zentral Aus:** Zentralbaustein → `VO: TV Aus (Standby)`.
5. **In den Miniserver speichern** und in Google Home *„Hey Google, synchronisiere meine Geräte“* sagen – ab sofort steuert Gemini deinen Loewe TV nativ auf Deutsch über Loxone!

**Manuelle Kurzkonfiguration (falls ohne Vorlage):**
- **Adresse:** `http://192.168.178.50:8095`
- **Befehl bei EIN:** `/api/v1/tvs/wohnzimmer/action/screen_off?token=DEIN_TOKEN`
- **HTTP-Methode:** `GET` (oder `POST`)

---

## 6. Loewe RC-Tastencode-Referenz (`/key/{rcCode}`)

| RC-Code | Taste | Funktion |
| :---: | --- | --- |
| `0`–`9` | `0`–`9` | Zifferntasten |
| `11` | `MENU` | Hauptmenü / Seitenmenü |
| `12` | `POWER` | Standby / Ein (Toggle) |
| `13` | `MUTE` | Stummschalten |
| `15` | `EPG` | Elektronische Programmzeitschrift |
| `16` / `17` | `RIGHT` / `LEFT` | Navigation Rechts / Links |
| `20` / `21` | `VOL−` / `VOL+` | Lautstärke − / + |
| `22` / `25` | `TV_ON` / `TV_OFF` | Diskret Ein / Standby |
| `23` / `24` | `CH−` / `CH+` | Programm − / + (bzw. Seitenblättern im Menü) |
| `26` / `27` | `GREEN` / `RED` | Grüne / Rote Farbtaste (HbbTV) |
| `32` / `33` | `UP` / `DOWN` | Navigation Hoch / Runter |
| `35` | `PIC` | Bild-Menü / Zoom (`★`) |
| `38` | `OK` | Auswahl bestätigen |
| `40` / `43` | `BLUE` / `YELLOW` | Blaue (`MARKER`) / Gelbe Farbtaste |
| `49` | `HOME` | Home / Media-Ansicht |
| `63` / `65` | `END` / `BACK` | OSD komplett schließen / Zurück |
| `64` | `SOUND` | Ton-Menü |
| `72` / `73` | `TV` / `RADIO` | TV-Modus / Radiomodus (Audio-Only) |
| `79` | `INFO` | Sendungs-Info |
| `88` | `PIP` | Bild-in-Bild (PIP) |
| `91` | `DR+ / TIMER` | Kurz: DR+ Archiv · Lang: Timer/Sleep |
| `119`–`122` | `HDMI 1`–`4` | Direkte HDMI-Eingangswahl |

---

## 7. Sicherheits- & Betriebshinweise

- **Nur im lokalen Heimnetz verwenden:** Öffne Port `8095` niemals direkt per Port-Forwarding ins Internet. Nutze für Fernzugriff ausschließlich ein VPN (z. B. WireGuard / FRITZ!Box VPN).
- **Statische IP / DHCP-Reservierung:** Vergib für das Smartphone/Tablet (z. B. ein Wand-Tablet) im Router eine feste lokale IP-Adresse, damit Home Assistant / ioBroker den Server dauerhaft unter derselben Adresse erreichen.
- **Android-Akkuoptimierung:** Deaktiviere für dauerhaften Smart-Home-Bridge-Betrieb die Android-Akkuoptimierung für Loewe Buddy, damit der REST-API-Foreground-Service nicht vom System eingeschläfert wird.
