package org.berrymappemonde.harborspatial

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.berrymappemonde.harborspatial.data.BundleException
import org.berrymappemonde.harborspatial.data.BundleParser
import org.berrymappemonde.harborspatial.domain.EvaluatorInput
import org.berrymappemonde.harborspatial.domain.HarborEvaluator
import org.berrymappemonde.harborspatial.domain.ReasonCode
import org.berrymappemonde.harborspatial.domain.Verdict
import org.berrymappemonde.harborspatial.spatial.SceneLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private fun resource(name: String): String =
    requireNotNull(HarborEvaluatorVectorsTest::class.java.classLoader!!.getResource(name)) {
        "$name missing from test resources: run python3 scripts/sync_shared.py"
    }.readText(Charsets.UTF_8)

@Serializable
private data class Expected(
    val verdict: String,
    val reasons: List<String>,
    @SerialName("gap_km_display") val gapKmDisplay: String?,
    @SerialName("age_days") val ageDays: Long?,
    @SerialName("zone_match") val zoneMatch: Boolean?,
)

@Serializable
private data class Vector(val id: String, val input: EvaluatorInput, val expected: Expected)

@Serializable
private data class VectorsFile(val schema: String, val conventions: Map<String, kotlinx.serialization.json.JsonElement>, val vectors: List<Vector>)

class HarborEvaluatorVectorsTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val file = json.decodeFromString(VectorsFile.serializer(), resource("evaluator_test_vectors.json"))

    @Test
    fun reasonOrderMatchesConventions() {
        val order = json.decodeFromJsonElement(ListSerializer(String.serializer()), file.conventions.getValue("reason_order"))
        assertEquals(order, ReasonCode.ORDER.map { it.name })
    }

    @Test
    fun everySharedVectorPasses() {
        assertTrue("no vectors loaded", file.vectors.isNotEmpty())
        val failures = file.vectors.mapNotNull { v ->
            val out = HarborEvaluator.evaluate(v.input)
            val actual = Expected(out.verdict.name, out.reasons.map { it.name }, out.gapKmDisplay, out.ageDays, out.zoneMatch)
            if (actual == v.expected) null else "${v.id}: expected ${v.expected}, got $actual"
        }
        assertTrue("${failures.size}/${file.vectors.size} vectors failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}

class BundleEscalesTest {
    private val loaded = BundleParser.parse(resource("harbor_spatial_bundle.json"))

    @Test
    fun ajaccioIsReady() {
        val ev = loaded.evaluations.getValue("ajaccio")
        assertEquals(Verdict.READY, ev.verdict)
        assertEquals("0.8", ev.gapKmDisplay)
        assertEquals(102L, ev.ageDays)
    }

    @Test
    fun marigotIsBlockedOnZoneAndGap() {
        val ev = loaded.evaluations.getValue("marigot")
        assertEquals(Verdict.BLOCKED, ev.verdict)
        assertEquals(listOf(ReasonCode.ZONE_MISMATCH, ReasonCode.GAP_OVER_LIMIT), ev.reasons)
        assertEquals("12.9", ev.gapKmDisplay)
    }

    @Test
    fun brokenBundlesAreRejected() {
        assertThrows(BundleException::class.java) { BundleParser.parse(null) }
        assertThrows(BundleException::class.java) { BundleParser.parse("{not json") }
        assertThrows(BundleException::class.java) { BundleParser.parse("""{"schema":"bm-harbor-spatial/bundle@0"}""") }
    }

    @Test
    fun canvasIsAnEaselNearVerticalAndFacesTheUser() {
        val layout = SceneLayout(loaded.bundle)
        assertEquals(80.0, layout.tiltDeg, 1e-9)
        assertTrue("easel angle ${layout.tiltDeg} must be 75..80 deg from horizontal", layout.tiltDeg in 75.0..80.0)
        val n = layout.canvasNormal()
        assertEquals(1.0, Math.sqrt(n.x * n.x + n.y * n.y + n.z * n.z), 1e-9)
        assertTrue("canvas normal must point toward the user (+z): ${n.z}", n.z > 0.95)
        assertTrue("canvas leans back, so its normal tilts up, never down: ${n.y}", n.y > 0.0)
        // Top edge is higher than the bottom edge by d * sin(tilt) and leans away from the user.
        val bottom = layout.tableToWorld(0.0, -layout.d / 2)
        val top = layout.tableToWorld(0.0, layout.d / 2)
        assertEquals(layout.d * kotlin.math.sin(layout.tilt), top.y - bottom.y, 1e-9)
        assertTrue("top leans away from the user", top.z < bottom.z)
        // Centre sits between chest and eye height (eye height token 1.52 m) and at the assumed reading distance.
        val c = layout.tableToWorld(0.0, 0.0)
        val centreHeight = c.y + 1.52
        assertEquals(1.30, centreHeight, 1e-6)
        assertTrue("centre height $centreHeight m must be chest-to-eye", centreHeight in 1.2..1.52)
        assertEquals(SceneLayout.ASSUMED_VOLUME_DISTANCE_M - 1.1, c.z, 1e-6)
        // Gaze elevation of the canvas edges from the eye (volume origin is at eye height, 1.1 m away): inside -36..+20 deg.
        val dist = SceneLayout.ASSUMED_VOLUME_DISTANCE_M
        val up = Math.toDegrees(kotlin.math.atan2(top.y, dist - top.z))
        val down = Math.toDegrees(kotlin.math.atan2(bottom.y, dist - bottom.z))
        assertTrue("top edge elevation $up", up in 0.0..20.0)
        assertTrue("bottom edge elevation $down", down in -36.0..0.0)
    }

    @Test
    fun panelsSitAtEyeLevelInFrontOfTheCanvasAndStayInsideTheVolume() {
        val layout = SceneLayout(loaded.bundle)
        val p = layout.panels
        assertEquals(-p.left.x, p.right.x, 1e-9)
        assertTrue("panels do not overlap each other", p.right.x - p.left.x >= 0.80 - 1e-6)
        assertTrue("panels pitched toward the eye, at most 15 deg", p.pitchDeg in 0.0..15.0)
        val centreHeight = p.left.y + 1.52
        assertEquals(1.48, centreHeight, 1e-6)
        assertTrue("panel centre $centreHeight m is near eye height (1.52 m), not far above it", centreHeight in 1.35..1.52)
        val canvas = layout.tableToWorld(0.0, 0.0)
        assertTrue("panels sit in front of the canvas (closer to the user): panel z=${p.left.z} canvas z=${canvas.z}", p.left.z > canvas.z + 0.15)
        val readingDistance = SceneLayout.ASSUMED_VOLUME_DISTANCE_M - p.left.z
        assertTrue("reading distance $readingDistance m is comfortable (0.6..1.0)", readingDistance in 0.6..1.0)
        val up = Math.toDegrees(kotlin.math.atan2(p.topY, readingDistance))
        val down = Math.toDegrees(kotlin.math.atan2(p.bottomY, readingDistance))
        assertTrue("panel top elevation $up is near eye level, not +26..+36", up in 0.0..25.0)
        assertTrue("panel bottom elevation $down", down in -30.0..5.0)
        assertEquals(1.0, p.scale, 1e-9)
        val size = layout.volumeSizeM()
        assertTrue("panels inside the volume width", p.halfSpanX <= size.x / 2)
        assertTrue("panels inside the volume height", p.topY <= size.y / 2)
        assertTrue("volume depth ${size.z} encloses the panels at z=${p.left.z}", p.left.z <= size.z / 2)
        val front = layout.tableToWorld(0.0, -layout.d / 2 - 0.04, 0.07)
        assertTrue("volume depth ${size.z} encloses the near/front corner z=${front.z} (steep canvas must not be clipped)", front.z < size.z / 2)
        val bottom = layout.tableToWorld(0.0, -layout.d / 2, -0.05)
        assertTrue("banner and ledge inside the volume height", bottom.y - SceneLayout.BANNER_DROP_M >= -size.y / 2)
        assertTrue("volume width within the 2.16 m PICO limit", size.x <= 2.16 + 1e-6)
        assertTrue("volume height ${size.y} within the 2.16 m PICO limit (no clipping)", size.y <= 2.16 + 1e-6)
        assertTrue("volume depth ${size.z} within the 2.16 m PICO limit", size.z <= 2.16 + 1e-6)
    }
}
