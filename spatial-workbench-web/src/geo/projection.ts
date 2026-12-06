import { EARTH_RADIUS_KM } from "../domain/harborEvaluator";

/** Table view: centre in Web Mercator km and scale in metres of table per Mercator km. */
export interface View {
  cx: number;
  cy: number;
  s: number;
}

export function merc(lon: number, lat: number): [number, number] {
  return [((lon * Math.PI) / 180) * EARTH_RADIUS_KM, EARTH_RADIUS_KM * Math.log(Math.tan(Math.PI / 4 + (lat * Math.PI) / 360))];
}

/** Fits a lon/lat bbox inside a W x D table (contain). shiftNear moves content toward the near edge (fraction of D). */
export function viewFromBbox(bbox: [number, number, number, number], W: number, D: number, shiftNear = 0): View {
  const [x0, y0] = merc(bbox[0], bbox[1]);
  const [x1, y1] = merc(bbox[2], bbox[3]);
  const s = Math.min(W / (x1 - x0), D / (y1 - y0));
  return { cx: (x0 + x1) / 2, cy: (y0 + y1) / 2 + (shiftNear * D) / s, s };
}

export const easeInOutCubic = (t: number) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);

/** Zoom that keeps the more zoomed view's centre on a straight path while the scale changes geometrically. */
export function tweenView(a: View, b: View, e: number): View {
  const zoomIn = b.s >= a.s;
  const ax = zoomIn ? b.cx : a.cx;
  const ay = zoomIn ? b.cy : a.cy;
  const p0 = zoomIn ? [(ax - a.cx) * a.s, (ay - a.cy) * a.s] : [0, 0];
  const p1 = zoomIn ? [0, 0] : [(ax - b.cx) * b.s, (ay - b.cy) * b.s];
  const s = Math.exp(Math.log(a.s) + (Math.log(b.s) - Math.log(a.s)) * e);
  const px = p0[0] + (p1[0] - p0[0]) * e;
  const py = p0[1] + (p1[1] - p0[1]) * e;
  return { cx: ax - px / s, cy: ay - py / s, s };
}

export function toLocal(v: View, m: [number, number]): [number, number] {
  return [(m[0] - v.cx) * v.s, (m[1] - v.cy) * v.s];
}

/** Ground metres to Mercator km at a latitude. */
export function metresToMerc(m: number, lat: number): number {
  return m / 1000 / Math.cos((lat * Math.PI) / 180);
}

export function segmentIntersection(a: [number, number], b: [number, number], c: [number, number], d: [number, number]): [number, number] | null {
  const den = (b[0] - a[0]) * (d[1] - c[1]) - (b[1] - a[1]) * (d[0] - c[0]);
  if (den === 0) return null;
  const t = ((c[0] - a[0]) * (d[1] - c[1]) - (c[1] - a[1]) * (d[0] - c[0])) / den;
  const u = ((c[0] - a[0]) * (b[1] - a[1]) - (c[1] - a[1]) * (b[0] - a[0])) / den;
  return t >= 0 && t <= 1 && u >= 0 && u <= 1 ? [a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])] : null;
}
