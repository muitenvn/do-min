package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.example.game.texture.BoardTextureId

private fun AppPalette.toColorScheme(): ColorScheme = if (isLight) {
  lightColorScheme(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = selected,
    onPrimaryContainer = accent,
    secondary = cyan,
    onSecondary = onAccent,
    secondaryContainer = surface2,
    onSecondaryContainer = textPrimary,
    tertiary = warning,
    onTertiary = onAccent,
    error = danger,
    onError = onAccent,
    background = bg,
    onBackground = textPrimary,
    surface = surface,
    onSurface = textPrimary,
    surfaceVariant = surface2,
    onSurfaceVariant = textSecondary,
    outline = border,
    outlineVariant = surface2,
  )
} else {
  darkColorScheme(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = selected,
    onPrimaryContainer = accent,
    secondary = cyan,
    onSecondary = onAccent,
    secondaryContainer = surface2,
    onSecondaryContainer = textPrimary,
    tertiary = warning,
    onTertiary = onAccent,
    error = danger,
    onError = onAccent,
    background = bg,
    onBackground = textPrimary,
    surface = surface,
    onSurface = textPrimary,
    surfaceVariant = surface2,
    onSurfaceVariant = textSecondary,
    outline = border,
    outlineVariant = surface2,
  )
}

private val AppShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun MinesweeperTheme(
  textureId: BoardTextureId = BoardTextureId.TONAL_DARK,
  content: @Composable () -> Unit,
) {
  val palette = remember(textureId) { AppPalettes.forTexture(textureId) }
  val colorScheme = remember(palette) { palette.toColorScheme() }

  CompositionLocalProvider(
    LocalAppPalette provides palette,
    LocalBoardTextureId provides textureId,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
