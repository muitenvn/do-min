package com.example.game.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.FactionIds
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.HintKind
import com.example.game.model.StatusEvent
import com.example.game.texture.BoardTextureSpec
import com.example.game.texture.BoardTextures
import com.example.game.viewmodel.ActiveDialog
import com.example.game.viewmodel.GameUiState
import com.example.game.viewmodel.HapticPulse
import com.example.game.viewmodel.MinesweeperViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShellAccent
import com.example.ui.theme.ShellBg
import com.example.ui.theme.ShellCyan
import com.example.ui.theme.ShellDanger
import com.example.ui.theme.ShellSurface
import com.example.ui.theme.ShellSurface2
import com.example.ui.theme.ShellTextMuted
import com.example.ui.theme.ShellTextPrimary
import com.example.ui.theme.ShellTextSecondary
import com.example.ui.theme.ShellWarning
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun MinesweeperScreen(
  uiState: GameUiState,
  viewModel: MinesweeperViewModel,
) {
  val texture = remember(uiState.settings.textureId) {
    BoardTextures.byId(uiState.settings.textureId)
  }
  val viewport = remember { BoardViewportController() }
  val haptics = LocalHapticFeedback.current
  val context = LocalContext.current
  var isBoardPressed by remember { mutableStateOf(false) }
  var visibleBannerEvent by remember { mutableStateOf<StatusEvent?>(null) }

  // Haptics feedback trigger
  LaunchedEffect(uiState.hapticEventId) {
    if (uiState.hapticEventId == 0L || !uiState.settings.hapticsEnabled) return@LaunchedEffect
    val type = when (uiState.lastHapticPulse) {
      HapticPulse.TAP -> HapticFeedbackType.TextHandleMove
      HapticPulse.FLAG -> HapticFeedbackType.LongPress
      HapticPulse.WARNING -> HapticFeedbackType.LongPress
      HapticPulse.BOOM -> HapticFeedbackType.LongPress
      HapticPulse.WIN -> HapticFeedbackType.LongPress
    }
    haptics.performHapticFeedback(type)
  }

  // Transient floating pill for hints / auto-flag / shield hits
  LaunchedEffect(uiState.toastEventId) {
    if (uiState.toastEventId == 0L) return@LaunchedEffect
    visibleBannerEvent = uiState.game.lastToastEvent
    delay(2400L)
    visibleBannerEvent = null
  }

  // Dismiss any active dialog on system Back
  if (uiState.activeDialog != ActiveDialog.NONE) {
    BackHandler { viewModel.dismissDialog() }
  }

  val g = uiState.game
  val isCountdownMode = g.mode == GameMode.TIMED || g.mode == GameMode.BOT_DUEL || g.mode == GameMode.TERRITORY
  val timerValue = if (isCountdownMode) g.remainingSeconds else g.elapsedSeconds
  val isTimerWarning = isCountdownMode && !g.isGameOver && g.remainingSeconds <= 10
  val smileyMood = when {
    g.phase == GamePhase.WON -> SmileyMood.WIN
    g.phase == GamePhase.LOST_MINE || g.phase == GamePhase.LOST_TIME -> SmileyMood.DEAD
    isBoardPressed -> SmileyMood.WORRIED
    else -> SmileyMood.HAPPY
  }
  val showZoomControls = viewport.scale > 1.05f || g.config.cols >= 20 || g.config.rows >= 20
  val hintEnabled = g.firstClickDone && !g.isGameOver

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = ShellBg,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(8.dp),
    ) {
      val isLandscape = maxWidth >= 700.dp || maxWidth > maxHeight

      if (isLandscape) {
        Row(
          modifier = Modifier.fillMaxSize(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (g.mode == GameMode.BOT_DUEL && uiState.duelState != null) {
              BotDuelHeaderBar(
                duel = uiState.duelState,
                config = g.config,
                playerSafeRevealed = g.safeRevealedCount,
                onFinishNow = viewModel::finishDuelNow,
              )
            } else if (g.mode == GameMode.TERRITORY && uiState.territoryState != null) {
              TerritoryHudBar(
                territory = uiState.territoryState,
                tapToFlag = uiState.settings.tapToFlag,
                hintEnabled = hintEnabled,
                onToggleFlagMode = viewModel::toggleGestureScheme,
                onHint = viewModel::requestHint,
                onOpenGuide = { viewModel.openDialog(ActiveDialog.TERRITORY_GUIDE) },
              )
            } else if (g.mode == GameMode.DELVE && uiState.delveState != null) {
              DelveHudBar(
                delve = uiState.delveState,
                controlsEnabled = !g.isGameOver && g.phase != GamePhase.GENERATING,
                onUseScanner = viewModel::useDelveScanner,
                onToggleDrill = viewModel::toggleDelveDrill,
              )
            } else if (g.mode == GameMode.DELVE && uiState.delveState != null) {
              DelveHudBar(
                delve = uiState.delveState,
                controlsEnabled = !g.isGameOver && g.phase != GamePhase.GENERATING,
                onUseScanner = viewModel::useDelveScanner,
                onToggleDrill = viewModel::toggleDelveDrill,
              )
            }
            BoardStage(
              uiState = uiState,
              texture = texture,
              viewport = viewport,
              bannerEvent = visibleBannerEvent,
              showZoomControls = showZoomControls,
              onPressingChanged = { isBoardPressed = it },
              viewModel = viewModel,
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            )
            if (g.mode == GameMode.TERRITORY && uiState.territoryState != null) {
              TerritoryBuildBar(
                territory = uiState.territoryState,
                onSelectBuilding = viewModel::selectTerritoryBuilding,
              )
            }
          }
          LandscapeSideRail(
            minesRemaining = g.minesRemaining,
            timerSeconds = timerValue,
            isTimerWarning = isTimerWarning,
            mode = g.mode,
            livesRemaining = g.livesRemaining,
            maxLives = g.config.maxLives,
            wave = g.config.wave,
            smileyMood = smileyMood,
            texture = texture,
            tapToFlag = uiState.settings.tapToFlag,
            hintEnabled = hintEnabled,
            onResetClick = { viewModel.requestRestart(requireConfirmIfActive = true) },
            onToggleGesture = viewModel::toggleGestureScheme,
            onHint = viewModel::requestHint,
            onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
            onOpenTextures = { viewModel.openDialog(ActiveDialog.TEXTURES) },
            onOpenStats = { viewModel.openDialog(ActiveDialog.STATS) },
            onOpenSettings = { viewModel.openDialog(ActiveDialog.SETTINGS) },
          )
        }
      } else {
        Column(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MinimalTopBar(
            minesRemaining = g.minesRemaining,
            timerSeconds = timerValue,
            isTimerWarning = isTimerWarning,
            smileyMood = smileyMood,
            texture = texture,
            onResetClick = { viewModel.requestRestart(requireConfirmIfActive = true) },
            onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
            onOpenTextures = { viewModel.openDialog(ActiveDialog.TEXTURES) },
            onOpenStats = { viewModel.openDialog(ActiveDialog.STATS) },
            onOpenSettings = { viewModel.openDialog(ActiveDialog.SETTINGS) },
          )

          if (g.mode == GameMode.BOT_DUEL && uiState.duelState != null) {
            BotDuelHeaderBar(
              duel = uiState.duelState,
              config = g.config,
              playerSafeRevealed = g.safeRevealedCount,
              onFinishNow = viewModel::finishDuelNow,
            )
          } else if (g.mode == GameMode.TERRITORY && uiState.territoryState != null) {
            TerritoryHudBar(
              territory = uiState.territoryState,
              tapToFlag = uiState.settings.tapToFlag,
              hintEnabled = hintEnabled,
              onToggleFlagMode = viewModel::toggleGestureScheme,
              onHint = viewModel::requestHint,
              onOpenGuide = { viewModel.openDialog(ActiveDialog.TERRITORY_GUIDE) },
            )
          } else if (g.mode == GameMode.DELVE && uiState.delveState != null) {
            DelveHudBar(
              delve = uiState.delveState,
              controlsEnabled = !g.isGameOver && g.phase != GamePhase.GENERATING,
              onUseScanner = viewModel::useDelveScanner,
              onToggleDrill = viewModel::toggleDelveDrill,
            )
          } else {
            ContextualModeBadge(
              mode = g.mode,
              livesRemaining = g.livesRemaining,
              maxLives = g.config.maxLives,
              wave = g.config.wave,
              modifier = Modifier.align(Alignment.CenterHorizontally),
            )
          }

          BoardStage(
            uiState = uiState,
            texture = texture,
            viewport = viewport,
            bannerEvent = visibleBannerEvent,
            showZoomControls = showZoomControls,
            onPressingChanged = { isBoardPressed = it },
            viewModel = viewModel,
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
          )

          if (g.mode == GameMode.TERRITORY && uiState.territoryState != null) {
            TerritoryBuildBar(
              territory = uiState.territoryState,
              onSelectBuilding = viewModel::selectTerritoryBuilding,
              modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
          } else {
            MinimalBottomBar(
              tapToFlag = uiState.settings.tapToFlag,
              hintEnabled = hintEnabled,
              onToggleGesture = viewModel::toggleGestureScheme,
              onHint = viewModel::requestHint,
              modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
          }
        }
      }
    }
  }

  // Adaptive Modal Dialogs & Live Bottom Sheet
  when (uiState.activeDialog) {
    ActiveDialog.NONE -> Unit
    ActiveDialog.MODES -> ModesDialog(
      currentMode = g.mode,
      currentDifficulty = g.difficulty,
      currentCustom = uiState.settings.customConfig,
      currentBotDifficulty = uiState.settings.duelBotDifficulty,
      currentTerritoryBotCount = uiState.settings.territoryBotCount,
      onStartMode = { mode, diff, custom, botDiff, tBots ->
        viewModel.startNewGame(
          mode = mode,
          difficulty = diff,
          custom = custom,
          wave = 1,
          botDifficulty = botDiff,
          territoryBotCount = tBots,
        )
      },
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.TEXTURES -> TexturePickerSheet(
      activeTexture = uiState.settings.textureId,
      onSelectTexture = viewModel::selectTexture,
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.STATS -> StatsDialog(
      stats = uiState.stats,
      bestWave = uiState.bestWave,
      bestDuelScore = uiState.bestDuelScore,
      territoryWins = uiState.territoryWins,
      territoryBestDominance = uiState.territoryBestDominance,
      delveBestFloor = uiState.delveBestFloor,
      onRequestClear = viewModel::requestClearStats,
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.SETTINGS -> SettingsDialog(
      settings = uiState.settings,
      updateNotice = uiState.updateNotice,
      onToggleGestureScheme = viewModel::toggleGestureScheme,
      onSelectHoldDelay = viewModel::setHoldDelayMs,
      onToggleSmartAutoFlag = viewModel::toggleSmartAutoFlag,
      onToggleQuestionMark = viewModel::toggleQuestionMark,
      onToggleHaptics = viewModel::toggleHaptics,
      onToggleSound = viewModel::toggleSound,
      onToggleChord = viewModel::toggleChord,
      onSelectExplosionFx = viewModel::setExplosionFxLevel,
      onToggleScreenShake = viewModel::toggleScreenShake,
      onToggleAutoCheckUpdates = viewModel::toggleAutoCheckUpdates,
      onCheckUpdateNow = { viewModel.checkForUpdates(manual = true) },
      onSelectLanguage = viewModel::setLanguage,
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.CONFIRM_RESTART -> ConfirmActionDialog(
      title = str(R.string.confirm_restart_title),
      message = str(R.string.confirm_restart_desc),
      confirmLabel = str(R.string.action_new_game),
      destructive = false,
      onConfirm = viewModel::confirmRestart,
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.CONFIRM_RESET_STATS -> ConfirmActionDialog(
      title = str(R.string.confirm_reset_stats_title),
      message = str(R.string.confirm_reset_stats_desc),
      confirmLabel = str(R.string.action_confirm),
      destructive = true,
      onConfirm = viewModel::confirmClearStats,
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.RESULT_SUMMARY -> if (g.mode == GameMode.BOT_DUEL && uiState.duelState != null) {
      BotDuelResultDialog(
        duel = uiState.duelState,
        playerSafeRevealed = g.safeRevealedCount,
        totalSafe = g.config.totalSafeCells,
        bestDuelScore = uiState.bestDuelScore,
        isNewRecord = g.isNewRecord,
        onPlayAgain = { viewModel.requestRestart(requireConfirmIfActive = false) },
        onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
        onDismiss = viewModel::dismissDialog,
      )
    } else if (g.mode == GameMode.TERRITORY && uiState.territoryState != null) {
      TerritoryResultDialog(
        territory = uiState.territoryState,
        territoryWins = uiState.territoryWins,
        bestDominance = uiState.territoryBestDominance,
        onPlayAgain = { viewModel.requestRestart(requireConfirmIfActive = false) },
        onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
        onDismiss = viewModel::dismissDialog,
      )
    } else {
      ResultSummaryDialog(
        game = g,
        bestWave = uiState.bestWave,
        onPlayAgain = { viewModel.requestRestart(requireConfirmIfActive = false) },
        onNextWave = viewModel::startNextWave,
        onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
        onDismiss = viewModel::dismissDialog,
      )
    }
    ActiveDialog.DELVE_SHOP -> {
      val delve = uiState.delveState
      if (delve != null) {
        DelveShopDialog(
          delve = delve,
          bestFloor = uiState.delveBestFloor,
          onBuyUpgrade = viewModel::buyDelveUpgrade,
          onDescend = viewModel::descendDelveFloor,
          onDismiss = viewModel::dismissDialog,
        )
      }
    }
    ActiveDialog.DELVE_SHOP -> {
      val delve = uiState.delveState
      if (delve != null) {
        DelveShopDialog(
          delve = delve,
          bestFloor = uiState.delveBestFloor,
          onBuyUpgrade = viewModel::buyDelveUpgrade,
          onDescend = viewModel::descendDelveFloor,
          onDismiss = viewModel::dismissDialog,
        )
      }
    }
    ActiveDialog.UPDATE_AVAILABLE -> {
      val info = uiState.availableUpdate
      if (info != null) {
        UpdateAvailableDialog(
          info = info,
          onDownload = { url ->
            runCatching {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
            viewModel.dismissDialog()
          },
          onDismiss = viewModel::dismissDialog,
        )
      }
    }
    ActiveDialog.TERRITORY_GUIDE -> TerritoryGuideDialog(
      onDismiss = viewModel::dismissDialog,
    )
  }
}

@Composable
private fun MinimalTopBar(
  minesRemaining: Int,
  timerSeconds: Int,
  isTimerWarning: Boolean,
  smileyMood: SmileyMood,
  texture: BoardTextureSpec,
  onResetClick: () -> Unit,
  onOpenModes: () -> Unit,
  onOpenTextures: () -> Unit,
  onOpenStats: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 52.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Symmetric left spacer so smiley sits dead-center
    Spacer(Modifier.width(48.dp))

    Box(
      modifier = Modifier.weight(1f),
      contentAlignment = Alignment.Center,
    ) {
      MonoCounter(
        value = minesRemaining,
        iconRole = ThemeIconRole.MINES,
        color = ShellTextPrimary,
        contentDescription = str(R.string.cd_mines_remaining, minesRemaining),
        testTag = "mine_counter",
      )
    }

    RetroSmileyButton(
      mood = smileyMood,
      texture = texture,
      contentDescription = str(R.string.cd_smiley_reset),
      onClick = onResetClick,
    )

    Box(
      modifier = Modifier.weight(1f),
      contentAlignment = Alignment.Center,
    ) {
      MonoCounter(
        value = timerSeconds,
        iconRole = ThemeIconRole.TIMER,
        color = if (isTimerWarning) ShellWarning else ShellTextPrimary,
        contentDescription = str(R.string.cd_timer, timerSeconds),
        testTag = "timer_counter",
      )
    }

    OverflowMenuButton(
      onOpenModes = onOpenModes,
      onOpenTextures = onOpenTextures,
      onOpenStats = onOpenStats,
      onOpenSettings = onOpenSettings,
    )
  }
}

@Composable
private fun LandscapeSideRail(
  minesRemaining: Int,
  timerSeconds: Int,
  isTimerWarning: Boolean,
  mode: GameMode,
  livesRemaining: Int,
  maxLives: Int,
  wave: Int,
  smileyMood: SmileyMood,
  texture: BoardTextureSpec,
  tapToFlag: Boolean,
  hintEnabled: Boolean,
  onResetClick: () -> Unit,
  onToggleGesture: () -> Unit,
  onHint: () -> Unit,
  onOpenModes: () -> Unit,
  onOpenTextures: () -> Unit,
  onOpenStats: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val gestureAccent = if (tapToFlag) ShellWarning else ShellAccent

  Column(
    modifier = Modifier
      .width(96.dp)
      .fillMaxHeight()
      .padding(vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    MonoCounter(
      value = minesRemaining,
      iconRole = ThemeIconRole.MINES,
      color = ShellTextPrimary,
      contentDescription = str(R.string.cd_mines_remaining, minesRemaining),
      testTag = "mine_counter",
    )

    RetroSmileyButton(
      mood = smileyMood,
      texture = texture,
      contentDescription = str(R.string.cd_smiley_reset),
      onClick = onResetClick,
    )

    MonoCounter(
      value = timerSeconds,
      iconRole = ThemeIconRole.TIMER,
      color = if (isTimerWarning) ShellWarning else ShellTextPrimary,
      contentDescription = str(R.string.cd_timer, timerSeconds),
      testTag = "timer_counter",
    )

    ContextualModeBadge(
      mode = mode,
      livesRemaining = livesRemaining,
      maxLives = maxLives,
      wave = wave,
    )

    Spacer(Modifier.weight(1f))

    IconButton(
      onClick = onHint,
      enabled = hintEnabled,
      modifier = Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(ShellSurface)
        .testTag("action_hint_button"),
    ) {
      ThemeIcon(
        role = ThemeIconRole.HINT,
        contentDescription = str(R.string.action_hint),
        tint = if (hintEnabled) ShellCyan else ShellTextSecondary,
        surfaceCutout = ShellSurface,
        modifier = Modifier.size(22.dp),
      )
    }

    IconButton(
      onClick = onToggleGesture,
      modifier = Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(gestureAccent.copy(alpha = 0.17f))
        .testTag("gesture_flip_pill"),
    ) {
      Icon(
        imageVector = if (tapToFlag) Icons.Rounded.Flag else Icons.Rounded.TouchApp,
        contentDescription = if (tapToFlag) {
          str(R.string.gesture_tap_flag)
        } else {
          str(R.string.gesture_tap_reveal)
        },
        tint = gestureAccent,
        modifier = Modifier.size(22.dp),
      )
    }

    OverflowMenuButton(
      onOpenModes = onOpenModes,
      onOpenTextures = onOpenTextures,
      onOpenStats = onOpenStats,
      onOpenSettings = onOpenSettings,
    )
  }
}

@Composable
private fun MonoCounter(
  value: Int,
  iconRole: ThemeIconRole,
  color: Color,
  contentDescription: String,
  testTag: String,
) {
  val formatted = remember(value) {
    val clamped = value.coerceIn(-99, 999)
    if (clamped < 0) "-${abs(clamped).toString().padStart(2, '0')}"
    else clamped.toString().padStart(3, '0')
  }
  Row(
    modifier = Modifier
      .testTag(testTag)
      .semantics { this.contentDescription = contentDescription },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    ThemeIcon(
      role = iconRole,
      contentDescription = null,
      tint = ShellTextSecondary,
      surfaceCutout = ShellBg,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = formatted,
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 21.sp,
      letterSpacing = 0.5.sp,
      color = color,
      maxLines = 1,
    )
  }
}

@Composable
private fun OverflowMenuButton(
  onOpenModes: () -> Unit,
  onOpenTextures: () -> Unit,
  onOpenStats: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    IconButton(
      onClick = { expanded = true },
      modifier = Modifier
        .size(48.dp)
        .testTag("header_menu_button"),
    ) {
      ThemeIcon(
        role = ThemeIconRole.MENU,
        contentDescription = str(R.string.cd_menu),
        tint = ShellTextPrimary,
        surfaceCutout = ShellBg,
        modifier = Modifier.size(24.dp),
      )
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      shape = RoundedCornerShape(16.dp),
      containerColor = ShellSurface2,
    ) {
      DropdownMenuItem(
        text = { Text(str(R.string.action_modes), color = ShellTextPrimary) },
        leadingIcon = {
          ThemeIcon(
            role = ThemeIconRole.MODES,
            contentDescription = null,
            tint = ShellTextSecondary,
            surfaceCutout = ShellSurface2,
            modifier = Modifier.size(22.dp),
          )
        },
        onClick = {
          expanded = false
          onOpenModes()
        },
        modifier = Modifier.testTag("header_modes_button"),
      )
      DropdownMenuItem(
        text = { Text(str(R.string.action_textures), color = ShellTextPrimary) },
        leadingIcon = {
          ThemeIcon(
            role = ThemeIconRole.TEXTURE,
            contentDescription = null,
            tint = ShellTextSecondary,
            surfaceCutout = ShellSurface2,
            modifier = Modifier.size(22.dp),
          )
        },
        onClick = {
          expanded = false
          onOpenTextures()
        },
        modifier = Modifier.testTag("header_textures_button"),
      )
      DropdownMenuItem(
        text = { Text(str(R.string.action_stats), color = ShellTextPrimary) },
        leadingIcon = {
          ThemeIcon(
            role = ThemeIconRole.STATS,
            contentDescription = null,
            tint = ShellTextSecondary,
            surfaceCutout = ShellSurface2,
            modifier = Modifier.size(22.dp),
          )
        },
        onClick = {
          expanded = false
          onOpenStats()
        },
        modifier = Modifier.testTag("header_stats_button"),
      )
      DropdownMenuItem(
        text = { Text(str(R.string.action_settings), color = ShellTextPrimary) },
        leadingIcon = {
          ThemeIcon(
            role = ThemeIconRole.SETTINGS,
            contentDescription = null,
            tint = ShellTextSecondary,
            surfaceCutout = ShellSurface2,
            modifier = Modifier.size(22.dp),
          )
        },
        onClick = {
          expanded = false
          onOpenSettings()
        },
        modifier = Modifier.testTag("header_settings_button"),
      )
    }
  }
}

@Composable
private fun ContextualModeBadge(
  mode: GameMode,
  livesRemaining: Int,
  maxLives: Int,
  wave: Int,
  modifier: Modifier = Modifier,
) {
  when (mode) {
    GameMode.LIVES -> {
      val livesCd = str(R.string.cd_lives_remaining, livesRemaining)
      Row(
        modifier = modifier
          .semantics { contentDescription = livesCd },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        for (i in 0 until maxLives) {
          val active = i < livesRemaining
          Icon(
            imageVector = if (active) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = null,
            tint = if (active) ShellDanger else ShellTextMuted,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
    GameMode.ENDLESS -> {
      Text(
        text = str(R.string.status_wave_label, wave),
        style = MaterialTheme.typography.labelMedium,
        color = ShellAccent,
        maxLines = 1,
        modifier = modifier
          .clip(CircleShape)
          .background(ShellSurface)
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }
    GameMode.HEX -> {
      Text(
        text = str(R.string.badge_hex_mode),
        style = MaterialTheme.typography.labelMedium,
        color = ShellCyan,
        maxLines = 1,
        modifier = modifier
          .clip(CircleShape)
          .background(ShellSurface)
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }
    GameMode.MULTI_MINE -> {
      Text(
        text = str(R.string.badge_multi_mine_mode),
        style = MaterialTheme.typography.labelMedium,
        color = ShellWarning,
        maxLines = 1,
        modifier = modifier
          .clip(CircleShape)
          .background(ShellSurface)
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }
    GameMode.LIAR -> {
      Text(
        text = str(R.string.badge_liar_mode),
        style = MaterialTheme.typography.labelMedium,
        color = ShellWarning,
        maxLines = 1,
        modifier = modifier
          .clip(CircleShape)
          .background(ShellSurface)
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }
    GameMode.KNIGHT -> {
      Text(
        text = str(R.string.badge_knight_mode),
        style = MaterialTheme.typography.labelMedium,
        color = ShellCyan,
        maxLines = 1,
        modifier = modifier
          .clip(CircleShape)
          .background(ShellSurface)
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }
    GameMode.SEISMIC -> {
      Text(
        text = str(R.string.badge_seismic_mode, livesRemaining, maxLives),
        style = MaterialTheme.typography.labelMedium,
        color = if (livesRemaining <= 1) ShellDanger else ShellWarning,
        maxLines = 1,
        modifier = modifier
          .clip(CircleShape)
          .background(ShellSurface)
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }
    else -> Unit
  }
}

@Composable
private fun BoardStage(
  uiState: GameUiState,
  texture: BoardTextureSpec,
  viewport: BoardViewportController,
  bannerEvent: StatusEvent?,
  showZoomControls: Boolean,
  onPressingChanged: (Boolean) -> Unit,
  viewModel: MinesweeperViewModel,
  modifier: Modifier = Modifier,
) {
  val g = uiState.game
  val outerShape = RoundedCornerShape(16.dp)

  val pillInfo: Pair<String, Color>? = when {
    g.phase == GamePhase.GENERATING -> str(R.string.status_generating) to ShellAccent
    bannerEvent is StatusEvent.ShieldHit -> str(R.string.status_hit_shield) to ShellWarning
    bannerEvent is StatusEvent.AutoFlagged -> str(R.string.status_auto_flagged, bannerEvent.count) to ShellWarning
    bannerEvent is StatusEvent.TerritoryCollapse && bannerEvent.factionId == FactionIds.PLAYER ->
      str(R.string.territory_collapse_you, bannerEvent.lostTiles, bannerEvent.lostBuildings) to ShellDanger
    bannerEvent is StatusEvent.TerritoryCollapse ->
      str(R.string.territory_collapse_bot, bannerEvent.factionId, bannerEvent.lostTiles, bannerEvent.lostBuildings) to ShellWarning
    bannerEvent is StatusEvent.TerritoryNotEnoughRes ->
      str(R.string.territory_not_enough_res) to ShellWarning
    bannerEvent is StatusEvent.TerritoryClusterRisk ->
      str(R.string.territory_cluster_risk) to ShellWarning
    bannerEvent is StatusEvent.TerritoryRadarFound ->
      str(R.string.territory_radar_found) to ShellCyan
    bannerEvent is StatusEvent.SeismicQuake ->
      str(R.string.status_seismic_quake, bannerEvent.changedClues, bannerEvent.relocated) to ShellWarning
    bannerEvent is StatusEvent.DelveScannerSafe ->
      str(R.string.status_delve_scanner_safe) to ShellAccent
    bannerEvent is StatusEvent.DelveScannerMine ->
      str(R.string.status_delve_scanner_mine) to ShellWarning
    bannerEvent is StatusEvent.DelveDrillArmed ->
      str(R.string.status_delve_drill_armed) to ShellCyan
    bannerEvent is StatusEvent.DelveDrillUsed ->
      str(R.string.status_delve_drill_used, bannerEvent.flagged) to ShellAccent
    bannerEvent is StatusEvent.HintFound && bannerEvent.kind == HintKind.SAFE ->
      str(R.string.status_hint_safe) to ShellCyan
    bannerEvent is StatusEvent.HintFound && bannerEvent.kind == HintKind.MINE ->
      str(R.string.status_hint_mine) to ShellWarning
    bannerEvent is StatusEvent.HintNone -> str(R.string.status_hint_none) to ShellTextPrimary
    else -> null
  }

  BoxWithConstraints(modifier = modifier) {
    val density = LocalDensity.current
    val availW = with(density) { maxWidth.toPx() }
    val availH = with(density) { maxHeight.toPx() }
    val pad = with(density) { 4.dp.toPx() }
    val minTile = with(density) { 20.dp.toPx() }
    val rows = g.config.rows
    val cols = g.config.cols
    val isHex = g.mode == GameMode.HEX
    val tile = if (isHex) {
      HexLayout.fitHexWidth(availW - 2 * pad, availH - 2 * pad, rows, cols, minTile)
    } else {
      max(min((availW - 2 * pad) / cols, (availH - 2 * pad) / rows), minTile)
    }
    val wrappedH = if (isHex) {
      HexLayout.totalHeight(rows, tile) + 2 * pad
    } else {
      rows * tile + 2 * pad
    }
    // Zoomed or taller than the stage: use the whole stage. Otherwise hug the board and centre it.
    val frameModifier = if (viewport.scale > 1.01f || wrappedH >= availH) {
      Modifier.fillMaxSize()
    } else {
      Modifier
        .fillMaxWidth()
        .height(with(density) { wrappedH.toDp() })
        .align(Alignment.Center)
    }
    val shakeOffset by rememberExplosionShakeOffset(
      event = uiState.explosionEvent,
      fxLevel = uiState.settings.explosionFxLevel,
      shakeEnabled = uiState.settings.screenShakeEnabled,
    )
    // Single 16dp frame with one subtle border — no nested frames
    Box(
      modifier = frameModifier
        .graphicsLayer {
          translationX = shakeOffset.x
          translationY = shakeOffset.y
        }
        .clip(outerShape)
        .background(texture.frameBg)
        .border(1.dp, texture.frameHighlight.copy(alpha = 0.72f), outerShape)
        .padding(4.dp),
    ) {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val innerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val innerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val baseTilePx = if (isHex) {
          HexLayout.fitHexWidth(innerW, innerH, rows, cols, minTile)
        } else {
          max(min(innerW / cols, innerH / rows), minTile)
        }
        val bw = if (isHex) HexLayout.totalWidth(cols, baseTilePx * viewport.scale) else cols * baseTilePx * viewport.scale
        val bh = if (isHex) HexLayout.totalHeight(rows, baseTilePx * viewport.scale) else rows * baseTilePx * viewport.scale
        val origin = Offset(
          x = (innerW - bw) * 0.5f + viewport.offsetX,
          y = (innerH - bh) * 0.5f + viewport.offsetY,
        )

        MinesweeperBoardView(
          state = g,
          texture = texture,
          viewport = viewport,
          holdDelayMs = uiState.settings.holdDelayMs,
          tapToFlag = uiState.settings.tapToFlag,
          boardContentDescription = str(R.string.cd_board, g.config.cols, g.config.rows),
          onTapCell = viewModel::onTapCell,
          onLongPressCell = viewModel::onLongPressCell,
          onPressingChanged = onPressingChanged,
          modifier = Modifier.fillMaxSize(),
          territoryState = uiState.territoryState,
          seismicState = uiState.seismicState,
          delveDrillArmed = g.mode == GameMode.DELVE && (uiState.delveState?.drillArmed == true),
        )

        ExplosionOverlay(
          event = uiState.explosionEvent,
          fxLevel = uiState.settings.explosionFxLevel,
          boardOrigin = origin,
          tileSizePx = baseTilePx * viewport.scale,
          modifier = Modifier.fillMaxSize(),
          isHex = isHex,
        )
      }
    }

    // Transient floating pill overlay at top-center of board
    AnimatedVisibility(
      visible = pillInfo != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .padding(top = 12.dp, start = 16.dp, end = 16.dp),
    ) {
      val text = pillInfo?.first.orEmpty()
      val tint = pillInfo?.second ?: ShellCyan
      Row(
        modifier = Modifier
          .clip(CircleShape)
          .background(ShellBg.copy(alpha = 0.92f))
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (g.phase == GamePhase.GENERATING) {
          CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            color = tint,
            strokeWidth = 2.dp,
          )
        }
        Text(
          text = text,
          style = MaterialTheme.typography.labelMedium,
          color = tint,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Floating zoom stack at bottom-right — hidden until zoomed in or large board
    AnimatedVisibility(
      visible = showZoomControls,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 10.dp, bottom = 10.dp),
    ) {
      Column(
        modifier = Modifier
          .clip(RoundedCornerShape(24.dp))
          .background(ShellBg.copy(alpha = 0.80f)),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        IconButton(
          onClick = { viewport.zoomBy(1.25f) },
          modifier = Modifier.testTag("action_zoom_in_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.ZoomIn,
            contentDescription = str(R.string.action_zoom_in),
            tint = ShellTextPrimary,
            modifier = Modifier.size(20.dp),
          )
        }
        IconButton(
          onClick = { viewport.zoomBy(0.8f) },
          enabled = viewport.scale > 1.05f,
          modifier = Modifier.testTag("action_zoom_out_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.ZoomOut,
            contentDescription = str(R.string.action_zoom_out),
            tint = if (viewport.scale > 1.05f) ShellTextPrimary else ShellTextMuted,
            modifier = Modifier.size(20.dp),
          )
        }
        IconButton(
          onClick = { viewport.reset() },
          modifier = Modifier.testTag("action_fit_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.CenterFocusStrong,
            contentDescription = str(R.string.action_fit),
            tint = ShellTextPrimary,
            modifier = Modifier.size(19.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun MinimalBottomBar(
  tapToFlag: Boolean,
  hintEnabled: Boolean,
  onToggleGesture: () -> Unit,
  onHint: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accentColor = if (tapToFlag) ShellWarning else ShellAccent

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(bottom = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .clip(CircleShape)
        .background(accentColor.copy(alpha = 0.24f))
        .clickable(onClick = onToggleGesture)
        .testTag("gesture_flip_pill")
        .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = if (tapToFlag) Icons.Rounded.Flag else Icons.Rounded.TouchApp,
        contentDescription = str(R.string.gesture_flip_hint),
        tint = accentColor,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text = if (tapToFlag) str(R.string.gesture_tap_flag) else str(R.string.gesture_tap_reveal),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = accentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    IconButton(
      onClick = onHint,
      enabled = hintEnabled,
      modifier = Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(ShellSurface)
        .testTag("action_hint_button"),
    ) {
      ThemeIcon(
        role = ThemeIconRole.HINT,
        contentDescription = str(R.string.action_hint),
        tint = if (hintEnabled) ShellCyan else ShellTextSecondary,
        surfaceCutout = ShellSurface,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}
