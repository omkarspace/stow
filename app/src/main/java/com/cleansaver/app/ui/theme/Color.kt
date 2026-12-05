package com.cleansaver.app.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// STOW TACTILE HARDWARE PALETTE (Teenage Engineering × Braun × Nothing OS)
// =========================================================================

// Core Hardware Surfaces
val StowCeramic = Color(0xFFF2F0E9)           // Warm matte ceramic light canvas
val StowCeramicRecessed = Color(0xFFE6E3D9)   // Recessed ceramic input / subtle track
val StowCharcoal = Color(0xFF111214)          // Anodized charcoal hardware blocks
val StowGraphite = Color(0xFF1A1C20)          // Elevated machined graphite surface
val StowGunmetal = Color(0xFF2B2E35)          // Precision hairline borders & inactive segments

// Primary Signature Accent — Signal Vermilion
val StowVermilion = Color(0xFFFF4D1C)         // High-energy industrial orange-red CTA
val StowVermilionSoft = Color(0xFFFF7A52)     // Warm secondary vermilion tint
val StowOnVermilion = Color(0xFFFFFFFF)       // Crisp white ink on vermilion keycaps

// Compatibility aliases (keeps every existing screen unified in Tactile Hardware)
val StowBoneCanvas = StowCeramic
val StowPineDark = StowCharcoal
val StowPineElevated = StowGraphite
val StowPineMuted = StowGunmetal
val StowLavender = StowVermilion
val StowLavenderSoft = StowVermilionSoft

// Ink Hierarchy
val StowInkOnDark = Color(0xFFF4F3EE)         // Warm ceramic ink on charcoal hardware blocks
val StowInkMutedOnDark = Color(0xFF8E919A)    // Brushed titanium secondary text
val StowInkOnLight = Color(0xFF111214)        // Deep obsidian ink on ceramic canvas
val StowInkMutedOnLight = Color(0xFF66655E)   // Muted stone secondary text

// True Dark Mode (Anodized Charcoal)
val StowNightCanvas = Color(0xFF0C0D0F)
val StowNightBlock = Color(0xFF16181C)
val StowNightBorder = Color(0xFF282B32)

// Adaptive Platform Aura Accents (subtle top-edge glow when a link is detected)
val AuraYouTube = Color(0xFFFF2E4C)
val AuraInstagram = Color(0xFFE1306C)
val AuraTikTok = Color(0xFF00D2C3)
val AuraReddit = Color(0xFFFF5722)
val AuraSoundCloud = Color(0xFFFF7700)
val AuraTwitterX = Color(0xFF38BDF8)

// Semantic Status Colors
val SuccessGreenLight = Color(0xFF15803D)
val SuccessGreenDark = Color(0xFF34D399)
val ErrorRedLight = Color(0xFFDC2626)
val ErrorRedDark = Color(0xFFF87171)
val ErrorContainerLight = Color(0xFFFEE2E2)
val ErrorContainerDark = Color(0xFF331418)

fun platformAuraColor(platformLabel: String?): Color = when {
    platformLabel == null -> StowVermilion
    platformLabel.contains("YT", ignoreCase = true) || platformLabel.contains("YOUTUBE", ignoreCase = true) -> AuraYouTube
    platformLabel.contains("INSTAGRAM", ignoreCase = true) -> AuraInstagram
    platformLabel.contains("TIKTOK", ignoreCase = true) -> AuraTikTok
    platformLabel.contains("REDDIT", ignoreCase = true) -> AuraReddit
    platformLabel.contains("SOUNDCLOUD", ignoreCase = true) -> AuraSoundCloud
    platformLabel.contains("TWITTER", ignoreCase = true) || platformLabel.equals("X", ignoreCase = true) -> AuraTwitterX
    else -> StowVermilion
}
