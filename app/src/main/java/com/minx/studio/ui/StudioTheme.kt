package com.minx.studio.ui

import androidx.compose.ui.graphics.Color

data class ThemePreset(
    val id: String,
    val name: String,
    val bgTop: Color,
    val bgBottom: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val accentHex: String,
    val liquidHex: String
)

object StudioThemes {
    val presets = listOf(
        ThemePreset(
            id = "nebula_violet",
            name = "Nebula Violet",
            bgTop = Color(0xFF0F0820),
            bgBottom = Color(0xFF07040F),
            cardBg = Color(0xFF1A1030).copy(alpha = 0.72f),
            cardBorder = Color(0xFFC084FC).copy(alpha = 0.28f),
            accentHex = "#EC4899",
            liquidHex = "#C084FC"
        ),
        ThemePreset(
            id = "cyber_ocean",
            name = "Cyber Ocean",
            bgTop = Color(0xFF061626),
            bgBottom = Color(0xFF030A12),
            cardBg = Color(0xFF0B2239).copy(alpha = 0.72f),
            cardBorder = Color(0xFF38BDF8).copy(alpha = 0.28f),
            accentHex = "#06B6D4",
            liquidHex = "#38BDF8"
        ),
        ThemePreset(
            id = "emerald_matrix",
            name = "Emerald Matrix",
            bgTop = Color(0xFF061C15),
            bgBottom = Color(0xFF030D0A),
            cardBg = Color(0xFF0A2B20).copy(alpha = 0.72f),
            cardBorder = Color(0xFF34D399).copy(alpha = 0.28f),
            accentHex = "#10B981",
            liquidHex = "#34D399"
        ),
        ThemePreset(
            id = "sunset_crimson",
            name = "Sunset Crimson",
            bgTop = Color(0xFF210A14),
            bgBottom = Color(0xFF0F0409),
            cardBg = Color(0xFF2E0F1D).copy(alpha = 0.72f),
            cardBorder = Color(0xFFFB7185).copy(alpha = 0.28f),
            accentHex = "#F43F5E",
            liquidHex = "#FB7185"
        ),
        ThemePreset(
            id = "obsidian_gold",
            name = "Obsidian Gold",
            bgTop = Color(0xFF14120A),
            bgBottom = Color(0xFF080704),
            cardBg = Color(0xFF201C10).copy(alpha = 0.76f),
            cardBorder = Color(0xFFFBBF24).copy(alpha = 0.30f),
            accentHex = "#F59E0B",
            liquidHex = "#FBBF24"
        )
    )

    fun byId(id: String): ThemePreset =
        presets.firstOrNull { it.id == id } ?: presets.first()

    fun parseHexColor(hex: String, fallback: Color = Color(0xFFEC4899)): Color {
        return try {
            val clean = hex.trim().removePrefix("#")
            val parsed = clean.toLong(16)
            when (clean.length) {
                6 -> Color(0xFF000000L or parsed)
                8 -> Color(parsed)
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }
}
