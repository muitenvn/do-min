package com.example

import com.example.game.engine.Hex6Topology
import com.example.game.engine.Knight8Topology
import com.example.game.engine.Square8Topology
import com.example.game.engine.topologyFor
import com.example.game.engine.TopologyKind
import com.example.game.model.BoardConfig
import com.example.game.model.ExplosionFxLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GridTopologyTest {

  private fun neighborsOf(topology: com.example.game.engine.GridTopology, config: BoardConfig, index: Int): Set<Int> {
    val buf = IntArray(topology.maxNeighbors)
    val count = topology.fillNeighbors(config, index, buf)
    return (0 until count).map { buf[it] }.toSet()
  }

  private fun assertSymmetric(topology: com.example.game.engine.GridTopology, config: BoardConfig) {
    for (i in 0 until config.totalCells) {
      val nbs = neighborsOf(topology, config, i)
      assertTrue("Self must not be a neighbor for $i", i !in nbs)
      for (n in nbs) {
        assertTrue("Neighbor $n out of bounds", n in 0 until config.totalCells)
        val back = neighborsOf(topology, config, n)
        assertTrue("Expected symmetric edge $n -> $i for ${topology.kind}", i in back)
      }
    }
  }

  @Test
  fun square8TopologyCountsAndSymmetry() {
    val config = BoardConfig(rows = 7, cols = 7, mines = 5)
    assertEquals(Square8Topology, topologyFor(TopologyKind.SQUARE_8))
    assertEquals(8, neighborsOf(Square8Topology, config, config.indexOf(3, 3)).size)
    assertEquals(3, neighborsOf(Square8Topology, config, config.indexOf(0, 0)).size)
    assertSymmetric(Square8Topology, config)
  }

  @Test
  fun hex6TopologyCountsAndSymmetry() {
    val config = BoardConfig(rows = 7, cols = 7, mines = 5)
    assertEquals(Hex6Topology, topologyFor(TopologyKind.HEX_6))
    // Interior even row and interior odd row both have exactly 6 neighbors
    assertEquals(6, neighborsOf(Hex6Topology, config, config.indexOf(2, 3)).size)
    assertEquals(6, neighborsOf(Hex6Topology, config, config.indexOf(3, 3)).size)
    assertSymmetric(Hex6Topology, config)
  }

  @Test
  fun knight8TopologyCountsAndSymmetry() {
    val config = BoardConfig(rows = 8, cols = 8, mines = 5)
    assertEquals(Knight8Topology, topologyFor(TopologyKind.KNIGHT_8))
    assertEquals(8, neighborsOf(Knight8Topology, config, config.indexOf(4, 4)).size)
    assertEquals(2, neighborsOf(Knight8Topology, config, config.indexOf(0, 0)).size)
    assertSymmetric(Knight8Topology, config)
  }

  @Test
  fun explosionFxLevelStorageRoundTrip() {
    assertEquals(ExplosionFxLevel.OFF, ExplosionFxLevel.fromKey("off"))
    assertEquals(ExplosionFxLevel.LIGHT, ExplosionFxLevel.fromKey("light"))
    assertEquals(ExplosionFxLevel.FULL, ExplosionFxLevel.fromKey("full"))
    assertEquals(ExplosionFxLevel.FULL, ExplosionFxLevel.fromKey("unknown"))
    assertEquals(ExplosionFxLevel.FULL, ExplosionFxLevel.fromKey(null))
  }
}
