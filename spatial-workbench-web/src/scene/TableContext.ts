import { createContext, useContext, type MutableRefObject } from "react";
import type { Matrix4, Plane } from "three";
import type { View } from "../geo/projection";

export interface TableCtxValue {
  viewRef: MutableRefObject<View>;
  W: number;
  D: number;
  planes: Plane[];
  matrix: Matrix4;
  overview: View;
  views: Record<string, View>;
  shiftNear: number;
}

export const TableCtx = createContext<TableCtxValue | null>(null);

export function useTable(): TableCtxValue {
  const ctx = useContext(TableCtx);
  if (!ctx) throw new Error("useTable outside ChartTable");
  return ctx;
}

const smooth = (x: number) => {
  const t = Math.min(1, Math.max(0, x));
  return t * t * (3 - 2 * t);
};

/** 0 at overview scale, 1 at the escale's harbour scale (log-scale ramp). */
export function harbourness(v: View, target: View, overview: View): number {
  const lo = Math.log(target.s / 10);
  const hi = Math.log(target.s / 1.6);
  if (Math.log(v.s) <= Math.log(overview.s)) return 0;
  return smooth((Math.log(v.s) - lo) / (hi - lo));
}

export function overviewness(v: View, overview: View): number {
  return 1 - smooth((Math.log(v.s) - Math.log(overview.s * 3)) / Math.log(8));
}

export function inTable(x: number, y: number, W: number, D: number, margin = 0): boolean {
  return Math.abs(x) <= W / 2 - margin && Math.abs(y) <= D / 2 - margin;
}
