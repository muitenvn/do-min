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
  ): Boolean {
    val total = config.totalCells
    val revealed = BooleanArray(total)
    val knownMine = BooleanArray(total)
    val neighborBuf = IntArray(8)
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
        val nCount = fillNeighbors(config, cur, neighborBuf)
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
  fun findHint(cells: List<Cell>, config: BoardConfig): HintResult? {
    val total = config.totalCells
    val deduction = findNextDeduction(
      config = config,
      isRevealed = { cells[it].isRevealed },
      isKnownMine = { cells[it].isDefused || cells[it].mark == CellMark.FLAG },
      adjacentOf = { cells[it].adjacentMines },
    )
    // Prefer revealing a safe tile, otherwise point out a guaranteed mine
    deduction.safe.firstOrNull { !cells[it].isRevealed && cells[it].mark != CellMark.FLAG }?.let {
      return HintResult(index = it, kind = HintKind.SAFE)
    }
    deduction.mines.firstOrNull { !cells[it].isRevealed && !cells[it].isDefused && cells[it].mark != CellMark.FLAG }?.let {
      return HintResult(index = it, kind = HintKind.MINE)
    }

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
  ): Deduction {
    val total = config.totalCells
    val safe = LinkedHashSet<Int>()
    val mines = LinkedHashSet<Int>()
    val neighborBuf = IntArray(8)
    val constraints = ArrayList<Constraint>()

    // 1. Single-cell rules + collect active constraints
    for (idx in 0 until total) {
      if (!isRevealed(idx)) continue
      val adj = adjacentOf(idx)
      if (adj <= 0) continue

      val nCount = fillNeighbors(config, idx, neighborBuf)
      var mineKnown = 0
      val unknownList = IntArray(8)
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

    if (safe.isNotEmpty() || mines.isNotEmpty()) {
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

  internal fun fillNeighbors(config: BoardConfig, index: Int, out: IntArray): Int {
    val row = config.rowOf(index)
    val col = config.colOf(index)
    var count = 0
    for (dr in -1..1) {
      val nr = row + dr
      if (nr !in 0 until config.rows) continue
      for (dc in -1..1) {
        if (dr == 0 && dc == 0) continue
        val nc = col + dc
        if (nc !in 0 until config.cols) continue
        out[count++] = config.indexOf(nr, nc)
      }
    }
    return count
  }
}
