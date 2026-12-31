package com.vinijnq.diari.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.R

/**
 * Literata at one size. The font carries drawings for small and large sizes, and [optical] picks the one
 * made for the size it is shown at: sturdy for reading, sharp for the big day number.
 */
data class Cut(val size: Int, val weight: Int, val optical: Int) {
    val variation: String get() = "'wght' $weight, 'opsz' $optical"
}

/** Light letters on a dark page look heavier than they are, so they are drawn a little thinner. */
class DiariCuts(dark: Boolean) {
    val day = Cut(62, if (dark) 460 else 500, 60)
    val title = Cut(34, if (dark) 460 else 500, 34)
    val weekday = Cut(16, if (dark) 570 else 600, 16)
    val month = Cut(15, if (dark) 380 else 400, 15)
    val body = Cut(19, if (dark) 380 else 400, 19)
    val question = Cut(17, if (dark) 430 else 450, 17)
    val hint = Cut(14, if (dark) 380 else 400, 14)
    val listDay = Cut(28, if (dark) 460 else 500, 28)
    val listLine = Cut(17, if (dark) 380 else 400, 17)
}

/** Measures shared by the page that is written on and the pages that are only drawn. */
object Rhythm {
    val margin = 28.dp
    val column = 560.dp
    val line = 30.67.sp
    val questionLine = 24.67.sp

    /** Space between paragraphs, and the extra that a long pause adds, in sp. */
    const val PARAGRAPH = 14f
    const val PAUSE = 12f

    /** Kept free under the text, in sp, so a new line is seen before the page has grown for it. */
    val room get() = line.value + PARAGRAPH + PAUSE
}

@Composable
fun rememberCuts(): DiariCuts {
    val dark = DiariTheme.colors.dark
    return remember(dark) { DiariCuts(dark) }
}

@Composable
fun rememberStyle(cut: Cut, lineHeight: TextUnit = TextUnit.Unspecified): TextStyle = remember(cut, lineHeight) {
    @OptIn(ExperimentalTextApi::class)
    TextStyle(
        fontFamily = FontFamily(
            Font(
                R.font.literata,
                weight = FontWeight(cut.weight),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(cut.weight),
                    FontVariation.Setting("opsz", cut.optical.toFloat()),
                ),
            ),
        ),
        fontWeight = FontWeight(cut.weight),
        fontSize = cut.size.sp,
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}
