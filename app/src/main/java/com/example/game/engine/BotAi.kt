package com.example.game.engine

import com.example.game.model.BoardConfig
import com.example.game.model.Cell
import com.example.game.model.CellMark
import com.example.game.model.HintKind
import kotlin.random.Random

enum class BotDifficulty(val storageKey: String) {
  EASY("easy"),
  MEDIUM("medium"),
  HARD("hard");

  companion object {
    fun fromKey(key: String?): BotDifficulty =
      entries.firstOrNull { it.storageKey == key } ?: MEDIUM
  }
}

sealed class BotAction {
  data class Reveal(val index: Int) : BotAction()
  data class Flag(val index: Int) : BotAction()
}

/**
 * Local AI player that sees STRICTLY public visible clues (zero access to hidden mines or unrevealed numbers).
 * Balanced across three distinct human-like tiers: EASY, MEDIUM, and HARD.
 */
object BotAi {

  /**
   * Strips every hidden field from unrevealed tiles so bots can provably never inspect
   * mine locations, mine stacks, or unrevealed clue numbers.
   */
  fun sanitizeVisibleCellsForBot(cells: List<Cell>): List<Cell> = cells.map { c ->
    if (c.isRevealed) {
      Cell(
        isMine = false,
        mineCount = 0,
        adjacentMines = c.displayClue,
        clueDelta = 0,
        isRevealed = true,
        isDefused = c.isDefused,
        mark = CellMark.NONE,
      )
    } else {
      Cell(
        isMine = false,
        mineCount = 0,
        adjacentMines = 0,
        clueDelta = 0,
        isRevealed = false,
        isDefused = c.isDefused,
        mark = if (c.mark == CellMark.FLAG) CellMark.FLAG else CellMark.NONE,
      )
    }
  }

  fun moveIntervalMs(difficulty: BotDifficulty, random: Random = Random.Default): Long = when (difficulty) {
    BotDifficulty.EASY -> 3200L + random.nextLong(1200L)
    BotDifficulty.MEDIUM -> 2100L + random.nextLong(800L)
    BotDifficulty.HARD -> 1250L + random.nextLong(450L)
  }

  fun nextAction(
    cells: List<Cell>,
    config: BoardConfig,
    difficulty: BotDifficulty,
    random: Random = Random.Default,
    topology: GridTopology = Square8Topology,
  ): BotAction? {
    val visibleCells = sanitizeVisibleCellsForBot(cells)
    val unrevealedUnflagged = ArrayList<Int>()
    var knownFlagCount = 0
    var totalHidden = 0
    for (i in visibleCells.indices) {
      val c = visibleCells[i]
      if (c.isDefused || c.mark == CellMark.FLAG) {
        knownFlagCount++
      } else if (!c.isRevealed) {
        totalHidden++
        unrevealedUnflagged.add(i)
      }
    }
    if (unrevealedUnflagged.isEmpty()) return null

    // Balance both deduction depth and slip rate so Easy, Medium, and Hard feel genuinely distinct
    val skipLogicChance = when (difficulty) {
      BotDifficulty.EASY -> 0.42f
      BotDifficulty.MEDIUM -> 0.18f
      BotDifficulty.HARD -> 0.05f
    }
    val allowSubset = difficulty == BotDifficulty.HARD
    val allowGlobalMinecount = difficulty == BotDifficulty.HARD

    if (random.nextFloat() >= skipLogicChance) {
      val hint = MinesweeperSolver.findHint(
        cells = visibleCells,
        config = config,
        topology = topology,
        allowSubset = allowSubset,
        allowGlobalMinecount = allowGlobalMinecount,
      )
      if (hint != null) {
        return when (hint.kind) {
          HintKind.SAFE -> BotAction.Reveal(hint.index)
          HintKind.MINE -> BotAction.Flag(hint.index)
        }
      }
    }

    // No guaranteed deduction: Easy picks blindly; Medium/Hard estimate risk strictly from visible clues & public mine count
    if (difficulty == BotDifficulty.EASY) {
      return BotAction.Reveal(unrevealedUnflagged[random.nextInt(unrevealedUnflagged.size)])
    }

    val baselineRisk = (config.mines - knownFlagCount).coerceAtLeast(0).toFloat() / totalHidden.coerceAtLeast(1)
    val bestIdx = pickLowestRiskGuess(visibleCells, config, unrevealedUnflagged, baselineRisk, random, topology)
    return BotAction.Reveal(bestIdx)
  }

  private fun pickLowestRiskGuess(
    visibleCells: List<Cell>,
    config: BoardConfig,
    candidates: List<Int>,
    baselineRisk: Float,
    random: Random,
    topology: GridTopology,
  ): Int {
    val buf = IntArray(topology.maxNeighbors)
    val nBuf = IntArray(topology.maxNeighbors)
    var bestScore = Float.MAX_VALUE
    val bestPool = ArrayList<Int>()

    for (idx in candidates) {
      val nCount = topology.fillNeighbors(config, idx, buf)
      var riskSum = 0f
      var clueCount = 0
      for (k in 0 until nCount) {
        val n = visibleCells[buf[k]]
        if (!n.isRevealed || n.adjacentMines <= 0) continue
        val nnCount = topology.fillNeighbors(config, buf[k], nBuf)
        var flagged = 0
        var hidden = 0
        for (j in 0 until nnCount) {
          val nc = visibleCells[nBuf[j]]
          if (nc.mark == CellMark.FLAG || nc.isDefused) flagged++
          else if (!nc.isRevealed) hidden++
        }
        if (hidden > 0) {
          val rem = (n.adjacentMines - flagged).coerceAtLeast(0).toFloat()
          riskSum += rem / hidden
          clueCount++
        }
      }
      val score = if (clueCount > 0) riskSum / clueCount else baselineRisk
      if (score < bestScore - 0.01f) {
        bestScore = score
        bestPool.clear()
        bestPool.add(idx)
      } else if (score <= bestScore + 0.01f) {
        bestPool.add(idx)
      }
    }

    return if (bestPool.isNotEmpty()) bestPool[random.nextInt(bestPool.size)]
    else candidates[random.nextInt(candidates.size)]
  }
}
