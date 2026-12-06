import { useMemo, useRef, type MutableRefObject } from "react";
import { useFrame, useThree } from "@react-three/fiber";
import { AdditiveBlending, CylinderGeometry, Group, Mesh, Vector3 } from "three";
import { tokens } from "../data/loadBundle";
import { useStore } from "../state/store";

const R = tokens.dimensions.ray;
const C = tokens.chart_palette;

/** PICO-emulator-style controller in the lower right with a visible ray to the pointer hit point. */
export function RayPointer({ hit }: { hit: MutableRefObject<Vector3> }) {
  const { camera } = useThree();
  const controller = useRef<Group>(null);
  const ray = useRef<Mesh>(null);
  const glow = useRef<Mesh>(null);
  const reticle = useRef<Group>(null);
  const hovered = useStore((s) => s.hovered);
  const rayGeo = useMemo(() => new CylinderGeometry(0.0011, 0.0011, 1, 8, 1, true).rotateX(Math.PI / 2).translate(0, 0, 0.5), []);
  const glowGeo = useMemo(() => new CylinderGeometry(0.004, 0.004, 1, 8, 1, true).rotateX(Math.PI / 2).translate(0, 0, 0.5), []);
  const offset = useMemo(() => new Vector3(...(R.controller_offset_m as [number, number, number])), []);
  const tmp = useMemo(() => ({ base: new Vector3(), tip: new Vector3() }), []);

  useFrame(({ clock }) => {
    const c = controller.current;
    if (!c || !ray.current || !glow.current || !reticle.current) return;
    tmp.base.copy(offset);
    camera.localToWorld(tmp.base);
    c.position.copy(tmp.base);
    c.lookAt(hit.current);
    c.updateMatrixWorld();
    tmp.tip.set(0, 0, 0.06).applyMatrix4(c.matrixWorld);
    const len = Math.min(R.max_length_m, tmp.tip.distanceTo(hit.current));
    for (const m of [ray.current, glow.current]) {
      m.position.copy(tmp.tip);
      m.lookAt(hit.current);
      m.scale.set(1, 1, len);
    }
    reticle.current.position.copy(hit.current);
    reticle.current.lookAt(camera.position);
    const k = hovered ? 1.6 + 0.15 * Math.sin(clock.elapsedTime * 8) : 1;
    reticle.current.scale.setScalar(k);
  });

  return (
    <>
      <group ref={controller}>
        <mesh position={[0, 0, -0.015]} rotation={[Math.PI / 2, 0, 0]}>
          <capsuleGeometry args={[0.017, 0.075, 6, 16]} />
          <meshStandardMaterial color={C.bezel.hex} roughness={0.4} metalness={0.5} />
        </mesh>
        <mesh position={[0, 0, 0.035]}>
          <torusGeometry args={[0.03, 0.0045, 10, 40]} />
          <meshBasicMaterial color={C.sky.hex} toneMapped={false} />
        </mesh>
        <mesh position={[0, 0.012, 0.0]}>
          <sphereGeometry args={[0.006, 12, 8]} />
          <meshBasicMaterial color={hovered ? C.glow_amber.hex : C.sky_strong.hex} toneMapped={false} />
        </mesh>
      </group>
      <mesh ref={ray} geometry={rayGeo} raycast={() => {}}>
        <meshBasicMaterial color={C.sky.hex} transparent opacity={0.95} toneMapped={false} depthWrite={false} />
      </mesh>
      <mesh ref={glow} geometry={glowGeo} raycast={() => {}}>
        <meshBasicMaterial color={C.glow_cyan.hex} transparent opacity={0.22} blending={AdditiveBlending} depthWrite={false} toneMapped={false} />
      </mesh>
      <group ref={reticle}>
        <mesh raycast={() => {}}>
          <ringGeometry args={[R.reticle_radius_m * 0.6, R.reticle_radius_m, 32]} />
          <meshBasicMaterial color={hovered ? C.glow_amber.hex : C.sky.hex} transparent opacity={0.95} depthTest={false} toneMapped={false} />
        </mesh>
        <mesh raycast={() => {}}>
          <circleGeometry args={[R.reticle_radius_m * 0.25, 16]} />
          <meshBasicMaterial color="#ffffff" depthTest={false} toneMapped={false} />
        </mesh>
      </group>
    </>
  );
}
