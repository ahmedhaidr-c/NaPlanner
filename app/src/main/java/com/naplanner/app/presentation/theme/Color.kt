package com.naplanner.app.presentation.theme

import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// NaPlanner — Modern Premium, Primary Blue.
//
// Light scheme
//   Primary #2563EB | Background #F7F9FC | Surface #FFFFFF | SurfaceVariant #EFF3F9
//   TextPrimary #172033 | TextSecondary #64748B | Border #E2E8F0
//   Success #16A36A | Warning #D99013 | Error #DC4C64
// Dark scheme
//   Primary #60A5FA | Background #0B1220 | Surface #111C2E | SurfaceVariant #1B2940
//   TextPrimary #F1F5F9 | TextSecondary #A7B4C7 | Border #29374C
//   Success #34D399 | Warning #FBBF24 | Error #FB7185
// ---------------------------------------------------------------------------

// ---- Brand core (stable identity: blue + white) ----
val BluePrimary = Color(0xFF2563EB)
val BluePrimaryDark = Color(0xFF60A5FA)

// ---- Semantic palette — light scheme ----
val SuccessLight = Color(0xFF16A36A)          // completed tasks
val OnSuccessLight = Color(0xFFFFFFFF)
val SuccessContainerLight = Color(0xFFE5F5EE)
val OnSuccessContainerLight = Color(0xFF0D5C3F)

val WarningLight = Color(0xFFD99013)           // postponed / at-risk
val OnWarningLight = Color(0xFFFFFFFF)
val WarningContainerLight = Color(0xFFFCF3E1)
val OnWarningContainerLight = Color(0xFF7A5207)

val ErrorLight = Color(0xFFDC4C64)             // overdue / destructive
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFBE9ED)
val OnErrorContainerLight = Color(0xFF7A2738)

val InfoLight = Color(0xFF0284C7)
val OnInfoLight = Color(0xFFFFFFFF)
val InfoContainerLight = Color(0xFFE3F3FB)
val OnInfoContainerLight = Color(0xFF0A4C6E)

// ---- Semantic palette — dark scheme ----
val SuccessDark = Color(0xFF34D399)
val OnSuccessDark = Color(0xFF06251A)
val SuccessContainerDark = Color(0xFF12402C)
val OnSuccessContainerDark = Color(0xFFA7F3D0)

val WarningDark = Color(0xFFFBBF24)
val OnWarningDark = Color(0xFF3B2A05)
val WarningContainerDark = Color(0xFF4A3608)
val OnWarningContainerDark = Color(0xFFFDE9B8)

val ErrorDark = Color(0xFFFB7185)
val OnErrorDark = Color(0xFF3B0A17)
val ErrorContainerDark = Color(0xFF4C1220)
val OnErrorContainerDark = Color(0xFFFECDD3)

val InfoDark = Color(0xFF38BDF8)
val OnInfoDark = Color(0xFF073049)
val InfoContainerDark = Color(0xFF0F2E42)
val OnInfoContainerDark = Color(0xFFBAE6FD)
