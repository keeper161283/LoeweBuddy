package de.loewe.remote.data.persistence

import android.content.Context
import de.loewe.remote.data.soap.ChannelItem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Lokale Sicherung einer kompletten Loewe-Sendertabelle / Favoritenliste
 * (inkl. exakter Reihenfolge, Sendername, Programmplatz & `channel://`-Locator zum Rückschreiben auf den TV).
 */
data class ChannelListBackupSnapshot(
    val id: String = UUID.randomUUID().toString(),
    val tvId: String,
    val tvName: String,
    val listName: String,
    val listViewId: String,
    val savedAtMs: Long = System.currentTimeMillis(),
    val channels: List<ChannelItem>,
)

interface ChannelBackupStore {
    fun loadAll(): List<ChannelListBackupSnapshot>
    fun save(snapshot: ChannelListBackupSnapshot): List<ChannelListBackupSnapshot>
    fun delete(backupId: String): List<ChannelListBackupSnapshot>
    fun clearAll(): List<ChannelListBackupSnapshot> = emptyList()
}

class LoeweChannelBackupStore(
    context: Context,
) : ChannelBackupStore {

    private val backupDir = File(context.applicationContext.filesDir, "channel_backups").apply { mkdirs() }
    private val storeFile = File(backupDir, "backups_v1.json")

    @Synchronized
    override fun loadAll(): List<ChannelListBackupSnapshot> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            ChannelBackupJsonCodec.decodeList(storeFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    @Synchronized
    override fun save(snapshot: ChannelListBackupSnapshot): List<ChannelListBackupSnapshot> {
        val updated = (listOf(snapshot) + loadAll().filterNot { it.id == snapshot.id }).take(30)
        runCatching {
            backupDir.mkdirs()
            storeFile.writeText(ChannelBackupJsonCodec.encodeList(updated), Charsets.UTF_8)
        }
        return updated
    }

    @Synchronized
    override fun delete(backupId: String): List<ChannelListBackupSnapshot> {
        val updated = loadAll().filterNot { it.id == backupId }
        runCatching {
            backupDir.mkdirs()
            storeFile.writeText(ChannelBackupJsonCodec.encodeList(updated), Charsets.UTF_8)
        }
        return updated
    }

    @Synchronized
    override fun clearAll(): List<ChannelListBackupSnapshot> {
        runCatching {
            storeFile.delete()
            backupDir.listFiles()?.forEach { it.delete() }
        }
        return emptyList()
    }

    fun exportSnapshotToFile(context: Context, snapshot: ChannelListBackupSnapshot): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = snapshot.listName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32).ifBlank { "channels" }
        val file = File(exportDir, "loewe_channels_${safeName}_${snapshot.savedAtMs}.json")
        file.writeText(ChannelBackupJsonCodec.encodeSingle(snapshot), Charsets.UTF_8)
        return file
    }

    fun exportSnapshotToZipFile(context: Context, snapshot: ChannelListBackupSnapshot): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = snapshot.listName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32).ifBlank { "channels" }
        val file = File(exportDir, "loewe_channels_${safeName}_${snapshot.savedAtMs}.zip")
        file.writeBytes(ChannelBackupZipCodec.encodeZip(listOf(snapshot)))
        return file
    }
}

/**
 * Ergebnis des intelligenten Multi-TV-Sender-Matchings beim Spiegeln einer Sendertabelle
 * zwischen zwei verschiedenen Loewe-TVs (unterschiedliche Empfangs-UUIDs/Locators).
 */
data class MultiTvMirrorPlan(
    val matchedChannels: List<ChannelItem>,
    val unmatchedNames: List<String>,
    val exactLocatorMatches: Int,
    val nameMatchedCount: Int,
)

/**
 * Ordnet Sender eines Quell-Backups (TV A) zuverlässig den realen `ChannelItem`-Einträgen
 * (inkl. korrektem `locator`/`uuid`) eines Ziel-TVs (TV B) zu.
 */
object MultiTvChannelMirrorMatcher {
    fun buildMirrorPlan(
        sourceChannels: List<ChannelItem>,
        targetCatalog: List<ChannelItem>,
    ): MultiTvMirrorPlan {
        if (sourceChannels.isEmpty() || targetCatalog.isEmpty()) {
            return MultiTvMirrorPlan(
                matchedChannels = emptyList(),
                unmatchedNames = sourceChannels.map { it.caption }.filter { it.isNotBlank() },
                exactLocatorMatches = 0,
                nameMatchedCount = 0,
            )
        }
        val byLocator = targetCatalog
            .filter { it.locator.isNotBlank() }
            .associateBy { it.locator.trim().lowercase(Locale.ROOT) }
        val byExactNorm = HashMap<String, MutableList<ChannelItem>>()
        val byBaseNorm = HashMap<String, MutableList<ChannelItem>>()
        for (ch in targetCatalog) {
            if (ch.isExternalInput) continue
            val exact = normalizeExact(ch.caption)
            if (exact.isNotBlank()) byExactNorm.getOrPut(exact) { mutableListOf() }.add(ch)
            val base = normalizeBase(ch.caption)
            if (base.isNotBlank()) byBaseNorm.getOrPut(base) { mutableListOf() }.add(ch)
        }

        val matched = ArrayList<ChannelItem>()
        val unmatched = ArrayList<String>()
        val usedTargetLocators = HashSet<String>()
        var exactLocatorCount = 0
        var nameMatchCount = 0

        for (src in sourceChannels) {
            if (src.isExternalInput) continue
            val locKey = src.locator.trim().lowercase(Locale.ROOT)
            val exactLocHit = locKey.takeIf { it.isNotBlank() }?.let { byLocator[it] }
                ?.takeIf { usedTargetLocators.add(it.locator.ifBlank { it.uuid }) }
            if (exactLocHit != null) {
                matched.add(exactLocHit)
                exactLocatorCount++
                continue
            }

            val exactName = normalizeExact(src.caption)
            val exactNameHit = byExactNorm[exactName]
                ?.firstOrNull { usedTargetLocators.add(it.locator.ifBlank { it.uuid }) }
            if (exactNameHit != null) {
                matched.add(exactNameHit)
                nameMatchCount++
                continue
            }

            val baseName = normalizeBase(src.caption)
            val baseNameHit = byBaseNorm[baseName]
                ?.sortedByDescending { it.caption.contains("HD", ignoreCase = true) == src.caption.contains("HD", ignoreCase = true) }
                ?.firstOrNull { usedTargetLocators.add(it.locator.ifBlank { it.uuid }) }
            if (baseNameHit != null) {
                matched.add(baseNameHit)
                nameMatchCount++
                continue
            }

            if (src.caption.isNotBlank()) unmatched.add(src.caption)
        }

        return MultiTvMirrorPlan(
            matchedChannels = matched,
            unmatchedNames = unmatched,
            exactLocatorMatches = exactLocatorCount,
            nameMatchedCount = nameMatchCount,
        )
    }

    private fun normalizeExact(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9äöüß]"), "")

    private fun normalizeBase(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\b(uhd|hd|sd|plus|\\+|d|at|ch|austria|schweiz|germany|de)\\b"), "")
            .replace(Regex("[^a-z0-9äöüß]"), "")
}

/**
 * ZIP-Codec für portablen Export & Import von Sendertabellen-Backups (`.zip` mit `channels.json`).
 * Unterstützt beim Import transparent sowohl `.zip`-Archive als auch unkomprimiertes `.json`.
 */
object ChannelBackupZipCodec {
    private const val ENTRY_NAME = "loewe_channels.json"

    fun encodeZip(snapshots: List<ChannelListBackupSnapshot>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry(ENTRY_NAME))
            val json = if (snapshots.size == 1) {
                ChannelBackupJsonCodec.encodeSingle(snapshots.first())
            } else {
                ChannelBackupJsonCodec.encodeList(snapshots)
            }
            zos.write(json.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    fun decodeAnyBytes(raw: ByteArray): List<ChannelListBackupSnapshot> {
        if (raw.isEmpty()) return emptyList()
        // ZIP magic header: PK\x03\x04
        if (raw.size >= 4 && raw[0] == 0x50.toByte() && raw[1] == 0x4B.toByte()) {
            val collected = ArrayList<ChannelListBackupSnapshot>()
            ZipInputStream(ByteArrayInputStream(raw)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".json", ignoreCase = true)) {
                        val content = zis.readBytes().toString(Charsets.UTF_8)
                        collected.addAll(ChannelBackupJsonCodec.decodeList(content))
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            return collected
        }
        return ChannelBackupJsonCodec.decodeList(raw.toString(Charsets.UTF_8))
    }
}

/**
 * Abhängigkeitsfreier, JVM- & Android-kompatibler JSON-Codec für Sendertabellen-Backups.
 */
object ChannelBackupJsonCodec {

    fun encodeSingle(snapshot: ChannelListBackupSnapshot): String = buildString {
        append("{")
        append("\"version\":1,")
        append("\"id\":\"").append(esc(snapshot.id)).append("\",")
        append("\"tvId\":\"").append(esc(snapshot.tvId)).append("\",")
        append("\"tvName\":\"").append(esc(snapshot.tvName)).append("\",")
        append("\"listName\":\"").append(esc(snapshot.listName)).append("\",")
        append("\"listViewId\":\"").append(esc(snapshot.listViewId)).append("\",")
        append("\"savedAtMs\":").append(snapshot.savedAtMs).append(",")
        append("\"channels\":[")
        snapshot.channels.forEachIndexed { idx, ch ->
            if (idx > 0) append(",")
            append("{")
            append("\"uuid\":\"").append(esc(ch.uuid)).append("\",")
            append("\"caption\":\"").append(esc(ch.caption)).append("\",")
            append("\"channelNumber\":").append(ch.channelNumber ?: (idx + 1)).append(",")
            append("\"locator\":\"").append(esc(ch.locator)).append("\",")
            append("\"mediaType\":\"").append(esc(ch.mediaType)).append("\"")
            append("}")
        }
        append("]}")
    }

    fun encodeList(snapshots: List<ChannelListBackupSnapshot>): String =
        snapshots.joinToString(prefix = "[", postfix = "]", separator = ",") { encodeSingle(it) }

    fun decodeList(json: String): List<ChannelListBackupSnapshot> {
        val trimmed = json.trim()
        if (trimmed.isBlank()) return emptyList()
        val objects = if (trimmed.startsWith("[")) {
            splitTopLevelObjects(trimmed.substring(1, trimmed.length - 1))
        } else if (trimmed.startsWith("{")) {
            listOf(trimmed)
        } else {
            emptyList()
        }
        return objects.mapNotNull { decodeSingle(it) }
    }

    fun decodeSingle(obj: String): ChannelListBackupSnapshot? {
        val listName = extractString(obj, "listName") ?: return null
        val id = extractString(obj, "id").orEmpty().ifBlank { UUID.randomUUID().toString() }
        val tvId = extractString(obj, "tvId").orEmpty()
        val tvName = extractString(obj, "tvName").orEmpty()
        val listViewId = extractString(obj, "listViewId").orEmpty()
        val savedAtMs = extractLong(obj, "savedAtMs") ?: System.currentTimeMillis()
        val channelsBlock = extractArrayContent(obj, "channels").orEmpty()
        val channels = splitTopLevelObjects(channelsBlock).mapIndexedNotNull { idx, chObj ->
            val caption = extractString(chObj, "caption").orEmpty()
            val locator = extractString(chObj, "locator").orEmpty()
            if (caption.isBlank() && locator.isBlank()) return@mapIndexedNotNull null
            ChannelItem(
                uuid = extractString(chObj, "uuid").orEmpty(),
                caption = caption.ifBlank { "Sender ${idx + 1}" },
                channelNumber = extractLong(chObj, "channelNumber")?.toInt() ?: (idx + 1),
                locator = locator,
                mediaType = extractString(chObj, "mediaType").orEmpty().ifBlank { "tv" },
            )
        }
        return ChannelListBackupSnapshot(
            id = id,
            tvId = tvId,
            tvName = tvName,
            listName = listName,
            listViewId = listViewId,
            savedAtMs = savedAtMs,
            channels = channels,
        )
    }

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

    private fun extractString(json: String, key: String): String? {
        val marker = "\"$key\":\""
        val start = json.indexOf(marker)
        if (start < 0) return null
        val sb = StringBuilder()
        var i = start + marker.length
        while (i < json.length) {
            val c = json[i]
            if (c == '\\' && i + 1 < json.length) {
                sb.append(c).append(json[i + 1])
                i += 2
            } else if (c == '"') {
                return unesc(sb.toString())
            } else {
                sb.append(c)
                i++
            }
        }
        return null
    }

    private fun extractLong(json: String, key: String): Long? {
        val marker = "\"$key\":"
        val start = json.indexOf(marker)
        if (start < 0) return null
        val from = start + marker.length
        var i = from
        while (i < json.length && (json[i].isDigit() || json[i] == '-')) i++
        return json.substring(from, i).toLongOrNull()
    }

    private fun extractArrayContent(json: String, key: String): String? {
        val marker = "\"$key\":["
        val start = json.indexOf(marker)
        if (start < 0) return null
        var depth = 0
        var inString = false
        var i = start + marker.length - 1
        val contentStart = i + 1
        while (i < json.length) {
            val c = json[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else {
                when (c) {
                    '"' -> inString = true
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) return json.substring(contentStart, i)
                    }
                }
            }
            i++
        }
        return null
    }

    private fun splitTopLevelObjects(content: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var inString = false
        var objStart = -1
        var i = 0
        while (i < content.length) {
            val c = content[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> {
                        if (depth == 0) objStart = i
                        depth++
                    }
                    '}' -> {
                        depth--
                        if (depth == 0 && objStart >= 0) {
                            result.add(content.substring(objStart, i + 1))
                            objStart = -1
                        }
                    }
                }
            }
            i++
        }
        return result
    }
}
