import { useEffect, useState } from "react";
import { loadEmbeddedBundle, type LoadResult } from "./data/loadBundle";
import { useStore } from "./state/store";
import { sha256Hex } from "./offline/offlineCheck";
import { Workbench3D } from "./scene/Workbench3D";
import { SafetyBanner } from "./ui/SafetyBanner";
import { BundleError } from "./ui/BundleError";
import { StepBar } from "./ui/StepBar";
import { OfflinePanel } from "./ui/OfflinePanel";
import { TokensInspector } from "./ui/TokensInspector";
import { HeaderBar } from "./ui/HeaderBar";

export function App() {
  const [load] = useState<LoadResult>(() => loadEmbeddedBundle());
  const data = useStore((s) => s.data);
  const step = useStore((s) => s.step);
  const entered = useStore((s) => s.entered);

  useEffect(() => {
    if (!load.ok) return;
    useStore.getState().setData(load.data);
    sha256Hex(load.data.raw).then((h) => useStore.getState().setLaunchHash(h));
  }, [load]);

  if (!load.ok) {
    return (
      <div className="h-full flex flex-col">
        <SafetyBanner />
        <BundleError message={load.error} />
      </div>
    );
  }
  if (!data) return null;
  return (
    <div className="relative h-full w-full overflow-hidden" data-testid="workbench-root">
      <Workbench3D />
      <SafetyBanner overlay />
      <HeaderBar />
      {entered && step === 4 && <OfflinePanel />}
      {entered && step === 5 && <TokensInspector />}
      <StepBar />
    </div>
  );
}
