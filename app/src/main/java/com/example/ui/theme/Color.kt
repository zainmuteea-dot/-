package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Strict Brand Palette: Royal Navy, Primary Blue, Vibrant Orange, Ice Blue Background, Pure White Cards
// ZERO green and ZERO beige anywhere in the app.
val BrandNavy = Color(0xFF0B2A5B)
val BrandBlue = Color(0xFF1565D8)
val BrandOrange = Color(0xFFFF7A00)
val BrandBackground = Color(0xFFEEF5FF)
val BrandSurface = Color(0xFFFFFFFF)

val BrandBlueTint = Color(0xFFE0ECFF)
val BrandOrangeTint = Color(0xFFFFEFE0)
val BrandOutline = Color(0xFFD0E1FA)
val BrandMutedText = Color(0xFF5A6F90)
val SoftBorder = BrandOutline
val TextMuted = BrandMutedText

// Semantic tokens (mapped strictly to the Navy / Blue / Orange / Ice-Blue / White system)
val EmeraldDeep = BrandNavy
val EmeraldPrimary = BrandBlue
val EmeraldVibrant = BrandBlue
val EmeraldOnPrimary = Color(0xFFFFFFFF)
val EmeraldPrimaryContainer = BrandBlueTint
val EmeraldOnPrimaryContainer = BrandNavy

val JadeSecondary = BrandNavy
val JadeOnSecondary = Color(0xFFFFFFFF)
val JadeSecondaryContainer = BrandBlueTint
val JadeOnSecondaryContainer = BrandNavy

val LeafTertiary = BrandOrange
val LeafOnTertiary = Color(0xFFFFFFFF)
val LeafTertiaryContainer = BrandOrangeTint
val LeafOnTertiaryContainer = BrandNavy

// Accent & Alert tokens strictly in Orange / Blue / Error Crimson
val WarningAmber = BrandOrange
val WarningAmberContainer = BrandOrangeTint
val WarningAmberOnContainer = BrandNavy

val MintBackground = BrandBackground
val PureSurface = BrandSurface
val MintSurfaceVariant = BrandBlueTint
val InkOnSurface = BrandNavy
val MutedOnSurface = BrandMutedText
val HairlineOutline = BrandOutline

val AlertError = BrandOrange
val AlertOnError = Color(0xFFFFFFFF)
val AlertErrorContainer = BrandOrangeTint
val AlertOnErrorContainer = BrandNavy

// Dark Mode Navy/Blue/Orange Palette (no green/beige)
val EmeraldDarkPrimary = BrandBlue
val EmeraldDarkOnPrimary = Color(0xFFFFFFFF)
val EmeraldDarkPrimaryContainer = BrandNavy
val EmeraldDarkOnPrimaryContainer = BrandBlueTint
val DarkBackground = Color(0xFF081A38)
val DarkSurface = BrandNavy
val DarkSurfaceVariant = Color(0xFF123770)
val DarkOnSurface = Color(0xFFEEF5FF)
val DarkOutline = Color(0xFF234D8F)

// Semantic status tokens explicitly requested for Purchase Invoice review
val InvoiceReviewYellowBg = Color(0xFFFFF8E1)
val InvoiceReviewYellowBorder = Color(0xFFF59E0B)
val InvoiceReviewYellowInk = Color(0xFF92400E)

val InvoiceMatchGreenBg = Color(0xFFE8F5E9)
val InvoiceMatchGreenBorder = Color(0xFF2E7D32)
val InvoiceMatchGreenInk = Color(0xFF1B5E20)

val InvoiceMismatchRedBg = Color(0xFFFFEBEE)
val InvoiceMismatchRedBorder = Color(0xFFD32F2F)
val InvoiceMismatchRedInk = Color(0xFFB71C1C)

