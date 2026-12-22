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
 * Deterministic local AI player built on top of MinesweeperSolver.
 * Scales smoothly from casual mistakes (EASY) to fast subset deduction (HARD).
 */
object BotAi {

  fun moveIntervalMs(difficulty: BotDifficulty, random: Random = Random.Default): Long = when (difficulty) {
    BotDifficulty.EASY -> 1850L + random.nextLong(650L)
    BotDifficulty.MEDIUM -> 1050L + random.nextLong(420L)
    BotDifficulty.HARD -> 540L + random.nextLong(260L)
  }

  fun nextAction(
    cells: List<Cell>,
    config: BoardConfig,
    difficulty: BotDifficulty,
    random: Random = Random.Default,
    topology: GridTopology = Square8Topology,
  ): BotAction? {
    val unrevealedUnflagged = ArrayList<Int>()
    for (i in cells.indices) {
      val c = cells[i]
      if (!c.isRevealed && !c.isDefused && c.mark != CellMark.FLAG) {
        unrevealedUnflagged.add(i)
      }
    }
    if (unrevealedUnflagged.isEmpty()) return null

    // On Easy, bot occasionally overlooks pure logic and takes a cautious guess
    val skipLogicChance = when (difficulty) {
      BotDifficulty.EASY -> 0.24f
      BotDifficulty.MEDIUM -> 0.06f
      BotDifficulty.HARD -> 0f
    }

    if (random.nextFloat() >= skipLogicChance) {
      val hint = MinesweeperSolver.findHint(cells, config, topology)
      if (hint != null) {
        return when (hint.kind) {
          HintKind.SAFE -> BotAction.Reveal(hint.index)
          HintKind.MINE -> BotAction.Flag(hint.index)
        }
      }
    }

    // No guaranteed deduction: pick a frontier tile with lowest heuristic risk on Medium/Hard
    if (difficulty == BotDifficulty.EASY) {
      return BotAction.Reveal(unrevealedUnflagged[random.nextInt(unrevealedUnflagged.size)])
    }

    val bestIdx = pickLowestRiskGuess(cells, config, unrevealedUnflagged, random, topology)
    return BotAction.Reveal(bestIdx)
  }

  private fun pickLowestRiskGuess(
    cells: List<Cell>,
    config: BoardConfig,
    candidates: List<Int>,
    random: Random,
    topology: GridTopology,
  ): Int {
    val buf = IntArray(topology.maxNeighbors)
    var bestScore = Float.MAX_VALUE
    val bestPool = ArrayList<Int>()

    for (idx in candidates) {
      val nCount = topology.fillNeighbors(config, idx, buf)
      var riskSum = 0f
      var clueCount = 0
      for (k in 0 until nCount) {
        val n = cells[buf[k]]
        if (!n.isRevealed || n.adjacentMines <= 0) continue
        val nBuf = IntArray(topology.maxNeighbors)
        val nnCount = topology.fillNeighbors(config, buf[k], nBuf)
        var flagged = 0
        var hidden = 0
        for (j in 0 until nnCount) {
          val nc = cells[nBuf[j]]
          if (nc.mark == CellMark.FLAG || nc.isDefused) flagged++
          else if (!nc.isRevealed) hidden++
        }
        if (hidden > 0) {
          val rem = (n.adjacentMines - flagged).coerceAtLeast(0).toFloat()
          riskSum += rem / hidden
          clueCount++
        }
      }
      // Prefer untouched tiles away from high-density clues over risky 50/50 cells
      val score = if (clueCount > 0) riskSum / clueCount else 0.19f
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
