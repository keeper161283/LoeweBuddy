package de.loewe.remote.data.network

import java.io.File
import java.util.Locale

/**
 * Erkannte Netzwerkanbindung des Loewe TV (Kabel-LAN vs. WLAN) anhand der MAC-Adressen
 * aus `GetDeviceData` (`MAC-Address` vs. `MAC-Address-WLAN`), ARP-Tabelle und OUI-Präfixen.
 */
enum class TvNetworkConnectionType(
    val wireValue: String,
    val badgeLabel: String,
    val displayLabel: String,
) {
    LAN("LAN", "LAN", "Kabel (Ethernet LAN)"),
    WLAN("WLAN", "WLAN", "WLAN (Wi-Fi)"),
    UNKNOWN("", "LAN/WLAN", "Unbekannt"),
    ;

    companion object {
        fun fromWire(raw: String?): TvNetworkConnectionType = when (raw?.trim()?.uppercase(Locale.ROOT)) {
            "LAN", "ETHERNET" -> LAN
            "WLAN", "WIFI", "WI-FI" -> WLAN
            else -> UNKNOWN
        }
    }
}

object LoeweNetworkConnectionDetector {

    /** Bekannte Loewe-Ethernet-OUI-Präfixe (kabelgebundener LAN-Adapter auf SL1xx–SL5xx). */
    private val LOEWE_LAN_OUIS = setOf(
        "00:09:82", // Loewe Opta GmbH
        "00:11:36", // Loewe Opta GmbH
        "A4:1B:C0", // Loewe Technologies GmbH
    )

    /** Häufige WLAN-Modul-OUIs in Loewe TVs / USB-WLAN-Adaptern (Realtek, Ralink/MediaTek, Qualcomm/Atheros, Broadcom, Intel, AzureWave). */
    private val COMMON_WLAN_OUIS = setOf(
        "00:0E:8E", "00:13:EF", "00:1C:BF", "00:21:6A", "00:24:D7", "00:26:C6",
        "08:10:74", "0C:8B:FD", "14:CC:20", "1C:B7:2C", "20:10:7A", "24:0A:64",
        "28:C6:3F", "34:08:BC", "40:A5:EF", "48:5D:60", "50:3E:AA", "60:E3:27",
        "68:94:23", "74:DA:38", "7C:DD:90", "80:1F:02", "84:16:F9", "90:F6:52",
        "9C:D2:1E", "A0:F3:C1", "AC:84:C6", "B0:48:7A", "B4:EE:B4", "C0:25:E9",
        "C4:6E:1F", "CC:2D:E0", "D0:37:45", "D4:6E:0E", "E8:4E:06", "EC:08:6B",
        "F4:F2:6D",
    )

    fun normalizeMac(raw: String?): String {
        val hex = raw?.trim().orEmpty().replace("-", ":").uppercase(Locale.ROOT)
        if (!hex.matches(Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$"))) return ""
        if (hex == "00:00:00:00:00:00" || hex == "FF:FF:FF:FF:FF:FF") return ""
        return hex
    }

    fun detectConnectionType(
        macAddressLan: String?,
        macAddressWlan: String?,
        activeIp: String? = null,
        arpMacHint: String? = null,
    ): TvNetworkConnectionType {
        val lan = normalizeMac(macAddressLan)
        val wlan = normalizeMac(macAddressWlan)
        val arp = normalizeMac(arpMacHint)
            .ifBlank { activeIp?.let(::lookupArpMacForIp).orEmpty() }

        // 1. Exakter Abgleich gegen aktive ARP-MAC im Heimnetz (höchste Sicherheit)
        if (arp.isNotBlank()) {
            if (wlan.isNotBlank() && arp == wlan && arp != lan) return TvNetworkConnectionType.WLAN
            if (lan.isNotBlank() && arp == lan && arp != wlan) return TvNetworkConnectionType.LAN
        }

        // 2. Nur WLAN-MAC vorhanden (LAN-MAC leer oder 00:00:00:00:00:00)
        if (lan.isBlank() && wlan.isNotBlank()) {
            return TvNetworkConnectionType.WLAN
        }

        // 3. TV meldet WLAN-MAC identisch im Haupt-MAC-Feld
        if (lan.isNotBlank() && wlan.isNotBlank() && lan == wlan) {
            return TvNetworkConnectionType.WLAN
        }

        // 4. OUI-Prüfung auf aktiver MAC (ARP oder Haupt-MAC)
        val primary = arp.ifBlank { lan }
        if (primary.length >= 8) {
            val oui = primary.substring(0, 8)
            if (oui in COMMON_WLAN_OUIS) return TvNetworkConnectionType.WLAN
            if (oui in LOEWE_LAN_OUIS && wlan.isBlank()) return TvNetworkConnectionType.LAN
            if (oui in LOEWE_LAN_OUIS && arp == lan) return TvNetworkConnectionType.LAN
        }

        // 5. Wenn LAN-MAC eine gültige Loewe-Ethernet-MAC ist und kein WLAN-Indikator greift → LAN
        if (lan.isNotBlank() && lan.substring(0, 8) in LOEWE_LAN_OUIS) {
            return TvNetworkConnectionType.LAN
        }

        return TvNetworkConnectionType.UNKNOWN
    }

    /**
     * Liest optional die ARP-MAC für [ip] aus `/proc/net/arp` (auf älteren Android-Versionen verfügbar;
     * auf neueren Versionen sicher fehlertolerant leer).
     */
    fun lookupArpMacForIp(ip: String): String {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) return ""
        return runCatching {
            val file = File("/proc/net/arp")
            if (!file.exists() || !file.canRead()) return ""
            file.readLines().drop(1).firstNotNullOfOrNull { line ->
                val cols = line.trim().split(Regex("\\s+"))
                if (cols.size >= 4 && cols[0] == cleanIp) normalizeMac(cols[3]).takeIf { it.isNotBlank() } else null
            }.orEmpty()
        }.getOrDefault("")
    }
}
