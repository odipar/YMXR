#!/bin/sh
# The sizes of go/binaries/data in the release tree: each binary's bytes on
# main (HEAD, ddf8122), before pass 3b (rpre/sizes.txt) and now, a line
# "name main pre now"; then the two differences BINARIES.md 2.1 reads, and
# whether the document reads them. sizes.sh -w writes them into BINARIES.md.
S=/Users/rapido/git/YMXR-473-work/rpre
T=$HOME/git/YMXR-473-r4
cd $T || exit 1
for f in go/binaries/data/*.bin; do
  b=$(basename $f)
  main=$(git cat-file -s HEAD:$f 2>/dev/null || echo -)
  pre=$(awk -v b=$b '$1 == b {print $3}' $S/sizes.txt)
  echo "$b $main ${pre:--} $(stat -f %z $f)"
done
d=go/binaries/data
one=$(( $(stat -f %z $d/YMXR_sndh-buf.bin) - $(stat -f %z $d/YMXR_sndh.bin) ))
two=$(( $(stat -f %z $d/YMXR_sndh-defer-map-buf.bin) - $(stat -f %z $d/YMXR_sndh-defer-map.bin) ))
c1=$(printf "%d,%03d" $((one / 1000)) $((one % 1000)) | sed 's/^0,0*//')
c2=$(printf "%d,%03d" $((two / 1000)) $((two % 1000)) | sed 's/^0,0*//')
echo "YMXR_sndh-buf.bin over YMXR_sndh.bin: $c1; YMXR_sndh-defer-map-buf.bin over YMXR_sndh-defer-map.bin: $c2"
said=$(tr -s ' \n' '  ' < doc/BINARIES.md)
case "$said" in
  *"\`YMXR_sndh-buf.bin\` is $c1 bytes larger than \`YMXR_sndh.bin\`, and \`YMXR_sndh-defer-map-buf.bin\` $c2 bytes larger than"*)
    echo "BINARIES.md 2.1 reads both" ;;
  *) if [ "$1" = -w ]; then
       python3 - "$c1" "$c2" <<'PY'
import re, sys
path = "doc/BINARIES.md"
text = open(path).read()
pattern = (r"(`YMXR_sndh-buf\.bin` is\s+)[\d,]+(\s+bytes\s+larger\s+than\s+`YMXR_sndh\.bin`,"
           r"\s+and\s+`YMXR_sndh-defer-map-buf\.bin`\s+)[\d,]+(\s+bytes\s+larger)")
new, n = re.subn(pattern, lambda m: m.group(1) + sys.argv[1] + m.group(2) + sys.argv[2]
                 + m.group(3), text)
assert n == 1, "BINARIES.md 2.1: %d sentences of the sizes" % n
open(path, "w").write(new)
PY
       echo "BINARIES.md 2.1 now reads $c1 and $c2"
     else
       echo "BINARIES.md 2.1 reads other figures: write $c1 and $c2 (sizes.sh -w)"
     fi ;;
esac
