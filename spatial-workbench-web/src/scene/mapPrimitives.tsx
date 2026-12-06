import { useEffect, useMemo, useRef, type ReactNode } from "react";
import { useFrame } from "@react-three/fiber";
import { AdditiveBlending, Color, DoubleSide, Group, LessDepth, Mesh, MeshBasicMaterial, Path, Shape, ShapeGeometry, Vector2, type Blending } from "three";
import { Line2 } from "three/examples/jsm/lines/Line2.js";
import { LineGeometry } from "three/examples/jsm/lines/LineGeometry.js";
import { LineMaterial } from "three/examples/jsm/lines/LineMaterial.js";
import { merc, toLocal, type View } from "../geo/projection";
import { inTable, useTable } from "./TableContext";

const noRaycast = () => {};

interface FatLineProps {
  points: ([number, number] | [number, number, number])[];
  color: string;
  width: number;
  opacity?: number;
  z?: number;
  additive?: boolean;
  clip?: boolean;
  opacityFn?: (v: View) => number;
  renderOrder?: number;
  depthWrite?: boolean;
}

/** Screen-space-width polyline in Mercator km (inside MapGroup) or world metres (clip=false). */
export function FatLine({ points, color, width, opacity = 1, z = 0, additive, clip = true, opacityFn, renderOrder = 3, depthWrite = true }: FatLineProps) {
  const { planes, viewRef } = useTable();
  const line = useMemo(() => {
    const geo = new LineGeometry();
    geo.setPositions(points.flatMap((p) => [p[0], p[1], p[2] ?? z]));
    const mat = new LineMaterial({ color: new Color(color).getHex(), linewidth: width, transparent: opacity < 1 || !!opacityFn, opacity, depthWrite });
    // Joints of a Line2 overlap; strict depth test stops double blending there.
    mat.depthFunc = LessDepth;
    if (additive) mat.blending = AdditiveBlending as Blending;
    if (clip) mat.clippingPlanes = planes;
    const l = new Line2(geo, mat);
    l.raycast = noRaycast;
    l.renderOrder = renderOrder;
    l.frustumCulled = false;
    return l;
  }, [points, color, width, z, additive, clip, planes, renderOrder, opacity, !!opacityFn, depthWrite]);
  useEffect(() => () => {
    line.geometry.dispose();
    line.material.dispose();
  }, [line]);
  useFrame(() => {
    if (!opacityFn) return;
    const o = opacityFn(viewRef.current) * opacity;
    line.material.opacity = o;
    line.visible = o > 0.01;
  });
  return <primitive object={line} />;
}

export function lonLatLine(coords: [number, number][]): [number, number][] {
  return coords.map(([lon, lat]) => merc(lon, lat));
}

interface FillProps {
  /** Polygons (outer ring + holes) in Mercator km. */
  polygons: [number, number][][][];
  color: string;
  opacity: number;
  opacityFn?: (v: View) => number;
}

export function ZoneFill({ polygons, color, opacity, opacityFn }: FillProps) {
  const { planes, viewRef } = useTable();
  const mesh = useMemo(() => {
    const shapes = polygons.map(([outer, ...holes]) => {
      const shape = new Shape(outer.map(([x, y]) => new Vector2(x, y)));
      for (const h of holes) shape.holes.push(new Path(h.map(([x, y]) => new Vector2(x, y))));
      return shape;
    });
    const geo = new ShapeGeometry(shapes);
    const mat = new MeshBasicMaterial({ color, transparent: true, opacity, depthWrite: false, side: DoubleSide, clippingPlanes: planes });
    const m = new Mesh(geo, mat);
    m.raycast = noRaycast;
    m.renderOrder = 2;
    m.position.z = 0.0005;
    return m;
  }, [polygons, color, opacity, planes]);
  useEffect(() => () => {
    mesh.geometry.dispose();
    (mesh.material as MeshBasicMaterial).dispose();
  }, [mesh]);
  useFrame(() => {
    if (!opacityFn) return;
    const o = opacityFn(viewRef.current) * opacity;
    (mesh.material as MeshBasicMaterial).opacity = o;
    mesh.visible = o > 0.005;
  });
  return <primitive object={mesh} />;
}

/** Group whose transform maps Mercator km to table-local metres for the current view. */
export function MapGroup({ children }: { children: ReactNode }) {
  const ref = useRef<Group>(null);
  const { viewRef } = useTable();
  useFrame(() => {
    const g = ref.current;
    if (!g) return;
    const v = viewRef.current;
    g.position.set(-v.cx * v.s, -v.cy * v.s, 0.002);
    g.scale.set(v.s, v.s, 1);
  });
  return <group ref={ref}>{children}</group>;
}

interface AnchorProps {
  lon: number;
  lat: number;
  z?: number;
  margin?: number;
  visibleFn?: (v: View) => boolean;
  children: ReactNode;
}

/** Constant-size content pinned to a lon/lat on the table, hidden outside the table edges. */
export function MapAnchor({ lon, lat, z = 0, margin = 0.01, visibleFn, children }: AnchorProps) {
  const ref = useRef<Group>(null);
  const { viewRef, W, D } = useTable();
  const m = useMemo(() => merc(lon, lat), [lon, lat]);
  useFrame(() => {
    const g = ref.current;
    if (!g) return;
    const v = viewRef.current;
    const [x, y] = toLocal(v, m);
    g.position.set(x, y, z);
    g.visible = inTable(x, y, W, D, margin) && (!visibleFn || visibleFn(v));
  });
  return <group ref={ref}>{children}</group>;
}
