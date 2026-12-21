package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.game.texture.BoardTextureId
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.LocalBoardTextureId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ThemeIconRole {
  MENU,
  MODES,
  TEXTURE,
  STATS,
  SETTINGS,
  HINT,
  MINES,
  TIMER,
}

private enum class ThemeGlyph {
  DOTS,
  DOTS_SQ,
  GRID,
  BOMB,
  CHECKER,
  PALETTE,
  TROPHY,
  GEAR,
  GEAR_THICK,
  BULB,
  FLAG,
  CLOCK,
  SWORDS,
  PLANKS,
  CROWN,
  HAMMER,
  LANTERN,
  HOURGLASS,
  COMPASS,
  SET_SQUARE,
  MEDAL,
  SLIDERS,
  TARGET,
  STOPWATCH,
  MOUNTAIN,
  PEBBLES,
  STAR,
  SUN,
}

private data class IconStrokeStyle(
  val width: Float,
  val cap: StrokeCap,
  val join: StrokeJoin,
)

private fun strokeStyleFor(textureId: BoardTextureId): IconStrokeStyle = when (textureId) {
  BoardTextureId.CLASSIC -> IconStrokeStyle(2.6f, StrokeCap.Square, StrokeJoin.Miter)
  BoardTextureId.TONAL_DARK -> IconStrokeStyle(2.0f, StrokeCap.Round, StrokeJoin.Round)
  BoardTextureId.BLUEPRINT -> IconStrokeStyle(1.3f, StrokeCap.Butt, StrokeJoin.Miter)
  BoardTextureId.WOOD -> IconStrokeStyle(2.2f, StrokeCap.Round, StrokeJoin.Round)
  BoardTextureId.PAPER -> IconStrokeStyle(2.4f, StrokeCap.Round, StrokeJoin.Round)
  BoardTextureId.CRT -> IconStrokeStyle(2.0f, StrokeCap.Square, StrokeJoin.Miter)
}

private fun glyphFor(textureId: BoardTextureId, role: ThemeIconRole): ThemeGlyph = when (textureId) {
  BoardTextureId.CLASSIC -> when (role) {
    ThemeIconRole.MENU -> ThemeGlyph.DOTS_SQ
    ThemeIconRole.MODES -> ThemeGlyph.BOMB
    ThemeIconRole.TEXTURE -> ThemeGlyph.CHECKER
    ThemeIconRole.STATS -> ThemeGlyph.TROPHY
    ThemeIconRole.SETTINGS -> ThemeGlyph.GEAR
    ThemeIconRole.HINT -> ThemeGlyph.BULB
    ThemeIconRole.MINES -> ThemeGlyph.FLAG
    ThemeIconRole.TIMER -> ThemeGlyph.CLOCK
  }
  BoardTextureId.TONAL_DARK -> when (role) {
    ThemeIconRole.MENU -> ThemeGlyph.DOTS
    ThemeIconRole.MODES -> ThemeGlyph.GRID
    ThemeIconRole.TEXTURE -> ThemeGlyph.PALETTE
    ThemeIconRole.STATS -> ThemeGlyph.TROPHY
    ThemeIconRole.SETTINGS -> ThemeGlyph.GEAR
    ThemeIconRole.HINT -> ThemeGlyph.BULB
    ThemeIconRole.MINES -> ThemeGlyph.FLAG
    ThemeIconRole.TIMER -> ThemeGlyph.CLOCK
  }
  BoardTextureId.BLUEPRINT -> when (role) {
    ThemeIconRole.MENU -> ThemeGlyph.DOTS
    ThemeIconRole.MODES -> ThemeGlyph.COMPASS
    ThemeIconRole.TEXTURE -> ThemeGlyph.SET_SQUARE
    ThemeIconRole.STATS -> ThemeGlyph.MEDAL
    ThemeIconRole.SETTINGS -> ThemeGlyph.SLIDERS
    ThemeIconRole.HINT -> ThemeGlyph.BULB
    ThemeIconRole.MINES -> ThemeGlyph.TARGET
    ThemeIconRole.TIMER -> ThemeGlyph.STOPWATCH
  }
  BoardTextureId.WOOD -> when (role) {
    ThemeIconRole.MENU -> ThemeGlyph.DOTS
    ThemeIconRole.MODES -> ThemeGlyph.SWORDS
    ThemeIconRole.TEXTURE -> ThemeGlyph.PLANKS
    ThemeIconRole.STATS -> ThemeGlyph.CROWN
    ThemeIconRole.SETTINGS -> ThemeGlyph.HAMMER
    ThemeIconRole.HINT -> ThemeGlyph.LANTERN
    ThemeIconRole.MINES -> ThemeGlyph.FLAG
    ThemeIconRole.TIMER -> ThemeGlyph.HOURGLASS
  }
  BoardTextureId.PAPER -> when (role) {
    ThemeIconRole.MENU -> ThemeGlyph.DOTS
    ThemeIconRole.MODES -> ThemeGlyph.MOUNTAIN
    ThemeIconRole.TEXTURE -> ThemeGlyph.PEBBLES
    ThemeIconRole.STATS -> ThemeGlyph.STAR
    ThemeIconRole.SETTINGS -> ThemeGlyph.GEAR_THICK
    ThemeIconRole.HINT -> ThemeGlyph.SUN
    ThemeIconRole.MINES -> ThemeGlyph.FLAG
    ThemeIconRole.TIMER -> ThemeGlyph.CLOCK
  }
  BoardTextureId.CRT -> ThemeGlyph.GRID // Handled by 8x8 pixel renderer
}

// 8x8 pixel-art bitmaps matching mockup PX constant for Retro CRT theme
private val CRT_PIXELS: Map<ThemeIconRole, List<String>> = mapOf(
  ThemeIconRole.MENU to listOf(
    "........",
    "...##...",
    "...##...",
    "........",
    "...##...",
    "...##...",
    "........",
    "...##...",
  ),
  ThemeIconRole.MODES to listOf(
    "..#..#..",
    "...##...",
    "..####..",
    ".##..##.",
    "########",
    "#.####.#",
    "#.#..#.#",
    "...##...",
  ),
  ThemeIconRole.TEXTURE to listOf(
    "##..##..",
    "##..##..",
    "..##..##",
    "..##..##",
    "##..##..",
    "##..##..",
    "..##..##",
    "..##..##",
  ),
  ThemeIconRole.STATS to listOf(
    "########",
    "#.####.#",
    "#.####.#",
    ".######.",
    "..####..",
    "...##...",
    "...##...",
    "..####..",
  ),
  ThemeIconRole.SETTINGS to listOf(
    "...##...",
    ".######.",
    "###..###",
    "##....##",
    "##....##",
    "###..###",
    ".######.",
    "...##...",
  ),
  ThemeIconRole.HINT to listOf(
    "..####..",
    ".######.",
    ".##..##.",
    ".######.",
    "..####..",
    "..####..",
    "...##...",
    "..####..",
  ),
  ThemeIconRole.MINES to listOf(
    "#####...",
    "######..",
    "#####...",
    "#.......",
    "#.......",
    "#.......",
    "#.......",
    "####....",
  ),
  ThemeIconRole.TIMER to listOf(
    "########",
    ".######.",
    "..####..",
    "...##...",
    "...##...",
    "..####..",
    ".######.",
    "########",
  ),
)

@Composable
fun ThemeIcon(
  role: ThemeIconRole,
  tint: Color,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  surfaceCutout: Color = LocalAppPalette.current.surface,
  textureId: BoardTextureId = LocalBoardTextureId.current,
) {
  val semModifier = if (contentDescription != null) {
    modifier.semantics { this.contentDescription = contentDescription }
  } else {
    modifier
  }
  Canvas(modifier = semModifier) {
    val side = size.minDimension
    val ox = (size.width - side) * 0.5f
    val oy = (size.height - side) * 0.5f
    val unit = side / 24f

    withTransform({
      translate(left = ox, top = oy)
      scale(scaleX = unit, scaleY = unit, pivot = Offset.Zero)
    }) {
      if (textureId == BoardTextureId.CRT) {
        drawCrtPixelIcon(role, tint)
      } else {
        val st = strokeStyleFor(textureId)
        val stroke = Stroke(width = st.width, cap = st.cap, join = st.join)
        drawVectorGlyph(
          glyph = glyphFor(textureId, role),
          tint = tint,
          surfaceCutout = surfaceCutout,
          stroke = stroke,
        )
      }
    }
  }
}

private fun DrawScope.drawCrtPixelIcon(role: ThemeIconRole, tint: Color) {
  val rows = CRT_PIXELS[role] ?: return
  for (y in rows.indices) {
    val row = rows[y]
    for (x in row.indices) {
      if (row[x] == '#') {
        drawRect(
          color = tint,
          topLeft = Offset(x * 3f, y * 3f),
          size = Size(3f, 3f),
        )
      }
    }
  }
}

private fun DrawScope.drawVectorGlyph(
  glyph: ThemeGlyph,
  tint: Color,
  surfaceCutout: Color,
  stroke: Stroke,
) {
  when (glyph) {
    ThemeGlyph.DOTS -> {
      drawCircle(tint, 1.9f, Offset(12f, 5f))
      drawCircle(tint, 1.9f, Offset(12f, 12f))
      drawCircle(tint, 1.9f, Offset(12f, 19f))
    }
    ThemeGlyph.DOTS_SQ -> {
      drawRect(tint, Offset(9.5f, 2.5f), Size(5f, 5f))
      drawRect(tint, Offset(9.5f, 9.5f), Size(5f, 5f))
      drawRect(tint, Offset(9.5f, 16.5f), Size(5f, 5f))
    }
    ThemeGlyph.GRID -> {
      val cr = CornerRadius(1.5f, 1.5f)
      drawRoundRect(tint, Offset(4f, 4f), Size(6.5f, 6.5f), cr, style = stroke)
      drawRoundRect(tint, Offset(13.5f, 4f), Size(6.5f, 6.5f), cr, style = stroke)
      drawRoundRect(tint, Offset(4f, 13.5f), Size(6.5f, 6.5f), cr, style = stroke)
      drawRoundRect(tint, Offset(13.5f, 13.5f), Size(6.5f, 6.5f), cr, style = stroke)
    }
    ThemeGlyph.BOMB -> {
      drawCircle(tint, 7f, Offset(10.5f, 14f))
      val fuse = Path().apply {
        moveTo(15.5f, 9f)
        lineTo(19f, 5.5f)
        moveTo(18f, 3.5f)
        lineTo(18.6f, 5.7f)
        lineTo(20.8f, 6.3f)
      }
      drawPath(fuse, tint, style = stroke)
      val glint = Path().apply {
        moveTo(7f, 12f)
        quadraticTo(7.4f, 10.3f, 9.2f, 9.8f)
      }
      drawPath(
        glint,
        surfaceCutout.copy(alpha = 0.72f),
        style = Stroke(width = stroke.width * 0.85f, cap = stroke.cap, join = stroke.join),
      )
    }
    ThemeGlyph.CHECKER -> {
      drawRoundRect(tint, Offset(3.5f, 3.5f), Size(17f, 17f), CornerRadius(1f, 1f), style = stroke)
      drawRect(tint, Offset(3.5f, 3.5f), Size(8.5f, 8.5f))
      drawRect(tint, Offset(12f, 12f), Size(8.5f, 8.5f))
    }
    ThemeGlyph.PALETTE -> {
      val path = Path().apply {
        moveTo(12f, 3f)
        cubicTo(7.0f, 3f, 3f, 7.0f, 3f, 12f)
        cubicTo(3f, 17.0f, 7.0f, 21f, 12f, 21f)
        cubicTo(13.2f, 21f, 14f, 20.2f, 14f, 19.2f)
        cubicTo(14f, 18.7f, 13.8f, 18.3f, 13.5f, 17.9f)
        cubicTo(13.2f, 17.5f, 13f, 17.1f, 13f, 16.6f)
        cubicTo(13f, 15.6f, 13.8f, 14.8f, 14.8f, 14.8f)
        lineTo(17f, 14.8f)
        cubicTo(19.2f, 14.8f, 21f, 13.0f, 21f, 10.8f)
        cubicTo(21f, 6.4f, 17f, 3f, 12f, 3f)
        close()
      }
      drawPath(path, tint, style = stroke)
      drawCircle(tint, 1.1f, Offset(8f, 10f))
      drawCircle(tint, 1.1f, Offset(12f, 7.5f))
      drawCircle(tint, 1.1f, Offset(16f, 10f))
    }
    ThemeGlyph.TROPHY -> {
      val p = Path().apply {
        moveTo(8f, 4f); lineTo(16f, 4f); lineTo(16f, 9f)
        cubicTo(16f, 11.2f, 14.2f, 13f, 12f, 13f)
        cubicTo(9.8f, 13f, 8f, 11.2f, 8f, 9f)
        close()
        // Left handle
        moveTo(8f, 6f); lineTo(5f, 6f); lineTo(5f, 8f)
        cubicTo(5f, 9.7f, 6.3f, 11f, 8f, 11f)
        // Right handle
        moveTo(16f, 6f); lineTo(19f, 6f); lineTo(19f, 8f)
        cubicTo(19f, 9.7f, 17.7f, 11f, 16f, 11f)
        // Stem & base
        moveTo(12f, 13f); lineTo(12f, 17f)
        moveTo(8f, 20f); lineTo(16f, 20f)
        moveTo(10f, 17f); lineTo(14f, 17f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.GEAR -> drawGear(8, 9.6f, 7f, 2.8f, tint, stroke)
    ThemeGlyph.GEAR_THICK -> drawGear(6, 10f, 6.6f, 3.1f, tint, stroke)
    ThemeGlyph.BULB -> {
      val p = Path().apply {
        moveTo(9f, 18f); lineTo(15f, 18f)
        moveTo(10f, 21f); lineTo(14f, 21f)
        moveTo(12f, 3f)
        cubicTo(8.7f, 3f, 6f, 5.7f, 6f, 9f)
        cubicTo(6f, 11.2f, 7.0f, 13.0f, 8.5f, 13.9f)
        cubicTo(9.1f, 14.4f, 9.5f, 15.1f, 9.5f, 16f)
        lineTo(14.5f, 16f)
        cubicTo(14.5f, 15.1f, 14.9f, 14.4f, 15.5f, 13.9f)
        cubicTo(17.0f, 13.0f, 18f, 11.2f, 18f, 9f)
        cubicTo(18f, 5.7f, 15.3f, 3f, 12f, 3f)
        close()
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.FLAG -> {
      val p = Path().apply {
        moveTo(6f, 21f); lineTo(6f, 4f)
        lineTo(17f, 4f); lineTo(14.5f, 8f); lineTo(17f, 12f); lineTo(6f, 12f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.CLOCK -> {
      drawCircle(tint, 8.5f, Offset(12f, 12f), style = stroke)
      val p = Path().apply {
        moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.SWORDS -> {
      val p = Path().apply {
        // Left-to-right sword
        moveTo(4f, 4f); lineTo(14f, 14f)
        moveTo(11f, 17f); lineTo(17f, 11f)
        moveTo(16f, 16f); lineTo(19.5f, 19.5f)
        // Mirrored right-to-left sword
        moveTo(20f, 4f); lineTo(10f, 14f)
        moveTo(13f, 17f); lineTo(7f, 11f)
        moveTo(8f, 16f); lineTo(4.5f, 19.5f)
      }
      drawPath(p, tint, style = stroke)
      drawCircle(tint, 1.2f, Offset(20.5f, 20.5f))
      drawCircle(tint, 1.2f, Offset(3.5f, 20.5f))
    }
    ThemeGlyph.PLANKS -> {
      val cr = CornerRadius(1f, 1f)
      drawRoundRect(tint, Offset(3.5f, 4f), Size(17f, 4f), cr, style = stroke)
      drawRoundRect(tint, Offset(3.5f, 10f), Size(17f, 4f), cr, style = stroke)
      drawRoundRect(tint, Offset(3.5f, 16f), Size(17f, 4f), cr, style = stroke)
      drawCircle(tint, 0.7f, Offset(7f, 6f))
      drawCircle(tint, 0.7f, Offset(17f, 12f))
      drawCircle(tint, 0.7f, Offset(8f, 18f))
    }
    ThemeGlyph.CROWN -> {
      val p = Path().apply {
        moveTo(4f, 18f); lineTo(20f, 18f)
        moveTo(4f, 18f); lineTo(3f, 7f); lineTo(8f, 11f); lineTo(12f, 5f)
        lineTo(16f, 11f); lineTo(21f, 7f); lineTo(20f, 18f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.HAMMER -> {
      val head = Path().apply {
        moveTo(14f, 4f); lineTo(20f, 10f); lineTo(17.5f, 12.5f); lineTo(11.5f, 6.5f)
        close()
      }
      drawPath(head, tint, style = stroke)
      drawLine(tint, Offset(12.5f, 11.5f), Offset(4.5f, 19.5f), stroke.width, stroke.cap)
    }
    ThemeGlyph.LANTERN -> {
      val p = Path().apply {
        moveTo(9f, 3f); lineTo(15f, 3f)
        moveTo(12f, 3f); lineTo(12f, 5f)
        moveTo(8f, 9f)
        cubicTo(8f, 6.8f, 9.8f, 5f, 12f, 5f)
        cubicTo(14.2f, 5f, 16f, 6.8f, 16f, 9f)
        lineTo(16f, 17f); lineTo(8f, 17f)
        close()
        moveTo(7f, 17f); lineTo(17f, 17f)
        moveTo(10f, 21f); lineTo(14f, 21f)
        moveTo(12f, 10.5f); lineTo(12f, 14.5f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.HOURGLASS -> {
      val p = Path().apply {
        moveTo(6f, 3f); lineTo(18f, 3f)
        moveTo(6f, 21f); lineTo(18f, 21f)
        moveTo(7f, 3f)
        cubicTo(7f, 8f, 12f, 9f, 12f, 12f)
        cubicTo(12f, 15f, 7f, 16f, 7f, 21f)
        moveTo(17f, 3f)
        cubicTo(17f, 8f, 12f, 9f, 12f, 12f)
        cubicTo(12f, 15f, 17f, 16f, 17f, 21f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.COMPASS -> {
      drawCircle(tint, 1.6f, Offset(12f, 4.5f), style = stroke)
      val p = Path().apply {
        moveTo(12f, 6.1f); lineTo(6f, 21f)
        moveTo(12f, 6.1f); lineTo(18f, 21f)
        moveTo(8.2f, 15f); lineTo(15.8f, 15f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.SET_SQUARE -> {
      val outer = Path().apply {
        moveTo(4f, 20f); lineTo(4f, 4f); lineTo(20f, 20f)
        close()
      }
      drawPath(outer, tint, style = stroke)
      val inner = Path().apply {
        moveTo(7.5f, 16f); lineTo(7.5f, 11.5f)
        moveTo(7.5f, 16f); lineTo(12f, 16f)
      }
      drawPath(inner, tint, style = stroke)
    }
    ThemeGlyph.MEDAL -> {
      drawCircle(tint, 5f, Offset(12f, 15f), style = stroke)
      val p = Path().apply {
        moveTo(9f, 3.5f); lineTo(12f, 10f); lineTo(15f, 3.5f)
        moveTo(12f, 12.5f); lineTo(12f, 17.5f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.SLIDERS -> {
      drawLine(tint, Offset(4f, 7f), Offset(20f, 7f), stroke.width, stroke.cap)
      drawLine(tint, Offset(4f, 12f), Offset(20f, 12f), stroke.width, stroke.cap)
      drawLine(tint, Offset(4f, 17f), Offset(20f, 17f), stroke.width, stroke.cap)
      listOf(Offset(9f, 7f), Offset(15f, 12f), Offset(8f, 17f)).forEach { pt ->
        drawCircle(surfaceCutout, 2f, pt)
        drawCircle(tint, 2f, pt, style = stroke)
      }
    }
    ThemeGlyph.TARGET -> {
      drawCircle(tint, 7.5f, Offset(12f, 12f), style = stroke)
      drawCircle(tint, 2.6f, Offset(12f, 12f), style = stroke)
      val ticks = Path().apply {
        moveTo(12f, 2f); lineTo(12f, 7f)
        moveTo(12f, 17f); lineTo(12f, 22f)
        moveTo(2f, 12f); lineTo(7f, 12f)
        moveTo(17f, 12f); lineTo(22f, 12f)
      }
      drawPath(ticks, tint, style = stroke)
    }
    ThemeGlyph.STOPWATCH -> {
      drawCircle(tint, 7.5f, Offset(12f, 13.5f), style = stroke)
      val p = Path().apply {
        moveTo(12f, 9.5f); lineTo(12f, 13.5f); lineTo(14.5f, 15f)
        moveTo(9.5f, 3f); lineTo(14.5f, 3f)
        moveTo(12f, 3f); lineTo(12f, 6f)
        moveTo(18.5f, 6.5f); lineTo(20f, 5f)
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.MOUNTAIN -> {
      val p = Path().apply {
        moveTo(3f, 20f); lineTo(9.5f, 9f); lineTo(13.5f, 15.5f)
        lineTo(16f, 12f); lineTo(21f, 20f)
        close()
      }
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.PEBBLES -> {
      drawOval(tint, Offset(4f, 14.2f), Size(16f, 6.6f), style = stroke)
      drawOval(tint, Offset(6.4f, 8.7f), Size(11.2f, 5.6f), style = stroke)
      drawOval(tint, Offset(8.8f, 4.4f), Size(6.4f, 4.2f), style = stroke)
    }
    ThemeGlyph.STAR -> {
      val p = Path()
      for (i in 0 until 10) {
        val r = if (i % 2 == 1) 4.6f else 10f
        val a = i * PI / 5.0 - PI / 2.0
        val x = 12f + cos(a).toFloat() * r
        val y = 12.8f + sin(a).toFloat() * r
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
      }
      p.close()
      drawPath(p, tint, style = stroke)
    }
    ThemeGlyph.SUN -> {
      drawCircle(tint, 4.2f, Offset(12f, 12f), style = stroke)
      val rays = Path()
      for (i in 0 until 8) {
        val a = i * PI / 4.0
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        rays.moveTo(12f + ca * 7f, 12f + sa * 7f)
        rays.lineTo(12f + ca * 10f, 12f + sa * 10f)
      }
      drawPath(rays, tint, style = stroke)
    }
  }
}

private fun DrawScope.drawGear(
  teeth: Int,
  ro: Float,
  ri: Float,
  hole: Float,
  tint: Color,
  stroke: Stroke,
) {
  val step = (2.0 * PI) / teeth
  val path = Path()
  for (i in 0 until teeth) {
    val a = i * step - PI / 2.0
    val w1 = 0.30 * step
    val w2 = 0.17 * step
    val pts = listOf(
      (a - w1) to ri,
      (a - w2) to ro,
      (a + w2) to ro,
      (a + w1) to ri,
    )
    pts.forEachIndexed { idx, (ang, r) ->
      val x = 12f + cos(ang).toFloat() * r
      val y = 12f + sin(ang).toFloat() * r
      if (i == 0 && idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
  }
  path.close()
  drawPath(path, tint, style = stroke)
  drawCircle(tint, hole, Offset(12f, 12f), style = stroke)
}
