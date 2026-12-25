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
# whose volume a timer changes. Fast boot is on, so that TOS 2.06 skips its
# test of the memory, which lasts more than a minute, and fast access to the
# floppy drives is on, so that TOS does not wait for them. Both drives are
# empty, also if the configuration of the emulator has a disk. Hatari ends
# without a question, and only opens a dialog for a fatal error.
#
# If HATARI, TOS or TUNE.PRG is missing, VBLS is not a number, or Hatari does
# not record the run, the script prints a message and ends with exit code 2. If
# Hatari reports an error, the exit code is that of Hatari.
set -e
here=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
HATARI=${HATARI:-hatari}
TOS=${TOS:-$HOME/hatari-2.6.1_macos/tos-2.06.rom}
# The path of WORK is made absolute, because the emulator runs in that
# directory and gets the name of the AVI with this path. With a relative path
# Hatari would not write a file. HATARI and TOS are made absolute for the same
# reason.
work=$(CDPATH= cd -- "$1" && pwd)
vbls=$2
out=$3
command -v "$HATARI" >/dev/null 2>&1 \
    || { echo "ym/hatari.sh: no $HATARI on the path" >&2; exit 2; }
[ -f "$TOS" ] || { echo "ym/hatari.sh: no TOS image at $TOS" >&2; exit 2; }
[ -f "$work/TUNE.PRG" ] \
    || { echo "ym/hatari.sh: no TUNE.PRG in $1" >&2; exit 2; }
case $vbls in
    *[!0-9]*) echo "ym/hatari.sh: $vbls is not a number of frames" >&2; exit 2 ;;
esac
case $HATARI in /*) ;; */*) HATARI=$(pwd)/$HATARI ;; esac
case $TOS in /*) ;; *) TOS=$(pwd)/$TOS ;; esac
set -- --tos "$TOS" --machine st --cpuclock 8 --cpu-exact on \
    --compatible on --memsize 4 --sound 44100 --ym-mixing model \
    --fast-boot on --fastfdc on --disk-a "" --disk-b "" \
    --confirm-quit off --alert-level fatal --log-level fatal
if [ -n "$vbls" ]; then
    set -- "$@" --run-vbls "$vbls"
fi
if [ -n "$out" ]; then
    set -- "$@" --fast-forward on --avirecord --avi-vcodec png \
        --png-level 1 --avi-file "$work/run.avi"
fi
(cd "$work" && "$HATARI" "$@" TUNE.PRG </dev/null >/dev/null)
if [ -n "$out" ]; then
    if [ ! -f "$work/run.avi" ]; then
        echo "ym/hatari.sh: Hatari did not record the run. A recording needs a" \
            "Hatari with libpng" >&2
        exit 2
    fi
    # The extension is removed from the name and not from the path. Otherwise,
    # for a name without a dot in a directory with one, the PNG would be in
    # another directory.
    said=${out##*/}
    python3 "$here/ym/avi.py" "$work/run.avi" "$out" "${out%/*}/${said%.*}.png"
fi
