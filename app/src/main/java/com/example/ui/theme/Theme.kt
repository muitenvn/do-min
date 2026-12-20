package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AppDarkColorScheme = darkColorScheme(
  primary = ShellAccent,
  onPrimary = ShellAccentDark,
  primaryContainer = ShellSelected,
  onPrimaryContainer = ShellAccent,
  secondary = ShellCyan,
  onSecondary = ShellAccentDark,
  secondaryContainer = ShellSurface2,
  onSecondaryContainer = ShellTextPrimary,
  tertiary = ShellWarning,
  onTertiary = ShellAccentDark,
  error = ShellDanger,
  onError = ShellAccentDark,
  background = ShellBg,
  onBackground = ShellTextPrimary,
  surface = ShellSurface,
  onSurface = ShellTextPrimary,
  surfaceVariant = ShellSurface2,
  onSurfaceVariant = ShellTextSecondary,
  outline = ShellBorder,
  outlineVariant = ShellSurface2,
)

private val AppShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun MinesweeperTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = AppDarkColorScheme,
    typography = AppTypography,
    shapes = AppShapes,
    content = content,
  )
}
