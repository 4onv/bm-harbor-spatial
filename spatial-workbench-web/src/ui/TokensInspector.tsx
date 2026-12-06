import { useState } from "react";
import { FileCode2 } from "lucide-react";
import { tokens } from "../data/loadBundle";
import tokensRaw from "../../../shared/design_tokens.json?raw";

interface Colour {
  hex: string;
  alpha?: number;
  role?: string;
  label?: string;
  fg?: string;
}

const unitOf = (key: string) => {
  if (key.endsWith("_per_m")) return "px/m";
  const m = key.match(/_(m|dp|deg|ms|px)$/);
  return m ? (m[1] === "deg" ? "°" : m[1]) : "";
};

function Section({ title, children, testId }: { title: string; children: React.ReactNode; testId: string }) {
  return (
    <section data-testid={testId} className="space-y-2">
      <h3 className="text-[12px] font-bold uppercase tracking-[0.16em] text-sky-300">{title}</h3>
      {children}
    </section>
  );
}

function Palette({ name, colours }: { name: string; colours: Record<string, Colour> }) {
  return (
    <ul className="grid grid-cols-2 gap-1.5">
      {Object.entries(colours).map(([k, c]) => (
        <li key={k} data-testid={`token-${name}-${k}`} className="flex items-center gap-2 rounded-md bg-slate-950/40 px-2 py-1.5">
          <span className="size-6 shrink-0 rounded border border-white/15" style={{ background: c.hex, opacity: c.alpha ?? 1 }} />
          <span className="min-w-0">
            <span className="block truncate text-[13px] font-semibold text-slate-100">{k}</span>
            <span className="block font-mono text-[12px] text-slate-400">
              {c.hex}
              {c.alpha !== undefined ? ` · α ${c.alpha}` : ""}
            </span>
          </span>
        </li>
      ))}
    </ul>
  );
}

function TypeTable({ name, scale }: { name: string; scale: Record<string, { size: number; line_height: number; weight: number }> }) {
  const unit = name.endsWith("dp") ? "dp" : "px";
  return (
    <div className="rounded-md bg-slate-950/40 p-2">
      <div className="mb-1 font-mono text-[12px] text-slate-400">{name}</div>
      {Object.entries(scale).map(([k, s]) => (
        <div key={k} data-testid={`token-type-${name}-${k}`} className="flex items-baseline gap-2 text-slate-100">
          <span className="w-24 text-[12px] text-slate-400">{k}</span>
          <span style={{ fontSize: Math.min(s.size, 20), fontWeight: s.weight }}>Aa</span>
          <span className="ml-auto font-mono text-[12px] text-slate-300">
            {s.size}/{s.line_height} {unit} · {s.weight}
          </span>
        </div>
      ))}
    </div>
  );
}

export function TokensInspector() {
  const [raw, setRaw] = useState(false);
  const t = tokens;
  const ts = t.type_scale;
  return (
    <aside data-testid="tokens-inspector" className="hud-glass drawer-in scrollbar-thin absolute bottom-20 right-4 top-24 z-[52] w-[460px] space-y-5 overflow-y-auto rounded-2xl p-5 text-left">
      <div>
        <div className="text-[12px] font-bold uppercase tracking-[0.18em] text-sky-300">Step 5 · Tokens</div>
        <h2 className="mt-1 text-xl font-bold text-slate-100">Shared design tokens</h2>
        <p className="mt-1 text-[13px] text-slate-400">
          Exact contents of <code>shared/design_tokens.json</code> ({t.schema}, v{t.tokens_version}), exported unchanged to pico-android.
        </p>
        <div className="mt-3 flex items-start gap-2 rounded-lg border border-sky-400/30 bg-sky-400/10 p-3">
          <FileCode2 className="mt-0.5 size-4 shrink-0 text-sky-300" aria-hidden="true" />
          <div className="min-w-0">
            <div className="text-[12px] text-slate-400">Kotlin target</div>
            <code data-testid="tokens-kotlin-target" className="block break-all font-mono text-[12px] text-sky-200">
              {t.kotlin_target}
            </code>
          </div>
        </div>
      </div>
      <Section title="Chart palette (NAVIGUIDE)" testId="tokens-chart-palette">
        <Palette name="chart" colours={t.chart_palette as Record<string, Colour>} />
      </Section>
      <Section title="Panel palette (BI Landfall Ledger)" testId="tokens-panel-palette">
        <Palette name="panel" colours={t.panel_palette as Record<string, Colour>} />
      </Section>
      <Section title="Status colours" testId="tokens-status">
        <Palette name="status" colours={t.status as Record<string, Colour>} />
      </Section>
      <Section title={`Type scale · ${ts.font_family}`} testId="tokens-type-scale">
        <TypeTable name="bi_px" scale={ts.bi_px} />
        <TypeTable name="spatial_px" scale={ts.spatial_px} />
        <TypeTable name="spatial_dp" scale={ts.spatial_dp} />
      </Section>
      <Section title="Spatial dimensions" testId="tokens-dimensions">
        {Object.entries(t.dimensions).map(([group, values]) => (
          <div key={group} className="rounded-md bg-slate-950/40 p-2">
            <div className="mb-1 font-mono text-[12px] text-slate-400">{group}</div>
            {Object.entries(values as Record<string, unknown>).map(([k, v]) => (
              <div key={k} data-testid={`token-dim-${group}-${k}`} className="flex justify-between gap-3 text-[13px]">
                <span className="text-slate-300">{k}</span>
                <span className="font-mono text-slate-100">
                  {Array.isArray(v) ? `[${v.join(", ")}]` : String(v)} {unitOf(k)}
                </span>
              </div>
            ))}
          </div>
        ))}
      </Section>
      <div>
        <button type="button" data-testid="tokens-raw-toggle" onClick={() => setRaw(!raw)} className="text-[13px] font-semibold text-sky-300 hover:text-sky-200">
          {raw ? "Hide" : "Show"} raw JSON
        </button>
        {raw && <pre data-testid="tokens-raw-json" className="mt-2 max-h-72 overflow-auto rounded-md bg-slate-950/70 p-2 font-mono text-[11px] text-slate-300">{tokensRaw}</pre>}
      </div>
    </aside>
  );
}
