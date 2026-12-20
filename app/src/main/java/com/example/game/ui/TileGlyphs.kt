package com.example.game.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.game.texture.BoardTextureId
import com.example.game.texture.BoardTextureSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun DrawScope.drawFlagGlyph(
  topLeft: Offset,
  tileSize: Float,
  texture: BoardTextureSpec,
) {
  when (texture.id) {
    BoardTextureId.CLASSIC -> drawClassicFlag(topLeft, tileSize, texture)
    BoardTextureId.TONAL_DARK -> drawTonalPinFlag(topLeft, tileSize, texture)
    BoardTextureId.BLUEPRINT -> drawBlueprintSurveyFlag(topLeft, tileSize, texture)
    BoardTextureId.WOOD -> drawWoodSwallowtailBanner(topLeft, tileSize, texture)
    BoardTextureId.PAPER -> drawPaperOrigamiFlag(topLeft, tileSize, texture)
    BoardTextureId.CRT -> drawCrtPixelFlag(topLeft, tileSize, texture)
  }
}

internal fun DrawScope.drawMineGlyph(
  topLeft: Offset,
  tileSize: Float,
  texture: BoardTextureSpec,
  exploded: Boolean,
) {
  when (texture.id) {
    BoardTextureId.CLASSIC -> drawClassicNavalMine(topLeft, tileSize, texture, exploded)
    BoardTextureId.TONAL_DARK -> drawTonalFuseBomb(topLeft, tileSize, texture, exploded)
    BoardTextureId.BLUEPRINT -> drawBlueprintTargetMine(topLeft, tileSize, texture)
    BoardTextureId.WOOD -> drawWoodBrassMine(topLeft, tileSize, texture, exploded)
    BoardTextureId.PAPER -> drawPaperStarburstMine(topLeft, tileSize, texture)
    BoardTextureId.CRT -> drawCrtPixelMine(topLeft, tileSize, texture)
  }
}

// ---------------------------------------------------------------------------
// 1. CLASSIC 95: Bold red right-pointing pennant + stepped base; spiked mine
// ---------------------------------------------------------------------------
private fun DrawScope.drawClassicFlag(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val poleX = topLeft.x + s * 0.28f
  val topY = topLeft.y + s * 0.16f
  val botY = topLeft.y + s * 0.72f
  val poleW = (s * 0.085f).coerceAtLeast(2f)

  val pennant = Path().apply {
    moveTo(poleX + poleW * 0.25f, topY)
    lineTo(topLeft.x + s * 0.84f, topY + s * 0.22f)
    lineTo(poleX + poleW * 0.25f, topY + s * 0.44f)
    close()
  }
  drawPath(pennant, t.flagColor)
  drawLine(t.flagPoleColor, Offset(poleX, topY), Offset(poleX, botY), poleW, StrokeCap.Square)

  val stepH = (s * 0.085f).coerceAtLeast(2f)
  drawRect(t.flagBaseColor, Offset(topLeft.x + s * 0.17f, botY), Size(s * 0.34f, stepH))
  drawRect(t.flagBaseColor, Offset(topLeft.x + s * 0.12f, botY + stepH * 0.85f), Size(s * 0.56f, stepH))
}

private fun DrawScope.drawClassicNavalMine(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
  exploded: Boolean,
) {
  val cx = topLeft.x + s * 0.5f
  val cy = topLeft.y + s * 0.5f
  val bodyColor = if (exploded) Color(0xFF000000) else t.mineBodyColor
  val r = s * 0.25f
  val spike = s * 0.39f
  val sw = (s * 0.085f).coerceAtLeast(2f)

  for (i in 0 until 8) {
    val a = i * (PI / 4.0)
    val len = if (i % 2 == 0) spike else spike * 0.86f
    drawLine(
      color = bodyColor,
      start = Offset(cx, cy),
      end = Offset(cx + cos(a).toFloat() * len, cy + sin(a).toFloat() * len),
      strokeWidth = sw,
      cap = StrokeCap.Square,
    )
  }
  drawCircle(bodyColor, r, Offset(cx, cy))
  // Authentic Win95 crisp square white glint
  val g = (s * 0.10f).coerceAtLeast(2.2f)
  drawRect(t.mineHighlightColor, Offset(cx - r * 0.58f, cy - r * 0.58f), Size(g, g))
}

// ---------------------------------------------------------------------------
// 2. TONAL DARK: Modern location/hazard pin badge + round fuse bomb
// ---------------------------------------------------------------------------
private fun DrawScope.drawTonalPinFlag(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val cx = topLeft.x + s * 0.5f
  val cy = topLeft.y + s * 0.40f
  val r = s * 0.25f

  // Teardrop hazard pin silhouette
  val pin = Path().apply {
    moveTo(cx, topLeft.y + s * 0.84f)
    lineTo(cx - r * 0.86f, cy + r * 0.42f)
    lineTo(cx + r * 0.86f, cy + r * 0.42f)
    close()
  }
  drawPath(pin, t.flagColor)
  drawCircle(t.flagColor, r, Offset(cx, cy))
  drawCircle(t.unrevealedFill, r * 0.46f, Offset(cx, cy))
  drawCircle(t.flagPoleColor, r * 0.22f, Offset(cx, cy))
}

private fun DrawScope.drawTonalFuseBomb(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
  exploded: Boolean,
) {
  val cx = topLeft.x + s * 0.48f
  val cy = topLeft.y + s * 0.56f
  val r = s * 0.26f
  val bodyColor = if (exploded) Color(0xFF1A0D0C) else t.mineBodyColor

  // Bomb collar cap
  drawRoundRect(
    color = if (exploded) t.mineHighlightColor else t.flagPoleColor,
    topLeft = Offset(cx - s * 0.08f, cy - r - s * 0.10f),
    size = Size(s * 0.16f, s * 0.12f),
    cornerRadius = CornerRadius(s * 0.03f, s * 0.03f),
  )
  // Curved fuse cord
  val fuse = Path().apply {
    moveTo(cx, cy - r - s * 0.10f)
    quadraticTo(cx + s * 0.10f, topLeft.y + s * 0.14f, cx + s * 0.24f, topLeft.y + s * 0.21f)
  }
  drawPath(
    path = fuse,
    color = t.mineHighlightColor,
    style = Stroke(width = (s * 0.055f).coerceAtLeast(1.6f), cap = StrokeCap.Round),
  )
  // Spark tip
  val sparkCenter = Offset(cx + s * 0.25f, topLeft.y + s * 0.21f)
  drawCircle(t.mineAccentColor, (s * 0.085f).coerceAtLeast(2f), sparkCenter)

  // Round bomb body + subtle sheen arc
  drawCircle(bodyColor, r, Offset(cx, cy))
  drawArc(
    color = t.mineHighlightColor.copy(alpha = 0.72f),
    startAngle = 205f,
    sweepAngle = 55f,
    useCenter = false,
    topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
    size = Size(r * 1.44f, r * 1.44f),
    style = Stroke(width = (s * 0.055f).coerceAtLeast(1.5f), cap = StrokeCap.Round),
  )
}

// ---------------------------------------------------------------------------
// 3. BLUEPRINT: Architectural diamond survey marker + CAD crosshair target
// ---------------------------------------------------------------------------
private fun DrawScope.drawBlueprintSurveyFlag(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val cx = topLeft.x + s * 0.5f
  val topY = topLeft.y + s * 0.16f
  val midY = topLeft.y + s * 0.42f
  val botY = topLeft.y + s * 0.80f
  val stroke = (s * 0.06f).coerceAtLeast(1.6f)

  // Centerline stake
  drawLine(t.flagPoleColor, Offset(cx, topY), Offset(cx, botY), stroke, StrokeCap.Square)

  // Diamond survey marker (hollow drafted + accent inner diamond)
  val outer = Path().apply {
    moveTo(cx, topY)
    lineTo(cx + s * 0.28f, midY)
    lineTo(cx, midY + s * 0.24f)
    lineTo(cx - s * 0.28f, midY)
    close()
  }
  drawPath(outer, t.flagColor)
  drawPath(outer, t.flagPoleColor, style = Stroke(width = stroke * 0.7f, join = StrokeJoin.Miter))
  drawCircle(t.unrevealedFill, s * 0.07f, Offset(cx, midY + s * 0.01f))

  // Survey ground triangle base
  val base = Path().apply {
    moveTo(cx, botY - s * 0.08f)
    lineTo(cx + s * 0.22f, botY + s * 0.04f)
    lineTo(cx - s * 0.22f, botY + s * 0.04f)
    close()
  }
  drawPath(base, t.flagPoleColor)
}

private fun DrawScope.drawBlueprintTargetMine(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val cx = topLeft.x + s * 0.5f
  val cy = topLeft.y + s * 0.5f
  val sw = (s * 0.06f).coerceAtLeast(1.6f)

  // Concentric CAD target rings
  drawCircle(t.mineBodyColor, s * 0.30f, Offset(cx, cy), style = Stroke(width = sw))
  drawCircle(t.mineAccentColor, s * 0.16f, Offset(cx, cy), style = Stroke(width = sw * 0.75f))
  drawCircle(t.mineBodyColor, s * 0.07f, Offset(cx, cy))

  // 4-way caliper ticks
  val inner = s * 0.20f
  val outer = s * 0.42f
  drawLine(t.mineHighlightColor, Offset(cx - outer, cy), Offset(cx - inner, cy), sw, StrokeCap.Square)
  drawLine(t.mineHighlightColor, Offset(cx + inner, cy), Offset(cx + outer, cy), sw, StrokeCap.Square)
  drawLine(t.mineHighlightColor, Offset(cx, cy - outer), Offset(cx, cy - inner), sw, StrokeCap.Square)
  drawLine(t.mineHighlightColor, Offset(cx, cy + inner), Offset(cx, cy + outer), sw, StrokeCap.Square)
}

// ---------------------------------------------------------------------------
// 4. WOOD: Medieval swallowtail banner + riveted brass cannonball mine
// ---------------------------------------------------------------------------
private fun DrawScope.drawWoodSwallowtailBanner(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val cx = topLeft.x + s * 0.5f
  val barY = topLeft.y + s * 0.24f
  val sw = (s * 0.065f).coerceAtLeast(1.8f)

  // Hanging swallowtail forked cloth banner
  val banner = Path().apply {
    moveTo(cx - s * 0.24f, barY)
    lineTo(cx + s * 0.24f, barY)
    lineTo(cx + s * 0.24f, topLeft.y + s * 0.82f)
    lineTo(cx, topLeft.y + s * 0.65f)
    lineTo(cx - s * 0.24f, topLeft.y + s * 0.82f)
    close()
  }
  drawPath(banner, t.flagColor)
  drawPath(banner, Color(0x552B1B11), style = Stroke(width = sw * 0.55f, join = StrokeJoin.Miter))

  // Gold horizontal crossbar + finials
  drawLine(t.flagPoleColor, Offset(cx - s * 0.31f, barY), Offset(cx + s * 0.31f, barY), sw, StrokeCap.Round)
  drawCircle(Color(0xFFE6B54C), s * 0.055f, Offset(cx - s * 0.32f, barY))
  drawCircle(Color(0xFFE6B54C), s * 0.055f, Offset(cx + s * 0.32f, barY))
  // Hanging cord
  drawLine(t.flagPoleColor, Offset(cx, topLeft.y + s * 0.12f), Offset(cx, barY), sw * 0.7f)
  drawCircle(Color(0xFFE6B54C), s * 0.06f, Offset(cx, topLeft.y + s * 0.12f))
  // Emblem dot
  drawCircle(Color(0xFFF5D882), s * 0.065f, Offset(cx, topLeft.y + s * 0.45f))
}

private fun DrawScope.drawWoodBrassMine(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
  exploded: Boolean,
) {
  val cx = topLeft.x + s * 0.5f
  val cy = topLeft.y + s * 0.54f
  val r = s * 0.27f
  val brass = Color(0xFFD9A441)

  // Glowing fuse stub
  drawLine(
    color = if (exploded) Color(0xFFFFD84D) else Color(0xFF9C7244),
    start = Offset(cx, cy - r),
    end = Offset(cx + s * 0.10f, topLeft.y + s * 0.16f),
    strokeWidth = (s * 0.065f).coerceAtLeast(1.8f),
    cap = StrokeCap.Round,
  )
  drawCircle(Color(0xFFFFA52E), (s * 0.065f).coerceAtLeast(1.6f), Offset(cx + s * 0.11f, topLeft.y + s * 0.16f))

  // Cast-iron sphere
  drawCircle(if (exploded) Color(0xFF1A120B) else t.mineBodyColor, r, Offset(cx, cy))
  // Equatorial brass belt + rivets
  drawRect(
    color = brass,
    topLeft = Offset(cx - r * 0.96f, cy - s * 0.045f),
    size = Size(r * 1.92f, s * 0.09f),
  )
  drawCircle(Color(0xFF332115), (s * 0.03f).coerceAtLeast(1.2f), Offset(cx - r * 0.55f, cy))
  drawCircle(Color(0xFF332115), (s * 0.03f).coerceAtLeast(1.2f), Offset(cx, cy))
  drawCircle(Color(0xFF332115), (s * 0.03f).coerceAtLeast(1.2f), Offset(cx + r * 0.55f, cy))
  drawCircle(t.mineHighlightColor, (s * 0.05f).coerceAtLeast(1.3f), Offset(cx - r * 0.35f, cy - r * 0.44f))
}

// ---------------------------------------------------------------------------
// 5. PAPER: Minimalist waving origami ribbon flag + Nordic 6-ray starburst mine
// ---------------------------------------------------------------------------
private fun DrawScope.drawPaperOrigamiFlag(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val poleX = topLeft.x + s * 0.27f
  val topY = topLeft.y + s * 0.18f
  val botY = topLeft.y + s * 0.80f
  val sw = (s * 0.055f).coerceAtLeast(1.6f)

  // Two-tone folded ribbon rectangle
  val backFold = Path().apply {
    moveTo(poleX + s * 0.28f, topY + s * 0.06f)
    lineTo(topLeft.x + s * 0.82f, topY + s * 0.08f)
    lineTo(topLeft.x + s * 0.72f, topY + s * 0.24f)
    lineTo(topLeft.x + s * 0.82f, topY + s * 0.40f)
    lineTo(poleX + s * 0.28f, topY + s * 0.38f)
    close()
  }
  drawPath(backFold, t.flagColor.copy(alpha = 0.78f))

  val frontFold = Path().apply {
    moveTo(poleX, topY)
    lineTo(poleX + s * 0.34f, topY + s * 0.03f)
    lineTo(poleX + s * 0.34f, topY + s * 0.35f)
    lineTo(poleX, topY + s * 0.32f)
    close()
  }
  drawPath(frontFold, t.flagColor)

  // Slender ink pole
  drawLine(t.flagPoleColor, Offset(poleX, topY - s * 0.02f), Offset(poleX, botY), sw, StrokeCap.Round)
  drawCircle(t.flagPoleColor, s * 0.045f, Offset(poleX, topY - s * 0.02f))
}

private fun DrawScope.drawPaperStarburstMine(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val cx = topLeft.x + s * 0.5f
  val cy = topLeft.y + s * 0.5f
  val r = s * 0.20f

  // 6 bold geometric triangular rays (Nordic ink print aesthetic)
  for (i in 0 until 6) {
    val a = i * (PI / 3.0) - PI / 2.0
    val perp = a + PI / 2.0
    val tip = Offset(cx + cos(a).toFloat() * s * 0.41f, cy + sin(a).toFloat() * s * 0.41f)
    val b1 = Offset(cx + cos(perp).toFloat() * s * 0.09f, cy + sin(perp).toFloat() * s * 0.09f)
    val b2 = Offset(cx - cos(perp).toFloat() * s * 0.09f, cy - sin(perp).toFloat() * s * 0.09f)
    val ray = Path().apply {
      moveTo(tip.x, tip.y)
      lineTo(b1.x, b1.y)
      lineTo(b2.x, b2.y)
      close()
    }
    drawPath(ray, t.mineBodyColor)
  }
  drawCircle(t.mineBodyColor, r, Offset(cx, cy))
  drawCircle(t.revealedFill, r * 0.38f, Offset(cx, cy))
}

// ---------------------------------------------------------------------------
// 6. CRT: Authentic 8-bit blocky pixel-art flag & mine
// ---------------------------------------------------------------------------
private fun DrawScope.drawCrtPixelFlag(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val unit = s / 8f
  fun px(col: Int, row: Int, color: Color) {
    drawRect(
      color = color,
      topLeft = Offset(topLeft.x + col * unit + 0.5f, topLeft.y + row * unit + 0.5f),
      size = Size(unit - 1f, unit - 1f),
    )
  }
  // Flag pixel bitmap (amber banner + lime pole)
  val banner = listOf(
    3 to 1, 4 to 1, 5 to 1,
    3 to 2, 4 to 2, 5 to 2, 6 to 2,
    3 to 3, 4 to 3, 5 to 3,
  )
  banner.forEach { (c, r) -> px(c, r, t.flagColor) }
  for (r in 1..6) px(2, r, t.flagPoleColor)
  px(1, 6, t.flagBaseColor)
  px(3, 6, t.flagBaseColor)
}

private fun DrawScope.drawCrtPixelMine(
  topLeft: Offset,
  s: Float,
  t: BoardTextureSpec,
) {
  val unit = s / 8f
  fun px(col: Int, row: Int, color: Color) {
    drawRect(
      color = color,
      topLeft = Offset(topLeft.x + col * unit + 0.5f, topLeft.y + row * unit + 0.5f),
      size = Size(unit - 1f, unit - 1f),
    )
  }
  // 8-bit chunky pixel mine (cross + core + inner amber pixel)
  val body = listOf(
    3 to 1, 4 to 1,
    2 to 2, 3 to 2, 4 to 2, 5 to 2,
    1 to 3, 2 to 3, 3 to 3, 4 to 3, 5 to 3, 6 to 3,
    1 to 4, 2 to 4, 3 to 4, 4 to 4, 5 to 4, 6 to 4,
    2 to 5, 3 to 5, 4 to 5, 5 to 5,
    3 to 6, 4 to 6,
  )
  body.forEach { (c, r) -> px(c, r, t.mineBodyColor) }
  px(3, 3, t.mineAccentColor)
  px(1, 1, t.mineBodyColor)
  px(6, 1, t.mineBodyColor)
  px(1, 6, t.mineBodyColor)
  px(6, 6, t.mineBodyColor)
}
