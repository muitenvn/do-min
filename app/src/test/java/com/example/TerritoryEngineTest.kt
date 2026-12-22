package com.example

import com.example.game.engine.BotDifficulty
import com.example.game.engine.TerritoryEngine
import com.example.game.model.BoardConfig
import com.example.game.model.BuildingType
import com.example.game.model.Cell
import com.example.game.model.FactionIds
import com.example.game.model.FactionState
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerritoryEngineTest {

  @Test
  fun initialMatchSpawnsDistinctSafeBastions() {
    val config = BoardConfig(rows = 14, cols = 14, mines = 24, timeLimitSeconds = 180)
    val (cells, state) = TerritoryEngine.createInitialMatch(
      config = config,
      botCount = 3,
      botDifficulty = BotDifficulty.MEDIUM,
      seed = 42L,
    )

    assertEquals(4, state.factions.size)
    for (fid in 0..3) {
      val sIdx = TerritoryEngine.spawnIndexFor(config, fid)
      assertFalse("Spawn cell for faction $fid must not be a mine", cells[sIdx].isMine)
      assertTrue("Spawn cell for faction $fid must be revealed", cells[sIdx].isRevealed)
      assertEquals(fid, state.owners[sIdx])
      assertTrue(state.factions[fid].ownedCount >= 9)
    }
  }

  @Test
  fun revealSafeTileClaimsNeutralAndPreservesEnemyTerritory() {
    val config = BoardConfig(rows = 5, cols = 5, mines = 0)
    val cells = MutableList(25) { Cell(isMine = false, adjacentMines = 0) }
    val owners = MutableList(25) { FactionIds.NEUTRAL }
    val buildings = MutableList(25) { BuildingType.NONE }
    val craters = MutableList(25) { false }

    // Pre-own bottom-right corner for BOT_1
    owners[24] = FactionIds.BOT_1
    cells[24] = cells[24].copy(isRevealed = true)

    val result = TerritoryEngine.revealForFaction(
      cells = cells,
      owners = owners,
      buildings = buildings,
      craters = craters,
      radarMarks = emptySet(),
      config = config,
      targetIndex = 0,
      factionId = FactionIds.PLAYER,
      random = Random(1),
    )

    assertTrue(result.didChange)
    assertFalse(result.hitMine)
    assertEquals(24, result.claimedCount)
    assertEquals(FactionIds.PLAYER, result.owners[0])
    assertEquals("Enemy tile must not be overwritten", FactionIds.BOT_1, result.owners[24])
  }

  @Test
  fun buildingPlacementDeductsResourcesAndIndustryMultipliesClusterOutput() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 0)
    val cells = List(16) { Cell(isMine = false, adjacentMines = 0, isRevealed = true) }
    val owners = MutableList(16) { FactionIds.NEUTRAL }.apply {
      this[5] = FactionIds.PLAYER
      this[1] = FactionIds.PLAYER
      this[4] = FactionIds.PLAYER
      this[6] = FactionIds.PLAYER
      this[9] = FactionIds.PLAYER
    }
    val buildings = List(16) { BuildingType.NONE }

    val tooExpensive = TerritoryEngine.placeBuilding(cells, owners, buildings, 5, FactionIds.PLAYER, BuildingType.FACTORY, 20.0)
    assertNull(tooExpensive)

    val built = TerritoryEngine.placeBuilding(cells, owners, buildings, 5, FactionIds.PLAYER, BuildingType.INDUSTRY, 40.0)
    assertNotNull(built)
    assertEquals(10.0, built!!.remainingResources, 0.001)
    assertEquals(BuildingType.INDUSTRY, built.buildings[5])

    val baseMetrics = TerritoryEngine.recomputeFactionMetrics(
      listOf(FactionState(id = FactionIds.PLAYER, isPlayer = true)),
      owners,
      buildings,
      config,
    )
    val indMetrics = TerritoryEngine.recomputeFactionMetrics(
      listOf(FactionState(id = FactionIds.PLAYER, isPlayer = true)),
      owners,
      built.buildings,
      config,
    )
    assertTrue(
      "Industry surrounded by owned tiles must raise resource generation rate",
      indMetrics[0].resourceRatePerSec > baseMetrics[0].resourceRatePerSec + 1.0,
    )
  }

  @Test
  fun mineExplosionCollapsesConnectedClusterOnlyAndDestroysBuildings() {
    val config = BoardConfig(rows = 5, cols = 5, mines = 1)
    val cells = MutableList(25) { Cell(isMine = false, adjacentMines = 0) }
    // Place mine at (0, 2) = index 2
    cells[2] = Cell(isMine = true, adjacentMines = 0)

    val owners = MutableList(25) { FactionIds.NEUTRAL }
    val buildings = MutableList(25) { BuildingType.NONE }
    val craters = MutableList(25) { false }

    // Connected cluster owned by PLAYER touching index 2: (0,0), (0,1), (1,1)
    listOf(0, 1, 6).forEach {
      owners[it] = FactionIds.PLAYER
      cells[it] = cells[it].copy(isRevealed = true)
    }
    buildings[0] = BuildingType.HOUSE
    buildings[6] = BuildingType.FACTORY

    // Disconnected PLAYER island at bottom-right (4,4) = index 24
    owners[24] = FactionIds.PLAYER
    cells[24] = cells[24].copy(isRevealed = true)
    buildings[24] = BuildingType.INDUSTRY

    val res = TerritoryEngine.revealForFaction(
      cells = cells,
      owners = owners,
      buildings = buildings,
      craters = craters,
      radarMarks = emptySet(),
      config = config,
      targetIndex = 2,
      factionId = FactionIds.PLAYER,
      random = Random(99),
    )

    assertTrue(res.hitMine)
    assertEquals(2, res.lostBuildings)
    // Connected cluster cleared and cratered
    listOf(0, 1, 6).forEach {
      assertEquals(FactionIds.NEUTRAL, res.owners[it])
      assertEquals(BuildingType.NONE, res.buildings[it])
      assertTrue(res.craters[it])
      assertFalse(res.cells[it].isRevealed)
    }
    // Disconnected island survives intact
    assertEquals(FactionIds.PLAYER, res.owners[24])
    assertEquals(BuildingType.INDUSTRY, res.buildings[24])
    assertFalse(res.craters[24])
    // At least one mine respawned locally
    assertTrue(res.cells.count { it.isMine } >= 1)
  }

  @Test
  fun radarTargetFindsAdjacentUnflaggedMineAndWinnerUsesTieBreakers() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 1)
    val cells = MutableList(16) { Cell(isMine = false, adjacentMines = 0) }
    cells[5] = Cell(isMine = true)
    val owners = MutableList(16) { FactionIds.NEUTRAL }.apply { this[4] = FactionIds.PLAYER }

    assertEquals(5, TerritoryEngine.findRadarTarget(cells, owners, emptySet(), config, FactionIds.PLAYER))
    assertEquals(-1, TerritoryEngine.findRadarTarget(cells, owners, setOf(5), config, FactionIds.PLAYER))

    val winner = TerritoryEngine.determineWinner(
      listOf(
        FactionState(id = FactionIds.PLAYER, isPlayer = true, dominance = 40.2, ownedCount = 12),
        FactionState(id = FactionIds.BOT_1, isPlayer = false, dominance = 40.9, ownedCount = 15),
        FactionState(id = FactionIds.BOT_2, isPlayer = false, dominance = 22.0, ownedCount = 10),
      ),
    )
    assertEquals(FactionIds.BOT_1, winner)
  }
}
