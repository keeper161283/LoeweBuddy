package de.loewe.remote.data.epg

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StationLogoCatalogTest {

    @After
    fun tearDown() {
        StationLogoCatalog.setIndexForTests(null)
    }

    private fun loadBundledAssetIndex(): Map<String, String> {
        val candidates = listOf(
            File("src/main/assets/station_logo_index.tsv"),
            File("app/src/main/assets/station_logo_index.tsv"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("station_logo_index.tsv not found from ${File(".").absolutePath}")
        val map = LinkedHashMap<String, String>(2_048)
        file.readLines(Charsets.UTF_8).forEach { line ->
            val tab = line.indexOf('\t')
            if (tab > 0 && tab < line.length - 1) {
                map[line.substring(0, tab).trim()] = line.substring(tab + 1).trim()
            }
        }
        return map
    }

    @Test
    fun bundledStationLogoIndex_containsVerifiedOfficialLogosForMajorDachAndEuChannels() {
        val index = loadBundledAssetIndex()
        assertTrue("Expected > 1500 verified station logos, got ${index.size}", index.size > 1_500)
        StationLogoCatalog.setIndexForTests(index)

        val expectedSuffixes = mapOf(
            "Das Erste HD" to "countries/germany/das-erste-de.png",
            "ZDF HD" to "countries/germany/zdf-de.png",
            "zdf_neo HD" to "countries/germany/zdf-neo-de.png",
            "ZDFinfo HD" to "countries/germany/zdf-info-de.png",
            "3sat HD" to "countries/germany/3sat-de.png",
            "arte HD" to "countries/germany/arte-de.png",
            "RTL Television" to "countries/germany/rtl-de.png",
            "RTL2 HD" to "countries/germany/rtl-zwei-de.png",
            "SUPER RTL HD" to "countries/germany/hd/super-rtl-hd-de.png",
            "NITRO HD" to "countries/germany/nitro-de.png",
            "RTLup" to "countries/germany/rtl-up-de.png",
            "SAT.1 HD" to "countries/germany/sat-1-de.png",
            "ProSieben HD" to "countries/germany/pro-sieben-de.png",
            "kabel eins HD" to "countries/germany/kabel-eins-de.png",
            "VOX HD" to "countries/germany/vox-de.png",
            "n-tv HD" to "countries/germany/ntv-de.png",
            "WELT HD" to "countries/germany/welt-de.png",
            "WDR Köln HD" to "countries/germany/wdr-de.png",
            "NDR FS NDS HD" to "countries/germany/ndr-de.png",
            "SWR BW HD" to "countries/germany/swr-bw-de.png",
            "BR Fernsehen Süd HD" to "countries/germany/br-de.png",
            "MDR Sachsen HD" to "countries/germany/mdr-de.png",
            "hr-fernsehen HD" to "countries/germany/hr-de.png",
            "rbb Berlin HD" to "countries/germany/rbb-berlin-de.png",
            "SR Fernsehen HD" to "countries/germany/sr-fernsehen-de.png",
            "ORF 1 HD" to "countries/austria/orf1-at.png",
            "ORF III HD" to "countries/austria/orf3-at.png",
            "ATV HD" to "countries/austria/atv-at.png",
            "SRF zwei HD" to "countries/switzerland/srf-zwei-ch.png",
            "Sky Cinema Premieren HD" to "countries/germany/sky-cinema-premiere-de.png",
            "Sky Sport Bundesliga 1 HD" to "countries/germany/sky-sport/sky-sport-bundesliga-1-de.png",
            "Sky Sport News HD" to "countries/germany/sky-sport/sky-sport-news-de.png",
            "CNN Int." to "countries/international/cnn-international-int.png",
            "EURONEWS" to "countries/international/euro-news-int.png",
        )

        for ((channelName, expectedRelPath) in expectedSuffixes) {
            val resolved = StationLogoCatalog.resolveTvLogoRelativePath(channelName, index)
            assertNotNull("No logo resolved for '$channelName'", resolved)
            assertEquals("Unexpected logo for '$channelName'", expectedRelPath, resolved)
        }
    }

    @Test
    fun resolveCandidateUrls_prioritizesOfficialStationLogoThenEpgThenTvLan() {
        val index = loadBundledAssetIndex()
        StationLogoCatalog.setIndexForTests(index)

        val epgLogos = mapOf(
            "daserste" to "https://images.open-epg.com/x250.png",
            "meinerregional" to "https://images.open-epg.com/9999.png",
            "broken" to "https://images.open-epg.com/nologo.png",
        )
        val tvLanUrl = "http://192.168.178.121:1543/lt0/xetn/0/test"

        // 1. Bekannter Sender: tv-logos zuerst, dann EPG-Anbieter, dann TV-LAN
        val dasErsteUrls = StationLogoCatalog.resolveCandidateUrls(
            context = null,
            channelName = "Das Erste HD",
            epgLogos = epgLogos,
            tvLogoUrl = tvLanUrl,
        )
        assertEquals(
            listOf(
                "${StationLogoCatalog.TV_LOGOS_RAW_BASE_URL}countries/germany/das-erste-de.png",
                "https://images.open-epg.com/x250.png",
                tvLanUrl,
            ),
            dasErsteUrls,
        )

        // 2. Unbekannter Lokalsender mit EPG-Logo: EPG-Logo vor TV-LAN
        val regionalUrls = StationLogoCatalog.resolveCandidateUrls(
            context = null,
            channelName = "Mein Regional HD",
            epgLogos = mapOf("meinregional" to "https://images.open-epg.com/9999.png"),
            tvLogoUrl = tvLanUrl,
        )
        assertEquals(
            listOf(
                "https://images.open-epg.com/9999.png",
                tvLanUrl,
            ),
            regionalUrls,
        )

        // 3. Platzhalter-Icons (nologo.png / 1700.png) werden konsequent ausgefiltert
        assertFalse(ExternalEpgRepository.isValidStationLogoUrl("https://images.open-epg.com/nologo.png"))
        assertFalse(ExternalEpgRepository.isValidStationLogoUrl("https://images.open-epg.com/1700.png"))
        assertTrue(ExternalEpgRepository.isValidStationLogoUrl("https://images.open-epg.com/x250.png"))
        assertEquals("Das Erste", ExternalEpgRepository.stripCountrySuffix("Das Erste.de"))
        assertEquals("ORF 1", ExternalEpgRepository.stripCountrySuffix("ORF 1.at"))
    }
}
