package com.example.game.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.data.AppSettings
import com.example.game.data.GamePreferencesRepository
import com.example.game.data.ModeStats
import com.example.game.data.SoundFeedback
import com.example.game.engine.MinesweeperEngine
import com.example.game.engine.MinesweeperSolver
import com.example.game.model.BoardPresetProvider
import com.example.game.model.CustomBoardConfig
import com.example.game.model.Difficulty
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameState
import com.example.game.model.StatusEvent
import com.example.game.model.ToolMode
import com.example.game.texture.BoardTextureId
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
  val activeDialog: ActiveDialog = ActiveDialog.NONE,
  val hapticEventId: Long = 0L,
  val lastHapticPulse: HapticPulse = HapticPulse.TAP,
  val isTimerPaused: Boolean = false,
  val toastEventId: Long = 0L,
)

class MinesweeperViewModel(application: Application) : AndroidViewModel(application) {
  private val repo = GamePreferencesRepository(application.applicationContext)
  private val sound = SoundFeedback()

  private val _uiState = MutableStateFlow(GameUiState())
  val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

  private var timerJob: Job? = null
  private var boardGenJob: Job? = null
  private var initializedFromDisk = false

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
            game = freshGameState(
              mode = initial.settings.lastMode,
              difficulty = initial.settings.lastDifficulty,
              custom = initial.settings.customConfig,
              wave = 1,
            ),
          )
        }
      }
      repo.dataFlow.collect { persisted ->
        _uiState.update { state ->
          state.copy(
            settings = persisted.settings,
            stats = persisted.stats,
            bestWave = persisted.bestWave,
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
  ) {
    timerJob?.cancel()
    boardGenJob?.cancel()
    val safeCustom = custom.sanitized()
    _uiState.update { state ->
      state.copy(
        game = freshGameState(mode, difficulty, safeCustom, wave),
        settings = state.settings.copy(
          lastMode = mode,
          lastDifficulty = difficulty,
          customConfig = safeCustom,
        ),
        toolMode = if (state.settings.tapToFlag) ToolMode.FLAG else ToolMode.REVEAL,
        activeDialog = ActiveDialog.NONE,
      )
    }
    viewModelScope.launch { repo.setModeSelection(mode, difficulty, safeCustom) }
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
      val generated = if (needsLogic) {
        withContext(Dispatchers.Default) {
          MinesweeperEngine.generateBoard(g.config, startIndex, requireNoGuess = true)
        }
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

  private fun applyMoveOutcome(outcome: com.example.game.engine.MoveOutcome) {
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
      )
    }

    if (nextPhase == GamePhase.WON || nextPhase == GamePhase.LOST_MINE) {
      timerJob?.cancel()
      onGameEnded(won = nextPhase == GamePhase.WON)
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
        if (g.mode == GameMode.TIMED) {
          val nextRemaining = (g.remainingSeconds - 1).coerceAtLeast(0)
          if (nextRemaining == 0) {
            val revealed = g.cells.toMutableList()
            MinesweeperEngine.revealAllMinesOnLoss(revealed)
            if (snapshot.settings.soundEnabled) sound.playBoom()
            _uiState.update { state ->
              state.copy(
                game = state.game.copy(
                  cells = revealed,
                  elapsedSeconds = nextElapsed,
                  remainingSeconds = 0,
                  phase = GamePhase.LOST_TIME,
                ),
                hapticEventId = state.hapticEventId + 1,
                lastHapticPulse = HapticPulse.BOOM,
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
    boardGenJob?.cancel()
  }
}
