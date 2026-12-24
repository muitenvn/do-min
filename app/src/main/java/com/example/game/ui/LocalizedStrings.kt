package com.example.game.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.game.engine.BotDifficulty
import com.example.game.model.BuildingType
import com.example.game.model.Difficulty
import com.example.game.model.GameMode
import java.util.Locale

val LocalAppResources = staticCompositionLocalOf<Resources> {
  error("LocalAppResources not provided")
}

@Composable
fun ProvideAppLanguage(
  languageCode: String,
  content: @Composable () -> Unit,
) {
  val baseContext = LocalContext.current
  val localizedResources = remember(baseContext, languageCode) {
    createLocalizedResources(baseContext, languageCode)
  }
  CompositionLocalProvider(LocalAppResources provides localizedResources) {
    content()
  }
}

private fun createLocalizedResources(context: Context, languageCode: String): Resources {
  val locale = Locale.forLanguageTag(if (languageCode == "en") "en" else "vi")
  val config = Configuration(context.resources.configuration).apply {
    setLocale(locale)
  }
  return context.createConfigurationContext(config).resources
}

@Composable
fun str(@StringRes id: Int): String = LocalAppResources.current.getString(id)

@Composable
fun str(@StringRes id: Int, vararg formatArgs: Any): String =
  LocalAppResources.current.getString(id, *formatArgs)

fun GameMode.titleRes(): Int = when (this) {
  GameMode.CLASSIC -> R.string.mode_classic_title
  GameMode.NO_GUESS -> R.string.mode_no_guess_title
  GameMode.TIMED -> R.string.mode_timed_title
  GameMode.FOG -> R.string.mode_fog_title
  GameMode.LIVES -> R.string.mode_lives_title
  GameMode.ENDLESS -> R.string.mode_endless_title
  GameMode.BOT_DUEL -> R.string.mode_bot_duel_title
  GameMode.TERRITORY -> R.string.mode_territory_title
  GameMode.HEX -> R.string.mode_hex_title
  GameMode.MULTI_MINE -> R.string.mode_multi_mine_title
  GameMode.LIAR -> R.string.mode_liar_title
  GameMode.KNIGHT -> R.string.mode_knight_title
  GameMode.SEISMIC -> R.string.mode_seismic_title
  GameMode.DELVE -> R.string.mode_delve_title
}

fun GameMode.descRes(): Int = when (this) {
  GameMode.CLASSIC -> R.string.mode_classic_desc
  GameMode.NO_GUESS -> R.string.mode_no_guess_desc
  GameMode.TIMED -> R.string.mode_timed_desc
  GameMode.FOG -> R.string.mode_fog_desc
  GameMode.LIVES -> R.string.mode_lives_desc
  GameMode.ENDLESS -> R.string.mode_endless_desc
  GameMode.BOT_DUEL -> R.string.mode_bot_duel_desc
  GameMode.TERRITORY -> R.string.mode_territory_desc
  GameMode.HEX -> R.string.mode_hex_desc
  GameMode.MULTI_MINE -> R.string.mode_multi_mine_desc
  GameMode.LIAR -> R.string.mode_liar_desc
  GameMode.KNIGHT -> R.string.mode_knight_desc
  GameMode.SEISMIC -> R.string.mode_seismic_desc
  GameMode.DELVE -> R.string.mode_delve_desc
}

fun Difficulty.titleRes(): Int = when (this) {
  Difficulty.EASY -> R.string.diff_easy
  Difficulty.MEDIUM -> R.string.diff_medium
  Difficulty.HARD -> R.string.diff_hard
  Difficulty.CUSTOM -> R.string.diff_custom
}

fun BotDifficulty.titleRes(): Int = when (this) {
  BotDifficulty.EASY -> R.string.diff_easy
  BotDifficulty.MEDIUM -> R.string.diff_medium
  BotDifficulty.HARD -> R.string.diff_hard
}

fun BuildingType.titleRes(): Int = when (this) {
  BuildingType.NONE -> R.string.territory_tool_expand
  BuildingType.HOUSE -> R.string.territory_bld_house
  BuildingType.INDUSTRY -> R.string.territory_bld_industry
  BuildingType.FACTORY -> R.string.territory_bld_factory
}
