package lab.shell.ui

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import lab.shell.R

/** The Shell's typeface: Sofia Sans, bundled (its licence is in `tv/licenses/`), one variable font file for every weight. */
@OptIn(ExperimentalTextApi::class)
internal val ShellFont = FontFamily(
    listOf(FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.sofia_sans, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

/** Its narrow cut, in bold only, for the titles that run down the spines on the shelf. */
internal val SpineFont = FontFamily(Font(R.font.sofia_sans_condensed_bold, FontWeight.Bold))
