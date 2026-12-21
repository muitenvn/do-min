package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.game.texture.BoardTextureId

data class AppPalette(
  val bg: Color,
  val surface: Color,
  val surface2: Color,
  val selected: Color,
  val border: Color,
  val accent: Color,
  val onAccent: Color,
  val cyan: Color,
  val warning: Color,
  val danger: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val textMuted: Color,
  val isLight: Boolean = false,
)

object AppPalettes {
  val Classic95 = AppPalette(
    bg = Color(0xFF101010),
    surface = Color(0xFF1C1C1C),
    surface2 = Color(0xFF2A2A2A),
    selected = Color(0xFF3A2A28),
    border = Color(0xFF3E3E3E),
    accent = Color(0xFFFF4B3E),
    onAccent = Color(0xFF140504),
    cyan = Color(0xFFFFD84D),
    warning = Color(0xFFE3B341),
    danger = Color(0xFFFF6B63),
    textPrimary = Color(0xFFF2F2F2),
    textSecondary = Color(0xFFB5B5B5),
    textMuted = Color(0xFF7A7A7A),
    isLight = false,
  )

  val TonalDark = AppPalette(
    bg = Color(0xFF070B09),
    surface = Color(0xFF0D1511),
    surface2 = Color(0xFF142019),
    selected = Color(0xFF16352A),
    border = Color(0xFF213329),
    accent = Color(0xFF27D884),
    onAccent = Color(0xFF052113),
    cyan = Color(0xFF3FD8EE),
    warning = Color(0xFFE3B341),
    danger = Color(0xFFF0706B),
    textPrimary = Color(0xFFEBF5EF),
    textSecondary = Color(0xFF93ABA0),
    textMuted = Color(0xFF637A6F),
    isLight = false,
  )

  val Blueprint = AppPalette(
    bg = Color(0xFF06121F),
    surface = Color(0xFF0B1D31),
    surface2 = Color(0xFF112B46),
    selected = Color(0xFF17406B),
    border = Color(0xFF234B73),
    accent = Color(0xFF5CB8FF),
    onAccent = Color(0xFF06121F),
    cyan = Color(0xFF85E8FF),
    warning = Color(0xFFFFCC4D),
    danger = Color(0xFFFF7A70),
    textPrimary = Color(0xFFEAF4FF),
    textSecondary = Color(0xFF8FB0CF),
    textMuted = Color(0xFF5E7C99),
    isLight = false,
  )

  val Wood = AppPalette(
    bg = Color(0xFF1B120B),
    surface = Color(0xFF271A10),
    surface2 = Color(0xFF34241A),
    selected = Color(0xFF4A3320),
    border = Color(0xFF4A3626),
    accent = Color(0xFFE0A458),
    onAccent = Color(0xFF1B120B),
    cyan = Color(0xFFF5D882),
    warning = Color(0xFFF2BC4B),
    danger = Color(0xFFF06E62),
    textPrimary = Color(0xFFF7EBDD),
    textSecondary = Color(0xFFC2A88B),
    textMuted = Color(0xFF8A7058),
    isLight = false,
  )

  val Paper = AppPalette(
    bg = Color(0xFFF2EEE6),
    surface = Color(0xFFFBF8F3),
    surface2 = Color(0xFFEDE7DC),
    selected = Color(0xFFDCEBDD),
    border = Color(0xFFD1C8B9),
    accent = Color(0xFF2F7D5B),
    onAccent = Color(0xFFFFFFFF),
    cyan = Color(0xFF1F6FA6),
    warning = Color(0xFFB57600),
    danger = Color(0xFFC93B2B),
    textPrimary = Color(0xFF262A30),
    textSecondary = Color(0xFF5E574C),
    textMuted = Color(0xFF948B7D),
    isLight = true,
  )

  val Crt = AppPalette(
    bg = Color(0xFF020702),
    surface = Color(0xFF07140A),
    surface2 = Color(0xFF0C2412),
    selected = Color(0xFF11361B),
    border = Color(0xFF1F542E),
    accent = Color(0xFF5CF28B),
    onAccent = Color(0xFF021407),
    cyan = Color(0xFF8FF5D8),
    warning = Color(0xFFFFC845),
    danger = Color(0xFFFF7A52),
    textPrimary = Color(0xFFDDFBE5),
    textSecondary = Color(0xFF6FB884),
    textMuted = Color(0xFF3F7A52),
    isLight = false,
  )

  fun forTexture(id: BoardTextureId): AppPalette = when (id) {
    BoardTextureId.CLASSIC -> Classic95
    BoardTextureId.TONAL_DARK -> TonalDark
    BoardTextureId.BLUEPRINT -> Blueprint
    BoardTextureId.WOOD -> Wood
    BoardTextureId.PAPER -> Paper
    BoardTextureId.CRT -> Crt
  }
}

val LocalAppPalette = staticCompositionLocalOf { AppPalettes.TonalDark }
val LocalBoardTextureId = staticCompositionLocalOf { BoardTextureId.TONAL_DARK }

// Dynamic theme-aware Shell* color tokens read from the active AppPalette
val ShellBg: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.bg

val ShellSurface: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.surface

val ShellSurface2: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.surface2

val ShellSelected: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.selected

val ShellBorder: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.border

val ShellAccent: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.accent

val ShellAccentDark: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.onAccent

val ShellCyan: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.cyan

val ShellWarning: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.warning

val ShellDanger: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.danger

val ShellTextPrimary: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.textPrimary

val ShellTextSecondary: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.textSecondary

val ShellTextMuted: Color
  @Composable @ReadOnlyComposable
  get() = LocalAppPalette.current.textMuted
