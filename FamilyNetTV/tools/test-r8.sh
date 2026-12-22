#!/usr/bin/env bash
# Build the same source with both compilers, without release keys; check the
# unchanged APK resources and presence of manifest components in DEX output.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
BUILD_TOOLS="${BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
(
  unset SIGNING_KEYSTORE SIGNING_PASSWORD
  OUT_DIR="$OUT/d8" DEX_COMPILER=d8 bash tools/build.sh
  OUT_DIR="$OUT/r8" DEX_COMPILER=r8 bash tools/build.sh
)
python3 - "$OUT" <<'PY'
import os
import re
import sys
import zipfile

root = sys.argv[1]
pin = b"41ebf3742d244e448e8243e923665f8682f223636740c25484accfebe860d640"
official = os.environ.get("OFFICIAL_RELEASE", "0") == "1"

def inspect(compiler):
    apk = os.path.join(root, compiler, "unsigned.apk")
    with zipfile.ZipFile(apk) as z:
        dex = [s for s in z.namelist() if re.fullmatch(r"classes(?:[0-9]+)?\.dex", s)]
        assert dex
        assert any(pin in z.read(s) for s in dex) == official, (
            f"{compiler}: signer pin must be present in official builds only"
        )
        resources = {s: z.read(s) for s in z.namelist() if s not in dex}
        size = os.path.getsize(apk)
        dex_size = sum(z.getinfo(s).file_size for s in dex)
    return resources, size, dex_size
a, a_size, a_dex = inspect("d8")
b, b_size, b_dex = inspect("r8")
assert a == b, "R8 unexpectedly changed the manifest or linked resources"
assert b_dex < a_dex, "R8 did not reduce DEX size"
print(f"D8 APK: {a_size:,} bytes (DEX {a_dex:,}); R8 APK: {b_size:,} bytes (DEX {b_dex:,})")
print(f"APK difference: {100 * (1 - b_size / a_size):.1f}% smaller; all {len(a)} non-DEX entries byte-identical")
PY
for component in MainActivity OverlayClockService UpdateProvider; do
  "$BUILD_TOOLS/dexdump" "$OUT/r8/dex/classes.dex" | grep -F "Class descriptor  : 'Lru/nekovia/tv/$component;'" > /dev/null
done
echo "R8 static build and component checks PASSED (real device validation still required)"
