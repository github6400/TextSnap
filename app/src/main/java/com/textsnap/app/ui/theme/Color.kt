package com.textsnap.app.ui.theme

import androidx.compose.ui.graphics.Color

// Primary Brand Palette: Deep Indigo (#3949AB) & Sky Blue (#42A5F5)
val IndigoPrimary = Color(0xFF3949AB)
val IndigoOnPrimary = Color(0xFFFFFFFF)
val IndigoPrimaryContainer = Color(0xFFE8EAF6)
val IndigoOnPrimaryContainer = Color(0xFF1A237E)

val SkyBlueSecondary = Color(0xFF42A5F5)
val SkyBlueOnSecondary = Color(0xFFFFFFFF)
val SkyBlueSecondaryContainer = Color(0xFFE3F2FD)
val SkyBlueOnSecondaryContainer = Color(0xFF0D47A1)

val AmberTertiary = Color(0xFFFFA000)
val AmberOnTertiary = Color(0xFFFFFFFF)
val AmberTertiaryContainer = Color(0xFFFFF8E1)
val AmberOnTertiaryContainer = Color(0xFF4E2A00)

// Light Surfaces (Background: #FFFFFF)
val LightBackground = Color(0xFFFFFFFF)
val LightOnBackground = Color(0xFF121212)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF121212)
val LightSurfaceVariant = Color(0xFFF4F6FA)
val LightOnSurfaceVariant = Color(0xFF525866)
val LightOutline = Color(0xFFDDE2EC)

// Dark Surfaces (Dark Background: #121212 Charcoal)
val DarkIndigoPrimary = Color(0xFF7986CB)
val DarkIndigoOnPrimary = Color(0xFF0D1440)
val DarkIndigoPrimaryContainer = Color(0xFF283593)
val DarkIndigoOnPrimaryContainer = Color(0xFFE8EAF6)

val DarkSkyBlueSecondary = Color(0xFF64B5F6)
val DarkSkyBlueOnSecondary = Color(0xFF062C4E)

val DarkBackground = Color(0xFF121212)
val DarkOnBackground = Color(0xFFF3F4F6)
val DarkSurface = Color(0xFF1A1C20)
val DarkOnSurface = Color(0xFFF3F4F6)
val DarkSurfaceVariant = Color(0xFF24272E)
val DarkOnSurfaceVariant = Color(0xFFA0A8B8)
val DarkOutline = Color(0xFF343842)

// Note Card Accent Colors (Light / Dark adaptive)
val NoteTagColorsLight = listOf(
    Color(0xFFFFFFFF), // 0 - Pure White
    Color(0xFFE8EAF6), // 1 - Soft Indigo
    Color(0xFFE3F2FD), // 2 - Soft Sky Blue
    Color(0xFFFFF8E1), // 3 - Warm Cream
    Color(0xFFE8F5E9), // 4 - Mint Sage
    Color(0xFFFCE4EC)  // 5 - Soft Rose
)

val NoteTagColorsDark = listOf(
    Color(0xFF1A1C20), // 0 - Charcoal Surface
    Color(0xFF1F2442), // 1 - Deep Indigo
    Color(0xFF16293B), // 2 - Deep Sky
    Color(0xFF2E2614), // 3 - Deep Amber
    Color(0xFF162B1E), // 4 - Deep Sage
    Color(0xFF321922)  // 5 - Deep Rose
)
