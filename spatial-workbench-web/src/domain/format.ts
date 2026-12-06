export function hostOf(url: string): string {
  try {
    return new URL(url).hostname.replace(/^www\./, "");
  } catch {
    return String(url);
  }
}

/** A readable title from the URL path (ClearanceSection titleOf): "entry-requirements" becomes "entry requirements". */
export function titleOf(url: string): string {
  try {
    const leaf = decodeURIComponent(new URL(url).pathname).split("/").filter(Boolean).pop() || "";
    return leaf.replace(/[-_]+/g, " ").replace(/\.\w+$/, "").trim() || hostOf(url);
  } catch {
    return hostOf(url);
  }
}

export function formatDate(iso: string): string | null {
  const t = Date.parse(iso || "");
  if (!Number.isFinite(t)) return null;
  return new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(new Date(t));
}

export function zoneShort(iso2: string | undefined, sovereign: string | undefined): string {
  if (sovereign === "France") return "FR";
  if (sovereign === "United Kingdom") return "UK";
  return iso2 || "?";
}
