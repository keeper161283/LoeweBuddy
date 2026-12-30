package de.loewe.remote.data.persistence

import android.content.Context
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.soap.ChannelListSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Dauerhaft auf dem Endgerät gespeicherte Sendertabellen eines einzelnen Loewe TVs.
 *
 * Ermöglicht schnellen TV-Wechsel, Offline-Browse aller bekannten Senderlisten und
 * gültiges Web-EPG + E-Mail-Timer (Mobile Recording) auch außerhalb des Heimnetzes.
 */
data class StoredTvChannelTables(
    val tvId: String,
    val savedAtMs: Long = 0L,
    val activeChannelListView: String = "",
    val channelLists: List<ChannelListSummary> = emptyList(),
    val channelsByView: Map<String, List<ChannelItem>> = emptyMap(),
) {
    fun resolveView(preferredView: String): String {
        if (preferredView.isNotBlank() && channelsByView[preferredView]?.isNotEmpty() == true) {
            return preferredView
        }
        if (activeChannelListView.isNotBlank() && channelsByView[activeChannelListView]?.isNotEmpty() == true) {
            return activeChannelListView
        }
        return channelsByView.entries.firstOrNull { it.value.isNotEmpty() }?.key
            ?: preferredView.ifBlank { activeChannelListView }
    }

    fun channelsForView(viewId: String): List<ChannelItem> {
        if (viewId.isNotBlank()) {
            channelsByView[viewId]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        if (activeChannelListView.isNotBlank()) {
            channelsByView[activeChannelListView]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return channelsByView.values.firstOrNull { it.isNotEmpty() }.orEmpty()
    }
}

/**
 * Abstraktion für persistente Sendertabellen pro TV-Profil (erleichtert Unit-Tests).
 */
interface OfflineChannelTablesStore {
    suspend fun load(tvId: String): StoredTvChannelTables?
    suspend fun save(
        tvId: String,
        activeChannelListView: String,
        channelLists: List<ChannelListSummary>,
        viewId: String,
        channels: List<ChannelItem>,
    ): StoredTvChannelTables
    suspend fun updateActiveView(tvId: String, activeChannelListView: String)
    suspend fun delete(tvId: String)
    suspend fun clearAll() {}
}

/**
 * Dateibasierter Speicher im dauerhaften App-Verzeichnis (`filesDir/loewe_offline_channels`),
 * sodass Android die gespeicherten TV-Sendertabellen unterwegs niemals als Cache verwirft.
 */
class LoeweOfflineChannelStore(
    private val storageDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : OfflineChannelTablesStore {

    constructor(context: Context) : this(
        storageDir = File(context.applicationContext.filesDir, "loewe_offline_channels"),
    )

    private val mutex = Mutex()
    private val memoryCache = HashMap<String, StoredTvChannelTables>()

    override suspend fun load(tvId: String): StoredTvChannelTables? {
        val key = tvId.trim()
        if (key.isBlank()) return null
        return mutex.withLock {
            memoryCache[key]?.let { return@withLock it }
            val loaded = withContext(ioDispatcher) {
                val file = fileFor(key)
                if (!file.exists()) return@withContext null
                runCatching {
                    OfflineChannelTablesCodec.decode(file.readText(Charsets.UTF_8))
                }.getOrNull()
            }
            if (loaded != null) {
                memoryCache[key] = loaded
            }
            loaded
        }
    }

    override suspend fun save(
        tvId: String,
        activeChannelListView: String,
        channelLists: List<ChannelListSummary>,
        viewId: String,
        channels: List<ChannelItem>,
    ): StoredTvChannelTables {
        val key = tvId.trim()
        val now = clockMs()
        if (key.isBlank()) {
            return StoredTvChannelTables(
                tvId = key,
                savedAtMs = now,
                activeChannelListView = activeChannelListView,
                channelLists = channelLists,
                channelsByView = if (viewId.isNotBlank() && channels.isNotEmpty()) mapOf(viewId to channels) else emptyMap(),
            )
        }
        return mutex.withLock {
            val existing = memoryCache[key] ?: withContext(ioDispatcher) {
                val file = fileFor(key)
                if (!file.exists()) null else runCatching { OfflineChannelTablesCodec.decode(file.readText(Charsets.UTF_8)) }.getOrNull()
            }

            val mergedLists = if (channelLists.isNotEmpty()) channelLists else existing?.channelLists.orEmpty()
            val mergedChannelsByView = LinkedHashMap<String, List<ChannelItem>>()
            existing?.channelsByView?.forEach { (k, v) ->
                if (v.isNotEmpty()) mergedChannelsByView[k] = v
            }
            val effectiveViewKey = viewId.trim().ifBlank { activeChannelListView.trim() }
            if (effectiveViewKey.isNotBlank() && channels.isNotEmpty()) {
                mergedChannelsByView[effectiveViewKey] = channels
            }

            val updated = StoredTvChannelTables(
                tvId = key,
                savedAtMs = now,
                activeChannelListView = activeChannelListView.trim()
                    .ifBlank { effectiveViewKey }
                    .ifBlank { existing?.activeChannelListView.orEmpty() },
                channelLists = mergedLists,
                channelsByView = mergedChannelsByView,
            )
            memoryCache[key] = updated
            withContext(ioDispatcher) {
                writeAtomically(fileFor(key), OfflineChannelTablesCodec.encode(updated))
            }
            updated
        }
    }

    override suspend fun updateActiveView(tvId: String, activeChannelListView: String) {
        val key = tvId.trim()
        val cleanView = activeChannelListView.trim()
        if (key.isBlank() || cleanView.isBlank()) return
        mutex.withLock {
            val existing = memoryCache[key] ?: withContext(ioDispatcher) {
                val file = fileFor(key)
                if (!file.exists()) null else runCatching { OfflineChannelTablesCodec.decode(file.readText(Charsets.UTF_8)) }.getOrNull()
            } ?: return@withLock
            if (existing.activeChannelListView == cleanView) return@withLock
            val updated = existing.copy(activeChannelListView = cleanView)
            memoryCache[key] = updated
            withContext(ioDispatcher) {
                writeAtomically(fileFor(key), OfflineChannelTablesCodec.encode(updated))
            }
        }
    }

    override suspend fun delete(tvId: String) {
        val key = tvId.trim()
        if (key.isBlank()) return
        mutex.withLock {
            memoryCache.remove(key)
            withContext(ioDispatcher) {
                runCatching { fileFor(key).delete() }
            }
        }
    }

    override suspend fun clearAll() {
        mutex.withLock {
            memoryCache.clear()
            withContext(ioDispatcher) {
                runCatching {
                    storageDir.listFiles()?.forEach { it.delete() }
                }
            }
        }
    }

    private fun fileFor(tvId: String): File {
        val safeName = tvId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        return File(storageDir, "tv_${safeName}.tsv")
    }

    private fun writeAtomically(target: File, content: String) {
        runCatching {
            if (!storageDir.exists()) storageDir.mkdirs()
            val tmp = File(storageDir, "${target.name}.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (target.exists() && !tmp.renameTo(target)) {
                target.writeText(content, Charsets.UTF_8)
                tmp.delete()
            } else if (!target.exists()) {
                tmp.renameTo(target)
            }
        }
    }
}

/**
 * Abhängigkeitsfreier, JVM- & Android-kompatibler Serializer für [StoredTvChannelTables].
 */
internal object OfflineChannelTablesCodec {
    private const val RECORD_SEP = "\n"
    private const val FIELD_SEP = "\t"

    fun encode(tables: StoredTvChannelTables): String {
        val lines = ArrayList<String>(1 + tables.channelLists.size + tables.channelsByView.values.sumOf { it.size })
        lines += listOf(
            "META",
            tables.tvId,
            tables.savedAtMs.toString(),
            tables.activeChannelListView,
        ).joinToString(FIELD_SEP) { escape(it) }

        tables.channelLists.forEach { list ->
            lines += listOf(
                "LIST",
                list.uuid,
                list.view,
                list.name,
                list.mediaType,
                list.itemCount?.toString().orEmpty(),
            ).joinToString(FIELD_SEP) { escape(it) }
        }

        tables.channelsByView.forEach { (viewId, items) ->
            items.forEach { ch ->
                lines += listOf(
                    "CH",
                    viewId,
                    ch.uuid,
                    ch.caption,
                    ch.channelNumber?.toString().orEmpty(),
                    ch.locator,
                    ch.streamingUrl.orEmpty(),
                    ch.thumbnailUrl.orEmpty(),
                    ch.mediaType,
                ).joinToString(FIELD_SEP) { escape(it) }
            }
        }
        return lines.joinToString(RECORD_SEP)
    }

    fun decode(raw: String): StoredTvChannelTables? {
        if (raw.isBlank()) return null
        var tvId = ""
        var savedAtMs = 0L
        var activeView = ""
        val lists = mutableListOf<ChannelListSummary>()
        val channelsByView = LinkedHashMap<String, MutableList<ChannelItem>>()

        raw.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split(FIELD_SEP).map { unescape(it) }
            when (parts.firstOrNull()) {
                "META" -> {
                    tvId = parts.getOrNull(1).orEmpty()
                    savedAtMs = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                    activeView = parts.getOrNull(3).orEmpty()
                }
                "LIST" -> {
                    if (parts.size >= 4) {
                        lists += ChannelListSummary(
                            uuid = parts.getOrNull(1).orEmpty(),
                            view = parts.getOrNull(2).orEmpty(),
                            name = parts.getOrNull(3).orEmpty(),
                            mediaType = parts.getOrNull(4).orEmpty(),
                            itemCount = parts.getOrNull(5)?.toIntOrNull(),
                        )
                    }
                }
                "CH" -> {
                    val viewId = parts.getOrNull(1).orEmpty()
                    if (viewId.isNotBlank() && parts.size >= 6) {
                        val item = ChannelItem(
                            uuid = parts.getOrNull(2).orEmpty(),
                            caption = parts.getOrNull(3).orEmpty(),
                            channelNumber = parts.getOrNull(4)?.toIntOrNull(),
                            locator = parts.getOrNull(5).orEmpty(),
                            streamingUrl = parts.getOrNull(6)?.takeIf { it.isNotBlank() },
                            thumbnailUrl = parts.getOrNull(7)?.takeIf { it.isNotBlank() },
                            mediaType = parts.getOrNull(8).orEmpty(),
                        )
                        channelsByView.getOrPut(viewId) { mutableListOf() }.add(item)
                    }
                }
            }
        }

        if (tvId.isBlank() && lists.isEmpty() && channelsByView.isEmpty()) return null
        return StoredTvChannelTables(
            tvId = tvId,
            savedAtMs = savedAtMs,
            activeChannelListView = activeView,
            channelLists = lists,
            channelsByView = channelsByView,
        )
    }

    private fun escape(value: String): String =
        value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")

    private fun unescape(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    '\\' -> sb.append('\\')
                    else -> sb.append(value[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
