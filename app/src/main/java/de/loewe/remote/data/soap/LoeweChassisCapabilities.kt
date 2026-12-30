package de.loewe.remote.data.soap

import java.util.Locale

enum class LoeweChassisFamily(val displayLabel: String) {
    MB180("MB180"),
    LEGACY_AUDIO_VIDEO("Audio / Media"),
    SL1XX("SL1xx"),
    SL2XX("SL2xx"),
    SL3XX("SL3xx"),
    SL4XX("SL4xx"),
    SL5XX("SL5xx"),
    SL7XX_PLUS("SL7xx / SL8xx"),
    UNKNOWN("Unbekannt"),
}

/**
 * Chassis- und Sub-Chassis-abhängige Funktionsmatrix für Loewe TVs (SL1xx bis SL5xx, MB180, SL7xx+).
 * Steuert SOAP-API-Fähigkeiten (Port 905, `CreateIterator` EPG-DB, `InjectKeyboardKey`, `ProgramTimer`),
 * Lautstärke-Skalierung (`GetVolume` × 10.000), internes DR+ vs. USB-DR+, Live-/DR+-Streaming,
 * Senderlogos, DLNA/UPnP und Wake-on-LAN.
 */
data class LoeweChassisCapabilities(
    val rawChassis: String,
    val family: LoeweChassisFamily,
    val supportsLegacySoapApi: Boolean,
    val requiresSequentialSoap: Boolean,
    val prefersSingularGetVolume: Boolean,
    val volumeScaleFactor: Int,
    val supportsDrPlusArchive: Boolean,
    val supportsDrPlusStreaming: Boolean,
    val supportsLiveTvStreaming: Boolean,
    val supportsChannelLogos: Boolean,
    val supportsEpgList: Boolean,
    val supportsCurrentNextEvent: Boolean,
    val supportsWakeOnLan: Boolean,
    val supportsBluetoothMac: Boolean,
    val supportsDlna: Boolean = true,
    val supportsEpgDbIterator: Boolean = supportsEpgList,
    val supportsKeyboardInjection: Boolean = supportsLegacySoapApi && supportsEpgList,
    val supportsTimerProgramming: Boolean = supportsLegacySoapApi,
    val hasInternalDrPlusHdd: Boolean = supportsDrPlusArchive,
    val defaultRcAlphabet: String = LoeweSoapConfig.DEFAULT_RC_ALPHABET,
    val compatibilityNote: String? = null,
) {
    val featureSummaryChips: List<String>
        get() = buildList {
            if (rawChassis.isNotBlank()) add(rawChassis.uppercase(Locale.ROOT))
            else if (family != LoeweChassisFamily.UNKNOWN) add(family.displayLabel)
            if (supportsLegacySoapApi) add("SOAP 905")
            if (supportsDlna) add("DLNA / UPnP")
            if (supportsDrPlusArchive) {
                add(
                    when {
                        hasInternalDrPlusHdd && supportsDrPlusStreaming -> "DR+ HDD & Stream"
                        supportsDrPlusStreaming -> "DR+ (USB) & Stream"
                        else -> "DR+ Archiv"
                    },
                )
            }
            if (supportsLiveTvStreaming) add("Live-TV Stream")
            if (supportsEpgDbIterator) add("TV-EPG DB") else if (supportsCurrentNextEvent) add("Now/Next EPG")
            if (supportsWakeOnLan) add("Wake-on-LAN")
        }

    companion object {
        /** Alle bekannten Loewe-Sub-Chassis für das Einlernen (neu → klassisch). */
        val selectableSubChassis: List<String> = listOf(
            "SL520", "SL510",
            "SL420", "SL415", "SL412", "SL410",
            "SL320", "SL320F", "SL312", "SL310", "SL310F", "SL302",
            "SL221", "SL220",
            "SL190", "SL155", "SL151", "SL150",
            "MB180",
            "SoundVision",
            "MediaCenter",
            "MediaVision 3D",
            "AirSpeaker",
            "klang mr",
        )

        fun forChassis(
            chassisRaw: String?,
            drPlusAvailable: Boolean? = null,
        ): LoeweChassisCapabilities {
            val clean = chassisRaw?.trim().orEmpty()
            val upper = clean.uppercase(Locale.ROOT)
            val family = when {
                upper.contains("MB180") || upper.startsWith("MB") -> LoeweChassisFamily.MB180
                upper.contains("SOUNDVISION") ||
                    upper.contains("MEDIACENTER") ||
                    upper.contains("MEDIAVISION") ||
                    upper.contains("AIRSPEAKER") ||
                    upper.contains("KLANG") -> LoeweChassisFamily.LEGACY_AUDIO_VIDEO
                upper.startsWith("SL1") -> LoeweChassisFamily.SL1XX
                upper.startsWith("SL2") -> LoeweChassisFamily.SL2XX
                upper.startsWith("SL3") -> LoeweChassisFamily.SL3XX
                upper.startsWith("SL4") -> LoeweChassisFamily.SL4XX
                upper.startsWith("SL5") -> LoeweChassisFamily.SL5XX
                upper.startsWith("SL7") || upper.startsWith("SL8") || upper.startsWith("SL9") -> LoeweChassisFamily.SL7XX_PLUS
                else -> LoeweChassisFamily.UNKNOWN
            }

            // Sub-Chassis mit integriertem DR+-Festplatten-/SSD-Archiv (Dual-Tuner):
            // SL520, SL420, SL320, SL220/SL221 (mit DR+); ohne interne HDD: SL510, SL410/412, SL302/310/312
            val isDualTunerDrSubChassis = upper.startsWith("SL520") ||
                upper.startsWith("SL420") ||
                upper.startsWith("SL320") ||
                upper == "SL5XX" || upper == "SL4XX" || upper == "SL3XX"
            val isSingleTunerNoInternalDr = upper.startsWith("SL510") ||
                upper.startsWith("SL410") || upper.startsWith("SL412") || upper.startsWith("SL415") ||
                upper.startsWith("SL302") || upper.startsWith("SL310") || upper.startsWith("SL312")

            val hasDrPlus = when {
                drPlusAvailable != null -> drPlusAvailable
                isSingleTunerNoInternalDr -> false
                else -> true
            }

            return when (family) {
                LoeweChassisFamily.MB180 -> LoeweChassisCapabilities(
                    rawChassis = clean.ifBlank { "MB180" },
                    family = family,
                    supportsLegacySoapApi = false,
                    requiresSequentialSoap = true,
                    prefersSingularGetVolume = true,
                    volumeScaleFactor = 10_000,
                    supportsDrPlusArchive = false,
                    supportsDrPlusStreaming = false,
                    supportsLiveTvStreaming = false,
                    supportsChannelLogos = false,
                    supportsEpgList = false,
                    supportsCurrentNextEvent = false,
                    supportsWakeOnLan = true,
                    supportsBluetoothMac = false,
                    supportsDlna = true,
                    supportsEpgDbIterator = false,
                    supportsKeyboardInjection = false,
                    supportsTimerProgramming = false,
                    hasInternalDrPlusHdd = false,
                    compatibilityNote = "Chassis MB180: DLNA/MediaHome-Client (DMP) ohne Port-905-SOAP. Freigegebene Handy-Dateien & Diashows erscheinen direkt im MB180 MediaHome; Wake-on-LAN ist verfügbar.",
                )

                LoeweChassisFamily.LEGACY_AUDIO_VIDEO -> {
                    val note = when {
                        upper.contains("MEDIAVISION") ->
                            "Loewe MediaVision 3D: Kein eigenes SOAP-Port-905-API. Netzwerk-Audio/Medien über DLNA/UPnP im Streaming-Reiter sowie direkte Steuerung via HDMI-CEC (Digital Link HD) über die Taste DVD/VIDEO am gekoppelten Loewe TV."
                        upper.contains("SOUNDVISION") ->
                            "Loewe SoundVision: Unterstützt UPnP/DLNA MediaRenderer (DMR) & Lautstärke-/Wiedergabesteuerung im Streaming-Reiter. Wichtig: Am Gerät unter Netzwerk → „DLNA-Steuerung“ aktivieren!"
                        upper.contains("MEDIACENTER") ->
                            "Loewe MediaCenter (Multiroom): Unterstützt UPnP/DLNA MediaServer & MediaRenderer (AVTransport / RenderingControl) im Streaming-Reiter für Multiroom-Wiedergabe."
                        else ->
                            "Loewe Audio-Gerät (${clean.ifBlank { "AirSpeaker / klang" }}): Unterstützt Musik-Streaming & Lautstärkeregelung über DLNA/UPnP im Streaming-Reiter."
                    }
                    LoeweChassisCapabilities(
                        rawChassis = clean.ifBlank { "Loewe Audio/Media" },
                        family = family,
                        supportsLegacySoapApi = false,
                        requiresSequentialSoap = false,
                        prefersSingularGetVolume = false,
                        volumeScaleFactor = 1,
                        supportsDrPlusArchive = false,
                        supportsDrPlusStreaming = false,
                        supportsLiveTvStreaming = false,
                        supportsChannelLogos = false,
                        supportsEpgList = false,
                        supportsCurrentNextEvent = false,
                        supportsWakeOnLan = false,
                        supportsBluetoothMac = false,
                        supportsDlna = true,
                        supportsEpgDbIterator = false,
                        supportsKeyboardInjection = false,
                        supportsTimerProgramming = false,
                        hasInternalDrPlusHdd = false,
                        compatibilityNote = note,
                    )
                }

                LoeweChassisFamily.SL1XX -> {
                    val isSl155 = upper.startsWith("SL155")
                    LoeweChassisCapabilities(
                        rawChassis = clean.ifBlank { "SL150" },
                        family = family,
                        supportsLegacySoapApi = isSl155,
                        requiresSequentialSoap = true,
                        prefersSingularGetVolume = true,
                        volumeScaleFactor = 10_000,
                        supportsDrPlusArchive = isSl155 && hasDrPlus,
                        supportsDrPlusStreaming = false,
                        supportsLiveTvStreaming = false,
                        supportsChannelLogos = false,
                        supportsEpgList = false,
                        supportsCurrentNextEvent = isSl155,
                        supportsWakeOnLan = true,
                        supportsBluetoothMac = false,
                        supportsDlna = true,
                        supportsEpgDbIterator = false,
                        supportsKeyboardInjection = false,
                        supportsTimerProgramming = false,
                        hasInternalDrPlusHdd = hasDrPlus,
                        compatibilityNote = if (isSl155) {
                            "Chassis $clean (Assist Media): Eingeschränkte Legacy-SOAP-API (RC-Tasten, Basis-Status, DR+-Archiv) + DLNA/MediaHome. EPG läuft automatisch über Web-EPG."
                        } else {
                            "Chassis ${clean.ifBlank { "SL150/SL151" }} (MediaNet): Klassische Plattform primär mit DLNA/UPnP-Streaming & MediaHome; Tablet-SOAP (Port 905) steht meist erst ab SL155/SL220 zur Verfügung."
                        },
                    )
                }

                LoeweChassisFamily.SL2XX -> LoeweChassisCapabilities(
                    rawChassis = clean.ifBlank { "SL220" },
                    family = family,
                    supportsLegacySoapApi = true,
                    requiresSequentialSoap = true,
                    prefersSingularGetVolume = true,
                    volumeScaleFactor = 10_000,
                    supportsDrPlusArchive = hasDrPlus,
                    supportsDrPlusStreaming = false,
                    supportsLiveTvStreaming = false,
                    supportsChannelLogos = true,
                    supportsEpgList = false,
                    supportsCurrentNextEvent = true,
                    supportsWakeOnLan = true,
                    supportsBluetoothMac = false,
                    supportsDlna = true,
                    supportsEpgDbIterator = false,
                    supportsKeyboardInjection = false,
                    supportsTimerProgramming = true,
                    hasInternalDrPlusHdd = hasDrPlus,
                    compatibilityNote = "Chassis ${clean.ifBlank { "SL220" }}: SOAP Port 905 für Assist-Steuerung, Status, Senderlisten & DR+-Archiv aktiv. Kein TV-EPG-Iterator (`CreateIterator`) – App nutzt Web-EPG; mobiles HTTP-Streaming erst ab SL3xx.",
                )

                LoeweChassisFamily.SL3XX -> {
                    val isSl302 = upper.startsWith("SL302")
                    val note = when {
                        isSl302 -> "Chassis $clean: SOAP 905, Assist, Sender, EPG-DB & Live-Streaming aktiv (Einstiegs-Chassis ohne internes DR+-Archiv)."
                        isSingleTunerNoInternalDr -> "Chassis $clean: SOAP 905, Assist, Sender, EPG-DB & Live-Streaming aktiv. DR+ nur bei angeschlossener USB-Festplatte verfügbar."
                        else -> null
                    }
                    LoeweChassisCapabilities(
                        rawChassis = clean.ifBlank { "SL320" },
                        family = family,
                        supportsLegacySoapApi = true,
                        requiresSequentialSoap = true,
                        prefersSingularGetVolume = true,
                        volumeScaleFactor = 10_000,
                        supportsDrPlusArchive = hasDrPlus && !isSl302,
                        supportsDrPlusStreaming = hasDrPlus && !isSl302,
                        supportsLiveTvStreaming = true,
                        supportsChannelLogos = true,
                        supportsEpgList = true,
                        supportsCurrentNextEvent = true,
                        supportsWakeOnLan = true,
                        supportsBluetoothMac = false,
                        supportsDlna = true,
                        supportsEpgDbIterator = true,
                        supportsKeyboardInjection = true,
                        supportsTimerProgramming = true,
                        hasInternalDrPlusHdd = isDualTunerDrSubChassis && hasDrPlus,
                        compatibilityNote = note,
                    )
                }

                LoeweChassisFamily.SL4XX -> {
                    val note = if (isSingleTunerNoInternalDr) {
                        "Chassis $clean: Vollständige SL4xx SOAP-API (Port 905, EPG-DB, Live-Streaming, Tastatur). Ohne interne DR+-Festplatte (optional USB-DR+)."
                    } else {
                        null
                    }
                    LoeweChassisCapabilities(
                        rawChassis = clean.ifBlank { "SL420" },
                        family = family,
                        supportsLegacySoapApi = true,
                        requiresSequentialSoap = true,
                        prefersSingularGetVolume = true,
                        volumeScaleFactor = 10_000,
                        supportsDrPlusArchive = hasDrPlus,
                        supportsDrPlusStreaming = hasDrPlus,
                        supportsLiveTvStreaming = true,
                        supportsChannelLogos = true,
                        supportsEpgList = true,
                        supportsCurrentNextEvent = true,
                        supportsWakeOnLan = true,
                        supportsBluetoothMac = true,
                        supportsDlna = true,
                        supportsEpgDbIterator = true,
                        supportsKeyboardInjection = true,
                        supportsTimerProgramming = true,
                        hasInternalDrPlusHdd = isDualTunerDrSubChassis && hasDrPlus,
                        compatibilityNote = note,
                    )
                }

                LoeweChassisFamily.SL5XX -> {
                    val note = if (isSingleTunerNoInternalDr) {
                        "Chassis $clean (SL5xx): Vollständige Loewe os5/6 SOAP-API (Port 905, EPG-DB, Live-Streaming, Tastatur, DLNA). DR+-Aufnahmen über externe USB-Festplatte."
                    } else {
                        "Chassis ${clean.ifBlank { "SL520" }} (SL5xx): Vollständige Loewe os5/6 SOAP-API (Port 905, Dual-Tuner DR+, Multiroom/Streaming, EPG-DB, Tastatur, DLNA & WOL)."
                    }
                    LoeweChassisCapabilities(
                        rawChassis = clean.ifBlank { "SL520" },
                        family = family,
                        supportsLegacySoapApi = true,
                        requiresSequentialSoap = true,
                        prefersSingularGetVolume = true,
                        volumeScaleFactor = 10_000,
                        supportsDrPlusArchive = hasDrPlus,
                        supportsDrPlusStreaming = hasDrPlus,
                        supportsLiveTvStreaming = true,
                        supportsChannelLogos = true,
                        supportsEpgList = true,
                        supportsCurrentNextEvent = true,
                        supportsWakeOnLan = true,
                        supportsBluetoothMac = true,
                        supportsDlna = true,
                        supportsEpgDbIterator = true,
                        supportsKeyboardInjection = true,
                        supportsTimerProgramming = true,
                        hasInternalDrPlusHdd = isDualTunerDrSubChassis && hasDrPlus,
                        compatibilityNote = note,
                    )
                }

                LoeweChassisFamily.SL7XX_PLUS -> LoeweChassisCapabilities(
                    rawChassis = clean,
                    family = family,
                    supportsLegacySoapApi = false,
                    requiresSequentialSoap = true,
                    prefersSingularGetVolume = true,
                    volumeScaleFactor = 1,
                    supportsDrPlusArchive = false,
                    supportsDrPlusStreaming = false,
                    supportsLiveTvStreaming = false,
                    supportsChannelLogos = false,
                    supportsEpgList = false,
                    supportsCurrentNextEvent = false,
                    supportsWakeOnLan = true,
                    supportsBluetoothMac = true,
                    supportsDlna = true,
                    supportsEpgDbIterator = false,
                    supportsKeyboardInjection = false,
                    supportsTimerProgramming = false,
                    hasInternalDrPlusHdd = false,
                    compatibilityNote = "Chassis $clean (os7/os8 VIDAA): Die klassische SL2xx–SL5xx SOAP-API (Port 905) ist auf dieser Plattform nicht vorhanden; DLNA & Wake-on-LAN bleiben nutzbar.",
                )

                LoeweChassisFamily.UNKNOWN -> LoeweChassisCapabilities(
                    rawChassis = clean,
                    family = family,
                    supportsLegacySoapApi = true,
                    requiresSequentialSoap = true,
                    prefersSingularGetVolume = true,
                    volumeScaleFactor = 10_000,
                    supportsDrPlusArchive = hasDrPlus,
                    supportsDrPlusStreaming = hasDrPlus,
                    supportsLiveTvStreaming = true,
                    supportsChannelLogos = true,
                    supportsEpgList = true,
                    supportsCurrentNextEvent = true,
                    supportsWakeOnLan = true,
                    supportsBluetoothMac = false,
                    supportsDlna = true,
                    supportsEpgDbIterator = true,
                    supportsKeyboardInjection = true,
                    supportsTimerProgramming = true,
                    hasInternalDrPlusHdd = hasDrPlus,
                )
            }
        }
    }
}
