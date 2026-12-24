package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Hardware
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.DelveState
import com.example.game.model.DelveUpgrade
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShellAccent
import com.example.ui.theme.ShellCyan
import com.example.ui.theme.ShellDanger
import com.example.ui.theme.ShellSelected
import com.example.ui.theme.ShellSurface
import com.example.ui.theme.ShellSurface2
import com.example.ui.theme.ShellTextMuted
import com.example.ui.theme.ShellTextPrimary
import com.example.ui.theme.ShellTextSecondary
import com.example.ui.theme.ShellWarning

@Composable
fun DelveHudBar(
  delve: DelveState,
  controlsEnabled: Boolean,
  onUseScanner: () -> Unit,
  onToggleDrill: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(14.dp)
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(ShellSurface)
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Floor + HP + Gold metrics
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = str(R.string.delve_floor_short, delve.floor),
        style = MaterialTheme.typography.labelLarge,
        color = ShellCyan,
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Favorite,
          contentDescription = null,
          tint = ShellDanger,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = "${delve.hp}/${delve.maxHp}",
          style = MaterialTheme.typography.labelMedium,
          color = ShellTextPrimary,
          fontFamily = JetBrainsMonoFontFamily,
          maxLines = 1,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Paid,
          contentDescription = null,
          tint = ShellWarning,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = delve.gold.toString(),
          style = MaterialTheme.typography.labelMedium,
          color = ShellWarning,
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
    }

    // Active gadget buttons (min 48.dp touch target height)
    val canScan = controlsEnabled && delve.scannerCharges > 0
    val scanShape = RoundedCornerShape(10.dp)
    Row(
      modifier = Modifier
        .heightIn(min = 48.dp)
        .clip(scanShape)
        .background(if (canScan) ShellSelected else ShellSurface2)
        .clickable(enabled = canScan, onClick = onUseScanner)
        .testTag("delve_scanner_button")
        .padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Radar,
        contentDescription = str(R.string.delve_gadget_scanner),
        tint = if (canScan) ShellAccent else ShellTextMuted,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = delve.scannerCharges.toString(),
        style = MaterialTheme.typography.labelMedium,
        color = if (canScan) ShellAccent else ShellTextMuted,
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
      )
    }

    val canDrill = controlsEnabled && delve.drillCharges > 0
    val drillShape = RoundedCornerShape(10.dp)
    Row(
      modifier = Modifier
        .heightIn(min = 48.dp)
        .clip(drillShape)
        .background(if (delve.drillArmed) ShellSelected else ShellSurface2)
        .then(
          if (delve.drillArmed) Modifier.border(1.5.dp, ShellCyan, drillShape) else Modifier
        )
        .clickable(enabled = canDrill, onClick = onToggleDrill)
        .testTag("delve_drill_button")
        .padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Hardware,
        contentDescription = str(R.string.delve_gadget_drill),
        tint = when {
          delve.drillArmed -> ShellCyan
          canDrill -> ShellWarning
          else -> ShellTextMuted
        },
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = delve.drillCharges.toString(),
        style = MaterialTheme.typography.labelMedium,
        color = when {
          delve.drillArmed -> ShellCyan
          canDrill -> ShellWarning
          else -> ShellTextMuted
        },
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun DelveShopDialog(
  delve: DelveState,
  bestFloor: Int,
  onBuyUpgrade: (DelveUpgrade) -> Unit,
  onDescend: () -> Unit,
  onDismiss: () -> Unit,
) {
  AdaptiveGameDialog(
    title = str(R.string.delve_shop_title, delve.floor),
    onDismiss = onDismiss,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(ShellSelected)
        .padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = str(R.string.delve_floor_bonus, delve.floorBonus),
          style = MaterialTheme.typography.labelLarge,
          color = ShellAccent,
        )
        if (bestFloor > 0) {
          Text(
            text = str(R.string.delve_best_floor_label, bestFloor),
            style = MaterialTheme.typography.bodySmall,
            color = ShellTextSecondary,
          )
        }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Paid,
          contentDescription = null,
          tint = ShellWarning,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = delve.gold.toString(),
          style = MaterialTheme.typography.titleMedium,
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Bold,
          color = ShellWarning,
        )
      }
    }

    Spacer(Modifier.height(12.dp))

    val items = listOf(
      Triple(DelveUpgrade.SCANNER, Icons.Rounded.Radar, str(R.string.delve_upg_scanner_title) to str(R.string.delve_upg_scanner_desc, delve.scannerMaxCharges)),
      Triple(DelveUpgrade.SHIELD, Icons.Rounded.Shield, str(R.string.delve_upg_shield_title) to str(R.string.delve_upg_shield_desc, delve.hp, delve.maxHp)),
      Triple(DelveUpgrade.DRILL, Icons.Rounded.Hardware, str(R.string.delve_upg_drill_title) to str(R.string.delve_upg_drill_desc, delve.drillMaxCharges)),
      Triple(DelveUpgrade.GREED, Icons.Rounded.AutoAwesome, str(R.string.delve_upg_greed_title) to str(R.string.delve_upg_greed_desc, delve.goldPerTile)),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items.forEach { (upg, icon, copy) ->
        DelveUpgradeRow(
          upgrade = upg,
          icon = icon,
          title = copy.first,
          desc = copy.second,
          cost = delve.upgradeCost(upg),
          maxed = delve.isUpgradeMaxed(upg),
          affordable = delve.gold >= delve.upgradeCost(upg),
          onBuy = { onBuyUpgrade(upg) },
        )
      }
    }

    Spacer(Modifier.height(16.dp))
    Button(
      onClick = onDescend,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 50.dp)
        .testTag("delve_descend_button"),
      shape = CircleShape,
      colors = ButtonDefaults.buttonColors(
        containerColor = ShellAccent,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
    ) {
      Text(
        text = str(R.string.delve_descend_cta, delve.floor + 1),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun DelveUpgradeRow(
  upgrade: DelveUpgrade,
  icon: ImageVector,
  title: String,
  desc: String,
  cost: Int,
  maxed: Boolean,
  affordable: Boolean,
  onBuy: () -> Unit,
) {
  val enabled = !maxed && affordable
  val shape = RoundedCornerShape(14.dp)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clip(shape)
      .background(ShellSurface2)
      .clickable(enabled = enabled, onClick = onBuy)
      .testTag("delve_upgrade_${upgrade.name.lowercase()}")
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (enabled) ShellCyan else ShellTextMuted,
      modifier = Modifier.size(22.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = if (maxed) ShellTextMuted else ShellTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = desc,
        style = MaterialTheme.typography.bodySmall,
        color = ShellTextSecondary,
        maxLines = 2,
      )
    }
    Text(
      text = if (maxed) str(R.string.delve_upg_max) else "$cost",
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      style = MaterialTheme.typography.labelLarge,
      color = when {
        maxed -> ShellTextMuted
        affordable -> ShellWarning
        else -> ShellDanger
      },
      modifier = Modifier
        .clip(CircleShape)
        .background(ShellSurface)
        .padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}
