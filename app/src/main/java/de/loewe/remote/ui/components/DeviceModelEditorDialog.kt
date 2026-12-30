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
import de.loewe.remote.data.persistence.CustomDeviceImageEntry
import de.loewe.remote.data.persistence.LoeweCustomDeviceImageStore
import de.loewe.remote.data.persistence.LoeweTvProfile
import de.loewe.remote.data.soap.LoeweChassisCapabilities
import de.loewe.remote.data.soap.LoeweChassisFamily
import de.loewe.remote.data.soap.LoeweModelCatalog
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver

private data class DeviceEditorRowModel(
    val key: String,
    val modelName: String,
    val chassis: String,
    val family: LoeweChassisFamily,
    val note: String,
    val isUserProfile: Boolean,
    val customEntry: CustomDeviceImageEntry?,
)

/**
 * SL420 Geräte- & Modell-Editor im Setup-Menü:
 * Listet alle Loewe-TV-Modelle samt verbautem Chassis (SL5xx, SL4xx, SL3xx, SL2xx, SL1xx, MB180)
 * sowie alle eigenen TV-Profile auf und erlaubt das Hinterlegen benutzerdefinierter Gerätebilder
 * (lokale Datei oder Bild-URL) mit klaren Format- & Größenvorgaben.
 */
@Composable
fun Sl420DeviceModelEditorDialog(
    savedProfiles: List<LoeweTvProfile>,
    customImages: Map<String, CustomDeviceImageEntry>,
    onPickLocalImage: (modelName: String, uri: Uri) -> Unit,
    onSaveImageUrl: (modelName: String, imageUrl: String) -> Unit,
    onRemoveCustomImage: (modelNameOrKey: String) -> Unit,
    onClearAllCustomImages: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var pendingImageModel by remember { mutableStateOf<String?>(null) }
    var urlEditorTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = pendingImageModel
        pendingImageModel = null
        if (uri != null && !target.isNullOrBlank()) {
            onPickLocalImage(target, uri)
        }
    }

    urlEditorTarget?.let { (modelName, initialUrl) ->
        DeviceImageUrlDialog(
            modelName = modelName,
            initialUrl = initialUrl,
            onSave = { newUrl ->
                onSaveImageUrl(modelName, newUrl)
                urlEditorTarget = null
            },
            onDismiss = { urlEditorTarget = null },
        )
    }

    // Gespeicherte TV-Profile + alle Katalog-Modelle (SL5xx..SL1xx & MB180) + freie Overrides zusammenführen
    val allRows = remember(savedProfiles, customImages) {
        val result = ArrayList<DeviceEditorRowModel>()
        val seenKeys = HashSet<String>()

        savedProfiles.forEach { profile ->
            val display = profile.displayName
            val key = LoeweCustomDeviceImageStore.normalizeModelKey(display)
            if (key.isNotBlank() && seenKeys.add(key)) {
                val ch = profile.chassis.ifBlank { "SL420" }
                val caps = LoeweChassisCapabilities.forChassis(ch)
                result.add(
                    DeviceEditorRowModel(
                        key = key,
                        modelName = display,
                        chassis = ch.uppercase(),
                        family = caps.family,
                        note = "Mein TV · ${caps.featureSummaryChips.take(3).joinToString(" · ")}",
                        isUserProfile = true,
                        customEntry = LoeweCustomDeviceImageStore.resolveOverride(customImages, profile.modelName, display),
                    ),
                )
            }
        }

        LoeweModelCatalog.teachInPresets.forEach { preset ->
            val key = LoeweCustomDeviceImageStore.normalizeModelKey(preset.modelName)
            if (key.isNotBlank() && seenKeys.add(key)) {
                result.add(
                    DeviceEditorRowModel(
                        key = key,
                        modelName = preset.modelName,
                        chassis = preset.defaultChassis,
                        family = preset.family,
                        note = preset.shortNote,
                        isUserProfile = false,
                        customEntry = LoeweCustomDeviceImageStore.resolveOverride(customImages, preset.modelName),
                    ),
                )
            }
        }

        customImages.values.forEach { entry ->
            if (seenKeys.add(entry.modelKey)) {
                result.add(
                    DeviceEditorRowModel(
                        key = entry.modelKey,
                        modelName = entry.displayName,
                        chassis = "CUSTOM",
                        family = LoeweChassisFamily.UNKNOWN,
                        note = "Benutzerdefiniertes Modell",
                        isUserProfile = false,
                        customEntry = entry,
                    ),
                )
            }
        }
        result
    }

    val filteredRows = remember(allRows, searchQuery, selectedFilter) {
        val q = searchQuery.trim()
        allRows.filter { row ->
            val passFilter = when (selectedFilter) {
                "ALL" -> true
                "CUSTOM" -> row.customEntry != null
                "SL5XX" -> row.family == LoeweChassisFamily.SL5XX
                "SL4XX" -> row.family == LoeweChassisFamily.SL4XX
                "SL3XX" -> row.family == LoeweChassisFamily.SL3XX
                "SL2XX" -> row.family == LoeweChassisFamily.SL2XX
                "SL1XX" -> row.family == LoeweChassisFamily.SL1XX
                "MB180" -> row.family == LoeweChassisFamily.MB180
                else -> true
            }
            val passQuery = q.isBlank() ||
                row.modelName.contains(q, ignoreCase = true) ||
                row.chassis.contains(q, ignoreCase = true) ||
                row.note.contains(q, ignoreCase = true)
            passFilter && passQuery
        }
    }

    val exactManualName = searchQuery.trim().takeIf { q ->
        q.isNotBlank() && allRows.none { it.modelName.equals(q, ignoreCase = true) }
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
                        text = strings.setupDeviceEditorTitle.uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = LoewePlatinum,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (customImages.isNotEmpty()) {
                            Sl420Badge(
                                text = "${customImages.size} ${strings.logoEditorCustomBadge}",
                                accent = LoeweIceBlue,
                            )
                        }
                        Sl420InfoIconButton(
                            helpTitle = strings.helpDeviceEditorTitle,
                            helpBody = strings.helpDeviceEditorBody,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.deviceEditorDialogSubtitle,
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
                // Deutliche Upload-Vorgaben (Dateityp & Größengrenze)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, sharp)
                        .border(1.dp, LoeweHairline, sharp)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "${strings.uploadSpecLabelPrefix}: ${strings.uploadSpecDeviceSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.deviceEditorSearchHint, color = LoeweMuted) },
                    singleLine = true,
                    shape = sharp,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Sl420HorizontalScrollableRow {
                    val filters = listOf(
                        "ALL" to "${strings.deviceEditorFilterAll} (${allRows.size})",
                        "CUSTOM" to "${strings.deviceEditorFilterCustom} (${customImages.size})",
                        "SL5XX" to "SL5xx",
                        "SL4XX" to "SL4xx",
                        "SL3XX" to "SL3xx",
                        "SL2XX" to "SL2xx",
                        "SL1XX" to "SL1xx",
                        "MB180" to "MB180",
                    )
                    filters.forEach { (id, label) ->
                        Sl420RibbonChip(
                            label = label,
                            selected = selectedFilter == id,
                            onClick = { selectedFilter = id },
                        )
                    }
                }

                if (exactManualName != null) {
                    val manualOverride = LoeweCustomDeviceImageStore.resolveOverride(customImages, exactManualName)
                    DeviceEditorItemRow(
                        row = DeviceEditorRowModel(
                            key = "manual_$exactManualName",
                            modelName = exactManualName,
                            chassis = "FREI",
                            family = LoeweChassisFamily.UNKNOWN,
                            note = strings.deviceEditorCreateCustomNote,
                            isUserProfile = false,
                            customEntry = manualOverride,
                        ),
                        customBadgeLabel = strings.logoEditorCustomBadge,
                        pickImageLabel = strings.logoEditorPickImage,
                        setUrlLabel = strings.logoEditorSetUrl,
                        resetLabel = strings.logoEditorReset,
                        onPickImage = {
                            pendingImageModel = exactManualName
                            imagePickerLauncher.launch(LoeweCustomDeviceImageStore.ALLOWED_MIME_TYPES)
                        },
                        onEditUrl = {
                            urlEditorTarget = exactManualName to (manualOverride?.takeIf { !it.isLocalFile }?.source.orEmpty())
                        },
                        onReset = { onRemoveCustomImage(exactManualName) },
                    )
                }

                HorizontalDivider(color = LoeweGraphite)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 350.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredRows, key = { it.key }) { row ->
                        DeviceEditorItemRow(
                            row = row,
                            customBadgeLabel = strings.logoEditorCustomBadge,
                            pickImageLabel = strings.logoEditorPickImage,
                            setUrlLabel = strings.logoEditorSetUrl,
                            resetLabel = strings.logoEditorReset,
                            onPickImage = {
                                pendingImageModel = row.modelName
                                imagePickerLauncher.launch(LoeweCustomDeviceImageStore.ALLOWED_MIME_TYPES)
                            },
                            onEditUrl = {
                                urlEditorTarget = row.modelName to (row.customEntry?.takeIf { !it.isLocalFile }?.source.orEmpty())
                            },
                            onReset = { onRemoveCustomImage(row.key) },
                        )
                    }
                }

                if (customImages.isNotEmpty()) {
                    HorizontalDivider(color = LoeweGraphite)
                    Sl420SecondaryButton(
                        text = strings.deviceEditorResetAll,
                        accentColor = LoeweRed,
                        onClick = onClearAllCustomImages,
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
private fun DeviceEditorItemRow(
    row: DeviceEditorRowModel,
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
                // Modellspezifische ikonische Loewe-Illustration (oder eigenes Nutzerbild)
                LoeweModelPreviewBox(
                    modelName = row.modelName,
                    chassis = row.chassis,
                    fallbackDisplayName = row.modelName,
                    customEntryOverride = row.customEntry,
                    useAmbientOverrides = false,
                    isActive = hasCustom,
                    isOnline = row.isUserProfile,
                    modifier = Modifier
                        .width(76.dp)
                        .height(52.dp),
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = row.modelName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = LoewePlatinum,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Sl420Badge(text = row.chassis, accent = LoeweRibbonWhite)
                        if (hasCustom) {
                            Sl420Badge(text = customBadgeLabel, accent = LoeweIceBlue)
                        }
                    }
                    Text(
                        text = row.note,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = LoeweSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
private fun DeviceImageUrlDialog(
    modelName: String,
    initialUrl: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    var urlInput by rememberSaveable(modelName) { mutableStateOf(initialUrl) }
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
                    text = strings.ui.deviceImageUrlDialogTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = LoewePlatinum,
                )
                Text(
                    text = modelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.ui.deviceImageUrlHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://…/loewe-tv.png", color = LoeweMuted) },
                    singleLine = true,
                    shape = sharp,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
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
