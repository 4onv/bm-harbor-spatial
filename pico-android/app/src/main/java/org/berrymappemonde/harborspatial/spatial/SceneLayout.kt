package org.berrymappemonde.harborspatial.spatial

import kotlin.math.abs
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
 * The two evidence panels float in front of the canvas, at `Easel.PANEL_CENTER_HEIGHT_M` (1.48 m, near eye height) and
 * `Easel.PANEL_FORWARD_M` (0.32 m toward the user, so about 0.78 m away): large enough to read and to click, without
 * exceeding the ~2.16 m PICO volume width (they overlap the canvas in X but sit closer, so the centre of the map stays visible).
 * They use an explicit `AttachmentPanel` size in metres so the texture matches the world size and the type stays sharp.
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
    val views: Map<String, View> = bundle.escales.associate { it.id to Projection.viewFromBbox(it.harbourView.bbox, w, d, SHIFT_NEAR) }
    val beaconTopM = (Dimensions.Beacon.HEIGHT_M + Dimensions.Beacon.RADIUS_M * 1.25f).toDouble()

    /** Canvas frame (x east, y up the canvas, h along the normal) to volume space. Top edge (+y) is raised and leans back. */
    fun tableToWorld(x: Double, y: Double, h: Double = 0.0): V3 = V3(
        tableCenter.x + x,
        tableCenter.y + y * sin(tilt) + h * cos(tilt),
        tableCenter.z - y * cos(tilt) + h * sin(tilt),
    )

    /** Unit normal of the canvas face (towards the user: +z). */
    fun canvasNormal(): V3 = V3(0.0, cos(tilt), sin(tilt))

    /** Panel centres in volume space (in front of the canvas, near eye height), slightly pitched toward the eye. */
    data class PanelPlacement(val left: V3, val right: V3, val pitchDeg: Double, val bottomY: Double, val topY: Double, val halfSpanX: Double, val scale: Double)

    val panels: PanelPlacement = run {
        val e = Dimensions.Easel
        val cy = (e.PANEL_CENTER_HEIGHT_M - Dimensions.Camera.EYE_HEIGHT_M).toDouble()
        val cz = e.PANEL_FORWARD_M.toDouble()
        val dx = (e.PANEL_WIDTH_M + e.PANEL_GAP_M) / 2.0
        val halfH = e.PANEL_HEIGHT_M / 2.0
        val scale = 1.0 / e.PANEL_PIXEL_SCALE
        PanelPlacement(
            V3(-dx, cy, cz), V3(dx, cy, cz),
            e.PANEL_PITCH_DEG.toDouble(), cy - halfH, cy + halfH, dx + e.PANEL_WIDTH_M / 2.0, scale,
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
        val halfH = max(abs(bottom), abs(panels.topY)) + 0.05
        val halfW = max(w / 2 + bezel, panels.halfSpanX) + 0.05
        val halfD = max(corners.maxOf { abs(it.z) }, abs(panels.left.z)) + 0.15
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
