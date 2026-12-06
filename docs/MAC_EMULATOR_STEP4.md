# Step 4 on the MacBook Air M2 — PICO OS 6 emulator, calibration, screenshots

The Linux build box cannot run the PICO OS 6 emulator (macOS Apple Silicon / Windows only), so steps 1–3 and 5 were done there
(APK builds, all tests green, see `AGENTIC_WORKFLOW.md` §6). This page is the copy-paste run for the Mac.
Everything below is free: Homebrew, JDK 17, Android command-line tools, `@picoxr/pico-cli` (npm), PICO emulator image.

## 0. One-time tools (skip what is already installed)

```bash
# JDK 17, Node >= 20 (pico-cli requirement), Android command-line tools
brew install --cask zulu@17
brew install node@22 gh
brew install --cask android-commandlinetools
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
export ANDROID_HOME="$HOME/Library/Android/sdk"; export ANDROID_SDK_ROOT="$ANDROID_HOME"
mkdir -p "$ANDROID_HOME"
sdkmanager --sdk_root="$ANDROID_HOME" --licenses            # read and accept the Android SDK licences yourself
sdkmanager --sdk_root="$ANDROID_HOME" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/build-tools/35.0.0:$PATH"
adb version                                                  # expect 1.0.41 / 37.x

# PICO CLI (public npm package; 1.0.0 was the latest stable on 2026-12-06)
npm install -g @picoxr/pico-cli@latest
pico-cli --version
pico-cli doctor                      # read the report; add --fix only for items it says it can repair
pico-cli emulator setup              # prerequisites + repair guidance for the emulator
pico-cli emulator install            # downloads the latest PICO OS 6 emulator bundle (free; may ask for PICO terms/sign-in)
```

If `pico-cli` asks you to sign in or accept PICO terms, do it yourself in the window it opens (no password goes to any agent).

## 1. Get the repo and build once

```bash
gh repo clone Berry-Mappemonde/bm-harbor-spatial ~/bm-harbor-spatial    # private repo
cd ~/bm-harbor-spatial
echo "sdk.dir=$ANDROID_HOME" > pico-android/local.properties          # git-ignored
python3 scripts/sync_shared.py --check
(cd pico-android && ./gradlew testDebugUnitTest assembleDebug)
```

## 2. Start the emulator (terminal 1) and install the app (terminal 2)

```bash
# terminal 1 — keep open
pico-cli emulator start --watch
```

```bash
# terminal 2
cd ~/bm-harbor-spatial
adb devices                                   # expect one "emulator-5554  device" line
cd pico-android && ./scripts/build_and_install_emu.sh
```

## 3. Read the metres→dp value and check for crashes (terminal 3)

```bash
adb logcat -c; adb shell am force-stop org.berrymappemonde.harborspatial
adb shell am start -n org.berrymappemonde.harborspatial/.platform.LaunchActivity
adb logcat -d -s HarborSpatial                # expect: "1.0f.metersToDp = <N>.dp"  -> note <N>
adb logcat -d -b crash                        # expect: empty (no FATAL EXCEPTION)
adb logcat -d | grep -E "FATAL|AndroidRuntime" | grep -i harborspatial || echo "no crash"
```

## 4. Calibrate `ASSUMED_VOLUME_DISTANCE_M`

File: `pico-android/app/src/main/java/org/berrymappemonde/harborspatial/spatial/SceneLayout.kt`, `companion object`
(`const val ASSUMED_VOLUME_DISTANCE_M = 1.1`). Result of the 2026-12-06 run: 1.1 confirmed, `1.0f.metersToDp = 1250.0.dp`.

Target in the emulator: the chart table about **1.1 m** in front, tilted **22°**, and in the Ajaccio view both panels fully
readable, above the halo, not overlapping each other, not clipped by the volume.

Loop (change only this constant; try 1.1 → 1.3 → 1.5 if the table is too close/clipped, 0.9 if too far):

```bash
cd ~/bm-harbor-spatial/pico-android
sed -i '' 's/const val ASSUMED_VOLUME_DISTANCE_M = .*/const val ASSUMED_VOLUME_DISTANCE_M = 1.3/' \
  app/src/main/java/org/berrymappemonde/harborspatial/spatial/SceneLayout.kt
./gradlew testDebugUnitTest && ./scripts/build_and_install_emu.sh
```

Do not touch `shared/harbor_spatial_bundle.json` or `shared/evaluator_test_vectors.json`. Only if panels still touch the halo,
raise `panel.clearance_above_halo_m` in `shared/design_tokens.json` and immediately run `python3 scripts/sync_shared.py`.

When it looks right, replace the `VERIFY on Mac: ...` sentence in the KDoc above `class SceneLayout` with the observation, e.g.
`Calibrated on PICO OS 6 emulator <version>, 2026-12-xx: ASSUMED_VOLUME_DISTANCE_M = <value>, 1.0f.metersToDp = <N>.dp.`

## 5. Jury path with the native PICO pointer + 3 screenshots

Use the emulator controller ray (mouse) — `adb shell input tap` does not drive spatial rays. `pico-cli emulator input tap
--source controller --hand right --x <0..1> --y <0..1>` is the scripted alternative.

```bash
cd ~/bm-harbor-spatial && mkdir -p docs/screenshots
# a) Overview: table, cyan corridor, "Ajaccio · READY" and "Marigot · BLOCKED", "not for navigation" banner visible
adb exec-out screencap -p > docs/screenshots/overview.png
# b) Select Ajaccio: READY, 0.8 km, "1 other record hidden: not validated." in the Official sources panel
adb exec-out screencap -p > docs/screenshots/ajaccio.png
# c) Press "Back to overview", select Marigot: BLOCKED, 12.9 km, FR/UK border highlighted, banner visible
adb exec-out screencap -p > docs/screenshots/marigot.png
file docs/screenshots/*.png                   # three PNGs, non-zero size
```

`adb exec-out screencap` returns a black frame for this spatial app (verified): use `pico-cli capture screenshot -o docs/screenshots/<name>.png` instead, and wait ~30 s after each click for the render to settle.

## 6. Close the emulator (thermal hygiene on the M2)

```bash
# terminal 1: Ctrl-C to stop --watch (otherwise it restarts the emulator), then:
pico-cli emulator stop
pico-cli emulator status                      # expect: not running
```

## 7. Record and push

Fill the `1.0f.metersToDp` and `ASSUMED_VOLUME_DISTANCE_M` lines in `README.md` (section "Build status") and
`AGENTIC_WORKFLOW.md` §6, then:

```bash
python3 scripts/sync_shared.py --check
(cd pico-android && ./gradlew testDebugUnitTest)
grep -c uses-permission pico-android/app/src/main/AndroidManifest.xml   # expect 0
git add docs/screenshots README.md AGENTIC_WORKFLOW.md pico-android/app/src/main/java/org/berrymappemonde/harborspatial/spatial/SceneLayout.kt shared/design_tokens.json pico-android
git commit -m "Emulator calibration: ASSUMED_VOLUME_DISTANCE_M=<value>, metersToDp=<N>, jury screenshots"
git push origin main
```
