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
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.HintKind
import com.example.game.texture.BoardTextureId
import com.example.game.texture.BoardTextureSpec
import com.example.game.texture.TilePattern
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
    } else if (cell.adjacentMines > 0) {
      drawNumberGlyph(
        text = cell.adjacentMines.toString(),
        topLeft = topLeft,
        tileSize = tileSize,
        color = texture.numberColor(cell.adjacentMines),
        paint = numberPaint,
        typeface = numberTypeface,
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
      cell.mark == CellMark.FLAG -> drawFlagGlyph(topLeft, tileSize, texture)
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

private fun DrawScope.drawNumberGlyph(
  text: String,
  topLeft: Offset,
  tileSize: Float,
  color: Color,
  paint: Paint,
  typeface: Typeface,
) {
  paint.color = color.toArgb()
  paint.textSize = tileSize * 0.62f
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
