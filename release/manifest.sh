#!/bin/sh
# Writes MANIFEST.txt for the directory of a release: the name, the size and
# the sha256 of every file. You can then tell the files of two releases apart
# without opening them.
#
#   release/manifest.sh VERSION DIR
#   COMMIT=e39c110 release/manifest.sh VERSION DIR
#
# For a zip, the list has the files in it. The source commit is HEAD, or the
# one in COMMIT if DIR was built from another.
set -e
VERSION=$1
DIR=$2
if [ -z "$VERSION" ] || [ ! -d "$DIR" ]; then
    echo "manifest: release/manifest.sh VERSION DIR" >&2
    exit 1
fi
COMMIT=${COMMIT:-$(git rev-parse --short HEAD 2>/dev/null || echo unknown)}

sha() {
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$1" | cut -d' ' -f1
    else
        shasum -a 256 "$1" | cut -d' ' -f1
    fi
}
size() {
    wc -c < "$1" | tr -d ' '
}

MANIFEST="$DIR/MANIFEST.txt"
{
    echo "YMXR tools - release $VERSION"
    echo "source commit $COMMIT"
    echo "doc/SPEC.md is the format, doc/BINARIES.md the files a tool"
    echo "writes, and doc/tools.md the tools"
    echo
    echo "the zips"
    echo "name  bytes  sha256  contents"
    for zip in "$DIR"/ymxr-tools-*.zip; do
        name=$(basename "$zip")
        platform=$(echo "$name" | sed "s/^ymxr-tools-//; s/-v$VERSION\.zip$//")
        if [ "$platform" = wasm ]; then
            echo "$name  $(size "$zip")  $(sha "$zip")  the tools as one WebAssembly module, and the scripts that run it"
        else
            echo "$name  $(size "$zip")  $(sha "$zip")  the tools for $platform"
        fi
    done
} > "$MANIFEST"
echo "$MANIFEST: $(grep -c . "$MANIFEST") lines"
