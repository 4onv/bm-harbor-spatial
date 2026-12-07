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
    fun panelsClearTheHaloAndBeaconByAtLeast10cm() {
        val layout = SceneLayout(loaded.bundle)
        for (e in loaded.bundle.escales) {
            val p = layout.panelPlacement(e)
            assertTrue("${e.id}: clearance ${p.clearance} m", p.clearance >= 0.10 - 1e-9)
            assertTrue("${e.id}: panel bottom ${p.bottomY} must be above the place top ${layout.placeTopY(e)}", p.bottomY > layout.placeTopY(e))
        }
    }

    @Test
    fun tableTiltIsLecternStyleAndRaisesTheFarEdge() {
        val layout = SceneLayout(loaded.bundle)
        assertEquals(Math.toRadians(35.0), layout.tilt, 1e-9)
        val near = layout.tableToWorld(0.0, -layout.d / 2)
        val far = layout.tableToWorld(0.0, layout.d / 2)
        assertTrue("far edge must be higher than the near edge (lectern tilt)", far.y > near.y)
        assertEquals(layout.d * kotlin.math.sin(layout.tilt), far.y - near.y, 1e-9)
        val origin = layout.tableToWorld(0.0, 0.0)
        assertEquals(layout.tableCenter.x, origin.x, 1e-9)
        assertEquals(layout.tableCenter.y, origin.y, 1e-9)
        assertEquals(layout.tableCenter.z, origin.z, 1e-9)
    }
}
