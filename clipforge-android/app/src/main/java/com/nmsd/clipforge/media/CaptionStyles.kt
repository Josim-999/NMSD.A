package com.nmsd.clipforge.media

import android.graphics.Color

enum class HighlightMode { COLOR, BOX, KARAOKE, PILL }

data class CaptionStyle(
    val id: String,
    val name: String,
    val textColor: Int,
    val highlightColor: Int,
    val emphasisColor: Int,
    val strokeColor: Int,
    val strokeFrac: Float,      // stroke width relative to text size
    val uppercase: Boolean,
    val maxWords: Int,
    val font: String,           // android font family
    val mode: HighlightMode,
    val wordPop: Boolean,
    val shadowColor: Int = 0,
    val shadowRadiusFrac: Float = 0f,
    val glow: Boolean = false,
    val sizeFrac: Float = 0.082f, // text size relative to frame width
    val boxColor: Int = 0,
    val accent: Int,              // used for hook card / progress bar / CTA
)

/** Original caption presets, tuned for Shorts / Reels / TikTok readability. */
object CaptionStyles {
    val all = listOf(
        CaptionStyle(
            "bold_pop", "Bold Pop", Color.WHITE, Color.parseColor("#FFE600"), Color.parseColor("#FFE600"),
            Color.BLACK, 0.16f, true, 3, "sans-serif-black", HighlightMode.COLOR, true,
            shadowColor = Color.argb(160, 0, 0, 0), shadowRadiusFrac = 0.08f, accent = Color.parseColor("#FFE600"),
        ),
        CaptionStyle(
            "hype_box", "Hype Box", Color.WHITE, Color.WHITE, Color.parseColor("#22D3EE"),
            Color.BLACK, 0.12f, true, 3, "sans-serif-black", HighlightMode.BOX, true,
            boxColor = Color.parseColor("#7C3AED"), accent = Color.parseColor("#7C3AED"),
        ),
        CaptionStyle(
            "money_green", "Money Green", Color.WHITE, Color.parseColor("#22C55E"), Color.parseColor("#22C55E"),
            Color.BLACK, 0.18f, true, 3, "sans-serif-black", HighlightMode.COLOR, true,
            shadowColor = Color.argb(200, 0, 0, 0), shadowRadiusFrac = 0.06f, sizeFrac = 0.088f, accent = Color.parseColor("#22C55E"),
        ),
        CaptionStyle(
            "karaoke", "Karaoke Sweep", Color.argb(235, 255, 255, 255), Color.parseColor("#FF4FD8"), Color.parseColor("#FFE600"),
            Color.BLACK, 0.14f, false, 5, "sans-serif-black", HighlightMode.KARAOKE, false,
            accent = Color.parseColor("#FF4FD8"),
        ),
        CaptionStyle(
            "neon", "Neon Glow", Color.parseColor("#E0FFFF"), Color.parseColor("#FF2BD6"), Color.parseColor("#00F0FF"),
            Color.parseColor("#1A0033"), 0.08f, true, 3, "sans-serif-condensed", HighlightMode.COLOR, true,
            shadowColor = Color.parseColor("#00E5FF"), shadowRadiusFrac = 0.35f, glow = true, accent = Color.parseColor("#00E5FF"),
        ),
        CaptionStyle(
            "fire", "Fire", Color.WHITE, Color.parseColor("#FF7A00"), Color.parseColor("#FFD000"),
            Color.parseColor("#2B0A00"), 0.16f, true, 3, "sans-serif-black", HighlightMode.COLOR, true,
            shadowColor = Color.parseColor("#FF3D00"), shadowRadiusFrac = 0.2f, glow = true, accent = Color.parseColor("#FF5A00"),
        ),
        CaptionStyle(
            "clean", "Clean Minimal", Color.WHITE, Color.WHITE, Color.WHITE,
            0, 0f, false, 6, "sans-serif-medium", HighlightMode.PILL, false,
            boxColor = Color.argb(170, 0, 0, 0), sizeFrac = 0.062f, accent = Color.WHITE,
        ),
        CaptionStyle(
            "classic", "Classic Subtitle", Color.WHITE, Color.parseColor("#FDE047"), Color.WHITE,
            Color.BLACK, 0.10f, false, 7, "sans-serif", HighlightMode.COLOR, false,
            shadowColor = Color.argb(220, 0, 0, 0), shadowRadiusFrac = 0.1f, sizeFrac = 0.058f, accent = Color.parseColor("#EF4444"),
        ),
    )

    fun byId(id: String?): CaptionStyle = all.firstOrNull { it.id == id } ?: all.first()
}
