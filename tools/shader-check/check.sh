#!/usr/bin/env bash
# Compiles every shader of the editor's Adjust/Enhance pipeline as GLSL ES 1.00 (glslangValidator) and
# test-renders them on sample pictures (WebGL 1 in headless Chromium via Playwright), comparing the GPU result
# with the CPU mirror of the grade.
#
# Usage (from the repository root):  tools/shader-check/check.sh
# Needs: glslangValidator (apt: glslang-tools), Node.js with Playwright and Chromium.
set -euo pipefail
cd "$(dirname "$0")/../.."
OUT=app/build/shader-check

# 1. Export the shaders, sample pictures and CPU references (a unit test).
./gradlew --no-daemon -q :app:testDebugUnitTest --tests '*ShaderExportTest*'

# 2. Compile each shader as OpenGL ES 2.0 / GLSL ES 1.00.
TMP=$(mktemp -d)
for f in "$OUT"/*.vert "$OUT"/*.frag; do
  name=$(basename "$f")
  { echo "#version 100"; cat "$f"; } > "$TMP/$name"
  glslangValidator "$TMP/$name" > "$TMP/log" || { cat "$TMP/log"; echo "FAIL: $name does not compile"; exit 1; }
  echo "compiled  $name"
done
rm -rf "$TMP"

# 3. Render on sample pictures and compare.
node tools/shader-check/render.cjs "$OUT"
