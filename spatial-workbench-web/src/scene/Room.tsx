import { useMemo } from "react";
import { BackSide } from "three";
import { tokens } from "../data/loadBundle";

const C = tokens.chart_palette;

/** Dark virtual room: walls, floor grid, a few light strips. */
export function Room() {
  const strips = useMemo(() => [-2.4, -1.2, 1.2, 2.4], []);
  return (
    <group>
      <mesh position={[0, 2.1, -1.5]}>
        <boxGeometry args={[9, 4.2, 9]} />
        <meshStandardMaterial color={C.abyss_deep.hex} roughness={1} side={BackSide} />
      </mesh>
      <gridHelper args={[9, 36, C.graticule.hex, C.graticule.hex]} position={[0, 0.002, -1.5]} material-transparent material-opacity={0.35} />
      <mesh position={[0, 0.003, -1.1]} rotation={[-Math.PI / 2, 0, 0]}>
        <circleGeometry args={[1.25, 64]} />
        <meshBasicMaterial color={C.sky_strong.hex} transparent opacity={0.05} depthWrite={false} />
      </mesh>
      {strips.map((x) => (
        <mesh key={x} position={[x, 2.05, -5.98]}>
          <planeGeometry args={[0.035, 2.6]} />
          <meshBasicMaterial color={C.sky.hex} transparent opacity={0.22} toneMapped={false} />
        </mesh>
      ))}
      <mesh position={[0, 3.2, -5.98]}>
        <planeGeometry args={[6.2, 0.02]} />
        <meshBasicMaterial color={C.glow_cyan.hex} transparent opacity={0.25} toneMapped={false} />
      </mesh>
    </group>
  );
}
