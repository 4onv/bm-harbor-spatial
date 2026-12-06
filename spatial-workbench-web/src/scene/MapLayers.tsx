import { useMemo } from "react";
import { Color } from "three";
import { useStore } from "../state/store";
import { tokens } from "../data/loadBundle";
import { merc, metresToMerc, type View } from "../geo/projection";
import { FatLine, MapGroup, ZoneFill, lonLatLine } from "./mapPrimitives";
import { harbourness, useTable } from "./TableContext";
import { statusColor } from "../theme";
import type { Bundle, Escale } from "../data/bundleSchema";

const C = tokens.chart_palette;
const MAP = tokens.dimensions.map;

const zoneColor = (sovereign: string) => (sovereign === "United Kingdom" ? C.zone_uk.hex : C.zone_fr.hex);

/** Opaque equivalent of `top` at `alpha` over `base` (opaque lines have no visible joints). */
function mixHex(base: string, top: string, alpha: number): string {
  const a = new Color(base);
  return `#${a.lerp(new Color(top), alpha).getHexString()}`;
}

function niceGraticule(bbox: [number, number, number, number], step: number): [number, number][][] {
  const lines: [number, number][][] = [];
  const [x0, y0, x1, y1] = bbox;
  const pad = step * 2;
  for (let lon = Math.ceil((x0 - pad) / step) * step; lon <= x1 + pad; lon += step) lines.push(lonLatLine([[lon, y0 - pad], [lon, y1 + pad]]));
  for (let lat = Math.ceil((y0 - pad) / step) * step; lat <= y1 + pad; lat += step) {
    const pts: [number, number][] = [];
    for (let lon = x0 - pad; lon <= x1 + pad + 1e-9; lon += (x1 - x0 + 2 * pad) / 24) pts.push([lon, lat]);
    lines.push(lonLatLine(pts));
  }
  return lines;
}

function Graticule({ bbox, step, opacityFn }: { bbox: [number, number, number, number]; step: number; opacityFn: (v: View) => number }) {
  const lines = useMemo(() => niceGraticule(bbox, step), [bbox, step]);
  return (
    <>
      {lines.map((pts, i) => (
        <FatLine key={i} points={pts} color={C.graticule.hex} width={1} opacity={0.55} opacityFn={opacityFn} renderOrder={1} />
      ))}
    </>
  );
}

function Corridor({ bundle }: { bundle: Bundle }) {
  const legs = useMemo(() => bundle.corridor.legs.map((l) => lonLatLine(l.coordinates)), [bundle]);
  return (
    <>
      {legs.map((pts, i) => (
        <group key={i}>
          <FatLine points={pts} color={mixHex(C.abyss.hex, C.glow_cyan.hex, C.glow_cyan.alpha)} width={MAP.route_glow_width_px} z={0.0012} depthWrite={false} renderOrder={3} />
          <FatLine points={pts} color={C.sky.hex} width={MAP.route_core_width_px} z={0.0025} renderOrder={4} />
        </group>
      ))}
    </>
  );
}

function Zones({ bundle, marigotFn }: { bundle: Bundle; marigotFn: (v: View) => number }) {
  return (
    <>
      {bundle.zones.map((z) => {
        const color = zoneColor(z.sovereign);
        const isCaribbean = z.mrgid !== 5677;
        const fn = isCaribbean ? (v: View) => 0.45 + 0.55 * marigotFn(v) : undefined;
        return (
          <group key={z.mrgid}>
            <ZoneFill polygons={z.polygons.map((p) => p.map(lonLatLine))} color={color} opacity={0.16} opacityFn={fn} />
            {z.polygons.flat().map((ring, i) => (
              <FatLine key={i} points={lonLatLine(ring)} color={color} width={MAP.zone_outline_width_px} opacity={0.75} opacityFn={fn} z={0.0004} />
            ))}
          </group>
        );
      })}
    </>
  );
}

function BorderHighlight({ bundle, fn }: { bundle: Bundle; fn: (v: View) => number }) {
  const border = bundle.zone_borders[0];
  if (!border) return null;
  return (
    <>
      {border.lines
        .filter((l) => l.mrgid === 8412)
        .map((l, i) => {
        const pts = lonLatLine(l.coordinates);
        const color = C.zone_uk.hex;
        return (
          <group key={i}>
            <FatLine points={pts} color={C.border_highlight.hex} width={MAP.border_width_px * 2.2} opacity={0.32} additive opacityFn={fn} z={0.003} />
            <FatLine points={pts} color={color} width={MAP.border_width_px} opacity={1} opacityFn={fn} z={0.0035} renderOrder={5} />
          </group>
        );
      })}
    </>
  );
}

function circle(lon: number, lat: number, radiusM: number): [number, number][] {
  const [cx, cy] = merc(lon, lat);
  const r = metresToMerc(radiusM, lat);
  return Array.from({ length: 73 }, (_, i) => {
    const a = (i / 72) * Math.PI * 2;
    return [cx + r * Math.cos(a), cy + r * Math.sin(a)] as [number, number];
  });
}

function HarbourGeometry({ escale, verdict }: { escale: Escale; verdict: string }) {
  const { views, overview } = useTable();
  const rec = escale.primary_record;
  const target = views[escale.id];
  const fn = (v: View) => harbourness(v, target, overview);
  const sig = escale.uncertainty_profile.sigma_xy_m;
  const geo = useMemo(() => {
    if (!rec) return null;
    return {
      gap: [merc(escale.route_stop.lon, escale.route_stop.lat), merc(rec.lon, rec.lat)] as [number, number][],
      inner: circle(rec.lon, rec.lat, sig.typical),
      outer: circle(rec.lon, rec.lat, sig.max),
    };
  }, [escale, rec, sig]);
  if (!geo || !rec) return null;
  const halo = C.glow_amber.hex;
  return (
    <>
      <ZoneFill polygons={[[geo.inner]]} color={halo} opacity={0.2} opacityFn={fn} />
      <FatLine points={geo.outer} color={halo} width={1.5} opacity={0.55} opacityFn={fn} z={0.004} />
      <FatLine points={geo.inner} color={halo} width={2.5} opacity={0.95} opacityFn={fn} z={0.0042} />
      <FatLine points={geo.gap} color="#0b1120" width={MAP.gap_vector_width_px + 4} opacity={0.8} opacityFn={fn} z={0.0047} renderOrder={6} />
      <FatLine points={geo.gap} color={statusColor(verdict).hex} width={MAP.gap_vector_width_px} opacity={1} opacityFn={fn} z={0.0055} renderOrder={7} />
    </>
  );
}

export function MapLayers() {
  const data = useStore((s) => s.data);
  const { views, overview } = useTable();
  if (!data) return null;
  const { bundle, evaluations } = data;
  const marigotFn = (v: View) => harbourness(v, views.marigot, overview);
  const ajaccioFn = (v: View) => harbourness(v, views.ajaccio, overview);
  const overviewFn = (v: View) => 1 - Math.max(marigotFn(v), ajaccioFn(v));
  const harbourBbox = (id: string) => bundle.escales.find((e) => e.id === id)!.harbour_view.bbox;
  return (
    <MapGroup>
      <Graticule bbox={bundle.corridor.overview_view.bbox} step={10} opacityFn={overviewFn} />
      <Graticule bbox={harbourBbox("ajaccio")} step={0.005} opacityFn={ajaccioFn} />
      <Graticule bbox={harbourBbox("marigot")} step={0.05} opacityFn={marigotFn} />
      <Zones bundle={bundle} marigotFn={marigotFn} />
      <Corridor bundle={bundle} />
      <BorderHighlight bundle={bundle} fn={marigotFn} />
      {bundle.escales.map((e) => (
        <HarbourGeometry key={e.id} escale={e} verdict={evaluations[e.id].verdict} />
      ))}
    </MapGroup>
  );
}
