import { useState } from "react";
import { ArrowLeft, ArrowUpRight } from "lucide-react";
import type { Bundle } from "../data/bundleSchema";
import { comparePorts, offsets, type Offset } from "../domain/comparePorts";
import { formatDate } from "../domain/format";
import { useStore } from "../state/store";
import { statusColor } from "../theme";

export function PortComparison({ bundle, current, close }: { bundle: Bundle; current: string; close: () => void }) {
  const [days, setDays] = useState<Offset>(0);
  const select = useStore((s) => s.select);
  const { reference, ports } = comparePorts(bundle, days);
  const other = ports.find((p) => p.id !== current);
  const button = "inline-flex items-center justify-center gap-1.5 rounded-full border border-m-line-strong px-3 py-1.5 text-sm font-semibold hover:border-sky-300 focus-visible:outline-sky-300";

  return (
    <section data-testid="comparison" className="px-5 py-3 text-m-fg" aria-label="Compare port records">
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-bold">Compare ports</h2>
        <span className="text-sm tabular-nums text-sky-200" aria-live="polite">{formatDate(reference)}</span>
      </div>
      <p className="mt-1 text-sm text-m-fg2">What if neither record is updated?</p>
      <div className="my-2.5 flex gap-1 rounded-lg bg-black/30 p-1" role="group" aria-label="Days after the reference date">
        {offsets.map((n) => (
          <button key={n} type="button" aria-pressed={n === days} onClick={() => setDays(n)}
            className="flex-1 rounded-md py-1.5 text-sm font-bold text-m-fg2 hover:bg-white/10 aria-pressed:bg-sky-200 aria-pressed:text-slate-950">
            {n ? `+${n} days` : "Reference"}
          </button>
        ))}
      </div>
      <table className="w-full table-fixed text-left text-sm tabular-nums" aria-label="Port evidence">
        <thead><tr className="border-b border-m-line-strong">
          <th className="w-[24%] py-1.5 font-medium text-m-fg2">Port</th>
          {ports.map(p => <th key={p.id} className="text-base">{p.name}</th>)}
        </tr></thead>
        <tbody className="divide-y divide-m-line">
          <tr><th className="py-1.5 font-medium text-m-fg2">Record</th>
            {ports.map(({ id, result }) => <td key={id} className="text-[13px] font-bold" style={{ color: statusColor(result.verdict).fg }}>{result.verdict.replace("_", " ")}</td>)}
          </tr>
          <tr><th className="py-1 font-medium text-m-fg2">Gap</th>
            {ports.map(({ id, result }) => <td key={id}>{result.gap_km_display === null ? "n/a" : `${result.gap_km_display} km`}</td>)}
          </tr>
          <tr><th className="py-1 font-medium text-m-fg2">Zone match</th>
            {ports.map(({ id, result }) => <td key={id}>{result.zone_match === null ? "n/a" : result.zone_match ? "Yes" : "No"}</td>)}
          </tr>
          <tr><th className="py-1 font-medium text-m-fg2">Source age</th>
            {ports.map(({ id, result }) => <td key={id}>{result.age_days === null || result.age_days < 0 ? "n/a" : `${result.age_days} days`}</td>)}
          </tr>
        </tbody>
      </table>
      <p className="my-2 text-[13px] leading-[18px] text-m-fg2" data-testid="age-explanation">
        Review at {bundle.thresholds.review_age_days} days. Block after {bundle.thresholds.block_age_days} days.
        <span className="block text-sky-200">
          {days ? "Simulation only. The chart keeps its original date." : "Both records use the chart’s reference date."}
        </span>
      </p>
      <div className="flex justify-between gap-2">
        <button type="button" onClick={close} className={button}><ArrowLeft size={16} /> Diagnosis</button>
        {other && <button type="button" className={button + " text-sky-200"} onClick={() => select(other.id)}>View {other.name}<ArrowUpRight size={16} /></button>}
      </div>
    </section>
  );
}
