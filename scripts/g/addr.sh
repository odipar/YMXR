#!/bin/sh
# The SNDH file's address the program prints, from a short boot: args rundir machine
. /private/tmp/claude-504/s/030295990810/scratchpad/g/scripts/env.sh
cd "$1" || exit 1
HOME=$D/home SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy \
  hatari --tos "$TOS" --machine "$2" --cpuclock 8 --cpu-exact on --compatible on --memsize 4 \
  --fast-boot on --drive-a off --drive-b off --confirm-quit off --alert-level fatal \
  --sound off --conout 2 --fast-forward on --disable-video 1 --run-vbls 450 --log-level fatal \
  YMXR.PRG < /dev/null > addr-$2.txt 2>&1
grep -o 'YMXR at \$[0-9A-F]*' addr-$2.txt
