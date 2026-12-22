package com.example.game.engine

import com.example.game.model.BoardConfig

enum class TopologyKind {
  SQUARE_8,
  HEX_6,
  KNIGHT_8,
}

/**
 * Defines which cells count as neighbors for clue calculation, flood fill, and solver logic.
 * Shared across standard square boards, hexagonal boards, and rule-bending jump boards.
 */
interface GridTopology {
  val kind: TopologyKind
  val maxNeighbors: Int
  fun fillNeighbors(config: BoardConfig, index: Int, out: IntArray): Int
}

object Square8Topology : GridTopology {
  override val kind: TopologyKind = TopologyKind.SQUARE_8
  override val maxNeighbors: Int = 8

  override fun fillNeighbors(config: BoardConfig, index: Int, out: IntArray): Int {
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

/**
 * Odd-r horizontal offset hexagonal grid where every interior cell has exactly 6 neighbors.
 */
object Hex6Topology : GridTopology {
  override val kind: TopologyKind = TopologyKind.HEX_6
  override val maxNeighbors: Int = 6

  private val evenRowDr = intArrayOf(0, 0, -1, -1, 1, 1)
  private val evenRowDc = intArrayOf(-1, 1, -1, 0, -1, 0)

  private val oddRowDr = intArrayOf(0, 0, -1, -1, 1, 1)
  private val oddRowDc = intArrayOf(-1, 1, 0, 1, 0, 1)

  override fun fillNeighbors(config: BoardConfig, index: Int, out: IntArray): Int {
    val row = config.rowOf(index)
    val col = config.colOf(index)
    val drs = if ((row and 1) == 0) evenRowDr else oddRowDr
    val dcs = if ((row and 1) == 0) evenRowDc else oddRowDc
    var count = 0
    for (i in 0 until 6) {
      val nr = row + drs[i]
      val nc = col + dcs[i]
      if (config.inBounds(nr, nc)) {
        out[count++] = config.indexOf(nr, nc)
      }
    }
    return count
  }
}

/**
 * Chess knight jump neighborhood (up to 8 symmetric offsets).
 */
object Knight8Topology : GridTopology {
  override val kind: TopologyKind = TopologyKind.KNIGHT_8
  override val maxNeighbors: Int = 8

  private val dr = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
  private val dc = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)

  override fun fillNeighbors(config: BoardConfig, index: Int, out: IntArray): Int {
    val row = config.rowOf(index)
    val col = config.colOf(index)
    var count = 0
    for (i in 0 until 8) {
      val nr = row + dr[i]
      val nc = col + dc[i]
      if (config.inBounds(nr, nc)) {
        out[count++] = config.indexOf(nr, nc)
      }
    }
    return count
  }
}

fun topologyFor(kind: TopologyKind): GridTopology = when (kind) {
  TopologyKind.SQUARE_8 -> Square8Topology
  TopologyKind.HEX_6 -> Hex6Topology
  TopologyKind.KNIGHT_8 -> Knight8Topology
}
