#!/bin/sh
# Measures the cycles of the play call. For each tune, the script makes a
# program with ymxr-prg -perf and the core with the raster monitor, and runs
# it in a cycle-exact Hatari that traces the changes of the background colour.
# The cycles of every call follow from that trace. doc/performance.md has the
# figures and the method.
#
#   ym/cost.sh [-lean] [-silent] tune.ymxr [more.ymxr ...]
#   VBLS=3000 ym/cost.sh tune.ymxr        # a longer run
#
# -lean uses the core whose ticks do not lower the interrupt level and do not
# write the end of the interrupt, so that you can compare it with the plain
# one (BINARIES.md, performance.md).
#
# The figures in performance.md are from a run with VBLS=2300, which has 2,039
# calls. Since 0.42.0 a program first prints the details of its subtune, and
# the same run has 2,033.
#
# The script sets several options of Hatari, so that the user's configuration
# does not change the result:
#
# - Fast boot is on, so that TOS 2.06 skips its test of the memory. With the
#   test, a run of this length ends before the first call.
# - Fast access to the floppy drives is on. Without it TOS 2.06 waits longer
#   for the drives, and the run has fewer calls.
# - Both floppy drives are off, as in test_ymxr.py -cost. With a drive on, the
#   figures for a tune with TOS 2.06 depend on the length of the title of the
#   program.
# - If SDL_VIDEODRIVER and SDL_AUDIODRIVER are not set or empty, Hatari uses
#   the dummy drivers of SDL, without a window and without sound.
# - Hatari ends without a question, and only opens a dialog for a fatal error.
set -e
here=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
HATARI=${HATARI:-hatari}
TOS=${TOS:-$HOME/hatari-2.6.1_macos/tos-2.06.rom}
VBLS=${VBLS:-1500}
lean=
silent=
tunes=
for arg do
    case $arg in
        -lean) lean=-lean ;;
        -silent) silent=-silent ;;
        -*) echo "ym/cost.sh does not read $arg" >&2; exit 2 ;;
        *) tunes=1 ;;
    esac
done
if [ -z "$tunes" ]; then
    # the top of this file, up to the first line that is not a comment
    sed -n '2,/^[^#]/p' "$0" | sed '$d' | cut -c3-
    exit 2
fi
command -v "$HATARI" >/dev/null 2>&1 \
    || { echo "ym/cost.sh: no $HATARI on the path" >&2; exit 2; }
[ -f "$TOS" ] || { echo "ym/cost.sh: no TOS image at $TOS" >&2; exit 2; }
case $VBLS in
    *[!0-9]*) echo "ym/cost.sh: $VBLS is not a number of frames" >&2; exit 2 ;;
esac
case $HATARI in /*) ;; */*) HATARI=$(pwd)/$HATARI ;; esac
case $TOS in /*) ;; *) TOS=$(pwd)/$TOS ;; esac
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT HUP INT TERM
for tune in "$@"; do
    case $tune in
        -*) continue ;;
        /*) path=$tune ;;
        *) path=$(pwd)/$tune ;;
    esac
    # -tc is the flag for Timer C, so the title of c.ymxr is C.
    title=$(basename "$tune" .ymxr)
    [ "$title" != c ] || title=C
    "$here/bin/ymxr-sndh" -carried -raster $lean $silent "-t$title" \
        < "$path" > "$work/COST.SND"
    "$here/bin/ymxr-prg" -perf $silent < "$work/COST.SND" > "$work/COST.PRG"
    (cd "$work" && SDL_VIDEODRIVER=${SDL_VIDEODRIVER:-dummy} \
        SDL_AUDIODRIVER=${SDL_AUDIODRIVER:-dummy} "$HATARI" --tos "$TOS" \
        --machine st --cpuclock 8 --cpu-exact on --compatible on \
        --memsize 4 --sound off --conout 2 --fast-forward on \
        --disable-video 1 --run-vbls "$VBLS" --fast-boot on \
        --fastfdc on --drive-a off --drive-b off --confirm-quit off \
        --alert-level fatal --log-level fatal \
        --trace video_color --trace-file trace.txt COST.PRG \
        </dev/null >/dev/null)
    printf '%-40s ' "$(basename "$tune" .ymxr)"
    python3 "$here/ym/cost.py" "$work/trace.txt"
done
