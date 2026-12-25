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

  @Test
  fun allFourFactionsSpawnInDistinctCorners() {
    val config = BoardConfig(rows = 12, cols = 12, mines = 16)
    val spawns = (0..3).map { TerritoryEngine.spawnIndexFor(config, it) }
    assertEquals(4, spawns.toSet().size)
    assertEquals(config.indexOf(10, 1), spawns[FactionIds.PLAYER])
    assertEquals(config.indexOf(1, 10), spawns[FactionIds.BOT_1])
    assertEquals(config.indexOf(1, 1), spawns[FactionIds.BOT_2])
    assertEquals(config.indexOf(10, 10), spawns[FactionIds.BOT_3])
  }

  @Test
  fun botAiOnlyActsOnOwnFrontierAndIgnoresGlobalPlayerClues() {
    val config = BoardConfig(rows = 8, cols = 8, mines = 1)
    val mines = BooleanArray(config.totalCells)
    // Mine near player corner (0, 1)
    mines[config.indexOf(0, 1)] = true
    val adj = com.example.game.engine.MinesweeperEngine.computeAdjacents(
      config,
      mines,
      com.example.game.engine.Square8Topology,
    )
    val cells = MutableList(config.totalCells) { i ->
      com.example.game.model.Cell(isMine = mines[i], adjacentMines = adj[i])
    }
    val owners = MutableList(config.totalCells) { FactionIds.NEUTRAL }
    val buildings = List(config.totalCells) { BuildingType.NONE }

    // Player owns (0,0) with an obvious deterministic clue pointing at (0,1)
    val pIdx = config.indexOf(0, 0)
    cells[pIdx] = cells[pIdx].copy(isRevealed = true)
    owners[pIdx] = FactionIds.PLAYER

    // Bot owns only bottom-right corner (7,7) — far from player's clue
    val bIdx = config.indexOf(7, 7)
    cells[bIdx] = cells[bIdx].copy(isRevealed = true)
    owners[bIdx] = FactionIds.BOT_1
    val allowedFrontier = setOf(
      config.indexOf(6, 6),
      config.indexOf(6, 7),
      config.indexOf(7, 6),
    )

    val botFaction = FactionState(
      id = FactionIds.BOT_1,
      isPlayer = false,
      difficulty = BotDifficulty.HARD,
      resources = 0.0,
    )
    repeat(10) { step ->
      val action = TerritoryEngine.chooseBotAction(
        cells = cells,
        owners = owners,
        buildings = buildings,
        config = config,
        faction = botFaction,
        random = Random(100 + step),
      )
      assertNotNull(action)
      val targetIdx = when (action) {
        is com.example.game.engine.TerritoryBotAction.Reveal -> action.index
        is com.example.game.engine.TerritoryBotAction.Flag -> action.index
        is com.example.game.engine.TerritoryBotAction.Build -> action.index
        null -> -1
      }
      assertTrue(
        "Bot must only act inside its own frontier, got $targetIdx",
        targetIdx in allowedFrontier,
      )
    }
  }

  @Test
  fun botRevealIgnoresPlayerFlagsWhenRespectFlagsIsFalse() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 0)
    val cells = MutableList(16) {
      Cell(isMine = false, adjacentMines = 0, mark = if (it == 5) com.example.game.model.CellMark.FLAG else com.example.game.model.CellMark.NONE)
    }
    val owners = MutableList(16) { FactionIds.NEUTRAL }
    val buildings = MutableList(16) { BuildingType.NONE }
    val craters = MutableList(16) { false }

    val blockedForPlayer = TerritoryEngine.revealForFaction(
      cells = cells,
      owners = owners,
      buildings = buildings,
      craters = craters,
      radarMarks = emptySet(),
      config = config,
      targetIndex = 5,
      factionId = FactionIds.PLAYER,
      respectFlags = true,
    )
    assertFalse(blockedForPlayer.didChange)

    val botResult = TerritoryEngine.revealForFaction(
      cells = cells,
      owners = owners,
      buildings = buildings,
      craters = craters,
      radarMarks = emptySet(),
      config = config,
      targetIndex = 5,
      factionId = FactionIds.BOT_1,
      respectFlags = false,
    )
    assertTrue(botResult.didChange)
    assertEquals(FactionIds.BOT_1, botResult.owners[5])
  }

  @Test
  fun collapseReportsChangedSurvivingCluesAndFlagBonusAppliesOnlyToPlayer() {
    val config = BoardConfig(rows = 5, cols = 5, mines = 1)
    val mines = BooleanArray(25)
    mines[config.indexOf(2, 2)] = true
    val adj = com.example.game.engine.MinesweeperEngine.computeAdjacents(
      config,
      mines,
      com.example.game.engine.Square8Topology,
    )
    val cells = MutableList(25) { i -> Cell(isMine = mines[i], adjacentMines = adj[i]) }
    val owners = MutableList(25) { FactionIds.NEUTRAL }
    val buildings = MutableList(25) { BuildingType.NONE }
    val craters = MutableList(25) { false }

    // BOT_1 owns a 2-tile cluster touching mine (2,2) on the left: (2,0), (2,1)
    listOf(config.indexOf(2, 0), config.indexOf(2, 1)).forEach {
      owners[it] = FactionIds.BOT_1
      cells[it] = cells[it].copy(isRevealed = true)
    }
    // PLAYER owns a surviving tile right above the mine (1,2) — its adjacentMines is 1 before collapse
    val playerTile = config.indexOf(1, 2)
    owners[playerTile] = FactionIds.PLAYER
    cells[playerTile] = cells[playerTile].copy(isRevealed = true)

    val res = TerritoryEngine.revealForFaction(
      cells = cells,
      owners = owners,
      buildings = buildings,
      craters = craters,
      radarMarks = emptySet(),
      config = config,
      targetIndex = config.indexOf(2, 2),
      factionId = FactionIds.BOT_1,
      random = Random(7),
      respectFlags = false,
    )
    assertTrue(res.hitMine)
    // Mine moved out of (2,2) into (2,0) or (2,1), so (1,2) sees a changed clue count (1 -> 0) if moved to (2,0)
    if (res.cells[playerTile].adjacentMines != cells[playerTile].adjacentMines) {
      assertTrue(playerTile in res.changedClueIndices)
    }

    // End-of-match flag bonus counts ONLY unrevealed mines flagged by player
    val flagCells = listOf(
      Cell(isMine = true, isRevealed = false, mark = com.example.game.model.CellMark.FLAG),
      Cell(isMine = true, isRevealed = false, mark = com.example.game.model.CellMark.FLAG),
      Cell(isMine = false, isRevealed = false, mark = com.example.game.model.CellMark.FLAG),
    )
    val scored = TerritoryEngine.applyEndOfMatchFlagBonus(
      factions = listOf(
        FactionState(id = FactionIds.PLAYER, isPlayer = true, dominance = 10.0),
        FactionState(id = FactionIds.BOT_1, isPlayer = false, dominance = 12.0),
      ),
      cells = flagCells,
    )
    assertEquals(2, scored[0].correctFlags)
    assertEquals(4, scored[0].flagBonus)
    assertEquals(14, scored[0].displayDominance)
    assertEquals(0, scored[1].flagBonus)
    assertEquals(12, scored[1].displayDominance)
  }

  @Test
  fun bfsCapLimitsSingleMoveExpansionFairly() {
    val config = BoardConfig(rows = 8, cols = 8, mines = 0)
    val cells = MutableList(64) { Cell(isMine = false, adjacentMines = 0) }
    val owners = MutableList(64) { FactionIds.NEUTRAL }
    val buildings = MutableList(64) { BuildingType.NONE }
    val craters = MutableList(64) { false }

    val result = TerritoryEngine.revealForFaction(
      cells = cells,
      owners = owners,
      buildings = buildings,
      craters = craters,
      radarMarks = emptySet(),
      config = config,
      targetIndex = 0,
      factionId = FactionIds.BOT_1,
      maxClaimPerReveal = TerritoryEngine.MAX_FLOOD_CLAIM_PER_MOVE,
    )
    assertTrue(result.didChange)
    assertEquals(TerritoryEngine.MAX_FLOOD_CLAIM_PER_MOVE, result.claimedCount)
    assertEquals(TerritoryEngine.MAX_FLOOD_CLAIM_PER_MOVE, result.owners.count { it == FactionIds.BOT_1 })
  }

  @Test
  fun initialMatchProvidesGuaranteedPlayerOpeningAcrossSeeds() {
    val config = BoardConfig(rows = 14, cols = 14, mines = 32, timeLimitSeconds = 180)
    for (seed in listOf(1L, 42L, 99L, 777L)) {
      val (cells, state) = TerritoryEngine.createInitialMatch(
        config = config,
        botCount = 3,
        botDifficulty = BotDifficulty.MEDIUM,
        seed = seed,
      )
      val hint = TerritoryEngine.findPlayerFrontierHint(cells, state.owners, config)
      assertNotNull("Seed $seed should give player a guaranteed opening move", hint)
    }
  }

  @Test
  fun frontierHintRecognizesUnexpandedZeroTileAsSafe() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 0)
    val cells = MutableList(16) { Cell(isMine = false, adjacentMines = 0) }
    val owners = MutableList(16) { FactionIds.NEUTRAL }
    cells[0] = cells[0].copy(isRevealed = true)
    owners[0] = FactionIds.PLAYER

    val hint = TerritoryEngine.findPlayerFrontierHint(cells, owners, config)
    assertNotNull(hint)
    assertEquals(com.example.game.model.HintKind.SAFE, hint!!.kind)
    assertTrue(hint.index in setOf(1, 4, 5))
  }

  @Test
  fun territoryBotIgnoresHiddenMineLayoutAndUsesOnlyVisibleClues() {
    val config = BoardConfig(rows = 4, cols = 4, mines = 3)
    val boardA = MutableList(16) { i ->
      when (i) {
        0 -> Cell(isRevealed = true, adjacentMines = 1)
        1 -> Cell(isRevealed = true, adjacentMines = 1)
        4 -> Cell(isMine = true, adjacentMines = 6)
        5 -> Cell(isMine = false, adjacentMines = 7)
        else -> Cell(isMine = i % 2 == 0, adjacentMines = i % 5)
      }
    }
    val boardB = boardA.map { c ->
      if (c.isRevealed) c else c.copy(isMine = !c.isMine, mineCount = if (!c.isMine) 2 else 0, adjacentMines = 8)
    }
    val owners = MutableList(16) { FactionIds.NEUTRAL }.apply {
      this[0] = FactionIds.BOT_1
      this[1] = FactionIds.BOT_1
    }
    val buildings = List(16) { BuildingType.NONE }

    for (diff in BotDifficulty.entries) {
      val faction = FactionState(id = FactionIds.BOT_1, isPlayer = false, difficulty = diff, resources = 0.0)
      for (seed in 0L..12L) {
        val a = TerritoryEngine.chooseBotAction(boardA, owners, buildings, config, faction, Random(seed))
        val b = TerritoryEngine.chooseBotAction(boardB, owners, buildings, config, faction, Random(seed))
        assertEquals("Territory bot $diff seed $seed must ignore hidden layout", a, b)
      }
    }
  }

  @Test
  fun territoryBotIntervalsScaleBalancedAcrossDifficulties() {
    val easy = TerritoryEngine.moveIntervalMs(BotDifficulty.EASY, Random(0L))
    val medium = TerritoryEngine.moveIntervalMs(BotDifficulty.MEDIUM, Random(0L))
    val hard = TerritoryEngine.moveIntervalMs(BotDifficulty.HARD, Random(0L))
    assertTrue(easy > medium)
    assertTrue(medium > hard)
    assertTrue(hard >= 2200L)
    assertTrue(medium >= 3500L)
    assertTrue(easy >= 5200L)
  }
}
