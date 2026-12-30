package de.loewe.remote.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.soap.LoeweSoapConfig
import de.loewe.remote.data.soap.SoapExchangeLog
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.components.Sl420Tile
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAmberContainer
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweEmeraldContainer
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRedContainer
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver

@Composable
fun DiagnosticsScreen(
    logs: List<SoapExchangeLog>,
    canRunTests: Boolean,
    canSendRCKeys: Boolean,
    lastKeyFeedback: String?,
    fullStackReport: String? = null,
    isRunningFullStack: Boolean = false,
    onRunFullStackDiagnostics: () -> Unit = {},
    onRunQuickDiagnostics: () -> Unit,
    onSendTestRCKey: (keyCode: Int, alphabet: String) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val strings = LocalLoeweStrings.current
    var testCodeText by rememberSaveable { mutableStateOf("14") }
    var testAlphabet by rememberSaveable { mutableStateOf(LoeweSoapConfig.DEFAULT_RC_ALPHABET) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "fullstack_diag_card") {
            Sl420Tile(
                title = "FULL-STACK-DIAGNOSE & E-MAIL-REPORT",
                subtitle = "Prüft Netzwerk/Ports, SOAP, DLNA, DIAL, DMS, EPG & Sendertabellen in einem Durchlauf.",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = if (isRunningFullStack) "Prüfe…" else "Full-Stack Diagnose",
                        enabled = !isRunningFullStack,
                        onClick = onRunFullStackDiagnostics,
                        modifier = Modifier.weight(1f),
                    )
                    if (!fullStackReport.isNullOrBlank()) {
                        Sl420SecondaryButton(
                            text = "✉ Per E-Mail",
                            accentColor = LoeweIceBlue,
                            onClick = {
                                runCatching {
                                    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                    val file = File(exportDir, "loewe_buddy_diagnostics_${System.currentTimeMillis()}.txt")
                                    file.writeText(fullStackReport, Charsets.UTF_8)
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file,
                                    )
                                    val emailIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "message/rfc822"
                                        putExtra(Intent.EXTRA_SUBJECT, "Loewe Buddy – Full-Stack Diagnose-Report")
                                        putExtra(Intent.EXTRA_TEXT, fullStackReport.take(12_000))
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(emailIntent, "Diagnose-Report per E-Mail senden"),
                                    )
                                }
                            },
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                }
                if (!fullStackReport.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweGraphite, RoundedCornerShape(0.dp))
                            .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = fullStackReport.lines().take(28).joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                            ),
                            color = LoewePlatinum,
                        )
                        Sl420SecondaryButton(
                            text = "Report kopieren",
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Loewe Buddy Report", fullStackReport))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        item(key = "cover_match_diag_trace") {
            val coverTraces = de.loewe.remote.ui.components.LoeweMediaCoverDiagnostics.entries
            Sl420Tile(
                title = "COVER-MATCH DIAGNOSE-TRACE (DLNA / RADIO / DR+)",
                subtitle = "${coverTraces.size} Einträge · Gekoppelt an Setup → Diagnose (Roh-Titel, Suchbegriff & jede geprüfte Datenbank)",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420SecondaryButton(
                        text = "Cover-Cache leeren",
                        accentColor = LoeweAmber,
                        onClick = {
                            de.loewe.remote.ui.components.clearMediaCoverCache(context)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = "Trace leeren",
                        enabled = coverTraces.isNotEmpty(),
                        onClick = {
                            de.loewe.remote.ui.components.LoeweMediaCoverDiagnostics.clear()
                        },
                        modifier = Modifier.weight(0.85f),
                    )
                }
                if (coverTraces.isEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Noch keine Cover-Anfragen aufgezeichnet. Öffne Assist Media (OLED) oder den DLNA-Browser – jeder Lookup erscheint hier live mit allen geprüften Datenbanken.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LoeweSilver,
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweGraphite, RoundedCornerShape(0.dp))
                            .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        coverTraces.take(12).forEachIndexed { idx, entry ->
                            if (idx > 0) HorizontalDivider(color = LoeweHairline)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "[${entry.timestampText}] ${entry.mediaKind.name} · ${entry.durationMs} ms",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = LoeweIceBlue,
                                    )
                                    Sl420Badge(
                                        text = if (entry.resolvedUrl != null) "TREFFER" else "FALLBACK",
                                        accent = if (entry.resolvedUrl != null) LoeweEmerald else LoeweAmber,
                                        container = if (entry.resolvedUrl != null) LoeweEmeraldContainer else LoeweAmberContainer,
                                    )
                                }
                                Text(
                                    text = "Roh: \"${entry.rawTitle}\" → Query: \"${entry.cleanedQuery ?: "—"}\"",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                    ),
                                    color = LoewePlatinum,
                                )
                                entry.steps.forEach { step ->
                                    Text(
                                        text = "• $step",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 9.5.sp,
                                        ),
                                        color = if (step.contains("✓") || step.contains("Direkt-Cover")) LoeweEmerald else LoeweSilver,
                                    )
                                }
                                entry.resolvedUrl?.let { url ->
                                    Text(
                                        text = "URL: $url",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 9.sp,
                                        ),
                                        color = LoeweIceBlue,
                                    )
                                }
                            }
                        }
                        Sl420SecondaryButton(
                            text = "Cover-Trace kopieren",
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val text = de.loewe.remote.ui.components.LoeweMediaCoverDiagnostics.formatForReport(25)
                                cm?.setPrimaryClip(ClipData.newPlainText("Loewe Buddy Cover-Trace", text))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        item(key = "diag_header") {
            Sl420Tile(
                title = strings.diagLogTitle,
                subtitle = "${logs.size} · SL320/SL420 SOAP XML",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = strings.setupTestsTitle,
                        enabled = canRunTests,
                        onClick = onRunQuickDiagnostics,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = strings.delete,
                        enabled = logs.isNotEmpty(),
                        onClick = onClearLogs,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "rc_code_tester") {
            Sl420Tile(
                title = strings.diagRcTesterTitle,
                subtitle = lastKeyFeedback ?: "l2700 / l2700-hdr",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420SecondaryButton(
                        text = "−",
                        enabled = canSendRCKeys,
                        onClick = {
                            val next = ((testCodeText.toIntOrNull() ?: 0) - 1).coerceAtLeast(0)
                            testCodeText = next.toString()
                        },
                    )
                    OutlinedTextField(
                        value = testCodeText,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() } && input.length <= 3) {
                                testCodeText = input
                            }
                        },
                        label = { Text("Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LoeweFocusWhite,
                            unfocusedBorderColor = LoeweHairline,
                            focusedTextColor = LoewePlatinum,
                            unfocusedTextColor = LoewePlatinum,
                            focusedContainerColor = LoeweGraphite,
                            unfocusedContainerColor = LoeweGraphite,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = "+",
                        enabled = canSendRCKeys,
                        onClick = {
                            val next = ((testCodeText.toIntOrNull() ?: 0) + 1).coerceAtMost(255)
                            testCodeText = next.toString()
                        },
                    )
                    Sl420PrimaryButton(
                        text = "Senden",
                        enabled = canSendRCKeys && testCodeText.toIntOrNull() != null,
                        onClick = {
                            testCodeText.toIntOrNull()?.let { code ->
                                onSendTestRCKey(code, testAlphabet)
                            }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("l2700", "l2700-hdr").forEach { alpha ->
                        val active = testAlphabet == alpha
                        Sl420SecondaryButton(
                            text = alpha,
                            accentColor = if (active) LoeweFocusWhite else LoeweSilver,
                            onClick = { testAlphabet = alpha },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            item(key = "diag_empty") {
                Sl420Tile {
                    Text(
                        text = strings.ui.diagEmptyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                    )
                }
            }
        } else {
            items(logs.asReversed(), key = { it.id }) { entry ->
                SoapLogCard(
                    entry = entry,
                    onCopy = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val payload = buildString {
                            appendLine("=== ${entry.action} (fcid=${entry.fcid}, ${entry.durationMs}ms) ===")
                            appendLine("Endpoint: ${entry.endpoint}")
                            appendLine("HTTP: ${entry.responseHttpCode ?: "ERR"} ${entry.errorMessage.orEmpty()}")
                            appendLine("--- REQUEST ---")
                            appendLine(entry.requestXml)
                            appendLine("--- RAW RESPONSE ---")
                            appendLine(entry.rawResponseXml.orEmpty())
                            if (entry.sanitizedResponseXml != null) {
                                appendLine("--- SANITIZED RESPONSE ---")
                                appendLine(entry.sanitizedResponseXml)
                            }
                        }
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Loewe SOAP ${entry.action}", payload))
                    },
                )
            }
        }
    }
}

@Composable
private fun SoapLogCard(
    entry: SoapExchangeLog,
    onCopy: () -> Unit,
) {
    var expanded by rememberSaveable(entry.id) { mutableStateOf(false) }
    val isError = entry.errorMessage != null || (entry.responseHttpCode != null && entry.responseHttpCode !in 200..299)
    val badgeAccent = if (isError) LoeweRed else LoeweEmerald
    val badgeContainer = if (isError) LoeweRedContainer else LoeweEmeraldContainer
    val statusText = when {
        entry.errorMessage != null -> "ERR · ${entry.durationMs}ms"
        else -> "HTTP ${entry.responseHttpCode ?: "?"} · ${entry.durationMs}ms"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, RoundedCornerShape(0.dp))
            .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
            .clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${entry.action}  ·  fcid=${entry.fcid}",
                        style = MaterialTheme.typography.titleMedium,
                        color = LoewePlatinum,
                    )
                    Text(
                        text = entry.endpoint,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweMuted,
                    )
                }
                Sl420Badge(text = statusText, accent = badgeAccent, container = badgeContainer)
            }

            if (entry.sanitizedResponseXml != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Sl420Badge(
                    text = "XML-SANITIZER AKTIV (SPEC-FIX)",
                    accent = LoeweAmber,
                    container = LoeweAmberContainer,
                )
            }

            if (entry.errorMessage != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = entry.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweRed,
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = LoeweGraphite)
                Spacer(modifier = Modifier.height(8.dp))

                XmlBlock(label = "REQUEST XML", xml = entry.requestXml)

                if (!entry.rawResponseXml.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    XmlBlock(label = "RAW RESPONSE XML", xml = entry.rawResponseXml)
                }

                if (!entry.sanitizedResponseXml.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    XmlBlock(label = "BEREINIGTES XML (NACH SANITIZER)", xml = entry.sanitizedResponseXml)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Sl420SecondaryButton(
                    text = "XML in Zwischenablage kopieren",
                    onClick = onCopy,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                val diagStrings = LocalLoeweStrings.current
                Text(
                    text = diagStrings.ui.diagTapForRawXml,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (isError) LoeweRed else LoeweRibbonWhite.copy(alpha = 0.65f)),
        )
    }
}

@Composable
private fun XmlBlock(label: String, xml: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = LoeweSilver,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Surface(
        color = LoeweObsidian,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, LoeweGraphite),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = xml,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            ),
            color = LoewePlatinum,
            modifier = Modifier.padding(8.dp),
        )
    }
}
