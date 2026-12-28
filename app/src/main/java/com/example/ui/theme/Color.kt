package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Base default constants (Cyber Neon Amber & Electric Cyan)
internal val DefaultVoidBlack = Color(0xFF070A10)
internal val DefaultConsoleSlate = Color(0xFF0E1420)
internal val DefaultRackSurface = Color(0xFF141C2B)
internal val DefaultRackSurfaceElevated = Color(0xFF1C2639)
internal val DefaultRackBorder = Color(0xFF28354D)
internal val DefaultRackBorderSubtle = Color(0xFF1E293D)

internal val DefaultElectricCyan = Color(0xFF00E5FF)
internal val DefaultElectricCyanDim = Color(0xFF005C6B)
internal val DefaultCyberAmber = Color(0xFFFFAB00)
internal val DefaultCyberAmberDim = Color(0xFF664400)

internal val DefaultNeonMint = Color(0xFF00E676)
internal val DefaultNeonCoral = Color(0xFFFF3366)

internal val DefaultTextPrimary = Color(0xFFEBF4FF)
internal val DefaultTextSecondary = Color(0xFF94A6C2)
internal val DefaultTextMuted = Color(0xFF5D708D)

internal val DefaultStepInactiveEven = Color(0xFF182133)
internal val DefaultStepInactiveOdd = Color(0xFF121A29)

// Reactive Snapshot-state-backed theme tokens: automatically recompose & redraw
// every screen, panel, dialog, and Canvas whenever the user changes the studio theme.
val VoidBlack: Color get() = ActiveStudioPalette.value.background
val ConsoleSlate: Color get() = ActiveStudioPalette.value.console
val RackSurface: Color get() = ActiveStudioPalette.value.surface
val RackSurfaceElevated: Color get() = ActiveStudioPalette.value.surfaceElevated
val RackBorder: Color get() = ActiveStudioPalette.value.border
val RackBorderSubtle: Color get() = ActiveStudioPalette.value.borderSubtle

val ElectricCyan: Color get() = ActiveStudioPalette.value.primary
val ElectricCyanDim: Color get() = ActiveStudioPalette.value.primaryDim
val CyberAmber: Color get() = ActiveStudioPalette.value.secondary
val CyberAmberDim: Color get() = ActiveStudioPalette.value.secondaryDim

val NeonMint: Color get() = ActiveStudioPalette.value.positive
val NeonCoral: Color get() = ActiveStudioPalette.value.danger
val NeonYellow: Color get() = if (ActiveStudioPalette.value.isLight) Color(0xFF9C6F00) else Color(0xFFFFD600)
val NeonLavender: Color get() = if (ActiveStudioPalette.value.isLight) Color(0xFF5B35B5) else Color(0xFFB388FF)
val NeonViolet: Color get() = if (ActiveStudioPalette.value.isLight) Color(0xFF4527A0) else Color(0xFF7C4DFF)

val TextPrimary: Color get() = ActiveStudioPalette.value.textPrimary
val TextSecondary: Color get() = ActiveStudioPalette.value.textSecondary
val TextMuted: Color get() = ActiveStudioPalette.value.textMuted

val StepInactiveEven: Color get() = ActiveStudioPalette.value.stepEven
val StepInactiveOdd: Color get() = ActiveStudioPalette.value.stepOdd
