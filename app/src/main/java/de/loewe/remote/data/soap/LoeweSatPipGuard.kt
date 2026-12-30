package de.loewe.remote.data.soap

import java.util.Locale

/**
 * Ergebnis der Sat-PIP-Tuner-Prüfung vor dem Starten eines zweiten Satelliten-Senders im PIP.
 */
sealed interface SatPipDecision {
    data object Allow : SatPipDecision
    data class BlockSingleTuner(
        val title: String,
        val message: String,
    ) : SatPipDecision
}

/**
 * Prüft vor dem Start von Sat-PIP, ob sowohl Hauptbild als auch Ziel-PIP-Sender DVB-S/Sat-Sender
 * sind und ob das Gerät (per Chassis/DR+-Erkennung oder per TV-Profil-Option „Single-Sat-Tuner“)
 * nur über einen Sat-Tuner / eine Sat-Antennenleitung verfügt.
 *
 * Hinweis: Zwei Sat-Sender auf **demselben Transponder** (`onid:tsid`) funktionieren auch mit nur
 * einem Tuner und bleiben erlaubt; unterschiedliche Transponder werden sauber unterbunden.
 */
object LoeweSatPipGuard {

    private val SAT_LIST_KEYWORDS = listOf("astra", "hotbird", "eutelsat", "satellit", "dvb-s", "dvbs", " sat", "sat ")
    private val NON_SAT_PREFIXES = listOf("hdmi://", "av://", "drplus://", "http://", "https://", "file://", "radio://")

    /** Erkennt zuverlässig, ob ein Sender über Satellit (DVB-S/S2) empfangen wird. */
    fun isSatelliteChannel(
        locator: String?,
        channelListName: String? = null,
    ): Boolean {
        val loc = locator?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (NON_SAT_PREFIXES.any { loc.startsWith(it) }) return false
        if (
            loc.contains("dvb-s") ||
            loc.contains("dvbs") ||
            loc.contains("satellite") ||
            loc.contains("sat://") ||
            loc.contains("tuner=sat") ||
            loc.contains("frontend=sat") ||
            loc.contains("astra") ||
            loc.contains("hotbird")
        ) {
            return true
        }
        val listLower = " ${channelListName?.trim()?.lowercase(Locale.ROOT).orEmpty()} "
        if (loc.startsWith("channel://") || loc.startsWith("dvb://") || loc.isBlank()) {
            if (SAT_LIST_KEYWORDS.any { listLower.contains(it) }) {
                return true
            }
        }
        return false
    }

    /**
     * Extrahiert einen Transponder-Schlüssel (`onid:tsid`) aus Loewe-Channel-Locators
     * (z. B. `channel://1:1019:10301:...` -> `1:1019`), um Sender auf demselben Sat-Transponder zu erkennen.
     */
    fun extractTransponderKey(locator: String?): String? {
        val loc = locator?.trim().orEmpty()
        if (loc.isBlank()) return null
        val match = Regex("""(?:channel|dvb)://([^/?#]+)""", RegexOption.IGNORE_CASE).find(loc)
            ?.groupValues?.getOrNull(1) ?: return null
        val parts = match.split(':').filter { it.isNotBlank() }
        // Loewe-/DVB-Format: <onid>:<tsid>:<sid>[:<slot>] -> Transponder-Schlüssel <onid>:<tsid>
        return if (parts.size >= 3 && parts[0].all(Char::isDigit) && parts[1].all(Char::isDigit)) {
            "${parts[0]}:${parts[1]}"
        } else {
            null
        }
    }

    /**
     * Ermittelt, ob der TV nur einen nutzbaren Sat-Tuner besitzt:
     * 1. Explizites Nutzer-Override im TV-Profil (`singleSatTunerOverride != null`) hat Vorrang
     *    (z. B. für einen Dual-Tuner-TV an nur 1 Sat-Leitung!).
     * 2. Sonst automatische Ableitung aus Chassis & DR+-Status (`hasInternalDrPlusHdd == false`
     *    bzw. bekannte Single-Tuner-Chassis SL1xx/SL2xx/SL302/SL310/SL312/SL410/SL412/SL415/SL510).
     */
    fun isSingleSatTuner(
        chassis: String,
        drPlusAvailable: Boolean? = null,
        singleSatTunerOverride: Boolean? = null,
    ): Boolean {
        if (singleSatTunerOverride != null) return singleSatTunerOverride
        val caps = LoeweChassisCapabilities.forChassis(chassis, drPlusAvailable)
        val upper = chassis.trim().uppercase(Locale.ROOT)
        val explicitSingleSubChassis = upper.startsWith("SL510") ||
            upper.startsWith("SL410") || upper.startsWith("SL412") || upper.startsWith("SL415") ||
            upper.startsWith("SL302") || upper.startsWith("SL310") || upper.startsWith("SL312") ||
            upper.startsWith("SL1") || upper.startsWith("SL2")
        return explicitSingleSubChassis || drPlusAvailable == false || !caps.hasInternalDrPlusHdd
    }

    fun evaluateSatPipRequest(
        mainLocator: String?,
        pipLocator: String?,
        channelListName: String?,
        chassis: String,
        drPlusAvailable: Boolean?,
        singleSatTunerOverride: Boolean?,
    ): SatPipDecision {
        val mainIsSat = isSatelliteChannel(mainLocator, channelListName)
        val pipIsSat = isSatelliteChannel(pipLocator, channelListName)
        if (!mainIsSat || !pipIsSat) return SatPipDecision.Allow

        val singleTuner = isSingleSatTuner(
            chassis = chassis,
            drPlusAvailable = drPlusAvailable,
            singleSatTunerOverride = singleSatTunerOverride,
        )
        if (!singleTuner) return SatPipDecision.Allow

        val mainTp = extractTransponderKey(mainLocator)
        val pipTp = extractTransponderKey(pipLocator)
        if (mainTp != null && pipTp != null && mainTp == pipTp) {
            return SatPipDecision.Allow
        }

        return SatPipDecision.BlockSingleTuner(
            title = "Sat-PIP nicht möglich (Single-Tuner)",
            message = "Dieser Loewe TV ist mit nur einem Sat-Tuner / einer Sat-Leitung konfiguriert " +
                "(${chassis.ifBlank { "Single-Tuner" }}). Zwei Satelliten-Sender auf unterschiedlichen " +
                "Transpondern können nicht gleichzeitig im Hauptbild und PIP wiedergegeben werden. " +
                "(Falls 2 getrennte Sat-Leitungen an einem Dual-Tuner-TV anliegen, unter TVs → Bearbeiten umstellen.)",
        )
    }
}
