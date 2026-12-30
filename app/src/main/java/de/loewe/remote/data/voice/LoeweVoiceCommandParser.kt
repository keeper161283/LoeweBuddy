package de.loewe.remote.data.voice

import java.util.Locale

/**
 * Strukturierter Sprachbefehl für Loewe Buddy (verwendbar über das In-App-Mikrofon,
 * Android-Spracherkennung, Android Shortcuts/App Actions sowie Gemini AppFunctions).
 */
sealed interface LoeweVoiceCommand {
    data object PowerOn : LoeweVoiceCommand
    data object PowerOff : LoeweVoiceCommand
    data object MuteToggle : LoeweVoiceCommand
    data class SetVolume(val percent: Int) : LoeweVoiceCommand
    data class VolumeDelta(val up: Boolean, val steps: Int = 1) : LoeweVoiceCommand
    data object ScreenOff : LoeweVoiceCommand
    data object RadioMode : LoeweVoiceCommand
    data class SleepTimer(val minutes: Int) : LoeweVoiceCommand
    data object SleepTimerOff : LoeweVoiceCommand
    data class ChannelByNumber(val channelNumber: Int) : LoeweVoiceCommand
    data class ChannelByName(val query: String) : LoeweVoiceCommand
    data class YouTubeSearch(val query: String) : LoeweVoiceCommand
    data class SearchDrPlus(val query: String) : LoeweVoiceCommand
    data class SearchDlna(val query: String) : LoeweVoiceCommand
    data class LaunchApp(val appId: String) : LoeweVoiceCommand
    data object QueryStatus : LoeweVoiceCommand
    data class Unknown(val rawText: String) : LoeweVoiceCommand
}

/**
 * Natürlicher deutsch-/englischsprachiger Parser für TV-Sprachbefehle.
 */
object LoeweVoiceCommandParser {

    private val VOLUME_NUMBER_REGEX = Regex("""(?:lautst(?:ä|ae)rke|volume|ton|vol)\s*(?:auf\s*)?(\d{1,2})\s*%?""")
    private val SLEEP_NUMBER_REGEX = Regex("""(?:sleep\s*-?\s*timer|schlaf\s*-?\s*timer|ausschalt\s*-?\s*timer|timer)\s*(?:auf\s*|in\s*)?(\d{1,3})\s*(?:min(?:uten?)?|m)?""")
    private val SLEEP_IN_MINUTES_REGEX = Regex("""in\s+(\d{1,3})\s*(?:min(?:uten?)?)\s*(?:aus|ausschalten|standby)""")
    private val CHANNEL_NUM_REGEX = Regex("""(?:sender|kanal|programm|channel|prg)\s*(?:nummer\s*)?(\d{1,4})\b""")
    private val CHANNEL_NAME_REGEX = Regex("""(?:schalte(?:\s+um)?|wechsel(?:e)?|zappe?|tune|watch|geh(?:e)?)\s+(?:auf\s+|zu\s+|to\s+)?(.+)""")
    private val YOUTUBE_OPEN_ONLY = setOf(
        "youtube",
        "öffne youtube",
        "youtube öffnen",
        "starte youtube",
        "youtube starten",
        "youtube app",
        "youtube app öffnen",
        "youtube app starten",
        "open youtube",
        "launch youtube",
        "start youtube",
    )
    private val YOUTUBE_REGEX = Regex("""(?:suche\s+(?:auf\s+|in\s+)?youtube|youtube\s+suche|spiele\s+auf\s+youtube|auf\s+youtube|youtube)\s+(?:nach\s+)?(.+)""")
    private val DR_PLUS_SEARCH_REGEX = Regex(
        """(?:suche\s+(?:im\s+|in\s+)?(?:dr\+|dr\s*plus|archiv|aufnahmen?)|(?:dr\+|dr\s*plus|archiv)\s*(?:suche|durchsuchen)|suche\s+aufnahme|finde\s+aufnahme|search\s+(?:dr\+|dr\s*plus|recordings?))\s*(?:nach\s+|for\s+)?(.+)""",
    )
    private val DLNA_SEARCH_REGEX = Regex(
        """(?:suche\s+(?:im\s+|in\s+|auf\s+)?(?:dlna|medienserver|mediaserver|nas|netzwerk)|(?:dlna|medienserver|mediaserver|nas)\s*(?:suche|durchsuchen)|search\s+(?:dlna|media\s*server|nas))\s*(?:nach\s+|for\s+)?(.+)""",
    )

    fun parse(rawInput: String): LoeweVoiceCommand {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return LoeweVoiceCommand.Unknown("")
        val lower = trimmed.lowercase(Locale.ROOT)
            .replace("„", "")
            .replace("“", "")
            .replace("\"", "")
            .replace(Regex("\\s+"), " ")
            .trim()

        // 1. Sleep-Timer löschen / setzen
        if (
            (lower.contains("sleep") || lower.contains("schlaf") || lower.contains("ausschalt")) &&
            lower.contains("timer") &&
            (lower.contains("aus") || lower.contains("löschen") || lower.contains("abbrechen") || lower.contains("cancel") || lower.contains("off"))
        ) {
            return LoeweVoiceCommand.SleepTimerOff
        }
        SLEEP_NUMBER_REGEX.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { mins ->
            return LoeweVoiceCommand.SleepTimer(mins.coerceIn(15, 120))
        }
        SLEEP_IN_MINUTES_REGEX.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { mins ->
            return LoeweVoiceCommand.SleepTimer(mins.coerceIn(15, 120))
        }

        // 2. Bild aus / Audio-Only
        if (
            lower.contains("bild aus") ||
            lower.contains("bildschirm aus") ||
            lower.contains("panel aus") ||
            lower.contains("screen off") ||
            lower.contains("audio only")
        ) {
            return LoeweVoiceCommand.ScreenOff
        }

        // 3. DR+ Archiv-Suche & DLNA-Suche (vor generischer YouTube/Sender-Auswertung)
        DR_PLUS_SEARCH_REGEX.find(lower)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { q ->
            return LoeweVoiceCommand.SearchDrPlus(q)
        }
        DLNA_SEARCH_REGEX.find(lower)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { q ->
            return LoeweVoiceCommand.SearchDlna(q)
        }

        // 4. YouTube öffnen (OHNE Neustart!) VOR YouTube-Suche prüfen
        if (lower in YOUTUBE_OPEN_ONLY) {
            return LoeweVoiceCommand.LaunchApp("youtube")
        }
        YOUTUBE_REGEX.find(lower)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { query ->
            val cleaned = query
                .removePrefix("nach ")
                .removePrefix("for ")
                .trim()
            if (cleaned in setOf("öffnen", "starten", "open", "start", "app", "an", "ein")) {
                return LoeweVoiceCommand.LaunchApp("youtube")
            }
            if (cleaned.isNotBlank()) {
                return LoeweVoiceCommand.YouTubeSearch(cleaned)
            }
        }

        // 5. Mediatheken & Browser
        if (lower.contains("ard mediathek") || lower.contains("ard-mediathek")) {
            return LoeweVoiceCommand.LaunchApp("ard_mediathek")
        }
        if (lower.contains("zdf mediathek") || lower.contains("zdf-mediathek")) {
            return LoeweVoiceCommand.LaunchApp("zdf_mediathek")
        }
        if (lower.contains("browser") && (lower.contains("öffne") || lower.contains("starte") || lower.contains("open"))) {
            return LoeweVoiceCommand.LaunchApp("browser")
        }

        // 6. Statusabfrage
        if (
            lower.contains("was läuft") ||
            lower.contains("welcher sender") ||
            lower.contains("tv status") ||
            lower == "status" ||
            lower.contains("what is playing")
        ) {
            return LoeweVoiceCommand.QueryStatus
        }

        // 7. Radio
        if (lower == "radio" || lower.contains("radiomodus") || lower.contains("radio modus") || lower.contains("radio ein")) {
            return LoeweVoiceCommand.RadioMode
        }

        // 8. Stumm / Mute (vor Power prüfen, weil "Ton aus" das Wort "aus" enthält!)
        if (
            lower.contains("ton aus") ||
            lower.contains("ton an") ||
            lower.contains("stumm") ||
            lower.contains("mute") ||
            lower.contains("unmute")
        ) {
            return LoeweVoiceCommand.MuteToggle
        }

        // 9. Exakte Lautstärke (z. B. "Lautstärke 25")
        VOLUME_NUMBER_REGEX.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { pct ->
            return LoeweVoiceCommand.SetVolume(pct.coerceIn(0, 99))
        }

        // 10. Lauter / Leiser
        if (lower.contains("lauter") || lower.contains("volume up") || lower.contains("louder")) {
            val steps = if (lower.contains("viel") || lower.contains("deutlich")) 4 else 2
            return LoeweVoiceCommand.VolumeDelta(up = true, steps = steps)
        }
        if (lower.contains("leiser") || lower.contains("volume down") || lower.contains("quieter")) {
            val steps = if (lower.contains("viel") || lower.contains("deutlich")) 4 else 2
            return LoeweVoiceCommand.VolumeDelta(up = false, steps = steps)
        }

        // 11. Einschalten / Ausschalten
        if (
            lower.contains("ausschalten") ||
            lower.contains("abschalten") ||
            lower.contains("standby") ||
            lower == "tv aus" ||
            lower == "fernseher aus" ||
            lower.contains("turn off") ||
            lower.contains("power off")
        ) {
            return LoeweVoiceCommand.PowerOff
        }
        if (
            lower.contains("einschalten") ||
            lower.contains("anschalten") ||
            lower.contains("wecken") ||
            lower.contains("aufwecken") ||
            lower == "tv an" ||
            lower == "fernseher an" ||
            lower.contains("turn on") ||
            lower.contains("power on")
        ) {
            return LoeweVoiceCommand.PowerOn
        }

        // 12. Sender per Nummer ("Sender 4", "Programm 1")
        CHANNEL_NUM_REGEX.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { num ->
            return LoeweVoiceCommand.ChannelByNumber(num)
        }

        // 13. Sender per Name ("Schalte auf Das Erste", "Wechsle zu ZDF")
        CHANNEL_NAME_REGEX.find(lower)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { chName ->
            chName.toIntOrNull()?.let { return LoeweVoiceCommand.ChannelByNumber(it) }
            return LoeweVoiceCommand.ChannelByName(chName)
        }

        return LoeweVoiceCommand.Unknown(trimmed)
    }
}
