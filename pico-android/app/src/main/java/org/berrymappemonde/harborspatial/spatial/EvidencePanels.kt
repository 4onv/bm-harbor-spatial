package org.berrymappemonde.harborspatial.spatial

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.platform.metersToDp
import java.net.URI
import java.net.URLDecoder
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.data.Zone
import org.berrymappemonde.harborspatial.domain.Evaluation
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions

// Same copy as spatial-workbench-web/src/ui/panels.tsx (ClearanceSection-faithful left panel).

fun hostOf(url: String): String = runCatching { URI(url).host.removePrefix("www.") }.getOrDefault(url)

fun titleOf(url: String): String = runCatching {
    val leaf = URLDecoder.decode(URI(url).path, "UTF-8").split("/").lastOrNull { it.isNotEmpty() } ?: ""
    leaf.replace(Regex("[-_]+"), " ").replace(Regex("\\.\\w+$"), "").trim().replaceFirstChar { it.uppercase() }.ifEmpty { hostOf(url) }
}.getOrDefault(hostOf(url))

fun formatDate(iso: String): String = runCatching {
    val d = if (iso.length == 10) java.time.LocalDate.parse(iso) else OffsetDateTime.parse(iso).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate()
    d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK))
}.getOrDefault(iso)

private fun band(value: Double?, review: Double, block: Double, unit: String): Pair<Verdict, String> = when {
    value == null || value < 0 -> Verdict.NEEDS_REVIEW to "date invalid"
    value > block -> Verdict.BLOCKED to "over ${block.toInt()} $unit"
    value >= review -> Verdict.NEEDS_REVIEW to "${review.toInt()}–${block.toInt()} $unit"
    else -> Verdict.READY to "under ${review.toInt()} $unit"
}

@Composable
private fun PanelFrame(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(Harbor.panel, RoundedCornerShape(14.dp))
            .border(1.dp, Harbor.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HText(title.uppercase(), Harbor.type.meta, Harbor.fg2)
        content()
    }
}

@Composable
fun VerdictChip(verdict: Verdict) {
    val c = Harbor.status(verdict)
    Row(Modifier.background(c.copy(alpha = 0.14f), RoundedCornerShape(50)).border(1.dp, c, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp)) {
        HText(verdict.name, Harbor.type.title, Harbor.statusFg(verdict))
    }
}

@Composable
fun BeaconLabel(e: Escale, ev: Evaluation, onSelect: () -> Unit) {
    // Also selectable as a native Button; the beacon itself is selectable through its collision shape.
    Button(onClick = onSelect, colors = ButtonDefaults.buttonColors(containerColor = Harbor.abyss, contentColor = Harbor.text)) {
        HText("${e.name} · ${ev.verdict.name}", Harbor.type.title, Harbor.statusFg(ev.verdict))
    }
}

@Composable
fun GapLabel(ev: Evaluation) {
    Row(Modifier.background(Harbor.abyss, RoundedCornerShape(50)).border(2.dp, Harbor.status(ev.verdict), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp)) {
        HText("${ev.gapKmDisplay} km", Harbor.type.panelTitle, Harbor.statusFg(ev.verdict))
    }
}

@Composable
fun BorderLabel(text: String) {
    Row(Modifier.background(Harbor.abyss, RoundedCornerShape(6.dp)).border(2.dp, Harbor.borderHighlight, RoundedCornerShape(6.dp)).padding(8.dp)) {
        HText(text.uppercase(), Harbor.type.meta, Harbor.borderHighlight)
    }
}

@Composable
private fun ZoneLine(label: String, zone: Zone?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HText(label, Harbor.type.meta, Harbor.fg3)
        HText(zone?.let { "${it.geoname} · ${it.sovereign} · MRGID ${it.mrgid}" + if (it.matchMethod == "nearest-boundary") " *" else "" } ?: "Unknown zone", Harbor.type.body, Harbor.fg)
    }
}

@Composable
fun OfficialSourcesPanel(e: Escale) = PanelFrame("Official sources & EEZ") {
    val rec = e.primaryRecord
    HText("Clearance", Harbor.type.title, Harbor.fg)
    if (rec == null) {
        HText("No official record is available for this escale.", Harbor.type.body, Harbor.fg2)
    } else {
        HText("Official port of entry · " + listOfNotNull(rec.name, rec.zoneName).joinToString(", "), Harbor.type.body, Harbor.fg2)
        HText("Last checked ${formatDate(rec.extractedAt)}", Harbor.type.meta, Harbor.fg3)
        val urls = rec.sourceUrls.filter { it.startsWith("http://") || it.startsWith("https://") }
        if (urls.isNotEmpty()) {
            HText("Official sources for this port", Harbor.type.meta, Harbor.fg3)
            urls.forEach { url ->
                Column(Modifier.background(Harbor.raised, RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    HText(titleOf(url), Harbor.type.body, Harbor.fg)
                    HText(hostOf(url), Harbor.type.meta, Harbor.fg3) // shown as text, never fetched
                }
            }
        }
    }
    HText("EEZ: Flanders Marine Institute, Marine Regions v12, CC-BY 4.0", Harbor.type.meta, Harbor.fg3)
    ZoneLine("Record", rec?.zone)
    ZoneLine("Stop", e.stopZone)
    if (e.stopZone?.matchMethod == "nearest-boundary") {
        HText("* nearest EEZ boundary: the stop falls on land in the simplified outline.", Harbor.type.meta, Harbor.fg3)
    }
    if (e.hiddenRecords.isNotEmpty()) {
        val n = e.hiddenRecords.size
        val reasons = e.hiddenRecords.mapNotNull { it.hiddenReason }.distinct().joinToString(", ")
        HText("$n other ${if (n == 1) "record" else "records"} hidden: $reasons.", Harbor.type.meta, Harbor.fg3)
    }
}

@Composable
private fun Metric(label: String, value: String, band: Pair<Verdict, String>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HText(label, Harbor.type.meta, Harbor.fg3)
        HText(value, Harbor.type.title, Harbor.fg)
        HText("${band.first.name} · ${band.second}", Harbor.type.meta, Harbor.statusFg(band.first))
    }
}

@Composable
fun SpatialDiagnosisPanel(e: Escale, ev: Evaluation, bundle: Bundle, onBack: () -> Unit) = PanelFrame("Spatial diagnosis") {
    val th = bundle.thresholds
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        VerdictChip(ev.verdict)
        HText("${e.name} · reference date ${formatDate(bundle.referenceDate)}", Harbor.type.meta, Harbor.fg3)
    }
    if (ev.reasons.isEmpty()) HText("No blocking or review reason.", Harbor.type.body, Harbor.fg2)
    ev.reasons.forEach { HText("• ${it.label}", Harbor.type.body, Harbor.fg) }
    ev.gapKm?.let { Metric("Gap", "${ev.gapKmDisplay} km", band(it, th.reviewGapKm, th.blockGapKm, "km")) }
    if (e.primaryRecord != null) {
        Metric("Source age", ev.ageDays?.let { "$it days" } ?: "invalid", band(ev.ageDays?.toDouble(), th.reviewAgeDays, th.blockAgeDays, "days"))
    }
    val zm = ev.zoneMatch
    HText(
        "Zone match  " + (if (zm == null) "n/a" else if (zm) "Yes" else "No") +
            "   stop MRGID ${e.stopZone?.mrgid ?: "?"} ${if (zm == true) "=" else "≠"} record MRGID ${e.primaryRecord?.mrgid ?: "?"}",
        Harbor.type.body, if (zm == true) Harbor.statusFg(Verdict.READY) else Harbor.statusFg(Verdict.BLOCKED),
    )
    bundle.navimapProfiles.profiles[e.uncertaintyProfile.id]?.let { p ->
        Column(Modifier.background(Harbor.raised, RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            HText("NaviMap-Ground · ${p.label}", Harbor.type.meta, Harbor.fg3)
            HText("σ ${p.sigmaXyM.typical.toInt()} m (${p.sigmaXyM.min.toInt()}–${p.sigmaXyM.max.toInt()} m)   CATZOC ${p.s57.catzoc}   QUAPOS ${p.s57.quapos}", Harbor.type.body, Harbor.fg)
            HText("Demo assignment: drives the halo only, never the verdict.", Harbor.type.meta, Harbor.fg3)
        }
    }
    Button(
        onClick = onBack,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).spatialHoverEffect(),
        colors = ButtonDefaults.buttonColors(containerColor = Harbor.raised, contentColor = Harbor.fg),
    ) {
        HText("← Back to overview", Harbor.type.body, Harbor.fg)
    }
}
