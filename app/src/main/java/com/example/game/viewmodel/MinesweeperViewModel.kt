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
import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.MinesweeperSolver
import com.example.game.model.BoardPresetProvider
import com.example.game.model.BotDuelState
import com.example.game.model.CustomBoardConfig
import com.example.game.model.Difficulty
import com.example.game.model.DuelScoring
import com.example.game.model.DuelSideStatus
import com.example.game.model.ExplosionFxLevel
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameState
import com.example.game.model.StatusEvent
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
  UPDATE_AVAILABLE,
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
  val duelState: BotDuelState? = null,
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
  private var boardGenJob: Job? = null
  private var initializedFromDisk = false
  private var explosionSeq = 0L
  private var playerLastOpenMs = 0L
  private var botLastOpenMs = 0L
  private var botNextMoveMs = 0L
  private var duelClockMs = 0L
  private var duelBotRng: Random = Random.Default

  init {
    viewModelScope.launch {
      val initial = repo.dataFlow.first()
      if (!initializedFromDisk) {
        initializedFromDisk = true
        _uiState.update { state ->
          state.copy(
            settings = initial.settings,
            stats = initial.stats,
            bestWave = initial.bestWave,
            bestDuelScore = initial.bestDuelScore,
            game = freshGameState(
              mode = initial.settings.lastMode,
              difficulty = initial.settings.lastDifficulty,
              custom = initial.settings.customConfig,
              wave = 1,
            ),
            duelState = freshDuelStateIfNeeded(
              mode = initial.settings.lastMode,
              difficulty = initial.settings.lastDifficulty,
              custom = initial.settings.customConfig,
              botDifficulty = initial.settings.duelBotDifficulty,
            ),
          )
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
  ) {
    timerJob?.cancel()
    duelJob?.cancel()
    boardGenJob?.cancel()
    val safeCustom = custom.sanitized()
    _uiState.update { state ->
      state.copy(
        game = freshGameState(mode, difficulty, safeCustom, wave),
        duelState = freshDuelStateIfNeeded(mode, difficulty, safeCustom, botDifficulty),
        settings = state.settings.copy(
          lastMode = mode,
          lastDifficulty = difficulty,
          customConfig = safeCustom,
          duelBotDifficulty = botDifficulty,
        ),
        toolMode = if (state.settings.tapToFlag) ToolMode.FLAG else ToolMode.REVEAL,
        activeDialog = ActiveDialog.NONE,
        explosionEvent = null,
      )
    }
    viewModelScope.launch {
      repo.setModeSelection(mode, difficulty, safeCustom)
      repo.updateSettings { it.copy(duelBotDifficulty = botDifficulty) }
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
        performChord(index)
      }
      return
    }
    // Long press always executes the opposite action of tap
    if (snapshot.settings.tapToFlag) {
      performReveal(index)
    } else {
      performToggleMark(index)
    }
  }

  private fun performSmartAutoFlag(index: Int): Boolean {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (!g.firstClickDone) return false
    val res = MinesweeperEngine.autoFlagObviousNeighbors(g.cells, g.config, index) ?: return false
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
    val outcome = MinesweeperEngine.reveal(
      cells = g.cells,
      config = g.config,
      startIndex = index,
      mode = g.mode,
      livesRemaining = g.livesRemaining,
    )
    if (!outcome.revealedAny) return
    applyMoveOutcome(outcome)
  }

  private fun performChord(index: Int): Boolean {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (!g.firstClickDone) return false
    val outcome = MinesweeperEngine.chord(
      cells = g.cells,
      config = g.config,
      centerIndex = index,
      mode = g.mode,
      livesRemaining = g.livesRemaining,
    ) ?: return false
    if (!outcome.revealedAny) return false
    applyMoveOutcome(outcome)
    return true
  }

  private fun generateAndOpenFirstCell(startIndex: Int) {
    val snapshot = _uiState.value
    val g = snapshot.game
    val needsLogic = g.mode == GameMode.NO_GUESS
    if (needsLogic) {
      _uiState.update { it.copy(game = it.game.copy(phase = GamePhase.GENERATING)) }
    }

    boardGenJob?.cancel()
    boardGenJob = viewModelScope.launch {
      val duelSeed = System.nanoTime()
      val generated = if (needsLogic) {
        withContext(Dispatchers.Default) {
          MinesweeperEngine.generateBoard(g.config, startIndex, requireNoGuess = true)
        }
      } else if (g.mode == GameMode.BOT_DUEL) {
        MinesweeperEngine.generateBoard(g.config, startIndex, requireNoGuess = false, random = Random(duelSeed))
      } else {
        MinesweeperEngine.generateBoard(g.config, startIndex, requireNoGuess = false)
      }

      // Apply first reveal preserving any flags player placed before first reveal
      val merged = generated.cells.mapIndexed { idx, cell ->
        val existingMark = _uiState.value.game.cells.getOrNull(idx)?.mark
          ?: com.example.game.model.CellMark.NONE
        if (idx == startIndex) cell else cell.copy(mark = existingMark)
      }

      val outcome = MinesweeperEngine.reveal(
        cells = merged,
        config = g.config,
        startIndex = startIndex,
        mode = g.mode,
        livesRemaining = g.livesRemaining,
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
    val g = _uiState.value.game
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

  fun requestHint() {
    val snapshot = _uiState.value
    val g = snapshot.game
    if (!g.firstClickDone || g.isGameOver) return

    val hint = MinesweeperSolver.findHint(g.cells, g.config)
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
        if (g.mode == GameMode.TIMED || g.mode == GameMode.BOT_DUEL) {
          val nextRemaining = (g.remainingSeconds - 1).coerceAtLeast(0)
          if (nextRemaining == 0) {
            if (g.mode == GameMode.BOT_DUEL) {
              _uiState.update { state ->
                state.copy(game = state.game.copy(elapsedSeconds = nextElapsed, remainingSeconds = 0))
              }
              finishDuelMatch()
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

  override fun onCleared() {
    super.onCleared()
    timerJob?.cancel()
    duelJob?.cancel()
    boardGenJob?.cancel()
  }
}
