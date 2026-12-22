package com.example

import androidx.compose.ui.geometry.Offset
import com.example.game.engine.Hex6Topology
import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.MinesweeperSolver
import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.GameMode
import com.example.game.model.HintKind
import com.example.game.ui.HexLayout
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HexAndMultiMineTest {

  @Test
  fun hexLayoutRoundTripsEvenAndOddRowsAndRejectsOutOfBounds() {
    val rows = 7
    val cols = 6
    val hexWidth = 48f
    val origin = Offset(16f, 24f)

    for (r in 0 until rows) {
      for (c in 0 until cols) {
        val center = HexLayout.centerOf(origin, hexWidth, r, c)
        val expected = r * cols + c
        assertEquals("Center hit-test mismatch at ($r,$c)", expected, HexLayout.hitTest(center, origin, hexWidth, rows, cols))
        // Slightly off-center tap inside the same hex
        val nudged = Offset(center.x + hexWidth * 0.18f, center.y - hexWidth * 0.14f)
        assertEquals("Nudged hit-test mismatch at ($r,$c)", expected, HexLayout.hitTest(nudged, origin, hexWidth, rows, cols))
      }
    }

    assertEquals(-1, HexLayout.hitTest(Offset(-200f, -200f), origin, hexWidth, rows, cols))
    assertEquals(-1, HexLayout.hitTest(Offset(2000f, 2000f), origin, hexWidth, rows, cols))
    assertTrue(HexLayout.totalWidth(cols, hexWidth) > cols * hexWidth)
    assertTrue(HexLayout.totalHeight(rows, hexWidth) > rows * hexWidth * 0.5f)
  }

  @Test
  fun hexGenerateBoardRespectsSafeZoneAndExactSixNeighbors() {
    val config = BoardConfig(rows = 9, cols = 9, mines = 12)
    val startIdx = config.indexOf(4, 4)
    val generated = MinesweeperEngine.generateBoard(
      config = config,
      safeIndex = startIdx,
      requireNoGuess = false,
      random = Random(123L),
      topology = Hex6Topology,
    )

    val cells = generated.cells
    assertEquals(config.totalCells, cells.size)
    assertEquals(config.mines, cells.count { it.isMine })
    assertFalse(cells[startIdx].isMine)

    val buf = IntArray(Hex6Topology.maxNeighbors)
    val safeNeighbors = Hex6Topology.fillNeighbors(config, startIdx, buf)
    assertEquals(6, safeNeighbors)
    for (k in 0 until safeNeighbors) {
      assertFalse("Safe hex neighbor must not contain a mine", cells[buf[k]].isMine)
    }

    for (i in cells.indices) {
      if (cells[i].isMine) continue
      val nCount = Hex6Topology.fillNeighbors(config, i, buf)
      var expectedAdj = 0
      for (k in 0 until nCount) {
        if (cells[buf[k]].isMine) expectedAdj++
      }
      assertEquals("Exact 6-neighbor clue mismatch at $i", expectedAdj, cells[i].adjacentMines)
      assertTrue(cells[i].adjacentMines in 0..6)
    }
  }

  @Test
  fun hexChordUsesSixNeighborsOnly() {
    val config = BoardConfig(rows = 3, cols = 3, mines = 1)
    val cells = MutableList(config.totalCells) { Cell() }
    val centerIdx = config.indexOf(1, 1) // odd row in odd-r: neighbors are (0,1),(0,2),(1,0),(1,2),(2,1),(2,2)
    val mineIdx = config.indexOf(0, 1)
    cells[mineIdx] = Cell(isMine = true, mineCount = 1, mark = CellMark.FLAG, flagCount = 1)
    cells[centerIdx] = Cell(isRevealed = true, adjacentMines = 1)
    // Put a decoy unflagged mine on (0,0), which is NOT adjacent to (1,1) in odd-r hex
    cells[config.indexOf(0, 0)] = Cell(isMine = true, mineCount = 1)

    val outcome = MinesweeperEngine.chord(
      cells = cells,
      config = config,
      centerIndex = centerIdx,
      mode = GameMode.HEX,
      livesRemaining = 1,
      topology = Hex6Topology,
    )
    assertNotNull(outcome)
    assertFalse("Hex chord must not touch diagonal (0,0)", outcome!!.hitMine)
    assertFalse(outcome.cells[config.indexOf(0, 0)].isRevealed)
    assertTrue(outcome.cells[config.indexOf(1, 2)].isRevealed)
  }

  @Test
  fun multiMineGenerateBoardMatchesTotalWeightAndComputesWeightedClues() {
    val config = BoardConfig(rows = 8, cols = 8, mines = 22)
    val startIdx = config.indexOf(3, 3)
    val generated = MinesweeperEngine.generateBoard(
      config = config,
      safeIndex = startIdx,
      requireNoGuess = false,
      random = Random(77L),
      maxMinesPerCell = 3,
    )

    val cells = generated.cells
    assertEquals(config.mines, cells.sumOf { it.effectiveMineCount })
    assertTrue(cells.all { it.effectiveMineCount in 0..3 })
    assertTrue("Multi-mine board should contain at least one stacked mine cell", cells.any { it.effectiveMineCount >= 2 })
    assertFalse(cells[startIdx].isMine)

    for (r in 0 until config.rows) {
      for (c in 0 until config.cols) {
        val idx = config.indexOf(r, c)
        if (cells[idx].isMine) continue
        var expected = 0
        for (dr in -1..1) {
          for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val nr = r + dr
            val nc = c + dc
            if (config.inBounds(nr, nc)) {
              expected += cells[config.indexOf(nr, nc)].effectiveMineCount
            }
          }
        }
        assertEquals("Weighted clue mismatch at ($r,$c)", expected, cells[idx].adjacentMines)
      }
    }
  }

  @Test
  fun multiMineToggleMarkCyclesUpToThreeWithAndWithoutQuestionMark() {
    val initial = listOf(Cell())

    // Without question mark: NONE -> 1 -> 2 -> 3 -> NONE
    val s1 = MinesweeperEngine.toggleMark(initial, 0, questionMarkEnabled = false, maxFlagsPerCell = 3)!!
    assertEquals(CellMark.FLAG, s1.first[0].mark)
    assertEquals(1, s1.second)

    val s2 = MinesweeperEngine.toggleMark(s1.first, 0, questionMarkEnabled = false, maxFlagsPerCell = 3)!!
    assertEquals(CellMark.FLAG, s2.first[0].mark)
    assertEquals(2, s2.second)

    val s3 = MinesweeperEngine.toggleMark(s2.first, 0, questionMarkEnabled = false, maxFlagsPerCell = 3)!!
    assertEquals(CellMark.FLAG, s3.first[0].mark)
    assertEquals(3, s3.second)

    val s4 = MinesweeperEngine.toggleMark(s3.first, 0, questionMarkEnabled = false, maxFlagsPerCell = 3)!!
    assertEquals(CellMark.NONE, s4.first[0].mark)
    assertEquals(0, s4.second)

    // With question mark: 3 -> QUESTION -> NONE
    val q1 = MinesweeperEngine.toggleMark(s3.first, 0, questionMarkEnabled = true, maxFlagsPerCell = 3)!!
    assertEquals(CellMark.QUESTION, q1.first[0].mark)
    assertEquals(0, q1.second)

    val q2 = MinesweeperEngine.toggleMark(q1.first, 0, questionMarkEnabled = true, maxFlagsPerCell = 3)!!
    assertEquals(CellMark.NONE, q2.first[0].mark)
    assertEquals(0, q2.second)
  }

  @Test
  fun multiMineAutoFlagAndChordOnlyActWhenStrictlyGuaranteed() {
    val config = BoardConfig(rows = 2, cols = 2, mines = 5)
    // Center (0,0) has 3 neighbors: (0,1), (1,0), (1,1)
    // Case 1: 1 unrevealed neighbor and remaining 2 -> guaranteed flagCount = 2
    val oneUnknown = listOf(
      Cell(isRevealed = true, adjacentMines = 5),
      Cell(isMine = true, mineCount = 3, mark = CellMark.FLAG, flagCount = 3),
      Cell(isRevealed = true, adjacentMines = 2),
      Cell(isMine = true, mineCount = 2),
    )
    val autoOne = MinesweeperEngine.autoFlagObviousNeighbors(oneUnknown, config, 0, maxMinesPerCell = 3)
    assertNotNull(autoOne)
    assertEquals(CellMark.FLAG, autoOne!!.first[3].mark)
    assertEquals(2, autoOne.first[3].effectiveFlagCount)
    assertEquals(5, autoOne.second)

    // Case 2: 2 unrevealed neighbors and remaining 3 -> ambiguous (could be 3+0 or 2+1), must NOT auto-flag
    val ambiguous = listOf(
      Cell(isRevealed = true, adjacentMines = 3),
      Cell(),
      Cell(),
      Cell(isRevealed = true, adjacentMines = 0),
    )
    assertNull(MinesweeperEngine.autoFlagObviousNeighbors(ambiguous, config, 0, maxMinesPerCell = 3))

    // Case 3: 2 unrevealed neighbors and remaining 6 -> both MUST be 3-mine stacks
    val fullStacks = listOf(
      Cell(isRevealed = true, adjacentMines = 6),
      Cell(isMine = true, mineCount = 3),
      Cell(isMine = true, mineCount = 3),
      Cell(isRevealed = true, adjacentMines = 0),
    )
    val autoFull = MinesweeperEngine.autoFlagObviousNeighbors(fullStacks, config, 0, maxMinesPerCell = 3)
    assertNotNull(autoFull)
    assertEquals(3, autoFull!!.first[1].effectiveFlagCount)
    assertEquals(3, autoFull.first[2].effectiveFlagCount)
    assertEquals(6, autoFull.second)

    // Case 4: chord succeeds once total adjacent flagCount equals clue
    val chordReady = listOf(
      Cell(isRevealed = true, adjacentMines = 2),
      Cell(isMine = true, mineCount = 2, mark = CellMark.FLAG, flagCount = 2),
      Cell(isMine = false, adjacentMines = 2),
      Cell(isMine = false, adjacentMines = 2),
    )
    val chordOut = MinesweeperEngine.chord(chordReady, config, 0, GameMode.MULTI_MINE, livesRemaining = 1)
    assertNotNull(chordOut)
    assertTrue(chordOut!!.won)
    assertFalse(chordOut.hitMine)
  }

  @Test
  fun multiMineSolverHintRespectsWeightedBounds() {
    val config = BoardConfig(rows = 2, cols = 2, mines = 3)
    // Ambiguous: 2 unknowns, remaining 3, max 3 -> no guaranteed hint
    val ambiguous = listOf(
      Cell(isRevealed = true, adjacentMines = 3),
      Cell(),
      Cell(),
      Cell(isRevealed = true, adjacentMines = 0),
    )
    assertNull(MinesweeperSolver.findMultiMineHint(ambiguous, config, maxMinesPerCell = 3))

    // Guaranteed mine: 1 unknown, remaining 2
    val mineGuaranteed = listOf(
      Cell(isRevealed = true, adjacentMines = 2),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isRevealed = true, adjacentMines = 0),
      Cell(isMine = true, mineCount = 2),
    )
    val mineHint = MinesweeperSolver.findMultiMineHint(mineGuaranteed, config, maxMinesPerCell = 3)
    assertEquals(HintKind.MINE, mineHint?.kind)
    assertEquals(3, mineHint?.index)

    // Guaranteed safe: flagCount already equals adjacentMines
    val safeGuaranteed = listOf(
      Cell(isRevealed = true, adjacentMines = 3),
      Cell(isMine = true, mineCount = 3, mark = CellMark.FLAG, flagCount = 3),
      Cell(isMine = false, adjacentMines = 3),
      Cell(isRevealed = true, adjacentMines = 0),
    )
    val safeHint = MinesweeperSolver.findMultiMineHint(safeGuaranteed, config, maxMinesPerCell = 3)
    assertEquals(HintKind.SAFE, safeHint?.kind)
    assertEquals(2, safeHint?.index)
  }

  @Test
  fun multiMineWinDetectionUsesSafeCellCountNotConfigMines() {
    // 4 cells, 1 tile holding 3 mines -> total mines weight = 3, actual safe cells = 3 (NOT 4 - 3 = 1!)
    val config = BoardConfig(rows = 2, cols = 2, mines = 3)
    val board = listOf(
      Cell(isMine = true, mineCount = 3),
      Cell(isMine = false, adjacentMines = 3),
      Cell(isMine = false, adjacentMines = 3),
      Cell(isMine = false, adjacentMines = 3),
    )

    val firstReveal = MinesweeperEngine.reveal(board, config, 1, GameMode.MULTI_MINE, livesRemaining = 1)
    assertFalse("Must NOT win after revealing only 1 of 3 safe tiles", firstReveal.won)

    val secondReveal = MinesweeperEngine.reveal(firstReveal.cells, config, 2, GameMode.MULTI_MINE, livesRemaining = 1)
    assertFalse("Must NOT win after revealing 2 of 3 safe tiles", secondReveal.won)

    val thirdReveal = MinesweeperEngine.reveal(secondReveal.cells, config, 3, GameMode.MULTI_MINE, livesRemaining = 1)
    assertTrue("Must win after revealing all 3 safe tiles", thirdReveal.won)
    assertEquals(3, thirdReveal.cells[0].effectiveFlagCount)
    assertEquals(3, thirdReveal.flaggedCount)
  }
}
