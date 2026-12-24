package com.example.game.model

data class SeismicState(
  val changedIndices: Set<Int> = emptySet(),
  val quakeCount: Int = 0,
  val relocatedCount: Int = 0,
)

enum class DelveUpgrade {
  SCANNER,
  SHIELD,
  DRILL,
  GREED,
}

data class DelveState(
  val floor: Int = 1,
  val gold: Int = 0,
  val hp: Int = 3,
  val maxHp: Int = 3,
  val scannerCharges: Int = 1,
  val scannerMaxCharges: Int = 1,
  val drillCharges: Int = 0,
  val drillMaxCharges: Int = 0,
  val drillArmed: Boolean = false,
  val greedLevel: Int = 0,
  val floorCleared: Boolean = false,
  val totalGoldEarned: Int = 0,
) {
  val goldPerTile: Int get() = 1 + greedLevel
  val floorBonus: Int get() = 20 + floor * 8

  fun upgradeCost(upgrade: DelveUpgrade): Int = when (upgrade) {
    DelveUpgrade.SCANNER -> 25 + (scannerMaxCharges - 1) * 20
    DelveUpgrade.SHIELD -> if (hp < maxHp && maxHp >= MAX_HP) 25 else 30 + (maxHp - 3) * 20
    DelveUpgrade.DRILL -> 30 + drillMaxCharges * 25
    DelveUpgrade.GREED -> 35 + greedLevel * 30
  }

  fun isUpgradeMaxed(upgrade: DelveUpgrade): Boolean = when (upgrade) {
    DelveUpgrade.SCANNER -> scannerMaxCharges >= MAX_SCANNER_CHARGES && scannerCharges >= scannerMaxCharges
    DelveUpgrade.SHIELD -> maxHp >= MAX_HP && hp >= maxHp
    DelveUpgrade.DRILL -> drillMaxCharges >= MAX_DRILL_CHARGES && drillCharges >= drillMaxCharges
    DelveUpgrade.GREED -> greedLevel >= MAX_GREED_LEVEL
  }

  companion object {
    const val MAX_SCANNER_CHARGES = 4
    const val MAX_HP = 6
    const val MAX_DRILL_CHARGES = 3
    const val MAX_GREED_LEVEL = 3
  }
}
