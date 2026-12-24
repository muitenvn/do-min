package com.example.game.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.game.engine.Hex6Topology
import com.example.game.engine.Knight8Topology
import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.Square8Topology
import com.example.game.model.CellMark
import com.example.game.model.BuildingType
import com.example.game.model.FactionIds
import com.example.game.model.GameMode
import com.example.game.model.GameState
import com.example.game.model.SeismicState
import com.example.game.model.TerritoryState
import com.example.game.texture.BoardTextureSpec
import com.example.ui.theme.ShellAccent
import com.example.ui.theme.ShellWarning
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class BoardViewportController {
  var scale by mutableFloatStateOf(1f)
  var offsetX by mutableFloatStateOf(0f)
  var offsetY by mutableFloatStateOf(0f)

  fun reset() {
    scale = 1f
    offsetX = 0f
    offsetY = 0f
  }

  fun zoomBy(factor: Float) {
    scale = (scale * factor).coerceIn(1f, 3.2f)
    if (scale <= 1.01f) {
      offsetX = 0f
      offsetY = 0f
    }
  }
}

@Composable
fun MinesweeperBoardView(
  state: GameState,
  texture: BoardTextureSpec,
  viewport: BoardViewportController,
  holdDelayMs: Int,
  tapToFlag: Boolean,
  boardContentDescription: String,
  onTapCell: (Int) -> Unit,
  onLongPressCell: (Int) -> Unit,
  onPressingChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  territoryState: TerritoryState? = null,
  seismicState: SeismicState? = null,
  delveDrillArmed: Boolean = false,
) {
  val viewConfig = LocalViewConfiguration.current
  val density = LocalDensity.current
  val numberPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
  val numberTypeface = remember { Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }

  var pressedIndex by remember { mutableIntStateOf(-1) }
  var holdProgress by remember { mutableFloatStateOf(0f) }
  var chordHighlight by remember { mutableStateOf<Set<Int>>(emptySet()) }
  val latestState by rememberUpdatedState(state)
  val latestHoldDelayMs by rememberUpdatedState(holdDelayMs)
  val latestTapToFlag by rememberUpdatedState(tapToFlag)
  val latestOnTapCell by rememberUpdatedState(onTapCell)
  val latestOnLongPressCell by rememberUpdatedState(onLongPressCell)
  val latestOnPressingChanged by rememberUpdatedState(onPressingChanged)
  val ringRevealColor = ShellAccent
  val ringFlagColor = ShellWarning

  val fogMask = remember(state.cells, state.config, state.lastRevealedIndex, state.mode, state.phase) {
    if (state.mode == GameMode.FOG) {
      MinesweeperEngine.computeFogMask(
        cells = state.cells,
        config = state.config,
        lastRevealedIndex = state.lastRevealedIndex,
        revealAll = state.isGameOver || !state.firstClickDone,
      )
    } else null
  }

  // Reset viewport when board dimensions change (e.g., mode/difficulty switch or new Endless wave)
  LaunchedEffect(state.config.rows, state.config.cols, state.config.wave) {
    viewport.reset()
  }

  val frameShape = RoundedCornerShape(12.dp)

  BoxWithConstraints(
    modifier = modifier
      .testTag("game_board")
      .semantics { contentDescription = boardContentDescription }
      .clip(frameShape)
      .background(texture.boardInsetBg),
    contentAlignment = Alignment.Center,
  ) {
    val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
    val cols = state.config.cols
    val rows = state.config.rows
    val isHex = state.mode == GameMode.HEX
    val isKnight = state.mode == GameMode.KNIGHT
    val topology = when (state.mode) {
      GameMode.HEX -> Hex6Topology
      GameMode.KNIGHT -> Knight8Topology
      else -> Square8Topology
    }

    // Base cell size fits whole board inside container, with minimum readable floor for wide Expert boards
    val minReadablePx = with(density) { 20.dp.toPx() }
    val baseTilePx = if (isHex) {
      HexLayout.fitHexWidth(containerW, containerH, rows, cols, minReadablePx)
    } else {
      val fitTile = min(containerW / cols, containerH / rows)
      max(fitTile, minReadablePx)
    }
    val maxScale = max(3.2f, with(density) { 64.dp.toPx() } / baseTilePx)

    fun clampOffsets(rawX: Float, rawY: Float, s: Float): Offset {
      val bw = if (isHex) HexLayout.totalWidth(cols, baseTilePx * s) else cols * baseTilePx * s
      val bh = if (isHex) HexLayout.totalHeight(rows, baseTilePx * s) else rows * baseTilePx * s
      val maxX = max(0f, (bw - containerW) * 0.5f)
      val maxY = max(0f, (bh - containerH) * 0.5f)
      return Offset(rawX.coerceIn(-maxX, maxX), rawY.coerceIn(-maxY, maxY))
    }

    fun boardTopLeft(s: Float, ox: Float, oy: Float): Offset {
      val bw = if (isHex) HexLayout.totalWidth(cols, baseTilePx * s) else cols * baseTilePx * s
      val bh = if (isHex) HexLayout.totalHeight(rows, baseTilePx * s) else rows * baseTilePx * s
      return Offset(
        x = (containerW - bw) * 0.5f + ox,
        y = (containerH - bh) * 0.5f + oy,
      )
    }

    fun hitTest(pos: Offset): Int {
      val origin = boardTopLeft(viewport.scale, viewport.offsetX, viewport.offsetY)
      val effTile = baseTilePx * viewport.scale
      return if (isHex) {
        HexLayout.hitTest(pos, origin, effTile, rows, cols)
      } else {
        val col = floor((pos.x - origin.x) / effTile).toInt()
        val row = floor((pos.y - origin.y) / effTile).toInt()
        if (state.config.inBounds(row, col)) state.config.indexOf(row, col) else -1
      }
    }

    // Clamp offsets when viewport changes via zoom buttons
    LaunchedEffect(viewport.scale, containerW, containerH, cols, rows, isHex) {
      val clamped = clampOffsets(viewport.offsetX, viewport.offsetY, viewport.scale.coerceIn(1f, maxScale))
      viewport.offsetX = clamped.x
      viewport.offsetY = clamped.y
    }

    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .padding(0.dp)
        .pointerInput(state.mode, state.config, containerW, containerH, baseTilePx) {
          coroutineScope {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              var didTransform = false
              var didLongPress = false
              val touchSlop = viewConfig.touchSlop
              val startPos = down.position
              val idxAtDown = hitTest(startPos)
              val snapshotDown = latestState

              // Highlight tile/neighbors immediately for crisp tactile feel
              if (!snapshotDown.isGameOver && idxAtDown >= 0) {
                pressedIndex = idxAtDown
                latestOnPressingChanged(true)
                val cell = snapshotDown.cells.getOrNull(idxAtDown)
                if (cell != null && cell.isRevealed && cell.displayClue > 0) {
                  chordHighlight = MinesweeperEngine.neighborIndices(snapshotDown.config, idxAtDown, topology)
                    .filter { !snapshotDown.cells[it].isRevealed && snapshotDown.cells[it].mark == com.example.game.model.CellMark.NONE }
                    .toSet()
                }
              }

              val cellAtDown = if (!snapshotDown.isGameOver && idxAtDown >= 0) {
                snapshotDown.cells.getOrNull(idxAtDown)
              } else null
              val showHoldRing = cellAtDown != null && !cellAtDown.isRevealed && !cellAtDown.isDefused

              val longPressJob = if (!snapshotDown.isGameOver && idxAtDown >= 0) {
                launch {
                  val targetMs = latestHoldDelayMs.coerceIn(180, 600).toLong()
                  val ringDelayMs = 55L
                  val startNanos = withFrameNanos { it }
                  while (true) {
                    val nowNanos = withFrameNanos { it }
                    val elapsedMs = (nowNanos - startNanos) / 1_000_000L
                    if (didTransform || latestState.isGameOver) {
                      holdProgress = 0f
                      return@launch
                    }
                    if (showHoldRing && elapsedMs > ringDelayMs) {
                      holdProgress = ((elapsedMs - ringDelayMs).toFloat() / (targetMs - ringDelayMs).coerceAtLeast(1L))
                        .coerceIn(0f, 1f)
                    }
                    if (elapsedMs >= targetMs) {
                      didLongPress = true
                      holdProgress = 0f
                      pressedIndex = -1
                      chordHighlight = emptySet()
                      latestOnPressingChanged(false)
                      latestOnLongPressCell(idxAtDown)
                      return@launch
                    }
                  }
                }
              } else null

              try {
                while (true) {
                  val event = awaitPointerEvent()
                  val pressedChanges = event.changes.filter { it.pressed }
                  if (pressedChanges.isEmpty()) break

                  val pan = event.calculatePan()
                  val zoom = event.calculateZoom()

                  val multiTouch = pressedChanges.size > 1
                  val totalDrag = if (pressedChanges.size == 1) {
                    (pressedChanges[0].position - startPos).getDistance()
                  } else touchSlop + 10f

                  if (multiTouch || totalDrag > touchSlop || abs(zoom - 1f) > 0.02f) {
                    if (!didTransform) {
                      didTransform = true
                      longPressJob?.cancel()
                      holdProgress = 0f
                      pressedIndex = -1
                      chordHighlight = emptySet()
                      latestOnPressingChanged(false)
                    }
                    val newScale = (viewport.scale * zoom).coerceIn(1f, maxScale)
                    val clamped = clampOffsets(
                      rawX = viewport.offsetX + pan.x,
                      rawY = viewport.offsetY + pan.y,
                      s = newScale,
                    )
                    viewport.scale = newScale
                    viewport.offsetX = clamped.x
                    viewport.offsetY = clamped.y
                    event.changes.forEach { it.consume() }
                  }
                }
              } finally {
                longPressJob?.cancel()
                holdProgress = 0f
                pressedIndex = -1
                chordHighlight = emptySet()
                latestOnPressingChanged(false)
              }

              if (!didTransform && !didLongPress && !latestState.isGameOver && idxAtDown >= 0) {
                latestOnTapCell(idxAtDown)
              }
            }
          }
        },
    ) {
      val effTile = baseTilePx * viewport.scale
      val origin = boardTopLeft(viewport.scale, viewport.offsetX, viewport.offsetY)

      // Viewport culling so even huge 30x30 boards render at 60fps
      val startCol = max(0, floor((-origin.x) / effTile).toInt() - 1)
      val endCol = min(cols - 1, floor((size.width - origin.x) / effTile).toInt() + 1)
      val startRow = max(0, floor((-origin.y) / effTile).toInt() - 1)
      val endRow = min(rows - 1, floor((size.height - origin.y) / effTile).toInt() + 1)

      val hint = state.hint
      if (isHex) {
        for (r in 0 until rows) {
          for (c in 0 until cols) {
            val idx = r * cols + c
            val center = HexLayout.centerOf(origin, effTile, r, c)
            val rad = HexLayout.radiusForWidth(effTile)
            if (center.x + rad < 0f || center.x - rad > size.width || center.y + rad < 0f || center.y - rad > size.height) {
              continue
            }
            drawHexTile(
              cell = state.cells[idx],
              center = center,
              hexWidth = effTile,
              texture = texture,
              isPressed = idx == pressedIndex,
              isChordHighlight = idx in chordHighlight,
              hintKind = if (hint != null && hint.index == idx) hint.kind else null,
              numberPaint = numberPaint,
              numberTypeface = numberTypeface,
            )
          }
        }
      } else {
        for (r in startRow..endRow) {
          val y = origin.y + r * effTile
          for (c in startCol..endCol) {
            val idx = r * cols + c
            val cell = state.cells[idx]
            val x = origin.x + c * effTile
            val tOverlay = if (territoryState != null && idx < territoryState.owners.size) {
              val ownerId = territoryState.owners[idx]
              val sameOwner = { rr: Int, cc: Int ->
                if (state.config.inBounds(rr, cc)) {
                  territoryState.owners[rr * cols + cc] == ownerId
                } else false
              }
              val isSafeExpand = if (!cell.isRevealed && !cell.isDefused && cell.mark == CellMark.NONE) {
                var touchesZero = false
                for (dr in -1..1) {
                  for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nr = r + dr
                    val nc = c + dc
                    if (!state.config.inBounds(nr, nc)) continue
                    val neighbor = state.cells[nr * cols + nc]
                    if (neighbor.isRevealed && !neighbor.isMine && neighbor.adjacentMines == 0) {
                      touchesZero = true
                      break
                    }
                  }
                  if (touchesZero) break
                }
                touchesZero
              } else false
              TerritoryTileOverlay(
                ownerId = ownerId,
                building = territoryState.buildings.getOrElse(idx) { BuildingType.NONE },
                isCrater = territoryState.craters.getOrElse(idx) { false },
                isRadarMarked = idx in territoryState.radarMarks,
                borderTop = ownerId != FactionIds.NEUTRAL && !sameOwner(r - 1, c),
                borderBottom = ownerId != FactionIds.NEUTRAL && !sameOwner(r + 1, c),
                borderLeft = ownerId != FactionIds.NEUTRAL && !sameOwner(r, c - 1),
                borderRight = ownerId != FactionIds.NEUTRAL && !sameOwner(r, c + 1),
                isSafeExpand = isSafeExpand,
              )
            } else null
            drawMinesweeperTile(
              cell = cell,
              row = r,
              col = c,
              topLeft = Offset(x, y),
              tileSize = effTile,
              texture = texture,
              isPressed = idx == pressedIndex,
              isChordHighlight = idx in chordHighlight,
              isFogged = fogMask != null && !fogMask[idx],
              hintKind = if (hint != null && hint.index == idx) hint.kind else null,
              numberPaint = numberPaint,
              numberTypeface = numberTypeface,
              territory = tOverlay,
              showLiarReveal = state.isGameOver && state.mode == GameMode.LIAR,
              isSeismicChanged = (state.mode == GameMode.SEISMIC && seismicState != null && idx in seismicState.changedIndices) ||
                (state.mode == GameMode.TERRITORY && territoryState != null && idx in territoryState.changedClueIndices),
            )
          }
        }
      }

      // Draw crisp 3x3 drill preview frame while pressing an unrevealed cell in DELVE drill mode
      if (delveDrillArmed && pressedIndex in state.cells.indices) {
        val dr = state.config.rowOf(pressedIndex)
        val dc = state.config.colOf(pressedIndex)
        val r0 = (dr - 1).coerceAtLeast(0)
        val c0 = (dc - 1).coerceAtLeast(0)
        val r1 = (dr + 1).coerceAtMost(rows - 1)
        val c1 = (dc + 1).coerceAtMost(cols - 1)
        val tl = Offset(origin.x + c0 * effTile, origin.y + r0 * effTile)
        val sz = Size((c1 - c0 + 1) * effTile, (r1 - r0 + 1) * effTile)
        drawRect(color = ringFlagColor.copy(alpha = 0.16f), topLeft = tl, size = sz)
        drawRect(
          color = ringFlagColor,
          topLeft = tl,
          size = sz,
          style = Stroke(width = (effTile * 0.08f).coerceIn(2f, 4f)),
        )
      }

      // Draw crisp L-jump preview connectors while pressing a revealed clue in KNIGHT mode
      if (isKnight && pressedIndex in state.cells.indices && chordHighlight.isNotEmpty()) {
        val sr = state.config.rowOf(pressedIndex)
        val sc = state.config.colOf(pressedIndex)
        val srcCenter = Offset(origin.x + (sc + 0.5f) * effTile, origin.y + (sr + 0.5f) * effTile)
        val lineStroke = (effTile * 0.08f).coerceIn(2f, 4f)
        val dotR = (effTile * 0.11f).coerceIn(3f, 6f)
        val lineColor = texture.hintSafeStroke.copy(alpha = 0.78f)
        for (targetIdx in chordHighlight) {
          val tr = state.config.rowOf(targetIdx)
          val tc = state.config.colOf(targetIdx)
          val dstCenter = Offset(origin.x + (tc + 0.5f) * effTile, origin.y + (tr + 0.5f) * effTile)
          drawLine(
            color = lineColor,
            start = srcCenter,
            end = dstCenter,
            strokeWidth = lineStroke,
            cap = StrokeCap.Round,
          )
          drawCircle(color = lineColor, radius = dotR, center = dstCenter)
        }
      }

      // Draw crisp radial hold-progress ring directly over the held tile
      if (pressedIndex in state.cells.indices && holdProgress > 0f) {
        val hr = state.config.rowOf(pressedIndex)
        val hc = state.config.colOf(pressedIndex)
        val holdCenter = if (isHex) {
          HexLayout.centerOf(origin, effTile, hr, hc)
        } else {
          Offset(origin.x + (hc + 0.5f) * effTile, origin.y + (hr + 0.5f) * effTile)
        }
        val cx = holdCenter.x
        val cy = holdCenter.y
        val radius = effTile * 0.62f
        val ringStroke = (effTile * 0.12f).coerceIn(3.5f, 7.5f)
        val ringColor = if (latestTapToFlag) ringRevealColor else ringFlagColor
        drawCircle(
          color = Color(0x55000000),
          radius = radius,
          center = Offset(cx, cy),
          style = Stroke(width = ringStroke),
        )
        drawArc(
          color = ringColor,
          startAngle = -90f,
          sweepAngle = 360f * holdProgress,
          useCenter = false,
          topLeft = Offset(cx - radius, cy - radius),
          size = Size(radius * 2f, radius * 2f),
          style = Stroke(width = ringStroke, cap = StrokeCap.Round),
        )
      }

      // Subtle edge fade cues when a large board overflows horizontally
      val boardW = cols * effTile
      val fadeW = with(density) { 14.dp.toPx() }.coerceAtMost(size.width * 0.12f)
      if (origin.x < -1f) {
        drawRect(
          brush = Brush.horizontalGradient(
            colors = listOf(texture.boardInsetBg, Color.Transparent),
            startX = 0f,
            endX = fadeW,
          ),
          topLeft = Offset.Zero,
          size = Size(fadeW, size.height),
        )
      }
      if (origin.x + boardW > size.width + 1f) {
        drawRect(
          brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, texture.boardInsetBg),
            startX = size.width - fadeW,
            endX = size.width,
          ),
          topLeft = Offset(size.width - fadeW, 0f),
          size = Size(fadeW, size.height),
        )
      }
    }
  }
}
