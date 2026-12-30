#!/usr/bin/env bash
# try.sh SYSTEM OUT: the published archives of MAAT, DTX, YMXS and YMXR for one
# system, used as after a download. Each archive must match its line in
# MANIFEST.txt, and each program must print its help and its release. Then the
# programs convert tunes of this repository. OUT/files.txt has the SHA-256 of
# each file that they write, so the systems can be compared.
#
# The releases are in MAAT, DTX, YMXS and YMXR. With ZIPS, the archives come
# from the folders ZIPS/maat, ZIPS/dtx, ZIPS/ymxs and ZIPS/ymxr.
set -euo pipefail
system=$1
tunes=$PWD
mkdir -p "$2"
out=$(cd "$2" && pwd)
mkdir -p "$out/zips" "$out/bin" "$out/files"
exe=
case $system in win-*) exe=.exe ;; esac

# The shell of Git on Windows has sha256sum, and no shasum and unzip.
sha() {
  if command -v sha256sum > /dev/null; then sha256sum < "$1"; else shasum -a 256 < "$1"; fi \
    | cut -c1-64
}
unpack() { # unpack ZIP FOLDER
  case $system in
    win-*) cp "$1" "$2/archive.zip"
      (cd "$2" && /c/Windows/System32/tar.exe -xf archive.zip && rm archive.zip) ;;
    *) unzip -q -o "$1" -d "$2" ;;
  esac
}
count=0

# archive REPOSITORY NAME RELEASE TAG PROGRAM...
archive() {
  local repository=$1 name=$2 release=$3 tag=$4 from="$out/zips/$2" zip hash program got
  shift 4
  zip=$name-tools-$system-v$release.zip
  mkdir -p "$from" "$out/bin/$name"
  if [ -n "${ZIPS:-}" ]; then
    cp "$ZIPS/$name/$zip" "$ZIPS/$name/MANIFEST.txt" "$from/"
  else
    gh release download "$tag" -R "odipar/$repository" -D "$from" -p "$zip" -p MANIFEST.txt
  fi
  hash=$(sha "$from/$zip")
  [ ${#hash} = 64 ] && grep -F "$zip" "$from/MANIFEST.txt" | grep -qF "$hash" \
    || { echo "$zip is not the file of MANIFEST.txt"; exit 1; }
  unpack "$from/$zip" "$out/bin/$name"
  got=$(cd "$out/bin/$name" && ls | grep -v LICENSE | tr '\n' ' ')
  [ "$got" = "$(for program in "$@"; do echo "$program$exe"; done | sort | tr '\n' ' ')" ] \
    || { echo "$zip has other programs: $got"; exit 1; }
  for program in "$@"; do
    "$out/bin/$name/$program$exe" -help > "$out/help.txt" 2>&1 < /dev/null
    [ -s "$out/help.txt" ] || { echo "$program -help prints an empty text"; exit 1; }
    got=$("$out/bin/$name/$program$exe" -version < /dev/null 2>&1)
    case $got in
      "$program "*) ;;
      *) echo "$program -version prints: $got"; exit 1 ;;
    esac
    count=$((count + 1))
  done
  echo "$zip: $# programs, the last one prints $got"
}

archive MAAT maat "$MAAT" "go/v$MAAT" dmaat maat
archive DTX dtx "$DTX" "v$DTX" dtx-blobs dtx-package dtx-write
archive YMXS ymxs "$YMXS" "v$YMXS" ym-to-ymxs ymxs-check ymxs-csv-to-json \
  ymxs-json-to-csv ymxs-merge
archive YMXR ymxr "$YMXR" "v$YMXR" ym-to-ymxr ym-to-ymxs ymxr-bind ymxr-check \
  ymxr-layout ymxr-multi ymxr-prg ymxr-sndh ymxr-trace ymxs-check ymxs-csv-to-json \
  ymxs-json-to-csv ymxs-merge ymxs-to-prg ymxs-to-sndh ymxs-to-ymxr

maat() { "$out/bin/maat/$1$exe" "${@:2}"; }
dtx() { "$out/bin/dtx/$1$exe" "${@:2}"; }
ymxs() { "$out/bin/ymxs/$1$exe" "${@:2}"; }
ymxr() { "$out/bin/ymxr/$1$exe" "${@:2}"; }
same() { cmp "$1" "$2" || { echo "$1 and $2 differ"; exit 1; }; }

cd "$out/files"
n=0
for tune in "Turrican - world 4-3" "Synergy Credits" "Retrigger retune, built"; do
  n=$((n + 1))
  ym=$tunes/ym/test/$tune.ym
  maat maat -silent < "$ym" > $n.maat
  maat dmaat -silent < $n.maat > $n.back
  head -c "$(wc -c < "$ym" | tr -d ' ')" $n.back > $n.whole
  same "$ym" $n.whole
  ymxs ym-to-ymxs -silent < "$ym" > $n.ymxs
  ymxr ym-to-ymxs -silent < "$ym" > $n.again
  same $n.ymxs $n.again
  ymxs ymxs-check -silent < $n.ymxs > $n.check
  ymxs ymxs-json-to-csv -silent < $n.ymxs > $n.csv
  ymxs ymxs-csv-to-json -silent < $n.csv > $n.json
  ymxr ymxs-to-ymxr -silent < $n.ymxs > $n.ymxr
  ymxr ymxr-check -silent < $n.ymxr
  ymxr ymxr-trace -silent < $n.ymxr > $n.jsonl
  ymxr ymxs-to-sndh -silent < $n.ymxs > $n.sndh
  ymxr ymxs-to-sndh -silent -buffered < $n.ymxs > $n-buffered.sndh
  ymxr ymxs-to-prg -silent < $n.ymxs > $n.prg
done
cat 1.ymxs 2.ymxs | ymxs ymxs-merge -silent > set.ymxs
ymxr ymxr-prg -silent 1.ymxr 2.ymxr > set.prg
printf '"16","40"\n17,41\n18,42\n' > table.csv
dtx dtx-write -v7 < table.csv > table.dtx
dtx dtx-write -text < table.dtx > table.text
dtx dtx-package < table.dtx > table.bin

for file in *; do
  [ -s "$file" ] || { echo "$file is empty"; exit 1; }
  echo "$(sha "$file")  $file"
done > "$out/files.txt"
echo "$system: $count programs start, $(wc -l < "$out/files.txt" | tr -d ' ') files written"
