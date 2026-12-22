package com.example.game.texture

import androidx.compose.ui.graphics.Color
import com.example.R

enum class TilePattern {
  BEVEL_3D,
  TONAL_FLAT,
  BLUEPRINT_HATCH,
  WOOD_GRAIN,
  STONE_CHECKER,
  CRT_SCANLINE,
}

enum class BoardTextureId(
  val storageKey: String,
  val titleRes: Int,
  val descRes: Int,
) {
  CLASSIC("classic", R.string.texture_classic_title, R.string.texture_classic_desc),
  TONAL_DARK("tonal_dark", R.string.texture_tonal_title, R.string.texture_tonal_desc),
  BLUEPRINT("blueprint", R.string.texture_blueprint_title, R.string.texture_blueprint_desc),
  WOOD("wood", R.string.texture_wood_title, R.string.texture_wood_desc),
  PAPER("paper", R.string.texture_paper_title, R.string.texture_paper_desc),
  CRT("crt", R.string.texture_crt_title, R.string.texture_crt_desc);

  companion object {
    fun fromKey(key: String?): BoardTextureId =
      entries.firstOrNull { it.storageKey == key } ?: CLASSIC
  }
}

data class BoardTextureSpec(
  val id: BoardTextureId,
  val pattern: TilePattern,
  val frameBg: Color,
  val frameHighlight: Color,
  val frameShadow: Color,
  val boardInsetBg: Color,
  val headerBg: Color,
  val headerHighlight: Color,
  val headerShadow: Color,
  val unrevealedFill: Color,
  val unrevealedFillAlt: Color,
  val unrevealedHighlight: Color,
  val unrevealedShadow: Color,
  val unrevealedDetail: Color,
  val revealedFill: Color,
  val revealedFillAlt: Color,
  val revealedGridLine: Color,
  val pressedFill: Color,
  val explodedBg: Color,
  val defusedBg: Color,
  val fogOverlay: Color,
  val flagColor: Color,
  val flagPoleColor: Color,
  val flagBaseColor: Color,
  val mineBodyColor: Color,
  val mineHighlightColor: Color,
  val mineAccentColor: Color,
  val wrongFlagColor: Color,
  val questionColor: Color,
  val lcdBg: Color,
  val lcdBorderHighlight: Color,
  val lcdBorderShadow: Color,
  val lcdActiveColor: Color,
  val lcdGhostColor: Color,
  val smileyBg: Color,
  val smileyFace: Color,
  val smileyStroke: Color,
  val numberColors: List<Color>, // index 0 unused; 1..8
  val hintSafeStroke: Color,
  val hintMineStroke: Color,
  val highlightChordFill: Color,
  val isRetroBevel: Boolean,
) {
  fun numberColor(count: Int): Color = when {
    count > 8 -> wrongFlagColor
    else -> numberColors.getOrElse(count.coerceIn(0, 8)) { numberColors.last() }
  }
}

object BoardTextures {
  val Classic95 = BoardTextureSpec(
    id = BoardTextureId.CLASSIC,
    pattern = TilePattern.BEVEL_3D,
    frameBg = Color(0xFFC6C6C6),
    frameHighlight = Color(0xFFFFFFFF),
    frameShadow = Color(0xFF6E6E6E),
    boardInsetBg = Color(0xFF707070),
    headerBg = Color(0xFFC6C6C6),
    headerHighlight = Color(0xFFFFFFFF),
    headerShadow = Color(0xFF6E6E6E),
    unrevealedFill = Color(0xFFCFCFCF),
    unrevealedFillAlt = Color(0xFFC8C8C8),
    unrevealedHighlight = Color(0xFFFFFFFF),
    unrevealedShadow = Color(0xFF6D6D6D),
    unrevealedDetail = Color(0xFF404040),
    revealedFill = Color(0xFFB0B0B0),
    revealedFillAlt = Color(0xFFAAAAAA),
    revealedGridLine = Color(0xFF6F6F6F),
    pressedFill = Color(0xFFA2A2A2),
    explodedBg = Color(0xFFE62222),
    defusedBg = Color(0xFFE3B341),
    fogOverlay = Color(0xD8484848),
    flagColor = Color(0xFFE61919),
    flagPoleColor = Color(0xFF111111),
    flagBaseColor = Color(0xFF111111),
    mineBodyColor = Color(0xFF111111),
    mineHighlightColor = Color(0xFFFFFFFF),
    mineAccentColor = Color(0xFF333333),
    wrongFlagColor = Color(0xFFE61919),
    questionColor = Color(0xFF111111),
    lcdBg = Color(0xFF000000),
    lcdBorderHighlight = Color(0xFFFFFFFF),
    lcdBorderShadow = Color(0xFF707070),
    lcdActiveColor = Color(0xFFFF2424),
    lcdGhostColor = Color(0xFF3E0808),
    smileyBg = Color(0xFFCFCFCF),
    smileyFace = Color(0xFFFFE600),
    smileyStroke = Color(0xFF000000),
    numberColors = listOf(
      Color.Transparent,
      Color(0xFF0000E6), // 1 Blue
      Color(0xFF007800), // 2 Green
      Color(0xFFD90000), // 3 Red
      Color(0xFF00007A), // 4 Navy
      Color(0xFF7A0000), // 5 Maroon
      Color(0xFF007878), // 6 Teal
      Color(0xFF111111), // 7 Black
      Color(0xFF555555), // 8 Gray
    ),
    hintSafeStroke = Color(0xFF00A859),
    hintMineStroke = Color(0xFFD90429),
    highlightChordFill = Color(0x30000000),
    isRetroBevel = true,
  )

  val TonalDark = BoardTextureSpec(
    id = BoardTextureId.TONAL_DARK,
    pattern = TilePattern.TONAL_FLAT,
    frameBg = Color(0xFF13211B),
    frameHighlight = Color(0xFF4B7A64),
    frameShadow = Color(0xFF050A08),
    boardInsetBg = Color(0xFF050A08),
    headerBg = Color(0xFF172720),
    headerHighlight = Color(0xFF4B7A64),
    headerShadow = Color(0xFF050A08),
    unrevealedFill = Color(0xFF3F6B57),
    unrevealedFillAlt = Color(0xFF37604E),
    unrevealedHighlight = Color(0xFF86C4A8),
    unrevealedShadow = Color(0xFF1C3328),
    unrevealedDetail = Color(0xFF568A72),
    revealedFill = Color(0xFF0A110E),
    revealedFillAlt = Color(0xFF0F1914),
    revealedGridLine = Color(0xFF2E4D3F),
    pressedFill = Color(0xFF4F826B),
    explodedBg = Color(0xFFA82C28),
    defusedBg = Color(0xFF6E5418),
    fogOverlay = Color(0xDB050907),
    flagColor = Color(0xFF2FE58E),
    flagPoleColor = Color(0xFFF0FAF4),
    flagBaseColor = Color(0xFFBCE3CF),
    mineBodyColor = Color(0xFFFF7A74),
    mineHighlightColor = Color(0xFFFFE5E3),
    mineAccentColor = Color(0xFFFFB04D),
    wrongFlagColor = Color(0xFFFF5A52),
    questionColor = Color(0xFF56E1F5),
    lcdBg = Color(0xFF070C0A),
    lcdBorderHighlight = Color(0xFF4B7A64),
    lcdBorderShadow = Color(0xFF040706),
    lcdActiveColor = Color(0xFF2FE58E),
    lcdGhostColor = Color(0xFF142A20),
    smileyBg = Color(0xFF22382E),
    smileyFace = Color(0xFF2FE58E),
    smileyStroke = Color(0xFF062113),
    numberColors = listOf(
      Color.Transparent,
      Color(0xFF56E1F5), // 1 Cyan
      Color(0xFF3CF096), // 2 Emerald
      Color(0xFFFF807A), // 3 Coral
      Color(0xFFC0A5FF), // 4 Soft Violet
      Color(0xFFF2C14E), // 5 Amber
      Color(0xFF47E5D1), // 6 Teal
      Color(0xFFF5FBF7), // 7 Bright White
      Color(0xFFB5CEC2), // 8 Crisp Sage
    ),
    hintSafeStroke = Color(0xFF3CF096),
    hintMineStroke = Color(0xFFFF7A74),
    highlightChordFill = Color(0x402FE58E),
    isRetroBevel = false,
  )

  val Blueprint = BoardTextureSpec(
    id = BoardTextureId.BLUEPRINT,
    pattern = TilePattern.BLUEPRINT_HATCH,
    frameBg = Color(0xFF123354),
    frameHighlight = Color(0xFF69A9E0),
    frameShadow = Color(0xFF071A2C),
    boardInsetBg = Color(0xFF071A2C),
    headerBg = Color(0xFF14385D),
    headerHighlight = Color(0xFF69A9E0),
    headerShadow = Color(0xFF071A2C),
    unrevealedFill = Color(0xFF3A7FBF),
    unrevealedFillAlt = Color(0xFF3274B3),
    unrevealedHighlight = Color(0xFFB4DBFA),
    unrevealedShadow = Color(0xFF164570),
    unrevealedDetail = Color(0x66E6F4FF),
    revealedFill = Color(0xFF0A1F33),
    revealedFillAlt = Color(0xFF0D2740),
    revealedGridLine = Color(0xB08AC8F5),
    pressedFill = Color(0xFF4B91D1),
    explodedBg = Color(0xFFA63434),
    defusedBg = Color(0xFF705B1D),
    fogOverlay = Color(0xDC061321),
    flagColor = Color(0xFFFFCC4D),
    flagPoleColor = Color(0xFFF5FAFF),
    flagBaseColor = Color(0xFFB6DAFA),
    mineBodyColor = Color(0xFFFF887A),
    mineHighlightColor = Color(0xFFFFFFFF),
    mineAccentColor = Color(0xFF85E8FF),
    wrongFlagColor = Color(0xFFFF6B5E),
    questionColor = Color(0xFF85E8FF),
    lcdBg = Color(0xFF081A2B),
    lcdBorderHighlight = Color(0xFF69A9E0),
    lcdBorderShadow = Color(0xFF040E18),
    lcdActiveColor = Color(0xFF85E8FF),
    lcdGhostColor = Color(0xFF153859),
    smileyBg = Color(0xFF1E5080),
    smileyFace = Color(0xFFFFCC4D),
    smileyStroke = Color(0xFF091B2E),
    numberColors = listOf(
      Color.Transparent,
      Color(0xFF85E8FF), // 1 Chalk Cyan
      Color(0xFF96FAAB), // 2 Mint
      Color(0xFFFF9185), // 3 Red Pencil
      Color(0xFFE0C2FF), // 4 Lavender
      Color(0xFFFFD36E), // 5 Ochre
      Color(0xFF7CF7EA), // 6 Aqua
      Color(0xFFFFFFFF), // 7 White
      Color(0xFFC2DCF5), // 8 Pale Blue
    ),
    hintSafeStroke = Color(0xFF96FAAB),
    hintMineStroke = Color(0xFFFF887A),
    highlightChordFill = Color(0x4085E8FF),
    isRetroBevel = false,
  )

  val Wood = BoardTextureSpec(
    id = BoardTextureId.WOOD,
    pattern = TilePattern.WOOD_GRAIN,
    frameBg = Color(0xFF4D3321),
    frameHighlight = Color(0xFF7D553A),
    frameShadow = Color(0xFF2B1B11),
    boardInsetBg = Color(0xFF332115),
    headerBg = Color(0xFF4D3321),
    headerHighlight = Color(0xFF7D553A),
    headerShadow = Color(0xFF2B1B11),
    unrevealedFill = Color(0xFFB07F4F),
    unrevealedFillAlt = Color(0xFFA8774A),
    unrevealedHighlight = Color(0xFFE0B988),
    unrevealedShadow = Color(0xFF6B4526),
    unrevealedDetail = Color(0x663A2412),
    revealedFill = Color(0xFFFAF1DE),
    revealedFillAlt = Color(0xFFF3E7CF),
    revealedGridLine = Color(0xFFB89F78),
    pressedFill = Color(0xFFC99866),
    explodedBg = Color(0xFFA82C28),
    defusedBg = Color(0xFFD9AA3C),
    fogOverlay = Color(0xD83B2618),
    flagColor = Color(0xFFC92A2A),
    flagPoleColor = Color(0xFF332115),
    flagBaseColor = Color(0xFF332115),
    mineBodyColor = Color(0xFF2B2118),
    mineHighlightColor = Color(0xFFD9C09C),
    mineAccentColor = Color(0xFFD9A441),
    wrongFlagColor = Color(0xFFC41E1E),
    questionColor = Color(0xFF332115),
    lcdBg = Color(0xFF24160D),
    lcdBorderHighlight = Color(0xFF7D553A),
    lcdBorderShadow = Color(0xFF170E08),
    lcdActiveColor = Color(0xFFF5B731),
    lcdGhostColor = Color(0xFF422C15),
    smileyBg = Color(0xFF6B472E),
    smileyFace = Color(0xFFF5C84B),
    smileyStroke = Color(0xFF24160D),
    numberColors = listOf(
      Color.Transparent,
      Color(0xFF1E5693), // 1 Ink Blue
      Color(0xFF2B6E38), // 2 Forest
      Color(0xFFB32A22), // 3 Wax Red
      Color(0xFF4B2E7A), // 4 Plum
      Color(0xFF7A3B12), // 5 Chestnut
      Color(0xFF176B6B), // 6 Deep Teal
      Color(0xFF261A12), // 7 Espresso
      Color(0xFF6E5D4B), // 8 Taupe
    ),
    hintSafeStroke = Color(0xFF2B6E38),
    hintMineStroke = Color(0xFFC41E1E),
    highlightChordFill = Color(0x337D553A),
    isRetroBevel = false,
  )

  val Paper = BoardTextureSpec(
    id = BoardTextureId.PAPER,
    pattern = TilePattern.STONE_CHECKER,
    frameBg = Color(0xFFE3DDD3),
    frameHighlight = Color(0xFFFFFFFF),
    frameShadow = Color(0xFFB9B0A0),
    boardInsetBg = Color(0xFFB9B0A0),
    headerBg = Color(0xFFE3DDD3),
    headerHighlight = Color(0xFFFFFFFF),
    headerShadow = Color(0xFFB9B0A0),
    unrevealedFill = Color(0xFF978E80),
    unrevealedFillAlt = Color(0xFF8F8678),
    unrevealedHighlight = Color(0xFFE8E2D6),
    unrevealedShadow = Color(0xFF5E574C),
    unrevealedDetail = Color(0x55FFFFFF),
    revealedFill = Color(0xFFFBF8F3),
    revealedFillAlt = Color(0xFFF3EEE6),
    revealedGridLine = Color(0xFFCFC6B8),
    pressedFill = Color(0xFFACA395),
    explodedBg = Color(0xFFA82C28),
    defusedBg = Color(0xFFE3B341),
    fogOverlay = Color(0xCC6D655B),
    flagColor = Color(0xFFC94A38),
    flagPoleColor = Color(0xFF262A30),
    flagBaseColor = Color(0xFF262A30),
    mineBodyColor = Color(0xFF262A30),
    mineHighlightColor = Color(0xFFFFFFFF),
    mineAccentColor = Color(0xFF4C525C),
    wrongFlagColor = Color(0xFFD62F1F),
    questionColor = Color(0xFF262A30),
    lcdBg = Color(0xFF22252A),
    lcdBorderHighlight = Color(0xFFFFFFFF),
    lcdBorderShadow = Color(0xFF5E574C),
    lcdActiveColor = Color(0xFFFAF7F2),
    lcdGhostColor = Color(0xFF373B42),
    smileyBg = Color(0xFFD6CEC2),
    smileyFace = Color(0xFFF2C94C),
    smileyStroke = Color(0xFF22252A),
    numberColors = listOf(
      Color.Transparent,
      Color(0xFF1F5FA6), // 1 Cobalt
      Color(0xFF227A4B), // 2 Botanical
      Color(0xFFC93B2B), // 3 Vermilion
      Color(0xFF51388A), // 4 Indigo
      Color(0xFF8C4118), // 5 Terracotta
      Color(0xFF0E7474), // 6 Slate Teal
      Color(0xFF1C1E21), // 7 Ink
      Color(0xFF6B655D), // 8 Stone
    ),
    hintSafeStroke = Color(0xFF227A4B),
    hintMineStroke = Color(0xFFC93B2B),
    highlightChordFill = Color(0x22262A30),
    isRetroBevel = false,
  )

  val Crt = BoardTextureSpec(
    id = BoardTextureId.CRT,
    pattern = TilePattern.CRT_SCANLINE,
    frameBg = Color(0xFF0D1B10),
    frameHighlight = Color(0xFF5BC574),
    frameShadow = Color(0xFF030803),
    boardInsetBg = Color(0xFF030803),
    headerBg = Color(0xFF102114),
    headerHighlight = Color(0xFF5BC574),
    headerShadow = Color(0xFF030803),
    unrevealedFill = Color(0xFF2F7A44),
    unrevealedFillAlt = Color(0xFF296B3B),
    unrevealedHighlight = Color(0xFF7BFFA6),
    unrevealedShadow = Color(0xFF123A1F),
    unrevealedDetail = Color(0x73041A0B),
    revealedFill = Color(0xFF050E07),
    revealedFillAlt = Color(0xFF08140B),
    revealedGridLine = Color(0xFF22633A),
    pressedFill = Color(0xFF3E9456),
    explodedBg = Color(0xFFA82C28),
    defusedBg = Color(0xFF6B5516),
    fogOverlay = Color(0xDC030804),
    flagColor = Color(0xFFFFC845),
    flagPoleColor = Color(0xFF5CF28B),
    flagBaseColor = Color(0xFF5CF28B),
    mineBodyColor = Color(0xFFFF7A52),
    mineHighlightColor = Color(0xFFFFEFE8),
    mineAccentColor = Color(0xFFFFC845),
    wrongFlagColor = Color(0xFFFF5A3A),
    questionColor = Color(0xFF5CF28B),
    lcdBg = Color(0xFF040A05),
    lcdBorderHighlight = Color(0xFF5BC574),
    lcdBorderShadow = Color(0xFF020402),
    lcdActiveColor = Color(0xFF5CF28B),
    lcdGhostColor = Color(0xFF13301A),
    smileyBg = Color(0xFF183A21),
    smileyFace = Color(0xFF5CF28B),
    smileyStroke = Color(0xFF040905),
    numberColors = listOf(
      Color.Transparent,
      Color(0xFF5CF28B), // 1 Lime
      Color(0xFF8FF5D8), // 2 Mint
      Color(0xFFFFC845), // 3 Amber
      Color(0xFFB3FA5C), // 4 Chartreuse
      Color(0xFFFF9B57), // 5 Orange
      Color(0xFF5CF0FA), // 6 Cyan
      Color(0xFFEBFFF0), // 7 Bright Phosphor
      Color(0xFF66B87B), // 8 Crisp Green
    ),
    hintSafeStroke = Color(0xFF5CF28B),
    hintMineStroke = Color(0xFFFFC845),
    highlightChordFill = Color(0x3D5CF28B),
    isRetroBevel = false,
  )

  val all: List<BoardTextureSpec> = listOf(
    Classic95,
    TonalDark,
    Blueprint,
    Wood,
    Paper,
    Crt,
  )

  fun byId(id: BoardTextureId): BoardTextureSpec =
    all.firstOrNull { it.id == id } ?: Classic95
}
