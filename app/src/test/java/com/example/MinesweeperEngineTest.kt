package com.example

import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.MinesweeperSolver
import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.GameMode
import com.example.game.model.HintKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MinesweeperEngineTest {

  @Test
  fun firstTapSafeZoneHasZeroMinesAndCorrectCount() {
    val config = BoardConfig(rows = 9, cols = 9, mines = 10)
    val startIdx = config.indexOf(4, 4)
    val generated = MinesweeperEngine.generateBoard(
      config = config,
      safeIndex = startIdx,
      requireNoGuess = false,
      random = Random(42),
    )
    assertEquals(10, generated.cells.count { it.isMine })
    for (dr in -1..1) {
      for (dc in -1..1) {
        assertFalse(generated.cells[config.indexOf(4 + dr, 4 + dc)].isMine)
      }
    }
    assertEquals(0, generated.cells[startIdx].adjacentMines)
  }

  @Test
  fun livesModeDefusesUntilLastLife() {
    val config = BoardConfig(rows = 2, cols = 3, mines = 3, maxLives = 3)
    val cells = listOf(
      Cell(isMine = true),
      Cell(isMine = true),
      Cell(isMine = true),
      Cell(isMine = false, adjacentMines = 3),
      Cell(isMine = false, adjacentMines = 3),
      Cell(isMine = false, adjacentMines = 3),
    )

    val hit1 = MinesweeperEngine.reveal(cells, config, 0, GameMode.LIVES, livesRemaining = 3)
    assertTrue(hit1.defusedMine)
    assertFalse(hit1.hitMine)
    assertEquals(2, hit1.livesRemaining)
    assertTrue(hit1.cells[0].isDefused)

    val hit2 = MinesweeperEngine.reveal(hit1.cells, config, 1, GameMode.LIVES, livesRemaining = hit1.livesRemaining)
    assertTrue(hit2.defusedMine)
    assertFalse(hit2.hitMine)
    assertEquals(1, hit2.livesRemaining)

    val hit3 = MinesweeperEngine.reveal(hit2.cells, config, 2, GameMode.LIVES, livesRemaining = hit2.livesRemaining)
    assertTrue(hit3.hitMine)
    assertEquals(0, hit3.livesRemaining)
    assertTrue(hit3.cells[2].isExploded)
  }

  @Test
  fun chordRevealsSafeNeighborsAndAutoFlagsMinesOnWin() {
    val config = BoardConfig(rows = 3, cols = 3, mines = 1)
    // Mine at (0,0), center (1,1) already revealed with adj=1, (0,0) flagged
    val base = MutableList(9) { i ->
      val r = i / 3
      val c = i % 3
      val isMine = r == 0 && c == 0
      val adj = if (!isMine && r <= 1 && c <= 1) 1 else 0
      Cell(isMine = isMine, adjacentMines = adj)
    }
    base[0] = base[0].copy(mark = CellMark.FLAG)
    base[4] = base[4].copy(isRevealed = true)

    val outcome = MinesweeperEngine.chord(base, config, 4, GameMode.CLASSIC, livesRemaining = 1)
    assertNotNull(outcome)
    assertTrue(outcome!!.won)
    assertFalse(outcome.hitMine)
    assertEquals(8, outcome.safeRevealedCount)
    assertEquals(CellMark.FLAG, outcome.cells[0].mark)
  }

  @Test
  fun toggleMarkCyclesCorrectly() {
    val cells = listOf(Cell())
    val (c1, f1) = MinesweeperEngine.toggleMark(cells, 0, questionMarkEnabled = true)!!
    assertEquals(CellMark.FLAG, c1[0].mark)
    assertEquals(1, f1)

    val (c2, f2) = MinesweeperEngine.toggleMark(c1, 0, questionMarkEnabled = true)!!
    assertEquals(CellMark.QUESTION, c2[0].mark)
    assertEquals(0, f2)

    val (c3, f3) = MinesweeperEngine.toggleMark(c2, 0, questionMarkEnabled = true)!!
    assertEquals(CellMark.NONE, c3[0].mark)
    assertEquals(0, f3)

    val (c4, _) = MinesweeperEngine.toggleMark(cells, 0, questionMarkEnabled = false)!!
    val (c5, _) = MinesweeperEngine.toggleMark(c4, 0, questionMarkEnabled = false)!!
    assertEquals(CellMark.NONE, c5[0].mark)
  }

  @Test
  fun solverGeneratesVerifiedNoGuessBeginnerBoardAndFindsHint() {
    val config = BoardConfig(rows = 9, cols = 9, mines = 10)
    val startIdx = config.indexOf(4, 4)
    val generated = MinesweeperEngine.generateBoard(
      config = config,
      safeIndex = startIdx,
      requireNoGuess = true,
      random = Random(7),
      maxAttempts = 120,
    )
    assertTrue(generated.verifiedNoGuess)

    val firstReveal = MinesweeperEngine.reveal(generated.cells, config, startIdx, GameMode.NO_GUESS, 1)
    val hint = MinesweeperSolver.findHint(firstReveal.cells, config)
    assertNotNull(hint)
    if (hint!!.kind == HintKind.MINE) {
      assertTrue(firstReveal.cells[hint.index].isMine)
    } else {
      assertFalse(firstReveal.cells[hint.index].isMine)
    }
  }

  @Test
  fun fogMaskHidesDistantUnrevealedCells() {
    val config = BoardConfig(rows = 9, cols = 9, mines = 5)
    val cells = MinesweeperEngine.createEmptyBoard(config).toMutableList()
    val center = config.indexOf(4, 4)
    cells[center] = cells[center].copy(isRevealed = true, adjacentMines = 1)
    val mask = MinesweeperEngine.computeFogMask(cells, config, center, revealAll = false)
    assertTrue(mask[config.indexOf(4, 4)])
    assertTrue(mask[config.indexOf(2, 2)]) // distance 2 from last revealed
    assertFalse(mask[config.indexOf(0, 0)]) // far corner stays fogged
  }

  @Test
  fun smartAutoFlagMarksObviousMinesOnlyWhenCountsMatch() {
    val config = BoardConfig(rows = 2, cols = 2, mines = 2)
    // (0,0) revealed adj=2, (0,1) & (1,0) hidden mines, (1,1) revealed safe
    val cells = listOf(
      Cell(isRevealed = true, adjacentMines = 2),
      Cell(isMine = true),
      Cell(isMine = true),
      Cell(isRevealed = true, adjacentMines = 2),
    )

    val res = MinesweeperEngine.autoFlagObviousNeighbors(cells, config, 0)
    assertNotNull(res)
    val (updated, totalFlags, newlyFlagged) = res!!
    assertEquals(2, totalFlags)
    assertEquals(2, newlyFlagged)
    assertEquals(CellMark.FLAG, updated[1].mark)
    assertEquals(CellMark.FLAG, updated[2].mark)

    // Calling again once all mines are flagged returns null
    val second = MinesweeperEngine.autoFlagObviousNeighbors(updated, config, 0)
    assertEquals(null, second)
  }
}
