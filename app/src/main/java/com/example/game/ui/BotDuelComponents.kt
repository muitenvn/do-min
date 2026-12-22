package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.AppUpdateInfo
import com.example.game.model.BoardConfig
import com.example.game.model.BotDuelState
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.DuelSideStatus
import com.example.game.model.DuelWinner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShellAccent
import com.example.ui.theme.ShellAccentDark
import com.example.ui.theme.ShellBorder
import com.example.ui.theme.ShellCyan
import com.example.ui.theme.ShellDanger
import com.example.ui.theme.ShellSelected
import com.example.ui.theme.ShellSurface
import com.example.ui.theme.ShellSurface2
import com.example.ui.theme.ShellTextMuted
import com.example.ui.theme.ShellTextPrimary
import com.example.ui.theme.ShellTextSecondary
import com.example.ui.theme.ShellWarning
import kotlin.math.min

@Composable
fun BotDuelHeaderBar(
  duel: BotDuelState,
  config: BoardConfig,
  playerSafeRevealed: Int,
  onFinishNow: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val totalSafe = config.totalSafeCells.coerceAtLeast(1)
  val playerRatio = (playerSafeRevealed.toFloat() / totalSafe).coerceIn(0f, 1f)
  val botRatio = (duel.botSafeRevealedCount.toFloat() / totalSafe).coerceIn(0f, 1f)

  val playerAccent = when (duel.playerStatus) {
    DuelSideStatus.DEAD_MINE -> ShellDanger
    DuelSideStatus.CLEARED -> ShellAccent
    DuelSideStatus.ALIVE -> ShellAccent
  }
  val botAccent = when (duel.botStatus) {
    DuelSideStatus.DEAD_MINE -> ShellDanger
    DuelSideStatus.CLEARED -> ShellCyan
    DuelSideStatus.ALIVE -> ShellCyan
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(ShellSurface)
      .border(1.dp, ShellBorder, RoundedCornerShape(14.dp))
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Player live score panel
      DuelSideMeter(
        label = str(R.string.duel_you),
        score = duel.playerDisplayScore,
        ratePerSec = duel.playerRatePerSec,
        ratio = playerRatio,
        status = duel.playerStatus,
        combo = duel.playerCombo,
        accent = playerAccent,
        alignEnd = false,
        testTag = "duel_player_score",
        modifier = Modifier.weight(1f),
      )

      // Compact Bot live minimap
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BotMinimapCanvas(
          cells = duel.botCells,
          config = config,
          explodedIndex = duel.botExplodedIndex,
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ShellSurface2)
            .border(1.dp, if (duel.botStatus == DuelSideStatus.DEAD_MINE) ShellDanger else ShellBorder, RoundedCornerShape(8.dp)),
        )
        Text(
          text = str(duel.botDifficulty.titleRes()),
          style = MaterialTheme.typography.labelSmall,
          fontSize = 9.sp,
          color = ShellTextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Bot live score panel
      DuelSideMeter(
        label = str(R.string.duel_bot),
        score = duel.botDisplayScore,
        ratePerSec = duel.botRatePerSec,
        ratio = botRatio,
        status = duel.botStatus,
        combo = duel.botCombo,
        accent = botAccent,
        alignEnd = true,
        testTag = "duel_bot_score",
        modifier = Modifier.weight(1f),
      )
    }

    // If player died early while Bot is still racing, let player skip straight to results
    if (duel.playerStatus == DuelSideStatus.DEAD_MINE && duel.botStatus != DuelSideStatus.DEAD_MINE && !duel.matchEnded) {
      Button(
        onClick = onFinishNow,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("duel_finish_now_button"),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ShellSelected,
          contentColor = ShellAccent,
        ),
      ) {
        Text(
          text = str(R.string.duel_finish_now),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun DuelSideMeter(
  label: String,
  score: Int,
  ratePerSec: Double,
  ratio: Float,
  status: DuelSideStatus,
  combo: Int,
  accent: Color,
  alignEnd: Boolean,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val statusText = when (status) {
    DuelSideStatus.DEAD_MINE -> str(R.string.duel_status_dead)
    DuelSideStatus.CLEARED -> str(R.string.duel_status_cleared)
    DuelSideStatus.ALIVE -> if (ratePerSec > 0.0) {
      "+${"%.1f".format(ratePerSec)}/s"
    } else {
      str(R.string.duel_status_ready)
    }
  }

  Column(
    modifier = modifier.testTag(testTag),
    horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (!alignEnd && combo >= 3 && status == DuelSideStatus.ALIVE) {
        Text(
          text = "×$combo",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = ShellWarning,
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = ShellTextSecondary,
        maxLines = 1,
      )
      if (alignEnd && combo >= 3 && status == DuelSideStatus.ALIVE) {
        Text(
          text = "×$combo",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = ShellWarning,
        )
      }
    }
    Text(
      text = score.toString(),
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 20.sp,
      color = if (status == DuelSideStatus.DEAD_MINE) ShellDanger else ShellTextPrimary,
      maxLines = 1,
    )
    Text(
      text = statusText,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 10.sp,
      color = when (status) {
        DuelSideStatus.DEAD_MINE -> ShellDanger
        DuelSideStatus.CLEARED -> accent
        DuelSideStatus.ALIVE -> if (ratePerSec > 0.0) accent else ShellTextMuted
      },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(4.dp)
        .clip(CircleShape)
        .background(ShellSurface2),
      contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(ratio.coerceAtLeast(0.02f))
          .height(4.dp)
          .clip(CircleShape)
          .background(accent),
      )
    }
  }
}

@Composable
private fun BotMinimapCanvas(
  cells: List<Cell>,
  config: BoardConfig,
  explodedIndex: Int,
  modifier: Modifier = Modifier,
) {
  val hiddenColor = ShellBorder.copy(alpha = 0.7f)
  val revealedColor = ShellCyan.copy(alpha = 0.85f)
  val flagColor = ShellWarning
  val boomColor = ShellDanger

  Canvas(modifier = modifier.padding(3.dp)) {
    val rows = config.rows.coerceAtLeast(1)
    val cols = config.cols.coerceAtLeast(1)
    val cellSize = min(size.width / cols, size.height / rows)
    val ox = (size.width - cols * cellSize) * 0.5f
    val oy = (size.height - rows * cellSize) * 0.5f
    val gap = if (cellSize > 3f) 0.6f else 0f

    for (r in 0 until rows) {
      for (c in 0 until cols) {
        val idx = config.indexOf(r, c)
        val cell = cells.getOrNull(idx)
        val color = when {
          idx == explodedIndex || (cell?.isExploded == true) -> boomColor
          cell?.isRevealed == true && !cell.isMine -> revealedColor
          cell?.mark == CellMark.FLAG -> flagColor
          else -> hiddenColor
        }
        drawRect(
          color = color,
          topLeft = Offset(ox + c * cellSize + gap * 0.5f, oy + r * cellSize + gap * 0.5f),
          size = Size((cellSize - gap).coerceAtLeast(1f), (cellSize - gap).coerceAtLeast(1f)),
        )
      }
    }
  }
}

@Composable
fun BotDuelResultDialog(
  duel: BotDuelState,
  playerSafeRevealed: Int,
  totalSafe: Int,
  bestDuelScore: Int,
  isNewRecord: Boolean,
  onPlayAgain: () -> Unit,
  onOpenModes: () -> Unit,
  onDismiss: () -> Unit,
) {
  val winner = duel.winner ?: DuelWinner.DRAW
  val accentColor = when (winner) {
    DuelWinner.PLAYER -> ShellAccent
    DuelWinner.BOT -> ShellDanger
    DuelWinner.DRAW -> ShellWarning
  }
  val title = when (winner) {
    DuelWinner.PLAYER -> str(R.string.duel_result_win)
    DuelWinner.BOT -> str(R.string.duel_result_lose)
    DuelWinner.DRAW -> str(R.string.duel_result_draw)
  }
  val icon = when (winner) {
    DuelWinner.PLAYER -> Icons.Rounded.EmojiEvents
    DuelWinner.BOT -> Icons.Rounded.SmartToy
    DuelWinner.DRAW -> Icons.Rounded.ErrorOutline
  }

  AdaptiveGameDialog(title = title, onDismiss = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(34.dp),
        )
      }

      if (isNewRecord) {
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ShellSelected)
            .padding(horizontal = 12.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = ShellAccent,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = str(R.string.status_new_record),
            style = MaterialTheme.typography.labelMedium,
            color = ShellAccent,
          )
        }
      }

      Spacer(Modifier.height(14.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        DuelSummaryCard(
          label = str(R.string.duel_you),
          score = duel.playerDisplayScore,
          opened = playerSafeRevealed,
          totalSafe = totalSafe,
          status = duel.playerStatus,
          highlighted = winner == DuelWinner.PLAYER,
          accent = ShellAccent,
          modifier = Modifier.weight(1f),
        )
        DuelSummaryCard(
          label = "${str(R.string.duel_bot)} (${str(duel.botDifficulty.titleRes())})",
          score = duel.botDisplayScore,
          opened = duel.botSafeRevealedCount,
          totalSafe = totalSafe,
          status = duel.botStatus,
          highlighted = winner == DuelWinner.BOT,
          accent = ShellCyan,
          modifier = Modifier.weight(1f),
        )
      }

      if (bestDuelScore > 0) {
        Spacer(Modifier.height(10.dp))
        Text(
          text = str(R.string.duel_best_score_label, bestDuelScore),
          style = MaterialTheme.typography.bodySmall,
          color = ShellTextSecondary,
        )
      }

      Spacer(Modifier.height(18.dp))
      Button(
        onClick = onPlayAgain,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("result_play_again_button"),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
          containerColor = ShellAccent,
          contentColor = ShellAccentDark,
        ),
      ) {
        Text(text = str(R.string.action_new_game), fontWeight = FontWeight.Bold)
      }
      Spacer(Modifier.height(8.dp))
      TextButton(
        onClick = onOpenModes,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("result_modes_button"),
      ) {
        Text(text = str(R.string.action_modes), color = ShellTextSecondary)
      }
    }
  }
}

@Composable
private fun DuelSummaryCard(
  label: String,
  score: Int,
  opened: Int,
  totalSafe: Int,
  status: DuelSideStatus,
  highlighted: Boolean,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val statusLabel = when (status) {
    DuelSideStatus.DEAD_MINE -> str(R.string.duel_status_dead)
    DuelSideStatus.CLEARED -> str(R.string.duel_status_cleared)
    DuelSideStatus.ALIVE -> str(R.string.duel_status_time_up)
  }
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .background(if (highlighted) ShellSelected else ShellSurface2)
      .then(if (highlighted) Modifier.border(1.5.dp, accent, RoundedCornerShape(14.dp)) else Modifier)
      .padding(horizontal = 10.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = ShellTextSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = score.toString(),
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 24.sp,
      color = if (highlighted) accent else ShellTextPrimary,
    )
    Text(
      text = "$opened / $totalSafe",
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 11.sp,
      color = ShellTextSecondary,
    )
    Text(
      text = statusLabel,
      style = MaterialTheme.typography.labelSmall,
      color = if (status == DuelSideStatus.DEAD_MINE) ShellDanger else accent,
      maxLines = 1,
    )
  }
}

@Composable
fun UpdateAvailableDialog(
  info: AppUpdateInfo,
  onDownload: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = str(R.string.update_available_title),
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(ShellSelected)
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.SystemUpdate,
          contentDescription = null,
          tint = ShellAccent,
          modifier = Modifier.size(28.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = str(R.string.update_version_compare, info.currentVersion, info.latestVersion),
            style = MaterialTheme.typography.titleSmall,
            color = ShellAccent,
          )
          Text(
            text = str(R.string.update_safe_browser_note),
            style = MaterialTheme.typography.bodySmall,
            color = ShellTextSecondary,
          )
        }
      }

      if (info.releaseNotes.isNotBlank()) {
        Text(
          text = info.releaseNotes,
          style = MaterialTheme.typography.bodySmall,
          color = ShellTextSecondary,
          maxLines = 8,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ShellSurface2)
            .padding(12.dp),
        )
      }

      Button(
        onClick = { onDownload(info.releaseUrl) },
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("update_download_button"),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
          containerColor = ShellAccent,
          contentColor = ShellAccentDark,
        ),
      ) {
        Text(text = str(R.string.update_download_action), fontWeight = FontWeight.Bold)
      }
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("update_later_button"),
      ) {
        Text(text = str(R.string.update_later_action), color = ShellTextSecondary)
      }
    }
  }
}
