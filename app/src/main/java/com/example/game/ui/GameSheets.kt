package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.game.data.AppSettings
import com.example.game.data.GamePreferencesRepository
import com.example.game.data.ModeStats
import com.example.game.model.BoardPresetProvider
import com.example.game.model.CustomBoardConfig
import com.example.game.model.Difficulty
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameState
import com.example.game.texture.BoardTextureId
import com.example.game.texture.BoardTextures
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShellAccent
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
import kotlin.math.roundToInt

@Composable
fun AdaptiveGameDialog(
  title: String,
  onDismiss: () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 24.dp)
        .widthIn(max = 520.dp)
        .heightIn(max = 680.dp)
        .border(1.dp, ShellBorder, RoundedCornerShape(20.dp)),
      shape = RoundedCornerShape(20.dp),
      color = ShellSurface,
      tonalElevation = 0.dp,
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = ShellTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("dialog_close_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = str(R.string.action_close),
              tint = ShellTextSecondary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        HorizontalDivider(color = ShellBorder, thickness = 1.dp)
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
          content = content,
        )
      }
    }
  }
}

private fun modeIcon(mode: GameMode): ImageVector = when (mode) {
  GameMode.CLASSIC -> Icons.Outlined.GridOn
  GameMode.NO_GUESS -> Icons.Outlined.Psychology
  GameMode.TIMED -> Icons.Outlined.Timer
  GameMode.FOG -> Icons.Outlined.VisibilityOff
  GameMode.LIVES -> Icons.Outlined.FavoriteBorder
  GameMode.ENDLESS -> Icons.Outlined.AllInclusive
}

@Composable
fun ModesDialog(
  currentMode: GameMode,
  currentDifficulty: Difficulty,
  currentCustom: CustomBoardConfig,
  onStartMode: (GameMode, Difficulty, CustomBoardConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedMode by remember { mutableStateOf(currentMode) }
  var selectedDiff by remember { mutableStateOf(currentDifficulty) }
  var customRows by remember { mutableIntStateOf(currentCustom.rows) }
  var customCols by remember { mutableIntStateOf(currentCustom.cols) }
  val maxCustomMines = ((customRows * customCols) - 9).coerceAtLeast(1)
  var customMines by remember { mutableIntStateOf(currentCustom.mines.coerceIn(1, maxCustomMines)) }
  val safeMines = customMines.coerceIn(1, maxCustomMines)

  AdaptiveGameDialog(
    title = str(R.string.action_modes),
    onDismiss = onDismiss,
  ) {
    GameMode.entries.forEach { mode ->
      val selected = mode == selectedMode
      val bg = if (selected) ShellSelected else ShellSurface2
      val border = if (selected) ShellAccent else ShellBorder
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 4.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(bg)
          .border(1.dp, border, RoundedCornerShape(14.dp))
          .clickable { selectedMode = mode }
          .testTag("mode_item_${mode.name.lowercase()}")
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ShellAccent.copy(alpha = 0.16f) else ShellSurface),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = modeIcon(mode),
            contentDescription = null,
            tint = if (selected) ShellAccent else ShellTextSecondary,
            modifier = Modifier.size(20.dp),
          )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = str(mode.titleRes()),
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) ShellAccent else ShellTextPrimary,
          )
          Text(
            text = str(mode.descRes()),
            style = MaterialTheme.typography.bodySmall,
            color = ShellTextSecondary,
          )
        }
        if (selected) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = ShellAccent,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }

    if (selectedMode != GameMode.ENDLESS) {
      Spacer(Modifier.height(12.dp))
      val diffOptions = if (selectedMode == GameMode.CLASSIC) {
        listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD, Difficulty.CUSTOM)
      } else {
        listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)
      }
      if (selectedDiff !in diffOptions) selectedDiff = Difficulty.EASY

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        diffOptions.chunked(2).forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowItems.forEach { diff ->
              val isSel = selectedDiff == diff
              val preset = if (diff == Difficulty.CUSTOM) {
                CustomBoardConfig(customRows, customCols, safeMines).sanitized().let {
                  BoardPresetProvider.configFor(selectedMode, diff, it)
                }
              } else {
                BoardPresetProvider.configFor(selectedMode, diff)
              }
              val meta = if (preset.timeLimitSeconds != null) {
                str(R.string.diff_board_meta_time, preset.cols, preset.rows, preset.mines, preset.timeLimitSeconds)
              } else {
                str(R.string.diff_board_meta, preset.cols, preset.rows, preset.mines)
              }
              Column(
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 56.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(if (isSel) ShellSelected else ShellSurface2)
                  .border(1.dp, if (isSel) ShellAccent else ShellBorder, RoundedCornerShape(12.dp))
                  .clickable { selectedDiff = diff }
                  .testTag("diff_item_${diff.name.lowercase()}")
                  .padding(horizontal = 12.dp, vertical = 10.dp),
              ) {
                Text(
                  text = str(diff.titleRes()),
                  style = MaterialTheme.typography.labelLarge,
                  color = if (isSel) ShellAccent else ShellTextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = meta,
                  style = MaterialTheme.typography.labelSmall,
                  color = ShellTextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
          }
        }
      }

      if (selectedMode == GameMode.CLASSIC && selectedDiff == Difficulty.CUSTOM) {
        Spacer(Modifier.height(12.dp))
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ShellSurface2)
            .border(1.dp, ShellBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
          Text(
            text = str(R.string.custom_width, customCols),
            style = MaterialTheme.typography.labelMedium,
            color = ShellTextPrimary,
          )
          Slider(
            value = customCols.toFloat(),
            onValueChange = {
              customCols = it.roundToInt()
              val nextMax = (customRows * customCols - 9).coerceAtLeast(1)
              if (customMines > nextMax) customMines = nextMax
            },
            valueRange = 6f..30f,
            colors = SliderDefaults.colors(
              thumbColor = ShellAccent,
              activeTrackColor = ShellAccent,
              inactiveTrackColor = ShellBorder,
            ),
          )
          Text(
            text = str(R.string.custom_height, customRows),
            style = MaterialTheme.typography.labelMedium,
            color = ShellTextPrimary,
          )
          Slider(
            value = customRows.toFloat(),
            onValueChange = {
              customRows = it.roundToInt()
              val nextMax = (customRows * customCols - 9).coerceAtLeast(1)
              if (customMines > nextMax) customMines = nextMax
            },
            valueRange = 6f..30f,
            colors = SliderDefaults.colors(
              thumbColor = ShellAccent,
              activeTrackColor = ShellAccent,
              inactiveTrackColor = ShellBorder,
            ),
          )
          val densityPct = ((safeMines.toFloat() / (customRows * customCols).coerceAtLeast(1)) * 100f).roundToInt()
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = str(R.string.custom_mines, safeMines),
              style = MaterialTheme.typography.labelMedium,
              color = ShellTextPrimary,
            )
            Text(
              text = str(R.string.custom_density, densityPct),
              style = MaterialTheme.typography.labelSmall,
              color = ShellCyan,
            )
          }
          Slider(
            value = safeMines.toFloat(),
            onValueChange = { customMines = it.roundToInt().coerceIn(1, maxCustomMines) },
            valueRange = 1f..maxCustomMines.coerceAtLeast(2).toFloat(),
            colors = SliderDefaults.colors(
              thumbColor = ShellCyan,
              activeTrackColor = ShellCyan,
              inactiveTrackColor = ShellBorder,
            ),
          )
        }
      }
    }

    Spacer(Modifier.height(16.dp))
    Button(
      onClick = {
        val nextDiff = if (selectedMode == GameMode.ENDLESS) Difficulty.EASY else selectedDiff
        val nextCustom = CustomBoardConfig(customRows, customCols, safeMines).sanitized()
        onStartMode(selectedMode, nextDiff, nextCustom)
      },
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("start_mode_button"),
      shape = RoundedCornerShape(14.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = ShellAccent,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
    ) {
      Text(
        text = str(R.string.action_start_game),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun TexturesDialog(
  activeTexture: BoardTextureId,
  onSelectTexture: (BoardTextureId) -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = str(R.string.action_textures),
    onDismiss = onDismiss,
  ) {
    BoardTextures.all.forEach { spec ->
      val selected = spec.id == activeTexture
      val title = str(spec.id.titleRes)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 5.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(if (selected) ShellSelected else ShellSurface2)
          .border(1.5.dp, if (selected) ShellAccent else ShellBorder, RoundedCornerShape(14.dp))
          .clickable { onSelectTexture(spec.id) }
          .testTag("texture_item_${spec.id.storageKey}")
          .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BoardTexturePreview(
          texture = spec,
          contentDescription = str(R.string.cd_texture_preview, title),
          previewSize = 74.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              color = if (selected) ShellAccent else ShellTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (selected) {
              Text(
                text = str(R.string.texture_active_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                  .clip(RoundedCornerShape(6.dp))
                  .background(ShellAccent)
                  .padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = str(spec.id.descRes),
            style = MaterialTheme.typography.bodySmall,
            color = ShellTextSecondary,
          )
        }
      }
    }
    Spacer(Modifier.height(10.dp))
    OutlinedButton(
      onClick = onDismiss,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("texture_done_button"),
      shape = RoundedCornerShape(14.dp),
    ) {
      Text(text = str(R.string.action_close), color = ShellTextPrimary)
    }
  }
}

@Composable
fun StatsDialog(
  stats: Map<String, ModeStats>,
  bestWave: Int,
  onRequestClear: () -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = str(R.string.action_stats),
    onDismiss = onDismiss,
  ) {
    if (stats.isEmpty() && bestWave == 0) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
          imageVector = Icons.Rounded.EmojiEvents,
          contentDescription = null,
          tint = ShellTextMuted,
          modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
          text = str(R.string.stats_empty),
          style = MaterialTheme.typography.bodyLarge,
          color = ShellTextSecondary,
          textAlign = TextAlign.Center,
        )
      }
    } else {
      if (bestWave > 0) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ShellSelected)
            .border(1.dp, ShellAccent, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = str(GameMode.ENDLESS.titleRes()),
              style = MaterialTheme.typography.titleSmall,
              color = ShellAccent,
            )
            Text(
              text = str(R.string.stats_best_wave),
              style = MaterialTheme.typography.bodySmall,
              color = ShellTextSecondary,
            )
          }
          Text(
            text = str(R.string.stats_wave_value, bestWave),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = ShellAccent,
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }

      GameMode.entries.filter { it != GameMode.ENDLESS }.forEach { mode ->
        val modeEntries = listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)
          .mapNotNull { diff -> stats[GamePreferencesRepository.statKey(mode, diff)] }
        if (modeEntries.isNotEmpty()) {
          Text(
            text = str(mode.titleRes()),
            style = MaterialTheme.typography.titleSmall,
            color = ShellCyan,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
          )
          modeEntries.forEach { entry ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ShellSurface2)
                .border(1.dp, ShellBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1.2f)) {
                Text(
                  text = str(entry.difficulty.titleRes()),
                  style = MaterialTheme.typography.labelLarge,
                  color = ShellTextPrimary,
                )
                Text(
                  text = "${str(R.string.stats_won)} ${entry.won}/${entry.played} (${entry.winRatePercent}%)",
                  style = MaterialTheme.typography.bodySmall,
                  color = ShellTextSecondary,
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(
                  text = str(R.string.stats_best_time),
                  style = MaterialTheme.typography.labelSmall,
                  color = ShellTextMuted,
                )
                Text(
                  text = entry.bestSeconds?.let { str(R.string.stats_seconds, it) }
                    ?: str(R.string.stats_dash),
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.Bold,
                  color = if (entry.bestSeconds != null) ShellAccent else ShellTextMuted,
                  style = MaterialTheme.typography.titleMedium,
                )
              }
            }
          }
        }
      }

      Spacer(Modifier.height(14.dp))
      OutlinedButton(
        onClick = onRequestClear,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("clear_stats_button"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ShellDanger),
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(text = str(R.string.action_reset_stats))
      }
    }
  }
}

@Composable
fun SettingsDialog(
  settings: AppSettings,
  onToggleGestureScheme: () -> Unit,
  onSelectHoldDelay: (Int) -> Unit,
  onToggleSmartAutoFlag: () -> Unit,
  onToggleQuestionMark: () -> Unit,
  onToggleHaptics: () -> Unit,
  onToggleSound: () -> Unit,
  onToggleChord: () -> Unit,
  onSelectLanguage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = str(R.string.action_settings),
    onDismiss = onDismiss,
  ) {
    Text(
      text = str(R.string.setting_gesture_scheme),
      style = MaterialTheme.typography.labelLarge,
      color = ShellTextPrimary,
      modifier = Modifier.padding(bottom = 8.dp),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ChoiceChipButton(
        label = str(R.string.gesture_tap_reveal),
        selected = !settings.tapToFlag,
        testTag = "gesture_tap_reveal_button",
        onClick = { if (settings.tapToFlag) onToggleGestureScheme() },
        modifier = Modifier.weight(1f),
      )
      ChoiceChipButton(
        label = str(R.string.gesture_tap_flag),
        selected = settings.tapToFlag,
        testTag = "gesture_tap_flag_button",
        onClick = { if (!settings.tapToFlag) onToggleGestureScheme() },
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(Modifier.height(10.dp))
    Text(
      text = str(R.string.setting_hold_speed),
      style = MaterialTheme.typography.labelLarge,
      color = ShellTextPrimary,
      modifier = Modifier.padding(bottom = 8.dp),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val presets = listOf(
        220 to str(R.string.hold_fast),
        300 to str(R.string.hold_medium),
        420 to str(R.string.hold_standard),
      )
      presets.forEach { (ms, label) ->
        ChoiceChipButton(
          label = "$label (${ms}ms)",
          selected = settings.holdDelayMs == ms,
          testTag = "hold_speed_$ms",
          onClick = { onSelectHoldDelay(ms) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    Spacer(Modifier.height(10.dp))
    SettingToggleRow(
      title = str(R.string.setting_smart_auto_flag),
      subtitle = str(R.string.setting_smart_auto_flag_desc),
      checked = settings.smartAutoFlag,
      testTag = "toggle_smart_auto_flag",
      onToggle = onToggleSmartAutoFlag,
    )
    SettingToggleRow(
      title = str(R.string.setting_question_mark),
      subtitle = str(R.string.setting_question_mark_desc),
      checked = settings.questionMarkEnabled,
      testTag = "toggle_question_mark",
      onToggle = onToggleQuestionMark,
    )
    SettingToggleRow(
      title = str(R.string.setting_chord),
      subtitle = str(R.string.setting_chord_desc),
      checked = settings.chordEnabled,
      testTag = "toggle_chord",
      onToggle = onToggleChord,
    )
    SettingToggleRow(
      title = str(R.string.setting_haptics),
      subtitle = str(R.string.setting_haptics_desc),
      checked = settings.hapticsEnabled,
      testTag = "toggle_haptics",
      onToggle = onToggleHaptics,
    )
    SettingToggleRow(
      title = str(R.string.setting_sound),
      subtitle = str(R.string.setting_sound_desc),
      checked = settings.soundEnabled,
      testTag = "toggle_sound",
      onToggle = onToggleSound,
    )

    Spacer(Modifier.height(10.dp))
    Text(
      text = str(R.string.setting_language),
      style = MaterialTheme.typography.labelLarge,
      color = ShellTextPrimary,
      modifier = Modifier.padding(bottom = 8.dp),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      ChoiceChipButton(
        label = str(R.string.lang_vi),
        selected = settings.languageCode == "vi",
        testTag = "lang_vi_button",
        onClick = { onSelectLanguage("vi") },
        modifier = Modifier.weight(1f),
      )
      ChoiceChipButton(
        label = str(R.string.lang_en),
        selected = settings.languageCode == "en",
        testTag = "lang_en_button",
        onClick = { onSelectLanguage("en") },
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun ChoiceChipButton(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (selected) ShellSelected else ShellSurface2)
      .border(1.5.dp, if (selected) ShellAccent else ShellBorder, RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .testTag(testTag)
      .padding(horizontal = 8.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) ShellAccent else ShellTextPrimary,
      maxLines = 2,
      textAlign = TextAlign.Center,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onToggle: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(ShellSurface2)
      .border(1.dp, ShellBorder, RoundedCornerShape(14.dp))
      .clickable(onClick = onToggle)
      .testTag(testTag)
      .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = ShellTextPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = ShellTextSecondary,
      )
    }
    Spacer(Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = { onToggle() },
      colors = SwitchDefaults.colors(
        checkedThumbColor = ShellSurface,
        checkedTrackColor = ShellAccent,
        uncheckedThumbColor = ShellTextSecondary,
        uncheckedTrackColor = ShellSurface,
        uncheckedBorderColor = ShellBorder,
      ),
    )
  }
}

@Composable
private fun LanguageChip(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (selected) ShellSelected else ShellSurface2)
      .border(1.5.dp, if (selected) ShellAccent else ShellBorder, RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = if (selected) ShellAccent else ShellTextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun ConfirmActionDialog(
  title: String,
  message: String,
  confirmLabel: String,
  destructive: Boolean,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = title,
    onDismiss = onDismiss,
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyLarge,
      color = ShellTextSecondary,
    )
    Spacer(Modifier.height(18.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(
        onClick = onDismiss,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("confirm_cancel_button"),
        shape = RoundedCornerShape(12.dp),
      ) {
        Text(text = str(R.string.action_cancel), color = ShellTextPrimary)
      }
      Button(
        onClick = onConfirm,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("confirm_ok_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = if (destructive) ShellDanger else ShellAccent,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
      ) {
        Text(
          text = confirmLabel,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
fun ResultSummaryDialog(
  game: GameState,
  bestWave: Int,
  onPlayAgain: () -> Unit,
  onNextWave: () -> Unit,
  onOpenModes: () -> Unit,
  onDismiss: () -> Unit,
) {
  val won = game.phase == GamePhase.WON
  val timedOut = game.phase == GamePhase.LOST_TIME
  val accentColor = when {
    won -> ShellAccent
    timedOut -> ShellWarning
    else -> ShellDanger
  }
  val title = when {
    won -> str(R.string.status_won)
    timedOut -> str(R.string.status_lost_time)
    else -> str(R.string.status_lost_mine)
  }
  val icon = when {
    won -> Icons.Rounded.EmojiEvents
    timedOut -> Icons.Rounded.Schedule
    else -> Icons.Rounded.ErrorOutline
  }

  AdaptiveGameDialog(
    title = title,
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.16f))
          .border(1.5.dp, accentColor, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(34.dp),
        )
      }

      if (game.isNewRecord) {
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ShellSelected)
            .border(1.dp, ShellAccent, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = ShellAccent,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = str(R.string.status_new_record),
            style = MaterialTheme.typography.labelMedium,
            color = ShellAccent,
          )
        }
      }

      Spacer(Modifier.height(12.dp))
      val summary = when {
        won && game.mode == GameMode.ENDLESS -> str(
          R.string.status_wave_summary,
          game.config.wave,
          game.config.cols,
          game.config.rows,
          game.config.mines,
        )
        won -> str(R.string.status_victory_summary, game.elapsedSeconds)
        else -> str(R.string.status_loss_summary, game.safeRevealedCount, game.config.totalSafeCells)
      }
      Text(
        text = summary,
        style = MaterialTheme.typography.titleMedium,
        color = ShellTextPrimary,
        textAlign = TextAlign.Center,
      )
      if (game.mode == GameMode.ENDLESS && bestWave > 0) {
        Spacer(Modifier.height(4.dp))
        Text(
          text = str(R.string.status_wave_record, bestWave),
          style = MaterialTheme.typography.bodySmall,
          color = ShellTextSecondary,
        )
      }

      Spacer(Modifier.height(18.dp))
      if (won && game.mode == GameMode.ENDLESS) {
        Button(
          onClick = onNextWave,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("result_next_wave_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ShellAccent,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        ) {
          Text(text = str(R.string.action_next_wave), fontWeight = FontWeight.Bold)
        }
      } else {
        Button(
          onClick = onPlayAgain,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("result_play_again_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ShellAccent,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        ) {
          Text(text = str(R.string.action_new_game), fontWeight = FontWeight.Bold)
        }
      }
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onOpenModes,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("result_modes_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text(text = str(R.string.action_modes), color = ShellTextPrimary)
        }
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("result_inspect_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text(text = str(R.string.action_close), color = ShellTextPrimary)
        }
      }
    }
  }
}
