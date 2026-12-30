#!/bin/sh
# Prepare bundled native Linux toolchain libs for DroidStudio.
# Copies aapt2 + all its shared library dependencies with original SONAMEs
# into assets/toolchain/lib/, and patches libaapt2.so RUNPATH to $ORIGIN:<app files>/toolchain.
set -eu
ROOT="$(cd "$(dirname "$0")" && pwd)"
TLIB=/data/user/0/ai.antigem/files/usr/lib
DST="$ROOT/assets/toolchain/lib"
rm -rf "$DST"
mkdir -p "$DST" "$ROOT/lib/arm64-v8a"

QUEUE="libfmt.so libz.so.1 libpng16.so libexpat.so.1 libprotobuf.so libc++_shared.so libabsl_log_internal_message.so libabsl_hash.so"
DONE=""

while [ -n "$QUEUE" ]; do
  NEXT=""
  for dep in $QUEUE; do
    case " $DONE " in *" $dep "*) continue ;; esac
    DONE="$DONE $dep"
    if [ -L "$TLIB/$dep" ]; then
      cp -L "$TLIB/$dep" "$DST/$dep"
    else
      cp "$TLIB/$dep" "$DST/$dep"
    fi
    patchelf --set-rpath '$ORIGIN' "$DST/$dep"
    chmod 755 "$DST/$dep"
    for d2 in $(readelf -d "$DST/$dep" | grep NEEDED | sed -E 's/.*\[(.*)\].*/\1/'); do
      case "$d2" in libc.so|libdl.so|libm.so|liblog.so|libstdc++.so|libz.so) continue ;; esac
      NEXT="$NEXT $d2"
    done
  done
  QUEUE="$NEXT"
done

# aapt2 executable (packaged as libaapt2.so in nativeLibraryDir).
# Dependencies are extracted to files/toolchain/lib and supplied via LD_LIBRARY_PATH
# at runtime, so no hard-coded absolute path is baked into the binary.
cp "$TLIB/../bin/aapt2" "$ROOT/lib/arm64-v8a/libaapt2.so"
patchelf --remove-rpath "$ROOT/lib/arm64-v8a/libaapt2.so"
chmod 755 "$ROOT/lib/arm64-v8a/libaapt2.so"

# busybox static executable (packaged as libbusybox.so)
cp /data/user/0/ai.antigem/files/usr/tmp/busybox-arm64 "$ROOT/lib/arm64-v8a/libbusybox.so"
chmod 755 "$ROOT/lib/arm64-v8a/libbusybox.so"

echo "Prepared $(ls "$DST" | wc -l) shared libs"
ls -lh "$ROOT/lib/arm64-v8a/"
