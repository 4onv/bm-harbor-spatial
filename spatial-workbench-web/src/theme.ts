import { tokens } from "./data/loadBundle";

/** Publishes the shared palettes as CSS variables: --m-* (panel) and --c-* (chart). */
export function applyTokenCssVars(root: HTMLElement = document.documentElement) {
  for (const [k, v] of Object.entries(tokens.panel_palette)) root.style.setProperty(`--m-${k}`, v.hex);
  for (const [k, v] of Object.entries(tokens.chart_palette)) root.style.setProperty(`--c-${k}`, v.hex);
  for (const [k, v] of Object.entries(tokens.status)) root.style.setProperty(`--status-${k}`, v.hex);
  root.style.setProperty("--panel-fade-ms", `${tokens.dimensions.motion.panel_fade_ms}ms`);
}

export const statusColor = (verdict: string) => (tokens.status as Record<string, { hex: string; fg: string; label: string }>)[verdict];
