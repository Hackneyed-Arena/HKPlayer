#!/usr/bin/env bash
# Builds libmpv with the FFmpeg audio filters HK Player needs (alimiter,
# dynaudnorm, acompressor, loudnorm) and installs the result as
# app/libs/libmpv-local.aar, where Gradle picks it up automatically.
#
# The first run needs network: libmpv-android's download.sh fetches the
# sources and installs the matching NDK. Later runs can build offline with
# --skip-download.
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/../.." && pwd)
SRC=${LIBMPV_SRC_DIR:-$ROOT/build/libmpv-android}
REF=${LIBMPV_REF:-v0.4.1}
REPO=${LIBMPV_REPO:-https://github.com/jarnedemeulemeester/libmpv-android}
PATCH="$ROOT/tools/libmpv/ffmpeg-audio-filters.patch"
DEST="$ROOT/app/libs/libmpv-local.aar"

arches=()
skip_download=0
clean=0
patch_only=0

usage() {
    cat <<EOF
Usage: tools/libmpv/build-libmpv.sh [options]

Builds a patched libmpv AAR and installs it at app/libs/libmpv-local.aar.

Options:
  --arch <arch>      Architecture to build: armv7l, arm64, x86, x86_64.
                     Repeatable; defaults to all four (the app ships ABI
                     splits for every one of them). Use e.g. --arch arm64
                     for a quick single-ABI iteration.
  --clean            Clean the build directories before compiling.
  --skip-download    Sources are already downloaded: build offline.
  --patch-only       Only apply the FFmpeg filter patch, then exit.
  --src <dir>        Use this libmpv-android checkout instead of the default
                     (build/libmpv-android).
  -h, --help         Show this help.

Environment:
  LIBMPV_SRC_DIR, LIBMPV_REF, LIBMPV_REPO override the defaults above.
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --arch) arches+=("$2"); shift 2 ;;
        --clean) clean=1; shift ;;
        --skip-download) skip_download=1; shift ;;
        --patch-only) patch_only=1; shift ;;
        --src) SRC="$2"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "Unknown option: $1" >&2; usage >&2; exit 2 ;;
    esac
done
# HK Player ships ABI splits for all four architectures, so the AAR must too.
[[ ${#arches[@]} -eq 0 ]] && arches=(armv7l arm64 x86 x86_64)

# ---- 1. Checkout ----------------------------------------------------------
if [[ ! -d "$SRC/.git" ]]; then
    echo "==> Cloning $REPO ($REF) into $SRC"
    git clone --depth 1 --branch "$REF" "$REPO" "$SRC"
fi

# ---- 2. Patch FFmpeg (idempotent) -----------------------------------------
if git -C "$SRC" apply --check "$PATCH" 2>/dev/null; then
    git -C "$SRC" apply "$PATCH"
    echo "==> Enabled FFmpeg audio filters (alimiter, dynaudnorm, acompressor, loudnorm)"
elif git -C "$SRC" apply --reverse --check "$PATCH" 2>/dev/null; then
    echo "==> FFmpeg audio filter patch already applied"
else
    echo "error: $PATCH does not apply to $SRC (expected a $REF checkout)" >&2
    exit 1
fi
[[ $patch_only -eq 1 ]] && exit 0

# ---- 3. Sources and dependency patches ------------------------------------
cd "$SRC/buildscripts"
if [[ $skip_download -eq 0 && ! -d deps/ffmpeg ]]; then
    ./download.sh
fi
./patch.sh

# ---- 4. Build -------------------------------------------------------------
if [[ ${#arches[@]} -eq 4 ]]; then
    # Let libmpv-android build all ABIs first, then assemble once
    if [[ $clean -eq 1 ]]; then
        ./build.sh --clean
    else
        ./build.sh
    fi
else
    for arch in "${arches[@]}"; do
        echo "==> Building libmpv for $arch"
        if [[ $clean -eq 1 ]]; then
            ./build.sh --clean --arch "$arch"
        else
            ./build.sh --arch "$arch"
        fi
    done
fi

# ---- 5. Verify and install ------------------------------------------------
aar=$(ls -t "$SRC"/libmpv/build/outputs/aar/*.aar 2>/dev/null | head -1 || true)
if [[ -z "$aar" ]]; then
    echo "error: no AAR was produced" >&2
    exit 1
fi
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# Native libraries live under jni/<abi>/ inside an AAR.
unzip -oq "$aar" 'jni/*/libavfilter.so' -d "$tmp"
# Capture strings output first to avoid SIGPIPE under `set -o pipefail`
all_strings=$(strings "$tmp"/jni/*/libavfilter.so)
missing=()
for f in alimiter dynaudnorm acompressor loudnorm; do
    if ! grep -qx "$f" <<< "$all_strings"; then
        missing+=("$f")
    fi
done
if [[ ${#missing[@]} -gt 0 ]]; then
    echo "error: $aar is missing audio filters: ${missing[*]}" >&2
    exit 1
fi

mkdir -p "$(dirname "$DEST")"
cp "$aar" "$DEST"
echo "==> Installed $DEST"
echo "    Gradle now uses it instead of the published dev.jdtech.mpv:libmpv."
