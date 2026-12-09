import { MousePointer2 } from "lucide-react";
import { useStore } from "../state/store";

export function HeaderBar() {
  const data = useStore((s) => s.data)!;
  const settled = useStore((s) => s.settled);
  const target = useStore((s) => s.target);
  const hovered = useStore((s) => s.hovered);
  const entered = useStore((s) => s.entered);
  const destination = target.kind === "harbour" ? target.id : hovered;
  const port = data.bundle.escales.find((e) => e.id === destination);
  if (target.kind === "harbour" && settled?.kind === "harbour" && settled.id === target.id) return null;
  const hint = target.kind === "harbour" ? `Opening ${port?.name ?? "port record"}…`
    : !entered && !settled ? "Loading the route…"
    : settled?.kind !== "overview" ? "Returning to the route…"
    : port ? `Inspect the port record for ${port.name}` : "Select a beacon to check its port record";
  const where = settled ? (settled.kind === "overview" ? "Corridor scale · NAVIGUIDE 2027 La Rochelle → Marigot" : `Harbour scale · ${data.bundle.escales.find((e) => e.id === settled.id)?.name}`) : "Zooming…";
  return (
    <header className="pointer-events-none absolute left-5 top-12 z-[50] text-left">
      <div className="text-[12px] font-bold uppercase tracking-[0.2em] text-sky-300/90">Berry-Mappemonde · PICO spatial twin</div>
      <h1 className="text-2xl font-bold text-slate-100">BM Harbor Spatial</h1>
      <p data-testid="scale-indicator" className="mt-0.5 text-[13px] text-slate-400">
        {where}
      </p>
      <p className="text-[12px] tabular-nums text-slate-500">
        bundle {data.bundle.bundle_version} · reference date {data.bundle.reference_date}
      </p>
      {!(target.kind === "overview" && target.side) && (
        <p role="status" data-testid="chart-guide" className="mt-3 flex w-fit items-center gap-2 rounded-lg border border-sky-300/30 bg-slate-900/95 px-3 py-2 text-sm font-semibold text-slate-100">
          <MousePointer2 className="size-4 text-sky-300" aria-hidden="true" />
          {hint}
        </p>
      )}
    </header>
  );
}
