import tokensJson from "../../../shared/design_tokens.json";
import { parseBundle, BundleError, type Bundle } from "./bundleSchema";
import { evaluateHarbor, type Evaluation } from "../domain/harborEvaluator";
import { inputFromEscale } from "./bundleSchema";

export type Tokens = typeof tokensJson;
export const tokens: Tokens = tokensJson;

// import.meta.glob returns {} instead of failing the build when the file is missing.
const bundleFiles = import.meta.glob("../../../shared/harbor_spatial_bundle.json", {
  query: "?raw",
  import: "default",
  eager: true,
}) as Record<string, string>;

const EMBEDDED_RAW: string | undefined = Object.values(bundleFiles)[0];

/** The embedded bundle text. `?bundle=missing|invalid-json|wrong-schema` simulates a broken bundle (test hook). */
export function embeddedBundleRaw(): string | undefined {
  const mode = typeof window === "undefined" ? null : new URLSearchParams(window.location.search).get("bundle");
  if (!EMBEDDED_RAW || mode === "missing") return undefined;
  if (mode === "invalid-json") return EMBEDDED_RAW.slice(0, Math.floor(EMBEDDED_RAW.length / 2));
  if (mode === "wrong-schema") return EMBEDDED_RAW.replace('"bm-harbor-spatial/bundle@1"', '"bm-harbor-spatial/bundle@0"');
  return EMBEDDED_RAW;
}

export interface LoadedData {
  raw: string;
  bundle: Bundle;
  evaluations: Record<string, Evaluation>;
}

export type LoadResult = { ok: true; data: LoadedData } | { ok: false; error: string };

export function evaluateBundle(bundle: Bundle): Record<string, Evaluation> {
  return Object.fromEntries(bundle.escales.map((e) => [e.id, evaluateHarbor(inputFromEscale(bundle, e))]));
}

export function loadEmbeddedBundle(): LoadResult {
  const raw = embeddedBundleRaw();
  try {
    const bundle = parseBundle(raw);
    return { ok: true, data: { raw: raw as string, bundle, evaluations: evaluateBundle(bundle) } };
  } catch (err) {
    return { ok: false, error: err instanceof BundleError ? err.message : "Unexpected error while reading the bundle." };
  }
}
