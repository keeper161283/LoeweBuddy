package de.loewe.remote.data.persistence

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Benutzerdefiniertes Gerätebild für ein Loewe TV-Modell (lokale PNG-Kopie im App-Speicher
 * oder HTTP/HTTPS-Bild-URL).
 */
data class CustomDeviceImageEntry(
    val modelKey: String,
    val displayName: String,
    val source: String,
    val isLocalFile: Boolean,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

interface CustomDeviceImageStore {
    suspend fun loadAll(): Map<String, CustomDeviceImageEntry>
    suspend fun saveFromUri(modelName: String, uri: Uri): CustomDeviceImageEntry
    suspend fun saveFromUrl(modelName: String, imageUrl: String): CustomDeviceImageEntry
    suspend fun remove(modelNameOrKey: String): Map<String, CustomDeviceImageEntry>
    suspend fun clearAll(): Map<String, CustomDeviceImageEntry>
}

/**
 * Persistenter Speicher für benutzerdefinierte Gerätebilder (`filesDir/loewe_custom_device_images/`).
 * Akzeptiert ausschließlich PNG, JPG/JPEG oder WebP bis max. 5 MB und skaliert lokale Uploads
 * automatisch auf max. 512 px Kantenlänge für flüssige Darstellung in der TV-Übersicht.
 */
class LoeweCustomDeviceImageStore(
    private val context: Context,
) : CustomDeviceImageStore {

    private val imagesDir: File
        get() = File(context.filesDir, "loewe_custom_device_images").apply { mkdirs() }

    private val indexFile: File
        get() = File(imagesDir, "custom_device_images_index.json")

    override suspend fun loadAll(): Map<String, CustomDeviceImageEntry> = withContext(Dispatchers.IO) {
        readIndexInternal()
    }

    override suspend fun saveFromUri(modelName: String, uri: Uri): CustomDeviceImageEntry =
        withContext(Dispatchers.IO) {
            val cleanName = modelName.trim()
            require(cleanName.isNotBlank()) { "Modellname darf nicht leer sein." }
            val key = normalizeModelKey(cleanName)
            require(key.isNotBlank()) { "Ungültiger Modellname." }

            val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
            if (mime.isNotBlank() && mime !in ALLOWED_MIME_TYPES_SET) {
                throw IllegalArgumentException(
                    "Nicht unterstützter Dateityp ($mime). Erlaubt sind ausschließlich PNG, JPG/JPEG oder WebP.",
                )
            }

            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_UPLOAD_BYTES) {
                        throw IllegalArgumentException(
                            "Die ausgewählte Datei überschreitet das Limit von 5 MB. Bitte ein kleineres Bild (PNG, JPG oder WebP, max. 5 MB) wählen.",
                        )
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: throw IllegalArgumentException("Bilddatei konnte nicht gelesen werden.")

            require(rawBytes.isNotEmpty()) { "Bilddatei ist leer." }
            require(LoeweCustomLogoStore.isSupportedImageMagicBytes(rawBytes)) {
                "Ungültiges Bildformat. Erlaubt sind ausschließlich PNG, JPG/JPEG oder WebP (max. 5 MB)."
            }

            val decoded = decodeScaledDeviceBitmap(rawBytes, maxEdgePx = MAX_STORED_EDGE_PX)
                ?: throw IllegalArgumentException("Bild konnte nicht dekodiert werden (bitte PNG, JPG oder WebP wählen).")

            val existing = readIndexInternal().toMutableMap()
            existing[key]?.takeIf { it.isLocalFile }?.let { old ->
                runCatching { File(old.source).delete() }
            }

            val ts = System.currentTimeMillis()
            val safeFileBase = key.replace(Regex("[^a-z0-9_]"), "_").take(48)
            val targetFile = File(imagesDir, "${safeFileBase}_$ts.png")
            FileOutputStream(targetFile).use { out ->
                decoded.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            decoded.recycle()

            val entry = CustomDeviceImageEntry(
                modelKey = key,
                displayName = cleanName,
                source = targetFile.absolutePath,
                isLocalFile = true,
                updatedAtMs = ts,
            )
            existing[key] = entry
            writeIndexInternal(existing)
            entry
        }

    override suspend fun saveFromUrl(modelName: String, imageUrl: String): CustomDeviceImageEntry =
        withContext(Dispatchers.IO) {
            val cleanName = modelName.trim()
            val cleanUrl = imageUrl.trim()
            require(cleanName.isNotBlank()) { "Modellname darf nicht leer sein." }
            require(
                cleanUrl.startsWith("http://", ignoreCase = true) ||
                    cleanUrl.startsWith("https://", ignoreCase = true),
            ) { "Bitte eine gültige http:// oder https:// Bild-URL eingeben (PNG, JPG oder WebP)." }

            val key = normalizeModelKey(cleanName)
            val existing = readIndexInternal().toMutableMap()
            existing[key]?.takeIf { it.isLocalFile }?.let { old ->
                runCatching { File(old.source).delete() }
            }

            val entry = CustomDeviceImageEntry(
                modelKey = key,
                displayName = cleanName,
                source = cleanUrl,
                isLocalFile = false,
                updatedAtMs = System.currentTimeMillis(),
            )
            existing[key] = entry
            writeIndexInternal(existing)
            entry
        }

    override suspend fun remove(modelNameOrKey: String): Map<String, CustomDeviceImageEntry> =
        withContext(Dispatchers.IO) {
            val existing = readIndexInternal().toMutableMap()
            val key = normalizeModelKey(modelNameOrKey)
            val removed = existing.remove(modelNameOrKey) ?: existing.remove(key)
            if (removed != null && removed.isLocalFile) {
                runCatching { File(removed.source).delete() }
            }
            writeIndexInternal(existing)
            existing.toMap()
        }

    override suspend fun clearAll(): Map<String, CustomDeviceImageEntry> =
        withContext(Dispatchers.IO) {
            val existing = readIndexInternal()
            existing.values.filter { it.isLocalFile }.forEach { entry ->
                runCatching { File(entry.source).delete() }
            }
            runCatching { indexFile.delete() }
            emptyMap()
        }

    private fun readIndexInternal(): Map<String, CustomDeviceImageEntry> {
        val file = indexFile
        if (!file.exists()) return emptyMap()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val result = LinkedHashMap<String, CustomDeviceImageEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("modelKey").trim()
                val source = obj.optString("source").trim()
                if (key.isBlank() || source.isBlank()) continue
                val isLocal = obj.optBoolean("isLocalFile", false)
                if (isLocal && !File(source).exists()) continue
                result[key] = CustomDeviceImageEntry(
                    modelKey = key,
                    displayName = obj.optString("displayName").ifBlank { key },
                    source = source,
                    isLocalFile = isLocal,
                    updatedAtMs = obj.optLong("updatedAtMs", 0L),
                )
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun writeIndexInternal(entries: Map<String, CustomDeviceImageEntry>) {
        val arr = JSONArray()
        entries.values.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("modelKey", entry.modelKey)
                    put("displayName", entry.displayName)
                    put("source", entry.source)
                    put("isLocalFile", entry.isLocalFile)
                    put("updatedAtMs", entry.updatedAtMs)
                },
            )
        }
        val tmp = File(imagesDir, "custom_device_images_index.json.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(indexFile)) {
            indexFile.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun decodeScaledDeviceBitmap(bytes: ByteArray, maxEdgePx: Int): Bitmap? {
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
        const val MAX_STORED_EDGE_PX: Int = 512
        val ALLOWED_MIME_TYPES: Array<String> = arrayOf("image/png", "image/jpeg", "image/webp")
        private val ALLOWED_MIME_TYPES_SET: Set<String> = setOf("image/png", "image/jpeg", "image/jpg", "image/webp")
        const val UPLOAD_SPEC_SUMMARY: String =
            "Formate: PNG (transparent ideal), JPG, WebP · Max. 5 MB · Empfohlen ca. 512 × 320 px (wird auf max. 512 px skaliert)"

        fun normalizeModelKey(modelName: String): String = modelName
            .trim()
            .lowercase(Locale.ROOT)
            .removePrefix("loewe ")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')

        fun resolveOverride(
            overrides: Map<String, CustomDeviceImageEntry>,
            vararg candidates: String?,
        ): CustomDeviceImageEntry? {
            if (overrides.isEmpty()) return null
            for (cand in candidates) {
                val clean = cand?.trim().orEmpty()
                if (clean.isBlank()) continue
                val key = normalizeModelKey(clean)
                overrides[key]?.let { return it }
                // Prefix-/Modellgruppen-Match (z. B. "Loewe Reference 85" <-> "Loewe Reference 55 / 75 / 85")
                val tokens = key.split('_').filter { it.isNotBlank() }
                if (tokens.size >= 2) {
                    val series = tokens.take(2).joinToString("_")
                    overrides.entries.firstOrNull { (k, _) ->
                        k == series || (k.startsWith(tokens.first() + "_") && tokens.all { t -> k.contains(t) })
                    }?.value?.let { return it }
                }
            }
            return null
        }
    }
}
