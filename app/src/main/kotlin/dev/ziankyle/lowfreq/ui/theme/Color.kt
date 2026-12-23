package dev.ziankyle.lowfreq.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.ziankyle.lowfreq.core.model.AppTheme

@Immutable
data class LowfreqColors(
    val ground: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val inkInverse: Color,
    val accent: Color,
    val accentSoft: Color,
    val isDark: Boolean,
    val specimenStops: List<Pair<Float, Color>>,
    val shadeHexes: List<String>,
)

val VoidPalette = LowfreqColors(
    ground = Color(0xFF0B0B0C),
    surface = Color(0xFF131315),
    surfaceElevated = Color(0xFF19191C),
    surfaceSubtle = Color(0xFF161618),
    hairline = Color(0xFF212124),
    inkPrimary = Color(0xFFECEAE3),
    inkSecondary = Color(0xFFA09C94),
    inkMuted = Color(0xFF63605A),
    inkInverse = Color(0xFF0B0B0C),
    accent = Color(0xFFC24732),
    accentSoft = Color(0x26C24732),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFF0B0B0C),
        0.42f to Color(0xFF19191C),
        0.74f to Color(0xFFC24732),
        1.00f to Color(0xFFECEAE3),
    ),
    shadeHexes = listOf("#0B0B0C", "#19191C", "#C24732", "#ECEAE3"),
)

val PaperPalette = LowfreqColors(
    ground = Color(0xFFF7F6F2),
    surface = Color(0xFFEFEDE7),
    surfaceElevated = Color(0xFFE7E4DC),
    surfaceSubtle = Color(0xFFF1EFE9),
    hairline = Color(0xFFDFDDD4),
    inkPrimary = Color(0xFF161614),
    inkSecondary = Color(0xFF66635B),
    inkMuted = Color(0xFF97938A),
    inkInverse = Color(0xFFF7F6F2),
    accent = Color(0xFFB33E2A),
    accentSoft = Color(0x1FB33E2A),
    isDark = false,
    specimenStops = listOf(
        0.00f to Color(0xFFF7F6F2),
        0.44f to Color(0xFFDFDDD4),
        0.76f to Color(0xFFB33E2A),
        1.00f to Color(0xFF161614),
    ),
    shadeHexes = listOf("#F7F6F2", "#DFDDD4", "#B33E2A", "#161614"),
)

/** 01/10 · Shinonome (東雲 — Daybreak) */
val ShinonomePalette = LowfreqColors(
    ground = Color(0xFF111432),
    surface = Color(0xFF181C42),
    surfaceElevated = Color(0xFF212656),
    surfaceSubtle = Color(0xFF15193B),
    hairline = Color(0xFF2E346C),
    inkPrimary = Color(0xFFF7ECD4),
    inkSecondary = Color(0xFFB3ACDC),
    inkMuted = Color(0xFF817CAE),
    inkInverse = Color(0xFF111432),
    accent = Color(0xFFFF734C),
    accentSoft = Color(0x29FF734C),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFF151944),
        0.39f to Color(0xFF8378C7),
        0.57f to Color(0xFFFF734C),
        1.00f to Color(0xFFFFE6AC),
    ),
    shadeHexes = listOf("#151944", "#8378C7", "#FF734C", "#FFE6AC"),
)

/** 02/10 · Tokiwa (常磐 — Evergreen) */
val TokiwaPalette = LowfreqColors(
    ground = Color(0xFF06211E),
    surface = Color(0xFF0A2C28),
    surfaceElevated = Color(0xFF113934),
    surfaceSubtle = Color(0xFF082622),
    hairline = Color(0xFF1B4B44),
    inkPrimary = Color(0xFFEDE7C9),
    inkSecondary = Color(0xFF99C799),
    inkMuted = Color(0xFF689485),
    inkInverse = Color(0xFF06211E),
    accent = Color(0xFF2BA88A),
    accentSoft = Color(0x2900735C),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFFEDE7C9),
        0.21f to Color(0xFF99C799),
        0.69f to Color(0xFF00735C),
        1.00f to Color(0xFF062E2A),
    ),
    shadeHexes = listOf("#EDE7C9", "#99C799", "#00735C", "#062E2A"),
)

/** 03/10 · Botan (牡丹 — Tree peony) */
val BotanPalette = LowfreqColors(
    ground = Color(0xFF1D0417),
    surface = Color(0xFF290720),
    surfaceElevated = Color(0xFF380D2C),
    surfaceSubtle = Color(0xFF23061C),
    hairline = Color(0xFF521A42),
    inkPrimary = Color(0xFFFDE4D9),
    inkSecondary = Color(0xFFD69BB2),
    inkMuted = Color(0xFF9E6680),
    inkInverse = Color(0xFF1D0417),
    accent = Color(0xFFFF4D80),
    accentSoft = Color(0x29FF3972),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFF300026),
        0.33f to Color(0xFF9D164D),
        0.54f to Color(0xFFFF3972),
        1.00f to Color(0xFFFFD7C4),
    ),
    shadeHexes = listOf("#300026", "#9D164D", "#FF3972", "#FFD7C4"),
)

/** 04/10 · Shirayuki (白雪 — Fresh snow) */
val ShirayukiPalette = LowfreqColors(
    ground = Color(0xFFFBF8F1),
    surface = Color(0xFFF1EFE9),
    surfaceElevated = Color(0xFFE5E3DE),
    surfaceSubtle = Color(0xFFF5F2EB),
    hairline = Color(0xFFDAD9D6),
    inkPrimary = Color(0xFF242129),
    inkSecondary = Color(0xFF5C5961),
    inkMuted = Color(0xFF7B7B7A),
    inkInverse = Color(0xFFFBF8F1),
    accent = Color(0xFF534C61),
    accentSoft = Color(0x1F534C61),
    isDark = false,
    specimenStops = listOf(
        0.00f to Color(0xFFFFF9ED),
        0.45f to Color(0xFFDAD9D6),
        0.76f to Color(0xFF898A88),
        1.00f to Color(0xFF322E39),
    ),
    shadeHexes = listOf("#FFF9ED", "#DAD9D6", "#898A88", "#322E39"),
)

/** 05/10 · Hotaru (蛍 — Firefly) */
val HotaruPalette = LowfreqColors(
    ground = Color(0xFF0B141A),
    surface = Color(0xFF122029),
    surfaceElevated = Color(0xFF1A2E36),
    surfaceSubtle = Color(0xFF0F1B22),
    hairline = Color(0xFF26423D),
    inkPrimary = Color(0xFFF7EFCF),
    inkSecondary = Color(0xFF9CB7A8),
    inkMuted = Color(0xFF6B897E),
    inkInverse = Color(0xFF0B141A),
    accent = Color(0xFFD6EF62),
    accentSoft = Color(0x26D6EF62),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFF101D25),
        0.42f to Color(0xFF285346),
        0.60f to Color(0xFFD6EF62),
        1.00f to Color(0xFFFFF1C3),
    ),
    shadeHexes = listOf("#101D25", "#285346", "#D6EF62", "#FFF1C3"),
)

/** 06/10 · Sumire (菫 — Violet) */
val SumirePalette = LowfreqColors(
    ground = Color(0xFFF9F2F4),
    surface = Color(0xFFF0E5EC),
    surfaceElevated = Color(0xFFE5D7E6),
    surfaceSubtle = Color(0xFFF4EBF0),
    hairline = Color(0xFFDACAE0),
    inkPrimary = Color(0xFF29183F),
    inkSecondary = Color(0xFF624C7A),
    inkMuted = Color(0xFF8872A0),
    inkInverse = Color(0xFFF9F2F4),
    accent = Color(0xFF7848B1),
    accentSoft = Color(0x247848B1),
    isDark = false,
    specimenStops = listOf(
        0.00f to Color(0xFFF8DEDA),
        0.28f to Color(0xFFC8ACED),
        0.63f to Color(0xFF7848B1),
        1.00f to Color(0xFF29183F),
    ),
    shadeHexes = listOf("#F8DEDA", "#C8ACED", "#7848B1", "#29183F"),
)

/** 07/10 · Momiji (紅葉 — Autumn maple) */
val MomijiPalette = LowfreqColors(
    ground = Color(0xFF1D0A12),
    surface = Color(0xFF2B0F1B),
    surfaceElevated = Color(0xFF3A1524),
    surfaceSubtle = Color(0xFF250D17),
    hairline = Color(0xFF542133),
    inkPrimary = Color(0xFFF9E5C2),
    inkSecondary = Color(0xFFD2A499),
    inkMuted = Color(0xFF986B64),
    inkInverse = Color(0xFF1D0A12),
    accent = Color(0xFFFF731F),
    accentSoft = Color(0x29FF731F),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFF481429),
        0.37f to Color(0xFFC32619),
        0.66f to Color(0xFFFF731F),
        1.00f to Color(0xFFFFD876),
    ),
    shadeHexes = listOf("#481429", "#C32619", "#FF731F", "#FFD876"),
)

/** 08/10 · Kuroshio (黒潮 — Black current) */
val KuroshioPalette = LowfreqColors(
    ground = Color(0xFF070D21),
    surface = Color(0xFF0C1634),
    surfaceElevated = Color(0xFF13224B),
    surfaceSubtle = Color(0xFF0A122B),
    hairline = Color(0xFF1D356A),
    inkPrimary = Color(0xFFE0F5ED),
    inkSecondary = Color(0xFF8FB6D9),
    inkMuted = Color(0xFF5E80A8),
    inkInverse = Color(0xFF070D21),
    accent = Color(0xFF3E9CE2),
    accentSoft = Color(0x293489C9),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFFC5EFE0),
        0.24f to Color(0xFF3489C9),
        0.52f to Color(0xFF104891),
        1.00f to Color(0xFF080F28),
    ),
    shadeHexes = listOf("#C5EFE0", "#3489C9", "#104891", "#080F28"),
)

/** 09/10 · Toki (朱鷺 — Crested ibis) */
val TokiPalette = LowfreqColors(
    ground = Color(0xFFF6EDDF),
    surface = Color(0xFFECE0CF),
    surfaceElevated = Color(0xFFE2D2BF),
    surfaceSubtle = Color(0xFFF1E6D6),
    hairline = Color(0xFFD7C2B2),
    inkPrimary = Color(0xFF3D1C2B),
    inkSecondary = Color(0xFF744659),
    inkMuted = Color(0xFF976C7A),
    inkInverse = Color(0xFFF6EDDF),
    accent = Color(0xFFA64053),
    accentSoft = Color(0x24A64053),
    isDark = false,
    specimenStops = listOf(
        0.00f to Color(0xFFF6EDDF),
        0.40f to Color(0xFFFFA897),
        0.71f to Color(0xFFC86474),
        1.00f to Color(0xFF622E46),
    ),
    shadeHexes = listOf("#F6EDDF", "#FFA897", "#C86474", "#622E46"),
)

/** 10/10 · Kintsugi (金継ぎ — Gold repair) */
val KintsugiPalette = LowfreqColors(
    ground = Color(0xFF131215),
    surface = Color(0xFF1B1A1E),
    surfaceElevated = Color(0xFF252328),
    surfaceSubtle = Color(0xFF18171B),
    hairline = Color(0xFF3B342B),
    inkPrimary = Color(0xFFF5E3BC),
    inkSecondary = Color(0xFFB8AA92),
    inkMuted = Color(0xFF827664),
    inkInverse = Color(0xFF131215),
    accent = Color(0xFFD7A046),
    accentSoft = Color(0x29D7A046),
    isDark = true,
    specimenStops = listOf(
        0.00f to Color(0xFF19181C),
        0.46f to Color(0xFF524637),
        0.64f to Color(0xFFD7A046),
        1.00f to Color(0xFFF5E3BC),
    ),
    shadeHexes = listOf("#19181C", "#524637", "#D7A046", "#F5E3BC"),
)

fun paletteFor(theme: AppTheme): LowfreqColors = when (theme) {
    AppTheme.VOID -> VoidPalette
    AppTheme.PAPER -> PaperPalette
    AppTheme.SHINONOME -> ShinonomePalette
    AppTheme.TOKIWA -> TokiwaPalette
    AppTheme.BOTAN -> BotanPalette
    AppTheme.SHIRAYUKI -> ShirayukiPalette
    AppTheme.HOTARU -> HotaruPalette
    AppTheme.SUMIRE -> SumirePalette
    AppTheme.MOMIJI -> MomijiPalette
    AppTheme.KUROSHIO -> KuroshioPalette
    AppTheme.TOKI -> TokiPalette
    AppTheme.KINTSUGI -> KintsugiPalette
}
