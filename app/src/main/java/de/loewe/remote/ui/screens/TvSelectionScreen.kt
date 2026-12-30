package de.loewe.remote.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.network.DiscoveredLoeweTv
import de.loewe.remote.data.persistence.LoeweTvProfile
import de.loewe.remote.data.soap.AccessStatus
import de.loewe.remote.data.soap.LoeweChassisCapabilities
import de.loewe.remote.data.soap.LoeweChassisFamily
import de.loewe.remote.data.soap.LoeweModelCatalog
import de.loewe.remote.ui.components.LoeweModelPreviewBox
import de.loewe.remote.ui.components.LoeweBuddyLoadingBar
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420HorizontalScrollableRow
import de.loewe.remote.ui.components.Sl420InfoIconButton
import de.loewe.remote.ui.components.Sl420KeyValueRow
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420RibbonChip
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.components.Sl420Tile
import de.loewe.remote.ui.components.Sl420WakeOnLanBanner
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.state.TvReachabilityInfo
import de.loewe.remote.ui.state.TvReachabilityState
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAmberContainer
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweEmeraldContainer
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweIceBlueContainer
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRedContainer
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver

/**
 * Startseite ganz vorne im SL420-Menü: Auswahl und Verwaltung aller bekannten Loewe TVs
 * anhand ihres Modellnamens (z. B. Loewe Reference 85), Schnellstatus und LAN-Discovery.
 */
@Composable
fun TvSelectionScreen(
    uiState: LoeweRemoteUiState,
    onSelectTv: (String) -> Unit,
    onSaveTvProfile: (name: String, ip: String, existingId: String?, articleNumber: String, serialNumber: String, macAddress: String, chassis: String, mobileRecordingEmail: String, mobileRecordingPin: String, apiId: String) -> Unit,
    onSaveSingleSatTuner: (profileId: String, singleSatTunerOnly: Boolean?) -> Unit = { _, _ -> },
    onDeleteTv: (String) -> Unit,
    onDiscoverTvs: () -> Unit,
    onAddDiscoveredTv: (DiscoveredLoeweTv) -> Unit,
    onSendWakeOnLan: () -> Unit,
    onWakeTv: (String) -> Unit = { onSendWakeOnLan() },
    onRefreshStatus: () -> Unit,
    onOpenRemote: () -> Unit,
    onOpenChannels: () -> Unit,
    onOpenDRPlus: () -> Unit,
    onOpenSettingsConnection: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    onClearError: () -> Unit,
    openActiveTvEditorTrigger: Int = 0,
    modifier: Modifier = Modifier,
) {
    var editingProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    val strings = LocalLoeweStrings.current

    LaunchedEffect(openActiveTvEditorTrigger) {
        if (openActiveTvEditorTrigger > 0) {
            val activeId = uiState.activeTv?.id
            if (activeId != null) {
                editingProfile = activeId
            } else {
                showAddDialog = true
            }
        }
    }

    val profileBeingEdited = editingProfile?.let { id ->
        uiState.settings.tvProfiles.firstOrNull { it.id == id }
    }

    if (showAddDialog || profileBeingEdited != null) {
        val isEditingActive = profileBeingEdited != null && profileBeingEdited.id == uiState.settings.activeTvId
        TvProfileEditorDialog(
            existing = profileBeingEdited,
            allProfiles = uiState.settings.tvProfiles,
            livePrefill = if (isEditingActive) uiState.effectiveDeviceInfo else null,
            onDismiss = {
                showAddDialog = false
                editingProfile = null
            },
            onSaveSingleSatTuner = { mode ->
                profileBeingEdited?.id?.let { id -> onSaveSingleSatTuner(id, mode) }
            },
            onSave = { name, ip, article, serial, mac, chassis, email, pin, apiId ->
                onSaveTvProfile(name, ip, profileBeingEdited?.id, article, serial, mac, chassis, email, pin, apiId)
                showAddDialog = false
                editingProfile = null
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (uiState.isBusy || uiState.isDiscoveringTvs) {
            item(key = "tv_progress") {
                LoeweBuddyLoadingBar(compact = true)
            }
        }

        if (uiState.showWakeOnLanHint) {
            item(key = "tv_wol") {
                Sl420WakeOnLanBanner(
                    macAddress = uiState.deviceData?.macAddress?.ifBlank { uiState.settings.effectiveMacAddress }
                        ?: uiState.settings.effectiveMacAddress,
                    onSendWakeOnLan = onSendWakeOnLan,
                )
            }
        }

        // 1. Bekannte Loewe TVs
        item(key = "known_tvs") {
            Sl420Tile(
                title = "${strings.tvsSavedTitle} (${uiState.settings.tvProfiles.size})",
                subtitle = strings.tvsSavedSubtitle,
                highlighted = uiState.settings.tvProfiles.isEmpty(),
                infoHelp = strings.helpTvManagementTitle to strings.helpTvManagementBody,
            ) {
                if (uiState.settings.tvProfiles.isEmpty()) {
                    Text(
                        text = strings.ui.tvsEmptyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        uiState.settings.tvProfiles.forEach { profile ->
                            val isActive = profile.id == uiState.settings.activeTvId
                            val reachability = uiState.reachabilityFor(profile.id) ?: if (isActive) {
                                when {
                                    uiState.isDrPlusRecordingActive -> TvReachabilityInfo(
                                        state = TvReachabilityState.ONLINE,
                                        label = "● AUFNAHME",
                                    )
                                    uiState.currentStatus?.isPoweredOn == true -> TvReachabilityInfo(
                                        state = TvReachabilityState.ONLINE,
                                        label = uiState.currentStatus.serviceName?.takeIf { it.isNotBlank() } ?: "TV EIN",
                                    )
                                    uiState.currentStatus?.isStandby == true -> TvReachabilityInfo(
                                        state = TvReachabilityState.STANDBY,
                                        label = "STANDBY",
                                    )
                                    uiState.consecutiveTimeouts > 0 -> TvReachabilityInfo(
                                        state = TvReachabilityState.UNREACHABLE,
                                        label = "NICHT ERREICHBAR",
                                    )
                                    else -> null
                                }
                            } else {
                                null
                            }
                            KnownTvCard(
                                profile = profile,
                                isActive = isActive,
                                reachability = reachability,
                                canDelete = uiState.settings.tvProfiles.size > 1,
                                onSelect = { onSelectTv(profile.id) },
                                onWakeOnLan = { onWakeTv(profile.id) },
                                onEdit = { editingProfile = profile.id },
                                onDelete = { onDeleteTv(profile.id) },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = "+ ${strings.tvsAddManual}",
                        onClick = { showAddDialog = true },
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = if (uiState.isDiscoveringTvs) strings.tvsSearchingLan else strings.tvsSearchLan,
                        enabled = !uiState.isDiscoveringTvs,
                        onClick = onDiscoverTvs,
                        modifier = Modifier.weight(1f),
                    )
                }

                val unknownDiscovered = uiState.discoveredTvs.filter { tv ->
                    val normMac = tv.macAddress.trim().lowercase().replace(":", "").replace("-", "")
                    uiState.settings.tvProfiles.none { existing ->
                        val existingMac = existing.macAddress.trim().lowercase().replace(":", "").replace("-", "")
                        existing.ip.trim().equals(tv.ip.trim(), ignoreCase = true) ||
                            (normMac.length == 12 && existingMac == normMac) ||
                            (tv.serialNumber.isNotBlank() && existing.serialNumber.equals(tv.serialNumber, ignoreCase = true))
                    }
                }

                if (unknownDiscovered.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = LoeweGraphite)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = String.format(java.util.Locale.ROOT, strings.ui.tvsNewFoundHeaderFmt, unknownDiscovered.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        unknownDiscovered.forEach { tv ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                                    .background(LoeweGraphite, RoundedCornerShape(0.dp)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tv.suggestedName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = LoewePlatinum,
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                tv.ip,
                                                tv.articleNumber.takeIf { it.isNotBlank() }?.let { "Art. $it" },
                                                tv.serialNumber.takeIf { it.isNotBlank() }?.let { "SN $it" },
                                                tv.swVersion.takeIf { it.isNotBlank() },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LoeweSilver,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Sl420PrimaryButton(
                                        text = strings.ui.tvsAdoptButton,
                                        onClick = { onAddDiscoveredTv(tv) },
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .background(LoeweRibbonWhite.copy(alpha = 0.78f)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Aktiver TV · Schnellzugriff
        uiState.activeTv?.let { active ->
            item(key = "active_tv_quick") {
                Sl420Tile(
                    title = "${strings.tvsActiveDeviceTitle} · ${active.displayName}",
                    trailing = {
                        val activeCaps = LoeweChassisCapabilities.forChassis(active.chassis)
                        val isDlnaOnly = active.isMb180 || !activeCaps.supportsLegacySoapApi
                        val badgeText = when {
                            isDlnaOnly -> "DLNA · ${strings.tvStatusReady}"
                            active.isPaired -> strings.statusPaired
                            else -> strings.pair.uppercase()
                        }
                        val badgeOk = active.isPaired || isDlnaOnly
                        Sl420Badge(
                            text = badgeText,
                            accent = if (badgeOk) LoeweEmerald else LoeweAmber,
                            container = if (badgeOk) LoeweEmeraldContainer else LoeweAmberContainer,
                        )
                    },
                ) {
                    val info = uiState.effectiveDeviceInfo
                    val caps = info.capabilities
                    Sl420KeyValueRow("IP-Adresse", info.ip.ifBlank { "—" })
                    if (info.chassis.isNotBlank()) {
                        Sl420KeyValueRow("Chassis & Umfang", caps.featureSummaryChips.joinToString(" · "))
                    }
                    if (info.swVersion.isNotBlank()) {
                        Sl420KeyValueRow("Software-Version", info.swVersion)
                    }
                    if (info.articleNumber.isNotBlank()) {
                        Sl420KeyValueRow("Artikelnummer", info.articleNumber)
                    }
                    if (info.serialNumber.isNotBlank()) {
                        Sl420KeyValueRow("Seriennummer", info.serialNumber)
                    }
                    if (info.macAddress.isNotBlank()) {
                        Sl420KeyValueRow("MAC-Adresse", info.macAddress)
                    }
                    if (info.networkConnectionType != de.loewe.remote.data.network.TvNetworkConnectionType.UNKNOWN) {
                        Sl420KeyValueRow("Verbindungsart", info.networkConnectionType.displayLabel)
                    }
                    if (!caps.compatibilityNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = caps.compatibilityNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweAmber,
                        )
                    }
                    if (uiState.currentStatus?.serviceName != null) {
                        Sl420KeyValueRow("Aktueller Sender", uiState.currentStatus.serviceName)
                    }
                    if (!uiState.currentStatus?.currentEventTitle.isNullOrBlank()) {
                        Sl420KeyValueRow("Sendung", uiState.currentStatus.currentEventTitle)
                    }

                    if (!active.isPaired && uiState.pairingStatus == AccessStatus.PENDING) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = strings.ui.tvAutoPairingRunning,
                            style = MaterialTheme.typography.labelMedium,
                            color = LoeweAmber,
                        )
                    } else if (!active.isPaired && !active.isMb180 && caps.supportsLegacySoapApi) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Sl420SecondaryButton(
                            text = strings.openSetup,
                            onClick = onOpenSettingsConnection,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KnownTvCard(
    profile: LoeweTvProfile,
    isActive: Boolean,
    reachability: TvReachabilityInfo?,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onWakeOnLan: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val sharp = RoundedCornerShape(0.dp)
    val bandColor = when {
        reachability?.state == TvReachabilityState.WAKING -> LoeweIceBlue
        isActive -> LoeweIceBlue
        else -> LoeweRibbonWhite.copy(alpha = 0.8f)
    }

    val strings = LocalLoeweStrings.current
    val statusBadge: Triple<String, Color, Color> = when (reachability?.state) {
        TvReachabilityState.WAKING -> Triple(
            reachability.label.ifBlank { "WECKT…" },
            LoeweIceBlue,
            LoeweIceBlueContainer,
        )
        TvReachabilityState.ONLINE -> Triple(
            reachability.label.ifBlank { "ONLINE" },
            if (reachability.label.startsWith("●")) LoeweRed else LoeweEmerald,
            if (reachability.label.startsWith("●")) LoeweRedContainer else LoeweEmeraldContainer,
        )
        TvReachabilityState.STANDBY -> Triple(
            reachability.label.ifBlank { "STANDBY" },
            LoeweAmber,
            LoeweAmberContainer,
        )
        TvReachabilityState.UNREACHABLE -> Triple(
            reachability.label.ifBlank { "OFFLINE" },
            LoeweRed,
            LoeweRedContainer,
        )
        else -> {
            val profileCaps = LoeweChassisCapabilities.forChassis(profile.chassis)
            val isDlnaOnly = profile.isMb180 || !profileCaps.supportsLegacySoapApi
            when {
                isActive && isDlnaOnly -> Triple(strings.tvStatusReady, LoeweEmerald, LoeweEmeraldContainer)
                isActive -> Triple("AKTIV", LoeweIceBlue, LoeweIceBlueContainer)
                isDlnaOnly -> Triple(strings.tvStatusReady, LoeweEmerald, LoeweEmeraldContainer)
                profile.isPaired -> Triple(strings.tvStatusReady, LoeweSilver, LoeweAnthracite)
                else -> Triple("NEU", LoeweSilver, LoeweAnthracite)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoeweGraphite, sharp)
            .border(1.dp, if (isActive) LoeweIceBlue.copy(alpha = 0.6f) else LoeweHairline, sharp)
            .clickable(onClick = onSelect),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
            // Kopfzeile: Modellname links, Live-Zustand / WOL-Rückmeldung oben rechts!
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Sl420Badge(
                    text = statusBadge.first,
                    accent = statusBadge.second,
                    container = statusBadge.third,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Hauptreihe: Links stilisiertes TV-Bild (bild-Anleitung), Mitte Infos, Rechts Buttons inkl. WOL
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Links: Stilisiertes Loewe-TV-Linienbild im Stil der bild-/Reference-Anleitungen
                LoeweTvSchematicIllustration(
                    profile = profile,
                    isActive = isActive,
                    isOnline = reachability?.state == TvReachabilityState.ONLINE,
                    isWaking = reachability?.state == TvReachabilityState.WAKING,
                )

                // Mitte: Kompakte Gerätedaten
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = profile.ip.ifBlank { "Keine IP" },
                        style = MaterialTheme.typography.labelMedium,
                        color = LoewePlatinum,
                        maxLines = 1,
                    )
                    val metaLine = listOfNotNull(
                        profile.chassis.takeIf { it.isNotBlank() },
                        profile.articleNumber.takeIf { it.isNotBlank() }?.let { "Art. $it" },
                        profile.serialNumber.takeIf { it.isNotBlank() }?.let { "SN $it" },
                    ).joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = when {
                            profile.isMb180 && profile.macAddress.isNotBlank() ->
                                "${strings.tvMb180DlnaReady} · MAC ${profile.macAddress}"
                            profile.isMb180 -> strings.tvMb180DlnaReady
                            profile.macAddress.isNotBlank() -> "MAC ${profile.macAddress}"
                            profile.isPaired -> strings.statusPaired
                            else -> strings.statusUnpaired
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = LoeweMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Rechts: Kompakte Aktions-Buttons inkl. direktem WOL-Button
                Column(
                    modifier = Modifier.width(86.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    CompactTvActionButton(
                        label = if (reachability?.state == TvReachabilityState.WAKING) "WECKT…" else "WOL",
                        barColor = if (profile.macAddress.isNotBlank()) LoeweAmber else LoeweMuted,
                        onClick = onWakeOnLan,
                    )
                    CompactTvActionButton(
                        label = "EDIT",
                        barColor = LoeweRibbonWhite.copy(alpha = 0.78f),
                        onClick = onEdit,
                    )
                    if (canDelete) {
                        val cardStrings = LocalLoeweStrings.current
                        CompactTvActionButton(
                            label = cardStrings.delete.uppercase(),
                            barColor = LoeweRed,
                            onClick = onDelete,
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isActive) 3.dp else 2.dp)
                .background(bandColor),
        )
    }
}

@Composable
private fun CompactTvActionButton(
    label: String,
    barColor: Color,
    onClick: () -> Unit,
) {
    val sharp = RoundedCornerShape(0.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, sharp)
            .border(1.dp, LoeweHairline, sharp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
            ),
            color = LoewePlatinum,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(barColor),
        )
    }
}

/**
 * Stilisierte, feine Linien-Illustration für die TV-Übersicht:
 * - **bild**: schwebendes OLED-Panel + schmale Soundbar + zentrales Loewe-Auge
 * - **Reference**: Vollrahmen + untere Akustik-Stoffleiste + zentrales Loewe-Auge
 * - **MB180 / Generisch**: schlichter, klassischer Flachbild-TV ohne Loewe-Auge mit dezentem Tischfuß & Eck-LED.
 */
@Composable
private fun LoeweTvSchematicIllustration(
    profile: LoeweTvProfile,
    isActive: Boolean,
    isOnline: Boolean,
    isWaking: Boolean,
    modifier: Modifier = Modifier,
) {
    LoeweModelPreviewBox(
        modelName = profile.modelName.ifBlank { profile.displayName },
        chassis = profile.chassis,
        fallbackDisplayName = profile.displayName,
        isActive = isActive,
        isOnline = isOnline,
        isWaking = isWaking,
        modifier = modifier.size(width = 72.dp, height = 56.dp),
    )
}

@Composable
private fun TvProfileEditorDialog(
    existing: LoeweTvProfile?,
    allProfiles: List<LoeweTvProfile> = emptyList(),
    livePrefill: de.loewe.remote.ui.state.EffectiveDeviceInfo? = null,
    onDismiss: () -> Unit,
    onSaveSingleSatTuner: (Boolean?) -> Unit = {},
    onSave: (
        name: String,
        ip: String,
        articleNumber: String,
        serialNumber: String,
        macAddress: String,
        chassis: String,
        mobileRecordingEmail: String,
        mobileRecordingPin: String,
        apiId: String,
    ) -> Unit,
) {
    val initArticle = existing?.articleNumber?.ifBlank { null } ?: livePrefill?.articleNumber.orEmpty()
    val initSerial = existing?.serialNumber?.ifBlank { null } ?: livePrefill?.serialNumber.orEmpty()
    val initMac = existing?.macAddress?.ifBlank { null } ?: livePrefill?.macAddress.orEmpty()
    val initChassis = existing?.chassis?.ifBlank { null } ?: livePrefill?.chassis.orEmpty()
    var name by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.displayName ?: "")
    }
    var ip by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.ip ?: "")
    }
    var chassis by rememberSaveable(existing?.id, initChassis) {
        mutableStateOf(initChassis)
    }
    var macAddress by rememberSaveable(existing?.id, initMac) {
        mutableStateOf(initMac)
    }
    var articleNumber by rememberSaveable(existing?.id, initArticle) {
        mutableStateOf(initArticle)
    }
    var serialNumber by rememberSaveable(existing?.id, initSerial) {
        mutableStateOf(initSerial)
    }
    var mobileEmail by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.mobileRecordingEmail ?: "")
    }
    var mobilePin by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.mobileRecordingPin ?: "")
    }
    var apiId by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.apiId?.ifBlank { existing.effectiveApiId } ?: "")
    }
    var singleSatTuner by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.singleSatTunerOnly)
    }
    val sanitizedExplicit = de.loewe.remote.data.persistence.normalizeTvApiId(apiId)
    val previewSlug = sanitizedExplicit.ifBlank {
        de.loewe.remote.data.persistence.normalizeTvApiId(name.ifBlank { ip }).ifBlank { "tv-id" }
    }
    val hasInvalidChars = apiId.trim().isNotEmpty() && apiId.trim() != sanitizedExplicit
    val duplicateProfile = allProfiles.firstOrNull { other ->
        other.id != existing?.id && other.effectiveApiId.equals(previewSlug, ignoreCase = true)
    }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweFocusWhite,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    val strings = LocalLoeweStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = RoundedCornerShape(0.dp),
        title = {
            Text(
                text = if (existing == null) strings.tvsAddDialogTitle else strings.tvsEditDialogTitle,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.ui.tvDialogModelLabel) },
                    placeholder = { Text(strings.ui.tvDialogModelPlaceholder, color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text(strings.ui.tvDialogIpLabel) },
                    placeholder = { Text(strings.ui.tvDialogIpPlaceholder, color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiId,
                    onValueChange = { raw ->
                        // Nur URL-sichere Zeichen / Umlaute direkt bereinigen (z. B. "Küche" -> "kueche")
                        apiId = de.loewe.remote.data.persistence.normalizeTvApiId(raw)
                    },
                    label = { Text("REST-API-ID (Hausautomatisierung)") },
                    placeholder = { Text("z. B. wohnzimmer oder kueche", color = LoeweMuted) },
                    isError = duplicateProfile != null,
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = when {
                        duplicateProfile != null ->
                            "Fehler: ID „$previewSlug“ wird bereits von „${duplicateProfile.displayName}“ verwendet!"
                        hasInvalidChars ->
                            "URL-sicher normalisiert → /api/v1/tvs/$previewSlug/status"
                        else ->
                            "API-Pfad: /api/v1/tvs/$previewSlug/status (nur a–z, 0–9, -, _)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (duplicateProfile != null) LoeweRed else LoeweIceBlue,
                )
                // Chassis- & Sub-Chassis-Auswahl (SL5xx, SL4xx, SL3xx, SL2xx, SL1xx, MB180)
                val currentCaps = LoeweChassisCapabilities.forChassis(chassis.ifBlank { "SL420" })
                val familyPresets = LoeweModelCatalog.presetsForFamily(
                    if (currentCaps.family == LoeweChassisFamily.UNKNOWN) LoeweChassisFamily.SL4XX else currentCaps.family,
                )

                Text(
                    text = strings.ui.tvDialogSelectChassis,
                    style = MaterialTheme.typography.labelMedium,
                    color = LoeweIceBlue,
                )
                Sl420HorizontalScrollableRow {
                    LoeweChassisCapabilities.selectableSubChassis.forEach { preset ->
                        Sl420RibbonChip(
                            label = preset,
                            selected = chassis.equals(preset, ignoreCase = true),
                            onClick = { chassis = preset },
                        )
                    }
                }
                OutlinedTextField(
                    value = chassis,
                    onValueChange = { chassis = it.uppercase() },
                    label = { Text(strings.ui.tvDialogChassisLabel) },
                    placeholder = { Text("SL520", color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (familyPresets.isNotEmpty()) {
                    Text(
                        text = currentCaps.family.displayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                    )
                    Sl420HorizontalScrollableRow {
                        familyPresets.forEach { preset ->
                            Sl420RibbonChip(
                                label = preset.modelName.removePrefix("Loewe "),
                                selected = name.equals(preset.modelName, ignoreCase = true),
                                onClick = {
                                    name = preset.modelName
                                    chassis = preset.defaultChassis
                                },
                            )
                        }
                    }
                }

                // Live-Vorschau der spezifischen SOAP-/DLNA-Unterstützung für das gewählte Chassis
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, RoundedCornerShape(0.dp))
                        .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "${strings.ui.tvDialogApiSupportPrefix}: ${currentCaps.featureSummaryChips.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = LoewePlatinum,
                    )
                    currentCaps.compatibilityNote?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweSilver,
                        )
                    }
                }
                OutlinedTextField(
                    value = macAddress,
                    onValueChange = { macAddress = it },
                    label = { Text(strings.ui.tvDialogMacLabel) },
                    placeholder = { Text("00:09:82:E0:73:77", color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = articleNumber,
                    onValueChange = { articleNumber = it },
                    label = { Text(strings.ui.tvDialogArticleLabel) },
                    placeholder = { Text("54433B47", color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = serialNumber,
                    onValueChange = { serialNumber = it },
                    label = { Text(strings.ui.tvDialogSerialLabel) },
                    placeholder = { Text("1483", color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider(color = LoeweHairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.tvEditEmailSectionTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = LoeweIceBlue,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420InfoIconButton(
                        helpTitle = strings.helpEmailTimerTitle,
                        helpBody = strings.helpEmailTimerBody,
                    )
                }
                OutlinedTextField(
                    value = mobileEmail,
                    onValueChange = { mobileEmail = it },
                    label = { Text(strings.ui.tvDialogEmailLabel) },
                    placeholder = { Text("tv@loewe-dialogue.com", color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = mobilePin,
                    onValueChange = { mobilePin = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text(strings.ui.tvDialogPinLabel) },
                    placeholder = { Text("1234", color = LoeweMuted) },
                    singleLine = true,
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Betreff-Format: ${mobilePin.ifBlank { "1234" }} 20:15 Das Erste HD",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )

                if (existing != null) {
                    HorizontalDivider(color = LoeweHairline)
                    Text(
                        text = "SAT-TUNER / SAT-PIP-SCHUTZ",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        de.loewe.remote.ui.components.Sl420RibbonChip(
                            label = "Auto",
                            selected = singleSatTuner == null,
                            onClick = { singleSatTuner = null },
                            modifier = Modifier.weight(1f),
                        )
                        de.loewe.remote.ui.components.Sl420RibbonChip(
                            label = "1 Sat-Tuner",
                            selected = singleSatTuner == true,
                            onClick = { singleSatTuner = true },
                            modifier = Modifier.weight(1f),
                        )
                        de.loewe.remote.ui.components.Sl420RibbonChip(
                            label = "Dual-Tuner",
                            selected = singleSatTuner == false,
                            onClick = { singleSatTuner = false },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = strings.save,
                enabled = ip.isNotBlank() && duplicateProfile == null,
                onClick = {
                    if (existing != null && singleSatTuner != existing.singleSatTunerOnly) {
                        onSaveSingleSatTuner(singleSatTuner)
                    }
                    onSave(
                        name,
                        ip,
                        articleNumber,
                        serialNumber,
                        macAddress,
                        chassis,
                        mobileEmail,
                        mobilePin,
                        previewSlug,
                    )
                },
            )
        },
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.cancel,
                onClick = onDismiss,
            )
        },
    )
}
