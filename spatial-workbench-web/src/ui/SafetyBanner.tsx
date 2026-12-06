import { TriangleAlert } from "lucide-react";

export const SAFETY_TEXT = "Harbour-call preparation and science outreach tool — not for navigation. Does not replace official ENC charts.";

export function SafetyBanner({ overlay }: { overlay?: boolean }) {
  return (
    <div
      role="note"
      data-testid="safety-banner"
      className={`${overlay ? "absolute inset-x-0 top-0" : "relative"} z-[60] flex items-center justify-center gap-2 px-4 py-2 text-center text-[13px] font-semibold`}
      style={{ background: "rgb(250 204 21 / 0.12)", borderBottom: "1px solid rgb(250 204 21 / 0.35)", color: "#fde68a", backdropFilter: "blur(12px)" }}
    >
      <TriangleAlert className="size-4 shrink-0" aria-hidden="true" />
      <span>{SAFETY_TEXT}</span>
    </div>
  );
}
