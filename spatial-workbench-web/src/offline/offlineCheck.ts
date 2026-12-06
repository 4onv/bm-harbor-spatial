import { embeddedBundleRaw, evaluateBundle, type LoadedData } from "../data/loadBundle";
import { parseBundle } from "../data/bundleSchema";
import type { Verdict } from "../domain/harborEvaluator";

export interface NetworkGuard {
  attempts: string[];
  restore: () => void;
}

type AnyWindow = Record<string, unknown>;

/** Replaces every page-level network API with a blocking, counting stub. */
export function installNetworkGuard(): NetworkGuard {
  const w = window as unknown as AnyWindow;
  const attempts: string[] = [];
  const keys = ["fetch", "XMLHttpRequest", "WebSocket", "EventSource"] as const;
  const orig = Object.fromEntries(keys.map((k) => [k, w[k]]));
  const origBeacon = navigator.sendBeacon;
  const blocked = (kind: string, target: unknown) => {
    attempts.push(`${kind} ${String(target)}`);
    return new DOMException(`Offline Mode: ${kind} blocked`, "NetworkError");
  };
  const OrigXHR = orig.XMLHttpRequest as typeof XMLHttpRequest;

  w.fetch = (input: unknown) => Promise.reject(blocked("fetch", (input as Request)?.url ?? input));
  w.XMLHttpRequest = class extends OrigXHR {
    private target: unknown = "";
    open(method: string, url: string | URL, ...rest: unknown[]) {
      this.target = url;
      // @ts-expect-error forwarding optional async/user/password
      return super.open(method, url, ...rest);
    }
    send() {
      throw blocked("xhr", this.target);
    }
  };
  w.WebSocket = function BlockedWebSocket(url: unknown) {
    throw blocked("websocket", url);
  };
  w.EventSource = function BlockedEventSource(url: unknown) {
    throw blocked("eventsource", url);
  };
  navigator.sendBeacon = (url: string | URL) => {
    blocked("beacon", url);
    return false;
  };
  return {
    attempts,
    restore: () => {
      for (const k of keys) w[k] = orig[k];
      navigator.sendBeacon = origBeacon;
    },
  };
}

export async function sha256Hex(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

export interface OfflineResult {
  ok: boolean;
  requests: number;
  sha256: string | null;
  verdicts: Record<string, Verdict>;
  differing: string[];
  error: string | null;
  data: LoadedData | null;
}

/** Reloads the embedded bundle and re-runs the evaluator while the guard is active. */
export async function runOfflineCheck(baseline: Record<string, Verdict>, guard: NetworkGuard): Promise<OfflineResult> {
  try {
    const raw = embeddedBundleRaw() as string;
    const bundle = parseBundle(raw);
    const evaluations = evaluateBundle(bundle);
    const sha256 = await sha256Hex(raw);
    const verdicts = Object.fromEntries(Object.entries(evaluations).map(([id, e]) => [id, e.verdict]));
    const ids = Array.from(new Set([...Object.keys(baseline), ...Object.keys(verdicts)])).sort();
    const differing = ids.filter((id) => baseline[id] !== verdicts[id]);
    return { ok: differing.length === 0 && guard.attempts.length === 0, requests: guard.attempts.length, sha256, verdicts, differing, error: null, data: { raw, bundle, evaluations } };
  } catch (err) {
    return { ok: false, requests: guard.attempts.length, sha256: null, verdicts: {}, differing: Object.keys(baseline), error: String(err), data: null };
  }
}
