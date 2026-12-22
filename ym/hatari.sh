#!/bin/sh
# Runs TUNE.PRG in Hatari with its sound on, or records it. ym/play.sh and
# ym/play-ymxs.sh both use this script, so that the options of the emulator
# and the recording are in one place. doc/tools.md, Play.
#
#   ym/hatari.sh WORK [VBLS] [out.wav]
#
# WORK is the directory with TUNE.PRG. The run stops after VBLS frames, or
# continues if VBLS is empty. With a third name the run is recorded: Hatari
# writes an AVI with video and sound, and ym/avi.py makes a WAV from it. The
# last frame of the run is stored beside it as a PNG with the same name.
#
# HATARI and TOS are the emulator and a TOS image. The script sets the YM
# mixing of Hatari to its model of the chip, which is needed to hear a voice
# whose volume a timer changes. Both floppy drives are empty, also if the
# configuration of the emulator has a disk. Hatari ends without a question,
# and only opens a dialog for a fatal error.
set -e
here=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
HATARI=${HATARI:-hatari}
TOS=${TOS:-$HOME/hatari-2.6.1_macos/tos-2.06.rom}
# The path of WORK is made absolute, because the emulator runs in that
# directory and gets the name of the AVI with this path. With a relative path
# Hatari would not write a file. Its output is not shown, so the first error
# would be that of reading the AVI below.
work=$(CDPATH= cd -- "$1" && pwd)
vbls=$2
out=$3
set -- --tos "$TOS" --machine st --cpuclock 8 --cpu-exact on \
    --compatible on --memsize 4 --sound 44100 --ym-mixing model \
    --disk-a "" --disk-b "" --confirm-quit off --alert-level fatal \
    --log-level fatal
if [ -n "$vbls" ]; then
    set -- "$@" --run-vbls "$vbls"
fi
if [ -n "$out" ]; then
    set -- "$@" --fast-forward on --avirecord --avi-vcodec png \
        --png-level 1 --avi-file "$work/run.avi"
fi
(cd "$work" && "$HATARI" "$@" TUNE.PRG </dev/null >/dev/null 2>&1) || true
if [ -n "$out" ]; then
    # The extension is removed from the name and not from the path. Otherwise,
    # for a name without a dot in a directory with one, the PNG would be in
    # another directory.
    said=${out##*/}
    python3 "$here/ym/avi.py" "$work/run.avi" "$out" "${out%/*}/${said%.*}.png"
fi
