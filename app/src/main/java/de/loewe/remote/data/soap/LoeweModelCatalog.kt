package de.loewe.remote.data.soap

/**
 * Vorlage zum schnellen manuellen Einlernen eines Loewe TV-Modells inkl. passendem Sub-Chassis.
 */
data class LoeweTeachInPreset(
    val modelName: String,
    val defaultChassis: String,
    val family: LoeweChassisFamily,
    val shortNote: String,
)

/**
 * Zuordnung von Loewe TV-Modellen anhand von `ModelName`, `NetworkHostName`/`DeviceName`
 * oder echten 5-stelligen Loewe-Artikelnummern-Präfixen sowie kuratierte Einlern-Vorlagen
 * für SL5xx, SL4xx, SL3xx, SL2xx, SL1xx und MB180.
 */
object LoeweModelCatalog {

    /**
     * Exakte 8-stellige Artikelnummern-Präfixe für Fälle, bei denen ein 5-stelliges Präfix
     * je nach Suffix unterschiedliche Modelle bezeichnet (aus Loewe-Originalhandbüchern).
     */
    private val exactArticlePrefixToModel: List<Pair<String, String>> = listOf(
        // bild 4.55 OLED (SL415) nutzt 57441W90, während 57441x00 / 57441x50 der bild 5.55 OLED (SL420) ist
        "57441W90" to "Loewe bild 4.55 OLED",
        // bild 5.32 DR+ (SL320F) vs. bild 5.32 (SL310F)
        "56426W55" to "Loewe bild 5.32 DR+",
        "56426T55" to "Loewe bild 5.32 DR+",
        "56426U55" to "Loewe bild 5.32 DR+",
    )

    private val articlePrefixToModel: List<Pair<String, String>> = listOf(
        // SL5xx-Serie (SL520 / SL510)
        "59460" to "Loewe bild v.48 dr+",
        "59461" to "Loewe bild v.55 dr+",
        "59462" to "Loewe bild v.65 dr+",
        "60410" to "Loewe bild v.48 dr+",
        "60411" to "Loewe bild v.55 dr+",
        "60412" to "Loewe bild v.65 dr+",
        "60420" to "Loewe bild v.48 dr+",
        "60421" to "Loewe bild v.55 dr+",
        "60422" to "Loewe bild v.65 dr+",
        "59470" to "Loewe bild s.77",
        "60470" to "Loewe bild s.77",
        "59450" to "Loewe bild 5.55 OLED",
        "59451" to "Loewe bild 5.65 OLED",
        "59430" to "Loewe bild 3.43",
        "59431" to "Loewe bild 3.49",
        "59432" to "Loewe bild 3.55 OLED",
        "59433" to "Loewe bild 3.65 OLED",
        "59420" to "Loewe bild 2.43",
        "59421" to "Loewe bild 2.49",
        // Reference-Serie (SL320 / SL420 – verifiziert aus Reference_55_85.pdf & Datenblättern)
        "54435" to "Loewe Reference 85",
        "56445" to "Loewe Reference 85",
        "54434" to "Loewe Reference 75",
        "54433" to "Loewe Reference 55",
        // bild 9 (SL420 OLED – verifiziert aus bild Universal Handbuch S. 146)
        "56441" to "Loewe bild 9.65",
        "56440" to "Loewe bild 9.55",
        // bild 7 (SL420 OLED – ausschließlich 55", 65", 77", verifiziert aus bild Universal S. 149)
        "56433" to "Loewe bild 7.55",
        "56435" to "Loewe bild 7.55",
        "56436" to "Loewe bild 7.65",
        "56437" to "Loewe bild 7.77",
        // bild 5 OLED / set (SL420 – verifiziert aus bild Universal S. 152)
        "57440" to "Loewe bild 5.65 OLED",
        "57441" to "Loewe bild 5.55 OLED",
        // bild 5 LCD (SL420 / SL320F / SL310F – verifiziert aus bild Universal S. 156)
        "56428" to "Loewe bild 5.55",
        "56430" to "Loewe bild 5.48",
        "56427" to "Loewe bild 5.40",
        "56426" to "Loewe bild 5.32",
        // bild 3 (2017 OLED & LCD, SL410 / SL420 – verifiziert aus bild Universal S. 163)
        "57461" to "Loewe bild 3.55 OLED",
        "57419" to "Loewe bild 3.49",
        "57420" to "Loewe bild 3.43",
        // bild 3 (SL410 / SL415 / SL310F – verifiziert aus bild Universal S. 166)
        "56460" to "Loewe bild 3.55",
        "56459" to "Loewe bild 3.48",
        "56458" to "Loewe bild 3.40",
        "56455" to "Loewe bild 3.40 Full HD",
        // bild 1 (SL410 / SL412 / SL302 – verifiziert aus bild Universal S. 171)
        "56407" to "Loewe bild 1.65",
        "56402" to "Loewe bild 1.55",
        "56404" to "Loewe bild 1.40",
        "56405" to "Loewe bild 1.32",
        // Connect (SL320 / SL320F / SL420 – verifiziert aus Connect_32DR-55.pdf S. 132)
        "54443" to "Loewe Connect 55",
        "54444" to "Loewe Connect 48",
        "54445" to "Loewe Connect 40",
        "54446" to "Loewe Connect 32 DR+",
        "54420" to "Loewe Connect 32",
        "54421" to "Loewe Connect 40",
        "54422" to "Loewe Connect 48",
        "54423" to "Loewe Connect 55",
        // Art UHD / Full HD (SL310 / SL310F / SL410 – verifiziert aus Art_40_55.pdf S. 124)
        // Suffixe: W80/T80/U80 = SL310 · W87/T87/U87 = SL410
        "54459" to "Loewe Art 55 UHD",
        "54458" to "Loewe Art 48 UHD",
        "54457" to "Loewe Art 40 UHD",
        "54450" to "Loewe Art 40 Full HD",
        "55457" to "Loewe Art 40 UHD",
        "55458" to "Loewe Art 48 UHD",
        "55459" to "Loewe Art 55 UHD",
        "55407" to "Loewe Art 40 Full HD",
        "55408" to "Loewe Art 48 Full HD",
        "55409" to "Loewe Art 55 Full HD",
        "54410" to "Loewe Art 40 UHD",
        "54411" to "Loewe Art 48 UHD",
        "54412" to "Loewe Art 55 UHD",
        "54413" to "Loewe Art 60 UHD",
        // One (SL302 / SL310)
        "55430" to "Loewe One 40",
        "55431" to "Loewe One 55",
        // SL2xx-Serie (SL220 / SL221)
        "52440" to "Loewe Reference ID 40",
        "52441" to "Loewe Reference ID 46",
        "52442" to "Loewe Reference ID 55",
        "52430" to "Loewe Individual Slim Frame 40",
        "52431" to "Loewe Individual Slim Frame 46",
        "52432" to "Loewe Individual Slim Frame 55",
        "52420" to "Loewe Connect ID 32 DR+",
        "52421" to "Loewe Connect ID 40 DR+",
        "52422" to "Loewe Connect ID 46 DR+",
        "52423" to "Loewe Connect ID 55 DR+",
        // SL1xx-Serie (SL150 / SL151 / SL155 / SL190)
        "51420" to "Loewe Connect ID 32 (SL155)",
        "51421" to "Loewe Connect ID 40 (SL155)",
        "51422" to "Loewe Connect ID 46 (SL155)",
        "50430" to "Loewe Individual Compose 3D (SL151)",
        "50440" to "Loewe Reference 52 (SL151)",
        "50410" to "Loewe Art LED (SL150)",
        "51415" to "Loewe Art 46 3D (SL150)",
        // MB180-Serie
        "51460" to "Loewe Connect 22 SL",
        "51461" to "Loewe Connect 26 SL",
        "51450" to "Loewe Xelos 32",
        "51451" to "Loewe Xelos 40",
        "51452" to "Loewe Xelos 46",
    )

    /**
     * Kuratierte Modell-Vorlagen zum Einlernen (gruppiert nach Chassis-Generation).
     */
    val teachInPresets: List<LoeweTeachInPreset> = listOf(
        // SL5xx
        LoeweTeachInPreset("Loewe bild v.48 dr+", "SL520", LoeweChassisFamily.SL5XX, "OLED · Dual-Tuner DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe bild v.55 dr+", "SL520", LoeweChassisFamily.SL5XX, "OLED · Dual-Tuner DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe bild v.65 dr+", "SL520", LoeweChassisFamily.SL5XX, "OLED · Dual-Tuner DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe bild s.77", "SL520", LoeweChassisFamily.SL5XX, "77\" OLED · DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe bild 5.55 / 5.65 OLED", "SL520", LoeweChassisFamily.SL5XX, "OLED · DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe bild 3.43 / 3.49 / 3.55 / 3.65", "SL510", LoeweChassisFamily.SL5XX, "USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe bild 2.43 / 2.49", "SL510", LoeweChassisFamily.SL5XX, "Single-Tuner · SOAP 905"),
        // SL4xx
        LoeweTeachInPreset("Loewe Reference 55 / 75 / 85", "SL420", LoeweChassisFamily.SL4XX, "Art.-Nr. 54433–54435 · DR+ HDD · SOAP 905"),
        LoeweTeachInPreset("Loewe bild 7.55 / 7.65 / 7.77", "SL420", LoeweChassisFamily.SL4XX, "Art.-Nr. 56435–56437 · OLED · DR+ HDD"),
        LoeweTeachInPreset("Loewe bild 9.55 / 9.65", "SL420", LoeweChassisFamily.SL4XX, "Art.-Nr. 56440–56441 · OLED · DR+ HDD"),
        LoeweTeachInPreset("Loewe bild 5.55 / 5.65 OLED", "SL420", LoeweChassisFamily.SL4XX, "Art.-Nr. 57440–57441 · OLED · DR+ HDD"),
        LoeweTeachInPreset("Loewe bild 5 (32–55\" LCD)", "SL420", LoeweChassisFamily.SL4XX, "Art.-Nr. 56426–56430 · DR+ HDD"),
        LoeweTeachInPreset("Loewe bild 4.55 OLED", "SL415", LoeweChassisFamily.SL4XX, "Art.-Nr. 57441W90 · OLED · USB-DR+"),
        LoeweTeachInPreset("Loewe bild 3.43 / 3.49 / 3.55 OLED", "SL410", LoeweChassisFamily.SL4XX, "Art.-Nr. 57419/57420/57461 · USB-DR+"),
        LoeweTeachInPreset("Loewe bild 3 / bild 1 (SL410 / SL412)", "SL410", LoeweChassisFamily.SL4XX, "Art.-Nr. 56402–56407 / 56458–56460"),
        LoeweTeachInPreset("Loewe Connect 40 / 48 / 55 UHD", "SL420", LoeweChassisFamily.SL4XX, "Art.-Nr. 54443–54445 · DR+ HDD"),
        LoeweTeachInPreset("Loewe Art 40 UHD (SL410)", "SL410", LoeweChassisFamily.SL4XX, "Art.-Nr. 54457 (W87/T87/U87) · USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe Art 48 UHD (SL410)", "SL410", LoeweChassisFamily.SL4XX, "Art.-Nr. 54458 (W87/T87/U87) · USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe Art 55 UHD (SL410)", "SL410", LoeweChassisFamily.SL4XX, "Art.-Nr. 54459 (W87/T87/U87) · USB-DR+ · SOAP 905"),
        // SL3xx
        LoeweTeachInPreset("Loewe Reference 55 / 75 / 85 (SL320)", "SL320", LoeweChassisFamily.SL3XX, "Art.-Nr. 54433–54435 · DR+ HDD"),
        LoeweTeachInPreset("Loewe Connect 32 DR+ / 40 / 48 / 55", "SL320", LoeweChassisFamily.SL3XX, "Art.-Nr. 54443–54446 · SL320 / SL320F"),
        LoeweTeachInPreset("Loewe Art 40 UHD (SL310)", "SL310", LoeweChassisFamily.SL3XX, "Art.-Nr. 54457 (W80/T80/U80) · USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe Art 48 UHD (SL310)", "SL310", LoeweChassisFamily.SL3XX, "Art.-Nr. 54458 (W80/T80/U80) · USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe Art 55 UHD (SL310)", "SL310", LoeweChassisFamily.SL3XX, "Art.-Nr. 54459 (W80/T80/U80) · USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe Art 40 / 48 / 55 Full HD (SL310F)", "SL310F", LoeweChassisFamily.SL3XX, "Art.-Nr. 54450 / 55407–55409 · USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe bild 1 / bild 3 (SL312)", "SL312", LoeweChassisFamily.SL3XX, "USB-DR+ · SOAP 905"),
        LoeweTeachInPreset("Loewe One 40 / 55", "SL302", LoeweChassisFamily.SL3XX, "Basis SOAP 905"),
        // SL2xx
        LoeweTeachInPreset("Loewe Reference ID 40 / 46 / 55", "SL220", LoeweChassisFamily.SL2XX, "Legacy SOAP 905 + DR+"),
        LoeweTeachInPreset("Loewe Individual Slim Frame", "SL220", LoeweChassisFamily.SL2XX, "Legacy SOAP 905 + DR+"),
        LoeweTeachInPreset("Loewe Connect ID DR+ (SL221)", "SL221", LoeweChassisFamily.SL2XX, "Legacy SOAP 905 + DR+"),
        // SL1xx
        LoeweTeachInPreset("Loewe Connect ID (SL155)", "SL155", LoeweChassisFamily.SL1XX, "Assist Media · Teil-SOAP + DLNA"),
        LoeweTeachInPreset("Loewe Individual Compose / Ref. 52", "SL151", LoeweChassisFamily.SL1XX, "MediaNet · DLNA / MediaHome"),
        LoeweTeachInPreset("Loewe Art / Connect LED (SL150)", "SL150", LoeweChassisFamily.SL1XX, "MediaNet · DLNA / MediaHome"),
        // MB180
        LoeweTeachInPreset("Loewe Connect 22 / 26 SL (MB180)", "MB180", LoeweChassisFamily.MB180, "DLNA / MediaHome (DMP)"),
        LoeweTeachInPreset("Loewe Xelos 22–46 (MB180)", "MB180", LoeweChassisFamily.MB180, "DLNA / MediaHome (DMP)"),
    )

    fun presetsForFamily(family: LoeweChassisFamily): List<LoeweTeachInPreset> =
        teachInPresets.filter { it.family == family }

    /**
     * Ermittelt einen zuverlässigen Loewe-Modellnamen (z. B. `Loewe Reference 85`, `Loewe bild v.55 dr+`).
     *
     * Priorität:
     * 1. Expliziter, nicht-generischer Modellname vom TV (`explicitModel`)
     * 2. Expliziter Netzwerk-/Gerätename (`deviceName`, z. B. `NetworkHostName = "Loewe bild 7.55"`)
     * 3. Exaktes 5-stelliges Artikelnummern-Präfix (ausschließlich auf `articleNumber`, nie über zufällige UUID-Ziffern!)
     */
    fun resolveModelName(
        explicitModel: String? = null,
        articleNumber: String? = null,
        serialNumber: String? = null,
        deviceName: String? = null,
        rawFields: Map<String, String> = emptyMap(),
    ): String? {
        // 1. Expliziter Modellname vom TV, sofern aussagekräftig
        sanitizeModelName(explicitModel)?.let { return it }

        // 2. Host-/Gerätename (SL420/SL520 liefert hier exakt z. B. "Loewe Reference 85" oder "Loewe bild v.55")
        sanitizeModelName(deviceName)?.let { return it }
        sanitizeModelName(rawFields["networkhostname"] ?: rawFields["NetworkHostName"])?.let { return it }
        sanitizeModelName(rawFields["streamingservername"] ?: rawFields["StreamingServerName"])?.let { return it }

        // 3. Artikelnummern-Präfix ausschließlich gegen Artikelnummer bzw. kombinierte Artikel-Seriennummer (z. B. 54435L47-00142)
        val candidates = buildList {
            val cleanArticle = articleNumber?.trim().orEmpty()
            if (cleanArticle.isNotBlank()) add(cleanArticle)
            val cleanSerial = serialNumber?.trim().orEmpty()
            if (cleanSerial.matches(Regex("^\\d{5}[A-Za-z]\\d{2}.*"))) add(cleanSerial)
        }
        for (candidate in candidates) {
            val upperCompact = candidate.uppercase().filter { it.isLetterOrDigit() }
            if (upperCompact.length >= 8) {
                for ((exactPrefix, model) in exactArticlePrefixToModel) {
                    if (upperCompact.startsWith(exactPrefix)) {
                        return model
                    }
                }
            }
            val digitsOnly = candidate.filter { it.isDigit() }
            if (digitsOnly.length >= 5) {
                for ((prefix, model) in articlePrefixToModel) {
                    if (digitsOnly.startsWith(prefix)) {
                        return model
                    }
                }
            }
        }
        return null
    }

    private fun sanitizeModelName(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
            .removePrefix("TV:")
            .removePrefix("tv:")
            .replace("\u00AD", "")
            .trim()
        if (cleaned.isBlank() || isGenericOrChassis(cleaned)) return null
        // Korrigiert das nie existierende "bild 7.40" / "bild 7,40" (bild 7 gab es ab 55")
        if (cleaned.matches(Regex("(?i)(loewe\\s+)?bild\\s*7[.,]40.*"))) {
            return "Loewe bild 7.55"
        }
        return cleaned
    }

    private fun isGenericOrChassis(value: String): Boolean {
        val trimmed = value.trim()
        if (CHASSIS_REGEX.matches(trimmed)) return true
        val lower = trimmed.lowercase()
        return lower == "loewe" ||
            lower == "loewe tv" ||
            lower == "loewe mediaserver" ||
            lower == "mediaserver" ||
            lower.contains("dr+ server") ||
            lower.contains("mediarenderer") ||
            lower.contains("multiroom")
    }

    private val CHASSIS_REGEX = Regex("^(SL\\d{3}[A-Z]?|MB180)$", RegexOption.IGNORE_CASE)
}
