import { describe, expect, it } from "vitest";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { evaluateHarbor, type EvaluatorInput } from "./harborEvaluator";
import { parseBundle, inputFromEscale } from "../data/bundleSchema";

const shared = (name: string) => readFileSync(fileURLToPath(new URL(`../../../shared/${name}`, import.meta.url)), "utf-8");

interface Vector {
  id: string;
  input: EvaluatorInput;
  expected: { verdict: string; reasons: string[]; gap_km_display: string | null; age_days: number | null; zone_match: boolean | null };
}

const vectors: Vector[] = JSON.parse(shared("evaluator_test_vectors.json")).vectors;

describe("shared evaluator test vectors", () => {
  it("covers every required case", () => {
    const ids = vectors.map((v) => v.id);
    for (const id of ["real-ajaccio", "real-marigot", "gap-exactly-1km", "gap-exactly-5km", "age-exactly-180-days", "age-exactly-365-days",
      "zone-mismatch-only", "unvalidated-record", "no-official-record", "future-dated-source"]) {
      expect(ids).toContain(id);
    }
  });

  it.each(vectors.map((v) => [v.id, v] as const))("%s", (_id, v) => {
    const out = evaluateHarbor(v.input);
    expect(out.verdict).toBe(v.expected.verdict);
    expect(out.reasons).toEqual(v.expected.reasons);
    expect(out.gap_km_display).toBe(v.expected.gap_km_display);
    expect(out.age_days).toBe(v.expected.age_days);
    expect(out.zone_match).toBe(v.expected.zone_match);
  });
});

describe("bundle escales", () => {
  const bundle = parseBundle(shared("harbor_spatial_bundle.json"));
  const byId = Object.fromEntries(bundle.escales.map((e) => [e.id, evaluateHarbor(inputFromEscale(bundle, e))]));

  it("Ajaccio is READY at ~0.8 km and 102 days", () => {
    expect(byId.ajaccio.verdict).toBe("READY");
    expect(byId.ajaccio.gap_km_display).toBe("0.8");
    expect(byId.ajaccio.age_days).toBe(102);
  });

  it("Marigot is BLOCKED with ZONE_MISMATCH and GAP_OVER_LIMIT at ~12.9 km", () => {
    expect(byId.marigot.verdict).toBe("BLOCKED");
    expect(byId.marigot.reasons).toEqual(["ZONE_MISMATCH", "GAP_OVER_LIMIT"]);
    expect(byId.marigot.gap_km_display).toBe("12.9");
  });

  it("rejects a wrong schema and invalid JSON", () => {
    expect(() => parseBundle("{not json")).toThrow();
    expect(() => parseBundle(JSON.stringify({ schema: "other@1" }))).toThrow();
  });
});
