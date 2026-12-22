package com.example.game.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared geometry math for odd-r offset pointy-top hexagonal grids.
 * Keeps rendering, touch hit-testing, and explosion burst centers perfectly aligned.
 */
internal object HexLayout {
  private val SQRT3 = sqrt(3f)

  fun radiusForWidth(hexWidth: Float): Float = hexWidth / SQRT3

  fun rowStepForWidth(hexWidth: Float): Float = 1.5f * radiusForWidth(hexWidth)

  fun totalWidth(cols: Int, hexWidth: Float): Float = (cols + 0.5f) * hexWidth

  fun totalHeight(rows: Int, hexWidth: Float): Float {
    if (rows <= 0) return 0f
    val r = radiusForWidth(hexWidth)
    return (rows - 1) * (1.5f * r) + 2f * r
  }

  fun fitHexWidth(containerW: Float, containerH: Float, rows: Int, cols: Int, minHexWidth: Float): Float {
    val wLimit = containerW / (cols + 0.5f)
    val hFactor = ((rows - 1) * 1.5f + 2f) / SQRT3
    val hLimit = containerH / hFactor.coerceAtLeast(1f)
    return max(min(wLimit, hLimit), minHexWidth)
  }

  fun centerOf(origin: Offset, hexWidth: Float, row: Int, col: Int): Offset {
    val r = radiusForWidth(hexWidth)
    val xOffset = if ((row and 1) == 1) hexWidth * 0.5f else 0f
    val cx = origin.x + (col + 0.5f) * hexWidth + xOffset
    val cy = origin.y + r + row * (1.5f * r)
    return Offset(cx, cy)
  }

  fun hexPath(center: Offset, radius: Float): Path {
    return Path().apply {
      for (i in 0 until 6) {
        val angle = (PI / 180.0) * (60.0 * i - 30.0)
        val x = center.x + radius * cos(angle).toFloat()
        val y = center.y + radius * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
      }
      close()
    }
  }

  /**
   * Exact nearest-center hit test for odd-r pointy-top hexagons.
   */
  fun hitTest(pos: Offset, origin: Offset, hexWidth: Float, rows: Int, cols: Int): Int {
    if (hexWidth <= 0f || rows <= 0 || cols <= 0) return -1
    val r = radiusForWidth(hexWidth)
    val rowStep = 1.5f * r
    val approxRow = ((pos.y - origin.y - r) / rowStep).toInt()
    var bestIdx = -1
    var bestDistSq = r * r * 1.02f

    for (row in (approxRow - 1)..(approxRow + 1)) {
      if (row !in 0 until rows) continue
      val xShift = if ((row and 1) == 1) hexWidth * 0.5f else 0f
      val approxCol = ((pos.x - origin.x - xShift) / hexWidth).toInt()
      for (col in (approxCol - 1)..(approxCol + 1)) {
        if (col !in 0 until cols) continue
        val c = centerOf(origin, hexWidth, row, col)
        val dx = pos.x - c.x
        val dy = pos.y - c.y
        val dSq = dx * dx + dy * dy
        if (dSq < bestDistSq) {
          bestDistSq = dSq
          bestIdx = row * cols + col
        }
      }
    }
    return bestIdx
  }
}
