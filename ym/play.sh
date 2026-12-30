#!/bin/sh
# Plays or records a tune with its sound on in Hatari. The script makes an
# SNDH file and a program from one or more YM dumps or tune files, and runs
# the program. Some sets have only the program (BINARIES.md 3.3). tools.md
# describes the tools that it uses, and BINARIES.md the files that they write.
#
#   ym/play.sh [options] tune.ym [more.ym ...] [out.wav]
#   ym/play.sh [options] tune.ymxr [more.ymxr ...] [out.wav]
#
# The first name is a YM dump or a tune file. Every other name that ends in
# .ym or .ymxr, in small or capital letters, is another tune. With any other
# name the run is recorded: Hatari writes an AVI with video and sound, and
# ym/avi.py makes a WAV from it. The last frame of the run is stored beside it
# as a PNG with the same name.
#
# Several tunes become the subtunes of one file, in the order of their names
# here, and each has the name of its file. In the program, the arrow keys or a
# number of one or two digits select a subtune (BINARIES.md 4.6). By default
# the program runs from Timer C. If the tunes use that timer, it runs from
# Timer D, or from the VBL if they have 50 Hz and the display is 50 Hz colour
# (BINARIES.md 4.3). If the rates differ, each tune has a timer setting for
# its rate (BINARIES.md 4.15).
#
# These options are for the converter. A tune file is already packed, so they
# are an error for one:
#
#   -kK        the unit of the table: 1 or 2, and 1 by default. For
#              -dtx3 to -dtx6 it is 1, 2 or 4, and the default is 2. If the
#              number of rows or the repeat row is not a multiple of K, rows
#              are added (SPEC.md 6, rule 6)
#   -mN        the ring in bytes. By default the tools choose the ring
#              (tools.md 4.2)
#   -rRR       the row to which the tune repeats. With only -r it plays
#              once
#   -copies[S] also try copies from the literal stream for each column
#              that changes, and use the smaller result. -copiesS
#              searches S seconds for a better one. With such a time
#              limit, the result can differ from run to run
#   -periodQ   for -dtx3 to -dtx6: a period of at least Q times the
#              number of columns, with Q 1, 2 or 4
#   -dtxV      the variant of the table, 3 to 7. The default is 7
#              (tools.md 4.9)
#   -capT      for -dtx4 and -dtx5: a refill of P rows reads at most T
#              tokens
#   -dD        for -dtx5 to -dtx7: at most D nested calls are open at
#              once, 1 to 255. The default is 6
#   -pairs     for -dtx7 and one tune: pack it for a player with two rings
#              in a page of 256 bytes. This is the default for a dump
#   -extraN    for -dtx7: the longest play call is shorter, in a table with
#              at most N thousandths more bytes, 0 to 1000. The default is
#              10, which is 1%
#
# For several tunes, ymxr-multi chooses the rings for the set (tools.md 4.7).
# It then gets -mN, -copies[S], -dtxV, -capT, -dD and -extraN instead of the
# converter. -pairs is an error.
#
# The tags:
#
#   -tTITLE    the title. The default is the name of the first file,
#              without its extension
#   -cCOMPOSER the composer
#
# The core, which is the plain one by default:
#
#   -raster    the core with the raster monitor, which shows each tick on
#              the screen (performance.md, The raster monitor)
#   -vbl       play from the VBL. Every subtune must have 50 Hz
#   -tc        play from Timer C, if the tunes do not use it
#   -lean      the core whose ticks do not lower the interrupt level and
#              do not write the end of the interrupt. A tick is 16 cycles
#              shorter, and 32 where a tick of the plain core lowers the
#              level. No other MFP interrupt may then interrupt a tick, and
#              the vector register of the MFP must be that of the player
#              (performance.md, BINARIES.md)
#
# With both -raster and -lean, the monitor shows the lean ticks.
#
#   -carried   the complete core for these switches. By default the core
#              is linked for the subtunes (LINKER.md)
#
# The run:
#
#   -vN        stop after N frames. By default the tune continues
#
# The SNDH file and the program stay in a directory, whose name is printed on
# standard error, so that you can examine or run them again.
#
#   -silent    the tools only report their notes. By default each also
#              reports its input, its flags and its output on standard
#              error (tools.md)
#   -h         this text
#
# HATARI and TOS are the emulator and a TOS image (ym/hatari.sh). The script
# sets the YM mixing of Hatari to its model of the chip, which is needed to
# hear a voice whose volume a timer changes.
#
# Examples:
#
#   ym/play.sh "ym/test/Turrican - world 4-3.ym"
#       convert the dump with the defaults, and play until SPACE or ESC
#
#   ym/play.sh -k1 -tTurrican -cHippel tune.ym
#       the same with unit 1 and with the two tags
#
#   ym/play.sh -v3000 tune.ym run.wav
#       record 3,000 frames to run.wav, a minute from the start of the
#       computer, with run.png beside it
#
#   ym/play.sh a.ym b.ym c.ym
#       the three as subtunes 1, 2 and 3 of one file, which starts with
#       the first; the keys 1 to 3 select one
#
#   ym/play.sh -raster -v600 tune.ym ticks.wav
#       record with the raster monitor, so that ticks.png shows the ticks
#       of a frame
#
#   ym/play.sh -silent tune.ym
#       play, with only the notes of the tools
#
#   ym/play.sh -lean tune.ymxr
#       play a tune file on the core with the shorter ticks
#
#   ym/play.sh -raster -lean -v600 tune.ym lean.wav
#       record the lean ticks, to compare them with a run without -lean
#
#   TOS=~/tos206.rom HATARI=~/bin/hatari ym/play.sh tune.ym
#       play with another emulator and another TOS image
set -e
here=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
out=
unit=
ring=
repeat=
copies=
period=
variant=
cap=
depth=
extra=
pairs=
title=
composer=
help=
raster=
lean=
clock=
carried=
silent=
vbls=
# Read the flags. Each argument is shifted off, and a name is put back at the
# end. After the loop only the names are left, in their order.
left=$#
while [ "$left" -gt 0 ]; do
    arg=$1
    shift
    left=$((left - 1))
    case $arg in
        -h|-help|--help) help=1 ;;
        -raster) raster=-raster ;;
        -lean) lean=-lean ;;
        -vbl|-tc)
            if [ -n "$clock" ] && [ "$clock" != "$arg" ]; then
                echo "$0: -vbl and -tc name two clocks" >&2
                exit 2
            fi
            clock=$arg
            ;;
        -carried) carried=-carried ;;
        -silent) silent=-silent ;;
        -k*) unit=$arg ;;
        -m*) ring=$arg ;;
        -r*) repeat=$arg ;;
        -t*) title=${arg#-t} ;;
        -copies*) copies=$arg ;;
        -period*) period=$arg ;;
        -dtx*) variant=$arg ;;
        -cap*) cap=$arg ;;
        -d*) depth=$arg ;;
        -extra*) extra=$arg ;;
        -pairs) pairs=$arg ;;
        -c*) composer=${arg#-c} ;;
        -v*) vbls=${arg#-v} ;;
        -*) echo "ym/play.sh does not read $arg" >&2; exit 2 ;;
        *) set -- "$@" "$arg" ;;
    esac
done
if [ -n "$help" ] || [ $# -eq 0 ]; then
    # the top of this file, up to the first line that is not a comment
    sed -n '2,/^[^#]/p' "$0" | sed '$d' | cut -c3-
    if [ -n "$help" ]; then
        exit 0
    fi
    exit 2
fi
# The first name is a tune. After it, a .ym or .ymxr is another tune, and any
# other name is the file for the recording.
left=$#
at=0
while [ "$left" -gt 0 ]; do
    arg=$1
    shift
    left=$((left - 1))
    at=$((at + 1))
    if [ "$at" -eq 1 ]; then
        set -- "$@" "$arg"
        continue
    fi
    case $arg in
        *.[Yy][Mm]|*.[Yy][Mm][Xx][Rr]) set -- "$@" "$arg" ;;
        *)
            if [ -n "$out" ]; then
                echo "ym/play.sh: $out and $arg both name a file to record to" >&2
                exit 2
            fi
            out=$arg
            ;;
    esac
done
if [ -n "$out" ]; then
    case $out in /*) ;; *) out=$(pwd)/$out ;; esac
fi
# The flags for the converter are an error for a tune file, which is already
# packed. All names are checked before any dump is converted, so that the
# error is always reported at once.
if [ -n "$unit$ring$repeat$copies$period$variant$cap$depth$extra$pairs" ]; then
    left=$#
    while [ "$left" -gt 0 ]; do
        arg=$1
        shift
        left=$((left - 1))
        case $arg in
            *.[Yy][Mm][Xx][Rr])
                echo "ym/play.sh: $(basename "$arg") is a tune file, and -k, -m and -r" \
                    "pack one" >&2
                exit 2
                ;;
        esac
        set -- "$@" "$arg"
    done
fi
# A set has one state block, so -pairs is not for it. The converter writes its
# tables in DTX3, so only here -period is checked against the variant.
if [ $# -gt 1 ]; then
    if [ -n "$pairs" ]; then
        echo "ym/play.sh: -pairs is for one tune, and the call has $#" >&2
        exit 2
    fi
    if [ -n "$period" ] && [ "${variant:--dtx7}" = -dtx7 ]; then
        echo "ym/play.sh: -period is a flag for DTX3 to DTX6, and the table is DTX7" >&2
        exit 2
    fi
fi
# The SNDH file and the program are kept, and their directory is printed on
# standard error, because they are often needed after a run, for
# bin/ymxr-trace, a debugger or another player.
work=$(mktemp -d)
echo "ym/play.sh: TUNE.SND and TUNE.PRG are under $work" >&2
# Convert each dump, and use a tune file as it is. The results are the
# arguments for ymxr-multi, one for each subtune, in the same order. If there
# are several, each has the name of its file.
tunes=$#
stem=
at=0
left=$#
while [ "$left" -gt 0 ]; do
    tune=$1
    shift
    left=$((left - 1))
    case $tune in /*) ;; *) tune=$(pwd)/$tune ;; esac
    name=$(basename "$tune")
    at=$((at + 1))
    [ -n "$stem" ] || stem=${name%.*}
    case $tune in
        *.[Yy][Mm][Xx][Rr])
            file=$tune
            ;;
        *)
            # A directory for each tune, because the tools use the name of the
            # file for the subtune, and two tunes can have the same name.
            mkdir -p "$work/$at"
            file=$work/$at/${name%.*}.ymxr
            # the tables of a set are packed again for its rings, so only
            # ymxr-multi gets -mN, -copies, -extraN and the variant with its
            # limits. The table here is DTX3, which has every unit and period
            # multiple. ymxr-multi keeps the unit of each tune, and that of
            # DTX7, the default format, is 1 by default. One tune has the
            # player for itself, and ymxs-to-prg also packs it with -pairs.
            if [ "$tunes" -gt 1 ]; then
                if [ "${variant:--dtx7}" = -dtx7 ] && [ -z "$unit" ]; then
                    unit=-k1
                fi
                "$here/bin/ym-to-ymxr" -dtx3 ${unit:+"$unit"} \
                    ${repeat:+"$repeat"} ${period:+"$period"} $silent \
                    < "$tune" > "$file"
            else
                if [ "${variant:--dtx7}" = -dtx7 ]; then
                    pairs=-pairs
                fi
                "$here/bin/ym-to-ymxr" ${unit:+"$unit"} ${ring:+"$ring"} \
                    ${repeat:+"$repeat"} ${period:+"$period"} \
                    ${copies:+"$copies"} ${variant:+"$variant"} \
                    ${cap:+"$cap"} ${depth:+"$depth"} ${extra:+"$extra"} \
                    ${pairs:+"$pairs"} $silent < "$tune" > "$file"
            fi
            ;;
    esac
    if [ "$tunes" -gt 1 ]; then
        set -- "$@" "$file" "-n${name%.*}"
    else
        set -- "$@" "$file"
    fi
done
# Several tune files become one multi file, from which the SNDH file is made
# (BINARIES.md 0). A single tune file is used as it is.
if [ "$tunes" -gt 1 ]; then
    "$here/bin/ymxr-multi" "$@" ${ring:+"$ring"} ${copies:+"$copies"} \
        ${variant:+"$variant"} ${cap:+"$cap"} ${depth:+"$depth"} \
        ${extra:+"$extra"} $silent > "$work/TUNE.YMXR"
else
    cp "$1" "$work/TUNE.YMXR"
fi
# -tc is the flag for Timer C, so the title of c.ym is C.
[ "$stem" != c ] || stem=C
"$here/bin/ymxr-sndh" $raster $lean $clock $carried $silent "-t${title:-$stem}" \
    ${composer:+"-c$composer"} < "$work/TUNE.YMXR" > "$work/TUNE.SND" \
    || rm "$work/TUNE.SND"
if [ -f "$work/TUNE.SND" ]; then
    "$here/bin/ymxr-prg" $silent < "$work/TUNE.SND" > "$work/TUNE.PRG"
else
    # some sets have a program but no SNDH file (BINARIES.md 3.3)
    "$here/bin/ymxr-prg" $raster $lean $clock $carried $silent \
        "-t${title:-$stem}" ${composer:+"-c$composer"} \
        < "$work/TUNE.YMXR" > "$work/TUNE.PRG"
fi
"$here/ym/hatari.sh" "$work" "$vbls" "$out"
