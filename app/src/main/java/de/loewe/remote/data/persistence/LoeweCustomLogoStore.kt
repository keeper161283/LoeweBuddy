package de.loewe.remote.data.persistence

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import de.loewe.remote.ui.components.EuropeanStationLogoCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Benutzerdefiniertes Senderlogo (lokal kopierte PNG-Datei im App-Speicher oder HTTP/HTTPS-Bild-URL).
 */
data class CustomChannelLogoEntry(
    val channelKey: String,
    val displayName: String,
    val source: String,
    val isLocalFile: Boolean,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

interface CustomChannelLogoStore {
    suspend fun loadAll(): Map<String, CustomChannelLogoEntry>
    suspend fun saveFromUri(channelName: String, uri: Uri): CustomChannelLogoEntry
    suspend fun saveFromUrl(channelName: String, imageUrl: String): CustomChannelLogoEntry
    suspend fun remove(channelNameOrKey: String): Map<String, CustomChannelLogoEntry>
    suspend fun clearAll(): Map<String, CustomChannelLogoEntry>
}

/**
 * Persistenter Speicher für eigene Senderlogos des Nutzers (`filesDir/loewe_custom_logos/`).
 * Lokale Bilder aus der Android-Galerie/Dateiauswahl werden sicher als kompaktes PNG (max. 384 px)
 * in den internen App-Speicher kopiert, sodass sie dauerhaft ohne ablaufende URI-Rechte verfügbar bleiben.
 */
class LoeweCustomLogoStore(
    private val context: Context,
) : CustomChannelLogoStore {

    private val logosDir: File
        get() = File(context.filesDir, "loewe_custom_logos").apply { mkdirs() }

    private val indexFile: File
        get() = File(logosDir, "custom_logos_index.json")

    override suspend fun loadAll(): Map<String, CustomChannelLogoEntry> = withContext(Dispatchers.IO) {
        readIndexInternal()
    }

    override suspend fun saveFromUri(channelName: String, uri: Uri): CustomChannelLogoEntry =
        withContext(Dispatchers.IO) {
            val cleanName = channelName.trim()
            require(cleanName.isNotBlank()) { "Sendername darf nicht leer sein." }
            val key = normalizeCustomLogoKey(cleanName)
            require(key.isNotBlank()) { "Ungültiger Sendername." }

            val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
            if (mime.isNotBlank() && mime !in ALLOWED_MIME_TYPES_SET) {
                throw IllegalArgumentException(
                    "Nicht unterstützter Dateityp ($mime). Erlaubt sind ausschließlich PNG, JPG/JPEG oder WebP.",
                )
            }

            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_UPLOAD_BYTES) {
                        throw IllegalArgumentException(
                            "Die ausgewählte Datei ist größer als 5 MB. Bitte ein kleineres Bild (PNG, JPG oder WebP, max. 5 MB) wählen.",
                        )
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: throw IllegalArgumentException("Bilddatei konnte nicht gelesen werden.")
            require(rawBytes.isNotEmpty()) { "Bilddatei ist leer." }
            require(isSupportedImageMagicBytes(rawBytes)) {
                "Ungültiges Bildformat. Erlaubt sind ausschließlich PNG, JPG/JPEG oder WebP (max. 5 MB)."
            }

            val decoded = decodeScaledLogoBitmap(rawBytes)
                ?: throw IllegalArgumentException("Bild konnte nicht dekodiert werden (bitte PNG, JPG oder WebP wählen).")

            val existing = readIndexInternal().toMutableMap()
            // Alte lokale Datei dieses Senders aufräumen
            existing[key]?.takeIf { it.isLocalFile }?.let { old ->
                runCatching { File(old.source).delete() }
            }

            val ts = System.currentTimeMillis()
            val safeFileBase = key.replace(Regex("[^a-z0-9_]"), "_").take(48)
            val targetFile = File(logosDir, "${safeFileBase}_$ts.png")
            FileOutputStream(targetFile).use { out ->
                decoded.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            decoded.recycle()

            val entry = CustomChannelLogoEntry(
                channelKey = key,
                displayName = cleanName,
                source = targetFile.absolutePath,
                isLocalFile = true,
                updatedAtMs = ts,
            )
            existing[key] = entry
            writeIndexInternal(existing)
            entry
        }

    override suspend fun saveFromUrl(channelName: String, imageUrl: String): CustomChannelLogoEntry =
        withContext(Dispatchers.IO) {
            val cleanName = channelName.trim()
            val cleanUrl = imageUrl.trim()
            require(cleanName.isNotBlank()) { "Sendername darf nicht leer sein." }
            require(
                cleanUrl.startsWith("http://", ignoreCase = true) ||
                    cleanUrl.startsWith("https://", ignoreCase = true),
            ) { "Bitte eine gültige http:// oder https:// Bild-URL eingeben." }

            val key = normalizeCustomLogoKey(cleanName)
            val existing = readIndexInternal().toMutableMap()
            existing[key]?.takeIf { it.isLocalFile }?.let { old ->
                runCatching { File(old.source).delete() }
            }

            val entry = CustomChannelLogoEntry(
                channelKey = key,
                displayName = cleanName,
                source = cleanUrl,
                isLocalFile = false,
                updatedAtMs = System.currentTimeMillis(),
            )
            existing[key] = entry
            writeIndexInternal(existing)
            entry
        }

    override suspend fun remove(channelNameOrKey: String): Map<String, CustomChannelLogoEntry> =
        withContext(Dispatchers.IO) {
            val existing = readIndexInternal().toMutableMap()
            val directKey = channelNameOrKey.trim()
            val normalizedKey = normalizeCustomLogoKey(directKey)
            val removed = existing.remove(directKey) ?: existing.remove(normalizedKey)
            if (removed != null && removed.isLocalFile) {
                runCatching { File(removed.source).delete() }
            }
            writeIndexInternal(existing)
            existing.toMap()
        }

    override suspend fun clearAll(): Map<String, CustomChannelLogoEntry> =
        withContext(Dispatchers.IO) {
            val existing = readIndexInternal()
            existing.values.filter { it.isLocalFile }.forEach { entry ->
                runCatching { File(entry.source).delete() }
            }
            runCatching { indexFile.delete() }
            emptyMap()
        }

    private fun readIndexInternal(): Map<String, CustomChannelLogoEntry> {
        val file = indexFile
        if (!file.exists()) return emptyMap()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val result = LinkedHashMap<String, CustomChannelLogoEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("channelKey").trim()
                val source = obj.optString("source").trim()
                if (key.isBlank() || source.isBlank()) continue
                val isLocal = obj.optBoolean("isLocalFile", false)
                if (isLocal && !File(source).exists()) continue
                result[key] = CustomChannelLogoEntry(
                    channelKey = key,
                    displayName = obj.optString("displayName").ifBlank { key },
                    source = source,
                    isLocalFile = isLocal,
                    updatedAtMs = obj.optLong("updatedAtMs", 0L),
                )
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun writeIndexInternal(entries: Map<String, CustomChannelLogoEntry>) {
        val arr = JSONArray()
        entries.values.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("channelKey", entry.channelKey)
                    put("displayName", entry.displayName)
                    put("source", entry.source)
                    put("isLocalFile", entry.isLocalFile)
                    put("updatedAtMs", entry.updatedAtMs)
                },
            )
        }
        val tmp = File(logosDir, "custom_logos_index.json.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(indexFile)) {
            indexFile.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun decodeScaledLogoBitmap(bytes: ByteArray, maxEdgePx: Int = 384): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxEdgePx * 2 || bounds.outHeight / sample > maxEdgePx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val maxDim = maxOf(decoded.width, decoded.height)
        if (maxDim <= maxEdgePx) return decoded
        val scale = maxEdgePx.toFloat() / maxDim.toFloat()
        val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    companion object {
        const val MAX_UPLOAD_BYTES: Int = 5 * 1024 * 1024 // 5 MB
        const val MAX_STORED_EDGE_PX: Int = 384
        val ALLOWED_MIME_TYPES: Array<String> = arrayOf("image/png", "image/jpeg", "image/webp")
        private val ALLOWED_MIME_TYPES_SET: Set<String> = setOf("image/png", "image/jpeg", "image/jpg", "image/webp")
        const val UPLOAD_SPEC_SUMMARY: String =
            "Formate: PNG (transparent ideal), JPG, WebP · Max. 5 MB · Empfohlen bis 512 × 288 px (wird auf max. 384 px skaliert)"

        fun isSupportedImageMagicBytes(bytes: ByteArray): Boolean {
            if (bytes.size < 12) return false
            // PNG: 89 50 4E 47
            val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            // JPEG: FF D8 FF
            val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
            // WebP: RIFF....WEBP
            val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            return isPng || isJpeg || isWebp
        }

        /**
         * Einheitlicher Normalisierungs-Key für eigene Senderlogos: nutzt denselben kanonischen
         * Sender-Schlüssel wie [EuropeanStationLogoCatalog], damit z. B. „Das Erste HD“ und
         * „Das Erste“ zuverlässig dasselbe benutzerdefinierte Logo erhalten.
         */
        fun normalizeCustomLogoKey(channelName: String): String {
            val canonical = EuropeanStationLogoCatalog.canonicalCacheKey(channelName)
            if (canonical.isNotBlank()) return canonical
            return channelName.trim().lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
        }

        fun resolveOverride(
            overrides: Map<String, CustomChannelLogoEntry>,
            channelName: String,
        ): CustomChannelLogoEntry? {
            if (overrides.isEmpty() || channelName.isBlank()) return null
            val key = normalizeCustomLogoKey(channelName)
            overrides[key]?.let { return it }
            val rawLower = channelName.trim().lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
            return overrides[rawLower]
        }
    }
}
