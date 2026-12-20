package com.example.game.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.HintKind
import com.example.game.model.StatusEvent
import com.example.game.model.ToolMode
import com.example.game.texture.BoardTextureId
import com.example.game.texture.BoardTextureSpec
import com.example.game.texture.BoardTextures
import com.example.game.viewmodel.ActiveDialog
import com.example.game.viewmodel.GameUiState
import com.example.game.viewmodel.HapticPulse
import com.example.game.viewmodel.MinesweeperViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShellAccent
import com.example.ui.theme.ShellBg
import com.example.ui.theme.ShellBorder
import com.example.ui.theme.ShellCyan
import com.example.ui.theme.ShellDanger
import com.example.ui.theme.ShellSelected
import com.example.ui.theme.ShellSurface
import com.example.ui.theme.ShellSurface2
import com.example.ui.theme.ShellTextMuted
import com.example.ui.theme.ShellTextPrimary
import com.example.ui.theme.ShellTextSecondary
import com.example.ui.theme.ShellWarning
import kotlinx.coroutines.delay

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

  // Transient status banner for hints / shield hits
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

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = ShellBg,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      val isWide = maxWidth >= 700.dp

      if (isWide) {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            BoardFrameContainer(
              uiState = uiState,
              texture = texture,
              viewport = viewport,
              isBoardPressed = isBoardPressed,
              onPressingChanged = { isBoardPressed = it },
              viewModel = viewModel,
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            )
          }
          Column(
            modifier = Modifier
              .widthIn(min = 260.dp, max = 300.dp)
              .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TopHeaderBar(
              textureTitle = str(uiState.settings.textureId.titleRes),
              onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
              onOpenTextures = { viewModel.openDialog(ActiveDialog.TEXTURES) },
              onOpenStats = { viewModel.openDialog(ActiveDialog.STATS) },
              onOpenSettings = { viewModel.openDialog(ActiveDialog.SETTINGS) },
            )
            ModeStatusStrip(
              uiState = uiState,
              bannerEvent = visibleBannerEvent,
              onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
            )
            // Quick Texture Switcher Panel for wide tablets/foldables
            Text(
              text = str(R.string.action_textures),
              style = MaterialTheme.typography.labelMedium,
              color = ShellTextSecondary,
              modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )
            QuickTextureRow(
              activeId = uiState.settings.textureId,
              onSelect = viewModel::selectTexture,
            )
            Spacer(Modifier.weight(1f))
            BottomControlDeck(
              tapToFlag = uiState.settings.tapToFlag,
              hintEnabled = uiState.game.firstClickDone && !uiState.game.isGameOver,
              canZoomOut = viewport.scale > 1.05f,
              onToggleGesture = viewModel::toggleGestureScheme,
              onHint = viewModel::requestHint,
              onZoomOut = { viewport.zoomBy(0.8f) },
              onZoomIn = { viewport.zoomBy(1.25f) },
              onFit = { viewport.reset() },
            )
          }
        }
      } else {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TopHeaderBar(
            textureTitle = str(uiState.settings.textureId.titleRes),
            onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
            onOpenTextures = { viewModel.openDialog(ActiveDialog.TEXTURES) },
            onOpenStats = { viewModel.openDialog(ActiveDialog.STATS) },
            onOpenSettings = { viewModel.openDialog(ActiveDialog.SETTINGS) },
          )

          ModeStatusStrip(
            uiState = uiState,
            bannerEvent = visibleBannerEvent,
            onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
          )

          BoardFrameContainer(
            uiState = uiState,
            texture = texture,
            viewport = viewport,
            isBoardPressed = isBoardPressed,
            onPressingChanged = { isBoardPressed = it },
            viewModel = viewModel,
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
          )

          BottomControlDeck(
            tapToFlag = uiState.settings.tapToFlag,
            hintEnabled = uiState.game.firstClickDone && !uiState.game.isGameOver,
            canZoomOut = viewport.scale > 1.05f,
            onToggleGesture = viewModel::toggleGestureScheme,
            onHint = viewModel::requestHint,
            onZoomOut = { viewport.zoomBy(0.8f) },
            onZoomIn = { viewport.zoomBy(1.25f) },
            onFit = { viewport.reset() },
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
          )
        }
      }
    }
  }

  // Adaptive Modal Dialogs
  when (uiState.activeDialog) {
    ActiveDialog.NONE -> Unit
    ActiveDialog.MODES -> ModesDialog(
      currentMode = uiState.game.mode,
      currentDifficulty = uiState.game.difficulty,
      currentCustom = uiState.settings.customConfig,
      onStartMode = { mode, diff, custom ->
        viewModel.startNewGame(mode, diff, custom, wave = 1)
      },
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.TEXTURES -> TexturesDialog(
      activeTexture = uiState.settings.textureId,
      onSelectTexture = viewModel::selectTexture,
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.STATS -> StatsDialog(
      stats = uiState.stats,
      bestWave = uiState.bestWave,
      onRequestClear = viewModel::requestClearStats,
      onDismiss = viewModel::dismissDialog,
    )
    ActiveDialog.SETTINGS -> SettingsDialog(
      settings = uiState.settings,
      onToggleGestureScheme = viewModel::toggleGestureScheme,
      onSelectHoldDelay = viewModel::setHoldDelayMs,
      onToggleSmartAutoFlag = viewModel::toggleSmartAutoFlag,
      onToggleQuestionMark = viewModel::toggleQuestionMark,
      onToggleHaptics = viewModel::toggleHaptics,
      onToggleSound = viewModel::toggleSound,
      onToggleChord = viewModel::toggleChord,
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
    ActiveDialog.RESULT_SUMMARY -> ResultSummaryDialog(
      game = uiState.game,
      bestWave = uiState.bestWave,
      onPlayAgain = { viewModel.requestRestart(requireConfirmIfActive = false) },
      onNextWave = viewModel::startNextWave,
      onOpenModes = { viewModel.openDialog(ActiveDialog.MODES) },
      onDismiss = viewModel::dismissDialog,
    )
  }
}

@Composable
private fun TopHeaderBar(
  textureTitle: String,
  onOpenModes: () -> Unit,
  onOpenTextures: () -> Unit,
  onOpenStats: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = str(R.string.app_name),
        style = MaterialTheme.typography.titleLarge,
        color = ShellTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = textureTitle,
        style = MaterialTheme.typography.labelSmall,
        color = ShellAccent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    IconButton(
      onClick = onOpenModes,
      modifier = Modifier.testTag("header_modes_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.GridView,
        contentDescription = str(R.string.action_modes),
        tint = ShellTextPrimary,
        modifier = Modifier.size(22.dp),
      )
    }
    IconButton(
      onClick = onOpenTextures,
      modifier = Modifier.testTag("header_textures_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Palette,
        contentDescription = str(R.string.action_textures),
        tint = ShellAccent,
        modifier = Modifier.size(22.dp),
      )
    }
    IconButton(
      onClick = onOpenStats,
      modifier = Modifier.testTag("header_stats_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.EmojiEvents,
        contentDescription = str(R.string.action_stats),
        tint = ShellTextSecondary,
        modifier = Modifier.size(22.dp),
      )
    }
    IconButton(
      onClick = onOpenSettings,
      modifier = Modifier.testTag("header_settings_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Settings,
        contentDescription = str(R.string.action_settings),
        tint = ShellTextSecondary,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun ModeStatusStrip(
  uiState: GameUiState,
  bannerEvent: StatusEvent?,
  onOpenModes: () -> Unit,
) {
  val g = uiState.game
  val modeLabel = if (g.mode == GameMode.ENDLESS) {
    "${str(g.mode.titleRes())} • ${str(R.string.status_wave_label, g.config.wave)}"
  } else {
    "${str(g.mode.titleRes())} • ${str(g.difficulty.titleRes())}"
  }

  val statusText = when {
    g.phase == GamePhase.GENERATING -> str(R.string.status_generating)
    bannerEvent is StatusEvent.ShieldHit -> str(R.string.status_hit_shield)
    bannerEvent is StatusEvent.AutoFlagged -> str(R.string.status_auto_flagged, bannerEvent.count)
    bannerEvent is StatusEvent.HintFound && bannerEvent.kind == HintKind.SAFE -> str(R.string.status_hint_safe)
    bannerEvent is StatusEvent.HintFound && bannerEvent.kind == HintKind.MINE -> str(R.string.status_hint_mine)
    bannerEvent is StatusEvent.HintNone -> str(R.string.status_hint_none)
    g.phase == GamePhase.WON -> str(R.string.status_won)
    g.phase == GamePhase.LOST_MINE -> str(R.string.status_lost_mine)
    g.phase == GamePhase.LOST_TIME -> str(R.string.status_lost_time)
    g.phase == GamePhase.READY -> str(R.string.status_ready)
    g.mode == GameMode.NO_GUESS && g.noGuessVerified -> str(R.string.status_no_guess_verified)
    else -> str(R.string.diff_board_meta, g.config.cols, g.config.rows, g.config.mines)
  }

  val statusColor = when {
    bannerEvent is StatusEvent.ShieldHit || bannerEvent is StatusEvent.AutoFlagged || g.phase == GamePhase.LOST_TIME -> ShellWarning
    g.phase == GamePhase.LOST_MINE -> ShellDanger
    g.phase == GamePhase.WON || (g.mode == GameMode.NO_GUESS && g.noGuessVerified) -> ShellAccent
    bannerEvent is StatusEvent.HintFound -> ShellCyan
    else -> ShellTextSecondary
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(ShellSurface)
      .border(1.dp, ShellBorder, RoundedCornerShape(12.dp))
      .clickable(onClick = onOpenModes)
      .testTag("mode_status_strip")
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = modeLabel,
        style = MaterialTheme.typography.titleSmall,
        color = ShellTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = statusText,
        style = MaterialTheme.typography.bodySmall,
        color = statusColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (g.mode == GameMode.LIVES) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        for (i in 0 until g.config.maxLives) {
          val active = i < g.livesRemaining
          Icon(
            imageVector = if (active) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = str(R.string.cd_lives_remaining, g.livesRemaining),
            tint = if (active) ShellDanger else ShellTextMuted,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    } else if (g.phase == GamePhase.GENERATING) {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        color = ShellAccent,
        strokeWidth = 2.dp,
      )
    } else {
      Text(
        text = "${g.config.cols}×${g.config.rows}",
        fontFamily = JetBrainsMonoFontFamily,
        style = MaterialTheme.typography.labelSmall,
        color = ShellTextSecondary,
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(ShellSurface2)
          .padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }
  }
}

@Composable
private fun BoardFrameContainer(
  uiState: GameUiState,
  texture: BoardTextureSpec,
  viewport: BoardViewportController,
  isBoardPressed: Boolean,
  onPressingChanged: (Boolean) -> Unit,
  viewModel: MinesweeperViewModel,
  modifier: Modifier = Modifier,
) {
  val g = uiState.game
  val timerValue = if (g.mode == GameMode.TIMED) g.remainingSeconds else g.elapsedSeconds
  val outerShape = if (texture.isRetroBevel) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp)

  Box(
    modifier = modifier
      .clip(outerShape)
      .background(texture.frameBg)
      .then(
        if (texture.isRetroBevel) {
          Modifier.drawBehind {
            val t = 3.dp.toPx()
            val topPath = Path().apply {
              moveTo(0f, 0f)
              lineTo(size.width, 0f)
              lineTo(size.width - t, t)
              lineTo(t, t)
              lineTo(t, size.height - t)
              lineTo(0f, size.height)
              close()
            }
            val botPath = Path().apply {
              moveTo(size.width, 0f)
              lineTo(size.width, size.height)
              lineTo(0f, size.height)
              lineTo(t, size.height - t)
              lineTo(size.width - t, size.height - t)
              lineTo(size.width - t, t)
              close()
            }
            drawPath(topPath, texture.frameHighlight)
            drawPath(botPath, texture.frameShadow)
          }
        } else {
          Modifier.border(1.5.dp, texture.frameHighlight, outerShape)
        }
      )
      .padding(8.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BoardStatusBar(
        minesRemaining = g.minesRemaining,
        timerSeconds = timerValue,
        phase = g.phase,
        isBoardPressed = isBoardPressed,
        texture = texture,
        minesCd = str(R.string.cd_mines_remaining, g.minesRemaining),
        timerCd = str(R.string.cd_timer, timerValue),
        resetCd = str(R.string.cd_smiley_reset),
        onResetClick = { viewModel.requestRestart(requireConfirmIfActive = true) },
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
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun BottomControlDeck(
  tapToFlag: Boolean,
  hintEnabled: Boolean,
  canZoomOut: Boolean,
  onToggleGesture: () -> Unit,
  onHint: () -> Unit,
  onZoomOut: () -> Unit,
  onZoomIn: () -> Unit,
  onFit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accentColor = if (tapToFlag) ShellWarning else ShellAccent
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(ShellSurface)
      .border(1.dp, ShellBorder, RoundedCornerShape(14.dp))
      .padding(horizontal = 6.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // 1-tap Gesture Mode Pill (Tap: Open / Hold: Flag <-> Tap: Flag / Hold: Open)
    Row(
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(ShellSelected)
        .border(1.dp, accentColor, RoundedCornerShape(10.dp))
        .clickable(onClick = onToggleGesture)
        .testTag("gesture_flip_pill")
        .padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = if (tapToFlag) Icons.Rounded.Flag else Icons.Rounded.TouchApp,
        contentDescription = str(R.string.gesture_flip_hint),
        tint = accentColor,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(
        text = if (tapToFlag) str(R.string.gesture_tap_flag) else str(R.string.gesture_tap_reveal),
        style = MaterialTheme.typography.labelMedium,
        color = accentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    IconButton(
      onClick = onHint,
      enabled = hintEnabled,
      modifier = Modifier.testTag("action_hint_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Lightbulb,
        contentDescription = str(R.string.action_hint),
        tint = if (hintEnabled) ShellCyan else ShellTextMuted,
        modifier = Modifier.size(22.dp),
      )
    }
    IconButton(
      onClick = onZoomOut,
      enabled = canZoomOut,
      modifier = Modifier.testTag("action_zoom_out_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.ZoomOut,
        contentDescription = str(R.string.action_zoom_out),
        tint = if (canZoomOut) ShellTextPrimary else ShellTextMuted,
        modifier = Modifier.size(22.dp),
      )
    }
    IconButton(
      onClick = onZoomIn,
      modifier = Modifier.testTag("action_zoom_in_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.ZoomIn,
        contentDescription = str(R.string.action_zoom_in),
        tint = ShellTextPrimary,
        modifier = Modifier.size(22.dp),
      )
    }
    IconButton(
      onClick = onFit,
      modifier = Modifier.testTag("action_fit_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.CenterFocusStrong,
        contentDescription = str(R.string.action_fit),
        tint = ShellTextSecondary,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun QuickTextureRow(
  activeId: BoardTextureId,
  onSelect: (BoardTextureId) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    BoardTextures.all.chunked(3).forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        rowItems.forEach { spec ->
          val isSel = spec.id == activeId
          Column(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .background(if (isSel) ShellSelected else ShellSurface)
              .border(1.5.dp, if (isSel) ShellAccent else ShellBorder, RoundedCornerShape(10.dp))
              .clickable { onSelect(spec.id) }
              .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            BoardTexturePreview(
              texture = spec,
              contentDescription = str(R.string.cd_texture_preview, str(spec.id.titleRes)),
              previewSize = 44.dp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = str(spec.id.titleRes),
              style = MaterialTheme.typography.labelSmall,
              color = if (isSel) ShellAccent else ShellTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
