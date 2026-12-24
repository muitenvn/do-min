package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flaky
import androidx.compose.material.icons.rounded.Hardware
import androidx.compose.material.icons.rounded.Hexagon
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.game.engine.BotDifficulty
import com.example.game.model.BoardPresetProvider
import com.example.game.model.CustomBoardConfig
import com.example.game.model.Difficulty
import com.example.game.model.ExplosionFxLevel
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameState
import com.example.game.texture.BoardTextureId
import com.example.game.texture.BoardTextures
import com.example.game.viewmodel.UpdateNotice
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShellAccent
import com.example.ui.theme.ShellAccentDark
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
        .border(1.dp, ShellBorder, RoundedCornerShape(24.dp)),
      shape = RoundedCornerShape(24.dp),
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
  GameMode.BOT_DUEL -> Icons.Rounded.SmartToy
  GameMode.TERRITORY -> Icons.Rounded.Public
  GameMode.HEX -> Icons.Rounded.Hexagon
  GameMode.MULTI_MINE -> Icons.Rounded.Layers
  GameMode.LIAR -> Icons.Rounded.Flaky
  GameMode.KNIGHT -> Icons.Rounded.AltRoute
  GameMode.SEISMIC -> Icons.Rounded.Vibration
  GameMode.DELVE -> Icons.Rounded.Hardware
}

@Composable
fun ModesDialog(
  currentMode: GameMode,
  currentDifficulty: Difficulty,
  currentCustom: CustomBoardConfig,
  currentBotDifficulty: BotDifficulty,
  currentTerritoryBotCount: Int,
  onStartMode: (GameMode, Difficulty, CustomBoardConfig, BotDifficulty, Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedMode by remember { mutableStateOf(currentMode) }
  var selectedDiff by remember { mutableStateOf(currentDifficulty) }
  var selectedBotDiff by remember { mutableStateOf(currentBotDifficulty) }
  var selectedTerritoryBots by remember { mutableIntStateOf(currentTerritoryBotCount.coerceIn(1, 3)) }
  var customRows by remember { mutableIntStateOf(currentCustom.rows) }
  var customCols by remember { mutableIntStateOf(currentCustom.cols) }
  val maxCustomMines = ((customRows * customCols) - 9).coerceAtLeast(1)
  var customMines by remember { mutableIntStateOf(currentCustom.mines.coerceIn(1, maxCustomMines)) }
  val safeMines = customMines.coerceIn(1, maxCustomMines)

  AdaptiveGameDialog(
    title = str(R.string.action_modes),
    onDismiss = onDismiss,
  ) {
    // Grouped mode sections for scalable readability across upcoming stages
    val modeGroups = listOf(
      str(R.string.mode_group_classic_logic) to listOf(
        GameMode.CLASSIC,
        GameMode.NO_GUESS,
        GameMode.FOG,
        GameMode.HEX,
        GameMode.MULTI_MINE,
      ),
      str(R.string.mode_group_rule_bending) to listOf(
        GameMode.LIAR,
        GameMode.KNIGHT,
      ),
      str(R.string.mode_group_challenge) to listOf(GameMode.TIMED, GameMode.LIVES, GameMode.ENDLESS),
      str(R.string.mode_group_versus) to listOf(GameMode.BOT_DUEL, GameMode.TERRITORY),
      str(R.string.mode_group_exclusive) to listOf(GameMode.SEISMIC, GameMode.DELVE),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      modeGroups.forEachIndexed { groupIdx, (groupTitle, items) ->
        SettingSectionLabel(groupTitle, first = groupIdx == 0)
        items.chunked(2).forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowItems.forEach { mode ->
              val selected = mode == selectedMode
              val shape = RoundedCornerShape(14.dp)
              Row(
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 52.dp)
                  .clip(shape)
                  .background(if (selected) ShellSelected else ShellSurface2)
                  .then(
                    if (selected) Modifier.border(1.5.dp, ShellAccent, shape) else Modifier
                  )
                  .clickable { selectedMode = mode }
                  .testTag("mode_item_${mode.name.lowercase()}")
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = modeIcon(mode),
                  contentDescription = null,
                  tint = if (selected) ShellAccent else ShellTextSecondary,
                  modifier = Modifier.size(19.dp),
                )
                Text(
                  text = str(mode.titleRes()).substringBefore(" ("),
                  style = MaterialTheme.typography.labelLarge,
                  color = if (selected) ShellAccent else ShellTextPrimary,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
              }
            }
            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
          }
        }
      }
      Text(
        text = str(R.string.mode_roadmap_note),
        style = MaterialTheme.typography.bodySmall,
        color = ShellTextMuted,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
      )
    }

    // Single description line for the currently selected mode
    Text(
      text = str(selectedMode.descRes()),
      style = MaterialTheme.typography.bodySmall,
      color = ShellTextSecondary,
      modifier = Modifier.padding(top = 10.dp, bottom = 14.dp, start = 4.dp, end = 4.dp),
    )

    if (selectedMode != GameMode.ENDLESS && selectedMode != GameMode.DELVE) {
      val baseDiffs = listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)
      val allowCustom = selectedMode == GameMode.CLASSIC
      if (!allowCustom && selectedDiff == Difficulty.CUSTOM) {
        selectedDiff = Difficulty.EASY
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 3-column difficulty row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          baseDiffs.forEach { diff ->
            val isSel = selectedDiff == diff
            val preset = BoardPresetProvider.configFor(selectedMode, diff)
            val meta = if (preset.timeLimitSeconds != null) {
              str(R.string.diff_board_meta_time, preset.cols, preset.rows, preset.mines, preset.timeLimitSeconds)
            } else {
              str(R.string.diff_board_meta, preset.cols, preset.rows, preset.mines)
            }
            val shape = RoundedCornerShape(14.dp)
            Column(
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 60.dp)
                .clip(shape)
                .background(if (isSel) ShellSelected else ShellSurface2)
                .then(
                  if (isSel) Modifier.border(1.5.dp, ShellAccent, shape) else Modifier
                )
                .clickable { selectedDiff = diff }
                .testTag("diff_item_${diff.name.lowercase()}")
                .padding(horizontal = 6.dp, vertical = 10.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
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
                textAlign = TextAlign.Center,
                maxLines = 3,
              )
            }
          }
        }

        // Classic-only Custom difficulty toggle row
        if (allowCustom) {
          val isCustom = selectedDiff == Difficulty.CUSTOM
          val customPreset = BoardPresetProvider.configFor(
            selectedMode,
            Difficulty.CUSTOM,
            CustomBoardConfig(customRows, customCols, safeMines).sanitized(),
          )
          val shape = RoundedCornerShape(14.dp)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(shape)
              .background(if (isCustom) ShellSelected else ShellSurface2)
              .then(
                if (isCustom) Modifier.border(1.5.dp, ShellAccent, shape) else Modifier
              )
              .clickable { selectedDiff = Difficulty.CUSTOM }
              .testTag("diff_item_custom")
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = str(Difficulty.CUSTOM.titleRes()),
              style = MaterialTheme.typography.labelLarge,
              color = if (isCustom) ShellAccent else ShellTextPrimary,
            )
            Text(
              text = str(R.string.diff_board_meta, customPreset.cols, customPreset.rows, customPreset.mines),
              style = MaterialTheme.typography.labelSmall,
              color = ShellTextSecondary,
            )
          }
        }
      }

      if (allowCustom && selectedDiff == Difficulty.CUSTOM) {
        Spacer(Modifier.height(10.dp))
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ShellSurface2)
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

    if (selectedMode == GameMode.BOT_DUEL || selectedMode == GameMode.TERRITORY) {
      SettingSectionLabel(str(R.string.duel_bot_difficulty))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        BotDifficulty.entries.forEach { bDiff ->
          ChoiceChipButton(
            label = str(bDiff.titleRes()),
            selected = selectedBotDiff == bDiff,
            testTag = "bot_diff_${bDiff.storageKey}",
            onClick = { selectedBotDiff = bDiff },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    if (selectedMode == GameMode.TERRITORY) {
      SettingSectionLabel(str(R.string.territory_bot_count))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(1, 2, 3).forEach { count ->
          ChoiceChipButton(
            label = str(R.string.territory_bot_n, count),
            selected = selectedTerritoryBots == count,
            testTag = "territory_bots_$count",
            onClick = { selectedTerritoryBots = count },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    Spacer(Modifier.height(16.dp))
    Button(
      onClick = {
        val nextDiff = if (selectedMode == GameMode.ENDLESS) Difficulty.EASY else selectedDiff
        val nextCustom = CustomBoardConfig(customRows, customCols, safeMines).sanitized()
        onStartMode(selectedMode, nextDiff, nextCustom, selectedBotDiff, selectedTerritoryBots)
      },
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .testTag("start_mode_button"),
      shape = CircleShape,
      colors = ButtonDefaults.buttonColors(
        containerColor = ShellAccent,
        contentColor = ShellAccentDark,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TexturePickerSheet(
  activeTexture: BoardTextureId,
  onSelectTexture: (BoardTextureId) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    scrimColor = Color.Transparent,
    containerColor = ShellSurface,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    dragHandle = {
      Box(
        modifier = Modifier
          .padding(top = 10.dp, bottom = 8.dp)
          .size(width = 32.dp, height = 4.dp)
          .clip(CircleShape)
          .background(ShellTextMuted),
      )
    },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(bottom = 18.dp),
    ) {
      Text(
        text = str(R.string.action_textures),
        style = MaterialTheme.typography.titleMedium,
        color = ShellTextPrimary,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
      )
      Spacer(Modifier.height(8.dp))
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(BoardTextures.all, key = { it.id.storageKey }) { spec ->
          val selected = spec.id == activeTexture
          val title = str(spec.id.titleRes)
          val shape = RoundedCornerShape(16.dp)
          Column(
            modifier = Modifier
              .width(96.dp)
              .clip(shape)
              .background(if (selected) ShellSelected else ShellSurface2)
              .then(
                if (selected) Modifier.border(2.dp, ShellAccent, shape) else Modifier
              )
              .clickable { onSelectTexture(spec.id) }
              .testTag("texture_item_${spec.id.storageKey}")
              .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            BoardTexturePreview(
              texture = spec,
              contentDescription = str(R.string.cd_texture_preview, title),
              previewSize = 80.dp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = title,
              style = MaterialTheme.typography.labelSmall,
              color = if (selected) ShellAccent else ShellTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
      Spacer(Modifier.height(10.dp))
      Text(
        text = str(activeTexture.descRes),
        style = MaterialTheme.typography.bodySmall,
        color = ShellTextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
    }
  }
}

@Composable
fun StatsDialog(
  stats: Map<String, ModeStats>,
  bestWave: Int,
  bestDuelScore: Int,
  territoryWins: Int,
  territoryBestDominance: Int,
  delveBestFloor: Int,
  onRequestClear: () -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = str(R.string.action_stats),
    onDismiss = onDismiss,
  ) {
    if (stats.isEmpty() && bestWave == 0 && bestDuelScore == 0 && territoryBestDominance == 0 && territoryWins == 0 && delveBestFloor == 0) {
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
      if (bestDuelScore > 0) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ShellSurface2)
            .padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = str(GameMode.BOT_DUEL.titleRes()),
              style = MaterialTheme.typography.titleSmall,
              color = ShellCyan,
            )
            Text(
              text = str(R.string.stats_best_duel_score),
              style = MaterialTheme.typography.bodySmall,
              color = ShellTextSecondary,
            )
          }
          Text(
            text = bestDuelScore.toString(),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = ShellCyan,
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
      if (territoryWins > 0 || territoryBestDominance > 0) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ShellSurface2)
            .padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = str(R.string.stats_territory_wins),
              style = MaterialTheme.typography.titleSmall,
              color = ShellAccent,
            )
            Text(
              text = str(R.string.territory_stats_summary, territoryWins, territoryBestDominance),
              style = MaterialTheme.typography.bodySmall,
              color = ShellTextSecondary,
            )
          }
          Text(
            text = territoryBestDominance.toString(),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = ShellAccent,
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }

      if (delveBestFloor > 0) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ShellSurface2)
            .padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = str(GameMode.DELVE.titleRes()),
              style = MaterialTheme.typography.titleSmall,
              color = ShellWarning,
            )
            Text(
              text = str(R.string.stats_delve_best_floor),
              style = MaterialTheme.typography.bodySmall,
              color = ShellTextSecondary,
            )
          }
          Text(
            text = str(R.string.delve_floor_short, delveBestFloor),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = ShellWarning,
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }

      GameMode.entries.filter {
        it != GameMode.ENDLESS && it != GameMode.BOT_DUEL && it != GameMode.TERRITORY && it != GameMode.DELVE
      }.forEach { mode ->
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
      Button(
        onClick = onRequestClear,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("clear_stats_button"),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
          containerColor = ShellDanger.copy(alpha = 0.14f),
          contentColor = ShellDanger,
        ),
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
  updateNotice: UpdateNotice,
  onToggleGestureScheme: () -> Unit,
  onSelectHoldDelay: (Int) -> Unit,
  onToggleSmartAutoFlag: () -> Unit,
  onToggleQuestionMark: () -> Unit,
  onToggleHaptics: () -> Unit,
  onToggleSound: () -> Unit,
  onToggleChord: () -> Unit,
  onSelectExplosionFx: (ExplosionFxLevel) -> Unit,
  onToggleScreenShake: () -> Unit,
  onToggleAutoCheckUpdates: () -> Unit,
  onCheckUpdateNow: () -> Unit,
  onSelectLanguage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = str(R.string.action_settings),
    onDismiss = onDismiss,
  ) {
    SettingSectionLabel(str(R.string.setting_language), first = true)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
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

    SettingSectionLabel(str(R.string.setting_gesture_scheme))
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

    SettingSectionLabel(str(R.string.setting_hold_speed))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      listOf(
        220 to str(R.string.hold_fast),
        300 to str(R.string.hold_medium),
        420 to str(R.string.hold_standard),
      ).forEach { (ms, label) ->
        ChoiceChipButton(
          label = "$label\n${ms}ms",
          selected = settings.holdDelayMs == ms,
          testTag = "hold_speed_$ms",
          onClick = { onSelectHoldDelay(ms) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    SettingSectionLabel(str(R.string.setting_explosion_fx))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      listOf(
        ExplosionFxLevel.OFF to str(R.string.fx_off),
        ExplosionFxLevel.LIGHT to str(R.string.fx_light),
        ExplosionFxLevel.FULL to str(R.string.fx_full),
      ).forEach { (level, label) ->
        ChoiceChipButton(
          label = label,
          selected = settings.explosionFxLevel == level,
          testTag = "explosion_fx_${level.storageKey}",
          onClick = { onSelectExplosionFx(level) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    Spacer(Modifier.height(16.dp))
    // One grouped surface for all switches: no per-row frames.
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(ShellSurface2)
        .padding(vertical = 4.dp),
    ) {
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
      SettingToggleRow(
        title = str(R.string.setting_screen_shake),
        subtitle = str(R.string.setting_screen_shake_desc),
        checked = settings.screenShakeEnabled,
        testTag = "toggle_screen_shake",
        onToggle = onToggleScreenShake,
      )
      SettingToggleRow(
        title = str(R.string.setting_auto_check_updates),
        subtitle = str(R.string.setting_auto_check_updates_desc),
        checked = settings.autoCheckUpdates,
        testTag = "toggle_auto_check_updates",
        onToggle = onToggleAutoCheckUpdates,
      )
    }

    Spacer(Modifier.height(12.dp))
    Button(
      onClick = onCheckUpdateNow,
      enabled = updateNotice !is UpdateNotice.Checking,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("check_update_button"),
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = ShellSelected,
        contentColor = ShellAccent,
      ),
    ) {
      Text(
        text = when (updateNotice) {
          UpdateNotice.Checking -> str(R.string.update_checking)
          is UpdateNotice.UpToDate -> str(R.string.update_up_to_date, updateNotice.version)
          UpdateNotice.Failed -> str(R.string.update_check_failed)
          UpdateNotice.None -> str(R.string.action_check_update)
        },
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SettingSectionLabel(text: String, first: Boolean = false) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = ShellTextSecondary,
    modifier = Modifier.padding(top = if (first) 0.dp else 16.dp, bottom = 8.dp, start = 2.dp),
  )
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
      .then(if (selected) Modifier.border(1.5.dp, ShellAccent, RoundedCornerShape(12.dp)) else Modifier)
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
      .clickable(onClick = onToggle)
      .testTag(testTag)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = ShellTextPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = ShellTextSecondary,
        maxLines = 2,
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
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("confirm_cancel_button"),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
          containerColor = ShellSurface2,
          contentColor = ShellTextPrimary,
        ),
      ) {
        Text(text = str(R.string.action_cancel))
      }
      Button(
        onClick = onConfirm,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("confirm_ok_button"),
        shape = CircleShape,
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
          .background(accentColor.copy(alpha = 0.18f)),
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
            .padding(horizontal = 12.dp, vertical = 5.dp),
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
        else -> {
          val actualSafe = game.cells.count { !it.isMine }.takeIf { it > 0 } ?: game.config.totalSafeCells
          str(R.string.status_loss_summary, game.safeRevealedCount, actualSafe)
        }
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
      if (game.mode == GameMode.LIAR) {
        val liarCount = game.cells.count { !it.isMine && it.isLiarClue }
        Spacer(Modifier.height(4.dp))
        Text(
          text = str(R.string.status_liar_summary, liarCount),
          style = MaterialTheme.typography.bodySmall,
          color = ShellWarning,
          textAlign = TextAlign.Center,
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
          shape = CircleShape,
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
          shape = CircleShape,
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
        Button(
          onClick = onOpenModes,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("result_modes_button"),
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(
            containerColor = ShellSurface2,
            contentColor = ShellTextPrimary,
          ),
        ) {
          Text(text = str(R.string.action_modes))
        }
        Button(
          onClick = onDismiss,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("result_inspect_button"),
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(
            containerColor = ShellSurface2,
            contentColor = ShellTextPrimary,
          ),
        ) {
          Text(text = str(R.string.action_close))
        }
      }
    }
  }
}
