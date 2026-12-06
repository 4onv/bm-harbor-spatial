# BM Harbor Spatial

A native **PICO OS 6** spatial app (Kotlin, PICO Spatial SDK 6.3.4) built by **Association Berry-Mappemonde** for the PICO spatial hackathon.
A tilted holographic chart table shows the NAVIGUIDE 2027 expedition corridor (La Rochelle → Marigot). Point and pinch a harbour beacon
and the table zooms from corridor scale to harbour scale and explains, in 3D, **why a port-of-entry record is or is not ready** for the
harbour call: route stop vs official record, the gap in km, the source age, and the EEZ (Marine Regions v12) each point falls in.

> Harbour-call preparation and science outreach tool — not for navigation. Does not replace official ENC charts.

Fully offline: zero Android permissions (no `INTERNET`), no network call, no audio, data bundled in the APK.

## Repository layout

| Path | What it is |
|---|---|
| `pico-android/` | **Deliverable.** Native PICO OS 6 Kotlin project (Gradle, Compose, Spatial SDK 6.3.4). |
| `shared/` | The data contract: `harbor_spatial_bundle.json`, `design_tokens.json`, `evaluator_test_vectors.json`. |
| `spatial-workbench-web/` | Phase 1 browser workbench (React + Three.js) used to design and test the scene before the headset. |
| `scripts/build_bundle.py` | Deterministic bundle builder from the public BM repositories. |
| `scripts/sync_shared.py` | Copies `shared/` into `pico-android/` and generates `HarborTokens.kt`; `--check` verifies SHA-256. |
| `backend/`, `frontend/`, `mobile/` | Emergent platform scaffolding only (the preview bridge in `frontend/` hosts the workbench). Not part of the deliverable. |

## Verdict rules (same in Kotlin and TypeScript)

Computed by `HarborEvaluator.kt` / `harborEvaluator.ts`, checked against every vector in `shared/evaluator_test_vectors.json`
(thresholds: `review_gap_km` 1.0, `block_gap_km` 5.0, `review_age_days` 180, `block_age_days` 365).

- **BLOCKED** if any of: zone mismatch (route-stop EEZ ≠ record EEZ, or unknown route-stop EEZ), gap > 5 km,
  source older than 365 days (age > 365).
- **NEEDS_REVIEW** if not blocked and any of: no official record, 1.0 ≤ gap ≤ 5.0 km, 180 ≤ age ≤ 365 days,
  record not validated, invalid or future source date.
- **READY** otherwise (gap < 1.0 km and age < 180 days, same EEZ, validated record, valid source date).

Boundaries: exactly 1.0 km and exactly 5.0 km are NEEDS_REVIEW; exactly 180 and exactly 365 days are NEEDS_REVIEW.
A missing record gives `NO_OFFICIAL_RECORD` only (no gap, age or zone check). Distances use haversine on R = 6371 km and
are compared unrounded (display rounds half-up to 0.1 km); age is whole UTC calendar days to the fixed reference date **2026-12-06**.

Live data: **Ajaccio → READY** (0.8 km, 102 days, same EEZ 5677); **Marigot → BLOCKED** (`ZONE_MISMATCH`, `GAP_OVER_LIMIT`, 12.9 km).

## Jury flow on the PICO OS 6 emulator (≤ 3 minutes, ~2 minutes in practice)

1. Launch **BM Harbor Spatial**. The chart table appears ~1.1 m ahead, tilted 22°, with the cyan corridor and two beacons:
   `Ajaccio · READY` (green) and `Marigot · BLOCKED` (red). The safety banner sits under the table.
2. Point at the Ajaccio beacon and pinch / click. The table zooms (1.4 s, ease-in-out) to harbour scale: route stop, official record,
   gap vector `0.8 km`, uncertainty halo, France EEZ outline.
3. Two panels rise above the harbour: **Official sources & EEZ** (record, MRGID 5677, source date, `1 other record hidden: not validated.`)
   and **Spatial diagnosis** (READY, reasons, thresholds). Panel bottoms clear the halo by 0.15 m.
4. Press **Back to overview**, then select Marigot: zone mismatch, `12.9 km` gap, the FR / UK (Saint-Martin / Anguilla) border highlighted,
   verdict BLOCKED with the two reasons.
5. Optional: show `adb logcat -s HarborSpatial` for the `1.0f.metersToDp` line and airplane mode to prove offline.

## Setup on a MacBook Air M2

```bash
brew install --cask zulu@17                       # JDK 17
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
# Android Studio (Ladybug or newer) > SDK Manager: Android 15 (API 35), Platform-Tools
export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"
# PICO developer tools: install pico-cli and the PICO OS 6 emulator image (PICO developer portal)
pico-cli emulator start --watch
```

The Gradle wrapper JAR is not committed (it could not be fetched in the authoring sandbox). Create it once:

```bash
cd pico-android && gradle wrapper --gradle-version 8.10.2   # brew install gradle; or open pico-android in Android Studio
```

## Commands

```bash
python3 scripts/sync_shared.py            # copy shared/ into pico-android + regenerate HarborTokens.kt (idempotent)
python3 scripts/sync_shared.py --check    # non-zero exit and the mismatching path if any copy drifted
cd pico-android
./gradlew testDebugUnitTest               # Kotlin evaluator vectors + live bundle + panel clearance tests
./scripts/build_and_install_emu.sh        # check, assembleDebug, adb install -r, am start
```

## dp ↔ metre verification

`shared/design_tokens.json` stores physical sizes in **metres**; `*_dp` values are design-time hints only. Kotlin converts at runtime with
`Float.metersToDp` / `Dp.toMeters` (`com.pico.spatial.ui.platform`) and never assumes 1 dp = 1 mm. On launch the app logs once:

```bash
adb logcat -s HarborSpatial    # expect: "1.0f.metersToDp = <N>.dp"
```

Note the value in the proof video; the table size (1.6 × 1.0 m) and panel size (0.95 × 0.80 m) follow from it automatically.

## Web workbench (Phase 1)

```bash
cd spatial-workbench-web
yarn install
yarn dev        # http://localhost:5173
yarn test       # 23 evaluator tests on the shared vectors
yarn build
```

## Licence

Code: MIT, © 2026 Association Berry-Mappemonde (`LICENSE`). Data and fonts keep their own licences: see `DATA_SOURCES.md`.
