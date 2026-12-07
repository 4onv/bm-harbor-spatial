package org.berrymappemonde.harborspatial.spatial

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import org.berrymappemonde.harborspatial.data.Bundle
import org.berrymappemonde.harborspatial.data.Escale
import org.berrymappemonde.harborspatial.geo.P2
import org.berrymappemonde.harborspatial.geo.Projection
import org.berrymappemonde.harborspatial.geo.View
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions

/** World point in the volume's content space: metres, x right, y up, z toward the user. */
data class V3(val x: Double, val y: Double, val z: Double)

/**
 * Pure placement maths (no PICO import, unit-tested). All inputs are token metres.
 * The volume centre is assumed at eye height, `ASSUMED_VOLUME_DISTANCE_M` in front of the user, so the canvas centre sits
 * at (Easel.CENTER_HEIGHT_M - eye_height_m) and (volume distance - Table.DISTANCE_M) relative to it, i.e. canvas centre z = ASSUMED_VOLUME_DISTANCE_M - Table.DISTANCE_M.
 * Calibrated on the PICO OS 6 emulator (PICO Emulator 6.3.0, PICO OS 0.11.53, Spatial SDK 6.3.4, 2026-12-06): `1.0f.metersToDp = 1250.0.dp`;
 * ASSUMED_VOLUME_DISTANCE_M = 1.1 kept (no change needed).
 *
 * The map is a canvas on an easel: `Dimensions.Easel.TILT_DEG` (80°) from horizontal, so it is near-vertical, leans back a little
 * and faces the user. Its centre is at `Easel.CENTER_HEIGHT_M` (1.30 m: between chest and eye height for the 1.52 m eye height token),
 * so for a straight-ahead gaze at 1.1 m the canvas spans about 0.8 m to 1.8 m (about -34° to +16° of gaze elevation).
 * ONE detail panel per port floats in front of the canvas (it merges the former left "official sources" and right
 * "spatial diagnosis" panels): `Easel.PANEL_WIDTH_M` x `PANEL_HEIGHT_M` (1.0 x 0.92 m), centred at `PANEL_CENTER_HEIGHT_M` (1.45 m, eye
 * height), `PANEL_FORWARD_M` (0.32 m toward the user, so about 0.78 m away) and `PANEL_CENTER_X_M` (0.5 m to the right), turned toward the
 * eye. The harbour views are shifted `FOCUS_SHIFT_LEFT_M` to the left so the harbour stays visible beside the panel. The panel keeps
 * the 1:1 texture (explicit size in metres at window density, scale 1.0: hit-testing relies on it).
 * Beacons, route and surface labels are children of the canvas transform.
 */
class SceneLayout(bundle: Bundle) {
    val w = Dimensions.Table.WIDTH_M.toDouble()
    val d = Dimensions.Table.DEPTH_M.toDouble()
    val tiltDeg = Dimensions.Easel.TILT_DEG.toDouble()
    val tilt = Math.toRadians(tiltDeg)
    val tableCenter = V3(
        0.0,
        (Dimensions.Easel.CENTER_HEIGHT_M - Dimensions.Camera.EYE_HEIGHT_M).toDouble(),
        ASSUMED_VOLUME_DISTANCE_M - Dimensions.Table.DISTANCE_M,
    )
    val overview: View = Projection.viewFromBbox(bundle.corridor.overviewView.bbox, w, d)
    val views: Map<String, View> = bundle.escales.associate { it.id to Projection.viewFromBbox(it.harbourView.bbox, w, d, SHIFT_NEAR, Dimensions.Easel.FOCUS_SHIFT_LEFT_M.toDouble()) }
    val beaconTopM = (Dimensions.Beacon.HEIGHT_M + Dimensions.Beacon.RADIUS_M * 1.25f).toDouble()

    /** Canvas frame (x east, y up the canvas, h along the normal) to volume space. Top edge (+y) is raised and leans back. */
    fun tableToWorld(x: Double, y: Double, h: Double = 0.0): V3 = V3(
        tableCenter.x + x,
        tableCenter.y + y * sin(tilt) + h * cos(tilt),
        tableCenter.z - y * cos(tilt) + h * sin(tilt),
    )

    /** Unit normal of the canvas face (towards the user: +z). */
    fun canvasNormal(): V3 = V3(0.0, cos(tilt), sin(tilt))

    /**
     * The merged detail panel in volume space: centre, pitch (+ turns the face downward toward the eye), yaw (turns it toward the eye
     * when it sits to one side; negative for a panel on the right), and its vertical / horizontal / depth extents (corners included).
     */
    data class PanelPlacement(
        val centre: V3, val pitchDeg: Double, val yawDeg: Double, val widthM: Double, val heightM: Double, val textScale: Double,
        val bottomY: Double, val topY: Double, val minX: Double, val maxX: Double, val maxAbsZ: Double, val scale: Double,
    ) {
        val readingDistanceM: Double get() = ASSUMED_VOLUME_DISTANCE_M - centre.z
    }

    val panel: PanelPlacement = run {
        val e = Dimensions.Easel
        val c = V3(e.PANEL_CENTER_X_M.toDouble(), (e.PANEL_CENTER_HEIGHT_M - Dimensions.Camera.EYE_HEIGHT_M).toDouble(), e.PANEL_FORWARD_M.toDouble())
        val yaw = -Math.toDegrees(atan2(c.x, ASSUMED_VOLUME_DISTANCE_M - c.z))
        val hw = e.PANEL_WIDTH_M / 2.0
        val hh = e.PANEL_HEIGHT_M / 2.0
        val yr = Math.toRadians(yaw)
        // Panel plane: right axis = (cos yaw, 0, -sin yaw); corners at +-hw along it (thickness ignored).
        val xs = listOf(-hw, hw).map { c.x + it * cos(yr) }
        val zs = listOf(-hw, hw).map { c.z - it * sin(yr) }
        PanelPlacement(
            c, e.PANEL_PITCH_DEG.toDouble(), yaw, e.PANEL_WIDTH_M.toDouble(), e.PANEL_HEIGHT_M.toDouble(), e.PANEL_TEXT_SCALE.toDouble(),
            c.y - hh, c.y + hh, xs.min(), xs.max(), zs.maxOf { abs(it) }, 1.0 / e.PANEL_PIXEL_SCALE,
        )
    }

    /** Volume size (metres) enclosing the canvas, ledge, panels and banner, centred on the volume origin. */
    fun volumeSizeM(): V3 {
        val bezel = Dimensions.Table.BEZEL_M
        val ledge = Dimensions.Easel.LEDGE_DEPTH_M.toDouble()
        val thick = Dimensions.Table.THICKNESS_M.toDouble()
        // Corners of the canvas box (bezel included) from its back (h = -thickness) to the front of the ledge (h = +ledge depth).
        val ys = listOf(-d / 2 - bezel, d / 2 + bezel)
        val hs = listOf(-thick, ledge)
        val corners = ys.flatMap { y -> hs.map { h -> tableToWorld(0.0, y, h) } }
        val nearEdge = tableToWorld(0.0, -d / 2 - bezel, -thick)
        val bottom = nearEdge.y - BANNER_DROP_M - 0.1
        val halfH = max(abs(bottom), abs(panel.topY)) + 0.05
        val halfW = max(w / 2 + bezel, max(abs(panel.minX), abs(panel.maxX))) + 0.05
        val halfD = max(corners.maxOf { abs(it.z) }, panel.maxAbsZ) + 0.15
        return V3(2 * halfW, 2 * halfH, 2 * halfD)
    }

    fun local(v: View, lon: Double, lat: Double): P2 = Projection.toLocal(v, Projection.merc(lon, lat))

    companion object {
        const val ASSUMED_VOLUME_DISTANCE_M = 1.1
        const val SHIFT_NEAR = 0.06
        const val HALO_THICKNESS_M = 0.006
        const val MARKER_TOP_M = 0.03
        const val BANNER_DROP_M = 0.12
    }
}
