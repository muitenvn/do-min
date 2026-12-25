package com.example.game.model

import com.example.game.engine.BotDifficulty
import kotlin.math.roundToInt

enum class DuelSideStatus {
  ALIVE,
  DEAD_MINE,
  CLEARED,
}

enum class DuelWinner {
  PLAYER,
  BOT,
  DRAW,
}

data class BotDuelState(
  val seed: Long = 0L,
  val botDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
  val playerScore: Double = 0.0,
  val botScore: Double = 0.0,
  val playerRatePerSec: Double = 0.0,
  val botRatePerSec: Double = 0.0,
  val playerCombo: Int = 0,
  val botCombo: Int = 0,
  val playerStatus: DuelSideStatus = DuelSideStatus.ALIVE,
  val botStatus: DuelSideStatus = DuelSideStatus.ALIVE,
  val botCells: List<Cell> = emptyList(),
  val botSafeRevealedCount: Int = 0,
  val botFlaggedCount: Int = 0,
  val botExplodedIndex: Int = -1,
  val matchStarted: Boolean = false,
  val matchEnded: Boolean = false,
  val winner: DuelWinner? = null,
) {
  val playerDisplayScore: Int get() = playerScore.roundToInt()
  val botDisplayScore: Int get() = botScore.roundToInt()
}

object DuelScoring {
  /**
   * Computes live continuous points-per-second rate shared identically by player and bot.
   * Stops immediately at 0.0 once a side hits a mine; doubles on clearing the full board.
   */
  fun computeRatePerSec(
    safeRevealed: Int,
    totalSafe: Int,
    combo: Int,
    status: DuelSideStatus,
    matchStarted: Boolean,
  ): Double {
    if (!matchStarted || status == DuelSideStatus.DEAD_MINE) return 0.0
    val ratio = if (totalSafe > 0) safeRevealed.toDouble() / totalSafe else 0.0
    val cappedCombo = combo.coerceIn(0, 12)
    val base = 2.0 + ratio * 26.0 + safeRevealed * 0.22 + cappedCombo * 1.4
    return if (status == DuelSideStatus.CLEARED) base * 2.0 else base
  }

  fun shouldEndMatch(playerStatus: DuelSideStatus, botStatus: DuelSideStatus): Boolean =
    playerStatus != DuelSideStatus.ALIVE && botStatus != DuelSideStatus.ALIVE

  fun determineWinner(playerScore: Double, botScore: Double): DuelWinner {
    val p = playerScore.roundToInt()
    val b = botScore.roundToInt()
    return when {
      p > b -> DuelWinner.PLAYER
      b > p -> DuelWinner.BOT
      else -> DuelWinner.DRAW
    }
  }
}
