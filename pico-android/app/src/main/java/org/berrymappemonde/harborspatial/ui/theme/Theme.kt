package org.berrymappemonde.harborspatial.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import org.berrymappemonde.harborspatial.R
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.TypeScale.SpatialPx as S

/** Compose mapping of the generated HarborTokens (palettes, spatial type scale, Manrope OFL). */
object Harbor {
    val manrope = FontFamily(
        Font(R.font.manrope_400, FontWeight.Normal),
        Font(R.font.manrope_500, FontWeight.Medium),
        Font(R.font.manrope_600, FontWeight.SemiBold),
        Font(R.font.manrope_700, FontWeight.Bold),
    )

    val panel = Color(HarborTokens.PanelPalette.PANEL)
    val raised = Color(HarborTokens.PanelPalette.RAISED)
    val line = Color(HarborTokens.PanelPalette.LINE)
    val fg = Color(HarborTokens.PanelPalette.FG)
    val fg2 = Color(HarborTokens.PanelPalette.FG_2)
    val fg3 = Color(HarborTokens.PanelPalette.FG_3)
    val abyss = Color(HarborTokens.ChartPalette.ABYSS)
    val text = Color(HarborTokens.ChartPalette.TEXT)
    val borderHighlight = Color(HarborTokens.ChartPalette.BORDER_HIGHLIGHT)
    val amber = Color(HarborTokens.ChartPalette.GLOW_AMBER or 0xFF000000)

    fun status(v: Verdict): Color = Color(
        when (v) {
            Verdict.READY -> HarborTokens.Status.READY
            Verdict.NEEDS_REVIEW -> HarborTokens.Status.NEEDS_REVIEW
            Verdict.BLOCKED -> HarborTokens.Status.BLOCKED
        },
    )

    fun statusFg(v: Verdict): Color = Color(
        when (v) {
            Verdict.READY -> HarborTokens.Status.READY_FG
            Verdict.NEEDS_REVIEW -> HarborTokens.Status.NEEDS_REVIEW_FG
            Verdict.BLOCKED -> HarborTokens.Status.BLOCKED_FG
        },
    )

    data class Style(val size: Float, val lineHeight: Float, val weight: Float)

    object type {
        // Nested objects are reached through the import alias S (a value reference `s.PanelTitle` does not compile).
        val panelTitle = Style(S.PanelTitle.SIZE, S.PanelTitle.LINE_HEIGHT, S.PanelTitle.WEIGHT)
        val title = Style(S.Title.SIZE, S.Title.LINE_HEIGHT, S.Title.WEIGHT)
        val body = Style(S.Body.SIZE, S.Body.LINE_HEIGHT, S.Body.WEIGHT)
        val meta = Style(S.Meta.SIZE, S.Meta.LINE_HEIGHT, S.Meta.WEIGHT)
    }
}

/** Single text entry point over com.pico.spatial.ui.design.Text (color, fontSize, fontWeight, fontFamily, lineHeight). */
@Composable
fun HText(text: String, style: Harbor.Style, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = style.size.sp,
        lineHeight = style.lineHeight.sp,
        fontWeight = FontWeight(style.weight.toInt()),
        fontFamily = Harbor.manrope,
    )
}
