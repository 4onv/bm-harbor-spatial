package org.berrymappemonde.harborspatial.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Pure Kotlin port of spatial-workbench-web/src/domain/harborEvaluator.ts.
// Rules = the `conventions` block of shared/evaluator_test_vectors.json. Pure Kotlin: no Android import here.

enum class Verdict { READY, NEEDS_REVIEW, BLOCKED }

enum class ReasonCode(val label: String, val blocking: Boolean) {
    ZONE_MISMATCH("Zone mismatch", true),
    GAP_OVER_LIMIT("Gap over 5 km", true),
    SOURCE_EXPIRED("Source older than 365 days", true),
    NOT_VALIDATED("Record not validated", false),
    GAP_REVIEW("Gap between 1 and 5 km", false),
    SOURCE_AGING("Source 180 to 365 days old", false),
    NO_OFFICIAL_RECORD("No official record", false),
    SOURCE_DATE_INVALID("Source date invalid or in the future", false);

    companion object {
        /** Exact reason_order of the vectors file (declaration order). */
        val ORDER: List<ReasonCode> = entries.toList()
    }
}

@Serializable
data class Thresholds(
    @SerialName("review_gap_km") val reviewGapKm: Double,
    @SerialName("block_gap_km") val blockGapKm: Double,
    @SerialName("review_age_days") val reviewAgeDays: Double,
    @SerialName("block_age_days") val blockAgeDays: Double,
)

@Serializable
data class LonLat(val lon: Double, val lat: Double)

@Serializable
data class EvaluatorRecord(
    val lon: Double,
    val lat: Double,
    val validated: Boolean,
    val mrgid: Int,
    @SerialName("extracted_at") val extractedAt: String,
)

@Serializable
data class EvaluatorInput(
    @SerialName("reference_date") val referenceDate: String,
    val thresholds: Thresholds,
    @SerialName("route_stop") val routeStop: LonLat,
    @SerialName("stop_zone_mrgid") val stopZoneMrgid: Int? = null,
    @SerialName("primary_record") val primaryRecord: EvaluatorRecord? = null,
    /** When present it is the gap (exact boundary vectors); otherwise haversine. */
    @SerialName("gap_km") val gapKm: Double? = null,
)

data class Evaluation(
    val verdict: Verdict,
    val reasons: List<ReasonCode>,
    val gapKm: Double?,
    val gapKmDisplay: String?,
    val ageDays: Long?,
    val zoneMatch: Boolean?,
)

object HarborEvaluator {
    const val EARTH_RADIUS_KM = 6371.0

    private val ISO_UTC = Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?(Z|[+-]\d{2}:\d{2})$""")
    private val REF_DATE = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun haversineKm(a: LonLat, b: LonLat): Double {
        val rad = Math.PI / 180
        val la1 = a.lat * rad
        val la2 = b.lat * rad
        val dla = la2 - la1
        val dlo = (b.lon - a.lon) * rad
        val h = sin(dla / 2).let { it * it } + cos(la1) * cos(la2) * sin(dlo / 2).let { it * it }
        return 2 * EARTH_RADIUS_KM * asin(sqrt(h))
    }

    /** Half-up to 0.1 km on gap * 10, identical to Math.round(gap * 10) / 10 in the TS evaluator. */
    fun formatGapKm(gap: Double): String {
        val tenths = BigDecimal(gap * 10).setScale(0, RoundingMode.HALF_UP)
        return tenths.movePointLeft(1).setScale(1, RoundingMode.UNNECESSARY).toPlainString()
    }

    /** Whole UTC calendar days from the UTC date of extractedAt to referenceDate; null if unparsable. */
    fun ageDays(extractedAt: String, referenceDate: String): Long? {
        if (!ISO_UTC.matches(extractedAt) || !REF_DATE.matches(referenceDate)) return null
        return try {
            val extracted = OffsetDateTime.parse(extractedAt).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate()
            ChronoUnit.DAYS.between(extracted, LocalDate.parse(referenceDate))
        } catch (e: java.time.format.DateTimeParseException) {
            null
        }
    }

    fun evaluate(input: EvaluatorInput): Evaluation {
        val th = input.thresholds
        val rec = input.primaryRecord
            ?: return Evaluation(Verdict.NEEDS_REVIEW, listOf(ReasonCode.NO_OFFICIAL_RECORD), null, null, null, null)
        val hit = mutableSetOf<ReasonCode>()
        val zoneMatch = input.stopZoneMrgid != null && input.stopZoneMrgid == rec.mrgid
        if (!zoneMatch) hit += ReasonCode.ZONE_MISMATCH

        val gap = input.gapKm ?: haversineKm(input.routeStop, LonLat(rec.lon, rec.lat))
        if (gap > th.blockGapKm) hit += ReasonCode.GAP_OVER_LIMIT
        else if (gap >= th.reviewGapKm) hit += ReasonCode.GAP_REVIEW

        val age = ageDays(rec.extractedAt, input.referenceDate)
        when {
            age == null || age < 0 -> hit += ReasonCode.SOURCE_DATE_INVALID
            age > th.blockAgeDays -> hit += ReasonCode.SOURCE_EXPIRED
            age >= th.reviewAgeDays -> hit += ReasonCode.SOURCE_AGING
        }
        if (!rec.validated) hit += ReasonCode.NOT_VALIDATED

        val reasons = ReasonCode.ORDER.filter { it in hit }
        val verdict = when {
            reasons.any { it.blocking } -> Verdict.BLOCKED
            reasons.isNotEmpty() -> Verdict.NEEDS_REVIEW
            else -> Verdict.READY
        }
        return Evaluation(verdict, reasons, gap, formatGapKm(gap), age, zoneMatch)
    }
}
