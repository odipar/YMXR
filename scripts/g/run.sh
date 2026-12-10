#!/bin/sh
# One measured run: args rundir machine vbls. Breakpoints that print the VBL
# count, the frame cycles and Hatari's global CPU cycle counter at the host's
# handler (H), the SNDH play entry (P) and the play call's return (R); the
# trace of the VBL, the MFP's and the CPU's exceptions, all on one stream.
. /private/tmp/claude-504/s/030295990810/scratchpad/g/scripts/env.sh
dir=$1 machine=$2 vbls=$3
cd "$dir" || exit 1
at=$($D/scripts/addr.sh "$dir" "$machine" | sed 's/.*\$//')
[ -n "$at" ] || { echo "no address"; exit 1; }
host=$(python3 -I -c "import json;print(json.load(open('run.json'))['host'])")
sndh=$((0x$at)); stub=$((sndh - 0x710))
if [ "$host" = vbl ]; then h=$((stub + 0x528)); else h=$((stub + 0x586)); fi
p=$((sndh + 8)); r=$((stub + 0x54A))
for k in H P R; do printf "echo $k %s %s %s \\\\n\n" "'VBL'" "'FrameCycles'" "'CycleCounter'" > hit$k.ini; done
{ printf 'b pc = $%x :quiet :noinit :file %s/hitH.ini\n' $h "$dir"
  printf 'b pc = $%x :quiet :noinit :file %s/hitP.ini\n' $p "$dir"
  printf 'b pc = $%x :quiet :noinit :file %s/hitR.ini\n' $r "$dir"; } > parse.ini
echo "$at" > at-$machine.txt
HOME=$D/home SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy \
  hatari --tos "$TOS" --machine "$machine" --cpuclock 8 --cpu-exact on --compatible on --memsize 4 \
  --fast-boot on --drive-a off --drive-b off --confirm-quit off --alert-level fatal \
  --sound off --conout 2 --fast-forward on --disable-video 1 --run-vbls "$vbls" --log-level fatal \
  --parse parse.ini --trace video_vbl,mfp_exception,cpu_exception YMXR.PRG \
  < /dev/null > conout-$machine.txt 2> trace-$machine.txt
echo "$(basename $dir) $machine exit $? sndh \$$at lines $(wc -l < trace-$machine.txt)"
