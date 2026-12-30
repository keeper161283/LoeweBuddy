package de.loewe.remote.data.network

import de.loewe.remote.BuildConfig
import de.loewe.remote.data.persistence.LoeweTvProfile

/**
 * Erzeugt die lokal ausgelieferte, komplett offline-fähige, bebilderte HTML-Dokumentations-
 * und Live-Testseite (`GET /`, `GET /docs`, `GET /ui`) im Loewe-os4-Design.
 * Enthält inline SVG-Architektur- & Fernbedienungs-Grafiken, interaktive Test-Buttons
 * sowie fertige cURL-, Home-Assistant-, ioBroker- und Node-RED-Beispiele.
 */
object LoeweRestApiHtmlDocs {

    data class RcCodeDoc(val code: Int, val name: String, val desc: String)

    val COMMON_RC_CODES: List<RcCodeDoc> = listOf(
        RcCodeDoc(12, "POWER", "Standby / Einschalten (Toggle)"),
        RcCodeDoc(22, "TV_ON", "Diskretes Einschalten"),
        RcCodeDoc(25, "TV_OFF", "Diskretes Standby"),
        RcCodeDoc(13, "MUTE", "Ton stummschalten / aktivieren"),
        RcCodeDoc(21, "VOL+", "Lautstärke erhöhen"),
        RcCodeDoc(20, "VOL-", "Lautstärke verringern"),
        RcCodeDoc(24, "CH+", "Nächster Sender (P+)"),
        RcCodeDoc(23, "CH-", "Vorheriger Sender (P-)"),
        RcCodeDoc(64, "SOUND", "Ton-Menü (u. a. Bild aus)"),
        RcCodeDoc(35, "PIC", "Bild-Menü"),
        RcCodeDoc(32, "UP", "Navigation Hoch"),
        RcCodeDoc(33, "DOWN", "Navigation Runter"),
        RcCodeDoc(17, "LEFT", "Navigation Links"),
        RcCodeDoc(16, "RIGHT", "Navigation Rechts"),
        RcCodeDoc(38, "OK", "Auswahl bestätigen"),
        RcCodeDoc(65, "BACK", "Zurück / Ebene schließen"),
        RcCodeDoc(63, "END", "Menü / OSD komplett schließen"),
        RcCodeDoc(11, "MENU", "Hauptmenü öffnen"),
        RcCodeDoc(49, "HOME", "Home / Media-Ansicht"),
        RcCodeDoc(72, "TV", "TV-Modus aktivieren"),
        RcCodeDoc(73, "RADIO", "Radiomodus (Audio-Only)"),
        RcCodeDoc(79, "INFO", "Sendungs-Info / Adresszeile"),
        RcCodeDoc(15, "EPG", "Elektronische Programmzeitschrift"),
        RcCodeDoc(88, "PIP", "Bild-in-Bild (PIP) umschalten"),
        RcCodeDoc(91, "TIMER / DR+", "Kurz: DR+ Archiv · Lang: Timer/Sleep"),
        RcCodeDoc(27, "RED", "Rote Farbtaste / HbbTV"),
        RcCodeDoc(26, "GREEN", "Grüne Farbtaste"),
        RcCodeDoc(43, "YELLOW", "Gelbe Farbtaste"),
        RcCodeDoc(40, "BLUE", "Blaue Farbtaste"),
        RcCodeDoc(119, "HDMI 1", "Direktwahl HDMI 1"),
        RcCodeDoc(120, "HDMI 2", "Direktwahl HDMI 2"),
        RcCodeDoc(121, "HDMI 3", "Direktwahl HDMI 3"),
        RcCodeDoc(122, "HDMI 4", "Direktwahl HDMI 4"),
    )

    fun buildHtml(
        baseUrl: String,
        profiles: List<LoeweTvProfile>,
        requiresToken: Boolean,
    ): String {
        val primaryId = profiles.firstOrNull()?.effectiveApiId?.ifBlank { "wohnzimmer" } ?: "wohnzimmer"
        val cleanBase = baseUrl.trimEnd('/')
        val tokenHint = if (requiresToken) " -H \"Authorization: Bearer DEIN_TOKEN\"" else ""

        val tvCardsHtml = if (profiles.isEmpty()) {
            """<div class="card"><div class="muted">Noch kein Loewe TV in Loewe Buddy gekoppelt. Öffne Setup → TV-Verbindung.</div></div>"""
        } else {
            profiles.joinToString("\n") { tv ->
                val pairedBadge = if (tv.isPaired) """<span class="badge ok">GEKOPPELT</span>""" else """<span class="badge warn">UNGEKOPPELT</span>"""
                """
                <div class="tv-card">
                  <div class="row-between">
                    <strong>${escHtml(tv.displayName)}</strong>
                    $pairedBadge
                  </div>
                  <div class="mono ice">apiId: ${escHtml(tv.effectiveApiId)}</div>
                  <div class="muted">IP: ${escHtml(tv.ip.ifBlank { "—" })} · Chassis: ${escHtml(tv.chassis.ifBlank { "SLxxx" })} · MAC: ${escHtml(tv.macAddress.ifBlank { "—" })}</div>
                </div>
                """.trimIndent()
            }
        }

        val tvOptionsHtml = if (profiles.isEmpty()) {
            """<option value="$primaryId">$primaryId (Beispiel)</option>"""
        } else {
            profiles.joinToString("\n") { tv ->
                """<option value="${escHtml(tv.effectiveApiId)}">${escHtml(tv.displayName)} (${escHtml(tv.effectiveApiId)})</option>"""
            }
        }

        val rcRowsHtml = COMMON_RC_CODES.joinToString("\n") { rc ->
            """<tr><td class="mono ice">${rc.code}</td><td class="mono">${escHtml(rc.name)}</td><td>${escHtml(rc.desc)}</td><td><button class="btn-mini" onclick="sendKey(${rc.code})">Senden</button></td></tr>"""
        }

        return """
<!DOCTYPE html>
<html lang="de">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Loewe Buddy REST-API · Dokumentation &amp; Live-Konsole</title>
  <style>
    :root {
      --obsidian: #090B0E;
      --graphite: #14181F;
      --panel: #1B2029;
      --hairline: #2B313C;
      --platinum: #F2F4F8;
      --silver: #AAB3C2;
      --ice: #7CB7E6;
      --emerald: #44C77A;
      --amber: #F5B041;
      --red: #E05252;
    }
    * { box-sizing: border-box; border-radius: 0 !important; }
    body {
      margin: 0;
      background: var(--obsidian);
      color: var(--platinum);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      line-height: 1.5;
    }
    header {
      background: var(--graphite);
      border-bottom: 2px solid var(--platinum);
      padding: 20px 24px;
    }
    .wrap { max-width: 1120px; margin: 0 auto; padding: 20px 18px 56px; }
    .kicker { color: var(--ice); font-size: 11px; letter-spacing: 2px; text-transform: uppercase; font-weight: 700; }
    h1 { margin: 4px 0 6px; font-size: 24px; font-weight: 600; letter-spacing: 0.4px; }
    h2 {
      margin: 28px 0 12px;
      font-size: 15px;
      text-transform: uppercase;
      letter-spacing: 1.4px;
      border-left: 3px solid var(--ice);
      padding-left: 10px;
    }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 14px; }
    .card, .tv-card {
      background: var(--graphite);
      border: 1px solid var(--hairline);
      border-top: 2px solid var(--hairline);
      padding: 16px;
    }
    .card.accent { border-top-color: var(--ice); }
    .row-between { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
    .row { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .badge {
      display: inline-block;
      font-size: 11px;
      font-weight: 700;
      letter-spacing: 0.8px;
      padding: 2px 8px;
      border: 1px solid var(--hairline);
      background: var(--panel);
    }
    .badge.ok { border-color: var(--emerald); color: var(--emerald); }
    .badge.warn { border-color: var(--amber); color: var(--amber); }
    .mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 13px; }
    .ice { color: var(--ice); }
    .muted { color: var(--silver); font-size: 13px; }
    button, .btn-mini {
      background: var(--panel);
      color: var(--platinum);
      border: 1px solid var(--hairline);
      border-bottom: 2px solid var(--platinum);
      padding: 8px 13px;
      font-size: 13px;
      font-weight: 600;
      cursor: pointer;
    }
    button:hover { border-bottom-color: var(--ice); color: var(--ice); }
    button.primary { border-bottom-color: var(--ice); }
    button.danger { border-bottom-color: var(--red); }
    .btn-mini { padding: 4px 9px; font-size: 12px; }
    input, select {
      background: var(--obsidian);
      color: var(--platinum);
      border: 1px solid var(--hairline);
      padding: 8px 10px;
      font-size: 13px;
    }
    input:focus, select:focus { outline: none; border-color: var(--ice); }
    pre {
      background: var(--obsidian);
      border: 1px solid var(--hairline);
      padding: 12px;
      overflow-x: auto;
      font-size: 12.5px;
      color: #D7E7F7;
      margin: 8px 0 0;
    }
    table { width: 100%; border-collapse: collapse; font-size: 13px; background: var(--graphite); border: 1px solid var(--hairline); }
    th, td { text-align: left; padding: 9px 10px; border-bottom: 1px solid var(--hairline); }
    th { background: var(--panel); color: var(--ice); text-transform: uppercase; font-size: 11px; letter-spacing: 1px; }
    .svg-box { background: var(--obsidian); border: 1px solid var(--hairline); padding: 14px; overflow-x: auto; }
    .remote-btn { cursor: pointer; transition: opacity .15s; }
    .remote-btn:hover { opacity: 0.78; }
    #liveOut { min-height: 92px; max-height: 260px; overflow-y: auto; }
    .notice {
      background: #1B1810;
      border: 1px solid var(--amber);
      border-left: 4px solid var(--amber);
      padding: 12px 14px;
      font-size: 13px;
      color: #F8DFB4;
      margin-top: 14px;
    }
  </style>
</head>
<body>
  <header>
    <div class="wrap" style="padding:0;">
      <div class="row-between">
        <div>
          <div class="kicker">Loewe Buddy · Lokaler Smart-Home-Gateway</div>
          <h1>REST-API Dokumentation &amp; Live-Konsole</h1>
          <div class="muted">Version ${escHtml(BuildConfig.VERSION_NAME)} · Basis-URL: <span class="mono ice">${escHtml(cleanBase)}</span> · JSON-Schema: <a class="mono ice" href="/api/v1/docs">/api/v1/docs</a></div>
        </div>
        <div class="row">
          <span class="badge ok">HTTP/1.1 JSON AKTIV</span>
          ${if (requiresToken) """<span class="badge warn">TOKEN-SCHUTZ AKTIV</span>""" else """<span class="badge">LAN OFFEN (OHNE TOKEN)</span>"""}
        </div>
      </div>
    </div>
  </header>

  <div class="wrap">
    <h2>1. Architektur-Übersicht</h2>
    <div class="svg-box">
      <svg viewBox="0 0 980 190" width="100%" style="min-width:640px;display:block;" xmlns="http://www.w3.org/2000/svg">
        <!-- Smart Home Box -->
        <rect x="12" y="28" width="235" height="132" fill="#14181F" stroke="#7CB7E6" stroke-width="2"/>
        <rect x="12" y="28" width="235" height="6" fill="#7CB7E6"/>
        <text x="28" y="60" fill="#F2F4F8" font-size="14" font-weight="700" font-family="sans-serif">HAUSAUTOMATISIERUNG</text>
        <text x="28" y="84" fill="#AAB3C2" font-size="12" font-family="monospace">• Home Assistant</text>
        <text x="28" y="104" fill="#AAB3C2" font-size="12" font-family="monospace">• ioBroker / Node-RED</text>
        <text x="28" y="124" fill="#AAB3C2" font-size="12" font-family="monospace">• openHAB / Loxone / cURL</text>
        <text x="28" y="144" fill="#7CB7E6" font-size="11" font-family="monospace">GET / POST JSON + Bearer Token</text>

        <!-- Arrow 1 -->
        <line x1="250" y1="94" x2="355" y2="94" stroke="#F2F4F8" stroke-width="2"/>
        <polygon points="355,88 369,94 355,100" fill="#F2F4F8"/>
        <text x="262" y="82" fill="#7CB7E6" font-size="11" font-family="monospace">HTTP :8095</text>
        <text x="262" y="114" fill="#AAB3C2" font-size="11" font-family="monospace">/api/v1/tvs/{apiId}</text>

        <!-- Loewe Buddy Gateway -->
        <rect x="372" y="20" width="246" height="148" fill="#1B2029" stroke="#F2F4F8" stroke-width="2"/>
        <rect x="372" y="20" width="246" height="6" fill="#F2F4F8"/>
        <text x="388" y="54" fill="#F2F4F8" font-size="14" font-weight="700" font-family="sans-serif">LOEWE BUDDY (ANDROID)</text>
        <text x="388" y="78" fill="#44C77A" font-size="12" font-family="monospace">● Foreground-Service</text>
        <text x="388" y="98" fill="#AAB3C2" font-size="12" font-family="monospace">• Stabile TV apiIds</text>
        <text x="388" y="118" fill="#AAB3C2" font-size="12" font-family="monospace">• Makros (Bild aus / Sleep)</text>
        <text x="388" y="138" fill="#AAB3C2" font-size="12" font-family="monospace">• Sprach-Parser &amp; Sender</text>
        <text x="388" y="156" fill="#F5B041" font-size="11" font-family="monospace">WakeLock + WifiLock aktiv</text>

        <!-- Arrow 2 -->
        <line x1="622" y1="94" x2="725" y2="94" stroke="#7CB7E6" stroke-width="2"/>
        <polygon points="725,88 739,94 725,100" fill="#7CB7E6"/>
        <text x="630" y="74" fill="#7CB7E6" font-size="11" font-family="monospace">SOAP :905</text>
        <text x="630" y="90" fill="#AAB3C2" font-size="11" font-family="monospace">UPnP :1545</text>
        <text x="630" y="114" fill="#AAB3C2" font-size="11" font-family="monospace">WOL UDP :9</text>

        <!-- Loewe TV Box -->
        <rect x="742" y="28" width="224" height="132" fill="#14181F" stroke="#44C77A" stroke-width="2"/>
        <rect x="742" y="28" width="224" height="6" fill="#44C77A"/>
        <text x="758" y="60" fill="#F2F4F8" font-size="14" font-weight="700" font-family="sans-serif">LOEWE TV (HEIMNETZ)</text>
        <text x="758" y="84" fill="#AAB3C2" font-size="12" font-family="monospace">• SL3xx / SL4xx / SL5xx</text>
        <text x="758" y="104" fill="#AAB3C2" font-size="12" font-family="monospace">• Reference / bild / Art</text>
        <text x="758" y="124" fill="#AAB3C2" font-size="12" font-family="monospace">• Live-Status &amp; OSD</text>
        <text x="758" y="144" fill="#44C77A" font-size="11" font-family="monospace">Lokales LAN · Keine Cloud</text>
      </svg>
    </div>

    <div class="notice">
      <strong>Dauerbetrieb-Hinweis:</strong> Betreibe das Android-Gerät im REST-API-Modus idealerweise am Netzteil (z. B. Wand-Tablet / Alt-Smartphone), mit fester DHCP-IP im Router und deaktivierter Akku-Optimierung in den Android-App-Einstellungen.
    </div>

    <h2>2. Konfigurierte TVs &amp; stabile API-IDs</h2>
    <div class="grid">
      $tvCardsHtml
    </div>

    <h2>3. Interaktive Live-Konsole &amp; SVG-Fernbedienung</h2>
    <div class="grid">
      <div class="card accent">
        <div class="row" style="margin-bottom:10px;">
          <label class="muted">Ziel-TV:</label>
          <select id="tvSelect">$tvOptionsHtml</select>
          <input id="tokenInput" type="password" placeholder="Optional: API-Token" style="flex:1;min-width:140px;" />
        </div>
        <div class="row" style="margin-bottom:10px;">
          <button class="primary" onclick="callApi('GET', '/status')">Status laden</button>
          <button onclick="callApi('POST', '/action/power_toggle')">Power Toggle</button>
          <button onclick="callApi('POST', '/action/mute_toggle')">Mute</button>
          <button onclick="callApi('POST', '/action/screen_off')">Bild aus</button>
          <button onclick="callApi('POST', '/action/radio_mode')">Radio</button>
          <button onclick="callApi('POST', '/wol')">Wake-on-LAN</button>
          <button onclick="callApi('GET', '/channels')">Senderliste</button>
        </div>
        <div class="row" style="margin-bottom:10px;">
          <label class="muted">Lautstärke:</label>
          <input id="volInput" type="number" min="0" max="99" value="22" style="width:72px;" />
          <button onclick="callApi('POST', '/volume/' + document.getElementById('volInput').value)">Setzen</button>
          <label class="muted">Sleep-Timer:</label>
          <select id="sleepSelect">
            <option value="15">15 Min</option>
            <option value="30" selected>30 Min</option>
            <option value="45">45 Min</option>
            <option value="60">60 Min</option>
            <option value="90">90 Min</option>
            <option value="120">120 Min</option>
            <option value="off">Aus / Löschen</option>
          </select>
          <button onclick="callApi('POST', '/sleep/' + document.getElementById('sleepSelect').value)">Sleep</button>
        </div>
        <div class="row" style="margin-bottom:10px;">
          <input id="chInput" type="text" placeholder="Sender (z. B. 1 oder ZDF)" style="flex:1;" />
          <button onclick="callApi('POST', '/channel/' + encodeURIComponent(document.getElementById('chInput').value))">Umschalten</button>
        </div>
        <div class="row" style="margin-bottom:10px;">
          <input id="osdInput" type="text" placeholder="TV-OSD Nachricht (z. B. Türklingel!)" style="flex:1;" />
          <button onclick="callApi('POST', '/osd?text=' + encodeURIComponent(document.getElementById('osdInput').value))">OSD senden</button>
        </div>
        <div class="row">
          <input id="voiceInput" type="text" placeholder="Sprachbefehl (z. B. Lautstärke 25 oder Bild aus)" style="flex:1;" />
          <button class="primary" onclick="callApi('POST', '/voice?q=' + encodeURIComponent(document.getElementById('voiceInput').value))">Ausführen</button>
        </div>
        <pre id="liveOut">// Tippe oben auf eine Aktion oder eine Taste auf der SVG-Fernbedienung…</pre>
      </div>

      <!-- Interaktive Loewe Assist SVG-Fernbedienung -->
      <div class="card" style="display:flex;flex-direction:column;align-items:center;justify-content:center;">
        <div class="muted" style="margin-bottom:8px;">Klickbare Assist-Tasten (senden direkt <span class="mono ice">/key/{rcCode}</span>)</div>
        <svg viewBox="0 0 210 380" width="210" height="380" xmlns="http://www.w3.org/2000/svg">
          <rect x="8" y="4" width="194" height="372" fill="#101319" stroke="#3B4352" stroke-width="2"/>
          <rect x="8" y="4" width="194" height="5" fill="#F2F4F8"/>
          <!-- Power & Mute -->
          <g class="remote-btn" onclick="sendKey(13)">
            <rect x="24" y="22" width="52" height="28" fill="#1B2029" stroke="#F5B041"/>
            <text x="50" y="40" text-anchor="middle" fill="#F2F4F8" font-size="11" font-family="monospace">MUTE 13</text>
          </g>
          <g class="remote-btn" onclick="sendKey(12)">
            <rect x="134" y="22" width="52" height="28" fill="#1B2029" stroke="#E05252"/>
            <text x="160" y="40" text-anchor="middle" fill="#F2F4F8" font-size="11" font-family="monospace">PWR 12</text>
          </g>
          <!-- Modes -->
          <g class="remote-btn" onclick="sendKey(72)">
            <rect x="24" y="62" width="50" height="24" fill="#1B2029" stroke="#2B313C"/>
            <text x="49" y="78" text-anchor="middle" fill="#F2F4F8" font-size="10" font-family="monospace">TV 72</text>
          </g>
          <g class="remote-btn" onclick="sendKey(73)">
            <rect x="80" y="62" width="50" height="24" fill="#1B2029" stroke="#7CB7E6"/>
            <text x="105" y="78" text-anchor="middle" fill="#7CB7E6" font-size="10" font-family="monospace">RAD 73</text>
          </g>
          <g class="remote-btn" onclick="sendKey(64)">
            <rect x="136" y="62" width="50" height="24" fill="#1B2029" stroke="#7CB7E6"/>
            <text x="161" y="78" text-anchor="middle" fill="#7CB7E6" font-size="10" font-family="monospace">SND 64</text>
          </g>
          <!-- Feature Row -->
          <g class="remote-btn" onclick="sendKey(15)">
            <rect x="24" y="96" width="50" height="24" fill="#1B2029" stroke="#2B313C"/>
            <text x="49" y="112" text-anchor="middle" fill="#AAB3C2" font-size="10" font-family="monospace">EPG 15</text>
          </g>
          <g class="remote-btn" onclick="sendKey(88)">
            <rect x="80" y="96" width="50" height="24" fill="#1B2029" stroke="#2B313C"/>
            <text x="105" y="112" text-anchor="middle" fill="#AAB3C2" font-size="10" font-family="monospace">PIP 88</text>
          </g>
          <g class="remote-btn" onclick="sendKey(91)">
            <rect x="136" y="96" width="50" height="24" fill="#1B2029" stroke="#2B313C"/>
            <text x="161" y="112" text-anchor="middle" fill="#AAB3C2" font-size="10" font-family="monospace">DR+ 91</text>
          </g>
          <!-- Menu / Info / End -->
          <g class="remote-btn" onclick="sendKey(11)">
            <rect x="24" y="130" width="50" height="24" fill="#1B2029" stroke="#2B313C"/>
            <text x="49" y="146" text-anchor="middle" fill="#F2F4F8" font-size="10" font-family="monospace">MNU 11</text>
          </g>
          <g class="remote-btn" onclick="sendKey(79)">
            <rect x="80" y="130" width="50" height="24" fill="#1B2029" stroke="#2B313C"/>
            <text x="105" y="146" text-anchor="middle" fill="#F2F4F8" font-size="10" font-family="monospace">INF 79</text>
          </g>
          <g class="remote-btn" onclick="sendKey(63)">
            <rect x="136" y="130" width="50" height="24" fill="#1B2029" stroke="#2B313C"/>
            <text x="161" y="146" text-anchor="middle" fill="#F2F4F8" font-size="10" font-family="monospace">END 63</text>
          </g>
          <!-- D-Pad -->
          <g class="remote-btn" onclick="sendKey(32)">
            <rect x="80" y="172" width="50" height="32" fill="#1B2029" stroke="#7CB7E6"/>
            <text x="105" y="192" text-anchor="middle" fill="#F2F4F8" font-size="12" font-family="monospace">▲</text>
          </g>
          <g class="remote-btn" onclick="sendKey(17)">
            <rect x="24" y="210" width="50" height="36" fill="#1B2029" stroke="#7CB7E6"/>
            <text x="49" y="232" text-anchor="middle" fill="#F2F4F8" font-size="12" font-family="monospace">◀</text>
          </g>
          <g class="remote-btn" onclick="sendKey(38)">
            <rect x="80" y="210" width="50" height="36" fill="#253142" stroke="#F2F4F8" stroke-width="1.5"/>
            <text x="105" y="232" text-anchor="middle" fill="#F2F4F8" font-size="12" font-weight="700" font-family="monospace">OK</text>
          </g>
          <g class="remote-btn" onclick="sendKey(16)">
            <rect x="136" y="210" width="50" height="36" fill="#1B2029" stroke="#7CB7E6"/>
            <text x="161" y="232" text-anchor="middle" fill="#F2F4F8" font-size="12" font-family="monospace">▶</text>
          </g>
          <g class="remote-btn" onclick="sendKey(33)">
            <rect x="80" y="252" width="50" height="32" fill="#1B2029" stroke="#7CB7E6"/>
            <text x="105" y="272" text-anchor="middle" fill="#F2F4F8" font-size="12" font-family="monospace">▼</text>
          </g>
          <!-- Vol / Ch / Back -->
          <g class="remote-btn" onclick="sendKey(21)">
            <rect x="24" y="298" width="50" height="28" fill="#1B2029" stroke="#2B313C"/>
            <text x="49" y="316" text-anchor="middle" fill="#F2F4F8" font-size="11" font-family="monospace">V+</text>
          </g>
          <g class="remote-btn" onclick="sendKey(65)">
            <rect x="80" y="298" width="50" height="28" fill="#1B2029" stroke="#2B313C"/>
            <text x="105" y="316" text-anchor="middle" fill="#AAB3C2" font-size="10" font-family="monospace">BACK</text>
          </g>
          <g class="remote-btn" onclick="sendKey(24)">
            <rect x="136" y="298" width="50" height="28" fill="#1B2029" stroke="#2B313C"/>
            <text x="161" y="316" text-anchor="middle" fill="#F2F4F8" font-size="11" font-family="monospace">P+</text>
          </g>
          <g class="remote-btn" onclick="sendKey(20)">
            <rect x="24" y="332" width="50" height="28" fill="#1B2029" stroke="#2B313C"/>
            <text x="49" y="350" text-anchor="middle" fill="#F2F4F8" font-size="11" font-family="monospace">V-</text>
          </g>
          <g class="remote-btn" onclick="sendKey(23)">
            <rect x="136" y="332" width="50" height="28" fill="#1B2029" stroke="#2B313C"/>
            <text x="161" y="350" text-anchor="middle" fill="#F2F4F8" font-size="11" font-family="monospace">P-</text>
          </g>
        </svg>
      </div>
    </div>

    <h2>4. Alle REST-API Endpunkte</h2>
    <table>
      <thead>
        <tr><th>Methode</th><th>Pfad</th><th>Beschreibung</th></tr>
      </thead>
      <tbody>
        <tr><td class="mono ice">GET</td><td class="mono">/ · /docs · /ui</td><td>Diese bebilderte HTML-Dokumentation &amp; Live-Testkonsole</td></tr>
        <tr><td class="mono ice">GET</td><td class="mono">/api/v1/health</td><td>Server-Status, App-Version &amp; Anzahl gekoppelter TVs</td></tr>
        <tr><td class="mono ice">GET</td><td class="mono">/api/v1/docs</td><td>Maschinenlesbare JSON-Endpunktliste</td></tr>
        <tr><td class="mono ice">GET</td><td class="mono">/api/v1/rc-codes</td><td>JSON-Tabelle der wichtigsten Loewe RC-Tastencodes</td></tr>
        <tr><td class="mono ice">GET</td><td class="mono">/api/v1/tvs</td><td>Alle konfigurierten TVs inkl. stabiler <span class="mono">apiId</span></td></tr>
        <tr><td class="mono ice">GET</td><td class="mono">/api/v1/tvs/{apiId}/status</td><td>Live-Status (Power, Sender, Lautstärke, Mute)</td></tr>
        <tr><td class="mono ice">GET</td><td class="mono">/api/v1/tvs/{apiId}/channels</td><td>Gecachte Senderliste (Nummer, Name, Locator)</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/channel/{nrOderName}</td><td>Direktes Umschalten per Sendernummer oder Sendername</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/action/{name}</td><td>power_toggle, power_on, power_off, mute_toggle, volume_up, volume_down, screen_off, audio_only, radio_mode, tv_timer_menu, tune_fav_1, tune_fav_2</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/volume/{0..99}</td><td>Direkte Lautstärke in Prozent setzen</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/sleep/{15..120|off}</td><td>Echten TV-Sleep-Timer setzen (15/30/45/60/90/120) oder löschen (<span class="mono">off</span>)</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/key/{rcCode}</td><td>Beliebigen Loewe RC-Tastencode injizieren (z. B. 64, 73, 88)</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/wol</td><td>Wake-on-LAN Magic Packet senden</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/osd?text=...</td><td>Nachricht als TV-OSD-Einblendung anzeigen</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/zap?locator=...</td><td>Direkt auf einen <span class="mono">channel://</span>-Locator umschalten</td></tr>
        <tr><td class="mono ice">POST|GET</td><td class="mono">/api/v1/tvs/{apiId}/voice?q=...</td><td>Natürlichen Sprachbefehl ausführen (z. B. „Schalte auf ZDF“)</td></tr>
      </tbody>
    </table>

    <h2>5. Praxisbeispiele (cURL, Home Assistant, ioBroker, Node-RED)</h2>
    <div class="grid">
      <div class="card">
        <strong>cURL (Terminal / Skripte)</strong>
        <pre># Live-Status abfragen
curl -s$tokenHint "$cleanBase/api/v1/tvs/$primaryId/status"

# Lautstärke auf 25 % setzen
curl -X POST$tokenHint "$cleanBase/api/v1/tvs/$primaryId/volume/25"

# Bild aus (Audio-Only)
curl -X POST$tokenHint "$cleanBase/api/v1/tvs/$primaryId/action/screen_off"

# Auf ZDF umschalten &amp; Sleep-Timer 30 Min
curl -X POST$tokenHint "$cleanBase/api/v1/tvs/$primaryId/channel/ZDF"
curl -X POST$tokenHint "$cleanBase/api/v1/tvs/$primaryId/sleep/30"

# OSD-Hinweis einblenden (z. B. Waschmaschine fertig)
curl -X POST$tokenHint "$cleanBase/api/v1/tvs/$primaryId/osd?text=Waschmaschine%20fertig"</pre>
      </div>

      <div class="card">
        <strong>Home Assistant (configuration.yaml)</strong>
        <pre>rest_command:
  loewe_screen_off:
    url: "$cleanBase/api/v1/tvs/$primaryId/action/screen_off"
    method: POST${if (requiresToken) "\n    headers:\n      Authorization: \"Bearer DEIN_TOKEN\"" else ""}
  loewe_sleep_30:
    url: "$cleanBase/api/v1/tvs/$primaryId/sleep/30"
    method: POST
  loewe_osd:
    url: "$cleanBase/api/v1/tvs/$primaryId/osd?text={{ msg | urlencode }}"
    method: POST

sensor:
  - platform: rest
    name: "Loewe TV Status"
    resource: "$cleanBase/api/v1/tvs/$primaryId/status"
    value_template: "{{ value_json.channel }}"
    json_attributes: [poweredOn, volume, muted, status]</pre>
      </div>

      <div class="card">
        <strong>ioBroker (JavaScript-Adapter)</strong>
        <pre>const base = "$cleanBase/api/v1/tvs/$primaryId";
// Türklingel als TV-OSD anzeigen:
httpPost(base + "/osd?text=" + encodeURIComponent("Es klingelt!"), "", (err, res) => {
  if (!err) log("Loewe OSD: " + res.data);
});</pre>
      </div>

      <div class="card">
        <strong>Node-RED (HTTP-Request-Node)</strong>
        <pre>Method: POST
URL:    $cleanBase/api/v1/tvs/$primaryId/voice?q={{payload}}
Return: a parsed JSON object
// msg.payload = "Schalte auf Das Erste" oder "Lautstärke 20"</pre>
      </div>
    </div>

    <h2>6. Loewe RC-Code-Referenz (auch für „Bild aus“-Makros im Setup)</h2>
    <table>
      <thead>
        <tr><th>Code</th><th>Taste</th><th>Funktion</th><th>Test</th></tr>
      </thead>
      <tbody>
        $rcRowsHtml
      </tbody>
    </table>
  </div>

  <script>
    async function callApi(method, suffix) {
      const tvId = document.getElementById('tvSelect').value;
      const token = document.getElementById('tokenInput').value.trim();
      const out = document.getElementById('liveOut');
      const url = '/api/v1/tvs/' + encodeURIComponent(tvId) + suffix;
      out.textContent = method + ' ' + url + ' ...';
      try {
        const headers = {};
        if (token) headers['Authorization'] = 'Bearer ' + token;
        const resp = await fetch(url, { method, headers });
        const text = await resp.text();
        try {
          out.textContent = 'HTTP ' + resp.status + '\n' + JSON.stringify(JSON.parse(text), null, 2);
        } catch (_) {
          out.textContent = 'HTTP ' + resp.status + '\n' + text;
        }
      } catch (e) {
        out.textContent = 'Fehler: ' + e;
      }
    }
    function sendKey(code) {
      callApi('POST', '/key/' + code);
    }
  </script>
</body>
</html>
        """.trimIndent()
    }

    private fun escHtml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
