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
    maxAttempts: Int = 260,
    topology: GridTopology = Square8Topology,
    maxMinesPerCell: Int = 1,
    liarRate: Float = 0f,
  ): GeneratedBoard {
    if (maxMinesPerCell > 1) {
      if (!requireNoGuess) {
        val counts = placeMultiMines(config, safeIndex, maxMinesPerCell, random, topology)
        val adj = computeWeightedAdjacents(config, counts, topology)
        return GeneratedBoard(
          cells = List(config.totalCells) { i ->
            Cell(isMine = counts[i] > 0, mineCount = counts[i], adjacentMines = adj[i])
          },
          verifiedNoGuess = false,
        )
      }
      var bestCells: List<Cell>? = null
      var bestProgress = -1
      val attempts = maxAttempts.coerceAtMost(60)
      for (attempt in 0 until attempts) {
        val counts = placeMultiMines(config, safeIndex, maxMinesPerCell, random, topology)
        val adj = computeWeightedAdjacents(config, counts, topology)
        val candidate = List(config.totalCells) { i ->
          Cell(isMine = counts[i] > 0, mineCount = counts[i], adjacentMines = adj[i])
        }
        val (solved, progress) = evaluateMultiMineLogic(candidate, config, safeIndex, maxMinesPerCell, topology)
        if (solved) {
          return GeneratedBoard(cells = candidate, verifiedNoGuess = true)
        }
        if (progress > bestProgress) {
          bestProgress = progress
          bestCells = candidate
        }
      }
      return GeneratedBoard(
        cells = bestCells!!,
        verifiedNoGuess = false,
      )
    }

    if (!requireNoGuess) {
      val mines = placeMines(config, safeIndex, random, topology)
      val adj = computeAdjacents(config, mines, topology)
      val deltas = if (liarRate > 0f) {
        applyLiarOffsets(config, mines, adj, safeIndex, liarRate, topology, random)
      } else null
      return GeneratedBoard(
        cells = buildCells(config.totalCells, mines, adj, deltas),
        verifiedNoGuess = false,
      )
    }

    var fallbackCells: List<Cell>? = null
    var bestLiarCells: List<Cell>? = null
    for (attempt in 0 until maxAttempts) {
      val mines = placeMines(config, safeIndex, random, topology)
      val adj = computeAdjacents(config, mines, topology)
      val deltas = if (liarRate > 0f) {
        applyLiarOffsets(config, mines, adj, safeIndex, liarRate, topology, random)
      } else null
      val candidateCells = buildCells(config.totalCells, mines, adj, deltas)
      if (fallbackCells == null) {
        fallbackCells = candidateCells
      }
      if (MinesweeperSolver.isSolvableByLogic(config, mines, adj, safeIndex, topology)) {
        if (liarRate <= 0f) {
          return GeneratedBoard(
            cells = candidateCells,
            verifiedNoGuess = true,
          )
        }
        // For LIAR mode, keep the underlying board logically clean AND prefer boards with an actionable opening clue
        if (bestLiarCells == null) bestLiarCells = candidateCells
        val opened = reveal(candidateCells, config, safeIndex, GameMode.LIAR, 1, topology).cells
        if (MinesweeperSolver.findLiarHint(opened, config, topology) != null) {
          return GeneratedBoard(
            cells = candidateCells,
            verifiedNoGuess = true,
          )
        }
      }
    }

    return GeneratedBoard(
      cells = bestLiarCells ?: fallbackCells!!,
      verifiedNoGuess = false,
    )
  }

  private fun evaluateMultiMineLogic(
    cells: List<Cell>,
    config: BoardConfig,
    safeIndex: Int,
    maxMinesPerCell: Int,
    topology: GridTopology,
  ): Pair<Boolean, Int> {
    var sim = reveal(cells, config, safeIndex, GameMode.MULTI_MINE, 1, topology).cells
    var steps = 0
    val maxSteps = config.totalCells + 16
    while (steps < maxSteps) {
      val hint = MinesweeperSolver.findMultiMineHint(sim, config, maxMinesPerCell, topology) ?: break
      steps++
      val idx = hint.index
      if (hint.kind == com.example.game.model.HintKind.SAFE) {
        val next = reveal(sim, config, idx, GameMode.MULTI_MINE, 1, topology)
        if (!next.revealedAny || next.hitMine) break
        sim = next.cells
        if (next.won) return true to steps
      } else {
        // Mark guaranteed mine cell using its exact count only inside internal solvability probe
        val m = sim.toMutableList()
        val c = m[idx]
        m[idx] = c.copy(mark = CellMark.FLAG, flagCount = c.effectiveMineCount)
        sim = m
      }
    }
    return false to steps
  }

  private fun placeMines(
    config: BoardConfig,
    safeIndex: Int,
    random: Random,
    topology: GridTopology = Square8Topology,
  ): BooleanArray {
    val total = config.totalCells
    val mines = BooleanArray(total)
    val safeZone = BooleanArray(total)
    safeZone[safeIndex] = true
    var excludedCount = 1
    val buf = IntArray(topology.maxNeighbors)
    val nCount = topology.fillNeighbors(config, safeIndex, buf)
    for (k in 0 until nCount) {
      val idx = buf[k]
      if (!safeZone[idx]) {
        safeZone[idx] = true
        excludedCount++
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

  private fun placeMultiMines(
    config: BoardConfig,
    safeIndex: Int,
    maxPerCell: Int,
    random: Random,
    topology: GridTopology,
  ): IntArray {
    val total = config.totalCells
    val counts = IntArray(total)
    val safeZone = BooleanArray(total)
    safeZone[safeIndex] = true
    var excludedCount = 1
    val buf = IntArray(topology.maxNeighbors)
    val nCount = topology.fillNeighbors(config, safeIndex, buf)
    for (k in 0 until nCount) {
      val idx = buf[k]
      if (!safeZone[idx]) {
        safeZone[idx] = true
        excludedCount++
      }
    }

    val cap = maxPerCell.coerceIn(2, 3)
    val useFullSafeZone = (total - excludedCount) * cap >= config.mines
    val candidates = ArrayList<Int>(total)
    for (i in 0 until total) {
      val excluded = if (useFullSafeZone) safeZone[i] else i == safeIndex
      if (!excluded) candidates.add(i)
    }
    candidates.shuffle(random)

    var remaining = config.mines.coerceAtMost(candidates.size * cap)
    var ptr = 0
    // First pass: plant a mix of 1, 2, and 3-mine stacks so multi-mine feels distinct immediately
    while (remaining > 0 && ptr < candidates.size) {
      val roll = random.nextFloat()
      val desired = when {
        cap >= 3 && roll < 0.20f -> 3
        roll < 0.52f -> 2
        else -> 1
      }.coerceAtMost(remaining).coerceAtMost(cap)
      counts[candidates[ptr++]] = desired
      remaining -= desired
    }
    // Safety top-up if total mines exceeded single pass
    while (remaining > 0) {
      var progressed = false
      for (idx in candidates) {
        if (remaining <= 0) break
        if (counts[idx] < cap) {
          counts[idx]++
          remaining--
          progressed = true
        }
      }
      if (!progressed) break
    }
    return counts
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

  internal fun computeWeightedAdjacents(
    config: BoardConfig,
    mineCounts: IntArray,
    topology: GridTopology = Square8Topology,
  ): IntArray {
    val total = config.totalCells
    val adj = IntArray(total)
    val buf = IntArray(topology.maxNeighbors)
    for (i in 0 until total) {
      if (mineCounts[i] > 0) continue
      val nCount = topology.fillNeighbors(config, i, buf)
      var sum = 0
      for (k in 0 until nCount) {
        sum += mineCounts[buf[k]]
      }
      adj[i] = sum
    }
    return adj
  }

  internal fun applyLiarOffsets(
    config: BoardConfig,
    mines: BooleanArray,
    adj: IntArray,
    safeIndex: Int,
    liarRate: Float,
    topology: GridTopology,
    random: Random,
  ): IntArray {
    val total = config.totalCells
    val deltas = IntArray(total)
    val eligible = ArrayList<Int>(total)
    val buf = IntArray(topology.maxNeighbors)
    for (i in 0 until total) {
      if (mines[i] || i == safeIndex || adj[i] <= 0) continue
      val nCount = topology.fillNeighbors(config, i, buf)
      if (nCount >= 2) eligible.add(i)
    }
    if (eligible.isEmpty()) return deltas

    val desiredCount = (eligible.size * liarRate.coerceIn(0.05f, 0.55f)).toInt().coerceAtLeast(1)
    eligible.shuffle(random)
    val count = desiredCount.coerceAtMost(eligible.size)
    for (k in 0 until count) {
      val idx = eligible[k]
      val trueCount = adj[idx]
      val maxAdj = topology.fillNeighbors(config, idx, buf)
      // Never shift a 1 down to 0 so flood-fill blanks remain genuinely empty.
      deltas[idx] = when {
        trueCount <= 1 -> if (trueCount + 1 <= maxAdj) 1 else 0
        trueCount >= maxAdj -> -1
        else -> if (random.nextBoolean()) 1 else -1
      }
    }
    return deltas
  }

  private fun buildCells(
    total: Int,
    mines: BooleanArray,
    adj: IntArray,
    deltas: IntArray? = null,
  ): List<Cell> = List(total) { i ->
    Cell(
      isMine = mines[i],
      adjacentMines = adj[i],
      clueDelta = deltas?.get(i) ?: 0,
    )
  }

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
    val visibleClue = center.displayClue
    if (!center.isRevealed || visibleClue <= 0) return null

    val buf = IntArray(topology.maxNeighbors)
    val nCount = topology.fillNeighbors(config, centerIndex, buf)
    var flagOrDefusedCount = 0
    val targets = ArrayList<Int>(topology.maxNeighbors)
    for (k in 0 until nCount) {
      val n = buf[k]
      val c = cells[n]
      if (c.isDefused) {
        flagOrDefusedCount += c.effectiveMineCount
      } else if (c.mark == CellMark.FLAG) {
        flagOrDefusedCount += c.effectiveFlagCount
      } else if (!c.isRevealed) {
        targets.add(n)
      }
    }
    if (flagOrDefusedCount != visibleClue || targets.isEmpty()) return null
    return revealTargets(cells, config, targets, mode, livesRemaining, topology)
  }

  /**
   * Smart Tap: when tapping a revealed number whose remaining unrevealed neighbors
   * unambiguously account for its unflagged mine count, flag them in one tap.
   * For MULTI_MINE (maxMinesPerCell > 1), only flags when strictly guaranteed.
   */
  fun autoFlagObviousNeighbors(
    cells: List<Cell>,
    config: BoardConfig,
    centerIndex: Int,
    topology: GridTopology = Square8Topology,
    maxMinesPerCell: Int = 1,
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
      if (c.isDefused) {
        flagOrDefusedCount += c.effectiveMineCount
      } else if (c.mark == CellMark.FLAG) {
        flagOrDefusedCount += c.effectiveFlagCount
      } else if (!c.isRevealed) {
        unflaggedHidden.add(n)
      }
    }
    val remainingMines = center.adjacentMines - flagOrDefusedCount
    if (remainingMines <= 0 || unflaggedHidden.isEmpty()) return null

    val flagEach = when {
      maxMinesPerCell == 1 && unflaggedHidden.size == remainingMines -> 1
      maxMinesPerCell > 1 && unflaggedHidden.size == 1 && remainingMines <= maxMinesPerCell -> remainingMines
      maxMinesPerCell > 1 && remainingMines == unflaggedHidden.size * maxMinesPerCell -> maxMinesPerCell
      else -> return null
    }

    val mutable = cells.toMutableList()
    for (idx in unflaggedHidden) {
      mutable[idx] = mutable[idx].copy(mark = CellMark.FLAG, flagCount = flagEach)
    }
    var totalFlags = 0
    for (c in mutable) {
      totalFlags += c.effectiveFlagCount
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
    var actualSafeCells = 0
    var flagged = 0
    var defused = 0
    for (c in mutable) {
      if (!c.isMine) {
        actualSafeCells++
        if (c.isRevealed) safeRevealed++
      }
      flagged += c.effectiveFlagCount
      if (c.isDefused) defused += c.effectiveMineCount
    }

    val won = !hitMine && safeRevealed >= actualSafeCells
    if (won) {
      // Auto-flag remaining unflagged mines on win, preserving exact stack counts in MULTI_MINE
      flagged = 0
      for (i in mutable.indices) {
        val c = mutable[i]
        if (c.isMine && !c.isDefused && c.effectiveFlagCount != c.effectiveMineCount) {
          mutable[i] = c.copy(mark = CellMark.FLAG, flagCount = c.effectiveMineCount)
        }
        flagged += mutable[i].effectiveFlagCount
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
    maxFlagsPerCell: Int = 1,
  ): Pair<List<Cell>, Int>? {
    val c = cells.getOrNull(index) ?: return null
    if (c.isRevealed || c.isDefused) return null
    val cap = maxFlagsPerCell.coerceIn(1, 3)
    val (nextMark, nextFlagCount) = if (cap == 1) {
      when (c.mark) {
        CellMark.NONE -> CellMark.FLAG to 1
        CellMark.FLAG -> if (questionMarkEnabled) CellMark.QUESTION to 0 else CellMark.NONE to 0
        CellMark.QUESTION -> CellMark.NONE to 0
      }
    } else {
      when {
        c.mark == CellMark.NONE -> CellMark.FLAG to 1
        c.mark == CellMark.FLAG && c.effectiveFlagCount < cap -> CellMark.FLAG to (c.effectiveFlagCount + 1)
        c.mark == CellMark.FLAG -> if (questionMarkEnabled) CellMark.QUESTION to 0 else CellMark.NONE to 0
        else -> CellMark.NONE to 0
      }
    }
    val mutable = cells.toMutableList()
    mutable[index] = c.copy(mark = nextMark, flagCount = nextFlagCount)
    var flagged = 0
    for (cell in mutable) {
      flagged += cell.effectiveFlagCount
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
