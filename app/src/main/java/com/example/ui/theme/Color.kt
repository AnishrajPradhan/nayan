package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object NayanColors {
    val Primary = Color(0xFF1F1A17)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryContainer = Color(0xFFFFF4EC)
    val OnPrimaryContainer = Color(0xFF1F1A17)

    val AccentOrange = Color(0xFFF28C28)
    val OnAccentOrange = Color(0xFF1F1A17)

    val HeroPeach = Color(0xFFFFD9C2)
    val HeroPink = Color(0xFFFFC9DA)
    val OnHero = Color(0xFF1F1A17)

    val ReadingHighlight = Color(0xFFFFD27A)
    val OnReadingHighlight = Color(0xFF1F1A17)

    val Secondary = Color(0xFF5B514B)
    val OnSecondary = Color(0xFFFFFFFF)

    val Surface = Color(0xFFFFF4EC)
    val SurfacePeach = Color(0xFFFFF4EC)
    val SurfacePink = Color(0xFFFFE6EE)
    val OnSurface = Color(0xFF1F1A17)

    val SurfaceContainerLow = Color(0xFFFFFBF8)
    val SurfaceContainer = Color(0xFFFFFFFF)
    val SurfaceContainerHigh = Color(0xFFFFF0E6)
    val SurfaceContainerHighest = Color(0xFFF1E4DC)

    val OnSurfaceVariant = Color(0xFF5B514B)
    val OnSurfaceMuted = Color(0xFF7A6F68)

    val Outline = Color(0xFF1F1A17)
    val OutlineVariant = Color(0xFFF1E4DC)

    val OfflineContainer = Color(0xFFDDF3E4)
    val OnOfflineContainer = Color(0xFF1E6B3A)

    val Sos = Color(0xFFC62828)
    val OnSos = Color(0xFFFFFFFF)
    val SosScrim = Color(0xFFFFE1E1)
    val OnSosScrim = Color(0xFF1F1A17)

    val Warning = Color(0xFF8A5A00)
    val OnWarning = Color(0xFFFFFFFF)
    val WarningContainer = Color(0xFFFFF1CC)
    val OnWarningContainer = Color(0xFF8A5A00)

    val ScreenBackgroundBrush = Brush.verticalGradient(
        colors = listOf(SurfacePeach, SurfacePink)
    )

    val HeroCardBrush = Brush.linearGradient(
        colors = listOf(HeroPeach, HeroPink)
    )
}
