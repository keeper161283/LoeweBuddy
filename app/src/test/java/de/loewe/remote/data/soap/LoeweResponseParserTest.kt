package de.loewe.remote.data.soap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LoeweResponseParserTest {

    private val parser = LoeweResponseParser()

    @Test
    fun parseCurrentStatus_handlesMixedGetCurrentPlaybackAndItvFcid() {
        // Kap. 9.11 Fallstrick: GetCurrentPlayback statt GetCurrentStatusResponse & Itv.fcid statt fcid
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
                <SOAP-ENV:Body>
                    <m:GetCurrentPlayback xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                        <Itv.fcid>42</Itv.fcid>
                        <m:ClientId>LRemoteClient-0-12345</m:ClientId>
                        <m:Power>tv</m:Power>
                        <m:Player>0</m:Player>
                        <m:Locator>dvb://1.2.3</m:Locator>
                        <m:ServiceName>Das Erste HD</m:ServiceName>
                        <m:ChannelListHash>hash-ch-1</m:ChannelListHash>
                        <m:TimerListHash>hash-tm-2</m:TimerListHash>
                    </m:GetCurrentPlayback>
                </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()

        val status = parser.parseCurrentStatus(xml)
        assertEquals(42L, status.fcid)
        assertEquals("LRemoteClient-0-12345", status.clientId)
        assertTrue(status.isPoweredOn)
        assertFalse(status.isStandby)
        assertEquals("dvb://1.2.3", status.locator)
        assertEquals("Das Erste HD", status.serviceName)
        assertEquals("hash-ch-1", status.channelListHash)
        assertEquals("hash-tm-2", status.timerListHash)
    }

    @Test
    fun parseTimerList_handlesGetGetTimerListResponse_ResultSpaceTimerList_AndSourceAnchestorUuid() {
        // Kap. 9.13.1 Fallstricke: GetGetTimerListResponse, <Result TimerList>, SourceAnchestorUuid
        val xml = """
            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
              <env:Body>
                <m:GetGetTimerListResponse>
                  <m:fcid>99</m:fcid>
                  <m:SequenceNumber>7</m:SequenceNumber>
                  <m:TotalResults>1</m:TotalResults>
                  <m:Result TimerList>
                    <m:ResultItemTimer>
                      <m:Uuid>timer-uuid-1</m:Uuid>
                      <m:SourceAnchestorUuid>anc-uuid-99</m:SourceAnchestorUuid>
                      <m:Title>Tagesschau & Wetter</m:Title>
                      <m:ChannelName>ARD</m:ChannelName>
                      <m:Locator>dvb://1.1019.10301</m:Locator>
                      <m:Start>1700000000</m:Start>
                      <m:End>1700000900</m:End>
                      <m:RecordingType>once</m:RecordingType>
                    </m:ResultItemTimer>
                  </m:Result TimerList>
                </m:GetGetTimerListResponse>
              </env:Body>
            </env:Envelope>
        """.trimIndent()

        val result = parser.parseTimerList(xml)
        assertEquals(99L, result.fcid)
        assertEquals(7L, result.sequenceNumber)
        assertEquals(1, result.totalResults)
        assertEquals(1, result.items.size)

        val item = result.items.first()
        assertEquals("timer-uuid-1", item.uuid)
        assertEquals("anc-uuid-99", item.sourceAncestorUuid)
        assertEquals("Tagesschau & Wetter", item.title)
        assertEquals("ARD", item.channelName)
        assertEquals(1700000000L, item.startTimeEpochSeconds)
        assertEquals(1700000900L, item.endTimeEpochSeconds)
        assertEquals("once", item.recordingType)
    }

    @Test
    fun parseVolumes_handlesMismatchedGetSettingsResponseClosingTag() {
        // Kap. 9.20 Fallstrick: GetVolumesResponse schließt mit </m:GetSettingsResponse>
        val xml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetVolumesResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>17</m:fcid>
                  <m:Volume id="master" value="34" min="0" max="99" mute="0"/>
                </m:GetSettingsResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()

        val volumes = parser.parseVolumes(xml)
        assertEquals(17L, volumes.fcid)
        assertEquals(34, volumes.masterVolume)
        assertEquals(false, volumes.isMuted)
        assertEquals(1, volumes.channels.size)
        assertEquals("master", volumes.channels.first().id)
    }

    @Test
    fun parseSettings_handlesFlagTypo10Disabled() {
        // Kap. 9.19 Fallstrick: "10 (disabled)" statt "0"
        val xml = """
            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
              <env:Body>
                <ltv:GetSettingsResponse>
                  <fcid>5</fcid>
                  <Setting id="wol" value="off" flag="10 (disabled)"/>
                  <Setting id="quickstart" value="on" flag="1"/>
                  <Setting id="eco" value="0" flag="10"/>
                </ltv:GetSettingsResponse>
              </env:Body>
            </env:Envelope>
        """.trimIndent()

        val result = parser.parseSettings(xml)
        assertEquals(3, result.settings.size)
        assertEquals(false, result.settings[0].enabledFlag)
        assertEquals(true, result.settings[1].enabledFlag)
        assertEquals(false, result.settings[2].enabledFlag)
    }

    @Test
    fun parseDeviceData_caseAndNamespaceInsensitive() {
        val xml = """
            <envelope>
              <body>
                <getdevicedataresponse>
                  <FCID>3</FCID>
                  <chassis>SL420</chassis>
                  <sw-version>V5.4.6.0</sw-version>
                  <mac-address>00:09:82:11:22:33</mac-address>
                  <DRPlusAvailable>true</DRPlusAvailable>
                </getdevicedataresponse>
              </body>
            </envelope>
        """.trimIndent()

        val data = parser.parseDeviceData(xml)
        assertEquals(3L, data.fcid)
        assertEquals("SL420", data.chassis)
        assertEquals("V5.4.6.0", data.swVersion)
        assertEquals("00:09:82:11:22:33", data.macAddress)
        assertEquals(true, data.drPlusAvailable)
    }

    @Test
    fun parseSoapFault_throwsLoeweSoapFaultException() {
        val xml = """
            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
              <env:Body>
                <env:Fault>
                  <faultcode>SOAP-ENV:Client</faultcode>
                  <faultstring>Invalid ClientId</faultstring>
                </env:Fault>
              </env:Body>
            </env:Envelope>
        """.trimIndent()

        try {
            parser.parseCurrentStatus(xml)
            fail("Erwartete LoeweSoapFaultException")
        } catch (e: LoeweSoapFaultException) {
            assertEquals("SOAP-ENV:Client", e.fault.faultCode)
            assertEquals("Invalid ClientId", e.fault.faultString)
        }
    }

    @Test
    fun parseProgramTimer_detectsConflictAndDelayedNote() {
        val xml = """
            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
              <env:Body>
                <ltv:ProgramTimerResponse>
                  <fcid>12</fcid>
                  <Status>Conflict</Status>
                  <ConflictMessage>Überschneidung mit Aufnahme auf ZDF</ConflictMessage>
                </ltv:ProgramTimerResponse>
              </env:Body>
            </env:Envelope>
        """.trimIndent()

        val result = parser.parseProgramTimer(xml)
        assertTrue(result.hasConflict)
        assertTrue(result.delayedNote)
        assertNotNull(result.conflictMessage)
    }

    @Test
    fun escapeXml_escapesSpecialCharactersAndStripsControlChars() {
        val escaped = LoeweXmlSupport.escapeXml("A & B <tag> \"q\" 'a'\u0000\u0007\n")
        assertEquals("A &amp; B &lt;tag&gt; &quot;q&quot; &apos;a&apos;\n", escaped)
    }

    @Test
    fun parseDeviceData_matchesReference85ByArticleOrSerialNumber() {
        val xml = """
            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
              <env:Body>
                <m:GetDeviceDataResponse>
                  <m:Chassis>SL420</m:Chassis>
                  <m:SerialNumber>54435L47-00142</m:SerialNumber>
                  <m:SW-Version>V5.4.6.0</m:SW-Version>
                </m:GetDeviceDataResponse>
              </env:Body>
            </env:Envelope>
        """.trimIndent()

        val data = parser.parseDeviceData(xml)
        assertEquals("Loewe Reference 85", data.resolvedModelName)
        assertEquals("54435L47-00142", data.serialNumber)
    }

    @Test
    fun parseChannelList_readsResultItemReferenceMediaItemUuidAndThumbnails() {
        val xml = """
            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
              <env:Body>
                <m:GetChannelListResponse>
                  <m:fcid>55</m:fcid>
                  <m:ResultItemFragment sequenceNumber="9" totalResults="2" hash="h9">
                    <m:ResultItemReference mediaItemUuid="chl0:001" caption="Das Erste HD" userChannelNumber="1" locator="dvb://1.1" thumbnailUrl="http://192.168.178.121:1543/logo1.png"/>
                    <m:ResultItemReference mediaItemUuid="chl0:002" shortInfo="ZDF HD" userChannelNumber="2"/>
                  </m:ResultItemFragment>
                </m:GetChannelListResponse>
              </env:Body>
            </env:Envelope>
        """.trimIndent()

        val result = parser.parseChannelList(xml)
        assertEquals(9L, result.sequenceNumber)
        assertEquals(2, result.totalResults)
        assertEquals("h9", result.hash)
        assertEquals(2, result.items.size)
        assertEquals("chl0:001", result.items[0].uuid)
        assertEquals("Das Erste HD", result.items[0].caption)
        assertEquals(1, result.items[0].channelNumber)
        assertEquals("http://192.168.178.121:1543/logo1.png", result.items[0].thumbnailUrl)
        assertEquals("ZDF HD", result.items[1].caption)
    }

    @Test
    fun parseVolumesAndMute_handlesSingularGetVolumeAndGetMute() {
        val volXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetVolumeResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>8</m:fcid>
                  <m:Value>27</m:Value>
                </m:GetVolumeResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val muteXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetMuteResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>9</m:fcid>
                  <m:Value>1</m:Value>
                </m:GetMuteResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()

        val vol = parser.parseVolumes(volXml)
        assertEquals(27, vol.masterVolume)
        assertEquals(true, parser.parseMute(muteXml))
    }

    @Test
    fun parseVolumes_normalizesScaledSL420Volume280000To28() {
        val volXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetVolumeResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>10</m:fcid>
                  <m:Value>280000</m:Value>
                </m:GetVolumeResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val vol = parser.parseVolumes(volXml)
        assertEquals(28, vol.masterVolume)
    }

    @Test
    fun parseMediaItemsAndEpg_resolveChannelLogoAndEvents() {
        val mediaXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetMediaItemResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>22</m:fcid>
                  <m:ResultItemChannel mediaItemUuid="chl0:00080001fff001" caption="Das Erste HD" userChannelNumber="1" locator="dvb://1.2.3" thumbnailUrl="/logos/ard.png" streamingUrl="http://192.168.178.121:1543/live/1"/>
                </m:GetMediaItemResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val items = parser.parseMediaItems(mediaXml, baseHost = "192.168.178.121")
        assertEquals(1, items.size)
        assertEquals("Das Erste HD", items[0].title)
        assertEquals("dvb://1.2.3", items[0].locator)
        assertEquals("http://192.168.178.121:905/logos/ard.png", items[0].thumbnailUrl)
        assertEquals("http://192.168.178.121:1543/live/1", items[0].streamingUrl)

        val epgXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetEpgResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>23</m:fcid>
                  <m:ResultItemFragment totalResults="1">
                    <m:ResultItemEvent mediaEventUuid="ev-1" name="Tagesschau" serviceName="Das Erste HD" locator="dvb://1.2.3" startTime="1766776500" endTime="1766777400" shortInfo="Nachrichten"/>
                  </m:ResultItemFragment>
                </m:GetEpgResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val epg = parser.parseEpg(epgXml, baseHost = "192.168.178.121")
        assertEquals(1, epg.events.size)
        assertEquals("Tagesschau", epg.events[0].title)
        assertEquals("Das Erste HD", epg.events[0].channelName)
        assertEquals("dvb://1.2.3", epg.events[0].locator)
        assertEquals(900L, epg.events[0].durationSeconds)
    }

    @Test
    fun parseRealSL420Responses_handlesMediaInformationShortInfoDrPlusImageUrlAndFolders() {
        val realMediaItemXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetMediaItemResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>27</m:fcid>
                  <m:ResultItem>
                    <m:MediaItem itemInfoClass="object.item.videoItem">
                      <m:uuid>chl0:00-00000000ffff00000001</m:uuid>
                      <m:Locator>channel://2:hdmi2:sl1cf0bfac-2a6f-441b-8e22-194ac3edae58</m:Locator>
                      <m:Caption>2</m:Caption>
                    </m:MediaItem>
                    <m:MediaInformation>
                      <m:ThumbnailURL>http://192.168.178.121:1543/lt0/fsl2/UUID_DEVICELOGO_devicelogo_bluray.png</m:ThumbnailURL>
                      <m:ShortInfo>Blu-Ray Player</m:ShortInfo>
                      <m:StreamingUrl>http://192.168.178.121:1543/lt0/0/hdmi2</m:StreamingUrl>
                    </m:MediaInformation>
                  </m:ResultItem>
                </m:GetMediaItemResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val media = parser.parseMediaItem(realMediaItemXml, baseHost = "192.168.178.121")
        assertEquals("Blu-Ray Player", media.title)
        assertEquals(2, media.channelNumber)
        assertEquals("http://192.168.178.121:1543/lt0/fsl2/UUID_DEVICELOGO_devicelogo_bluray.png", media.thumbnailUrl)

        val realDrPlusXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetDRPlusArchiveResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:ResultItemDRPlusFragment sequenceNumber="5023233" totalResults="85" returnedResults="1" startIndex="0">
                    <m:ResultItemDRPlus>
                      <m:MediaItemDRPlus itemInfoClass="object.item.videoItem">
                        <m:uuid>UUID_HDR_1</m:uuid>
                        <m:Locator>drplus://UUID_HDR_1</m:Locator>
                      </m:MediaItemDRPlus>
                      <m:MediaInformationDRPlus>
                        <m:Folder>Konzerte</m:Folder>
                        <m:Title>Hellfest 2017</m:Title>
                        <m:ServiceName>arte HD</m:ServiceName>
                        <m:Duration>01:45:06.000</m:Duration>
                        <m:StartTime>2017-06-17T23:44:44+01:00</m:StartTime>
                        <m:StreamingUrl>http://192.168.178.121:1543/lt0/0/rec1</m:StreamingUrl>
                        <m:ImageUrl>http://192.168.178.121:1543/lt0/xetn/0/rec1</m:ImageUrl>
                      </m:MediaInformationDRPlus>
                    </m:ResultItemDRPlus>
                  </m:ResultItemDRPlusFragment>
                </m:GetDRPlusArchiveResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val dr = parser.parseDRPlusArchive(realDrPlusXml, baseHost = "192.168.178.121")
        assertEquals(85, dr.totalResults)
        assertEquals(1, dr.items.size)
        assertEquals("Konzerte", dr.items[0].folder)
        assertEquals("Hellfest 2017", dr.items[0].caption)
        assertEquals(6306L, dr.items[0].durationSeconds)
        assertEquals("17.06.2017 · 23:44", dr.items[0].startTime)
        assertEquals("http://192.168.178.121:1543/lt0/xetn/0/rec1", dr.items[0].thumbnailUrl)

        val realListsXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetListOfChannelListsResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:ResultItemChannelLists totalResults="2">
                    <m:ResultItemChannelList><m:View>avlist1</m:View><m:Name>#3051</m:Name></m:ResultItemChannelList>
                    <m:ResultItemChannelList><m:View>favlist1</m:View><m:Name>Aus&#173;gewählte Sender</m:Name></m:ResultItemChannelList>
                  </m:ResultItemChannelLists>
                </m:GetListOfChannelListsResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val lists = parser.parseListOfChannelLists(realListsXml).lists
        assertEquals("Ausgewählte Sender", lists[0].name)
        assertEquals("HDMI & AV-Eingänge", lists[1].name)

        val sl420Caps = LoeweChassisCapabilities.forChassis("SL420")
        assertEquals(true, sl420Caps.supportsDrPlusStreaming)
        assertEquals(true, sl420Caps.supportsLiveTvStreaming)
        val sl220Caps = LoeweChassisCapabilities.forChassis("SL220")
        assertEquals(false, sl220Caps.supportsDrPlusStreaming)
        val sl710Caps = LoeweChassisCapabilities.forChassis("SL710")
        assertEquals(false, sl710Caps.supportsLegacySoapApi)
    }

    @Test
    fun `parseEpg parses real SL420 LiveEvent with ScheduledTime and skips empty HDMI placeholder`() {
        val realLiveEventXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetCurrentEventResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>906</m:fcid>
                  <m:ItemLocator>channel://1:ch3cefd92d</m:ItemLocator>
                  <m:Locator>channel://1:ch3cefd92d</m:Locator>
                  <m:LiveEvent>
                    <m:Name>Tagesschau</m:Name>
                    <m:ExtendedInfo>Nachrichten aus Deutschland und der Welt</m:ExtendedInfo>
                    <m:Availability>
                      <m:ScheduledTime startTime="1766775600" duration="900"/>
                    </m:Availability>
                  </m:LiveEvent>
                </m:GetCurrentEventResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val parsed = parser.parseEpg(realLiveEventXml)
        assertEquals(1, parsed.events.size)
        assertEquals("Tagesschau", parsed.events[0].title)
        assertEquals("Nachrichten aus Deutschland und der Welt", parsed.events[0].description)
        assertEquals("channel://1:ch3cefd92d", parsed.events[0].locator)
        assertEquals(1766775600L, parsed.events[0].startTimeEpochSeconds)
        assertEquals(900L, parsed.events[0].durationSeconds)
        assertEquals(1766776500L, parsed.events[0].endTimeEpochSeconds)

        val realHdmiEmptyXml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:GetNextEventResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>906</m:fcid>
                  <m:ItemLocator>channel://4:hdmi4</m:ItemLocator>
                  <m:Locator>channel://4:hdmi4</m:Locator>
                  <m:LiveEvent>
                    <m:Name></m:Name>
                    <m:ExtendedInfo></m:ExtendedInfo>
                    <m:Availability>
                      <m:ScheduledTime startTime="3002735356" duration="3067596464"/>
                    </m:Availability>
                  </m:LiveEvent>
                </m:GetNextEventResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val emptyHdmi = parser.parseEpg(realHdmiEmptyXml)
        assertEquals(0, emptyHdmi.events.size)
    }

    @Test
    fun `parseZapToMedia detects empty SL420 session rejection and canonical channel locator matching`() {
        val emptyReject = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:ZapToMediaResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">  </m:ZapToMediaResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        assertEquals(false, parser.parseZapToMedia(emptyReject).success)

        val okAck = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:ZapToMediaResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>43</m:fcid><m:Result>0</m:Result>
                </m:ZapToMediaResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        assertEquals(true, parser.parseZapToMedia(okAck).success)

        assertEquals(
            true,
            LoeweSoapClient.locatorsMatchSameChannel(
                "channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb:sl06412e89-08b2-4846-bd6d-49caeeffecea",
                "channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb",
            ),
        )
        assertEquals(
            false,
            LoeweSoapClient.locatorsMatchSameChannel(
                "channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb",
                "channel://1:ch3cefd92d-c52a-461f-ab5d-44a57a0cfdd9",
            ),
        )
    }

    @Test
    fun `EuropeanStationLogoCatalog matches common European cable and satellite channels`() {
        val cases = mapOf(
            "Das Erste HD" to "das_erste",
            "ZDF HD" to "zdf",
            "ZDFneo HD" to "zdfneo",
            "BR Fernsehen Nord HD" to "br",
            "WDR HD Bonn" to "wdr",
            "RTLZWEI" to "rtlzwei",
            "SAT.1 Gold" to "sat1_gold",
            "ProSieben MAXX" to "prosieben_maxx",
            "ORF 1 HD" to "orf1",
            "SRF zwei HD" to "srf2",
            "Eurosport 1 Deutschland" to "eurosport1",
            "Sky Sport Bundesliga 1 HD" to "sky_sport",
            "BBC One HD" to "bbc",
        )
        for ((name, expectedKey) in cases) {
            val matched = de.loewe.remote.ui.components.EuropeanStationLogoCatalog.match(name)
            assertEquals("Mismatch for $name", expectedKey, matched?.canonicalKey)
        }
    }
}
