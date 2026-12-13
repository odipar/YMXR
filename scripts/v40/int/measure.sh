#!/bin/sh
# measure.sh: performance.md's raster monitor table, Against YMX, measured
# again with ym/cost.sh (VBLS=2300) on the two tunes, twice under TOS 2.06
# and twice under EmuTOS 1.4's 192k UK image, the image test.yml uses.
W=/Users/rapido/git/YMXR-473-work
P=$W/v40/perf
O=$W/v40/perfm
cd $O || exit 1
for t in "Synergy Credits" "Turrican - world 4-3"; do
  "$P/bin/ym-to-ymxr" < "$P/ym/test/$t.ym" > "$O/$t.ymxr" || exit 1
done
for n in tos206 emutos14; do
  case $n in
    tos206) img=$HOME/hatari-2.6.1_macos/tos-2.06.rom ;;
    emutos14) img=$HOME/TOS/emutos-1.4/etos192uk.img ;;
  esac
  for i in 1 2; do
    echo "== $n run $i"
    TOS=$img VBLS=2300 sh $P/ym/cost.sh "Synergy Credits.ymxr" "Turrican - world 4-3.ymxr"
  done
done
