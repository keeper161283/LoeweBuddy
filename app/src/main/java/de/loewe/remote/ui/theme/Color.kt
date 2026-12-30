package de.loewe.remote.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// Loewe SL420 / Loewe os 5.x Menüband-Farbpalette:
// Tiefes Anthrazit/Obsidian, geradlinige weiße Bänder, konfigurierbare App-Akzentfarbe, rotes Aufnahme-Band.
val LoeweObsidian = Color(0xFF090B0E)
val LoeweAnthracite = Color(0xFF12161C)
val LoeweGraphite = Color(0xFF1A2028)
val LoeweElevated = Color(0xFF222A34)
val LoeweHairline = Color(0xFF2E3845)

val LoeweRibbonWhite = Color(0xFFEAF0F6)
val LoeweFocusWhite = Color(0xFFF4F7FA)

val LoewePlatinum = Color(0xFFF3F6FA)
val LoeweSilver = Color(0xFFA3AEBC)
val LoeweMuted = Color(0xFF6B7785)

/**
 * Reaktiver App-weiter Akzentfarben-Zustand (Compose Snapshot State):
 * Jede UI-Komponente, die [LoeweIceBlue] oder [LoeweIceBlueContainer] liest,
 * übernimmt Änderungen der globalen App-Akzentfarbe im Setup sofort live.
 */
object LoeweAccentThemeState {
    val DefaultAccent = Color(0xFF5BC5FF)
    val DefaultContainer = Color(0xFF102A3D)

    var accentColor: Color by mutableStateOf(DefaultAccent)
    var containerColor: Color by mutableStateOf(DefaultContainer)

    fun apply(accent: Color, container: Color) {
        if (accentColor != accent) accentColor = accent
        if (containerColor != container) containerColor = container
    }
}

// App-weite primäre Akzentfarbe (Standard: Loewe Eisblau #5BC5FF, im Setup für die gesamte App änderbar)
val LoeweIceBlue: Color
    get() = LoeweAccentThemeState.accentColor

val LoeweIceBlueContainer: Color
    get() = LoeweAccentThemeState.containerColor

// Markantes Loewe-Rot für Aufnahme-Bänder (DR+ / REC / Timer) & Fehler
val LoeweRed = Color(0xFFE01F2A)
val LoeweRedContainer = Color(0xFF351115)

val LoeweEmerald = Color(0xFF34B375)
val LoeweEmeraldContainer = Color(0xFF122C20)
val LoeweAmber = Color(0xFFE6AB3E)
val LoeweAmberContainer = Color(0xFF322510)

// Klassische Fernbedienungs-Farbtasten (gedämpft im SL420-Look)
val LoeweKeyRed = Color(0xFFC82829)
val LoeweKeyGreen = Color(0xFF2E8B57)
val LoeweKeyYellow = Color(0xFFC99A2E)
val LoeweKeyBlue = Color(0xFF2D6FA3)
