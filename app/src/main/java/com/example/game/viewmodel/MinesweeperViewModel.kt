package com.example.game.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.game.data.AppSettings
import com.example.game.data.AppUpdateChecker
import com.example.game.data.AppUpdateInfo
import com.example.game.data.GamePreferencesRepository
import com.example.game.data.ModeStats
import com.example.game.data.SoundFeedback
import com.example.game.data.UpdateCheckResult
import com.example.game.engine.BotAction
import com.example.game.engine.BotAi
import com.example.game.engine.BotDifficulty
import com.example.game.engine.DelveEngine
import com.example.game.engine.GridTopology
import com.example.game.engine.Hex6Topology
import com.example.game.engine.Knight8Topology
import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.MinesweeperSolver
import com.example.game.engine.SeismicEngine
import com.example.game.engine.Square8Topology
import com.example.game.engine.TerritoryBotAction
import com.example.game.engine.TerritoryEngine
import com.example.game.model.BoardPresetProvider
import com.example.game.model.BotDuelState
import com.example.game.model.BuildingType
import com.example.game.model.CellMark
import com.example.game.model.CollapseNotice
import com.example.game.model.CustomBoardConfig
import com.example.game.model.DelveState
import com.example.game.model.DelveUpgrade
import com.example.game.model.Difficulty
import com.example.game.model.DuelScoring
import com.example.game.model.DuelSideStatus
import com.example.game.model.ExplosionFxLevel
import com.example.game.model.FactionIds
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameState
import com.example.game.model.HintKind
import com.example.game.model.SeismicState
import com.example.game.model.StatusEvent
import com.example.game.model.TerritoryState
import com.example.game.model.ToolMode
import com.example.game.texture.BoardTextureId
import com.example.game.ui.ExplosionBurst
import com.example.game.ui.ExplosionEvent
import com.example.game.ui.ExplosionKind
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ActiveDialog {
  NONE,
  MODES,
  TEXTURES,
  STATS,
  SETTINGS,
  CONFIRM_RESTART,
  CONFIRM_RESET_STATS,
  RESULT_SUMMARY,
  DELVE_SHOP,
  UPDATE_AVAILABLE,
  TERRITORY_GUIDE,
}

sealed class UpdateNotice {
  data object None : UpdateNotice()
  data object Checking : UpdateNotice()
  data class UpToDate(val version: String) : UpdateNotice()
  data object Failed : UpdateNotice()
}

enum class HapticPulse {
  TAP,
  FLAG,
  WARNING,
  BOOM,
  WIN,
}

data class GameUiState(
  val game: GameState = GameState(),
  val settings: AppSettings = AppSettings(),
  val toolMode: ToolMode = ToolMode.REVEAL,
  val stats: Map<String, ModeStats> = emptyMap(),
  val bestWave: Int = 0,
  val bestDuelScore: Int = 0,
  val territoryWins: Int = 0,
  val territoryBestDominance: Int = 0,
  val delveBestFloor: Int = 0,
  val duelState: BotDuelState? = null,
  val territoryState: TerritoryState? = null,
  val seismicState: SeismicState? = null,
  val delveState: DelveState? = null,
  val availableUpdate: AppUpdateInfo? = null,
  val updateNotice: UpdateNotice = UpdateNotice.None,
  val activeDialog: ActiveDialog = ActiveDialog.NONE,
  val hapticEventId: Long = 0L,
  val lastHapticPulse: HapticPulse = HapticPulse.TAP,
  val isTimerPaused: Boolean = false,
  val toastEventId: Long = 0L,
  val explosionEvent: ExplosionEvent? = null,
)

class MinesweeperViewModel(application: Application) : AndroidViewModel(application) {
  private val repo = GamePreferencesRepository(application.applicationContext)
  private val sound = SoundFeedback()

  private val _uiState = MutableStateFlow(GameUiState())
  val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

  private var timerJob: Job? = null
  private var duelJob: Job? = null
  private var territoryJob: Job? = null
  private var boardGenJob: Job? = null
  private var initializedFromDisk = false
  private var explosionSeq = 0L
  private var collapseSeq = 0L
  private var playerLastOpenMs = 0L
  private var botLastOpenMs = 0L
  private var botNextMoveMs = 0L
  private var duelClockMs = 0L
  private var duelBotRng: Random = Random.Default
  private var territoryClockMs = 0L
  private var territoryRng: Random = Random.Default
  private val territoryBotNextMoveMs = LongArray(4)
  private val territoryBotKnownMinesById = Array(4) { HashSet<Int>() }

  init {
    viewModelScope.launch {
      val initial = repo.dataFlow.first()
      if (!initializedFromDisk) {
        initializedFromDisk = true
        val startMode = initial.settings.lastMode
        val startDiff = initial.settings.lastDifficulty
        val startCustom = initial.settings.customConfig
        val startBotDiff = initial.settings.duelBotDifficulty
        val startBotCount = initial.settings.territoryBotCount

        var initGame = freshGameState(startMode, startDiff, startCustom, wave = 1)
        var initTerritory: TerritoryState? = null
        if (startMode == GameMode.TERRITORY) {
          val seed = System.nanoTime()
          val (tCells, tState) = TerritoryEngine.createInitialMatch(initGame.config, startBotCount, startBotDiff, seed)
          initGame = initGame.copy(
            cells = tCells,
            phase = GamePhase.PLAYING,
            firstClickDone = true,
            safeRevealedCount = tCells.count { it.isRevealed && !it.isMine },
          )
          initTerritory = tState
          resetTerritoryTimers(tState)
        }

        _uiState.update { state ->
          state.copy(
            settings = initial.settings,
            stats = initial.stats,
            bestWave = initial.bestWave,
            bestDuelScore = initial.bestDuelScore,
            territoryWins = initial.territoryWins,
            territoryBestDominance = initial.territoryBestDominance,
            delveBestFloor = initial.delveBestFloor,
            game = initGame,
            duelState = freshDuelStateIfNeeded(startMode, startDiff, startCustom, startBotDiff),
            territoryState = initTerritory,
            seismicState = if (startMode == GameMode.SEISMIC) SeismicState() else null,
            delveState = if (startMode == GameMode.DELVE) DelveState() else null,
          )
        }
        if (startMode == GameMode.TERRITORY) {
          startTimerIfNeeded()
          startTerritoryLoop()
        }
        if (initial.settings.autoCheckUpdates) {
          checkForUpdates(manual = false)
        }
      }
      repo.dataFlow.collect { persisted ->
        _uiState.update { state ->
          state.copy(
            settings = persisted.settings,
            stats = persisted.stats,
            bestWave = persisted.bestWave,
            bestDuelScore = persisted.bestDuelScore,
            territoryWins = persisted.territoryWins,
            territoryBestDominance = persisted.territoryBestDominance,
            delveBestFloor = persisted.delveBestFloor,
          )
        }
      }
    }
  }

  private fun freshGameState(
    mode: GameMode,
    difficulty: Difficulty,
    custom: CustomBoardConfig,
    wave: Int,
  ): GameState {
    val config = BoardPresetProvider.configFor(mode, difficulty, custom, wave)
    return GameState(
      mode = mode,
      difficulty = difficulty,
      config = config,
      cells = MinesweeperEngine.createEmptyBoard(config),
      phase = GamePhase.READY,
      elapsedSeconds = 0,
      remainingSeconds = config.timeLimitSeconds ?: 0,
      livesRemaining = config.maxLives,
      noGuessVerified = false,
      hint = null,
      firstClickDone = false,
      safeRevealedCount = 0,
      flaggedCount = 0,
      defusedCount = 0,
      lastRevealedIndex = -1,
      isNewRecord = false,
      lastToastEvent = null,
    )
  }

  private fun freshDuelStateIfNeeded(
    mode: GameMode,
    difficulty: Difficulty,
    custom: CustomBoardConfig,
    botDifficulty: BotDifficulty,
  ): BotDuelState? {
    if (mode != GameMode.BOT_DUEL) return null
    val config = BoardPresetProvider.configFor(mode, difficulty, custom, 1)
    return BotDuelState(
      botDifficulty = botDifficulty,
      botCells = MinesweeperEngine.createEmptyBoard(config),
    )
  }

  fun openDialog(dialog: ActiveDialog) {
    _uiState.update { it.copy(activeDialog = dialog) }
  }

  fun dismissDialog() {
    _uiState.update { it.copy(activeDialog = ActiveDialog.NONE) }
  }

  fun setToolMode(tool: ToolMode) {
    _uiState.update { it.copy(toolMode = tool) }
  }

  fun toggleToolMode() {
    _uiState.update {
      it.copy(toolMode = if (it.toolMode == ToolMode.REVEAL) ToolMode.FLAG else ToolMode.REVEAL)
    }
  }

  fun selectTexture(textureId: BoardTextureId) {
    _uiState.update { it.copy(settings = it.settings.copy(textureId = textureId)) }
    viewModelScope.launch { repo.setTexture(textureId) }
  }

  fun toggleQuestionMark() {
    viewModelScope.launch { repo.updateSettings { it.copy(questionMarkEnabled = !it.questionMarkEnabled) } }
  }

  fun toggleHaptics() {
    viewModelScope.launch { repo.updateSettings { it.copy(hapticsEnabled = !it.hapticsEnabled) } }
  }

  fun toggleSound() {
    viewModelScope.launch { repo.updateSettings { it.copy(soundEnabled = !it.soundEnabled) } }
  }

  fun toggleChord() {
    viewModelScope.launch { repo.updateSettings { it.copy(chordEnabled = !it.chordEnabled) } }
  }

  fun toggleSmartAutoFlag() {
    viewModelScope.launch { repo.updateSettings { it.copy(smartAutoFlag = !it.smartAutoFlag) } }
  }

  fun toggleGestureScheme() {
    _uiState.update { state ->
      val nextTapToFlag = !state.settings.tapToFlag
      state.copy(
        settings = state.settings.copy(tapToFlag = nextTapToFlag),
        toolMode = if (nextTapToFlag) ToolMode.FLAG else ToolMode.REVEAL,
      )
    }
    viewModelScope.launch { repo.updateSettings { it.copy(tapToFlag = !it.tapToFlag) } }
  }

  fun setHoldDelayMs(delayMs: Int) {
    val safe = if (delayMs in GamePreferencesRepository.ALLOWED_HOLD_DELAYS) delayMs else 300
    _uiState.update { it.copy(settings = it.settings.copy(holdDelayMs = safe)) }
    viewModelScope.launch { repo.updateSettings { it.copy(holdDelayMs = safe) } }
  }

  fun setLanguage(languageCode: String) {
    viewModelScope.launch { repo.updateSettings { it.copy(languageCode = languageCode) } }
  }

  fun setExplosionFxLevel(level: ExplosionFxLevel) {
    _uiState.update { state ->
      state.copy(
        settings = state.settings.copy(explosionFxLevel = level),
        explosionEvent = if (level == ExplosionFxLevel.OFF) null else state.explosionEvent,
      )
    }
    viewModelScope.launch { repo.updateSettings { it.copy(explosionFxLevel = level) } }
  }

  fun toggleScreenShake() {
    _uiState.update { state ->
      state.copy(settings = state.settings.copy(screenShakeEnabled = !state.settings.screenShakeEnabled))
    }
    viewModelScope.launch { repo.updateSettings { it.copy(screenShakeEnabled = !it.screenShakeEnabled) } }
  }

  fun setDuelBotDifficulty(difficulty: BotDifficulty) {
    _uiState.update { state ->
      state.copy(settings = state.settings.copy(duelBotDifficulty = difficulty))
    }
    viewModelScope.launch { repo.updateSettings { it.copy(duelBotDifficulty = difficulty) } }
  }

  fun selectTerritoryBuilding(type: BuildingType) {
    _uiState.update { state ->
      val t = state.territoryState ?: return@update state
      val nextType = if (t.selectedBuilding == type) BuildingType.NONE else type
      state.copy(territoryState = t.copy(selectedBuilding = nextType))
    }
  }

  fun toggleAutoCheckUpdates() {
    _uiState.update { state ->
      state.copy(settings = state.settings.copy(autoCheckUpdates = !state.settings.autoCheckUpdates))
    }
    viewModelScope.launch { repo.updateSettings { it.copy(autoCheckUpdates = !it.autoCheckUpdates) } }
  }

  fun checkForUpdates(manual: Boolean) {
    if (manual) {
      _uiState.update { it.copy(updateNotice = UpdateNotice.Checking) }
    }
    viewModelScope.launch {
      when (val result = AppUpdateChecker.checkLatest(BuildConfig.VERSION_NAME)) {
        is UpdateCheckResult.UpdateAvailable -> {
          _uiState.update { state ->
            state.copy(
              availableUpdate = result.info,
              updateNotice = UpdateNotice.None,
              activeDialog = if (manual || state.activeDialog == ActiveDialog.NONE) {
                ActiveDialog.UPDATE_AVAILABLE
              } else state.activeDialog,
            )
          }
        }
        is UpdateCheckResult.UpToDate -> {
          if (manual) {
            _uiState.update { it.copy(updateNotice = UpdateNotice.UpToDate(result.currentVersion)) }
          }
        }
        UpdateCheckResult.Failed -> {
          if (manual) {
            _uiState.update { it.copy(updateNotice = UpdateNotice.Failed) }
          }
        }
      }
    }
  }

  private fun buildMineExplosionEvent(
    config: com.example.game.model.BoardConfig,
    cells: List<com.example.game.model.Cell>,
    primaryIndex: Int,
    kind: ExplosionKind,
    includeChain: Boolean,
    shakeStrength: Float,
  ): ExplosionEvent {
    val bursts = ArrayList<ExplosionBurst>()
    if (primaryIndex in cells.indices) {
      bursts.add(
        ExplosionBurst(
          row = config.rowOf(primaryIndex),
          col = config.colOf(primaryIndex),
          kind = kind,
          delayMs = 0L,
          intensity = 1.15f,
        ),
      )
    }
    if (includeChain) {
      val secondary = ArrayList<Int>()
      for (i in cells.indices) {
        if (i != primaryIndex && cells[i].isMine && cells[i].isRevealed && !cells[i].isDefused) {
          secondary.add(i)
        }
      }
      val capped = secondary.take(10)
      capped.forEachIndexed { idx, cellIdx ->
        bursts.add(
          ExplosionBurst(
            row = config.rowOf(cellIdx),
            col = config.colOf(cellIdx),
            kind = ExplosionKind.CHAIN,
            delayMs = 70L + idx * 55L,
            intensity = 0.85f,
          ),
        )
      }
    }
    return ExplosionEvent(id = ++explosionSeq, bursts = bursts, shakeStrength = shakeStrength)
  }

  fun requestRestart(requireConfirmIfActive: Boolean) {
    val g = _uiState.value.game
    if (requireConfirmIfActive && g.phase == GamePhase.PLAYING && g.safeRevealedCount > 0) {
      openDialog(ActiveDialog.CONFIRM_RESTART)
    } else {
      startNewGame(
        mode = g.mode,
        difficulty = g.difficulty,
        custom = _uiState.value.settings.customConfig,
        wave = 1,
      )
    }
  }

  fun confirmRestart() {
    val state = _uiState.value
    startNewGame(
      mode = state.game.mode,
      difficulty = state.game.difficulty,
      custom = state.settings.customConfig,
      wave = 1,
    )
  }

  fun startNextWave() {
    val state = _uiState.value
    startNewGame(
      mode = GameMode.ENDLESS,
      difficulty = state.game.difficulty,
      custom = state.settings.customConfig,
      wave = state.game.config.wave + 1,
    )
  }

  fun startNewGame(
    mode: GameMode,
    difficulty: Difficulty,
    custom: CustomBoardConfig = _uiState.value.settings.customConfig,
    wave: Int = 1,
    botDifficulty: BotDifficulty = _uiState.value.settings.duelBotDifficulty,
    territoryBotCount: Int = _uiState.value.settings.territoryBotCount,
    preserveDelveState: DelveState? = null,
  ) {
    timerJob?.cancel()
    duelJob?.cancel()
    territoryJob?.cancel()
    boardGenJob?.cancel()
    val safeCustom = custom.sanitized()
    val safeBots = territoryBotCount.coerceIn(1, 3)

    val nextDelve = if (mode == GameMode.DELVE) preserveDelveState ?: DelveState() else null
    val effectiveWave = if (mode == GameMode.DELVE && nextDelve != null) nextDelve.floor else wave
    var nextGame = freshGameState(mode, difficulty, safeCustom, effectiveWave)
    if (mode == GameMode.DELVE && nextDelve != null) {
      nextGame = nextGame.copy(
        config = nextGame.config.copy(maxLives = nextDelve.maxHp),
        livesRemaining = nextDelve.hp,
      )
    }
    var nextTerritory: TerritoryState? = null
    if (mode == GameMode.TERRITORY) {
      val seed = System.nanoTime()
      val (tCells, tState) = TerritoryEngine.createInitialMatch(nextGame.config, safeBots, botDifficulty, seed)
      nextGame = nextGame.copy(
        cells = tCells,
        phase = GamePhase.PLAYING,
        firstClickDone = true,
        safeRevealedCount = tCells.count { it.isRevealed && !it.isMine },
      )
      nextTerritory = tState
      resetTerritoryTimers(tState)
    }

    _uiState.update { state ->
      state.copy(
        game = nextGame,
        duelState = freshDuelStateIfNeeded(mode, difficulty, safeCustom, botDifficulty),
        territoryState = nextTerritory,
        seismicState = if (mode == GameMode.SEISMIC) SeismicState() else null,
        delveState = nextDelve,
        settings = state.settings.copy(
          lastMode = mode,
          lastDifficulty = difficulty,
          customConfig = safeCustom,
          duelBotDifficulty = botDifficulty,
          territoryBotCount = safeBots,
        ),
        toolMode = if (state.settings.tapToFlag) ToolMode.FLAG else ToolMode.REVEAL,
        activeDialog = ActiveDialog.NONE,
        explosionEvent = null,
      )
    }
    if (mode == GameMode.TERRITORY) {
      startTimerIfNeeded()
      startTerritoryLoop()
    }
    viewModelScope.launch {
      repo.setModeSelection(mode, difficulty, safeCustom)
      repo.updateSettings { it.copy(duelBotDifficulty = botDifficulty, territoryBotCount = safeBots) }
    }
  }

  fun requestClearStats() {
    openDialog(ActiveDialog.CONFIRM_RESET_STATS)
  }

  fun confirmClearStats() {
    viewModelScope.launch {
      repo.clearAllStats()
      dismissDialog()
    }
  }

  fun setAppPaused(paused: Boolean) {
    _uiState.update { it.copy(isTimerPaused = paused) }
  }

  fun onTapCell(index: Int) {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (g.isGameOver || g.phase == GamePhase.GENERATING) return
    val duel = snapshot.duelState
    if (g.mode == GameMode.BOT_DUEL && duel != null && duel.playerStatus != DuelSideStatus.ALIVE) return
    val cell = g.cells.getOrNull(index) ?: return

    if (g.mode == GameMode.TERRITORY) {
      val t = snapshot.territoryState
      if (t != null && t.selectedBuilding != BuildingType.NONE && cell.isRevealed &&
        t.owners.getOrNull(index) == FactionIds.PLAYER
      ) {
        performTerritoryBuild(index, t.selectedBuilding)
        return
      }
      if (cell.isRevealed) {
        if (cell.adjacentMines > 0) {
          if (snapshot.settings.chordEnabled && performTerritoryChord(index)) return
          if (snapshot.settings.smartAutoFlag) performSmartAutoFlag(index)
        } else if (cell.adjacentMines == 0) {
          // If a previous 0-wave stopped at the BFS cap, tapping the 0 tile expands the next safe wave
          val nextHidden = MinesweeperEngine.neighborIndices(g.config, index).firstOrNull { n ->
            val nc = g.cells[n]
            !nc.isRevealed && !nc.isDefused && nc.mark != CellMark.FLAG
          }
          if (nextHidden != null) {
            performTerritoryReveal(nextHidden, FactionIds.PLAYER)
          }
        }
        return
      }
      if (snapshot.settings.tapToFlag) {
        performToggleMark(index)
      } else if (t != null && index in t.radarMarks && cell.mark != CellMark.FLAG) {
        // Safely flag a radar-confirmed mine instead of letting a mis-tap collapse the cluster
        performToggleMark(index)
        _uiState.update { st ->
          st.copy(
            game = st.game.copy(lastToastEvent = StatusEvent.TerritoryRadarFound),
            toastEventId = st.toastEventId + 1,
            hapticEventId = st.hapticEventId + 1,
            lastHapticPulse = HapticPulse.WARNING,
          )
        }
      } else {
        performTerritoryReveal(index, FactionIds.PLAYER)
      }
      return
    }

    if (g.mode == GameMode.DELVE) {
      val delve = snapshot.delveState
      if (delve != null && delve.drillArmed && g.firstClickDone) {
        performDelveDrill(index)
        return
      }
    }

    if (g.mode == GameMode.DELVE) {
      val delve = snapshot.delveState
      if (delve != null && delve.drillArmed && g.firstClickDone) {
        performDelveDrill(index)
        return
      }
    }

    // Tapping a revealed number attempts chord first, then smart auto-flag if enabled
    if (cell.isRevealed) {
      if (cell.adjacentMines > 0) {
        if (snapshot.settings.chordEnabled) {
          val chorded = performChord(index)
          if (chorded) return
        }
        if (snapshot.settings.smartAutoFlag) {
          performSmartAutoFlag(index)
        }
      }
      return
    }

    if (snapshot.settings.tapToFlag) {
      performToggleMark(index)
    } else {
      performReveal(index)
    }
  }

  fun onLongPressCell(index: Int) {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (g.isGameOver || g.phase == GamePhase.GENERATING) return
    val duel = snapshot.duelState
    if (g.mode == GameMode.BOT_DUEL && duel != null && duel.playerStatus != DuelSideStatus.ALIVE) return
    val cell = g.cells.getOrNull(index) ?: return
    if (cell.isRevealed) {
      if (cell.adjacentMines > 0 && snapshot.settings.chordEnabled) {
        if (g.mode == GameMode.TERRITORY) performTerritoryChord(index)
        else performChord(index)
      }
      return
    }
    // Long press always executes the opposite action of tap
    if (snapshot.settings.tapToFlag) {
      if (g.mode == GameMode.TERRITORY) performTerritoryReveal(index, FactionIds.PLAYER)
      else performReveal(index)
    } else {
      performToggleMark(index)
    }
  }

  private fun topologyForMode(mode: GameMode): GridTopology = when (mode) {
    GameMode.HEX -> Hex6Topology
    GameMode.KNIGHT -> Knight8Topology
    else -> Square8Topology
  }

  private fun maxMinesPerCellForMode(mode: GameMode): Int =
    if (mode == GameMode.MULTI_MINE) 3 else 1

  private fun liarRateForMode(mode: GameMode, difficulty: Difficulty): Float =
    if (mode == GameMode.LIAR) {
      when (difficulty) {
        Difficulty.EASY -> 0.22f
        Difficulty.MEDIUM -> 0.28f
        Difficulty.HARD -> 0.32f
        Difficulty.CUSTOM -> 0.25f
      }
    } else 0f

  private fun performSmartAutoFlag(index: Int): Boolean {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (!g.firstClickDone || g.mode == GameMode.LIAR) return false
    val res = MinesweeperEngine.autoFlagObviousNeighbors(
      cells = g.cells,
      config = g.config,
      centerIndex = index,
      topology = topologyForMode(g.mode),
      maxMinesPerCell = maxMinesPerCellForMode(g.mode),
    ) ?: return false
    val (newCells, totalFlags, newlyFlagged) = res
    _uiState.update { state ->
      state.copy(
        game = state.game.copy(
          cells = newCells,
          flaggedCount = totalFlags,
          hint = null,
          lastToastEvent = StatusEvent.AutoFlagged(newlyFlagged),
        ),
        toastEventId = state.toastEventId + 1,
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = HapticPulse.FLAG,
      )
    }
    if (snapshot.settings.soundEnabled) sound.playFlag(true)
    return true
  }

  private fun performToggleMark(index: Int) {
    val snapshot = _uiState.value
    val res = MinesweeperEngine.toggleMark(
      cells = snapshot.game.cells,
      index = index,
      questionMarkEnabled = snapshot.settings.questionMarkEnabled,
      maxFlagsPerCell = maxMinesPerCellForMode(snapshot.game.mode),
    ) ?: return
    val (newCells, flaggedCount) = res
    val addedFlag = newCells[index].mark == com.example.game.model.CellMark.FLAG
    _uiState.update { state ->
      state.copy(
        game = state.game.copy(
          cells = newCells,
          flaggedCount = flaggedCount,
          hint = if (state.game.hint?.index == index) null else state.game.hint,
        ),
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = HapticPulse.FLAG,
      )
    }
    if (snapshot.settings.soundEnabled) sound.playFlag(addedFlag)
  }

  private fun performReveal(index: Int) {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (!g.firstClickDone) {
      generateAndOpenFirstCell(index)
      return
    }
    val cell = g.cells.getOrNull(index) ?: return
    if (g.mode == GameMode.SEISMIC && cell.isMine && !cell.isRevealed && !cell.isDefused &&
      cell.mark != CellMark.FLAG && g.livesRemaining > 1
    ) {
      performSeismicQuake(index)
      return
    }
    val effectiveMode = if (g.mode == GameMode.DELVE) GameMode.LIVES else g.mode
    val effectiveLives = if (g.mode == GameMode.DELVE) (snapshot.delveState?.hp ?: g.livesRemaining) else g.livesRemaining
    val outcome = MinesweeperEngine.reveal(
      cells = g.cells,
      config = g.config,
      startIndex = index,
      mode = effectiveMode,
      livesRemaining = effectiveLives,
      topology = topologyForMode(g.mode),
    )
    if (!outcome.revealedAny) return
    applyMoveOutcome(outcome)
  }

  private fun performChord(index: Int): Boolean {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (!g.firstClickDone) return false
    val topology = topologyForMode(g.mode)
    if (g.mode == GameMode.SEISMIC && g.livesRemaining > 1) {
      val center = g.cells.getOrNull(index) ?: return false
      if (center.isRevealed && center.displayClue > 0) {
        val neighbors = MinesweeperEngine.neighborIndices(g.config, index, topology)
        val flags = neighbors.count { g.cells[it].isDefused || g.cells[it].mark == CellMark.FLAG }
        if (flags == center.displayClue) {
          val hitMineIdx = neighbors.firstOrNull {
            val nc = g.cells[it]
            nc.isMine && !nc.isRevealed && !nc.isDefused && nc.mark != CellMark.FLAG
          }
          if (hitMineIdx != null) {
            performSeismicQuake(hitMineIdx)
            return true
          }
        }
      }
    }
    val effectiveMode = if (g.mode == GameMode.DELVE) GameMode.LIVES else g.mode
    val effectiveLives = if (g.mode == GameMode.DELVE) (snapshot.delveState?.hp ?: g.livesRemaining) else g.livesRemaining
    val outcome = MinesweeperEngine.chord(
      cells = g.cells,
      config = g.config,
      centerIndex = index,
      mode = effectiveMode,
      livesRemaining = effectiveLives,
      topology = topology,
    ) ?: return false
    if (!outcome.revealedAny) return false
    applyMoveOutcome(outcome)
    return true
  }

  private fun performSeismicQuake(hitIndex: Int) {
    val snapshot = _uiState.value
    val g = snapshot.game
    val quake = SeismicEngine.triggerQuake(
      cells = g.cells,
      config = g.config,
      hitIndex = hitIndex,
      livesRemaining = g.livesRemaining,
    )
    if (snapshot.settings.soundEnabled) {
      if (quake.won) sound.playWin()
      else if (quake.hitFatal) sound.playBoom()
      else sound.playShield()
    }
    val nextPhase = when {
      quake.won -> GamePhase.WON
      quake.hitFatal -> GamePhase.LOST_MINE
      else -> GamePhase.PLAYING
    }
    _uiState.update { state ->
      val fxEnabled = state.settings.explosionFxLevel != ExplosionFxLevel.OFF
      val bursts = if (!fxEnabled) emptyList() else quake.craterIndices.mapIndexed { i, idx ->
        ExplosionBurst(
          row = g.config.rowOf(idx),
          col = g.config.colOf(idx),
          kind = if (i == 0) ExplosionKind.STANDARD else ExplosionKind.CHAIN,
          delayMs = i * 90L,
          intensity = if (i == 0) 1.15f else 0.9f,
        )
      }
      val nextFx = if (bursts.isEmpty()) state.explosionEvent else ExplosionEvent(
        id = ++explosionSeq,
        bursts = bursts,
        shakeStrength = 1.35f,
      )
      val curSeismic = state.seismicState ?: SeismicState()
      state.copy(
        game = state.game.copy(
          cells = quake.cells,
          safeRevealedCount = quake.safeRevealedCount,
          flaggedCount = quake.flaggedCount,
          livesRemaining = quake.livesRemaining,
          phase = nextPhase,
          lastRevealedIndex = hitIndex,
          hint = null,
          lastToastEvent = StatusEvent.SeismicQuake(quake.changedClueIndices.size, quake.relocatedCount),
        ),
        seismicState = curSeismic.copy(
          changedIndices = quake.changedClueIndices,
          quakeCount = curSeismic.quakeCount + 1,
          relocatedCount = curSeismic.relocatedCount + quake.relocatedCount,
        ),
        toastEventId = state.toastEventId + 1,
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = if (quake.hitFatal) HapticPulse.BOOM else HapticPulse.WARNING,
        explosionEvent = nextFx,
      )
    }
    if (nextPhase == GamePhase.WON || nextPhase == GamePhase.LOST_MINE) {
      timerJob?.cancel()
      onGameEnded(won = nextPhase == GamePhase.WON)
    }
  }

  private fun generateAndOpenFirstCell(startIndex: Int) {
    val snapshot = _uiState.value
    val g = snapshot.game
    val topology = topologyForMode(g.mode)
    val maxPerCell = maxMinesPerCellForMode(g.mode)
    val maxAttempts = if (g.config.totalCells <= 256) 260 else 140
    val needsLogic = g.mode != GameMode.TERRITORY
    if (needsLogic) {
      _uiState.update { it.copy(game = it.game.copy(phase = GamePhase.GENERATING)) }
    }

    boardGenJob?.cancel()
    boardGenJob = viewModelScope.launch {
      val duelSeed = System.nanoTime()
      val generated = withContext(Dispatchers.Default) {
        MinesweeperEngine.generateBoard(
          config = g.config,
          safeIndex = startIndex,
          requireNoGuess = needsLogic,
          random = if (g.mode == GameMode.BOT_DUEL) Random(duelSeed) else Random.Default,
          maxAttempts = maxAttempts,
          topology = topology,
          maxMinesPerCell = maxPerCell,
          liarRate = liarRateForMode(g.mode, g.difficulty),
        )
      }

      // Apply first reveal preserving any flags player placed before first reveal
      val merged = generated.cells.mapIndexed { idx, cell ->
        val existing = _uiState.value.game.cells.getOrNull(idx)
        val existingMark = existing?.mark ?: CellMark.NONE
        val existingFlagCount = existing?.flagCount ?: 0
        if (idx == startIndex) cell else cell.copy(mark = existingMark, flagCount = existingFlagCount)
      }

      val outcome = MinesweeperEngine.reveal(
        cells = merged,
        config = g.config,
        startIndex = startIndex,
        mode = g.mode,
        livesRemaining = g.livesRemaining,
        topology = topology,
      )
      if (g.mode == GameMode.BOT_DUEL) {
        val botOutcome = MinesweeperEngine.reveal(
          cells = generated.cells,
          config = g.config,
          startIndex = startIndex,
          mode = GameMode.CLASSIC,
          livesRemaining = 1,
        )
        val botInitStatus = if (botOutcome.won) DuelSideStatus.CLEARED else DuelSideStatus.ALIVE
        val playerInitStatus = if (outcome.won) DuelSideStatus.CLEARED else DuelSideStatus.ALIVE
        duelClockMs = 0L
        playerLastOpenMs = 0L
        botLastOpenMs = 0L
        duelBotRng = Random(duelSeed xor 0x5A5A5A5AL)
        val botDiff = _uiState.value.duelState?.botDifficulty ?: _uiState.value.settings.duelBotDifficulty
        botNextMoveMs = BotAi.moveIntervalMs(botDiff, duelBotRng)

        _uiState.update { state ->
          state.copy(
            game = state.game.copy(
              firstClickDone = true,
              noGuessVerified = false,
              phase = GamePhase.PLAYING,
            ),
            duelState = BotDuelState(
              seed = duelSeed,
              botDifficulty = botDiff,
              playerCombo = 1,
              botCombo = 1,
              playerStatus = playerInitStatus,
              botStatus = botInitStatus,
              botCells = botOutcome.cells,
              botSafeRevealedCount = botOutcome.safeRevealedCount,
              botFlaggedCount = botOutcome.flaggedCount,
              playerRatePerSec = DuelScoring.computeRatePerSec(
                safeRevealed = outcome.safeRevealedCount,
                totalSafe = g.config.totalSafeCells,
                combo = 1,
                status = playerInitStatus,
                matchStarted = true,
              ),
              botRatePerSec = DuelScoring.computeRatePerSec(
                safeRevealed = botOutcome.safeRevealedCount,
                totalSafe = g.config.totalSafeCells,
                combo = 1,
                status = botInitStatus,
                matchStarted = true,
              ),
              matchStarted = true,
            ),
          )
        }
        startTimerIfNeeded()
        applyMoveOutcome(outcome)
        startDuelLoop()
      } else {
        _uiState.update { state ->
          state.copy(
            game = state.game.copy(
              firstClickDone = true,
              noGuessVerified = generated.verifiedNoGuess,
              phase = GamePhase.PLAYING,
            ),
          )
        }
        startTimerIfNeeded()
        applyMoveOutcome(outcome)
      }
    }
  }

  private fun applyMoveOutcome(outcome: com.example.game.engine.MoveOutcome) {
    val curMode = _uiState.value.game.mode
    if (curMode == GameMode.BOT_DUEL) {
      applyDuelPlayerOutcome(outcome)
      return
    }
    val soundOn = _uiState.value.settings.soundEnabled
    val nextPhase = when {
      outcome.won -> GamePhase.WON
      outcome.hitMine -> GamePhase.LOST_MINE
      else -> GamePhase.PLAYING
    }
    val pulse = when {
      outcome.won -> HapticPulse.WIN
      outcome.hitMine -> HapticPulse.BOOM
      outcome.defusedMine -> HapticPulse.WARNING
      else -> HapticPulse.TAP
    }

    if (soundOn) {
      when {
        outcome.won -> sound.playWin()
        outcome.hitMine -> sound.playBoom()
        outcome.defusedMine -> sound.playShield()
        else -> sound.playReveal()
      }
    }

    _uiState.update { state ->
      val g = state.game
      val toast = if (outcome.defusedMine) StatusEvent.ShieldHit else null
      val fxEnabled = state.settings.explosionFxLevel != ExplosionFxLevel.OFF
      val nextExplosion = when {
        !fxEnabled -> null
        outcome.hitMine -> buildMineExplosionEvent(
          config = g.config,
          cells = outcome.cells,
          primaryIndex = outcome.lastRevealedIndex,
          kind = ExplosionKind.STANDARD,
          includeChain = state.settings.explosionFxLevel == ExplosionFxLevel.FULL,
          shakeStrength = 1.15f,
        )
        outcome.defusedMine -> buildMineExplosionEvent(
          config = g.config,
          cells = outcome.cells,
          primaryIndex = outcome.lastRevealedIndex,
          kind = ExplosionKind.SHIELD_HIT,
          includeChain = false,
          shakeStrength = 0.55f,
        )
        else -> state.explosionEvent
      }
      val curDelve = state.delveState
      val newlyRevealed = (outcome.safeRevealedCount - g.safeRevealedCount).coerceAtLeast(0)
      val nextDelve = if (g.mode == GameMode.DELVE && curDelve != null) {
        val earned = newlyRevealed * curDelve.goldPerTile + (if (outcome.won) curDelve.floorBonus else 0)
        curDelve.copy(
          hp = outcome.livesRemaining.coerceAtLeast(0),
          gold = curDelve.gold + earned,
          totalGoldEarned = curDelve.totalGoldEarned + earned,
          floorCleared = outcome.won,
          drillArmed = false,
        )
      } else curDelve

      state.copy(
        game = g.copy(
          cells = outcome.cells,
          safeRevealedCount = outcome.safeRevealedCount,
          flaggedCount = outcome.flaggedCount,
          defusedCount = outcome.defusedCount,
          livesRemaining = outcome.livesRemaining,
          phase = nextPhase,
          lastRevealedIndex = if (outcome.lastRevealedIndex >= 0) outcome.lastRevealedIndex else g.lastRevealedIndex,
          hint = null,
          shieldHitEventId = if (outcome.defusedMine) g.shieldHitEventId + 1 else g.shieldHitEventId,
          lastToastEvent = toast ?: g.lastToastEvent,
        ),
        delveState = nextDelve,
        toastEventId = if (toast != null) state.toastEventId + 1 else state.toastEventId,
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = pulse,
        explosionEvent = nextExplosion,
      )
    }

    if (nextPhase == GamePhase.WON || nextPhase == GamePhase.LOST_MINE) {
      timerJob?.cancel()
      onGameEnded(won = nextPhase == GamePhase.WON)
    }
  }

  private fun applyDuelPlayerOutcome(outcome: com.example.game.engine.MoveOutcome) {
    val soundOn = _uiState.value.settings.soundEnabled
    if (soundOn) {
      when {
        outcome.won -> sound.playWin()
        outcome.hitMine -> sound.playBoom()
        else -> sound.playReveal()
      }
    }
    var bothDead = false
    _uiState.update { state ->
      val g = state.game
      val duel = state.duelState ?: return@update state
      val gained = outcome.safeRevealedCount > g.safeRevealedCount
      if (gained) playerLastOpenMs = duelClockMs
      val nextStatus = when {
        outcome.hitMine -> DuelSideStatus.DEAD_MINE
        outcome.won -> DuelSideStatus.CLEARED
        else -> duel.playerStatus
      }
      val nextCombo = when {
        outcome.hitMine -> 0
        gained -> (duel.playerCombo + 1).coerceAtMost(12)
        else -> duel.playerCombo
      }
      val nextRate = DuelScoring.computeRatePerSec(
        safeRevealed = outcome.safeRevealedCount,
        totalSafe = g.config.totalSafeCells,
        combo = nextCombo,
        status = nextStatus,
        matchStarted = duel.matchStarted,
      )
      val nextDuel = duel.copy(
        playerCombo = nextCombo,
        playerStatus = nextStatus,
        playerRatePerSec = nextRate,
      )
      bothDead = nextDuel.playerStatus == DuelSideStatus.DEAD_MINE && nextDuel.botStatus == DuelSideStatus.DEAD_MINE
      val fxEnabled = state.settings.explosionFxLevel != ExplosionFxLevel.OFF
      val nextExplosion = if (outcome.hitMine && fxEnabled) {
        buildMineExplosionEvent(
          config = g.config,
          cells = outcome.cells,
          primaryIndex = outcome.lastRevealedIndex,
          kind = ExplosionKind.STANDARD,
          includeChain = state.settings.explosionFxLevel == ExplosionFxLevel.FULL,
          shakeStrength = 1.15f,
        )
      } else state.explosionEvent

      state.copy(
        game = g.copy(
          cells = outcome.cells,
          safeRevealedCount = outcome.safeRevealedCount,
          flaggedCount = outcome.flaggedCount,
          defusedCount = outcome.defusedCount,
          lastRevealedIndex = if (outcome.lastRevealedIndex >= 0) outcome.lastRevealedIndex else g.lastRevealedIndex,
          hint = null,
        ),
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = when {
          outcome.won -> HapticPulse.WIN
          outcome.hitMine -> HapticPulse.BOOM
          else -> HapticPulse.TAP
        },
        duelState = nextDuel,
        explosionEvent = nextExplosion,
      )
    }
    if (bothDead) {
      finishDuelMatch()
    }
  }

  fun finishDuelNow() {
    if (_uiState.value.game.mode == GameMode.BOT_DUEL) {
      finishDuelMatch()
    }
  }

  private fun startDuelLoop() {
    duelJob?.cancel()
    duelJob = viewModelScope.launch {
      val tickMs = 100L
      while (true) {
        delay(tickMs)
        val snapshot = _uiState.value
        val g = snapshot.game
        val duel = snapshot.duelState ?: break
        if (g.mode != GameMode.BOT_DUEL || g.phase != GamePhase.PLAYING || duel.matchEnded) break
        if (snapshot.isTimerPaused || snapshot.activeDialog != ActiveDialog.NONE) continue

        duelClockMs += tickMs
        var nextPlayerCombo = duel.playerCombo
        if (duel.playerStatus == DuelSideStatus.ALIVE && nextPlayerCombo > 0 && duelClockMs - playerLastOpenMs >= 2800L) {
          nextPlayerCombo--
          playerLastOpenMs = duelClockMs - 1400L
        }

        var nextBotCombo = duel.botCombo
        var nextBotCells = duel.botCells
        var nextBotSafe = duel.botSafeRevealedCount
        var nextBotFlags = duel.botFlaggedCount
        var nextBotStatus = duel.botStatus
        var nextBotExploded = duel.botExplodedIndex

        if (duel.botStatus == DuelSideStatus.ALIVE && nextBotCombo > 0 && duelClockMs - botLastOpenMs >= 2800L) {
          nextBotCombo--
          botLastOpenMs = duelClockMs - 1400L
        }

        if (nextBotStatus == DuelSideStatus.ALIVE && duelClockMs >= botNextMoveMs) {
          botNextMoveMs = duelClockMs + BotAi.moveIntervalMs(duel.botDifficulty, duelBotRng)
          when (val action = BotAi.nextAction(nextBotCells, g.config, duel.botDifficulty, duelBotRng)) {
            is BotAction.Flag -> {
              MinesweeperEngine.toggleMark(nextBotCells, action.index, questionMarkEnabled = false)?.let { (updated, flags) ->
                nextBotCells = updated
                nextBotFlags = flags
              }
            }
            is BotAction.Reveal -> {
              val outcome = MinesweeperEngine.reveal(nextBotCells, g.config, action.index, GameMode.CLASSIC, 1)
              if (outcome.revealedAny) {
                nextBotCells = outcome.cells
                val gained = outcome.safeRevealedCount > nextBotSafe
                nextBotSafe = outcome.safeRevealedCount
                nextBotFlags = outcome.flaggedCount
                if (outcome.hitMine) {
                  nextBotStatus = DuelSideStatus.DEAD_MINE
                  nextBotCombo = 0
                  nextBotExploded = outcome.lastRevealedIndex
                } else if (outcome.won) {
                  nextBotStatus = DuelSideStatus.CLEARED
                  nextBotCombo = (nextBotCombo + 1).coerceAtMost(12)
                  botLastOpenMs = duelClockMs
                } else if (gained) {
                  nextBotCombo = (nextBotCombo + 1).coerceAtMost(12)
                  botLastOpenMs = duelClockMs
                }
              }
            }
            null -> Unit
          }
        }

        val pRate = DuelScoring.computeRatePerSec(
          safeRevealed = g.safeRevealedCount,
          totalSafe = g.config.totalSafeCells,
          combo = nextPlayerCombo,
          status = duel.playerStatus,
          matchStarted = true,
        )
        val bRate = DuelScoring.computeRatePerSec(
          safeRevealed = nextBotSafe,
          totalSafe = g.config.totalSafeCells,
          combo = nextBotCombo,
          status = nextBotStatus,
          matchStarted = true,
        )
        val dt = tickMs / 1000.0
        val nextPlayerScore = duel.playerScore + pRate * dt
        val nextBotScore = duel.botScore + bRate * dt
        val bothDead = duel.playerStatus == DuelSideStatus.DEAD_MINE && nextBotStatus == DuelSideStatus.DEAD_MINE

        _uiState.update { state ->
          val curDuel = state.duelState ?: return@update state
          state.copy(
            duelState = curDuel.copy(
              playerScore = nextPlayerScore,
              botScore = nextBotScore,
              playerRatePerSec = pRate,
              botRatePerSec = bRate,
              playerCombo = nextPlayerCombo,
              botCombo = nextBotCombo,
              botCells = nextBotCells,
              botSafeRevealedCount = nextBotSafe,
              botFlaggedCount = nextBotFlags,
              botStatus = nextBotStatus,
              botExplodedIndex = nextBotExploded,
            ),
          )
        }

        if (bothDead) {
          finishDuelMatch()
          break
        }
      }
    }
  }

  private fun finishDuelMatch() {
    timerJob?.cancel()
    duelJob?.cancel()
    val snapshot = _uiState.value
    val duel = snapshot.duelState ?: return
    if (duel.matchEnded) return

    val winner = DuelScoring.determineWinner(duel.playerScore, duel.botScore)
    val finalPlayerScore = duel.playerDisplayScore
    val finalPhase = when (winner) {
      com.example.game.model.DuelWinner.PLAYER -> GamePhase.WON
      com.example.game.model.DuelWinner.BOT -> GamePhase.LOST_TIME
      com.example.game.model.DuelWinner.DRAW -> GamePhase.WON
    }
    _uiState.update { state ->
      val revealed = state.game.cells.toMutableList()
      MinesweeperEngine.revealAllMinesOnLoss(revealed)
      state.copy(
        game = state.game.copy(cells = revealed, phase = finalPhase),
        duelState = duel.copy(
          playerRatePerSec = 0.0,
          botRatePerSec = 0.0,
          matchEnded = true,
          winner = winner,
        ),
      )
    }
    viewModelScope.launch {
      val newRec = repo.recordDuelResult(finalPlayerScore)
      _uiState.update { state ->
        state.copy(
          game = state.game.copy(isNewRecord = newRec),
          activeDialog = if (state.activeDialog == ActiveDialog.NONE) ActiveDialog.RESULT_SUMMARY else state.activeDialog,
        )
      }
    }
  }

  private fun onGameEnded(won: Boolean) {
    val stateSnapshot = _uiState.value
    val g = stateSnapshot.game
    if (g.mode == GameMode.DELVE) {
      val delve = stateSnapshot.delveState
      viewModelScope.launch {
        val reached = delve?.floor ?: g.config.wave
        val newRec = if (won) repo.recordDelveBestFloor(reached) else false
        _uiState.update { state ->
          state.copy(
            game = state.game.copy(isNewRecord = newRec),
            activeDialog = if (state.activeDialog == ActiveDialog.NONE) {
              if (won) ActiveDialog.DELVE_SHOP else ActiveDialog.RESULT_SUMMARY
            } else state.activeDialog,
          )
        }
      }
      return
    }
    viewModelScope.launch {
      val newRec = repo.recordMatchResult(
        mode = g.mode,
        difficulty = g.difficulty,
        won = won,
        elapsedSeconds = g.elapsedSeconds,
        waveReached = g.config.wave,
      )
      _uiState.update { state ->
        state.copy(
          game = state.game.copy(isNewRecord = newRec),
          activeDialog = if (state.activeDialog == ActiveDialog.NONE) ActiveDialog.RESULT_SUMMARY else state.activeDialog,
        )
      }
    }
  }

  fun useDelveScanner() {
    val snapshot = _uiState.value
    val g = snapshot.game
    val delve = snapshot.delveState ?: return
    if (g.mode != GameMode.DELVE || g.isGameOver || delve.scannerCharges <= 0) return
    if (!g.firstClickDone) {
      // Opening center tile on first move with scanner guarantees a safe start
      _uiState.update { it.copy(delveState = delve.copy(scannerCharges = delve.scannerCharges - 1)) }
      generateAndOpenFirstCell(g.config.indexOf(g.config.rows / 2, g.config.cols / 2))
      return
    }
    val hint = MinesweeperSolver.findHint(g.cells, g.config)
    val safeTarget = if (hint != null && hint.kind == HintKind.SAFE) {
      hint.index
    } else {
      g.cells.indices.firstOrNull { !g.cells[it].isMine && !g.cells[it].isRevealed && !g.cells[it].isDefused }
    }
    if (safeTarget != null) {
      _uiState.update { state ->
        state.copy(
          delveState = delve.copy(scannerCharges = (delve.scannerCharges - 1).coerceAtLeast(0), drillArmed = false),
          game = state.game.copy(lastToastEvent = StatusEvent.DelveScannerSafe),
          toastEventId = state.toastEventId + 1,
        )
      }
      performReveal(safeTarget)
    } else if (hint != null && hint.kind == HintKind.MINE) {
      _uiState.update { state ->
        state.copy(
          delveState = delve.copy(scannerCharges = (delve.scannerCharges - 1).coerceAtLeast(0), drillArmed = false),
          game = state.game.copy(hint = hint, lastToastEvent = StatusEvent.DelveScannerMine),
          toastEventId = state.toastEventId + 1,
        )
      }
    }
  }

  fun toggleDelveDrill() {
    val snapshot = _uiState.value
    val g = snapshot.game
    val delve = snapshot.delveState ?: return
    if (g.mode != GameMode.DELVE || g.isGameOver || delve.drillCharges <= 0) return
    val nextArmed = !delve.drillArmed
    _uiState.update { state ->
      state.copy(
        delveState = delve.copy(drillArmed = nextArmed),
        game = if (nextArmed) state.game.copy(lastToastEvent = StatusEvent.DelveDrillArmed) else state.game,
        toastEventId = if (nextArmed) state.toastEventId + 1 else state.toastEventId,
      )
    }
  }

  private fun performDelveDrill(centerIndex: Int) {
    val snapshot = _uiState.value
    val g = snapshot.game
    val delve = snapshot.delveState ?: return
    val (outcome, flagged) = DelveEngine.drill3x3(g.cells, g.config, centerIndex, delve.hp)
    _uiState.update { state ->
      state.copy(
        delveState = delve.copy(
          drillCharges = (delve.drillCharges - 1).coerceAtLeast(0),
          drillArmed = false,
        ),
        game = state.game.copy(lastToastEvent = StatusEvent.DelveDrillUsed(flagged)),
        toastEventId = state.toastEventId + 1,
      )
    }
    applyMoveOutcome(outcome)
  }

  fun buyDelveUpgrade(upgrade: DelveUpgrade) {
    val current = _uiState.value.delveState ?: return
    val updated = DelveEngine.applyUpgrade(current, upgrade) ?: return
    _uiState.update { state ->
      state.copy(
        delveState = updated,
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = HapticPulse.FLAG,
      )
    }
  }

  fun descendDelveFloor() {
    val current = _uiState.value.delveState ?: return
    val next = DelveEngine.advanceToNextFloor(current)
    startNewGame(
      mode = GameMode.DELVE,
      difficulty = _uiState.value.game.difficulty,
      wave = next.floor,
      preserveDelveState = next,
    )
  }

  fun requestHint() {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (!g.firstClickDone || g.isGameOver) return

    val topology = topologyForMode(g.mode)
    val hint = when (g.mode) {
      GameMode.TERRITORY -> {
        val t = snapshot.territoryState
        if (t != null) {
          TerritoryEngine.findPlayerFrontierHint(g.cells, t.owners, g.config)
            ?: MinesweeperSolver.findHint(g.cells, g.config, topology = topology)
        } else {
          MinesweeperSolver.findHint(g.cells, g.config, topology = topology)
        }
      }
      GameMode.MULTI_MINE -> MinesweeperSolver.findMultiMineHint(g.cells, g.config, maxMinesPerCell = 3, topology = topology)
      GameMode.LIAR -> MinesweeperSolver.findLiarHint(g.cells, g.config, topology = topology)
      else -> MinesweeperSolver.findHint(g.cells, g.config, topology = topology)
    }
    val event = if (hint != null) StatusEvent.HintFound(hint.kind) else StatusEvent.HintNone
    _uiState.update { state ->
      state.copy(
        game = state.game.copy(hint = hint, lastToastEvent = event),
        toastEventId = state.toastEventId + 1,
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = if (hint != null) HapticPulse.FLAG else HapticPulse.WARNING,
      )
    }
  }

  private fun startTimerIfNeeded() {
    timerJob?.cancel()
    timerJob = viewModelScope.launch {
      while (true) {
        delay(1000L)
        val snapshot = _uiState.value
        val g = snapshot.game
        if (g.phase != GamePhase.PLAYING) break
        if (snapshot.isTimerPaused || snapshot.activeDialog != ActiveDialog.NONE) continue

        val nextElapsed = (g.elapsedSeconds + 1).coerceAtMost(999)
        if (g.mode == GameMode.TIMED || g.mode == GameMode.BOT_DUEL || g.mode == GameMode.TERRITORY) {
          val nextRemaining = (g.remainingSeconds - 1).coerceAtLeast(0)
          if (nextRemaining == 0) {
            if (g.mode == GameMode.BOT_DUEL) {
              _uiState.update { state ->
                state.copy(game = state.game.copy(elapsedSeconds = nextElapsed, remainingSeconds = 0))
              }
              finishDuelMatch()
              break
            }
            if (g.mode == GameMode.TERRITORY) {
              _uiState.update { state ->
                state.copy(game = state.game.copy(elapsedSeconds = nextElapsed, remainingSeconds = 0))
              }
              finishTerritoryMatch()
              break
            }
            val revealed = g.cells.toMutableList()
            MinesweeperEngine.revealAllMinesOnLoss(revealed)
            if (snapshot.settings.soundEnabled) sound.playBoom()
            _uiState.update { state ->
              val fxEnabled = state.settings.explosionFxLevel != ExplosionFxLevel.OFF
              val firstMine = revealed.indexOfFirst { it.isMine && it.isRevealed && !it.isDefused }
              val nextExplosion = if (fxEnabled && firstMine >= 0) {
                buildMineExplosionEvent(
                  config = state.game.config,
                  cells = revealed,
                  primaryIndex = firstMine,
                  kind = ExplosionKind.COLLAPSE,
                  includeChain = state.settings.explosionFxLevel == ExplosionFxLevel.FULL,
                  shakeStrength = 1.0f,
                )
              } else state.explosionEvent
              state.copy(
                game = state.game.copy(
                  cells = revealed,
                  elapsedSeconds = nextElapsed,
                  remainingSeconds = 0,
                  phase = GamePhase.LOST_TIME,
                ),
                hapticEventId = state.hapticEventId + 1,
                lastHapticPulse = HapticPulse.BOOM,
                explosionEvent = nextExplosion,
              )
            }
            onGameEnded(won = false)
            break
          } else {
            _uiState.update { state ->
              state.copy(
                game = state.game.copy(
                  elapsedSeconds = nextElapsed,
                  remainingSeconds = nextRemaining,
                ),
              )
            }
          }
        } else {
          _uiState.update { state ->
            state.copy(game = state.game.copy(elapsedSeconds = nextElapsed))
          }
        }
      }
    }
  }

  private fun resetTerritoryTimers(territory: TerritoryState) {
    territoryClockMs = 0L
    territoryRng = Random(territory.seed xor 0x3C6EF35FL)
    for (set in territoryBotKnownMinesById) set.clear()
    for (fid in 0..3) {
      territoryBotNextMoveMs[fid] = TerritoryEngine.moveIntervalMs(territory.botDifficulty, territoryRng)
    }
  }

  private fun buildCollapseExplosionEvent(
    config: com.example.game.model.BoardConfig,
    collapsedIndices: List<Int>,
  ): ExplosionEvent {
    val bursts = ArrayList<ExplosionBurst>()
    val capped = collapsedIndices.take(12)
    capped.forEachIndexed { idx, cellIdx ->
      bursts.add(
        ExplosionBurst(
          row = config.rowOf(cellIdx),
          col = config.colOf(cellIdx),
          kind = if (idx == 0) ExplosionKind.COLLAPSE else ExplosionKind.CHAIN,
          delayMs = idx * 45L,
          intensity = if (idx == 0) 1.35f else 0.78f,
        ),
      )
    }
    return ExplosionEvent(id = ++explosionSeq, bursts = bursts, shakeStrength = 1.25f)
  }

  private fun performTerritoryBuild(index: Int, type: BuildingType) {
    val snapshot = _uiState.value
    val t = snapshot.territoryState ?: return
    val player = t.playerFaction ?: return
    val result = TerritoryEngine.placeBuilding(
      cells = snapshot.game.cells,
      owners = t.owners,
      buildings = t.buildings,
      index = index,
      factionId = FactionIds.PLAYER,
      type = type,
      availableResources = player.resources,
    )
    if (result == null) {
      if (player.resources < type.cost && t.buildings.getOrNull(index) == BuildingType.NONE) {
        _uiState.update { state ->
          state.copy(
            game = state.game.copy(lastToastEvent = StatusEvent.TerritoryNotEnoughRes),
            toastEventId = state.toastEventId + 1,
            hapticEventId = state.hapticEventId + 1,
            lastHapticPulse = HapticPulse.WARNING,
          )
        }
      }
      return
    }
    val riskyCluster = type == BuildingType.FACTORY &&
      TerritoryEngine.isClusterExposed(snapshot.game.cells, t.owners, snapshot.game.config, index, FactionIds.PLAYER)
    val nextFactionsRaw = t.factions.map { f ->
      if (f.id == FactionIds.PLAYER) f.copy(resources = result.remainingResources) else f
    }
    val nextFactions = TerritoryEngine.recomputeFactionMetrics(nextFactionsRaw, t.owners, result.buildings, snapshot.game.config)
    val keepSelected = if (result.remainingResources >= type.cost) type else BuildingType.NONE
    if (snapshot.settings.soundEnabled) sound.playFlag(true)
    _uiState.update { state ->
      val toast = if (riskyCluster) StatusEvent.TerritoryClusterRisk else state.game.lastToastEvent
      state.copy(
        game = state.game.copy(lastToastEvent = toast),
        territoryState = state.territoryState?.copy(
          buildings = result.buildings,
          factions = nextFactions,
          selectedBuilding = keepSelected,
        ),
        toastEventId = if (riskyCluster) state.toastEventId + 1 else state.toastEventId,
        hapticEventId = state.hapticEventId + 1,
        lastHapticPulse = HapticPulse.TAP,
      )
    }
  }

  private fun performTerritoryChord(centerIndex: Int): Boolean {
    val snapshot = _uiState.value
    val g = snapshot.game
    val center = g.cells.getOrNull(centerIndex) ?: return false
    if (!center.isRevealed || center.adjacentMines <= 0) return false
    val neighbors = MinesweeperEngine.neighborIndices(g.config, centerIndex)
    val flags = neighbors.count { g.cells[it].mark == CellMark.FLAG || g.cells[it].isDefused }
    if (flags != center.adjacentMines) return false
    val targets = neighbors.filter { !g.cells[it].isRevealed && !g.cells[it].isDefused && g.cells[it].mark != CellMark.FLAG }
    if (targets.isEmpty()) return false
    var acted = false
    for (target in targets) {
      val hit = performTerritoryReveal(target, FactionIds.PLAYER)
      acted = true
      if (hit) break
    }
    return acted
  }

  /**
   * Executes a Territory reveal. Returns true if the move triggered a mine collapse.
   */
  private fun performTerritoryReveal(index: Int, factionId: Int): Boolean {
    val snapshot = _uiState.value
    val g = snapshot.game
    val t = snapshot.territoryState ?: return false
    if (t.matchEnded) return false
    val res = TerritoryEngine.revealForFaction(
      cells = g.cells,
      owners = t.owners,
      buildings = t.buildings,
      craters = t.craters,
      radarMarks = t.radarMarks,
      config = g.config,
      targetIndex = index,
      factionId = factionId,
      random = territoryRng,
      respectFlags = factionId == FactionIds.PLAYER,
      maxClaimPerReveal = TerritoryEngine.MAX_FLOOD_CLAIM_PER_MOVE,
    )
    if (!res.didChange) return false

    val collapsedSet = if (res.hitMine) res.collapsedIndices.toSet() else emptySet()
    if (res.hitMine) {
      for (set in territoryBotKnownMinesById) {
        set.removeAll(collapsedSet)
      }
    }
    val nextChangedClues = if (res.hitMine) {
      (t.changedClueIndices - collapsedSet) + res.changedClueIndices
    } else {
      t.changedClueIndices
    }
    val updatedFactionsRaw = t.factions.map { f ->
      if (res.hitMine && f.id == factionId) {
        f.copy(
          collapsesSuffered = f.collapsesSuffered + 1,
          lastCollapsedTiles = (res.collapsedIndices.size - 1).coerceAtLeast(0),
        )
      } else f
    }
    val nextFactions = TerritoryEngine.recomputeFactionMetrics(updatedFactionsRaw, res.owners, res.buildings, g.config)
    val lostTilesCount = (res.collapsedIndices.size - 1).coerceAtLeast(0)
    val collapseNotice = if (res.hitMine) {
      CollapseNotice(
        eventId = ++collapseSeq,
        factionId = factionId,
        lostTiles = lostTilesCount,
        lostBuildings = res.lostBuildings,
      )
    } else t.lastCollapseNotice

    val fxEnabled = snapshot.settings.explosionFxLevel != ExplosionFxLevel.OFF
    val nextExplosion = if (res.hitMine && fxEnabled) {
      buildCollapseExplosionEvent(g.config, res.collapsedIndices)
    } else snapshot.explosionEvent

    if (snapshot.settings.soundEnabled) {
      if (res.hitMine) sound.playBoom() else if (factionId == FactionIds.PLAYER) sound.playReveal()
    }

    val safeRevealed = res.cells.count { it.isRevealed && !it.isMine }
    val flagged = res.cells.count { it.mark == CellMark.FLAG }
    val toastEvent = if (res.hitMine) {
      StatusEvent.TerritoryCollapse(factionId, lostTilesCount, res.lostBuildings)
    } else null

    _uiState.update { state ->
      state.copy(
        game = state.game.copy(
          cells = res.cells,
          safeRevealedCount = safeRevealed,
          flaggedCount = flagged,
          lastRevealedIndex = index,
          hint = null,
          lastToastEvent = toastEvent ?: state.game.lastToastEvent,
        ),
        territoryState = state.territoryState?.copy(
          owners = res.owners,
          buildings = res.buildings,
          craters = res.craters,
          radarMarks = res.radarMarks,
          changedClueIndices = nextChangedClues,
          factions = nextFactions,
          lastCollapseNotice = collapseNotice,
        ),
        toastEventId = if (toastEvent != null) state.toastEventId + 1 else state.toastEventId,
        hapticEventId = if (factionId == FactionIds.PLAYER || res.hitMine) state.hapticEventId + 1 else state.hapticEventId,
        lastHapticPulse = if (res.hitMine) HapticPulse.BOOM else HapticPulse.TAP,
        explosionEvent = nextExplosion,
      )
    }
    return res.hitMine
  }

  private fun startTerritoryLoop() {
    territoryJob?.cancel()
    territoryJob = viewModelScope.launch {
      val tickMs = 150L
      while (true) {
        delay(tickMs)
        val snapshot = _uiState.value
        val g = snapshot.game
        val t = snapshot.territoryState ?: break
        if (g.mode != GameMode.TERRITORY || g.phase != GamePhase.PLAYING || t.matchEnded) break
        if (snapshot.isTimerPaused || snapshot.activeDialog != ActiveDialog.NONE) continue

        territoryClockMs += tickMs
        val dt = tickMs / 1000.0
        var nextRadarMarks = t.radarMarks
        var playerRadarPinged = false

        val tickedFactions = t.factions.map { f ->
          var nextRadarMs = f.radarProgressMs
          if (f.factoryCount > 0) {
            nextRadarMs += tickMs * f.factoryCount
            if (nextRadarMs >= TerritoryEngine.RADAR_INTERVAL_MS) {
              nextRadarMs = 0L
              if (f.isPlayer) {
                val mineIdx = TerritoryEngine.findRadarTarget(g.cells, t.owners, nextRadarMarks, g.config, f.id)
                if (mineIdx >= 0) {
                  nextRadarMarks = nextRadarMarks + mineIdx
                  playerRadarPinged = true
                }
              } else {
                val botKnown = territoryBotKnownMinesById[f.id.coerceIn(0, 3)]
                val mineIdx = TerritoryEngine.findRadarTarget(g.cells, t.owners, botKnown, g.config, f.id)
                if (mineIdx >= 0) {
                  botKnown.add(mineIdx)
                }
              }
            }
          }
          f.copy(
            resources = f.resources + f.resourceRatePerSec * dt,
            dominance = f.dominance + f.dominanceRatePerSec * dt,
            radarProgressMs = nextRadarMs,
          )
        }

        _uiState.update { state ->
          val cur = state.territoryState ?: return@update state
          state.copy(
            game = if (playerRadarPinged) state.game.copy(lastToastEvent = StatusEvent.TerritoryRadarFound) else state.game,
            toastEventId = if (playerRadarPinged) state.toastEventId + 1 else state.toastEventId,
            territoryState = cur.copy(
              factions = tickedFactions,
              radarMarks = nextRadarMarks,
            ),
          )
        }

        // Step each AI bot concurrently on its own staggered cadence
        for (botFaction in tickedFactions) {
          if (botFaction.isPlayer) continue
          val fid = botFaction.id
          if (territoryClockMs < territoryBotNextMoveMs[fid]) continue
          val diff = botFaction.difficulty ?: t.botDifficulty
          territoryBotNextMoveMs[fid] = territoryClockMs + TerritoryEngine.moveIntervalMs(diff, territoryRng)

          val liveSnap = _uiState.value
          val liveT = liveSnap.territoryState ?: break
          val liveFaction = liveT.factions.firstOrNull { it.id == fid } ?: continue
          val botKnown = territoryBotKnownMinesById[fid.coerceIn(0, 3)]
          // Strip player flags & question marks so bots can NEVER free-ride on the player's marks
          val botViewCells = liveSnap.game.cells.mapIndexed { idx, c ->
            when {
              c.isRevealed -> c
              idx in botKnown -> c.copy(mark = CellMark.FLAG)
              c.mark != CellMark.NONE -> c.copy(mark = CellMark.NONE)
              else -> c
            }
          }
          when (
            val action = TerritoryEngine.chooseBotAction(
              cells = botViewCells,
              owners = liveT.owners,
              buildings = liveT.buildings,
              config = liveSnap.game.config,
              faction = liveFaction,
              random = territoryRng,
            )
          ) {
            is TerritoryBotAction.Reveal -> performTerritoryReveal(action.index, fid)
            is TerritoryBotAction.Flag -> {
              botKnown.add(action.index)
            }
            is TerritoryBotAction.Build -> {
              val bRes = TerritoryEngine.placeBuilding(
                cells = liveSnap.game.cells,
                owners = liveT.owners,
                buildings = liveT.buildings,
                index = action.index,
                factionId = fid,
                type = action.type,
                availableResources = liveFaction.resources,
              )
              if (bRes != null) {
                val rawF = liveT.factions.map { f ->
                  if (f.id == fid) f.copy(resources = bRes.remainingResources) else f
                }
                val recomputed = TerritoryEngine.recomputeFactionMetrics(rawF, liveT.owners, bRes.buildings, liveSnap.game.config)
                _uiState.update { st ->
                  val curT = st.territoryState ?: return@update st
                  st.copy(territoryState = curT.copy(buildings = bRes.buildings, factions = recomputed))
                }
              }
            }
            null -> Unit
          }
        }
      }
    }
  }

  private fun finishTerritoryMatch() {
    timerJob?.cancel()
    territoryJob?.cancel()
    val snapshot = _uiState.value
    val t = snapshot.territoryState ?: return
    if (t.matchEnded) return

    val scoredFactions = TerritoryEngine.applyEndOfMatchFlagBonus(t.factions, snapshot.game.cells)
    val winnerId = TerritoryEngine.determineWinner(scoredFactions)
    val playerWon = winnerId == FactionIds.PLAYER
    val playerDominance = scoredFactions.firstOrNull { it.isPlayer }?.displayDominance ?: 0
    val finalPhase = if (playerWon) GamePhase.WON else GamePhase.LOST_TIME

    _uiState.update { state ->
      state.copy(
        game = state.game.copy(phase = finalPhase),
        territoryState = t.copy(
          factions = scoredFactions,
          winnerFactionId = winnerId,
          matchEnded = true,
          selectedBuilding = BuildingType.NONE,
        ),
      )
    }

    viewModelScope.launch {
      val newRec = repo.recordTerritoryResult(won = playerWon, dominance = playerDominance)
      _uiState.update { state ->
        state.copy(
          game = state.game.copy(isNewRecord = newRec),
          territoryState = state.territoryState?.copy(isNewRecord = newRec),
          activeDialog = if (state.activeDialog == ActiveDialog.NONE) ActiveDialog.RESULT_SUMMARY else state.activeDialog,
        )
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    timerJob?.cancel()
    duelJob?.cancel()
    territoryJob?.cancel()
    boardGenJob?.cancel()
  }
}
