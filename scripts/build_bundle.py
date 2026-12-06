#!/usr/bin/env python3
"""Regenerate shared/harbor_spatial_bundle.json from the public BM repos cloned in /tmp/bm."""
import argparse
import hashlib
import json
import math
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_SRC = "/tmp/bm"
OUT = os.path.join(ROOT, "shared", "harbor_spatial_bundle.json")

SCHEMA = "bm-harbor-spatial/bundle@1"
BUNDLE_VERSION = "1.0.0"
REFERENCE_DATE = "2026-12-06"
THRESHOLDS = {"review_gap_km": 1, "block_gap_km": 5, "review_age_days": 180, "block_age_days": 365}
EARTH_RADIUS_KM = 6371.0
DECIMALS = 7
CORSICA_BBOX = (7.5, 40.8, 10.2, 43.3)
TABLE_ASPECT = 1.6
DUPLICATE_RADIUS_KM = 0.05
NEAREST_ZONE_MAX_DEG = 0.1

FILES = {
    "route": "naviguide-partner-api/data/route_2027.geojson",
    "eez": "naviguide-partner-api/data/eez_v12.geojson",
    "ports": "blue-intelligence-936da9fb/public/data/places-v1/world/port.json",
    "source_quality": "NaviMap-Ground/src/navimap_ground/data/source_quality.json",
}

ESCALES = [
    {"id": "ajaccio", "name": "Ajaccio", "stop_name": "Ajaccio (Corse)", "profile": "illustrated_sailing_directions"},
    {"id": "marigot", "name": "Marigot", "stop_name": "Marigot (Saint-Martin)", "profile": "pilot_sketch"},
]
ZONE_IDS = [5677, 8495, 8412]
BORDER = {"id": "fr-uk-saint-martin-anguilla", "escale_id": "marigot", "between": [8495, 8412],
          "label": "FR / UK zone border (Saint-Martin / Anguilla)"}

PROFILE_LABELS_EN = {
    "historical_chart": "Historical hydrographic chart (e.g. 19th century)",
    "pilot_sketch": "Nautical guide / anchorage sketch",
    "illustrated_sailing_directions": "Illustrated sailing directions",
    "oblique_aerial": "Oblique aerial photograph",
    "aerial_imagery": "Modern nadir aerial orthophoto",
}
NAVIMAP_DISCLAIMER_EN = ("Research uncertainty profiles inspired by the IHO CATZOC / QoBD rules. Any geometry "
                         "extracted from a sketch or an old chart remains unfit for navigation.")
NON_NAVIGATION_EN = [
    "Not a substitute for official charts (SHOM, NOAA, UKHO, ...).",
    "Not an ENC encoder: no .000 file, no S-100 exchange set, no S-58 checks.",
    "Not a route calculator: no heading, no anti-grounding, no ECDIS.",
    "Not an automatic OpenStreetMap import: tags are proposals that need human review.",
    "Never a 'clean' ENC derived from a sketch: source uncertainty often exceeds 100 m.",
]
CODE_NOTES_EN = {
    "catzoc": "CATZOC (S-57, M_QUAL meta-object): A1/A2 = modern survey; C/D = old or unreliable; U = not assessed.",
    "quapos": "QUAPOS: 1 = surveyed, 4 = approximate, 5 = doubtful.",
    "s101": "S-101 horizontalPositionUncertainty is a 95 % standard deviation.",
    "profile_rule": "The profile follows the nature of the document, not the quality of the fit.",
}
ASSIGNED_BY = "bm-harbor-spatial (demo assignment; BI records carry no hydrographic quality)"

RULES = {
    "text": [
        "Evaluated against reference_date, never the device clock.",
        "Gap = haversine distance between the NAVIGUIDE route stop and the primary official record, Earth radius 6371.0 km, compared unrounded, displayed to 0.1 km.",
        "Source age = whole UTC calendar days from the UTC date of extracted_at to reference_date.",
        "BLOCKED if stop EEZ MRGID differs from record EEZ MRGID (ZONE_MISMATCH), or gap > block_gap_km (GAP_OVER_LIMIT), or age > block_age_days (SOURCE_EXPIRED).",
        "NEEDS_REVIEW (if not BLOCKED) if record not validated (NOT_VALIDATED), or review_gap_km <= gap <= block_gap_km (GAP_REVIEW), or review_age_days <= age <= block_age_days (SOURCE_AGING), or no official record (NO_OFFICIAL_RECORD), or extracted_at after reference_date or unparsable (SOURCE_DATE_INVALID).",
        "READY otherwise.",
        "Primary record = validated BI port record nearest the route stop. Unvalidated records within 0.05 km of it are counted as hidden and never change the verdict.",
        "Stop EEZ = Marine Regions v12 polygon containing the route stop; if the stop falls on land or in a gap of the simplified outline, the zone with the nearest boundary (within 0.1 deg) is used and flagged match_method = nearest-boundary.",
        "The NaviMap-Ground uncertainty profile drives the halo radius only and never changes the verdict.",
    ],
    "reason_order": ["ZONE_MISMATCH", "GAP_OVER_LIMIT", "SOURCE_EXPIRED", "NOT_VALIDATED", "GAP_REVIEW",
                     "SOURCE_AGING", "NO_OFFICIAL_RECORD", "SOURCE_DATE_INVALID"],
    "blocking_reasons": ["ZONE_MISMATCH", "GAP_OVER_LIMIT", "SOURCE_EXPIRED"],
    "reason_labels": {
        "ZONE_MISMATCH": "Zone mismatch",
        "GAP_OVER_LIMIT": "Gap over 5 km",
        "SOURCE_EXPIRED": "Source older than 365 days",
        "NOT_VALIDATED": "Record not validated",
        "GAP_REVIEW": "Gap between 1 and 5 km",
        "SOURCE_AGING": "Source 180 to 365 days old",
        "NO_OFFICIAL_RECORD": "No official record",
        "SOURCE_DATE_INVALID": "Source date invalid or in the future",
    },
    "provenance": ("Rules rebuilt from the public Blue Intelligence logic (Berry-Mappemonde/blue-intelligence-936da9fb: "
                   "port record fields validated / mrgid / extracted_at, ClearanceSection.jsx official-source and "
                   "hidden-count rules) and confirmed by the BM maintainer. Blue-Intelligence-V3 is private and was "
                   "NOT accessed."),
}

SOURCES = [
    {"id": "naviguide-route", "title": "NAVIGUIDE expedition route 2027", "repo": "https://github.com/Berry-Mappemonde/naviguide-partner-api",
     "file": FILES["route"], "licence": "Apache-2.0", "attribution": "Berry-Mappemonde / NAVIGUIDE"},
    {"id": "marine-regions-eez-v12", "title": "Maritime Boundaries v12 (EEZ)", "repo": "https://github.com/Berry-Mappemonde/naviguide-partner-api",
     "file": FILES["eez"], "licence": "CC-BY-4.0",
     "attribution": "Flanders Marine Institute (2023). Maritime Boundaries Geodatabase: Maritime Boundaries and Exclusive Economic Zones (200NM), version 12. Marine Regions, https://www.marineregions.org/. CC-BY 4.0."},
    {"id": "bi-port-records", "title": "Blue Intelligence port-of-entry records (places-v1 world/port)", "repo": "https://github.com/Berry-Mappemonde/blue-intelligence-936da9fb",
     "file": FILES["ports"], "licence": "MIT", "attribution": "Clement Filisetti and Association Berry-Mappemonde"},
    {"id": "navimap-ground-quality", "title": "NaviMap-Ground source quality profiles", "repo": "https://github.com/Berry-Mappemonde/NaviMap-Ground",
     "file": FILES["source_quality"], "licence": "MIT OR Apache-2.0", "attribution": "Berry-Mappemonde / NaviMap Ground (labels translated to English)"},
    {"id": "naviguide-simulator-style", "title": "NAVIGUIDE simulator chart look", "repo": "https://github.com/Berry-Mappemonde/NAVIGUIDE",
     "file": "NAVIGUIDE/naviguide-simulator/src/index.css", "licence": "MIT", "attribution": "Berry-Mappemonde / NAVIGUIDE"},
]


def r(x):
    v = round(float(x), DECIMALS)
    return 0.0 if v == 0 else v


def pt(c):
    return [r(c[0]), r(c[1])]


def load(src, key):
    path = os.path.join(src, FILES[key])
    with open(path, "rb") as fh:
        raw = fh.read()
    return json.loads(raw.decode("utf-8")), hashlib.sha256(raw).hexdigest()


def haversine_km(a, b):
    la1, la2 = math.radians(a[1]), math.radians(b[1])
    dla, dlo = la2 - la1, math.radians(b[0] - a[0])
    h = math.sin(dla / 2) ** 2 + math.cos(la1) * math.cos(la2) * math.sin(dlo / 2) ** 2
    return 2 * EARTH_RADIUS_KM * math.asin(math.sqrt(h))


def perp_dist(p, a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    if dx == 0 and dy == 0:
        return math.hypot(p[0] - a[0], p[1] - a[1])
    t = max(0.0, min(1.0, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / (dx * dx + dy * dy)))
    return math.hypot(p[0] - a[0] - t * dx, p[1] - a[1] - t * dy)


def simplify(points, tol):
    if len(points) < 3:
        return list(points)
    keep = [False] * len(points)
    keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    while stack:
        i, j = stack.pop()
        best, idx = -1.0, -1
        for k in range(i + 1, j):
            d = perp_dist(points[k], points[i], points[j])
            if d > best:
                best, idx = d, k
        if best > tol:
            keep[idx] = True
            stack.append((i, idx))
            stack.append((idx, j))
    return [p for p, k in zip(points, keep) if k]


def clip_ring(ring, bbox):
    minx, miny, maxx, maxy = bbox
    edges = [(0, minx, True), (0, maxx, False), (1, miny, True), (1, maxy, False)]
    out = ring[:-1] if ring and ring[0] == ring[-1] else list(ring)
    for axis, val, is_min in edges:
        if not out:
            break
        inside = (lambda p: p[axis] >= val) if is_min else (lambda p: p[axis] <= val)
        res = []
        for i, cur in enumerate(out):
            prev = out[i - 1]
            if inside(cur):
                if not inside(prev):
                    res.append(intersect(prev, cur, axis, val))
                res.append(cur)
            elif inside(prev):
                res.append(intersect(prev, cur, axis, val))
        out = res
    if len(out) < 3:
        return []
    return out + [out[0]]


def intersect(a, b, axis, val):
    t = (val - a[axis]) / (b[axis] - a[axis])
    p = [a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])]
    p[axis] = val
    return p


def clip_segment(a, b, bbox):
    minx, miny, maxx, maxy = bbox
    t0, t1 = 0.0, 1.0
    dx, dy = b[0] - a[0], b[1] - a[1]
    for p, q in ((-dx, a[0] - minx), (dx, maxx - a[0]), (-dy, a[1] - miny), (dy, maxy - a[1])):
        if p == 0:
            if q < 0:
                return None
            continue
        t = q / p
        if p < 0:
            t0 = max(t0, t)
        else:
            t1 = min(t1, t)
        if t0 > t1:
            return None
    return [a[0] + t0 * dx, a[1] + t0 * dy], [a[0] + t1 * dx, a[1] + t1 * dy]


def clip_polyline(points, bbox):
    lines, cur = [], []
    for a, b in zip(points, points[1:]):
        seg = clip_segment(a, b, bbox)
        if seg is None:
            if len(cur) > 1:
                lines.append(cur)
            cur = []
            continue
        s, e = seg
        if not cur:
            cur = [s]
        elif cur[-1] != s:
            if len(cur) > 1:
                lines.append(cur)
            cur = [s]
        cur.append(e)
    if len(cur) > 1:
        lines.append(cur)
    return lines


def in_ring(p, ring):
    x, y = p
    inside = False
    for i in range(len(ring) - 1):
        (x1, y1), (x2, y2) = ring[i], ring[i + 1]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            inside = not inside
    return inside


def polygons_of(geom):
    return geom["coordinates"] if geom["type"] == "MultiPolygon" else [geom["coordinates"]]


def in_geom(p, geom):
    for poly in polygons_of(geom):
        if in_ring(p, poly[0]) and not any(in_ring(p, hole) for hole in poly[1:]):
            return True
    return False


def zone_props(props):
    return {k: props[k] for k in ("mrgid", "name", "geoname", "iso2", "sovereign")}


def find_stop_zone(p, eez):
    hits = [f for f in eez["features"] if in_geom(p, f["geometry"])]
    hits.sort(key=lambda f: (f["properties"].get("pol_type") != "200NM", f["properties"]["mrgid"]))
    if hits:
        return dict(zone_props(hits[0]["properties"]), match_method="point-in-polygon")
    # Harbour basins often fall on land or in a gap of the simplified v12 outline: take the nearest boundary.
    best = min(((min(perp_dist(p, a, b) for poly in polygons_of(f["geometry"]) for ring in poly for a, b in zip(ring, ring[1:])),
                 f["properties"]["mrgid"], f) for f in eez["features"]), key=lambda t: (t[0], t[1]))
    if best[0] > NEAREST_ZONE_MAX_DEG:
        return None
    return dict(zone_props(best[2]["properties"]), match_method="nearest-boundary",
                boundary_distance_deg=round(best[0], 6))


def lonlat_to_merc_km(lon, lat):
    return (math.radians(lon) * EARTH_RADIUS_KM,
            EARTH_RADIUS_KM * math.log(math.tan(math.pi / 4 + math.radians(lat) / 2)))


def merc_km_to_lonlat(x, y):
    return (math.degrees(x / EARTH_RADIUS_KM), math.degrees(2 * math.atan(math.exp(y / EARTH_RADIUS_KM)) - math.pi / 2))


def fit_bbox(points, pad, min_w_km):
    xs, ys = zip(*(lonlat_to_merc_km(*p) for p in points))
    cx, cy = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2
    w = max((max(xs) - min(xs)) * pad, (max(ys) - min(ys)) * pad * TABLE_ASPECT, min_w_km)
    h = w / TABLE_ASPECT
    lo = merc_km_to_lonlat(cx - w / 2, cy - h / 2)
    hi = merc_km_to_lonlat(cx + w / 2, cy + h / 2)
    return [r(lo[0]), r(lo[1]), r(hi[0]), r(hi[1])]


def build_corridor(route):
    feats = route["features"]
    legs, started = [], False
    for f in feats:
        g, p = f["geometry"], f["properties"]
        if g["type"] != "LineString":
            continue
        if p.get("from") == "La Rochelle" and not started:
            started = True
        if started:
            legs.append(f)
            if p.get("to") == "Marigot (Saint-Martin)":
                break
    names = set()
    lines = []
    for f in legs:
        p = f["properties"]
        names.update([p["from"], p["to"]])
        coords = [pt(c) for c in simplify(f["geometry"]["coordinates"], 0.01)]
        lines.append({"from": p["from"], "to": p["to"], "type": p.get("type", "maritime"), "coordinates": coords})
    waypoints, seen = [], set()
    for f in feats:
        g, p = f["geometry"], f["properties"]
        if g["type"] == "Point" and p.get("name") in names:
            key = (p["name"], tuple(pt(g["coordinates"])))
            if key not in seen:
                seen.add(key)
                waypoints.append({"name": p["name"], "lon": pt(g["coordinates"])[0], "lat": pt(g["coordinates"])[1]})
    return lines, waypoints


def build_zone(feature, harbour_bboxes):
    props = feature["properties"]
    polys = polygons_of(feature["geometry"])
    tol = 0.002 if props["mrgid"] == 5677 else 0.0005
    polygons = []
    for poly in polys:
        rings = []
        for i, ring in enumerate(poly):
            if props["mrgid"] == 5677:
                ring = clip_ring(ring, CORSICA_BBOX)
            simp = simplify(ring, tol) if len(ring) >= 4 else []
            if len(simp) >= 4:
                rings.append([pt(c) for c in simp])
            elif i == 0:
                break
        if rings:
            polygons.append(rings)
    out = zone_props(props)
    out["pol_type"] = props.get("pol_type")
    out["polygons"] = polygons
    out["clip_bbox"] = list(CORSICA_BBOX) if props["mrgid"] == 5677 else None
    out["simplify_tolerance_deg"] = tol
    return out


def build_records(ports, stop):
    feats = ports["features"]
    validated = [f for f in feats if f["properties"].get("validated") is True]
    primary = min(validated, key=lambda f: (haversine_km(stop, f["geometry"]["coordinates"]), f["properties"]["id"]))
    pc = primary["geometry"]["coordinates"]
    hidden = [f for f in feats if f is not primary and f["properties"].get("validated") is not True
              and haversine_km(pc, f["geometry"]["coordinates"]) <= DUPLICATE_RADIUS_KM]
    hidden.sort(key=lambda f: f["properties"]["id"])
    return primary, hidden


def record_out(f, zones_by_id):
    p = f["properties"]
    lon, lat = pt(f["geometry"]["coordinates"])
    z = zones_by_id.get(p["mrgid"])
    return {
        "id": p["id"], "name": p["name"], "city": p.get("city"), "zone_name": p.get("zone_name"),
        "lon": lon, "lat": lat, "validated": bool(p.get("validated")), "mrgid": p["mrgid"],
        "source_urls": list(p.get("source_urls") or []), "extracted_at": p["extracted_at"],
        "zone": zone_props(z["properties"]) if z else None,
        "source": "BI places-v1 world/port",
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default=DEFAULT_SRC)
    ap.add_argument("--out", default=OUT)
    args = ap.parse_args()

    route, h_route = load(args.src, "route")
    eez, h_eez = load(args.src, "eez")
    ports, h_ports = load(args.src, "ports")
    quality, h_quality = load(args.src, "source_quality")
    hashes = {"route": h_route, "eez": h_eez, "ports": h_ports, "source_quality": h_quality}

    zones_by_id = {f["properties"]["mrgid"]: f for f in eez["features"]}
    corridor, waypoints = build_corridor(route)
    stops = {}
    for f in route["features"]:
        if f["geometry"]["type"] == "Point":
            stops.setdefault(f["properties"]["name"], f["geometry"]["coordinates"])

    escales = []
    for e in ESCALES:
        stop = stops[e["stop_name"]]
        primary, hidden = build_records(ports, stop)
        rec = record_out(primary, zones_by_id)
        hid = []
        for h in hidden:
            ho = record_out(h, zones_by_id)
            ho["hidden_reason"] = "not validated"
            hid.append(ho)
        bbox = fit_bbox([stop, primary["geometry"]["coordinates"]], 1.7, 2.6)
        prof = quality["profiles"][e["profile"]]
        escales.append({
            "id": e["id"], "name": e["name"],
            "route_stop": {"name": e["stop_name"], "lon": pt(stop)[0], "lat": pt(stop)[1], "source": "NAVIGUIDE route_2027"},
            "stop_zone": find_stop_zone(stop, eez),
            "primary_record": rec,
            "hidden_records": hid,
            "uncertainty_profile": {"id": e["profile"], "assigned_by": ASSIGNED_BY,
                                    "halo_rule": "inner ring radius = sigma_xy_m.typical, outer ring radius = sigma_xy_m.max",
                                    "sigma_xy_m": prof["sigma_xy_m"]},
            "harbour_view": {"bbox": bbox, "aspect": TABLE_ASPECT},
            "build_check": {"gap_km_unrounded": round(haversine_km(stop, primary["geometry"]["coordinates"]), 6)},
        })

    profiles = {}
    for pid in sorted(quality["profiles"]):
        prof = quality["profiles"][pid]
        profiles[pid] = {"label": PROFILE_LABELS_EN[pid], "sigma_xy_m": prof["sigma_xy_m"], "s57": prof["s57"],
                         "s101": prof["s101"], "osm": prof["osm"]}

    zones = [build_zone(zones_by_id[m], None) for m in ZONE_IDS]
    marigot_bbox = next(e["harbour_view"]["bbox"] for e in escales if e["id"] == BORDER["escale_id"])
    wide = [marigot_bbox[0] - 0.2, marigot_bbox[1] - 0.2, marigot_bbox[2] + 0.2, marigot_bbox[3] + 0.2]
    border_lines = []
    for m in BORDER["between"]:
        ring = polygons_of(zones_by_id[m]["geometry"])[0][0]
        for line in clip_polyline(ring, wide):
            border_lines.append({"mrgid": m, "coordinates": [pt(c) for c in line]})

    corridor_pts = [c for leg in corridor for c in leg["coordinates"]]
    lons, lats = [c[0] for c in corridor_pts], [c[1] for c in corridor_pts]

    bundle = {
        "schema": SCHEMA,
        "bundle_version": BUNDLE_VERSION,
        "reference_date": REFERENCE_DATE,
        "thresholds": THRESHOLDS,
        "earth_radius_km": EARTH_RADIUS_KM,
        "rules": RULES,
        "sources": SOURCES,
        "generated_from": {"script": "scripts/build_bundle.py", "input_sha256": hashes,
                           "bi_snapshot": ports.get("snapshot", {}).get("generatedAt"),
                           "eez_attribution": eez.get("attribution")},
        "corridor": {"name": "NAVIGUIDE 2027, La Rochelle to Marigot", "simplify_tolerance_deg": 0.01,
                     "legs": corridor, "waypoints": waypoints,
                     "overview_view": {"bbox": fit_bbox([(min(lons), min(lats)), (max(lons), max(lats))], 1.12, 100), "aspect": TABLE_ASPECT}},
        "zones": zones,
        "zone_borders": [dict(BORDER, lines=border_lines)],
        "navimap_profiles": {"source": "NaviMap-Ground source_quality.json v" + quality.get("version", "?"),
                             "disclaimer": NAVIMAP_DISCLAIMER_EN, "non_navigation": NON_NAVIGATION_EN,
                             "code_notes": CODE_NOTES_EN, "profiles": profiles},
        "safety_banner": "Harbour-call preparation and science outreach tool — not for navigation. Does not replace official ENC charts.",
        "escales": escales,
    }
    text = json.dumps(bundle, sort_keys=True, indent=1, ensure_ascii=False) + "\n"
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(text)
    data = text.encode("utf-8")
    print(f"wrote {args.out} ({len(data)} bytes, sha256 {hashlib.sha256(data).hexdigest()})")
    for e in escales:
        print(f"  {e['id']}: gap {e['build_check']['gap_km_unrounded']} km, stop zone {e['stop_zone'] and e['stop_zone']['mrgid']}, "
              f"record zone {e['primary_record']['mrgid']}, hidden {len(e['hidden_records'])}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
