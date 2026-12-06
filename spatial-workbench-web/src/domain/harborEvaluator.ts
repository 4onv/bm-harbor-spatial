export type Verdict = "READY" | "NEEDS_REVIEW" | "BLOCKED";

export type ReasonCode =
  | "ZONE_MISMATCH"
  | "GAP_OVER_LIMIT"
  | "SOURCE_EXPIRED"
  | "NOT_VALIDATED"
  | "GAP_REVIEW"
  | "SOURCE_AGING"
  | "NO_OFFICIAL_RECORD"
  | "SOURCE_DATE_INVALID";

export const REASON_ORDER: ReasonCode[] = [
  "ZONE_MISMATCH",
  "GAP_OVER_LIMIT",
  "SOURCE_EXPIRED",
  "NOT_VALIDATED",
  "GAP_REVIEW",
  "SOURCE_AGING",
  "NO_OFFICIAL_RECORD",
  "SOURCE_DATE_INVALID",
];

const BLOCKING = new Set<ReasonCode>(["ZONE_MISMATCH", "GAP_OVER_LIMIT", "SOURCE_EXPIRED"]);

export const REASON_LABELS: Record<ReasonCode, string> = {
  ZONE_MISMATCH: "Zone mismatch",
  GAP_OVER_LIMIT: "Gap over 5 km",
  SOURCE_EXPIRED: "Source older than 365 days",
  NOT_VALIDATED: "Record not validated",
  GAP_REVIEW: "Gap between 1 and 5 km",
  SOURCE_AGING: "Source 180 to 365 days old",
  NO_OFFICIAL_RECORD: "No official record",
  SOURCE_DATE_INVALID: "Source date invalid or in the future",
};

export const EARTH_RADIUS_KM = 6371.0;

export interface Thresholds {
  review_gap_km: number;
  block_gap_km: number;
  review_age_days: number;
  block_age_days: number;
}

export interface LonLat {
  lon: number;
  lat: number;
}

export interface EvaluatorRecord extends LonLat {
  validated: boolean;
  mrgid: number;
  extracted_at: string;
}

export interface EvaluatorInput {
  reference_date: string;
  thresholds: Thresholds;
  route_stop: LonLat;
  stop_zone_mrgid: number | null;
  primary_record: EvaluatorRecord | null;
  gap_km?: number;
}

export interface Evaluation {
  verdict: Verdict;
  reasons: ReasonCode[];
  gap_km: number | null;
  gap_km_display: string | null;
  age_days: number | null;
  zone_match: boolean | null;
}

const ISO_UTC = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?(Z|[+-]\d{2}:\d{2})$/;
const DAY_MS = 86_400_000;

export function haversineKm(a: LonLat, b: LonLat): number {
  const rad = Math.PI / 180;
  const la1 = a.lat * rad;
  const la2 = b.lat * rad;
  const dla = la2 - la1;
  const dlo = (b.lon - a.lon) * rad;
  const h = Math.sin(dla / 2) ** 2 + Math.cos(la1) * Math.cos(la2) * Math.sin(dlo / 2) ** 2;
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(h));
}

export function formatGapKm(gap: number): string {
  return (Math.round(gap * 10) / 10).toFixed(1);
}

function utcDay(ms: number): number {
  return Math.floor(ms / DAY_MS);
}

/** Whole UTC calendar days from the UTC date of extractedAt to referenceDate (YYYY-MM-DD). */
export function ageDays(extractedAt: string, referenceDate: string): number | null {
  if (!ISO_UTC.test(extractedAt) || !/^\d{4}-\d{2}-\d{2}$/.test(referenceDate)) return null;
  const t = Date.parse(extractedAt);
  const ref = Date.parse(`${referenceDate}T00:00:00Z`);
  if (!Number.isFinite(t) || !Number.isFinite(ref)) return null;
  return utcDay(ref) - utcDay(t);
}

export function evaluateHarbor(input: EvaluatorInput): Evaluation {
  const { thresholds: th, primary_record: rec } = input;
  if (!rec) {
    return { verdict: "NEEDS_REVIEW", reasons: ["NO_OFFICIAL_RECORD"], gap_km: null, gap_km_display: null, age_days: null, zone_match: null };
  }
  const hit = new Set<ReasonCode>();
  const zoneMatch = input.stop_zone_mrgid !== null && input.stop_zone_mrgid === rec.mrgid;
  if (!zoneMatch) hit.add("ZONE_MISMATCH");

  const gap = typeof input.gap_km === "number" ? input.gap_km : haversineKm(input.route_stop, rec);
  if (gap > th.block_gap_km) hit.add("GAP_OVER_LIMIT");
  else if (gap >= th.review_gap_km) hit.add("GAP_REVIEW");

  const age = ageDays(rec.extracted_at, input.reference_date);
  if (age === null || age < 0) hit.add("SOURCE_DATE_INVALID");
  else if (age > th.block_age_days) hit.add("SOURCE_EXPIRED");
  else if (age >= th.review_age_days) hit.add("SOURCE_AGING");

  if (!rec.validated) hit.add("NOT_VALIDATED");

  const reasons = REASON_ORDER.filter((code) => hit.has(code));
  const verdict: Verdict = reasons.some((c) => BLOCKING.has(c)) ? "BLOCKED" : reasons.length ? "NEEDS_REVIEW" : "READY";
  return { verdict, reasons, gap_km: gap, gap_km_display: formatGapKm(gap), age_days: age, zone_match: zoneMatch };
}
