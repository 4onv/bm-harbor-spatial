import { useStore } from "../state/store";

export function HeaderBar() {
  const data = useStore((s) => s.data)!;
  const settled = useStore((s) => s.settled);
  const target = useStore((s) => s.target);
  if (target.kind === "harbour") return null;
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
    </header>
  );
}
