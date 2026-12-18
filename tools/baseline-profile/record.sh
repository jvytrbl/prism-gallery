#!/usr/bin/env bash
# Runs inside the emulator started by .github/workflows/baseline-profile.yml:
#   1. measures cold start and grid scrolling with the profile that is committed now,
#   2. records a new startup / baseline profile into app/src/release/generated/baselineProfiles,
#   3. measures again with the new profile, and writes a before/after table.
set -euo pipefail

OUT=build/speed
mkdir -p "$OUT"

measure() {
  ./gradlew --no-daemon :baselineprofile:connectedBenchmarkReleaseAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=Macrobenchmark
  find baselineprofile/build/outputs -name '*benchmarkData.json' -exec cp {} "$OUT/$1.json" \;
}

measure before
./gradlew --no-daemon :app:generateBaselineProfile
measure after

python3 tools/baseline-profile/summary.py "$OUT/before.json" "$OUT/after.json" | tee "$OUT/summary.md"
