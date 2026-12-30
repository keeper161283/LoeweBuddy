package de.loewe.remote.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.persistence.CustomChannelLogoEntry
import de.loewe.remote.data.persistence.LoeweCustomLogoStore
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver

private data class LogoEditorRowModel(
    val key: String,
    val displayName: String,
    val channelNumber: Int?,
    val tvLogoUrl: String?,
    val customEntry: CustomChannelLogoEntry?,
)

/**
 * SL420 Senderlogo-Editor im Setup-Menü:
 * Ermöglicht dem Nutzer, für beliebige Sender eigene Logos (lokales Bild aus der Galerie/Dateien
 * oder Bild-URL) zu hinterlegen, direkt als Live-Vorschau zu prüfen oder auf den Standard zurückzusetzen.
 */
@Composable
fun Sl420ChannelLogoEditorDialog(
    channels: List<ChannelItem>,
    customLogos: Map<String, CustomChannelLogoEntry>,
    onPickLocalImage: (channelName: String, uri: Uri) -> Unit,
    onSaveImageUrl: (channelName: String, imageUrl: String) -> Unit,
    onRemoveCustomLogo: (channelNameOrKey: String) -> Unit,
    onClearAllCustomLogos: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var customOnlyFilter by rememberSaveable { mutableStateOf(false) }
    var pendingImageChannel by remember { mutableStateOf<String?>(null) }
    var urlEditorTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = pendingImageChannel
        pendingImageChannel = null
        if (uri != null && !target.isNullOrBlank()) {
            onPickLocalImage(target, uri)
        }
    }

    urlEditorTarget?.let { (channelName, initialUrl) ->
        ChannelLogoUrlDialog(
            channelName = channelName,
            initialUrl = initialUrl,
            onSave = { newUrl ->
                onSaveImageUrl(channelName, newUrl)
                urlEditorTarget = null
            },
            onDismiss = { urlEditorTarget = null },
        )
    }

    // Alle Sender aus aktueller Sendertabelle + ggf. zusätzliche eigene Overrides zusammenführen
    val allRows = remember(channels, customLogos) {
        val result = ArrayList<LogoEditorRowModel>()
        val seenKeys = HashSet<String>()
        channels.filterNot { it.isExternalInput }.forEach { ch ->
            val key = LoeweCustomLogoStore.normalizeCustomLogoKey(ch.caption)
            if (key.isNotBlank() && seenKeys.add(key)) {
                result.add(
                    LogoEditorRowModel(
                        key = key,
                        displayName = ch.caption,
                        channelNumber = ch.channelNumber,
                        tvLogoUrl = ch.thumbnailUrl,
                        customEntry = LoeweCustomLogoStore.resolveOverride(customLogos, ch.caption),
                    ),
                )
            }
        }
        customLogos.values.forEach { entry ->
            if (seenKeys.add(entry.channelKey)) {
                result.add(
                    LogoEditorRowModel(
                        key = entry.channelKey,
                        displayName = entry.displayName,
                        channelNumber = null,
                        tvLogoUrl = null,
                        customEntry = entry,
                    ),
                )
            }
        }
        result
    }

    val filteredRows = remember(allRows, searchQuery, customOnlyFilter) {
        val q = searchQuery.trim()
        allRows.filter { row ->
            val passCustom = !customOnlyFilter || row.customEntry != null
            val passQuery = q.isBlank() ||
                row.displayName.contains(q, ignoreCase = true) ||
                row.channelNumber?.toString()?.contains(q) == true
            passCustom && passQuery
        }
    }

    val exactManualName = searchQuery.trim().takeIf { q ->
        q.isNotBlank() && allRows.none { it.displayName.equals(q, ignoreCase = true) }
    }

    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweFocusWhite,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = strings.setupLogoEditorTitle.uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = LoewePlatinum,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (customLogos.isNotEmpty()) {
                            Sl420Badge(
                                text = "${customLogos.size} ${strings.logoEditorCustomBadge}",
                                accent = LoeweIceBlue,
                            )
                        }
                        Sl420InfoIconButton(
                            helpTitle = strings.helpLogoEditorTitle,
                            helpBody = strings.helpLogoEditorBody,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.setupLogoEditorSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, sharp)
                        .border(1.dp, LoeweHairline, sharp)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "${strings.uploadSpecLabelPrefix}: ${strings.uploadSpecLogoSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.logoEditorSearchHint, color = LoeweMuted) },
                    singleLine = true,
                    shape = sharp,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Sl420RibbonChip(
                        label = "${strings.logoEditorAllChannels} (${allRows.size})",
                        selected = !customOnlyFilter,
                        onClick = { customOnlyFilter = false },
                        modifier = Modifier.weight(1f),
                    )
                    Sl420RibbonChip(
                        label = "${strings.logoEditorCustomOnly} (${customLogos.size})",
                        selected = customOnlyFilter,
                        onClick = { customOnlyFilter = true },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Direkte Zuweisung für beliebigen manuell getippten Sendernamen
                if (exactManualName != null) {
                    val manualOverride = LoeweCustomLogoStore.resolveOverride(customLogos, exactManualName)
                    LogoEditorItemRow(
                        row = LogoEditorRowModel(
                            key = "manual_$exactManualName",
                            displayName = exactManualName,
                            channelNumber = null,
                            tvLogoUrl = null,
                            customEntry = manualOverride,
                        ),
                        customBadgeLabel = strings.logoEditorCustomBadge,
                        pickImageLabel = strings.logoEditorPickImage,
                        setUrlLabel = strings.logoEditorSetUrl,
                        resetLabel = strings.logoEditorReset,
                        onPickImage = {
                            pendingImageChannel = exactManualName
                            imagePickerLauncher.launch(LoeweCustomLogoStore.ALLOWED_MIME_TYPES)
                        },
                        onEditUrl = {
                            urlEditorTarget = exactManualName to (manualOverride?.takeIf { !it.isLocalFile }?.source.orEmpty())
                        },
                        onReset = { onRemoveCustomLogo(exactManualName) },
                    )
                }

                HorizontalDivider(color = LoeweGraphite)

                if (filteredRows.isEmpty() && exactManualName == null) {
                    Text(
                        text = strings.logoEditorAddManualHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredRows, key = { it.key }) { row ->
                            LogoEditorItemRow(
                                row = row,
                                customBadgeLabel = strings.logoEditorCustomBadge,
                                pickImageLabel = strings.logoEditorPickImage,
                                setUrlLabel = strings.logoEditorSetUrl,
                                resetLabel = strings.logoEditorReset,
                                onPickImage = {
                                    pendingImageChannel = row.displayName
                                    imagePickerLauncher.launch(LoeweCustomLogoStore.ALLOWED_MIME_TYPES)
                                },
                                onEditUrl = {
                                    urlEditorTarget = row.displayName to (row.customEntry?.takeIf { !it.isLocalFile }?.source.orEmpty())
                                },
                                onReset = { onRemoveCustomLogo(row.key) },
                            )
                        }
                    }
                }

                if (customLogos.isNotEmpty()) {
                    HorizontalDivider(color = LoeweGraphite)
                    Sl420SecondaryButton(
                        text = strings.logoEditorResetAll,
                        accentColor = LoeweRed,
                        onClick = onClearAllCustomLogos,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun LogoEditorItemRow(
    row: LogoEditorRowModel,
    customBadgeLabel: String,
    pickImageLabel: String,
    setUrlLabel: String,
    resetLabel: String,
    onPickImage: () -> Unit,
    onEditUrl: () -> Unit,
    onReset: () -> Unit,
) {
    val sharp = RoundedCornerShape(0.dp)
    val hasCustom = row.customEntry != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoeweGraphite, sharp)
            .border(1.dp, if (hasCustom) LoeweIceBlue.copy(alpha = 0.7f) else LoeweHairline, sharp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Live 16:9 Vorschau des aktuellen Logos
                Box(
                    modifier = Modifier
                        .width(76.dp)
                        .height(43.dp)
                        .background(LoeweObsidian, sharp)
                        .border(1.dp, LoeweHairline, sharp),
                ) {
                    Sl420ChannelLogoBox(
                        caption = row.displayName,
                        channelNumber = null,
                        logoUrl = row.tvLogoUrl,
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = buildString {
                                row.channelNumber?.let { append("#$it ") }
                                append(row.displayName)
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = LoewePlatinum,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (hasCustom) {
                            Sl420Badge(text = customBadgeLabel, accent = LoeweIceBlue)
                        }
                    }
                    if (row.customEntry != null) {
                        Text(
                            text = if (row.customEntry.isLocalFile) "PNG (Gerät)" else row.customEntry.source,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = LoeweSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Sl420SecondaryButton(
                    text = pickImageLabel,
                    accentColor = LoeweIceBlue,
                    onClick = onPickImage,
                    modifier = Modifier.weight(1f),
                )
                Sl420SecondaryButton(
                    text = setUrlLabel,
                    onClick = onEditUrl,
                    modifier = Modifier.weight(1f),
                )
                if (hasCustom) {
                    Sl420SecondaryButton(
                        text = resetLabel,
                        accentColor = LoeweRed,
                        onClick = onReset,
                        modifier = Modifier.weight(0.85f),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (hasCustom) LoeweIceBlue else LoeweRibbonWhite.copy(alpha = 0.6f)),
        )
    }
}

@Composable
private fun ChannelLogoUrlDialog(
    channelName: String,
    initialUrl: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    var urlInput by rememberSaveable(channelName) { mutableStateOf(initialUrl) }
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweFocusWhite,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )
    val isValidUrl = urlInput.trim().startsWith("http://", ignoreCase = true) ||
        urlInput.trim().startsWith("https://", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Column {
                Text(
                    text = strings.logoEditorUrlDialogTitle.uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = LoewePlatinum,
                )
                Text(
                    text = channelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
            }
        },
        text = {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = { Text(strings.logoEditorUrlPlaceholder, color = LoeweMuted) },
                singleLine = true,
                shape = sharp,
                colors = tfColors,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = strings.save,
                enabled = isValidUrl,
                onClick = { onSave(urlInput.trim()) },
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
