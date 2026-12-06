import { useEffect, useRef } from "react";
import { Canvas, useThree } from "@react-three/fiber";
import { PerspectiveCamera, Vector3 } from "three";
import { tokens } from "../data/loadBundle";
import { useStore } from "../state/store";
import { ChartTable } from "./ChartTable";
import { RayPointer } from "./RayPointer";
import { Room } from "./Room";

const CAM = tokens.dimensions.camera;
const T = tokens.dimensions.table;
const C = tokens.chart_palette;

function CameraRig() {
  const { camera, size } = useThree();
  useEffect(() => {
    const cam = camera as PerspectiveCamera;
    const aspect = size.width / size.height;
    const back = aspect < 1.55 ? (1.55 / aspect - 1) * 1.6 : 0;
    cam.fov = CAM.fov_deg;
    cam.position.set(0, CAM.eye_height_m + back * 0.25, CAM.eye_z_m + back);
    cam.lookAt(0, CAM.look_at_height_m, -T.distance_m);
    cam.updateProjectionMatrix();
  }, [camera, size]);
  return null;
}

function Scene() {
  const hit = useRef(new Vector3(0, T.height_m, -T.distance_m));
  return (
    <>
      <color attach="background" args={[C.abyss_deep.hex]} />
      <fog attach="fog" args={[C.abyss_deep.hex, 4, 11]} />
      <CameraRig />
      <ambientLight intensity={0.55} />
      <spotLight position={[0, 3.6, -0.6]} angle={0.6} penumbra={0.8} intensity={22} distance={8} color="#dbeafe" />
      <pointLight position={[-1.6, 1.6, -0.4]} intensity={2.4} distance={5} color={C.sky_strong.hex} />
      <group
        onPointerMove={(e) => {
          hit.current.copy(e.point);
          e.stopPropagation();
        }}
      >
        <Room />
        <ChartTable />
      </group>
      <RayPointer hit={hit} />
    </>
  );
}

export function Workbench3D() {
  const settled = useStore((s) => s.settled);
  const lastZoomMs = useStore((s) => s.lastZoomMs);
  const viewState = settled ? (settled.kind === "overview" ? "overview" : `harbour:${settled.id}`) : "animating";
  return (
    <div className="absolute inset-0" data-testid="scene-canvas" data-view-state={viewState} data-last-zoom-ms={lastZoomMs ?? ""}>
      <Canvas
        dpr={[1, 2]}
        camera={{ fov: CAM.fov_deg, near: 0.01, far: 40, position: [0, CAM.eye_height_m, CAM.eye_z_m] }}
        gl={{ antialias: true }}
        onCreated={({ gl }) => {
          gl.localClippingEnabled = true;
        }}
        onPointerMissed={() => useStore.getState().setHovered(null)}
      >
        <Scene />
      </Canvas>
    </div>
  );
}
