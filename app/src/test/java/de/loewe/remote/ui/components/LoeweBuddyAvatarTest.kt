package de.loewe.remote.ui.components

import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.ui.screens.SeasonPlayBehavior
import de.loewe.remote.ui.screens.interactiveVariantsForSeason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoeweBuddyAvatarTest {

    @Test
    fun classifyLoeweBuddyMood_mapsErrorWorkingAndSuccessCorrectly() {
        // Fehler -> trauriger Buddy
        assertEquals(
            LoeweBuddyMood.ERROR,
            classifyLoeweBuddyMood("Beliebige Meldung", isError = true),
        )
        assertEquals(
            LoeweBuddyMood.ERROR,
            classifyLoeweBuddyMood("TV (Reference 85) unterstützt kein SOAP-Löschen per Timer-ID."),
        )
        assertEquals(
            LoeweBuddyMood.ERROR,
            classifyLoeweBuddyMood("Follow Me: Für „Film“ konnte keine UPnP-Stream-URL ermittelt werden."),
        )

        // Warnung / Hinweis -> aufmerksamer Hinweis-Buddy (Zeigefinger + !-Plakette)
        assertEquals(
            LoeweBuddyMood.WARNING,
            classifyLoeweBuddyMood("PIP ist während einer laufenden DLNA-Wiedergabe vom TV gesperrt (Firmware-Einschränkung). Bitte zuerst DLNA beenden."),
        )
        assertEquals(
            LoeweBuddyMood.WARNING,
            classifyLoeweBuddyMood("Am TV ist aktuell keine Mobile-Recording-E-Mail hinterlegt."),
        )
        assertEquals(
            LoeweBuddyMood.WARNING,
            classifyLoeweBuddyMood("⚠ Keine Treffer im gewählten Ordner gefunden."),
        )

        // In Arbeit -> schraubender Buddy
        assertEquals(
            LoeweBuddyMood.WORKING,
            classifyLoeweBuddyMood("Loewe Reference 85 ist im Standby – wecke TV per Wake-on-LAN…"),
        )
        assertEquals(
            LoeweBuddyMood.WORKING,
            classifyLoeweBuddyMood("Teste SOAP Port 905 auf MB180 (192.168.178.95)…"),
        )
        assertEquals(
            LoeweBuddyMood.WORKING,
            classifyLoeweBuddyMood("Beende laufende Aufnahme am TV (Stopp → OK)…"),
        )

        // OK / Erfolg -> beide Daumen hoch
        assertEquals(
            LoeweBuddyMood.SUCCESS,
            classifyLoeweBuddyMood("Handy-DLNA-Server „LoeweBuddy-S26 Ultra von Michael“ im WLAN angekündigt (http://192.168.178.186:46699)."),
        )
        assertEquals(
            LoeweBuddyMood.SUCCESS,
            classifyLoeweBuddyMood("✓ 2 Timer am TV gelöscht und Menü mit Back geschlossen."),
        )
        assertEquals(
            LoeweBuddyMood.SUCCESS,
            classifyLoeweBuddyMood("E-Mail-Timer für Loewe Reference 85 gespeichert."),
        )
    }

    @Test
    fun interactiveSeasonEngine_provides10UniqueInteractiveVariantsForEverySeasonTheme() {
        assertEquals(12, AssistSeasonAnimation.entries.size)
        assertEquals(10, SeasonPlayBehavior.entries.size)
        var totalVariants = 0
        AssistSeasonAnimation.entries.forEach { season ->
            val variants = interactiveVariantsForSeason(season)
            assertEquals("Expected 10 interactive animations for $season", 10, variants.size)
            assertEquals(SeasonPlayBehavior.entries, variants.map { it.behavior })
            assertEquals(10, variants.map { it.title.trim() }.filter { it.isNotBlank() }.toSet().size)
            totalVariants += variants.size
        }
        assertTrue(totalVariants == 120)
    }

    @Test
    fun drPlusStorageInfo_computesUsedFreePercentAndGbCleanly() {
        val info = de.loewe.remote.data.network.DrPlusStorageInfo(
            usedBytes = 250_000_000_000L,
            totalBytes = 1_000_000_000_000L,
            recordingCount = 24,
            totalDurationSeconds = 54_000L,
        )
        assertEquals(25, info.usedPercent)
        assertEquals(750_000_000_000L, info.freeBytes)
        assertEquals(250.0, info.usedGb, 0.01)
        assertEquals(750.0, info.freeGb, 0.01)
        assertEquals(1000.0, info.totalGb, 0.01)
    }
}
