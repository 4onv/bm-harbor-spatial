package org.berrymappemonde.harborspatial.geo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan
import org.berrymappemonde.harborspatial.domain.HarborEvaluator

// Port of spatial-workbench-web/src/geo/projection.ts (Web Mercator in km, table metres per km).

data class View(val cx: Double, val cy: Double, val s: Double)

data class P2(val x: Double, val y: Double)

object Projection {
    private const val R = HarborEvaluator.EARTH_RADIUS_KM

    fun merc(lon: Double, lat: Double): P2 = P2(lon * PI / 180 * R, R * ln(tan(PI / 4 + lat * PI / 360)))

    /** Fits a lon/lat bbox in a W x D table (contain); shiftNear moves content toward the near edge, shiftLeft (metres) toward the left edge. */
    fun viewFromBbox(bbox: List<Double>, w: Double, d: Double, shiftNear: Double = 0.0, shiftLeft: Double = 0.0): View {
        val a = merc(bbox[0], bbox[1])
        val b = merc(bbox[2], bbox[3])
        val s = min(w / (b.x - a.x), d / (b.y - a.y))
        return View((a.x + b.x) / 2 + shiftLeft / s, (a.y + b.y) / 2 + shiftNear * d / s, s)
    }

    fun easeInOutCubic(t: Double): Double = if (t < 0.5) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

    fun tweenView(a: View, b: View, e: Double): View {
        val zoomIn = b.s >= a.s
        val ax = if (zoomIn) b.cx else a.cx
        val ay = if (zoomIn) b.cy else a.cy
        val p0 = if (zoomIn) P2((ax - a.cx) * a.s, (ay - a.cy) * a.s) else P2(0.0, 0.0)
        val p1 = if (zoomIn) P2(0.0, 0.0) else P2((ax - b.cx) * b.s, (ay - b.cy) * b.s)
        val s = exp(ln(a.s) + (ln(b.s) - ln(a.s)) * e)
        val px = p0.x + (p1.x - p0.x) * e
        val py = p0.y + (p1.y - p0.y) * e
        return View(ax - px / s, ay - py / s, s)
    }

    fun toLocal(v: View, m: P2): P2 = P2((m.x - v.cx) * v.s, (m.y - v.cy) * v.s)

    fun metresToMerc(metres: Double, lat: Double): Double = metres / 1000 / cos(lat * PI / 180)

    /** Liang-Barsky clip of a segment to |x| <= hw, |y| <= hd. */
    fun clip(a: P2, b: P2, hw: Double, hd: Double): Pair<P2, P2>? {
        var t0 = 0.0
        var t1 = 1.0
        val dx = b.x - a.x
        val dy = b.y - a.y
        for ((p, q) in listOf(-dx to a.x + hw, dx to hw - a.x, -dy to a.y + hd, dy to hd - a.y)) {
            if (p == 0.0) {
                if (q < 0) return null
                continue
            }
            val t = q / p
            if (p < 0) t0 = maxOf(t0, t) else t1 = minOf(t1, t)
            if (t0 > t1) return null
        }
        return P2(a.x + t0 * dx, a.y + t0 * dy) to P2(a.x + t1 * dx, a.y + t1 * dy)
    }

    fun segmentIntersection(a: P2, b: P2, c: P2, d: P2): P2? {
        val den = (b.x - a.x) * (d.y - c.y) - (b.y - a.y) * (d.x - c.x)
        if (den == 0.0) return null
        val t = ((c.x - a.x) * (d.y - c.y) - (c.y - a.y) * (d.x - c.x)) / den
        val u = ((c.x - a.x) * (b.y - a.y) - (c.y - a.y) * (b.x - a.x)) / den
        return if (t in 0.0..1.0 && u in 0.0..1.0) P2(a.x + t * (b.x - a.x), a.y + t * (b.y - a.y)) else null
    }
}
