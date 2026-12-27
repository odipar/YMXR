#!/bin/sh
# Builds the standalone YMXR programs: the sixteen tools of doc/tools.md for
# each platform. Each program has the 68000 binaries and the ninety-one
# images of DTX in it, so it can convert a dump and make a program on a
# computer without this repository and without a compiler.
#
#   release/publish.sh [version]      # the six platforms below
#   TARGETS="linux-x64" release/publish.sh
#   OUT=dir release/publish.sh
#
# They are built from go/, because go build can compile for each of the six
# platforms on any computer, without other tools. The seventh target, wasm,
# has the sixteen tools in one WebAssembly module, with the scripts to run it
# in a page and in Node (doc/tools.md 20.5).
#
# This script does not run Java, but the Maven build must have run before it.
# That build assembles the binaries with rmac and writes them to
# go/binaries/data, from which go:embed reads them. The Java tree is the
# reference, and ParityTest compares the two trees byte for byte. The release
# has only the Go programs.
#
# A Go program can be started directly, while a Java tool needs bin/run, which
# finds the class path.
set -e
cd "$(dirname "$0")/.."
REPO=$(pwd)
OUT=${OUT:-dist}
# A relative OUT starts from the repository. It is made absolute here, because
# the builds below run in go/.
case $OUT in /*) ;; *) OUT=$REPO/$OUT ;; esac
TARGETS=${TARGETS:-"win-x64 win-arm64 osx-x64 osx-arm64 linux-x64 linux-arm64 wasm"}
TOOLS="ym-to-ymxs ymxs-to-ymxr ymxs-to-sndh ymxs-to-prg \
       ym-to-ymxr ymxr-multi ymxr-bind ymxr-sndh ymxr-prg \
       ymxr-trace ymxr-layout ymxr-check \
       ymxs-check ymxs-merge ymxs-json-to-csv ymxs-csv-to-json"

# The version is part of the names of the zips. It is read as text from
# pom.xml, without running Maven.
VERSION=${1:-$(sed -n 's/.*<version>\(.*\)<\/version>.*/\1/p' pom.xml | head -1)}
if [ -z "$VERSION" ]; then
    echo "publish: pom.xml does not name a version" >&2
    exit 1
fi

# The files that go:embed reads: the cores, the stub and the clock from the
# build. If the build has not run, they are missing, and the tools would not
# have a core. Their names are read from the Go file that embeds them, so that
# there is only one list.
BINARIES=go/binaries/data
EMBEDS=go/binaries/binaries.go
names=$(grep -oE 'YMXR_[A-Za-z0-9_-]*\.bin' "$EMBEDS" | sort -u)
if [ -z "$names" ]; then
    echo "publish: $EMBEDS names no binary" >&2
    exit 1
fi
for binary in $names; do
    if [ ! -f "$BINARIES/$binary" ]; then
        echo "publish: $BINARIES/$binary is not built: run mvn process-classes" >&2
        exit 1
    fi
done

rm -rf "$OUT/release"
mkdir -p "$OUT/release"

for target in $TARGETS; do
    if [ "$target" = wasm ]; then
        # One WASI module for the sixteen tools, whose first argument is the
        # name of the tool, with its scripts beside it. -s -w as for the
        # programs.
        rm -rf "$OUT/wasm"
        mkdir -p "$OUT/wasm"
        (cd go && GOOS=wasip1 GOARCH=wasm \
            go build -trimpath -ldflags="-s -w" -o "$OUT/wasm/ymxr.wasm" ./wasm)
        cp wasm/ymxr.js wasm/ymxr-worker.js wasm/ymxr-wasi.js wasm/ymxr-node.mjs \
           wasm/package.json wasm/README.md "$OUT/wasm/"
        cp LICENSE "$OUT/wasm/LICENSE.txt"
        zip="ymxr-tools-wasm-v$VERSION.zip"
        (cd "$OUT/wasm" && zip -q -X "../release/$zip" *)
        echo "$OUT/release/$zip: $(wc -c < "$OUT/release/$zip" | tr -d ' ') bytes"
        continue
    fi
    case "$target" in
        win-*)   os=windows; ext=.exe ;;
        osx-*)   os=darwin;  ext= ;;
        linux-*) os=linux;   ext= ;;
        *) echo "publish: $target is not a platform this builds" >&2; exit 1 ;;
    esac
    case "$target" in
        *-x64)   arch=amd64 ;;
        *-arm64) arch=arm64 ;;
        *) echo "publish: $target does not name an architecture" >&2; exit 1 ;;
    esac

    # Built tools are often tried out in this directory, so the build starts
    # with an empty one.
    rm -rf "$OUT/$target"
    mkdir -p "$OUT/$target"
    # The archive has the licence, with the notices that a copy of the ST4,
    # MAAT and LHA code and of the Go runtime needs.
    cp LICENSE "$OUT/$target/LICENSE.txt"
    for tool in $TOOLS; do
        # Without CGO the program is static, and can be built for another
        # platform. -s -w leave out the symbols and the debug information,
        # which the tools do not use. -trimpath leaves out the folders of
        # this computer, so the same sources make the same bytes in another
        # folder.
        (cd go && CGO_ENABLED=0 GOOS=$os GOARCH=$arch \
            go build -trimpath -ldflags="-s -w" -o "$OUT/$target/$tool$ext" \
            ./cmd/"$tool")
    done
    zip="ymxr-tools-$target-v$VERSION.zip"
    (cd "$OUT/$target" && zip -q -X "../release/$zip" *)
    echo "$OUT/release/$zip: $(wc -c < "$OUT/release/$zip" | tr -d ' ') bytes"
done

# The list of files in the release, with their sizes and hashes:
# release/manifest.sh.
release/manifest.sh "$VERSION" "$OUT/release"

# Whether this run built the target $1. A folder for another target can be
# there from an earlier run.
built() {
    case " $TARGETS " in
        *" $1 "*) return 0 ;;
        *) return 1 ;;
    esac
}

# Test the programs for this computer as a user would run them: from another
# directory, without other files beside them and with an empty environment. A
# dump becomes a TOS program in one run, which uses all steps of the
# conversion.
case "$(uname -s)-$(uname -m)" in
    Darwin-arm64) host=osx-arm64 ;;
    Darwin-x86_64) host=osx-x64 ;;
    Linux-x86_64) host=linux-x64 ;;
    Linux-aarch64) host=linux-arm64 ;;
    *) host= ;;
esac
if [ -n "$host" ] && built "$host"; then
    try=$(mktemp -d)
    cp "ym/test/Turrican - world 4-3.ym" "$try/tune.ym"
    (cd "$try" && env -i "$OUT/$host/ym-to-ymxs" -silent < tune.ym \
        | env -i "$OUT/$host/ymxs-to-prg" -silent > TUNE.PRG)
    echo "tried: a dump through two tools from $OUT/$host, outside the repository," \
         "$(wc -c < "$try/TUNE.PRG" | tr -d ' ') bytes of program"
    rm -rf "$try"
fi
# Test the module in the same way, if Node is in the path, with only the
# script and the module from the directory of the zip.
if built wasm && command -v node >/dev/null 2>&1; then
    try=$(mktemp -d)
    cp "ym/test/Turrican - world 4-3.ym" "$try/tune.ym"
    (cd "$try" && node "$OUT/wasm/ymxr-node.mjs" ym-to-ymxs -silent < tune.ym \
        | node "$OUT/wasm/ymxr-node.mjs" ymxs-to-prg -silent > TUNE.PRG)
    echo "tried: the same through the module under Node," \
         "$(wc -c < "$try/TUNE.PRG" | tr -d ' ') bytes of program"
    rm -rf "$try"
fi

echo "$OUT/release is this release: the tools, one zip a platform and one of the module."
