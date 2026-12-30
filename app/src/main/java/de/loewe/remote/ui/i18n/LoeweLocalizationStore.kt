package de.loewe.remote.ui.i18n

import android.content.Context
import java.io.File

/**
 * Beschreibt einen bearbeitbaren Lokalisierungsschlüssel (100% R8-sicher, ohne Reflection).
 */
data class LocalizationEntrySpec(
    val key: String,
    val category: String,
    val getter: (LoeweStrings) -> String,
    val setter: (LoeweStrings, String) -> LoeweStrings,
)

/**
 * Verzeichnis aller bearbeitbaren und exportierbaren UI-Texte für den Lokalisierungseditor.
 */
object LocalizationCatalog {
    val entries: List<LocalizationEntrySpec> = listOf(
        // Navigation
        spec("tab.assist", "Navigation", { it.tabAssist }) { s, v -> s.copy(tabAssist = v) },
        spec("tab.channels", "Navigation", { it.tabChannels }) { s, v -> s.copy(tabChannels = v) },
        spec("tab.dr_plus", "Navigation", { it.tabDrPlus }) { s, v -> s.copy(tabDrPlus = v) },
        spec("tab.dlna", "Navigation", { it.tabDlna }) { s, v -> s.copy(tabDlna = v) },
        spec("tab.tv", "Navigation", { it.tabTv }) { s, v -> s.copy(tabTv = v) },
        spec("tab.setup", "Navigation", { it.tabSetup }) { s, v -> s.copy(tabSetup = v) },
        spec("subtab.channels", "Navigation", { it.subTabChannelList }) { s, v -> s.copy(subTabChannelList = v) },
        spec("subtab.epg", "Navigation", { it.subTabEpg }) { s, v -> s.copy(subTabEpg = v) },
        spec("subtab.dr_archive", "Navigation", { it.subTabDrArchive }) { s, v -> s.copy(subTabDrArchive = v) },
        spec("subtab.timers", "Navigation", { it.subTabTimers }) { s, v -> s.copy(subTabTimers = v) },
        spec("subtab.setup", "Navigation", { it.subTabConnectionSetup }) { s, v -> s.copy(subTabConnectionSetup = v) },
        spec("subtab.diagnostics", "Navigation", { it.subTabDiagnostics }) { s, v -> s.copy(subTabDiagnostics = v) },

        // Status & Header
        spec("status.recording", "Status", { it.statusRecording }) { s, v -> s.copy(statusRecording = v) },
        spec("status.tv_on", "Status", { it.statusTvOn }) { s, v -> s.copy(statusTvOn = v) },
        spec("status.standby", "Status", { it.statusStandby }) { s, v -> s.copy(statusStandby = v) },
        spec("status.paired", "Status", { it.statusPaired }) { s, v -> s.copy(statusPaired = v) },
        spec("status.pending", "Status", { it.statusPending }) { s, v -> s.copy(statusPending = v) },
        spec("status.unpaired", "Status", { it.statusUnpaired }) { s, v -> s.copy(statusUnpaired = v) },
        spec("status.unreachable", "Status", { it.ui.statusUnreachable }) { s, v -> s.copy(ui = s.ui.copy(statusUnreachable = v)) },
        spec("status.dlna_ready", "Status", { it.ui.statusDlnaReady }) { s, v -> s.copy(ui = s.ui.copy(statusDlnaReady = v)) },
        spec("status.radio", "Status", { it.ui.statusRadio }) { s, v -> s.copy(ui = s.ui.copy(statusRadio = v)) },
        spec("status.popup_title", "Status", { it.statusPopupTitle }) { s, v -> s.copy(statusPopupTitle = v) },
        spec("status.quality_excellent", "Status", { it.statusPopupQualityExcellent }) { s, v -> s.copy(statusPopupQualityExcellent = v) },
        spec("status.quality_good", "Status", { it.statusPopupQualityGood }) { s, v -> s.copy(statusPopupQualityGood = v) },
        spec("status.quality_fair", "Status", { it.statusPopupQualityFair }) { s, v -> s.copy(statusPopupQualityFair = v) },
        spec("status.quality_poor", "Status", { it.statusPopupQualityPoor }) { s, v -> s.copy(statusPopupQualityPoor = v) },
        spec("status.quality_offline", "Status", { it.statusPopupQualityOffline }) { s, v -> s.copy(statusPopupQualityOffline = v) },

        // Aktionen
        spec("action.refresh", "Aktionen", { it.refresh }) { s, v -> s.copy(refresh = v) },
        spec("action.save", "Aktionen", { it.save }) { s, v -> s.copy(save = v) },
        spec("action.close", "Aktionen", { it.close }) { s, v -> s.copy(close = v) },
        spec("action.cancel", "Aktionen", { it.cancel }) { s, v -> s.copy(cancel = v) },
        spec("action.delete", "Aktionen", { it.delete }) { s, v -> s.copy(delete = v) },
        spec("action.edit", "Aktionen", { it.edit }) { s, v -> s.copy(edit = v) },
        spec("action.pair", "Aktionen", { it.pair }) { s, v -> s.copy(pair = v) },
        spec("action.wol", "Aktionen", { it.wakeOnLan }) { s, v -> s.copy(wakeOnLan = v) },

        // Assist
        spec("assist.volume", "Assist", { it.assistVolumeLabel }) { s, v -> s.copy(assistVolumeLabel = v) },
        spec("assist.keyboard_title", "Assist", { it.assistKeyboardTitle }) { s, v -> s.copy(assistKeyboardTitle = v) },
        spec("assist.keyboard_hint", "Assist", { it.assistKeyboardHint }) { s, v -> s.copy(assistKeyboardHint = v) },
        spec("assist.keyboard_send", "Assist", { it.assistKeyboardSend }) { s, v -> s.copy(assistKeyboardSend = v) },
        spec("assist.tv_apps_title", "Assist", { it.ui.tvAppsSectionTitle }) { s, v -> s.copy(ui = s.ui.copy(tvAppsSectionTitle = v)) },

        // Sender & EPG
        spec("channels.title", "Sender & EPG", { it.channelsTitle }) { s, v -> s.copy(channelsTitle = v) },
        spec("channels.filter", "Sender & EPG", { it.channelsFilterPlaceholder }) { s, v -> s.copy(channelsFilterPlaceholder = v) },
        spec("epg.title", "Sender & EPG", { it.epgTitle }) { s, v -> s.copy(epgTitle = v) },
        spec("epg.timeline", "Sender & EPG", { it.epgTimelineTab }) { s, v -> s.copy(epgTimelineTab = v) },
        spec("epg.list", "Sender & EPG", { it.epgListTab }) { s, v -> s.copy(epgListTab = v) },
        spec("epg.switch_tv", "Sender & EPG", { it.epgDetailSwitchTv }) { s, v -> s.copy(epgDetailSwitchTv = v) },
        spec("epg.record_now", "Sender & EPG", { it.epgDetailRecordNow }) { s, v -> s.copy(epgDetailRecordNow = v) },
        spec("epg.schedule_timer", "Sender & EPG", { it.epgDetailScheduleTimer }) { s, v -> s.copy(epgDetailScheduleTimer = v) },
        spec("epg.load_more_10", "Sender & EPG", { it.epgLoadMore10 }) { s, v -> s.copy(epgLoadMore10 = v) },

        // DR+ & Timer
        spec("dr.title", "DR+ & Timer", { it.drArchiveTitle }) { s, v -> s.copy(drArchiveTitle = v) },
        spec("dr.filter", "DR+ & Timer", { it.drArchiveFilterHint }) { s, v -> s.copy(drArchiveFilterHint = v) },
        spec("dr.play_tv", "DR+ & Timer", { it.drDetailPlayOnTv }) { s, v -> s.copy(drDetailPlayOnTv = v) },
        spec("dr.play_phone", "DR+ & Timer", { it.drDetailPlayOnPhone }) { s, v -> s.copy(drDetailPlayOnPhone = v) },
        spec("timers.title", "DR+ & Timer", { it.timersTitle }) { s, v -> s.copy(timersTitle = v) },
        spec("timers.new", "DR+ & Timer", { it.timersNewButton }) { s, v -> s.copy(timersNewButton = v) },
        spec("timers.open_epg", "DR+ & Timer", { it.timersOpenEpgButton }) { s, v -> s.copy(ext = s.ext.copy(timersOpenEpgButton = v)) },

        // DLNA
        spec("dlna.title", "DLNA", { it.dlnaTitle }) { s, v -> s.copy(dlnaTitle = v) },
        spec("dlna.scan", "DLNA", { it.dlnaScanLan }) { s, v -> s.copy(dlnaScanLan = v) },
        spec("dlna.servers", "DLNA", { it.dlnaServersLabel }) { s, v -> s.copy(dlnaServersLabel = v) },
        spec("dlna.renderers", "DLNA", { it.dlnaRenderersLabel }) { s, v -> s.copy(dlnaRenderersLabel = v) },
        spec("dlna.play_phone", "DLNA", { it.dlnaPlayOnPhone }) { s, v -> s.copy(dlnaPlayOnPhone = v) },
        spec("dlna.cast_tv", "DLNA", { it.dlnaCastToTv }) { s, v -> s.copy(dlnaCastToTv = v) },
        spec("dlna.slideshow_title", "DLNA", { it.dlnaSlideshowTitle }) { s, v -> s.copy(dlnaSlideshowTitle = v) },

        // TV & Setup
        spec("tv.saved_title", "TV & Setup", { it.tvsSavedTitle }) { s, v -> s.copy(tvsSavedTitle = v) },
        spec("tv.active_device", "TV & Setup", { it.tvsActiveDeviceTitle }) { s, v -> s.copy(tvsActiveDeviceTitle = v) },
        spec("setup.language_title", "TV & Setup", { it.setupLanguageTitle }) { s, v -> s.copy(setupLanguageTitle = v) },
        spec("setup.scale_title", "TV & Setup", { it.setupScaleTitle }) { s, v -> s.copy(setupScaleTitle = v) },
        spec("setup.epg_title", "TV & Setup", { it.setupEpgCacheTitle }) { s, v -> s.copy(setupEpgCacheTitle = v) },
        spec("setup.logo_editor", "TV & Setup", { it.setupLogoEditorTitle }) { s, v -> s.copy(setupLogoEditorTitle = v) },
        spec("setup.device_editor", "TV & Setup", { it.setupDeviceEditorTitle }) { s, v -> s.copy(ext = s.ext.copy(setupDeviceEditorTitle = v)) },
        spec("setup.dms_name", "TV & Setup", { it.setupDmsNameTitle }) { s, v -> s.copy(setupDmsNameTitle = v) },

        // Hilfe-Popups
        spec("help.epg_title", "Hilfe", { it.helpEpgSetupTitle }) { s, v -> s.copy(ext = s.ext.copy(helpEpgSetupTitle = v)) },
        spec("help.epg_body", "Hilfe", { it.helpEpgSetupBody }) { s, v -> s.copy(ext = s.ext.copy(helpEpgSetupBody = v)) },
        spec("help.email_timer_title", "Hilfe", { it.helpEmailTimerTitle }) { s, v -> s.copy(ext = s.ext.copy(helpEmailTimerTitle = v)) },
        spec("help.email_timer_body", "Hilfe", { it.helpEmailTimerBody }) { s, v -> s.copy(ext = s.ext.copy(helpEmailTimerBody = v)) },
    )

    private val byKey: Map<String, LocalizationEntrySpec> = entries.associateBy { it.key }

    fun applyOverrides(base: LoeweStrings, overrides: Map<String, String>): LoeweStrings {
        if (overrides.isEmpty()) return base
        var current = base
        overrides.forEach { (key, value) ->
            val clean = value.trim()
            if (clean.isNotEmpty()) {
                byKey[key]?.let { spec ->
                    current = spec.setter(current, clean)
                }
            }
        }
        return current
    }

    fun exportFullLanguagePackJson(language: LoeweAppLanguage, strings: LoeweStrings): String = buildString {
        append("{\n")
        append("  \"format\": \"loewe-buddy-localization-v1\",\n")
        append("  \"language\": \"").append(language.code).append("\",\n")
        append("  \"nativeLabel\": \"").append(esc(language.nativeLabel)).append("\",\n")
        append("  \"entries\": {\n")
        entries.forEachIndexed { idx, entry ->
            val comma = if (idx < entries.lastIndex) "," else ""
            append("    \"").append(esc(entry.key)).append("\": \"")
                .append(esc(entry.getter(strings))).append("\"").append(comma).append("\n")
        }
        append("  }\n")
        append("}\n")
    }

    fun parseOverridesJson(json: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val blockStart = json.indexOf("\"entries\"")
        val content = if (blockStart >= 0) {
            val brace = json.indexOf('{', blockStart)
            if (brace >= 0) json.substring(brace + 1) else json
        } else {
            json
        }
        val regex = Regex("\"([^\"]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        regex.findAll(content).forEach { match ->
            val key = unesc(match.groupValues[1])
            val value = unesc(match.groupValues[2])
            if (key in byKey && value.isNotBlank()) {
                result[key] = value
            }
        }
        return result
    }

    private fun spec(
        key: String,
        category: String,
        getter: (LoeweStrings) -> String,
        setter: (LoeweStrings, String) -> LoeweStrings,
    ) = LocalizationEntrySpec(key, category, getter, setter)

    private fun esc(s: String): String = buildString(s.length + 4) {
        s.forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
    }

    private fun unesc(s: String): String = buildString(s.length) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '"' -> append('"')
                    '\\' -> append('\\')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    else -> append(s[i + 1])
                }
                i += 2
            } else {
                append(c)
                i++
            }
        }
    }
}

/**
 * Lokaler Speicher für benutzerdefinierte Sprach-Überschreibungen pro Sprache inkl. JSON-Export.
 */
class LoeweLocalizationStore(
    context: Context,
) {
    private val dir = File(context.applicationContext.filesDir, "localizations").apply { mkdirs() }

    private fun fileFor(language: LoeweAppLanguage): File = File(dir, "overrides_${language.code}.json")

    @Synchronized
    fun loadOverrides(language: LoeweAppLanguage): Map<String, String> {
        val f = fileFor(language)
        if (!f.exists()) return emptyMap()
        return runCatching {
            LocalizationCatalog.parseOverridesJson(f.readText(Charsets.UTF_8))
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun saveOverride(language: LoeweAppLanguage, key: String, value: String): Map<String, String> {
        val updated = loadOverrides(language).toMutableMap()
        val clean = value.trim()
        if (clean.isBlank()) {
            updated.remove(key)
        } else {
            updated[key] = clean
        }
        persistOverrides(language, updated)
        return updated
    }

    @Synchronized
    fun saveAllOverrides(language: LoeweAppLanguage, overrides: Map<String, String>): Map<String, String> {
        val clean = overrides.mapValues { it.value.trim() }.filterValues { it.isNotBlank() }
        persistOverrides(language, clean)
        return clean
    }

    @Synchronized
    fun clearOverrides(language: LoeweAppLanguage) {
        runCatching { fileFor(language).delete() }
    }

    @Synchronized
    fun clearAllOverrides() {
        runCatching {
            LoeweAppLanguage.entries.forEach { fileFor(it).delete() }
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    fun exportLanguagePackToFile(context: Context, language: LoeweAppLanguage, strings: LoeweStrings): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "loewe_buddy_i18n_${language.code}.json")
        file.writeText(LocalizationCatalog.exportFullLanguagePackJson(language, strings), Charsets.UTF_8)
        return file
    }

    private fun persistOverrides(language: LoeweAppLanguage, map: Map<String, String>) {
        runCatching {
            dir.mkdirs()
            val json = buildString {
                append("{\n  \"entries\": {\n")
                val list = map.entries.toList()
                list.forEachIndexed { idx, (k, v) ->
                    val comma = if (idx < list.lastIndex) "," else ""
                    val ek = k.replace("\\", "\\\\").replace("\"", "\\\"")
                    val ev = v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
                    append("    \"").append(ek).append("\": \"").append(ev).append("\"").append(comma).append("\n")
                }
                append("  }\n}\n")
            }
            fileFor(language).writeText(json, Charsets.UTF_8)
        }
    }
}
