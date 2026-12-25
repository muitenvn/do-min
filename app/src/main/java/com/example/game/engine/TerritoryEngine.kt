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
  val changedClueIndices: Set<Int> = emptySet(),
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
  const val FLAG_BONUS_PER_MINE = 2
  const val MAX_FLOOD_CLAIM_PER_MOVE = 10
  private const val BASE_OWNED_RESOURCE_RATE = 0.16
  private const val BASE_OWNED_DOMINANCE_RATE = 0.22
  private const val HOUSE_RESOURCE_RATE = 1.8
  private const val HOUSE_DOMINANCE_RATE = 0.15
  private const val INDUSTRY_PER_NEIGHBOR_RESOURCE = 0.45
  private const val INDUSTRY_DOMINANCE_RATE = 0.30
  private const val FACTORY_DOMINANCE_RATE = 1.45

  private val ORTHO_DR = intArrayOf(-1, 1, 0, 0)
  private val ORTHO_DC = intArrayOf(0, 0, -1, 1)

  /**
   * Places the 4 factions into 4 distinct corners so bots never overlap at spawn:
   * PLAYER = bottom-left, BOT_1 = top-right, BOT_2 = top-left, BOT_3 = bottom-right.
   */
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

    val candidatePool = ArrayList<Int>(total)
    for (i in 0 until total) {
      if (!safeZone[i]) candidatePool.add(i)
    }
    val targetMines = min(config.mines, candidatePool.size)

    var bestCells: List<Cell>? = null
    var bestOwners: List<Int>? = null
    var bestScore = Int.MIN_VALUE

    // Pick a fair, balanced layout where the player starts with real logical moves (no immediate blind guess)
    // and no faction gets a massive unfair empty lake right off spawn.
    val maxAttempts = 36
    for (attempt in 0 until maxAttempts) {
      val attemptRng = Random(seed + attempt * 7919L)
      val shuffled = candidatePool.toMutableList()
      shuffled.shuffle(attemptRng)
      val mines = BooleanArray(total)
      for (i in 0 until targetMines) {
        mines[shuffled[i]] = true
      }

      val adj = MinesweeperEngine.computeAdjacents(config, mines, Square8Topology)
      val trialCells = MutableList(total) { i -> Cell(isMine = mines[i], adjacentMines = adj[i]) }
      val trialOwners = MutableList(total) { FactionIds.NEUTRAL }

      // Reveal each faction's starting 3x3 bastion
      for (fid in factionIds) {
        val sIdx = spawnIndexFor(config, fid)
        val sr = config.rowOf(sIdx)
        val sc = config.colOf(sIdx)
        for (dr in -1..1) {
          for (dc in -1..1) {
            val nr = sr + dr
            val nc = sc + dc
            if (!config.inBounds(nr, nc)) continue
            val idx = config.indexOf(nr, nc)
            if (!trialCells[idx].isMine && trialOwners[idx] == FactionIds.NEUTRAL) {
              trialCells[idx] = trialCells[idx].copy(isRevealed = true, mark = CellMark.NONE)
              trialOwners[idx] = fid
            }
          }
        }
      }

      // Check logical playability and zero-tile fairness across corners
      val playerHint = findPlayerFrontierHint(trialCells, trialOwners, config)
      val buf = IntArray(Square8Topology.maxNeighbors)
      var playerEdgeZeros = 0
      var maxBotEdgeZeros = 0
      var playerEdgeClues = 0
      for (fid in factionIds) {
        var edgeZeros = 0
        for (i in 0 until total) {
          if (trialOwners[i] != fid) continue
          var touchesHidden = false
          val nCount = Square8Topology.fillNeighbors(config, i, buf)
          for (k in 0 until nCount) {
            if (!trialCells[buf[k]].isRevealed) {
              touchesHidden = true
              break
            }
          }
          if (!touchesHidden) continue
          if (trialCells[i].adjacentMines == 0) edgeZeros++
          else if (fid == FactionIds.PLAYER) playerEdgeClues++
        }
        if (fid == FactionIds.PLAYER) playerEdgeZeros = edgeZeros
        else if (edgeZeros > maxBotEdgeZeros) maxBotEdgeZeros = edgeZeros
      }

      var score = 0
      if (playerHint != null) score += 200
      if (playerHint?.kind == HintKind.SAFE) score += 80
      score += (playerEdgeClues.coerceAtMost(5)) * 12
      score -= kotlin.math.abs(playerEdgeZeros - maxBotEdgeZeros) * 20
      // Mildly prefer fewer giant open zero-corridors right at the spawn wall
      score -= (playerEdgeZeros + maxBotEdgeZeros) * 4

      if (score > bestScore) {
        bestScore = score
        bestCells = trialCells
        bestOwners = trialOwners
      }
      if (playerHint?.kind == HintKind.SAFE && kotlin.math.abs(playerEdgeZeros - maxBotEdgeZeros) <= 1 && playerEdgeZeros <= 2) {
        break
      }
    }

    val cells = bestCells!!
    val owners = bestOwners!!
    val buildings = MutableList(total) { BuildingType.NONE }
    val craters = MutableList(total) { false }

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
    respectFlags: Boolean = true,
    maxClaimPerReveal: Int = Int.MAX_VALUE,
  ): TerritoryRevealResult {
    if (targetIndex !in cells.indices) {
      return TerritoryRevealResult(cells, owners, buildings, craters, radarMarks, 0, false, emptyList(), 0, false)
    }
    val target = cells[targetIndex]
    if (target.isRevealed || target.isDefused || (respectFlags && target.mark == CellMark.FLAG)) {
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
      val changedClues = HashSet<Int>()
      for (i in 0 until config.totalCells) {
        val c = mCells[i]
        if (c.isRevealed && c.adjacentMines != newAdj[i]) {
          changedClues.add(i)
        }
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
        changedClueIndices = changedClues,
      )
    }

    // Safe reveal + fair BFS ripple flood-fill capped at maxClaimPerReveal so no single move swallows the whole map
    val buf = IntArray(Square8Topology.maxNeighbors)
    val queue = ArrayDeque<Int>()
    var claimed = 0
    var revealedInMove = 0
    val cap = maxClaimPerReveal.coerceAtLeast(1)

    mCells[targetIndex] = target.copy(isRevealed = true, mark = CellMark.NONE)
    revealedInMove++
    if (mOwners[targetIndex] == FactionIds.NEUTRAL) {
      mOwners[targetIndex] = factionId
      mCraters[targetIndex] = false
      claimed++
    }
    if (target.adjacentMines == 0 && revealedInMove < cap) queue.add(targetIndex)

    while (queue.isNotEmpty() && revealedInMove < cap) {
      val cur = queue.removeFirst()
      val nCount = Square8Topology.fillNeighbors(config, cur, buf)
      for (k in 0 until nCount) {
        if (revealedInMove >= cap) break
        val n = buf[k]
        val nc = mCells[n]
        if (!nc.isRevealed && !nc.isMine && !nc.isDefused && (!respectFlags || nc.mark != CellMark.FLAG)) {
          mCells[n] = nc.copy(isRevealed = true, mark = CellMark.NONE)
          revealedInMove++
          if (mOwners[n] == FactionIds.NEUTRAL) {
            mOwners[n] = factionId
            mCraters[n] = false
            claimed++
          }
          if (nc.adjacentMines == 0 && revealedInMove < cap) queue.add(n)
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
    val visibleCells = BotAi.sanitizeVisibleCellsForBot(cells)
    val diff = faction.difficulty ?: BotDifficulty.MEDIUM

    // First consider constructing a building when economy allows
    val emptyOwned = ArrayList<Int>()
    for (i in owners.indices) {
      if (owners[i] == faction.id && buildings[i] == BuildingType.NONE && visibleCells[i].isRevealed) {
        emptyOwned.add(i)
      }
    }
    val buildChance = when (diff) {
      BotDifficulty.EASY -> 0.18f
      BotDifficulty.MEDIUM -> 0.34f
      BotDifficulty.HARD -> 0.52f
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
        val c = visibleCells[n]
        if (!c.isRevealed && !c.isDefused && c.mark != CellMark.FLAG) {
          frontierSet.add(n)
        }
      }
    }

    val skipLogicChance = when (diff) {
      BotDifficulty.EASY -> 0.50f
      BotDifficulty.MEDIUM -> 0.25f
      BotDifficulty.HARD -> 0.06f
    }
    val allowSubset = diff == BotDifficulty.HARD
    if (frontierSet.isNotEmpty() && random.nextFloat() >= skipLogicChance) {
      val hint = findFrontierHint(visibleCells, owners, config, faction.id, frontierSet, allowSubset = allowSubset)
      if (hint != null) {
        return when (hint.kind) {
          HintKind.SAFE -> TerritoryBotAction.Reveal(hint.index)
          HintKind.MINE -> TerritoryBotAction.Flag(hint.index)
        }
      }
    }

    val pool = if (frontierSet.isNotEmpty()) frontierSet.toList() else {
      visibleCells.indices.filter { !visibleCells[it].isRevealed && !visibleCells[it].isDefused && visibleCells[it].mark != CellMark.FLAG }
    }
    if (pool.isEmpty()) return null
    return TerritoryBotAction.Reveal(pool[random.nextInt(pool.size)])
  }

  /**
   * Returns a guaranteed deterministic move on the player's own frontier so Hints
   * always guide the player where they are actually playing (never inside a bot corner).
   */
  fun findPlayerFrontierHint(
    cells: List<Cell>,
    owners: List<Int>,
    config: BoardConfig,
  ): com.example.game.model.HintResult? {
    val frontier = HashSet<Int>()
    val buf = IntArray(Square8Topology.maxNeighbors)
    for (i in owners.indices) {
      if (owners[i] != FactionIds.PLAYER) continue
      val nCount = Square8Topology.fillNeighbors(config, i, buf)
      for (k in 0 until nCount) {
        val n = buf[k]
        val c = cells[n]
        if (!c.isRevealed && !c.isDefused && c.mark != CellMark.FLAG) {
          frontier.add(n)
        }
      }
    }
    return findFrontierHint(cells, owners, config, FactionIds.PLAYER, frontier)
  }

  /**
   * Fair frontier-scoped constraint solver for Territory factions:
   * - Reads clues ONLY from revealed tiles owned by [factionId] (including 0-tiles left unexpanded by wave cap).
   * - Returns deductions ONLY for hidden tiles inside [frontierSet] (adjacent to that faction's land).
   * - Never runs global minecount (which breaks when mines respawn after collapses).
   */
  internal fun findFrontierHint(
    cells: List<Cell>,
    owners: List<Int>,
    config: BoardConfig,
    factionId: Int,
    frontierSet: Set<Int>,
    allowSubset: Boolean = true,
  ): com.example.game.model.HintResult? {
    if (frontierSet.isEmpty()) return null
    val buf = IntArray(Square8Topology.maxNeighbors)
    data class LocalConstraint(val vars: IntArray, val remaining: Int)
    val constraints = ArrayList<LocalConstraint>()

    for (i in owners.indices) {
      if (owners[i] != factionId) continue
      val c = cells[i]
      if (!c.isRevealed || c.adjacentMines < 0) continue
      val nCount = Square8Topology.fillNeighbors(config, i, buf)
      var flagged = 0
      val unknowns = ArrayList<Int>(nCount)
      for (k in 0 until nCount) {
        val n = buf[k]
        val nc = cells[n]
        if (nc.isDefused || nc.mark == CellMark.FLAG) {
          flagged++
        } else if (!nc.isRevealed) {
          unknowns.add(n)
        }
      }
      if (unknowns.isEmpty()) continue
      val rem = c.adjacentMines - flagged
      if (rem == 0) {
        val safe = unknowns.firstOrNull { it in frontierSet }
        if (safe != null) return com.example.game.model.HintResult(safe, HintKind.SAFE)
      } else if (rem == unknowns.size) {
        val mine = unknowns.firstOrNull { it in frontierSet }
        if (mine != null) return com.example.game.model.HintResult(mine, HintKind.MINE)
      } else if (rem > 0 && rem < unknowns.size) {
        unknowns.sort()
        constraints.add(LocalConstraint(unknowns.toIntArray(), rem))
      }
    }

    if (!allowSubset) return null

    // Simple subset subtraction between pairs of this bot's own frontier clues
    for (aIdx in constraints.indices) {
      val a = constraints[aIdx]
      for (bIdx in constraints.indices) {
        if (aIdx == bIdx) continue
        val b = constraints[bIdx]
        if (a.vars.size >= b.vars.size) continue
        var i = 0
        var j = 0
        while (i < a.vars.size && j < b.vars.size) {
          when {
            a.vars[i] == b.vars[j] -> { i++; j++ }
            a.vars[i] > b.vars[j] -> j++
            else -> break
          }
        }
        if (i != a.vars.size) continue
        val diffRem = b.remaining - a.remaining
        val diffCount = b.vars.size - a.vars.size
        if (diffRem != 0 && diffRem != diffCount) continue
        var p = 0
        var q = 0
        while (q < b.vars.size) {
          if (p < a.vars.size && a.vars[p] == b.vars[q]) {
            p++; q++
          } else {
            val candidate = b.vars[q++]
            if (candidate in frontierSet) {
              return com.example.game.model.HintResult(
                candidate,
                if (diffRem == 0) HintKind.SAFE else HintKind.MINE,
              )
            }
          }
        }
      }
    }
    return null
  }

  /**
   * Counts unrevealed mines accurately flagged by the player.
   */
  fun computeCorrectFlagCount(cells: List<Cell>): Int =
    cells.count { !it.isRevealed && it.isMine && it.mark == CellMark.FLAG }

  /**
   * Grants end-of-match dominance bonus to the player for accurate flagging so flags
   * feel rewarding without turning them into mine-defusing weapons.
   */
  fun applyEndOfMatchFlagBonus(factions: List<FactionState>, cells: List<Cell>): List<FactionState> {
    val correctFlags = computeCorrectFlagCount(cells)
    val bonus = correctFlags * FLAG_BONUS_PER_MINE
    return factions.map { f ->
      if (f.isPlayer) {
        f.copy(
          dominance = f.dominance + bonus,
          correctFlags = correctFlags,
          flagBonus = bonus,
        )
      } else f
    }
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
    BotDifficulty.EASY -> 5200L + random.nextLong(1600L)
    BotDifficulty.MEDIUM -> 3500L + random.nextLong(1200L)
    BotDifficulty.HARD -> 2200L + random.nextLong(800L)
  }
}
