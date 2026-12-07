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
import org.berrymappemonde.harborspatial.geo.Projection
import org.berrymappemonde.harborspatial.spatial.SceneLayout
import org.berrymappemonde.harborspatial.spatial.formatDate
import org.berrymappemonde.harborspatial.spatial.panelLocale
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens
import org.berrymappemonde.harborspatial.ui.theme.HarborTokens.Dimensions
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
    fun oneMergedDetailPanelSitsAtEyeLevelInFrontOfTheCanvasAndStaysInsideTheVolume() {
        val layout = SceneLayout(loaded.bundle)
        val p = layout.panel
        assertTrue("panel width ${p.widthM} m is 1.0..1.1 m", p.widthM in 1.0..1.1)
        val centreHeight = p.centre.y + 1.52
        assertTrue("panel centre $centreHeight m is eye height (1.45..1.50 m)", centreHeight in 1.45 - 1e-6..1.50 + 1e-6)
        assertTrue("reading distance ${p.readingDistanceM} m is 0.75..0.80", p.readingDistanceM in 0.75 - 1e-6..0.80 + 1e-6)
        assertTrue("panel pitched toward the eye, at most 15 deg", p.pitchDeg in 0.0..15.0)
        assertTrue("panel to the right turns toward the eye (negative yaw), at most 45 deg: ${p.yawDeg}", p.yawDeg in -45.0..0.0)
        assertEquals("1:1 texture, no entity downscale (hit-testing)", 1.0, p.scale, 1e-9)
        val canvas = layout.tableToWorld(0.0, 0.0)
        assertTrue("panel sits in front of the canvas: panel z=${p.centre.z} canvas z=${canvas.z}", p.centre.z > canvas.z + 0.15)
        val up = Math.toDegrees(kotlin.math.atan2(p.topY, p.readingDistanceM))
        val down = Math.toDegrees(kotlin.math.atan2(p.bottomY, p.readingDistanceM))
        assertTrue("panel top elevation $up", up in 0.0..28.0)
        assertTrue("panel bottom elevation $down", down in -35.0..0.0)
        // It must not hide the canvas: the harbour focus (canvas centre shifted left) stays clear of the panel's left edge,
        // seen from the eye (volume origin) with the panel closer than the canvas.
        val eyeToCanvas = SceneLayout.ASSUMED_VOLUME_DISTANCE_M - canvas.z
        val focusAngle = (-Dimensions.Easel.FOCUS_SHIFT_LEFT_M) / eyeToCanvas
        val leftZ = p.centre.z + (p.widthM / 2) * kotlin.math.sin(Math.toRadians(p.yawDeg))
        val panelLeftAngle = p.minX / (SceneLayout.ASSUMED_VOLUME_DISTANCE_M - leftZ)
        assertTrue("harbour focus (angle $focusAngle) left of the panel edge (angle $panelLeftAngle)", focusAngle + 0.1 < panelLeftAngle)
        assertTrue("panel covers less than the canvas's full width: left edge ${p.minX} m", p.minX > -0.1)
        val size = layout.volumeSizeM()
        assertTrue("panel inside the volume width", p.maxX <= size.x / 2 && p.minX >= -size.x / 2)
        assertTrue("panel inside the volume height", p.topY <= size.y / 2 && p.bottomY >= -size.y / 2)
        assertTrue("volume depth ${size.z} encloses the panel (|z| ${p.maxAbsZ})", p.maxAbsZ <= size.z / 2)
        val front = layout.tableToWorld(0.0, -layout.d / 2 - 0.04, 0.07)
        assertTrue("volume depth ${size.z} encloses the near/front corner z=${front.z} (steep canvas must not be clipped)", front.z < size.z / 2)
        val bottom = layout.tableToWorld(0.0, -layout.d / 2, -0.05)
        assertTrue("banner and ledge inside the volume height", bottom.y - SceneLayout.BANNER_DROP_M >= -size.y / 2)
        assertTrue("volume width ${size.x} within the 2.16 m PICO limit", size.x <= 2.16 + 1e-6)
        assertTrue("volume height ${size.y} within the 2.16 m PICO limit (no clipping)", size.y <= 2.16 + 1e-6)
        assertTrue("volume depth ${size.z} within the 2.16 m PICO limit", size.z <= 2.16 + 1e-6)
    }

    @Test
    fun panelTextIsAtLeast1_6TimesLargerThanThePreviousTwoPanels() {
        val previousEffective = 1.25 // previous PanelDensity font scale
        assertTrue("text scale ${Dimensions.Easel.PANEL_TEXT_SCALE} >= 1.6x the previous ${previousEffective}", Dimensions.Easel.PANEL_TEXT_SCALE / previousEffective >= 1.6)
        // Panel size in dp (1250 dp/m) and the body line length it allows (about 0.55 em per character).
        val widthDp = Dimensions.Easel.PANEL_WIDTH_M * 1250
        val bodyDp = HarborTokens.TypeScale.SpatialPx.Body.SIZE * Dimensions.Easel.PANEL_TEXT_SCALE
        val chars = widthDp / (bodyDp * 0.55)
        assertTrue("about $chars characters per body line must be at least 50", chars >= 50)
    }

    @Test
    fun harbourViewsAreShiftedLeftBesideThePanelAndTheOverviewIsNot() {
        val layout = SceneLayout(loaded.bundle)
        for (e in loaded.bundle.escales) {
            val plain = Projection.viewFromBbox(e.harbourView.bbox, layout.w, layout.d, SceneLayout.SHIFT_NEAR)
            val shifted = layout.views.getValue(e.id)
            assertEquals(plain.s, shifted.s, 1e-9)
            assertEquals(plain.cy, shifted.cy, 1e-9)
            // the harbour centre lands FOCUS_SHIFT_LEFT_M to the left of the canvas centre
            val x = (((plain.cx) - shifted.cx) * shifted.s)
            assertEquals(Dimensions.Easel.FOCUS_SHIFT_LEFT_M.toDouble(), -x, 1e-9)
        }
        assertEquals(Projection.viewFromBbox(loaded.bundle.corridor.overviewView.bbox, layout.w, layout.d), layout.overview)
    }

    @Test
    fun englishAndFrenchStringsHaveTheSameKeysAndPlaceholders() {
        fun parse(path: String): Map<String, String> {
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(java.io.File(path))
            val out = linkedMapOf<String, String>()
            val strings = doc.getElementsByTagName("string")
            for (i in 0 until strings.length) out["string:" + strings.item(i).attributes.getNamedItem("name").nodeValue] = strings.item(i).textContent
            val plurals = doc.getElementsByTagName("plurals")
            for (i in 0 until plurals.length) {
                val n = plurals.item(i)
                val items = n.childNodes
                for (j in 0 until items.length) {
                    val it = items.item(j)
                    if (it.nodeName == "item") out["plurals:" + n.attributes.getNamedItem("name").nodeValue + ":" + it.attributes.getNamedItem("quantity").nodeValue] = it.textContent
                }
            }
            return out
        }
        val en = parse("src/main/res/values/strings.xml")
        val fr = parse("src/main/res/values-fr/strings.xml")
        assertEquals("same keys", en.keys, fr.keys)
        val ph = Regex("%\\d+\\$[sd]")
        for ((k, v) in en) assertEquals("placeholders of $k", ph.findAll(v).map { it.value }.sorted().toList(), ph.findAll(fr.getValue(k)).map { it.value }.sorted().toList())
        for ((k, v) in fr) assertTrue("FR string $k must not be empty", v.isNotBlank())
        // One EN string per reason code, per verdict, with the evaluator wording unchanged.
        val reasonKeys = ReasonCode.entries.map { "string:reason_" + it.name.lowercase() }
        assertTrue("every ReasonCode has a string", en.keys.containsAll(reasonKeys))
        for (r in ReasonCode.entries) assertEquals("EN wording of $r equals the evaluator label", r.label, en.getValue("string:reason_" + r.name.lowercase()))
        for (v in listOf("ready", "needs_review", "blocked")) assertTrue(en.containsKey("string:verdict_$v"))
    }

    @Test
    fun frenchDatesFollowTheLocaleAndEnglishKeepsTheUkStyle() {
        assertEquals("26 Aug 2026", formatDate("2026-08-26", panelLocale("en")))
        assertEquals("26 août 2026", formatDate("2026-08-26", panelLocale("fr")).replace("\u00a0", " "))
        assertEquals("not-a-date", formatDate("not-a-date"))
    }
}
