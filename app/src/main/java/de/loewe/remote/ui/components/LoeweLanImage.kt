package de.loewe.remote.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.persistence.CustomChannelLogoEntry
import de.loewe.remote.data.persistence.CustomDeviceImageEntry
import de.loewe.remote.data.persistence.LoeweCustomLogoStore
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAmberContainer
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweElevated
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweSilver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * Schützt den empfindlichen AwoX/1.1-MediaServer (Port 1543) auf Loewe SL3xx/SL4xx:
 * Solange ein Live-TV- oder DR+-Stream im In-App-Player läuft, pausieren alle
 * Hintergrund-Thumbnail-Abrufe, damit keine Konkurrenz auf dem TV-Streaming-Server entsteht.
 */
object LoeweStreamGuard {
    @Volatile
    var isPlaybackActive: Boolean = false
}

private data class CachedStationLogo(
    val bitmap: ImageBitmap,
    val needsLightBackdrop: Boolean,
)

private object LoeweImageCache {
    private val cache = object : LruCache<String, ImageBitmap>(96) {}
    private val stationLogoCache = object : LruCache<String, CachedStationLogo>(180) {}

    /** Strikte Serialisierung gegen Port 1543 (AwoX/1.1 verkraftet parallele Anfragen schlecht). */
    val thumbnailSemaphore = Semaphore(1)

    /** Paralleler Pool für Internet-Senderlogos (EPG-Anbieter & tv-logos – völlig unabhängig vom TV-Port 1543). */
    val internetLogoSemaphore = Semaphore(6)

    @Volatile
    private var legacyStationCacheCleaned: Boolean = false

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }

    fun getStationLogo(key: String): CachedStationLogo? = stationLogoCache.get(key)

    fun putStationLogo(key: String, logo: CachedStationLogo) {
        stationLogoCache.put(key, logo)
    }

    fun clearStationLogos() {
        stationLogoCache.evictAll()
    }

    fun cleanupLegacyStationLogoDirOnce(context: Context) {
        if (legacyStationCacheCleaned) return
        legacyStationCacheCleaned = true
        runCatching {
            val legacyDir = File(context.cacheDir, "station_logos")
            if (legacyDir.exists()) {
                legacyDir.deleteRecursively()
            }
        }
    }
}

/**
 * Löscht den lokalen Senderlogo-Cache (RAM & Disk), damit alle Senderlogos frisch geladen werden.
 */
fun clearStationLogoCache(context: Context) {
    LoeweImageCache.clearStationLogos()
    runCatching { File(context.cacheDir, "station_logos").deleteRecursively() }
    runCatching { File(context.cacheDir, "station_logos_v2").deleteRecursively() }
}

private fun isLocalLanUrl(url: String): Boolean {
    val host = runCatching { URL(url).host.lowercase(Locale.ROOT) }.getOrDefault("")
    return host.startsWith("192.168.") ||
        host.startsWith("10.") ||
        host.startsWith("127.") ||
        host == "localhost" ||
        host.endsWith(".local") ||
        Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(host) ||
        url.contains(":1543/")
}

/**
 * Prüft anhand transparenter Pixel & relativer Luminanz der deckenden Pixel, ob ein offizielles
 * transparentes Senderlogo sehr dunkel (z. B. schwarzer/dunkelblauer Schriftzug) ist und auf dem
 * dunklen Loewe-os4-Hintergrund einen dezenten hellen Kontrast-Hintergrund benötigt.
 */
private fun computeNeedsLightBackdrop(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return false
    val stepX = (w / 24).coerceAtLeast(1)
    val stepY = (h / 24).coerceAtLeast(1)
    var totalSamples = 0
    var transparentSamples = 0
    var opaqueSamples = 0
    var lumSum = 0.0
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = bitmap.getPixel(x, y)
            val a = (px ushr 24) and 0xFF
            totalSamples++
            if (a < 40) {
                transparentSamples++
            } else if (a >= 90) {
                val r = ((px ushr 16) and 0xFF) / 255.0
                val g = ((px ushr 8) and 0xFF) / 255.0
                val b = (px and 0xFF) / 255.0
                lumSum += 0.2126 * r + 0.7152 * g + 0.0722 * b
                opaqueSamples++
            }
            x += stepX
        }
        y += stepY
    }
    if (totalSamples == 0 || opaqueSamples == 0) return false
    val transparentRatio = transparentSamples.toFloat() / totalSamples.toFloat()
    val avgLuminance = lumSum / opaqueSamples.toDouble()
    // Nur bei transparenten Logos mit überwiegend dunkler Tinte dezenten hellen Untergrund einblenden
    return transparentRatio >= 0.08f && avgLuminance < 0.27
}

@Composable
private fun rememberStationLogoAsset(
    stationCacheKey: String?,
    candidateUrls: List<String>,
): CachedStationLogo? {
    val context = LocalContext.current
    val normalizedKey = stationCacheKey?.takeIf { it.isNotBlank() } ?: return null
    val urlsKey = remember(candidateUrls) { candidateUrls.joinToString("|") }

    var asset by remember(normalizedKey) {
        mutableStateOf(LoeweImageCache.getStationLogo(normalizedKey))
    }

    LaunchedEffect(normalizedKey, urlsKey) {
        if (asset != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            LoeweImageCache.cleanupLegacyStationLogoDirOnce(context)
            // 1. Sofort aus lokalem v2-Disk-Cache laden
            readNamedStationLogoV2(context, normalizedKey)?.let { return@withContext it }

            // 2. Kandidaten der Reihe nach laden:
            //    tv-logo/tv-logos (Internet) -> EPG-Anbieter (Internet) -> TV-LAN-Thumbnail (Port 1543)
            for (url in candidateUrls) {
                if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                    continue
                }
                val isLan = isLocalLanUrl(url)
                val fetched = if (isLan) {
                    if (LoeweStreamGuard.isPlaybackActive) {
                        null
                    } else {
                        LoeweImageCache.thumbnailSemaphore.withPermit {
                            if (LoeweStreamGuard.isPlaybackActive) null
                            else fetchAndCacheStationLogoV2(context, url, normalizedKey, isLan = true)
                        }
                    }
                } else {
                    LoeweImageCache.internetLogoSemaphore.withPermit {
                        fetchAndCacheStationLogoV2(context, url, normalizedKey, isLan = false)
                    }
                }
                if (fetched != null) return@withContext fetched
            }
            null
        }
        if (loaded != null) {
            LoeweImageCache.putStationLogo(normalizedKey, loaded)
            asset = loaded
        }
    }
    return asset
}

private fun readNamedStationLogoV2(context: Context, stationKey: String): CachedStationLogo? = runCatching {
    val safeName = stationKey.replace(Regex("[^a-z0-9_]"), "_")
    val file = File(File(context.cacheDir, "station_logos_v2"), "$safeName.png")
    if (!file.exists() || file.length() <= 128L) return@runCatching null
    val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
    CachedStationLogo(
        bitmap = decoded.asImageBitmap(),
        needsLightBackdrop = computeNeedsLightBackdrop(decoded),
    )
}.getOrNull()

private fun fetchAndCacheStationLogoV2(
    context: Context,
    url: String,
    stationKey: String,
    isLan: Boolean,
): CachedStationLogo? = runCatching {
    val bytes = if (isLan) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_000
            readTimeout = 2_500
            requestMethod = "GET"
            setRequestProperty("Connection", "close")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    } else {
        downloadImageBytesWithRedirects(url) ?: return@runCatching null
    }
    if (bytes.size < 128) return@runCatching null
    val decoded = decodeScaledBitmap(bytes, maxEdgePx = 320) ?: return@runCatching null
    runCatching {
        val safeName = stationKey.replace(Regex("[^a-z0-9_]"), "_")
        val dir = File(context.cacheDir, "station_logos_v2").apply { mkdirs() }
        val file = File(dir, "$safeName.png")
        FileOutputStream(file).use { out ->
            decoded.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
    CachedStationLogo(
        bitmap = decoded.asImageBitmap(),
        needsLightBackdrop = computeNeedsLightBackdrop(decoded),
    )
}.getOrNull()

@Composable
private fun rememberLanImageBitmap(
    imageUrl: String?,
    videoStreamFallbackUrl: String? = null,
    stationCacheKey: String? = null,
): ImageBitmap? {
    val context = LocalContext.current
    val normalizedStationKey = stationCacheKey?.takeIf { it.isNotBlank() }
    val cacheKey = normalizedStationKey?.let { "station:$it" }
        ?: imageUrl?.takeIf { it.isNotBlank() }
        ?: videoStreamFallbackUrl?.takeIf { it.isNotBlank() }?.let { "frame:$it" }

    var bitmap by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { LoeweImageCache.get(it) })
    }

    LaunchedEffect(imageUrl, videoStreamFallbackUrl, normalizedStationKey) {
        if (cacheKey == null || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            // 1. Zuerst aus dem lokalen Disk-Cache lesen (senderübergreifend über station_logos/ oder lan_thumbs/)
            val diskThumb = normalizedStationKey?.let {
                readNamedStationLogo(context, it)
            } ?: imageUrl?.takeIf { it.isNotBlank() }?.let {
                readDiskCachedThumbnail(context, "lan_thumbs", it)
            } ?: videoStreamFallbackUrl?.takeIf { it.isNotBlank() }?.let {
                readDiskCachedThumbnail(context, "dr_thumbs", it)
            }
            if (diskThumb != null) return@withContext diskThumb

            // 2. Kein Hintergrund-Download während ein Video-Stream aktiv ist
            if (LoeweStreamGuard.isPlaybackActive) return@withContext null

            // 3. Direktes TV-Thumbnail / Senderlogo (/lt0/xetn/...) seriell mit Connection: close laden.
            //    WICHTIG: Niemals rohe Video-Stream-URLs (/lt0/0/...) im Hintergrund anfragen/abbrechen –
            //    das blockiert den AwoX/1.1-MediaServer (Port 1543) auf Loewe SL420 dauerhaft!
            val url = imageUrl?.takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            } ?: return@withContext null

            LoeweImageCache.thumbnailSemaphore.withPermit {
                if (LoeweStreamGuard.isPlaybackActive) return@withPermit null
                fetchAndCacheThumbnail(context, url, normalizedStationKey)
            }
        }
        if (loaded != null) {
            LoeweImageCache.put(cacheKey, loaded)
            bitmap = loaded
        }
    }
    return bitmap
}

private fun readNamedStationLogo(context: Context, stationKey: String): ImageBitmap? = runCatching {
    val safeName = stationKey.replace(Regex("[^a-z0-9_]"), "_")
    val file = File(File(context.cacheDir, "station_logos"), "$safeName.png")
    if (!file.exists() || file.length() <= 128L) return@runCatching null
    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
}.getOrNull()

private fun readDiskCachedThumbnail(context: Context, dirName: String, keyUrl: String): ImageBitmap? = runCatching {
    val file = File(File(context.cacheDir, dirName), "${sha256Short(keyUrl)}.jpg")
    if (!file.exists() || file.length() <= 512L) return@runCatching null
    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
}.getOrNull()

private fun fetchAndCacheThumbnail(
    context: Context,
    url: String,
    stationCacheKey: String? = null,
): ImageBitmap? = runCatching {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 2_000
        readTimeout = 2_500
        requestMethod = "GET"
        setRequestProperty("Connection", "close")
    }
    val bytes = try {
        if (conn.responseCode !in 200..299) return@runCatching null
        conn.inputStream.use { it.readBytes() }
    } finally {
        conn.disconnect()
    }
    if (bytes.size < 128) return@runCatching null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 480 || bounds.outHeight / sampleSize > 480) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null

    runCatching {
        if (!stationCacheKey.isNullOrBlank()) {
            // Senderlogos als PNG mit Transparenz unter dem normalisierten Sendernamen cachen
            val safeName = stationCacheKey.replace(Regex("[^a-z0-9_]"), "_")
            val dir = File(context.cacheDir, "station_logos").apply { mkdirs() }
            val file = File(dir, "$safeName.png")
            FileOutputStream(file).use { out ->
                decoded.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } else {
            val dir = File(context.cacheDir, "lan_thumbs").apply { mkdirs() }
            val file = File(dir, "${sha256Short(url)}.jpg")
            FileOutputStream(file).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
        }
    }
    decoded.asImageBitmap()
}.getOrNull()

private fun sha256Short(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.take(10).joinToString("") { "%02x".format(it) }
}

/**
 * App-weite Map benutzerdefinierter Senderlogos (gespeichert über den Senderlogo-Editor im Setup).
 * Wird zentral in `LoeweRemoteApp` bereitgestellt, sodass alle Sender-Kacheln sofort reagieren.
 */
val LocalCustomChannelLogos = compositionLocalOf<Map<String, CustomChannelLogoEntry>> { emptyMap() }
val LocalEpgChannelLogos = compositionLocalOf<Map<String, String>> { emptyMap() }

/**
 * App-weite Map benutzerdefinierter Gerätebilder (gespeichert über den Geräte- & Modell-Editor im Setup).
 * Wird zentral in `LoeweRemoteApp` bereitgestellt, sodass alle TV-Karten sofort reagieren.
 */
val LocalCustomDeviceImages = compositionLocalOf<Map<String, CustomDeviceImageEntry>> { emptyMap() }

@Composable
fun rememberCustomDeviceImageBitmap(entry: CustomDeviceImageEntry?): ImageBitmap? {
    if (entry == null) return null
    return if (entry.isLocalFile) {
        val cacheKey = "custom_device_file:${entry.source}"
        var bitmap by remember(cacheKey) { mutableStateOf(LoeweImageCache.get(cacheKey)) }
        LaunchedEffect(cacheKey) {
            if (bitmap != null) return@LaunchedEffect
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(entry.source)
                    if (!file.exists()) return@runCatching null
                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                }.getOrNull()
            }
            if (loaded != null) {
                LoeweImageCache.put(cacheKey, loaded)
                bitmap = loaded
            }
        }
        bitmap
    } else {
        rememberEpgArtworkBitmap(imageUrl = entry.source)
    }
}

@Composable
private fun rememberCustomLogoBitmap(entry: CustomChannelLogoEntry?): ImageBitmap? {
    if (entry == null) return null
    return if (entry.isLocalFile) {
        val cacheKey = "custom_file:${entry.source}"
        var bitmap by remember(cacheKey) { mutableStateOf(LoeweImageCache.get(cacheKey)) }
        LaunchedEffect(cacheKey) {
            if (bitmap != null) return@LaunchedEffect
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(entry.source)
                    if (!file.exists()) return@runCatching null
                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                }.getOrNull()
            }
            if (loaded != null) {
                LoeweImageCache.put(cacheKey, loaded)
                bitmap = loaded
            }
        }
        bitmap
    } else {
        rememberLanImageBitmap(imageUrl = entry.source, stationCacheKey = null)
    }
}

/**
 * SL420-Sender-Logo-Vorschau:
 * 1. Höchste Priorität: Benutzerdefiniertes Logo aus dem Setup-Logo-Editor ([LocalCustomChannelLogos]).
 * 2. Offizielles transparentes Senderlogo aus dem verifizierten Katalog (`tv-logo/tv-logos`) bzw.
 *    dem EPG-Anbieter (`open-epg.com` / XMLTV `<channel><icon/>`), lokal gecacht in `station_logos_v2/`.
 * 3. TV-eigenes Thumbnail (`/lt0/xetn/...`) als Netzwerk-Fallback.
 * 4. Offline-Fallback: lokales Marken-Badge ([EuropeanStationLogoCatalog]) bzw. SL420-Monogramm.
 */
@Composable
fun Sl420ChannelLogoBox(
    caption: String,
    channelNumber: Int?,
    logoUrl: String?,
    externalInputBadge: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isExternal = !externalInputBadge.isNullOrBlank()
    val customLogos = LocalCustomChannelLogos.current
    val epgLogos = LocalEpgChannelLogos.current
    val customEntry = remember(caption, isExternal, customLogos) {
        if (isExternal) null else LoeweCustomLogoStore.resolveOverride(customLogos, caption)
    }
    val customBitmap = rememberCustomLogoBitmap(customEntry)

    val stationBrand = remember(caption, isExternal) {
        if (isExternal) null else EuropeanStationLogoCatalog.match(caption)
    }
    val stationCacheKey = remember(caption, isExternal) {
        if (isExternal) null else EuropeanStationLogoCatalog.canonicalCacheKey(caption)
    }
    val candidateUrls = remember(caption, isExternal, epgLogos, logoUrl) {
        if (isExternal || customEntry != null) {
            emptyList()
        } else {
            de.loewe.remote.data.epg.StationLogoCatalog.resolveCandidateUrls(
                context = context,
                channelName = caption,
                epgLogos = epgLogos,
                tvLogoUrl = logoUrl,
            )
        }
    }
    val stationLogoAsset = if (isExternal || customEntry != null) {
        null
    } else {
        rememberStationLogoAsset(
            stationCacheKey = stationCacheKey,
            candidateUrls = candidateUrls,
        )
    }
    val image = customBitmap ?: stationLogoAsset?.bitmap
    val needsLightBackdrop = customBitmap == null && (stationLogoAsset?.needsLightBackdrop == true)
    val accent = if (isExternal) LoeweAmber else (stationBrand?.primaryColor ?: stationAccentColor(caption))
    val monogram = buildStationMonogram(caption)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(3.dp))
            .background(
                Brush.linearGradient(
                    if (isExternal) {
                        listOf(LoeweAmberContainer, LoeweObsidian)
                    } else {
                        listOf(LoeweGraphite, LoeweObsidian)
                    },
                ),
            ),
    ) {
        if (image != null) {
            if (needsLightBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFEEF2F6).copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = image,
                        contentDescription = caption,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                Image(
                    bitmap = image,
                    contentDescription = caption,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                )
            }
        } else if (stationBrand != null) {
            EuropeanStationLogoMark(brand = stationBrand)
        } else {
            // Feine SL420 Akzentlinie links
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(0.03f)
                    .height(34.dp)
                    .background(accent),
            )
            Text(
                text = monogram,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Light,
                    letterSpacing = 2.sp,
                ),
                color = if (isExternal) LoeweAmber else LoewePlatinum,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp),
            )
        }

        if (channelNumber != null && !isExternal) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(LoeweObsidian.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = channelNumber.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
            }
        }

        if (isExternal) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(LoeweObsidian.copy(alpha = 0.9f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = externalInputBadge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LoeweAmber,
                )
            }
        }
    }
}

/**
 * Zeigt ein Sendungsbild (z. B. XMLTV `<icon src="..."/>` vom EPG-Anbieter) im klaren SL420-16:9-Rahmen an.
 * Verwendet einen eigenen Internet-Downloader mit Redirect-Auflösung (`http` → `https`), eigenem
 * `epg_artwork`-Cache und ohne Konkurrenz zur TV-LAN-Thumbnail-Semaphore (Port 1543).
 */
@Composable
fun Sl420EpgArtworkImage(
    imageUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    val cleanUrl = imageUrl?.trim()?.takeIf {
        it.startsWith("http://", ignoreCase = true) ||
            it.startsWith("https://", ignoreCase = true) ||
            it.startsWith("//")
    } ?: return
    val normalizedUrl = remember(cleanUrl) {
        when {
            cleanUrl.startsWith("//") -> "https:$cleanUrl"
            cleanUrl.startsWith("http://img.tvspielfilm.de/", ignoreCase = true) ->
                "https://" + cleanUrl.substring(7)
            else -> cleanUrl
        }
    }
    val image = rememberEpgArtworkBitmap(imageUrl = normalizedUrl) ?: return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(LoeweObsidian),
    ) {
        Image(
            bitmap = image,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Kompaktes, quadratisches OLED-Vorschaubild für die virtuelle **Loewe Assist Media**:
 * 1. Lädt direkt eine bekannte Bild-URL (EPG-Sendungsbild, DR+-Thumbnail oder DLNA-Cover).
 * 2. Im Radio-/Internetradio-Betrieb sucht es (falls kein direktes Bild vorliegt und ein Songtitel
 *    erkannt wird) einmalig gecacht das passende Album-Cover über die schlüsselfreie iTunes-Artwork-API.
 * 3. Fällt sauber auf das [fallback] (z. B. Senderlogo) zurück, falls kein Cover verfügbar ist.
 */
enum class OledMediaKind {
    TV,
    RADIO,
    VIDEO,
    AUDIO,
    IMAGE,
}

/**
 * Bereinigt DLNA-Dateinamen & Radio-Titel für die Online-Cover-Identifikation (Filme, Serien, Musik)
 * und erkennt zuverlässig den Medientyp (Video, Musik, Bild) anhand MIME-Type, UPnP-Klasse oder Dateiendung.
 */
object LoeweMediaCoverResolver {
    private val videoExtensions = setOf("mkv", "mp4", "m4v", "avi", "mov", "ts", "m2ts", "mpg", "mpeg", "wmv", "webm", "flv")
    private val audioExtensions = setOf("mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "wma", "alac", "aiff")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")

    fun detectMediaKind(
        mimeType: String? = null,
        mediaClass: String? = null,
        uriOrFileName: String? = null,
        isAudioHint: Boolean = false,
        isPhotoHint: Boolean = false,
    ): OledMediaKind {
        val mime = mimeType.orEmpty().lowercase()
        val cls = mediaClass.orEmpty().lowercase()
        when {
            mime.startsWith("image/") || cls.contains("imageitem") || isPhotoHint -> return OledMediaKind.IMAGE
            mime.startsWith("audio/") || cls.contains("audioitem") || isAudioHint -> return OledMediaKind.AUDIO
            mime.startsWith("video/") || cls.contains("videoitem") -> return OledMediaKind.VIDEO
        }
        val cleanPath = uriOrFileName.orEmpty().substringBefore('?').substringBefore('#')
        val ext = cleanPath.substringAfterLast('.', "").lowercase()
        return when {
            ext in imageExtensions -> OledMediaKind.IMAGE
            ext in audioExtensions -> OledMediaKind.AUDIO
            ext in videoExtensions -> OledMediaKind.VIDEO
            else -> OledMediaKind.VIDEO
        }
    }

    fun extractFileNameFromUri(uri: String?): String? {
        val raw = uri?.trim()?.substringBefore('?')?.substringBefore('#') ?: return null
        if (raw.isBlank()) return null
        val lastSeg = raw.substringAfterLast('/').trim()
        if (lastSeg.isBlank() || lastSeg.all { it.isDigit() }) return null
        val decoded = runCatching { java.net.URLDecoder.decode(lastSeg, "UTF-8") }.getOrDefault(lastSeg)
        // Reine technische Server-IDs wie "12345.mp3" oder "item_001" ignorieren
        val stem = decoded.substringBeforeLast('.')
        return if (stem.length < 3 || stem.all { it.isDigit() || it == '_' || it == '-' }) null else decoded
    }

    fun cleanMediaTitleForLookup(rawTitle: String?, mediaKind: OledMediaKind): String? {
        if (mediaKind == OledMediaKind.IMAGE) return null
        val input = rawTitle?.trim().orEmpty()
        if (input.isBlank()) return null

        var cleaned = input
            // Prefix-Rauschen aus Radio / DLNA entfernen
            .replace(Regex("^(?:jetzt|now playing|aktuell|on air|▶\\s*dlna\\s*·|dlna\\s*·)\\s*[:\\-]?\\s*", RegexOption.IGNORE_CASE), "")
            // Dateiendungen abschneiden
            .replace(Regex("\\.(?:mkv|mp4|m4v|avi|mov|ts|m2ts|mpg|mpeg|wmv|webm|mp3|flac|wav|aac|m4a|ogg|opus|wma)$", RegexOption.IGNORE_CASE), "")
            // Führende Tracknummern wie "01 - " oder "03. " entfernen
            .replace(Regex("^\\d{1,3}\\s*[.\\-_)]\\s*"), "")
            // Eckige/runde Release-Tags entfernen
            .replace(Regex("\\[[^\\]]*]"), " ")
            .replace(Regex("\\((?:1080p|720p|2160p|4k|uhd|hdr|bluray|web-dl|german|dl|extended|remastered|official[^)]*)\\)", RegexOption.IGNORE_CASE), " ")
            // Punkte/Unterstriche in Leerzeichen wandeln
            .replace('_', ' ')
            .replace('.', ' ')

        // Typische Film-/Release-Suffixe ab dem ersten Vorkommen abschneiden (z. B. "Inception 2010 1080p BluRay x264" -> "Inception")
        if (mediaKind == OledMediaKind.VIDEO) {
            cleaned = cleaned.replace(
                Regex(
                    "\\b(?:2160p|1080p|720p|480p|4k|uhd|hdr10|hdr|bluray|blu-ray|bdrip|brrip|web-dl|webrip|dvdrip|hdtv|x264|x265|h264|h265|hevc|avc|dts|ac3|dd5|aac|german|deutsch|english|dual|dl|dubbed|subbed|s\\d{1,2}e\\d{1,2}).*$",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            // Jahreszahl am Ende entfernen (iTunes/TVMaze/Wikipedia finden Filme ohne losen Jahreszusatz sauberer)
            cleaned = cleaned.replace(Regex("\\s*\\(?\\b(?:19|20)\\d{2}\\b\\)?\\s*$"), "")
        }

        cleaned = cleaned.replace(Regex("\\s+"), " ").trim(' ', '-', '·', '|', ':')
        val lower = cleaned.lowercase()
        val isGeneric = cleaned.length < 3 ||
            lower == "dlna" ||
            lower == "dlna wiedergabe" ||
            lower == "dr+ wiedergabe" ||
            lower.startsWith("img_") ||
            lower.startsWith("dsc") ||
            lower.startsWith("pxl_") ||
            lower.contains("nachrichten") ||
            lower.contains("wetter") ||
            lower.contains("verkehr") ||
            lower.contains("werbung") ||
            lower.contains("programm")
        return if (isGeneric) null else cleaned.take(80)
    }

    /** Extrahiert die Cover-URL aus einer Deezer Search API JSON-Antwort. */
    fun parseDeezerCoverUrl(json: String): String? {
        val raw = Regex(""""cover_(?:big|medium|xl)"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.getOrNull(1)
            ?: Regex(""""picture_(?:big|medium)"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.getOrNull(1)
            ?: return null
        return raw.replace("\\/", "/").takeIf { it.startsWith("http", ignoreCase = true) }
    }

    /** Extrahiert die Poster-URL aus einer TVMaze SingleSearch JSON-Antwort. */
    fun parseTvMazePosterUrl(json: String): String? {
        val imageBlock = Regex(""""image"\s*:\s*\{([^}]+)\}""").find(json)?.groupValues?.getOrNull(1) ?: return null
        val raw = Regex(""""(?:medium|original)"\s*:\s*"([^"]+)"""").find(imageBlock)?.groupValues?.getOrNull(1)
            ?: return null
        return raw.replace("\\/", "/").takeIf { it.startsWith("http", ignoreCase = true) }
    }

    /** Extrahiert das erste Release-MBID aus einer MusicBrainz Recording-Suche für das freie Cover Art Archive. */
    fun parseMusicBrainzReleaseId(json: String): String? {
        val releasesBlock = Regex(""""releases"\s*:\s*\[\s*\{([^}]*)\}""").find(json)?.groupValues?.getOrNull(1)
            ?: return null
        val id = Regex(""""id"\s*:\s*"([0-9a-fA-F-]{36})"""").find(releasesBlock)?.groupValues?.getOrNull(1)
        return id?.takeIf { it.length == 36 }
    }

    /**
     * Leitet für bekannte LAN-Medienserver (z. B. Jellyfin / Emby) direkt die lokale
     * Original-Poster-URL aus der DLNA-Stream-URI ab (z. B. `/videos/1782144/original.mkv`
     * → `/Items/1782144/Images/Primary?maxWidth=500`).
     */
    fun deriveMediaServerArtworkUrl(streamUri: String?): String? {
        val raw = streamUri?.trim().orEmpty()
        if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val jellyfinMatch = Regex(
            """^(https?://[^/]+)/(?:videos|audio|Items)/([A-Za-z0-9_-]+)/""",
            RegexOption.IGNORE_CASE,
        ).find(raw)
        if (jellyfinMatch != null) {
            val origin = jellyfinMatch.groupValues[1]
            val itemId = jellyfinMatch.groupValues[2]
            if (itemId.length >= 4) {
                return "$origin/Items/$itemId/Images/Primary?maxWidth=500"
            }
        }
        return null
    }

    /**
     * Baut aus einer Jellyfin-/Emby-Stream-URI mit `api_key` die lokale PlaybackInfo-URL,
     * um die exakte Gesamtdauer (`RunTimeTicks`) zu ermitteln, wenn der Loewe TV bei MKV-Streams
     * `TrackDuration = 00:00:00` meldet.
     */
    fun buildMediaServerPlaybackInfoUrl(streamUri: String?): String? {
        val raw = streamUri?.trim().orEmpty()
        if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val match = Regex(
            """^(https?://[^/]+)/(?:videos|audio|Items)/([A-Za-z0-9_-]+)/""",
            RegexOption.IGNORE_CASE,
        ).find(raw) ?: return null
        val origin = match.groupValues[1]
        val itemId = match.groupValues[2]
        if (itemId.length < 4) return null
        val apiKey = Regex("""[?&]api_key=([^&]+)""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.getOrNull(1)
        return if (!apiKey.isNullOrBlank()) {
            "$origin/Items/$itemId/PlaybackInfo?api_key=$apiKey"
        } else {
            "$origin/Items/$itemId/PlaybackInfo"
        }
    }

    /** Parst `RunTimeTicks` (100-ns-Ticks) aus einer Jellyfin-/Emby-PlaybackInfo-Antwort in Sekunden. */
    fun parseJellyfinRunTimeSeconds(json: String): Long? {
        val ticks = Regex(""""RunTimeTicks"\s*:\s*(\d+)""").find(json)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: return null
        val sec = ticks / 10_000_000L
        return sec.takeIf { it > 0L }
    }

    private val durationCache = LinkedHashMap<String, Long>(32, 0.75f, true)

    fun fetchMediaServerDurationSeconds(streamUri: String?): Long? {
        val infoUrl = buildMediaServerPlaybackInfoUrl(streamUri) ?: return null
        synchronized(durationCache) {
            durationCache[infoUrl]?.let { cached -> return cached.takeIf { it > 0L } }
        }
        val res = fetchJsonWithStatus(infoUrl, timeoutMs = 2_000)
        val seconds = res.body?.let { parseJellyfinRunTimeSeconds(it) } ?: 0L
        synchronized(durationCache) {
            durationCache[infoUrl] = seconds
            if (durationCache.size > 48) {
                durationCache.keys.firstOrNull()?.let { durationCache.remove(it) }
            }
        }
        return seconds.takeIf { it > 0L }
    }

    /** Extrahiert den englischen Wikipedia-Artikeltitel aus einer `de.wikipedia.org` `prop=langlinks&lllang=en`-Antwort. */
    fun parseWikipediaEnLanglinkTitle(json: String): String? {
        val block = Regex(""""langlinks"\s*:\s*\[([^\]]+)\]""").find(json)?.groupValues?.getOrNull(1)
            ?: return null
        val title = Regex(""""(?:\*|title)"\s*:\s*"([^"]+)"""").find(block)?.groupValues?.getOrNull(1)
            ?: return null
        return title.replace("\\u0026", "&").replace("\\/", "/").trim().takeIf { it.isNotBlank() }
    }

    /** Extrahiert die Thumbnail-URL aus einer Wikipedia/Wikimedia MediaWiki `pageimages`-Antwort. */
    fun parseWikipediaThumbnailUrl(json: String): String? {
        val raw = Regex(""""thumbnail"\s*:\s*\{[^}]*"source"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.getOrNull(1)
            ?: return null
        val unescaped = raw.replace("\\/", "/")
        val pathNoQuery = unescaped.substringBefore('?')
        return unescaped.takeIf { it.startsWith("http", ignoreCase = true) && !pathNoQuery.endsWith(".svg", ignoreCase = true) }
    }
}

/**
 * Einzelner Diagnose-Trace-Eintrag für ein Online-/LAN-Cover-Matching (DLNA, Radio, DR+, EPG).
 * Wird nur aufgezeichnet, solange die Diagnose-Funktion im Setup-Menü aktiviert ist.
 */
data class MediaCoverTraceEntry(
    val timestampText: String,
    val mediaKind: OledMediaKind,
    val rawTitle: String,
    val cleanedQuery: String?,
    val directSourceUrl: String?,
    val steps: List<String>,
    val resolvedUrl: String?,
    val durationMs: Long,
)

/**
 * Gekoppelt an Setup → Diagnose (`!hideDiagnosticsUi`): protokolliert live jeden Schritt
 * beim DLNA-/Radio-/DR+-Cover-Matching (Roh-Titel, bereinigte Suchanfrage, jede abgefragte
 * freie Datenbank, HTTP-Ergebnis & finale Cover-URL).
 */
object LoeweMediaCoverDiagnostics {
    @Volatile
    var enabled: Boolean = false

    val entries = androidx.compose.runtime.mutableStateListOf<MediaCoverTraceEntry>()

    fun record(entry: MediaCoverTraceEntry) {
        if (!enabled) return
        val apply = {
            entries.add(0, entry)
            while (entries.size > 40) {
                entries.removeAt(entries.lastIndex)
            }
        }
        val mainLooper = android.os.Looper.getMainLooper()
        if (mainLooper != null && android.os.Looper.myLooper() != mainLooper) {
            android.os.Handler(mainLooper).post { apply() }
        } else {
            apply()
        }
    }

    fun clear() {
        val mainLooper = android.os.Looper.getMainLooper()
        if (mainLooper != null && android.os.Looper.myLooper() != mainLooper) {
            android.os.Handler(mainLooper).post { entries.clear() }
        } else {
            entries.clear()
        }
    }

    fun formatForReport(limit: Int = 15): String {
        val snap = entries.toList().take(limit)
        if (snap.isEmpty()) return "  Keine Cover-Match-Einträge aufgezeichnet."
        return buildString {
            snap.forEach { e ->
                val status = if (e.resolvedUrl != null) "TREFFER" else "FALLBACK-ICON"
                appendLine("  - [${e.timestampText}] ${e.mediaKind.name} | $status (${e.durationMs} ms)")
                appendLine("    Roh-Titel: \"${e.rawTitle}\" -> Suchbegriff: \"${e.cleanedQuery ?: "—"}\"")
                if (!e.directSourceUrl.isNullOrBlank()) {
                    appendLine("    Direkt-URL: ${e.directSourceUrl}")
                }
                e.steps.forEach { step -> appendLine("      • $step") }
                if (!e.resolvedUrl.isNullOrBlank()) {
                    appendLine("    Cover-URL: ${e.resolvedUrl}")
                }
            }
        }.trimEnd()
    }
}

/**
 * Leert den RAM- & Disk-Cache für aufgelöste Online-Cover-URLs (z. B. aus dem Diagnose-Menü).
 */
fun clearMediaCoverCache(context: Context) {
    RadioCoverUrlCache.clear(context)
    runCatching { File(context.cacheDir, "epg_artwork").deleteRecursively() }
}

/**
 * Kompaktes oder großes zentriertes OLED- & DLNA-Vorschaubild:
 * 1. Lädt direkt eine bekannte Bild-URL (EPG-Sendungsbild, DR+-Thumbnail, DLNA-/Jellyfin-Cover oder LAN-Foto).
 * 2. Führt bei Radio-, DR+- und DLNA-Wiedergaben (Filme, Serien, Musik) **vor** jedem generischen Icon
 *    einen gecachten Online-Cover-Match über mehrere freie, schlüsselfreie Datenbanken durch:
 *    - **Audio/Musik:** Deezer Public API → iTunes Store (DE/US) → MusicBrainz + Cover Art Archive → Wikipedia (pilicense=any)
 *    - **Video/Filme/Serien:** iTunes Store (DE/US, Movie & TVShow) → TVMaze Open API → Wikipedia DE→EN Langlink + EN/DE Poster (`pilicense=any`)
 * 3. Fällt erst bei vollständig fehlendem Online-Treffer auf scharfkantige **Loewe-os4 Medien-Icons**
 *    (Video / Musik / Bild) bzw. bei TV/Radio auf das [fallback] (Senderlogo) zurück.
 */
@Composable
fun AssistOledArtworkBox(
    directImageUrl: String?,
    radioSongQuery: String?,
    contentDescription: String,
    mediaKind: OledMediaKind = OledMediaKind.TV,
    mediaLookupTitle: String? = null,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val cleanDirect = directImageUrl?.trim()?.takeIf {
        it.startsWith("http://", ignoreCase = true) ||
            it.startsWith("https://", ignoreCase = true) ||
            it.startsWith("//")
    }?.let { url ->
        when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://img.tvspielfilm.de/", ignoreCase = true) -> "https://" + url.substring(7)
            else -> url
        }
    }

    val effectiveLookupKind = when {
        mediaLookupTitle != null -> mediaKind
        radioSongQuery != null -> OledMediaKind.AUDIO
        else -> mediaKind
    }
    val rawTitleForLookup = mediaLookupTitle ?: radioSongQuery
    val cleanLookupQuery = remember(rawTitleForLookup, effectiveLookupKind) {
        LoeweMediaCoverResolver.cleanMediaTitleForLookup(
            rawTitle = rawTitleForLookup,
            mediaKind = effectiveLookupKind,
        )
    }

    var resolvedCoverUrl by remember(cleanDirect, cleanLookupQuery, effectiveLookupKind) {
        mutableStateOf(cleanDirect)
    }

    LaunchedEffect(cleanDirect, cleanLookupQuery, effectiveLookupKind) {
        val startedMs = System.currentTimeMillis()
        val timeText = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
        if (cleanDirect != null) {
            resolvedCoverUrl = cleanDirect
            if (LoeweMediaCoverDiagnostics.enabled && !rawTitleForLookup.isNullOrBlank()) {
                LoeweMediaCoverDiagnostics.record(
                    MediaCoverTraceEntry(
                        timestampText = timeText,
                        mediaKind = effectiveLookupKind,
                        rawTitle = rawTitleForLookup,
                        cleanedQuery = cleanLookupQuery,
                        directSourceUrl = cleanDirect,
                        steps = listOf("Direkt-Cover (NAS / Jellyfin / EPG) verwendet"),
                        resolvedUrl = cleanDirect,
                        durationMs = System.currentTimeMillis() - startedMs,
                    ),
                )
            }
            return@LaunchedEffect
        }
        val query = cleanLookupQuery ?: run {
            resolvedCoverUrl = null
            if (LoeweMediaCoverDiagnostics.enabled && !rawTitleForLookup.isNullOrBlank()) {
                LoeweMediaCoverDiagnostics.record(
                    MediaCoverTraceEntry(
                        timestampText = timeText,
                        mediaKind = effectiveLookupKind,
                        rawTitle = rawTitleForLookup,
                        cleanedQuery = null,
                        directSourceUrl = null,
                        steps = listOf("Titel nach Bereinigung leer/generisch → keine Online-Suche"),
                        resolvedUrl = null,
                        durationMs = System.currentTimeMillis() - startedMs,
                    ),
                )
            }
            return@LaunchedEffect
        }
        val cacheKey = "${effectiveLookupKind.name}:$query"
        val cachedUrl = RadioCoverUrlCache.get(context, cacheKey)
        if (cachedUrl != null) {
            resolvedCoverUrl = cachedUrl.ifBlank { null }
            if (LoeweMediaCoverDiagnostics.enabled) {
                LoeweMediaCoverDiagnostics.record(
                    MediaCoverTraceEntry(
                        timestampText = timeText,
                        mediaKind = effectiveLookupKind,
                        rawTitle = rawTitleForLookup.orEmpty(),
                        cleanedQuery = query,
                        directSourceUrl = null,
                        steps = listOf(if (cachedUrl.isNotBlank()) "Cache-Treffer (lokal)" else "Cache-Eintrag: zuletzt kein Treffer (in Diagnose Cache leeren zum Nachtesten)"),
                        resolvedUrl = cachedUrl.ifBlank { null },
                        durationMs = System.currentTimeMillis() - startedMs,
                    ),
                )
            }
            return@LaunchedEffect
        }
        val traceSteps = mutableListOf<String>()
        val found = withContext(Dispatchers.IO) {
            when (effectiveLookupKind) {
                OledMediaKind.VIDEO -> lookupVideoArtworkMultiDb(query, traceSteps)
                OledMediaKind.AUDIO, OledMediaKind.RADIO -> lookupAudioArtworkMultiDb(query, traceSteps)
                OledMediaKind.TV -> lookupVideoArtworkMultiDb(query, traceSteps)
                OledMediaKind.IMAGE -> null
            }
        }
        RadioCoverUrlCache.put(context, cacheKey, found.orEmpty())
        resolvedCoverUrl = found
        if (LoeweMediaCoverDiagnostics.enabled) {
            LoeweMediaCoverDiagnostics.record(
                MediaCoverTraceEntry(
                    timestampText = timeText,
                    mediaKind = effectiveLookupKind,
                    rawTitle = rawTitleForLookup.orEmpty(),
                    cleanedQuery = query,
                    directSourceUrl = null,
                    steps = traceSteps,
                    resolvedUrl = found,
                    durationMs = System.currentTimeMillis() - startedMs,
                ),
            )
        }
    }

    val bitmap = resolvedCoverUrl?.let { rememberEpgArtworkBitmap(imageUrl = it) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else if (mediaKind == OledMediaKind.VIDEO || mediaKind == OledMediaKind.AUDIO || mediaKind == OledMediaKind.IMAGE) {
        Sl420LoeweMediaFallbackIcon(
            mediaKind = mediaKind,
            modifier = modifier,
        )
    } else {
        fallback()
    }
}

/**
 * Generisches Video-, Musik- oder Bild-Icon im puristischen, scharfkantigen **Loewe-os4 Stil**
 * als Fallback im Assist-Media-OLED und im DLNA-Bereich, wenn kein NAS- oder Online-Cover verfügbar ist.
 */
@Composable
fun Sl420LoeweMediaFallbackIcon(
    mediaKind: OledMediaKind,
    modifier: Modifier = Modifier,
) {
    val accent = LoeweIceBlue
    val fg = LoewePlatinum
    Box(
        modifier = modifier
            .background(androidx.compose.ui.graphics.Color(0xFF0A1626))
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val stroke = (w * 0.045f).coerceIn(1.5f, 3.2f)
            when (mediaKind) {
                OledMediaKind.VIDEO -> {
                    val top = h * 0.16f
                    val rectH = h * 0.68f
                    drawRect(
                        color = fg.copy(alpha = 0.85f),
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.08f, top),
                        size = androidx.compose.ui.geometry.Size(w * 0.84f, rectH),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                    )
                    drawLine(
                        color = accent,
                        start = androidx.compose.ui.geometry.Offset(w * 0.08f, top),
                        end = androidx.compose.ui.geometry.Offset(w * 0.92f, top),
                        strokeWidth = stroke * 1.1f,
                    )
                    val playPath = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.40f, h * 0.34f)
                        lineTo(w * 0.68f, h * 0.50f)
                        lineTo(w * 0.40f, h * 0.66f)
                        close()
                    }
                    drawPath(playPath, color = accent)
                }

                OledMediaKind.AUDIO, OledMediaKind.RADIO -> {
                    val stemW = stroke * 1.15f
                    drawLine(
                        color = fg,
                        start = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.24f),
                        end = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.72f),
                        strokeWidth = stemW,
                    )
                    drawLine(
                        color = fg,
                        start = androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.18f),
                        end = androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.64f),
                        strokeWidth = stemW,
                    )
                    drawLine(
                        color = accent,
                        start = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.24f),
                        end = androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.18f),
                        strokeWidth = stemW * 1.8f,
                    )
                    drawRect(
                        color = accent,
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.20f, h * 0.66f),
                        size = androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.12f),
                    )
                    drawRect(
                        color = fg,
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.54f, h * 0.58f),
                        size = androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.12f),
                    )
                }

                OledMediaKind.IMAGE, OledMediaKind.TV -> {
                    drawRect(
                        color = fg.copy(alpha = 0.85f),
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.10f, h * 0.14f),
                        size = androidx.compose.ui.geometry.Size(w * 0.80f, h * 0.72f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                    )
                    drawRect(
                        color = accent,
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.26f),
                        size = androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.14f),
                    )
                    val mountain = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.14f, h * 0.80f)
                        lineTo(w * 0.38f, h * 0.48f)
                        lineTo(w * 0.56f, h * 0.66f)
                        lineTo(w * 0.70f, h * 0.54f)
                        lineTo(w * 0.86f, h * 0.80f)
                        close()
                    }
                    drawPath(mountain, color = fg.copy(alpha = 0.75f))
                }
            }
        }
    }
}

/**
 * RAM- & Disk-Cache für aufgelöste Online-Cover-URLs (verhindert unnötige Wiederholungsabfragen
 * für dieselben NAS-/DLNA-Titel, auch nach App-Neustart).
 */
private object RadioCoverUrlCache {
    private val map = LinkedHashMap<String, String>(128, 0.75f, true)
    @Volatile
    private var loadedFromDisk = false

    private fun ensureDiskLoaded(context: Context) {
        if (loadedFromDisk) return
        synchronized(this) {
            if (loadedFromDisk) return
            loadedFromDisk = true
            runCatching {
                val file = File(context.cacheDir, "media_cover_url_cache_v1.tsv")
                if (!file.exists()) return
                file.readLines(Charsets.UTF_8).forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        val k = line.substring(0, tab)
                        val v = line.substring(tab + 1)
                        if (v.isNotBlank()) map[k] = v
                    }
                }
            }
        }
    }

    fun get(context: Context, query: String): String? {
        ensureDiskLoaded(context)
        return synchronized(this) { map[query.lowercase()] }
    }

    fun put(context: Context, query: String, url: String) {
        ensureDiskLoaded(context)
        val key = query.lowercase()
        val snapshot = synchronized(this) {
            map[key] = url
            if (map.size > 240) {
                val firstKey = map.keys.firstOrNull()
                if (firstKey != null) map.remove(firstKey)
            }
            if (url.isNotBlank()) map.entries.filter { it.value.isNotBlank() }.map { it.key to it.value } else null
        }
        if (snapshot != null) {
            runCatching {
                val file = File(context.cacheDir, "media_cover_url_cache_v1.tsv")
                file.writeText(snapshot.joinToString("\n") { "${it.first}\t${it.second}" }, Charsets.UTF_8)
            }
        }
    }

    fun clear(context: Context) {
        synchronized(this) {
            map.clear()
            loadedFromDisk = true
        }
        runCatching { File(context.cacheDir, "media_cover_url_cache_v1.tsv").delete() }
    }
}

private data class HttpShortResponse(val code: Int, val body: String?)

private fun fetchJsonWithStatus(urlStr: String, timeoutMs: Int = 2_600): HttpShortResponse = runCatching {
    val conn = (java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        requestMethod = "GET"
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "LoeweBuddy/1.8 (Android; Community Companion)")
        setRequestProperty("Accept", "application/json")
    }
    try {
        val code = conn.responseCode
        val body = if (code in 200..299) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else null
        HttpShortResponse(code, body)
    } finally {
        conn.disconnect()
    }
}.getOrElse { HttpShortResponse(-1, null) }

private fun lookupItunesArtwork(
    query: String,
    media: String,
    entity: String,
    country: String = "DE",
    trace: MutableList<String>,
): String? {
    val cleanQ = query.replace(" - ", " ").replace(":", " ").replace(Regex("\\s+"), " ").trim()
    val encoded = java.net.URLEncoder.encode(cleanQ, "UTF-8")
    val res = fetchJsonWithStatus("https://itunes.apple.com/search?term=$encoded&media=$media&entity=$entity&country=$country&limit=1")
    val match = res.body?.let { json ->
        Regex(""""artworkUrl100"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.getOrNull(1)
            ?.replace("\\/", "/")
            ?.replace("100x100bb", "400x400bb")
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }
    }
    trace.add("iTunes($country/$entity) \"$cleanQ\" -> HTTP ${res.code} · ${if (match != null) "✓ TREFFER" else "0 Treffer"}")
    return match
}

private fun lookupDeezerArtwork(query: String, trace: MutableList<String>): String? {
    val encoded = java.net.URLEncoder.encode(query, "UTF-8")
    val res = fetchJsonWithStatus("https://api.deezer.com/search?q=$encoded&limit=1")
    val match = res.body?.let { LoeweMediaCoverResolver.parseDeezerCoverUrl(it) }
    trace.add("Deezer \"$query\" -> HTTP ${res.code} · ${if (match != null) "✓ TREFFER" else "0 Treffer"}")
    return match
}

private fun lookupTvMazeArtwork(query: String, trace: MutableList<String>): String? {
    val encoded = java.net.URLEncoder.encode(query, "UTF-8")
    val res = fetchJsonWithStatus("https://api.tvmaze.com/singlesearch/shows?q=$encoded")
    val match = res.body?.let { LoeweMediaCoverResolver.parseTvMazePosterUrl(it) }
    trace.add("TVMaze \"$query\" -> HTTP ${res.code} · ${if (match != null) "✓ TREFFER" else "0 Treffer"}")
    return match
}

private fun lookupMusicBrainzCoverArt(query: String, trace: MutableList<String>): String? {
    val encoded = java.net.URLEncoder.encode(query, "UTF-8")
    val res = fetchJsonWithStatus("https://musicbrainz.org/ws/2/recording/?query=$encoded&fmt=json&limit=1", timeoutMs = 2_800)
    val releaseId = res.body?.let { LoeweMediaCoverResolver.parseMusicBrainzReleaseId(it) }
    if (releaseId == null) {
        trace.add("MusicBrainz \"$query\" -> HTTP ${res.code} · kein Release")
        return null
    }
    val caaUrl = "https://coverartarchive.org/release/$releaseId/front-250"
    val exists = runCatching {
        val conn = (java.net.URL(caaUrl).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 2_000
            readTimeout = 2_000
            requestMethod = "HEAD"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "LoeweBuddy/1.8 (Android; Community Companion)")
        }
        try {
            conn.responseCode in 200..299
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)
    trace.add("CoverArtArchive($releaseId) -> ${if (exists) "✓ TREFFER" else "kein Cover"}")
    return if (exists) caaUrl else null
}

/**
 * Löst deutsche Film-/Serien-/Musik-Titel über `de.wikipedia.org` (`prop=langlinks&lllang=en`)
 * in den exakten englischen Originaltitel auf und lädt das offizielle Fair-Use-Kinoposter/Cover
 * von `en.wikipedia.org` mit `pilicense=any`.
 */
private fun lookupWikipediaLanglinkEnPoster(query: String, trace: MutableList<String>): String? {
    val cleanQ = query.replace(" - ", " ").replace(Regex("\\s+"), " ").trim()
    val encodedDe = java.net.URLEncoder.encode(cleanQ, "UTF-8")
    val deRes = fetchJsonWithStatus(
        "https://de.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$encodedDe&gsrlimit=1&prop=langlinks&lllang=en&format=json",
    )
    val enTitle = deRes.body?.let { LoeweMediaCoverResolver.parseWikipediaEnLanglinkTitle(it) }
    if (enTitle.isNullOrBlank()) {
        trace.add("Wiki(DE→EN) \"$cleanQ\" -> HTTP ${deRes.code} · kein EN-Langlink")
        return null
    }
    val encodedEn = java.net.URLEncoder.encode(enTitle, "UTF-8")
    val enRes = fetchJsonWithStatus(
        "https://en.wikipedia.org/w/api.php?action=query&titles=$encodedEn&prop=pageimages&pithumbsize=400&pilicense=any&format=json",
    )
    val poster = enRes.body?.let { LoeweMediaCoverResolver.parseWikipediaThumbnailUrl(it) }
    trace.add("Wiki(DE→EN) \"$enTitle\" -> HTTP ${enRes.code} · ${if (poster != null) "✓ TREFFER" else "kein Poster"}")
    return poster
}

private fun lookupWikipediaArtwork(query: String, lang: String, trace: MutableList<String>): String? {
    val encoded = java.net.URLEncoder.encode(query, "UTF-8")
    val url = "https://$lang.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrlimit=2&prop=pageimages&pithumbsize=400&pilicense=any&format=json"
    val res = fetchJsonWithStatus(url)
    val match = res.body?.let { LoeweMediaCoverResolver.parseWikipediaThumbnailUrl(it) }
    trace.add("Wikipedia($lang) \"$query\" -> HTTP ${res.code} · ${if (match != null) "✓ TREFFER" else "0 Treffer"}")
    return match
}

private fun lookupAudioArtworkMultiDb(songQuery: String, trace: MutableList<String>): String? =
    lookupDeezerArtwork(songQuery, trace)
        ?: lookupItunesArtwork(songQuery, media = "music", entity = "song", country = "DE", trace = trace)
        ?: lookupItunesArtwork(songQuery, media = "music", entity = "album", country = "DE", trace = trace)
        ?: lookupItunesArtwork(songQuery, media = "music", entity = "song", country = "US", trace = trace)
        ?: lookupMusicBrainzCoverArt(songQuery, trace)
        ?: lookupWikipediaLanglinkEnPoster(songQuery, trace)
        ?: lookupWikipediaArtwork(songQuery, lang = "en", trace = trace)

private fun lookupVideoArtworkMultiDb(videoQuery: String, trace: MutableList<String>): String? =
    lookupItunesArtwork(videoQuery, media = "movie", entity = "movie", country = "DE", trace = trace)
        ?: lookupWikipediaLanglinkEnPoster(videoQuery, trace)
        ?: lookupItunesArtwork(videoQuery, media = "tvShow", entity = "tvSeason", country = "DE", trace = trace)
        ?: lookupTvMazeArtwork(videoQuery, trace)
        ?: lookupItunesArtwork(videoQuery, media = "movie", entity = "movie", country = "US", trace = trace)
        ?: lookupWikipediaArtwork(videoQuery, lang = "en", trace = trace)
        ?: lookupWikipediaArtwork(videoQuery, lang = "de", trace = trace)

@Composable
private fun rememberEpgArtworkBitmap(imageUrl: String): ImageBitmap? {
    val context = LocalContext.current
    val cacheKey = "epg_art:$imageUrl"
    var bitmap by remember(cacheKey) { mutableStateOf(LoeweImageCache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            readDiskCachedThumbnail(context, "epg_artwork", imageUrl)
                ?: fetchExternalArtwork(context, imageUrl)
        }
        if (loaded != null) {
            LoeweImageCache.put(cacheKey, loaded)
            bitmap = loaded
        }
    }
    return bitmap
}

private fun fetchExternalArtwork(
    context: Context,
    originalUrl: String,
): ImageBitmap? {
    val candidates = buildList {
        if (originalUrl.startsWith("http://", ignoreCase = true)) {
            add("https://" + originalUrl.substring(7))
            add(originalUrl)
        } else {
            add(originalUrl)
        }
    }
    for (startUrl in candidates) {
        val bytes = downloadImageBytesWithRedirects(startUrl) ?: continue
        if (bytes.size < 128) continue
        val decoded = decodeScaledBitmap(bytes, maxEdgePx = 960) ?: continue
        runCatching {
            val dir = File(context.cacheDir, "epg_artwork").apply { mkdirs() }
            val file = File(dir, "${sha256Short(originalUrl)}.jpg")
            FileOutputStream(file).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
        }
        return decoded.asImageBitmap()
    }
    return null
}

private fun downloadImageBytesWithRedirects(startUrl: String, maxHops: Int = 4): ByteArray? = runCatching {
    var currentUrl = startUrl
    for (hop in 0..maxHops) {
        val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 8_000
            instanceFollowRedirects = false
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) LoeweRemote/1.0")
            setRequestProperty("Accept", "image/webp,image/jpeg,image/png,image/*;q=0.8")
            setRequestProperty("Connection", "close")
        }
        try {
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")?.trim().orEmpty()
                if (location.isBlank()) return@runCatching null
                currentUrl = URL(URL(currentUrl), location).toString()
                continue
            }
            if (code !in 200..299) return@runCatching null
            return@runCatching conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
    null
}.getOrNull()

private fun decodeScaledBitmap(bytes: ByteArray, maxEdgePx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxEdgePx || bounds.outHeight / sampleSize > maxEdgePx) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

/**
 * SL420 16:9 DR+-Aufnahme-Vorschau: lädt TV-Thumbnail falls vorhanden,
 * ansonsten elegantes SL420-DR+-Vorschaubild mit Sender- und Dauer-Badge.
 */
@Composable
fun Sl420DRPlusPreviewBox(
    caption: String,
    channelName: String,
    durationSeconds: Long?,
    previewUrl: String?,
    streamUrlForFrame: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val epgLogos = LocalEpgChannelLogos.current
    val customLogos = LocalCustomChannelLogos.current
    val image = rememberLanImageBitmap(
        imageUrl = previewUrl,
        videoStreamFallbackUrl = streamUrlForFrame,
    )
    val customEntry = remember(channelName, customLogos) {
        if (channelName.isNotBlank()) LoeweCustomLogoStore.resolveOverride(customLogos, channelName) else null
    }
    val customBitmap = rememberCustomLogoBitmap(customEntry)
    val stationCacheKey = remember(channelName) {
        if (channelName.isNotBlank()) EuropeanStationLogoCatalog.canonicalCacheKey(channelName) else null
    }
    val stationCandidates = remember(channelName, epgLogos) {
        if (channelName.isBlank() || customEntry != null) {
            emptyList()
        } else {
            de.loewe.remote.data.epg.StationLogoCatalog.resolveCandidateUrls(
                context = context,
                channelName = channelName,
                epgLogos = epgLogos,
                tvLogoUrl = null,
            )
        }
    }
    val stationLogoAsset = if (image == null && customBitmap == null && stationCandidates.isNotEmpty()) {
        rememberStationLogoAsset(
            stationCacheKey = stationCacheKey,
            candidateUrls = stationCandidates,
        )
    } else {
        null
    }
    val fallbackStationBitmap = customBitmap ?: stationLogoAsset?.bitmap
    val fallbackNeedsLightBackdrop = customBitmap == null && (stationLogoAsset?.needsLightBackdrop == true)
    val stationBrand = remember(channelName) {
        if (channelName.isNotBlank()) EuropeanStationLogoCatalog.match(channelName) else null
    }
    val accent = stationBrand?.primaryColor ?: stationAccentColor(channelName.ifBlank { caption })

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(3.dp))
            .background(
                Brush.verticalGradient(
                    listOf(LoeweElevated, LoeweAnthracite, LoeweObsidian),
                ),
            ),
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Dezenter Verlauf unten für Lesbarkeit der Badges
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, LoeweObsidian.copy(alpha = 0.9f)),
                        ),
                    ),
            )
        } else if (fallbackStationBitmap != null) {
            if (fallbackNeedsLightBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFEEF2F6).copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = fallbackStationBitmap,
                        contentDescription = channelName.ifBlank { caption },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                Image(
                    bitmap = fallbackStationBitmap,
                    contentDescription = channelName.ifBlank { caption },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                )
            }
        } else if (stationBrand != null) {
            EuropeanStationLogoMark(brand = stationBrand)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 28.dp, height = 2.dp)
                        .background(accent),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = buildStationMonogram(channelName.ifBlank { caption }),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Light,
                        letterSpacing = 1.8.sp,
                    ),
                    color = LoewePlatinum.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // DR+ Kennzeichnung oben links
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .background(LoeweObsidian.copy(alpha = 0.82f), RoundedCornerShape(2.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(LoeweRed),
            )
            Text(
                text = "DR+",
                style = MaterialTheme.typography.labelSmall,
                color = LoewePlatinum,
            )
        }

        // Dauer oben rechts
        if (durationSeconds != null && durationSeconds > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(LoeweObsidian.copy(alpha = 0.82f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "${durationSeconds / 60} min",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
            }
        }

        if (channelName.isNotBlank()) {
            Text(
                text = channelName.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                color = LoeweSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 7.dp, vertical = 5.dp),
            )
        }
    }
}

private fun buildStationMonogram(name: String): String {
    val clean = name.trim()
        .replace(" HD", "", ignoreCase = true)
        .replace(" UHD", "", ignoreCase = true)
        .trim()
    if (clean.isBlank()) return "TV"
    if (clean.length <= 7) return clean.uppercase(Locale.ROOT)
    val words = clean.split(' ', '-', '_').filter { it.isNotBlank() }
    return if (words.size >= 2) {
        words.take(3).joinToString("") { it.first().uppercaseChar().toString() }
    } else {
        clean.take(6).uppercase(Locale.ROOT)
    }
}

private fun stationAccentColor(name: String): Color {
    val lower = name.lowercase(Locale.ROOT)
    return when {
        lower.contains("erste") || lower.contains("ard") -> Color(0xFF3E8EDE)
        lower.contains("zdf") -> Color(0xFFE67E22)
        lower.contains("arte") -> Color(0xFFE05A2B)
        lower.contains("rtl") || lower.contains("prosieben") || lower.contains("pro7") -> LoeweRed
        lower.contains("sat.1") || lower.contains("sat1") -> Color(0xFF4CA8E0)
        lower.contains("3sat") -> Color(0xFFD63031)
        lower.contains("sky") -> Color(0xFF6C5CE7)
        else -> LoeweIceBlue
    }
}
