package com.example.game.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.game.model.BuildingType
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.FactionIds
import com.example.game.model.HintKind
import com.example.game.texture.BoardTextureId
import com.example.game.texture.BoardTextureSpec
import com.example.game.texture.TilePattern
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class TerritoryTileOverlay(
  val ownerId: Int,
  val building: BuildingType,
  val isCrater: Boolean,
  val isRadarMarked: Boolean,
  val borderTop: Boolean,
  val borderBottom: Boolean,
  val borderLeft: Boolean,
  val borderRight: Boolean,
  val isSafeExpand: Boolean = false,
)

internal fun DrawScope.drawBevelBox(
  topLeft: Offset,
  size: Size,
  fill: Color,
  highlight: Color,
  shadow: Color,
  thickness: Float,
  sunken: Boolean = false,
) {
  drawRect(color = fill, topLeft = topLeft, size = size)
  val topCol = if (sunken) shadow else highlight
  val botCol = if (sunken) highlight else shadow
  val t = thickness.coerceAtLeast(1f)

  val topPath = Path().apply {
    moveTo(topLeft.x, topLeft.y)
    lineTo(topLeft.x + size.width, topLeft.y)
    lineTo(topLeft.x + size.width - t, topLeft.y + t)
    lineTo(topLeft.x + t, topLeft.y + t)
    lineTo(topLeft.x + t, topLeft.y + size.height - t)
    lineTo(topLeft.x, topLeft.y + size.height)
    close()
  }
  val botPath = Path().apply {
    moveTo(topLeft.x + size.width, topLeft.y)
    lineTo(topLeft.x + size.width, topLeft.y + size.height)
    lineTo(topLeft.x, topLeft.y + size.height)
    lineTo(topLeft.x + t, topLeft.y + size.height - t)
    lineTo(topLeft.x + size.width - t, topLeft.y + size.height - t)
    lineTo(topLeft.x + size.width - t, topLeft.y + t)
    close()
  }
  drawPath(path = topPath, color = topCol)
  drawPath(path = botPath, color = botCol)
}

internal fun DrawScope.drawMinesweeperTile(
  cell: Cell,
  row: Int,
  col: Int,
  topLeft: Offset,
  tileSize: Float,
  texture: BoardTextureSpec,
  isPressed: Boolean,
  isChordHighlight: Boolean,
  isFogged: Boolean,
  hintKind: HintKind?,
  numberPaint: Paint,
  numberTypeface: Typeface,
  territory: TerritoryTileOverlay? = null,
  showLiarReveal: Boolean = false,
  isSeismicChanged: Boolean = false,
) {
  val alt = (row + col) % 2 == 1
  val size = Size(tileSize, tileSize)
  val pad = (tileSize * 0.06f).coerceAtLeast(0.8f)

  if (cell.isRevealed) {
    val bg = when {
      cell.isExploded -> texture.explodedBg
      alt -> texture.revealedFillAlt
      else -> texture.revealedFill
    }
    drawRect(color = bg, topLeft = topLeft, size = size)

    if (territory != null && territory.ownerId != FactionIds.NEUTRAL) {
      val fColor = territoryFactionColor(territory.ownerId)
      drawRect(color = fColor.copy(alpha = 0.14f), topLeft = topLeft, size = size)
      drawTerritoryBorders(topLeft, tileSize, fColor, territory)
      if (tileSize >= 18f) {
        drawTerritoryCornerGlyph(topLeft, tileSize, fColor, territory.ownerId)
      }
      if (territory.building != BuildingType.NONE) {
        drawBuildingEmblem(
          topLeft = topLeft,
          tileSize = tileSize,
          type = territory.building,
          color = fColor,
          hasNumber = cell.adjacentMines > 0,
        )
      }
    }

    // Blueprint subtle drafting ticks inside revealed tiles
    if (texture.pattern == TilePattern.BLUEPRINT_HATCH) {
      val cx = topLeft.x + tileSize * 0.5f
      val cy = topLeft.y + tileSize * 0.5f
      val tick = tileSize * 0.06f
      drawLine(texture.revealedGridLine, Offset(cx - tick, cy), Offset(cx + tick, cy), 1f)
      drawLine(texture.revealedGridLine, Offset(cx, cy - tick), Offset(cx, cy + tick), 1f)
    }

    // Crisp grid border
    drawRect(
      color = texture.revealedGridLine,
      topLeft = topLeft,
      size = size,
      style = Stroke(width = (tileSize * 0.03f).coerceIn(1f, 2.2f)),
    )

    if (cell.isMine) {
      drawMineGlyph(topLeft, tileSize, texture, exploded = cell.isExploded)
      if (cell.effectiveMineCount > 1) {
        drawStackCountBadge(topLeft, tileSize, cell.effectiveMineCount, texture.explodedBg, Color.White, numberPaint, numberTypeface)
      }
    } else if (cell.displayClue > 0) {
      drawNumberGlyph(
        text = cell.displayClue.toString(),
        topLeft = topLeft,
        tileSize = tileSize,
        color = texture.numberColor(cell.displayClue),
        paint = numberPaint,
        typeface = numberTypeface,
      )
      if (showLiarReveal && cell.isLiarClue) {
        val badgeR = (tileSize * 0.14f).coerceIn(3f, 7f)
        val bx = topLeft.x + tileSize - badgeR - (tileSize * 0.08f).coerceAtLeast(1.5f)
        val by = topLeft.y + badgeR + (tileSize * 0.08f).coerceAtLeast(1.5f)
        drawCircle(color = texture.wrongFlagColor, radius = badgeR, center = Offset(bx, by))
        drawLine(
          color = Color.White,
          start = Offset(bx - badgeR * 0.45f, by),
          end = Offset(bx + badgeR * 0.45f, by),
          strokeWidth = (badgeR * 0.3f).coerceAtLeast(1.1f),
          cap = StrokeCap.Round,
        )
        drawLine(
          color = Color.White,
          start = Offset(bx, by - badgeR * 0.45f),
          end = Offset(bx, by + badgeR * 0.45f),
          strokeWidth = (badgeR * 0.3f).coerceAtLeast(1.1f),
          cap = StrokeCap.Round,
        )
      }
    }
    if (isSeismicChanged) {
      val marker = (tileSize * 0.24f).coerceIn(4.5f, 11f)
      val tri = Path().apply {
        moveTo(topLeft.x + tileSize - marker, topLeft.y)
        lineTo(topLeft.x + tileSize, topLeft.y)
        lineTo(topLeft.x + tileSize, topLeft.y + marker)
        close()
      }
      drawPath(path = tri, color = Color(0xFFE3B341))
      drawRect(
        color = Color(0xFFE3B341).copy(alpha = 0.85f),
        topLeft = Offset(topLeft.x + 1f, topLeft.y + 1f),
        size = Size((tileSize - 2f).coerceAtLeast(1f), (tileSize - 2f).coerceAtLeast(1f)),
        style = Stroke(width = (tileSize * 0.06f).coerceIn(1.4f, 2.8f)),
      )
    }
  } else {
    // Unrevealed / Defused / Flagged tile
    val baseFill = when {
      cell.isDefused -> texture.defusedBg
      isPressed || isChordHighlight -> texture.pressedFill
      alt -> texture.unrevealedFillAlt
      else -> texture.unrevealedFill
    }

    when (texture.pattern) {
      TilePattern.BEVEL_3D -> {
        if (isPressed || isChordHighlight) {
          drawRect(color = baseFill, topLeft = topLeft, size = size)
          drawRect(
            color = texture.revealedGridLine,
            topLeft = topLeft,
            size = size,
            style = Stroke(width = 1.2f),
          )
        } else {
          drawBevelBox(
            topLeft = topLeft,
            size = size,
            fill = baseFill,
            highlight = texture.unrevealedHighlight,
            shadow = texture.unrevealedShadow,
            thickness = (tileSize * 0.115f).coerceIn(1.5f, 5.5f),
            sunken = false,
          )
        }
      }
      TilePattern.TONAL_FLAT -> {
        val innerPos = Offset(topLeft.x + pad, topLeft.y + pad)
        val innerSize = Size(tileSize - pad * 2f, tileSize - pad * 2f)
        val radius = CornerRadius(tileSize * 0.14f, tileSize * 0.14f)
        drawRoundRect(
          color = baseFill,
          topLeft = innerPos,
          size = innerSize,
          cornerRadius = radius,
        )
        drawRoundRect(
          color = texture.unrevealedHighlight,
          topLeft = innerPos,
          size = innerSize,
          cornerRadius = radius,
          style = Stroke(width = (tileSize * 0.03f).coerceIn(1f, 1.8f)),
        )
      }
      TilePattern.BLUEPRINT_HATCH -> {
        val inset = Offset(topLeft.x + 1f, topLeft.y + 1f)
        val insetSize = Size(tileSize - 2f, tileSize - 2f)
        drawRect(color = baseFill, topLeft = inset, size = insetSize)
        // Diagonal drafting hatch lines
        val step = (tileSize * 0.28f).coerceAtLeast(5f)
        val strokeW = (tileSize * 0.028f).coerceIn(0.8f, 1.4f)
        drawLine(
          color = texture.unrevealedDetail,
          start = Offset(inset.x, inset.y + step),
          end = Offset(inset.x + step, inset.y),
          strokeWidth = strokeW,
        )
        drawLine(
          color = texture.unrevealedDetail,
          start = Offset(inset.x, inset.y + insetSize.height),
          end = Offset(inset.x + insetSize.width, inset.y),
          strokeWidth = strokeW,
        )
        drawLine(
          color = texture.unrevealedDetail,
          start = Offset(inset.x + insetSize.width - step, inset.y + insetSize.height),
          end = Offset(inset.x + insetSize.width, inset.y + insetSize.height - step),
          strokeWidth = strokeW,
        )
        drawRect(
          color = texture.unrevealedHighlight.copy(alpha = 0.55f),
          topLeft = inset,
          size = insetSize,
          style = Stroke(width = 1.2f),
        )
      }
      TilePattern.WOOD_GRAIN -> {
        val m = (tileSize * 0.05f).coerceAtLeast(0.8f)
        val lip = (tileSize * 0.055f).coerceAtLeast(1.2f)
        val innerPos = Offset(topLeft.x + m, topLeft.y + m)
        val innerSize = Size(tileSize - m * 2f, tileSize - m * 2f - lip * 0.55f)
        val radius = CornerRadius(tileSize * 0.10f, tileSize * 0.10f)

        // Bottom plank thickness shadow lip
        drawRoundRect(
          color = texture.unrevealedShadow,
          topLeft = Offset(innerPos.x, innerPos.y + lip),
          size = innerSize,
          cornerRadius = radius,
        )
        // Main oak plank face
        drawRoundRect(
          color = baseFill,
          topLeft = innerPos,
          size = innerSize,
          cornerRadius = radius,
        )
        // Horizontal wood grain lines
        val seed = (row * 17 + col * 31)
        val gShift = (seed % 5) * 0.03f
        val gy1 = innerPos.y + innerSize.height * (0.28f + gShift)
        val gy2 = innerPos.y + innerSize.height * (0.56f - gShift * 0.5f)
        val gy3 = innerPos.y + innerSize.height * (0.80f - gShift * 0.3f)
        val grainStroke = (tileSize * 0.025f).coerceIn(0.8f, 1.4f)
        drawLine(
          color = texture.unrevealedDetail,
          start = Offset(innerPos.x + innerSize.width * 0.10f, gy1),
          end = Offset(innerPos.x + innerSize.width * 0.90f, gy1 + innerSize.height * 0.025f),
          strokeWidth = grainStroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = texture.unrevealedDetail,
          start = Offset(innerPos.x + innerSize.width * 0.14f, gy2),
          end = Offset(innerPos.x + innerSize.width * 0.86f, gy2 - innerSize.height * 0.02f),
          strokeWidth = grainStroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = texture.unrevealedDetail.copy(alpha = 0.25f),
          start = Offset(innerPos.x + innerSize.width * 0.18f, gy3),
          end = Offset(innerPos.x + innerSize.width * 0.84f, gy3 + innerSize.height * 0.015f),
          strokeWidth = grainStroke,
          cap = StrokeCap.Round,
        )
        // Subtle deterministic wood knot oval
        if ((row * 3 + col * 5) % 3 == 0) {
          val kx = innerPos.x + innerSize.width * (0.32f + (seed % 3) * 0.18f)
          val ky = innerPos.y + innerSize.height * (0.38f + ((row + col) % 2) * 0.28f)
          drawOval(
            color = texture.unrevealedDetail.copy(alpha = 0.38f),
            topLeft = Offset(kx - tileSize * 0.08f, ky - tileSize * 0.04f),
            size = Size(tileSize * 0.16f, tileSize * 0.08f),
            style = Stroke(width = grainStroke),
          )
        }
        // Top highlight edge
        drawLine(
          color = texture.unrevealedHighlight.copy(alpha = 0.85f),
          start = Offset(innerPos.x + tileSize * 0.10f, innerPos.y + 1f),
          end = Offset(innerPos.x + innerSize.width - tileSize * 0.10f, innerPos.y + 1f),
          strokeWidth = (tileSize * 0.03f).coerceIn(1f, 1.8f),
          cap = StrokeCap.Round,
        )
      }
      TilePattern.STONE_CHECKER -> {
        val m = (tileSize * 0.06f).coerceAtLeast(0.8f)
        val lip = (tileSize * 0.055f).coerceAtLeast(1.2f)
        val innerPos = Offset(topLeft.x + m, topLeft.y + m)
        val innerSize = Size(tileSize - m * 2f, tileSize - m * 2f - lip * 0.55f)
        val radius = CornerRadius(tileSize * 0.20f, tileSize * 0.20f)

        // Bottom stone thickness shadow lip
        drawRoundRect(
          color = texture.unrevealedShadow,
          topLeft = Offset(innerPos.x + lip * 0.22f, innerPos.y + lip),
          size = innerSize,
          cornerRadius = radius,
        )
        // Sandstone slab face
        drawRoundRect(
          color = baseFill,
          topLeft = innerPos,
          size = innerSize,
          cornerRadius = radius,
        )
        // Subtle sunlit top-left sheen dot & mineral speckles
        drawCircle(
          color = Color.White.copy(alpha = 0.16f),
          radius = innerSize.minDimension * 0.26f,
          center = Offset(innerPos.x + innerSize.width * 0.32f, innerPos.y + innerSize.height * 0.28f),
        )
        val speckR = (tileSize * 0.028f).coerceIn(0.9f, 1.8f)
        val sx = ((row * 13 + col * 29) % 5) * 0.06f
        drawCircle(
          color = Color.White.copy(alpha = 0.20f),
          radius = speckR,
          center = Offset(innerPos.x + innerSize.width * (0.68f - sx * 0.4f), innerPos.y + innerSize.height * 0.70f),
        )
        drawCircle(
          color = texture.unrevealedShadow.copy(alpha = 0.35f),
          radius = speckR * 0.85f,
          center = Offset(innerPos.x + innerSize.width * (0.28f + sx), innerPos.y + innerSize.height * 0.74f),
        )
        drawCircle(
          color = Color.White.copy(alpha = 0.16f),
          radius = speckR * 0.75f,
          center = Offset(innerPos.x + innerSize.width * (0.74f - sx * 0.3f), innerPos.y + innerSize.height * 0.28f),
        )
        // Thin stone rim highlight
        drawRoundRect(
          color = texture.unrevealedHighlight,
          topLeft = innerPos,
          size = innerSize,
          cornerRadius = radius,
          style = Stroke(width = (tileSize * 0.028f).coerceIn(1f, 1.6f)),
        )
      }
      TilePattern.CRT_SCANLINE -> {
        val inset = Offset(topLeft.x + 1f, topLeft.y + 1f)
        val insetSize = Size(tileSize - 2f, tileSize - 2f)
        drawRect(color = baseFill, topLeft = inset, size = insetSize)
        var y = inset.y + tileSize * 0.22f
        val endY = inset.y + insetSize.height - 2f
        val stepY = (tileSize * 0.18f).coerceAtLeast(3.5f)
        while (y < endY) {
          drawLine(
            color = texture.unrevealedDetail,
            start = Offset(inset.x + 2f, y),
            end = Offset(inset.x + insetSize.width - 2f, y),
            strokeWidth = 1f,
          )
          y += stepY
        }
        drawRect(
          color = texture.unrevealedHighlight,
          topLeft = inset,
          size = insetSize,
          style = Stroke(width = 1.2f),
        )
      }
    }

    if (isChordHighlight) {
      drawRect(color = texture.highlightChordFill, topLeft = topLeft, size = size)
    }

    when {
      cell.isDefused -> {
        drawMineGlyph(topLeft, tileSize, texture, exploded = false)
        drawShieldSlash(topLeft, tileSize, texture.flagPoleColor)
      }
      cell.isWrongFlag -> {
        val isLightBg = texture.id == BoardTextureId.CLASSIC ||
          texture.id == BoardTextureId.WOOD ||
          texture.id == BoardTextureId.PAPER
        drawRect(
          color = texture.revealedFill,
          topLeft = topLeft,
          size = size,
        )
        drawRect(
          color = texture.wrongFlagColor.copy(alpha = 0.25f),
          topLeft = topLeft,
          size = size,
        )
        drawRect(
          color = texture.revealedGridLine,
          topLeft = topLeft,
          size = size,
          style = Stroke(width = (tileSize * 0.03f).coerceIn(1f, 2.2f)),
        )
        drawFlagGlyph(topLeft, tileSize, texture)
        drawCrossX(topLeft, tileSize, texture.wrongFlagColor, isLightBg = isLightBg)
      }
      cell.mark == CellMark.FLAG -> {
        drawFlagGlyph(topLeft, tileSize, texture)
        if (cell.effectiveFlagCount > 1) {
          drawStackCountBadge(topLeft, tileSize, cell.effectiveFlagCount, texture.flagColor, Color.White, numberPaint, numberTypeface)
        }
      }
      cell.mark == CellMark.QUESTION -> drawNumberGlyph(
        text = "?",
        topLeft = topLeft,
        tileSize = tileSize,
        color = texture.questionColor,
        paint = numberPaint,
        typeface = numberTypeface,
      )
    }

    if (isFogged && !cell.isDefused && cell.mark == CellMark.NONE) {
      drawRect(color = texture.fogOverlay, topLeft = topLeft, size = size)
    }

    if (territory != null) {
      if (territory.isCrater) {
        drawCraterScars(topLeft, tileSize, texture.wrongFlagColor.copy(alpha = 0.55f))
      }
      if (territory.isRadarMarked && cell.mark != CellMark.FLAG) {
        drawRadarMarker(topLeft, tileSize, texture.hintMineStroke)
      } else if (territory.isSafeExpand && cell.mark == CellMark.NONE && !cell.isDefused) {
        val cx = topLeft.x + tileSize * 0.5f
        val cy = topLeft.y + tileSize * 0.5f
        val dotR = (tileSize * 0.13f).coerceIn(2.2f, 5.2f)
        drawCircle(color = texture.hintSafeStroke.copy(alpha = 0.85f), radius = dotR, center = Offset(cx, cy))
      }
    }
  }

  // Guaranteed logic hint outline
  if (hintKind != null) {
    val hintColor = if (hintKind == HintKind.SAFE) texture.hintSafeStroke else texture.hintMineStroke
    val strokeW = (tileSize * 0.11f).coerceIn(2.5f, 5.5f)
    drawRect(
      color = hintColor,
      topLeft = Offset(topLeft.x + strokeW * 0.5f, topLeft.y + strokeW * 0.5f),
      size = Size(tileSize - strokeW, tileSize - strokeW),
      style = Stroke(width = strokeW),
    )
  }
}

private fun DrawScope.drawTerritoryBorders(
  topLeft: Offset,
  tileSize: Float,
  color: Color,
  overlay: TerritoryTileOverlay,
) {
  val sw = (tileSize * 0.10f).coerceIn(2f, 4.2f)
  val x0 = topLeft.x
  val y0 = topLeft.y
  val x1 = x0 + tileSize
  val y1 = y0 + tileSize
  if (overlay.borderTop) drawLine(color, Offset(x0, y0 + sw * 0.5f), Offset(x1, y0 + sw * 0.5f), sw)
  if (overlay.borderBottom) drawLine(color, Offset(x0, y1 - sw * 0.5f), Offset(x1, y1 - sw * 0.5f), sw)
  if (overlay.borderLeft) drawLine(color, Offset(x0 + sw * 0.5f, y0), Offset(x0 + sw * 0.5f, y1), sw)
  if (overlay.borderRight) drawLine(color, Offset(x1 - sw * 0.5f, y0), Offset(x1 - sw * 0.5f, y1), sw)
}

private fun DrawScope.drawTerritoryCornerGlyph(
  topLeft: Offset,
  tileSize: Float,
  color: Color,
  factionId: Int,
) {
  val s = (tileSize * 0.16f).coerceIn(3f, 6.5f)
  val cx = topLeft.x + tileSize * 0.15f
  val cy = topLeft.y + tileSize * 0.15f
  when (factionId) {
    FactionIds.PLAYER -> drawCircle(color = color, radius = s * 0.45f, center = Offset(cx, cy))
    FactionIds.BOT_1 -> {
      val p = Path().apply {
        moveTo(cx, cy - s * 0.5f)
        lineTo(cx + s * 0.5f, cy + s * 0.45f)
        lineTo(cx - s * 0.5f, cy + s * 0.45f)
        close()
      }
      drawPath(p, color = color)
    }
    FactionIds.BOT_2 -> drawRect(color, Offset(cx - s * 0.42f, cy - s * 0.42f), Size(s * 0.84f, s * 0.84f))
    else -> {
      val p = Path().apply {
        moveTo(cx, cy - s * 0.5f)
        lineTo(cx + s * 0.5f, cy)
        lineTo(cx, cy + s * 0.5f)
        lineTo(cx - s * 0.5f, cy)
        close()
      }
      drawPath(p, color = color)
    }
  }
}

private fun DrawScope.drawBuildingEmblem(
  topLeft: Offset,
  tileSize: Float,
  type: BuildingType,
  color: Color,
  hasNumber: Boolean,
) {
  val scale = if (hasNumber) 0.46f else 0.76f
  val sz = tileSize * scale
  val cx = if (hasNumber) topLeft.x + tileSize * 0.74f else topLeft.x + tileSize * 0.5f
  val cy = if (hasNumber) topLeft.y + tileSize * 0.27f else topLeft.y + tileSize * 0.52f
  val fill = color.copy(alpha = if (hasNumber) 0.95f else 0.88f)
  when (type) {
    BuildingType.HOUSE -> {
      val roof = Path().apply {
        moveTo(cx, cy - sz * 0.42f)
        lineTo(cx + sz * 0.42f, cy - sz * 0.02f)
        lineTo(cx - sz * 0.42f, cy - sz * 0.02f)
        close()
      }
      drawPath(roof, fill)
      drawRect(fill, Offset(cx - sz * 0.28f, cy - sz * 0.04f), Size(sz * 0.56f, sz * 0.40f))
    }
    BuildingType.INDUSTRY -> {
      drawRect(fill, Offset(cx - sz * 0.36f, cy - sz * 0.08f), Size(sz * 0.24f, sz * 0.44f))
      drawRect(fill, Offset(cx - sz * 0.06f, cy - sz * 0.26f), Size(sz * 0.24f, sz * 0.62f))
      drawRect(fill, Offset(cx + sz * 0.24f, cy - sz * 0.40f), Size(sz * 0.16f, sz * 0.76f))
    }
    BuildingType.FACTORY -> {
      val sw = (sz * 0.12f).coerceAtLeast(1.4f)
      drawCircle(fill, radius = sz * 0.34f, center = Offset(cx, cy), style = Stroke(width = sw))
      drawCircle(fill, radius = sz * 0.14f, center = Offset(cx, cy))
      drawLine(fill, Offset(cx, cy), Offset(cx + sz * 0.28f, cy - sz * 0.24f), strokeWidth = sw, cap = StrokeCap.Round)
    }
    BuildingType.NONE -> Unit
  }
}

private fun DrawScope.drawCraterScars(topLeft: Offset, tileSize: Float, color: Color) {
  val cx = topLeft.x + tileSize * 0.5f
  val cy = topLeft.y + tileSize * 0.5f
  val r = tileSize * 0.28f
  val sw = (tileSize * 0.05f).coerceAtLeast(1f)
  drawCircle(color = color.copy(alpha = 0.28f), radius = r, center = Offset(cx, cy))
  drawLine(color, Offset(cx - r * 0.7f, cy - r * 0.4f), Offset(cx + r * 0.6f, cy + r * 0.5f), sw, StrokeCap.Round)
  drawLine(color, Offset(cx + r * 0.5f, cy - r * 0.6f), Offset(cx - r * 0.5f, cy + r * 0.4f), sw, StrokeCap.Round)
}

private fun DrawScope.drawRadarMarker(topLeft: Offset, tileSize: Float, color: Color) {
  val cx = topLeft.x + tileSize * 0.5f
  val cy = topLeft.y + tileSize * 0.5f
  val r = tileSize * 0.31f
  val sw = (tileSize * 0.075f).coerceIn(1.5f, 3f)
  val tickOuter = r * 1.28f
  val tickInner = r * 0.72f
  drawCircle(color = color.copy(alpha = 0.16f), radius = r * 1.05f, center = Offset(cx, cy))
  drawCircle(color = color, radius = r, center = Offset(cx, cy), style = Stroke(width = sw))
  drawCircle(color = color, radius = r * 0.26f, center = Offset(cx, cy))
  drawLine(color, Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), sw, StrokeCap.Round)
  drawLine(color, Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), sw, StrokeCap.Round)
  drawLine(color, Offset(cx, cy - tickOuter), Offset(cx, cy - tickInner), sw, StrokeCap.Round)
  drawLine(color, Offset(cx, cy + tickInner), Offset(cx, cy + tickOuter), sw, StrokeCap.Round)
}


private fun DrawScope.drawCrossX(
  topLeft: Offset,
  tileSize: Float,
  color: Color,
  isLightBg: Boolean,
) {
  val inset = tileSize * 0.14f
  val sw = (tileSize * 0.13f).coerceAtLeast(2.6f)
  val backingSw = sw + (tileSize * 0.09f).coerceAtLeast(2f)
  val backingColor = if (isLightBg) Color(0xF2101010) else Color(0xF2FFFFFF)
  val p1 = Offset(topLeft.x + inset, topLeft.y + inset)
  val p2 = Offset(topLeft.x + tileSize - inset, topLeft.y + tileSize - inset)
  val p3 = Offset(topLeft.x + tileSize - inset, topLeft.y + inset)
  val p4 = Offset(topLeft.x + inset, topLeft.y + tileSize - inset)
  drawLine(backingColor, p1, p2, backingSw, StrokeCap.Round)
  drawLine(backingColor, p3, p4, backingSw, StrokeCap.Round)
  drawLine(color, p1, p2, sw, StrokeCap.Round)
  drawLine(color, p3, p4, sw, StrokeCap.Round)
}

private fun DrawScope.drawShieldSlash(
  topLeft: Offset,
  tileSize: Float,
  color: Color,
) {
  val inset = tileSize * 0.18f
  drawCircle(
    color = color,
    radius = tileSize * 0.36f,
    center = Offset(topLeft.x + tileSize * 0.5f, topLeft.y + tileSize * 0.5f),
    style = Stroke(width = (tileSize * 0.06f).coerceAtLeast(1.5f)),
  )
  drawLine(
    color = color,
    start = Offset(topLeft.x + inset, topLeft.y + tileSize - inset),
    end = Offset(topLeft.x + tileSize - inset, topLeft.y + inset),
    strokeWidth = (tileSize * 0.06f).coerceAtLeast(1.5f),
    cap = StrokeCap.Round,
  )
}

internal fun DrawScope.drawHexTile(
  cell: Cell,
  center: Offset,
  hexWidth: Float,
  texture: BoardTextureSpec,
  isPressed: Boolean,
  isChordHighlight: Boolean,
  hintKind: HintKind?,
  numberPaint: Paint,
  numberTypeface: Typeface,
) {
  val outerR = HexLayout.radiusForWidth(hexWidth)
  val gap = (hexWidth * 0.045f).coerceIn(1f, 2.6f)
  val innerR = (outerR - gap).coerceAtLeast(3f)
  val path = HexLayout.hexPath(center, innerR)
  val glyphSize = hexWidth * 0.78f
  val glyphTopLeft = Offset(center.x - glyphSize * 0.5f, center.y - glyphSize * 0.5f)

  if (cell.isRevealed) {
    val bg = if (cell.isExploded) texture.explodedBg else texture.revealedFill
    drawPath(path = path, color = bg)
    drawPath(
      path = path,
      color = texture.revealedGridLine,
      style = Stroke(width = (hexWidth * 0.032f).coerceIn(1f, 2.2f)),
    )
    if (cell.isMine) {
      drawMineGlyph(glyphTopLeft, glyphSize, texture, exploded = cell.isExploded)
    } else if (cell.displayClue > 0) {
      drawNumberGlyph(
        text = cell.displayClue.toString(),
        topLeft = glyphTopLeft,
        tileSize = glyphSize,
        color = texture.numberColor(cell.displayClue),
        paint = numberPaint,
        typeface = numberTypeface,
      )
    }
  } else {
    val fill = when {
      cell.isDefused -> texture.defusedBg
      isPressed || isChordHighlight -> texture.pressedFill
      else -> texture.unrevealedFill
    }
    val shadowPath = HexLayout.hexPath(Offset(center.x, center.y + gap * 0.55f), innerR)
    drawPath(path = shadowPath, color = texture.unrevealedShadow.copy(alpha = 0.7f))
    drawPath(path = path, color = fill)
    drawPath(
      path = path,
      color = texture.unrevealedHighlight.copy(alpha = 0.8f),
      style = Stroke(width = (hexWidth * 0.04f).coerceIn(1.1f, 2.4f)),
    )

    if (isChordHighlight) {
      drawPath(path = path, color = texture.highlightChordFill)
    }

    when {
      cell.isDefused -> {
        drawMineGlyph(glyphTopLeft, glyphSize, texture, exploded = false)
        drawShieldSlash(glyphTopLeft, glyphSize, texture.flagPoleColor)
      }
      cell.isWrongFlag -> {
        val isLightBg = texture.id == BoardTextureId.CLASSIC ||
          texture.id == BoardTextureId.WOOD ||
          texture.id == BoardTextureId.PAPER
        drawPath(path = path, color = texture.wrongFlagColor.copy(alpha = 0.25f))
        drawFlagGlyph(glyphTopLeft, glyphSize, texture)
        drawCrossX(glyphTopLeft, glyphSize, texture.wrongFlagColor, isLightBg = isLightBg)
      }
      cell.mark == CellMark.FLAG -> drawFlagGlyph(glyphTopLeft, glyphSize, texture)
      cell.mark == CellMark.QUESTION -> drawNumberGlyph(
        text = "?",
        topLeft = glyphTopLeft,
        tileSize = glyphSize,
        color = texture.questionColor,
        paint = numberPaint,
        typeface = numberTypeface,
      )
    }
  }

  if (hintKind != null) {
    val hintColor = if (hintKind == HintKind.SAFE) texture.hintSafeStroke else texture.hintMineStroke
    drawPath(
      path = HexLayout.hexPath(center, (innerR - 1.5f).coerceAtLeast(2f)),
      color = hintColor,
      style = Stroke(width = (hexWidth * 0.09f).coerceIn(2.2f, 4.8f)),
    )
  }
}

private fun DrawScope.drawStackCountBadge(
  topLeft: Offset,
  tileSize: Float,
  count: Int,
  badgeBg: Color,
  textColor: Color,
  paint: Paint,
  typeface: Typeface,
) {
  val r = (tileSize * 0.22f).coerceAtLeast(5.5f)
  val cx = topLeft.x + tileSize - r * 0.92f
  val cy = topLeft.y + tileSize - r * 0.92f
  drawCircle(color = badgeBg, radius = r, center = Offset(cx, cy))
  drawCircle(color = textColor.copy(alpha = 0.9f), radius = r, center = Offset(cx, cy), style = Stroke(width = 1.2f))
  paint.color = textColor.toArgb()
  paint.textSize = r * 1.4f
  paint.typeface = typeface
  paint.textAlign = Paint.Align.CENTER
  paint.isAntiAlias = true
  val fm = paint.fontMetrics
  val y = cy - (fm.ascent + fm.descent) * 0.5f
  drawIntoCanvas { canvas ->
    canvas.nativeCanvas.drawText(count.toString(), cx, y, paint)
  }
}

private fun DrawScope.drawNumberGlyph(
  text: String,
  topLeft: Offset,
  tileSize: Float,
  color: Color,
  paint: Paint,
  typeface: Typeface,
) {
  paint.color = color.toArgb()
  paint.textSize = if (text.length >= 2) tileSize * 0.48f else tileSize * 0.62f
  paint.typeface = typeface
  paint.textAlign = Paint.Align.CENTER
  paint.isAntiAlias = true
  val fm = paint.fontMetrics
  val x = topLeft.x + tileSize * 0.5f
  val y = topLeft.y + tileSize * 0.5f - (fm.ascent + fm.descent) * 0.5f
  drawIntoCanvas { canvas ->
    canvas.nativeCanvas.drawText(text, x, y, paint)
  }
}
