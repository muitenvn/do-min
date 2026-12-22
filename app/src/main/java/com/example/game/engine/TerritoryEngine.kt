package com.example.game.engine

import com.example.game.model.BoardConfig
import com.example.game.model.BuildingType
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.FactionIds
import com.example.game.model.FactionState
import com.example.game.model.HintKind
import com.example.game.model.TerritoryState
import kotlin.math.min
import kotlin.random.Random

data class TerritoryRevealResult(
  val cells: List<Cell>,
  val owners: List<Int>,
  val buildings: List<BuildingType>,
  val craters: List<Boolean>,
  val radarMarks: Set<Int>,
  val claimedCount: Int,
  val hitMine: Boolean,
  val collapsedIndices: List<Int>,
  val lostBuildings: Int,
  val didChange: Boolean,
)

data class TerritoryBuildResult(
  val buildings: List<BuildingType>,
  val remainingResources: Double,
)

sealed class TerritoryBotAction {
  data class Reveal(val index: Int) : TerritoryBotAction()
  data class Flag(val index: Int) : TerritoryBotAction()
  data class Build(val index: Int, val type: BuildingType) : TerritoryBotAction()
}

/**
 * Core rules for real-time Territory Conquest & Building mode.
 * Pure Kotlin, deterministic with seeded Random, zero Android dependencies.
 */
object TerritoryEngine {

  const val RADAR_INTERVAL_MS = 8000L
  private const val BASE_OWNED_RESOURCE_RATE = 0.16
  private const val BASE_OWNED_DOMINANCE_RATE = 0.22
  private const val HOUSE_RESOURCE_RATE = 1.8
  private const val HOUSE_DOMINANCE_RATE = 0.15
  private const val INDUSTRY_PER_NEIGHBOR_RESOURCE = 0.45
  private const val INDUSTRY_DOMINANCE_RATE = 0.30
  private const val FACTORY_DOMINANCE_RATE = 1.45

  private val ORTHO_DR = intArrayOf(-1, 1, 0, 0)
  private val ORTHO_DC = intArrayOf(0, 0, -1, 1)

  fun spawnIndexFor(config: BoardConfig, factionId: Int): Int {
    val r = when (factionId) {
      FactionIds.PLAYER -> (config.rows - 2).coerceAtLeast(0)
      FactionIds.BOT_1 -> 1.coerceAtMost(config.rows - 1)
      FactionIds.BOT_2 -> 1.coerceAtMost(config.rows - 1)
      else -> (config.rows - 2).coerceAtLeast(0)
    }
    val c = when (factionId) {
      FactionIds.PLAYER -> 1.coerceAtMost(config.cols - 1)
      FactionIds.BOT_1 -> (config.cols - 2).coerceAtLeast(0)
      FactionIds.BOT_2 -> 1.coerceAtMost(config.cols - 1)
      else -> (config.cols - 2).coerceAtLeast(0)
    }
    return config.indexOf(r, c)
  }

  fun createInitialMatch(
    config: BoardConfig,
    botCount: Int,
    botDifficulty: BotDifficulty,
    seed: Long,
  ): Pair<List<Cell>, TerritoryState> {
    val safeBots = botCount.coerceIn(1, 3)
    val rng = Random(seed)
    val total = config.totalCells
    val factionIds = (0..safeBots).toList()

    val safeZone = BooleanArray(total)
    for (fid in factionIds) {
      val sIdx = spawnIndexFor(config, fid)
      val sr = config.rowOf(sIdx)
      val sc = config.colOf(sIdx)
      for (dr in -1..1) {
        for (dc in -1..1) {
          val nr = sr + dr
          val nc = sc + dc
          if (config.inBounds(nr, nc)) {
            safeZone[config.indexOf(nr, nc)] = true
          }
        }
      }
    }

    val candidates = ArrayList<Int>(total)
    for (i in 0 until total) {
      if (!safeZone[i]) candidates.add(i)
    }
    candidates.shuffle(rng)
    val mines = BooleanArray(total)
    val targetMines = min(config.mines, candidates.size)
    for (i in 0 until targetMines) {
      mines[candidates[i]] = true
    }

    val adj = MinesweeperEngine.computeAdjacents(config, mines, Square8Topology)
    var cells = List(total) { i -> Cell(isMine = mines[i], adjacentMines = adj[i]) }
    var owners = MutableList(total) { FactionIds.NEUTRAL }
    val buildings = MutableList(total) { BuildingType.NONE }
    val craters = MutableList(total) { false }

    // Reveal each faction's safe starting 3x3 bastion so all sides launch immediately
    for (fid in factionIds) {
      val sIdx = spawnIndexFor(config, fid)
      val sr = config.rowOf(sIdx)
      val sc = config.colOf(sIdx)
      val mutableCells = cells.toMutableList()
      for (dr in -1..1) {
        for (dc in -1..1) {
          val nr = sr + dr
          val nc = sc + dc
          if (!config.inBounds(nr, nc)) continue
          val idx = config.indexOf(nr, nc)
          if (!mutableCells[idx].isMine && owners[idx] == FactionIds.NEUTRAL) {
            mutableCells[idx] = mutableCells[idx].copy(isRevealed = true, mark = CellMark.NONE)
            owners[idx] = fid
          }
        }
      }
      cells = mutableCells
    }

    val baseFactions = factionIds.map { fid ->
      FactionState(
        id = fid,
        isPlayer = fid == FactionIds.PLAYER,
        difficulty = if (fid == FactionIds.PLAYER) null else botDifficulty,
        resources = 15.0,
      )
    }
    val syncedFactions = recomputeFactionMetrics(baseFactions, owners, buildings, config)

    val territory = TerritoryState(
      botCount = safeBots,
      botDifficulty = botDifficulty,
      owners = owners,
      buildings = buildings,
      craters = craters,
      radarMarks = emptySet(),
      factions = syncedFactions,
      selectedBuilding = BuildingType.NONE,
      seed = seed,
    )
    return cells to territory
  }

  /**
   * Reveals a target tile on behalf of [factionId].
   * - Safe tiles flood-fill and claim neutral tiles.
   * - Mine hit collapses the entire orthogonally connected cluster owned by [factionId]
   *   touching the mine, destroys all buildings on it, marks craters, and respawns local mines.
   */
  fun revealForFaction(
    cells: List<Cell>,
    owners: List<Int>,
    buildings: List<BuildingType>,
    craters: List<Boolean>,
    radarMarks: Set<Int>,
    config: BoardConfig,
    targetIndex: Int,
    factionId: Int,
    random: Random = Random.Default,
  ): TerritoryRevealResult {
    if (targetIndex !in cells.indices) {
      return TerritoryRevealResult(cells, owners, buildings, craters, radarMarks, 0, false, emptyList(), 0, false)
    }
    val target = cells[targetIndex]
    if (target.isRevealed || target.isDefused || target.mark == CellMark.FLAG) {
      return TerritoryRevealResult(cells, owners, buildings, craters, radarMarks, 0, false, emptyList(), 0, false)
    }

    val mCells = cells.toMutableList()
    val mOwners = owners.toMutableList()
    val mBuildings = buildings.toMutableList()
    val mCraters = craters.toMutableList()
    val mRadar = radarMarks.toMutableSet()

    if (target.isMine) {
      // Gather all orthogonally connected tiles owned by factionId adjacent to the exploded mine
      val collapsed = ArrayList<Int>()
      val visited = BooleanArray(config.totalCells)
      val queue = ArrayDeque<Int>()

      val tr = config.rowOf(targetIndex)
      val tc = config.colOf(targetIndex)
      for (d in 0 until 4) {
        val nr = tr + ORTHO_DR[d]
        val nc = tc + ORTHO_DC[d]
        if (!config.inBounds(nr, nc)) continue
        val nIdx = config.indexOf(nr, nc)
        if (mOwners[nIdx] == factionId && !visited[nIdx]) {
          visited[nIdx] = true
          queue.add(nIdx)
        }
      }
      // Also collapse diagonal edge if orthogonal neighbors didn't touch (player tapped a corner diagonally)
      if (queue.isEmpty()) {
        val buf = IntArray(Square8Topology.maxNeighbors)
        val nCount = Square8Topology.fillNeighbors(config, targetIndex, buf)
        for (k in 0 until nCount) {
          val nIdx = buf[k]
          if (mOwners[nIdx] == factionId && !visited[nIdx]) {
            visited[nIdx] = true
            queue.add(nIdx)
          }
        }
      }

      while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        collapsed.add(cur)
        val cr = config.rowOf(cur)
        val cc = config.colOf(cur)
        for (d in 0 until 4) {
          val nr = cr + ORTHO_DR[d]
          val nc = cc + ORTHO_DC[d]
          if (!config.inBounds(nr, nc)) continue
          val nIdx = config.indexOf(nr, nc)
          if (!visited[nIdx] && mOwners[nIdx] == factionId) {
            visited[nIdx] = true
            queue.add(nIdx)
          }
        }
      }

      var lostBuildings = 0
      for (idx in collapsed) {
        if (mBuildings[idx] != BuildingType.NONE) lostBuildings++
        mOwners[idx] = FactionIds.NEUTRAL
        mBuildings[idx] = BuildingType.NONE
        mCraters[idx] = true
        mCells[idx] = mCells[idx].copy(isRevealed = false, mark = CellMark.NONE, isDefused = false, isExploded = false)
        mRadar.remove(idx)
      }

      // Triggered mine becomes a cratered unrevealed tile; respawn local mines in the collapsed zone
      mCraters[targetIndex] = true
      mRadar.remove(targetIndex)
      mCells[targetIndex] = mCells[targetIndex].copy(
        isMine = false,
        isRevealed = false,
        mark = CellMark.NONE,
        isExploded = false,
        isDefused = false,
      )

      // Respawn 1..3 mines in collapsed area so the map never turns empty/dead
      val respawnPool = collapsed.filter { it != targetIndex }.shuffled(random)
      val respawnCount = when {
        respawnPool.size >= 16 -> 3
        respawnPool.size >= 7 -> 2
        respawnPool.isNotEmpty() -> 1
        else -> 0
      }
      val mineFlags = BooleanArray(config.totalCells) { mCells[it].isMine }
      for (i in 0 until respawnCount) {
        mineFlags[respawnPool[i]] = true
      }
      // Always put at least 1 mine back somewhere in the blast zone if no collapsed cells were available
      if (respawnCount == 0) {
        mineFlags[targetIndex] = true
      }
      val newAdj = MinesweeperEngine.computeAdjacents(config, mineFlags, Square8Topology)
      for (i in 0 until config.totalCells) {
        val c = mCells[i]
        if (c.isMine != mineFlags[i] || c.adjacentMines != newAdj[i]) {
          mCells[i] = c.copy(isMine = mineFlags[i], adjacentMines = newAdj[i])
        }
      }

      val blastIndices = listOf(targetIndex) + collapsed
      return TerritoryRevealResult(
        cells = mCells,
        owners = mOwners,
        buildings = mBuildings,
        craters = mCraters,
        radarMarks = mRadar,
        claimedCount = 0,
        hitMine = true,
        collapsedIndices = blastIndices,
        lostBuildings = lostBuildings,
        didChange = true,
      )
    }

    // Safe reveal + flood-fill claiming neutral tiles
    val buf = IntArray(Square8Topology.maxNeighbors)
    val stack = IntArray(config.totalCells)
    var top = 0
    var claimed = 0

    mCells[targetIndex] = target.copy(isRevealed = true, mark = CellMark.NONE)
    if (mOwners[targetIndex] == FactionIds.NEUTRAL) {
      mOwners[targetIndex] = factionId
      mCraters[targetIndex] = false
      claimed++
    }
    if (target.adjacentMines == 0) stack[top++] = targetIndex

    while (top > 0) {
      val cur = stack[--top]
      val nCount = Square8Topology.fillNeighbors(config, cur, buf)
      for (k in 0 until nCount) {
        val n = buf[k]
        val nc = mCells[n]
        if (!nc.isRevealed && !nc.isMine && !nc.isDefused && nc.mark != CellMark.FLAG) {
          mCells[n] = nc.copy(isRevealed = true, mark = CellMark.NONE)
          if (mOwners[n] == FactionIds.NEUTRAL) {
            mOwners[n] = factionId
            mCraters[n] = false
            claimed++
          }
          if (nc.adjacentMines == 0) stack[top++] = n
        }
      }
    }

    return TerritoryRevealResult(
      cells = mCells,
      owners = mOwners,
      buildings = mBuildings,
      craters = mCraters,
      radarMarks = mRadar,
      claimedCount = claimed,
      hitMine = false,
      collapsedIndices = emptyList(),
      lostBuildings = 0,
      didChange = true,
    )
  }

  fun placeBuilding(
    cells: List<Cell>,
    owners: List<Int>,
    buildings: List<BuildingType>,
    index: Int,
    factionId: Int,
    type: BuildingType,
    availableResources: Double,
  ): TerritoryBuildResult? {
    if (type == BuildingType.NONE || index !in cells.indices) return null
    if (owners[index] != factionId) return null
    if (!cells[index].isRevealed || cells[index].isMine) return null
    if (buildings[index] != BuildingType.NONE) return null
    if (availableResources + 1e-6 < type.cost) return null

    val updated = buildings.toMutableList()
    updated[index] = type
    return TerritoryBuildResult(
      buildings = updated,
      remainingResources = (availableResources - type.cost).coerceAtLeast(0.0),
    )
  }

  fun recomputeFactionMetrics(
    factions: List<FactionState>,
    owners: List<Int>,
    buildings: List<BuildingType>,
    config: BoardConfig,
  ): List<FactionState> {
    val ownedArr = IntArray(4)
    val houseArr = IntArray(4)
    val indArr = IntArray(4)
    val facArr = IntArray(4)
    val indResBonus = DoubleArray(4)
    val buf = IntArray(Square8Topology.maxNeighbors)

    for (i in owners.indices) {
      val fid = owners[i]
      if (fid !in 0..3) continue
      ownedArr[fid]++
      when (buildings[i]) {
        BuildingType.HOUSE -> houseArr[fid]++
        BuildingType.INDUSTRY -> {
          indArr[fid]++
          val nCount = Square8Topology.fillNeighbors(config, i, buf)
          var adjOwned = 0
          for (k in 0 until nCount) {
            if (owners[buf[k]] == fid) adjOwned++
          }
          indResBonus[fid] += adjOwned * INDUSTRY_PER_NEIGHBOR_RESOURCE
        }
        BuildingType.FACTORY -> facArr[fid]++
        BuildingType.NONE -> Unit
      }
    }

    return factions.map { f ->
      val id = f.id
      val owned = ownedArr[id]
      val houses = houseArr[id]
      val inds = indArr[id]
      val facs = facArr[id]
      val resRate = owned * BASE_OWNED_RESOURCE_RATE + houses * HOUSE_RESOURCE_RATE + indResBonus[id]
      val domRate = owned * BASE_OWNED_DOMINANCE_RATE +
        houses * HOUSE_DOMINANCE_RATE +
        inds * INDUSTRY_DOMINANCE_RATE +
        facs * FACTORY_DOMINANCE_RATE
      f.copy(
        ownedCount = owned,
        houseCount = houses,
        industryCount = inds,
        factoryCount = facs,
        resourceRatePerSec = resRate,
        dominanceRatePerSec = domRate,
      )
    }
  }

  /**
   * Scans the faction's frontier for an unflagged, unrevealed mine to mark via Factory Radar.
   */
  fun findRadarTarget(
    cells: List<Cell>,
    owners: List<Int>,
    radarMarks: Set<Int>,
    config: BoardConfig,
    factionId: Int,
  ): Int {
    val buf = IntArray(Square8Topology.maxNeighbors)
    for (i in cells.indices) {
      if (owners[i] != factionId) continue
      val nCount = Square8Topology.fillNeighbors(config, i, buf)
      for (k in 0 until nCount) {
        val n = buf[k]
        val nc = cells[n]
        if (nc.isMine && !nc.isRevealed && !nc.isDefused && nc.mark != CellMark.FLAG && n !in radarMarks) {
          return n
        }
      }
    }
    return -1
  }

  /**
   * Returns true if the owned tile's connected cluster has unflagged mine-adjacent frontier tiles,
   * signaling a risk before investing in an expensive building.
   */
  fun isClusterExposed(
    cells: List<Cell>,
    owners: List<Int>,
    config: BoardConfig,
    index: Int,
    factionId: Int,
  ): Boolean {
    if (index !in owners.indices || owners[index] != factionId) return false
    val visited = BooleanArray(config.totalCells)
    val queue = ArrayDeque<Int>()
    visited[index] = true
    queue.add(index)
    val buf = IntArray(Square8Topology.maxNeighbors)
    var unflaggedHiddenFrontier = 0

    while (queue.isNotEmpty()) {
      val cur = queue.removeFirst()
      val nCount = Square8Topology.fillNeighbors(config, cur, buf)
      for (k in 0 until nCount) {
        val n = buf[k]
        val c = cells[n]
        if (!c.isRevealed && !c.isDefused && c.mark != CellMark.FLAG) {
          unflaggedHiddenFrontier++
        }
      }
      val cr = config.rowOf(cur)
      val cc = config.colOf(cur)
      for (d in 0 until 4) {
        val nr = cr + ORTHO_DR[d]
        val nc = cc + ORTHO_DC[d]
        if (!config.inBounds(nr, nc)) continue
        val nIdx = config.indexOf(nr, nc)
        if (!visited[nIdx] && owners[nIdx] == factionId) {
          visited[nIdx] = true
          queue.add(nIdx)
        }
      }
    }
    return unflaggedHiddenFrontier >= 3
  }

  fun chooseBotAction(
    cells: List<Cell>,
    owners: List<Int>,
    buildings: List<BuildingType>,
    config: BoardConfig,
    faction: FactionState,
    random: Random = Random.Default,
  ): TerritoryBotAction? {
    val diff = faction.difficulty ?: BotDifficulty.MEDIUM

    // First consider constructing a building when economy allows
    val emptyOwned = ArrayList<Int>()
    for (i in owners.indices) {
      if (owners[i] == faction.id && buildings[i] == BuildingType.NONE && cells[i].isRevealed && !cells[i].isMine) {
        emptyOwned.add(i)
      }
    }
    val buildChance = when (diff) {
      BotDifficulty.EASY -> 0.25f
      BotDifficulty.MEDIUM -> 0.45f
      BotDifficulty.HARD -> 0.65f
    }
    if (emptyOwned.isNotEmpty() && random.nextFloat() < buildChance) {
      val desired = when {
        faction.houseCount < 2 && faction.resources >= BuildingType.HOUSE.cost -> BuildingType.HOUSE
        faction.resources >= BuildingType.FACTORY.cost && faction.factoryCount <= faction.industryCount -> BuildingType.FACTORY
        faction.resources >= BuildingType.INDUSTRY.cost -> BuildingType.INDUSTRY
        faction.resources >= BuildingType.HOUSE.cost -> BuildingType.HOUSE
        else -> null
      }
      if (desired != null) {
        val spot = if (desired == BuildingType.INDUSTRY && diff == BotDifficulty.HARD) {
          pickBestIndustrySpot(emptyOwned, owners, config, faction.id)
        } else {
          emptyOwned[random.nextInt(emptyOwned.size)]
        }
        return TerritoryBotAction.Build(spot, desired)
      }
    }

    // Prioritize safe frontier tiles adjacent to this bot's own territory
    val frontierSet = HashSet<Int>()
    val buf = IntArray(Square8Topology.maxNeighbors)
    for (i in owners.indices) {
      if (owners[i] != faction.id) continue
      val nCount = Square8Topology.fillNeighbors(config, i, buf)
      for (k in 0 until nCount) {
        val n = buf[k]
        val c = cells[n]
        if (!c.isRevealed && !c.isDefused && c.mark != CellMark.FLAG) {
          frontierSet.add(n)
        }
      }
    }

    val skipLogicChance = when (diff) {
      BotDifficulty.EASY -> 0.28f
      BotDifficulty.MEDIUM -> 0.08f
      BotDifficulty.HARD -> 0f
    }
    if (random.nextFloat() >= skipLogicChance) {
      val hint = MinesweeperSolver.findHint(cells, config, Square8Topology)
      if (hint != null) {
        return when (hint.kind) {
          HintKind.SAFE -> TerritoryBotAction.Reveal(hint.index)
          HintKind.MINE -> TerritoryBotAction.Flag(hint.index)
        }
      }
    }

    val pool = if (frontierSet.isNotEmpty()) frontierSet.toList() else {
      cells.indices.filter { !cells[it].isRevealed && !cells[it].isDefused && cells[it].mark != CellMark.FLAG }
    }
    if (pool.isEmpty()) return null
    return TerritoryBotAction.Reveal(pool[random.nextInt(pool.size)])
  }

  private fun pickBestIndustrySpot(
    emptyOwned: List<Int>,
    owners: List<Int>,
    config: BoardConfig,
    factionId: Int,
  ): Int {
    val buf = IntArray(Square8Topology.maxNeighbors)
    var bestIdx = emptyOwned.first()
    var bestAdj = -1
    for (idx in emptyOwned) {
      val nCount = Square8Topology.fillNeighbors(config, idx, buf)
      var ownedAdj = 0
      for (k in 0 until nCount) {
        if (owners[buf[k]] == factionId) ownedAdj++
      }
      if (ownedAdj > bestAdj) {
        bestAdj = ownedAdj
        bestIdx = idx
      }
    }
    return bestIdx
  }

  fun determineWinner(factions: List<FactionState>): Int {
    if (factions.isEmpty()) return FactionIds.PLAYER
    return factions.maxWith(
      compareBy<FactionState> { it.displayDominance }
        .thenBy { it.ownedCount }
        .thenBy { it.totalBuildings },
    ).id
  }

  fun moveIntervalMs(difficulty: BotDifficulty, random: Random = Random.Default): Long = when (difficulty) {
    BotDifficulty.EASY -> 2400L + random.nextLong(800L)
    BotDifficulty.MEDIUM -> 1400L + random.nextLong(550L)
    BotDifficulty.HARD -> 780L + random.nextLong(350L)
  }
}
