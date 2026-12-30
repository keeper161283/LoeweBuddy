package de.loewe.remote

import de.loewe.remote.data.epg.LoeweEpgSource
import de.loewe.remote.data.persistence.AssistOledContent
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.persistence.ChannelBackupJsonCodec
import de.loewe.remote.data.persistence.ChannelListBackupSnapshot
import de.loewe.remote.data.persistence.CustomWebApp
import de.loewe.remote.data.persistence.CustomWebAppCodec
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.ui.i18n.LocalizationCatalog
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import de.loewe.remote.ui.i18n.loeweStringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoeweUpgradePackageTest {

    @Test
    fun `channel backup json codec preserves exact order and locators`() {
        val original = ChannelListBackupSnapshot(
            id = "bk-1",
            tvId = "tv-ref85",
            tvName = "Loewe Reference 85",
            listName = "Basis",
            listViewId = "favlistsl7215",
            savedAtMs = 1_798_500_000_000L,
            channels = listOf(
                ChannelItem(
                    uuid = "chl0:001",
                    caption = "Das Erste HD",
                    channelNumber = 1,
                    locator = "channel://1:ch1:sl1",
                    mediaType = "tv",
                ),
                ChannelItem(
                    uuid = "chl0:002",
                    caption = "ZDF HD",
                    channelNumber = 2,
                    locator = "channel://2:ch2:sl1",
                    mediaType = "tv",
                ),
            ),
        )

        val encoded = ChannelBackupJsonCodec.encodeList(listOf(original))
        val decoded = ChannelBackupJsonCodec.decodeList(encoded)

        assertEquals(1, decoded.size)
        val restored = decoded.first()
        assertEquals("Basis", restored.listName)
        assertEquals("Loewe Reference 85", restored.tvName)
        assertEquals(2, restored.channels.size)
        assertEquals("Das Erste HD", restored.channels[0].caption)
        assertEquals("channel://1:ch1:sl1", restored.channels[0].locator)
        assertEquals("ZDF HD", restored.channels[1].caption)
        assertEquals(2, restored.channels[1].channelNumber)
    }

    @Test
    fun `custom web app codec roundtrip preserves names and urls`() {
        val apps = listOf(
            CustomWebApp(id = "a1", name = "Home Assistant", url = "http://192.168.178.10:8123"),
            CustomWebApp(id = "a2", name = "Tagesschau", url = "https://www.tagesschau.de"),
        )
        val encoded = CustomWebAppCodec.encodeList(apps)
        val decoded = CustomWebAppCodec.decodeList(encoded)

        assertEquals(2, decoded.size)
        assertEquals("Home Assistant", decoded[0].name)
        assertEquals("http://192.168.178.10:8123", decoded[0].url)
        assertEquals("Tagesschau", decoded[1].name)
    }

    @Test
    fun `all seven app languages provide fluent strings and detailed help popups`() {
        assertEquals(7, LoeweAppLanguage.entries.size)
        for (lang in LoeweAppLanguage.entries) {
            val strings = loeweStringsFor(lang)
            assertTrue("tabSetup blank for $lang", strings.tabSetup.isNotBlank())
            assertTrue("helpEpgSetupBody blank for $lang", strings.helpEpgSetupBody.isNotBlank())
            assertTrue("helpEmailTimerBody blank for $lang", strings.helpEmailTimerBody.isNotBlank())
            assertTrue("wolConfirmQuestion blank for $lang", strings.wolConfirmQuestion.isNotBlank())
            // Überlauf-Budget-Prüfung für 100 % und 110 % Skalierung in allen 7 Sprachen
            assertTrue("tabSetup too long for $lang: ${strings.tabSetup}", strings.tabSetup.length <= 14)
            assertTrue("tabChannels too long for $lang: ${strings.tabChannels}", strings.tabChannels.length <= 14)
            assertTrue("subTabConnectionSetup too long for $lang: ${strings.subTabConnectionSetup}", strings.subTabConnectionSetup.length <= 28)
            assertTrue("setupScaleExtraLarge too long for $lang: ${strings.setupScaleExtraLarge}", strings.setupScaleExtraLarge.length <= 16)
            assertTrue("statusOsdAutoHide too long for $lang: ${strings.ui.statusOsdAutoHide}", strings.ui.statusOsdAutoHide.length <= 18)
            assertTrue("statusOsdYesNo too long for $lang: ${strings.ui.statusOsdYesNo}", strings.ui.statusOsdYesNo.length <= 16)
        }
        assertEquals("AJUSTES", loeweStringsFor(LoeweAppLanguage.ES).tabSetup)
        assertEquals("RÉGLAGES", loeweStringsFor(LoeweAppLanguage.FR).tabSetup)
        assertEquals("IMPOSTAZIONI", loeweStringsFor(LoeweAppLanguage.IT).tabSetup)
        assertEquals("SETUP", loeweStringsFor(LoeweAppLanguage.NL).tabSetup)
    }

    @Test
    fun `remote branding config switches cleanly between classic and neutral store wordmark`() {
        for (skin in AssistSkinMode.entries) {
            assertEquals("LOEWE.", de.loewe.remote.ui.components.RemoteBrandingConfig.wordmarkFor(skin, neutralOverride = false))
            val neutral = de.loewe.remote.ui.components.RemoteBrandingConfig.wordmarkFor(skin, neutralOverride = true)
            assertFalse("neutral branding must not contain LOEWE for $skin", neutral.contains("LOEWE", ignoreCase = true))
            assertTrue("neutral branding blank for $skin", neutral.isNotBlank())
        }
    }

    @Test
    fun `localization catalog applies overrides and exports valid json roundtrip`() {
        val base = loeweStringsFor(LoeweAppLanguage.DE)
        val overridden = LocalizationCatalog.applyOverrides(
            base = base,
            overrides = mapOf(
                "tab.setup" to "KONFIG",
                "action.save" to "Übernehmen",
            ),
        )
        assertEquals("KONFIG", overridden.tabSetup)
        assertEquals("Übernehmen", overridden.save)

        val exported = LocalizationCatalog.exportFullLanguagePackJson(LoeweAppLanguage.DE, overridden)
        assertTrue(exported.contains("\"format\": \"loewe-buddy-localization-v1\""))
        val parsed = LocalizationCatalog.parseOverridesJson(exported)
        assertEquals("KONFIG", parsed["tab.setup"])
        assertEquals("Übernehmen", parsed["action.save"])
    }

    @Test
    fun `epg sources include all localization regions with grouped metadata`() {
        val regions = LoeweEpgSource.entries.map { it.regionGroup }.toSet()
        assertTrue(regions.any { it.contains("DACH") })
        assertTrue(regions.any { it.contains("UK") })
        assertTrue(regions.any { it.contains("France") })
        assertTrue(regions.any { it.contains("España") })
        assertTrue(regions.any { it.contains("Italia") })
        assertTrue(regions.any { it.contains("Japan") })
        LoeweEpgSource.entries.filter { it != LoeweEpgSource.TV_ONLY }.forEach { src ->
            assertFalse("Feed URLs missing for ${src.id}", src.feedUrls.isEmpty())
        }
    }

    @Test
    fun `assist skin and oled content enums parse safely with fallback`() {
        assertEquals(4, AssistSkinMode.entries.size)
        assertEquals(AssistSkinMode.CLASSIC_ASSIST, AssistSkinMode.fromId("classic_assist"))
        assertEquals(AssistSkinMode.ASSIST_MEDIA, AssistSkinMode.fromId("assist_media"))
        assertEquals(AssistSkinMode.ASSIST_EASY, AssistSkinMode.fromId("assist_easy"))
        assertEquals(AssistSkinMode.LOEWE_REMOTE_SL7, AssistSkinMode.fromId("loewe_remote_sl7"))
        assertEquals(AssistSkinMode.CLASSIC_ASSIST, AssistSkinMode.fromId("unknown"))
        assertEquals(AssistOledContent.NOW_PLAYING_EPG, AssistOledContent.fromId("now_playing_epg"))
        assertEquals(AssistOledContent.TV_STATUS, AssistOledContent.fromId(null))
    }

    @Test
    fun `disclaimer defaults to false and version bumped to 1_4_0`() {
        val defaults = de.loewe.remote.data.persistence.LoeweStoredSettings()
        assertFalse(defaults.disclaimerAccepted)
        assertEquals(AssistSkinMode.CLASSIC_ASSIST, defaults.assistSkin)
        assertEquals("1.8.12", BuildConfig.VERSION_NAME)
        assertEquals(10812, BuildConfig.VERSION_CODE)
        assertEquals(1_000, de.loewe.remote.data.persistence.LoeweStoredSettings.MAX_EPG_CHANNELS)
        assertEquals(336, de.loewe.remote.data.persistence.LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX)
    }

    @Test
    fun `wol subnet plausibility and proactive offer on connection failures`() {
        // Exakte CIDR-Prüfung
        assertTrue(de.loewe.remote.data.network.LoeweLanTools.isIpv4InSameSubnet("192.168.178.121", "192.168.178.186", 24))
        assertFalse(de.loewe.remote.data.network.LoeweLanTools.isIpv4InSameSubnet("192.168.178.121", "192.168.1.42", 24))
        assertFalse(de.loewe.remote.data.network.LoeweLanTools.isIpv4InSameSubnet("192.168.178.121", "10.0.0.15", 24))
        assertTrue(de.loewe.remote.data.network.LoeweLanTools.isIpv4InSameSubnet("10.0.5.12", "10.0.1.99", 16))
        assertFalse(de.loewe.remote.data.network.LoeweLanTools.isIpv4InSameSubnet("invalid-ip", "192.168.178.186", 24))

        val settingsWithMac = de.loewe.remote.data.persistence.LoeweStoredSettings(
            tvIp = "192.168.178.121",
            lastMacAddress = "00:09:82:1d:0a:e6",
        )
        // Netzwerkfehler im selben WLAN-Subnetz -> WOL proaktiv anbieten
        val sameSubnetFailure = de.loewe.remote.ui.state.LoeweRemoteUiState(
            settings = settingsWithMac,
            error = de.loewe.remote.ui.state.LoeweUiError(
                kind = de.loewe.remote.ui.state.LoeweErrorKind.NETWORK,
                message = "Connection refused",
            ),
            isActiveTvInLocalWifiSubnet = true,
        )
        assertTrue(sameSubnetFailure.showWakeOnLanHint)

        // Netzwerkfehler im Fremdnetz / Mobilfunk -> KEIN falsches WOL anbieten
        val foreignSubnetFailure = sameSubnetFailure.copy(isActiveTvInLocalWifiSubnet = false)
        assertFalse(foreignSubnetFailure.showWakeOnLanHint)
    }

    @Test
    fun `all six languages include updated status popup and epg max strings`() {
        for (lang in de.loewe.remote.ui.i18n.LoeweAppLanguage.entries) {
            val s = de.loewe.remote.ui.i18n.loeweStringsFor(lang)
            assertTrue("errorBannerPrefix blank for $lang", s.ui.errorBannerPrefix.isNotBlank())
            assertTrue("epgForecastProviderMax blank for $lang", s.ui.epgForecastProviderMax.isNotBlank())
            assertTrue("epgForecastProviderMaxShort blank for $lang", s.ui.epgForecastProviderMaxShort.isNotBlank())
            assertTrue("statusTabOverview blank for $lang", s.ui.statusTabOverview.isNotBlank())
            assertTrue("statusTabControlOsd blank for $lang", s.ui.statusTabControlOsd.isNotBlank())
            assertTrue("statusOsdSectionTitle blank for $lang", s.ui.statusOsdSectionTitle.isNotBlank())
            assertTrue("statusLiveSettingsTitle blank for $lang", s.ui.statusLiveSettingsTitle.isNotBlank())
            assertTrue("statusStorageVolumesTitle blank for $lang", s.ui.statusStorageVolumesTitle.isNotBlank())
            assertTrue("pipBlockedByDlnaHint blank for $lang", s.ui.pipBlockedByDlnaHint.isNotBlank())
        }
    }

    @Test
    fun `loewe art sl3xx and sl4xx models resolve by article number and visual family`() {
        assertEquals(
            "Loewe Art 40 UHD",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "54457W87"),
        )
        assertEquals(
            "Loewe Art 48 UHD",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "54458 T80"),
        )
        assertEquals(
            "Loewe Art 55 UHD",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "54459U87"),
        )
        assertEquals(
            "Loewe Art 40 Full HD",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "54450W85"),
        )
        assertEquals(
            "Loewe Reference 55",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "54433L47"),
        )
        assertEquals(
            "Loewe Connect 55",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "54443W50"),
        )
        assertEquals(
            "Loewe bild 4.55 OLED",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "57441W90"),
        )
        assertEquals(
            "Loewe bild 5.55 OLED",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "57441W50"),
        )
        assertEquals(
            "Loewe bild 5.65 OLED",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "57440W50"),
        )
        assertEquals(
            "Loewe bild 9.65",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "56441T50"),
        )
        assertEquals(
            "Loewe bild v.55 dr+",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "60411D50"),
        )
        assertEquals(
            de.loewe.remote.ui.components.LoeweModelVisualFamily.ART_UHD,
            de.loewe.remote.ui.components.LoeweModelVisualFamily.resolve("Loewe Art 48 UHD", "SL410"),
        )
        assertTrue(
            de.loewe.remote.data.soap.LoeweModelCatalog
                .presetsForFamily(de.loewe.remote.data.soap.LoeweChassisFamily.SL4XX)
                .any { it.modelName.contains("Art 48") && it.defaultChassis == "SL410" },
        )
        assertTrue(
            de.loewe.remote.data.soap.LoeweModelCatalog
                .presetsForFamily(de.loewe.remote.data.soap.LoeweChassisFamily.SL3XX)
                .any { it.modelName.contains("Art 55") && it.defaultChassis == "SL310" },
        )
    }

    @Test
    fun `soap v1_0_47 parser handles real sl420 GetSettings, Volumes, Features, ParentalLock, OSD, VirtualLists and Timer bitmask`() {
        val parser = de.loewe.remote.data.soap.LoeweResponseParser()

        val settingsXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetSettingsResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>9001</m:fcid>
                  <m:ClientId>LRemoteClient-1</m:ClientId>
                  <m:MultiroomActive>0</m:MultiroomActive>
                  <m:WolEnable>1</m:WolEnable>
                  <m:WolInteractive>1</m:WolInteractive>
                  <m:RemoterecEnabled>1</m:RemoterecEnabled>
                  <m:RemoterecEmailAddress>tv@loewe.local</m:RemoterecEmailAddress>
                  <m:RemoterecEmailSecurePin>7295</m:RemoterecEmailSecurePin>
                  <m:StreamingShareServer>1</m:StreamingShareServer>
                  <m:RendererState>1</m:RendererState>
                  <m:NetworkHostName>Loewe Reference 85</m:NetworkHostName>
                  <m:TvServiceAudioIndex>2</m:TvServiceAudioIndex>
                  <m:TvServiceSubtitleIndex>-1</m:TvServiceSubtitleIndex>
                </m:GetSettingsResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val settings = parser.parseSettings(settingsXml)
        assertEquals(true, settings.wolEnable)
        assertEquals(true, settings.wolInteractive)
        assertEquals(false, settings.multiroomActive)
        assertEquals("tv@loewe.local", settings.remoteRecEmail)
        assertEquals("7295", settings.remoteRecPin)
        assertEquals(2, settings.tvServiceAudioIndex)
        assertEquals(-1, settings.tvServiceSubtitleIndex)

        val volumesXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetVolumesResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>9003</m:fcid>
                  <m:ResultVolumesFragment totalResults="1">
                    <m:ResultVolume>
                      <m:Id>FSL2://ed0fc94f-28bb-419b-bf52-273f6689b4a1</m:Id>
                      <m:Name>#3063</m:Name>
                      <m:Purpose>26215976</m:Purpose>
                    </m:ResultVolume>
                  </m:ResultVolumesFragment>
                </m:GetVolumesResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val volumes = parser.parseStorageVolumes(volumesXml)
        assertEquals(1, volumes.size)
        assertEquals("DR+ Archiv (Intern)", volumes.first().displayName)
        assertTrue(volumes.first().isPvrArchive)

        val featureXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetFeatureResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:Name>StationListMgmtForApps</m:Name>
                  <m:Status>Enabled</m:Status>
                </m:GetFeatureResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        assertTrue(parser.parseFeatureStatus(featureXml, "StationListMgmtForApps").isEnabled)

        val parentalXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetParentalLockResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:lockAll>0</m:lockAll>
                  <m:lockAgeRelated>1</m:lockAgeRelated>
                  <m:lockAge>16</m:lockAge>
                </m:GetParentalLockResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val parental = parser.parseParentalLock(parentalXml)
        assertFalse(parental.lockAll)
        assertTrue(parental.lockAgeRelated)
        assertEquals(16, parental.lockAge)

        val osdXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:SetActionFieldResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>9008</m:fcid>
                  <m:Result>OK</m:Result>
                  <m:RequestId>47835</m:RequestId>
                </m:SetActionFieldResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val osd = parser.parseSetActionField(osdXml)
        assertTrue(osd.success)
        assertEquals("47835", osd.requestId)

        val vlistXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetListOfVirtualListsResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:ResultItemChannelLists>
                    <m:ResultItemChannelList>
                      <m:View>virtuallistfile=tv_digital.xml&amp;creator=tv.magazine${'$'}tvdigital</m:View>
                      <m:Name>TV Digital</m:Name>
                      <m:TotalResults>0</m:TotalResults>
                    </m:ResultItemChannelList>
                  </m:ResultItemChannelLists>
                </m:GetListOfVirtualListsResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val vlists = parser.parseVirtualLists(vlistXml)
        assertEquals(1, vlists.size)
        assertEquals("TV Digital", vlists.first().name)

        // Timer RecordingType Bitmaske laut Spec v1.0.47 S. 51: 0x02 = Mo–Fr, 0x10 = Serie, 0x20 = Erinnerung
        val timerXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetTimerListResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:ResultTimerListFragment>
                    <m:ResultTimerList>
                      <m:EntryUuid>t1</m:EntryUuid>
                      <m:EntryTitle>Werktags-News</m:EntryTitle>
                      <m:Start>1800000000</m:Start>
                      <m:End>1800001800</m:End>
                      <m:RecordingType>2</m:RecordingType>
                    </m:ResultTimerList>
                    <m:ResultTimerList>
                      <m:EntryUuid>t2</m:EntryUuid>
                      <m:EntryTitle>Tatort Serie</m:EntryTitle>
                      <m:Start>1800003600</m:Start>
                      <m:End>1800009000</m:End>
                      <m:RecordingType>16</m:RecordingType>
                    </m:ResultTimerList>
                  </m:ResultTimerListFragment>
                </m:GetTimerListResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val timers = parser.parseTimerList(timerXml)
        assertEquals("Mo–Fr", timers.items[0].recordingType)
        assertEquals("Serie", timers.items[1].recordingType)
    }

    @Test
    fun `mb180 dlna protocolInfo includes strict DLNA 1_50 profile flags`() {
        val jpegProto = de.loewe.remote.data.network.LocalDlnaMediaServer.buildDlnaProtocolInfo("image/jpeg")
        val mp4Proto = de.loewe.remote.data.network.LocalDlnaMediaServer.buildDlnaProtocolInfo("video/mp4")
        val mp3Proto = de.loewe.remote.data.network.LocalDlnaMediaServer.buildDlnaProtocolInfo("audio/mpeg")

        assertTrue(jpegProto.contains("DLNA.ORG_PN=JPEG_LRG"))
        assertTrue(jpegProto.contains("DLNA.ORG_FLAGS=00D0"))
        assertTrue(mp4Proto.contains("DLNA.ORG_PN=AVC_MP4_MP_SD_AAC_MULT5"))
        assertTrue(mp4Proto.contains("DLNA.ORG_OP=01"))
        assertTrue(mp3Proto.contains("DLNA.ORG_PN=MP3"))
    }

    @Test
    fun `legacy loewe audio video devices map cleanly to DLNA capabilities`() {
        val devices = listOf("MediaVision 3D", "SoundVision", "MediaCenter", "AirSpeaker", "klang mr")
        devices.forEach { dev ->
            val caps = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis(dev)
            assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.LEGACY_AUDIO_VIDEO, caps.family)
            assertTrue("Expected DLNA support for $dev", caps.supportsDlna)
            assertFalse("Legacy audio/video device $dev should not claim SOAP 905", caps.supportsLegacySoapApi)
            assertTrue("Expected setup note for $dev", !caps.compatibilityNote.isNullOrBlank())
        }
    }

    @Test
    fun `semantic version build config is valid`() {
        assertTrue(BuildConfig.VERSION_NAME.matches(Regex("\\d+\\.\\d+\\.\\d+")))
        assertTrue(BuildConfig.VERSION_CODE >= 10200)
    }

    @Test
    fun `assist season animation detects holidays and movable easter accurately`() {
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.CHRISTMAS,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 12, 24)),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.NEW_YEAR,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 12, 31)),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.NEW_YEAR,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2027, 1, 1)),
        )
        // Ostersonntag 2026 ist am 5. April 2026
        assertEquals(
            java.time.LocalDate.of(2026, 4, 5),
            de.loewe.remote.data.persistence.AssistSeasonAnimation.computeEasterSunday(2026),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.EASTER,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 4, 5)),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.HALLOWEEN,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 10, 31)),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.SUMMER,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 7, 15)),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.SPRING,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 5, 10)),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.AUTUMN,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 9, 20)),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.WINTER,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 1, 20)),
        )
        // Japanisches Kirschblütenfest (Hanami)
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.HANAMI,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 3, 28)),
        )
        // Lunar New Year 2026 (17. Feb. 2026) & Karneval (Rosenmontag 16. Feb. 2026 -> Lunar/Karneval)
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.LUNAR_NEW_YEAR,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 2, 17)),
        )
        // Diwali 2026 (8. Nov. 2026)
        assertEquals(
            de.loewe.remote.data.persistence.AssistSeasonAnimation.DIWALI,
            de.loewe.remote.data.persistence.AssistSeasonAnimation.detectForDate(java.time.LocalDate.of(2026, 11, 8)),
        )
        assertEquals(12, de.loewe.remote.data.persistence.AssistSeasonAnimation.entries.size)
    }

    @Test
    fun `global epg full-text search ranks live matches first and resolves channel locators`() {
        val repo = de.loewe.remote.data.epg.ExternalEpgRepository(
            cacheDir = null,
            clockMs = { 1_798_500_000_000L },
        )
        val nowSec = 1_798_500_000L
        val channels = listOf(
            ChannelItem(uuid = "c1", caption = "Das Erste HD", channelNumber = 1, locator = "channel://1:ard:sl1"),
            ChannelItem(uuid = "c2", caption = "ZDF HD", channelNumber = 2, locator = "channel://2:zdf:sl1"),
        )
        val index = mapOf(
            "daserste" to listOf(
                de.loewe.remote.data.epg.ExternalEpgRepository.CachedProgramme(
                    channelId = "ard.de",
                    channelDisplayName = "Das Erste",
                    title = "Tatort: München",
                    description = "Krimi aus Bayern",
                    startEpochSec = nowSec + 3600L,
                    endEpochSec = nowSec + 9000L,
                ),
            ),
            "zdf" to listOf(
                de.loewe.remote.data.epg.ExternalEpgRepository.CachedProgramme(
                    channelId = "zdf.de",
                    channelDisplayName = "ZDF",
                    title = "Tatort Spezial Live",
                    description = "Live-Talk aus München",
                    startEpochSec = nowSec - 600L,
                    endEpochSec = nowSec + 1800L,
                ),
            ),
        )
        val hits = repo.searchIndexProgrammes(
            index = index,
            channels = channels,
            tokens = listOf("tatort", "münchen"),
            nowSec = nowSec,
        )
        assertEquals(2, hits.size)
        // Laufende Sendung wird zuerst gelistet und erhält den echten TV-Locator
        assertEquals("Tatort Spezial Live", hits[0].title)
        assertEquals("channel://2:zdf:sl1", hits[0].locator)
        assertTrue(hits[0].isCurrent)
        assertEquals("channel://1:ard:sl1", hits[1].locator)
    }

    @Test
    fun `channel backup zip codec roundtrip and multi-tv mirror matcher handle differing tv uuids`() {
        val snap = ChannelListBackupSnapshot(
            id = "bk-zip-1",
            tvId = "tv-a",
            tvName = "Reference 85",
            listName = "Basis",
            listViewId = "favlist1",
            savedAtMs = 1_798_500_000_000L,
            channels = listOf(
                ChannelItem(uuid = "a1", caption = "Das Erste HD", channelNumber = 1, locator = "channel://1:tvA"),
                ChannelItem(uuid = "a2", caption = "ZDF HD", channelNumber = 2, locator = "channel://2:tvA"),
                ChannelItem(uuid = "a3", caption = "ORF 1 HD", channelNumber = 3, locator = "channel://3:tvA"),
            ),
        )
        val zipBytes = de.loewe.remote.data.persistence.ChannelBackupZipCodec.encodeZip(listOf(snap))
        val decodedFromZip = de.loewe.remote.data.persistence.ChannelBackupZipCodec.decodeAnyBytes(zipBytes)
        assertEquals(1, decodedFromZip.size)
        assertEquals(3, decodedFromZip.first().channels.size)

        // Ziel-TV B hat komplett andere Locators/UUIDs und ZDF ohne "HD"
        val targetCatalogTvB = listOf(
            ChannelItem(uuid = "b1", caption = "Das Erste HD", channelNumber = 10, locator = "channel://10:tvB"),
            ChannelItem(uuid = "b2", caption = "ZDF", channelNumber = 11, locator = "channel://11:tvB"),
        )
        val mirrorPlan = de.loewe.remote.data.persistence.MultiTvChannelMirrorMatcher.buildMirrorPlan(
            sourceChannels = snap.channels,
            targetCatalog = targetCatalogTvB,
        )
        assertEquals(2, mirrorPlan.matchedChannels.size)
        assertEquals("channel://10:tvB", mirrorPlan.matchedChannels[0].locator)
        assertEquals("channel://11:tvB", mirrorPlan.matchedChannels[1].locator)
        assertEquals(listOf("ORF 1 HD"), mirrorPlan.unmatchedNames)
    }

    @Test
    fun `audio only macro parser and quick action wire ids work for glance and wear os`() {
        assertEquals(
            listOf(27, 48, 16),
            de.loewe.remote.data.persistence.AudioOnlyMode.parseMacroKeys("27, 48; 16, invalid, 999"),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AudioOnlyMode.GREEN_SCREEN_OFF,
            de.loewe.remote.data.persistence.AudioOnlyMode.fromId("green_screen_off"),
        )
        assertEquals(
            de.loewe.remote.data.control.LoeweQuickAction.AUDIO_ONLY,
            de.loewe.remote.data.control.LoeweQuickAction.fromWireId("/loewe/quick_action/audio_only"),
        )
        assertEquals(
            de.loewe.remote.data.control.LoeweQuickAction.VOLUME_UP,
            de.loewe.remote.data.control.LoeweQuickAction.fromWireId("volume_up"),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
            de.loewe.remote.data.persistence.AudioOnlyMode.fromId(null),
        )
    }

    @Test
    fun `playback history codec caps dlna and youtube at 5 items and preserves resume positions`() {
        var dlnaList = emptyList<de.loewe.remote.data.persistence.RecentDlnaPlayback>()
        for (i in 1..7) {
            dlnaList = de.loewe.remote.data.persistence.PlaybackHistoryJsonCodec.upsertDlna(
                dlnaList,
                de.loewe.remote.data.persistence.RecentDlnaPlayback(
                    url = "http://nas/track$i.mp3",
                    title = "Track $i",
                    positionSeconds = i * 30,
                    durationSeconds = 300,
                    isAudio = true,
                ),
            )
        }
        assertEquals(5, dlnaList.size)
        assertEquals("Track 7", dlnaList.first().title)
        assertEquals(210, dlnaList.first().positionSeconds)

        var ytList = emptyList<de.loewe.remote.data.persistence.RecentYouTubePlayback>()
        for (i in 1..6) {
            ytList = de.loewe.remote.data.persistence.PlaybackHistoryJsonCodec.upsertYouTube(
                ytList,
                de.loewe.remote.data.persistence.RecentYouTubePlayback(
                    videoId = "vid_$i",
                    title = "Video $i",
                    positionSeconds = i * 45,
                ),
            )
        }
        assertEquals(5, ytList.size)
        val snap = de.loewe.remote.data.persistence.PlaybackHistorySnapshot(
            recentDlna = dlnaList,
            recentYouTube = ytList,
        )
        val decoded = de.loewe.remote.data.persistence.PlaybackHistoryJsonCodec.decode(
            de.loewe.remote.data.persistence.PlaybackHistoryJsonCodec.encode(snap),
        )
        assertEquals(5, decoded.recentDlna.size)
        assertEquals(210, decoded.recentDlna.first().positionSeconds)
        assertEquals(5, decoded.recentYouTube.size)
        assertEquals("vid_6", decoded.recentYouTube.first().videoId)
        assertEquals(270, decoded.recentYouTube.first().positionSeconds)
    }

    @Test
    fun `editable tv api id normalizes cleanly and rest api router enforces token and returns json`() = kotlinx.coroutines.test.runTest {
        assertEquals("wohnzimmer-tv", de.loewe.remote.data.persistence.normalizeTvApiId("  Wohnzimmer TV! "))
        assertEquals("buero-oestlich", de.loewe.remote.data.persistence.normalizeTvApiId("Büro Östlich"))

        val profile = de.loewe.remote.data.persistence.LoeweTvProfile(
            id = "id-1",
            name = "Loewe Reference 85",
            ip = "192.168.178.121",
            apiId = "wohnzimmer",
        )
        assertEquals("wohnzimmer", profile.effectiveApiId)

        val fakeStore = object : de.loewe.remote.data.persistence.LoewePreferencesStore {
            override val settingsFlow = kotlinx.coroutines.flow.flowOf(
                de.loewe.remote.data.persistence.LoeweStoredSettings(
                    tvProfiles = listOf(profile),
                    activeTvId = profile.id,
                ),
            )
            override suspend fun ensureDeviceUuid() = "uuid"
            override suspend fun saveTvIp(tvIp: String) {}
            override suspend fun saveClientId(clientId: String?) {}
            override suspend fun saveDeviceName(deviceName: String) {}
            override suspend fun saveLastDeviceMetadata(chassis: String, macAddress: String, swVersion: String, modelName: String, articleNumber: String, serialNumber: String, macAddressWlan: String, networkConnectionType: String) {}
            override suspend fun setExperimentalTimerActionsEnabled(enabled: Boolean) {}
            override suspend fun setHideDiagnosticsUi(hidden: Boolean) {}
            override suspend fun saveLastChannelListView(viewId: String) {}
            override suspend fun saveMobileRecordingConfig(email: String, pin: String) {}
            override suspend fun saveEpgCacheLimits(maxChannels: Int, maxMb: Int, hours: Int) {}
            override suspend fun saveEpgSource(source: LoeweEpgSource) {}
            override suspend fun saveUiScaleFactor(scale: Float) {}
            override suspend fun saveAppLanguage(language: LoeweAppLanguage) {}
            override suspend fun clearPairing() {}
            override suspend fun upsertTvProfile(profile: de.loewe.remote.data.persistence.LoeweTvProfile, setActive: Boolean) = profile
            override suspend fun selectActiveTv(profileId: String) {}
            override suspend fun deleteTvProfile(profileId: String) {}
            override suspend fun updateActiveTransport(protocol: de.loewe.remote.data.soap.LoeweHttpProtocol, soapNamespace: String) {}
        }

        val dispatcher = de.loewe.remote.data.control.LoeweQuickActionDispatcher(preferencesStore = fakeStore)
        val server = de.loewe.remote.data.network.LoeweRestApiServer(
            dispatcher = dispatcher,
            tokenProvider = { "secret123" },
        )

        // Health bleibt erreichbar, /tvs fordert Token an
        val health = server.routeRequest("GET", "/api/v1/health")
        assertEquals(200, health.statusCode)
        assertTrue(health.jsonBody.contains("\"ok\":true"))

        val unauth = server.routeRequest("GET", "/api/v1/tvs")
        assertEquals(401, unauth.statusCode)

        val authTvs = server.routeRequest("GET", "/api/v1/tvs", authHeader = "Bearer secret123")
        assertEquals(200, authTvs.statusCode)
        assertTrue(authTvs.jsonBody.contains("\"apiId\":\"wohnzimmer\""))

        val docs = server.routeRequest("GET", "/api/v1/docs?token=secret123")
        assertEquals(200, docs.statusCode)
        assertTrue(docs.jsonBody.contains("screen_off"))
        assertTrue(docs.jsonBody.contains("/sleep/"))
        assertTrue(docs.jsonBody.contains("/voice"))

        // Bebilderte HTML-Doku unter / ist direkt im Browser aufrufbar & RC-Codes als JSON abrufbar
        val htmlPage = server.routeRequest("GET", "/")
        assertEquals(200, htmlPage.statusCode)
        assertTrue(htmlPage.contentType.contains("text/html"))
        assertTrue(htmlPage.jsonBody.contains("<!DOCTYPE html>"))
        assertTrue(htmlPage.jsonBody.contains("<svg"))

        val rcCodes = server.routeRequest("GET", "/api/v1/rc-codes", authHeader = "Bearer secret123")
        assertEquals(200, rcCodes.statusCode)
        assertTrue(rcCodes.jsonBody.contains("\"code\":64"))
    }

    @Test
    fun `v1_6_1 macros, visual style, secret options defaults, nl epg sources and crash collector work cleanly`() {
        // 1. TV-Sleep-Timer Makro-Schritte (15, 30, 45, 60, 90, 120 Min.)
        assertEquals(1, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerRightSteps(15))
        assertEquals(2, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerRightSteps(30))
        assertEquals(3, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerRightSteps(45))
        assertEquals(4, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerRightSteps(60))
        assertEquals(5, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerRightSteps(90))
        assertEquals(6, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerRightSteps(120))

        // 2. Bild-aus-Sequenz: KEINE vorangestellte kurze 63, modusabhängig (TV 11× 33, DR+ 9× 33, DLNA 7× 33, Radio 26)
        val tvSeq = de.loewe.remote.data.control.LoeweQuickActionDispatcher.buildScreenOffKeySequence(
            audioOnlyMode = de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
            customMacroCsv = "",
            playbackContext = de.loewe.remote.data.control.ScreenOffPlaybackContext.LIVE_TV,
        )
        assertEquals(listOf(11) + List(11) { 33 } + listOf(38), tvSeq)

        val drPlusSeq = de.loewe.remote.data.control.LoeweQuickActionDispatcher.buildScreenOffKeySequence(
            audioOnlyMode = de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
            customMacroCsv = "",
            playbackContext = de.loewe.remote.data.control.ScreenOffPlaybackContext.DR_PLUS,
        )
        assertEquals(listOf(11) + List(9) { 33 } + listOf(38), drPlusSeq)

        val dlnaSeq = de.loewe.remote.data.control.LoeweQuickActionDispatcher.buildScreenOffKeySequence(
            audioOnlyMode = de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
            customMacroCsv = "",
            playbackContext = de.loewe.remote.data.control.ScreenOffPlaybackContext.DLNA,
        )
        assertEquals(listOf(11) + List(7) { 33 } + listOf(38), dlnaSeq)

        // Automatische Moduserkennung für Live-TV, DR+, DLNA & Radio
        assertEquals(
            de.loewe.remote.data.control.ScreenOffPlaybackContext.DLNA,
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = null,
                activeDlnaPlayback = de.loewe.remote.data.network.DlnaTransportState(transportState = "PLAYING"),
            ),
        )
        assertEquals(
            de.loewe.remote.data.control.ScreenOffPlaybackContext.DR_PLUS,
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = de.loewe.remote.data.soap.CurrentStatus(playbackMode = "drplus", locator = "drplus:1"),
                activeDlnaPlayback = null,
            ),
        )
        assertEquals(
            de.loewe.remote.data.control.ScreenOffPlaybackContext.LIVE_TV,
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = de.loewe.remote.data.soap.CurrentStatus(playbackMode = "tv", serviceName = "Das Erste HD"),
                activeDlnaPlayback = null,
            ),
        )

        // Eigenes Makro mit 13 Codes darf weder gekürzt werden noch 63 vorangestellt bekommen
        val customSeq = de.loewe.remote.data.control.LoeweQuickActionDispatcher.buildScreenOffKeySequence(
            audioOnlyMode = de.loewe.remote.data.persistence.AudioOnlyMode.CUSTOM_RC_MACRO,
            customMacroCsv = "11,33,33,33,33,33,33,33,33,33,33,33,38",
            playbackContext = de.loewe.remote.data.control.ScreenOffPlaybackContext.LIVE_TV,
        )
        assertEquals(listOf(11) + List(11) { 33 } + listOf(38), customSeq)

        val radioSeq = de.loewe.remote.data.control.LoeweQuickActionDispatcher.buildScreenOffKeySequence(
            audioOnlyMode = de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
            customMacroCsv = "",
            playbackContext = de.loewe.remote.data.control.ScreenOffPlaybackContext.RADIO,
        )
        assertEquals(listOf(11) + List(7) { 33 } + listOf(38), radioSeq)
        assertEquals(
            de.loewe.remote.data.control.ScreenOffPlaybackContext.RADIO,
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = de.loewe.remote.data.soap.CurrentStatus(power = "radio", serviceName = "SWR3"),
                activeDlnaPlayback = null,
            ),
        )
        assertEquals(
            de.loewe.remote.data.control.ScreenOffPlaybackContext.RADIO,
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = de.loewe.remote.data.soap.CurrentStatus(power = "tv", serviceName = "SWR3"),
                activeDlnaPlayback = null,
                isKnownRadioChannel = true,
            ),
        )
        assertEquals(
            de.loewe.remote.data.control.ScreenOffPlaybackContext.INTERNET_RADIO,
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = de.loewe.remote.data.soap.CurrentStatus(power = "tv", playbackMode = "UNKNOWN"),
                activeDlnaPlayback = null,
            ),
        )
        assertEquals(
            de.loewe.remote.data.control.ScreenOffPlaybackContext.INTERNET_RADIO,
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = de.loewe.remote.data.soap.CurrentStatus(power = "tv", serviceName = "Internetradio vTuner"),
                activeDlnaPlayback = null,
            ),
        )
        // ExportServiceLists erkennt DVB-Radio-Sender über MediaType="2" (z. B. SWR3)
        val radioXml = """
            <services>
              <service MediaType="1" Name="Das Erste HD" Pid="1" Uuid="ch1111"/>
              <service MediaType="2" Name="SWR3" Pid="2" Uuid="ch00f1fbf0-5814-41d5-9ea6-3a39710982cb"/>
            </services>
            <favorites>
              <favorite-list Name="Radio" Creator="servicelist://loewe.ASTRA${'$'}radio" Uuid="sl06412e89-08b2-4846-bd6d-49caeeffecea"/>
            </favorites>
        """.trimIndent()
        val radioUuids = de.loewe.remote.data.soap.LoeweSoapClient.parseRadioUuidsFromExportXml(radioXml)
        assertTrue("ch00f1fbf0-5814-41d5-9ea6-3a39710982cb" in radioUuids)
        assertTrue("sl06412e89-08b2-4846-bd6d-49caeeffecea" in radioUuids)
        assertFalse("ch1111" in radioUuids)

        // Im Radio- & Internetradio-Modus darf KEIN 63 vorangestellt werden (würde den Radioplayer verlassen!)
        assertFalse(
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.shouldPrependLongPress63(
                de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
                de.loewe.remote.data.control.ScreenOffPlaybackContext.RADIO,
            ),
        )
        assertFalse(
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.shouldPrependLongPress63(
                de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
                de.loewe.remote.data.control.ScreenOffPlaybackContext.INTERNET_RADIO,
            ),
        )
        assertEquals(
            listOf(11) + List(7) { 33 } + listOf(38),
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.buildScreenOffKeySequence(
                audioOnlyMode = de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
                customMacroCsv = "",
                playbackContext = de.loewe.remote.data.control.ScreenOffPlaybackContext.INTERNET_RADIO,
            ),
        )
        assertTrue(
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.shouldPrependLongPress63(
                de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
                de.loewe.remote.data.control.ScreenOffPlaybackContext.LIVE_TV,
            ),
        )
        assertTrue(
            de.loewe.remote.data.control.LoeweQuickActionDispatcher.shouldPrependLongPress63(
                de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
                de.loewe.remote.data.control.ScreenOffPlaybackContext.DLNA,
            ),
        )

        // 3. UI-Stil & Secret-Options Standardwerte (LOEWE.-Logo standardmäßig ausgeblendet!)
        val defaults = de.loewe.remote.data.persistence.LoeweStoredSettings()
        assertEquals(de.loewe.remote.data.persistence.UiVisualStyle.BUDDY, defaults.uiVisualStyle)
        assertEquals(
            de.loewe.remote.data.persistence.UiVisualStyle.LOEWE_MINIMAL,
            de.loewe.remote.data.persistence.UiVisualStyle.fromId("loewe_minimal"),
        )
        assertFalse(defaults.secretOptionsUnlocked)
        assertFalse(defaults.showLoeweBrandWordmark)

        // 4. Niederländische EPG-Quellen (NL)
        assertEquals(LoeweEpgSource.EPGSHARE01_NL, LoeweEpgSource.fromId("epgshare01_nl"))
        assertEquals("Nederland (NL)", LoeweEpgSource.EPGSHARE01_NL.regionGroup)
        assertEquals("Nederland (NL)", LoeweEpgSource.OPEN_EPG_NL.regionGroup)
        assertTrue(LoeweEpgSource.EPGSHARE01_NL.feedUrls.any { it.contains("NL1") })

        // 5. Stacktrace-Sammler
        de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector.clear()
        de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector.recordException(
            tag = "UnitTest",
            throwable = IllegalStateException("Testfehler"),
        )
        val traces = de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector.getRecentTraces()
        assertTrue(traces.any { it.contains("[UnitTest]") && it.contains("IllegalStateException: Testfehler") })
        de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector.clear()
    }

    @Test
    fun `v1_6_2 voice parser, youtube share timestamps, mac wlan detector and sat pip guard work cleanly`() {
        // 1. Gemini / Sprachbefehl-Parser (DE + EN)
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.SetVolume(25),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Lautstärke auf 25"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.MuteToggle,
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Ton aus"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.PowerOff,
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Fernseher ausschalten"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.ScreenOff,
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Bild aus"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.SleepTimer(45),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Sleep Timer 45 Minuten"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.ChannelByName("zdf"),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Schalte auf ZDF"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.ChannelByNumber(4),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Sender 4"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.YouTubeSearch("loewe reference"),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Suche auf YouTube Loewe Reference"),
        )

        // 2. YouTube Share-URLs inkl. Startzeit-Extraktion
        assertEquals(
            95,
            de.loewe.remote.data.network.LoeweTvAppsClient.extractYouTubeStartSeconds("https://youtu.be/dQw4w9WgXcQ?t=1m35s"),
        )
        assertEquals(
            120,
            de.loewe.remote.data.network.LoeweTvAppsClient.extractYouTubeStartSeconds("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=120"),
        )
        assertEquals(
            "https://youtu.be/dQw4w9WgXcQ?t=95",
            de.loewe.remote.data.network.LoeweTvAppsClient.buildYouTubeShareUrl("dQw4w9WgXcQ", 95),
        )

        // 3. MAC-basierte LAN/WLAN-Erkennung
        assertEquals(
            de.loewe.remote.data.network.TvNetworkConnectionType.LAN,
            de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
                macAddressLan = "00:09:82:E0:73:77",
                macAddressWlan = null,
            ),
        )
        assertEquals(
            de.loewe.remote.data.network.TvNetworkConnectionType.WLAN,
            de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
                macAddressLan = "00:00:00:00:00:00",
                macAddressWlan = "74:DA:38:11:22:33",
            ),
        )
        assertEquals(
            de.loewe.remote.data.network.TvNetworkConnectionType.WLAN,
            de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
                macAddressLan = "00:09:82:E0:73:77",
                macAddressWlan = "74:DA:38:11:22:33",
                arpMacHint = "74:DA:38:11:22:33",
            ),
        )

        // 4. Sat-PIP Single-Tuner-Schutz
        val blocked = de.loewe.remote.data.soap.LoeweSatPipGuard.evaluateSatPipRequest(
            mainLocator = "channel://1:1019:10301:1",
            pipLocator = "channel://1:1011:11110:2",
            channelListName = "ASTRA 19.2°E",
            chassis = "SL410",
            drPlusAvailable = false,
            singleSatTunerOverride = null,
        )
        assertTrue(blocked is de.loewe.remote.data.soap.SatPipDecision.BlockSingleTuner)

        // Gleicher Sat-Transponder bleibt auch auf Single-Tuner erlaubt
        val sameTp = de.loewe.remote.data.soap.LoeweSatPipGuard.evaluateSatPipRequest(
            mainLocator = "channel://1:1019:10301:1",
            pipLocator = "channel://1:1019:10302:2",
            channelListName = "ASTRA 19.2°E",
            chassis = "SL410",
            drPlusAvailable = false,
            singleSatTunerOverride = null,
        )
        assertTrue(sameTp is de.loewe.remote.data.soap.SatPipDecision.Allow)

        // Dual-Tuner (SL420 DR+) erlaubt 2 verschiedene Sat-Transponder
        val dualAllowed = de.loewe.remote.data.soap.LoeweSatPipGuard.evaluateSatPipRequest(
            mainLocator = "channel://1:1019:10301:1",
            pipLocator = "channel://1:1011:11110:2",
            channelListName = "ASTRA 19.2°E",
            chassis = "SL420",
            drPlusAvailable = true,
            singleSatTunerOverride = null,
        )
        assertTrue(dualAllowed is de.loewe.remote.data.soap.SatPipDecision.Allow)

        // Dual-Tuner mit manuellem „1 Sat-Leitung“-Override blockt sauber
        val dualSingleCable = de.loewe.remote.data.soap.LoeweSatPipGuard.evaluateSatPipRequest(
            mainLocator = "channel://1:1019:10301:1",
            pipLocator = "channel://1:1011:11110:2",
            channelListName = "ASTRA 19.2°E",
            chassis = "SL420",
            drPlusAvailable = true,
            singleSatTunerOverride = true,
        )
        assertTrue(dualSingleCable is de.loewe.remote.data.soap.SatPipDecision.BlockSingleTuner)

        // 5. v1.8.3: Sleep-Timer-Löschen-Schritte, URL-sichere REST-API-ID („Küche“), Widget-Enums & Versions-Sync
        assertEquals(2, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerCancelLeftSteps(15))
        assertEquals(3, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerCancelLeftSteps(30))
        assertEquals(7, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerCancelLeftSteps(120))
        assertEquals(7, de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerCancelLeftSteps(0))
        assertEquals("kueche", de.loewe.remote.data.persistence.normalizeTvApiId("Küche"))
        assertEquals(
            de.loewe.remote.data.persistence.WidgetLayoutMode.EXTENDED,
            de.loewe.remote.data.persistence.WidgetLayoutMode.fromId("extended"),
        )
        assertEquals(
            de.loewe.remote.data.persistence.WidgetSlotFunction.OPEN_EPG,
            de.loewe.remote.data.persistence.WidgetSlotFunction.fromId("open_epg", de.loewe.remote.data.persistence.WidgetSlotFunction.FAV_1),
        )
        val verParts = BuildConfig.VERSION_NAME.split('.').map { it.toInt() }
        assertEquals(verParts[0] * 10000 + verParts[1] * 100 + verParts[2], BuildConfig.VERSION_CODE)

        // 6. v1.8.4: YouTube-Open ohne Fehlsuche, DR+/DLNA-Sprachsuche, Sleep-Aus & bebilderte REST-API HTML-Doku
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.LaunchApp("youtube"),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("YouTube öffnen"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.LaunchApp("youtube"),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("YouTube starten"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.SearchDrPlus("tatort"),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("DR+ Suche Tatort"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.SearchDlna("musik"),
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Suche im DLNA nach Musik"),
        )
        assertEquals(
            de.loewe.remote.data.voice.LoeweVoiceCommand.SleepTimerOff,
            de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse("Sleep Timer aus"),
        )

        val htmlDocs = de.loewe.remote.data.network.LoeweRestApiHtmlDocs.buildHtml(
            baseUrl = "http://192.168.178.50:8095",
            profiles = listOf(
                de.loewe.remote.data.persistence.LoeweTvProfile(
                    id = "tv-ref85",
                    name = "Loewe Reference 85",
                    apiId = "wohnzimmer",
                    ip = "192.168.178.121",
                    chassis = "SL420",
                    clientId = "LoeweBuddy-1",
                ),
            ),
            requiresToken = false,
        )
        assertTrue(htmlDocs.contains("<svg"))
        assertTrue(htmlDocs.contains("Home Assistant"))
        assertTrue(htmlDocs.contains("wohnzimmer"))
        assertTrue(htmlDocs.contains("RC-Code-Referenz"))

        // 7. v1.8.5: Frei belegbare 5 Widget-Haupttasten, direkte TV-Aktionen & Assist-Media OLED-Akzente
        val customKeys = listOf(
            de.loewe.remote.data.persistence.WidgetSlotFunction.POWER_TOGGLE,
            de.loewe.remote.data.persistence.WidgetSlotFunction.CH_DOWN,
            de.loewe.remote.data.persistence.WidgetSlotFunction.CH_UP,
            de.loewe.remote.data.persistence.WidgetSlotFunction.TV_EPG,
            de.loewe.remote.data.persistence.WidgetSlotFunction.TV_YOUTUBE,
        )
        val encoded = de.loewe.remote.data.persistence.WidgetSlotFunction.encodeKeyList(customKeys)
        assertEquals(customKeys, de.loewe.remote.data.persistence.WidgetSlotFunction.decodeKeyList(encoded))
        assertEquals(
            de.loewe.remote.data.control.LoeweQuickAction.TV_EPG_MENU,
            de.loewe.remote.data.control.LoeweQuickAction.fromWireId("tv_epg_menu"),
        )
        assertEquals(
            de.loewe.remote.data.control.LoeweQuickAction.LAUNCH_YOUTUBE_TV,
            de.loewe.remote.data.control.LoeweQuickAction.fromWireId("launch_youtube_tv"),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistOledAccent.AMBER,
            de.loewe.remote.data.persistence.AssistOledAccent.fromId("amber"),
        )

        // 8. v1.8.6: App-weite 6 Akzentfarben, dynamischer Theme-State & 1:1 OLED-Slots / Artwork / Balken
        assertEquals(6, de.loewe.remote.data.persistence.AssistOledAccent.entries.size)
        assertEquals(
            de.loewe.remote.data.persistence.AssistOledAccent.RUBY,
            de.loewe.remote.data.persistence.AssistOledAccent.fromId("ruby"),
        )
        assertEquals(
            de.loewe.remote.data.persistence.AssistOledAccent.COBALT,
            de.loewe.remote.data.persistence.AssistOledAccent.fromId("cobalt"),
        )
        val rubyAccent = de.loewe.remote.data.persistence.AssistOledAccent.RUBY
        de.loewe.remote.ui.theme.LoeweAccentThemeState.apply(
            accent = androidx.compose.ui.graphics.Color(rubyAccent.appAccentArgb),
            container = androidx.compose.ui.graphics.Color(rubyAccent.appContainerArgb),
        )
        assertEquals(androidx.compose.ui.graphics.Color(rubyAccent.appAccentArgb), de.loewe.remote.ui.theme.LoeweIceBlue)
        val defaultAccent = de.loewe.remote.data.persistence.AssistOledAccent.ICE_BLUE
        de.loewe.remote.ui.theme.LoeweAccentThemeState.apply(
            accent = androidx.compose.ui.graphics.Color(defaultAccent.appAccentArgb),
            container = androidx.compose.ui.graphics.Color(defaultAccent.appContainerArgb),
        )

        val customOledSlots = listOf(
            de.loewe.remote.data.persistence.OledSlotItem.SOURCE_OR_CHANNEL,
            de.loewe.remote.data.persistence.OledSlotItem.NOW_PLAYING_TITLE,
            de.loewe.remote.data.persistence.OledSlotItem.NEXT_PROGRAM,
            de.loewe.remote.data.persistence.OledSlotItem.VOLUME_AND_MUTE,
            de.loewe.remote.data.persistence.OledSlotItem.PIP_AND_TIMERS,
            de.loewe.remote.data.persistence.OledSlotItem.DR_PLUS_STORAGE,
            de.loewe.remote.data.persistence.OledSlotItem.NETWORK_LATENCY,
            de.loewe.remote.data.persistence.OledSlotItem.TV_MODEL_CHASSIS,
        )
        val encodedSlots = de.loewe.remote.data.persistence.OledSlotItem.encodeSlots(customOledSlots)
        assertEquals(customOledSlots, de.loewe.remote.data.persistence.OledSlotItem.decodeSlots(encodedSlots))
        assertTrue(de.loewe.remote.data.persistence.LoeweStoredSettings().assistOledGrowCoverOnHiddenRows)
        assertEquals(
            de.loewe.remote.data.persistence.OledArtworkMode.AUTO_COVER_OR_EPG,
            de.loewe.remote.data.persistence.OledArtworkMode.fromId("auto_cover_epg"),
        )
        assertEquals(
            de.loewe.remote.data.persistence.OledBarMode.PROGRESS_ONLY,
            de.loewe.remote.data.persistence.OledBarMode.fromId("progress_only"),
        )

        // 9. v1.8.7: Original Assist-Media-Höhe (2×), zentriertes Cover-Layout & DLNA Film-/Musik-/Bild-Erkennung
        assertEquals(
            de.loewe.remote.data.persistence.OledDisplaySize.ORIGINAL_ASSIST_MEDIA,
            de.loewe.remote.data.persistence.OledDisplaySize.fromId("original"),
        )
        assertEquals(
            de.loewe.remote.data.persistence.OledArtworkLayout.CENTER_HERO,
            de.loewe.remote.data.persistence.OledArtworkLayout.fromId("center_hero"),
        )
        assertEquals(
            de.loewe.remote.ui.components.OledMediaKind.VIDEO,
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.detectMediaKind(uriOrFileName = "http://nas/Inception.2010.1080p.BluRay.x264.mkv"),
        )
        assertEquals(
            de.loewe.remote.ui.components.OledMediaKind.AUDIO,
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.detectMediaKind(uriOrFileName = "http://nas/01 - Pink Floyd - Wish You Were Here.flac"),
        )
        assertEquals(
            de.loewe.remote.ui.components.OledMediaKind.IMAGE,
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.detectMediaKind(mimeType = "image/jpeg"),
        )
        assertEquals(
            "Inception",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.cleanMediaTitleForLookup(
                "Inception.2010.1080p.BluRay.x264-GROUP.mkv",
                de.loewe.remote.ui.components.OledMediaKind.VIDEO,
            ),
        )
        assertEquals(
            "Pink Floyd - Wish You Were Here",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.cleanMediaTitleForLookup(
                "01 - Pink Floyd - Wish You Were Here.flac",
                de.loewe.remote.ui.components.OledMediaKind.AUDIO,
            ),
        )

        // 10. v1.8.8: Freie Multi-Datenbank Cover-Parser (Deezer, TVMaze, MusicBrainz, Wikipedia) & URI-Dateiname
        assertEquals(
            "Der Pate 1972.mkv",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.extractFileNameFromUri(
                "http://192.168.178.10:50002/video/Der%20Pate%201972.mkv?dlna=1",
            ),
        )
        assertEquals(
            "https://e-cdns-images.dzcdn.net/images/cover/abc/500x500.jpg",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.parseDeezerCoverUrl(
                """{"data":[{"album":{"cover_big":"https:\/\/e-cdns-images.dzcdn.net\/images\/cover\/abc\/500x500.jpg"}}]}""",
            ),
        )
        assertEquals(
            "https://static.tvmaze.com/uploads/images/medium_portrait/1/4600.jpg",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.parseTvMazePosterUrl(
                """{"name":"Tatort","image":{"medium":"https://static.tvmaze.com/uploads/images/medium_portrait/1/4600.jpg"}}""",
            ),
        )
        assertEquals(
            "12345678-1234-1234-1234-1234567890ab",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.parseMusicBrainzReleaseId(
                """{"recordings":[{"releases":[{"id":"12345678-1234-1234-1234-1234567890ab","title":"Album"}]}]}""",
            ),
        )
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Poster.jpg/400px-Poster.jpg",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.parseWikipediaThumbnailUrl(
                """{"query":{"pages":{"1":{"thumbnail":{"source":"https:\/\/upload.wikimedia.org\/wikipedia\/commons\/thumb\/a\/ab\/Poster.jpg\/400px-Poster.jpg"}}}}}""",
            ),
        )

        // 11. v1.8.10: Jellyfin/Emby LAN-Poster-Ableitung & Wikipedia DE->EN Langlink-Parser
        assertEquals(
            "http://192.168.178.3:8096/Items/1782144/Images/Primary?maxWidth=500",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.deriveMediaServerArtworkUrl(
                "http://192.168.178.3:8096/videos/1782144/original.mkv?DeviceId=abc&api_key=xyz",
            ),
        )
        assertEquals(
            "Star Trek II: The Wrath of Khan",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.parseWikipediaEnLanglinkTitle(
                """{"query":{"pages":{"71969":{"title":"Star Trek II: Der Zorn des Khan","langlinks":[{"lang":"en","*":"Star Trek II: The Wrath of Khan"}]}}}}""",
            ),
        )

        // 12. v1.8.11: Jellyfin PlaybackInfo-URL & RunTimeTicks-Parser für OLED-Spielzeitbalken
        assertEquals(
            "http://192.168.178.3:8096/Items/1782144/PlaybackInfo?api_key=xyz",
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.buildMediaServerPlaybackInfoUrl(
                "http://192.168.178.3:8096/videos/1782144/original.mkv?DeviceId=abc&api_key=xyz",
            ),
        )
        assertEquals(
            6_991L,
            de.loewe.remote.ui.components.LoeweMediaCoverResolver.parseJellyfinRunTimeSeconds(
                """{"MediaSources":[{"RunTimeTicks":69918080000}]}""",
            ),
        )
    }
}
