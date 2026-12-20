# Conversion and playback failures by release

Failures on valid input were first tested with YMXS 0.7.1 and YMXR 0.14.0.
The 2026-11-27 comparison used YMXS 0.11.0 and YMXR 0.20.0 with the same
[program shell](../68k/YMXR_prg.S). Check each case's last dated result. A
blank means no retest after 0.40.0.

| failure | at 0.20.0 | after 0.40.0 |
|---|---|---|
| [A counted sample stops after one tick](#a-counted-sample-stops-after-one-tick) | the converter reports it | |
| [A two-column source reads its first column twice](#a-two-column-source-reads-its-first-column-twice) | the converter reports it | |
| [A UTF-8 signature blocks ordinary file imports](#a-utf-8-signature-blocks-ordinary-file-imports) | fails | fixed |
| [A PRG row limit restarts at each subtune](#a-prg-row-limit-restarts-at-each-subtune) | fails | fixed |
| [A title can hide the subtune names](#a-title-can-hide-the-subtune-names) | fails | fixed |
| [Automatic advance discards a digit](#automatic-advance-discards-a-digit) | fails | fixed |
| [The number entry timeout depends on the tune rate](#the-number-entry-timeout-depends-on-the-tune-rate) | fails | fixed |
| [A 50 Hz tune speeds up on a monochrome ST](#a-50-hz-tune-speeds-up-on-a-monochrome-st) | fails | fixed |
| [Two fast tone effects can stall an 8 MHz ST](#two-fast-tone-effects-can-stall-an-8-mhz-st) | fails | the tools warn of it |
| [The yellow raster bar undercounts wide effects](#the-yellow-raster-bar-undercounts-wide-effects) | fails | fixed |
| [Shift can stay active after playback ends](#shift-can-stay-active-after-playback-ends) | fails | fixed |

## A counted sample stops after one tick

At 50 Hz a mapped 8-bit sample drives R8 at 25,600 ticks per second.
YMXS 0.11.0 accepts all three sizes. The absolute player in 0.14.0
uses a 16-bit remaining count in [init.S](../68k/player/init.S).
The [lookup handler](../68k/player/lookup_ticks.S) decrements it
each tick.

| Rows | First four vector calls | Count at start |
|---:|---|---|
| 65,535 | 8, 9, 10, 11 (0.20.0) | 65,535 |
| 65,536 | 8, 9, 10, 11 | 0, wraps for a full pass |
| 65,537 | 8, 8, 8, 8 | 1, then parked after one write |

In Hatari at 9,600 ticks per second the linked PRG wrote R8 once
for the failing size. The control played consecutive rows.

Since 0.17.0, Go and Java `ymxs-to-sndh` exit 1 above 65,535 rows
(SPEC.md 8.8). For example, `the source Sample fills its byte and has
65537 rows, and such a source is 65535 rows at most`. Playback of
longer sources remains open. See
[chunking](#chunked-playback-for-long-sources).

## A two-column source reads its first column twice

YMXS and the original exporter accept both `setToneA` sources.
The absolute player writes low and high bytes to R0 and R1.

| Source rows | R0 and R1 pairs |
|---:|---|
| 65,534 | (200, 4), (201, 5), (202, 6), (203, 7) |
| 65,535 | (200, 200), (200, 200), (200, 200), (200, 200) |

Word padding increases the 65,535-row DTX1 stride to 65,536.
The 16-bit field in [init.S](../68k/player/init.S) truncates it to
zero. [start.S](../68k/player/start.S) reads the first column twice,
including the wrong marker. Hatari recorded one R1 write of 200 in
the linked PRG. The control began with 4, 5, 6, 7.

YMXS 0.11.0 accepts both. Since 0.17.0 the shorter source plays as
above. For the longer one both `ymxs-to-sndh` implementations exit 1
(SPEC.md 8.8) with `the source Sample has 2 columns and 65535 rows,
and such a source is 65534 rows at most`.

For two or three columns above 65,534 rows, preserve full offsets
through init and start or split the source.

## Chunked playback for long sources

**Proposal.** Split one-, two- or three-column samples and wavetables
at row boundaries within both count and padded stride limits. Advance
all columns together. At each boundary switch addresses for the next
tick without stopping the timer or changing rate. Keep one logical
source. Test loops, position resets and remaps across boundaries using
original row numbers. Retain the current handler for one chunk.

## A UTF-8 signature blocks ordinary file imports

Unmarked files worked in both languages. Through 0.20.0, a leading
UTF-8 byte order mark caused exit 1.

| Input | Commands | Error |
|---|---|---|
| CSV | `ymxs-csv-to-json` | `a row before any table opens` |
| JSON | `ymxs-check`, `ymxs-to-prg` | JSON syntax error |
| JSON, Go at 0.20.0 | `ymxs-to-sndh`, `ymxs-to-ymxr` | JSON syntax error |

**After 0.40.0.** YMXS 0.14.1 skips one initial mark in either form.
All four [reproduction calls](#reproduce-the-utf-8-signature) exit 0
in Go and Java. LibreOffice also pads lines to the longest row,
turning `### multi` into `### multi,,,,,,`. CSV now accepts that padding
and trailing carriage returns. `ParityTest` covers all three together
in `ymxs-csv-to-json` and marked JSON in six tools.

## A PRG row limit restarts at each subtune

In [the PRG shell](../68k/YMXR_prg.S), automatic advance called
`start`, resetting `rows_left` on every subtune. A
[`-rROWS` limit](tools.md#13-ymxr-prg) longer than each subtune
never expired.

Export two four-row tunes that play once with `ymxs-to-prg -r8`.
Go and Java produced identical bytes, also reproduced by 0.13.0.

| Hatari run at `-r8` | Rows at 50/50 Hz | Rows at 50/60 Hz |
|---|---:|---:|
| Original, 250 VBLs | 120 | 126 |
| 0.20.0, 375 VBLs, first row at VBL 239 | 110 | 120 |
| After 0.40.0 | 8 | 8 |

With `-r3` or `-r4` both sets stopped at the limit in the first
subtune. After 0.40.0 one counter spans the run and skips end calls.
`test_ymxr.py -onlyprogram` checks limits before, at and beyond both
subtune ends at both rate pairs.

Open the PRGs below in Hatari. Expect one pass through R0 values
64 to 67, then 96 to 99.

~~~sh
work=$(mktemp -d)
for rate in 50 60; do
    python3 -B - "$rate" <<'PY' >"$work/set.json"
import json
import sys

def tune(title, rate, first):
    return dict(title=title, composer="", writer="", rate=rate, rows=4,
                repeat=None, sources=[], transformations=[],
                registers=dict(r0=list(range(first, first + 4))))

print(json.dumps(dict(format="ymxs", version=7, tunes=[
    tune("First", 50, 64), tune("Second", int(sys.argv[1]), 96),
])))
PY
    ymxs-to-prg -silent -r8 <"$work/set.json" >"$work/RATE$rate.PRG"
done
printf '%s\n' "$work"
~~~

## A title can hide the subtune names

Through 0.20.0 the SNDH `!#SN` table contains both names, but the
PRG `names` routine scans even offsets for `!#SN` and `HDNS`. At
offset 20, `HDNS Intro` ends the search. Hatari lists the file title
twice. With `Intro` or `XHDNS Intro`, the second title is `Outro`.

**After 0.40.0.** Walk tags by length or zero terminator up to the
core. All three sets list `Outro` second. `test_ymxr.py -onlyprogram`
covers `HDNS`, `!#SN`, `FRMS` and `TIME` at even and odd offsets in
titles and composers.

## Automatic advance discards a digit

In a set of twelve 50 Hz cues, press `1` during cue 2. Cues 10, 11
and 12 require a 25-row wait for another digit. A repeating cue
allows the wait to finish and selects cue 1.

- Through 0.20.0, ending cue 2 after 16 rows calls `start`, clearing
  digit and timeout. Playback advances to 3 and 4, continuing through
  12 in the Hatari FIFO test.
- After 0.40.0, automatic advance preserves both. Cue 3 starts, then
  cue 1. Manual selection clears both. `test_ymxr.py -onlyprogram`
  checks one digit and a pair across a cue change.

## The number entry timeout depends on the tune rate

In twelve repeating cues, select cue 2 and type `1` and `2` 180 ms
apart. Through 0.20.0 the key loop waits 25 played rows.

| Cue 2 rate | Old timeout | Old selection | After 0.40.0 |
|---|---:|---|---|
| 50 Hz | 500 ms | 12 | 12 |
| 200 Hz | 125 ms | 1 then 2 | 12 |

The corrected timeout counts half the playback clock rate in ticks,
always half a second. `test_ymxr.py -onlyprogram` checks single and
paired digits at 50, 60 and 200 Hz.

## Reproduce the subtune menu failures

Put the affected release on the path. Check titles at startup.
In Hatari press Right for cue 2 in each of the following tests.

- Immediately press `1`. After about half a second `LOOP.PRG` returns
  to cue 1 while `SHORT.PRG` advances.
- Type `1` and `2` about 180 ms apart. `LOOP.PRG` selects 12.
  `FAST.PRG` selects 1 then 2.

For headless Hatari use `--cmd-fifo`. Send `hatari-event keydown 77`
and `hatari-event keyup 77` for Right, `hatari-event keydown 1` for `1`.

~~~sh
work=$(mktemp -d)
python3 -B - "$work" <<'PY'
import json
from pathlib import Path
import sys

root = Path(sys.argv[1])

def tune(title, rows, repeat, r0):
    return dict(title=title, composer="", writer="", rate=50, rows=rows,
                repeat=repeat, sources=[], transformations=[],
                registers=dict(r0=[r0] + [-1] * (rows - 1)))

def write(name, tunes):
    (root / (name + ".json")).write_text(
        json.dumps(dict(format="ymxs", version=7, tunes=tunes)))

for name, title in (("EVEN", "HDNS Intro"), ("ODD", "XHDNS Intro"),
                    ("PLAIN", "Intro")):
    write(name, [tune(title, 4, 0, 64), tune("Outro", 4, 0, 96)])

for name, repeat in (("SHORT", None), ("LOOP", 0)):
    write(name, [tune(f"Cue {i}", 180 if i == 1 else 16, repeat, 30 + i)
                 for i in range(1, 13)])
fast = [tune(f"Cue {i}", 180 if i == 1 else 16, 0, 30 + i)
        for i in range(1, 13)]
fast[1]["rate"] = 200
write("FAST", fast)
PY
for name in EVEN ODD PLAIN; do
    ymxs-to-prg -silent -r4 <"$work/$name.json" >"$work/$name.PRG"
done
for name in SHORT LOOP FAST; do
    ymxs-to-prg -silent <"$work/$name.json" >"$work/$name.PRG"
done
ymxr-layout -silent <"$work/EVEN.PRG"
printf '%s\n' "$work"
~~~

## A 50 Hz tune speeds up on a monochrome ST

A four-row volume waveform on Timer C at 2,560 ticks per second
forces 50 Hz row playback onto the VBL. Through 0.20.0 each refresh
plays one row. The same assumption affects `-vbl` and 50 Hz `-perf`.

| Hatari measurement | Colour | Monochrome |
|---|---:|---:|
| Original rows/s with effect | About 50 | 71.5 |
| Original rows/s without effect (Timer C) | 50 | 50 |
| 0.20.0 rows/s with effect, 40 rows | 50.2 | 71.5 |
| 0.20.0 effect ticks/s | 2,562 | 2,559 |
| 0.20.0 rows/s without effect | 50.0 | 50.0 |
| After 0.40.0 rows/s with effect | 50 (VBL) | 50 (Timer D) |

Originally the effect still ran at 2,560 Hz in monochrome.

**After 0.40.0.** The proposed refresh check and free timer fallback
apply outside 50 Hz colour mode. Use Timer C if free, otherwise D.
If effects claim both, or `-vbl` or `-perf` requires the VBL, print
`This tune needs a 50 Hz colour display` and exit on a key press.

## Two fast tone effects can stall an 8 MHz ST

YMXS accepts two 16-row tone wavetables on Timers A and D at 50 Hz
and reports all rules satisfied. YMXR exports both PRGs. A stall
means tone periods continue but the first frame never writes R6.
A pass means all 20 markers appear and playback ends.

| Hatari, 0.14.0 and 0.20.0 | Hz per timer | 8 MHz | 16 MHz |
|---|---:|---|---|
| `P32.PRG` | 19,200 | Stall | Pass |
| `P40.PRG` | 15,360 | Pass | |
| `P40.json` with `-vbl` | 15,360 | Pass | |
| `P40.json` with `-perf` | 15,360 | Stall | |

Tick band widths matched across releases. Each ordinary two-column
tick costs 152 cycles plus 64 for interrupt entry and return.
At 19,200 Hz both timers need about 8.29 million cycles/s before
wraps and frame work. The monitor adds 96 cycles per tick, bringing
the 15,360 Hz load to about 9.58 million cycles/s.

**After 0.40.0.** SNDH and PRG writers
[warn about the load](tools.md#12-ymxr-sndh) (12.6) but still export
for faster machines. At 8 MHz the warnings report
119% for `P32.json` and 110% for `P40.json` with `-perf` only.
Neither warns with Timer A alone.

Playback is unchanged. Ticks lower the interrupt level and nest until
the supervisor stack overflows. A guard would cost cycles on every
tune without preventing the stall. See [tick costs](performance.md).

## Reproduce the timer issues

Export the three tunes below. In Hatari, run `CLAIMC.PRG` on an 8 MHz
ST with `--monitor rgb` and `--monitor mono`. Trace
`psg_write,video_vbl` and compare the time spanned by the 40 R0 writes.
For `P32.PRG` and `P40.PRG`, use the RGB monitor and trace R6. The low
five bits should count from 1 to 20. At 8 MHz only `P40.PRG` writes
those values. At 16 MHz both programs write them. Export `P40.json`
with `-vbl -r20` and `-perf -r20` to compare the two builds at 8 MHz.

~~~sh
work=$(mktemp -d)
python3 -B - "$work" <<'PY'
import json
from pathlib import Path
import sys

root = Path(sys.argv[1])

def tune(title, rows, registers):
    return dict(title=title, composer="", writer="", rate=50, rows=rows,
                repeat=0, sources=[], transformations=[],
                registers=registers)

def start(t, timer, target, count, values):
    n = len(t["sources"]) + 1
    name = "Steps" if target == 8 else f"Wave {n}"
    t["sources"].append(dict(name=name, repeat=0, values=values))
    op = dict(shape=0, source=n, target=target, prescaler=4, count=count,
              timerReset=1, placeReset=1, deferred=0, mapping=0)
    t["timer" + timer] = {k: [v] + [-1] * (t["rows"] - 1)
                          for k, v in op.items()}

def write(name, t):
    (root / (name + ".json")).write_text(
        json.dumps(dict(format="ymxs", version=7, tunes=[t])))

t = tune("Timer C effect", 48, dict(r0=list(range(30, 78))))
start(t, "C", 8, 240, [1, 2, 3, 4])
write("CLAIMC", t)

for count in (32, 40):
    t = tune("L32AD", 20, dict(r6=list(range(1, 21))))
    for i, timer in enumerate("AD"):
        start(t, timer, 14 + i, count, [[30 + i + j, 1 + i]
                                       for j in range(16)])
    write(f"P{count}", t)
PY
ymxs-to-prg -silent -r40 <"$work/CLAIMC.json" >"$work/CLAIMC.PRG"
for name in P32 P40; do
    ymxs-check <"$work/$name.json" >/dev/null
    ymxs-to-prg -silent -r20 <"$work/$name.json" >"$work/$name.PRG"
done
printf '%s\n' "$work"
~~~

## The yellow raster bar undercounts wide effects

Three 50 Hz tunes run looping Timer A wavetables at 600 Hz. Through
0.20.0, [ordinary](../68k/player/ticks.S) and
[lookup](../68k/player/lookup_ticks.S) handlers charged `PERF_ON`
regardless of width, about half the plain three-column cost. After
frame one the original yellow bars averaged about 1,530 cycles.
Mean green bar lengths matched across releases.

The 68000 instruction counts cover a tick advancing one row. Handler
and charged cycles exclude entry and return. Hatari means come from
[ym/cost.sh](../ym/cost.sh).

| Registers | Plain | Raster | Charged | Green mean | Yellow mean at 0.20.0 |
|---:|---:|---:|---:|---:|---:|
| 1 | 88 | 184 | 100 | 144 | 1,536 |
| 2 | 152 | 248 | 100 | 216 | 1,521 |
| 3 | 208 | 304 | 100 | 280 | 1,521 |

**Proposal.** Count by width, lookup and addressing mode in the
raster build. Check writes, wraps and stops against instruction costs.

**After 0.40.0.** [Play](../68k/player/load.S) estimates the next
frame from each running timer's rate and the cost word before its
handler. Ticks no longer count cycles.

| Registers | Cycles for 12 ticks | Hatari bar without an overlapping tick | Mean bar over 1,240 frames |
|---:|---:|---:|---:|
| 1 | 2,208 | 2,216 | 2,293 |
| 2 | 2,976 | 2,952 | 3,081 |
| 3 | 3,744 | 3,688 | 3,869 |

`test_ymxr.py -onlybars` compares the bar with ticks on 18 tunes and
checks each handler's cost word against its tick cycles.

To reproduce, use a looping 128-row waveform with Timer A at divisor
64 and count 64. Use `setR8`, `setToneA` and `setVoiceA` in separate
tunes. Export with `-perf -r40` and trace `video_color` under Hatari.
Compare the green and yellow spans after the first frame.

## The raster monitor's cost

At 0.14.0 each `ym/test` tune ran for 400 rows in cycle-exact
Hatari on a PAL 8 MHz ST. Both builds used VBL and identical stub
palette markers around SNDH play. Counts include display wait and
effect interrupts.

| Tune | Plain cycles | Raster cycles | Extra cycles | Increase |
|---|---:|---:|---:|---:|
| DBA 2 | 1,669 | 33,527 | 31,858 | 1,909% |
| Synergy Credits | 2,095 | 34,405 | 32,310 | 1,542% |
| Turrican - world 4-3 | 2,009 | 34,782 | 32,773 | 1,631% |

The extra time occupies about 20% of a 160,256-cycle PAL frame.
About 31,900 cycles elapse before the red mark, chiefly while the
player polls for the display beam. The marks and counter add
96 cycles per effect tick. With entry and return included, the
three ticks in the previous section cost 152, 216 and 272 cycles
without the monitor. The increases are 63%, 44% and 35%. After
0.40.0 the colour change costs 40 cycles per tick. Removing the tick
counter reduces the increases to 26%, 19% and 15%.

## Shift can stay active after playback ends

Launch with left Shift down. Release it during the 40-row PRG. TOS
reads `$2A`. With keyboard interrupts masked, the [PRG](../68k/YMXR_prg.S)
reads `$AA` directly. The BIOS misses the release.

In Hatari, EmuTOS `Kbshift(-1)` and TOS 2.06 at 0.20.0 still showed
bit 1 at exit and two seconds later. The ROM header's `os_kbshift`
locates the byte. Releasing before launch or after exit clears it.
Control and Alternate also stuck. A letter released during playback
repeated after exit, 36 characters in two seconds under TOS 1.04 and
2.06, 46 under EmuTOS.

**After 0.40.0.** The loop passes each byte to TOS and reads keys
from the BIOS ([BINARIES.md](BINARIES.md) 4.6). On all three systems
both Shift keys, Control and Alternate clear and letter repeat ends
by exit. `test_ymxr.py -onlyprogram` checks the five keys separately,
releasing each during playback and at the end.

To reproduce, export a looping 50 Hz tune with `-r40`. From a TOS
launcher, wait until bit 1 of `Kbshift(-1)` is set, then start the
PRG with GEMDOS `Pexec`. Release Shift after the playing line appears.
Read bit 1 again after `Pexec` returns. Repeat with the release after
`Pexec` returns for the control. Hatari's `ikbd_acia` trace shows which
program reads each scan code.

Through Hatari's command FIFO, `hatari-event keydown 42` and
`hatari-event keyup 42` press and release left Shift, and
`hatari-debug m $10c9` reads the shift byte of TOS 2.06. A key event
sent at once after a `hatari-debug` command is lost, so leave a pause
between them.

## Reproduce the long sources

Run from the YMXR root with the released YMXS and YMXR tools on the
path. The probe uses the carried absolute core to compare the same timer
handlers at each size. It requires rmac and Python with Unicorn. At
0.20.0 the converter reports three of the five tunes and writes the
other two, which the probe plays.

~~~sh
work=$(mktemp -d)
python3 -B - "$work" <<'PY'
import json
from pathlib import Path
import sys

root = Path(sys.argv[1])
for wide, sizes in ((False, (65535, 65536, 65537)), (True, (65534, 65535))):
    for size in sizes:
        start = dict(shape=0, source=1, target=14 if wide else 8,
                     prescaler=4, count=24, timerReset=1, placeReset=1,
                     deferred=0, mapping=0 if wide else [1])
        values = ([[200 + i % 8, 4 + i % 4] for i in range(size)] if wide
                  else [128 + 16 * (i % 8) for i in range(size)])
        source = dict(name="Sample", repeat=None, values=values)
        volume = dict(name="Volume", entries=[i >> 4 for i in range(256)])
        tune = dict(title="Sample", composer="", writer="", rate=50,
                    rows=4, repeat=0, registers={}, sources=[source],
                    transformations=[] if wide else [volume],
                    timerA={k: [v, -1, -1, -1] for k, v in start.items()})
        file = root / f"{'wide' if wide else 'counted'}-{size}.json"
        file.write_text(json.dumps(dict(format="ymxs", version=7,
                                        tunes=[tune])))
PY
for file in "$work"/*.json; do
    ymxs-check -silent <"$file" >/dev/null
    ymxs-to-sndh -silent -abs -carried <"$file" >"${file%.json}.sndh" ||
        rm -f "${file%.json}.sndh"
done

ulimit -c 0
python3 -B -X faulthandler - "$work" <<'PY'
from pathlib import Path
import sys

sys.path.insert(0, "68k/test/emu")
from test_ymxr import Machine, TIMER, assemble

for file in sorted(Path(sys.argv[1]).glob("*.sndh")):
    flags = ["-dYMXR_PCREL=0"]
    if file.name.startswith("counted"):
        flags.append("-dYMXR_MAP=1")
    code, symbols = assemble("YMXR_sndh.S", flags)
    data = file.read_bytes()
    core = data.index(b"YMXS", data.index(b"HDNS")) - 12
    assert data[core:core + 28] == code[:28]
    machine = Machine(data, {k: at + core for k, at in symbols.items()}, b"")
    machine.call("core-init", d0=1)
    machine.call("core-play")
    writes = []
    for _ in range(4):
        machine.interrupt(TIMER[0]["vector"])
        writes.append(machine.psg)
    print(file.name, writes)
PY
~~~

## Reproduce the UTF-8 signature

Set `YMXS_REPO` to the YMXS checkout.

~~~sh
work=$(mktemp -d)
input="$YMXS_REPO/doc/conformance/tunes/one-row.json"
ymxs-json-to-csv -silent <"$input" >"$work/plain.csv"
{ printf '\357\273\277'; cat "$work/plain.csv"; } >"$work/bom.csv"
{ printf '\357\273\277'; cat "$input"; } >"$work/bom.json"
ymxs-csv-to-json -silent <"$work/plain.csv" >/dev/null
ymxs-csv-to-json -silent <"$work/bom.csv" >/dev/null
ymxs-check -silent <"$work/bom.json" >/dev/null
ymxs-to-prg -silent <"$work/bom.json" >/dev/null
~~~

## Other coverage

At 0.14.0:

- Both importers and the default YMXR PRG exporter completed on 544
  regular corpus files. The corpus sample is the `YM_CORPUS` collection
  described in [tools.md](tools.md).
- The linked emulator rig played 60 corpus tunes for up to 64 frames
  each, and generated seeds 20 to 119 covered 140 subtunes.
- The linked absolute player matched the reference on 120 generated
  tunes, covering 164 subtunes. A separate linked run matched through
  seed 167. At seed 168 the test generator stopped with a
  `KeyError: 'mapping'` before exporting the tune.
- For 11 YM fixtures, direct export to YMXR and export through YMXS
  produced identical bytes with each of `-k1`, `-k2`, and `-k4`.
  Three multitune or conformance fixtures produced identical native
  and WebAssembly PRGs with each of `-k1`, `-k4`, and `-m960`.
- A linked run from seeds 169 to 319 matched the reference on 214
  subtunes, including 555 retunes and 833 stops. The mixed-rate
  regression passed with SNDH callbacks and in Hatari. Hatari also
  wrote all 48 rows in order on each side of the 50/59 and 50/240 Hz
  test sets. Go and Java produced identical PRGs for the monochrome,
  timer load and 200 Hz number entry examples.
