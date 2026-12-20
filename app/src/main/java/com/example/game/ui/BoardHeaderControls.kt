package com.example.game.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.GamePhase
import com.example.game.texture.BoardTextureSpec
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.abs

enum class SmileyMood {
  HAPPY,
  WORRIED,
  WIN,
  DEAD,
}

@Composable
fun BoardStatusBar(
  minesRemaining: Int,
  timerSeconds: Int,
  phase: GamePhase,
  isBoardPressed: Boolean,
  texture: BoardTextureSpec,
  minesCd: String,
  timerCd: String,
  resetCd: String,
  onResetClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val mood = when {
    phase == GamePhase.WON -> SmileyMood.WIN
    phase == GamePhase.LOST_MINE || phase == GamePhase.LOST_TIME -> SmileyMood.DEAD
    isBoardPressed -> SmileyMood.WORRIED
    else -> SmileyMood.HAPPY
  }

  val shape = if (texture.isRetroBevel) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(texture.headerBg, shape)
      .border(
        width = 2.dp,
        color = texture.headerShadow,
        shape = shape,
      )
      .padding(horizontal = 10.dp, vertical = 7.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      LcdCounterBox(
        value = minesRemaining,
        texture = texture,
        contentDescription = minesCd,
        testTag = "mine_counter",
      )

      RetroSmileyButton(
        mood = mood,
        texture = texture,
        contentDescription = resetCd,
        onClick = onResetClick,
      )

      LcdCounterBox(
        value = timerSeconds,
        texture = texture,
        contentDescription = timerCd,
        testTag = "timer_counter",
      )
    }
  }
}

@Composable
fun LcdCounterBox(
  value: Int,
  texture: BoardTextureSpec,
  contentDescription: String,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val formatted = remember(value) {
    val clamped = value.coerceIn(-99, 999)
    if (clamped < 0) "-${abs(clamped).toString().padStart(2, '0')}"
    else clamped.toString().padStart(3, '0')
  }
  val shape = if (texture.isRetroBevel) RoundedCornerShape(0.dp) else RoundedCornerShape(6.dp)

  Box(
    modifier = modifier
      .testTag(testTag)
      .semantics { this.contentDescription = contentDescription }
      .width(74.dp)
      .height(40.dp)
      .background(texture.lcdBg, shape)
      .border(width = 1.5.dp, color = texture.lcdBorderShadow, shape = shape),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = "888",
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 23.sp,
      letterSpacing = 1.5.sp,
      color = texture.lcdGhostColor,
      maxLines = 1,
    )
    Text(
      text = formatted,
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 23.sp,
      letterSpacing = 1.5.sp,
      color = texture.lcdActiveColor,
      maxLines = 1,
    )
  }
}

@Composable
fun RetroSmileyButton(
  mood: SmileyMood,
  texture: BoardTextureSpec,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val shape = if (texture.isRetroBevel) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp)

  Box(
    modifier = modifier
      .testTag("smiley_reset_button")
      .minimumInteractiveComponentSize()
      .size(48.dp)
      .clip(shape)
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = onClick,
      )
      .semantics { this.contentDescription = contentDescription },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val s = size.minDimension
      if (texture.isRetroBevel) {
        drawBevelBox(
          topLeft = Offset.Zero,
          size = size,
          fill = texture.smileyBg,
          highlight = texture.frameHighlight,
          shadow = texture.frameShadow,
          thickness = s * 0.08f,
          sunken = pressed,
        )
      } else {
        drawRoundRect(
          color = if (pressed) texture.pressedFill else texture.smileyBg,
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.2f, s * 0.2f),
        )
        drawRoundRect(
          color = texture.frameHighlight,
          style = Stroke(width = 2.5f),
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.2f, s * 0.2f),
        )
      }

      val shift = if (pressed) s * 0.03f else 0f
      val cx = s * 0.5f + shift
      val cy = s * 0.5f + shift
      val faceR = s * 0.31f
      val strokeW = (s * 0.045f).coerceAtLeast(1.8f)

      drawCircle(color = texture.smileyFace, radius = faceR, center = Offset(cx, cy))
      drawCircle(
        color = texture.smileyStroke,
        radius = faceR,
        center = Offset(cx, cy),
        style = Stroke(width = strokeW),
      )

      val eyeY = cy - faceR * 0.24f
      val eyeDx = faceR * 0.34f
      when (mood) {
        SmileyMood.HAPPY -> {
          drawCircle(texture.smileyStroke, faceR * 0.13f, Offset(cx - eyeDx, eyeY))
          drawCircle(texture.smileyStroke, faceR * 0.13f, Offset(cx + eyeDx, eyeY))
          drawArc(
            color = texture.smileyStroke,
            startAngle = 22f,
            sweepAngle = 136f,
            useCenter = false,
            topLeft = Offset(cx - faceR * 0.52f, cy - faceR * 0.35f),
            size = Size(faceR * 1.04f, faceR * 0.85f),
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
          )
        }
        SmileyMood.WORRIED -> {
          drawCircle(texture.smileyStroke, faceR * 0.14f, Offset(cx - eyeDx, eyeY))
          drawCircle(texture.smileyStroke, faceR * 0.14f, Offset(cx + eyeDx, eyeY))
          drawCircle(
            color = texture.smileyStroke,
            radius = faceR * 0.22f,
            center = Offset(cx, cy + faceR * 0.30f),
            style = Stroke(width = strokeW),
          )
        }
        SmileyMood.WIN -> {
          // Cool sunglasses!
          val lensW = faceR * 0.52f
          val lensH = faceR * 0.34f
          drawLine(
            color = texture.smileyStroke,
            start = Offset(cx - faceR * 0.92f, eyeY - lensH * 0.1f),
            end = Offset(cx + faceR * 0.92f, eyeY - lensH * 0.1f),
            strokeWidth = strokeW,
          )
          drawRect(
            color = Color(0xFF0A0A0A),
            topLeft = Offset(cx - eyeDx - lensW * 0.52f, eyeY - lensH * 0.35f),
            size = Size(lensW, lensH),
          )
          drawRect(
            color = Color(0xFF0A0A0A),
            topLeft = Offset(cx + eyeDx - lensW * 0.48f, eyeY - lensH * 0.35f),
            size = Size(lensW, lensH),
          )
          drawArc(
            color = texture.smileyStroke,
            startAngle = 22f,
            sweepAngle = 136f,
            useCenter = false,
            topLeft = Offset(cx - faceR * 0.50f, cy - faceR * 0.30f),
            size = Size(faceR * 1.0f, faceR * 0.78f),
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
          )
        }
        SmileyMood.DEAD -> {
          // X eyes
          val er = faceR * 0.15f
          for (dx in listOf(-eyeDx, eyeDx)) {
            drawLine(texture.smileyStroke, Offset(cx + dx - er, eyeY - er), Offset(cx + dx + er, eyeY + er), strokeW)
            drawLine(texture.smileyStroke, Offset(cx + dx + er, eyeY - er), Offset(cx + dx - er, eyeY + er), strokeW)
          }
          drawArc(
            color = texture.smileyStroke,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(cx - faceR * 0.48f, cy + faceR * 0.22f),
            size = Size(faceR * 0.96f, faceR * 0.75f),
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
          )
        }
      }
    }
  }
}

/**
 * Live 3x3 miniature board rendered with the exact same Canvas routines as the active game board.
 */
@Composable
fun BoardTexturePreview(
  texture: BoardTextureSpec,
  contentDescription: String,
  previewSize: Dp = 76.dp,
  modifier: Modifier = Modifier,
) {
  val sampleCells = remember {
    listOf(
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isRevealed = true, adjacentMines = 2),
      Cell(isRevealed = false, mark = CellMark.FLAG),
      Cell(isRevealed = true, adjacentMines = 3),
      Cell(isRevealed = false),
      Cell(isRevealed = false),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isRevealed = false),
      Cell(isRevealed = true, isMine = true),
    )
  }
  val numberPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
  val numberTypeface = remember { Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
  val shape = if (texture.isRetroBevel) RoundedCornerShape(2.dp) else RoundedCornerShape(8.dp)

  Box(
    modifier = modifier
      .size(previewSize)
      .clip(shape)
      .background(texture.frameBg)
      .semantics { this.contentDescription = contentDescription },
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .padding(4.dp),
    ) {
      val cellSize = size.minDimension / 3f
      for (r in 0 until 3) {
        for (c in 0 until 3) {
          drawMinesweeperTile(
            cell = sampleCells[r * 3 + c],
            row = r,
            col = c,
            topLeft = Offset(c * cellSize, r * cellSize),
            tileSize = cellSize,
            texture = texture,
            isPressed = false,
            isChordHighlight = false,
            isFogged = false,
            hintKind = null,
            numberPaint = numberPaint,
            numberTypeface = numberTypeface,
          )
        }
      }
    }
  }
}
