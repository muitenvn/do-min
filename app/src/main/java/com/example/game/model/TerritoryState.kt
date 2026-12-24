package com.example.game.model

import com.example.game.engine.BotDifficulty

/**
 * Building types constructible on tiles owned by a faction in Territory Conquest.
 */
enum class BuildingType(val cost: Int) {
  NONE(0),
  HOUSE(15),
  INDUSTRY(30),
  FACTORY(45),
}

object FactionIds {
  const val NEUTRAL = -1
  const val PLAYER = 0
  const val BOT_1 = 1
  const val BOT_2 = 2
  const val BOT_3 = 3
}

data class FactionState(
  val id: Int,
  val isPlayer: Boolean,
  val difficulty: BotDifficulty? = null,
  val resources: Double = 15.0,
  val dominance: Double = 0.0,
  val resourceRatePerSec: Double = 0.0,
  val dominanceRatePerSec: Double = 0.0,
  val ownedCount: Int = 0,
  val houseCount: Int = 0,
  val industryCount: Int = 0,
  val factoryCount: Int = 0,
  val collapsesSuffered: Int = 0,
  val lastCollapsedTiles: Int = 0,
  val radarProgressMs: Long = 0L,
  val correctFlags: Int = 0,
  val flagBonus: Int = 0,
) {
  val totalBuildings: Int get() = houseCount + industryCount + factoryCount
  val displayResources: Int get() = resources.toInt().coerceAtLeast(0)
  val displayDominance: Int get() = dominance.toInt().coerceAtLeast(0)
}

data class CollapseNotice(
  val eventId: Long,
  val factionId: Int,
  val lostTiles: Int,
  val lostBuildings: Int,
)

data class TerritoryState(
  val botCount: Int = 2,
  val botDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
  val owners: List<Int> = emptyList(),
  val buildings: List<BuildingType> = emptyList(),
  val craters: List<Boolean> = emptyList(),
  val radarMarks: Set<Int> = emptySet(),
  val changedClueIndices: Set<Int> = emptySet(),
  val factions: List<FactionState> = emptyList(),
  val selectedBuilding: BuildingType = BuildingType.NONE,
  val lastCollapseNotice: CollapseNotice? = null,
  val winnerFactionId: Int? = null,
  val matchEnded: Boolean = false,
  val isNewRecord: Boolean = false,
  val seed: Long = 0L,
) {
  val playerFaction: FactionState?
    get() = factions.firstOrNull { it.isPlayer }

  val totalPlayableTiles: Int
    get() = owners.size
}
