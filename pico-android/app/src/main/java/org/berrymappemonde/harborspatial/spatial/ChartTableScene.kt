package org.berrymappemonde.harborspatial.spatial

import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.metersToDp
import org.berrymappemonde.harborspatial.data.LoadedBundle
import org.berrymappemonde.harborspatial.geo.Projection
import org.berrymappemonde.harborspatial.geo.View
import org.berrymappemonde.harborspatial.ui.SafetyBanner
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions

private const val TAG = "HarborSpatial"
private val LABEL_IDS = listOf("label_ajaccio", "label_marigot", "label_gap", "label_border", "panel_left", "panel_right", "banner")

/** Chart canvas on an easel in a volumetric container: corridor, beacons, animated corridor -> harbour zoom, 3D evidence panels in front at eye height. */
@Composable
fun ChartTableScene(data: LoadedBundle, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val layout = remember(data) { SceneLayout(data.bundle) }
    val scene = remember(data) { SceneEntities(layout, data) }
    var target by remember { mutableStateOf<String?>(null) } // null = overview (corridor scale)
    var settled by remember { mutableStateOf<String?>("overview") }
    var view by remember { mutableStateOf(layout.overview) }
    val progress = remember { Animatable(1f) }
    val attached = remember { HashMap<String, Entity>() }

    // Runtime dp<->metre ratio, logged once for the emulator check (README "dp <-> metre verification").
    val oneMetreDp = 1.0f.metersToDp
    LaunchedEffect(Unit) { Log.i(TAG, "1.0f.metersToDp = $oneMetreDp") }
    // Explicit world size (0.80 × 0.56 m) at the window density, so hit-testing lines up with the pixels.
    // Slightly larger type (fontScale 1.25) so the copy stays readable at 0.78 m.
    val baseDensity = LocalDensity.current
    val panelDensity = Density(baseDensity.density, baseDensity.fontScale * 1.25f)
    val evidenceSize = with(baseDensity) {
        IntSize(
            (Dimensions.Easel.PANEL_WIDTH_M * oneMetreDp.value).dp.roundToPx(),
            (Dimensions.Easel.PANEL_HEIGHT_M * oneMetreDp.value).dp.roundToPx(),
        )
    }

    LaunchedEffect(target) {
        val to = target?.let { layout.views.getValue(it) } ?: layout.overview
        val from = view
        settled = null
        val farJump = from.s > layout.overview.s * 3 && to.s > layout.overview.s * 3 && to != from
        val legs = if (farJump) listOf(from to layout.overview, layout.overview to to) else listOf(from to to)
        val total = if (farJump) Dimensions.Motion.HARBOUR_TO_HARBOUR_MS else Dimensions.Motion.ZOOM_DURATION_MS
        legs.forEachIndexed { i, (a, b) ->
            val ms = if (farJump) (total * if (i == 0) 0.45f else 0.55f) else total
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = ms.toInt(), easing = LinearEasing)) {
                view = Projection.tweenView(a, b, Projection.easeInOutCubic(value.toDouble()))
            }
        }
        view = to
        settled = target ?: "overview"
    }

    val settledEscale = data.bundle.escales.firstOrNull { it.id == settled }
    Box(modifier) {
        SpatialView(
            modifier = Modifier.pointerInput(Unit) {
                // Native PICO OS 6 pointer / gaze-pinch tap on the beacons' collision shapes. No fake ray or controller.
                detectSpatialTapGesture(context = context, targetedToEntity = TargetEntity.any()) { tap ->
                    scene.escaleFor(tap.targetEntity)?.let { target = it }
                }
            },
            initial = { content, attachments ->
                scene.build()
                content.addEntity(scene.root)
                for (id in LABEL_IDS) attachments.entity(id)?.let { entity ->
                    if (id.startsWith("label_")) scene.attachOnTable(entity) else content.addEntity(entity)
                    attached[id] = entity
                }
                scene.apply(layout.overview)
            },
            update = { _, _ ->
                scene.apply(view) // `view` is Compose state read here, so SpatialView re-invokes update on every animation frame.
                placeAttachments(attached, layout, data, view, settled)
            },
            attachments = {
                for (e in data.bundle.escales) {
                    AttachmentPanel(id = "label_${e.id}") { BeaconLabel(e, data.evaluations.getValue(e.id)) { target = e.id } }
                }
                AttachmentPanel(id = "label_gap") { settledEscale?.let { GapLabel(data.evaluations.getValue(it.id)) } }
                AttachmentPanel(id = "label_border") { if (settled == "marigot") BorderLabel(data.bundle.zoneBorders.first().label) }
                AttachmentPanel(id = "panel_left", size = evidenceSize) { CompositionLocalProvider(LocalDensity provides panelDensity) { settledEscale?.let { OfficialSourcesPanel(it) } } }
                AttachmentPanel(id = "panel_right", size = evidenceSize) {
                    CompositionLocalProvider(LocalDensity provides panelDensity) {
                        settledEscale?.let { SpatialDiagnosisPanel(it, data.evaluations.getValue(it.id), data.bundle) { target = null } }
                    }
                }
                AttachmentPanel(id = "banner") { SafetyBanner(data.bundle.safetyBanner) }
            },
        )
    }
}

private fun Entity.place(p: V3, show: Boolean, pitchDeg: Double = 0.0, scale: Double = 1.0) {
    components.get<TransformComponent>()?.apply {
        setPosition(Vector3(p.x.toFloat(), p.y.toFloat(), p.z.toFloat()))
        setEulerAngles(EulerAngles(pitchDeg.toFloat(), 0f, 0f)) // +pitch turns the face downward, toward the eye
        setScaleVector(Vector3(scale.toFloat(), scale.toFloat(), scale.toFloat()))
    }
    enabled = show
}

/** Table-local metres: x east, y north on the surface, h along the normal (matches SceneEntities.apply). */
private fun Entity.placeOnTable(x: Double, y: Double, h: Double, show: Boolean) {
    components.get<TransformComponent>()?.setPosition(Vector3(x.toFloat(), h.toFloat(), (-y).toFloat()))
    enabled = show
}

private fun placeAttachments(a: Map<String, Entity>, layout: SceneLayout, data: LoadedBundle, v: View, settled: String?) {
    val atOverview = settled == "overview"
    for (e in data.bundle.escales) {
        val p = layout.local(v, e.routeStop.lon, e.routeStop.lat)
        a["label_${e.id}"]?.placeOnTable(p.x, p.y, layout.beaconTopM + 0.05, atOverview)
    }
    val esc = data.bundle.escales.firstOrNull { it.id == settled }
    val rec = esc?.primaryRecord
    if (esc != null && rec != null) {
        val s = layout.local(v, esc.routeStop.lon, esc.routeStop.lat)
        val r = layout.local(v, rec.lon, rec.lat)
        a["label_gap"]?.placeOnTable((s.x + r.x) / 2 - 0.12, (s.y + r.y) / 2, 0.03, true)
        val border = data.bundle.zoneBorders.firstOrNull { it.escaleId == esc.id }
        val sm = Projection.merc(esc.routeStop.lon, esc.routeStop.lat)
        val rm = Projection.merc(rec.lon, rec.lat)
        val crossing = border?.lines?.filter { it.mrgid == 8412 }?.firstNotNullOfOrNull { line ->
            line.coordinates.map { Projection.merc(it[0], it[1]) }.zipWithNext().firstNotNullOfOrNull { (c, d) -> Projection.segmentIntersection(sm, rm, c, d) }
        }
        crossing?.let { Projection.toLocal(v, it) }?.let { a["label_border"]?.placeOnTable(it.x + 0.16, it.y, 0.03, true) }
            ?: a["label_border"]?.placeOnTable(0.0, 0.0, 0.0, false)
        val pp = layout.panels
        a["panel_left"]?.place(pp.left, true, pp.pitchDeg, pp.scale)
        a["panel_right"]?.place(pp.right, true, pp.pitchDeg, pp.scale)
    } else {
        listOf("label_gap", "label_border").forEach { a[it]?.placeOnTable(0.0, 0.0, 0.0, false) }
        listOf("panel_left", "panel_right").forEach { a[it]?.place(V3(0.0, 0.0, 0.0), false) }
    }
    a["banner"]?.place(layout.tableToWorld(0.0, -layout.d / 2, 0.0).let { V3(it.x, it.y - SceneLayout.BANNER_DROP_M, it.z + 0.05) }, true)
}
