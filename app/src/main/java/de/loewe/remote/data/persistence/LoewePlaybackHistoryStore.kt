package de.loewe.remote.data.persistence

import android.content.Context
import java.io.File

/**
 * Gecachte DLNA-Wiedergabe (max. 5 letzte Einträge) inkl. exaktem Wiedergabezeitpunkt
 * für 1-Tipp-Wiederaufnahme an derselben Stelle per `AVTransport:Seek`.
 */
data class RecentDlnaPlayback(
    val url: String,
    val title: String,
    val mimeType: String = "audio/mpeg",
    val sourceName: String = "",
    val positionSeconds: Int = 0,
    val durationSeconds: Int = 0,
    val isAudio: Boolean = false,
    val savedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Gecachte YouTube-Wiedergabe (max. 5 letzte Einträge) inkl. gespeicherter Zeitposition
 * zum nahtlosen Fortsetzen am TV oder im Assist-Media-OLED.
 */
data class RecentYouTubePlayback(
    val videoId: String,
    val title: String,
    val channelTitle: String = "",
    val durationText: String = "",
    val thumbnailUrl: String = "",
    val positionSeconds: Int = 0,
    val savedAtMs: Long = System.currentTimeMillis(),
)

data class PlaybackHistorySnapshot(
    val recentDlna: List<RecentDlnaPlayback> = emptyList(),
    val recentYouTube: List<RecentYouTubePlayback> = emptyList(),
)

interface PlaybackHistoryStore {
    fun load(): PlaybackHistorySnapshot
    fun recordDlna(entry: RecentDlnaPlayback): PlaybackHistorySnapshot
    fun updateDlnaPosition(url: String, positionSeconds: Int, durationSeconds: Int): PlaybackHistorySnapshot
    fun recordYouTube(entry: RecentYouTubePlayback): PlaybackHistorySnapshot
    fun updateYouTubePosition(videoId: String, positionSeconds: Int): PlaybackHistorySnapshot
    fun clearAll(): PlaybackHistorySnapshot = PlaybackHistorySnapshot()
}

class LoewePlaybackHistoryStore(
    context: Context,
) : PlaybackHistoryStore {

    private val file = File(context.applicationContext.filesDir, "playback_history_v1.json")

    @Synchronized
    override fun load(): PlaybackHistorySnapshot {
        if (!file.exists()) return PlaybackHistorySnapshot()
        return runCatching {
            PlaybackHistoryJsonCodec.decode(file.readText(Charsets.UTF_8))
        }.getOrDefault(PlaybackHistorySnapshot())
    }

    @Synchronized
    override fun recordDlna(entry: RecentDlnaPlayback): PlaybackHistorySnapshot {
        val current = load()
        val updatedDlna = PlaybackHistoryJsonCodec.upsertDlna(current.recentDlna, entry)
        return persist(current.copy(recentDlna = updatedDlna))
    }

    @Synchronized
    override fun updateDlnaPosition(url: String, positionSeconds: Int, durationSeconds: Int): PlaybackHistorySnapshot {
        val current = load()
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return current
        val existing = current.recentDlna.firstOrNull { it.url == cleanUrl } ?: return current
        val updatedEntry = existing.copy(
            positionSeconds = positionSeconds.coerceAtLeast(0),
            durationSeconds = if (durationSeconds > 0) durationSeconds else existing.durationSeconds,
            savedAtMs = System.currentTimeMillis(),
        )
        val updatedList = current.recentDlna.map { if (it.url == cleanUrl) updatedEntry else it }
        return persist(current.copy(recentDlna = updatedList))
    }

    @Synchronized
    override fun recordYouTube(entry: RecentYouTubePlayback): PlaybackHistorySnapshot {
        val current = load()
        val updatedYt = PlaybackHistoryJsonCodec.upsertYouTube(current.recentYouTube, entry)
        return persist(current.copy(recentYouTube = updatedYt))
    }

    @Synchronized
    override fun updateYouTubePosition(videoId: String, positionSeconds: Int): PlaybackHistorySnapshot {
        val current = load()
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return current
        val existing = current.recentYouTube.firstOrNull { it.videoId == cleanId } ?: return current
        val updatedEntry = existing.copy(
            positionSeconds = positionSeconds.coerceAtLeast(0),
            savedAtMs = System.currentTimeMillis(),
        )
        val updatedList = current.recentYouTube.map { if (it.videoId == cleanId) updatedEntry else it }
        return persist(current.copy(recentYouTube = updatedList))
    }

    @Synchronized
    override fun clearAll(): PlaybackHistorySnapshot {
        runCatching { file.delete() }
        return PlaybackHistorySnapshot()
    }

    private fun persist(snapshot: PlaybackHistorySnapshot): PlaybackHistorySnapshot {
        runCatching {
            file.writeText(PlaybackHistoryJsonCodec.encode(snapshot), Charsets.UTF_8)
        }
        return snapshot
    }
}

object PlaybackHistoryJsonCodec {
    const val MAX_ITEMS = 5

    fun upsertDlna(
        current: List<RecentDlnaPlayback>,
        entry: RecentDlnaPlayback,
    ): List<RecentDlnaPlayback> {
        val cleanUrl = entry.url.trim()
        if (cleanUrl.isBlank()) return current
        val existing = current.firstOrNull { it.url == cleanUrl }
        val merged = entry.copy(
            url = cleanUrl,
            positionSeconds = if (entry.positionSeconds > 0) entry.positionSeconds else (existing?.positionSeconds ?: 0),
            durationSeconds = if (entry.durationSeconds > 0) entry.durationSeconds else (existing?.durationSeconds ?: 0),
        )
        return (listOf(merged) + current.filterNot { it.url == cleanUrl }).take(MAX_ITEMS)
    }

    fun upsertYouTube(
        current: List<RecentYouTubePlayback>,
        entry: RecentYouTubePlayback,
    ): List<RecentYouTubePlayback> {
        val cleanId = entry.videoId.trim()
        if (cleanId.isBlank()) return current
        val existing = current.firstOrNull { it.videoId == cleanId }
        val merged = entry.copy(
            videoId = cleanId,
            positionSeconds = if (entry.positionSeconds > 0) entry.positionSeconds else (existing?.positionSeconds ?: 0),
        )
        return (listOf(merged) + current.filterNot { it.videoId == cleanId }).take(MAX_ITEMS)
    }

    fun encode(snapshot: PlaybackHistorySnapshot): String = buildString {
        append("{\"version\":1,\"dlna\":[")
        snapshot.recentDlna.take(MAX_ITEMS).forEachIndexed { idx, item ->
            if (idx > 0) append(",")
            append("{")
            append("\"url\":\"").append(esc(item.url)).append("\",")
            append("\"title\":\"").append(esc(item.title)).append("\",")
            append("\"mimeType\":\"").append(esc(item.mimeType)).append("\",")
            append("\"sourceName\":\"").append(esc(item.sourceName)).append("\",")
            append("\"positionSeconds\":").append(item.positionSeconds).append(",")
            append("\"durationSeconds\":").append(item.durationSeconds).append(",")
            append("\"isAudio\":").append(item.isAudio).append(",")
            append("\"savedAtMs\":").append(item.savedAtMs)
            append("}")
        }
        append("],\"youtube\":[")
        snapshot.recentYouTube.take(MAX_ITEMS).forEachIndexed { idx, item ->
            if (idx > 0) append(",")
            append("{")
            append("\"videoId\":\"").append(esc(item.videoId)).append("\",")
            append("\"title\":\"").append(esc(item.title)).append("\",")
            append("\"channelTitle\":\"").append(esc(item.channelTitle)).append("\",")
            append("\"durationText\":\"").append(esc(item.durationText)).append("\",")
            append("\"thumbnailUrl\":\"").append(esc(item.thumbnailUrl)).append("\",")
            append("\"positionSeconds\":").append(item.positionSeconds).append(",")
            append("\"savedAtMs\":").append(item.savedAtMs)
            append("}")
        }
        append("]}")
    }

    fun decode(json: String): PlaybackHistorySnapshot {
        val dlnaBlock = extractArray(json, "dlna").orEmpty()
        val ytBlock = extractArray(json, "youtube").orEmpty()
        val dlna = splitObjects(dlnaBlock).mapNotNull { obj ->
            val url = extractString(obj, "url").orEmpty()
            val title = extractString(obj, "title").orEmpty()
            if (url.isBlank()) return@mapNotNull null
            RecentDlnaPlayback(
                url = url,
                title = title.ifBlank { "DLNA-Medium" },
                mimeType = extractString(obj, "mimeType").orEmpty().ifBlank { "audio/mpeg" },
                sourceName = extractString(obj, "sourceName").orEmpty(),
                positionSeconds = extractLong(obj, "positionSeconds")?.toInt() ?: 0,
                durationSeconds = extractLong(obj, "durationSeconds")?.toInt() ?: 0,
                isAudio = extractBoolean(obj, "isAudio") ?: false,
                savedAtMs = extractLong(obj, "savedAtMs") ?: 0L,
            )
        }.take(MAX_ITEMS)
        val youtube = splitObjects(ytBlock).mapNotNull { obj ->
            val vid = extractString(obj, "videoId").orEmpty()
            if (vid.isBlank()) return@mapNotNull null
            RecentYouTubePlayback(
                videoId = vid,
                title = extractString(obj, "title").orEmpty().ifBlank { vid },
                channelTitle = extractString(obj, "channelTitle").orEmpty(),
                durationText = extractString(obj, "durationText").orEmpty(),
                thumbnailUrl = extractString(obj, "thumbnailUrl").orEmpty(),
                positionSeconds = extractLong(obj, "positionSeconds")?.toInt() ?: 0,
                savedAtMs = extractLong(obj, "savedAtMs") ?: 0L,
            )
        }.take(MAX_ITEMS)
        return PlaybackHistorySnapshot(recentDlna = dlna, recentYouTube = youtube)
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

    private fun extractBoolean(json: String, key: String): Boolean? {
        val marker = "\"$key\":"
        val start = json.indexOf(marker)
        if (start < 0) return null
        val rest = json.substring(start + marker.length).trimStart()
        return when {
            rest.startsWith("true") -> true
            rest.startsWith("false") -> false
            else -> null
        }
    }

    private fun extractArray(json: String, key: String): String? {
        val marker = "\"$key\":["
        val start = json.indexOf(marker)
        if (start < 0) return null
        var depth = 0
        var inStr = false
        var i = start + marker.length - 1
        val contentStart = i + 1
        while (i < json.length) {
            val c = json[i]
            if (inStr) {
                if (c == '\\') i++ else if (c == '"') inStr = false
            } else {
                when (c) {
                    '"' -> inStr = true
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

    private fun splitObjects(content: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var inStr = false
        var start = -1
        var i = 0
        while (i < content.length) {
            val c = content[i]
            if (inStr) {
                if (c == '\\') i++ else if (c == '"') inStr = false
            } else {
                when (c) {
                    '"' -> inStr = true
                    '{' -> {
                        if (depth == 0) start = i
                        depth++
                    }
                    '}' -> {
                        depth--
                        if (depth == 0 && start >= 0) {
                            out.add(content.substring(start, i + 1))
                            start = -1
                        }
                    }
                }
            }
            i++
        }
        return out
    }
}
