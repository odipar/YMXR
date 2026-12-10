#!/bin/sh
# Boot each machine for 300 VBLs with no program, tracing the MFP's timer
# starts and the VBL: out/clk-NAME.txt keeps the VBL lines and Timer C's.
# Args: name machine tos [extra hatari flags...]
. /private/tmp/claude-504/s/030295990810/scratchpad/mfp/scripts/env.sh
name=$1 machine=$2 tos=$3
shift 3
trace=$D/tmp/clk-$name-trace.txt
cd $D/tmp || exit 1
HOME=$D/home SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy \
  hatari --tos "$tos" --machine "$machine" --memsize 4 \
  --fast-boot on --drive-a off --drive-b off --confirm-quit off --alert-level fatal \
  --sound off --fast-forward on --disable-video 1 --run-vbls 300 --log-level fatal \
  --timer-d on --trace mfp_start,video_vbl --trace-file "$trace" "$@" \
  < /dev/null > $D/out/clk-$name.log 2>&1
echo "$name $machine exit $?"
grep -E '^VBL|handler=6 ' "$trace" > $D/out/clk-$name.txt
rm -f "$trace"
