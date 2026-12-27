#!/bin/sh
# Plays or records a YMXS tune with its sound on in Hatari. The script makes a
# program from the structure with bin/ymxs-to-prg, and runs it. doc/ymxs.md
# describes the conversion, and doc/tools.md the tools.
#
#   ym/play-ymxs.sh [options] tune.ymxs [out.wav]
#   ym/play-ymxs.sh [options] < tune.ymxs
#
# Without a name, the structure comes from standard input. You can therefore
# play a dump without a file in between:
#
#   bin/ym-to-ymxs < tune.ym | ym/play-ymxs.sh
#
# A name that ends in .ymxs or .json, in small or capital letters, is the
# structure. With any other name the run is recorded: Hatari writes an AVI
# with video and sound, and ym/avi.py makes a WAV from it. The last frame of
# the run is stored beside it as a PNG with the same name.
#
# If the structure has several tunes, they become the subtunes, in the same
# order, and each has its title as its name. In the program, the arrow keys or
# a number of one or two digits select a subtune (BINARIES.md 4.6). Each tune
# plays at its rate: the program sets its frame timer for each subtune
# (BINARIES.md 4.15).
#
# The options for the packer:
#
#   -kK        the unit of the table: 1 or 2, and 1 by default. For
#              -dtx3 to -dtx6 it is 1, 2 or 4, and the default is 2. If the
#              number of rows or the repeat row is not a multiple of K, rows
#              are added (SPEC.md 6, rule 6)
#   -mN        the ring in bytes. By default the tools choose the ring
#              (tools.md 4.2)
#   -copies[S] also try copies from the literal stream for each column
#              that changes, and use the smaller result. -copiesS
#              searches S seconds for a better one
#   -periodQ   for -dtx3 to -dtx6: a period of at least Q times the
#              number of columns, with Q 1, 2 or 4
#   -dtxV      the variant of the table, 3 to 7. The default is 7
#              (tools.md 4.9)
#   -capT      for -dtx4 and -dtx5: a refill of P rows reads at most T
#              tokens
#   -dD        for -dtx5 to -dtx7: at most D nested calls are open at
#              once, 1 to 255. The default is 6
#   -pairs     for -dtx7 and one tune: pack it for a player with two rings
#              in a page of 256 bytes. This is the default
#   -extraN    for -dtx7: the longest play call is shorter, in a table with
#              at most N thousandths more bytes, 0 to 1000. The default is
#              10, which is 1%
#
# The tags. By default they are the title of the first tune, and its author,
# or its composer where the author is empty:
#
#   -tTITLE    the title
#   -cCOMPOSER the composer
#
# The core. The default is the core of -lean if a tune uses a timer and no
# tune uses two or more, and otherwise the plain one:
#
#   -raster    the core with the raster monitor, which shows each tick on
#              the screen (performance.md, The raster monitor)
#   -perf      the bar column: each play call is shown in red, and then
#              the cycles of its ticks in yellow (BINARIES.md 4.12).
#              Every subtune must have 50 Hz, and plays from the VBL
#   -vbl       play from the VBL. Every subtune must have 50 Hz
#   -tc        play from Timer C, if the tunes do not use it
#   -lean      the core whose ticks do not lower the interrupt level and
#              do not write the end of the interrupt (performance.md,
#              BINARIES.md)
#   -pcrel     the core whose ticks read a row through the program
#              counter. This is the default if the ticks can reach the
#              tunes in the file (BINARIES.md 5.5)
#   -abs       the core whose ticks read a row through an absolute
#              address
#   -carried   the complete core for these switches. By default the core
#              is linked for the subtunes (LINKER.md)
#
# The run:
#
#   -rROWS     end the program after ROWS rows. By default it continues
#   -vN        stop the emulator after N frames
#   -silent    the tools only report their notes
#   -h         this text
#
# The program stays in a directory, whose name is printed on standard error,
# so that you can examine or run it again. HATARI and TOS are the emulator and
# a TOS image (ym/hatari.sh).
#
# Examples:
#
#   ym/play-ymxs.sh tune.ymxs
#   bin/ym-to-ymxs < tune.ym | ym/play-ymxs.sh -perf -raster
#   ym/play-ymxs.sh -v2000 tune.ymxs run.wav
set -e
here=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=
rows=
vbls=
help=
silent=
# Read the flags and leave only the names, as in ym/play.sh.
left=$#
while [ "$left" -gt 0 ]; do
    arg=$1
    shift
    left=$((left - 1))
    case $arg in
        -h|-help|--help) help=1 ;;
        -vbl|-tc) set -- "$@" "$arg" ;;
        -v*) vbls=${arg#-v} ;;
        -raster) set -- "$@" "$arg" ;;
        -r*) rows=$arg ;;
        -silent) silent=$arg ;;
        -k*|-m*|-period*|-copies*|-d*|-extra*|-t*|-c*) set -- "$@" "$arg" ;;
        -pairs|-perf|-lean|-pcrel|-abs|-carried|-link) set -- "$@" "$arg" ;;
        -*) echo "ym/play-ymxs.sh does not read $arg" >&2; exit 2 ;;
        *) set -- "$@" "$arg" ;;
    esac
done
if [ -n "$help" ]; then
    # the top of this file, up to the first line that is not a comment
    sed -n '2,/^[^#]/p' "$0" | sed '$d' | cut -c3-
    exit 0
fi
# The flags stay in the parameters, and the names are removed: at most one
# .ymxs or .json, because without one the structure comes from standard
# input, and any other name for the recording.
tune=
left=$#
while [ "$left" -gt 0 ]; do
    arg=$1
    shift
    left=$((left - 1))
    case $arg in
        -*) set -- "$@" "$arg" ;;
        *.[Yy][Mm][Xx][Ss]|*.[Jj][Ss][Oo][Nn])
            if [ -n "$tune" ]; then
                echo "ym/play-ymxs.sh: $tune and $arg both name a structure;" \
                    "a multi's tunes are its subtunes" >&2
                exit 2
            fi
            tune=$arg
            ;;
        *)
            if [ -n "$out" ]; then
                echo "ym/play-ymxs.sh: $out and $arg both name a file to record to" >&2
                exit 2
            fi
            out=$arg
            ;;
    esac
done
if [ -n "$out" ]; then
    case $out in /*) ;; *) out=$(pwd)/$out ;; esac
fi
# The program is kept, and its directory is printed on standard error, because
# it is often needed after a run, for a debugger or another player.
work=$(mktemp -d)
echo "ym/play-ymxs.sh: TUNE.PRG is under $work" >&2
if [ -n "$tune" ]; then
    "$here/bin/ymxs-to-prg" "$@" ${rows:+"$rows"} $silent \
        < "$tune" > "$work/TUNE.PRG"
else
    "$here/bin/ymxs-to-prg" "$@" ${rows:+"$rows"} $silent > "$work/TUNE.PRG"
fi
"$here/ym/hatari.sh" "$work" "$vbls" "$out"
