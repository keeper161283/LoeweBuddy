package de.loewe.remote.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.i18n.LocalizationCatalog
import de.loewe.remote.ui.i18n.LocalizationEntrySpec
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import de.loewe.remote.ui.i18n.LoeweLocalizationStore
import de.loewe.remote.ui.i18n.loeweStringsFor
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweSilver

/**
 * SL420-Lokalisierungseditor: ermöglicht das Suchen, Bearbeiten, Zurücksetzen, Importieren und
 * Exportieren (JSON via Share Sheet / Mail) aller UI-Texte für jede unterstützte Sprache.
 */
@Composable
fun Sl420LocalizationEditorDialog(
    language: LoeweAppLanguage,
    overrides: Map<String, String>,
    onSaveOverride: (key: String, value: String) -> Unit,
    onImportOverrides: (Map<String, String>) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    val baseStrings = remember(language) { loeweStringsFor(language) }
    val effectiveStrings = remember(baseStrings, overrides) {
        LocalizationCatalog.applyOverrides(baseStrings, overrides)
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Alle") }
    var editingSpec by remember { mutableStateOf<LocalizationEntrySpec?>(null) }

    val categories = remember {
        listOf("Alle") + LocalizationCatalog.entries.map { it.category }.distinct()
    }
    val filteredEntries = remember(searchQuery, selectedCategory, effectiveStrings) {
        val q = searchQuery.trim()
        LocalizationCatalog.entries.filter { spec ->
            val catOk = selectedCategory == "Alle" || spec.category == selectedCategory
            val qOk = q.isBlank() ||
                spec.key.contains(q, ignoreCase = true) ||
                spec.getter(effectiveStrings).contains(q, ignoreCase = true) ||
                spec.getter(baseStrings).contains(q, ignoreCase = true)
            catOk && qOk
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()?.let { text ->
                val parsed = LocalizationCatalog.parseOverridesJson(text)
                if (parsed.isNotEmpty()) onImportOverrides(parsed)
            }
        }
    }

    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweIceBlue,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    editingSpec?.let { spec ->
        val defaultVal = spec.getter(baseStrings)
        var draft by remember(spec.key) { mutableStateOf(overrides[spec.key] ?: defaultVal) }
        AlertDialog(
            onDismissRequest = { editingSpec = null },
            containerColor = LoeweAnthracite,
            titleContentColor = LoewePlatinum,
            textContentColor = LoeweSilver,
            shape = sharp,
            title = {
                Text(
                    text = spec.key,
                    style = MaterialTheme.typography.titleSmall,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Standard (${language.code.uppercase()}): $defaultVal",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Eigener Text") },
                        colors = tfColors,
                        shape = sharp,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Sl420PrimaryButton(
                    text = strings.save,
                    onClick = {
                        val next = if (draft.trim() == defaultVal.trim()) "" else draft.trim()
                        onSaveOverride(spec.key, next)
                        editingSpec = null
                    },
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (spec.key in overrides) {
                        Sl420SecondaryButton(
                            text = "Reset",
                            accentColor = LoeweAmber,
                            onClick = {
                                onSaveOverride(spec.key, "")
                                editingSpec = null
                            },
                        )
                    }
                    Sl420SecondaryButton(
                        text = strings.cancel,
                        onClick = { editingSpec = null },
                    )
                }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "LOKALISIERUNG · ${language.nativeLabel.uppercase()}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (overrides.isNotEmpty()) {
                    Sl420Badge(text = "${overrides.size} ANGEPASST", accent = LoeweIceBlue)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Sl420PrimaryButton(
                        text = "Export (JSON)",
                        onClick = {
                            runCatching {
                                val store = LoeweLocalizationStore(context)
                                val file = store.exportLanguagePackToFile(context, language, effectiveStrings)
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "Loewe Buddy Lokalisierung (${language.code.uppercase()})")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Lokalisierung exportieren"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = "Import",
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(0.75f),
                    )
                    if (overrides.isNotEmpty()) {
                        Sl420RecordButton(
                            text = "Reset",
                            onClick = onResetAll,
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Schlüssel oder Text suchen…", color = LoeweMuted) },
                    singleLine = true,
                    colors = tfColors,
                    shape = sharp,
                    modifier = Modifier.fillMaxWidth(),
                )

                Sl420HorizontalScrollableRow {
                    categories.forEach { cat ->
                        Sl420RibbonChip(
                            label = cat,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                        )
                    }
                }

                HorizontalDivider(color = LoeweHairline)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filteredEntries, key = { it.key }) { spec ->
                        val isCustom = spec.key in overrides
                        val currentVal = spec.getter(effectiveStrings)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoeweGraphite, sharp)
                                .border(1.dp, if (isCustom) LoeweIceBlue else LoeweHairline, sharp)
                                .clickable { editingSpec = spec }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = spec.key,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCustom) LoeweIceBlue else LoeweSilver,
                                )
                                Text(
                                    text = spec.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweMuted,
                                )
                            }
                            Text(
                                text = currentVal,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = LoewePlatinum,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}
