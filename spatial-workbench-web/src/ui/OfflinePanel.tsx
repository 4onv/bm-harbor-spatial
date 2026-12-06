import { useEffect, useRef, useState } from "react";
import { CheckCircle2, Play, ShieldOff, XCircle } from "lucide-react";
import { useStore } from "../state/store";
import { installNetworkGuard, runOfflineCheck, type NetworkGuard, type OfflineResult } from "../offline/offlineCheck";
import { statusColor } from "../theme";
import type { Verdict } from "../domain/harborEvaluator";

export function OfflinePanel() {
  const data = useStore((s) => s.data)!;
  const launchHash = useStore((s) => s.launchHash);
  const guard = useRef<NetworkGuard | null>(null);
  const [running, setRunning] = useState(false);
  const [result, setResult] = useState<OfflineResult | null>(null);
  const [baseline, setBaseline] = useState<Record<string, Verdict>>({});

  useEffect(() => () => guard.current?.restore(), []);

  const run = async () => {
    setRunning(true);
    const base = Object.fromEntries(Object.entries(useStore.getState().data!.evaluations).map(([id, e]) => [id, e.verdict])) as Record<string, Verdict>;
    if (new URLSearchParams(window.location.search).get("offline") === "simulate-diff") base.marigot = "READY";
    setBaseline(base);
    guard.current ??= installNetworkGuard();
    const res = await runOfflineCheck(base, guard.current);
    if (res.data) useStore.getState().setData(res.data);
    setResult(res);
    setRunning(false);
  };

  const names = Object.fromEntries(data.bundle.escales.map((e) => [e.id, e.name]));
  return (
    <aside data-testid="offline-panel" className="hud-glass drawer-in absolute right-4 top-24 z-[52] w-[420px] rounded-2xl p-5 text-left">
      <div className="text-[12px] font-bold uppercase tracking-[0.18em] text-sky-300">Step 4 · Offline Mode</div>
      <h2 className="mt-1 text-xl font-bold text-slate-100">Resilience test</h2>
      <p className="mt-2 text-[14px] leading-5 text-slate-400">
        Blocks fetch, XMLHttpRequest, WebSocket, EventSource and sendBeacon in this page, reloads the embedded bundle, re-runs the evaluator and compares
        both verdicts.
      </p>
      <button
        type="button"
        data-testid="offline-run-btn"
        onClick={run}
        disabled={running}
        className="mt-4 inline-flex items-center gap-2 rounded-full px-4 py-2 text-[14px] font-bold text-slate-900 hover:brightness-110 active:scale-[0.98] disabled:opacity-50"
        style={{ background: "#7dd3fc" }}
      >
        <Play className="size-4" aria-hidden="true" /> {result ? "Run again" : "Run offline test"}
      </button>
      {guard.current && (
        <p data-testid="offline-guard-status" className="mt-3 flex items-center gap-2 text-[13px] text-amber-200">
          <ShieldOff className="size-4" aria-hidden="true" /> Network blocked while this step is open
        </p>
      )}
      {result && (
        <div className="fade-in mt-4 space-y-3 rounded-xl border border-slate-600/40 bg-slate-950/50 p-4" data-testid="offline-result">
          <div data-testid="offline-status" data-ok={result.ok ? "true" : "false"} className="flex items-center gap-2 text-lg font-bold" style={{ color: result.ok ? statusColor("READY").fg : statusColor("BLOCKED").fg }}>
            {result.ok ? <CheckCircle2 className="size-5" aria-hidden="true" /> : <XCircle className="size-5" aria-hidden="true" />}
            {result.ok ? "Offline OK" : "Offline check failed"}
          </div>
          {!result.ok && result.differing.length > 0 && (
            <p data-testid="offline-failed-escales" className="text-[14px] text-red-300">
              Verdict changed for: {result.differing.map((id) => names[id] ?? id).join(", ")}
            </p>
          )}
          {result.error && <p className="text-[13px] text-red-300">{result.error}</p>}
          <p data-testid="offline-request-count" className="text-[15px] font-semibold tabular-nums text-slate-100">
            {result.requests} network requests
          </p>
          <div>
            <div className="text-[12px] font-medium text-slate-400">Bundle SHA-256 (SubtleCrypto, exact JSON bytes)</div>
            <code data-testid="offline-bundle-sha256" className="block break-all font-mono text-[12px] leading-5 text-sky-200">
              {result.sha256}
            </code>
            <div data-testid="offline-hash-match" className="text-[12px] text-slate-400">
              {result.sha256 && result.sha256 === launchHash ? "Identical to the hash computed at launch" : "Differs from the launch hash"}
            </div>
          </div>
          <ul className="space-y-1">
            {Object.keys(result.verdicts).map((id) => {
              const same = baseline[id] === result.verdicts[id];
              return (
                <li key={id} data-testid={`offline-verdict-${id}`} data-verdict={result.verdicts[id]} className="flex items-center gap-2 text-[14px] text-slate-200">
                  <span className="size-2 rounded-full" style={{ background: statusColor(result.verdicts[id]).hex }} />
                  <span className="font-semibold">{names[id]}</span>
                  <span>{result.verdicts[id]}</span>
                  <span className="ml-auto text-[13px]" style={{ color: same ? statusColor("READY").fg : statusColor("BLOCKED").fg }}>
                    {same ? "unchanged" : `was ${baseline[id]}`}
                  </span>
                </li>
              );
            })}
          </ul>
        </div>
      )}
    </aside>
  );
}
