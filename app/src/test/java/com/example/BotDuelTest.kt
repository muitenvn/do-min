package com.example

import com.example.game.data.AppUpdateChecker
import com.example.game.engine.BotAction
import com.example.game.engine.BotAi
import com.example.game.engine.BotDifficulty
import com.example.game.engine.MinesweeperEngine
import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.DuelScoring
import com.example.game.model.DuelSideStatus
import com.example.game.model.DuelWinner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BotDuelTest {

  @Test
  fun identicalSeedsProduceExactSameBoard() {
    val config = BoardConfig(rows = 12, cols = 12, mines = 22)
    val startIdx = config.indexOf(5, 5)
    val b1 = MinesweeperEngine.generateBoard(config, startIdx, requireNoGuess = false, random = Random(12345L))
    val b2 = MinesweeperEngine.generateBoard(config, startIdx, requireNoGuess = false, random = Random(12345L))
    assertEquals(b1.cells.map { it.isMine }, b2.cells.map { it.isMine })
    assertEquals(b1.cells.map { it.adjacentMines }, b2.cells.map { it.adjacentMines })
  }

  @Test
  fun scoreRateScalesFairlyAndFreezesOnDeath() {
    assertEquals(0.0, DuelScoring.computeRatePerSec(10, 50, 5, DuelSideStatus.ALIVE, matchStarted = false), 0.0001)
    assertEquals(0.0, DuelScoring.computeRatePerSec(40, 50, 8, DuelSideStatus.DEAD_MINE, matchStarted = true), 0.0001)

    val low = DuelScoring.computeRatePerSec(5, 50, 1, DuelSideStatus.ALIVE, matchStarted = true)
    val high = DuelScoring.computeRatePerSec(25, 50, 6, DuelSideStatus.ALIVE, matchStarted = true)
    val cleared = DuelScoring.computeRatePerSec(50, 50, 6, DuelSideStatus.CLEARED, matchStarted = true)
    val aliveFull = DuelScoring.computeRatePerSec(50, 50, 6, DuelSideStatus.ALIVE, matchStarted = true)

    assertTrue(high > low)
    assertEquals(aliveFull * 2.0, cleared, 0.0001)
  }

  @Test
  fun determineWinnerComparesDisplayedScores() {
    assertEquals(DuelWinner.PLAYER, DuelScoring.determineWinner(120.4, 118.2))
    assertEquals(DuelWinner.BOT, DuelScoring.determineWinner(90.0, 95.1))
    assertEquals(DuelWinner.DRAW, DuelScoring.determineWinner(100.1, 100.2))
  }

  @Test
  fun hardBotFlagsObviousMineDeterministically() {
    val config = BoardConfig(rows = 2, cols = 2, mines = 1)
    val cells = listOf(
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isMine = true),
    )
    val action = BotAi.nextAction(cells, config, BotDifficulty.HARD, Random(1L))
    assertNotNull(action)
    assertTrue(action is BotAction.Flag)
    assertEquals(3, (action as BotAction.Flag).index)
  }

  @Test
  fun updateVersionComparisonHandlesSemverAndTags() {
    assertTrue(AppUpdateChecker.isRemoteNewer("1.0", "v1.0.1"))
    assertTrue(AppUpdateChecker.isRemoteNewer("1.0.9", "v1.1.0"))
    assertTrue(AppUpdateChecker.isRemoteNewer("v1.2", "v2.0"))
    assertFalse(AppUpdateChecker.isRemoteNewer("1.0", "v1.0.0"))
    assertFalse(AppUpdateChecker.isRemoteNewer("1.2.0", "v1.1.9"))
  }

  @Test
  fun duelEndsWheneverBothSidesFinish() {
    assertTrue(DuelScoring.shouldEndMatch(DuelSideStatus.DEAD_MINE, DuelSideStatus.DEAD_MINE))
    assertTrue(DuelScoring.shouldEndMatch(DuelSideStatus.CLEARED, DuelSideStatus.DEAD_MINE))
    assertTrue(DuelScoring.shouldEndMatch(DuelSideStatus.DEAD_MINE, DuelSideStatus.CLEARED))
    assertTrue(DuelScoring.shouldEndMatch(DuelSideStatus.CLEARED, DuelSideStatus.CLEARED))

    assertFalse(DuelScoring.shouldEndMatch(DuelSideStatus.ALIVE, DuelSideStatus.ALIVE))
    assertFalse(DuelScoring.shouldEndMatch(DuelSideStatus.CLEARED, DuelSideStatus.ALIVE))
    assertFalse(DuelScoring.shouldEndMatch(DuelSideStatus.ALIVE, DuelSideStatus.DEAD_MINE))
  }

  @Test
  fun botAiIgnoresHiddenMineLayoutAndUsesOnlyVisibleClues() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 2)
    val boardA = listOf(
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isMine = true, adjacentMines = 9),
      Cell(isMine = false, adjacentMines = 5),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isMine = false, adjacentMines = 3),
      Cell(isMine = true, adjacentMines = 7),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isMine = false, adjacentMines = 2),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isRevealed = true, adjacentMines = 1),
      Cell(isMine = false, adjacentMines = 4),
    )
    // Flip hidden mines/counts without touching a single revealed clue
    val boardB = boardA.map { c ->
      if (c.isRevealed) c else c.copy(isMine = !c.isMine, mineCount = if (!c.isMine) 3 else 0, adjacentMines = 8)
    }

    for (diff in BotDifficulty.entries) {
      for (seed in 0L..12L) {
        val actionA = BotAi.nextAction(boardA, config, diff, Random(seed))
        val actionB = BotAi.nextAction(boardB, config, diff, Random(seed))
        assertEquals("Diff $diff seed $seed must ignore hidden layout", actionA, actionB)
      }
    }
  }

  @Test
  fun botDifficultyMoveIntervalsScaleCalmly() {
    val easy = BotAi.moveIntervalMs(BotDifficulty.EASY, Random(0L))
    val medium = BotAi.moveIntervalMs(BotDifficulty.MEDIUM, Random(0L))
    val hard = BotAi.moveIntervalMs(BotDifficulty.HARD, Random(0L))
    assertTrue(easy > medium)
    assertTrue(medium > hard)
    assertTrue(hard >= 1250L)
    assertTrue(medium >= 2100L)
    assertTrue(easy >= 3200L)
  }
}
