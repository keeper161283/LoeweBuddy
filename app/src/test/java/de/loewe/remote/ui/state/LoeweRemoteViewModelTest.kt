package de.loewe.remote.ui.state

import de.loewe.remote.data.network.DiscoveredLoeweTv
import de.loewe.remote.data.network.LoeweLanGateway
import de.loewe.remote.data.network.LoeweLanTools
import de.loewe.remote.data.network.UpnpDeviceInfo
import de.loewe.remote.data.network.UpnpMediaEntry
import de.loewe.remote.data.persistence.LoewePreferencesStore
import de.loewe.remote.data.persistence.LoeweStoredSettings
import de.loewe.remote.data.persistence.LoeweTvProfile
import de.loewe.remote.data.persistence.TvProfileCodec
import de.loewe.remote.data.soap.AccessStatus
import de.loewe.remote.data.soap.DRPlusItem
import de.loewe.remote.data.soap.HttpTransportRequest
import de.loewe.remote.data.soap.HttpTransportResponse
import de.loewe.remote.data.soap.LoeweHttpProtocol
import de.loewe.remote.data.soap.LoeweHttpTransport
import de.loewe.remote.data.soap.LoeweSoapClient
import de.loewe.remote.data.soap.LoeweTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoeweRemoteViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeLanGateway(
        var upnpDeviceInfo: UpnpDeviceInfo? = null,
        var liveEntries: List<UpnpMediaEntry> = emptyList(),
        var drPlusEntries: List<UpnpMediaEntry> = emptyList(),
        var discoveredTvs: List<DiscoveredLoeweTv> = emptyList(),
    ) : LoeweLanGateway {
        override suspend fun discoverLoeweTvs(
            soapClient: LoeweSoapClient,
            knownIpHint: String?,
            port: Int,
        ): List<DiscoveredLoeweTv> = discoveredTvs

        override suspend fun fetchUpnpDeviceInfo(tvIp: String): UpnpDeviceInfo? = upnpDeviceInfo

        override suspend fun sendWakeOnLan(macAddress: String): Result<Unit> = Result.success(Unit)

        override suspend fun browseUpnpMediaItems(
            tvIp: String,
            isLiveTv: Boolean,
            maxItems: Int,
        ): List<UpnpMediaEntry> = if (isLiveTv) liveEntries.take(maxItems) else drPlusEntries.take(maxItems)

        override suspend fun findUpnpStreamUrl(
            tvIp: String,
            targetTitle: String,
            isLiveTv: Boolean,
        ): String? = browseUpnpMediaItems(tvIp, isLiveTv, 150)
            .firstOrNull { it.title.equals(targetTitle, ignoreCase = true) }
            ?.streamUrl
    }

    private class FakePreferencesStore(
        initial: LoeweStoredSettings = LoeweStoredSettings(),
    ) : LoewePreferencesStore {
        private val state = MutableStateFlow(initial)
        override val settingsFlow: Flow<LoeweStoredSettings> = state

        override suspend fun ensureDeviceUuid(): String {
            val current = state.value.deviceUuid
            if (current.isNotBlank()) return current
            val generated = "generated-device-uuid-1"
            state.update { it.copy(deviceUuid = generated) }
            return generated
        }

        override suspend fun saveTvIp(tvIp: String) {
            state.update { current ->
                val profiles = current.tvProfiles.toMutableList()
                val activeIdx = profiles.indexOfFirst { it.id == current.activeTvId }
                if (activeIdx >= 0) {
                    profiles[activeIdx] = profiles[activeIdx].copy(ip = tvIp)
                } else if (tvIp.isNotBlank()) {
                    profiles.add(LoeweTvProfile(id = "tv-default", name = "Loewe TV", ip = tvIp))
                }
                current.copy(
                    tvProfiles = profiles,
                    activeTvId = profiles.firstOrNull { it.id == current.activeTvId }?.id ?: profiles.firstOrNull()?.id,
                    tvIp = tvIp,
                )
            }
        }

        override suspend fun saveClientId(clientId: String?) {
            state.update { current ->
                val profiles = current.tvProfiles.map { p ->
                    if (p.id == current.activeTvId) p.copy(clientId = clientId) else p
                }
                current.copy(tvProfiles = profiles, clientId = clientId)
            }
        }

        override suspend fun saveDeviceName(deviceName: String) {
            state.update { it.copy(deviceName = deviceName) }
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
            state.update { current ->
                val profiles = current.tvProfiles.map { p ->
                    if (p.id == current.activeTvId) {
                        p.copy(
                            chassis = chassis.ifBlank { p.chassis },
                            macAddress = macAddress.ifBlank { p.macAddress },
                            macAddressWlan = macAddressWlan.ifBlank { p.macAddressWlan },
                            networkConnectionType = networkConnectionType.ifBlank { p.networkConnectionType },
                            swVersion = swVersion.ifBlank { p.swVersion },
                            modelName = modelName.ifBlank { p.modelName },
                            articleNumber = articleNumber.ifBlank { p.articleNumber },
                            serialNumber = serialNumber.ifBlank { p.serialNumber },
                        )
                    } else {
                        p
                    }
                }
                current.copy(
                    tvProfiles = profiles,
                    lastChassis = chassis,
                    lastMacAddress = macAddress,
                )
            }
        }

        override suspend fun setExperimentalTimerActionsEnabled(enabled: Boolean) {
            state.update { it.copy(experimentalTimerActionsEnabled = enabled) }
        }

        override suspend fun setHideDiagnosticsUi(hidden: Boolean) {
            state.update { it.copy(hideDiagnosticsUi = hidden) }
        }

        override suspend fun setHideTvAppsSection(hidden: Boolean) {
            state.update { it.copy(hideTvAppsSection = hidden) }
        }

        override suspend fun setHiddenTvAppIds(ids: Set<String>) {
            state.update { it.copy(hiddenTvAppIds = ids) }
        }

        override suspend fun saveYouTubeScreenId(screenId: String) {
            state.update { current ->
                val profiles = current.tvProfiles.map { p ->
                    if (p.id == current.activeTvId) p.copy(youtubeScreenId = screenId) else p
                }
                current.copy(tvProfiles = profiles)
            }
        }

        override suspend fun saveLastChannelListView(viewId: String) {
            state.update { current ->
                val profiles = current.tvProfiles.map { p ->
                    if (p.id == current.activeTvId) p.copy(lastChannelListView = viewId) else p
                }
                current.copy(tvProfiles = profiles, lastChannelListView = viewId)
            }
        }

        override suspend fun saveMobileRecordingConfig(email: String, pin: String) {
            val cleanEmail = email.trim()
            val cleanPin = pin.trim()
            state.update { current ->
                val profiles = current.tvProfiles.map { p ->
                    if (p.id == current.activeTvId) {
                        p.copy(mobileRecordingEmail = cleanEmail, mobileRecordingPin = cleanPin)
                    } else {
                        p
                    }
                }
                current.copy(
                    tvProfiles = profiles,
                    mobileRecordingEmail = cleanEmail,
                    mobileRecordingPin = cleanPin,
                )
            }
        }

        override suspend fun saveEpgCacheLimits(maxChannels: Int, maxMb: Int, hours: Int) {
            state.update {
                it.copy(
                    epgCacheMaxChannels = maxChannels.coerceIn(5, 250),
                    epgCacheMaxMb = maxMb.coerceIn(1, 100),
                    epgCacheHours = hours.coerceIn(6, 72),
                )
            }
        }

        override suspend fun saveEpgSource(source: de.loewe.remote.data.epg.LoeweEpgSource) {
            state.update { it.copy(epgSource = source) }
        }

        override suspend fun saveUiScaleFactor(scale: Float) {
            state.update { it.copy(uiScaleFactor = scale.coerceIn(0.80f, 1.35f)) }
        }

        override suspend fun saveAppLanguage(language: de.loewe.remote.ui.i18n.LoeweAppLanguage) {
            state.update { it.copy(appLanguage = language) }
        }

        override suspend fun setDisclaimerAccepted(accepted: Boolean) {
            state.update { it.copy(disclaimerAccepted = accepted) }
        }

        override suspend fun resetAllSettings() {
            state.value = LoeweStoredSettings()
        }

        override suspend fun clearPairing() {
            saveClientId(null)
        }

        override suspend fun upsertTvProfile(profile: LoeweTvProfile, setActive: Boolean): LoeweTvProfile {
            state.update { current ->
                val updatedList = current.tvProfiles.filterNot { it.id == profile.id } + profile
                current.copy(
                    tvProfiles = updatedList,
                    activeTvId = if (setActive) profile.id else current.activeTvId,
                    tvIp = if (setActive) profile.ip else current.tvIp,
                    clientId = if (setActive) profile.clientId else current.clientId,
                )
            }
            return profile
        }

        override suspend fun selectActiveTv(profileId: String) {
            state.update { current ->
                val chosen = current.tvProfiles.firstOrNull { it.id == profileId } ?: return@update current
                current.copy(
                    activeTvId = chosen.id,
                    tvIp = chosen.ip,
                    clientId = chosen.clientId,
                    lastChassis = chosen.chassis,
                    lastMacAddress = chosen.macAddress,
                )
            }
        }

        override suspend fun deleteTvProfile(profileId: String) {
            state.update { current ->
                val remaining = current.tvProfiles.filterNot { it.id == profileId }
                val fallback = remaining.firstOrNull()
                current.copy(
                    tvProfiles = remaining,
                    activeTvId = fallback?.id,
                    tvIp = fallback?.ip.orEmpty(),
                    clientId = fallback?.clientId,
                )
            }
        }

        override suspend fun updateActiveTransport(protocol: LoeweHttpProtocol, soapNamespace: String) {
            state.update { current ->
                val profiles = current.tvProfiles.map { p ->
                    if (p.id == current.activeTvId) {
                        p.copy(httpProtocol = protocol, soapNamespace = soapNamespace)
                    } else {
                        p
                    }
                }
                current.copy(tvProfiles = profiles)
            }
        }
    }

    @Test
    fun probeDeviceAndRequestPairing_persistsMetadataAndClientId() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore()
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetDeviceData") -> """
                        <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                          <env:Body>
                            <ltv:GetDeviceDataResponse>
                              <fcid>1</fcid>
                              <Chassis>SL420</Chassis>
                              <SW-Version>V5.4.6.0</SW-Version>
                              <MAC-Address>00:09:82:10:20:30</MAC-Address>
                            </ltv:GetDeviceDataResponse>
                          </env:Body>
                        </env:Envelope>
                    """.trimIndent()

                    request.soapAction.endsWith("#RequestAccess") -> """
                        <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                          <env:Body>
                            <ltv:RequestAccessResponse>
                              <fcid>2</fcid>
                              <ClientId>LRemoteClient-0-4242</ClientId>
                              <AccessStatus>Accepted</AccessStatus>
                            </ltv:RequestAccessResponse>
                          </env:Body>
                        </env:Envelope>
                    """.trimIndent()

                    else -> error("Unexpected action: ${request.soapAction}")
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
        )
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isInitialized)
        assertEquals("generated-device-uuid-1", viewModel.uiState.value.settings.deviceUuid)

        viewModel.updateTvIp("192.168.178.40")
        advanceUntilIdle()

        viewModel.probeDevice()
        advanceUntilIdle()

        assertEquals("SL420", viewModel.uiState.value.deviceData?.chassis)
        assertEquals("00:09:82:10:20:30", viewModel.uiState.value.settings.effectiveMacAddress)

        viewModel.requestPairing()
        advanceUntilIdle()

        assertEquals(AccessStatus.ACCEPTED, viewModel.uiState.value.pairingStatus)
        assertEquals("LRemoteClient-0-4242", viewModel.uiState.value.settings.effectiveClientId)
        assertTrue(viewModel.uiState.value.canControlTv)
    }

    @Test
    fun timeoutError_incrementsConsecutiveTimeoutsAndEnablesWakeOnLanHint() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.40",
                clientId = "LRemoteClient-0-4242",
                deviceUuid = "uuid-1",
                lastMacAddress = "00:09:82:10:20:30",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                throw LoeweTimeoutException("Read timed out")
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showWakeOnLanHint)

        viewModel.refreshStatus()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.consecutiveTimeouts)
        assertNotNull(state.error)
        assertEquals(LoeweErrorKind.TIMEOUT, state.error?.kind)
        assertTrue(state.showWakeOnLanHint)
    }

    @Test
    fun startupAutoPreload_loadsChannelsAndDrPlusArchiveInBackground() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.42",
                clientId = "LRemoteClient-0-4242",
                deviceUuid = "uuid-1",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetDeviceData") ->
                        "<env:Envelope><env:Body><m:GetDeviceDataResponse><Chassis>SL420</Chassis><SW-Version>V5.4.6.0</SW-Version></m:GetDeviceDataResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetCurrentStatus") ->
                        "<env:Envelope><env:Body><m:GetCurrentStatusResponse><Power>tv</Power><ServiceName>ZDF HD</ServiceName></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolumes") ->
                        "<env:Envelope><env:Body><m:GetVolumesResponse><Volume id=\"master\" value=\"280000\" mute=\"0\"/></m:GetSettingsResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetListOfChannelLists") ->
                        "<env:Envelope><env:Body><m:GetListOfChannelListsResponse><ResultItemChannelList uuid=\"list-fav\" view=\"view-fav\" name=\"Favoriten\" mediaType=\"tv\"/></m:GetListOfChannelListsResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetChannelList") ->
                        "<env:Envelope><env:Body><m:GetChannelListResponse><TotalResults>1</TotalResults><ResultItemChannel uuid=\"c1\" caption=\"ZDF HD\" locator=\"channel://zdf\"/></m:GetChannelListResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetDRPlusArchive") ->
                        "<env:Envelope><env:Body><m:GetDRPlusArchiveResponse><TotalResults>1</TotalResults><ResultItemDRPlus uuid=\"d1\" caption=\"Tatort\" locator=\"drplus://1\"/></m:GetDRPlusArchiveResponse></env:Body></env:Envelope>"
                    else ->
                        "<env:Envelope><env:Body><m:GenericResponse/></env:Body></env:Envelope>"
                }
                return HttpTransportResponse(
                    statusCode = 200,
                    statusMessage = "OK",
                    headers = emptyMap(),
                    body = body,
                )
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = true,
        )
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.channels.items.size)
        assertEquals("ZDF HD", viewModel.uiState.value.channels.items.first().caption)
        assertEquals(1, viewModel.uiState.value.drPlusArchive.items.size)
        assertEquals("Tatort", viewModel.uiState.value.drPlusArchive.items.first().caption)
    }

    @Test
    fun runQuickDiagnostics_runsAllSixStepsWhenPaired() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.42",
                clientId = "LRemoteClient-0-4242",
                deviceUuid = "uuid-1",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetDeviceData") ->
                        "<env:Envelope><env:Body><m:GetDeviceDataResponse><Chassis>SL420</Chassis><SW-Version>V5.4.6.0</SW-Version><MAC-Address>00:09:82:11:22:33</MAC-Address></m:GetDeviceDataResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetCurrentStatus") ->
                        "<env:Envelope><env:Body><m:GetCurrentStatusResponse><Power>tv</Power><ServiceName>ARD HD</ServiceName><CurrentEvent>Tagesschau</CurrentEvent></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolumes") ->
                        "<env:Envelope><env:Body><m:GetVolumesResponse><Volume id=\"master\" value=\"25\" mute=\"0\"/></m:GetSettingsResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetListOfChannelLists") ->
                        "<env:Envelope><env:Body><m:GetListOfChannelListsResponse><ResultItemChannelList uuid=\"list-tv\" view=\"view-tv\" name=\"TV\" mediaType=\"tv\"/></m:GetListOfChannelListsResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetChannelList") ->
                        "<env:Envelope><env:Body><m:GetChannelListResponse><TotalResults>1</TotalResults><ResultItemChannel uuid=\"c1\" caption=\"ARD HD\" locator=\"dvb://1\"/></m:GetChannelListResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetTimerList") ->
                        "<env:Envelope><env:Body><m:GetGetTimerListResponse><Result TimerList><ResultItemTimer><Uuid>t1</Uuid><Title>News</Title></ResultItemTimer></Result TimerList></m:GetGetTimerListResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetDRPlusArchive") ->
                        "<env:Envelope><env:Body><m:GetDRPlusArchiveResponse><ResultItemDRPlus uuid=\"d1\" caption=\"Tatort\"/></m:GetDRPlusArchiveResponse></env:Body></env:Envelope>"
                    else -> error("Unexpected action: ${request.soapAction}")
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
        )
        advanceUntilIdle()

        viewModel.runQuickDiagnostics()
        advanceUntilIdle()

        val results = viewModel.uiState.value.quickTestResults
        assertEquals(6, results.size)
        assertTrue(results.all { it.status == QuickTestStatus.PASSED })
        assertEquals(1, viewModel.uiState.value.channelLists.size)
        assertEquals(1, viewModel.uiState.value.channels.items.size)
        assertEquals(1, viewModel.uiState.value.timers.items.size)
        assertEquals(1, viewModel.uiState.value.drPlusArchive.items.size)
    }

    @Test
    fun multiTvProfileSwitchingAndStreamResolution_workCleanly() = runTest(testDispatcher) {
        val tv1 = LoeweTvProfile(id = "tv1", name = "Wohnzimmer", ip = "192.168.178.121", clientId = "c1", chassis = "SL420")
        val tv2 = LoeweTvProfile(id = "tv2", name = "Schlafzimmer", ip = "192.168.178.122", clientId = "c2", chassis = "SL320")
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvProfiles = listOf(tv1, tv2),
                activeTvId = tv1.id,
                tvIp = tv1.ip,
                clientId = tv1.clientId,
                deviceUuid = "uuid-1",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = """
                    <env:Envelope><env:Body>
                      <m:GetMediaItemResponse>
                        <m:Uuid>rec-1</m:Uuid>
                        <m:StreamingUrl>http://192.168.178.121:1543/drplus/rec1.ts</m:StreamingUrl>
                      </m:GetMediaItemResponse>
                    </env:Body></env:Envelope>
                """.trimIndent()
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.streamDRPlusOnPhone(DRPlusItem(uuid = "rec-1", caption = "Tatort", locator = "drplus://rec-1"))
        advanceUntilIdle()

        assertEquals("http://192.168.178.121:1543/drplus/rec1.ts", viewModel.uiState.value.activeStream?.streamUrl)
        assertFalse(viewModel.uiState.value.activeStream!!.isLive)

        viewModel.selectTvProfile("tv2")
        advanceUntilIdle()
        assertEquals("192.168.178.122", viewModel.uiState.value.settings.effectiveTvIp)
        assertEquals("Schlafzimmer", viewModel.uiState.value.activeTv?.displayName)
    }

    @Test
    fun tvProfileCodecAndMacParser_roundTripCorrectly() {
        val profiles = listOf(
            LoeweTvProfile(id = "a", name = "Wohnzimmer", ip = "192.168.178.121", clientId = "cid-1", chassis = "SL420"),
            LoeweTvProfile(id = "b", name = "Studio\tTV", ip = "192.168.178.122", clientId = null, chassis = "SL320"),
        )
        val encoded = TvProfileCodec.encodeList(profiles)
        val decoded = TvProfileCodec.decodeList(encoded)
        assertEquals(profiles, decoded)

        val macBytes = LoeweLanTools.parseMacAddress("00:09:82:11:22:33")
        assertEquals(6, macBytes.size)
        assertEquals(0x82.toByte(), macBytes[2])
    }

    @Test
    fun probeDeviceAndRefreshStatus_enrichesModelSerialAndVolumeFromUpnpAndGetVolume() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1798320263",
                deviceUuid = "uuid-1",
            ),
        )
        val lanGateway = FakeLanGateway(
            upnpDeviceInfo = UpnpDeviceInfo(
                friendlyName = "Loewe TV",
                modelName = "SL420",
                modelNumber = "54433B47",
                serialNumber = "1483",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetDeviceData") ->
                        "<env:Envelope><env:Body><m:GetDeviceDataResponse><Chassis>SL420</Chassis><SW-Version>V5.4.6.0</SW-Version><MAC-Address>00:09:82:11:22:33</MAC-Address></m:GetDeviceDataResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetCurrentStatus") ->
                        "<env:Envelope><env:Body><m:GetCurrentStatusResponse><Power>tv</Power><ServiceName>ARD HD</ServiceName></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolumes") ->
                        "<env:Envelope><env:Body><env:Fault><faultstring>Method not found</faultstring></env:Fault></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolume") ->
                        "<env:Envelope><env:Body><m:GetVolumeResponse><m:Value>280000</m:Value></m:GetVolumeResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetMute") ->
                        "<env:Envelope><env:Body><m:GetMuteResponse><m:Value>0</m:Value></m:GetMuteResponse></env:Body></env:Envelope>"
                    else -> error("Unexpected action: ${request.soapAction}")
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = lanGateway,
        )
        advanceUntilIdle()

        viewModel.probeDevice()
        advanceUntilIdle()

        assertEquals("54433B47", viewModel.uiState.value.deviceData?.articleNumber)
        assertEquals("1483", viewModel.uiState.value.deviceData?.serialNumber)

        viewModel.refreshStatus()
        advanceUntilIdle()

        assertEquals(28, viewModel.uiState.value.currentStatus?.volume)
        assertEquals(false, viewModel.uiState.value.currentStatus?.isMuted)
        assertEquals(28, viewModel.uiState.value.volumes?.masterVolume)
    }

    @Test
    fun muteAndDemute_syncsAgainstTvStatusAndClearsStuckMuteViaSetMuteFallback() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1798320263",
                deviceUuid = "uuid-1",
            ),
        )
        var tvMuted = false
        var setMuteFalseCalls = 0
        var injectCount = 0
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetCurrentStatus") ->
                        "<env:Envelope><env:Body><m:GetCurrentStatusResponse><Power>tv</Power><ServiceName>ARD HD</ServiceName></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolumes") ->
                        "<env:Envelope><env:Body><m:GetVolumesResponse></m:GetVolumesResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolume") ->
                        "<env:Envelope><env:Body><m:GetVolumeResponse><m:Value>250000</m:Value></m:GetVolumeResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetMute") ->
                        "<env:Envelope><env:Body><m:GetMuteResponse><m:Value>${if (tvMuted) 1 else 0}</m:Value></m:GetMuteResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#SetMute") -> {
                        if (request.bodyXml.contains("<Value>0</Value>")) {
                            tvMuted = false
                            setMuteFalseCalls++
                        } else if (request.bodyXml.contains("<Value>1</Value>")) {
                            tvMuted = true
                        }
                        "<env:Envelope><env:Body><m:SetMuteResponse><m:Value>${if (tvMuted) 1 else 0}</m:Value></m:SetMuteResponse></env:Body></env:Envelope>"
                    }
                    request.soapAction.endsWith("#InjectRCKey") -> {
                        injectCount++
                        // Simuliere SL420-Quirk: 1. Mute setzt tvMuted=true, 2. Demute lässt GetMute fälschlich auf 1 hängen!
                        if (injectCount == 1) tvMuted = true
                        "<env:Envelope><env:Body><m:InjectRCKeyResponse><m:fcid>1</m:fcid></m:InjectRCKeyResponse></env:Body></env:Envelope>"
                    }
                    else ->
                        "<env:Envelope><env:Body><m:OkResponse/></env:Body></env:Envelope>"
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.refreshStatus()
        advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.currentStatus?.isMuted)

        // 1. Muten -> gelb markiert (true)
        viewModel.sendRCKeyTap(de.loewe.remote.data.soap.LoeweRCKeys.MUTE)
        advanceUntilIdle()
        assertEquals(true, viewModel.uiState.value.currentStatus?.isMuted)
        assertEquals(true, viewModel.uiState.value.volumes?.isMuted)

        // 2. Demuten -> obwohl TV GetMute zunächst auf 1 hängen lässt, greift SetMute(0) & räumt gelb sauber weg!
        viewModel.sendRCKeyTap(de.loewe.remote.data.soap.LoeweRCKeys.MUTE)
        advanceUntilIdle()
        assertEquals(1, setMuteFalseCalls)
        assertEquals(false, viewModel.uiState.value.currentStatus?.isMuted)
        assertEquals(false, viewModel.uiState.value.volumes?.isMuted)
        assertEquals(25, viewModel.uiState.value.currentStatus?.volume)
    }

    @Test
    fun loadChannelList_resolvesRawChl0ReferencesViaGetMediaItemAndLoadsEpg() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1798320263",
                deviceUuid = "uuid-1",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetListOfChannelLists") ->
                        "<env:Envelope><env:Body><m:GetListOfChannelListsResponse><ResultItemChannelList uuid=\"favlist0\" view=\"favlist0\" name=\"Favoriten\" mediaType=\"tv\"/></m:GetListOfChannelListsResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetChannelList") ->
                        "<env:Envelope><env:Body><m:GetChannelListResponse><ResultItemFragment totalResults=\"1\"><ResultItemReference mediaItemUuid=\"chl0:00080001fff001\"/></ResultItemFragment></m:GetChannelListResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetMediaItem") -> {
                        assertTrue(request.bodyXml.contains("MediaItemReference"))
                        "<env:Envelope><env:Body><m:GetMediaItemResponse><ResultItemChannel mediaItemUuid=\"chl0:00080001fff001\" caption=\"Das Erste HD\" userChannelNumber=\"1\" locator=\"dvb://1.2.3\" thumbnailUrl=\"/logos/ard.png\" streamingUrl=\"http://192.168.178.121:1543/live/1\"/></m:GetMediaItemResponse></env:Body></env:Envelope>"
                    }
                    request.soapAction.endsWith("#GetEpg") ->
                        "<env:Envelope><env:Body><m:GetEpgResponse><ResultItemFragment totalResults=\"1\"><ResultItemEvent mediaEventUuid=\"ev1\" name=\"Tagesschau\" mediaItemUuid=\"chl0:00080001fff001\" startTime=\"1766776500\" endTime=\"1766777400\"/></ResultItemFragment></m:GetEpgResponse></env:Body></env:Envelope>"
                    else -> error("Unexpected action: ${request.soapAction}")
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
        )
        advanceUntilIdle()

        viewModel.loadChannelList(forceRefresh = true)
        advanceUntilIdle()

        val ch = viewModel.uiState.value.channels.items.single()
        assertEquals("Das Erste HD", ch.caption)
        assertEquals("dvb://1.2.3", ch.locator)
        assertEquals("http://192.168.178.121:905/logos/ard.png", ch.thumbnailUrl)
        assertEquals("http://192.168.178.121:1543/live/1", ch.streamingUrl)

        viewModel.loadEpg(forceRefresh = true)
        advanceUntilIdle()

        val ev = viewModel.uiState.value.epg.items.single()
        assertEquals("Tagesschau", ev.title)
        assertEquals("Das Erste HD", ev.channelName)
        assertEquals("dvb://1.2.3", ev.locator)
    }

    @Test
    fun externalInputsDetection_andChannelEpgPreviewFallback_workCleanly() = runTest(testDispatcher) {
        val hdmi = de.loewe.remote.data.soap.ChannelItem(uuid = "i1", caption = "HDMI 1", locator = "hdmi://1")
        val av = de.loewe.remote.data.soap.ChannelItem(uuid = "i2", caption = "AVS", locator = "av://1")
        val tv = de.loewe.remote.data.soap.ChannelItem(uuid = "c1", caption = "ZDF HD", locator = "dvb://2")
        assertTrue(hdmi.isExternalInput)
        assertEquals("HDMI", hdmi.externalInputBadge)
        assertTrue(av.isExternalInput)
        assertEquals("AV", av.externalInputBadge)
        assertFalse(tv.isExternalInput)

        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1798320263",
                deviceUuid = "uuid-1",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetCurrentPlayback") ->
                        "<env:Envelope><env:Body><m:GetCurrentPlaybackResponse><m:Locator>dvb://2</m:Locator></m:GetCurrentPlaybackResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetEventList") || request.soapAction.endsWith("#GetEpg") ->
                        "<env:Envelope><env:Body><env:Fault><faultstring>NYI</faultstring></env:Fault></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetCurrentEvent") ->
                        "<env:Envelope><env:Body><m:GetCurrentEventResponse><m:Name>heute journal</m:Name><m:ExtendedInfo>Nachrichtenmagazin</m:ExtendedInfo></m:GetCurrentEventResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetNextEvent") ->
                        "<env:Envelope><env:Body><m:GetNextEventResponse><m:Name>Markus Lanz</m:Name></m:GetNextEventResponse></env:Body></env:Envelope>"
                    else -> error("Unexpected action: ${request.soapAction}")
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
        )
        advanceUntilIdle()

        viewModel.toggleHideExternalInputs()
        assertTrue(viewModel.uiState.value.hideExternalInputs)

        viewModel.openChannelEpgInfo(tv)
        advanceUntilIdle()

        val preview = viewModel.uiState.value.channelEpgPreview
        assertNotNull(preview)
        assertFalse(preview!!.isLoading)
        assertEquals(2, preview.events.size)
        assertEquals("heute journal", preview.events[0].title)
        assertTrue(preview.events[0].isCurrent)
        assertEquals("Markus Lanz", preview.events[1].title)
    }

    @Test
    fun zapToChannel_autoRefreshesStaleClientId_andChannelEpgNeverCopiesOtherChannel() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-0-OLD",
                deviceUuid = "uuid-1",
            ),
        )
        var zapCountWithNewCid = 0
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#ZapToMedia") && request.bodyXml.contains("LRemoteClient-0-OLD") ->
                        "<env:Envelope><env:Body><m:ZapToMediaResponse></m:ZapToMediaResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#RequestAccess") ->
                        "<env:Envelope><env:Body><m:RequestAccessResponse><m:fcid>1</m:fcid><m:ClientId>LRemoteClient-0-FRESH</m:ClientId><m:AccessStatus>Accepted</m:AccessStatus></m:RequestAccessResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#ZapToMedia") && request.bodyXml.contains("LRemoteClient-0-FRESH") -> {
                        zapCountWithNewCid += 1
                        "<env:Envelope><env:Body><m:ZapToMediaResponse><m:fcid>2</m:fcid><m:Result>0</m:Result></m:ZapToMediaResponse></env:Body></env:Envelope>"
                    }
                    request.soapAction.endsWith("#GetCurrentPlayback") ->
                        "<env:Envelope><env:Body><m:GetCurrentPlaybackResponse><m:fcid>3</m:fcid><m:Locator>channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb:sl1</m:Locator></m:GetCurrentPlaybackResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetCurrentStatus") ->
                        "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:fcid>4</m:fcid><m:Power>tv</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolume") || request.soapAction.endsWith("#GetVolumes") ->
                        "<env:Envelope><env:Body><m:GetVolumeResponse><m:Value>200000</m:Value></m:GetVolumeResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetMute") ->
                        "<env:Envelope><env:Body><m:GetMuteResponse><m:Value>0</m:Value></m:GetMuteResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetEventList") || request.soapAction.endsWith("#GetEpg") ->
                        "<env:Envelope><env:Body><env:Fault><faultstring>URN not found</faultstring></env:Fault></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetCurrentEvent") ->
                        "<env:Envelope><env:Body><m:GetCurrentEventResponse><m:ItemLocator>channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb</m:ItemLocator><m:LiveEvent><m:Name>James Bond 007</m:Name></m:LiveEvent></m:GetCurrentEventResponse></env:Body></env:Envelope>"
                    else -> "<env:Envelope><env:Body/></env:Envelope>"
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
        )
        advanceUntilIdle()

        val dasErste = de.loewe.remote.data.soap.ChannelItem(
            uuid = "chl0:1",
            caption = "Das Erste HD",
            locator = "channel://1:ch3cefd92d-c52a-461f-ab5d-44a57a0cfdd9:sl1",
            channelNumber = 1,
        )

        // 1. ZapToMedia mit abgelaufener ClientId -> automatischer stiller Refresh + erfolgreicher Retry!
        viewModel.zapToChannel(dasErste)
        advanceUntilIdle()
        assertEquals(1, zapCountWithNewCid)
        assertEquals("LRemoteClient-0-FRESH", viewModel.uiState.value.settings.effectiveClientId)

        // 2. EPG-Abruf für Das Erste HD während TV auf ZDF HD (ch00f1fbf0-...) steht -> darf NICHT ZDF-EPG übernehmen!
        viewModel.openChannelEpgInfo(dasErste)
        advanceUntilIdle()
        val preview = viewModel.uiState.value.channelEpgPreview
        assertNotNull(preview)
        assertEquals(0, preview!!.events.size)
        assertNotNull(preview.infoNote)
    }

    @Test
    fun requestPairing_autoPollsPendingToAccepted_andSl420ProgramTimerAndHdrRecordWork() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "",
                deviceUuid = "uuid-pair-1",
            ),
        )
        var accessCalls = 0
        var hdrRecordSent = false
        var sl420ProgramTimerSent = false
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#RequestAccess") -> {
                        accessCalls += 1
                        val status = if (accessCalls == 1) "Pending" else "Accepted"
                        "<env:Envelope><env:Body><m:RequestAccessResponse><m:fcid>$accessCalls</m:fcid><m:ClientId>LRemoteClient-9-999</m:ClientId><m:AccessStatus>$status</m:AccessStatus></m:RequestAccessResponse></env:Body></env:Envelope>"
                    }
                    request.soapAction.endsWith("#ProgramTimer") &&
                        request.bodyXml.contains("<ltv:Device>PVR</ltv:Device>") &&
                        request.bodyXml.contains("<ltv:RecordingType>default</ltv:RecordingType>") &&
                        request.bodyXml.contains("<ltv:Timer starttime=") -> {
                        sl420ProgramTimerSent = true
                        "<env:Envelope><env:Body><m:ProgramTimerResponse><m:fcid>12</m:fcid><m:ClientId>LRemoteClient-9-999</m:ClientId><m:Result>0</m:Result></m:ProgramTimerResponse></env:Body></env:Envelope>"
                    }
                    request.soapAction.endsWith("#GetTimerList") ->
                        "<env:Envelope><env:Body><m:GetTimerListResponse><m:fcid>13</m:fcid><m:ResultTimerListFragment totalResults=\"1\"><m:ResultTimerList><m:EntryUuid>14</m:EntryUuid><m:EntryTitle>James Bond 007</m:EntryTitle><m:SourceName>ZDF HD</m:SourceName><m:SourceNo>2</m:SourceNo><m:Start>1798425870</m:Start><m:End>1798426170</m:End><m:RecordingType>1</m:RecordingType><m:Attributes>128</m:Attributes></m:ResultTimerList></m:ResultTimerListFragment></m:GetTimerListResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#InjectRCKey") &&
                        request.bodyXml.contains("alphabet=\"l2700-hdr\"") &&
                        request.bodyXml.contains("value=\"55\"") -> {
                        hdrRecordSent = true
                        "<env:Envelope><env:Body><m:InjectRCKeyResponse><m:fcid>14</m:fcid></m:InjectRCKeyResponse></env:Body></env:Envelope>"
                    }
                    else -> "<env:Envelope><env:Body/></env:Envelope>"
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        // 1. Pairing startet mit Pending und geht per Auto-Polling auf Accepted über
        viewModel.requestPairing()
        advanceUntilIdle()
        assertEquals(AccessStatus.ACCEPTED, viewModel.uiState.value.pairingStatus)
        assertTrue(accessCalls >= 2)

        // 2. Aufnahme aus EPG programmiert im verifizierten SL420-Format und lädt GetTimerList neu
        viewModel.programTimerFromEpg(
            de.loewe.remote.data.soap.EpgEventItem(
                uuid = "ev-now",
                title = "James Bond 007",
                channelName = "ZDF HD",
                locator = "channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb",
                isCurrent = true,
            ),
        )
        advanceUntilIdle()
        assertTrue(sl420ProgramTimerSent)
        assertEquals(1, viewModel.uiState.value.timers.items.size)
        val timer = viewModel.uiState.value.timers.items.single()
        assertEquals("James Bond 007", timer.title)
        assertEquals("ZDF HD", timer.channelName)
        assertEquals("2", timer.channelNumber)
        assertTrue(timer.isRecordingNow)

        // 3. Direkte REC-Taste auf der Assist-Seite nutzt das DR+/Recorder-Alphabet l2700-hdr (value=55)
        viewModel.sendHdrKeyTap(de.loewe.remote.data.soap.LoeweHdrKeys.RECORD)
        advanceUntilIdle()
        assertTrue(hdrRecordSent)
    }

    @Test
    fun sl420CreateIteratorEpgDb_andExternalEpgHelpers_workCleanly() {
        val triplet = LoeweSoapClient.parseDvbTriplet("chl0:00-00080001ffff03fb283d")
        assertNotNull(triplet)
        assertEquals(Triple(1, 0x03fb, 0x283d), triplet)

        val xml = """
            <SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
              <SOAP-ENV:Body>
                <m:CreateIteratorResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                  <m:fcid>42</m:fcid>
                  <m:Result>0</m:Result>
                  <m:Rows totalResults="890" returnedResults="1" startIndex="34">
                    <m:Row>
                      <m:V>133185010</m:V>
                      <m:V>Sauerkrautkoma</m:V>
                      <m:V>Spielfilm Deutschland 2018</m:V>
                      <m:V>1798335600</m:V>
                      <m:V>1798341000</m:V>
                    </m:Row>
                  </m:Rows>
                </m:CreateIteratorResponse>
              </SOAP-ENV:Body>
            </SOAP-ENV:Envelope>
        """.trimIndent()
        val parsed = de.loewe.remote.data.soap.LoeweResponseParser().parseEpgIteratorRows(
            rawXml = xml,
            channelName = "Das Erste HD",
            channelUuid = "chl0:00-00080001ffff03fb283d",
            locator = "channel://1:ch3cefd92d",
            nowEpochSec = 1798336000L,
        )
        assertEquals(890, parsed.totalResults)
        val ev = parsed.events.single()
        assertEquals("Sauerkrautkoma", ev.title)
        assertEquals("Spielfilm Deutschland 2018", ev.description)
        assertEquals("TV-EPG", ev.source)
        assertTrue(ev.isCurrent)

        assertNotNull(de.loewe.remote.data.epg.ExternalEpgRepository.parseXmlTvTimestamp("20261227201500 +0100"))
        assertEquals("daserste", de.loewe.remote.data.epg.ExternalEpgRepository.normalizeChannelKey("Das Erste HD"))
        assertEquals("rtlzwei", de.loewe.remote.data.epg.ExternalEpgRepository.normalizeChannelKey("RTLZWEI"))
    }

    @Test
    fun persistedChannelList_hideDiagnostics_andMobileRecordingEmail_workCleanly() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1798320263",
                deviceUuid = "uuid-persist-1",
                lastChannelListView = "favlist-my-favorites",
            ),
        )
        var requestedView: String? = null
        val sentKeys = mutableListOf<String>()
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                if (request.soapAction.endsWith("#GetChannelList")) {
                    Regex("<ltv:ChannelListView>([^<]+)</ltv:ChannelListView>")
                        .find(request.bodyXml)?.let { requestedView = it.groupValues[1] }
                }
                if (request.soapAction.endsWith("#InjectRCKey")) {
                    sentKeys += request.bodyXml
                }
                val body = when {
                    request.soapAction.endsWith("#GetCurrentStatus") ->
                        "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetVolume") || request.soapAction.endsWith("#GetVolumes") ->
                        "<env:Envelope><env:Body><m:GetVolumeResponse><m:Value>200000</m:Value></m:GetVolumeResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetChannelList") ->
                        "<env:Envelope><env:Body><m:GetChannelListResponse><m:ChannelListView>favlist-my-favorites</m:ChannelListView><m:ResultItemFragment totalResults=\"1\"><m:ResultItemChannel uuid=\"c1\" caption=\"ZDF HD\" locator=\"channel://2\"/></m:ResultItemFragment></m:GetChannelListResponse></env:Body></env:Envelope>"
                    else -> "<env:Envelope><env:Body/></env:Envelope>"
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = true,
        )
        advanceUntilIdle()

        // 1. Zuletzt gewählte Sendertabelle wurde direkt beim Start wiederverwendet
        assertEquals("favlist-my-favorites", viewModel.uiState.value.selectedChannelListView)
        assertEquals("favlist-my-favorites", requestedView)

        // 2. Diagnose-Ausblendung und Mobile-Recording-Daten werden dauerhaft im Store gesichert
        viewModel.setHideDiagnosticsUi(true)
        viewModel.saveMobileRecordingConfig("tv@loewe-dialogue.com", "4321")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.hideDiagnosticsUi)
        assertEquals("tv@loewe-dialogue.com", viewModel.uiState.value.settings.mobileRecordingEmail)
        assertEquals("4321", viewModel.uiState.value.settings.mobileRecordingPin)

        // 3. Sofortaufnahme sendet l2700-hdr REC (55) + l2700 OK (38)
        viewModel.triggerInstantRecord()
        advanceUntilIdle()
        assertTrue(sentKeys.any { it.contains("alphabet=\"l2700-hdr\"") && it.contains("value=\"55\"") })
        assertTrue(sentKeys.any { it.contains("alphabet=\"l2700\"") && it.contains("value=\"38\"") })

        // 4. Offizielles Loewe Mobile-Recording E-Mail-Betreff-Format
        val zone = java.time.ZoneId.of("Europe/Berlin")
        val today = java.time.LocalDate.of(2026, 12, 27)
        val sameDayEpoch = java.time.ZonedDateTime.of(2026, 12, 27, 20, 15, 0, 0, zone).toEpochSecond()
        val nextDayEpoch = java.time.ZonedDateTime.of(2026, 12, 28, 20, 15, 0, 0, zone).toEpochSecond()
        assertEquals(
            "4321 20:15 Das Erste HD",
            de.loewe.remote.data.epg.MobileRecordingEmailHelper.buildSubject("4321", "Das Erste HD", sameDayEpoch, zone, today),
        )
        assertEquals(
            "4321 28.12.2026 20:15 ZDF HD",
            de.loewe.remote.data.epg.MobileRecordingEmailHelper.buildSubject("4321", "ZDF HD", nextDayEpoch, zone, today),
        )
    }

    @Test
    fun modelCatalog_recognizesBild755AndNeverMisclassifiesAsBild740() {
        val fromArticle56433 = de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(
            articleNumber = "56433D50",
            serialNumber = "2041",
            explicitModel = null,
            deviceName = null,
        )
        assertEquals("Loewe bild 7.55", fromArticle56433)

        val fromHostName = de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(
            articleNumber = "56435D50",
            serialNumber = "3001",
            explicitModel = null,
            deviceName = "Loewe bild 7.55",
        )
        assertEquals("Loewe bild 7.55", fromHostName)

        // Zufällige Ziffern in rawFields (z. B. UUID) dürfen kein falsches Modell matchen
        val withNoisyRawFields = de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(
            articleNumber = null,
            serialNumber = "1234",
            explicitModel = null,
            deviceName = "Loewe bild 7.55",
            rawFields = mapOf("uuid" to "54433-56430-99999"),
        )
        assertEquals("Loewe bild 7.55", withNoisyRawFields)

        // Auch fehlerhafte Schreibweise "bild 7,40" wird auf "Loewe bild 7.55" korrigiert
        val sanitized = de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(
            explicitModel = "Loewe bild 7,40",
        )
        assertEquals("Loewe bild 7.55", sanitized)
    }

    @Test
    fun tvSwitch_reloadsChannelsEpgDrPlusAndTimersForNewTv() = runTest(testDispatcher) {
        val tv1 = LoeweTvProfile(
            id = "tv1",
            name = "Loewe Reference 85",
            ip = "192.168.178.121",
            clientId = "cid-ref85",
            chassis = "SL420",
        )
        val tv2 = LoeweTvProfile(
            id = "tv2",
            name = "Loewe bild 7.55",
            ip = "192.168.178.122",
            clientId = "cid-bild755",
            chassis = "SL420",
        )
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvProfiles = listOf(tv1, tv2),
                activeTvId = tv1.id,
                tvIp = tv1.ip,
                clientId = tv1.clientId,
                deviceUuid = "uuid-switch-1",
            ),
        )
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val isTv2 = request.host.contains("192.168.178.122")
                val body = when {
                    request.soapAction.endsWith("#GetCurrentStatus") ->
                        if (isTv2) {
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power><m:ServiceName>ARTE HD</m:ServiceName><m:CurrentEvent>Arte Journal</m:CurrentEvent></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                        } else {
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power><m:ServiceName>Das Erste HD</m:ServiceName><m:CurrentEvent>Tagesschau</m:CurrentEvent></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                        }
                    request.soapAction.endsWith("#GetVolume") || request.soapAction.endsWith("#GetVolumes") ->
                        "<env:Envelope><env:Body><m:GetVolumeResponse><m:Value>250000</m:Value></m:GetVolumeResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetListOfChannelLists") ->
                        "<env:Envelope><env:Body><m:GetListOfChannelListsResponse><m:ResultItemChannelList uuid=\"fav0\" view=\"favlist0\" name=\"Favoriten\" mediaType=\"tv\"/></m:GetListOfChannelListsResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#GetChannelList") ->
                        if (isTv2) {
                            "<env:Envelope><env:Body><m:GetChannelListResponse><m:ChannelListView>favlist0</m:ChannelListView><m:TotalResults>1</m:TotalResults><m:ResultItemChannel uuid=\"ch-tv2\" caption=\"ARTE HD\" locator=\"channel://7\"/></m:GetChannelListResponse></env:Body></env:Envelope>"
                        } else {
                            "<env:Envelope><env:Body><m:GetChannelListResponse><m:ChannelListView>favlist0</m:ChannelListView><m:TotalResults>1</m:TotalResults><m:ResultItemChannel uuid=\"ch-tv1\" caption=\"Das Erste HD\" locator=\"channel://1\"/></m:GetChannelListResponse></env:Body></env:Envelope>"
                        }
                    request.soapAction.endsWith("#GetDRPlusArchive") ->
                        if (isTv2) {
                            "<env:Envelope><env:Body><m:GetDRPlusArchiveResponse><m:TotalResults>1</m:TotalResults><m:ResultItemDRPlus uuid=\"dr-tv2\" caption=\"bild7 Aufnahme\" locator=\"drplus://tv2\"/></m:GetDRPlusArchiveResponse></env:Body></env:Envelope>"
                        } else {
                            "<env:Envelope><env:Body><m:GetDRPlusArchiveResponse><m:TotalResults>1</m:TotalResults><m:ResultItemDRPlus uuid=\"dr-tv1\" caption=\"Ref85 Aufnahme\" locator=\"drplus://tv1\"/></m:GetDRPlusArchiveResponse></env:Body></env:Envelope>"
                        }
                    request.soapAction.endsWith("#GetTimerList") ->
                        if (isTv2) {
                            "<env:Envelope><env:Body><m:GetTimerListResponse><m:TotalResults>1</m:TotalResults><m:ResultTimerListFragment><m:ResultTimerList><m:EntryUuid>t-tv2</m:EntryUuid><m:EntryTitle>bild7 Timer</m:EntryTitle></m:ResultTimerList></m:ResultTimerListFragment></m:GetTimerListResponse></env:Body></env:Envelope>"
                        } else {
                            "<env:Envelope><env:Body><m:GetTimerListResponse><m:TotalResults>1</m:TotalResults><m:ResultTimerListFragment><m:ResultTimerList><m:EntryUuid>t-tv1</m:EntryUuid><m:EntryTitle>Ref85 Timer</m:EntryTitle></m:ResultTimerList></m:ResultTimerListFragment></m:GetTimerListResponse></env:Body></env:Envelope>"
                        }
                    else -> "<env:Envelope><env:Body/></env:Envelope>"
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = true,
        )
        advanceUntilIdle()

        assertEquals("Das Erste HD", viewModel.uiState.value.channels.items.firstOrNull()?.caption)
        assertEquals("Tagesschau", viewModel.uiState.value.epg.items.firstOrNull()?.title)
        assertEquals("Ref85 Aufnahme", viewModel.uiState.value.drPlusArchive.items.firstOrNull()?.caption)
        assertEquals("Ref85 Timer", viewModel.uiState.value.timers.items.firstOrNull()?.title)

        // Wechsel zu TV 2 muss Sender, EPG, DR+ und Timer komplett auf TV 2 aktualisieren
        viewModel.selectTvProfile("tv2")
        advanceUntilIdle()

        assertEquals("ARTE HD", viewModel.uiState.value.channels.items.firstOrNull()?.caption)
        assertEquals("Arte Journal", viewModel.uiState.value.epg.items.firstOrNull()?.title)
        assertEquals("bild7 Aufnahme", viewModel.uiState.value.drPlusArchive.items.firstOrNull()?.caption)
        assertEquals("bild7 Timer", viewModel.uiState.value.timers.items.firstOrNull()?.title)
    }

    @Test
    fun selectChannelList_reloadsEpgForSelectedListAndEnforcesEpgCacheLimits() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "cid-1",
                deviceUuid = "uuid-epg-sync",
            ),
        )
        val queriedDbChannelSids = mutableListOf<String>()
        val nowSec = System.currentTimeMillis() / 1000L
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetChannelList") -> {
                        val isListB = request.bodyXml.contains("listB")
                        if (isListB) {
                            // 8 DVB-Sender in Liste B -> bei Limit 5 dürfen max. 5 abgefragt werden
                            val items = (1..8).joinToString("") { idx ->
                                val sidHex = idx.toString(16).padStart(4, '0')
                                "<m:ResultItemChannel uuid=\"chl0:00-00080001ffff03fb$sidHex\" caption=\"ListeB Sender $idx\" locator=\"channel://$idx\"/>"
                            }
                            "<env:Envelope><env:Body><m:GetChannelListResponse><m:ChannelListView>listB</m:ChannelListView><m:TotalResults>8</m:TotalResults>$items</m:GetChannelListResponse></env:Body></env:Envelope>"
                        } else {
                            "<env:Envelope><env:Body><m:GetChannelListResponse><m:ChannelListView>listA</m:ChannelListView><m:TotalResults>1</m:TotalResults><m:ResultItemChannel uuid=\"chl0:00-00080001ffff03fb0099\" caption=\"ListeA Sender\" locator=\"channel://99\"/></m:GetChannelListResponse></env:Body></env:Envelope>"
                        }
                    }
                    request.soapAction.endsWith("#CreateIterator") -> {
                        val sidMatch = Regex("<ltv:Field>2000</ltv:Field><ltv:Condition>1</ltv:Condition><ltv:Value>(\\d+)</ltv:Value>")
                            .find(request.bodyXml)?.groupValues?.get(1).orEmpty()
                        queriedDbChannelSids += sidMatch
                        "<env:Envelope><env:Body><m:CreateIteratorResponse><m:Rows totalResults=\"1\"><m:Row>" +
                            "<m:v>ev-$sidMatch</m:v>" +
                            "<m:v>Sendung SID $sidMatch</m:v>" +
                            "<m:v>Beschreibung</m:v>" +
                            "<m:v>${nowSec - 60}</m:v>" +
                            "<m:v>${nowSec + 1800}</m:v>" +
                            "</m:Row></m:Rows></m:CreateIteratorResponse></env:Body></env:Envelope>"
                    }
                    else -> "<env:Envelope><env:Body/></env:Envelope>"
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        // EPG-Limit auf 5 Sender / 5 MB / 12h konfigurieren
        viewModel.saveEpgCacheLimits(maxChannels = 5, maxMb = 5, hours = 12)
        advanceUntilIdle()
        assertEquals(5, viewModel.uiState.value.settings.epgCacheMaxChannels)
        assertEquals(5, viewModel.uiState.value.settings.epgCacheMaxMb)
        assertEquals(12, viewModel.uiState.value.settings.epgCacheHours)

        // Wechsel auf listB lädt Senderliste B UND aktualisiert sofort das EPG mit Limit 5!
        viewModel.selectChannelList("listB")
        advanceUntilIdle()

        assertEquals("listB", viewModel.uiState.value.selectedChannelListView)
        assertEquals(8, viewModel.uiState.value.channels.items.size)
        assertEquals(5, queriedDbChannelSids.size)
        assertEquals(5, viewModel.uiState.value.epg.items.size)
        assertTrue(viewModel.uiState.value.epg.items.all { it.channelName.startsWith("ListeB Sender") })

        // Cache leeren setzt EPG sauber zurück
        viewModel.clearEpgCache()
        assertTrue(viewModel.uiState.value.epg.items.isEmpty())
    }

    @Test
    fun discoverTvsOnLan_hidesAlreadyKnownOrPairedTvs() = runTest(testDispatcher) {
        val knownRef85 = LoeweTvProfile(
            id = "tv-ref85",
            name = "Loewe Reference 85",
            ip = "192.168.178.121",
            clientId = "cid-ref85",
            macAddress = "00:09:82:1D:0A:E6",
            serialNumber = "1483",
        )
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvProfiles = listOf(knownRef85),
                activeTvId = knownRef85.id,
                tvIp = knownRef85.ip,
                clientId = knownRef85.clientId,
            ),
        )
        val lan = FakeLanGateway(
            discoveredTvs = listOf(
                // Bereits bekannt (gleiche IP/MAC) -> muss ausgeblendet werden
                DiscoveredLoeweTv(
                    ip = "192.168.178.121",
                    chassis = "SL420",
                    modelName = "Loewe Reference 85",
                    macAddress = "00:09:82:1d:0a:e6",
                    serialNumber = "1483",
                ),
                // Neuer TV -> muss angezeigt werden
                DiscoveredLoeweTv(
                    ip = "192.168.178.125",
                    chassis = "SL420",
                    modelName = "Loewe bild 7.55",
                    macAddress = "00:09:82:aa:bb:cc",
                    articleNumber = "56433D50",
                    serialNumber = "2041",
                ),
            ),
        )
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse =
                    HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = lan,
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.discoverTvsOnLan()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.discoveredTvs.size)
        assertEquals("192.168.178.125", viewModel.uiState.value.discoveredTvs.first().ip)
        assertEquals("Loewe bild 7.55", viewModel.uiState.value.discoveredTvs.first().modelName)

        // Nach dem Hinzufügen verschwindet auch der bild 7.55 aus den Suchergebnissen
        viewModel.addDiscoveredTv(viewModel.uiState.value.discoveredTvs.first())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.discoveredTvs.isEmpty())
    }

    @Test
    fun offlineChannelStore_persistsPerTvTablesAndRestoresAwayFromHomeForMobileRecording() = runTest(testDispatcher) {
        val tempDir = kotlin.io.path.createTempDirectory("loewe_offline_ch_test").toFile()
        try {
            val offlineStore = de.loewe.remote.data.persistence.LoeweOfflineChannelStore(
                storageDir = tempDir,
                ioDispatcher = testDispatcher,
                clockMs = { 1_766_836_800_000L },
            )
            val tv1 = LoeweTvProfile(
                id = "tv-ref85",
                name = "Loewe Reference 85",
                ip = "192.168.178.121",
                clientId = "cid-ref85",
                chassis = "SL420",
                mobileRecordingEmail = "ref85@loewe-dialogue.com",
                mobileRecordingPin = "1111",
            )
            val tv2 = LoeweTvProfile(
                id = "tv-bild755",
                name = "Loewe bild 7.55",
                ip = "192.168.178.122",
                clientId = "cid-bild755",
                chassis = "SL420",
                mobileRecordingEmail = "bild7@loewe-dialogue.com",
                mobileRecordingPin = "2222",
            )

            // 1. Im Heimnetz geladene Sendertabellen für beide TVs dauerhaft speichern
            offlineStore.save(
                tvId = tv1.id,
                activeChannelListView = "favlist0",
                channelLists = listOf(
                    de.loewe.remote.data.soap.ChannelListSummary(uuid = "f0", view = "favlist0", name = "Favoriten Ref85"),
                    de.loewe.remote.data.soap.ChannelListSummary(uuid = "s1", view = "satlist1", name = "ASTRA1 Ref85"),
                ),
                viewId = "favlist0",
                channels = listOf(
                    de.loewe.remote.data.soap.ChannelItem(
                        uuid = "chl0:00-00080001ffff03fb283d",
                        caption = "Das Erste HD",
                        channelNumber = 1,
                        locator = "channel://1:ref85",
                    ),
                ),
            )
            offlineStore.save(
                tvId = tv1.id,
                activeChannelListView = "favlist0",
                channelLists = emptyList(),
                viewId = "satlist1",
                channels = listOf(
                    de.loewe.remote.data.soap.ChannelItem(
                        uuid = "chl0:00-00080001ffff03fb2b66",
                        caption = "ZDF HD",
                        channelNumber = 2,
                        locator = "channel://2:ref85",
                    ),
                ),
            )
            offlineStore.save(
                tvId = tv2.id,
                activeChannelListView = "favlist-b7",
                channelLists = listOf(
                    de.loewe.remote.data.soap.ChannelListSummary(uuid = "b7", view = "favlist-b7", name = "Favoriten bild 7.55"),
                ),
                viewId = "favlist-b7",
                channels = listOf(
                    de.loewe.remote.data.soap.ChannelItem(
                        uuid = "chl0:00-00080001ffff03fb283e",
                        caption = "ARTE HD",
                        channelNumber = 7,
                        locator = "channel://7:bild7",
                    ),
                ),
            )

            // Frische Store-Instanz vom selben Verzeichnis simuliert App-Neustart unterwegs (außerhalb des Heimnetzes!)
            val reloadedStore = de.loewe.remote.data.persistence.LoeweOfflineChannelStore(
                storageDir = tempDir,
                ioDispatcher = testDispatcher,
            )
            val prefs = FakePreferencesStore(
                LoeweStoredSettings(
                    tvProfiles = listOf(tv1, tv2),
                    activeTvId = tv1.id,
                    tvIp = tv1.ip,
                    clientId = tv1.clientId,
                    deviceUuid = "uuid-away-1",
                ),
            )
            // Jeder SOAP-Call schlägt mit Timeout fehl (Handy im Mobilfunknetz, TV nicht im LAN erreichbar)
            val awayTransport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    throw LoeweTimeoutException("Network unreachable (away from home)")
                }
            }
            val client = LoeweSoapClient(transport = awayTransport, ioDispatcher = testDispatcher)
            val viewModel = LoeweRemoteViewModel(
                preferencesStore = prefs,
                soapClient = client,
                lanTools = FakeLanGateway(),
                autoPreloadOnStartup = true,
                offlineChannelTablesStore = reloadedStore,
            )
            advanceUntilIdle()

            // TV 1 (Reference 85) Sendertabelle ist sofort offline da + Mobile-Recording-Daten passen zu TV 1
            assertTrue(viewModel.uiState.value.isUsingOfflineChannels)
            assertEquals("Das Erste HD", viewModel.uiState.value.channels.items.firstOrNull()?.caption)
            assertEquals(2, viewModel.uiState.value.channelLists.size)
            assertEquals("ref85@loewe-dialogue.com", viewModel.uiState.value.settings.effectiveMobileRecordingEmail)
            assertEquals("1111", viewModel.uiState.value.settings.effectiveMobileRecordingPin)

            // Unterwegs auf zweite gespeicherte Sendertabelle (ASTRA1 Ref85) wechseln -> bleibt fehlerfrei erhalten!
            viewModel.selectChannelList("satlist1")
            advanceUntilIdle()
            assertEquals("satlist1", viewModel.uiState.value.selectedChannelListView)
            assertEquals("ZDF HD", viewModel.uiState.value.channels.items.firstOrNull()?.caption)
            assertTrue(viewModel.uiState.value.isUsingOfflineChannels)
            assertEquals(null, viewModel.uiState.value.error)

            // Unterwegs auf TV 2 (bild 7.55) wechseln -> lädt sofort dessen gespeicherte Tabelle & Mobile-Recording-Ziel!
            viewModel.selectTvProfile(tv2.id)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isUsingOfflineChannels)
            assertEquals("ARTE HD", viewModel.uiState.value.channels.items.firstOrNull()?.caption)
            assertEquals("bild7@loewe-dialogue.com", viewModel.uiState.value.settings.effectiveMobileRecordingEmail)
            assertEquals("2222", viewModel.uiState.value.settings.effectiveMobileRecordingPin)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun loadChannelList_onHomeLanPersistsTableToOfflineStore() = runTest(testDispatcher) {
        val tempDir = kotlin.io.path.createTempDirectory("loewe_home_persist_test").toFile()
        try {
            val offlineStore = de.loewe.remote.data.persistence.LoeweOfflineChannelStore(
                storageDir = tempDir,
                ioDispatcher = testDispatcher,
            )
            val tv1 = LoeweTvProfile(
                id = "tv-ref85",
                name = "Loewe Reference 85",
                ip = "192.168.178.121",
                clientId = "cid-ref85",
                chassis = "SL420",
            )
            val prefs = FakePreferencesStore(
                LoeweStoredSettings(
                    tvProfiles = listOf(tv1),
                    activeTvId = tv1.id,
                    tvIp = tv1.ip,
                    clientId = tv1.clientId,
                    deviceUuid = "uuid-home-1",
                ),
            )
            val homeTransport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val body = when {
                        request.soapAction.endsWith("#GetListOfChannelLists") ->
                            "<env:Envelope><env:Body><m:GetListOfChannelListsResponse><m:ResultItemChannelList uuid=\"f0\" view=\"favlist0\" name=\"Favoriten\" mediaType=\"tv\"/></m:GetListOfChannelListsResponse></env:Body></env:Envelope>"
                        request.soapAction.endsWith("#GetChannelList") ->
                            "<env:Envelope><env:Body><m:GetChannelListResponse><m:ChannelListView>favlist0</m:ChannelListView><m:TotalResults>1</m:TotalResults><m:ResultItemChannel uuid=\"chl0:00-00080001ffff03fb283d\" caption=\"Das Erste HD\" locator=\"channel://1\"/></m:GetChannelListResponse></env:Body></env:Envelope>"
                        else -> "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), body)
                }
            }
            val client = LoeweSoapClient(transport = homeTransport, ioDispatcher = testDispatcher)
            val viewModel = LoeweRemoteViewModel(
                preferencesStore = prefs,
                soapClient = client,
                lanTools = FakeLanGateway(),
                autoPreloadOnStartup = false,
                offlineChannelTablesStore = offlineStore,
            )
            advanceUntilIdle()

            viewModel.loadChannelList(channelListView = "favlist0", startIndex = 0, forceRefresh = true)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isUsingOfflineChannels)
            val persisted = offlineStore.load(tv1.id)
            assertNotNull(persisted)
            assertEquals("favlist0", persisted?.activeChannelListView)
            assertEquals("Das Erste HD", persisted?.channelsForView("favlist0")?.firstOrNull()?.caption)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun epg48hFullForecast_250ChannelLimit_sources_scale_language_and_tabOrder() = runTest(testDispatcher) {
        // 1. Tab-Reihenfolge: DLNA nach DR+, TV zwischen DLNA und SETUP
        assertEquals(
            listOf(
                de.loewe.remote.ui.components.LoeweMenuTab.REMOTE,
                de.loewe.remote.ui.components.LoeweMenuTab.CHANNELS,
                de.loewe.remote.ui.components.LoeweMenuTab.DR_PLUS,
                de.loewe.remote.ui.components.LoeweMenuTab.DLNA,
                de.loewe.remote.ui.components.LoeweMenuTab.TVS,
                de.loewe.remote.ui.components.LoeweMenuTab.SETTINGS,
            ),
            de.loewe.remote.ui.components.LoeweMenuTab.entries,
        )

        // 2. Mehrsprachigkeit (DE Default, EN, JA)
        assertEquals("TV", de.loewe.remote.ui.i18n.loeweStringsFor(de.loewe.remote.ui.i18n.LoeweAppLanguage.DE).tabTv)
        assertEquals("CHANNELS", de.loewe.remote.ui.i18n.loeweStringsFor(de.loewe.remote.ui.i18n.LoeweAppLanguage.EN).tabChannels)
        assertEquals("テレビ", de.loewe.remote.ui.i18n.loeweStringsFor(de.loewe.remote.ui.i18n.LoeweAppLanguage.JA).tabTv)

        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "cid-1",
                deviceUuid = "uuid-48h",
            ),
        )
        val nowSec = System.currentTimeMillis() / 1000L
        var capturedMaxItems = 0
        val transport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                val body = when {
                    request.soapAction.endsWith("#GetChannelList") ->
                        "<env:Envelope><env:Body><m:GetChannelListResponse><m:ChannelListView>fav0</m:ChannelListView><m:TotalResults>1</m:TotalResults><m:ResultItemChannel uuid=\"chl0:00-00080001ffff03fb283d\" caption=\"Das Erste HD\" locator=\"channel://1\"/></m:GetChannelListResponse></env:Body></env:Envelope>"
                    request.soapAction.endsWith("#CreateIterator") -> {
                        capturedMaxItems = Regex("maxItems=\"(\\d+)\"").find(request.bodyXml)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        // 24 einstündige Sendungen über 48h (alle 2 Stunden eine Sendung)
                        val rows = (0 until 24).joinToString("") { i ->
                            val s = nowSec + i * 7_200L
                            val e = s + 7_200L
                            "<m:Row><m:v>ev-$i</m:v><m:v>Sendung $i</m:v><m:v>Info $i</m:v><m:v>$s</m:v><m:v>$e</m:v></m:Row>"
                        }
                        "<env:Envelope><env:Body><m:CreateIteratorResponse><m:Rows totalResults=\"24\">$rows</m:Rows></m:CreateIteratorResponse></env:Body></env:Envelope>"
                    }
                    else -> "<env:Envelope><env:Body/></env:Envelope>"
                }
                return HttpTransportResponse(200, "OK", emptyMap(), body)
            }
        }
        val client = LoeweSoapClient(transport = transport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        // 3. 250 Sender, 48h Vorausblick, EPG-Quelle, Skalierung & Sprache speichern
        viewModel.saveEpgCacheLimits(maxChannels = 250, maxMb = 50, hours = 48)
        viewModel.saveEpgSource(de.loewe.remote.data.epg.LoeweEpgSource.TV_ONLY)
        viewModel.saveUiScaleFactor(1.20f)
        viewModel.saveAppLanguage(de.loewe.remote.ui.i18n.LoeweAppLanguage.JA)
        advanceUntilIdle()

        assertEquals(250, viewModel.uiState.value.settings.epgCacheMaxChannels)
        assertEquals(48, viewModel.uiState.value.settings.epgCacheHours)
        assertEquals(de.loewe.remote.data.epg.LoeweEpgSource.TV_ONLY, viewModel.uiState.value.settings.epgSource)
        assertEquals(1.20f, viewModel.uiState.value.settings.uiScaleFactor, 0.001f)
        assertEquals(de.loewe.remote.ui.i18n.LoeweAppLanguage.JA, viewModel.uiState.value.settings.appLanguage)

        // 4. Voller 48h-EPG-Abruf liefert alle 24 Sendungen (nicht mehr auf 3 Sendungen abgeschnitten!)
        viewModel.selectChannelList("fav0")
        advanceUntilIdle()

        assertTrue("maxItems sollte für 48h >= 80 sein (war $capturedMaxItems)", capturedMaxItems >= 80)
        assertEquals(24, viewModel.uiState.value.epg.items.size)
    }

    @Test
    fun mb180Capabilities_dlnaDiscoveryBrowsingCastingAndSoapTestWork() = runTest(testDispatcher) {
        // 1. MB180 Chassis-Matrix erkannt & DLNA aktiv
        val mbCaps = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("MB180")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.MB180, mbCaps.family)
        assertTrue(mbCaps.supportsDlna)
        assertFalse(mbCaps.supportsLegacySoapApi)

        val mb180Renderer = de.loewe.remote.data.network.DlnaDevice(
            udn = "uuid:mb180-dmr",
            ip = "192.168.178.130",
            friendlyName = "Loewe Connect ID MB180",
            manufacturer = "Loewe",
            modelName = "MB180",
            chassisHint = "MB180",
            avTransportControlUrl = "http://192.168.178.130:49152/avtransport",
            renderingControlUrl = "http://192.168.178.130:49152/rendering",
            hasSoapPort905 = false,
        )
        val ref85Server = de.loewe.remote.data.network.DlnaDevice(
            udn = "uuid:ref85-dms",
            ip = "192.168.178.121",
            friendlyName = "Loewe Reference 85",
            manufacturer = "Loewe",
            modelName = "SL420",
            chassisHint = "SL420",
            contentDirectoryControlUrl = "http://192.168.178.121:1543/cds",
            hasSoapPort905 = true,
        )

        var lastCastUri: String? = null
        var lastVolumeSet: Int? = null
        val fakeDlna = object : de.loewe.remote.data.network.DlnaGateway {
            override suspend fun discoverDlnaDevices(knownIps: List<String>) = listOf(ref85Server, mb180Renderer)
            override suspend fun browseDirectory(
                server: de.loewe.remote.data.network.DlnaDevice,
                objectId: String,
                startIndex: Int,
                requestedCount: Int,
            ) = when (objectId) {
                "0" -> listOf(
                    de.loewe.remote.data.network.DlnaBrowseEntry(
                        objectId = "dr-folder",
                        title = "DR+ Archiv",
                        isContainer = true,
                    ),
                )
                else -> listOf(
                    de.loewe.remote.data.network.DlnaBrowseEntry(
                        objectId = "item-1",
                        parentId = "dr-folder",
                        title = "Tatort HD",
                        isContainer = false,
                        streamUrl = "http://192.168.178.121:1543/drplus/tatort.ts",
                        mimeType = "video/mpeg",
                    ),
                )
            }

            override suspend fun castMediaToRenderer(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mediaUrl: String,
                title: String,
                mimeType: String,
            ): Result<Unit> {
                lastCastUri = mediaUrl
                return Result.success(Unit)
            }

            override suspend fun sendRendererCommand(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                command: de.loewe.remote.data.network.DlnaTransportCommand,
            ): Result<Unit> = Result.success(Unit)

            override suspend fun setRendererVolume(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                volume0to100: Int,
            ): Result<Unit> {
                lastVolumeSet = volume0to100
                return Result.success(Unit)
            }

            override suspend fun setRendererMute(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mute: Boolean,
            ): Result<Unit> = Result.success(Unit)

            override suspend fun getRendererState(renderer: de.loewe.remote.data.network.DlnaDevice) =
                de.loewe.remote.data.network.DlnaTransportState(transportState = "PLAYING", volume = lastVolumeSet ?: 30)
        }

        // SOAP-Test gegen MB180 (simuliert: Port 905 nicht erreichbar -> saubere Meldung ohne Absturz)
        val noSoapTransport = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                throw LoeweTimeoutException("Connection refused on port 905")
            }
        }
        val prefs = FakePreferencesStore()
        val client = LoeweSoapClient(transport = noSoapTransport, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            dlnaClient = fakeDlna,
        )
        advanceUntilIdle()

        // 2. DLNA-Discovery findet Server + MB180 Renderer & öffnet Root-Ordner
        viewModel.discoverDlnaDevices()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.dlnaDevices.size)
        assertEquals(ref85Server.udn, viewModel.uiState.value.selectedDlnaServer?.udn)
        assertEquals(mb180Renderer.udn, viewModel.uiState.value.selectedDlnaRenderer?.udn)
        assertEquals("DR+ Archiv", viewModel.uiState.value.dlnaEntries.firstOrNull()?.title)

        // 3. Ordner öffnen & Aufnahme per DLNA auf MB180 casten + Lautstärke per RenderingControl setzen
        viewModel.openDlnaContainer(viewModel.uiState.value.dlnaEntries.first())
        advanceUntilIdle()
        val movie = viewModel.uiState.value.dlnaEntries.first()
        viewModel.castDlnaEntryToRenderer(movie)
        viewModel.setDlnaRendererVolume(42)
        advanceUntilIdle()
        assertEquals("http://192.168.178.121:1543/drplus/tatort.ts", lastCastUri)
        assertEquals(42, lastVolumeSet)

        // 4. MB180 als TV-Profil speichern + SOAP-Kompatibilität testen
        viewModel.addDlnaDeviceAsTvProfile(mb180Renderer)
        viewModel.testDeviceSoapCompatibility(mb180Renderer.ip, mb180Renderer.friendlyName)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.tvProfiles.any { it.ip == "192.168.178.130" && it.chassis == "MB180" })
        assertTrue(viewModel.uiState.value.dlnaStatusMessage.orEmpty().contains("DLNA/UPnP"))
    }

    @Test
    fun wakeOnLan_pollsEvery10SecondsAndUpdatesTvReachabilityToOnline() = runTest(testDispatcher) {
        val mb180 = LoeweTvProfile(
            id = "tv-mb180",
            name = "Loewe MB180",
            ip = "192.168.178.95",
            chassis = "MB180",
            macAddress = "00:09:82:E0:73:77",
        )
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvProfiles = listOf(mb180),
                activeTvId = mb180.id,
                tvIp = mb180.ip,
                lastChassis = mb180.chassis,
                lastMacAddress = mb180.macAddress,
            ),
        )
        var dlnaPollCount = 0
        val fakeDlna = object : de.loewe.remote.data.network.DlnaGateway {
            override suspend fun discoverDlnaDevices(knownIps: List<String>): List<de.loewe.remote.data.network.DlnaDevice> {
                dlnaPollCount++
                // 1. Poll noch offline, beim 2. Poll (nach 20s) erwacht das MB180 im DLNA!
                return if (dlnaPollCount >= 2) {
                    listOf(
                        de.loewe.remote.data.network.DlnaDevice(
                            udn = "uuid:mb180",
                            ip = "192.168.178.95",
                            friendlyName = "Loewe MB180",
                            manufacturer = "Loewe",
                            chassisHint = "MB180",
                            avTransportControlUrl = "http://192.168.178.95:49152/avt",
                        ),
                    )
                } else {
                    emptyList()
                }
            }

            override suspend fun browseDirectory(
                server: de.loewe.remote.data.network.DlnaDevice,
                objectId: String,
                startIndex: Int,
                requestedCount: Int,
            ) = emptyList<de.loewe.remote.data.network.DlnaBrowseEntry>()

            override suspend fun castMediaToRenderer(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mediaUrl: String,
                title: String,
                mimeType: String,
            ) = Result.success(Unit)

            override suspend fun sendRendererCommand(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                command: de.loewe.remote.data.network.DlnaTransportCommand,
            ) = Result.success(Unit)

            override suspend fun setRendererVolume(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                volume0to100: Int,
            ) = Result.success(Unit)

            override suspend fun setRendererMute(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mute: Boolean,
            ) = Result.success(Unit)

            override suspend fun getRendererState(renderer: de.loewe.remote.data.network.DlnaDevice) = null
        }

        val noSoap = object : LoeweHttpTransport {
            override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                throw LoeweTimeoutException("Standby")
            }
        }
        val client = LoeweSoapClient(transport = noSoap, ioDispatcher = testDispatcher)
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            dlnaClient = fakeDlna,
            wolPollIntervalMs = 10_000L,
        )
        advanceUntilIdle()

        viewModel.sendWakeOnLan(mb180.id)
        testDispatcher.scheduler.advanceTimeBy(1_000L)
        testDispatcher.scheduler.runCurrent()

        // Direkt nach WOL -> Status WAKING
        assertEquals(TvReachabilityState.WAKING, viewModel.uiState.value.reachabilityFor(mb180.id)?.state)

        // Nach 10 Sekunden (1. Poll) -> noch nicht wach -> weiter WAKING
        testDispatcher.scheduler.advanceTimeBy(10_000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(TvReachabilityState.WAKING, viewModel.uiState.value.reachabilityFor(mb180.id)?.state)
        assertEquals(1, dlnaPollCount)

        // Nach weiteren 10 Sekunden (2. Poll) -> MB180 antwortet per DLNA -> ONLINE!
        testDispatcher.scheduler.advanceTimeBy(10_000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(TvReachabilityState.ONLINE, viewModel.uiState.value.reachabilityFor(mb180.id)?.state)
        assertEquals("DLNA ONLINE", viewModel.uiState.value.reachabilityFor(mb180.id)?.label)
        assertEquals(2, dlnaPollCount)
    }

    @Test
    fun localDlnaMediaServer_castsLocalFileToDmrAndAnnouncesForMb180Dmp() = runTest(testDispatcher) {
        val ref85Dmr = de.loewe.remote.data.network.DlnaDevice(
            udn = "uuid:ref85-dmr",
            ip = "192.168.178.121",
            friendlyName = "Loewe Reference 85",
            manufacturer = "Loewe",
            avTransportControlUrl = "http://192.168.178.121:1545/avt",
        )
        val mb180Dmp = de.loewe.remote.data.network.DlnaDevice(
            udn = "uuid:mb180-dmp",
            ip = "192.168.178.95",
            friendlyName = "Loewe MB180",
            manufacturer = "Loewe",
            chassisHint = "MB180",
            isDmpClientOnly = true,
        )
        var castUrl: String? = null
        var announcedCount = 0
        val sampleItem = de.loewe.remote.data.network.LocalSharedMediaItem(
            id = "loc1",
            contentUri = "content://media/video/1",
            title = "Urlaubsvideo.mp4",
            mimeType = "video/mp4",
            sizeBytes = 12_000_000L,
            httpUrl = "http://192.168.178.50:48123/media/loc1.mp4",
        )
        val fakeLocalServer = object : de.loewe.remote.data.network.LocalDlnaServerGateway {
            override val isRunning: Boolean = true
            override val serverBaseUrl: String = "http://192.168.178.50:48123"
            override val serverDisplayName: String = "LoeweRemote Handy"
            override val sharedItems: List<de.loewe.remote.data.network.LocalSharedMediaItem> = listOf(sampleItem)
            override fun startIfNeeded(): String = serverBaseUrl
            override fun addLocalUris(uris: List<android.net.Uri>) = sharedItems
            override fun removeItem(itemId: String) = emptyList<de.loewe.remote.data.network.LocalSharedMediaItem>()
            override fun clearItems() = emptyList<de.loewe.remote.data.network.LocalSharedMediaItem>()
            override fun announceSsdpNow() { announcedCount++ }
            override fun stop() {}
        }
        val fakeDlna = object : de.loewe.remote.data.network.DlnaGateway {
            override suspend fun discoverDlnaDevices(knownIps: List<String>) = listOf(ref85Dmr, mb180Dmp)
            override suspend fun browseDirectory(
                server: de.loewe.remote.data.network.DlnaDevice,
                objectId: String,
                startIndex: Int,
                requestedCount: Int,
            ) = emptyList<de.loewe.remote.data.network.DlnaBrowseEntry>()
            override suspend fun castMediaToRenderer(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mediaUrl: String,
                title: String,
                mimeType: String,
            ): Result<Unit> {
                castUrl = mediaUrl
                return Result.success(Unit)
            }
            override suspend fun sendRendererCommand(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                command: de.loewe.remote.data.network.DlnaTransportCommand,
            ) = Result.success(Unit)
            override suspend fun setRendererVolume(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                volume0to100: Int,
            ) = Result.success(Unit)
            override suspend fun setRendererMute(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mute: Boolean,
            ) = Result.success(Unit)
            override suspend fun getRendererState(renderer: de.loewe.remote.data.network.DlnaDevice) = null
        }

        val prefs = FakePreferencesStore()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest) =
                    HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            dlnaClient = fakeDlna,
            localDlnaServer = fakeLocalServer,
        )
        advanceUntilIdle()

        viewModel.discoverDlnaDevices()
        advanceUntilIdle()

        // 1. Auf DMR (Reference 85) -> direkter HTTP-Push per AVTransport
        viewModel.selectDlnaRenderer(ref85Dmr)
        viewModel.castLocalMediaToRenderer(sampleItem)
        advanceUntilIdle()
        assertEquals(sampleItem.httpUrl, castUrl)

        // 2. Auf DMP (MB180) -> kündigt Handy-DLNA-Server per SSDP an & gibt MediaHome-Hinweis
        viewModel.selectDlnaRenderer(mb180Dmp)
        viewModel.castLocalMediaToRenderer(sampleItem)
        advanceUntilIdle()
        assertTrue(announcedCount >= 1)
        assertTrue(viewModel.uiState.value.dlnaStatusMessage.orEmpty().contains("MediaHome"))
    }

    @Test
    fun refreshCurrentDlnaFolder_rediscoversNewServers_andRefreshesCurrentFolder() = runTest {
        val loeweServer = de.loewe.remote.data.network.DlnaDevice(
            udn = "uuid:loewe-dms",
            ip = "192.168.178.121",
            friendlyName = "Reference 85",
            manufacturer = "Loewe",
            contentDirectoryControlUrl = "http://192.168.178.121:1543/ctl",
        )
        val newNasServer = de.loewe.remote.data.network.DlnaDevice(
            udn = "uuid:nas-schwarzesloch",
            ip = "192.168.178.50",
            friendlyName = "SchwarzesLoch",
            contentDirectoryControlUrl = "http://192.168.178.50:8200/ctl",
        )

        var discoverCount = 0
        val browsedObjectIds = mutableListOf<String>()
        val fakeDlna = object : de.loewe.remote.data.network.DlnaGateway {
            override suspend fun discoverDlnaDevices(knownIps: List<String>): List<de.loewe.remote.data.network.DlnaDevice> {
                discoverCount++
                return if (discoverCount == 1) listOf(loeweServer) else listOf(loeweServer, newNasServer)
            }

            override suspend fun browseDirectory(
                server: de.loewe.remote.data.network.DlnaDevice,
                objectId: String,
                startIndex: Int,
                requestedCount: Int,
            ): List<de.loewe.remote.data.network.DlnaBrowseEntry> {
                browsedObjectIds.add(objectId)
                return listOf(
                    de.loewe.remote.data.network.DlnaBrowseEntry(
                        objectId = "folder-1",
                        title = "Filme",
                        isContainer = true,
                    ),
                )
            }

            override suspend fun castMediaToRenderer(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mediaUrl: String,
                title: String,
                mimeType: String,
            ) = Result.success(Unit)

            override suspend fun sendRendererCommand(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                command: de.loewe.remote.data.network.DlnaTransportCommand,
            ) = Result.success(Unit)

            override suspend fun setRendererVolume(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                volume0to100: Int,
            ) = Result.success(Unit)

            override suspend fun setRendererMute(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mute: Boolean,
            ) = Result.success(Unit)

            override suspend fun getRendererState(renderer: de.loewe.remote.data.network.DlnaDevice) = null
        }

        val prefs = FakePreferencesStore()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest) =
                    HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            dlnaClient = fakeDlna,
        )
        advanceUntilIdle()

        viewModel.discoverDlnaDevices()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.dlnaDevices.size)

        viewModel.openDlnaContainer(
            de.loewe.remote.data.network.DlnaBrowseEntry(
                objectId = "folder-1",
                title = "Filme",
                isContainer = true,
            ),
        )
        advanceUntilIdle()

        // Aktualisieren im Server-Bereich sucht auch neue Quellen (SchwarzesLoch) & behält den Ordner bei
        viewModel.refreshCurrentDlnaFolder()
        advanceUntilIdle()

        assertEquals(2, discoverCount)
        assertEquals(2, viewModel.uiState.value.dlnaDevices.size)
        assertTrue(viewModel.uiState.value.dlnaDevices.any { it.friendlyName == "SchwarzesLoch" })
        assertEquals("folder-1", browsedObjectIds.last())
    }

    @Test
    fun openDrPlusDetail_enrichesMetadataFromGetMediaItem() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val xml = if (request.soapAction.endsWith("#GetMediaItem")) {
                        """
                            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                              <env:Body>
                                <m:GetMediaItemResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                                  <m:fcid>1</m:fcid>
                                  <m:ResultItem>
                                    <m:MediaItem><m:Caption>Tatort</m:Caption></m:MediaItem>
                                    <m:MediaInformation>
                                      <m:ShortInfo>Kriminalfilm Deutschland 2026</m:ShortInfo>
                                      <m:Description>Ausführliche EPG-Beschreibung der DR+-Aufnahme.</m:Description>
                                    </m:MediaInformation>
                                  </m:ResultItem>
                                </m:GetMediaItemResponse>
                              </env:Body>
                            </env:Envelope>
                        """.trimIndent()
                    } else {
                        "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        val rec = DRPlusItem(
            uuid = "drp-uuid-1",
            caption = "Tatort",
            channelName = "Das Erste HD",
            locator = "drplus://rec1",
            durationSeconds = 5400L,
        )
        viewModel.openDrPlusDetail(rec)
        advanceUntilIdle()

        val detail = viewModel.uiState.value.drPlusDetail
        assertNotNull(detail)
        assertEquals("Ausführliche EPG-Beschreibung der DR+-Aufnahme.", detail?.resolvedDescription)
        assertEquals("Kriminalfilm Deutschland 2026", detail?.resolvedShortInfo)

        viewModel.dismissDrPlusDetail()
        assertEquals(null, viewModel.uiState.value.drPlusDetail)
    }

    @Test
    fun saveDlnaDmsName_andClearAllLocalSharedMedia_updateServerAndState() = runTest {
        var currentDisplayName = "LoeweRemote-Galaxy S26 Ultra"
        val items = mutableListOf(
            de.loewe.remote.data.network.LocalSharedMediaItem(
                id = "m1",
                contentUri = "content://img/1",
                title = "Urlaub.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 1024L,
                httpUrl = "http://192.168.178.42:8080/media/m1",
            ),
        )
        val fakeServer = object : de.loewe.remote.data.network.LocalDlnaServerGateway {
            override val isRunning: Boolean = true
            override val serverBaseUrl: String = "http://192.168.178.42:8080"
            override val serverDisplayName: String
                get() = currentDisplayName
            override val sharedItems: List<de.loewe.remote.data.network.LocalSharedMediaItem>
                get() = items.toList()
            override fun startIfNeeded(): String = serverBaseUrl
            override fun addLocalUris(uris: List<android.net.Uri>) = sharedItems
            override fun removeItem(itemId: String): List<de.loewe.remote.data.network.LocalSharedMediaItem> {
                items.removeAll { it.id == itemId }
                return sharedItems
            }
            override fun clearItems(): List<de.loewe.remote.data.network.LocalSharedMediaItem> {
                items.clear()
                return emptyList()
            }
            override fun updateServerDisplayName(name: String): String {
                currentDisplayName = name.trim().ifBlank { "LoeweRemote-Galaxy S26 Ultra" }
                return currentDisplayName
            }
            override fun announceSsdpNow() {}
            override fun stop() {}
        }

        val prefs = FakePreferencesStore()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest) =
                    HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            localDlnaServer = fakeServer,
        )
        advanceUntilIdle()

        // Default ist LoeweRemote-<Endgerätename>
        assertEquals("LoeweRemote-Galaxy S26 Ultra", viewModel.uiState.value.localMediaServerName)

        // Benutzerdefinierter DMS-Name
        viewModel.saveDlnaDmsName("Mein Wohnzimmer Handy")
        advanceUntilIdle()
        assertEquals("Mein Wohnzimmer Handy", viewModel.uiState.value.localMediaServerName)
        assertEquals("Mein Wohnzimmer Handy", currentDisplayName)

        // Zurück auf Default
        viewModel.saveDlnaDmsName("")
        advanceUntilIdle()
        assertEquals("LoeweRemote-Galaxy S26 Ultra", viewModel.uiState.value.localMediaServerName)

        // DMS-Freigabeliste komplett leeren
        viewModel.clearAllLocalSharedMedia()
        advanceUntilIdle()
        assertTrue(items.isEmpty())
        assertTrue(viewModel.uiState.value.localSharedMedia.isEmpty())
    }

    @Test
    fun drPlusPlaybackStatus_parsesHdrStateModeAndExtendedEventInfo() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val xml = when {
                        request.soapAction.endsWith("#GetCurrentStatus") -> """
                            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                              <env:Body>
                                <m:GetCurrentStatusResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                                  <m:fcid>1</m:fcid>
                                  <m:Power>tv</m:Power>
                                  <m:HdrPlayerState>playback</m:HdrPlayerState>
                                  <m:HdrSpeed>play</m:HdrSpeed>
                                </m:GetCurrentStatusResponse>
                              </env:Body>
                            </env:Envelope>
                        """.trimIndent()
                        request.soapAction.endsWith("#GetCurrentPlayback") -> """
                            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                              <env:Body>
                                <m:GetCurrentPlaybackResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                                  <m:fcid>2</m:fcid>
                                  <m:Mode>drplus</m:Mode>
                                  <m:Locator>drplus://UUID_HDR_rec_1</m:Locator>
                                </m:GetCurrentPlaybackResponse>
                              </env:Body>
                            </env:Envelope>
                        """.trimIndent()
                        request.soapAction.endsWith("#GetCurrentEvent") -> """
                            <env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/">
                              <env:Body>
                                <m:GetCurrentEventResponse xmlns:m="urn:loewe.de:RemoteTV:Tablet">
                                  <m:LiveEvent>
                                    <m:Name>Tschernobyl - Die Katastrophe</m:Name>
                                    <m:ExtendedInfo>Dokumentation über das Reaktorunglück.</m:ExtendedInfo>
                                    <m:Availability>
                                      <m:ScheduledTime startTime="1682446500" duration="2700"/>
                                    </m:Availability>
                                  </m:LiveEvent>
                                </m:GetCurrentEventResponse>
                              </env:Body>
                            </env:Envelope>
                        """.trimIndent()
                        request.soapAction.endsWith("#GetVolume") || request.soapAction.endsWith("#GetVolumes") ->
                            "<env:Envelope><env:Body><m:GetVolumeResponse><m:Value>280000</m:Value></m:GetVolumeResponse></env:Body></env:Envelope>"
                        else -> "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val fakeDlna = object : de.loewe.remote.data.network.DlnaGateway {
            override suspend fun discoverDlnaDevices(knownIps: List<String>) = emptyList<de.loewe.remote.data.network.DlnaDevice>()
            override suspend fun browseDirectory(server: de.loewe.remote.data.network.DlnaDevice, objectId: String, startIndex: Int, requestedCount: Int) = emptyList<de.loewe.remote.data.network.DlnaBrowseEntry>()
            override suspend fun castMediaToRenderer(renderer: de.loewe.remote.data.network.DlnaDevice, mediaUrl: String, title: String, mimeType: String) = Result.success(Unit)
            override suspend fun sendRendererCommand(renderer: de.loewe.remote.data.network.DlnaDevice, command: de.loewe.remote.data.network.DlnaTransportCommand) = Result.success(Unit)
            override suspend fun setRendererVolume(renderer: de.loewe.remote.data.network.DlnaDevice, volume0to100: Int) = Result.success(Unit)
            override suspend fun setRendererMute(renderer: de.loewe.remote.data.network.DlnaDevice, mute: Boolean) = Result.success(Unit)
            override suspend fun getRendererState(renderer: de.loewe.remote.data.network.DlnaDevice) = null
            override suspend fun fetchTvDrPlusPosition(host: String) = de.loewe.remote.data.network.TvDrPlusPositionInfo(
                positionSeconds = 1202L,
                trackUri = "http://192.168.178.121:1543/lt0/0/\$0\$UUID_HDR_rec_1",
            )
        }
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            dlnaClient = fakeDlna,
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.refreshStatus()
        advanceUntilIdle()

        val st = viewModel.uiState.value.currentStatus
        assertNotNull(st)
        assertTrue(st!!.isDrPlusPlaybackActive)
        assertEquals("▶ PLAY", st.drPlusSpeedLabel)
        assertEquals("Tschernobyl - Die Katastrophe", st.currentEventTitle)
        assertEquals("Dokumentation über das Reaktorunglück.", st.currentEventExtendedInfo)
        assertEquals(2700L, st.currentEventDurationSeconds)
        assertEquals(1202L, st.drPlusPositionSeconds)
    }

    @Test
    fun epgTimeWindow_omitsDateForTodayAndIncludesDateFromTomorrowOnward() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        val today = java.time.LocalDate.of(2026, 12, 28)

        val todayStart = java.time.ZonedDateTime.of(2026, 12, 28, 20, 15, 0, 0, zone).toEpochSecond()
        val todayEnd = java.time.ZonedDateTime.of(2026, 12, 28, 21, 45, 0, 0, zone).toEpochSecond()
        val todayLabel = de.loewe.remote.ui.components.formatEpgTimeWindow(
            event = de.loewe.remote.data.soap.EpgEventItem(
                title = "Heute Abend",
                startTimeEpochSeconds = todayStart,
                endTimeEpochSeconds = todayEnd,
            ),
            today = today,
            zone = zone,
            locale = java.util.Locale.GERMAN,
        )
        assertEquals("20:15 – 21:45", todayLabel)

        val tomorrowStart = java.time.ZonedDateTime.of(2026, 12, 29, 20, 15, 0, 0, zone).toEpochSecond()
        val tomorrowEnd = java.time.ZonedDateTime.of(2026, 12, 29, 21, 45, 0, 0, zone).toEpochSecond()
        val tomorrowLabel = de.loewe.remote.ui.components.formatEpgTimeWindow(
            event = de.loewe.remote.data.soap.EpgEventItem(
                title = "Morgen Abend",
                startTimeEpochSeconds = tomorrowStart,
                endTimeEpochSeconds = tomorrowEnd,
            ),
            today = today,
            zone = zone,
            locale = java.util.Locale.GERMAN,
        )
        assertTrue("Expected date 29.12. in '$tomorrowLabel'", tomorrowLabel.contains("29.12."))
        assertTrue("Expected time window in '$tomorrowLabel'", tomorrowLabel.contains("20:15 – 21:45"))

        val compactBlockTomorrow = de.loewe.remote.ui.components.formatEpgTimelineBlockStart(
            startEpochSec = tomorrowStart,
            today = today,
            zone = zone,
            compact = true,
        )
        assertEquals("29.12. 20:15", compactBlockTomorrow)
    }

    @Test
    fun wol_powerOnAfterWakeTrue_sendsPowerOnKey_whereasFalseStaysInStandby() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        macAddress = "00:09:82:1d:0a:e6",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        val sentRcPayloads = mutableListOf<String>()
        var powerOnCountToWake = 2 // 1. Versuch bleibt Standby -> 2. Versuch schaltet TV wirklich ein
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        sentRcPayloads += request.bodyXml
                    }
                    val xml = when {
                        request.soapAction.endsWith("#GetCurrentStatus") -> {
                            val isOn = sentRcPayloads.size >= powerOnCountToWake
                            if (isOn) {
                                "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power><m:ServiceName>Das Erste HD</m:ServiceName></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                            } else {
                                "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>idle</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                            }
                        }
                        request.soapAction.endsWith("#GetVolume") || request.soapAction.endsWith("#GetVolumes") ->
                            "<env:Envelope><env:Body><m:GetVolumeResponse><m:Value>200000</m:Value></m:GetVolumeResponse></env:Body></env:Envelope>"
                        else -> "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            wolPollIntervalMs = 10L,
            wolPowerOnDelayMs = 10L,
        )
        advanceUntilIdle()

        // Fall 1: Nein -> Bereitschaftsmodus, KEIN Einschaltbefehl (POWER_ON = 22)
        viewModel.sendWakeOnLan(profileId = "tv-1", powerOnAfterWake = false)
        advanceUntilIdle()
        assertTrue(sentRcPayloads.isEmpty())
        assertEquals(TvReachabilityState.STANDBY, viewModel.uiState.value.tvReachabilityById["tv-1"]?.state)

        // Fall 2: Ja -> nach Erreichbarkeit + Wartezeit wird POWER_ON (22) gesendet und per Status-Check
        // bei Bedarf erneut versucht, bis der TV tatsächlich eingeschaltet ist
        viewModel.sendWakeOnLan(profileId = "tv-1", powerOnAfterWake = true)
        advanceUntilIdle()
        assertEquals(2, sentRcPayloads.size)
        assertTrue(
            "Expected InjectRCKey with value=\"22\" (POWER_ON), got: $sentRcPayloads",
            sentRcPayloads.all { it.contains("value=\"${de.loewe.remote.data.soap.LoeweRCKeys.POWER_ON}\"") },
        )
        assertEquals(TvReachabilityState.ONLINE, viewModel.uiState.value.tvReachabilityById["tv-1"]?.state)
        assertTrue(viewModel.uiState.value.infoBanner.orEmpty().contains("erfolgreich eingeschaltet"))

        // Fall 3: TV bleibt trotz 3 Einschaltversuchen im Standby -> ehrliche Standby-Meldung
        sentRcPayloads.clear()
        powerOnCountToWake = 99
        viewModel.sendWakeOnLan(profileId = "tv-1", powerOnAfterWake = true)
        advanceUntilIdle()
        assertEquals(3, sentRcPayloads.size)
        assertEquals(TvReachabilityState.STANDBY, viewModel.uiState.value.tvReachabilityById["tv-1"]?.state)
        assertTrue(viewModel.uiState.value.infoBanner.orEmpty().contains("Standby"))
    }

    @Test
    fun wol_powerOnAfterWakeTrue_whenOldClientIdExpiredAndDlnaResponds_refreshesSessionAndPowersOn() = runTest {
        val expiredCid = "LRemoteClient-1-EXPIRED"
        val freshCid = "LRemoteClient-1-FRESH"
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = expiredCid,
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = expiredCid,
                        macAddress = "00:09:82:1d:0a:e6",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        var requestAccessCount = 0
        var tvPoweredOn = false
        val sentRcPayloads = mutableListOf<String>()

        // Simuliert echtes SL420-Verhalten nach WOL aus Deep-Standby:
        // - DLNA/UPnP und GetDeviceData antworten bereits im Netzwerk-Standby (Power=idle)
        // - Alte ClientId liefert leeres <GetCurrentStatusResponse/> & <InjectRCKeyResponse/>
        // - RequestAccess erneuert Session still (Pending -> Accepted mit freshCid)
        // - Erst InjectRCKey(value="22") mit freshCid schaltet den TV wirklich ein
        val fakeDlna = object : de.loewe.remote.data.network.DlnaGateway {
            override suspend fun discoverDlnaDevices(knownIps: List<String>) = listOf(
                de.loewe.remote.data.network.DlnaDevice(
                    udn = "uuid:ref85-dms",
                    ip = "192.168.178.121",
                    friendlyName = "Loewe Reference 85",
                    manufacturer = "Loewe",
                    contentDirectoryControlUrl = "http://192.168.178.121:1543/cds",
                ),
            )
            override suspend fun browseDirectory(
                server: de.loewe.remote.data.network.DlnaDevice,
                objectId: String,
                startIndex: Int,
                requestedCount: Int,
            ) = emptyList<de.loewe.remote.data.network.DlnaBrowseEntry>()
            override suspend fun castMediaToRenderer(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mediaUrl: String,
                title: String,
                mimeType: String,
            ) = Result.success(Unit)
            override suspend fun sendRendererCommand(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                command: de.loewe.remote.data.network.DlnaTransportCommand,
            ) = Result.success(Unit)
            override suspend fun setRendererVolume(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                volume0to100: Int,
            ) = Result.success(Unit)
            override suspend fun setRendererMute(
                renderer: de.loewe.remote.data.network.DlnaDevice,
                mute: Boolean,
            ) = Result.success(Unit)
            override suspend fun getRendererState(renderer: de.loewe.remote.data.network.DlnaDevice) = null
        }

        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val hasFreshCid = request.bodyXml.contains("<ClientId>$freshCid</ClientId>")
                    val xml = when {
                        request.soapAction.endsWith("#RequestAccess") -> {
                            requestAccessCount += 1
                            val status = if (requestAccessCount == 1) "Pending" else "Accepted"
                            "<env:Envelope><env:Body><m:RequestAccessResponse><m:ClientId>$freshCid</m:ClientId><m:AccessStatus>$status</m:AccessStatus></m:RequestAccessResponse></env:Body></env:Envelope>"
                        }
                        request.soapAction.endsWith("#GetCurrentStatus") -> {
                            if (!hasFreshCid) {
                                // Abgelaufene ClientId -> leeres Response-Element (exakt wie SL420!)
                                "<env:Envelope><env:Body><m:GetCurrentStatusResponse>  </m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                            } else if (tvPoweredOn) {
                                "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:fcid>10</m:fcid><m:Power>tv</m:Power><m:ServiceName>Das Erste HD</m:ServiceName></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                            } else {
                                "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:fcid>10</m:fcid><m:Power>idle</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                            }
                        }
                        request.soapAction.endsWith("#GetDeviceData") -> {
                            "<env:Envelope><env:Body><m:GetDeviceDataResponse><m:Chassis>SL420</m:Chassis><m:MAC-Address>00:09:82:1d:0a:e6</m:MAC-Address></m:GetDeviceDataResponse></env:Body></env:Envelope>"
                        }
                        request.soapAction.endsWith("#InjectRCKey") -> {
                            sentRcPayloads += request.bodyXml
                            if (!hasFreshCid) {
                                "<env:Envelope><env:Body><m:InjectRCKeyResponse>  </m:InjectRCKeyResponse></env:Body></env:Envelope>"
                            } else {
                                if (request.bodyXml.contains("value=\"${de.loewe.remote.data.soap.LoeweRCKeys.POWER_ON}\"")) {
                                    tvPoweredOn = true
                                }
                                "<env:Envelope><env:Body><m:InjectRCKeyResponse><m:fcid>11</m:fcid><m:ClientId>$freshCid</m:ClientId></m:InjectRCKeyResponse></env:Body></env:Envelope>"
                            }
                        }
                        else -> "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            dlnaClient = fakeDlna,
            autoPreloadOnStartup = false,
            wolPollIntervalMs = 10L,
            wolPowerOnDelayMs = 10L,
        )
        advanceUntilIdle()

        viewModel.sendWakeOnLan(profileId = "tv-1", powerOnAfterWake = true)
        advanceUntilIdle()

        assertTrue("Expected silent RequestAccess session refresh", requestAccessCount >= 2)
        assertTrue(
            "Expected POWER_ON (22) sent with fresh ClientId, got: $sentRcPayloads",
            sentRcPayloads.any {
                it.contains("<ClientId>$freshCid</ClientId>") &&
                    it.contains("value=\"${de.loewe.remote.data.soap.LoeweRCKeys.POWER_ON}\"")
            },
        )
        assertTrue("TV should be powered on", tvPoweredOn)
        assertEquals(freshCid, viewModel.uiState.value.settings.effectiveClientId)
        assertEquals(TvReachabilityState.ONLINE, viewModel.uiState.value.tvReachabilityById["tv-1"]?.state)
        assertEquals("Das Erste HD", viewModel.uiState.value.tvReachabilityById["tv-1"]?.label)
    }

    @Test
    fun wol_powerOnAfterWakeTrue_whenPowerOn22StaysIdleTwice_fallsBackToPower12OnThirdAttempt() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        macAddress = "00:09:82:1d:0a:e6",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        var tvPoweredOn = false
        val sentKeyCodes = mutableListOf<Int>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val xml = when {
                        request.soapAction.endsWith("#InjectRCKey") -> {
                            val code = Regex("""value="(\d+)"""").find(request.bodyXml)?.groupValues?.get(1)?.toIntOrNull()
                            if (code != null) sentKeyCodes += code
                            if (code == de.loewe.remote.data.soap.LoeweRCKeys.POWER) {
                                tvPoweredOn = true
                            }
                            "<env:Envelope><env:Body><m:InjectRCKeyResponse><m:fcid>1</m:fcid><m:ClientId>LRemoteClient-1-1</m:ClientId></m:InjectRCKeyResponse></env:Body></env:Envelope>"
                        }
                        request.soapAction.endsWith("#GetCurrentStatus") -> {
                            val power = if (tvPoweredOn) "tv" else "idle"
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:fcid>2</m:fcid><m:Power>$power</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                        }
                        else -> "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            wolPollIntervalMs = 10L,
            wolPowerOnDelayMs = 10L,
        )
        advanceUntilIdle()

        viewModel.sendWakeOnLan(profileId = "tv-1", powerOnAfterWake = true)
        advanceUntilIdle()

        assertEquals(
            listOf(
                de.loewe.remote.data.soap.LoeweRCKeys.POWER_ON,
                de.loewe.remote.data.soap.LoeweRCKeys.POWER_ON,
                de.loewe.remote.data.soap.LoeweRCKeys.POWER,
            ),
            sentKeyCodes,
        )
        assertEquals(TvReachabilityState.ONLINE, viewModel.uiState.value.tvReachabilityById["tv-1"]?.state)
    }

    @Test
    fun deleteTimerById_sendsEntryUuidAndHandlesFirmwareSoapFaultGracefully() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        val seenRequests = mutableListOf<Pair<String, String>>()
        var rejectWithFault = false
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    seenRequests += request.soapAction to request.bodyXml
                    if (request.soapAction.endsWith("#DeleteTimer") || request.soapAction.endsWith("#RemoveTimer")) {
                        if (rejectWithFault) {
                            return HttpTransportResponse(
                                500,
                                "Internal Server Error",
                                emptyMap(),
                                "<SOAP-ENV:Envelope xmlns:SOAP-ENV=\"http://schemas.xmlsoap.org/soap/envelope/\"><SOAP-ENV:Body><SOAP-ENV:Fault><faultcode>Server</faultcode><faultstring>Action not found</faultstring></SOAP-ENV:Fault></SOAP-ENV:Body></SOAP-ENV:Envelope>",
                            )
                        }
                        return HttpTransportResponse(
                            200,
                            "OK",
                            emptyMap(),
                            "<env:Envelope><env:Body><m:DeleteTimerResponse><m:Result>0</m:Result></m:DeleteTimerResponse></env:Body></env:Envelope>",
                        )
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body><m:GetTimerListResponse/></env:Body></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        // Erfolgreiches IP-Löschen per EntryUuid
        viewModel.deleteTimerById("42")
        advanceUntilIdle()
        assertTrue(seenRequests.any { (a, b) -> a.endsWith("#DeleteTimer") && b.contains("<ltv:EntryUuid>42</ltv:EntryUuid>") })
        assertTrue(viewModel.uiState.value.infoBanner.orEmpty().contains("ID 42"))

        // SL420 SOAP-Fault wird sauber abgefangen mit Hinweis auf TV-Timerliste
        rejectWithFault = true
        viewModel.deleteTimerById("99")
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.infoBanner.orEmpty().contains("TV-Timerliste"))
    }

    @Test
    fun chassisCapabilitiesAndModelCatalog_coverSl5xxSl4xxSl3xxSl2xxSl1xxAndMb180() {
        val sl520 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("SL520")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.SL5XX, sl520.family)
        assertTrue(sl520.supportsLegacySoapApi)
        assertTrue(sl520.supportsEpgDbIterator)
        assertTrue(sl520.hasInternalDrPlusHdd)
        assertTrue(sl520.supportsDrPlusStreaming)

        val sl510 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("SL510")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.SL5XX, sl510.family)
        assertTrue(sl510.supportsLegacySoapApi)
        assertTrue(sl510.supportsEpgDbIterator)
        assertFalse(sl510.hasInternalDrPlusHdd)

        val sl412 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("SL412")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.SL4XX, sl412.family)
        assertTrue(sl412.supportsLegacySoapApi)
        assertFalse(sl412.hasInternalDrPlusHdd)

        val sl302 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("SL302")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.SL3XX, sl302.family)
        assertTrue(sl302.supportsLegacySoapApi)
        assertFalse(sl302.supportsDrPlusArchive)

        val sl220 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("SL220")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.SL2XX, sl220.family)
        assertTrue(sl220.supportsLegacySoapApi)
        assertFalse(sl220.supportsEpgDbIterator)
        assertFalse(sl220.supportsLiveTvStreaming)

        val sl155 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("SL155")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.SL1XX, sl155.family)
        assertTrue(sl155.supportsLegacySoapApi)
        assertFalse(sl155.supportsEpgDbIterator)

        val sl150 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("SL150")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.SL1XX, sl150.family)
        assertFalse(sl150.supportsLegacySoapApi)
        assertTrue(sl150.supportsDlna)

        val mb180 = de.loewe.remote.data.soap.LoeweChassisCapabilities.forChassis("MB180")
        assertEquals(de.loewe.remote.data.soap.LoeweChassisFamily.MB180, mb180.family)
        assertFalse(mb180.supportsLegacySoapApi)
        assertTrue(mb180.supportsDlna)

        // SL5xx Artikelnummer-Auflösung & Teach-In-Vorlagen
        assertEquals(
            "Loewe bild v.55 dr+",
            de.loewe.remote.data.soap.LoeweModelCatalog.resolveModelName(articleNumber = "59461W80"),
        )
        assertTrue(de.loewe.remote.data.soap.LoeweModelCatalog.presetsForFamily(de.loewe.remote.data.soap.LoeweChassisFamily.SL5XX).isNotEmpty())
        assertTrue(de.loewe.remote.data.soap.LoeweModelCatalog.presetsForFamily(de.loewe.remote.data.soap.LoeweChassisFamily.SL2XX).isNotEmpty())
        assertTrue(de.loewe.remote.data.soap.LoeweModelCatalog.presetsForFamily(de.loewe.remote.data.soap.LoeweChassisFamily.SL1XX).isNotEmpty())
    }

    @Test
    fun externalEpgRepository_normalizesTvSpielfilmArtworkToHttps() {
        assertEquals(
            "https://img.tvspielfilm.de/15/0c/15/6399f48f8189653945150c15.jpeg",
            de.loewe.remote.data.epg.ExternalEpgRepository.normalizeArtworkUrl(
                "http://img.tvspielfilm.de/15/0c/15/6399f48f8189653945150c15.jpeg",
            ),
        )
        assertEquals(
            "https://cdn.example.com/pic.jpg",
            de.loewe.remote.data.epg.ExternalEpgRepository.normalizeArtworkUrl("//cdn.example.com/pic.jpg"),
        )
    }

    @Test
    fun drPlusPositionParser_andTimestampFormatting_workAccurately() {
        assertEquals(1202L, de.loewe.remote.data.network.LoeweDlnaClient.parseUpnpTimeToSeconds("00:20:02"))
        assertEquals(5415L, de.loewe.remote.data.network.LoeweDlnaClient.parseUpnpTimeToSeconds("01:30:15.5"))
        assertEquals(null, de.loewe.remote.data.network.LoeweDlnaClient.parseUpnpTimeToSeconds("NOT_IMPLEMENTED"))

        assertEquals("20:02", de.loewe.remote.ui.components.formatDrPlaybackTimestamp(1202L))
        assertEquals("1:30:15", de.loewe.remote.ui.components.formatDrPlaybackTimestamp(5415L))
    }

    @Test
    fun customDeviceImageStore_validatesMagicBytesAndResolvesModelOverrides() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
        val webpHeader = "RIFF1234WEBP".toByteArray()
        val gifHeader = "GIF89a123456".toByteArray()

        assertTrue(de.loewe.remote.data.persistence.LoeweCustomLogoStore.isSupportedImageMagicBytes(pngHeader))
        assertTrue(de.loewe.remote.data.persistence.LoeweCustomLogoStore.isSupportedImageMagicBytes(jpgHeader))
        assertTrue(de.loewe.remote.data.persistence.LoeweCustomLogoStore.isSupportedImageMagicBytes(webpHeader))
        assertFalse(de.loewe.remote.data.persistence.LoeweCustomLogoStore.isSupportedImageMagicBytes(gifHeader))

        val key = de.loewe.remote.data.persistence.LoeweCustomDeviceImageStore.normalizeModelKey("Loewe Reference 85 (SL420)")
        assertEquals("reference_85", key)

        val overrides = mapOf(
            key to de.loewe.remote.data.persistence.CustomDeviceImageEntry(
                modelKey = key,
                displayName = "Loewe Reference 85",
                source = "https://example.com/ref85.png",
                isLocalFile = false,
            ),
        )
        assertNotNull(
            de.loewe.remote.data.persistence.LoeweCustomDeviceImageStore.resolveOverride(
                overrides,
                "Reference 85",
            ),
        )
    }

    @Test
    fun modelVisualFamily_resolvesDistinctIconicArtworksForAllLoeweSeries() {
        val resolve = de.loewe.remote.ui.components.LoeweModelVisualFamily::resolve
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.REFERENCE, resolve("Loewe Reference 85", "SL420"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.BILD_9, resolve("Loewe bild 9.65", "SL420"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.BILD_7_V_S, resolve("Loewe bild v.55 dr+", "SL520"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.BILD_7_V_S, resolve("Loewe bild 7.55", "SL420"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.BILD_5, resolve("Loewe bild 5.65 OLED", "SL520"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.BILD_3_4, resolve("Loewe bild 3.55 OLED", "SL510"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.BILD_1_2, resolve("Loewe bild 2.49", "SL510"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.CONNECT, resolve("Loewe Connect 55 UHD", "SL320"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.ART_UHD, resolve("Loewe Art 48 UHD", "SL310"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.ART_UHD, resolve("Loewe Art 55 UHD", "SL410"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.ART_ONE, resolve("Loewe One 55", "SL302"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.INDIVIDUAL, resolve("Loewe Individual Slim Frame 46", "SL220"))
        assertEquals(de.loewe.remote.ui.components.LoeweModelVisualFamily.MB180_CLASSIC, resolve("Loewe Xelos 32", "MB180"))
    }

    @Test
    fun openTvTimerListForDeletion_sendsLongPressOnDrPlusKey91() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        val capturedPayloads = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        capturedPayloads += request.bodyXml
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        assertEquals(91, de.loewe.remote.data.soap.LoeweRCKeys.DR_PLUS)
        assertEquals(119, de.loewe.remote.data.soap.LoeweRCKeys.HDMI1)

        viewModel.openTvTimerListForDeletion(timerIndex = 0)
        advanceUntilIdle()

        assertEquals(1, capturedPayloads.size)
        val xml = capturedPayloads.first()
        assertTrue(xml.contains("value=\"91\" mode=\"press\""))
        assertTrue(xml.contains("value=\"91\" mode=\"repeat\""))
        assertTrue(xml.contains("value=\"91\" mode=\"delayed\""))
        assertTrue(xml.contains("value=\"91\" mode=\"release\""))
    }

    @Test
    fun deleteTimersViaTvOsd_batchDeletesInSingleMenuSessionAndClosesWithBack() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        macAddress = "00:09:82:1d:0a:e6",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        val actions = mutableListOf<Pair<String, String>>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    actions += request.soapAction to request.bodyXml
                    val body = when {
                        request.soapAction.endsWith("#GetCurrentStatus") ->
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                        else -> "<env:Envelope><env:Body><m:GetTimerListResponse/></env:Body></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), body)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            wolPollIntervalMs = 10L,
            wolPowerOnDelayMs = 10L,
        )
        advanceUntilIdle()

        // Mehrere Timer [1, 3] in EINER Sitzung löschen:
        // DR+ lang (91) -> 1x DOWN -> STOP (54) -> OK (38) -> (Zeile 3 rutscht auf 2, Cursor ist auf 1 -> 1x DOWN) -> STOP (54) -> OK (38) -> BACK (63)
        viewModel.deleteTimersViaTvOsd(timerIndices = listOf(3, 1), timerLabels = listOf("Sendung B", "Sendung A"))
        advanceUntilIdle()

        val rcBodies = actions.filter { it.first.endsWith("#InjectRCKey") }.map { it.second }
        assertEquals(8, rcBodies.size)
        assertTrue(rcBodies[0].contains("value=\"91\" mode=\"delayed\""))
        assertTrue(rcBodies[1].contains("value=\"33\" mode=\"press\""))
        assertTrue(rcBodies[2].contains("alphabet=\"l2700-hdr\" value=\"54\" mode=\"press\""))
        assertTrue(rcBodies[3].contains("value=\"38\" mode=\"press\""))
        assertTrue(rcBodies[4].contains("value=\"33\" mode=\"press\""))
        assertTrue(rcBodies[5].contains("alphabet=\"l2700-hdr\" value=\"54\" mode=\"press\""))
        assertTrue(rcBodies[6].contains("value=\"38\" mode=\"press\""))
        assertTrue(rcBodies[7].contains("value=\"63\" mode=\"press\"")) // BACK!
        // TV war bereits an -> KEIN POWER_OFF (25)!
        assertFalse(rcBodies.any { it.contains("value=\"25\"") })
        assertTrue(actions.any { it.first.endsWith("#GetTimerList") })
    }

    @Test
    fun deleteTimersViaTvOsd_whenTvOff_wakesWithWolPowersOnDeletesClosesWithBackAndPowersOff() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1-1",
                        macAddress = "00:09:82:1d:0a:e6",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        var wolSent = false
        var tvPoweredOn = false
        val rcBodies = mutableListOf<String>()
        val lan = object : LoeweLanGateway by FakeLanGateway() {
            override suspend fun sendWakeOnLan(macAddress: String): Result<Unit> {
                wolSent = true
                return Result.success(Unit)
            }
        }
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (!wolSent) {
                        throw LoeweTimeoutException("TV offline before WOL")
                    }
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        rcBodies += request.bodyXml
                        if (request.bodyXml.contains("value=\"22\"")) {
                            tvPoweredOn = true
                        }
                        return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                    }
                    if (request.soapAction.endsWith("#GetCurrentStatus")) {
                        val power = if (tvPoweredOn) "tv" else "idle"
                        return HttpTransportResponse(
                            200,
                            "OK",
                            emptyMap(),
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>$power</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>",
                        )
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body><m:GetTimerListResponse/></env:Body></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = lan,
            autoPreloadOnStartup = false,
            wolPollIntervalMs = 10L,
            wolPowerOnDelayMs = 10L,
        )
        advanceUntilIdle()

        viewModel.deleteTimersViaTvOsd(timerIndices = listOf(0), timerLabels = listOf("Nachtfilm"))
        advanceUntilIdle()

        assertTrue("Expected WOL packet to be sent", wolSent)
        // Sequenz: POWER_ON (22) -> DR+ lang (91) -> HDR STOP (54) -> OK (38) -> BACK (63) -> POWER_OFF (25)
        assertEquals(6, rcBodies.size)
        assertTrue(rcBodies[0].contains("value=\"22\" mode=\"press\""))
        assertTrue(rcBodies[1].contains("value=\"91\" mode=\"delayed\""))
        assertTrue(rcBodies[2].contains("alphabet=\"l2700-hdr\" value=\"54\" mode=\"press\""))
        assertTrue(rcBodies[3].contains("value=\"38\" mode=\"press\""))
        assertTrue(rcBodies[4].contains("value=\"63\" mode=\"press\""))
        assertTrue(rcBodies[5].contains("value=\"25\" mode=\"press\""))
        assertEquals(TvReachabilityState.STANDBY, viewModel.uiState.value.tvReachabilityById["tv-1"]?.state)
    }

    @Test
    fun menuKey_shortTapAndLongPress_sendDistinctSoapSequences() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-menu",
                deviceUuid = "uuid-menu",
            ),
        )
        val rcBodies = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        rcBodies += request.bodyXml
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.sendRCKeyTap(de.loewe.remote.data.soap.LoeweRCKeys.MENU)
        advanceUntilIdle()
        viewModel.sendRCKeyLongPress(de.loewe.remote.data.soap.LoeweRCKeys.MENU)
        advanceUntilIdle()

        assertEquals(2, rcBodies.size)
        // Kurz: Seitenmenü (nur press + release, KEIN delayed)
        assertTrue(rcBodies[0].contains("value=\"11\" mode=\"press\""))
        assertTrue(rcBodies[0].contains("value=\"11\" mode=\"release\""))
        assertFalse(rcBodies[0].contains("mode=\"delayed\""))
        // Lang (>1s): Hauptmenü (press -> repeat -> delayed -> release)
        assertTrue(rcBodies[1].contains("value=\"11\" mode=\"press\""))
        assertTrue(rcBodies[1].contains("value=\"11\" mode=\"repeat\""))
        assertTrue(rcBodies[1].contains("value=\"11\" mode=\"delayed\""))
        assertTrue(rcBodies[1].contains("value=\"11\" mode=\"release\""))
    }

    @Test
    fun refreshStatus_detectsActiveDrPlusRecordingFromSl420TimerAttributesBit0x80() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-rec",
                deviceUuid = "uuid-rec",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-rec",
                        name = "Loewe Reference 85",
                        ip = "192.168.178.121",
                        chassis = "SL420",
                        clientId = "LRemoteClient-rec",
                    ),
                ),
                activeTvId = "tv-rec",
            ),
        )
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val xml = when {
                        request.soapAction.endsWith("#GetCurrentStatus") ->
                            // Typische echte SL420-Antwort ohne DRPlusRecording-Feld
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power><m:HdrPlayerState>idle</m:HdrPlayerState><m:HdrSpeed>0</m:HdrSpeed></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                        request.soapAction.endsWith("#GetTimerList") ->
                            "<env:Envelope><env:Body><m:GetTimerListResponse><m:ResultTimerListFragment><m:ResultTimerList><m:EntryUuid>rec-1</m:EntryUuid><m:EntryTitle>Tagesschau</m:EntryTitle><m:SourceName>Das Erste HD</m:SourceName><m:Start>1798400000</m:Start><m:End>1798401800</m:End><m:Attributes>128</m:Attributes></m:ResultTimerList></m:ResultTimerListFragment></m:GetTimerListResponse></env:Body></env:Envelope>"
                        else ->
                            "<env:Envelope><env:Body/></env:Body></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.refreshStatus()
        advanceUntilIdle()

        val st = viewModel.uiState.value
        assertTrue(st.isDrPlusRecordingActive)
        assertEquals(1, st.activeRecordingTimers.size)
        assertEquals("Tagesschau", st.activeRecordingTimers.first().title)
        assertEquals(true, st.currentStatus?.drPlusRecordingActive)
        assertEquals("● AUFNAHME", st.tvReachabilityById["tv-rec"]?.label)
    }

    @Test
    fun handleHardwareVolumeKey_sendsTvVolumeUpAndDownRcKeys() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-vol",
                deviceUuid = "uuid-vol",
            ),
        )
        val rcBodies = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        rcBodies += request.bodyXml
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.handleHardwareVolumeKey(isUp = true)
        advanceUntilIdle()
        Thread.sleep(130L)
        viewModel.handleHardwareVolumeKey(isUp = false)
        advanceUntilIdle()

        assertEquals(2, rcBodies.size)
        assertTrue(rcBodies[0].contains("value=\"${de.loewe.remote.data.soap.LoeweRCKeys.VOLUME_UP}\""))
        assertTrue(rcBodies[1].contains("value=\"${de.loewe.remote.data.soap.LoeweRCKeys.VOLUME_DOWN}\""))
    }

    @Test
    fun stopActiveRecordingViaTvOsd_stopsRecordingClosesWithBackAndRefreshesArchiveAndTimers() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-stoprec",
                deviceUuid = "uuid-stoprec",
            ),
        )
        val rcBodies = mutableListOf<String>()
        val actions = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    actions += request.soapAction
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        rcBodies += request.bodyXml
                        return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                    }
                    if (request.soapAction.endsWith("#GetCurrentStatus")) {
                        return HttpTransportResponse(
                            200,
                            "OK",
                            emptyMap(),
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>",
                        )
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Body></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.stopActiveRecordingViaTvOsd(timerIndex = 1, timerTitle = "Tatort")
        advanceUntilIdle()

        // Saubere Direkt-Sequenz: HDR STOP (54) -> OK (38) (ohne Umweg über Timerliste)
        assertEquals(2, rcBodies.size)
        assertTrue(rcBodies[0].contains("alphabet=\"l2700-hdr\" value=\"54\" mode=\"press\""))
        assertTrue(rcBodies[1].contains("value=\"38\" mode=\"press\""))
        assertTrue(actions.any { it.endsWith("#GetTimerList") })
        assertTrue(actions.any { it.endsWith("#GetDRPlusArchive") })
        assertTrue(viewModel.uiState.value.infoBanner.orEmpty().contains("beendet"))
    }

    @Test
    fun deleteHighlightedDrPlusOnTv_andCloseAndRefresh_sendStopOkThenBackAndReloadArchive() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-deldr",
                deviceUuid = "uuid-deldr",
            ),
        )
        val rcBodies = mutableListOf<String>()
        val actions = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    actions += request.soapAction
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        rcBodies += request.bodyXml
                        return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Body></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.deleteHighlightedDrPlusOnTv()
        advanceUntilIdle()
        viewModel.closeDrPlusArchiveOnTvAndRefresh()
        advanceUntilIdle()

        // Sequenz: HDR STOP (54) -> OK (38) -> BACK (63) + GetDRPlusArchive Refresh
        assertEquals(3, rcBodies.size)
        assertTrue(rcBodies[0].contains("alphabet=\"l2700-hdr\" value=\"54\" mode=\"press\""))
        assertTrue(rcBodies[1].contains("value=\"38\" mode=\"press\""))
        assertTrue(rcBodies[2].contains("value=\"63\" mode=\"press\""))
        assertTrue(actions.any { it.endsWith("#GetDRPlusArchive") })
    }

    @Test
    fun saveTvProfile_newSoapTv_triggersAutoPairingImmediately() = runTest {
        val prefs = FakePreferencesStore(LoeweStoredSettings())
        val actions = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    actions += request.soapAction
                    val xml = when {
                        request.soapAction.endsWith("#GetDeviceData") ->
                            "<env:Envelope><env:Body><m:GetDeviceDataResponse><m:Chassis>SL420</m:Chassis><m:MAC-Address>00:09:82:1d:0a:e6</m:MAC-Address></m:GetDeviceDataResponse></env:Body></env:Envelope>"
                        request.soapAction.endsWith("#RequestAccess") ->
                            "<env:Envelope><env:Body><m:RequestAccessResponse><m:ClientId>LRemoteClient-auto-1</m:ClientId><m:AccessStatus>Accepted</m:AccessStatus></m:RequestAccessResponse></env:Body></env:Envelope>"
                        else ->
                            "<env:Envelope><env:Body/></env:Body></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.addOrUpdateTvProfile(
            name = "Loewe bild 7.55",
            ip = "192.168.178.125",
            chassis = "SL420",
        )
        advanceUntilIdle()

        assertTrue("Expected RequestAccess to be triggered automatically", actions.any { it.endsWith("#RequestAccess") })
        assertEquals(AccessStatus.ACCEPTED, viewModel.uiState.value.pairingStatus)
        assertEquals("LRemoteClient-auto-1", viewModel.uiState.value.settings.effectiveClientId)
    }

    @Test
    fun stopActiveRecordingViaTvOsd_retriesOkOnceIfRecordingStillActiveAfterFirstOk() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-retryok",
                deviceUuid = "uuid-retryok",
            ),
        )
        val rcBodies = mutableListOf<String>()
        var okCount = 0
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (request.soapAction.endsWith("#InjectRCKey")) {
                        rcBodies += request.bodyXml
                        if (request.bodyXml.contains("value=\"38\"")) okCount++
                        return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                    }
                    if (request.soapAction.endsWith("#GetCurrentStatus")) {
                        return HttpTransportResponse(
                            200,
                            "OK",
                            emptyMap(),
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:Power>tv</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>",
                        )
                    }
                    if (request.soapAction.endsWith("#GetTimerList")) {
                        // Nach dem ersten OK noch aktiv (Attributes=128), erst nach dem zweiten OK beendet
                        val body = if (okCount < 2) {
                            "<m:ResultTimerListFragment><m:ResultTimerList><m:EntryUuid>r1</m:EntryUuid><m:EntryTitle>Live</m:EntryTitle><m:Attributes>128</m:Attributes></m:ResultTimerList></m:ResultTimerListFragment>"
                        } else {
                            ""
                        }
                        return HttpTransportResponse(
                            200,
                            "OK",
                            emptyMap(),
                            "<env:Envelope><env:Body><m:GetTimerListResponse>$body</m:GetTimerListResponse></env:Body></env:Envelope>",
                        )
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Body></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.stopActiveRecordingViaTvOsd(timerIndex = 0, timerTitle = "Live")
        advanceUntilIdle()

        // STOP (54) -> OK (38) -> (noch aktiv) -> Retry OK (38)
        assertEquals(3, rcBodies.size)
        assertTrue(rcBodies[0].contains("alphabet=\"l2700-hdr\" value=\"54\" mode=\"press\""))
        assertTrue(rcBodies[1].contains("value=\"38\" mode=\"press\""))
        assertTrue(rcBodies[2].contains("value=\"38\" mode=\"press\""))
        assertFalse(viewModel.uiState.value.isDrPlusRecordingActive)
    }

    @Test
    fun operatingMode_distinguishesAllTvStatesAccurately() {
        val base = LoeweRemoteUiState(
            settings = LoeweStoredSettings(
                tvIp = "192.168.178.121",
                activeTvId = "tv-1",
                tvProfiles = listOf(LoeweTvProfile(id = "tv-1", name = "Ref 85", ip = "192.168.178.121", chassis = "SL420")),
            ),
        )
        // 1. Nicht erreichbar
        assertEquals(
            TvOperatingMode.UNREACHABLE,
            base.copy(tvReachabilityById = mapOf("tv-1" to TvReachabilityInfo(state = TvReachabilityState.UNREACHABLE))).operatingMode,
        )
        // 2. Standby (Ping OK, kein SOAP-Status)
        assertEquals(
            TvOperatingMode.STANDBY,
            base.copy(tvReachabilityById = mapOf("tv-1" to TvReachabilityInfo(state = TvReachabilityState.STANDBY))).operatingMode,
        )
        // 3. DLNA (WOL-Bereitschaft)
        assertEquals(
            TvOperatingMode.DLNA_READY,
            base.copy(tvReachabilityById = mapOf("tv-1" to TvReachabilityInfo(state = TvReachabilityState.STANDBY, isDlnaStandbyReady = true))).operatingMode,
        )
        // 4. TV Live
        assertEquals(
            TvOperatingMode.TV_LIVE,
            base.copy(currentStatus = de.loewe.remote.data.soap.CurrentStatus(power = "tv", isPoweredOn = true, serviceName = "Das Erste HD")).operatingMode,
        )
        // 5. Radio
        assertEquals(
            TvOperatingMode.RADIO,
            base.copy(currentStatus = de.loewe.remote.data.soap.CurrentStatus(power = "radio", isPoweredOn = true, serviceName = "Bayern 3")).operatingMode,
        )
        // 6. DR+ Wiedergabe & Timeshift & Aufnahme
        assertEquals(
            TvOperatingMode.DR_PLAYBACK,
            base.copy(currentStatus = de.loewe.remote.data.soap.CurrentStatus(power = "tv", isPoweredOn = true, playbackMode = "drplus")).operatingMode,
        )
        assertEquals(
            TvOperatingMode.DR_TIMESHIFT,
            base.copy(currentStatus = de.loewe.remote.data.soap.CurrentStatus(power = "tv", isPoweredOn = true, hdrPlayerState = "timeshift_playback")).operatingMode,
        )
        assertEquals(
            TvOperatingMode.DR_RECORDING,
            base.copy(currentStatus = de.loewe.remote.data.soap.CurrentStatus(power = "tv", isPoweredOn = true, drPlusRecordingActive = true)).operatingMode,
        )
    }

    @Test
    fun tvAppsClient_extractsYouTubeIdsBuildsAmazonUrisAndParsesSearchHtml() {
        val extract = de.loewe.remote.data.network.LoeweTvAppsClient::extractYouTubeVideoId
        assertEquals("dQw4w9WgXcQ", extract("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s"))
        assertEquals("dQw4w9WgXcQ", extract("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extract("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extract("dQw4w9WgXcQ"))
        assertEquals(null, extract("tagesschau"))

        // Sicherstellen, dass kein nicht unterstütztes Amazon/Prime-Profil mehr im Katalog enthalten ist
        assertTrue(
            de.loewe.remote.data.network.LoeweTvApp.defaultLoeweCatalog().none {
                it.id.contains("amazon", ignoreCase = true) || it.name.contains("prime", ignoreCase = true)
            },
        )

        // YouTube Lounge JSON / Bind / Online / DIAL XML Parser
        val screenPair = de.loewe.remote.data.network.LoeweTvAppsClient.parseLoungeScreenJson(
            """{"screen":{"screenId":"96e8d90d","loungeToken":"AB-_Tok123"}}""",
        )
        assertEquals("96e8d90d" to "AB-_Tok123", screenPair)
        assertEquals(
            "AB-_Fresh456",
            de.loewe.remote.data.network.LoeweTvAppsClient.parseLoungeTokenBatchJson(
                """{"screens":[{"screenId":"96e8d90d","loungeToken":"AB-_Fresh456"}]}""",
            ),
        )
        val bindPair = de.loewe.remote.data.network.LoeweTvAppsClient.parseLoungeBindResponse(
            """[[0,["c","F421F484FCF9822E","",8]],[1,["S","VZ1HaGzOqPK7"]]]""",
        )
        assertEquals("F421F484FCF9822E" to "VZ1HaGzOqPK7", bindPair)
        assertTrue(
            de.loewe.remote.data.network.LoeweTvAppsClient.parseLoungeScreenOnline(
                """[[2,["loungeStatus",{"devices":"[{\"type\":\"LOUNGE_SCREEN\"}]"}]]]""",
            ),
        )
        assertFalse(
            de.loewe.remote.data.network.LoeweTvAppsClient.parseLoungeScreenOnline(
                """[[2,["loungeStatus",{"devices":"[{\"type\":\"REMOTE_CONTROL\"}]"}]]]""",
            ),
        )
        assertEquals(
            "scr-99",
            de.loewe.remote.data.network.LoeweTvAppsClient.extractDialScreenId(
                "<service><additionalData><screenId>scr-99</screenId></additionalData></service>",
            ),
        )

        val sampleHtml = """
            {"videoRenderer":{"videoId":"abc12345678","title":{"runs":[{"text":"Loewe Reference 85 Review"}]},"ownerText":{"runs":[{"text":"Heimkino Kanal"}]},"lengthText":{"simpleText":"12:34"}}}
        """.trimIndent()
        val parsed = de.loewe.remote.data.network.LoeweTvAppsClient.parseYouTubeSearchHtml(sampleHtml)
        assertEquals(1, parsed.size)
        assertEquals("abc12345678", parsed.first().videoId)
        assertEquals("Loewe Reference 85 Review", parsed.first().title)
        assertEquals("Heimkino Kanal", parsed.first().channelName)
        assertEquals("12:34", parsed.first().duration)
    }

    @Test
    fun launchTvApp_youtubeVideoUsesLoungeWithoutRestartAndAmazonSearchUsesSoapZapToApplication() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-apps",
                deviceUuid = "uuid-apps",
                activeTvId = "tv-apps",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-apps",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-apps",
                        chassis = "SL420",
                    ),
                ),
            ),
        )
        val playedLoungeVideos = mutableListOf<Triple<String, Boolean, String?>>()
        val fakeAppsGateway = object : de.loewe.remote.data.network.LoeweTvAppsGateway {
            override suspend fun discoverTvApps(host: String) =
                de.loewe.remote.data.network.LoeweTvApp.defaultLoeweCatalog().map { app ->
                    if (app.isYouTube) app.copy(dialInstalled = true, dialAllowStop = true, isDiscoveredFromTv = true) else app
                }

            override suspend fun launchDialApp(host: String, dialAppName: String, postBody: String): Result<Unit> =
                Result.success(Unit)

            val playedStartTimes = mutableListOf<Int>()

            override suspend fun playYouTubeVideo(
                host: String,
                videoId: String,
                dialAppName: String,
                addToQueueOnly: Boolean,
                knownScreenId: String?,
                startTimeSeconds: Int,
            ): Result<de.loewe.remote.data.network.YouTubePlayResult> {
                val reused = !knownScreenId.isNullOrBlank() || playedLoungeVideos.isNotEmpty()
                playedLoungeVideos += Triple(videoId, addToQueueOnly, knownScreenId)
                playedStartTimes += startTimeSeconds
                return Result.success(
                    de.loewe.remote.data.network.YouTubePlayResult(
                        videoId = videoId,
                        usedExistingSession = reused,
                        viaLounge = true,
                        queuedOnly = addToQueueOnly,
                        screenId = "96e8d90d-perm",
                    ),
                )
            }

            override suspend fun stopDialApp(host: String, dialAppName: String): Result<Unit> = Result.success(Unit)
            override suspend fun searchYouTube(query: String, maxResults: Int) = listOf(
                de.loewe.remote.data.network.YouTubeSearchItem(videoId = "aqz-KE-bpKQ", title = "Big Buck Bunny 4K"),
            )
        }

        val soapZapPayloads = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (request.soapAction.endsWith("#ZapToApplication")) {
                        soapZapPayloads += request.bodyXml
                    }
                    return HttpTransportResponse(
                        200,
                        "OK",
                        emptyMap(),
                        "<env:Envelope><env:Body><m:ZapToApplicationResponse><m:Result>0</m:Result></m:ZapToApplicationResponse></env:Body></env:Envelope>",
                    )
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            tvAppsClient = fakeAppsGateway,
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.refreshTvApps()
        advanceUntilIdle()

        val ytApp = viewModel.uiState.value.tvApps.first { it.isYouTube }
        val ardApp = viewModel.uiState.value.tvApps.first { it.id == de.loewe.remote.data.network.LoeweTvApp.ID_ARD }
        assertTrue(ytApp.dialInstalled)

        // 1. Erstes YouTube-Video per Link -> Lounge-Wiedergabe, aktives Video & permanente screenId persistiert
        viewModel.launchTvApp(ytApp, "https://youtu.be/dQw4w9WgXcQ")
        advanceUntilIdle()
        assertEquals("dQw4w9WgXcQ", viewModel.uiState.value.activeYouTubeVideoId)
        assertEquals("96e8d90d-perm", viewModel.uiState.value.activeTv?.youtubeScreenId)

        // 2. Zweites Video direkt wechseln (ohne Neustart, bekannte screenId wird übergeben) + drittes in Warteschlange (+Q)
        viewModel.playYouTubeVideoOnTv(
            de.loewe.remote.data.network.YouTubeSearchItem(videoId = "aqz-KE-bpKQ", title = "Big Buck Bunny"),
        )
        advanceUntilIdle()
        assertEquals("aqz-KE-bpKQ", viewModel.uiState.value.activeYouTubeVideoId)
        assertTrue(viewModel.uiState.value.tvAppActionStatus.orEmpty().contains("gewechselt"))

        viewModel.playYouTubeVideoOnTv(
            de.loewe.remote.data.network.YouTubeSearchItem(videoId = "xyz98765432", title = "Queue Item"),
            addToQueueOnly = true,
        )
        advanceUntilIdle()
        assertEquals("aqz-KE-bpKQ", viewModel.uiState.value.activeYouTubeVideoId)

        // 2b. OLED -> TV Übergabe: stoppt Handy-OLED sofort und startet TV an exakter Sekunde (02:14 = 134s)
        val oledVideo = de.loewe.remote.data.network.YouTubeSearchItem(videoId = "handOff1234", title = "OLED Handoff Clip")
        viewModel.showYouTubeVideoInAssistOled(oledVideo)
        assertEquals("handOff1234", viewModel.uiState.value.oledYouTubeVideo?.videoId)
        viewModel.handoffOledYouTubeToTv(oledVideo, startTimeSeconds = 134)
        assertEquals(null, viewModel.uiState.value.oledYouTubeVideo)
        advanceUntilIdle()
        assertEquals("handOff1234", viewModel.uiState.value.activeYouTubeVideoId)
        assertEquals(134, fakeAppsGateway.playedStartTimes.last())
        assertTrue(viewModel.uiState.value.infoBanner.orEmpty().contains("ab 02:14"))
        assertEquals(
            listOf(
                Triple("dQw4w9WgXcQ", false, null),
                Triple("aqz-KE-bpKQ", false, "96e8d90d-perm"),
                Triple("xyz98765432", true, "96e8d90d-perm"),
                Triple("handOff1234", false, "96e8d90d-perm"),
            ),
            playedLoungeVideos,
        )

        // 3. Mediathek mit Suchbegriff -> SOAP ZapToApplication(browser, ARD-Suche)
        viewModel.launchTvApp(ardApp, "Tatort")
        advanceUntilIdle()
        assertEquals(1, soapZapPayloads.size)
        assertTrue(soapZapPayloads.first().contains("<Application>browser</Application>"))
        assertTrue(soapZapPayloads.first().contains("ardmediathek.de/suche/Tatort"))
    }

    @Test
    fun tvAppsVisibility_hideIndividualAndHideSectionFiltersVisibleTvApps() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-vis",
            ),
        )
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest) =
                    HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        val initialCount = viewModel.uiState.value.visibleTvApps.size
        assertTrue(initialCount >= 6)

        // Einzelne App (YouTube) ausblenden
        viewModel.toggleTvAppHidden(de.loewe.remote.data.network.LoeweTvApp.ID_YOUTUBE, hidden = true)
        advanceUntilIdle()
        assertEquals(initialCount - 1, viewModel.uiState.value.visibleTvApps.size)
        assertFalse(viewModel.uiState.value.visibleTvApps.any { it.isYouTube })

        // Gesamten TV-Apps-Bereich ausblenden
        viewModel.setHideTvAppsSection(true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.hideTvAppsSection)
        assertTrue(viewModel.uiState.value.visibleTvApps.isEmpty())

        // Wieder einblenden -> YouTube bleibt einzeln ausgeblendet bis wieder aktiviert
        viewModel.setHideTvAppsSection(false)
        advanceUntilIdle()
        assertEquals(initialCount - 1, viewModel.uiState.value.visibleTvApps.size)
        viewModel.toggleTvAppHidden(de.loewe.remote.data.network.LoeweTvApp.ID_YOUTUBE, hidden = false)
        advanceUntilIdle()
        assertEquals(initialCount, viewModel.uiState.value.visibleTvApps.size)
    }

    @Test
    fun favoriteChannelListEditor_sendsExactWsdlSoapPayloadsForCreateMoveAddRemoveRenameAndDelete() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-fav-editor",
                deviceUuid = "uuid-fav-editor",
                activeTvId = "tv-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-fav-editor",
                        chassis = "SL420",
                    ),
                ),
            ),
        )
        val recordedRequests = mutableListOf<Pair<String, String>>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    recordedRequests += request.soapAction to request.bodyXml
                    val xml = when {
                        request.soapAction.endsWith("#GetListOfChannelLists") -> """
                            <env:Envelope><env:Body><m:GetListOfChannelListsResponse>
                              <m:ResultItemChannelLists>
                                <m:ResultItemChannelList><m:View>favlistsl-01</m:View><m:Name>Meine Favoriten</m:Name><m:TotalResults>2</m:TotalResults></m:ResultItemChannelList>
                                <m:ResultItemChannelList><m:View>fastscansl-01</m:View><m:Name>ASTRA1 19,2°E</m:Name><m:TotalResults>100</m:TotalResults></m:ResultItemChannelList>
                              </m:ResultItemChannelLists>
                            </m:GetListOfChannelListsResponse></env:Body></env:Envelope>
                        """.trimIndent()
                        request.soapAction.endsWith("#GetChannelList") -> """
                            <env:Envelope><env:Body><m:GetChannelListResponse>
                              <m:ResultItemFragment totalResults="2" returnedResults="2" startIndex="0">
                                <m:ResultItemReference mediaItemUuid="u1" caption="Das Erste HD" channelNumber="1" locator="rec://ard"/>
                                <m:ResultItemReference mediaItemUuid="u2" caption="ZDF HD" channelNumber="2" locator="rec://zdf"/>
                              </m:ResultItemFragment>
                            </m:GetChannelListResponse></env:Body></env:Envelope>
                        """.trimIndent()
                        else -> "<env:Envelope><env:Body><m:GenericResponse><m:Result>0</m:Result></m:GenericResponse></env:Body></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        // 1. Neue Favoritenliste anlegen
        viewModel.createFavoriteList("Meine Favoriten")
        advanceUntilIdle()
        val addListReq = recordedRequests.first { it.first.endsWith("#AddFavoriteList") }.second
        assertTrue(addListReq.contains("<Name>Meine Favoriten</Name>"))
        assertTrue(addListReq.contains("<AdditionalAttributes></AdditionalAttributes>"))
        assertEquals("favlistsl-01", viewModel.uiState.value.selectedChannelListView)

        // 2. Sender umsortieren (Platz 2 -> Platz 1)
        val zdf = de.loewe.remote.data.soap.ChannelItem(uuid = "u2", caption = "ZDF HD", channelNumber = 2, locator = "rec://zdf")
        viewModel.moveChannelInFavoriteList(zdf, targetPosition = 1)
        advanceUntilIdle()
        val moveReq = recordedRequests.first { it.first.endsWith("#MoveServicesFavoriteList") }.second
        assertTrue(moveReq.contains("<ViewName>favlistsl-01</ViewName>"))
        assertTrue(moveReq.contains("<NumBegin>2</NumBegin>"))
        assertTrue(moveReq.contains("<NumEnd>2</NumEnd>"))
        assertTrue(moveReq.contains("<NumNewPosition>1</NumNewPosition>"))

        // 3. Sender aus Hauptliste hinzufügen
        val arte = de.loewe.remote.data.soap.ChannelItem(uuid = "u3", caption = "ARTE HD", channelNumber = 7, locator = "rec://arte")
        viewModel.addChannelsToFavoriteList("favlistsl-01", listOf(arte))
        advanceUntilIdle()
        val addSvcReq = recordedRequests.first { it.first.endsWith("#AddServicesFavoriteList") }.second
        assertTrue(addSvcReq.contains("<ViewName>favlistsl-01</ViewName>"))
        assertTrue(addSvcReq.contains("<LocatorSequence><Locator Locator=\"rec://arte\"/></LocatorSequence>"))

        // 4. Sender entfernen
        viewModel.removeChannelFromFavoriteList(zdf)
        advanceUntilIdle()
        val remSvcReq = recordedRequests.first { it.first.endsWith("#RemoveServicesFavoriteList") }.second
        assertTrue(remSvcReq.contains("<ViewName>favlistsl-01</ViewName>"))
        assertTrue(remSvcReq.contains("<NumBegin>2</NumBegin>"))
        assertTrue(remSvcReq.contains("<NumEnd>2</NumEnd>"))

        // 5. Favoritenliste umbenennen & löschen
        viewModel.renameFavoriteList("favlistsl-01", "Wohnzimmer Top")
        advanceUntilIdle()
        val renameReq = recordedRequests.first { it.first.endsWith("#RenameFavoriteList") }.second
        assertTrue(renameReq.contains("<ListViewName>favlistsl-01</ListViewName>"))
        assertTrue(renameReq.contains("<NewName>Wohnzimmer Top</NewName>"))

        viewModel.deleteFavoriteList("favlistsl-01", "Wohnzimmer Top")
        advanceUntilIdle()
        val delListReq = recordedRequests.first { it.first.endsWith("#RemoveFavoriteList") }.second
        assertTrue(delListReq.contains("<ViewName>favlistsl-01</ViewName>"))
    }

    @Test
    fun computeMinimalFavoriteListMoves_producesExactMinimalTvMoveSequence() {
        fun applyMoves(start: List<String>, moves: List<Pair<Int, Int>>): List<String> {
            val work = start.toMutableList()
            for ((from1, to1) in moves) {
                val item = work.removeAt(from1 - 1)
                work.add(to1 - 1, item)
            }
            return work
        }

        val base = listOf("A", "B", "C", "D", "E")

        // 1. Einen Sender von Platz 1 auf Platz 5 -> exakt 1 Move (1 -> 5)
        val downTarget = listOf("B", "C", "D", "E", "A")
        val downMoves = LoeweRemoteViewModel.computeMinimalFavoriteListMoves(base, downTarget)
        assertEquals(listOf(1 to 5), downMoves)
        assertEquals(downTarget, applyMoves(base, downMoves))

        // 2. Einen Sender von Platz 5 auf Platz 1 -> exakt 1 Move (5 -> 1)
        val upTarget = listOf("E", "A", "B", "C", "D")
        val upMoves = LoeweRemoteViewModel.computeMinimalFavoriteListMoves(base, upTarget)
        assertEquals(listOf(5 to 1), upMoves)
        assertEquals(upTarget, applyMoves(base, upMoves))

        // 3. Komplexe Mehrfach-Umsortierung -> minimal & mathematisch exakt
        val complexTarget = listOf("E", "B", "D", "A", "C")
        val complexMoves = LoeweRemoteViewModel.computeMinimalFavoriteListMoves(base, complexTarget)
        assertTrue("Erwartet <= 3 Moves, war ${complexMoves.size}", complexMoves.size <= 3)
        assertEquals(complexTarget, applyMoves(base, complexMoves))
    }

    @Test
    fun acceptIndependenceDisclaimerAndResetAppCompletely_clearsAllStateAndReTriggersDisclaimer() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-ref85",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-1",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-ref85",
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-1",
                assistSkin = de.loewe.remote.data.persistence.AssistSkinMode.ASSIST_EASY,
                disclaimerAccepted = false,
            ),
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = LoeweSoapClient(
                transport = object : LoeweHttpTransport {
                    override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse =
                        HttpTransportResponse(200, "OK", emptyMap(), "<SOAP-ENV:Envelope/>")
                },
            ),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        // 1. Erststart: Disclaimer noch nicht bestätigt
        assertFalse(viewModel.uiState.value.settings.disclaimerAccepted)

        // 2. Nutzer tippt „Habe ich verstanden“
        viewModel.acceptIndependenceDisclaimer()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.disclaimerAccepted)

        // 3. Kompletter App-Reset im Setup
        var additionalCleanupCalled = false
        viewModel.resetAppCompletely { additionalCleanupCalled = true }
        advanceUntilIdle()

        assertTrue(additionalCleanupCalled)
        assertTrue(viewModel.uiState.value.settings.tvProfiles.isEmpty())
        assertEquals("", viewModel.uiState.value.settings.effectiveTvIp)
        assertFalse(viewModel.uiState.value.settings.disclaimerAccepted)
        assertEquals(
            de.loewe.remote.data.persistence.AssistSkinMode.CLASSIC_ASSIST,
            viewModel.uiState.value.settings.assistSkin,
        )
    }

    @Test
    fun saveNewTvProfile_autoPairsAndFetchesMacAddressImmediatelyAfterAccepted() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(LoeweStoredSettings(deviceUuid = "uuid-new-tv"))
        var getDeviceDataCallsWithClientId = 0
        var requestAccessCalls = 0
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val xml = when {
                        request.soapAction.endsWith("#RequestAccess") -> {
                            requestAccessCalls++
                            val status = if (requestAccessCalls == 1) "Pending" else "Accepted"
                            """
                                <env:Envelope><env:Body><m:RequestAccessResponse>
                                  <m:ClientId>LRemoteClient-99</m:ClientId>
                                  <m:AccessStatus>$status</m:AccessStatus>
                                </m:RequestAccessResponse></env:Body></env:Envelope>
                            """.trimIndent()
                        }
                        request.soapAction.endsWith("#GetDeviceData") -> {
                            val hasCid = request.bodyXml.contains("LRemoteClient-99")
                            if (hasCid) {
                                getDeviceDataCallsWithClientId++
                                """
                                    <env:Envelope><env:Body><m:GetDeviceDataResponse>
                                      <m:Chassis>SL420</m:Chassis>
                                      <m:SW-Version>V5.4.6.0</m:SW-Version>
                                      <m:MAC-Address>00:09:82:AA:BB:CC</m:MAC-Address>
                                      <m:ModelName>Loewe bild 7.55</m:ModelName>
                                    </m:GetDeviceDataResponse></env:Body></env:Envelope>
                                """.trimIndent()
                            } else {
                                // Ungekoppelter Vorab-Call liefert oft noch keine MAC-Adresse
                                """
                                    <env:Envelope><env:Body><m:GetDeviceDataResponse>
                                      <m:Chassis>SL420</m:Chassis>
                                    </m:GetDeviceDataResponse></env:Body></env:Envelope>
                                """.trimIndent()
                            }
                        }
                        else -> "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        viewModel.addOrUpdateTvProfile(
            name = "Loewe (192.168.178.53)",
            ip = "192.168.178.53",
        )
        advanceUntilIdle()

        assertEquals(AccessStatus.ACCEPTED, viewModel.uiState.value.pairingStatus)
        assertEquals("LRemoteClient-99", viewModel.uiState.value.settings.effectiveClientId)
        assertTrue("Expected GetDeviceData with accepted ClientId", getDeviceDataCallsWithClientId >= 1)
        assertEquals("00:09:82:AA:BB:CC", viewModel.uiState.value.settings.effectiveMacAddress)
        assertEquals("00:09:82:AA:BB:CC", viewModel.uiState.value.effectiveDeviceInfo.macAddress)
        assertEquals("SL420", viewModel.uiState.value.settings.effectiveChassis)
    }

    @Test
    fun unreachableTvFromOtherNetwork_neverSpamsSoapDiagnosticsAndEntersBackoff() = runTest(testDispatcher) {
        val activeTv = LoeweTvProfile(
            id = "tv-home",
            name = "Reference 85",
            ip = "192.168.178.121",
            clientId = "LRemoteClient-home",
            chassis = "SL420",
        )
        val foreignNetTv = LoeweTvProfile(
            id = "tv-office",
            name = "Büro bild 7",
            ip = "10.255.255.99",
            clientId = "LRemoteClient-office",
            chassis = "SL420",
        )
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvProfiles = listOf(activeTv, foreignNetTv),
                activeTvId = activeTv.id,
                tvIp = activeTv.ip,
                clientId = activeTv.clientId,
                deviceUuid = "uuid-backoff",
            ),
        )
        val soapCallsByHost = mutableMapOf<String, Int>()
        val tcpChecksByHost = mutableMapOf<String, Int>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val host = request.host
                    soapCallsByHost[host] = (soapCallsByHost[host] ?: 0) + 1
                    val xml = """
                        <env:Envelope><env:Body><m:GetCurrentStatusResponse>
                          <m:Power>tv</m:Power><m:ServiceName>Das Erste HD</m:ServiceName>
                        </m:GetCurrentStatusResponse></env:Body></env:Envelope>
                    """.trimIndent()
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
            autoStartHeaderStatusMonitor = true,
            tcpPortProber = { host, ports, _ ->
                tcpChecksByHost[host] = (tcpChecksByHost[host] ?: 0) + 1
                host == activeTv.ip && 1545 !in ports
            },
        )

        // 45 Sekunden virtuelle Zeit vorspulen (normal wären das 2–3 Hintergrund-Zyklen)
        testScheduler.advanceTimeBy(45_000L)
        testScheduler.runCurrent()
        viewModel.onAppBackgrounded()
        advanceUntilIdle()

        // Fremdnetz-TV darf KEINEN EINZIGEN SOAP-Request im Diagnose-Log erzeugt haben!
        assertEquals(0, soapCallsByHost[foreignNetTv.ip] ?: 0)
        assertTrue(
            "Diagnose-Log darf keinen Fehler für Fremdnetz-TV enthalten",
            client.diagnosticLogs.value.none { it.endpoint.contains(foreignNetTv.ip) },
        )
        // Fremdnetz-TV wurde genau 1x lautlos geprüft und danach durch Backoff (60s) pausiert
        assertEquals(TvReachabilityState.UNREACHABLE, viewModel.uiState.value.reachabilityFor(foreignNetTv.id)?.state)
    }

    @Test
    fun launchYouTube_neverFallsBackToTvBrowserOnDialFailure() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.53",
                clientId = "LRemoteClient-yt",
                deviceUuid = "uuid-yt-only-dial",
            ),
        )
        var browserZapCount = 0
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    if (request.soapAction.endsWith("#ZapToApplication")) {
                        browserZapCount++
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), "<env:Envelope><env:Body/></env:Envelope>")
                }
            },
            ioDispatcher = testDispatcher,
        )
        val failingDial = object : de.loewe.remote.data.network.LoeweTvAppsGateway {
            override suspend fun discoverTvApps(host: String) = de.loewe.remote.data.network.LoeweTvApp.defaultLoeweCatalog()
            override suspend fun launchDialApp(host: String, dialAppName: String, postBody: String) =
                Result.failure<Unit>(IllegalStateException("DIAL unreachable"))
            override suspend fun stopDialApp(host: String, dialAppName: String) = Result.success(Unit)
            override suspend fun ensureDialAppRunning(host: String, dialAppName: String, knownScreenId: String?) =
                Result.failure<Boolean>(IllegalStateException("DIAL unreachable"))
            override suspend fun searchYouTube(query: String, maxResults: Int) = emptyList<de.loewe.remote.data.network.YouTubeSearchItem>()
            override suspend fun playYouTubeVideo(
                host: String,
                videoId: String,
                dialAppName: String,
                addToQueueOnly: Boolean,
                knownScreenId: String?,
                startTimeSeconds: Int,
            ) = Result.failure<de.loewe.remote.data.network.YouTubePlayResult>(IllegalStateException("DIAL unreachable"))
        }
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            tvAppsClient = failingDial,
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        val ytApp = viewModel.uiState.value.tvApps.first { it.isYouTube }
        viewModel.launchTvApp(ytApp, "")
        advanceUntilIdle()
        viewModel.launchTvApp(ytApp, "dQw4w9WgXcQ")
        advanceUntilIdle()
        viewModel.launchTvApp(ytApp, "unbekannter suchbegriff")
        advanceUntilIdle()

        assertEquals("YouTube darf niemals per ZapToApplication(browser) gestartet werden", 0, browserZapCount)
    }

    @Test
    fun youtubeRunningIndicator_clearsAutomaticallyWhenTvExitsYouTube() = runTest(testDispatcher) {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-yt-exit",
                deviceUuid = "uuid-yt-exit",
            ),
        )
        var youtubeStillRunningOnTv = true
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val xml = """
                        <env:Envelope><env:Body><m:GetCurrentStatusResponse>
                          <m:Power>tv</m:Power><m:ServiceName>Das Erste HD</m:ServiceName>
                        </m:GetCurrentStatusResponse></env:Body></env:Envelope>
                    """.trimIndent()
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val mockApps = object : de.loewe.remote.data.network.LoeweTvAppsGateway {
            override suspend fun discoverTvApps(host: String) =
                de.loewe.remote.data.network.LoeweTvApp.defaultLoeweCatalog().map {
                    if (it.isYouTube) it.copy(dialInstalled = true, dialRunning = youtubeStillRunningOnTv) else it
                }
            override suspend fun launchDialApp(host: String, dialAppName: String, postBody: String) = Result.success(Unit)
            override suspend fun stopDialApp(host: String, dialAppName: String) = Result.success(Unit)
            override suspend fun ensureDialAppRunning(host: String, dialAppName: String, knownScreenId: String?) = Result.success(false)
            override suspend fun isDialAppCurrentlyRunning(host: String, dialAppName: String, knownScreenId: String?) = youtubeStillRunningOnTv
            override suspend fun searchYouTube(query: String, maxResults: Int) = emptyList<de.loewe.remote.data.network.YouTubeSearchItem>()
            override suspend fun playYouTubeVideo(
                host: String,
                videoId: String,
                dialAppName: String,
                addToQueueOnly: Boolean,
                knownScreenId: String?,
                startTimeSeconds: Int,
            ) = Result.success(
                de.loewe.remote.data.network.YouTubePlayResult(
                    videoId = videoId,
                    usedExistingSession = false,
                    viaLounge = true,
                    queuedOnly = addToQueueOnly,
                    screenId = "scr-1",
                ),
            )
        }
        val viewModel = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            tvAppsClient = mockApps,
            autoPreloadOnStartup = false,
            autoStartHeaderStatusMonitor = false,
            tcpPortProber = { _, ports, _ -> 1545 !in ports },
        )
        advanceUntilIdle()

        // 1. YouTube starten -> Kachel zeigt aktiv (dialRunning = true)
        val yt = viewModel.uiState.value.tvApps.first { it.isYouTube }
        viewModel.launchTvApp(yt, "dQw4w9WgXcQ")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.tvApps.first { it.isYouTube }.dialRunning)
        assertEquals("dQw4w9WgXcQ", viewModel.uiState.value.activeYouTubeVideoId)

        // 2. Benutzer verlässt YouTube direkt am TV -> nächster Monitor-/Resume-Check räumt Status sofort ab
        youtubeStillRunningOnTv = false
        viewModel.onAppResumed()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.tvApps.first { it.isYouTube }.dialRunning)
        assertEquals(null, viewModel.uiState.value.activeYouTubeVideoId)
    }

    @Test
    fun activeDlnaPlaybackOnTv_isDetectedAsDlnaPlaybackOperatingMode() {
        val state = LoeweRemoteUiState(
            settings = LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-dlna",
            ),
            currentStatus = de.loewe.remote.data.soap.CurrentStatus(power = "tv", isPoweredOn = true),
            activeTvDlnaPlayback = de.loewe.remote.data.network.DlnaTransportState(
                transportState = "PLAYING",
                currentTrackTitle = "Interstellar 4K",
                currentTrackUri = "http://192.168.178.20:50001/v/123.mkv",
                relTime = "00:42:15",
                trackDuration = "02:49:00",
            ),
        )
        assertEquals(TvOperatingMode.DLNA_PLAYBACK, state.operatingMode)
        assertEquals("Interstellar 4K", state.effectiveDlnaPlayback?.currentTrackTitle)
    }

    @Test
    fun pipToggle_switchesExclusiveChannelAndClosesWhenSameChannelTappedAgain() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-pip-1",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-ref",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-pip-1",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-ref",
            ),
        )
        var currentPipLocator = "channel://0::"
        val capturedActions = mutableListOf<String>()
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val action = request.soapAction.substringAfter('#')
                    capturedActions += "$action|${request.bodyXml}"
                    fun okResp(xml: String) = HttpTransportResponse(
                        statusCode = 200,
                        statusMessage = "OK",
                        headers = emptyMap(),
                        body = xml,
                    )
                    return when (action) {
                        "ZapToMedia" -> {
                            val loc = Regex("<Locator>([^<]*)</Locator>").find(request.bodyXml)?.groupValues?.get(1).orEmpty()
                            if (request.bodyXml.contains("<Player>1</Player>")) {
                                currentPipLocator = loc
                            }
                            okResp("<env:Envelope xmlns:env=\"http://schemas.xmlsoap.org/soap/envelope/\"><env:Body><m:ZapToMediaResponse xmlns:m=\"urn:loewe.de:RemoteTV:Tablet\"><m:fcid>1</m:fcid><m:Result>0</m:Result></m:ZapToMediaResponse></env:Body></env:Envelope>")
                        }
                        "InjectRCKey" -> {
                            // Realistisches SL420-Verhalten: Tuner 2 behält den letzten Kanal im Hintergrund gecacht!
                            okResp("<env:Envelope xmlns:env=\"http://schemas.xmlsoap.org/soap/envelope/\"><env:Body><m:InjectRCKeyResponse xmlns:m=\"urn:loewe.de:RemoteTV:Tablet\"><m:fcid>2</m:fcid></m:InjectRCKeyResponse></env:Body></env:Envelope>")
                        }
                        "GetCurrentStatus" -> okResp(
                            "<env:Envelope xmlns:env=\"http://schemas.xmlsoap.org/soap/envelope/\"><env:Body><m:GetCurrentStatusResponse xmlns:m=\"urn:loewe.de:RemoteTV:Tablet\"><m:fcid>4</m:fcid><m:Power>tv</m:Power><m:HdrPlayerState>idle</m:HdrPlayerState><m:SystemLocked>unlocked</m:SystemLocked></m:GetCurrentStatusResponse></env:Body></env:Envelope>",
                        )
                        "GetCurrentPlayback" -> okResp(
                            "<env:Envelope xmlns:env=\"http://schemas.xmlsoap.org/soap/envelope/\"><env:Body><m:GetCurrentPlaybackResponse xmlns:m=\"urn:loewe.de:RemoteTV:Tablet\"><m:fcid>3</m:fcid><m:Mode>tv</m:Mode><m:Locator>$currentPipLocator</m:Locator></m:GetCurrentPlaybackResponse></env:Body></env:Envelope>",
                        )
                        else -> okResp(
                            "<env:Envelope xmlns:env=\"http://schemas.xmlsoap.org/soap/envelope/\"><env:Body><m:${action}Response xmlns:m=\"urn:loewe.de:RemoteTV:Tablet\"><m:fcid>9</m:fcid></m:${action}Response></env:Body></env:Envelope>",
                        )
                    }
                }
            },
            ioDispatcher = testDispatcher,
        )
        val vm = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            autoPreloadOnStartup = false,
            autoStartHeaderStatusMonitor = false,
            tcpPortProber = { _, ports, _ -> 1545 !in ports },
        )
        advanceUntilIdle()

        val ch1 = de.loewe.remote.data.soap.ChannelItem(uuid = "ch-1", caption = "Das Erste HD", channelNumber = 1, locator = "channel://1:ch11111111:sl1")
        val ch2 = de.loewe.remote.data.soap.ChannelItem(uuid = "ch-2", caption = "ZDF HD", channelNumber = 2, locator = "channel://2:ch22222222:sl1")

        // 1. PIP auf Sender 1 starten
        vm.zapToChannelPip(ch1)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isChannelActiveInPip(ch1))
        assertFalse(vm.uiState.value.isChannelActiveInPip(ch2))
        assertEquals("Das Erste HD", vm.uiState.value.activePipDisplayName)

        // 2. PIP auf Sender 2 wechseln -> Sender 1 wird sofort freigegeben, Sender 2 ist aktiv
        vm.zapToChannelPip(ch2)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isChannelActiveInPip(ch1))
        assertTrue(vm.uiState.value.isChannelActiveInPip(ch2))
        assertEquals("ZDF HD", vm.uiState.value.activePipDisplayName)

        // 3. Sender 2 erneut antippen -> PIP wird per genau EINEM RC-Code-88-Impuls (PIP_HASH) sauber beendet
        vm.zapToChannelPip(ch2)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isChannelActiveInPip(ch1))
        assertFalse(vm.uiState.value.isChannelActiveInPip(ch2))
        assertEquals(null, vm.uiState.value.activePipChannelKey)
        val pipKeyPresses = capturedActions.filter { it.startsWith("InjectRCKey|") && it.contains("value=\"88\"") }
        assertEquals(1, pipKeyPresses.size)

        // 4. Nachfolgender Status-Poll darf das geschlossene PIP nicht wieder aufklappen, obwohl Tuner 2 noch ch2 liefert
        vm.refreshStatus()
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.activePipChannelKey)
        assertFalse(vm.uiState.value.isChannelActiveInPip(ch2))
    }

    @Test
    fun pipIsBlockedDuringDlnaPlayback_butAllowedDuringDrPlusPlayback() {
        val dlnaState = LoeweRemoteUiState(
            currentStatus = de.loewe.remote.data.soap.CurrentStatus(power = "tv", isPoweredOn = true),
            activeTvDlnaPlayback = de.loewe.remote.data.network.DlnaTransportState(
                transportState = "PLAYING",
                currentTrackTitle = "Film.mkv",
                currentTrackUri = "http://192.168.178.20:50001/v/1.mkv",
            ),
        )
        assertTrue(dlnaState.isPipBlockedByDlna)

        val drPlusState = LoeweRemoteUiState(
            currentStatus = de.loewe.remote.data.soap.CurrentStatus(
                power = "tv",
                isPoweredOn = true,
                playbackMode = "drplus",
                hdrPlayerState = "playback",
            ),
            activeTvDlnaPlayback = null,
        )
        assertFalse(drPlusState.isPipBlockedByDlna)
    }

    @Test
    fun pipInactiveNullMediaItemUuid_doesNotReportFalseActivePipOnStartupOrAfterIrClose() = runTest {
        val prefs = FakePreferencesStore(
            LoeweStoredSettings(
                tvIp = "192.168.178.121",
                clientId = "LRemoteClient-pip-null",
                tvProfiles = listOf(
                    LoeweTvProfile(
                        id = "tv-1",
                        name = "Reference 85",
                        ip = "192.168.178.121",
                        clientId = "LRemoteClient-pip-null",
                        chassis = "SL420",
                    ),
                ),
                activeTvId = "tv-1",
            ),
        )
        val ch1 = de.loewe.remote.data.soap.ChannelItem(
            uuid = "chl0:00-00080001ffff03fb283d",
            caption = "Das Erste HD",
            locator = "channel://1:ch3cefd92d-c52a-461f-ab5d-44a57a0cfdd9:sl7215d3be-5b7d-470b-99b5-a749f4721653",
            channelNumber = 1,
        )
        var pipMediaUuid = "chl0:00-00000000ffff00000000" // Exakter SL420-Null-Sentinel wenn PIP aus ist!
        val client = LoeweSoapClient(
            transport = object : LoeweHttpTransport {
                override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
                    val xml = when {
                        request.soapAction.endsWith("#GetCurrentStatus") ->
                            "<env:Envelope><env:Body><m:GetCurrentStatusResponse><m:fcid>1</m:fcid><m:Power>tv</m:Power></m:GetCurrentStatusResponse></env:Body></env:Envelope>"
                        request.soapAction.endsWith("#GetCurrentPlayback") && request.bodyXml.contains("<Player>1</Player>") ->
                            "<env:Envelope><env:Body><m:GetCurrentPlaybackResponse><m:fcid>2</m:fcid><m:Mode>tv</m:Mode><m:Locator>${ch1.locator}</m:Locator><m:MediaItemUuid>$pipMediaUuid</m:MediaItemUuid></m:GetCurrentPlaybackResponse></env:Body></env:Envelope>"
                        request.soapAction.endsWith("#GetCurrentPlayback") ->
                            "<env:Envelope><env:Body><m:GetCurrentPlaybackResponse><m:fcid>3</m:fcid><m:Mode>tv</m:Mode><m:Locator>${ch1.locator}</m:Locator><m:MediaItemUuid>${ch1.uuid}</m:MediaItemUuid></m:GetCurrentPlaybackResponse></env:Body></env:Envelope>"
                        else -> "<env:Envelope><env:Body/></env:Envelope>"
                    }
                    return HttpTransportResponse(200, "OK", emptyMap(), xml)
                }
            },
            ioDispatcher = testDispatcher,
        )
        val vm = LoeweRemoteViewModel(
            preferencesStore = prefs,
            soapClient = client,
            lanTools = FakeLanGateway(),
            autoPreloadOnStartup = false,
        )
        advanceUntilIdle()

        // 1. Beim App-Neustart liefert SL420 Player=1 Programmplatz 1 + Null-UUID -> PIP ist AUS!
        vm.refreshStatus()
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.pipStatus)
        assertEquals(null, vm.uiState.value.activePipChannelKey)
        assertFalse(vm.uiState.value.isChannelActiveInPip(ch1))

        // 2. Sobald PIP tatsächlich eingeschaltet wird (echte Sender-UUID) -> PIP ist AKTIV!
        pipMediaUuid = ch1.uuid
        vm.refreshStatus()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isChannelActiveInPip(ch1))

        // 3. Nach Beenden (z. B. per IR-Fernbedienung) kippt MediaItemUuid zurück auf Null-Sentinel -> PIP wieder AUS!
        pipMediaUuid = "chl0:00-00000000ffff00000000"
        vm.refreshStatus()
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.pipStatus)
        assertFalse(vm.uiState.value.isChannelActiveInPip(ch1))
    }
}
