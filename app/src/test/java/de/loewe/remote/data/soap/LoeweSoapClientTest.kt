package de.loewe.remote.data.soap

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoeweSoapClientTest {

    private class RecordingTransport(
        private val responder: (HttpTransportRequest) -> HttpTransportResponse,
    ) : LoeweHttpTransport {
        val requests = mutableListOf<HttpTransportRequest>()
        override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
            requests.add(request)
            return responder(request)
        }
    }

    @Test
    fun getDeviceData_worksWithoutClientId_andIncrementsFcid() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val transport = RecordingTransport {
            HttpTransportResponse(
                statusCode = 200,
                statusMessage = "OK",
                headers = emptyMap(),
                body = """
                    <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                      <env:Body>
                        <m:GetDeviceDataResponse>
                          <m:fcid>1</m:fcid>
                          <m:Chassis>SL320</m:Chassis>
                          <m:SW-Version>V4.6.13.0</m:SW-Version>
                          <m:MAC-Address>00:09:82:AA:BB:CC</m:MAC-Address>
                        </m:GetDeviceDataResponse>
                      </env:Body>
                    </env:Envelope>
                """.trimIndent(),
            )
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = dispatcher)

        val first = client.getDeviceData(host = "192.168.1.50", clientId = null)
        assertEquals("SL320", first.chassis)
        assertEquals(1, transport.requests.size)
        assertTrue(transport.requests[0].bodyXml.contains("<fcid>1</fcid>"))
        assertFalse(transport.requests[0].bodyXml.contains("<ClientId>"))

        // Zweiter Aufruf kommt aus dem Cache
        val cached = client.getDeviceData(host = "192.168.1.50", clientId = null)
        assertEquals("SL320", cached.chassis)
        assertEquals(1, transport.requests.size)

        // ForceRefresh inkrementiert fcid auf 2
        client.getDeviceData(host = "192.168.1.50", clientId = null, forceRefresh = true)
        assertEquals(2, transport.requests.size)
        assertTrue(transport.requests[1].bodyXml.contains("<fcid>2</fcid>"))
    }

    @Test
    fun requestAccess_parsesAllAccessStatuses() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val statuses = listOf("Accepted", "Pending", "Denied", "Full")
        var idx = 0
        val transport = RecordingTransport {
            val status = statuses[idx++]
            HttpTransportResponse(
                statusCode = 200,
                statusMessage = "OK",
                headers = emptyMap(),
                body = """
                    <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                      <env:Body>
                        <ltv:RequestAccessResponse>
                          <fcid>$idx</fcid>
                          <ClientId>LRemoteClient-0-999</ClientId>
                          <AccessStatus>$status</AccessStatus>
                        </ltv:RequestAccessResponse>
                      </env:Body>
                    </env:Envelope>
                """.trimIndent(),
            )
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = dispatcher)

        val results = statuses.map {
            client.requestAccess(
                host = "192.168.1.50",
                deviceUuid = "uuid-123",
                deviceName = "Pixel <Test>",
            )
        }

        assertEquals(
            listOf(AccessStatus.ACCEPTED, AccessStatus.PENDING, AccessStatus.DENIED, AccessStatus.FULL),
            results.map { it.accessStatus },
        )
        assertEquals("LRemoteClient-0-999", results.first().clientId)
        assertTrue(transport.requests.first().bodyXml.contains("<DeviceName>Pixel &lt;Test&gt;</DeviceName>"))
    }

    @Test
    fun injectRCKey_sendsAlphabetAndModes_andToleratesEmptyResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val transport = RecordingTransport {
            HttpTransportResponse(statusCode = 200, statusMessage = "OK", headers = emptyMap(), body = "")
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = dispatcher)

        val result = client.injectRCKey(
            host = "192.168.1.50",
            clientId = "client-1",
            events = listOf(
                RCKeyEvent(LoeweRCKeys.VOLUME_UP, RCKeyMode.PRESS),
                RCKeyEvent(LoeweRCKeys.VOLUME_UP, RCKeyMode.REPEAT),
                RCKeyEvent(LoeweRCKeys.VOLUME_UP, RCKeyMode.DELAYED),
                RCKeyEvent(LoeweRCKeys.VOLUME_UP, RCKeyMode.RELEASE),
            ),
        )

        assertTrue(result.acknowledged)
        assertTrue(result.rawResponseEmpty)
        val xml = transport.requests.single().bodyXml
        assertTrue(xml.contains("""alphabet="l2700" value="21" mode="press""""))
        assertTrue(xml.contains("""mode="repeat""""))
        assertTrue(xml.contains("""mode="delayed""""))
        assertTrue(xml.contains("""mode="release""""))
    }

    @Test
    fun channelListCaching_usesHashAndForceRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var now = 1_000L
        val transport = RecordingTransport {
            HttpTransportResponse(
                statusCode = 200,
                statusMessage = "OK",
                headers = emptyMap(),
                body = """
                    <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                      <env:Body>
                        <ltv:GetChannelListResponse>
                          <fcid>1</fcid>
                          <SequenceNumber>10</SequenceNumber>
                          <TotalResults>1</TotalResults>
                          <Hash>ch-hash-A</Hash>
                          <ResultItemFragment>
                            <ResultItemChannel uuid="u1" caption="ZDF HD" channelNumber="2" locator="dvb://1.2"/>
                          </ResultItemFragment>
                        </ltv:GetChannelListResponse>
                      </env:Body>
                    </env:Envelope>
                """.trimIndent(),
            )
        }
        val client = LoeweSoapClient(
            transport = transport,
            ioDispatcher = dispatcher,
            clockMs = { now },
        )

        val r1 = client.getChannelList("192.168.1.50", "c1", channelListView = "tv-list-1", expectedHash = "ch-hash-A")
        assertFalse(r1.fromCache)
        assertEquals(1, r1.items.size)

        // Innerhalb TTL + gleicher Hash -> Cache-Treffer
        now += 5_000L
        val r2 = client.getChannelList("192.168.1.50", "c1", channelListView = "tv-list-1", expectedHash = "ch-hash-A")
        assertTrue(r2.fromCache)
        assertEquals(1, transport.requests.size)

        // Geänderter Hash -> erneuter Request
        val r3 = client.getChannelList("192.168.1.50", "c1", channelListView = "tv-list-1", expectedHash = "ch-hash-B")
        assertFalse(r3.fromCache)
        assertEquals(2, transport.requests.size)
    }

    @Test
    fun experimentalTimerDeletion_isGatedByFeatureFlag_andLogsRawXml() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val transport = RecordingTransport {
            HttpTransportResponse(
                statusCode = 200,
                statusMessage = "OK",
                headers = emptyMap(),
                body = """
                    <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                      <env:Body>
                        <ltv:DeleteTimerResponse><fcid>1</fcid><Status>OK</Status></ltv:DeleteTimerResponse>
                      </env:Body>
                    </env:Envelope>
                """.trimIndent(),
            )
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = dispatcher)

        // Standardmäßig deaktiviert
        try {
            client.deleteTimerExperimental("192.168.1.50", "c1", "timer-1")
            fail("Erwartete ExperimentalFeatureDisabledException")
        } catch (_: ExperimentalFeatureDisabledException) {
            // erwartet
        }

        // Feature-Flag aktivieren -> Aufruf erlaubt & im Diagnose-Log enthalten
        client.updateConfig { it.copy(experimentalTimerActionsEnabled = true) }
        val result = client.deleteTimerExperimental("192.168.1.50", "c1", "timer-1")
        assertTrue(result.acceptedByServer)
        assertEquals(1, client.diagnosticLogs.value.size)
        assertEquals("DeleteTimer", client.diagnosticLogs.value.first().action)
    }

    @Test
    fun injectKeyboardKey_emitsSpecCompliantModifiersAndScancodes_andDetectsExpiredSession() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var call = 0
        val transport = RecordingTransport {
            call++
            val body = if (call == 3) {
                // Abgelaufene SL420-Session: leere InjectKeyboardKeyResponse ohne fcid/ClientId
                """
                    <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
                      <SOAP-ENV:Body>
                        <m:InjectKeyboardKeyResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">  </m:InjectKeyboardKeyResponse>
                      </SOAP-ENV:Body>
                    </SOAP-ENV:Envelope>
                """.trimIndent()
            } else {
                """
                    <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
                      <SOAP-ENV:Body>
                        <m:InjectKeyboardKeyResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                          <m:fcid>$call</m:fcid><m:ClientId>c1</m:ClientId>
                        </m:InjectKeyboardKeyResponse>
                      </SOAP-ENV:Body>
                    </SOAP-ENV:Envelope>
                """.trimIndent()
            }
            HttpTransportResponse(200, "OK", emptyMap(), body)
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = dispatcher)

        // 1. Unicode-Zeichen mit Pflicht-Attribut modifiers="" (Kap. 9.4.2)
        val rUnicode = client.injectKeyboardKey("192.168.1.50", "c1", keyValue = "e")
        assertTrue(rUnicode.acknowledged)
        assertFalse(rUnicode.rawResponseEmpty)
        val req1 = transport.requests[0].bodyXml
        assertTrue(req1.contains("""<KeyboardKeyEvent mode="press" modifiers="" value="101"/>"""))
        assertTrue(req1.contains("""<KeyboardKeyEvent mode="release" modifiers="" value="101"/>"""))

        // 2. Sondertaste Backspace mit modifiers="scancode" (Scancode 14)
        val rScancode = client.injectKeyboardKey(
            host = "192.168.1.50",
            clientId = "c1",
            keyValue = "",
            keyCode = LoeweKeyboardScancodes.BACKSPACE,
            useScancode = true,
        )
        assertTrue(rScancode.acknowledged)
        val req2 = transport.requests[1].bodyXml
        assertTrue(req2.contains("""<KeyboardKeyEvent mode="press" modifiers="scancode" value="14"/>"""))
        assertTrue(req2.contains("""<KeyboardKeyEvent mode="release" modifiers="scancode" value="14"/>"""))

        // 3. Leere Antwort bei abgelaufener ClientId wird als rawResponseEmpty erkannt
        val rExpired = client.injectKeyboardKey("192.168.1.50", "c1", keyValue = "a")
        assertTrue(rExpired.rawResponseEmpty)
        assertFalse(rExpired.acknowledged)
    }

    @Test
    fun prepareEpgTimelineData_handles250ChannelsEfficiently_andMatchesTimers() {
        val baseEpoch = 1_800_000_000L
        val channels = (1..250).map { idx ->
            ChannelItem(
                uuid = "ch-uuid-$idx",
                caption = "Sender $idx",
                channelNumber = idx,
                locator = "channel://1:ch$idx:list1",
            )
        }
        val events = channels.flatMap { ch ->
            (0 until 12).map { slot ->
                val start = baseEpoch + slot * 3600L
                EpgEventItem(
                    uuid = "${ch.uuid}-ev-$slot",
                    title = "Sendung ${ch.channelNumber}-$slot",
                    channelName = ch.caption,
                    channelUuid = ch.uuid,
                    locator = ch.locator,
                    startTimeEpochSeconds = start,
                    endTimeEpochSeconds = start + 3600L,
                )
            }
        }
        val timers = listOf(
            TimerItem(
                uuid = "t1",
                title = "Sendung 1-0",
                channelName = "Sender 1",
                locator = "channel://1:ch1:list1",
                startTimeEpochSeconds = baseEpoch,
                endTimeEpochSeconds = baseEpoch + 3600L,
            ),
        )

        val prepared = de.loewe.remote.ui.components.prepareEpgTimelineData(
            channels = channels,
            events = events,
            timers = timers,
            forecastHours = 48,
            nowSec = baseEpoch + 600L,
        )
        assertEquals(250, prepared.rows.size)
        assertEquals(96, prepared.slotMarks.size)
        assertTrue(prepared.rows.first().blocks.first().isScheduledTimer)
        assertTrue(prepared.rows.first().blocks.first().isLive)
    }

    @Test
    fun loeweStringsFor_populatesAllLanguagesCompletely() {
        de.loewe.remote.ui.i18n.LoeweAppLanguage.entries.forEach { lang ->
            val s = de.loewe.remote.ui.i18n.loeweStringsFor(lang)
            assertTrue(s.setupConnectionTitle.isNotBlank())
            assertTrue(s.setupDeviceInfoTitle.isNotBlank())
            assertTrue(s.drArchiveTitle.isNotBlank())
            assertTrue(s.timersTitle.isNotBlank())
            assertTrue(s.epgLoadingTimeline.isNotBlank())
            assertTrue(s.dlnaLocalMediaTitle.isNotBlank())
            assertTrue(s.tvsActiveDeviceTitle.isNotBlank())
            assertTrue(s.diagLogTitle.isNotBlank())
            assertTrue(s.statusPopupTitle.isNotBlank())
            assertTrue(s.statusPopupConnectionQuality.isNotBlank())
            assertTrue(s.setupLogoEditorTitle.isNotBlank())
            assertTrue(s.logoEditorPickImage.isNotBlank())
            assertTrue(s.tvStatusReady.isNotBlank())
            assertTrue(s.tvMb180DlnaReady.isNotBlank())
            assertTrue(s.dlnaSlideshowTitle.isNotBlank())
            assertTrue(s.dlnaSlideshowStart.isNotBlank())
            assertTrue(s.drDetailTitle.isNotBlank())
            assertTrue(s.drDetailPlayOnTv.isNotBlank())
            assertTrue(s.drDetailPlayOnPhone.isNotBlank())
            assertTrue(s.setupDmsNameTitle.isNotBlank())
            assertTrue(s.dlnaClearSharedList.isNotBlank())
            assertTrue(s.epgLoadMore10.isNotBlank())
            assertTrue(s.epgNoMoreAvailable.isNotBlank())
            assertTrue(s.timersOpenEpgButton.isNotBlank())
            assertTrue(s.timerDeleteWarningInline.isNotBlank())
            assertTrue(s.helpTimerSafetyBody.isNotBlank())
            assertTrue(s.helpEpgSetupBody.isNotBlank())
            assertTrue(s.helpLogoEditorBody.isNotBlank())
            assertTrue(s.helpDeviceEditorBody.isNotBlank())
            assertTrue(s.helpDmsNameBody.isNotBlank())
            assertTrue(s.helpDlnaLocalBody.isNotBlank())
            assertTrue(s.helpDlnaBrowseBody.isNotBlank())
            assertTrue(s.helpDlnaStreamingBody.isNotBlank())
            assertTrue(s.helpEpgGuideBody.isNotBlank())
            assertTrue(s.helpDrPlaybackBody.isNotBlank())
            assertTrue(s.helpDrArchiveBody.isNotBlank())
            assertTrue(s.helpKeyboardBody.isNotBlank())
            assertTrue(s.helpTvManagementBody.isNotBlank())
            assertTrue(s.setupDeviceEditorTitle.isNotBlank())
            assertTrue(s.sourcePickerTitle.isNotBlank())
            assertTrue(s.statusPopupRecordingBannerTitle.isNotBlank())
            assertTrue(s.drDetailDeleteButton.isNotBlank())
            assertTrue(s.drDeleteSingleQuestion.isNotBlank())
            assertTrue(s.helpDrDeleteBody.isNotBlank())
            assertTrue(s.timerStopRecordingTitle.isNotBlank())
            assertTrue(s.timerStopRecordingButtonDirect.isNotBlank())
            assertTrue(s.helpTimerStopRecordingBody.isNotBlank())
            assertTrue(s.ui.drDeleteApiNote.isNotBlank())
            assertTrue(s.ui.drDeleteOpenArchiveOnTv.isNotBlank())
            assertTrue(s.ui.drDeleteHighlightedButton.isNotBlank())
            assertTrue(s.ui.drDeleteDoneAndRefresh.isNotBlank())
            assertTrue(s.ui.programTimerTitle.isNotBlank())
            assertTrue(s.ui.tvDialogModelLabel.isNotBlank())
            assertTrue(s.ui.tvDialogIpLabel.isNotBlank())
            assertTrue(s.ui.connIpFieldLabel.isNotBlank())
            assertTrue(s.ui.dlnaFilterPlaceholder.isNotBlank())
            assertTrue(s.ui.streamErrorTitle.isNotBlank())
            assertTrue(s.ui.diagEmptyHint.isNotBlank())
            assertTrue(s.ui.tvAppsSectionTitle.isNotBlank())
            assertTrue(s.ui.setupTvAppsTitle.isNotBlank())
            assertTrue(s.ui.helpTvAppsBody.isNotBlank())
            assertTrue(s.ui.chEditorButtonEdit.isNotBlank())
            assertTrue(s.ui.chEditorAddChannelsButton.isNotBlank())
            assertTrue(s.ui.chEditorHelpBody.isNotBlank())
        }
    }

    @Test
    fun mb180Profile_isRecognizedAsReadyWithoutSoapClientId() {
        val mb180 = de.loewe.remote.data.persistence.LoeweTvProfile(
            name = "Loewe Connect ID",
            ip = "192.168.178.95",
            chassis = "MB180",
            clientId = null,
        )
        assertTrue(mb180.isMb180)
        assertFalse(mb180.isPaired)

        val sl420 = de.loewe.remote.data.persistence.LoeweTvProfile(
            name = "Loewe Reference 85",
            ip = "192.168.178.121",
            chassis = "SL420",
            clientId = null,
        )
        assertFalse(sl420.isMb180)
    }

    @Test
    fun evaluateConnectionQuality_classifiesLatencyAndTimeoutsAccurately() {
        assertEquals(
            de.loewe.remote.ui.state.ConnectionQualityLevel.EXCELLENT,
            de.loewe.remote.ui.state.evaluateConnectionQuality(latencyMs = 45L, consecutiveTimeouts = 0),
        )
        assertEquals(
            de.loewe.remote.ui.state.ConnectionQualityLevel.GOOD,
            de.loewe.remote.ui.state.evaluateConnectionQuality(latencyMs = 220L, consecutiveTimeouts = 0),
        )
        assertEquals(
            de.loewe.remote.ui.state.ConnectionQualityLevel.FAIR,
            de.loewe.remote.ui.state.evaluateConnectionQuality(latencyMs = 620L, consecutiveTimeouts = 0),
        )
        assertEquals(
            de.loewe.remote.ui.state.ConnectionQualityLevel.POOR,
            de.loewe.remote.ui.state.evaluateConnectionQuality(latencyMs = 1_200L, consecutiveTimeouts = 0),
        )
        assertEquals(
            de.loewe.remote.ui.state.ConnectionQualityLevel.OFFLINE,
            de.loewe.remote.ui.state.evaluateConnectionQuality(latencyMs = 40L, consecutiveTimeouts = 2),
        )
        assertEquals(
            de.loewe.remote.ui.state.ConnectionQualityLevel.OFFLINE,
            de.loewe.remote.ui.state.evaluateConnectionQuality(
                latencyMs = null,
                consecutiveTimeouts = 0,
                reachabilityState = de.loewe.remote.ui.state.TvReachabilityState.UNREACHABLE,
            ),
        )
    }

    @Test
    fun customLogoStore_normalizesAndMatchesStationVariants() {
        val key = de.loewe.remote.data.persistence.LoeweCustomLogoStore.normalizeCustomLogoKey("Das Erste HD")
        val entry = de.loewe.remote.data.persistence.CustomChannelLogoEntry(
            channelKey = key,
            displayName = "Das Erste HD",
            source = "https://example.org/ard.png",
            isLocalFile = false,
        )
        val overrides = mapOf(key to entry)
        val matched = de.loewe.remote.data.persistence.LoeweCustomLogoStore.resolveOverride(overrides, "Das Erste")
        assertEquals("https://example.org/ard.png", matched?.source)
    }

    @Test
    fun rewriteChannelLocatorForList_updatesStaleSlotAndListUuidButPreservesExternalInputs() {
        // SL420 GetMediaItem liefert nach MoveServicesFavoriteList veraltete Nummer 4 statt 1
        val rewrittenSlot = LoeweSoapClient.rewriteChannelLocatorForList(
            locator = "channel://4:ch74c9a493-3fd7-4814-b5a4-2b3b7158bddb:sl06412e89-08b2-4846-bd6d-49caeeffecea",
            slotNumber = 1,
            channelListView = "favlistsl06412e89-08b2-4846-bd6d-49caeeffecea",
        )
        assertEquals(
            "channel://1:ch74c9a493-3fd7-4814-b5a4-2b3b7158bddb:sl06412e89-08b2-4846-bd6d-49caeeffecea",
            rewrittenSlot,
        )

        // Neue Favoritenliste: GetMediaItem ignoriert ancestorUuid und liefert falsche Listen-UUID
        val rewrittenList = LoeweSoapClient.rewriteChannelLocatorForList(
            locator = "channel://2:chb59a0698-9b26-47d7-a88a-b373836dc084:sl06412e89-08b2-4846-bd6d-49caeeffecea",
            slotNumber = 1,
            channelListView = "favlistsld57f574c-7ec5-49a3-91be-9b5bf439cd88",
        )
        assertEquals(
            "channel://1:chb59a0698-9b26-47d7-a88a-b373836dc084:sld57f574c-7ec5-49a3-91be-9b5bf439cd88",
            rewrittenList,
        )

        // HDMI/AV & DR+ Locators bleiben unverändert
        val hdmi = "channel://4:hdmi4:sl1cf0bfac-2a6f-441b-8e22-194ac3edae58"
        assertEquals(hdmi, LoeweSoapClient.rewriteChannelLocatorForList(hdmi, 1, "avlistsl1cf0bfac-2a6f-441b-8e22-194ac3edae58"))
        val drPlus = "drplus://UUID_HDR_1234"
        assertEquals(drPlus, LoeweSoapClient.rewriteChannelLocatorForList(drPlus, 1, "favlistsl06412e89-08b2-4846-bd6d-49caeeffecea"))
    }

    @Test
    fun parseExportServiceListsXml_resolvesRealChannelNamesAndValidLocatorsSortedByChannelNum() {
        val sampleExport = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:ExportServiceListsResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:Data>
                    <servicelist version="1.9.9">
                      <services>
                        <service Pid="10" Name="Das Erste HD" Uuid="ch3cefd92d-c52a-461f-ab5d-44a57a0cfdd9"/>
                        <service Pid="11" Name="ZDF HD" Uuid="ch00f1fbf0-5814-41d5-9ea6-3a39710982cb"/>
                        <service Pid="25" Name="WDR HD K&#xF6;ln" Uuid="chd84c442d-7fbf-4a31-918a-fa72514c3bea"/>
                      </services>
                      <favorites>
                        <favorite-list Creator="servicelist://loewe.ASTRA1 19,2&#xB0;E" MaxChannelNumber="507" Name="ASTRA1 19,2&#xB0;E" Pid="3" Uuid="sl92d42f11-6f3c-4c64-a049-7aa14a03b50a"/>
                        <favorite-list Creator="User.tv.&#x24;streaming" MaxChannelNumber="14" Name="Aus&#xAD;ge&#xAD;w&#xE4;hlte Sen&#xAD;der" Pid="4" Uuid="sl06412e89-08b2-4846-bd6d-49caeeffecea"/>
                        <favorite-item ChannelNum="2" FavoriteId="3" ServiceId="11" ServiceName=""/>
                        <favorite-item ChannelNum="1" FavoriteId="3" ServiceId="10" ServiceName=""/>
                        <favorite-item ChannelNum="10" FavoriteId="3" ServiceId="25" ServiceName=""/>
                      </favorites>
                    </servicelist>
                  </m:Data>
                </m:ExportServiceListsResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()

        val parsed = LoeweSoapClient.parseExportServiceListsXml(
            rawXml = sampleExport,
            targetListViewId = "fastscansl92d42f11-6f3c-4c64-a049-7aa14a03b50a",
        )
        assertNotNull(parsed)
        assertEquals("ASTRA1 19,2°E", parsed!!.first)
        assertEquals(3, parsed.second.size)
        assertEquals("Das Erste HD", parsed.second[0].caption)
        assertEquals(1, parsed.second[0].channelNumber)
        assertEquals(
            "channel://1:ch3cefd92d-c52a-461f-ab5d-44a57a0cfdd9:sl92d42f11-6f3c-4c64-a049-7aa14a03b50a",
            parsed.second[0].locator,
        )
        assertEquals("ZDF HD", parsed.second[1].caption)
        assertEquals("WDR HD Köln", parsed.second[2].caption)
        assertEquals(10, parsed.second[2].channelNumber)
    }

    @Test
    fun moveServicesInFavoriteList_rejectsEmptySoapResponseAsFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val emptyRejected = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:MoveServicesFavoriteListResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">  </m:MoveServicesFavoriteListResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val client = LoeweSoapClient(
            transport = RecordingTransport {
                HttpTransportResponse(
                    statusCode = 200,
                    statusMessage = "OK",
                    headers = emptyMap(),
                    body = emptyRejected,
                )
            },
            ioDispatcher = dispatcher,
        )
        val ok = client.moveServicesInFavoriteList(
            host = "192.168.178.121",
            clientId = "LRemoteClient-1",
            viewName = "favlistsl06412e89-08b2-4846-bd6d-49caeeffecea",
            numBegin = 2,
            numEnd = 2,
            numNewPosition = 1,
        )
        assertFalse(ok)
    }
}
