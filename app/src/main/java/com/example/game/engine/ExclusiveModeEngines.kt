package com.example.game.engine

import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.DelveState
import com.example.game.model.DelveUpgrade
import com.example.game.model.GameMode
import kotlin.random.Random

data class SeismicOutcome(
  val cells: List<Cell>,
  val changedClueIndices: Set<Int>,
  val craterIndices: List<Int>,
  val relocatedCount: Int,
  val livesRemaining: Int,
  val hitFatal: Boolean,
  val won: Boolean,
  val safeRevealedCount: Int,
  val flaggedCount: Int,
)

/**
 * Core rules for the exclusive SEISMIC (Địa chấn nổ lan) mode:
 * Non-fatal mine hits trigger a shockwave that neutralizes the hit mine into a safe crater,
 * chain-clears up to one adjacent mine, relocates up to two nearby mines into hidden safe tiles,
 * recalculates clues across the board, and reports every revealed clue that changed.
 */
object SeismicEngine {

  fun triggerQuake(
    cells: List<Cell>,
    config: BoardConfig,
    hitIndex: Int,
    livesRemaining: Int,
    random: Random = Random.Default,
  ): SeismicOutcome {
    val mutable = cells.toMutableList()
    if (livesRemaining <= 1 || hitIndex !in mutable.indices) {
      if (hitIndex in mutable.indices) {
        mutable[hitIndex] = mutable[hitIndex].copy(isRevealed = true, isExploded = true, mark = CellMark.NONE)
      }
      MinesweeperEngine.revealAllMinesOnLoss(mutable)
      return SeismicOutcome(
        cells = mutable,
        changedClueIndices = emptySet(),
        craterIndices = listOfNotNull(hitIndex.takeIf { it in mutable.indices }),
        relocatedCount = 0,
        livesRemaining = 0,
        hitFatal = true,
        won = false,
        safeRevealedCount = mutable.count { !it.isMine && it.isRevealed },
        flaggedCount = mutable.sumOf { it.effectiveFlagCount },
      )
    }

    val prevRevealedAdj = IntArray(mutable.size) { i ->
      if (mutable[i].isRevealed && !mutable[i].isMine) mutable[i].adjacentMines else -1
    }

    val mines = BooleanArray(mutable.size) { mutable[it].isMine }
    val craterIndices = ArrayList<Int>(2)

    // 1. Neutralize the triggered mine into a safe revealed crater.
    mines[hitIndex] = false
    craterIndices.add(hitIndex)

    // 2. Chain-detonate at most 1 directly adjacent unflagged unrevealed mine into a crater.
    val buf = IntArray(Square8Topology.maxNeighbors)
    val adjCount = Square8Topology.fillNeighbors(config, hitIndex, buf)
    val adjMines = ArrayList<Int>(adjCount)
    for (k in 0 until adjCount) {
      val n = buf[k]
      val nc = mutable[n]
      if (mines[n] && !nc.isRevealed && !nc.isDefused && nc.mark != CellMark.FLAG) {
        adjMines.add(n)
      }
    }
    if (adjMines.isNotEmpty()) {
      val chainIdx = adjMines[random.nextInt(adjMines.size)]
      mines[chainIdx] = false
      craterIndices.add(chainIdx)
    }

    val craterSet = craterIndices.toHashSet()
    val hitR = config.rowOf(hitIndex)
    val hitC = config.colOf(hitIndex)

    // 3. Relocate up to 2 unflagged hidden mines within radius 2 into random hidden safe tiles.
    val movableMines = ArrayList<Int>()
    val emptyTargets = ArrayList<Int>()
    for (i in mutable.indices) {
      if (i in craterSet) continue
      val c = mutable[i]
      if (c.isRevealed || c.isDefused || c.mark == CellMark.FLAG) continue
      if (mines[i]) {
        val dr = kotlin.math.abs(config.rowOf(i) - hitR)
        val dc = kotlin.math.abs(config.colOf(i) - hitC)
        if (dr <= 2 && dc <= 2) movableMines.add(i)
      } else {
        emptyTargets.add(i)
      }
    }

    movableMines.shuffle(random)
    emptyTargets.shuffle(random)
    val relocateCount = minOf(2, movableMines.size, emptyTargets.size)
    for (k in 0 until relocateCount) {
      mines[movableMines[k]] = false
      mines[emptyTargets[k]] = true
    }

    // 4. Recompute all adjacent counts across the entire board.
    val newAdj = MinesweeperEngine.computeAdjacents(config, mines, Square8Topology)
    val changedClues = LinkedHashSet<Int>()
    for (i in mutable.indices) {
      val old = mutable[i]
      val isCrater = i in craterSet
      val nextRevealed = if (isCrater) true else old.isRevealed
      val nextMark = if (isCrater) CellMark.NONE else old.mark
      val nextMine = mines[i]
      mutable[i] = old.copy(
        isMine = nextMine,
        mineCount = if (nextMine) 1 else 0,
        adjacentMines = newAdj[i],
        isRevealed = nextRevealed,
        isExploded = false,
        mark = nextMark,
      )
      if (prevRevealedAdj[i] >= 0 && !nextMine && newAdj[i] != prevRevealedAdj[i]) {
        changedClues.add(i)
      }
    }

    var safeRevealed = 0
    var actualSafe = 0
    var flagged = 0
    for (c in mutable) {
      if (!c.isMine) {
        actualSafe++
        if (c.isRevealed) safeRevealed++
      }
      flagged += c.effectiveFlagCount
    }
    val won = safeRevealed >= actualSafe
    if (won) {
      flagged = 0
      for (i in mutable.indices) {
        val c = mutable[i]
        if (c.isMine && !c.isDefused && c.mark != CellMark.FLAG) {
          mutable[i] = c.copy(mark = CellMark.FLAG, flagCount = 1)
        }
        flagged += mutable[i].effectiveFlagCount
      }
    }

    return SeismicOutcome(
      cells = mutable,
      changedClueIndices = changedClues,
      craterIndices = craterIndices,
      relocatedCount = relocateCount,
      livesRemaining = (livesRemaining - 1).coerceAtLeast(0),
      hitFatal = false,
      won = won,
      safeRevealedCount = safeRevealed,
      flaggedCount = flagged,
    )
  }
}

/**
 * Core rules for the exclusive DELVE (Hầm mỏ nâng cấp) roguelike mode.
 */
object DelveEngine {

  fun configForFloor(floor: Int): BoardConfig {
    val safeFloor = floor.coerceAtLeast(1)
    val rows = (7 + (safeFloor - 1) / 2).coerceAtMost(16)
    val cols = (7 + safeFloor / 2).coerceAtMost(15)
    val density = (0.14f + (safeFloor - 1) * 0.012f).coerceAtMost(0.22f)
    val total = rows * cols
    val mines = (total * density).toInt().coerceIn(6, (total - 9).coerceAtLeast(1))
    return BoardConfig(rows = rows, cols = cols, mines = mines, maxLives = 3, wave = safeFloor)
  }

  /**
   * Safely excavates the 3x3 zone around [centerIndex]:
   * mines inside are auto-flagged cleanly without HP loss, safe tiles are revealed (with flood fill).
   */
  fun drill3x3(
    cells: List<Cell>,
    config: BoardConfig,
    centerIndex: Int,
    livesRemaining: Int,
  ): Pair<MoveOutcome, Int> {
    val mutable = cells.toMutableList()
    val cr = config.rowOf(centerIndex)
    val cc = config.colOf(centerIndex)
    var minesFlagged = 0
    val safeTargets = ArrayList<Int>(9)

    for (dr in -1..1) {
      for (dc in -1..1) {
        val nr = cr + dr
        val nc = cc + dc
        if (!config.inBounds(nr, nc)) continue
        val idx = config.indexOf(nr, nc)
        val c = mutable[idx]
        if (c.isRevealed || c.isDefused) continue
        if (c.isMine) {
          if (c.mark != CellMark.FLAG) {
            mutable[idx] = c.copy(mark = CellMark.FLAG, flagCount = 1)
            minesFlagged++
          }
        } else {
          if (c.mark == CellMark.FLAG) {
            mutable[idx] = c.copy(mark = CellMark.NONE, flagCount = 0)
          }
          safeTargets.add(idx)
        }
      }
    }

    var outcome = MoveOutcome(
      cells = mutable,
      safeRevealedCount = mutable.count { !it.isMine && it.isRevealed },
      flaggedCount = mutable.sumOf { it.effectiveFlagCount },
      defusedCount = mutable.sumOf { if (it.isDefused) it.effectiveMineCount else 0 },
      livesRemaining = livesRemaining,
      hitMine = false,
      defusedMine = false,
      won = false,
      revealedAny = minesFlagged > 0,
      lastRevealedIndex = centerIndex,
    )

    for (target in safeTargets) {
      val step = MinesweeperEngine.reveal(outcome.cells, config, target, GameMode.LIVES, livesRemaining)
      if (step.revealedAny) {
        outcome = step.copy(revealedAny = true)
      }
    }
    return outcome to minesFlagged
  }

  fun applyUpgrade(state: DelveState, upgrade: DelveUpgrade): DelveState? {
    if (state.isUpgradeMaxed(upgrade)) return null
    val cost = state.upgradeCost(upgrade)
    if (state.gold < cost) return null
    val nextGold = state.gold - cost
    return when (upgrade) {
      DelveUpgrade.SCANNER -> {
        val nextMax = (state.scannerMaxCharges + 1).coerceAtMost(DelveState.MAX_SCANNER_CHARGES)
        state.copy(gold = nextGold, scannerMaxCharges = nextMax, scannerCharges = nextMax)
      }
      DelveUpgrade.SHIELD -> {
        val nextMax = if (state.maxHp < DelveState.MAX_HP) state.maxHp + 1 else state.maxHp
        val nextHp = (state.hp + 1).coerceAtMost(nextMax)
        state.copy(gold = nextGold, maxHp = nextMax, hp = nextHp)
      }
      DelveUpgrade.DRILL -> {
        val nextMax = (state.drillMaxCharges + 1).coerceAtMost(DelveState.MAX_DRILL_CHARGES)
        state.copy(gold = nextGold, drillMaxCharges = nextMax, drillCharges = nextMax)
      }
      DelveUpgrade.GREED -> {
        state.copy(gold = nextGold, greedLevel = (state.greedLevel + 1).coerceAtMost(DelveState.MAX_GREED_LEVEL))
      }
    }
  }

  fun advanceToNextFloor(state: DelveState): DelveState = state.copy(
    floor = state.floor + 1,
    scannerCharges = state.scannerMaxCharges,
    drillCharges = state.drillMaxCharges,
    drillArmed = false,
    floorCleared = false,
  )
}
