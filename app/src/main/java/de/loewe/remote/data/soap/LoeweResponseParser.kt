package de.loewe.remote.data.soap

import java.util.Locale

/**
 * Fehlertoleranter, namespace- und case-insensitiver Parser für Antworten der
 * Loewe Remote API (SOAP, remote_api_1.0.47 / SL320 & SL420).
 *
 * Deckt u. a. folgende bekannte Spec-/Firmware-Fallstricke ab:
 * - Kap. 9.11 (`GetCurrentStatus`): vermischte `GetCurrentPlayback`-/`Itv.fcid`-Tags
 * - Kap. 9.13.1 (`GetTimerList`): `GetGetTimerListResponse`, `Result TimerList`, `SourceAnchestorUuid`
 * - Kap. 9.20 (`GetVolumes`): schließendes `</m:GetSettingsResponse>`
 * - Kap. 9.19 (`GetSettings`/`SetSetting`): Flag-Tippfehler wie `10 (disabled)` statt `0`
 */
class LoeweResponseParser {

    fun parseDeviceData(rawXml: String): DeviceData {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetDeviceDataResponse", "DeviceData")
        val rawFields = response.flattenLeafFields()
        val explicitModel = response.textOf(
            "ModelName",
            "Model-Name",
            "ProductName",
            "Product-Name",
            "Model",
            "DeviceType",
            "Device-Type",
        )
        val articleNumber = response.textOf(
            "ArticleNumber",
            "Article-Number",
            "ArticleNo",
            "Article-No",
            "PartNumber",
            "HardwareNumber",
        )
        val serialNumber = response.textOf(
            "SerialNumber",
            "Serial-Number",
            "SerialNo",
            "Serial-No",
            "Serial",
        )?.takeUnless { isSyntheticSerial(it) }
        val deviceName = response.textOf(
            "NetworkHostName",
            "Network-Host-Name",
            "StreamingServerName",
            "DeviceName",
            "Device-Name",
            "FriendlyName",
            "Friendly-Name",
            "HostName",
        )?.removePrefix("TV:")?.removePrefix("tv:")?.replace("\u00AD", "")?.trim()
        val resolvedModel = LoeweModelCatalog.resolveModelName(
            explicitModel = explicitModel,
            articleNumber = articleNumber,
            serialNumber = serialNumber,
            deviceName = deviceName,
            rawFields = rawFields,
        ) ?: explicitModel ?: deviceName
        return DeviceData(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            clientId = response.textOf("ClientId"),
            chassis = response.textOf("Chassis").orEmpty(),
            swVersion = response.textOf("SW-Version", "SwVersion", "SoftwareVersion").orEmpty(),
            macAddress = response.textOf("MAC-Address", "MacAddress", "MAC-Address-LAN").orEmpty(),
            macAddressWlan = response.textOf("MAC-Address-WLAN", "MacAddressWlan"),
            deviceName = deviceName,
            modelName = resolvedModel,
            articleNumber = articleNumber,
            serialNumber = serialNumber,
            drPlusAvailable = parseFlexibleBoolean(
                response.textOf("DRPlusAvailable", "HasDRPlus", "DRPlus"),
            ),
            rawFields = rawFields,
        )
    }

    fun parseRequestAccess(rawXml: String): RequestAccessResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "RequestAccessResponse")
        val rawStatus = response.textOf("AccessStatus", "Status").orEmpty()
        return RequestAccessResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            clientId = response.textOf("ClientId").orEmpty(),
            accessStatus = AccessStatus.fromWire(rawStatus),
            rawAccessStatus = rawStatus,
        )
    }

    fun parseCurrentStatus(rawXml: String): CurrentStatus {
        val root = parseAndCheckFault(rawXml)
        // Kap. 9.11: Beispiele mischen GetCurrentStatusResponse und GetCurrentPlayback(Response)
        val response = findResponseNode(
            root,
            "GetCurrentStatusResponse",
            "GetCurrentPlaybackResponse",
            "GetCurrentPlayback",
            "CurrentStatus",
        )
        val powerRaw = response.textOf("Power", "PowerState", "State").orEmpty()
        val powerLower = powerRaw.trim().lowercase(Locale.ROOT)
        val isStandby = powerLower in setOf("standby", "idle", "off", "0", "false", "sleep")
        val isPoweredOn = when {
            powerLower in setOf("tv", "radio", "on", "active", "playing", "1", "true", "media") -> true
            isStandby -> false
            !response.textOf("Locator").isNullOrBlank() -> true
            else -> false
        }

        val hdrStateRaw = response.textOf("HdrPlayerState", "HDRPlayerState").orEmpty()
        val explicitRecFlag = parseFlexibleBoolean(
            response.textOf("DRPlusRecording", "RecordingActive", "Recording", "HdrRecState", "RecState"),
        )
        val inferredRecFlag = powerLower.contains("rec") ||
            hdrStateRaw.lowercase(Locale.ROOT).contains("rec")

        return CurrentStatus(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            clientId = response.textOf("ClientId"),
            power = powerRaw,
            isPoweredOn = isPoweredOn,
            isStandby = isStandby,
            locator = response.textOf("Locator", "MediaLocator", "ChannelLocator"),
            player = response.textOf("Player", "MediaPlayer"),
            playbackMode = response.textOf("Mode", "PlaybackMode").orEmpty(),
            hdrPlayerState = hdrStateRaw,
            hdrSpeed = response.textOf("HdrSpeed", "HDRSpeed").orEmpty(),
            serviceName = response.textOf("ServiceName", "ChannelName", "Caption", "StationName"),
            currentEventTitle = response.textOf("CurrentEvent", "EventTitle", "Name", "Title", "ShortInfo"),
            volume = response.textOf("Volume", "MasterVolume")?.toIntOrNull()?.let { normalizeLoeweVolume(it) },
            isMuted = parseFlexibleBoolean(response.textOf("Mute", "Muted")),
            systemLocked = response.textOf("SystemLocked")?.trim()?.lowercase(Locale.ROOT)?.let {
                when (it) {
                    "locked", "1", "true", "yes" -> true
                    "unlocked", "0", "false", "no" -> false
                    else -> null
                }
            },
            drPlusRecordingActive = if (explicitRecFlag == true || inferredRecFlag) true else explicitRecFlag,
            systemSettingsHash = response.textOf("SystemSettingsHash", "SettingsHash"),
            channelListHash = response.textOf("ChannelListHash"),
            timerListHash = response.textOf("TimerListHash"),
            drPlusArchiveHash = response.textOf("DRPlusArchiveHash", "DRPlusHash"),
            rawFields = response.flattenLeafFields(),
        )
    }

    fun parseCurrentEventDetails(rawXml: String): CurrentEventDetails {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetCurrentEventResponse", "CurrentEvent")
        val serviceName = response.textOf("ServiceName", "ChannelName", "Caption", "StationName")
        val eventTitle = response.textOf("Name", "Title", "EventTitle", "ShortInfo", "ShortText")
        val extendedInfo = response.textOf("ExtendedInfo", "LongDescription", "Description", "Synopsis")
        val schedNode = response.findFirstDescendant("ScheduledTime")
        val startEpoch = (schedNode?.attr("startTime", "starttime", "start") ?: response.textOf("StartTime"))?.toLongOrNull()
        val durationSec = (schedNode?.attr("duration") ?: response.textOf("Duration"))?.toLongOrNull()
        return CurrentEventDetails(
            serviceName = serviceName,
            title = eventTitle,
            extendedInfo = extendedInfo,
            startTimeEpochSeconds = startEpoch,
            durationSeconds = durationSec,
        )
    }

    fun parseCurrentEvent(rawXml: String): Pair<String?, String?> {
        val details = parseCurrentEventDetails(rawXml)
        return details.serviceName to details.title
    }

    fun parseListOfChannelLists(rawXml: String): ListOfChannelListsResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetListOfChannelListsResponse")
        val itemNodes = response.findAllDescendants(
            "ResultItemChannelList",
            "ResultItemChannelListView",
            "ChannelList",
            "ResultItem",
        ).ifEmpty {
            response.findFirstDescendant("ResultItemFragment")?.children.orEmpty()
        }

        val lists = itemNodes.mapNotNull { node ->
            val view = node.attr("view", "channelListView", "mediaItemUuid", "uuid", "id")
                ?: node.textOf("View", "ChannelListView", "MediaItemUuid", "Uuid", "Id")
                ?: ""
            val uuid = node.attr("mediaItemUuid", "uuid", "id")
                ?: node.textOf("MediaItemUuid", "Uuid", "Id")
                ?: view
            val rawName = (node.attr("name", "caption", "title", "shortInfo")
                ?: node.textOf("Name", "Caption", "Title", "ShortInfo")
                ?: view)
                .replace("\u00AD", "")
                .trim()
            if (view.isBlank() && uuid.isBlank()) return@mapNotNull null

            val isAvList = view.startsWith("avlist", ignoreCase = true) || rawName == "#3051"
            val friendlyName = when {
                isAvList && (rawName.startsWith("#") || rawName.isBlank() || rawName == view) -> "HDMI & AV-Eingänge"
                rawName.startsWith("#") -> view.ifBlank { rawName }
                else -> rawName
            }
            val inferredMediaType = (node.attr("mediaType", "type") ?: node.textOf("MediaType", "Type").orEmpty())
                .ifBlank {
                    when {
                        isAvList -> "av"
                        view.startsWith("favlist", ignoreCase = true) -> "favorites"
                        view.startsWith("radio", ignoreCase = true) -> "radio"
                        else -> "tv"
                    }
                }

            ChannelListSummary(
                uuid = uuid,
                view = view.ifBlank { uuid },
                name = friendlyName,
                mediaType = inferredMediaType,
                itemCount = (node.attr("items", "count", "totalResults") ?: node.textOf("Items", "Count", "TotalResults"))
                    ?.toIntOrNull(),
            )
        }.sortedBy { summary ->
            when {
                summary.view.startsWith("favlist", ignoreCase = true) -> 0
                summary.view.startsWith("avlist", ignoreCase = true) || summary.mediaType == "av" -> 3
                summary.mediaType.equals("radio", ignoreCase = true) -> 2
                else -> 1
            }
        }

        return ListOfChannelListsResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            lists = lists,
        )
    }

    fun parseMediaItem(rawXml: String, baseHost: String? = null): MediaItemDetails {
        return parseMediaItems(rawXml, baseHost).firstOrNull() ?: MediaItemDetails()
    }

    /**
     * Parst eine oder mehrere Antworten aus `GetMediaItem` (SL320/SL420-Format:
     * `<m:ResultItem>` enthält Geschwisterknoten `<m:MediaItem>` mit Platznummer `<m:Caption>`
     * und `<m:MediaInformation>` mit echtem Sendernamen `<m:ShortInfo>`, `<m:ThumbnailURL>` & `<m:StreamingUrl>`).
     */
    fun parseMediaItems(rawXml: String, baseHost: String? = null): List<MediaItemDetails> {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetMediaItemResponse", "MediaItem")
        val fcid = response.textOf("fcid")?.toLongOrNull()

        // Nur oberste ResultItem-Container wählen, damit MediaItem & MediaInformation zusammen bleiben!
        val itemNodes = response.findAllDescendants(
            "ResultItem",
            "ResultItemChannel",
            "ResultItemDRPlus",
            "ResultItemRecording",
            "ResultItemService",
        ).ifEmpty {
            response.findAllDescendants("MediaItem")
        }.ifEmpty {
            listOf(response)
        }

        return itemNodes.map { node ->
            val rawFields = node.flattenLeafFields()
            val explicitStream = node.attr("streamingUrl", "streamUrl", "httpUrl", "mediaUrl")
                ?: node.textOf("StreamingUrl", "StreamUrl", "HttpUrl", "MediaUrl")
            val resolvedStream = resolveHttpUrl(explicitStream, baseHost)
                ?: rawFields.entries.firstOrNull { (k, v) ->
                    !k.contains("thumb") && !k.contains("logo") && !k.contains("icon") && !k.contains("image") &&
                        (v.startsWith("http://", ignoreCase = true) || v.startsWith("https://", ignoreCase = true))
                }?.value

            val explicitThumb = node.attr("thumbnailUrl", "imageUrl", "logoUrl", "iconUrl", "previewUrl", "pictureUrl")
                ?: node.textOf("ThumbnailUrl", "ThumbnailURL", "ImageUrl", "LogoUrl", "IconUrl", "PreviewUrl", "PictureUrl")
            val resolvedThumb = resolveHttpUrl(explicitThumb, baseHost)
                ?: rawFields.entries.firstOrNull { (k, v) ->
                    (k.contains("thumb") || k.contains("logo") || k.contains("icon") || k.contains("picture") || k.contains("image")) &&
                        v.isNotBlank()
                }?.let { resolveHttpUrl(it.value, baseHost) }

            val rawCaption = (node.attr("caption") ?: node.textOf("Caption")).orEmpty().replace("\u00AD", "").trim()
            val rawShortInfo = (node.attr("shortInfo") ?: node.textOf("ShortInfo")).orEmpty().replace("\u00AD", "").trim()
            val rawTitle = (node.attr("title", "name", "serviceName") ?: node.textOf("Title", "Name", "ServiceName", "ChannelName"))
                .orEmpty().replace("\u00AD", "").trim()
            val captionAsNumber = rawCaption.toIntOrNull()

            // Auf SL320/SL420 ist <m:Caption> oft die reine Programmplatznummer ("1", "2", "4")
            // und <m:ShortInfo> der eigentliche Sender-/Gerätename ("Das Erste HD", "Blu-Ray Player")!
            val resolvedTitle = when {
                rawTitle.isNotBlank() && rawTitle.toIntOrNull() == null -> rawTitle
                rawShortInfo.isNotBlank() -> rawShortInfo
                rawCaption.isNotBlank() && captionAsNumber == null -> rawCaption
                rawCaption.isNotBlank() -> rawCaption
                else -> ""
            }
            val channelName = (node.attr("channelName", "serviceName", "stationName")
                ?: node.textOf("ChannelName", "ServiceName", "StationName")
                ?: rawShortInfo)
                .replace("\u00AD", "")
                .trim()
            val channelNumber = (
                node.attr("userChannelNumber", "channelNumber", "number", "lcn")
                    ?: node.textOf("UserChannelNumber", "ChannelNumber", "Number", "Lcn")
                )?.toIntOrNull() ?: captionAsNumber
            val locator = node.attr("locator", "channelLocator", "mediaLocator")
                ?: node.textOf("Locator", "ChannelLocator", "MediaLocator")
                ?: ""
            val uuid = node.attr("mediaItemUuid", "uuid", "id")
                ?: node.textOf("MediaItemUuid", "Uuid", "Id")
                ?: ""

            MediaItemDetails(
                fcid = fcid,
                uuid = uuid,
                title = resolvedTitle,
                shortInfo = rawShortInfo,
                channelName = channelName,
                channelNumber = channelNumber,
                locator = locator,
                streamingUrl = resolvedStream,
                thumbnailUrl = resolvedThumb,
                mimeType = node.attr("mimeType", "contentType") ?: node.textOf("MimeType", "ContentType"),
                startTime = node.attr("startTime", "start", "date")
                    ?: node.textOf("StartTime", "Start", "Date", "RecordingDate").orEmpty(),
                durationSeconds = parseDurationSeconds(
                    node.attr("duration", "durationSeconds")
                        ?: node.textOf("Duration", "DurationSeconds", "Length"),
                ),
                resumePosMs = (node.attr("resumePos") ?: node.textOf("ResumePos"))?.toLongOrNull()?.takeIf { it > 0L },
                description = (
                    node.textOf("LongDescription")
                        ?: node.textOf("LongInfo")
                        ?: node.textOf("Description")
                        ?: node.textOf("Subtitle")
                        ?: node.textOf("ShortInfo")
                    ).orEmpty(),
                rawFields = rawFields,
            )
        }
    }

    fun parseEpg(rawXml: String, baseHost: String? = null): EpgResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(
            root,
            "GetEventListResponse",
            "GetEpgResponse",
            "GetMediaEventResponse",
            "GetCurrentEventResponse",
            "GetNextEventResponse",
        )
        val fcid = response.textOf("fcid")?.toLongOrNull()
        val fragmentNode = response.findFirstDescendant("ResultItemFragment", "EpgList", "EventList")

        val responseLocator = response.textOf("Locator", "ItemLocator").orEmpty()
        val eventNodes = response.findAllDescendants(
            "ResultItemEvent",
            "ResultItemEpg",
            "MediaEvent",
            "LiveEvent",
            "Event",
            "ResultItemReference",
            "ResultItem",
        ).ifEmpty {
            fragmentNode?.children.orEmpty()
        }.ifEmpty {
            // Einzel-Event (z. B. GetCurrentEventResponse / GetNextEventResponse / GetMediaEventResponse)
            if (response.textOf("Name", "Title", "Caption", "ShortInfo", "EventTitle", "ExtendedInfo") != null) {
                listOf(response)
            } else {
                emptyList()
            }
        }

        val nowEpoch = System.currentTimeMillis() / 1000L
        val events = eventNodes.mapNotNull { node ->
            val uuid = node.attr("mediaEventUuid", "eventUuid", "uuid", "id")
                ?: node.textOf("MediaEventUuid", "EventUuid", "Uuid", "Id")
                ?: ""
            val title = node.attr("name", "title", "caption", "eventTitle")
                ?: node.textOf("Name", "Title", "Caption", "EventTitle", "ShortInfo")
                ?: ""
            val shortInfo = node.attr("shortInfo", "shortText", "subtitle")
                ?: node.textOf("ShortInfo", "ShortText", "Subtitle")
                ?: ""
            val description = node.textOf("ExtendedInfo", "LongInfo", "LongText", "Description", "ShortText")
                ?: shortInfo
            val channelName = node.attr("serviceName", "channelName", "stationName")
                ?: node.textOf("ServiceName", "ChannelName", "StationName")
                ?: ""
            val channelUuid = node.attr("mediaItemUuid", "channelUuid", "ancestorUuid")
                ?: node.textOf("MediaItemUuid", "ChannelUuid", "AncestorUuid")
                ?: ""
            val locator = node.attr("locator", "itemLocator", "channelLocator")
                ?: node.textOf("Locator", "ItemLocator", "ChannelLocator")
                ?: responseLocator
            if (title.isBlank() && uuid.isBlank() && shortInfo.isBlank()) return@mapNotNull null

            val scheduledNode = node.findFirstDescendant("ScheduledTime")
            val startRaw = scheduledNode?.attr("startTime", "start", "begin")
                ?: node.attr("startTime", "start", "begin", "startTimeUtc")
                ?: node.textOf("StartTime", "Start", "Begin", "StartTimeUtc")
                ?: ""
            val endRaw = scheduledNode?.attr("endTime", "end", "stop")
                ?: node.attr("endTime", "end", "stop", "endTimeUtc")
                ?: node.textOf("EndTime", "End", "Stop", "EndTimeUtc")
                ?: ""
            val rawDuration = (scheduledNode?.attr("duration", "durationSeconds")
                ?: node.attr("duration", "durationSeconds")
                ?: node.textOf("Duration", "DurationSeconds"))
                ?.toLongOrNull()
            // SL420 liefert auf HDMI-/AV-Eingängen uninitialisierte uint32-Werte (z. B. 3002735356)
            val startEpoch = startRaw.toLongOrNull()?.takeIf { it in 946_684_800L..2_524_608_000L }
            val duration = rawDuration?.takeIf { it in 1L..(86_400L * 7L) }
            val endEpoch = endRaw.toLongOrNull()?.takeIf { it in 946_684_800L..2_524_608_000L }
                ?: if (startEpoch != null && duration != null) startEpoch + duration else null
            val isCurrent = startEpoch != null && endEpoch != null && nowEpoch in startEpoch..endEpoch
            val thumbRaw = node.attr("thumbnailUrl", "logoUrl", "pictureUrl")
                ?: node.textOf("ThumbnailUrl", "ThumbnailURL", "LogoUrl", "PictureUrl")

            EpgEventItem(
                uuid = uuid,
                title = title.ifBlank { shortInfo.ifBlank { uuid } },
                shortInfo = shortInfo,
                description = description,
                channelName = channelName,
                channelUuid = channelUuid,
                locator = locator,
                startTimeEpochSeconds = startEpoch,
                endTimeEpochSeconds = endEpoch,
                startTimeRaw = if (startEpoch != null) startRaw else "",
                endTimeRaw = if (endEpoch != null) endRaw else "",
                durationSeconds = duration ?: if (startEpoch != null && endEpoch != null && endEpoch > startEpoch) endEpoch - startEpoch else null,
                thumbnailUrl = resolveHttpUrl(thumbRaw, baseHost),
                isCurrent = isCurrent,
            )
        }

        return EpgResult(
            fcid = fcid,
            totalResults = (fragmentNode?.attr("totalResults") ?: response.textOf("TotalResults", "TotalCount"))?.toIntOrNull(),
            events = events,
        )
    }

    fun parseChannelList(rawXml: String, baseHost: String? = null): ChannelListResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetChannelListResponse")
        val fragmentNode = response.findFirstDescendant("ResultItemFragment")

        val explicitItems = response.findAllDescendants(
            "ResultItemChannel",
            "ResultItemReference",
            "ResultItemService",
            "Channel",
            "Service",
            "ResultItem",
        )
        val itemNodes = explicitItems.ifEmpty {
            fragmentNode?.children.orEmpty()
        }.ifEmpty {
            response.children.flatMap { child ->
                if (child.localName.startsWith("resultitem")) listOf(child) else child.children.filter { it.localName.startsWith("resultitem") }
            }
        }

        val items = itemNodes.mapNotNull { node ->
            val caption = node.attr("caption", "name", "title", "serviceName", "shortInfo")
                ?: node.textOf("Caption", "Name", "ServiceName", "Title", "ShortInfo")
                ?: ""
            val locator = node.attr("locator", "channelLocator", "url")
                ?: node.textOf("Locator", "ChannelLocator", "Url")
                ?: ""
            val uuid = node.attr("mediaItemUuid", "uuid", "id")
                ?: node.textOf("MediaItemUuid", "Uuid", "Id")
                ?: ""
            if (caption.isEmpty() && locator.isEmpty() && uuid.isEmpty()) {
                return@mapNotNull null
            }
            val number = (
                node.attr("userChannelNumber", "channelNumber", "number", "lcn", "index")
                    ?: node.textOf("UserChannelNumber", "ChannelNumber", "Number", "Lcn", "Index")
                )?.toIntOrNull()
            val mediaType = node.attr("mediaType", "type")
                ?: node.textOf("MediaType", "Type")
                ?: ""
            val streamRaw = node.attr("streamingUrl", "streamUrl", "httpUrl")
                ?: node.textOf("StreamingUrl", "StreamUrl", "HttpUrl")
            val thumbRaw = node.attr("thumbnailUrl", "logoUrl", "iconUrl", "previewUrl", "pictureUrl")
                ?: node.textOf("ThumbnailUrl", "ThumbnailURL", "LogoUrl", "IconUrl", "PreviewUrl", "PictureUrl")
            ChannelItem(
                uuid = uuid,
                caption = caption.ifBlank { uuid },
                channelNumber = number,
                locator = locator,
                streamingUrl = resolveHttpUrl(streamRaw, baseHost),
                thumbnailUrl = resolveHttpUrl(thumbRaw, baseHost),
                mediaType = mediaType,
                attributes = node.attributes,
            )
        }

        return ChannelListResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            sequenceNumber = (fragmentNode?.attr("sequenceNumber") ?: response.textOf("SequenceNumber"))?.toLongOrNull(),
            totalResults = (fragmentNode?.attr("totalResults") ?: response.textOf("TotalResults", "TotalCount"))?.toIntOrNull(),
            hash = fragmentNode?.attr("hash") ?: response.textOf("Hash", "ChannelListHash"),
            items = items,
        )
    }

    fun parseZapToMedia(rawXml: String): ZapToMediaResult {
        if (rawXml.isBlank()) {
            return ZapToMediaResult(success = false)
        }
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "ZapToMediaResponse")
        val fcid = response.textOf("fcid")?.toLongOrNull()
        val resultCode = response.textOf("Result", "ResultCode", "Status")
        // Auf SL420 bedeutet ein komplett leeres <m:ZapToMediaResponse/> (ohne fcid & ohne Result)
        // eine abgelaufene ClientId-Session (z. B. nach TV-Neustart) oder abgelehnten Locator!
        val isEmptyRejection = fcid == null && resultCode == null && response.children.isEmpty()
        val success = !isEmptyRejection && (
            resultCode == null ||
                resultCode.lowercase(Locale.ROOT) !in setOf("error", "failed", "denied", "false", "-1")
            )
        return ZapToMediaResult(
            fcid = fcid,
            resultCode = resultCode,
            success = success,
        )
    }

    /**
     * Parst `GetVolume` (Singular) sowie `GetVolumes` (Plural).
     * Kap. 9.20: Im Beispiel schließt `GetVolumesResponse` fälschlicherweise mit
     * `</m:GetSettingsResponse>` — wird durch `sanitizeLoeweXml` vorab repariert.
     */
    fun parseVolumes(rawXml: String): VolumesResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(
            root,
            "GetVolumeResponse",
            "GetVolumesResponse",
            "GetSettingsResponse",
        )

        val volumeNodes = response.findAllDescendants("VolumeItem", "Volume", "AudioChannel")
        val channels = mutableListOf<VolumeChannel>()

        for (node in volumeNodes) {
            val rawValue = (node.attr("value", "level") ?: node.textOf("Value", "Level") ?: node.text)
                .toIntOrNull()
            val value = rawValue?.let { normalizeLoeweVolume(it) }
            val muted = parseFlexibleBoolean(node.attr("mute", "muted") ?: node.textOf("Mute", "Muted"))
            if (value != null || muted != null) {
                val id = node.attr("id", "name", "type", "channel")
                    ?: node.textOf("Id", "Name", "Type", "Channel")
                    ?: if (channels.isEmpty()) "master" else "channel_${channels.size}"
                channels.add(
                    VolumeChannel(
                        id = id,
                        value = value ?: 0,
                        min = (node.attr("min") ?: node.textOf("Min"))?.toIntOrNull() ?: 0,
                        max = (node.attr("max") ?: node.textOf("Max"))?.toIntOrNull() ?: 99,
                        muted = muted ?: false,
                    ),
                )
            }
        }

        val topLevelMute = parseFlexibleBoolean(response.textOf("Mute", "Muted"))
        val master = channels.firstOrNull { it.id.equals("master", ignoreCase = true) } ?: channels.firstOrNull()
        val masterVolume = master?.value
            ?: response.textOf("Value", "MasterVolume", "Volume")?.toIntOrNull()?.let { normalizeLoeweVolume(it) }
        val isMuted = topLevelMute ?: master?.muted

        return VolumesResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            masterVolume = masterVolume,
            isMuted = isMuted,
            channels = channels,
        )
    }

    fun parseMute(rawXml: String): Boolean? {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetMuteResponse", "SetMuteResponse", "MuteResponse")
        val raw = response.textOf("Value", "Mute", "Muted", "CurrentMute") ?: return null
        return parseFlexibleBoolean(raw) ?: raw.trim().toIntOrNull()?.let { it != 0 }
    }

    fun parseDRPlusArchive(rawXml: String, baseHost: String? = null): DRPlusArchiveResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetDRPlusArchiveResponse", "GetDRPlusResponse")
        val fragmentNode = response.findFirstDescendant("ResultItemDRPlusFragment", "ResultItemFragment")
        val itemNodes = response.findAllDescendants(
            "ResultItemDRPlus",
            "ResultItemRecording",
            "ResultItemReference",
            "ResultItem",
            "Recording",
        ).ifEmpty {
            fragmentNode?.children.orEmpty()
        }

        val items = itemNodes.mapNotNull { node ->
            val mediaItemNode = node.findFirstDescendant("MediaItemDRPlus", "MediaItem")
            val itemInfoClass = (mediaItemNode?.attr("itemInfoClass") ?: node.attr("itemInfoClass")).orEmpty()
            val isFolderNode = itemInfoClass.contains("container", ignoreCase = true) ||
                itemInfoClass.contains("folder", ignoreCase = true)

            val caption = (node.attr("caption", "title", "name")
                ?: node.textOf("Title", "Caption", "Name")
                ?: "").replace("\u00AD", "").trim()
            val uuid = node.attr("uuid", "id") ?: node.textOf("Uuid", "Id") ?: ""
            val locator = node.attr("locator", "url") ?: node.textOf("Locator", "Url") ?: ""
            if (caption.isEmpty() && uuid.isEmpty() && locator.isEmpty()) {
                return@mapNotNull null
            }
            val folder = (node.attr("folder", "folderName", "path")
                ?: node.textOf("Folder", "FolderName", "Path")
                ?: "").replace("\u00AD", "").trim().trim('/')
            val subtitle = (node.attr("subtitle") ?: node.textOf("Subtitle") ?: "")
                .replace("\u00AD", "").trim()
            val streamRaw = node.attr("streamingUrl", "streamUrl", "httpUrl")
                ?: node.textOf("StreamingUrl", "StreamUrl", "HttpUrl")
            val thumbRaw = node.attr("imageUrl", "thumbnailUrl", "previewUrl", "logoUrl", "iconUrl", "pictureUrl")
                ?: node.textOf("ImageUrl", "ThumbnailUrl", "ThumbnailURL", "PreviewUrl", "LogoUrl", "IconUrl", "PictureUrl")
            val rawStartTime = node.attr("startTime", "start", "date")
                ?: node.textOf("StartTime", "Start", "Date", "RecordingDate")
                ?: ""

            DRPlusItem(
                uuid = uuid.ifBlank { node.attr("mediaItemUuid") ?: node.textOf("MediaItemUuid").orEmpty() },
                ancestorUuid = node.attr("ancestorUuid", "sourceAncestorUuid", "sourceAnchestorUuid")
                    ?: node.textOf("AncestorUuid", "SourceAncestorUuid", "SourceAnchestorUuid")
                    ?: "",
                folder = folder,
                isFolder = isFolderNode,
                caption = caption,
                subtitle = subtitle,
                channelName = (node.attr("channelName", "serviceName")
                    ?: node.textOf("ServiceName", "ChannelName", "Station")
                    ?: "").replace("\u00AD", "").trim(),
                locator = locator,
                streamingUrl = resolveHttpUrl(streamRaw, baseHost),
                thumbnailUrl = resolveHttpUrl(thumbRaw, baseHost),
                startTime = formatDrPlusStartTime(rawStartTime),
                durationSeconds = parseDurationSeconds(
                    node.attr("duration", "durationSeconds")
                        ?: node.textOf("Duration", "DurationSeconds", "Length"),
                ),
                resumePosMs = (node.attr("resumePos") ?: node.textOf("ResumePos"))?.toLongOrNull()?.takeIf { it > 0L },
                description = (
                    node.textOf("LongDescription")
                        ?: node.textOf("LongInfo")
                        ?: node.textOf("Description")
                        ?: node.textOf("ShortInfo")
                        ?: node.textOf("Subtitle")
                    ).orEmpty(),
                isProtected = parseFlexibleBoolean(
                    node.attr("protected", "locked") ?: node.textOf("Protected", "Locked"),
                ) ?: false,
                isSeen = parseFlexibleBoolean(
                    node.attr("seen", "viewed") ?: node.textOf("Seen", "Viewed"),
                ) ?: false,
                rawFields = node.flattenLeafFields(),
            )
        }

        return DRPlusArchiveResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            sequenceNumber = (fragmentNode?.attr("sequenceNumber") ?: response.textOf("SequenceNumber"))?.toLongOrNull(),
            totalResults = (fragmentNode?.attr("totalResults") ?: response.textOf("TotalResults", "TotalCount"))?.toIntOrNull(),
            hash = fragmentNode?.attr("hash") ?: response.textOf("Hash", "DRPlusArchiveHash"),
            items = items,
        )
    }

    /**
     * Parst `GetTimerList`.
     * Unterstützt sowohl das reale SL320/SL420-Format (`<ResultTimerListFragment><ResultTimerList>`
     * mit `EntryUuid`, `EntryTitle`, `SourceName`, `SourceNo`, `Start`, `End`, `RecordingType`, `Attributes`)
     * als auch die Spec-9.13.1-Fallstricke (`GetGetTimerListResponse`, `Result TimerList`, `SourceAnchestorUuid`).
     */
    fun parseTimerList(rawXml: String): TimerListResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(
            root,
            "GetTimerListResponse",
            "GetGetTimerListResponse",
        )
        val fragment = response.findFirstDescendant("ResultTimerListFragment", "ResultItemFragment")
        val sl420Entries = (fragment ?: response).findAllDescendants("ResultTimerList")
            .filter { node ->
                node.textOf("EntryUuid", "EntryTitle", "SourceName", "Start", "End") != null
            }

        val itemNodes = if (sl420Entries.isNotEmpty()) {
            sl420Entries
        } else {
            val listContainer = response.findFirstDescendant("ResultTimerList", "ResultItemFragment") ?: response
            listContainer.findAllDescendants(
                "ResultItemTimer",
                "TimerEntry",
                "Timer",
                "ResultItem",
            )
        }

        val items = itemNodes.mapNotNull { node ->
            val uuid = node.attr("uuid", "id", "entryUuid")
                ?: node.textOf("EntryUuid", "Uuid", "TimerUuid", "Id")
                ?: ""
            val title = node.attr("title", "caption", "name", "entryTitle")
                ?: node.textOf("EntryTitle", "Title", "Caption", "Name")
                ?: ""
            val locator = node.attr("locator", "sourceLocator")
                ?: node.textOf("Locator", "SourceLocator", "SourceUri", "SourceUuid")
                ?: ""
            val startRaw = node.attr("start", "startTime")
                ?: node.textOf("Start", "StartTime", "BeginTime")
                ?: ""
            val endRaw = node.attr("end", "endTime")
                ?: node.textOf("End", "EndTime", "StopTime")
                ?: ""

            if (uuid.isEmpty() && title.isEmpty() && locator.isEmpty() && startRaw.isEmpty()) {
                return@mapNotNull null
            }

            val attrsInt = (node.attr("attributes") ?: node.textOf("Attributes"))?.toIntOrNull() ?: 0
            val rawRecType = node.attr("recordingType", "type")
                ?: node.textOf("RecordingType", "Type", "RecType")
                ?: ""
            val recTypeLabel = decodeTimerRecordingType(rawRecType)

            TimerItem(
                uuid = uuid,
                // Akzeptiert sowohl korrekte Schreibweise als auch den Spec-Tippfehler "SourceAnchestorUuid"
                sourceAncestorUuid = node.attr("sourceAncestorUuid", "sourceAnchestorUuid", "ancestorUuid")
                    ?: node.textOf("SourceAncestorUuid", "SourceAnchestorUuid", "AncestorUuid")
                    ?: "",
                title = title,
                channelName = node.attr("channelName", "serviceName", "sourceName")
                    ?: node.textOf("SourceName", "ChannelName", "ServiceName", "Station")
                    ?: "",
                channelNumber = node.attr("sourceNo") ?: node.textOf("SourceNo") ?: "",
                locator = locator,
                startTimeEpochSeconds = startRaw.toLongOrNull(),
                endTimeEpochSeconds = endRaw.toLongOrNull(),
                startTimeRaw = startRaw,
                endTimeRaw = endRaw,
                recordingType = recTypeLabel,
                attributes = attrsInt,
                state = node.attr("state", "status") ?: node.textOf("State", "Status") ?: "",
                rawFields = node.flattenLeafFields(),
            )
        }.sortedBy { it.startTimeEpochSeconds ?: Long.MAX_VALUE }

        return TimerListResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            sequenceNumber = (fragment?.attr("sequenceNumber") ?: response.textOf("SequenceNumber"))?.toLongOrNull(),
            totalResults = (fragment?.attr("totalResults") ?: response.textOf("TotalResults", "TotalCount"))?.toIntOrNull()
                ?: items.size,
            hash = fragment?.attr("hash") ?: response.textOf("Hash", "TimerListHash"),
            items = items,
        )
    }

    /**
     * Parst `CreateIteratorResponse` über die lokale SL420-EPG-Tabelle `de.loewe.sl2.epg` (Kap. 9.22.1).
     * Erwartete Spaltenreihenfolge: `(2003=EventId, 2004=Title, 2005=Description, 2007=Start, 2008=End)`.
     */
    fun parseEpgIteratorRows(
        rawXml: String,
        channelName: String,
        channelUuid: String,
        locator: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
    ): EpgResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "CreateIteratorResponse")
        val rowsNode = response.findFirstDescendant("Rows")
        val total = rowsNode?.attr("totalResults")?.toIntOrNull()
        val rowNodes = rowsNode?.findAllDescendants("Row").orEmpty()

        val events = rowNodes.mapNotNull { row ->
            val values = row.children.filter { it.localName == "v" }.map { it.text.trim() }
            if (values.size < 5) return@mapNotNull null
            val eventId = values[0]
            val title = values[1]
            val desc = values[2]
            val startTs = values[3].toLongOrNull() ?: return@mapNotNull null
            val endTs = values[4].toLongOrNull() ?: return@mapNotNull null
            if (title.isBlank() || endTs <= startTs) return@mapNotNull null

            val isCurrent = nowEpochSec in startTs until endTs
            EpgEventItem(
                uuid = eventId.ifBlank { "${channelUuid}_$startTs" },
                title = title,
                shortInfo = desc,
                description = desc,
                channelName = channelName,
                channelUuid = channelUuid,
                locator = locator,
                startTimeEpochSeconds = startTs,
                endTimeEpochSeconds = endTs,
                startTimeRaw = startTs.toString(),
                endTimeRaw = endTs.toString(),
                durationSeconds = (endTs - startTs).coerceAtLeast(0L),
                isCurrent = isCurrent,
                source = "TV-EPG",
            )
        }

        return EpgResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            totalResults = total ?: events.size,
            events = events,
        )
    }

    private fun decodeTimerRecordingType(raw: String): String {
        val num = raw.trim().toIntOrNull() ?: return raw
        // Exakte Bitmaske nach Loewe Remote API Spec v1.0.47 Kap. 9.13.1 (S. 51)
        return when {
            (num and 0x100) != 0 -> "Multiroom"
            (num and 0x80) != 0 -> "Kopieren"
            (num and 0x40) != 0 -> "Entschlüsseln"
            (num and 0x20) != 0 -> "Erinnerung"
            (num and 0x10) != 0 -> "Serie"
            (num and 0x08) != 0 -> "Wöchentlich"
            (num and 0x04) != 0 -> "Täglich"
            (num and 0x02) != 0 -> "Mo–Fr"
            num == 1 || (num and 0x01) != 0 -> "Einmalig"
            else -> raw
        }
    }

    fun parseProgramTimer(rawXml: String): ProgramTimerResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "ProgramTimerResponse")
        val fcid = response.textOf("fcid")?.toLongOrNull()
        val timerUuid = response.textOf("TimerUuid", "Uuid")
        val status = response.textOf("Status", "Result", "ResultCode", "ProgrammingResult").orEmpty()
        val conflictMsg = response.textOf("ConflictMessage", "Conflict", "Reason")
        val isEmptyRejection = fcid == null && timerUuid.isNullOrBlank() && status.isBlank() && response.children.isEmpty()
        val hasConflict = !conflictMsg.isNullOrBlank() ||
            status.contains("conflict", ignoreCase = true) ||
            status.contains("overlap", ignoreCase = true) ||
            status.contains("failed", ignoreCase = true)

        return ProgramTimerResult(
            fcid = fcid,
            timerUuid = timerUuid,
            status = status,
            acknowledged = !isEmptyRejection,
            hasConflict = hasConflict,
            conflictMessage = conflictMsg,
            delayedNote = true,
        )
    }

    /**
     * Parst `GetSettings` (Kap. 9.19, S. 62–64).
     * Unterstützt sowohl das reale SL3xx/SL4xx-Format (direkte Kind-Elemente wie `<m:WolEnable>1</m:WolEnable>`,
     * `<m:WolInteractive>0</m:WolInteractive>`, `<m:RemoterecEmailAddress>...</m:RemoterecEmailAddress>`)
     * als auch generische `<Setting id="..." value="..." flag="..."/>`-Knoten inkl. Flag-Quirk `10 (disabled)`.
     */
    fun parseSettings(rawXml: String): SettingsResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetSettingsResponse", "SetSettingResponse")
        val settingNodes = response.findAllDescendants("Setting", "ResultItemSetting", "Item")
        val parsedList = mutableListOf<LoeweSetting>()
        val seenIds = HashSet<String>()

        for (node in settingNodes) {
            val id = node.attr("id", "name", "key") ?: node.textOf("Id", "Name", "Key") ?: continue
            val value = node.attr("value") ?: node.textOf("Value") ?: node.text
            val rawFlag = node.attr("flag", "flags", "enabled")
                ?: node.textOf("Flag", "Flags", "Enabled")
            if (seenIds.add(id.lowercase(Locale.ROOT))) {
                parsedList += LoeweSetting(
                    id = id,
                    value = value.trim(),
                    enabledFlag = parseLoeweSettingFlag(rawFlag),
                    rawFlag = rawFlag,
                )
            }
        }

        // Direkte Kind-Elemente von GetSettingsResponse (echtes SL3xx/SL4xx-Format laut Spec S. 63)
        val ignoredTags = setOf("fcid", "clientid", "result", "settings", "setting", "resultitemsetting", "item")
        for (child in response.children) {
            if (child.localName in ignoredTags || child.children.isNotEmpty()) continue
            val rawName = child.rawName.substringAfter(':')
            if (seenIds.add(child.localName)) {
                val trimmed = child.text.trim()
                parsedList += LoeweSetting(
                    id = rawName,
                    value = trimmed,
                    enabledFlag = parseLoeweSettingFlag(trimmed),
                )
            }
        }

        return SettingsResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            settings = parsedList,
        )
    }

    /**
     * Parst `GetVolumes` (Storage-/Medien-Volumes, Kap. 9.20, S. 64–65).
     */
    fun parseStorageVolumes(rawXml: String): List<LoeweStorageVolume> {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetVolumesResponse", "GetSettingsResponse")
        val nodes = response.findAllDescendants("ResultVolume", "Volume")
        return nodes.mapNotNull { node ->
            val id = (node.textOf("Id") ?: node.attr("id")).orEmpty().trim()
            if (id.isBlank()) return@mapNotNull null
            val name = (node.textOf("Name") ?: node.attr("name")).orEmpty().trim()
            val purpose = (node.textOf("Purpose") ?: node.attr("purpose"))?.trim()?.let { raw ->
                if (raw.startsWith("0x", ignoreCase = true)) raw.drop(2).toLongOrNull(16) else raw.toLongOrNull()
            } ?: 0L
            LoeweStorageVolume(id = id, rawName = name, purposeMask = purpose)
        }
    }

    /**
     * Parst `GetFeature` (Feature-Upgrade-Status, Kap. 9.18, S. 60–61).
     */
    fun parseFeatureStatus(rawXml: String, requestedName: String): LoeweFeatureStatus {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetFeatureResponse")
        val name = response.textOf("Name")?.trim().takeUnless { it.isNullOrBlank() } ?: requestedName
        val status = response.textOf("Status")?.trim().orEmpty()
        return LoeweFeatureStatus(name = name, status = status)
    }

    /**
     * Parst `GetParentalLock` (Kindersicherung, Kap. 9.21.2, S. 67).
     */
    fun parseParentalLock(rawXml: String): LoeweParentalLockStatus {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetParentalLockResponse")
        return LoeweParentalLockStatus(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            lockAll = parseFlexibleBoolean(response.textOf("lockAll")) ?: false,
            lockAllDaily = parseFlexibleBoolean(response.textOf("lockAllDaily")) ?: false,
            lockAllDailyStartSeconds = response.textOf("lockAllDailyStart")?.toIntOrNull() ?: 0,
            lockAllDailyEndSeconds = response.textOf("lockAllDailyEnd")?.toIntOrNull() ?: 0,
            lockAgeRelated = parseFlexibleBoolean(response.textOf("lockAgeRelated")) ?: false,
            lockAge = response.textOf("lockAge")?.toIntOrNull() ?: 18,
        )
    }

    /**
     * Parst `SetActionField` (OSD-Nachricht am TV, Kap. 9.17.1, S. 59).
     */
    fun parseSetActionField(rawXml: String): LoeweOsdMessageResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "SetActionFieldResponse")
        val result = response.textOf("Result")?.trim().orEmpty()
        val requestId = response.textOf("RequestId")?.trim()?.takeIf { it.isNotBlank() && it != "-1" }
        val ok = result.equals("OK", ignoreCase = true) || result == "0" || requestId != null
        return LoeweOsdMessageResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            result = result,
            requestId = requestId,
            success = ok,
        )
    }

    /**
     * Parst `GetActionField` (Rückmeldung einer OSD-Nachricht, Kap. 9.17.2, S. 59–60).
     */
    fun parseGetActionField(rawXml: String): LoeweOsdStatusResult {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetActionFieldResponse")
        return LoeweOsdStatusResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            status = response.textOf("Status")?.trim().orEmpty(),
        )
    }

    /**
     * Parst `GetListOfVirtualLists` (virtuelle Magazin-Senderlisten, Kap. 9.7.11, S. 42).
     */
    fun parseVirtualLists(rawXml: String): List<LoeweVirtualListItem> {
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "GetListOfVirtualListsResponse")
        return response.findAllDescendants("ResultItemChannelList").mapNotNull { node ->
            val view = (node.textOf("View") ?: node.attr("view")).orEmpty().trim()
            val name = (node.textOf("Name") ?: node.attr("name")).orEmpty().trim()
            if (view.isBlank()) return@mapNotNull null
            LoeweVirtualListItem(
                view = view,
                name = name.ifBlank { view },
                totalResults = (node.textOf("TotalResults") ?: node.attr("totalResults"))?.toIntOrNull() ?: 0,
            )
        }
    }

    fun checkKeyInjectionResponse(rawXml: String, fcid: Long, httpStatusCode: Int): KeyInjectionResult {
        if (rawXml.isBlank()) {
            return KeyInjectionResult(
                fcid = fcid,
                acknowledged = httpStatusCode in 200..299,
                rawResponseEmpty = true,
            )
        }
        // Falls der TV einen SOAP Fault zurückliefert, diesen sichtbar weitergeben.
        // SL320/SL420 liefert bei abgelaufener ClientId ein leeres <m:Inject*Response/> ohne <fcid>/<ClientId>.
        var responseElementEmpty = false
        runCatching { parseAndCheckFault(rawXml) }.onSuccess { root ->
            val resp = root.findFirstDescendant("InjectKeyboardKeyResponse", "InjectRCKeyResponse")
            if (resp != null && resp.children.isEmpty() && resp.text.isBlank()) {
                responseElementEmpty = true
            }
        }.onFailure { err ->
            if (err is LoeweSoapFaultException) throw err
        }
        return KeyInjectionResult(
            fcid = fcid,
            acknowledged = httpStatusCode in 200..299 && !responseElementEmpty,
            rawResponseEmpty = responseElementEmpty,
        )
    }

    fun parseExperimentalTimerMutation(rawXml: String, action: String): ExperimentalTimerMutationResult {
        if (rawXml.isBlank()) {
            return ExperimentalTimerMutationResult(
                action = action,
                acceptedByServer = true,
            )
        }
        val root = parseAndCheckFault(rawXml)
        val response = findResponseNode(root, "${action}Response")
        val status = response.textOf("Status", "Result", "ResultCode")
        val accepted = status == null ||
            status.lowercase(Locale.ROOT) !in setOf("error", "failed", "denied", "false", "nyi")
        return ExperimentalTimerMutationResult(
            fcid = response.textOf("fcid")?.toLongOrNull(),
            action = action,
            acceptedByServer = accepted,
            rawStatus = status,
        )
    }

    private fun parseAndCheckFault(rawXml: String): XmlNode {
        val sanitized = LoeweXmlSupport.sanitizeLoeweXml(rawXml)
        val root = LoeweXmlSupport.parseToNode(sanitized)
            ?: throw LoeweXmlParseException("Leere oder ungültige SOAP-XML-Antwort.")
        extractSoapFault(root)?.let { fault ->
            throw LoeweSoapFaultException(fault)
        }
        return root
    }

    private fun extractSoapFault(root: XmlNode): LoeweSoapFault? {
        val faultNode = if (root.localName == "fault") root else root.findFirstDescendant("Fault")
        faultNode ?: return null
        return LoeweSoapFault(
            faultCode = faultNode.textOf("faultcode", "code").orEmpty(),
            faultString = faultNode.textOf("faultstring", "reason", "message").orEmpty(),
            detail = faultNode.textOf("detail"),
        )
    }

    private fun findResponseNode(root: XmlNode, vararg candidateNames: String): XmlNode {
        val body = if (root.localName == "body") root else root.findFirstDescendant("Body")
        val scope = body ?: root
        if (candidateNames.isNotEmpty()) {
            scope.findFirstDescendant(*candidateNames)?.let { return it }
        }
        return scope.children.firstOrNull() ?: scope
    }

    companion object {
        /**
         * Parst Flags aus Kap. 9.19 (`GetSettings`/`SetSetting`).
         * Fängt den bekannten Spec-Tippfehler `10 (disabled)` / `10` als `false` ab.
         */
        fun parseLoeweSettingFlag(rawFlag: String?): Boolean? {
            if (rawFlag.isNullOrBlank()) return null
            val normalized = rawFlag.trim().lowercase(Locale.ROOT)
            return when {
                normalized.contains("disabled") -> false
                normalized.contains("enabled") -> true
                normalized == "10" -> false // Bekannter Spec-Tippfehler in Kap. 9.19 ("10 (disabled)" statt "0")
                normalized in setOf("0", "false", "off", "no") -> false
                normalized in setOf("1", "true", "on", "yes") -> true
                else -> null
            }
        }

        fun parseFlexibleBoolean(raw: String?): Boolean? {
            if (raw.isNullOrBlank()) return null
            return when (raw.trim().lowercase(Locale.ROOT)) {
                "1", "true", "yes", "on", "active", "enabled" -> true
                "0", "false", "no", "off", "inactive", "disabled" -> false
                else -> null
            }
        }

        /**
         * Loewe SL320/SL420 melden `GetVolume` im Faktor 10.000 (z. B. `280000` = Lautstärke `28`).
         */
        fun normalizeLoeweVolume(raw: Int): Int {
            if (raw <= 0) return 0
            return if (raw >= 1_000) {
                (raw / 10_000).coerceIn(0, 100)
            } else {
                raw.coerceIn(0, 100)
            }
        }

        fun resolveHttpUrl(raw: String?, baseHost: String?, defaultPort: Int = LoeweSoapConfig.DEFAULT_PORT): String? {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank()) return null
            if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
                return clean
            }
            if (!baseHost.isNullOrBlank() && (clean.startsWith("/") || clean.contains("."))) {
                val path = if (clean.startsWith("/")) clean else "/$clean"
                return "http://${baseHost.trim()}:$defaultPort$path"
            }
            return null
        }

        /**
         * Parst sowohl Sekunden-Ganzzahlen (`5400`) als auch SL420-Zeitstrings (`01:45:06.000`).
         */
        fun parseDurationSeconds(raw: String?): Long? {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank()) return null
            clean.toLongOrNull()?.let { return it }
            val parts = clean.substringBefore('.').split(':')
            return when (parts.size) {
                3 -> {
                    val h = parts[0].toLongOrNull() ?: return null
                    val m = parts[1].toLongOrNull() ?: return null
                    val s = parts[2].toLongOrNull() ?: return null
                    h * 3600L + m * 60L + s
                }
                2 -> {
                    val m = parts[0].toLongOrNull() ?: return null
                    val s = parts[1].toLongOrNull() ?: return null
                    m * 60L + s
                }
                else -> null
            }
        }

        fun formatDrPlusStartTime(raw: String): String {
            val clean = raw.trim()
            if (clean.isBlank()) return ""
            // ISO-8601 z. B. "2017-06-17T23:44:44+01:00" -> "17.06.2017 · 23:44"
            val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2})").find(clean)
            return if (m != null) {
                "${m.groupValues[3]}.${m.groupValues[2]}.${m.groupValues[1]} · ${m.groupValues[4]}:${m.groupValues[5]}"
            } else {
                clean
            }
        }

        private fun isSyntheticSerial(raw: String): Boolean {
            val lower = raw.trim().lowercase(Locale.ROOT)
            return lower in setOf("mr1", "mr2", "mr3", "ms1", "ms2", "dmr", "dms", "dlna", "upnp", "0", "0000") ||
                lower.matches(Regex("^m[rs]\\d+$")) ||
                lower.matches(Regex("^0+\\d?$")) ||
                lower.matches(Regex("^\\d+\\.\\d+$"))
        }
    }
}
