package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Factory
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.BuildingType
import com.example.game.model.FactionIds
import com.example.game.model.FactionState
import com.example.game.model.TerritoryState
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
import java.util.Locale

/**
 * Distinct colorblind-friendly palette for factions across dark and light themes.
 */
fun territoryFactionColor(factionId: Int): Color = when (factionId) {
  FactionIds.PLAYER -> Color(0xFF1DB973)
  FactionIds.BOT_1 -> Color(0xFFE85D5A)
  FactionIds.BOT_2 -> Color(0xFFD99E1E)
  FactionIds.BOT_3 -> Color(0xFF28B5D8)
  else -> Color.Gray
}

@Composable
fun FactionShapeBadge(
  factionId: Int,
  modifier: Modifier = Modifier,
) {
  val color = territoryFactionColor(factionId)
  Canvas(modifier = modifier.size(10.dp)) {
    val w = size.width
    val h = size.height
    when (factionId) {
      FactionIds.PLAYER -> drawCircle(color = color, radius = w * 0.45f)
      FactionIds.BOT_1 -> {
        val p = Path().apply {
          moveTo(w * 0.5f, h * 0.08f)
          lineTo(w * 0.94f, h * 0.92f)
          lineTo(w * 0.06f, h * 0.92f)
          close()
        }
        drawPath(p, color = color)
      }
      FactionIds.BOT_2 -> drawRect(
        color = color,
        topLeft = Offset(w * 0.1f, h * 0.1f),
        size = Size(w * 0.8f, h * 0.8f),
      )
      else -> {
        val p = Path().apply {
          moveTo(w * 0.5f, h * 0.06f)
          lineTo(w * 0.94f, h * 0.5f)
          lineTo(w * 0.5f, h * 0.94f)
          lineTo(w * 0.06f, h * 0.5f)
          close()
        }
        drawPath(p, color = color)
      }
    }
  }
}

@Composable
fun TerritoryHudBar(
  territory: TerritoryState,
  tapToFlag: Boolean = false,
  hintEnabled: Boolean = true,
  onToggleFlagMode: (() -> Unit)? = null,
  onHint: (() -> Unit)? = null,
  onOpenGuide: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val player = territory.playerFaction
  val sortedLeaderId = territory.factions.maxByOrNull { it.displayDominance }?.id ?: FactionIds.PLAYER

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(ShellSurface)
      .border(1.dp, ShellBorder, RoundedCornerShape(14.dp))
      .padding(horizontal = 8.dp, vertical = 7.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      territory.factions.forEach { f ->
        val isLeader = f.id == sortedLeaderId && f.displayDominance > 0
        val label = if (f.isPlayer) str(R.string.territory_faction_you) else str(R.string.territory_faction_bot, f.id)
        val fColor = territoryFactionColor(f.id)
        Column(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (f.isPlayer) ShellSelected else ShellSurface2)
            .then(
              if (isLeader) Modifier.border(1.dp, fColor.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
              else Modifier
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FactionShapeBadge(f.id)
            Text(
              text = label,
              style = MaterialTheme.typography.labelSmall,
              color = if (f.isPlayer) ShellAccent else ShellTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = f.displayDominance.toString(),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = fColor,
            maxLines = 1,
          )
          Text(
            text = "${f.ownedCount}t",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = ShellTextMuted,
            maxLines = 1,
          )
        }
      }
    }

    if (player != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = str(R.string.territory_resources, player.displayResources, player.resourceRatePerSec),
          style = MaterialTheme.typography.labelSmall,
          fontFamily = JetBrainsMonoFontFamily,
          color = ShellCyan,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (player.factoryCount > 0) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(end = 2.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Radar,
              contentDescription = null,
              tint = ShellWarning,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = "×${player.factoryCount}",
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 11.sp,
              color = ShellWarning,
            )
          }
        }
        if (onToggleFlagMode != null) {
          IconButton(
            onClick = onToggleFlagMode,
            modifier = Modifier
              .clip(CircleShape)
              .background(if (tapToFlag) ShellSelected else Color.Transparent)
              .testTag("territory_flag_toggle_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Flag,
              contentDescription = str(R.string.action_flag),
              tint = if (tapToFlag) ShellDanger else ShellTextSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        if (onHint != null) {
          IconButton(
            onClick = onHint,
            enabled = hintEnabled,
            modifier = Modifier.testTag("territory_hint_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Lightbulb,
              contentDescription = str(R.string.action_hint),
              tint = if (hintEnabled) ShellWarning else ShellTextMuted,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        if (onOpenGuide != null) {
          IconButton(
            onClick = onOpenGuide,
            modifier = Modifier.testTag("territory_guide_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
              contentDescription = str(R.string.territory_guide_cd),
              tint = ShellCyan,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

private fun buildingIcon(type: BuildingType): ImageVector = when (type) {
  BuildingType.NONE -> Icons.Rounded.Explore
  BuildingType.HOUSE -> Icons.Rounded.Home
  BuildingType.INDUSTRY -> Icons.Rounded.PrecisionManufacturing
  BuildingType.FACTORY -> Icons.Rounded.Factory
}

@Composable
private fun buildingShortHint(type: BuildingType): String = when (type) {
  BuildingType.NONE -> ""
  BuildingType.HOUSE -> str(R.string.territory_bld_house_hint)
  BuildingType.INDUSTRY -> str(R.string.territory_bld_industry_hint)
  BuildingType.FACTORY -> str(R.string.territory_bld_factory_hint)
}

@Composable
fun TerritoryBuildBar(
  territory: TerritoryState,
  onSelectBuilding: (BuildingType) -> Unit,
  modifier: Modifier = Modifier,
) {
  val playerRes = territory.playerFaction?.displayResources ?: 0
  val selected = territory.selectedBuilding

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (selected != BuildingType.NONE) {
      Text(
        text = str(R.string.territory_build_hint, str(selected.titleRes()), selected.cost),
        style = MaterialTheme.typography.labelSmall,
        color = ShellAccent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      BuildingType.entries.forEach { bType ->
        val isSel = selected == bType
        val affordable = bType == BuildingType.NONE || playerRes >= bType.cost
        val shape = RoundedCornerShape(12.dp)
        val fgColor = when {
          isSel -> ShellAccent
          affordable -> ShellTextPrimary
          else -> ShellTextMuted
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(if (isSel) ShellSelected else ShellSurface)
            .then(
              if (isSel) Modifier.border(1.5.dp, ShellAccent, shape)
              else Modifier.border(1.dp, ShellBorder, shape)
            )
            .clickable { onSelectBuilding(bType) }
            .testTag("territory_build_${bType.name.lowercase()}")
            .padding(horizontal = 4.dp, vertical = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = buildingIcon(bType),
            contentDescription = str(bType.titleRes()),
            tint = fgColor,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = str(bType.titleRes()),
            style = MaterialTheme.typography.labelSmall,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (bType != BuildingType.NONE) {
            Text(
              text = "${bType.cost} • ${buildingShortHint(bType)}",
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 9.sp,
              color = if (affordable) ShellCyan else ShellTextMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
fun TerritoryResultDialog(
  territory: TerritoryState,
  territoryWins: Int,
  bestDominance: Int,
  onPlayAgain: () -> Unit,
  onOpenModes: () -> Unit,
  onDismiss: () -> Unit,
) {
  val winnerId = territory.winnerFactionId ?: FactionIds.PLAYER
  val playerWon = winnerId == FactionIds.PLAYER
  val accentColor = if (playerWon) ShellAccent else ShellDanger
  val title = if (playerWon) {
    str(R.string.territory_result_win)
  } else {
    str(R.string.territory_result_lose, winnerId)
  }
  val ranked = territory.factions.sortedWith(
    compareByDescending<FactionState> { it.displayDominance }
      .thenByDescending { it.ownedCount },
  )

  AdaptiveGameDialog(title = title, onDismiss = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .size(60.dp)
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (playerWon) Icons.Rounded.EmojiEvents else Icons.Rounded.Apartment,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(32.dp),
        )
      }

      if (territory.isNewRecord) {
        Spacer(Modifier.height(8.dp))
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

      Spacer(Modifier.height(14.dp))
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ranked.forEachIndexed { rankIdx, f ->
          val label = if (f.isPlayer) str(R.string.territory_faction_you) else str(R.string.territory_faction_bot, f.id)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(if (f.isPlayer) ShellSelected else ShellSurface2)
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "#${rankIdx + 1}",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              color = ShellTextMuted,
              modifier = Modifier.width(26.dp),
            )
            FactionShapeBadge(f.id)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (f.isPlayer) ShellAccent else ShellTextPrimary,
              )
              Text(
                text = str(R.string.territory_result_meta, f.ownedCount, f.totalBuildings, f.collapsesSuffered),
                style = MaterialTheme.typography.labelSmall,
                color = ShellTextSecondary,
              )
            }
            Text(
              text = f.displayDominance.toString(),
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              color = territoryFactionColor(f.id),
            )
          }
        }
      }

      val playerBonus = territory.playerFaction
      if (playerBonus != null && playerBonus.correctFlags > 0) {
        Spacer(Modifier.height(8.dp))
        Text(
          text = str(R.string.territory_flag_bonus, playerBonus.flagBonus, playerBonus.correctFlags),
          style = MaterialTheme.typography.labelMedium,
          color = ShellCyan,
          textAlign = TextAlign.Center,
        )
      }

      if (bestDominance > 0 || territoryWins > 0) {
        Spacer(Modifier.height(8.dp))
        Text(
          text = str(R.string.territory_stats_summary, territoryWins, bestDominance),
          style = MaterialTheme.typography.bodySmall,
          color = ShellTextSecondary,
        )
      }

      Spacer(Modifier.height(16.dp))
      Button(
        onClick = onPlayAgain,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("result_play_again_button"),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
          containerColor = ShellAccent,
          contentColor = ShellAccentDark,
        ),
      ) {
        Text(text = str(R.string.action_new_game), fontWeight = FontWeight.Bold)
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

@Composable
fun TerritoryGuideDialog(
  onDismiss: () -> Unit,
) {
  val sections = listOf(
    str(R.string.territory_guide_numbers_title) to str(R.string.territory_guide_numbers_desc),
    str(R.string.territory_guide_flags_title) to str(R.string.territory_guide_flags_desc),
    str(R.string.territory_guide_crater_title) to str(R.string.territory_guide_crater_desc),
    str(R.string.territory_guide_radar_title) to str(R.string.territory_guide_radar_desc),
  )
  AdaptiveGameDialog(
    title = str(R.string.territory_guide_title),
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      sections.forEach { (heading, body) ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ShellSurface2)
            .border(1.dp, ShellBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = heading,
            style = MaterialTheme.typography.labelLarge,
            color = ShellAccent,
          )
          Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = ShellTextSecondary,
          )
        }
      }
      Spacer(Modifier.height(4.dp))
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("territory_guide_close_button"),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
          containerColor = ShellAccent,
          contentColor = ShellAccentDark,
        ),
      ) {
        Text(text = str(R.string.action_close), fontWeight = FontWeight.Bold)
      }
    }
  }
}
