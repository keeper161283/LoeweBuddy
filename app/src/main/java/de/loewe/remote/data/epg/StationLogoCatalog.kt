package de.loewe.remote.data.epg

import android.content.Context
import java.util.Locale

/**
 * Verifizierter Katalog offizieller europäischer & internationaler Senderlogos (transparente PNGs
 * aus dem Open-Source-Verzeichnis `tv-logo/tv-logos`) kombiniert mit dynamischen XMLTV-EPG-Logos
 * (z. B. `open-epg.com`).
 *
 * Der Index `assets/station_logo_index.tsv` enthält > 1.850 vorab verifizierte Pfade (DE/AT/CH/
 * INT/UK/FR/ES/IT) – keine geratenen URLs, keine GitHub-API-Rate-Limits und keine eingebetteten
 * Markenbilder im APK.
 */
object StationLogoCatalog {

    const val TV_LOGOS_RAW_BASE_URL: String =
        "https://raw.githubusercontent.com/tv-logo/tv-logos/main/"

    @Volatile
    private var loadedIndex: Map<String, String>? = null

    /**
     * Lädt den verifizierten Pfad-Index einmalig aus `assets/station_logo_index.tsv`.
     */
    fun getIndex(context: Context?): Map<String, String> {
        loadedIndex?.let { return it }
        if (context == null) return CORE_VERIFIED_FALLBACK
        val parsed = synchronized(this) {
            loadedIndex?.let { return it }
            val map = LinkedHashMap<String, String>(2_048)
            runCatching {
                context.assets.open("station_logo_index.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { rawLine ->
                        val tab = rawLine.indexOf('\t')
                        if (tab > 0 && tab < rawLine.length - 1) {
                            val key = rawLine.substring(0, tab).trim()
                            val relPath = rawLine.substring(tab + 1).trim()
                            if (key.isNotBlank() && relPath.isNotBlank()) {
                                map[key] = relPath
                            }
                        }
                    }
                }
            }
            if (map.isEmpty()) {
                map.putAll(CORE_VERIFIED_FALLBACK)
            }
            loadedIndex = map
            map
        }
        return parsed
    }

    /** Nur für Unit-Tests: injiziert einen eigenen Index ohne Android-Assets. */
    internal fun setIndexForTests(index: Map<String, String>?) {
        loadedIndex = index
    }

    /**
     * Liefert die priorisierte Liste echter Stationslogo-URLs für einen Sendernamen:
     * 1. Verifiziertes offizielles transparentes PNG aus `tv-logo/tv-logos` (exakt / Alias / Regional-Fallback)
     * 2. Dynamisches Senderlogo aus dem EPG-Anbieter (`open-epg.com` / XMLTV `<channel><icon/>`)
     * 3. TV-eigene Thumbnail-URL (`/lt0/xetn/...`) als letzter Netzwerk-Fallback
     */
    fun resolveCandidateUrls(
        context: Context?,
        channelName: String,
        epgLogos: Map<String, String> = emptyMap(),
        tvLogoUrl: String? = null,
    ): List<String> {
        val cleanName = channelName.trim()
        if (cleanName.isBlank()) {
            return listOfNotNull(tvLogoUrl?.trim()?.takeIf { it.isNotBlank() })
        }

        val index = getIndex(context)
        val result = LinkedHashSet<String>(4)

        // 1. Verifiziertes offizielles PNG aus tv-logo/tv-logos
        resolveTvLogoRelativePath(cleanName, index)?.let { relPath ->
            result += TV_LOGOS_RAW_BASE_URL + relPath
        }

        // 2. EPG-Anbieter-Logo (XMLTV <channel><icon src="..."/>)
        resolveEpgLogoUrl(cleanName, epgLogos)?.let { url ->
            if (ExternalEpgRepository.isValidStationLogoUrl(url)) {
                result += url
            }
        }

        // 3. TV-LAN-Thumbnail-URL als letzter Fallback
        tvLogoUrl?.trim()?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }?.let { result += it }

        return result.toList()
    }

    /**
     * Ermittelt den exakten relativen PNG-Pfad im `tv-logo/tv-logos`-Index für einen Sendernamen.
     */
    fun resolveTvLogoRelativePath(
        channelName: String,
        index: Map<String, String>,
    ): String? {
        if (index.isEmpty()) return null
        val candidates = buildLookupKeys(channelName)
        for (key in candidates) {
            index[key]?.let { return it }
            STATION_ALIASES[key]?.let { alias ->
                index[alias]?.let { return it }
            }
        }

        // Regional-/Subkanal-Präfixe (z. B. "wdrkoeln" -> "wdr", "ndrfsnds" -> "ndr",
        // "brfernsehensued" -> "brfernsehen", "skysportbundesliga1" -> "skysportbundesliga")
        val primary = candidates.firstOrNull().orEmpty()
        for ((prefix, targetKey) in REGIONAL_PREFIX_TARGETS) {
            if (primary.startsWith(prefix)) {
                index[targetKey]?.let { return it }
            }
        }
        return null
    }

    /**
     * Ermittelt die beste EPG-Anbieter-Logo-URL aus der gecachten XMLTV-Map.
     */
    fun resolveEpgLogoUrl(
        channelName: String,
        epgLogos: Map<String, String>,
    ): String? {
        if (epgLogos.isEmpty()) return null
        val norm = ExternalEpgRepository.normalizeChannelKey(channelName)
        if (norm.isNotBlank()) {
            epgLogos[norm]?.let { return it }
            STATION_ALIASES[norm]?.let { alias -> epgLogos[alias]?.let { return it } }
        }
        for (key in buildLookupKeys(channelName)) {
            epgLogos[key]?.let { return it }
            STATION_ALIASES[key]?.let { alias -> epgLogos[alias]?.let { return it } }
        }
        return null
    }

    /**
     * Erzeugt geordnete Normalisierungs-Schlüssel vom spezifischsten zum allgemeinsten:
     * z. B. `"WDR Köln HD"` -> `["wdrkoeln", "wdr"]`, `"Das Erste HD (DE)"` -> `["daserste"]`.
     */
    internal fun buildLookupKeys(rawName: String): List<String> {
        val base = rawName
            .lowercase(Locale.ROOT)
            .replace("\u00AD", "")
            .replace("ä", "ae")
            .replace("ö", "oe")
            .replace("ü", "ue")
            .replace("ß", "ss")
            .replace("+", "plus")
            .replace("&", "and")
            .replace(Regex("\\.(de|at|ch|uk|fr|es|it|jp)\\b"), "")
            .replace(Regex("\\([^)]*\\)"), " ")
            .trim()

        val withoutQuality = base
            .replace(Regex("\\b(uhd|4k|fhd|hd|sd|hdr|hlg|raw|alt|hevc|dvb|sat|kabel|a|d|ch|at|de|austria|schweiz|deutschland|germany|television)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val keys = LinkedHashSet<String>(6)
        fun addKey(s: String) {
            val compact = s.replace(Regex("[^a-z0-9]"), "")
            if (compact.length >= 2) keys += compact
        }

        // 1. Spezifisch ohne Qualitäts-Suffix (z. B. "brfernsehensued", "skysportbundesliga1", "orf1")
        addKey(withoutQuality)

        // 2. Ohne "fs"/"fernsehen" (z. B. "ndr fs nds" -> "ndrnds", "hr-fernsehen" -> "hr")
        val withoutFs = withoutQuality
            .replace(Regex("\\b(fernsehen|fs)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        addKey(withoutFs)

        // 3. Ohne Regional-Zusätze (z. B. "wdr koeln" -> "wdr", "swr bw" -> "swr")
        val withoutRegion = withoutFs
            .replace(
                Regex(
                    "\\b(nord|sued|west|ost|bw|rp|nds|hh|mv|sh|berlin|brandenburg|sachsen|anhalt|thueringen|koeln|aachen|bielefeld|bonn|dortmund|duesseldorf|duisburg|essen|muenster|siegen|wuppertal|franken|altbayern|schwaben|hessen|saar|bremen)\\b",
                ),
                " ",
            )
            .replace(Regex("\\s+"), " ")
            .trim()
        addKey(withoutRegion)

        // 4. Vollständiger Ausgangsname kompakt (z. B. "servustv", "bibeltv", "weltderwunder")
        addKey(base.replace(Regex("\\b(uhd|4k|fhd|hd|sd)\\b"), " "))
        addKey(base)

        // 5. EPG-Standard-Key
        val epgKey = ExternalEpgRepository.normalizeChannelKey(rawName)
        if (epgKey.length >= 2) keys += epgKey

        return keys.toList()
    }

    /**
     * Häufige Astra-/Kabel-/EPG-Schreibweisen -> verifizierte Schlüssel in `station_logo_index.tsv`.
     */
    private val STATION_ALIASES: Map<String, String> = mapOf(
        "ard" to "daserste",
        "arddaserste" to "daserste",
        "erste" to "daserste",
        "daserste" to "daserste",
        "ardalpha" to "ardalpha",
        "bralpha" to "ardalpha",
        "tagesschau" to "tagesschau24",
        "ardone" to "one",
        "einsfestival" to "one",
        "zdf" to "zdf",
        "zdfneo" to "zdfneo",
        "zdfinfo" to "zdfinfo",
        "3sat" to "3sat",
        "dreisat" to "3sat",
        "arte" to "arte",
        "phoenix" to "phoenix",
        "kika" to "kika",
        "kinderkanal" to "kika",
        "rtl" to "rtl",
        "rtltelevision" to "rtl",
        "rtl2" to "rtlzwei",
        "rtlii" to "rtlzwei",
        "rtlzwei" to "rtlzwei",
        "superrtl" to "superrtl",
        "srtl" to "superrtl",
        "rtlnitro" to "nitro",
        "nitro" to "nitro",
        "rtlplus" to "rtlup",
        "rtlup" to "rtlup",
        "vox" to "vox",
        "voxup" to "voxup",
        "ntv" to "ntv",
        "sat1" to "sat1",
        "sateins" to "sat1",
        "sat1gold" to "sat1gold",
        "sat1emotions" to "sat1emotions",
        "pro7" to "prosieben",
        "prosieben" to "prosieben",
        "pro7maxx" to "prosiebenmaxx",
        "prosiebenmaxx" to "prosiebenmaxx",
        "pro7fun" to "prosiebenfun",
        "prosiebenfun" to "prosiebenfun",
        "kabel1" to "kabeleins",
        "kabeleins" to "kabeleins",
        "kabel1doku" to "kabeleinsdoku",
        "kabeleinsdoku" to "kabeleinsdoku",
        "kabel1classics" to "kabeleinsclassics",
        "kabeleinsclassics" to "kabeleinsclassics",
        "sixx" to "sixx",
        "dmax" to "dmax",
        "tlc" to "tlc",
        "tele5" to "tele5",
        "welt" to "welt",
        "n24" to "welt",
        "n24doku" to "n24doku",
        "sport1" to "sport1",
        "dsf" to "sport1",
        "eurosport" to "eurosport1",
        "eurosport1" to "eurosport1",
        "eurosport2" to "eurosport2",
        "servus" to "servustv",
        "servustv" to "servustv",
        "servustvdeutschland" to "servustv",
        "servustvoesterreich" to "servustv",
        "df1" to "df1",
        "comedycentral" to "comedycentral",
        "disney" to "disneychannel",
        "disneychannel" to "disneychannel",
        "toggo" to "toggoplus",
        "toggoplus" to "toggoplus",
        "deluxe" to "deluxemusic",
        "deluxemusic" to "deluxemusic",
        "bibel" to "bibeltv",
        "bibeltv" to "bibeltv",
        "nickelodeon" to "nick",
        "nick" to "nick",
        "sr" to "srfernsehen",
        "srfernsehen" to "srfernsehen",
        "rb" to "radiobremen",
        "radiobremen" to "radiobremen",
        "radiobrementv" to "radiobremen",
        "br" to "brfernsehen",
        "brfernsehen" to "brfernsehen",
        "bayerischesfernsehen" to "brfernsehen",
        "hr" to "hr",
        "hrfernsehen" to "hr",
        "mdr" to "mdr",
        "ndr" to "ndr",
        "wdr" to "wdr",
        "swr" to "swr",
        "rbb" to "rbb",
        "orfeins" to "orf1",
        "orf1" to "orf1",
        "orf2" to "orf2",
        "orf2e" to "orf2europe",
        "orfiii" to "orf3",
        "orf3" to "orf3",
        "orfsport" to "orfsportplus",
        "orfsportplus" to "orfsportplus",
        "atv" to "atv",
        "atv2" to "atv2",
        "puls4" to "puls4",
        "puls24" to "puls24",
        "srf1" to "srf1",
        "sf1" to "srf1",
        "srf2" to "srfzwei",
        "sf2" to "srfzwei",
        "srfzwei" to "srfzwei",
        "srfinfo" to "srfinfo",
        "3plus" to "3plus",
        "skycinemapremieren" to "skycinemapremiere",
        "skycinemapremierenplus24" to "skycinemapremiereplus24",
        "skycinemaspecial" to "skycinemahighlights",
        "skysportbundesliga" to "skysportbundesliga",
        "skysportf1" to "skysportf1",
        "skysportformel1" to "skysportf1",
        "skysportnews" to "skysportnews",
        "skysporttopevent" to "skysporttopevent",
        "skysportpremierleague" to "skysportpremierleague",
        "skysportmix" to "skysportmix",
        "skysporttennis" to "skysporttennis",
        "skysportgolf" to "skysportgolf",
        "sky1" to "skyone",
        "skyone" to "skyone",
        "skyatlantic" to "skyatlantic",
        "skykrimi" to "skykrimi",
        "skyreplay" to "skyreplay",
        "skydocumentaries" to "skydocumentaries",
        "skynature" to "skynature",
        "skycrime" to "skycrime",
        "skyshowcase" to "skyshowcase",
        "dazn" to "dazn",
        "dazn1" to "dazn1",
        "dazn2" to "dazn2",
        "cnn" to "cnninternational",
        "cnnint" to "cnninternational",
        "cnninternational" to "cnninternational",
        "euronews" to "euronewsdeutsch",
        "euronewsgerman" to "euronewsdeutsch",
        "bbcworld" to "bbcworldnews",
        "bbcworldnews" to "bbcworldnews",
        "bbcnews" to "bbcnews",
        "bbc1" to "bbcone",
        "bbc2" to "bbctwo",
        "itv1" to "itv1",
        "itv2" to "itv2",
        "channel4" to "channel4",
        "tf1" to "tf1",
        "france2" to "france2",
        "france3" to "france3",
        "france5" to "france5",
        "m6" to "m6",
        "rai1" to "rai1",
        "rai2" to "rai2",
        "rai3" to "rai3",
        "la1" to "la1",
        "antena3" to "antena3",
        "telecinco" to "telecinco",
        "warnerfilm" to "warnertvfilm",
        "warnerserie" to "warnertvserie",
        "warnercomedy" to "warnertvcomedy",
        "discovery" to "discoverychannel",
        "natgeo" to "nationalgeographic",
        "natgeowild" to "nationalgeographicwild",
        "historychannel" to "history",
        "crimeinvestigation" to "crimeandinvestigation",
        "13thstreet" to "13thstreet",
        "syfy" to "syfy",
        "universal" to "universaltv",
        "heimatkanal" to "heimatkanal",
        "romancetv" to "romancetv",
        "kinowelt" to "kinowelt",
        "anixe" to "anixe",
        "anixeplus" to "anixeplus",
        "hse" to "hse",
        "hse24" to "hse",
        "qvc" to "qvc",
        "qvc2" to "qvc2",
    )

    private val REGIONAL_PREFIX_TARGETS: List<Pair<String, String>> = listOf(
        "wdr" to "wdr",
        "ndr" to "ndr",
        "swr" to "swr",
        "mdr" to "mdr",
        "rbb" to "rbb",
        "brfernsehen" to "brfernsehen",
        "hrfernsehen" to "hr",
        "srfernsehen" to "srfernsehen",
        "skysportbundesliga" to "skysportbundesliga",
        "skysportaustria" to "skysportaustria1",
        "skysport" to "skysporttopevent",
        "skycinema" to "skycinema",
        "orf2" to "orf2",
        "rtlregional" to "rtl",
        "sat1regional" to "sat1",
    )

    /** Kompakter Kern-Fallback falls Assets (z. B. in reinen JVM-Unit-Tests) nicht geladen sind. */
    private val CORE_VERIFIED_FALLBACK: Map<String, String> = mapOf(
        "daserste" to "countries/germany/das-erste-de.png",
        "zdf" to "countries/germany/zdf-de.png",
        "zdfneo" to "countries/germany/zdf-neo-de.png",
        "zdfinfo" to "countries/germany/zdf-info-de.png",
        "3sat" to "countries/germany/3sat-de.png",
        "arte" to "countries/germany/arte-de.png",
        "rtl" to "countries/germany/rtl-de.png",
        "rtlzwei" to "countries/germany/rtl-zwei-de.png",
        "superrtl" to "countries/germany/hd/super-rtl-hd-de.png",
        "nitro" to "countries/germany/nitro-de.png",
        "rtlup" to "countries/germany/rtl-up-de.png",
        "vox" to "countries/germany/vox-de.png",
        "sat1" to "countries/germany/sat-1-de.png",
        "prosieben" to "countries/germany/pro-sieben-de.png",
        "kabeleins" to "countries/germany/kabel-eins-de.png",
        "sixx" to "countries/germany/sixx-de.png",
        "wdr" to "countries/germany/wdr-de.png",
        "ndr" to "countries/germany/ndr-de.png",
        "swr" to "countries/germany/swr-de.png",
        "brfernsehen" to "countries/germany/br-fernsehen-de.png",
        "mdr" to "countries/germany/mdr-de.png",
        "hr" to "countries/germany/hr-de.png",
        "rbb" to "countries/germany/rbb-de.png",
        "phoenix" to "countries/germany/phoenix-de.png",
        "kika" to "countries/germany/kika-de.png",
        "orf1" to "countries/austria/orf1-at.png",
        "orf2" to "countries/austria/orf2-at.png",
        "orf3" to "countries/austria/orf3-at.png",
        "srf1" to "countries/switzerland/srf-1-ch.png",
        "srfzwei" to "countries/switzerland/srf-zwei-ch.png",
    )
}
