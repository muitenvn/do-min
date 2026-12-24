package com.example

import com.example.game.engine.DelveEngine
import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.SeismicEngine
import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.DelveState
import com.example.game.model.DelveUpgrade
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExclusiveModesTest {

  @Test
  fun seismicNonFatalQuakeClearsCraterRecomputesCluesAndReportsChangedCells() {
    val config = BoardConfig(rows = 5, cols = 5, mines = 3)
    val cells = MutableList(config.totalCells) { Cell() }
    val hitIdx = config.indexOf(2, 2)
    val adjMineIdx = config.indexOf(2, 3)
    val farMineIdx = config.indexOf(0, 0)
    val revealedClueIdx = config.indexOf(2, 1) // adjacent to hitIdx (2,2), starts at adj = 1

    cells[hitIdx] = Cell(isMine = true, mineCount = 1)
    cells[adjMineIdx] = Cell(isMine = true, mineCount = 1)
    cells[farMineIdx] = Cell(isMine = true, mineCount = 1)
    val mines = BooleanArray(config.totalCells) { cells[it].isMine }
    val initialAdj = MinesweeperEngine.computeAdjacents(config, mines)
    for (i in cells.indices) {
      cells[i] = cells[i].copy(adjacentMines = initialAdj[i])
    }
    cells[revealedClueIdx] = cells[revealedClueIdx].copy(isRevealed = true)

    val out = SeismicEngine.triggerQuake(
      cells = cells,
      config = config,
      hitIndex = hitIdx,
      livesRemaining = 3,
      random = Random(42L),
    )

    assertFalse(out.hitFatal)
    assertEquals(2, out.livesRemaining)
    assertFalse("Hit mine must become a safe crater", out.cells[hitIdx].isMine)
    assertTrue("Crater must be revealed", out.cells[hitIdx].isRevealed)
    assertTrue("At least the hit mine should be neutralized", out.craterIndices.contains(hitIdx))

    // Verify every clue on the board accurately reflects the post-quake mine layout
    val postMines = BooleanArray(config.totalCells) { out.cells[it].isMine }
    val expectedAdj = MinesweeperEngine.computeAdjacents(config, postMines)
    for (i in out.cells.indices) {
      if (!out.cells[i].isMine) {
        assertEquals("Clue mismatch after quake at $i", expectedAdj[i], out.cells[i].adjacentMines)
      }
    }
    // Previously revealed clue adjacent to removed crater should be reported if its count changed
    if (out.cells[revealedClueIdx].adjacentMines != initialAdj[revealedClueIdx]) {
      assertTrue(revealedClueIdx in out.changedClueIndices)
    }
  }

  @Test
  fun seismicFatalQuakeRevealsMinesAndSetsZeroLives() {
    val config = BoardConfig(rows = 3, cols = 3, mines = 2)
    val cells = MutableList(config.totalCells) { Cell() }
    cells[0] = Cell(isMine = true, mineCount = 1)
    cells[8] = Cell(isMine = true, mineCount = 1)

    val out = SeismicEngine.triggerQuake(cells, config, hitIndex = 0, livesRemaining = 1)
    assertTrue(out.hitFatal)
    assertEquals(0, out.livesRemaining)
    assertTrue(out.cells[0].isExploded)
    assertTrue(out.cells[8].isRevealed)
  }

  @Test
  fun seismicNeverRelocatesOntoRevealedOrFlaggedTiles() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 2)
    val cells = MutableList(config.totalCells) { Cell() }
    cells[5] = Cell(isMine = true, mineCount = 1) // hit
    cells[6] = Cell(isMine = true, mineCount = 1) // movable
    // Mark every other cell revealed or flagged except index 15
    for (i in cells.indices) {
      if (i == 5 || i == 6 || i == 15) continue
      cells[i] = if (i % 2 == 0) {
        Cell(isRevealed = true, adjacentMines = 1)
      } else {
        Cell(mark = CellMark.FLAG, flagCount = 1)
      }
    }

    val out = SeismicEngine.triggerQuake(cells, config, hitIndex = 5, livesRemaining = 3, random = Random(9L))
    for (i in cells.indices) {
      if (i == 5 || i == 6 || i == 15) continue
      assertFalse("Seismic must never place a mine onto revealed or flagged tile $i", out.cells[i].isMine)
    }
  }

  @Test
  fun delveConfigScalesSafelyAcrossFloors() {
    val f1 = DelveEngine.configForFloor(1)
    val f6 = DelveEngine.configForFloor(6)
    val f25 = DelveEngine.configForFloor(25)

    assertTrue(f6.totalCells > f1.totalCells)
    assertTrue(f25.rows <= 16 && f25.cols <= 15)
    assertTrue(f25.mines in 6 until f25.totalCells - 8)
  }

  @Test
  fun delveDrillClearsSafe3x3AndAutoFlagsMinesWithoutHpLoss() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 2)
    val cells = MutableList(config.totalCells) { Cell() }
    cells[config.indexOf(1, 1)] = Cell(isMine = true, mineCount = 1)
    cells[config.indexOf(2, 2)] = Cell(isMine = true, mineCount = 1)
    val mines = BooleanArray(config.totalCells) { cells[it].isMine }
    val adj = MinesweeperEngine.computeAdjacents(config, mines)
    for (i in cells.indices) cells[i] = cells[i].copy(adjacentMines = adj[i])

    val (outcome, flaggedCount) = DelveEngine.drill3x3(
      cells = cells,
      config = config,
      centerIndex = config.indexOf(1, 2),
      livesRemaining = 2,
    )

    assertFalse(outcome.hitMine)
    assertEquals(2, outcome.livesRemaining)
    assertEquals(2, flaggedCount)
    assertEquals(CellMark.FLAG, outcome.cells[config.indexOf(1, 1)].mark)
    assertEquals(CellMark.FLAG, outcome.cells[config.indexOf(2, 2)].mark)
    assertTrue(outcome.cells[config.indexOf(1, 2)].isRevealed)
    assertTrue(outcome.cells[config.indexOf(0, 1)].isRevealed)
    assertTrue(outcome.cells[config.indexOf(2, 3)].isRevealed)
    assertFalse("Safe tile outside 3x3 blocked by clues must stay unrevealed", outcome.cells[config.indexOf(0, 0)].isRevealed)
    assertFalse(outcome.won)
  }

  @Test
  fun delveUpgradesEnforceGoldCostsMaxCapsAndFloorRefill() {
    val broke = DelveState(floor = 1, gold = 5)
    assertNull(DelveEngine.applyUpgrade(broke, DelveUpgrade.SCANNER))

    val rich = DelveState(floor = 1, gold = 200, hp = 2, maxHp = 3, scannerCharges = 0, scannerMaxCharges = 1)
    val withScan = DelveEngine.applyUpgrade(rich, DelveUpgrade.SCANNER)!!
    assertEquals(2, withScan.scannerMaxCharges)
    assertEquals(2, withScan.scannerCharges)

    val withShield = DelveEngine.applyUpgrade(withScan, DelveUpgrade.SHIELD)!!
    assertEquals(4, withShield.maxHp)
    assertEquals(3, withShield.hp)

    val withDrill = DelveEngine.applyUpgrade(withShield, DelveUpgrade.DRILL)!!
    assertEquals(1, withDrill.drillMaxCharges)
    assertEquals(1, withDrill.drillCharges)

    val withGreed = DelveEngine.applyUpgrade(withDrill, DelveUpgrade.GREED)!!
    assertEquals(1, withGreed.greedLevel)
    assertEquals(2, withGreed.goldPerTile)

    val spent = withGreed.copy(scannerCharges = 0, drillCharges = 0, drillArmed = true, floorCleared = true)
    val nextFloor = DelveEngine.advanceToNextFloor(spent)
    assertEquals(2, nextFloor.floor)
    assertEquals(2, nextFloor.scannerCharges)
    assertEquals(1, nextFloor.drillCharges)
    assertFalse(nextFloor.drillArmed)
    assertFalse(nextFloor.floorCleared)
  }
}
