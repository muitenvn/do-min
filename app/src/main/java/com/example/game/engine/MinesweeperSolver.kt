package com.example.game.engine

import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.HintKind
import com.example.game.model.HintResult

/**
 * Deterministic constraint-propagation solver for Minesweeper.
 * Used both to verify No-Guess boards and to provide guaranteed logical hints.
 */
object MinesweeperSolver {

  private data class Constraint(
    val vars: IntArray,
    val mineCount: Int,
  ) {
    fun isSubsetOf(other: Constraint): Boolean {
      if (vars.size >= other.vars.size) return false
      var i = 0
      var j = 0
      while (i < vars.size && j < other.vars.size) {
        val a = vars[i]
        val b = other.vars[j]
        when {
          a == b -> { i++; j++ }
          a > b -> j++
          else -> return false
        }
      }
      return i == vars.size
    }

    fun difference(subset: Constraint): IntArray {
      val result = IntArray(vars.size - subset.vars.size)
      var i = 0
      var j = 0
      var k = 0
      while (i < vars.size) {
        if (j < subset.vars.size && vars[i] == subset.vars[j]) {
          i++; j++
        } else {
          result[k++] = vars[i++]
        }
      }
      return result
    }
  }

  /**
   * Simulates logical deduction from [startIndex] on a fully placed minefield.
   * Returns true if every non-mine cell can be revealed without guessing.
   */
  fun isSolvableByLogic(
    config: BoardConfig,
    mines: BooleanArray,
    adjacents: IntArray,
    startIndex: Int,
    topology: GridTopology = Square8Topology,
  ): Boolean {
    val total = config.totalCells
    val revealed = BooleanArray(total)
    val knownMine = BooleanArray(total)
    val neighborBuf = IntArray(topology.maxNeighbors)
    var revealedSafeCount = 0
    val targetSafe = config.totalSafeCells

    fun floodReveal(seed: Int) {
      val stack = IntArray(total)
      var top = 0
      if (!revealed[seed] && !mines[seed]) {
        revealed[seed] = true
        revealedSafeCount++
        if (adjacents[seed] == 0) stack[top++] = seed
      }
      while (top > 0) {
        val cur = stack[--top]
        val nCount = topology.fillNeighbors(config, cur, neighborBuf)
        for (i in 0 until nCount) {
          val n = neighborBuf[i]
          if (!revealed[n] && !mines[n]) {
            revealed[n] = true
            revealedSafeCount++
            if (adjacents[n] == 0) stack[top++] = n
          }
        }
      }
    }

    floodReveal(startIndex)
    if (revealedSafeCount >= targetSafe) return true

    val maxIterations = total * 2 + 16
    var iter = 0
    while (iter++ < maxIterations && revealedSafeCount < targetSafe) {
      val deduction = findNextDeduction(
        config = config,
        isRevealed = { revealed[it] },
        isKnownMine = { knownMine[it] },
        adjacentOf = { adjacents[it] },
        topology = topology,
      )
      if (deduction.safe.isEmpty() && deduction.mines.isEmpty()) {
        // End-game minecount check: if remaining unrevealed == remaining mines, solvable
        var hiddenUnknown = 0
        var flaggedCount = 0
        for (i in 0 until total) {
          if (knownMine[i]) flaggedCount++
          else if (!revealed[i]) hiddenUnknown++
        }
        val remainingMines = config.mines - flaggedCount
        return remainingMines == 0 || remainingMines == hiddenUnknown
      }
      for (m in deduction.mines) {
        knownMine[m] = true
      }
      for (s in deduction.safe) {
        if (!revealed[s]) floodReveal(s)
      }
    }
    return revealedSafeCount >= targetSafe
  }

  /**
   * Returns a single logically guaranteed hint from the current player-visible board state.
   */
  fun findHint(
    cells: List<Cell>,
    config: BoardConfig,
    topology: GridTopology = Square8Topology,
    allowSubset: Boolean = true,
    allowGlobalMinecount: Boolean = true,
  ): HintResult? {
    val total = config.totalCells
    val deduction = findNextDeduction(
      config = config,
      isRevealed = { cells[it].isRevealed },
      isKnownMine = { cells[it].isDefused || cells[it].mark == CellMark.FLAG },
      adjacentOf = { cells[it].adjacentMines },
      topology = topology,
      allowSubset = allowSubset,
    )
    // Prefer revealing a safe tile, otherwise point out a guaranteed mine
    deduction.safe.firstOrNull { !cells[it].isRevealed && cells[it].mark != CellMark.FLAG }?.let {
      return HintResult(index = it, kind = HintKind.SAFE)
    }
    deduction.mines.firstOrNull { !cells[it].isRevealed && !cells[it].isDefused && cells[it].mark != CellMark.FLAG }?.let {
      return HintResult(index = it, kind = HintKind.MINE)
    }

    if (!allowGlobalMinecount) return null

    // Fallback minecount deduction when user flagged everything correctly
    var hidden = 0
    var flaggedOrDefused = 0
    val unknowns = ArrayList<Int>()
    for (i in 0 until total) {
      val c = cells[i]
      if (c.isDefused || c.mark == CellMark.FLAG) flaggedOrDefused++
      else if (!c.isRevealed) {
        hidden++
        unknowns.add(i)
      }
    }
    val remainingMines = config.mines - flaggedOrDefused
    if (unknowns.isNotEmpty()) {
      if (remainingMines == 0) return HintResult(unknowns.first(), HintKind.SAFE)
      if (remainingMines == hidden) return HintResult(unknowns.first(), HintKind.MINE)
    }
    return null
  }

  private class Deduction(
    val safe: Set<Int>,
    val mines: Set<Int>,
  )

  private fun findNextDeduction(
    config: BoardConfig,
    isRevealed: (Int) -> Boolean,
    isKnownMine: (Int) -> Boolean,
    adjacentOf: (Int) -> Int,
    topology: GridTopology = Square8Topology,
    allowSubset: Boolean = true,
  ): Deduction {
    val total = config.totalCells
    val safe = LinkedHashSet<Int>()
    val mines = LinkedHashSet<Int>()
    val neighborBuf = IntArray(topology.maxNeighbors)
    val constraints = ArrayList<Constraint>()

    // 1. Single-cell rules + collect active constraints
    for (idx in 0 until total) {
      if (!isRevealed(idx)) continue
      val adj = adjacentOf(idx)
      if (adj <= 0) continue

      val nCount = topology.fillNeighbors(config, idx, neighborBuf)
      var mineKnown = 0
      val unknownList = IntArray(topology.maxNeighbors)
      var uCount = 0
      for (k in 0 until nCount) {
        val n = neighborBuf[k]
        if (isKnownMine(n)) {
          mineKnown++
        } else if (!isRevealed(n)) {
          unknownList[uCount++] = n
        }
      }
      if (uCount == 0) continue
      val remaining = adj - mineKnown
      if (remaining <= 0) {
        for (k in 0 until uCount) safe.add(unknownList[k])
      } else if (remaining == uCount) {
        for (k in 0 until uCount) mines.add(unknownList[k])
      } else {
        val sortedVars = unknownList.copyOf(uCount)
        sortedVars.sort()
        constraints.add(Constraint(sortedVars, remaining))
      }
    }

    if (safe.isNotEmpty() || mines.isNotEmpty() || !allowSubset) {
      return Deduction(safe, mines)
    }

    // 2. Pairwise subset constraint reduction
    val count = constraints.size
    for (i in 0 until count) {
      val a = constraints[i]
      for (j in 0 until count) {
        if (i == j) continue
        val b = constraints[j]
        if (!a.isSubsetOf(b)) continue
        val diffVars = b.difference(a)
        val diffMines = b.mineCount - a.mineCount
        if (diffMines == 0) {
          for (v in diffVars) safe.add(v)
        } else if (diffMines == diffVars.size) {
          for (v in diffVars) mines.add(v)
        }
      }
    }

    return Deduction(safe, mines)
  }

  /**
   * Returns a strictly guaranteed hint for Multi-Mine boards (up to [maxMinesPerCell] mines per cell).
   */
  fun findMultiMineHint(
    cells: List<Cell>,
    config: BoardConfig,
    maxMinesPerCell: Int = 3,
    topology: GridTopology = Square8Topology,
  ): HintResult? {
    val buf = IntArray(topology.maxNeighbors)
    var firstMineHint: Int? = null
    for (idx in cells.indices) {
      val c = cells[idx]
      if (!c.isRevealed || c.adjacentMines <= 0) continue
      val nCount = topology.fillNeighbors(config, idx, buf)
      var placedFlags = 0
      val unknowns = ArrayList<Int>(topology.maxNeighbors)
      for (k in 0 until nCount) {
        val n = buf[k]
        val nc = cells[n]
        if (nc.isDefused) placedFlags += nc.effectiveMineCount
        else if (nc.mark == CellMark.FLAG) placedFlags += nc.effectiveFlagCount
        else if (!nc.isRevealed) unknowns.add(n)
      }
      if (unknowns.isEmpty()) continue
      val remaining = c.adjacentMines - placedFlags
      if (remaining <= 0) {
        return HintResult(unknowns.first(), HintKind.SAFE)
      }
      if (remaining == unknowns.size * maxMinesPerCell || (unknowns.size == 1 && remaining in 1..maxMinesPerCell)) {
        if (firstMineHint == null) firstMineHint = unknowns.first()
      }
    }
    if (firstMineHint != null) return HintResult(firstMineHint, HintKind.MINE)

    // Global minecount fallback
    var placedTotal = 0
    val allUnknowns = ArrayList<Int>()
    for (i in cells.indices) {
      val c = cells[i]
      if (c.isDefused) placedTotal += c.effectiveMineCount
      else if (c.mark == CellMark.FLAG) placedTotal += c.effectiveFlagCount
      else if (!c.isRevealed) allUnknowns.add(i)
    }
    val globalRem = config.mines - placedTotal
    if (allUnknowns.isNotEmpty()) {
      if (globalRem == 0) return HintResult(allUnknowns.first(), HintKind.SAFE)
      if (globalRem == allUnknowns.size * maxMinesPerCell) return HintResult(allUnknowns.first(), HintKind.MINE)
    }
    return null
  }

  /**
   * Returns a strictly guaranteed hint for LIAR boards (non-zero clues shifted by ±1, 0 always honest)
   * without peeking at hidden [Cell.clueDelta].
   */
  fun findLiarHint(
    cells: List<Cell>,
    config: BoardConfig,
    topology: GridTopology = Square8Topology,
  ): HintResult? {
    val buf = IntArray(topology.maxNeighbors)
    var firstMineHint: Int? = null
    for (idx in cells.indices) {
      val c = cells[idx]
      if (!c.isRevealed) continue
      val d = c.displayClue
      val nCount = topology.fillNeighbors(config, idx, buf)
      var placedFlags = 0
      val unknowns = ArrayList<Int>(topology.maxNeighbors)
      for (k in 0 until nCount) {
        val n = buf[k]
        val nc = cells[n]
        if (nc.isDefused || nc.mark == CellMark.FLAG) placedFlags++
        else if (!nc.isRevealed) unknowns.add(n)
      }
      if (unknowns.isEmpty()) continue
      // 0 is never a liar; non-zero lies by at most ±1 so true count lies in [max(1, d-1), d+1].
      val maxTrue = if (d == 0) 0 else d + 1
      val minTrue = if (d <= 1) d else d - 1
      if (placedFlags >= maxTrue) {
        return HintResult(unknowns.first(), HintKind.SAFE)
      }
      if (minTrue - placedFlags >= unknowns.size && firstMineHint == null) {
        firstMineHint = unknowns.first()
      }
    }
    if (firstMineHint != null) return HintResult(firstMineHint, HintKind.MINE)

    // Global exact minecount fallback (total board mines never lie).
    var placedTotal = 0
    val allUnknowns = ArrayList<Int>()
    for (i in cells.indices) {
      val c = cells[i]
      if (c.isDefused || c.mark == CellMark.FLAG) placedTotal++
      else if (!c.isRevealed) allUnknowns.add(i)
    }
    val globalRem = config.mines - placedTotal
    if (allUnknowns.isNotEmpty()) {
      if (globalRem == 0) return HintResult(allUnknowns.first(), HintKind.SAFE)
      if (globalRem == allUnknowns.size) return HintResult(allUnknowns.first(), HintKind.MINE)
    }
    return null
  }

  internal fun fillNeighbors(config: BoardConfig, index: Int, out: IntArray): Int =
    Square8Topology.fillNeighbors(config, index, out)
}
