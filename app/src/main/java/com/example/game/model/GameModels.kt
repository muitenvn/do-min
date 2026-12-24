package com.example.game.model

enum class GameMode {
  CLASSIC,
  NO_GUESS,
  TIMED,
  FOG,
  LIVES,
  ENDLESS,
  BOT_DUEL,
  TERRITORY,
  HEX,
  MULTI_MINE,
  LIAR,
  KNIGHT,
  SEISMIC,
  DELVE,
}

enum class Difficulty {
  EASY,
  MEDIUM,
  HARD,
  CUSTOM,
}

enum class GamePhase {
  READY,
  GENERATING,
  PLAYING,
  WON,
  LOST_MINE,
  LOST_TIME,
}

enum class CellMark {
  NONE,
  FLAG,
  QUESTION,
}

enum class ToolMode {
  REVEAL,
  FLAG,
}

enum class ExplosionFxLevel(val storageKey: String) {
  OFF("off"),
  LIGHT("light"),
  FULL("full");

  companion object {
    fun fromKey(key: String?): ExplosionFxLevel =
      entries.firstOrNull { it.storageKey == key } ?: FULL
  }
}

enum class HintKind {
  SAFE,
  MINE,
}

data class HintResult(
  val index: Int,
  val kind: HintKind,
)

data class CustomBoardConfig(
  val rows: Int = 12,
  val cols: Int = 12,
  val mines: Int = 24,
) {
  fun sanitized(): CustomBoardConfig {
    val safeRows = rows.coerceIn(6, 30)
    val safeCols = cols.coerceIn(6, 30)
    val maxMines = (safeRows * safeCols - 9).coerceAtLeast(1)
    return copy(rows = safeRows, cols = safeCols, mines = mines.coerceIn(1, maxMines))
  }
}

data class BoardConfig(
  val rows: Int,
  val cols: Int,
  val mines: Int,
  val timeLimitSeconds: Int? = null,
  val maxLives: Int = 1,
  val wave: Int = 1,
) {
  val totalCells: Int get() = rows * cols
  val totalSafeCells: Int get() = (totalCells - mines).coerceAtLeast(0)
  fun indexOf(row: Int, col: Int): Int = row * cols + col
  fun rowOf(index: Int): Int = index / cols
  fun colOf(index: Int): Int = index % cols
  fun inBounds(row: Int, col: Int): Boolean = row in 0 until rows && col in 0 until cols
}

data class Cell(
  val isMine: Boolean = false,
  val mineCount: Int = if (isMine) 1 else 0,
  val adjacentMines: Int = 0,
  val clueDelta: Int = 0,
  val isRevealed: Boolean = false,
  val mark: CellMark = CellMark.NONE,
  val flagCount: Int = 0,
  val isExploded: Boolean = false,
  val isDefused: Boolean = false,
  val isWrongFlag: Boolean = false,
) {
  val displayClue: Int get() = (adjacentMines + clueDelta).coerceAtLeast(0)
  val isLiarClue: Boolean get() = clueDelta != 0
  val effectiveMineCount: Int get() = if (mineCount > 0) mineCount else if (isMine) 1 else 0
  val effectiveFlagCount: Int get() = when {
    flagCount > 0 -> flagCount
    mark == CellMark.FLAG -> 1
    else -> 0
  }
}

data class GameState(
  val mode: GameMode = GameMode.CLASSIC,
  val difficulty: Difficulty = Difficulty.EASY,
  val config: BoardConfig = BoardPresetProvider.configFor(GameMode.CLASSIC, Difficulty.EASY),
  val cells: List<Cell> = List(config.totalCells) { Cell() },
  val phase: GamePhase = GamePhase.READY,
  val elapsedSeconds: Int = 0,
  val remainingSeconds: Int = 0,
  val livesRemaining: Int = 1,
  val noGuessVerified: Boolean = false,
  val hint: HintResult? = null,
  val firstClickDone: Boolean = false,
  val safeRevealedCount: Int = 0,
  val flaggedCount: Int = 0,
  val defusedCount: Int = 0,
  val lastRevealedIndex: Int = -1,
  val isNewRecord: Boolean = false,
  val shieldHitEventId: Long = 0L,
  val lastToastEvent: StatusEvent? = null,
) {
  val minesRemaining: Int get() = config.mines - flaggedCount - defusedCount
  val isGameOver: Boolean get() = phase == GamePhase.WON || phase == GamePhase.LOST_MINE || phase == GamePhase.LOST_TIME
  val isActive: Boolean get() = phase == GamePhase.PLAYING || phase == GamePhase.READY || phase == GamePhase.GENERATING
}

sealed class StatusEvent {
  data object HintNone : StatusEvent()
  data class HintFound(val kind: HintKind) : StatusEvent()
  data class AutoFlagged(val count: Int) : StatusEvent()
  data object ShieldHit : StatusEvent()
  data class TerritoryCollapse(val factionId: Int, val lostTiles: Int, val lostBuildings: Int) : StatusEvent()
  data object TerritoryNotEnoughRes : StatusEvent()
  data object TerritoryClusterRisk : StatusEvent()
  data object TerritoryRadarFound : StatusEvent()
  data class SeismicQuake(val changedClues: Int, val relocated: Int) : StatusEvent()
  data object DelveScannerSafe : StatusEvent()
  data object DelveScannerMine : StatusEvent()
  data object DelveDrillArmed : StatusEvent()
  data class DelveDrillUsed(val flagged: Int) : StatusEvent()
}

object BoardPresetProvider {
  fun configFor(
    mode: GameMode,
    difficulty: Difficulty,
    custom: CustomBoardConfig = CustomBoardConfig(),
    wave: Int = 1,
  ): BoardConfig {
    if (mode == GameMode.ENDLESS) {
      val safeWave = wave.coerceAtLeast(1)
      val rows = (7 + (safeWave - 1) / 2).coerceAtMost(20)
      val cols = (7 + safeWave / 2).coerceAtMost(18)
      val density = (0.14f + (safeWave - 1) * 0.01f).coerceAtMost(0.22f)
      val total = rows * cols
      val mines = (total * density).toInt().coerceIn(6, (total - 9).coerceAtLeast(1))
      return BoardConfig(rows = rows, cols = cols, mines = mines, wave = safeWave)
    }

    if (difficulty == Difficulty.CUSTOM) {
      val s = custom.sanitized()
      return BoardConfig(rows = s.rows, cols = s.cols, mines = s.mines)
    }

    return when (mode) {
      GameMode.CLASSIC -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 10)
        Difficulty.MEDIUM -> BoardConfig(rows = 16, cols = 16, mines = 40)
        Difficulty.HARD -> BoardConfig(rows = 16, cols = 30, mines = 99)
        Difficulty.CUSTOM -> BoardConfig(rows = 12, cols = 12, mines = 24)
      }
      GameMode.NO_GUESS -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 10)
        Difficulty.MEDIUM -> BoardConfig(rows = 12, cols = 12, mines = 24)
        Difficulty.HARD -> BoardConfig(rows = 16, cols = 16, mines = 42)
        Difficulty.CUSTOM -> BoardConfig(rows = 12, cols = 12, mines = 24)
      }
      GameMode.TIMED -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 10, timeLimitSeconds = 75)
        Difficulty.MEDIUM -> BoardConfig(rows = 14, cols = 14, mines = 30, timeLimitSeconds = 180)
        Difficulty.HARD -> BoardConfig(rows = 16, cols = 20, mines = 58, timeLimitSeconds = 270)
        Difficulty.CUSTOM -> BoardConfig(rows = 12, cols = 12, mines = 24, timeLimitSeconds = 150)
      }
      GameMode.FOG -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 10)
        Difficulty.MEDIUM -> BoardConfig(rows = 14, cols = 14, mines = 28)
        Difficulty.HARD -> BoardConfig(rows = 16, cols = 16, mines = 40)
        Difficulty.CUSTOM -> BoardConfig(rows = 12, cols = 12, mines = 24)
      }
      GameMode.LIVES -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 12, maxLives = 3)
        Difficulty.MEDIUM -> BoardConfig(rows = 14, cols = 14, mines = 36, maxLives = 3)
        Difficulty.HARD -> BoardConfig(rows = 16, cols = 22, mines = 68, maxLives = 3)
        Difficulty.CUSTOM -> BoardConfig(rows = 12, cols = 12, mines = 24, maxLives = 3)
      }
      GameMode.BOT_DUEL -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 10, timeLimitSeconds = 90)
        Difficulty.MEDIUM -> BoardConfig(rows = 12, cols = 12, mines = 22, timeLimitSeconds = 120)
        Difficulty.HARD -> BoardConfig(rows = 14, cols = 14, mines = 34, timeLimitSeconds = 150)
        Difficulty.CUSTOM -> BoardConfig(rows = 12, cols = 12, mines = 22, timeLimitSeconds = 120)
      }
      GameMode.TERRITORY -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 14, cols = 14, mines = 24, timeLimitSeconds = 180)
        Difficulty.MEDIUM -> BoardConfig(rows = 16, cols = 16, mines = 36, timeLimitSeconds = 210)
        Difficulty.HARD -> BoardConfig(rows = 18, cols = 18, mines = 48, timeLimitSeconds = 240)
        Difficulty.CUSTOM -> BoardConfig(rows = 16, cols = 16, mines = 36, timeLimitSeconds = 210)
      }
      GameMode.HEX -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 12)
        Difficulty.MEDIUM -> BoardConfig(rows = 12, cols = 12, mines = 24)
        Difficulty.HARD -> BoardConfig(rows = 15, cols = 13, mines = 38)
        Difficulty.CUSTOM -> BoardConfig(rows = 10, cols = 10, mines = 18)
      }
      GameMode.MULTI_MINE -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 8, cols = 8, mines = 18)
        Difficulty.MEDIUM -> BoardConfig(rows = 10, cols = 10, mines = 34)
        Difficulty.HARD -> BoardConfig(rows = 12, cols = 12, mines = 54)
        Difficulty.CUSTOM -> BoardConfig(rows = 9, cols = 9, mines = 26)
      }
      GameMode.LIAR -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 10)
        Difficulty.MEDIUM -> BoardConfig(rows = 12, cols = 12, mines = 20)
        Difficulty.HARD -> BoardConfig(rows = 14, cols = 14, mines = 32)
        Difficulty.CUSTOM -> BoardConfig(rows = 10, cols = 10, mines = 14)
      }
      GameMode.KNIGHT -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 8, cols = 8, mines = 8)
        Difficulty.MEDIUM -> BoardConfig(rows = 10, cols = 10, mines = 14)
        Difficulty.HARD -> BoardConfig(rows = 12, cols = 12, mines = 22)
        Difficulty.CUSTOM -> BoardConfig(rows = 9, cols = 9, mines = 12)
      }
      GameMode.SEISMIC -> when (difficulty) {
        Difficulty.EASY -> BoardConfig(rows = 9, cols = 9, mines = 12, maxLives = 3)
        Difficulty.MEDIUM -> BoardConfig(rows = 12, cols = 12, mines = 24, maxLives = 3)
        Difficulty.HARD -> BoardConfig(rows = 14, cols = 14, mines = 38, maxLives = 3)
        Difficulty.CUSTOM -> BoardConfig(rows = 10, cols = 10, mines = 16, maxLives = 3)
      }
      GameMode.DELVE -> com.example.game.engine.DelveEngine.configForFloor(wave)
      GameMode.ENDLESS -> error("Handled above")
    }
  }
}
