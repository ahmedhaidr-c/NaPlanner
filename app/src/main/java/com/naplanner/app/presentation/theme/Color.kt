package com.naplanner.app.presentation.theme

import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Brand core (kept stable — the app's identity is blue + white).
// ---------------------------------------------------------------------------
val BluePrimary = Color(0xFF2563EB)
val BlueLight = Color(0xFF60A5FA)
val SuccessGreen = Color(0xFF16A34A)
val PostponedAmber = Color(0xFFF59E0B)
val DangerRed = Color(0xFFDC2626)

// ---------------------------------------------------------------------------
// Semantic palette — light scheme.
// Every value below has a dark counterpart in ExtendedColorsDark so screens
// never hardcode a raw success/warning tint again (dark-mode contrast bug).
// ---------------------------------------------------------------------------
val SuccessLight = Color(0xFF16A34A)
val OnSuccessLight = Color(0xFFFFFFFF)
val SuccessContainerLight = Color(0xFFDCFCE7)
val OnSuccessContainerLight = Color(0xFF14532D)

val WarningLight = Color(0xFFD97706)
val OnWarningLight = Color(0xFFFFFFFF)
val WarningContainerLight = Color(0xFFFEF3C7)
val OnWarningContainerLight = Color(0xFF713F12)

val InfoLight = Color(0xFF0284C7)
val OnInfoLight = Color(0xFFFFFFFF)

// ---------------------------------------------------------------------------
// Semantic palette — dark scheme.
// ---------------------------------------------------------------------------
val SuccessDark = Color(0xFF4ADE80)
val OnSuccessDark = Color(0xFF052E16)
val SuccessContainerDark = Color(0xFF14532D)
val OnSuccessContainerDark = Color(0xFFDCFCE7)

val WarningDark = Color(0xFFFBBF24)
val OnWarningDark = Color(0xFF422006)
val WarningContainerDark = Color(0xFF78350F)
val OnWarningContainerDark = Color(0xFFFEF3C7)

val InfoDark = Color(0xFF38BDF8)
val OnInfoDark = Color(0xFF082F49)
