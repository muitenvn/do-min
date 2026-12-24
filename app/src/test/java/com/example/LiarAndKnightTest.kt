package com.example

import com.example.game.engine.Knight8Topology
import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.MinesweeperSolver
import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.GameMode
import com.example.game.model.HintKind
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiarAndKnightTest {

  @Test
  fun liarGenerationNeverLiesOnZeroOrStartCellAndStaysWithinBounds() {
    val config = BoardConfig(rows = 10, cols = 10, mines = 18)
    val startIdx = config.indexOf(4, 4)
    val generated = MinesweeperEngine.generateBoard(
      config = config,
      safeIndex = startIdx,
      requireNoGuess = false,
      random = Random(314L),
      liarRate = 0.28f,
    )

    val cells = generated.cells
    val liars = cells.filter { it.isLiarClue }
    assertTrue("LIAR board should contain at least one lying clue", liars.isNotEmpty())
    assertFalse("Start cell must stay honest", cells[startIdx].isLiarClue)

    for (i in cells.indices) {
      val c = cells[i]
      if (c.isMine) {
        assertEquals(0, c.clueDelta)
        continue
      }
      if (c.adjacentMines == 0) {
        assertEquals("Zero clues must never lie", 0, c.clueDelta)
        assertEquals(0, c.displayClue)
      }
      if (c.adjacentMines == 1 && c.isLiarClue) {
        assertEquals("A true 1 must only lie upward to 2", 1, c.clueDelta)
        assertEquals(2, c.displayClue)
      }
      assertTrue("clueDelta must be in -1..1", c.clueDelta in -1..1)
      val neighborCount = MinesweeperEngine.neighborIndices(config, i).size
      assertTrue("displayClue must stay in 0..neighborCount", c.displayClue in 0..neighborCount)
    }
  }

  @Test
  fun liarChordFollowsDisplayClueRatherThanHiddenTruth() {
    // Center (0,0) has true adjacentMines = 1, lying +1 so displayClue = 2.
    val config = BoardConfig(rows = 2, cols = 2, mines = 1)
    val cells = listOf(
      Cell(isRevealed = true, adjacentMines = 1, clueDelta = 1),
      Cell(isMine = true, mark = CellMark.FLAG, flagCount = 1),
      Cell(isMine = false, adjacentMines = 1),
      Cell(isMine = false, adjacentMines = 1),
    )

    // Only 1 flag placed -> does not match visible 2, so chord must NOT fire (never leaks truth!)
    assertNull(MinesweeperEngine.chord(cells, config, 0, GameMode.LIAR, livesRemaining = 1))

    // With 2 flags matching displayClue = 2, chord opens the remaining safe cell.
    val twoFlagged = cells.toMutableList().also {
      it[2] = it[2].copy(mark = CellMark.FLAG, flagCount = 1)
    }
    val out = MinesweeperEngine.chord(twoFlagged, config, 0, GameMode.LIAR, livesRemaining = 1)
    assertNotNull(out)
    assertTrue(out!!.cells[3].isRevealed)
  }

  @Test
  fun liarSolverOnlyReturnsStrictlyGuaranteedHints() {
    val config = BoardConfig(rows = 2, cols = 2, mines = 2)
    // Display clue 2 with 0 flags and 2 unknowns: minTrue = 1, so neither tile is strictly guaranteed mine!
    val ambiguous = listOf(
      Cell(isRevealed = true, adjacentMines = 2, clueDelta = 0),
      Cell(isMine = true),
      Cell(isMine = true),
      Cell(isRevealed = true, adjacentMines = 2, clueDelta = 0),
    )
    // Note: global minecount sees 2 mines remaining and 2 unknowns -> MINE IS strictly guaranteed by exact total mines!
    val globalHint = MinesweeperSolver.findLiarHint(ambiguous, config)
    assertEquals(HintKind.MINE, globalHint?.kind)

    // Local ambiguous board where global minecount does not force a move
    val biggerConfig = BoardConfig(rows = 3, cols = 3, mines = 2)
    val localAmbiguous = MutableList(9) { Cell() }
    localAmbiguous[0] = Cell(isRevealed = true, adjacentMines = 1, clueDelta = 1) // displays 2
    localAmbiguous[1] = Cell(isRevealed = true, adjacentMines = 1, clueDelta = 0)
    localAmbiguous[3] = Cell(isRevealed = true, adjacentMines = 1, clueDelta = 0)
    // Neighbor (1,1) is only 1 unknown for (0,0) displaying 2 (minTrue=1, unknowns=1 -> guaranteed MINE!)
    val forcedMine = MinesweeperSolver.findLiarHint(localAmbiguous, biggerConfig)
    assertEquals(HintKind.MINE, forcedMine?.kind)
    assertEquals(4, forcedMine?.index)

    // Guaranteed SAFE when placedFlags reaches displayClue + 1
    val safeBoard = MutableList(9) { Cell() }
    safeBoard[0] = Cell(isRevealed = true, adjacentMines = 2, clueDelta = -1) // displays 1, maxTrue = 2
    safeBoard[1] = Cell(isMine = true, mark = CellMark.FLAG, flagCount = 1)
    safeBoard[3] = Cell(isMine = true, mark = CellMark.FLAG, flagCount = 1)
    // (1,1) = index 4 is unflagged unknown -> safe because placedFlags (2) == maxTrue (2)
    val forcedSafe = MinesweeperSolver.findLiarHint(safeBoard, biggerConfig)
    assertEquals(HintKind.SAFE, forcedSafe?.kind)
    assertEquals(4, forcedSafe?.index)
  }

  @Test
  fun knightGenerateBoardUsesExactKnightJumpSafeZoneAndClues() {
    val config = BoardConfig(rows = 8, cols = 8, mines = 10)
    val startIdx = config.indexOf(4, 4)
    val generated = MinesweeperEngine.generateBoard(
      config = config,
      safeIndex = startIdx,
      requireNoGuess = false,
      random = Random(99L),
      topology = Knight8Topology,
    )

    val cells = generated.cells
    assertEquals(config.mines, cells.count { it.isMine })
    assertFalse(cells[startIdx].isMine)

    val buf = IntArray(Knight8Topology.maxNeighbors)
    val safeCount = Knight8Topology.fillNeighbors(config, startIdx, buf)
    assertEquals(8, safeCount)
    for (k in 0 until safeCount) {
      val n = buf[k]
      assertFalse("Knight safe zone tile must not contain a mine", cells[n].isMine)
      val dr = abs(config.rowOf(n) - 4)
      val dc = abs(config.colOf(n) - 4)
      assertTrue((dr == 2 && dc == 1) || (dr == 1 && dc == 2))
    }

    for (i in cells.indices) {
      if (cells[i].isMine) continue
      val nCount = Knight8Topology.fillNeighbors(config, i, buf)
      var expected = 0
      for (k in 0 until nCount) {
        if (cells[buf[k]].isMine) expected++
      }
      assertEquals("Knight clue mismatch at $i", expected, cells[i].adjacentMines)
    }
  }

  @Test
  fun knightChordOnlyTouchesKnightLandingSquares() {
    val config = BoardConfig(rows = 5, cols = 5, mines = 2)
    val cells = MutableList(config.totalCells) { Cell() }
    val centerIdx = config.indexOf(2, 2)
    val knightMineIdx = config.indexOf(0, 1) // (-2, -1) knight jump from (2,2)
    val adjacentDecoyIdx = config.indexOf(2, 3) // orthogonally adjacent, NOT a knight jump!
    cells[centerIdx] = Cell(isRevealed = true, adjacentMines = 1)
    cells[knightMineIdx] = Cell(isMine = true, mark = CellMark.FLAG, flagCount = 1)
    cells[adjacentDecoyIdx] = Cell(isMine = true)

    val outcome = MinesweeperEngine.chord(
      cells = cells,
      config = config,
      centerIndex = centerIdx,
      mode = GameMode.KNIGHT,
      livesRemaining = 1,
      topology = Knight8Topology,
    )
    assertNotNull(outcome)
    assertFalse("Knight chord must not touch orthogonal decoy mine", outcome!!.hitMine)
    assertFalse(outcome.cells[adjacentDecoyIdx].isRevealed)
    assertTrue("Knight chord must reveal other knight landing tile", outcome.cells[config.indexOf(0, 3)].isRevealed)
  }
}
