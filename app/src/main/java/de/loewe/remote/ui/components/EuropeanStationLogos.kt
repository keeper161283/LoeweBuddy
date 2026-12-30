package de.loewe.remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import java.util.Locale

enum class StationLogoStyle {
    ARD_ONE,
    ZDF_SPHERE,
    RTL_TRICOLOR,
    RTL_ZWEI,
    SAT1_BALL,
    PROSIEBEN_SQUARE,
    VOX_DOT,
    KABEL_EINS_RING,
    EUROSPORT_RING,
    THREE_SAT_SQUARE,
    ARTE_WORDMARK,
    SWISS_AUSTRIA_PILL,
    SKY_PILL,
    NEWS_TICKER,
    CLASSIC_BADGE,
}

data class EuropeanStationBrand(
    val canonicalKey: String,
    val displayLabel: String,
    val subLabel: String = "",
    val primaryColor: Color,
    val secondaryColor: Color = primaryColor,
    val style: StationLogoStyle = StationLogoStyle.CLASSIC_BADGE,
    val aliases: List<String> = emptyList(),
)

/**
 * Lokaler Katalog und Fuzzy-Matcher für die gängigsten europäischen Kabel- und Satelliten-Sender
 * (DVB-C / Astra 19,2°E / Hotbird 13°E / DACH / UK / FR / IT / ES / Benelux).
 *
 * Wird gleichzeitig für:
 * 1. Normalisierte lokale Disk-Cache-Keys (senderübergreifendes Caching über alle Favoriten-/Sat-Listen),
 * 2. Sofortige, verzögerungsfreie lokale Marken-Logos im SL420-Design verwendet.
 */
object EuropeanStationLogoCatalog {

    private val brands: List<EuropeanStationBrand> = listOf(
        // --- ARD & Öffentlich-Rechtliche DE ---
        EuropeanStationBrand(
            canonicalKey = "das_erste",
            displayLabel = "Das Erste",
            subLabel = "ARD",
            primaryColor = Color(0xFF003B8E),
            secondaryColor = Color(0xFF2B7DE9),
            style = StationLogoStyle.ARD_ONE,
            aliases = listOf("das erste", "daserste", "ard", "ard das erste", "erste"),
        ),
        EuropeanStationBrand(
            canonicalKey = "zdf",
            displayLabel = "ZDF",
            primaryColor = Color(0xFFFA7D19),
            secondaryColor = Color(0xFFFFA94D),
            style = StationLogoStyle.ZDF_SPHERE,
            aliases = listOf("zdf"),
        ),
        EuropeanStationBrand(
            canonicalKey = "zdfneo",
            displayLabel = "ZDF",
            subLabel = "neo",
            primaryColor = Color(0xFF22C55E),
            secondaryColor = Color(0xFFFA7D19),
            style = StationLogoStyle.ZDF_SPHERE,
            aliases = listOf("zdfneo", "zdf neo"),
        ),
        EuropeanStationBrand(
            canonicalKey = "zdfinfo",
            displayLabel = "ZDF",
            subLabel = "info",
            primaryColor = Color(0xFF0EA5E9),
            secondaryColor = Color(0xFFFA7D19),
            style = StationLogoStyle.ZDF_SPHERE,
            aliases = listOf("zdfinfo", "zdf info"),
        ),
        EuropeanStationBrand(
            canonicalKey = "3sat",
            displayLabel = "3sat",
            primaryColor = Color(0xFFE11D2E),
            secondaryColor = Color(0xFFFFFFFF),
            style = StationLogoStyle.THREE_SAT_SQUARE,
            aliases = listOf("3sat", "3 sat"),
        ),
        EuropeanStationBrand(
            canonicalKey = "arte",
            displayLabel = "arte",
            primaryColor = Color(0xFFFA481C),
            secondaryColor = Color(0xFFFF7A50),
            style = StationLogoStyle.ARTE_WORDMARK,
            aliases = listOf("arte", "arte deutsch", "arte francais"),
        ),
        EuropeanStationBrand(
            canonicalKey = "phoenix",
            displayLabel = "phoenix",
            primaryColor = Color(0xFF008B9A),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("phoenix"),
        ),
        EuropeanStationBrand(
            canonicalKey = "one",
            displayLabel = "ONE",
            subLabel = "ARD",
            primaryColor = Color(0xFF9333EA),
            secondaryColor = Color(0xFFEC4899),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("one", "ard one", "einsfestival"),
        ),
        EuropeanStationBrand(
            canonicalKey = "tagesschau24",
            displayLabel = "tagesschau24",
            primaryColor = Color(0xFF0052A5),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("tagesschau24", "tagesschau 24"),
        ),
        EuropeanStationBrand(
            canonicalKey = "ard_alpha",
            displayLabel = "ARD alpha",
            primaryColor = Color(0xFF1D4ED8),
            secondaryColor = Color(0xFF60A5FA),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("ard alpha", "ardalpha", "br alpha"),
        ),
        EuropeanStationBrand(
            canonicalKey = "kika",
            displayLabel = "KiKA",
            primaryColor = Color(0xFFF59E0B),
            secondaryColor = Color(0xFFEF4444),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("kika", "ki.ka", "kinderkanal"),
        ),
        EuropeanStationBrand(
            canonicalKey = "br",
            displayLabel = "BR",
            subLabel = "FERNSEHEN",
            primaryColor = Color(0xFF007BC0),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("br", "br fernsehen", "bayerisches fernsehen", "bfs"),
        ),
        EuropeanStationBrand(
            canonicalKey = "wdr",
            displayLabel = "WDR",
            primaryColor = Color(0xFF00345F),
            secondaryColor = Color(0xFF3B82F6),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("wdr", "wdr fernsehen"),
        ),
        EuropeanStationBrand(
            canonicalKey = "ndr",
            displayLabel = "NDR",
            primaryColor = Color(0xFF0C4A6E),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("ndr", "ndr fernsehen", "ndr fs"),
        ),
        EuropeanStationBrand(
            canonicalKey = "swr",
            displayLabel = "SWR",
            primaryColor = Color(0xFF0369A1),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("swr", "swr fernsehen", "swr bw", "swr rp"),
        ),
        EuropeanStationBrand(
            canonicalKey = "mdr",
            displayLabel = "mdr",
            primaryColor = Color(0xFF0284C7),
            secondaryColor = Color(0xFFF59E0B),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("mdr", "mdr fernsehen", "mdr sachsen", "mdr thueringen"),
        ),
        EuropeanStationBrand(
            canonicalKey = "hr",
            displayLabel = "hr",
            subLabel = "FERNSEHEN",
            primaryColor = Color(0xFF004F9F),
            secondaryColor = Color(0xFF60A5FA),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("hr", "hr fernsehen", "hrfernsehen"),
        ),
        EuropeanStationBrand(
            canonicalKey = "rbb",
            displayLabel = "rbb",
            primaryColor = Color(0xFFC8102E),
            secondaryColor = Color(0xFFF43F5E),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("rbb", "rbb fernsehen", "rbb berlin", "rbb brandenburg"),
        ),
        EuropeanStationBrand(
            canonicalKey = "sr",
            displayLabel = "SR",
            subLabel = "FERNSEHEN",
            primaryColor = Color(0xFF005CA9),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("sr", "sr fernsehen"),
        ),

        // --- Private Sender DE ---
        EuropeanStationBrand(
            canonicalKey = "rtl",
            displayLabel = "RTL",
            primaryColor = Color(0xFFE11D2E),
            secondaryColor = Color(0xFF2563EB),
            style = StationLogoStyle.RTL_TRICOLOR,
            aliases = listOf("rtl", "rtl television", "rtl tv"),
        ),
        EuropeanStationBrand(
            canonicalKey = "rtlzwei",
            displayLabel = "RTLZWEI",
            primaryColor = Color(0xFF00B4D8),
            secondaryColor = Color(0xFFEC4899),
            style = StationLogoStyle.RTL_ZWEI,
            aliases = listOf("rtlzwei", "rtl zwei", "rtl2", "rtl 2", "rtl ii"),
        ),
        EuropeanStationBrand(
            canonicalKey = "vox",
            displayLabel = "VOX",
            primaryColor = Color(0xFFD9261C),
            secondaryColor = Color(0xFFFF6B57),
            style = StationLogoStyle.VOX_DOT,
            aliases = listOf("vox"),
        ),
        EuropeanStationBrand(
            canonicalKey = "voxup",
            displayLabel = "VOXup",
            primaryColor = Color(0xFFDC2626),
            secondaryColor = Color(0xFFF97316),
            style = StationLogoStyle.VOX_DOT,
            aliases = listOf("voxup", "vox up"),
        ),
        EuropeanStationBrand(
            canonicalKey = "sat1",
            displayLabel = "SAT.1",
            primaryColor = Color(0xFF2563EB),
            secondaryColor = Color(0xFFF59E0B),
            style = StationLogoStyle.SAT1_BALL,
            aliases = listOf("sat 1", "sat.1", "sat1", "sat eins"),
        ),
        EuropeanStationBrand(
            canonicalKey = "sat1_gold",
            displayLabel = "SAT.1",
            subLabel = "GOLD",
            primaryColor = Color(0xFFD4AF37),
            secondaryColor = Color(0xFFF59E0B),
            style = StationLogoStyle.SAT1_BALL,
            aliases = listOf("sat 1 gold", "sat.1 gold", "sat1 gold"),
        ),
        EuropeanStationBrand(
            canonicalKey = "prosieben",
            displayLabel = "ProSieben",
            primaryColor = Color(0xFFE2001A),
            secondaryColor = Color(0xFFFF4D5A),
            style = StationLogoStyle.PROSIEBEN_SQUARE,
            aliases = listOf("prosieben", "pro 7", "pro7"),
        ),
        EuropeanStationBrand(
            canonicalKey = "prosieben_maxx",
            displayLabel = "ProSieben",
            subLabel = "MAXX",
            primaryColor = Color(0xFFF59E0B),
            secondaryColor = Color(0xFFE2001A),
            style = StationLogoStyle.PROSIEBEN_SQUARE,
            aliases = listOf("prosieben maxx", "pro7 maxx", "pro 7 maxx"),
        ),
        EuropeanStationBrand(
            canonicalKey = "kabel_eins",
            displayLabel = "kabel eins",
            primaryColor = Color(0xFFF97316),
            secondaryColor = Color(0xFFFB923C),
            style = StationLogoStyle.KABEL_EINS_RING,
            aliases = listOf("kabel eins", "kabeleins", "kabel 1", "kabel1"),
        ),
        EuropeanStationBrand(
            canonicalKey = "kabel_eins_doku",
            displayLabel = "kabel eins",
            subLabel = "DOKU",
            primaryColor = Color(0xFFEA580C),
            secondaryColor = Color(0xFFFBBF24),
            style = StationLogoStyle.KABEL_EINS_RING,
            aliases = listOf("kabel eins doku", "kabel 1 doku", "kabeleins doku"),
        ),
        EuropeanStationBrand(
            canonicalKey = "nitro",
            displayLabel = "NITRO",
            primaryColor = Color(0xFFEA580C),
            secondaryColor = Color(0xFFEF4444),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("nitro", "rtl nitro"),
        ),
        EuropeanStationBrand(
            canonicalKey = "super_rtl",
            displayLabel = "RTL SUPER",
            primaryColor = Color(0xFFF97316),
            secondaryColor = Color(0xFFEC4899),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("super rtl", "superrtl", "rtl super", "toggo"),
        ),
        EuropeanStationBrand(
            canonicalKey = "rtlup",
            displayLabel = "RTLup",
            primaryColor = Color(0xFF8B5CF6),
            secondaryColor = Color(0xFFEC4899),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("rtlup", "rtl up", "rtlplus", "rtl plus"),
        ),
        EuropeanStationBrand(
            canonicalKey = "ntv",
            displayLabel = "n-tv",
            primaryColor = Color(0xFFDC2626),
            secondaryColor = Color(0xFFEF4444),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("n tv", "ntv", "n-tv"),
        ),
        EuropeanStationBrand(
            canonicalKey = "welt",
            displayLabel = "WELT",
            primaryColor = Color(0xFF003A70),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("welt", "n24", "welt tv"),
        ),
        EuropeanStationBrand(
            canonicalKey = "sixx",
            displayLabel = "sixx",
            primaryColor = Color(0xFF84CC16),
            secondaryColor = Color(0xFFEC4899),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("sixx"),
        ),
        EuropeanStationBrand(
            canonicalKey = "dmax",
            displayLabel = "DMAX",
            primaryColor = Color(0xFFEAB308),
            secondaryColor = Color(0xFFCA8A04),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("dmax"),
        ),
        EuropeanStationBrand(
            canonicalKey = "tlc",
            displayLabel = "TLC",
            primaryColor = Color(0xFFE11D48),
            secondaryColor = Color(0xFFFB7185),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("tlc"),
        ),
        EuropeanStationBrand(
            canonicalKey = "tele5",
            displayLabel = "TELE 5",
            primaryColor = Color(0xFF7C3AED),
            secondaryColor = Color(0xFFA78BFA),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("tele 5", "tele5"),
        ),
        EuropeanStationBrand(
            canonicalKey = "comedy_central",
            displayLabel = "COMEDY CENTRAL",
            primaryColor = Color(0xFFFACC15),
            secondaryColor = Color(0xFFEAB308),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("comedy central", "comedycentral"),
        ),
        EuropeanStationBrand(
            canonicalKey = "nick",
            displayLabel = "NICK",
            primaryColor = Color(0xFFF97316),
            secondaryColor = Color(0xFFFB923C),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("nick", "nickelodeon"),
        ),
        EuropeanStationBrand(
            canonicalKey = "disney_channel",
            displayLabel = "DISNEY",
            subLabel = "CHANNEL",
            primaryColor = Color(0xFF2563EB),
            secondaryColor = Color(0xFF60A5FA),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("disney channel", "disney"),
        ),
        EuropeanStationBrand(
            canonicalKey = "sport1",
            displayLabel = "SPORT1",
            primaryColor = Color(0xFFFACC15),
            secondaryColor = Color(0xFFF59E0B),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("sport1", "sport 1"),
        ),
        EuropeanStationBrand(
            canonicalKey = "eurosport1",
            displayLabel = "EUROSPORT 1",
            primaryColor = Color(0xFF1D4ED8),
            secondaryColor = Color(0xFFE11D48),
            style = StationLogoStyle.EUROSPORT_RING,
            aliases = listOf("eurosport 1", "eurosport1", "eurosport"),
        ),
        EuropeanStationBrand(
            canonicalKey = "eurosport2",
            displayLabel = "EUROSPORT 2",
            primaryColor = Color(0xFF1E40AF),
            secondaryColor = Color(0xFFE11D48),
            style = StationLogoStyle.EUROSPORT_RING,
            aliases = listOf("eurosport 2", "eurosport2"),
        ),
        EuropeanStationBrand(
            canonicalKey = "deluxe_music",
            displayLabel = "DELUXE",
            subLabel = "MUSIC",
            primaryColor = Color(0xFFD4AF37),
            secondaryColor = Color(0xFFE2E8F0),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("deluxe music", "deluxe"),
        ),
        EuropeanStationBrand(
            canonicalKey = "df1",
            displayLabel = "DF1",
            primaryColor = Color(0xFFDC2626),
            secondaryColor = Color(0xFFF87171),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("df1"),
        ),
        EuropeanStationBrand(
            canonicalKey = "bibel_tv",
            displayLabel = "Bibel TV",
            primaryColor = Color(0xFF0284C7),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("bibel tv", "bibeltv"),
        ),
        EuropeanStationBrand(
            canonicalKey = "qvc",
            displayLabel = "QVC",
            primaryColor = Color(0xFF0284C7),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("qvc", "qvc2", "qvc style"),
        ),
        EuropeanStationBrand(
            canonicalKey = "hse",
            displayLabel = "HSE",
            primaryColor = Color(0xFF0D9488),
            secondaryColor = Color(0xFF2DD4BF),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("hse", "hse24", "hse extra", "hse trend"),
        ),

        // --- Österreich & Schweiz (ORF / SRF / ServusTV) ---
        EuropeanStationBrand(
            canonicalKey = "orf1",
            displayLabel = "ORF 1",
            primaryColor = Color(0xFFCC0000),
            secondaryColor = Color(0xFF22C55E),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("orf 1", "orf1", "orf eins"),
        ),
        EuropeanStationBrand(
            canonicalKey = "orf2",
            displayLabel = "ORF 2",
            primaryColor = Color(0xFFCC0000),
            secondaryColor = Color(0xFFEF4444),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("orf 2", "orf2"),
        ),
        EuropeanStationBrand(
            canonicalKey = "orf3",
            displayLabel = "ORF III",
            primaryColor = Color(0xFF991B1B),
            secondaryColor = Color(0xFFEF4444),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("orf iii", "orf 3", "orf3"),
        ),
        EuropeanStationBrand(
            canonicalKey = "orf_sport",
            displayLabel = "ORF SPORT+",
            primaryColor = Color(0xFFB91C1C),
            secondaryColor = Color(0xFFF59E0B),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("orf sport", "orf sport+", "orf sport plus"),
        ),
        EuropeanStationBrand(
            canonicalKey = "servustv",
            displayLabel = "ServusTV",
            primaryColor = Color(0xFFD9261C),
            secondaryColor = Color(0xFFE2E8F0),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("servustv", "servus tv"),
        ),
        EuropeanStationBrand(
            canonicalKey = "atv",
            displayLabel = "ATV",
            primaryColor = Color(0xFFE11D2E),
            secondaryColor = Color(0xFFF97316),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("atv", "atv2"),
        ),
        EuropeanStationBrand(
            canonicalKey = "puls4",
            displayLabel = "PULS 4",
            primaryColor = Color(0xFF0EA5E9),
            secondaryColor = Color(0xFF2563EB),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("puls 4", "puls4", "puls 24"),
        ),
        EuropeanStationBrand(
            canonicalKey = "srf1",
            displayLabel = "SRF 1",
            primaryColor = Color(0xFFAF001E),
            secondaryColor = Color(0xFFEF4444),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("srf 1", "srf1"),
        ),
        EuropeanStationBrand(
            canonicalKey = "srf2",
            displayLabel = "SRF zwei",
            primaryColor = Color(0xFFAF001E),
            secondaryColor = Color(0xFFF43F5E),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("srf zwei", "srf 2", "srf2"),
        ),
        EuropeanStationBrand(
            canonicalKey = "srf_info",
            displayLabel = "SRF info",
            primaryColor = Color(0xFFAF001E),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.SWISS_AUSTRIA_PILL,
            aliases = listOf("srf info", "srfinfo"),
        ),

        // --- Pay-TV & Pan-Europäische Sat/Kabel-Sender ---
        EuropeanStationBrand(
            canonicalKey = "sky_sport",
            displayLabel = "sky",
            subLabel = "SPORT",
            primaryColor = Color(0xFF0284C7),
            secondaryColor = Color(0xFFE11D48),
            style = StationLogoStyle.SKY_PILL,
            aliases = listOf("sky sport", "sky bundesliga", "sky sport news", "sky sport top event"),
        ),
        EuropeanStationBrand(
            canonicalKey = "sky_cinema",
            displayLabel = "sky",
            subLabel = "CINEMA",
            primaryColor = Color(0xFF7C3AED),
            secondaryColor = Color(0xFFEC4899),
            style = StationLogoStyle.SKY_PILL,
            aliases = listOf("sky cinema", "sky atlantic", "sky one", "sky showcase", "sky krimi", "sky crime", "sky documentaries", "sky"),
        ),
        EuropeanStationBrand(
            canonicalKey = "dazn",
            displayLabel = "DAZN",
            primaryColor = Color(0xFFCEF222),
            secondaryColor = Color(0xFF94A3B8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("dazn", "dazn 1", "dazn 2"),
        ),
        EuropeanStationBrand(
            canonicalKey = "bbc",
            displayLabel = "BBC",
            primaryColor = Color(0xFFBB1919),
            secondaryColor = Color(0xFFE2E8F0),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("bbc", "bbc one", "bbc two", "bbc news", "bbc world", "bbc world news"),
        ),
        EuropeanStationBrand(
            canonicalKey = "cnn",
            displayLabel = "CNN",
            primaryColor = Color(0xFFCC0000),
            secondaryColor = Color(0xFFEF4444),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("cnn", "cnn international", "cnn int"),
        ),
        EuropeanStationBrand(
            canonicalKey = "euronews",
            displayLabel = "euronews",
            primaryColor = Color(0xFF0284C7),
            secondaryColor = Color(0xFFE2E8F0),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("euronews"),
        ),
        EuropeanStationBrand(
            canonicalKey = "cnbc",
            displayLabel = "CNBC",
            primaryColor = Color(0xFF2563EB),
            secondaryColor = Color(0xFFF59E0B),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("cnbc", "cnbc europe"),
        ),
        EuropeanStationBrand(
            canonicalKey = "bloomberg",
            displayLabel = "Bloomberg",
            primaryColor = Color(0xFF4F46E5),
            secondaryColor = Color(0xFF818CF8),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("bloomberg", "bloomberg tv"),
        ),
        EuropeanStationBrand(
            canonicalKey = "france24",
            displayLabel = "FRANCE 24",
            primaryColor = Color(0xFF0284C7),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("france 24", "france24"),
        ),
        EuropeanStationBrand(
            canonicalKey = "tf1",
            displayLabel = "TF1",
            primaryColor = Color(0xFF1D4ED8),
            secondaryColor = Color(0xFFDC2626),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("tf1"),
        ),
        EuropeanStationBrand(
            canonicalKey = "france2",
            displayLabel = "france·2",
            primaryColor = Color(0xFFDC2626),
            secondaryColor = Color(0xFFF87171),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("france 2", "france2"),
        ),
        EuropeanStationBrand(
            canonicalKey = "tv5monde",
            displayLabel = "TV5MONDE",
            primaryColor = Color(0xFF0284C7),
            secondaryColor = Color(0xFF60A5FA),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("tv5monde", "tv5 monde", "tv5"),
        ),
        EuropeanStationBrand(
            canonicalKey = "rai1",
            displayLabel = "Rai 1",
            primaryColor = Color(0xFF0055A4),
            secondaryColor = Color(0xFF38BDF8),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("rai 1", "rai1", "rai uno", "rai 2", "rai 3", "rai news"),
        ),
        EuropeanStationBrand(
            canonicalKey = "tve",
            displayLabel = "tve",
            primaryColor = Color(0xFF0066CC),
            secondaryColor = Color(0xFF60A5FA),
            style = StationLogoStyle.CLASSIC_BADGE,
            aliases = listOf("tve", "tve internacional", "la 1", "rtve"),
        ),
        EuropeanStationBrand(
            canonicalKey = "aljazeera",
            displayLabel = "AL JAZEERA",
            primaryColor = Color(0xFFD97706),
            secondaryColor = Color(0xFFFBBF24),
            style = StationLogoStyle.NEWS_TICKER,
            aliases = listOf("al jazeera", "aljazeera"),
        ),
    )

    private val regionalAndTechTokens = setOf(
        "hd", "uhd", "4k", "sd", "hevc", "tv",
        "austria", "oesterreich", "at", "schweiz", "ch", "de", "deutschland", "d",
        "nord", "sued", "west", "ost", "mitte",
        "bonn", "koeln", "duesseldorf", "dortmund", "essen", "muenster", "bielefeld",
        "aachen", "duisburg", "siegen", "wuppertal",
        "berlin", "brandenburg", "bw", "rp", "mv", "hh", "sh", "nds",
        "sachsen", "anhalt", "thueringen", "bayern", "hessen", "saarland",
        "alt", "neu", "plus1", "1",
    )

    /**
     * Erzeugt einen stabilen normalisierten Cache-Schlüssel für einen Sendernamen
     * (z. B. `"WDR HD Bonn"` -> `"wdr"`, `"Das Erste HD"` -> `"das_erste"`).
     */
    fun canonicalCacheKey(rawName: String): String {
        match(rawName)?.let { return it.canonicalKey }
        val normalized = normalizeName(rawName)
        return normalized.replace(' ', '_').take(40)
    }

    /**
     * Matcht einen realen DVB-C / DVB-S2 / Astra / Hotbird Sendernamen fehlertolerant
     * gegen die europäische Sender-Datenbank.
     */
    fun match(rawName: String): EuropeanStationBrand? {
        val norm = normalizeName(rawName)
        if (norm.isBlank()) return null

        // 1. Exakter Alias-Treffer
        brands.firstOrNull { brand ->
            brand.aliases.any { alias -> norm == alias }
        }?.let { return it }

        // 2. Nach Entfernen von HD/UHD/Regional-Tokens (z. B. "BR Fernsehen Nord HD" -> "br fernsehen")
        val stripped = stripTechAndRegional(norm)
        if (stripped.isNotBlank()) {
            brands.firstOrNull { brand ->
                brand.aliases.any { alias -> stripped == alias }
            }?.let { return it }
        }

        // 3. Präfix-/Wortgrenzen-Treffer (längster Alias gewinnt, damit "zdf neo" vor "zdf" und "sat 1 gold" vor "sat 1" matcht!)
        var bestBrand: EuropeanStationBrand? = null
        var bestLen = 0
        for (brand in brands) {
            for (alias in brand.aliases) {
                if (alias.length < 2) continue
                val candidate = if (norm.startsWith("$alias ") || norm == alias ||
                    stripped.startsWith("$alias ") || stripped == alias
                ) {
                    alias.length
                } else {
                    0
                }
                if (candidate > bestLen) {
                    bestLen = candidate
                    bestBrand = brand
                }
            }
        }
        return bestBrand
    }

    internal fun normalizeName(raw: String): String {
        return raw
            .replace("\u00AD", "") // Soft-Hyphens entfernen
            .lowercase(Locale.ROOT)
            .replace("ä", "ae")
            .replace("ö", "oe")
            .replace("ü", "ue")
            .replace("ß", "ss")
            .replace(Regex("[._/\\-()\\[\\]]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripTechAndRegional(normalized: String): String {
        val tokens = normalized.split(' ').filter { it.isNotBlank() }
        val kept = tokens.filterIndexed { idx, token ->
            // Zahl "1" nach z. B. "sat 1", "orf 1", "srf 1", "sport 1", "eurosport 1", "rai 1" behalten
            if (token == "1" && idx > 0) true else token !in regionalAndTechTokens
        }
        return kept.joinToString(" ").trim()
    }
}

/**
 * Rendert ein unverwechselbares europäisches Sender-Markenlogo im dunklen SL420-Architekturstil.
 */
@Composable
fun EuropeanStationLogoMark(
    brand: EuropeanStationBrand,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        brand.primaryColor.copy(alpha = 0.24f),
                        LoeweAnthracite,
                        LoeweObsidian,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (brand.style) {
            StationLogoStyle.ARD_ONE -> {
                // Authentisches ARD / Das Erste Marken-Emblem: tiefblaues Rund mit der charakteristischen
                // stilisierten weißen ARD-Eins (Vektor-Pfad) + schlichter Wortmarke „Das Erste“
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Canvas(modifier = Modifier.size(38.dp)) {
                        val w = size.width
                        val h = size.height
                        val r = minOf(w, h) / 2f
                        // Tiefblauer Das-Erste-Kreis mit feinem weißem Rand
                        drawCircle(
                            color = Color(0xFF001C4B),
                            radius = r,
                            center = Offset(w / 2f, h / 2f),
                        )
                        drawCircle(
                            color = Color.White,
                            radius = r - 1.5.dp.toPx(),
                            center = Offset(w / 2f, h / 2f),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                        // Charakteristische ARD-„1“ mit schrägem Kopf-Anstrich rechts oben
                        val path = Path().apply {
                            // Oberer schräger Anstrich links -> Spitze oben rechts
                            moveTo(w * 0.34f, h * 0.35f)
                            lineTo(w * 0.56f, h * 0.21f)
                            lineTo(w * 0.65f, h * 0.21f)
                            // Gerader Stamm nach unten (leicht angeschrägt wie das Original)
                            lineTo(w * 0.57f, h * 0.78f)
                            lineTo(w * 0.44f, h * 0.78f)
                            lineTo(w * 0.51f, h * 0.37f)
                            lineTo(w * 0.37f, h * 0.45f)
                            close()
                        }
                        drawPath(path = path, color = Color.White)
                    }
                    Text(
                        text = "Das Erste",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }

            StationLogoStyle.ZDF_SPHERE -> {
                // Authentisches ZDF-Markenzeichen: leuchtend oranger ZDF-Kreis (#FA7D19) mit weißer „2“,
                // direkt angesetzt an die geometrische weiße Wortmarke „DF“ (optional neo/info-Tag)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFA7D19)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "2",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 21.sp,
                            ),
                            color = Color.White,
                        )
                    }
                    Text(
                        text = "DF",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 21.sp,
                            letterSpacing = (-0.5).sp,
                        ),
                        color = Color.White,
                    )
                    if (brand.subLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Box(
                            modifier = Modifier
                                .background(brand.primaryColor, RoundedCornerShape(2.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = brand.subLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            StationLogoStyle.RTL_TRICOLOR -> {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(
                        "R" to Color(0xFFE11D2E),
                        "T" to Color(0xFFF59E0B),
                        "L" to Color(0xFF2563EB),
                    ).forEach { (letter, bg) ->
                        Box(
                            modifier = Modifier
                                .size(width = 28.dp, height = 26.dp)
                                .background(bg, RoundedCornerShape(2.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            StationLogoStyle.RTL_ZWEI -> {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(listOf(brand.primaryColor, brand.secondaryColor)),
                            RoundedCornerShape(3.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "RTLZWEI",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp,
                        ),
                        color = Color.White,
                    )
                }
            }

            StationLogoStyle.SAT1_BALL -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Canvas(modifier = Modifier.size(30.dp)) {
                        val colors = listOf(
                            Color(0xFFEF4444),
                            Color(0xFFF97316),
                            Color(0xFFFACC15),
                            Color(0xFF22C55E),
                            Color(0xFF3B82F6),
                            Color(0xFF8B5CF6),
                        )
                        val sweep = 360f / colors.size
                        colors.forEachIndexed { idx, col ->
                            drawArc(
                                color = col,
                                startAngle = idx * sweep - 90f,
                                sweepAngle = sweep - 4f,
                                useCenter = true,
                                topLeft = Offset.Zero,
                                size = Size(size.width, size.height),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = brand.displayLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = LoewePlatinum,
                        )
                        if (brand.subLabel.isNotBlank()) {
                            Text(
                                text = brand.subLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = brand.primaryColor,
                            )
                        }
                    }
                }
            }

            StationLogoStyle.PROSIEBEN_SQUARE -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(Color(0xFFE2001A), RoundedCornerShape(3.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "7",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                            color = Color.White,
                        )
                    }
                    Column {
                        Text(
                            text = brand.displayLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = LoewePlatinum,
                        )
                        if (brand.subLabel.isNotBlank()) {
                            Text(
                                text = brand.subLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = brand.primaryColor,
                            )
                        }
                    }
                }
            }

            StationLogoStyle.VOX_DOT -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(brand.primaryColor),
                    )
                    Text(
                        text = brand.displayLabel,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                        ),
                        color = LoewePlatinum,
                    )
                }
            }

            StationLogoStyle.KABEL_EINS_RING -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Canvas(modifier = Modifier.size(26.dp)) {
                        drawCircle(
                            color = brand.primaryColor,
                            style = Stroke(width = 4.dp.toPx()),
                        )
                    }
                    Column {
                        Text(
                            text = brand.displayLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = LoewePlatinum,
                        )
                        if (brand.subLabel.isNotBlank()) {
                            Text(
                                text = brand.subLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = brand.primaryColor,
                            )
                        }
                    }
                }
            }

            StationLogoStyle.EUROSPORT_RING -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "★",
                            style = MaterialTheme.typography.labelMedium,
                            color = brand.secondaryColor,
                        )
                        Text(
                            text = brand.displayLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = LoewePlatinum,
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(2.dp)
                            .background(brand.primaryColor),
                    )
                }
            }

            StationLogoStyle.THREE_SAT_SQUARE -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(brand.primaryColor, RoundedCornerShape(3.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "3",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                            color = Color.White,
                        )
                    }
                    Text(
                        text = "sat",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LoewePlatinum,
                    )
                }
            }

            StationLogoStyle.ARTE_WORDMARK -> {
                Text(
                    text = "arte",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                    ),
                    color = brand.primaryColor,
                )
            }

            StationLogoStyle.SWISS_AUSTRIA_PILL -> {
                Box(
                    modifier = Modifier
                        .background(brand.primaryColor, RoundedCornerShape(3.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = brand.displayLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = Color.White,
                    )
                }
            }

            StationLogoStyle.SKY_PILL -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(listOf(brand.primaryColor, brand.secondaryColor)),
                                RoundedCornerShape(3.dp),
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = brand.displayLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                        )
                    }
                    if (brand.subLabel.isNotBlank()) {
                        Text(
                            text = brand.subLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = LoewePlatinum,
                        )
                    }
                }
            }

            StationLogoStyle.NEWS_TICKER -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .background(brand.primaryColor, RoundedCornerShape(2.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = brand.displayLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            StationLogoStyle.CLASSIC_BADGE -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .height(2.5.dp)
                            .background(brand.primaryColor),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = brand.displayLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.0.sp,
                        ),
                        color = LoewePlatinum,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (brand.subLabel.isNotBlank()) {
                        Text(
                            text = brand.subLabel,
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                            color = brand.secondaryColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
