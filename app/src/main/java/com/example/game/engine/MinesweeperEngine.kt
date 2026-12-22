package com.example.game.engine

import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.GameMode
import kotlin.math.abs
import kotlin.random.Random

data class GeneratedBoard(
  val cells: List<Cell>,
  val verifiedNoGuess: Boolean,
)

data class MoveOutcome(
  val cells: List<Cell>,
  val safeRevealedCount: Int,
  val flaggedCount: Int,
  val defusedCount: Int,
  val livesRemaining: Int,
  val hitMine: Boolean,
  val defusedMine: Boolean,
  val won: Boolean,
  val revealedAny: Boolean,
  val lastRevealedIndex: Int,
)

object MinesweeperEngine {

  fun createEmptyBoard(config: BoardConfig): List<Cell> =
    List(config.totalCells) { Cell() }

  fun generateBoard(
    config: BoardConfig,
    safeIndex: Int,
    requireNoGuess: Boolean,
    random: Random = Random.Default,
    maxAttempts: Int = 180,
  ): GeneratedBoard {
    if (!requireNoGuess) {
      val mines = placeMines(config, safeIndex, random)
      val adj = computeAdjacents(config, mines)
      return GeneratedBoard(
        cells = buildCells(config.totalCells, mines, adj),
        verifiedNoGuess = false,
      )
    }

    var fallbackMines: BooleanArray? = null
    var fallbackAdj: IntArray? = null
    for (attempt in 0 until maxAttempts) {
      val mines = placeMines(config, safeIndex, random)
      val adj = computeAdjacents(config, mines)
      if (fallbackMines == null) {
        fallbackMines = mines
        fallbackAdj = adj
      }
      if (MinesweeperSolver.isSolvableByLogic(config, mines, adj, safeIndex)) {
        return GeneratedBoard(
          cells = buildCells(config.totalCells, mines, adj),
          verifiedNoGuess = true,
        )
      }
    }

    return GeneratedBoard(
      cells = buildCells(config.totalCells, fallbackMines!!, fallbackAdj!!),
      verifiedNoGuess = false,
    )
  }

  private fun placeMines(config: BoardConfig, safeIndex: Int, random: Random): BooleanArray {
    val total = config.totalCells
    val mines = BooleanArray(total)
    val safeRow = config.rowOf(safeIndex)
    val safeCol = config.colOf(safeIndex)

    val safeZone = BooleanArray(total)
    var excludedCount = 0
    for (dr in -1..1) {
      for (dc in -1..1) {
        val nr = safeRow + dr
        val nc = safeCol + dc
        if (config.inBounds(nr, nc)) {
          val idx = config.indexOf(nr, nc)
          if (!safeZone[idx]) {
            safeZone[idx] = true
            excludedCount++
          }
        }
      }
    }

    val useFullSafeZone = (total - excludedCount) >= config.mines
    val candidates = IntArray(total)
    var cCount = 0
    for (i in 0 until total) {
      val excluded = if (useFullSafeZone) safeZone[i] else i == safeIndex
      if (!excluded) candidates[cCount++] = i
    }

    // Fisher-Yates partial shuffle for unbiased uniform placement
    val target = config.mines.coerceAtMost(cCount)
    for (i in 0 until target) {
      val pick = i + random.nextInt(cCount - i)
      val chosen = candidates[pick]
      candidates[pick] = candidates[i]
      mines[chosen] = true
    }
    return mines
  }

  internal fun computeAdjacents(
    config: BoardConfig,
    mines: BooleanArray,
    topology: GridTopology = Square8Topology,
  ): IntArray {
    val total = config.totalCells
    val adj = IntArray(total)
    val buf = IntArray(topology.maxNeighbors)
    for (i in 0 until total) {
      if (mines[i]) continue
      val nCount = topology.fillNeighbors(config, i, buf)
      var count = 0
      for (k in 0 until nCount) {
        if (mines[buf[k]]) count++
      }
      adj[i] = count
    }
    return adj
  }

  private fun buildCells(total: Int, mines: BooleanArray, adj: IntArray): List<Cell> =
    List(total) { i -> Cell(isMine = mines[i], adjacentMines = adj[i]) }

  fun reveal(
    cells: List<Cell>,
    config: BoardConfig,
    startIndex: Int,
    mode: GameMode,
    livesRemaining: Int,
    topology: GridTopology = Square8Topology,
  ): MoveOutcome = revealTargets(cells, config, listOf(startIndex), mode, livesRemaining, topology)

  fun chord(
    cells: List<Cell>,
    config: BoardConfig,
    centerIndex: Int,
    mode: GameMode,
    livesRemaining: Int,
    topology: GridTopology = Square8Topology,
  ): MoveOutcome? {
    val center = cells.getOrNull(centerIndex) ?: return null
    if (!center.isRevealed || center.adjacentMines <= 0) return null

    val buf = IntArray(topology.maxNeighbors)
    val nCount = topology.fillNeighbors(config, centerIndex, buf)
    var flagOrDefusedCount = 0
    val targets = ArrayList<Int>(topology.maxNeighbors)
    for (k in 0 until nCount) {
      val n = buf[k]
      val c = cells[n]
      if (c.mark == CellMark.FLAG || c.isDefused) {
        flagOrDefusedCount++
      } else if (!c.isRevealed) {
        targets.add(n)
      }
    }
    if (flagOrDefusedCount != center.adjacentMines || targets.isEmpty()) return null
    return revealTargets(cells, config, targets, mode, livesRemaining, topology)
  }

  /**
   * Smart Tap: when tapping a revealed number whose remaining unrevealed neighbors
   * equal its unflagged mine count, flag all those obvious mines in one tap.
   * Returns (updatedCells, totalFlagged, newlyFlaggedCount) or null if not applicable.
   */
  fun autoFlagObviousNeighbors(
    cells: List<Cell>,
    config: BoardConfig,
    centerIndex: Int,
    topology: GridTopology = Square8Topology,
  ): Triple<List<Cell>, Int, Int>? {
    val center = cells.getOrNull(centerIndex) ?: return null
    if (!center.isRevealed || center.adjacentMines <= 0) return null

    val buf = IntArray(topology.maxNeighbors)
    val nCount = topology.fillNeighbors(config, centerIndex, buf)
    var flagOrDefusedCount = 0
    val unflaggedHidden = ArrayList<Int>(topology.maxNeighbors)
    for (k in 0 until nCount) {
      val n = buf[k]
      val c = cells[n]
      if (c.mark == CellMark.FLAG || c.isDefused) {
        flagOrDefusedCount++
      } else if (!c.isRevealed) {
        unflaggedHidden.add(n)
      }
    }
    val remainingMines = center.adjacentMines - flagOrDefusedCount
    if (remainingMines <= 0 || unflaggedHidden.size != remainingMines) return null

    val mutable = cells.toMutableList()
    for (idx in unflaggedHidden) {
      mutable[idx] = mutable[idx].copy(mark = CellMark.FLAG)
    }
    var totalFlags = 0
    for (c in mutable) {
      if (c.mark == CellMark.FLAG) totalFlags++
    }
    return Triple(mutable, totalFlags, unflaggedHidden.size)
  }

  private fun revealTargets(
    cells: List<Cell>,
    config: BoardConfig,
    targets: List<Int>,
    mode: GameMode,
    livesRemaining: Int,
    topology: GridTopology = Square8Topology,
  ): MoveOutcome {
    val mutable = cells.toMutableList()
    val buf = IntArray(topology.maxNeighbors)
    var lives = livesRemaining
    var hitMine = false
    var defusedMine = false
    var revealedAny = false
    var lastIdx = -1

    for (target in targets) {
      if (target !in mutable.indices) continue
      val current = mutable[target]
      if (current.isRevealed || current.isDefused || current.mark == CellMark.FLAG) continue

      if (current.isMine) {
        if (mode == GameMode.LIVES && lives > 1) {
          lives--
          defusedMine = true
          revealedAny = true
          lastIdx = target
          mutable[target] = current.copy(isDefused = true, isRevealed = false, mark = CellMark.NONE)
        } else {
          hitMine = true
          revealedAny = true
          lastIdx = target
          if (mode == GameMode.LIVES) lives = 0
          mutable[target] = current.copy(isRevealed = true, isExploded = true, mark = CellMark.NONE)
          revealAllMinesOnLoss(mutable)
          break
        }
      } else {
        // Flood fill reveal
        val stack = IntArray(config.totalCells)
        var top = 0
        mutable[target] = current.copy(isRevealed = true, mark = CellMark.NONE)
        revealedAny = true
        lastIdx = target
        if (current.adjacentMines == 0) stack[top++] = target

        while (top > 0) {
          val curIdx = stack[--top]
          val nCount = topology.fillNeighbors(config, curIdx, buf)
          for (k in 0 until nCount) {
            val n = buf[k]
            val nc = mutable[n]
            if (!nc.isRevealed && !nc.isMine && !nc.isDefused && nc.mark != CellMark.FLAG) {
              mutable[n] = nc.copy(isRevealed = true, mark = CellMark.NONE)
              if (nc.adjacentMines == 0) stack[top++] = n
            }
          }
        }
      }
    }

    var safeRevealed = 0
    var flagged = 0
    var defused = 0
    for (c in mutable) {
      if (c.isRevealed && !c.isMine) safeRevealed++
      if (c.mark == CellMark.FLAG) flagged++
      if (c.isDefused) defused++
    }

    val won = !hitMine && safeRevealed >= config.totalSafeCells
    if (won) {
      // Auto-flag remaining unflagged mines on win, classic polish!
      for (i in mutable.indices) {
        val c = mutable[i]
        if (c.isMine && !c.isDefused && c.mark != CellMark.FLAG) {
          mutable[i] = c.copy(mark = CellMark.FLAG)
          flagged++
        }
      }
    }

    return MoveOutcome(
      cells = mutable,
      safeRevealedCount = safeRevealed,
      flaggedCount = flagged,
      defusedCount = defused,
      livesRemaining = lives,
      hitMine = hitMine,
      defusedMine = defusedMine,
      won = won,
      revealedAny = revealedAny,
      lastRevealedIndex = lastIdx,
    )
  }

  fun revealAllMinesOnLoss(mutable: MutableList<Cell>) {
    for (i in mutable.indices) {
      val c = mutable[i]
      if (c.isMine && !c.isRevealed && !c.isDefused && c.mark != CellMark.FLAG) {
        mutable[i] = c.copy(isRevealed = true)
      } else if (!c.isMine && c.mark == CellMark.FLAG) {
        mutable[i] = c.copy(isWrongFlag = true)
      }
    }
  }

  fun toggleMark(
    cells: List<Cell>,
    index: Int,
    questionMarkEnabled: Boolean,
  ): Pair<List<Cell>, Int>? {
    val c = cells.getOrNull(index) ?: return null
    if (c.isRevealed || c.isDefused) return null
    val nextMark = when (c.mark) {
      CellMark.NONE -> CellMark.FLAG
      CellMark.FLAG -> if (questionMarkEnabled) CellMark.QUESTION else CellMark.NONE
      CellMark.QUESTION -> CellMark.NONE
    }
    val mutable = cells.toMutableList()
    mutable[index] = c.copy(mark = nextMark)
    var flagged = 0
    for (cell in mutable) {
      if (cell.mark == CellMark.FLAG) flagged++
    }
    return mutable to flagged
  }

  fun countAdjacentFlags(
    cells: List<Cell>,
    config: BoardConfig,
    index: Int,
    topology: GridTopology = Square8Topology,
  ): Int {
    val buf = IntArray(topology.maxNeighbors)
    val nCount = topology.fillNeighbors(config, index, buf)
    var count = 0
    for (k in 0 until nCount) {
      val c = cells[buf[k]]
      if (c.mark == CellMark.FLAG || c.isDefused) count++
    }
    return count
  }

  fun neighborIndices(
    config: BoardConfig,
    index: Int,
    topology: GridTopology = Square8Topology,
  ): Set<Int> {
    val buf = IntArray(topology.maxNeighbors)
    val nCount = topology.fillNeighbors(config, index, buf)
    val set = HashSet<Int>(nCount)
    for (k in 0 until nCount) set.add(buf[k])
    return set
  }

  /**
   * For Fog of War mode: cells within Chebyshev distance 2 of the last revealed cell
   * or distance 1 of any revealed cell stay brightly lit; distant unrevealed cells sit under fog.
   */
  fun computeFogMask(
    cells: List<Cell>,
    config: BoardConfig,
    lastRevealedIndex: Int,
    revealAll: Boolean,
  ): BooleanArray {
    val visible = BooleanArray(config.totalCells)
    if (revealAll) {
      visible.fill(true)
      return visible
    }
    var anyRevealed = false
    for (i in cells.indices) {
      if (cells[i].isRevealed || cells[i].isDefused) {
        anyRevealed = true
        val r = config.rowOf(i)
        val c = config.colOf(i)
        for (dr in -1..1) {
          for (dc in -1..1) {
            val nr = r + dr
            val nc = c + dc
            if (config.inBounds(nr, nc)) visible[config.indexOf(nr, nc)] = true
          }
        }
      }
    }
    if (!anyRevealed) {
      visible.fill(true)
      return visible
    }
    if (lastRevealedIndex in cells.indices) {
      val lr = config.rowOf(lastRevealedIndex)
      val lc = config.colOf(lastRevealedIndex)
      for (dr in -2..2) {
        for (dc in -2..2) {
          if (abs(dr) <= 2 && abs(dc) <= 2) {
            val nr = lr + dr
            val nc = lc + dc
            if (config.inBounds(nr, nc)) visible[config.indexOf(nr, nc)] = true
          }
        }
      }
    }
    return visible
  }
}
