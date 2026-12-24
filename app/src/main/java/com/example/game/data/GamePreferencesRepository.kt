package com.example.game.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.engine.BotDifficulty
import com.example.game.model.CustomBoardConfig
import com.example.game.model.Difficulty
import com.example.game.model.ExplosionFxLevel
import com.example.game.model.GameMode
import com.example.game.texture.BoardTextureId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gameDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "minesweeper_prefs"
)

data class AppSettings(
  val textureId: BoardTextureId = BoardTextureId.CLASSIC,
  val lastMode: GameMode = GameMode.CLASSIC,
  val lastDifficulty: Difficulty = Difficulty.EASY,
  val customConfig: CustomBoardConfig = CustomBoardConfig(),
  val questionMarkEnabled: Boolean = false,
  val hapticsEnabled: Boolean = true,
  val soundEnabled: Boolean = true,
  val chordEnabled: Boolean = true,
  val tapToFlag: Boolean = false,
  val holdDelayMs: Int = 300,
  val smartAutoFlag: Boolean = true,
  val languageCode: String = "vi",
  val explosionFxLevel: ExplosionFxLevel = ExplosionFxLevel.FULL,
  val screenShakeEnabled: Boolean = true,
  val duelBotDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
  val territoryBotCount: Int = 2,
  val autoCheckUpdates: Boolean = true,
)

data class ModeStats(
  val mode: GameMode,
  val difficulty: Difficulty,
  val played: Int = 0,
  val won: Int = 0,
  val bestSeconds: Int? = null,
) {
  val winRatePercent: Int get() = if (played > 0) (won * 100) / played else 0
}

data class PersistedData(
  val settings: AppSettings = AppSettings(),
  val stats: Map<String, ModeStats> = emptyMap(),
  val bestWave: Int = 0,
  val bestDuelScore: Int = 0,
  val territoryWins: Int = 0,
  val territoryBestDominance: Int = 0,
  val delveBestFloor: Int = 0,
)

class GamePreferencesRepository(private val context: Context) {

  private object Keys {
    val TEXTURE = stringPreferencesKey("texture_id")
    val LAST_MODE = stringPreferencesKey("last_mode")
    val LAST_DIFF = stringPreferencesKey("last_diff")
    val CUSTOM_ROWS = intPreferencesKey("custom_rows")
    val CUSTOM_COLS = intPreferencesKey("custom_cols")
    val CUSTOM_MINES = intPreferencesKey("custom_mines")
    val QUESTION_MARK = booleanPreferencesKey("question_mark")
    val HAPTICS = booleanPreferencesKey("haptics")
    val SOUND = booleanPreferencesKey("sound")
    val CHORD = booleanPreferencesKey("chord")
    val TAP_TO_FLAG = booleanPreferencesKey("tap_to_flag")
    val HOLD_DELAY_MS = intPreferencesKey("hold_delay_ms")
    val SMART_AUTO_FLAG = booleanPreferencesKey("smart_auto_flag")
    val LANGUAGE = stringPreferencesKey("language_code")
    val EXPLOSION_FX = stringPreferencesKey("explosion_fx_level")
    val SCREEN_SHAKE = booleanPreferencesKey("screen_shake")
    val DUEL_BOT_DIFF = stringPreferencesKey("duel_bot_difficulty")
    val TERRITORY_BOT_COUNT = intPreferencesKey("territory_bot_count")
    val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    val BEST_WAVE = intPreferencesKey("best_wave")
    val BEST_DUEL_SCORE = intPreferencesKey("best_duel_score")
    val TERRITORY_WINS = intPreferencesKey("territory_wins")
    val TERRITORY_BEST_DOM = intPreferencesKey("territory_best_dominance")
    val DELVE_BEST_FLOOR = intPreferencesKey("delve_best_floor")

    fun playedKey(statKey: String) = intPreferencesKey("stat_played_$statKey")
    fun wonKey(statKey: String) = intPreferencesKey("stat_won_$statKey")
    fun bestKey(statKey: String) = intPreferencesKey("stat_best_$statKey")
  }

  val dataFlow: Flow<PersistedData> = context.gameDataStore.data.map { prefs ->
    val settings = AppSettings(
      textureId = BoardTextureId.fromKey(prefs[Keys.TEXTURE]),
      lastMode = prefs[Keys.LAST_MODE]?.let { runCatching { GameMode.valueOf(it) }.getOrNull() }
        ?: GameMode.CLASSIC,
      lastDifficulty = prefs[Keys.LAST_DIFF]?.let { runCatching { Difficulty.valueOf(it) }.getOrNull() }
        ?: Difficulty.EASY,
      customConfig = CustomBoardConfig(
        rows = prefs[Keys.CUSTOM_ROWS] ?: 12,
        cols = prefs[Keys.CUSTOM_COLS] ?: 12,
        mines = prefs[Keys.CUSTOM_MINES] ?: 24,
      ).sanitized(),
      questionMarkEnabled = prefs[Keys.QUESTION_MARK] ?: false,
      hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
      soundEnabled = prefs[Keys.SOUND] ?: true,
      chordEnabled = prefs[Keys.CHORD] ?: true,
      tapToFlag = prefs[Keys.TAP_TO_FLAG] ?: false,
      holdDelayMs = (prefs[Keys.HOLD_DELAY_MS] ?: 300).let {
        if (it in ALLOWED_HOLD_DELAYS) it else 300
      },
      smartAutoFlag = prefs[Keys.SMART_AUTO_FLAG] ?: true,
      languageCode = prefs[Keys.LANGUAGE]?.takeIf { it == "vi" || it == "en" } ?: "vi",
      explosionFxLevel = ExplosionFxLevel.fromKey(prefs[Keys.EXPLOSION_FX]),
      screenShakeEnabled = prefs[Keys.SCREEN_SHAKE] ?: true,
      duelBotDifficulty = BotDifficulty.fromKey(prefs[Keys.DUEL_BOT_DIFF]),
      territoryBotCount = (prefs[Keys.TERRITORY_BOT_COUNT] ?: 2).coerceIn(1, 3),
      autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
    )

    val statsMap = LinkedHashMap<String, ModeStats>()
    for (mode in GameMode.entries) {
      if (mode == GameMode.ENDLESS || mode == GameMode.BOT_DUEL || mode == GameMode.TERRITORY || mode == GameMode.DELVE) continue
      for (diff in listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)) {
        val key = statKey(mode, diff)
        val played = prefs[Keys.playedKey(key)] ?: 0
        val won = prefs[Keys.wonKey(key)] ?: 0
        val best = prefs[Keys.bestKey(key)]
        if (played > 0 || won > 0 || best != null) {
          statsMap[key] = ModeStats(mode, diff, played, won, best)
        }
      }
    }

    PersistedData(
      settings = settings,
      stats = statsMap,
      bestWave = prefs[Keys.BEST_WAVE] ?: 0,
      bestDuelScore = prefs[Keys.BEST_DUEL_SCORE] ?: 0,
      territoryWins = prefs[Keys.TERRITORY_WINS] ?: 0,
      territoryBestDominance = prefs[Keys.TERRITORY_BEST_DOM] ?: 0,
      delveBestFloor = prefs[Keys.DELVE_BEST_FLOOR] ?: 0,
    )
  }

  suspend fun setTexture(textureId: BoardTextureId) {
    context.gameDataStore.edit { it[Keys.TEXTURE] = textureId.storageKey }
  }

  suspend fun setModeSelection(mode: GameMode, difficulty: Difficulty, custom: CustomBoardConfig) {
    val safeCustom = custom.sanitized()
    context.gameDataStore.edit {
      it[Keys.LAST_MODE] = mode.name
      it[Keys.LAST_DIFF] = difficulty.name
      it[Keys.CUSTOM_ROWS] = safeCustom.rows
      it[Keys.CUSTOM_COLS] = safeCustom.cols
      it[Keys.CUSTOM_MINES] = safeCustom.mines
    }
  }

  suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
    context.gameDataStore.edit { prefs ->
      val current = AppSettings(
        textureId = BoardTextureId.fromKey(prefs[Keys.TEXTURE]),
        questionMarkEnabled = prefs[Keys.QUESTION_MARK] ?: false,
        hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
        soundEnabled = prefs[Keys.SOUND] ?: true,
        chordEnabled = prefs[Keys.CHORD] ?: true,
        tapToFlag = prefs[Keys.TAP_TO_FLAG] ?: false,
        holdDelayMs = (prefs[Keys.HOLD_DELAY_MS] ?: 300).let {
          if (it in ALLOWED_HOLD_DELAYS) it else 300
        },
        smartAutoFlag = prefs[Keys.SMART_AUTO_FLAG] ?: true,
        languageCode = prefs[Keys.LANGUAGE]?.takeIf { it == "vi" || it == "en" } ?: "vi",
        explosionFxLevel = ExplosionFxLevel.fromKey(prefs[Keys.EXPLOSION_FX]),
        screenShakeEnabled = prefs[Keys.SCREEN_SHAKE] ?: true,
        duelBotDifficulty = BotDifficulty.fromKey(prefs[Keys.DUEL_BOT_DIFF]),
        territoryBotCount = (prefs[Keys.TERRITORY_BOT_COUNT] ?: 2).coerceIn(1, 3),
        autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
      )
      val next = transform(current)
      prefs[Keys.QUESTION_MARK] = next.questionMarkEnabled
      prefs[Keys.HAPTICS] = next.hapticsEnabled
      prefs[Keys.SOUND] = next.soundEnabled
      prefs[Keys.CHORD] = next.chordEnabled
      prefs[Keys.TAP_TO_FLAG] = next.tapToFlag
      prefs[Keys.HOLD_DELAY_MS] = next.holdDelayMs.let {
        if (it in ALLOWED_HOLD_DELAYS) it else 300
      }
      prefs[Keys.SMART_AUTO_FLAG] = next.smartAutoFlag
      prefs[Keys.LANGUAGE] = if (next.languageCode == "en") "en" else "vi"
      prefs[Keys.EXPLOSION_FX] = next.explosionFxLevel.storageKey
      prefs[Keys.SCREEN_SHAKE] = next.screenShakeEnabled
      prefs[Keys.DUEL_BOT_DIFF] = next.duelBotDifficulty.storageKey
      prefs[Keys.TERRITORY_BOT_COUNT] = next.territoryBotCount.coerceIn(1, 3)
      prefs[Keys.AUTO_CHECK_UPDATES] = next.autoCheckUpdates
    }
  }

  suspend fun recordMatchResult(
    mode: GameMode,
    difficulty: Difficulty,
    won: Boolean,
    elapsedSeconds: Int,
    waveReached: Int,
  ): Boolean {
    var isNewRecord = false
    context.gameDataStore.edit { prefs ->
      if (mode == GameMode.ENDLESS) {
        val currentBest = prefs[Keys.BEST_WAVE] ?: 0
        if (won && waveReached > currentBest) {
          prefs[Keys.BEST_WAVE] = waveReached
          isNewRecord = true
        }
        return@edit
      }
      if (difficulty == Difficulty.CUSTOM) return@edit
      val key = statKey(mode, difficulty)
      val pk = Keys.playedKey(key)
      val wk = Keys.wonKey(key)
      val bk = Keys.bestKey(key)
      prefs[pk] = (prefs[pk] ?: 0) + 1
      if (won) {
        prefs[wk] = (prefs[wk] ?: 0) + 1
        val prevBest = prefs[bk]
        if (prevBest == null || elapsedSeconds < prevBest) {
          prefs[bk] = elapsedSeconds
          isNewRecord = true
        }
      }
    }
    return isNewRecord
  }

  suspend fun recordDuelResult(score: Int): Boolean {
    var isNewRecord = false
    context.gameDataStore.edit { prefs ->
      val prev = prefs[Keys.BEST_DUEL_SCORE] ?: 0
      if (score > prev) {
        prefs[Keys.BEST_DUEL_SCORE] = score
        isNewRecord = true
      }
    }
    return isNewRecord
  }

  suspend fun recordTerritoryResult(won: Boolean, dominance: Int): Boolean {
    var isNewRecord = false
    context.gameDataStore.edit { prefs ->
      if (won) {
        prefs[Keys.TERRITORY_WINS] = (prefs[Keys.TERRITORY_WINS] ?: 0) + 1
      }
      val prev = prefs[Keys.TERRITORY_BEST_DOM] ?: 0
      if (dominance > prev) {
        prefs[Keys.TERRITORY_BEST_DOM] = dominance
        isNewRecord = true
      }
    }
    return isNewRecord
  }

  suspend fun recordDelveBestFloor(floor: Int): Boolean {
    var isNewRecord = false
    context.gameDataStore.edit { prefs ->
      val prev = prefs[Keys.DELVE_BEST_FLOOR] ?: 0
      if (floor > prev) {
        prefs[Keys.DELVE_BEST_FLOOR] = floor
        isNewRecord = true
      }
    }
    return isNewRecord
  }

  suspend fun clearAllStats() {
    context.gameDataStore.edit { prefs ->
      for (mode in GameMode.entries) {
        if (mode == GameMode.ENDLESS || mode == GameMode.BOT_DUEL || mode == GameMode.TERRITORY || mode == GameMode.DELVE) continue
        for (diff in listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)) {
          val key = statKey(mode, diff)
          prefs.remove(Keys.playedKey(key))
          prefs.remove(Keys.wonKey(key))
          prefs.remove(Keys.bestKey(key))
        }
      }
      prefs.remove(Keys.BEST_WAVE)
      prefs.remove(Keys.BEST_DUEL_SCORE)
      prefs.remove(Keys.TERRITORY_WINS)
      prefs.remove(Keys.TERRITORY_BEST_DOM)
      prefs.remove(Keys.DELVE_BEST_FLOOR)
    }
  }

  companion object {
    val ALLOWED_HOLD_DELAYS = listOf(220, 300, 420)
    fun statKey(mode: GameMode, difficulty: Difficulty): String = "${mode.name}_${difficulty.name}"
  }
}
