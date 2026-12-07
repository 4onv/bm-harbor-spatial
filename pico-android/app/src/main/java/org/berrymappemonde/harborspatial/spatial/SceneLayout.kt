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
 * The volume centre is assumed at eye height, `ASSUMED_VOLUME_DISTANCE_M` in front of the user, so the table sits
 * at (height_m - eye_height_m) and (volume distance - distance_m) relative to it, i.e. table centre z = ASSUMED_VOLUME_DISTANCE_M - Table.DISTANCE_M.
 * Calibrated on the PICO OS 6 emulator (PICO Emulator 6.3.0, PICO OS 0.11.53, Spatial SDK 6.3.4, 2026-12-06): `1.0f.metersToDp = 1250.0.dp`;
 * with ASSUMED_VOLUME_DISTANCE_M = 1.1 the table is whole in the volume at arm's reach. Value kept at 1.1 (no change needed).
 * Table tilt is `Dimensions.Table.TILT_DEG` (35°, lectern-style, raised from the 22° token so the chart face is readable
 * from a standing/seated eye-height gaze looking straight ahead; beacons, route and surface labels follow the table transform).
 */
class SceneLayout(bundle: Bundle) {
    val w = Dimensions.Table.WIDTH_M.toDouble()
    val d = Dimensions.Table.DEPTH_M.toDouble()
    val tilt = Math.toRadians(Dimensions.Table.TILT_DEG.toDouble())
    val tableCenter = V3(
        0.0,
        (Dimensions.Table.HEIGHT_M - Dimensions.Camera.EYE_HEIGHT_M).toDouble(),
        ASSUMED_VOLUME_DISTANCE_M - Dimensions.Table.DISTANCE_M,
    )
    val overview: View = Projection.viewFromBbox(bundle.corridor.overviewView.bbox, w, d)
    val views: Map<String, View> = bundle.escales.associate { it.id to Projection.viewFromBbox(it.harbourView.bbox, w, d, SHIFT_NEAR) }
    val beaconTopM = (Dimensions.Beacon.HEIGHT_M + Dimensions.Beacon.RADIUS_M * 1.25f).toDouble()

    /** Table frame (x east, y north on the surface, h along the normal) to volume space. Far edge (+y) is raised. */
    fun tableToWorld(x: Double, y: Double, h: Double = 0.0): V3 = V3(
        tableCenter.x + x,
        tableCenter.y + y * sin(tilt) + h * cos(tilt),
        tableCenter.z - y * cos(tilt) + h * sin(tilt),
    )

    /** Highest point (volume y) of the halo rings, record marker and beacon of an escale at its harbour scale. */
    fun placeTopY(e: Escale): Double {
        val v = views.getValue(e.id)
        val rec = e.primaryRecord
        var top = tableToWorld(0.0, Projection.toLocal(v, Projection.merc(e.routeStop.lon, e.routeStop.lat)).y, beaconTopM).y
        if (rec != null) {
            val c = Projection.toLocal(v, Projection.merc(rec.lon, rec.lat))
            val r = Projection.metresToMerc(e.uncertaintyProfile.sigmaXyM.max, rec.lat) * v.s
            val haloFarY = minOf(c.y + r, d / 2) // rings are clipped to the table edge
            top = max(top, tableToWorld(0.0, haloFarY, HALO_THICKNESS_M).y)
            top = max(top, tableToWorld(0.0, c.y, MARKER_TOP_M).y)
        }
        return top
    }

    data class PanelPlacement(val left: V3, val right: V3, val bottomY: Double, val clearance: Double)

    fun panelPlacement(e: Escale): PanelPlacement {
        val bottom = placeTopY(e) + Dimensions.Panel.CLEARANCE_ABOVE_HALO_M
        val cy = bottom + Dimensions.Panel.HEIGHT_M / 2
        val z = tableCenter.z - Dimensions.Panel.BACK_OFFSET_M
        val dx = (Dimensions.Panel.WIDTH_M + Dimensions.Panel.GAP_M) / 2.0
        return PanelPlacement(V3(-dx, cy, z), V3(dx, cy, z), bottom, bottom - placeTopY(e))
    }

    /** Volume size (metres) enclosing the table, panels and banner, centred on the volume origin. */
    fun volumeSizeM(escales: List<Escale>): V3 {
        val tops = escales.map { panelPlacement(it).bottomY + Dimensions.Panel.HEIGHT_M }
        val nearEdge = tableToWorld(0.0, -d / 2, -Dimensions.Table.THICKNESS_M.toDouble())
        val bottom = nearEdge.y - BANNER_DROP_M - 0.1
        val halfH = max(abs(bottom), tops.maxOf { abs(it) }) + 0.05
        val halfW = max(w / 2 + Dimensions.Table.BEZEL_M, Dimensions.Panel.WIDTH_M + Dimensions.Panel.GAP_M / 2.0) + 0.05
        val halfD = max(abs(nearEdge.z), abs(tableToWorld(0.0, d / 2).z)) + 0.1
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
