package de.loewe.remote.data.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.loewe.remote.data.epg.LoeweEpgSource
import de.loewe.remote.data.soap.LoeweHttpProtocol
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.data.soap.LoeweSoapConfig
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

/**
 * Design-Modus für die Fernbedienung im Assist-Reiter.
 */
enum class AssistSkinMode(val id: String) {
    CLASSIC_ASSIST("classic_assist"),
    ASSIST_MEDIA("assist_media"),
    ASSIST_EASY("assist_easy"),
    LOEWE_REMOTE_SL7("loewe_remote_sl7"),
    ;

    companion object {
        fun fromId(raw: String?): AssistSkinMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: CLASSIC_ASSIST
    }
}

/**
 * Anzeigeinhalt im OLED-Display der Loewe Assist Media.
 */
enum class AssistOledContent(val id: String) {
    TV_STATUS("tv_status"),
    NOW_PLAYING_EPG("now_playing_epg"),
    VOLUME_AND_SIGNAL("volume_and_signal"),
    COMPACT_ALL("compact_all"),
    ;

    companion object {
        fun fromId(raw: String?): AssistOledContent =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: TV_STATUS
    }
}

/**
 * Kurze saisonale & weltweite OLED-Animationen für den Loewe Assist Media Skin
 * (4 Jahreszeiten + 8 große weltweite Feste & Ereignisse, jeweils als Startgruß & dynamische Balken-Mini-Animation).
 */
enum class AssistSeasonAnimation(
    val id: String,
    val label: String,
    val greeting: String,
    val isGlobalFestival: Boolean,
) {
    // 4 Jahreszeiten
    SPRING("spring", "Frühling", "Schönen Frühling", false),
    SUMMER("summer", "Sommer", "Schönen Sommer", false),
    AUTUMN("autumn", "Herbst", "Schönen Herbst", false),
    WINTER("winter", "Winter", "Schönen Winter", false),

    // 8 Weltweite Feste & Ereignisse
    CHRISTMAS("christmas", "Weihnachten", "Frohe Weihnachten", true),
    NEW_YEAR("new_year", "Neujahr", "Frohes neues Jahr", true),
    LUNAR_NEW_YEAR("lunar_new_year", "Lunar New Year", "Happy Lunar New Year", true),
    CARNIVAL("carnival", "Karneval", "Helau & Alaaf", true),
    HANAMI("hanami", "Hanami (桜)", "Happy Hanami · 桜", true),
    EASTER("easter", "Ostern", "Frohe Ostern", true),
    HALLOWEEN("halloween", "Halloween", "Happy Halloween", true),
    DIWALI("diwali", "Diwali", "Happy Diwali", true),
    ;

    companion object {
        fun fromId(raw: String?): AssistSeasonAnimation =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: CHRISTMAS

        private val LUNAR_NEW_YEAR_DATES = mapOf(
            2025 to java.time.LocalDate.of(2025, 1, 29),
            2026 to java.time.LocalDate.of(2026, 2, 17),
            2027 to java.time.LocalDate.of(2027, 2, 6),
            2028 to java.time.LocalDate.of(2028, 1, 26),
            2029 to java.time.LocalDate.of(2029, 2, 13),
            2030 to java.time.LocalDate.of(2030, 2, 3),
            2031 to java.time.LocalDate.of(2031, 1, 23),
            2032 to java.time.LocalDate.of(2032, 2, 11),
        )

        private val DIWALI_DATES = mapOf(
            2025 to java.time.LocalDate.of(2025, 10, 20),
            2026 to java.time.LocalDate.of(2026, 11, 8),
            2027 to java.time.LocalDate.of(2027, 10, 29),
            2028 to java.time.LocalDate.of(2028, 10, 17),
            2029 to java.time.LocalDate.of(2029, 11, 5),
            2030 to java.time.LocalDate.of(2030, 10, 26),
            2031 to java.time.LocalDate.of(2031, 11, 14),
            2032 to java.time.LocalDate.of(2032, 11, 2),
        )

        /**
         * Ermittelt anhand des Datums automatisch die passende Jahreszeit oder das aktuelle
         * weltweite Fest (inkl. beweglicher Ostern-, Karneval-, Lunar-New-Year- & Diwali-Termine).
         */
        fun detectForDate(date: java.time.LocalDate = java.time.LocalDate.now()): AssistSeasonAnimation {
            val m = date.monthValue
            val d = date.dayOfMonth

            if ((m == 12 && d >= 30) || (m == 1 && d <= 5)) return NEW_YEAR
            if (m == 12 && d in 1..29) return CHRISTMAS

            val lunar = LUNAR_NEW_YEAR_DATES[date.year]
            if (lunar != null && !date.isBefore(lunar.minusDays(2)) && !date.isAfter(lunar.plusDays(4))) {
                return LUNAR_NEW_YEAR
            }

            val easter = computeEasterSunday(date.year)
            // Karneval / Rosenmontag (48 Tage vor Ostern, Weiberfastnacht bis Aschermittwoch)
            if (!date.isBefore(easter.minusDays(52)) && !date.isAfter(easter.minusDays(46))) {
                return CARNIVAL
            }
            if (!date.isBefore(easter.minusDays(5)) && !date.isAfter(easter.plusDays(3))) {
                return EASTER
            }
            // Japanisches Kirschblütenfest (Hanami: Ende März bis Mitte April)
            if ((m == 3 && d >= 20) || (m == 4 && d <= 15)) {
                return HANAMI
            }
            if (m == 10 && d in 25..31) return HALLOWEEN

            val diwali = DIWALI_DATES[date.year]
            if (diwali != null && !date.isBefore(diwali.minusDays(2)) && !date.isAfter(diwali.plusDays(2))) {
                return DIWALI
            }

            return when (m) {
                12, 1, 2 -> WINTER
                3, 4, 5 -> SPRING
                6, 7, 8 -> SUMMER
                else -> AUTUMN
            }
        }

        /** Anonymous Gregorian algorithm (Meeus/Jones/Butcher) für den Ostersonntag. */
        fun computeEasterSunday(year: Int): java.time.LocalDate {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val d = b / 4
            val e = b % 4
            val f = (b + 8) / 25
            val g = (b - f + 1) / 3
            val h = (19 * a + b - d - g + 15) % 30
            val i = c / 4
            val k = c % 4
            val l = (32 + 2 * e + 2 * i - h - k) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val month = (h + l - 7 * m + 114) / 31
            val day = ((h + l - 7 * m + 114) % 31) + 1
            return java.time.LocalDate.of(year, month, day)
        }
    }
}

/**
 * Aktive Geräteebene auf der Loewe Assist / Assist Media (TV · STB · VIDEO · AUDIO).
 */
enum class AssistDeviceMode(val label: String) {
    TV("TV"),
    STB("STB"),
    VIDEO("VIDEO"),
    AUDIO("AUDIO"),
}

/**
 * Benutzerdefinierte Web-Anwendung, die per SOAP `ZapToApplication("browser", url)` auf dem TV gestartet wird.
 */
data class CustomWebApp(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
)

private val Context.loeweRemoteDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "loewe_remote_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Normalisiert eine benutzerdefinierte TV-REST-API-ID (z. B. `Wohnzimmer TV` -> `wohnzimmer-tv`). */
fun normalizeTvApiId(raw: String): String =
    raw.trim()
        .lowercase(Locale.ROOT)
        .replace("ä", "ae")
        .replace("ö", "oe")
        .replace("ü", "ue")
        .replace("ß", "ss")
        .replace(Regex("[^a-z0-9_-]+"), "-")
        .trim('-')
        .take(32)

/**
 * Gespeichertes Profil für einen einzelnen Loewe TV (Multi-TV-Verwaltung).
 */
data class LoeweTvProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val ip: String = "",
    val clientId: String? = null,
    val chassis: String = "",
    val swVersion: String = "",
    val macAddress: String = "",
    val modelName: String = "",
    val articleNumber: String = "",
    val serialNumber: String = "",
    val lastChannelListView: String = "",
    val mobileRecordingEmail: String = "",
    val mobileRecordingPin: String = "",
    val youtubeScreenId: String = "",
    val httpProtocol: LoeweHttpProtocol = LoeweHttpProtocol.HTTP_1_0,
    val soapNamespace: String = LoeweSoapConfig.DEFAULT_SOAP_NAMESPACE,
    /** Eindeutige, nachträglich editierbare Kurz-ID für die REST-API (z. B. `wohnzimmer`, `reference85`). */
    val apiId: String = "",
    /** Optionale separate WLAN-MAC aus `GetDeviceData` (`MAC-Address-WLAN`). */
    val macAddressWlan: String = "",
    /** Erkannte Verbindungsart (`LAN`, `WLAN` oder leer = unbekannt). */
    val networkConnectionType: String = "",
    /** Optionales Override für Sat-PIP-Schutz: `true` = nur 1 Sat-Tuner/Leitung, `false` = Dual-Tuner, `null` = Auto. */
    val singleSatTunerOnly: Boolean? = null,
) {
    /** Eindeutige, URL-sichere REST-API-ID: bevorzugt die vom Nutzer vergebene [apiId], sonst Slug aus Name/IP. */
    val effectiveApiId: String
        get() = normalizeTvApiId(apiId).ifBlank {
            normalizeTvApiId(displayName).ifBlank {
                normalizeTvApiId(ip).ifBlank { id.take(8) }
            }
        }
    val isPaired: Boolean
        get() = !clientId.isNullOrBlank()

    /**
     * Erkennt Loewe MB180-Geräte (reiner DLNA/MediaHome-Client ohne SOAP-Pairing auf Port 905).
     */
    val isMb180: Boolean
        get() = chassis.equals("MB180", ignoreCase = true) ||
            modelName.contains("MB180", ignoreCase = true) ||
            name.contains("MB180", ignoreCase = true)

    /**
     * Bevorzugt Modellnamen (z. B. `Loewe Reference 85`) statt bloßem Chassis-Code.
     */
    val displayName: String
        get() {
            val custom = cleanTvDisplayName(name)
            val model = cleanTvDisplayName(modelName)
            fun isUsableName(candidate: String): Boolean {
                if (candidate.isBlank()) return false
                if (candidate.matches(Regex("^SL\\d{3}[A-Z]?$", RegexOption.IGNORE_CASE))) return false
                if (candidate.contains("DR+ Server", ignoreCase = true)) return false
                if (candidate.contains("Multiroom", ignoreCase = true)) return false
                if (candidate.equals("Loewe TV", ignoreCase = true)) return false
                return true
            }
            return when {
                isUsableName(custom) -> custom
                isUsableName(model) -> model
                chassis.isNotBlank() -> "Loewe ($chassis)"
                ip.isNotBlank() -> "Loewe ($ip)"
                else -> "Loewe TV"
            }
        }
}

/**
 * Konfigurierbare Aktion für den „Audio-Only / Bild aus“-Schnellzugriff:
 * - [TV_SCREEN_OFF_MENU]: Verifiziertes Loewe SL3xx/SL4xx Bild-aus-Makro (`11,33,33,33,33,33,33,33,33,33,38`: `MENU` → 9× `DOWN` → `OK`, ohne vorangestellte `63`).
 * - [RADIO_DIRECT]: Direkter Wechsel in den Radiomodus (`RADIO_MODE = 73`).
 * - [GREEN_SCREEN_OFF]: Grüne Taste (`GREEN = 26`, bei manchen Softwareständen direkt „Bild aus“).
 * - [CUSTOM_RC_MACRO]: Benutzerdefinierte `InjectRCKey`-Sequenz (kommagetrennte RC-Codes, z. B. `11,33,33,33,33,33,33,33,33,33,38`).
 */
enum class AudioOnlyMode(val id: String) {
    TV_SCREEN_OFF_MENU("tv_screen_off_menu"),
    RADIO_DIRECT("radio_direct"),
    GREEN_SCREEN_OFF("green_screen_off"),
    CUSTOM_RC_MACRO("custom_rc_macro"),
    ;

    companion object {
        const val DEFAULT_MACRO_CSV: String = "11,33,33,33,33,33,33,33,33,33,33,33,38"

        fun fromId(raw: String?): AudioOnlyMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: TV_SCREEN_OFF_MENU

        fun parseMacroKeys(csv: String): List<Int> =
            csv.split(',', ';', ' ')
                .mapNotNull { it.trim().toIntOrNull()?.takeIf { code -> code in 0..255 } }
                .take(24)
    }
}

/**
 * Wählbarer Stil für App-Hinweis-Icons, Status-Popups & Lade-Animationen:
 * - [BUDDY]: Klassisches animiertes Loewe-Buddy-Maskottchen (Daumen hoch, Schraubenschlüssel, Hinweis, traurig).
 * - [LOEWE_MINIMAL]: Schlichte, geometrische Loewe-os4-Animationen (Loewe-Auge/Scanbalken, feine Haarlinien).
 */
enum class UiVisualStyle(val id: String) {
    BUDDY("buddy"),
    LOEWE_MINIMAL("loewe_minimal"),
    ;

    companion object {
        fun fromId(raw: String?): UiVisualStyle =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: BUDDY
    }
}

/**
 * Anpassbares Layout des Android Homescreen-Widgets:
 * - [COMPACT]: Kopfzeile (Live-Status) + Hauptsteuerleiste
 * - [STANDARD]: Kopfzeile + Hauptsteuerleiste + 2 anpassbare Funktions-/Favoriten-Slots
 * - [EXTENDED]: Kopfzeile + Live-EPG-/Timer-Infozeile + Hauptsteuerleiste + 2 Funktions-Slots
 */
enum class WidgetLayoutMode(val id: String, val label: String) {
    COMPACT("compact", "Kompakt"),
    STANDARD("standard", "Standard"),
    EXTENDED("extended", "Erweitert (EPG & Timer)"),
    ;

    companion object {
        fun fromId(raw: String?): WidgetLayoutMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: EXTENDED
    }
}

/**
 * Frei belegbare Tasten & Funktions-Slots für das Android Homescreen-Widget (sowohl für alle
 * 5 Haupt-Fernbedienungstasten als auch die 2 unteren Schnellaktions-Slots).
 */
enum class WidgetSlotFunction(
    val id: String,
    val label: String,
    val defaultButtonLabel: String,
    val category: String,
    val description: String,
    val accentKey: String = "white",
) {
    // --- Steuerung ---
    POWER_TOGGLE("power_toggle", "Ein / Aus (Power)", "PWR", "Steuerung", "Schaltet den TV ein oder in Standby", "red"),
    MUTE_TOGGLE("mute_toggle", "Ton Stumm (Mute)", "MUTE", "Steuerung", "Schaltet den TV-Ton stumm oder wieder an", "white"),
    VOLUME_DOWN("volume_down", "Leiser (−V)", "−V", "Steuerung", "Verringert die TV-Lautstärke direkt", "white"),
    VOLUME_UP("volume_up", "Lauter (+V)", "+V", "Steuerung", "Erhöht die TV-Lautstärke direkt", "blue"),
    AUDIO_ONLY("audio_only", "Bild aus (Audio-Only)", "BILD AUS", "Steuerung", "Schaltet das TV-Panel bei laufendem Ton ab", "emerald"),
    SLEEP_30("sleep_30", "TV-Sleep 30 Min.", "SLEEP 30", "Steuerung", "Startet den echten TV-Sleep-Timer (30 Min.) direkt", "amber"),

    // --- Fernbedienung (direkt am TV) ---
    CH_DOWN("ch_down", "Sender zurück (P−)", "P−", "Fernbedienung", "Schaltet direkt einen Programmplatz zurück", "white"),
    CH_UP("ch_up", "Nächster Sender (P+)", "P+", "Fernbedienung", "Schaltet direkt einen Programmplatz weiter", "blue"),
    TV_MODE("tv_mode", "TV-Modus", "TV", "Fernbedienung", "Wechselt direkt in den Live-TV-Betrieb (RC 72)", "white"),
    RADIO_MODE("radio_mode", "Radiomodus", "RADIO", "Fernbedienung", "Wechselt direkt in den Radiomodus (RC 73)", "blue"),
    TV_EPG("tv_epg", "EPG direkt am TV", "TV EPG", "Fernbedienung", "Öffnet den TV-Programmführer direkt am Bildschirm (RC 15)", "blue"),
    TV_DR_PLUS("tv_dr_plus", "DR+ Archiv direkt am TV", "TV DR+", "Fernbedienung", "Öffnet das DR+-Archiv direkt auf dem TV (RC 91)", "red"),
    TV_HOME("tv_home", "Home / Media am TV", "HOME", "Fernbedienung", "Öffnet die Home-Ansicht direkt am TV (RC 49)", "white"),
    TV_INFO("tv_info", "Info-Einblendung am TV", "INFO", "Fernbedienung", "Zeigt Sendungs-Infos direkt auf dem TV (RC 79)", "white"),
    TV_PIP("tv_pip", "Bild-in-Bild (PIP)", "PIP", "Fernbedienung", "Schaltet PIP direkt am TV ein/aus (RC 88)", "blue"),
    TV_HDMI_1("tv_hdmi_1", "HDMI 1 direkt", "HDMI 1", "Fernbedienung", "Wechselt direkt auf Eingang HDMI 1 (RC 119)", "white"),
    TV_HDMI_2("tv_hdmi_2", "HDMI 2 direkt", "HDMI 2", "Fernbedienung", "Wechselt direkt auf Eingang HDMI 2 (RC 120)", "white"),
    TV_OK("tv_ok", "OK bestätigen", "OK", "Fernbedienung", "Sendet OK (RC 38) direkt an den TV", "blue"),
    TV_BACK("tv_back", "Zurück (BACK)", "BACK", "Fernbedienung", "Sendet Zurück (RC 63) direkt an den TV", "white"),

    // --- Medien & Sprache ---
    TV_YOUTUBE("tv_youtube", "YouTube direkt am TV", "YOUTUBE", "Medien & Sprache", "Startet YouTube direkt auf dem TV (ohne Neustart)", "red"),
    VOICE_CMD("voice_cmd", "Sprachbefehl (direkt)", "SPRACHE", "Medien & Sprache", "Startet sofort die Android-Spracherkennung", "amber"),
    FAV_1("fav_1", "Lieblingssender 1", "Prg 1", "Medien & Sprache", "Schaltet direkt auf deinen Favoriten-Sender 1", "blue"),
    FAV_2("fav_2", "Lieblingssender 2", "Prg 2", "Medien & Sprache", "Schaltet direkt auf deinen Favoriten-Sender 2", "blue"),

    // --- App-Ansichten ---
    OPEN_EPG("open_epg", "EPG-Zeitleiste (App)", "EPG APP", "App-Ansichten", "Öffnet die EPG-Zeitleiste in Loewe Buddy", "emerald"),
    OPEN_TIMERS("open_timers", "Timer & DR+ (App)", "TIMER", "App-Ansichten", "Öffnet Timer & DR+-Archiv in Loewe Buddy", "white"),
    OPEN_YOUTUBE("open_youtube", "YouTube-Suche (App)", "YT APP", "App-Ansichten", "Öffnet die YouTube-Suche in Loewe Buddy", "red"),
    ;

    companion object {
        val DEFAULT_MAIN_KEYS: List<WidgetSlotFunction> = listOf(
            POWER_TOGGLE,
            MUTE_TOGGLE,
            VOLUME_DOWN,
            VOLUME_UP,
            AUDIO_ONLY,
        )

        fun fromId(raw: String?, fallback: WidgetSlotFunction): WidgetSlotFunction =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: fallback

        fun encodeKeyList(keys: List<WidgetSlotFunction>): String =
            keys.take(5).joinToString(",") { it.id }

        fun decodeKeyList(raw: String?): List<WidgetSlotFunction> {
            val parts = raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size < 5) return DEFAULT_MAIN_KEYS
            return List(5) { idx ->
                fromId(parts.getOrNull(idx), DEFAULT_MAIN_KEYS[idx])
            }
        }
    }
}

/**
 * App-weite Akzentfarbe für die gesamte Loewe-Buddy-Oberfläche (Menübänder, Kacheln,
 * Tabs, Schieberegler, Badges, Icons) sowie das Assist-Media-OLED-Display.
 */
enum class AssistOledAccent(
    val id: String,
    val label: String,
    val appAccentArgb: Long,
    val appContainerArgb: Long,
    val highlightArgb: Long,
) {
    ICE_BLUE("ice_blue", "Loewe Eisblau", 0xFF5BC5FFL, 0xFF102A3DL, 0xFF628EC4L),
    PLATINUM("platinum", "Platin-Weiß", 0xFFDCE5F0L, 0xFF222933L, 0xFF7D8B9BL),
    AMBER("amber", "Bernstein Warm", 0xFFE6AB3EL, 0xFF322510L, 0xFFC48636L),
    EMERALD("emerald", "Smaragd", 0xFF34B375L, 0xFF122C20L, 0xFF3E9A68L),
    RUBY("ruby", "Loewe Rubinrot", 0xFFE8525DL, 0xFF351418L, 0xFFB8404BL),
    COBALT("cobalt", "Saphir-Blau", 0xFF789BFFL, 0xFF152040L, 0xFF5572C9L),
    ;

    companion object {
        fun fromId(raw: String?): AssistOledAccent =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: ICE_BLUE
    }
}

/**
 * Frei belegbare Inhalts-Zeile für das virtuelle Assist-Media-OLED-Display
 * (direkt in der 1:1-Live-Vorschau austauschbar).
 */
enum class OledSlotItem(
    val id: String,
    val label: String,
    val category: String,
    val description: String,
    val previewSample: String,
) {
    SOURCE_OR_CHANNEL(
        "source_or_channel",
        "Sender / Aktive Quelle",
        "Programm & Medien",
        "Zeigt den aktiven TV-/Radiosender, DR+-Aufnahme oder DLNA-Stream",
        "Das Erste HD",
    ),
    NOW_PLAYING_TITLE(
        "now_playing_title",
        "Aktuelle Sendung / Radiotitel",
        "Programm & Medien",
        "Zeigt die laufende EPG-Sendung bzw. den aktuellen Musiktitel bei Radio/DLNA",
        "Tagesschau",
    ),
    NEXT_PROGRAM(
        "next_program",
        "Nächste Sendung (Danach)",
        "Programm & Medien",
        "Zeigt die nächste Sendung aus dem EPG inkl. Startzeit",
        "Danach: Tatort · 20:15",
    ),
    VOLUME_AND_MUTE(
        "volume_and_mute",
        "Lautstärke & Ton",
        "Audio & Status",
        "Zeigt die aktuelle TV-Lautstärke in % oder MUTE",
        "Lautstärke: 28%",
    ),
    PIP_AND_TIMERS(
        "pip_and_timers",
        "PIP, Aufnahme & Timer",
        "Audio & Status",
        "Zeigt aktiven PIP-Sender, ● DR+ Aufnahme oder geplante Timer",
        "PIP: ZDF HD · 1 Timer",
    ),
    DR_PLUS_STORAGE(
        "dr_plus_storage",
        "DR+ Festplatte (Speicher)",
        "System & Technik",
        "Zeigt den freien Speicherplatz der internen DR+-Festplatte",
        "DR+ 536 GB frei",
    ),
    NETWORK_LATENCY(
        "network_latency",
        "LAN-Ping & TV-IP",
        "System & Technik",
        "Zeigt die gemessene Netzwerk-Latenz oder IP-Adresse des TVs",
        "LAN: 12 ms",
    ),
    TV_MODEL_CHASSIS(
        "tv_model_chassis",
        "TV-Modell & Chassis",
        "System & Technik",
        "Zeigt Modellname und Chassis-Generation (z. B. SL420)",
        "Reference 85 · SL420",
    ),
    NONE(
        "none",
        "Zeile ausblenden",
        "Sonstiges",
        "Lässt diese Zeile im OLED leer für mehr Ruhe",
        "—",
    ),
    ;

    companion object {
        val DEFAULT_SLOTS: List<OledSlotItem> = listOf(
            SOURCE_OR_CHANNEL,
            NOW_PLAYING_TITLE,
            VOLUME_AND_MUTE,
        )

        val DEFAULT_SLOTS_EXTENDED: List<OledSlotItem> = listOf(
            SOURCE_OR_CHANNEL,
            NOW_PLAYING_TITLE,
            NEXT_PROGRAM,
            VOLUME_AND_MUTE,
            PIP_AND_TIMERS,
            DR_PLUS_STORAGE,
            NETWORK_LATENCY,
            TV_MODEL_CHASSIS,
        )

        fun fromId(raw: String?, fallback: OledSlotItem): OledSlotItem =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: fallback

        fun encodeSlots(slots: List<OledSlotItem>): String =
            slots.take(8).joinToString(",") { it.id }

        fun decodeSlots(raw: String?): List<OledSlotItem> {
            val parts = raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotBlank() }
            if (parts.isEmpty()) return DEFAULT_SLOTS_EXTENDED
            return List(8) { idx ->
                val defaultItem = DEFAULT_SLOTS_EXTENDED[idx]
                fromId(parts.getOrNull(idx), defaultItem)
            }
        }
    }
}

/**
 * Display-Größe des virtuellen Assist-Media-OLEDs:
 * - [COMPACT]: platzsparend (168 dp, bis zu 3 Zeilen)
 * - [ORIGINAL_ASSIST_MEDIA]: originale 1:1 Assist-Media-Höhe (~2× Höhe, 312 dp, bis zu 6 anpinnbare Zeilen & großes Cover)
 */
enum class OledDisplaySize(val id: String, val label: String, val description: String) {
    COMPACT(
        "compact",
        "Kompakt",
        "Platzsparende Höhe (bis zu 3 Zeilen) – mehr Tasten gleichzeitig im Blick",
    ),
    ORIGINAL_ASSIST_MEDIA(
        "original",
        "Original Assist Media (2× Höhe)",
        "Originale Display-Proportionen wie im Handbuch (bis zu 6 anpinnbare Zeilen & großes Cover)",
    ),
    ;

    companion object {
        fun fromId(raw: String?): OledDisplaySize =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: COMPACT
    }
}

/**
 * Anordnung des Cover-/Sendungsbilds bzw. Senderlogos im Assist-Media-OLED.
 */
enum class OledArtworkLayout(val id: String, val label: String, val description: String) {
    LEFT_COMPACT(
        "left_compact",
        "Links neben Text",
        "Kompaktes quadratisches Vorschaubild links, Textzeilen rechts daneben",
    ),
    CENTER_HERO(
        "center_hero",
        "Groß zentriert (Original)",
        "Großes zentriertes Cover/Sendungslogo in der Display-Mitte wie in der Assist-Media-Anleitung",
    ),
    ;

    companion object {
        fun fromId(raw: String?): OledArtworkLayout =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: LEFT_COMPACT
    }
}

/**
 * Vorschaubild-/Cover-Modus im virtuellen Assist-Media-OLED-Display.
 */
enum class OledArtworkMode(val id: String, val label: String, val description: String) {
    AUTO_COVER_OR_EPG(
        "auto_cover_epg",
        "EPG-Bild, Film- & Musik-Cover",
        "Zeigt im TV das EPG-Sendungsbild, bei Radio & DLNA das passende Musik-/Film-Cover, sonst Senderlogo bzw. Loewe-Medien-Icon",
    ),
    STATION_LOGO_ONLY(
        "station_logo",
        "Nur Senderlogo",
        "Zeigt kompakt das Senderlogo des aktiven TV-/Radiosenders",
    ),
    OFF(
        "off",
        "Aus (nur Text)",
        "Kein Vorschaubild – Textzeilen nutzen die gesamte OLED-Breite",
    ),
    ;

    companion object {
        fun fromId(raw: String?): OledArtworkMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: AUTO_COVER_OR_EPG
    }
}

/**
 * Fortschritts- / Lautstärkebalken unten im Assist-Media-OLED-Display.
 */
enum class OledBarMode(val id: String, val label: String, val description: String) {
    AUTO_PROGRESS_OR_VOLUME(
        "auto",
        "Fortschritt & Lautstärke",
        "Zeigt bei DR+/DLNA den Zeitbalken, sonst den TV-Lautstärkebalken",
    ),
    VOLUME_ONLY(
        "volume_only",
        "Nur Lautstärke",
        "Zeigt immer den aktuellen TV-Lautstärkebalken",
    ),
    PROGRESS_ONLY(
        "progress_only",
        "Nur Wiedergabe-Fortschritt",
        "Zeigt den Balken nur bei laufender DR+- oder DLNA-Wiedergabe",
    ),
    OFF(
        "off",
        "Aus",
        "Kein Balken im OLED-Display",
    ),
    ;

    companion object {
        fun fromId(raw: String?): OledBarMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: AUTO_PROGRESS_OR_VOLUME
    }
}

/**
 * Persistierte App-Einstellungen inkl. aller verwalteten Loewe TV-Profile.
 */
data class LoeweStoredSettings(
    val tvProfiles: List<LoeweTvProfile> = emptyList(),
    val activeTvId: String? = null,
    val tvIp: String = "",
    val clientId: String? = null,
    val deviceUuid: String = "",
    val deviceName: String = DEFAULT_DEVICE_NAME,
    val lastChassis: String = "",
    val lastMacAddress: String = "",
    val lastChannelListView: String = "",
    val experimentalTimerActionsEnabled: Boolean = false,
    val hideDiagnosticsUi: Boolean = false,
    val mobileRecordingEmail: String = "",
    val mobileRecordingPin: String = "",
    val epgCacheMaxChannels: Int = DEFAULT_EPG_MAX_CHANNELS,
    val epgCacheMaxMb: Int = DEFAULT_EPG_MAX_MB,
    val epgCacheHours: Int = DEFAULT_EPG_CACHE_HOURS,
    val epgSource: LoeweEpgSource = LoeweEpgSource.AUTO,
    val uiScaleFactor: Float = DEFAULT_UI_SCALE,
    val appLanguage: LoeweAppLanguage = LoeweAppLanguage.DE,
    val dlnaDmsName: String = "",
    val hideTvAppsSection: Boolean = false,
    val hiddenTvAppIds: Set<String> = emptySet(),
    val assistSkin: AssistSkinMode = AssistSkinMode.CLASSIC_ASSIST,
    val assistOledContent: AssistOledContent = AssistOledContent.TV_STATUS,
    val assistOledAccent: AssistOledAccent = AssistOledAccent.ICE_BLUE,
    val assistOledSlots: List<OledSlotItem> = OledSlotItem.DEFAULT_SLOTS_EXTENDED,
    val assistOledArtworkMode: OledArtworkMode = OledArtworkMode.AUTO_COVER_OR_EPG,
    val assistOledArtworkLayout: OledArtworkLayout = OledArtworkLayout.LEFT_COMPACT,
    val assistOledDisplaySize: OledDisplaySize = OledDisplaySize.COMPACT,
    val assistOledGrowCoverOnHiddenRows: Boolean = true,
    val assistOledBarMode: OledBarMode = OledBarMode.AUTO_PROGRESS_OR_VOLUME,
    val assistOledShowEpg: Boolean = true,
    val assistOledShowVolumeBar: Boolean = true,
    val assistOledShowClockAndBattery: Boolean = true,
    val assistOledShowNetworkInfo: Boolean = true,
    val assistOledSeasonsEnabled: Boolean = true,
    val cecStbInputKey: Int = LoeweRCKeys.HDMI1,
    val cecVideoInputKey: Int = LoeweRCKeys.HDMI2,
    val customWebApps: List<CustomWebApp> = emptyList(),
    val disclaimerAccepted: Boolean = false,
    val audioOnlyMode: AudioOnlyMode = AudioOnlyMode.TV_SCREEN_OFF_MENU,
    val audioOnlyMacroCsv: String = AudioOnlyMode.DEFAULT_MACRO_CSV,
    val widgetFav1Name: String = "",
    val widgetFav1Locator: String = "",
    val widgetFav2Name: String = "",
    val widgetFav2Locator: String = "",
    val widgetLayoutMode: WidgetLayoutMode = WidgetLayoutMode.EXTENDED,
    val widgetMainKeys: List<WidgetSlotFunction> = WidgetSlotFunction.DEFAULT_MAIN_KEYS,
    val widgetSlot1: WidgetSlotFunction = WidgetSlotFunction.FAV_1,
    val widgetSlot2: WidgetSlotFunction = WidgetSlotFunction.TV_EPG,
    val restApiEnabled: Boolean = false,
    val restApiPort: Int = DEFAULT_REST_API_PORT,
    val restApiToken: String = "",
    val uiVisualStyle: UiVisualStyle = UiVisualStyle.BUDDY,
    val secretOptionsUnlocked: Boolean = false,
    val showLoeweBrandWordmark: Boolean = false,
    val lastDlnaServerKey: String = "",
) {
    val activeTv: LoeweTvProfile?
        get() = tvProfiles.firstOrNull { it.id == activeTvId } ?: tvProfiles.firstOrNull()

    val effectiveTvIp: String
        get() = activeTv?.ip?.ifBlank { tvIp } ?: tvIp

    val effectiveClientId: String?
        get() = activeTv?.clientId ?: clientId

    val effectiveChassis: String
        get() = activeTv?.chassis?.ifBlank { lastChassis } ?: lastChassis

    val effectiveMacAddress: String
        get() = activeTv?.macAddress?.ifBlank { lastMacAddress } ?: lastMacAddress

    val effectiveLastChannelListView: String
        get() = activeTv?.lastChannelListView?.ifBlank { lastChannelListView } ?: lastChannelListView

    val effectiveMobileRecordingEmail: String
        get() = activeTv?.mobileRecordingEmail?.ifBlank { mobileRecordingEmail } ?: mobileRecordingEmail

    val effectiveMobileRecordingPin: String
        get() = activeTv?.mobileRecordingPin?.ifBlank { mobileRecordingPin } ?: mobileRecordingPin

    val isPaired: Boolean
        get() = !effectiveClientId.isNullOrBlank()

    companion object {
        const val DEFAULT_DEVICE_NAME: String = "Loewe Buddy Android"
        const val DEFAULT_EPG_MAX_CHANNELS: Int = 30
        const val MAX_EPG_CHANNELS: Int = 1_000
        const val DEFAULT_EPG_MAX_MB: Int = 15
        const val MAX_EPG_CACHE_MB: Int = 250
        const val DEFAULT_EPG_CACHE_HOURS: Int = 24
        /** 336 h (14 Tage) steht für „Maximale Zeitvorschau des EPG-Anbieters“ (unbegrenzte Zukunft). */
        const val EPG_HOURS_PROVIDER_MAX: Int = 336
        const val DEFAULT_UI_SCALE: Float = 1.0f
        const val DEFAULT_REST_API_PORT: Int = 8095
    }
}

/**
 * Abstraktion für Persistenz (erleichtert Unit-Tests des ViewModels).
 */
interface LoewePreferencesStore {
    val settingsFlow: Flow<LoeweStoredSettings>
    suspend fun ensureDeviceUuid(): String
    suspend fun saveTvIp(tvIp: String)
    suspend fun saveClientId(clientId: String?)
    suspend fun saveDeviceName(deviceName: String)
    suspend fun saveLastDeviceMetadata(
        chassis: String,
        macAddress: String,
        swVersion: String = "",
        modelName: String = "",
        articleNumber: String = "",
        serialNumber: String = "",
        macAddressWlan: String = "",
        networkConnectionType: String = "",
    )
    suspend fun setExperimentalTimerActionsEnabled(enabled: Boolean)
    suspend fun setHideDiagnosticsUi(hidden: Boolean)
    suspend fun saveLastChannelListView(viewId: String)
    suspend fun saveMobileRecordingConfig(email: String, pin: String)
    suspend fun saveEpgCacheLimits(maxChannels: Int, maxMb: Int, hours: Int)
    suspend fun saveEpgSource(source: LoeweEpgSource)
    suspend fun saveUiScaleFactor(scale: Float)
    suspend fun saveAppLanguage(language: LoeweAppLanguage)
    suspend fun saveDlnaDmsName(name: String) {}
    suspend fun setHideTvAppsSection(hidden: Boolean) {}
    suspend fun setHiddenTvAppIds(ids: Set<String>) {}
    suspend fun saveYouTubeScreenId(screenId: String) {}
    suspend fun saveAssistSkin(skin: AssistSkinMode) {}
    suspend fun saveAssistOledContent(content: AssistOledContent) {}
    suspend fun saveAssistOledSeasonsEnabled(enabled: Boolean) {}
    suspend fun saveAppAccentColor(accent: AssistOledAccent) {}
    suspend fun saveAssistOledSlotConfig(
        slots: List<OledSlotItem>,
        artworkMode: OledArtworkMode,
        artworkLayout: OledArtworkLayout,
        displaySize: OledDisplaySize,
        growCoverOnHiddenRows: Boolean,
        barMode: OledBarMode,
        showClockAndBattery: Boolean,
    ) {}
    suspend fun saveAssistOledDisplayConfig(
        content: AssistOledContent,
        accent: AssistOledAccent,
        showEpg: Boolean,
        showVolumeBar: Boolean,
        showClockAndBattery: Boolean,
        showNetworkInfo: Boolean,
    ) {}
    suspend fun saveCecInputMapping(stbInputKey: Int, videoInputKey: Int) {}
    suspend fun saveCustomWebApps(apps: List<CustomWebApp>) {}
    suspend fun setDisclaimerAccepted(accepted: Boolean) {}
    suspend fun saveAudioOnlyConfig(mode: AudioOnlyMode, macroCsv: String) {}
    suspend fun saveWidgetFavorites(fav1Name: String, fav1Locator: String, fav2Name: String, fav2Locator: String) {}
    suspend fun saveWidgetConfig(
        layoutMode: WidgetLayoutMode,
        slot1: WidgetSlotFunction,
        slot2: WidgetSlotFunction,
        mainKeys: List<WidgetSlotFunction> = WidgetSlotFunction.DEFAULT_MAIN_KEYS,
    ) {}
    suspend fun saveRestApiConfig(enabled: Boolean, port: Int, token: String) {}
    suspend fun saveUiVisualStyle(style: UiVisualStyle) {}
    suspend fun saveSecretOptions(unlocked: Boolean, showLoeweBrandWordmark: Boolean) {}
    suspend fun saveLastDlnaServerKey(serverKey: String) {}
    suspend fun saveTvSingleSatTuner(profileId: String, singleSatTunerOnly: Boolean?) {}
    suspend fun resetAllSettings() {}
    suspend fun clearPairing()

    // Multi-TV-Verwaltung
    suspend fun upsertTvProfile(profile: LoeweTvProfile, setActive: Boolean = true): LoeweTvProfile
    suspend fun selectActiveTv(profileId: String)
    suspend fun deleteTvProfile(profileId: String)
    suspend fun updateActiveTransport(protocol: LoeweHttpProtocol, soapNamespace: String)
}

/**
 * Jetpack-DataStore-Implementierung mit nahtloser Multi-TV-Verwaltung und
 * automatischer Migration bestehender Einzel-TV-Daten.
 */
class LoewePreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val uuidGenerator: () -> String = { UUID.randomUUID().toString() },
    private val mirrorFile: File? = null,
) : LoewePreferencesStore {

    constructor(context: Context) : this(
        dataStore = context.applicationContext.loeweRemoteDataStore,
        mirrorFile = File(context.applicationContext.filesDir, "loewe_settings_mirror_v1.json"),
    )

    override val settingsFlow: Flow<LoeweStoredSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val legacyIp = prefs[KEY_TV_IP].orEmpty()
            val legacyClientId = prefs[KEY_CLIENT_ID]?.takeIf { it.isNotBlank() }
            val legacyChassis = prefs[KEY_LAST_CHASSIS].orEmpty()
            val legacyMac = prefs[KEY_LAST_MAC_ADDRESS].orEmpty()

            var profiles = TvProfileCodec.decodeList(prefs[KEY_TV_PROFILES].orEmpty())
            var activeId = prefs[KEY_ACTIVE_TV_ID]?.takeIf { it.isNotBlank() }

            // Automatische Migration bestehender Einzel-TV-Daten (z. B. bereits gekoppelter SL420)
            if (profiles.isEmpty() && legacyIp.isNotBlank()) {
                val migrated = LoeweTvProfile(
                    id = MIGRATED_DEFAULT_ID,
                    name = legacyChassis.ifBlank { "Wohnzimmer" },
                    ip = legacyIp,
                    clientId = legacyClientId,
                    chassis = legacyChassis,
                    macAddress = legacyMac,
                )
                profiles = listOf(migrated)
                activeId = migrated.id
            }

            val active = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
            LoeweStoredSettings(
                tvProfiles = profiles,
                activeTvId = active?.id,
                tvIp = active?.ip ?: legacyIp,
                clientId = active?.clientId ?: legacyClientId,
                deviceUuid = prefs[KEY_DEVICE_UUID].orEmpty(),
                deviceName = prefs[KEY_DEVICE_NAME].orEmpty()
                    .ifBlank { LoeweStoredSettings.DEFAULT_DEVICE_NAME },
                lastChassis = active?.chassis?.ifBlank { legacyChassis } ?: legacyChassis,
                lastMacAddress = active?.macAddress?.ifBlank { legacyMac } ?: legacyMac,
                lastChannelListView = active?.lastChannelListView?.ifBlank { prefs[KEY_LAST_CHANNEL_LIST_VIEW].orEmpty() }
                    ?: prefs[KEY_LAST_CHANNEL_LIST_VIEW].orEmpty(),
                experimentalTimerActionsEnabled = prefs[KEY_EXPERIMENTAL_TIMER_ACTIONS] ?: false,
                hideDiagnosticsUi = prefs[KEY_HIDE_DIAGNOSTICS_UI] ?: false,
                mobileRecordingEmail = prefs[KEY_MOBILE_RECORDING_EMAIL].orEmpty(),
                mobileRecordingPin = prefs[KEY_MOBILE_RECORDING_PIN].orEmpty(),
                epgCacheMaxChannels = (prefs[KEY_EPG_MAX_CHANNELS] ?: LoeweStoredSettings.DEFAULT_EPG_MAX_CHANNELS)
                    .coerceIn(5, LoeweStoredSettings.MAX_EPG_CHANNELS),
                epgCacheMaxMb = (prefs[KEY_EPG_MAX_MB] ?: LoeweStoredSettings.DEFAULT_EPG_MAX_MB)
                    .coerceIn(1, LoeweStoredSettings.MAX_EPG_CACHE_MB),
                epgCacheHours = (prefs[KEY_EPG_CACHE_HOURS] ?: LoeweStoredSettings.DEFAULT_EPG_CACHE_HOURS)
                    .coerceIn(6, LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX),
                epgSource = LoeweEpgSource.fromId(prefs[KEY_EPG_SOURCE]),
                uiScaleFactor = (prefs[KEY_UI_SCALE] ?: LoeweStoredSettings.DEFAULT_UI_SCALE)
                    .coerceIn(0.80f, 1.35f),
                appLanguage = LoeweAppLanguage.fromCode(prefs[KEY_APP_LANGUAGE]),
                dlnaDmsName = prefs[KEY_DLNA_DMS_NAME].orEmpty(),
                hideTvAppsSection = prefs[KEY_HIDE_TV_APPS_SECTION] ?: false,
                hiddenTvAppIds = prefs[KEY_HIDDEN_TV_APP_IDS]
                    .orEmpty()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .toSet(),
                assistSkin = AssistSkinMode.fromId(prefs[KEY_ASSIST_SKIN]),
                assistOledContent = AssistOledContent.fromId(prefs[KEY_ASSIST_OLED_CONTENT]),
                assistOledAccent = AssistOledAccent.fromId(prefs[KEY_ASSIST_OLED_ACCENT]),
                assistOledSlots = OledSlotItem.decodeSlots(prefs[KEY_ASSIST_OLED_SLOTS]),
                assistOledArtworkMode = OledArtworkMode.fromId(prefs[KEY_ASSIST_OLED_ARTWORK_MODE]),
                assistOledArtworkLayout = OledArtworkLayout.fromId(prefs[KEY_ASSIST_OLED_ARTWORK_LAYOUT]),
                assistOledDisplaySize = OledDisplaySize.fromId(prefs[KEY_ASSIST_OLED_DISPLAY_SIZE]),
                assistOledGrowCoverOnHiddenRows = prefs[KEY_ASSIST_OLED_GROW_COVER_HIDDEN] ?: true,
                assistOledBarMode = OledBarMode.fromId(prefs[KEY_ASSIST_OLED_BAR_MODE]),
                assistOledShowEpg = prefs[KEY_ASSIST_OLED_SHOW_EPG] ?: true,
                assistOledShowVolumeBar = prefs[KEY_ASSIST_OLED_SHOW_VOLUME_BAR] ?: true,
                assistOledShowClockAndBattery = prefs[KEY_ASSIST_OLED_SHOW_CLOCK_BATTERY] ?: true,
                assistOledShowNetworkInfo = prefs[KEY_ASSIST_OLED_SHOW_NETWORK] ?: true,
                assistOledSeasonsEnabled = prefs[KEY_ASSIST_OLED_SEASONS_ENABLED] ?: true,
                cecStbInputKey = prefs[KEY_CEC_STB_INPUT_KEY] ?: LoeweRCKeys.HDMI1,
                cecVideoInputKey = prefs[KEY_CEC_VIDEO_INPUT_KEY] ?: LoeweRCKeys.HDMI2,
                customWebApps = CustomWebAppCodec.decodeList(prefs[KEY_CUSTOM_WEB_APPS].orEmpty()),
                disclaimerAccepted = prefs[KEY_DISCLAIMER_ACCEPTED] ?: false,
                audioOnlyMode = AudioOnlyMode.fromId(prefs[KEY_AUDIO_ONLY_MODE]),
                audioOnlyMacroCsv = prefs[KEY_AUDIO_ONLY_MACRO_CSV].orEmpty().ifBlank { AudioOnlyMode.DEFAULT_MACRO_CSV },
                widgetFav1Name = prefs[KEY_WIDGET_FAV1_NAME].orEmpty(),
                widgetFav1Locator = prefs[KEY_WIDGET_FAV1_LOCATOR].orEmpty(),
                widgetFav2Name = prefs[KEY_WIDGET_FAV2_NAME].orEmpty(),
                widgetFav2Locator = prefs[KEY_WIDGET_FAV2_LOCATOR].orEmpty(),
                widgetLayoutMode = WidgetLayoutMode.fromId(prefs[KEY_WIDGET_LAYOUT_MODE]),
                widgetMainKeys = WidgetSlotFunction.decodeKeyList(prefs[KEY_WIDGET_MAIN_KEYS]),
                widgetSlot1 = WidgetSlotFunction.fromId(prefs[KEY_WIDGET_SLOT1], WidgetSlotFunction.FAV_1),
                widgetSlot2 = WidgetSlotFunction.fromId(prefs[KEY_WIDGET_SLOT2], WidgetSlotFunction.TV_EPG),
                restApiEnabled = prefs[KEY_REST_API_ENABLED] ?: false,
                restApiPort = (prefs[KEY_REST_API_PORT] ?: LoeweStoredSettings.DEFAULT_REST_API_PORT).coerceIn(1024, 65535),
                restApiToken = prefs[KEY_REST_API_TOKEN].orEmpty(),
                uiVisualStyle = UiVisualStyle.fromId(prefs[KEY_UI_VISUAL_STYLE]),
                secretOptionsUnlocked = prefs[KEY_SECRET_OPTIONS_UNLOCKED] ?: false,
                showLoeweBrandWordmark = prefs[KEY_SHOW_LOEWE_BRAND_WORDMARK] ?: false,
                lastDlnaServerKey = prefs[KEY_LAST_DLNA_SERVER_KEY].orEmpty(),
            ).let { loaded ->
                // Redundante Notfall-Wiederherstellung bei Versionssprüngen / DataStore-Korruption:
                // Wenn DataStore leer ist, aber eine Spiegeldatei existiert, Profile & Basisdaten retten!
                if (loaded.tvProfiles.isEmpty() && loaded.tvIp.isBlank() && !loaded.disclaimerAccepted) {
                    loadMirrorFallback()?.takeIf { it.tvProfiles.isNotEmpty() || it.disclaimerAccepted } ?: loaded
                } else {
                    persistMirrorSnapshot(loaded)
                    loaded
                }
            }
        }

    override suspend fun ensureDeviceUuid(): String {
        val current = settingsFlow.first().deviceUuid
        if (current.isNotBlank()) return current

        var resolvedUuid = ""
        dataStore.edit { prefs ->
            val existing = prefs[KEY_DEVICE_UUID]
            if (!existing.isNullOrBlank()) {
                resolvedUuid = existing
            } else {
                resolvedUuid = uuidGenerator()
                prefs[KEY_DEVICE_UUID] = resolvedUuid
            }
        }
        return resolvedUuid
    }

    override suspend fun saveTvIp(tvIp: String) {
        val normalized = tvIp.trim()
        dataStore.edit { prefs ->
            prefs[KEY_TV_IP] = normalized
            val profiles = loadOrMigrateProfiles(prefs).toMutableList()
            val activeId = prefs[KEY_ACTIVE_TV_ID]
            val idx = profiles.indexOfFirst { it.id == activeId }.takeIf { it >= 0 }
                ?: if (profiles.isNotEmpty()) 0 else -1
            if (idx >= 0) {
                profiles[idx] = profiles[idx].copy(ip = normalized)
                prefs[KEY_ACTIVE_TV_ID] = profiles[idx].id
            } else if (normalized.isNotEmpty()) {
                val created = LoeweTvProfile(id = uuidGenerator(), name = "Loewe TV", ip = normalized)
                profiles.add(created)
                prefs[KEY_ACTIVE_TV_ID] = created.id
            }
            prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
        }
    }

    override suspend fun saveClientId(clientId: String?) {
        val normalized = clientId?.trim().orEmpty().ifBlank { null }
        dataStore.edit { prefs ->
            if (normalized == null) {
                prefs.remove(KEY_CLIENT_ID)
            } else {
                prefs[KEY_CLIENT_ID] = normalized
            }
            updateActiveProfileInPrefs(prefs) { it.copy(clientId = normalized) }
        }
    }

    override suspend fun saveDeviceName(deviceName: String) {
        val normalized = deviceName.trim().ifBlank { LoeweStoredSettings.DEFAULT_DEVICE_NAME }
        dataStore.edit { prefs ->
            prefs[KEY_DEVICE_NAME] = normalized
        }
    }

    override suspend fun saveLastDeviceMetadata(
        chassis: String,
        macAddress: String,
        swVersion: String,
        modelName: String,
        articleNumber: String,
        serialNumber: String,
        macAddressWlan: String,
        networkConnectionType: String,
    ) {
        dataStore.edit { prefs ->
            if (chassis.isNotBlank()) prefs[KEY_LAST_CHASSIS] = chassis.trim()
            if (macAddress.isNotBlank()) prefs[KEY_LAST_MAC_ADDRESS] = macAddress.trim()
            updateActiveProfileInPrefs(prefs) { current ->
                val resolvedModel = cleanTvDisplayName(modelName).ifBlank { cleanTvDisplayName(current.modelName) }
                val cleanExistingSerial = current.serialNumber.takeUnless { isSyntheticUpnpSerial(it) }.orEmpty()
                val cleanIncomingSerial = serialNumber.trim().takeUnless { isSyntheticUpnpSerial(it) }.orEmpty()
                val cleanExistingArticle = current.articleNumber.takeUnless { isSyntheticArticleNumber(it) }.orEmpty()
                val cleanIncomingArticle = articleNumber.trim().takeUnless { isSyntheticArticleNumber(it) }.orEmpty()
                val currentNameClean = cleanTvDisplayName(current.name)
                val currentNameIsGeneric = currentNameClean.isBlank() ||
                    currentNameClean.equals("Loewe TV", ignoreCase = true) ||
                    currentNameClean.contains("DR+ Server", ignoreCase = true) ||
                    currentNameClean.contains("Multiroom", ignoreCase = true) ||
                    currentNameClean.matches(Regex("^Loewe\\s*\\([0-9.]+\\)$", RegexOption.IGNORE_CASE)) ||
                    currentNameClean.matches(Regex("^SL\\d{3}[A-Z]?$", RegexOption.IGNORE_CASE))
                current.copy(
                    name = if (currentNameIsGeneric && resolvedModel.isNotBlank()) resolvedModel else currentNameClean.ifBlank { current.name },
                    chassis = chassis.trim().ifBlank { current.chassis },
                    macAddress = macAddress.trim().ifBlank { current.macAddress },
                    macAddressWlan = macAddressWlan.trim().ifBlank { current.macAddressWlan },
                    networkConnectionType = networkConnectionType.trim().ifBlank { current.networkConnectionType },
                    swVersion = swVersion.trim().ifBlank { current.swVersion },
                    modelName = resolvedModel,
                    articleNumber = cleanIncomingArticle.ifBlank { cleanExistingArticle },
                    serialNumber = cleanIncomingSerial.ifBlank { cleanExistingSerial },
                )
            }
        }
    }

    override suspend fun setExperimentalTimerActionsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_EXPERIMENTAL_TIMER_ACTIONS] = enabled
        }
    }

    override suspend fun clearPairing() {
        saveClientId(null)
    }

    override suspend fun upsertTvProfile(profile: LoeweTvProfile, setActive: Boolean): LoeweTvProfile {
        val cleanProfile = profile.copy(
            id = profile.id.ifBlank { uuidGenerator() },
            name = profile.name.trim().ifBlank { profile.chassis.ifBlank { profile.ip.ifBlank { "Loewe TV" } } },
            ip = profile.ip.trim(),
        )
        dataStore.edit { prefs ->
            val profiles = loadOrMigrateProfiles(prefs).toMutableList()
            val byId = profiles.indexOfFirst { it.id == cleanProfile.id }
            val byIp = if (byId < 0 && cleanProfile.ip.isNotBlank()) {
                profiles.indexOfFirst { it.ip.equals(cleanProfile.ip, ignoreCase = true) }
            } else {
                -1
            }
            val targetIdx = if (byId >= 0) byId else byIp
            val finalProfile = if (targetIdx >= 0) {
                val existing = profiles[targetIdx]
                cleanProfile.copy(
                    id = existing.id,
                    clientId = cleanProfile.clientId ?: existing.clientId,
                    chassis = cleanProfile.chassis.ifBlank { existing.chassis },
                    swVersion = cleanProfile.swVersion.ifBlank { existing.swVersion },
                    macAddress = cleanProfile.macAddress.ifBlank { existing.macAddress },
                    modelName = cleanProfile.modelName.ifBlank { existing.modelName },
                    articleNumber = cleanProfile.articleNumber.ifBlank { existing.articleNumber },
                    serialNumber = cleanProfile.serialNumber.ifBlank {
                        existing.serialNumber.takeUnless { isSyntheticUpnpSerial(it) }.orEmpty()
                    },
                    macAddressWlan = cleanProfile.macAddressWlan.ifBlank { existing.macAddressWlan },
                    networkConnectionType = cleanProfile.networkConnectionType.ifBlank { existing.networkConnectionType },
                    singleSatTunerOnly = cleanProfile.singleSatTunerOnly ?: existing.singleSatTunerOnly,
                ).also { profiles[targetIdx] = it }
            } else {
                cleanProfile.also { profiles.add(it) }
            }

            prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
            if (setActive || prefs[KEY_ACTIVE_TV_ID].isNullOrBlank()) {
                prefs[KEY_ACTIVE_TV_ID] = finalProfile.id
                syncLegacyMirror(prefs, finalProfile)
            }
        }
        return cleanProfile
    }

    override suspend fun selectActiveTv(profileId: String) {
        dataStore.edit { prefs ->
            val profiles = loadOrMigrateProfiles(prefs)
            val chosen = profiles.firstOrNull { it.id == profileId } ?: return@edit
            prefs[KEY_ACTIVE_TV_ID] = chosen.id
            prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
            syncLegacyMirror(prefs, chosen)
        }
    }

    override suspend fun deleteTvProfile(profileId: String) {
        dataStore.edit { prefs ->
            val profiles = loadOrMigrateProfiles(prefs).filterNot { it.id == profileId }
            prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
            val currentActive = prefs[KEY_ACTIVE_TV_ID]
            if (currentActive == profileId || profiles.none { it.id == currentActive }) {
                val fallback = profiles.firstOrNull()
                if (fallback != null) {
                    prefs[KEY_ACTIVE_TV_ID] = fallback.id
                    syncLegacyMirror(prefs, fallback)
                } else {
                    prefs.remove(KEY_ACTIVE_TV_ID)
                    prefs.remove(KEY_TV_IP)
                    prefs.remove(KEY_CLIENT_ID)
                    prefs.remove(KEY_LAST_CHASSIS)
                    prefs.remove(KEY_LAST_MAC_ADDRESS)
                }
            }
        }
    }

    override suspend fun updateActiveTransport(protocol: LoeweHttpProtocol, soapNamespace: String) {
        dataStore.edit { prefs ->
            updateActiveProfileInPrefs(prefs) {
                it.copy(
                    httpProtocol = protocol,
                    soapNamespace = soapNamespace.trim().ifBlank { LoeweSoapConfig.DEFAULT_SOAP_NAMESPACE },
                )
            }
        }
    }

    private fun loadOrMigrateProfiles(prefs: androidx.datastore.preferences.core.MutablePreferences): List<LoeweTvProfile> {
        val decoded = TvProfileCodec.decodeList(prefs[KEY_TV_PROFILES].orEmpty())
        if (decoded.isNotEmpty()) return decoded
        val legacyIp = prefs[KEY_TV_IP].orEmpty()
        if (legacyIp.isBlank()) return emptyList()
        return listOf(
            LoeweTvProfile(
                id = MIGRATED_DEFAULT_ID,
                name = prefs[KEY_LAST_CHASSIS].orEmpty().ifBlank { "Wohnzimmer" },
                ip = legacyIp,
                clientId = prefs[KEY_CLIENT_ID]?.takeIf { it.isNotBlank() },
                chassis = prefs[KEY_LAST_CHASSIS].orEmpty(),
                macAddress = prefs[KEY_LAST_MAC_ADDRESS].orEmpty(),
            ),
        )
    }

    private fun updateActiveProfileInPrefs(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        transform: (LoeweTvProfile) -> LoeweTvProfile,
    ) {
        val profiles = loadOrMigrateProfiles(prefs).toMutableList()
        if (profiles.isEmpty()) return
        val activeId = prefs[KEY_ACTIVE_TV_ID]
        val idx = profiles.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
        val updated = transform(profiles[idx])
        profiles[idx] = updated
        prefs[KEY_ACTIVE_TV_ID] = updated.id
        prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
        syncLegacyMirror(prefs, updated)
    }

    private fun syncLegacyMirror(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        profile: LoeweTvProfile,
    ) {
        prefs[KEY_TV_IP] = profile.ip
        if (profile.clientId.isNullOrBlank()) {
            prefs.remove(KEY_CLIENT_ID)
        } else {
            prefs[KEY_CLIENT_ID] = profile.clientId
        }
        prefs[KEY_LAST_CHASSIS] = profile.chassis
        prefs[KEY_LAST_MAC_ADDRESS] = profile.macAddress
        if (profile.lastChannelListView.isNotBlank()) {
            prefs[KEY_LAST_CHANNEL_LIST_VIEW] = profile.lastChannelListView
        }
    }

    override suspend fun setHideDiagnosticsUi(hidden: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_HIDE_DIAGNOSTICS_UI] = hidden
        }
    }

    override suspend fun saveLastChannelListView(viewId: String) {
        val clean = viewId.trim()
        dataStore.edit { prefs ->
            prefs[KEY_LAST_CHANNEL_LIST_VIEW] = clean
            val profiles = loadOrMigrateProfiles(prefs).toMutableList()
            val activeId = prefs[KEY_ACTIVE_TV_ID]
            val idx = profiles.indexOfFirst { it.id == activeId }.takeIf { it >= 0 }
                ?: if (profiles.isNotEmpty()) 0 else -1
            if (idx >= 0) {
                profiles[idx] = profiles[idx].copy(lastChannelListView = clean)
                prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
            }
        }
    }

    override suspend fun saveMobileRecordingConfig(email: String, pin: String) {
        val cleanEmail = email.trim()
        val cleanPin = pin.trim().filter { it.isDigit() }.take(8)
        dataStore.edit { prefs ->
            prefs[KEY_MOBILE_RECORDING_EMAIL] = cleanEmail
            prefs[KEY_MOBILE_RECORDING_PIN] = cleanPin
            val profiles = loadOrMigrateProfiles(prefs).toMutableList()
            val activeId = prefs[KEY_ACTIVE_TV_ID]
            val idx = profiles.indexOfFirst { it.id == activeId }.takeIf { it >= 0 }
                ?: if (profiles.isNotEmpty()) 0 else -1
            if (idx >= 0) {
                profiles[idx] = profiles[idx].copy(
                    mobileRecordingEmail = cleanEmail,
                    mobileRecordingPin = cleanPin,
                )
                prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
            }
        }
    }

    override suspend fun saveEpgCacheLimits(maxChannels: Int, maxMb: Int, hours: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_EPG_MAX_CHANNELS] = maxChannels.coerceIn(5, LoeweStoredSettings.MAX_EPG_CHANNELS)
            prefs[KEY_EPG_MAX_MB] = maxMb.coerceIn(1, LoeweStoredSettings.MAX_EPG_CACHE_MB)
            prefs[KEY_EPG_CACHE_HOURS] = hours.coerceIn(6, LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX)
        }
    }

    override suspend fun saveEpgSource(source: LoeweEpgSource) {
        dataStore.edit { prefs ->
            prefs[KEY_EPG_SOURCE] = source.id
        }
    }

    override suspend fun saveUiScaleFactor(scale: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_UI_SCALE] = scale.coerceIn(0.80f, 1.35f)
        }
    }

    override suspend fun saveAppLanguage(language: LoeweAppLanguage) {
        dataStore.edit { prefs ->
            prefs[KEY_APP_LANGUAGE] = language.code
        }
    }

    override suspend fun saveDlnaDmsName(name: String) {
        dataStore.edit { prefs ->
            prefs[KEY_DLNA_DMS_NAME] = name.trim()
        }
    }

    override suspend fun setHideTvAppsSection(hidden: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_HIDE_TV_APPS_SECTION] = hidden
        }
    }

    override suspend fun setHiddenTvAppIds(ids: Set<String>) {
        val encoded = ids.map { it.trim() }.filter { it.isNotBlank() }.sorted().joinToString(",")
        dataStore.edit { prefs ->
            prefs[KEY_HIDDEN_TV_APP_IDS] = encoded
        }
    }

    override suspend fun saveYouTubeScreenId(screenId: String) {
        val clean = screenId.trim()
        if (clean.isBlank()) return
        dataStore.edit { prefs ->
            updateActiveProfileInPrefs(prefs) { it.copy(youtubeScreenId = clean) }
        }
    }

    override suspend fun saveAssistSkin(skin: AssistSkinMode) {
        dataStore.edit { prefs ->
            prefs[KEY_ASSIST_SKIN] = skin.id
        }
    }

    override suspend fun saveAssistOledContent(content: AssistOledContent) {
        dataStore.edit { prefs ->
            prefs[KEY_ASSIST_OLED_CONTENT] = content.id
        }
    }

    override suspend fun saveAssistOledSeasonsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ASSIST_OLED_SEASONS_ENABLED] = enabled
        }
    }

    override suspend fun saveCecInputMapping(stbInputKey: Int, videoInputKey: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_CEC_STB_INPUT_KEY] = stbInputKey
            prefs[KEY_CEC_VIDEO_INPUT_KEY] = videoInputKey
        }
    }

    override suspend fun saveCustomWebApps(apps: List<CustomWebApp>) {
        dataStore.edit { prefs ->
            prefs[KEY_CUSTOM_WEB_APPS] = CustomWebAppCodec.encodeList(apps)
        }
    }

    override suspend fun setDisclaimerAccepted(accepted: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DISCLAIMER_ACCEPTED] = accepted
        }
    }

    override suspend fun saveAudioOnlyConfig(mode: AudioOnlyMode, macroCsv: String) {
        dataStore.edit { prefs ->
            prefs[KEY_AUDIO_ONLY_MODE] = mode.id
            prefs[KEY_AUDIO_ONLY_MACRO_CSV] = macroCsv.trim().ifBlank { AudioOnlyMode.DEFAULT_MACRO_CSV }
        }
    }

    override suspend fun saveWidgetFavorites(
        fav1Name: String,
        fav1Locator: String,
        fav2Name: String,
        fav2Locator: String,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_WIDGET_FAV1_NAME] = fav1Name.trim()
            prefs[KEY_WIDGET_FAV1_LOCATOR] = fav1Locator.trim()
            prefs[KEY_WIDGET_FAV2_NAME] = fav2Name.trim()
            prefs[KEY_WIDGET_FAV2_LOCATOR] = fav2Locator.trim()
        }
    }

    override suspend fun saveAppAccentColor(accent: AssistOledAccent) {
        dataStore.edit { prefs ->
            prefs[KEY_ASSIST_OLED_ACCENT] = accent.id
        }
    }

    override suspend fun saveAssistOledSlotConfig(
        slots: List<OledSlotItem>,
        artworkMode: OledArtworkMode,
        artworkLayout: OledArtworkLayout,
        displaySize: OledDisplaySize,
        growCoverOnHiddenRows: Boolean,
        barMode: OledBarMode,
        showClockAndBattery: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_ASSIST_OLED_SLOTS] = OledSlotItem.encodeSlots(slots)
            prefs[KEY_ASSIST_OLED_ARTWORK_MODE] = artworkMode.id
            prefs[KEY_ASSIST_OLED_ARTWORK_LAYOUT] = artworkLayout.id
            prefs[KEY_ASSIST_OLED_DISPLAY_SIZE] = displaySize.id
            prefs[KEY_ASSIST_OLED_GROW_COVER_HIDDEN] = growCoverOnHiddenRows
            prefs[KEY_ASSIST_OLED_BAR_MODE] = barMode.id
            prefs[KEY_ASSIST_OLED_SHOW_CLOCK_BATTERY] = showClockAndBattery
        }
    }

    override suspend fun saveAssistOledDisplayConfig(
        content: AssistOledContent,
        accent: AssistOledAccent,
        showEpg: Boolean,
        showVolumeBar: Boolean,
        showClockAndBattery: Boolean,
        showNetworkInfo: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_ASSIST_OLED_CONTENT] = content.id
            prefs[KEY_ASSIST_OLED_ACCENT] = accent.id
            prefs[KEY_ASSIST_OLED_SHOW_EPG] = showEpg
            prefs[KEY_ASSIST_OLED_SHOW_VOLUME_BAR] = showVolumeBar
            prefs[KEY_ASSIST_OLED_SHOW_CLOCK_BATTERY] = showClockAndBattery
            prefs[KEY_ASSIST_OLED_SHOW_NETWORK] = showNetworkInfo
        }
    }

    override suspend fun saveWidgetConfig(
        layoutMode: WidgetLayoutMode,
        slot1: WidgetSlotFunction,
        slot2: WidgetSlotFunction,
        mainKeys: List<WidgetSlotFunction>,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_WIDGET_LAYOUT_MODE] = layoutMode.id
            prefs[KEY_WIDGET_SLOT1] = slot1.id
            prefs[KEY_WIDGET_SLOT2] = slot2.id
            prefs[KEY_WIDGET_MAIN_KEYS] = WidgetSlotFunction.encodeKeyList(mainKeys)
        }
    }

    override suspend fun saveRestApiConfig(enabled: Boolean, port: Int, token: String) {
        dataStore.edit { prefs ->
            prefs[KEY_REST_API_ENABLED] = enabled
            prefs[KEY_REST_API_PORT] = port.coerceIn(1024, 65535)
            prefs[KEY_REST_API_TOKEN] = token.trim()
        }
    }

    override suspend fun saveUiVisualStyle(style: UiVisualStyle) {
        dataStore.edit { prefs ->
            prefs[KEY_UI_VISUAL_STYLE] = style.id
        }
    }

    override suspend fun saveSecretOptions(unlocked: Boolean, showLoeweBrandWordmark: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SECRET_OPTIONS_UNLOCKED] = unlocked
            prefs[KEY_SHOW_LOEWE_BRAND_WORDMARK] = showLoeweBrandWordmark
        }
    }

    override suspend fun saveLastDlnaServerKey(serverKey: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_DLNA_SERVER_KEY] = serverKey.trim()
        }
    }

    override suspend fun saveTvSingleSatTuner(profileId: String, singleSatTunerOnly: Boolean?) {
        dataStore.edit { prefs ->
            val profiles = loadOrMigrateProfiles(prefs).toMutableList()
            val idx = profiles.indexOfFirst { it.id == profileId }
            if (idx >= 0) {
                profiles[idx] = profiles[idx].copy(singleSatTunerOnly = singleSatTunerOnly)
                prefs[KEY_TV_PROFILES] = TvProfileCodec.encodeList(profiles)
            }
        }
    }

    override suspend fun resetAllSettings() {
        runCatching { mirrorFile?.delete() }
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun persistMirrorSnapshot(settings: LoeweStoredSettings) {
        val file = mirrorFile ?: return
        if (settings.tvProfiles.isEmpty() && !settings.disclaimerAccepted) return
        runCatching {
            val payload = buildString {
                append("activeTvId=").append(settings.activeTvId.orEmpty()).append('\n')
                append("disclaimer=").append(settings.disclaimerAccepted).append('\n')
                append("lang=").append(settings.appLanguage.code).append('\n')
                append("skin=").append(settings.assistSkin.id).append('\n')
                append("scale=").append(settings.uiScaleFactor).append('\n')
                append("audioMode=").append(settings.audioOnlyMode.id).append('\n')
                append("audioCsv=").append(settings.audioOnlyMacroCsv).append('\n')
                append("restEnabled=").append(settings.restApiEnabled).append('\n')
                append("restPort=").append(settings.restApiPort).append('\n')
                append("restToken=").append(settings.restApiToken).append('\n')
                append("uiStyle=").append(settings.uiVisualStyle.id).append('\n')
                append("secretUnlocked=").append(settings.secretOptionsUnlocked).append('\n')
                append("showLoeweLogo=").append(settings.showLoeweBrandWordmark).append('\n')
                append("lastDlnaServer=").append(settings.lastDlnaServerKey).append('\n')
                append("profiles_begin\n")
                append(TvProfileCodec.encodeList(settings.tvProfiles))
            }
            file.writeText(payload, Charsets.UTF_8)
        }
    }

    private fun loadMirrorFallback(): LoeweStoredSettings? {
        val file = mirrorFile?.takeIf { it.exists() } ?: return null
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val marker = "profiles_begin\n"
            val idx = raw.indexOf(marker)
            val header = if (idx >= 0) raw.substring(0, idx) else raw
            val profilesRaw = if (idx >= 0) raw.substring(idx + marker.length) else ""
            val map = header.lines()
                .mapNotNull { line ->
                    val eq = line.indexOf('=')
                    if (eq > 0) line.substring(0, eq) to line.substring(eq + 1) else null
                }
                .toMap()
            val profiles = TvProfileCodec.decodeList(profilesRaw)
            val activeId = map["activeTvId"]?.takeIf { id -> profiles.any { it.id == id } } ?: profiles.firstOrNull()?.id
            val active = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
            LoeweStoredSettings(
                tvProfiles = profiles,
                activeTvId = activeId,
                tvIp = active?.ip.orEmpty(),
                clientId = active?.clientId,
                lastChassis = active?.chassis.orEmpty(),
                lastMacAddress = active?.macAddress.orEmpty(),
                disclaimerAccepted = map["disclaimer"]?.toBooleanStrictOrNull() ?: false,
                appLanguage = LoeweAppLanguage.fromCode(map["lang"]),
                assistSkin = AssistSkinMode.fromId(map["skin"]),
                uiScaleFactor = map["scale"]?.toFloatOrNull()?.coerceIn(0.80f, 1.35f) ?: LoeweStoredSettings.DEFAULT_UI_SCALE,
                audioOnlyMode = AudioOnlyMode.fromId(map["audioMode"]),
                audioOnlyMacroCsv = map["audioCsv"].orEmpty().ifBlank { AudioOnlyMode.DEFAULT_MACRO_CSV },
                restApiEnabled = map["restEnabled"]?.toBooleanStrictOrNull() ?: false,
                restApiPort = map["restPort"]?.toIntOrNull()?.coerceIn(1024, 65535) ?: LoeweStoredSettings.DEFAULT_REST_API_PORT,
                restApiToken = map["restToken"].orEmpty(),
                uiVisualStyle = UiVisualStyle.fromId(map["uiStyle"]),
                secretOptionsUnlocked = map["secretUnlocked"]?.toBooleanStrictOrNull() ?: false,
                showLoeweBrandWordmark = map["showLoeweLogo"]?.toBooleanStrictOrNull() ?: false,
                lastDlnaServerKey = map["lastDlnaServer"].orEmpty(),
            )
        }.getOrNull()
    }

    private companion object {
        const val MIGRATED_DEFAULT_ID = "default-tv-profile"

        val KEY_TV_PROFILES = stringPreferencesKey("tv_profiles_v1")
        val KEY_ACTIVE_TV_ID = stringPreferencesKey("active_tv_id")
        val KEY_TV_IP = stringPreferencesKey("tv_ip")
        val KEY_CLIENT_ID = stringPreferencesKey("client_id")
        val KEY_DEVICE_UUID = stringPreferencesKey("device_uuid")
        val KEY_DEVICE_NAME = stringPreferencesKey("device_name")
        val KEY_LAST_CHASSIS = stringPreferencesKey("last_chassis")
        val KEY_LAST_MAC_ADDRESS = stringPreferencesKey("last_mac_address")
        val KEY_LAST_CHANNEL_LIST_VIEW = stringPreferencesKey("last_channel_list_view")
        val KEY_EXPERIMENTAL_TIMER_ACTIONS = booleanPreferencesKey("experimental_timer_actions_enabled")
        val KEY_HIDE_DIAGNOSTICS_UI = booleanPreferencesKey("hide_diagnostics_ui")
        val KEY_MOBILE_RECORDING_EMAIL = stringPreferencesKey("mobile_recording_email")
        val KEY_HIDE_TV_APPS_SECTION = booleanPreferencesKey("hide_tv_apps_section")
        val KEY_HIDDEN_TV_APP_IDS = stringPreferencesKey("hidden_tv_app_ids")
        val KEY_MOBILE_RECORDING_PIN = stringPreferencesKey("mobile_recording_pin")
        val KEY_EPG_MAX_CHANNELS = intPreferencesKey("epg_cache_max_channels")
        val KEY_EPG_MAX_MB = intPreferencesKey("epg_cache_max_mb")
        val KEY_EPG_CACHE_HOURS = intPreferencesKey("epg_cache_hours")
        val KEY_EPG_SOURCE = stringPreferencesKey("epg_source")
        val KEY_UI_SCALE = floatPreferencesKey("ui_scale_factor")
        val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")
        val KEY_DLNA_DMS_NAME = stringPreferencesKey("dlna_dms_name")
        val KEY_ASSIST_SKIN = stringPreferencesKey("assist_skin")
        val KEY_ASSIST_OLED_CONTENT = stringPreferencesKey("assist_oled_content")
        val KEY_ASSIST_OLED_ACCENT = stringPreferencesKey("assist_oled_accent_v1")
        val KEY_ASSIST_OLED_SLOTS = stringPreferencesKey("assist_oled_slots_v1")
        val KEY_ASSIST_OLED_ARTWORK_MODE = stringPreferencesKey("assist_oled_artwork_mode_v1")
        val KEY_ASSIST_OLED_ARTWORK_LAYOUT = stringPreferencesKey("assist_oled_artwork_layout_v1")
        val KEY_ASSIST_OLED_DISPLAY_SIZE = stringPreferencesKey("assist_oled_display_size_v1")
        val KEY_ASSIST_OLED_GROW_COVER_HIDDEN = booleanPreferencesKey("assist_oled_grow_cover_hidden_v1")
        val KEY_ASSIST_OLED_BAR_MODE = stringPreferencesKey("assist_oled_bar_mode_v1")
        val KEY_ASSIST_OLED_SHOW_EPG = booleanPreferencesKey("assist_oled_show_epg_v1")
        val KEY_ASSIST_OLED_SHOW_VOLUME_BAR = booleanPreferencesKey("assist_oled_show_volume_bar_v1")
        val KEY_ASSIST_OLED_SHOW_CLOCK_BATTERY = booleanPreferencesKey("assist_oled_show_clock_battery_v1")
        val KEY_ASSIST_OLED_SHOW_NETWORK = booleanPreferencesKey("assist_oled_show_network_v1")
        val KEY_ASSIST_OLED_SEASONS_ENABLED = booleanPreferencesKey("assist_oled_seasons_enabled")
        val KEY_AUDIO_ONLY_MODE = stringPreferencesKey("audio_only_mode")
        val KEY_AUDIO_ONLY_MACRO_CSV = stringPreferencesKey("audio_only_macro_csv")
        val KEY_WIDGET_FAV1_NAME = stringPreferencesKey("widget_fav1_name")
        val KEY_WIDGET_FAV1_LOCATOR = stringPreferencesKey("widget_fav1_locator")
        val KEY_WIDGET_FAV2_NAME = stringPreferencesKey("widget_fav2_name")
        val KEY_WIDGET_FAV2_LOCATOR = stringPreferencesKey("widget_fav2_locator")
        val KEY_WIDGET_LAYOUT_MODE = stringPreferencesKey("widget_layout_mode_v1")
        val KEY_WIDGET_SLOT1 = stringPreferencesKey("widget_slot1_v1")
        val KEY_WIDGET_SLOT2 = stringPreferencesKey("widget_slot2_v1")
        val KEY_WIDGET_MAIN_KEYS = stringPreferencesKey("widget_main_keys_v1")
        val KEY_REST_API_ENABLED = booleanPreferencesKey("rest_api_enabled")
        val KEY_REST_API_PORT = intPreferencesKey("rest_api_port")
        val KEY_REST_API_TOKEN = stringPreferencesKey("rest_api_token")
        val KEY_CEC_STB_INPUT_KEY = intPreferencesKey("cec_stb_input_key")
        val KEY_CEC_VIDEO_INPUT_KEY = intPreferencesKey("cec_video_input_key")
        val KEY_CUSTOM_WEB_APPS = stringPreferencesKey("custom_web_apps_v1")
        val KEY_DISCLAIMER_ACCEPTED = booleanPreferencesKey("independence_disclaimer_accepted_v1")
        val KEY_UI_VISUAL_STYLE = stringPreferencesKey("ui_visual_style_v1")
        val KEY_SECRET_OPTIONS_UNLOCKED = booleanPreferencesKey("secret_options_unlocked_v1")
        val KEY_SHOW_LOEWE_BRAND_WORDMARK = booleanPreferencesKey("show_loewe_brand_wordmark_v1")
        val KEY_LAST_DLNA_SERVER_KEY = stringPreferencesKey("last_dlna_server_key_v1")
    }
}

internal object CustomWebAppCodec {
    private const val RECORD_SEP = "\n"
    private const val FIELD_SEP = "\t"

    fun encodeList(apps: List<CustomWebApp>): String =
        apps.joinToString(RECORD_SEP) { app ->
            listOf(app.id, app.name, app.url)
                .joinToString(FIELD_SEP) { it.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n") }
        }

    fun decodeList(raw: String): List<CustomWebApp> {
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val parts = line.split(FIELD_SEP).map { unescape(it) }
            if (parts.size < 3) return@mapNotNull null
            val name = parts[1].trim()
            val url = parts[2].trim()
            if (name.isBlank() || url.isBlank()) return@mapNotNull null
            CustomWebApp(
                id = parts[0].trim().ifBlank { UUID.randomUUID().toString() },
                name = name,
                url = url,
            )
        }
    }

    private fun unescape(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    '\\' -> sb.append('\\')
                    else -> sb.append(value[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

/**
 * Abhängigkeitsfreier, JVM- & Android-kompatibler Serializer für [LoeweTvProfile]-Listen.
 */
internal object TvProfileCodec {
    private const val RECORD_SEP = "\n"
    private const val FIELD_SEP = "\t"

    fun encodeList(profiles: List<LoeweTvProfile>): String =
        profiles.joinToString(RECORD_SEP) { p ->
            listOf(
                p.id,
                p.name,
                p.ip,
                p.clientId.orEmpty(),
                p.chassis,
                p.swVersion,
                p.macAddress,
                p.modelName,
                p.httpProtocol.name,
                p.soapNamespace,
                p.serialNumber,
                p.articleNumber,
                p.lastChannelListView,
                p.mobileRecordingEmail,
                p.mobileRecordingPin,
                p.youtubeScreenId,
                p.apiId,
                p.macAddressWlan,
                p.networkConnectionType,
                p.singleSatTunerOnly?.toString().orEmpty(),
            ).joinToString(FIELD_SEP) { escapeField(it) }
        }

    fun decodeList(raw: String): List<LoeweTvProfile> {
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val parts = line.split(FIELD_SEP).map { unescapeField(it) }
            if (parts.size < 3) return@mapNotNull null
            val rawSerial = parts.getOrNull(10).orEmpty()
            LoeweTvProfile(
                id = parts.getOrNull(0).orEmpty().ifBlank { UUID.randomUUID().toString() },
                name = parts.getOrNull(1).orEmpty(),
                ip = parts.getOrNull(2).orEmpty(),
                clientId = parts.getOrNull(3)?.takeIf { it.isNotBlank() },
                chassis = parts.getOrNull(4).orEmpty(),
                swVersion = parts.getOrNull(5).orEmpty(),
                macAddress = parts.getOrNull(6).orEmpty(),
                modelName = parts.getOrNull(7).orEmpty(),
                httpProtocol = parts.getOrNull(8)?.let { name ->
                    LoeweHttpProtocol.entries.firstOrNull { it.name == name }
                } ?: LoeweHttpProtocol.HTTP_1_0,
                soapNamespace = parts.getOrNull(9).orEmpty()
                    .ifBlank { LoeweSoapConfig.DEFAULT_SOAP_NAMESPACE },
                serialNumber = rawSerial.takeUnless { isSyntheticUpnpSerial(it) }.orEmpty(),
                articleNumber = parts.getOrNull(11).orEmpty().takeUnless { isSyntheticArticleNumber(it) }.orEmpty(),
                lastChannelListView = parts.getOrNull(12).orEmpty(),
                mobileRecordingEmail = parts.getOrNull(13).orEmpty(),
                mobileRecordingPin = parts.getOrNull(14).orEmpty(),
                youtubeScreenId = parts.getOrNull(15).orEmpty(),
                apiId = parts.getOrNull(16).orEmpty(),
                macAddressWlan = parts.getOrNull(17).orEmpty(),
                networkConnectionType = parts.getOrNull(18).orEmpty(),
                singleSatTunerOnly = parts.getOrNull(19)?.trim()?.takeIf { it.isNotBlank() }?.toBooleanStrictOrNull(),
            )
        }
    }

    private fun escapeField(value: String): String =
        value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescapeField(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    '\\' -> sb.append('\\')
                    else -> sb.append(value[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

internal fun cleanTvDisplayName(raw: String?): String =
    raw?.trim().orEmpty()
        .removePrefix("TV:")
        .removePrefix("tv:")
        .replace("\u00AD", "")
        .trim()

internal fun isSyntheticUpnpSerial(raw: String?): Boolean {
    val lower = raw?.trim()?.lowercase().orEmpty()
    if (lower.isBlank()) return false
    return lower in setOf("mr1", "mr2", "mr3", "ms1", "ms2", "dmr", "dms", "dlna", "upnp", "0", "0000", "unknown", "n/a") ||
        lower.matches(Regex("^m[rs]\\d+$")) ||
        lower.matches(Regex("^0+\\d?$"))
}

internal fun isSyntheticArticleNumber(raw: String?): Boolean {
    val clean = raw?.trim().orEmpty()
    if (clean.isBlank()) return false
    return clean.matches(Regex("^\\d+\\.\\d+$")) || isSyntheticUpnpSerial(clean)
}
