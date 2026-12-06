import { FileWarning } from "lucide-react";

export function BundleError({ message }: { message: string }) {
  return (
    <div className="flex flex-1 items-center justify-center p-8" style={{ background: "var(--c-abyss)" }}>
      <div data-testid="bundle-error" role="alert" className="max-w-lg rounded-[14px] border border-m-line bg-m-panel p-8 text-left">
        <FileWarning className="mb-4 size-8 text-m-danger" aria-hidden="true" />
        <h1 className="text-3xl font-bold text-m-fg">Bundle could not be loaded</h1>
        <p data-testid="bundle-error-detail" className="mt-3 text-[15px] leading-6 text-m-fg2">
          {message}
        </p>
        <p className="mt-4 text-[13px] leading-5 text-m-fg3">
          The workbench only reads the embedded <code>shared/harbor_spatial_bundle.json</code> (schema bm-harbor-spatial/bundle@1). No verdict is shown
          from a partial or invalid bundle. Regenerate it with <code>python3 scripts/build_bundle.py</code>.
        </p>
      </div>
    </div>
  );
}
