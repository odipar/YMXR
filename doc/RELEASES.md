# Releases

## What a release contains

Choose Windows, macOS or Linux (x64 or arm64), or
[WebAssembly](../wasm/README.md) for browsers and Node. Each of six native
packages includes sixteen tools, twelve from YMXR and four from YMXS
(tools.md 22). YMXR embeds the 68000 binaries and DTX's fifty-eight
images.

`release/publish.sh` writes `dist/release` using its argument or the
version in `pom.xml`. `release/manifest.sh` records archive size, SHA256,
contents and commit in `MANIFEST.txt`. Only the build needs rmac to
assemble `68k/`. `BinariesTest` checks the Go copies in `go/binaries/data`
against that output.

**Which version is in my file?** Release numbers identify tools. [Tune
versions](SPEC.md#33-the-tune-file) select the file layout. Bound versions
follow [separate rules](BINARIES.md#1-the-bound-tune). Readers still
accept version 14 from 0.19.0 and 0.20.0 for even syncs.

## Published

Each entry links to the build tag and full historical notes. Timings and
sizes below belong to that release. Comparisons use the preceding release
unless specified. See [performance.md](performance.md) for the current
measurements and [tools.md](tools.md) for current options.

In comparisons below, the eleven fixtures are the dumps in `ym/test`.
Three-tune results list DBA 5, Synergy Credits and Turrican - world 4-3 in
that order. Play costs use 68000 cycles. Paired costs list mean/peak.
Suite totals refer to `bin/suite`. Buffered core size differences compare
`YMXR_sndh-buf.bin` with `YMXR_sndh.bin` unless specified.

The four link builds are plain, `-lean`, `-abs` and `-perf -lean -abs`.
For 0.18.0 through 0.27.0, comparison with the previous Go release used
those builds. Unchanged links below refer to SNDH bytes. Player size
triples list plain, lookup and deferred builds in bytes.

### 0.41.1, 2026-12-18

[v0.41.1](https://github.com/odipar/YMXR/releases/tag/v0.41.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L26-L39)

Fixed zero yellow bars without a claim list (#517). In 0.41.0, `ymxr-sndh
-perf` and program tools omitted the claims block unless `-carried` kept
it. Monitor init now sets load bits from effects. The list overrides them
when present.

Each of 48 monitor cores grew 10 bytes. Play instructions, 48 other cores
and stubs match 0.41.0. The rig requires at least one turn for monitored
runs with at least one tick per call.

### 0.41.0, 2026-12-18

[v0.41.0](https://github.com/odipar/YMXR/releases/tag/v0.41.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L41-L152)

**Buffered playback (#473).** Fixed seven differences from plain playback.

- A one-shot cut without place reset inherits the preceding loop position
  (s12).
- Early deferred starts without timer reset preserve phase. Previously
  later ticks could precede predictions by G.
- Pending count or select writes move the predicted switch. The start
  count applies after switching until overwritten.
- Recuts after transformed deferred starts read the right page (R8 = 7
  instead of 252).
- After a switched source halts, the next deferred start updates the
  prediction anchor.
- A deferred start works after a frame start or stop cancels a pending
  start.
- Switches within G start at play with the timeout reload count.

A different write time can shift one tick across a write. Frame values may
precede or follow register writes (SPEC.md 4.2.1, 4.4). Keep G below 31
times the shortest period. At 32 ticks to an event, play skips the reload
or installer writes (BINARIES.md 2.12).

Advance now writes only the start mark and frame plus an inline first row.
Arming uses four words instead of multiplication and saves fewer
registers. Count passes only for tunes with deferred starts, restricted to
affected effects after linking. Buffered lookup banks start with 0 padding
bytes, extending reach for sources, pages and callbacks.

With `-split -defer -map`, five of seven kit tunes met the combined bound.
Mean excesses for `deferred` and `cuts` were 84 and 90 cycles, within
tolerance. Without lookup, `deferred` exceeded the bound by 126 and
tolerance by 26.

**Raster monitor.** Between red and yellow, play estimates tick load from
rates, remaining rows and handler cost words. This adds 404 cycles when
idle and at most 4,134 across 18 tunes, outside both bands. For ticks
writing 1, 2 or 3 registers, mean Hatari bars rose from about 1,530 each
to 2,293, 3,081 and 3,869 cycles. Two background XORs reduced tick colour
cost from 96 to 40 cycles. Monitor overhead rose 8 bytes per buffered slot
and 52 workspace bytes (68 buffered).

**Programs.** `-r8` stops after 8 rows across two four-row tunes.
Even-offset `HDNS` or `!#SN` in titles no longer hides names. Preserve
digit input across subtune ends and wait half a second at every rate
instead of 25 rows. Pass all key bytes to TOS, including releases, and
mute key clicks during playback.

On monochrome, a 50 Hz tune using Timer C now uses D instead of the 71 Hz
VBL. Show a message if both timers are claimed or `-vbl` or `-perf`
requires VBL.

**Tools.** `ymxs-to-ymxr` keeps count and prescaler changes after deferred
starts. SNDH and program writers warn below 6,656 remaining play cycles on
an 8 MHz ST without changing output or exit. `ymxr-prg` checks SNDH and
tune inputs. The other three check generated output. YMXS 0.14.1 supports
spreadsheet CSV and initial byte order marks in CSV and JSON.

The linker writes 0 for omitted sync handlers (`zero` records). Previously
the next retained byte could select effect 1's lookup handler in absolute
monitored `sync-volume`, adding five R0/R1 writes at an unintended voice A
sync.

| Build | Size change from 0.40.0 (bytes) |
|---|---|
| 32 plain unbuffered | Unchanged |
| 32 monitored unbuffered | 554 to 6,162 smaller |
| 32 buffered | 128 to 2,378 larger except six monitored lookup cores, 18 to 2,758 smaller |
| Program stubs | 296 and 298 larger |

`-timed` replays the plain core in buffered tick order. `-near` checks
frames after early switches. `-onlybars` checks bars against ticks. Linked
monitor builds passed. performance.md uses this release's play costs and
0.40.0 monitor measurements.

### 0.40.0, 2026-12-14

[v0.40.0](https://github.com/odipar/YMXR/releases/tag/v0.40.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L154-L231)

**Buffered playback (#473).** With deferred starts and lookup, skip
pending effects when directing copy from frame (R8 = 7 instead of 0).
Update in the same frame as plain playback instead of up to 4 frames
early. Init tracks each timer as stopped at place 0. Of 22 failing probes,
21 now match. The tools warn about the remaining start after a loop and
ignore harmless select reads at recuts.

**Interrupts.** Late Timer B syncs could invert half a period and crackle.
Advance tested the ring after saving fourteen registers (MOVEM 120 cycles,
restore 124), delaying ticks up to 124 cycles against about 28 in the
plain loop. Test first. Full-ring instructions now cost at most 16 cycles.

Move restore, place, cut and synced first-count reads ahead of masked
windows. Arm unhooked starts at call level. In `-masked`, buffered frames
exceeding the plain level 6 or higher window by over 64 cycles fell from
10,510 to 0 with lookup and deferred start, and 1,250 to 0 without either.

**Deferred starts.** Select came 310 MFP cycles after the predicted
switch. A tick latched during arming could run the new handler one tick
early (`sync-copies` drum). Compare predicted and actual passes. Reset to
0 on start, increment by 1 at pass end. This costs 46 extra cycles (38
with one effect). Lower the interrupt level before acknowledgment for
faster nested ticks.

Mode changes restart the prescaler. Real hardware uses the live count.
Hatari uses the last start, timeout, stop or data read. Both players and
the installer now read the data register immediately before select (12
cycles, SPEC.md 1.9.4). The stub fills the default 4-frame ring after init
at level 7 to avoid a missed write and one VBL of delay thereafter.

| Build | Growth from 0.39.0 (bytes) |
|---|---|
| 64 unbuffered | 32, or 48 for the 16 with deferred start alone |
| Buffered | 240 to 244 |
| Buffered lookup | 112 to 116 |
| Buffered deferred | 102 to 530 |
| Both | 278 to 838, except two absolute callback cores shrinking by 238 and 3,278 as padding shifted |
| Program stubs | 8 |

Sync slots and copy entries grew 2 bytes. `FRAME_MAX` = 602 or 634 without
lookup and 1,126 to 1,518 with lookup.

`-timed` uses actual write cycles. `-masked` compares longest masked
intervals. `-ring` pairs calls. `-neart` latches every second pass-count
test. `-advance -defer` applies installers and stops to both players.
Status reads preserve condition codes at stop despite stale values in
Unicorn 2.1.4.

### 0.39.0, 2026-12-13

[v0.39.0](https://github.com/odipar/YMXR/releases/tag/v0.39.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L233-L304)

**Buffered core (#473).** Play performs outstanding events up to G MFP
cycles early. An early switch redirects the vector until the tick makes
the timer writes. With lookup and G = 2,048, one active test averaged
1,496 cycles across twenty deferred cases against 3,780 waiting (decision
28).

Init sizes slots per subtune from effects, syncs and G (decision 29,
BINARIES.md 2.12). `FRAME_MAX` is the maximum S. With lookup and
tool-selected G, a 4-frame kit ring averaged 2,075 bytes against 5,950.

**Pass 3b.** Track one-shot sources inheriting timer or place and timer
changes without starts. Record the next tick to 1/65,536 MFP cycle at
play. Next frame apply stop, reset, select, count and place in order and
track until halt (SPEC.md 4.3, 1.8.4).

- Start test costs 22 cycles untracked, about 80 tracked. Count, control
  or stop test costs 22.
- Across 39 tunes (kit plus eleven fixtures) with lookup, advance added 25
  cycles on average, 0 to 131 by tune. Stopping tracked timers added 480
  to 954 peak cycles on `turrican`, `turrican-2` and `preempt`.
  `four-timers` and `mapped` peaked 130 and 50 beyond `-split`, within
  tolerance.
- For p9, p10 and q1 to q12 in ym/ticked (every 2 to 12 frames), average
  advance rose from 1,355 to 2,122 cycles. Pass 3b costs 1,512 to 1,696
  bytes per core and adds 4 to 12 bytes per effect.

**Recuts.** Eight deferred lookup cores including
`YMXR_sndh-defer-map-buf.bin` now use a register pointing to the list.
Signed byte displacements 168 and 176 previously wrote entries after the
first 256 bytes early, corrupting the preceding effect or, for effect 0,
two multicolumn source entries.

**Tools.** Four SNDH and program writers warn on model and timer
disagreement (decision 30, tools.md 12.5). `-ticked` verifies the same
reads. Program writers allocate 5 slots of the largest S with or without
`-fill`, or N + 1 with `-fillNf`.

- `YMXR_sndh-buf.bin` exceeded `YMXR_sndh.bin` by 5,020 bytes against
  3,376 previously. Buffered cores grew 1,644 to 2,762 bytes. `YMXR_FIXED`
  rose from 3,564 to 5,944 bytes to 3,612 to 5,960. Clock, both stubs and
  64 unbuffered cores remained identical.
- `-split` play costs matched 0.38.0 on both players. Empty advance F fell
  32 cycles from 398 to 366. Across eleven tunes mean changes ranged from
  32 fewer to 10 more cycles and peaks from 32 fewer to 530 more. Synergy
  Credits advance mean/peak rose from 2,159/4,740 to 2,165/4,804. Play
  stayed at 418/1,044.
- Tolerance rose from 100 cycles to the larger of 100 and 10% (tools.md
  17.1). Of seven kit tunes, `copy-from-frame` averaged 59 above the bound
  against 73 previously. `mapped` peaked 50 above.

### 0.38.0, 2026-12-12

[v0.38.0](https://github.com/odipar/YMXR/releases/tag/v0.38.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L306-L354)

**Buffered slots (#473).** Advance runs the frame procedure, DTX advance
and tick model. A slot stores a register block and 68000 code for other
writes. Play runs that code and writes the block. Versions 0.33.0 to
0.37.0 left whole frames with timer or vector reads to play. Slot code now
reads live timers only as needed and tests events within G MFP cycles of
frame start.

Replay pending recuts at the next advance. Two in one frame added about
5,100 cycles over plain play (limit 5,287), against about 13,800 without
replay. Both players skip recuts after halt.

The 24-byte header stores L at 16 and G at 22. `FRAME_MAX` = 600 bytes,
632 with deferred start or 1,116 to 1,508 with lookup. `YMXR_sndh-buf.bin`
adds 3,376 bytes over `YMXR_sndh.bin`. All 64 unbuffered cores and SNDH
outputs match 0.37.0.

Program writers store G per subtune (0, 102 or 506 MFP cycles). Stubs 4
and 5 (mixed rates) set L and G before init, adding 96 bytes to unbuffered
programs or 72 for mixed rates. Buffered Timer C rounds to whole MFP
cycles (28,000 at 88 Hz). Rings default to 4 frames ahead with or without
`-fill`. `-buffered -carried` now embeds the full core. Only `-ticked`
reports differing model reads.

Synergy Credits play fell from 593 to 418 mean cycles and 1,696 to 1,044
peak. Mean advance fell from 2,379 to 2,159. On seven kit tunes, 0.37.0
left 1,316 to 3,000 of 3,000 frames to play. Buffered mean and peak now
beat plain play. `sync` averaged 493 against 4,884 previously and 4,248
plain. `-split` allows 100 excess cycles (decision 21). `copy-from-frame`
averaged 73 over.

### 0.37.0, 2026-12-09

[v0.37.0](https://github.com/odipar/YMXR/releases/tag/v0.37.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L356-L369)

Consecutive pieces with equal coefficients now share one `field` term,
`first..last+c` (LINKER.md, #468). The 96 tables shrank from 39,152,410 to
4,168,392 bytes with identical moves and cores. Both SNDH and both program
tools embed all tables. On macOS arm64 these four tools ranged from
45.2 to 46.1 MB before the change and 9.9 to 10.9 MB after it. The total
for all sixteen fell from 211 to 70 MB. See
[68000 optimisations](68k-optimizations.md) (#467).

### 0.36.0, 2026-12-09

[v0.36.0](https://github.com/odipar/YMXR/releases/tag/v0.36.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L371-L393)

**Buffered costs (#464, #465, #451).** Init patches ring, header and
workspace immediates. Advance keeps the write pointer and limit there.
Play jumps to command one. `C_END` updates the read index and returns long
0 in `d0`.

A leading long points to command 56 (0 at tune end) for one-read access to
the next register block before play. `FRAME_MAX` = 768 including the
following long. Ring sizes and 64 unbuffered cores unchanged. Buffered
overhead 6,734 bytes.

Synergy Credits means fell from 645 to 593 for play and 2,539 to 2,379 for
advance. Combined overhead fell from 1,225 to 1,013 per frame.

### 0.35.0, 2026-12-08

[v0.35.0](https://github.com/odipar/YMXR/releases/tag/v0.35.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L395-L413)

DTX 0.17.0 (#461). `-periodQ` selects 1, 2 or 4 for `ym-to-ymxr`, the
three YMXS writers and `ymxr-check`. `ymxr-sndh` rejects it. Store Q and
use the smallest valid period ≥ Q times the column count. Rings use period
multiples. Repack each set member at its stored Q, one image per Q.
Default 1 and core bytes match 0.34.0.

Q = 4 reduced means on ten of eleven tunes and raised ten peaks as refills
decode Q periods. Buffered play matched Q = 1 because advance handles
refills.

### 0.34.0, 2026-12-08

[v0.34.0](https://github.com/odipar/YMXR/releases/tag/v0.34.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L415-L439)

**Buffered core (#459).** Advance emits inline commands, caching the write
pointer and limit until the next index read. Starts use one level 7
command. Play chains commands and unrolls up to 14 register writes
(operand -6 times the word count). For frames left to play, run inline,
write registers last and let advance test the next frame.

`-fillNf` reserves N frames of `FRAME_MAX` in BSS. Read handler offset 26
unsigned since lookup can exceed 32,767. Buffered overhead 6,362 bytes.
All 64 unbuffered cores unchanged. Across eleven tunes, buffered play beat
plain mean and peak, but advance and frames left to play cost more.

### 0.33.0, 2026-12-08

[v0.33.0](https://github.com/odipar/YMXR/releases/tag/v0.33.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L441-L468)

Optional `YMXR_BUFFERED` (#456). Main-loop advance writes frame commands
to a ring. Play runs one frame, including any timer or vector reads, copy
from frame and sync. With `d1.l` and `d2.l` set to `YMXR`, SNDH init reads
the header through `a4` and returns advance in `a0`. Default workspace
ring fits one frame.

`-buffered` selects `-buf` twins (bit 7) for 32 of 64 cores, excluding
lean ticks. `-fill` allocates BSS for key-loop refill. Descriptor
`FRAME_MAX` at 36 (40 with lookup) bounds frame command bytes. Buffered
overhead 3,802 bytes. Unbuffered cores unchanged. Across eleven tunes
buffered play beat plain mean and peak. Advance cost about twice plain
play. Frames left to play cost more.

### 0.32.0, 2026-12-07

[v0.32.0](https://github.com/odipar/YMXR/releases/tag/v0.32.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L470-L485)

Optional `YMXR_CALLBACKS` (#452). With `d1.l` and `d2.l` set to `YMXR`,
init reads callbacks A to D from `a0` to `a3`. For nonnegative addresses
on used timers replace each `rte` and four following bytes with `jmp
(xxx).l`. Init without callbacks restores `rte` (BINARIES.md 2.11).

`-callbacks` selects 32 new `-cb` twins (flag bit 6, 64 total). Plain adds
638 bytes, lookup 924 and loses 512 bytes of page reach. Original cores
unchanged.

### 0.31.0, 2026-12-07

[v0.31.0](https://github.com/odipar/YMXR/releases/tag/v0.31.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L487-L501)

DTX 0.16.0, MAAT 0.3.0. DTX5 stream version 3 reuses the caller frame for
final calls. Depth counts open frames. Packing and rings match 0.30.0.
Across ten dtx5.md tunes at unit 2 with automatic rings, stacks fell from
3,612 to 2,460 bytes. File plus state saved 500 to 1,364 bytes by setting.
Summed play p99 changed by -0.24% to +0.01%. Reads 0.30.0 DTX5. Unchanged
68000 player.

### 0.30.0, 2026-12-07

[v0.30.0](https://github.com/odipar/YMXR/releases/tag/v0.30.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L503-L519)

DTX 0.15.0, MAAT 0.2.1. DTX5 records peak open calls per live column in
bytes after stream records. D is the largest depth or 1 if all zero. Add 4
stack bytes per open call to DTX4 state instead of 8 D per live column.

Across ten dtx5.md tunes at unit 2 with automatic rings, stacks fell from
10,576 to 3,612 bytes. File plus state saved 6,704 bytes. Calls cost 14 or
16 extra cycles to open and 4 to close. Summed play p99 rose 0.1% to 0.6%.
Unchanged 68000 player. Reconvert 0.29.0 DTX5 from YMXS or dump on `D is
X, the deepest of the slots' depths or 1, not Y`.

### 0.29.0, 2026-12-06

[v0.29.0](https://github.com/odipar/YMXR/releases/tag/v0.29.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L521-L547)

DTX 0.14.0 adds `-dtx5` to the six commands and three builds listed under
0.28.0. Read all three variants. DTX5 uses DTX4 layout and MAAT version 2
with up to 6 nested calls. Both MAAT variants use `-capT` and ignore
`-copies[S]`. Init reads the column map at +10 after D. Player and cores
grew 14 bytes (player 14,324). Add 8 D stack bytes per live column to DTX4
state.

Eleven fixtures matched Go 0.28.2 for DTX3 and DTX4. DTX5 versus DTX4 used
44,316 versus 47,776 file bytes (7.2% less), 20,808 versus 18,640 state
bytes and 13,016 versus 14,928 bytes for DBA 5.

| Play | DBA 5 | Synergy Credits | Turrican - world 4-3 |
|---|---:|---:|---:|
| DTX5 | 1,582/3,816 | 2,018/4,610 | 1,498/3,594 |
| DTX4 | 1,580/3,816 | 1,930/4,564 | 1,490/3,588 |

Release branch suite ran 479 tests.

### 0.28.2, 2026-12-05

[v0.28.2](https://github.com/odipar/YMXR/releases/tag/v0.28.2) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L549-L564)

DTX 0.13.2, MAAT 0.1.3. DTX4 keeps ring bytes in `d0` and offset in `d2`.
Removed a move after byte offsets. Far matches branch once and the ladder
uses a short branch. Images shrank 4 to 8 bytes. Tune files unchanged.

| First 3,000 frames | DBA 5 | Synergy Credits | Turrican - world 4-3 |
|---|---:|---:|---:|
| 0.28.2 | 1,580/3,816 | 1,930/4,564 | 1,490/3,588 |
| 0.28.1 | 1,588/3,872 | 1,939/4,612 | 1,498/3,624 |

All three matched the model. Checks as in 0.28.1 plus
BinariesConformanceTest, DTX4 WasmTest and the rig. Partial suite.

### 0.28.1, 2026-12-05

[v0.28.1](https://github.com/odipar/YMXR/releases/tag/v0.28.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L566-L581)

DTX 0.13.1, MAAT 0.1.2. `-dtx4 -capT` tries uncapped first. Run the
costlier capped parse only if a refill exceeds T. In Node, `ymxr.wasm`
conversion with `ym-to-ymxr -dtx4 -cap40` matched uncapped time.

| Seconds | DBA 5 | Synergy Credits | Turrican - world 4-3 |
|---|---:|---:|---:|
| 0.28.1 | 2.7 | 1.1 | 0.5 |
| 0.28.0 | 26.3 | 13.5 | 4.1 |

`-cap2` ran both parses on DBA 5 (5.3 against 3.1 seconds). All three
settings matched 0.28.0 and native output. Checks covered ConsistencyTest,
HouseStyleTest, ConversionTest, DTX4 ParityTest and `go test ./...`. No
rig or full suite.

### 0.28.0, 2026-12-05

[v0.28.0](https://github.com/odipar/YMXR/releases/tag/v0.28.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L583-L611)

DTX 0.13.0 (#442). Default `-dtx3` uses ST4. `-dtx4` uses MAAT on live
columns, preserves constants and ignores `-copies[S]`. Only DTX4 applies
`-capT` tokens per P-row refill and reports progress per ring by live
columns.

Java, Go and WebAssembly support these flags in `ym-to-ymxr`,
`ymxs-to-ymxr`, `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-check` and
`ymxr-multi`. Readers accept both variants. Init accepts images ≥ 3 (`bcs`
replaces `bne`). Against Go 0.27.0, eleven default conversions matched and
only that SNDH byte changed.

DTX4 versus DTX3 used 47,776 versus 54,252 file bytes (11.9% less), 28,564
versus 32,644 state bytes and 14,928 versus 17,900 bytes for DBA 5. MAAT
packing and decoding added 166,268 bytes to `ymxr.wasm` (18,560,837
total). Release branch suite ran 477 tests.

| Play | DBA 5 | Synergy Credits | Turrican - world 4-3 |
|---|---:|---:|---:|
| DTX4 | 1,607/4,050 | 2,005/4,612 | 1,497/3,624 |
| DTX3 | 1,600/3,834 | 2,031/5,084 | 1,546/4,412 |

### 0.27.0, 2026-12-03

[v0.27.0](https://github.com/odipar/YMXR/releases/tag/v0.27.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L613-L655)

Version 16 adds the [claim list](claims.md) from YMXS 0.14.0 (JSON and CSV
14, #440). All three YMXS writers encode it. SNDH and program writers and
`ymxr-bind` fill implicit timers for versions 9 to 16. `-lazy` claims
before first use. `-restore[G]` returns timers after a stop for gaps of at
least G frames (default 50). Spread changes where possible and reclaim
before reuse.

Init claims and end-of-call entries preserve write timing. Empty branch 10
cycles, pending comparison 44. All cores now read lists, removing 32 lazy
variants (bit 5 clear). Save vector $60 before claims. Omit list code for
implicit-only sets. Workspace adds 60 bytes.

Against Go 0.26.0, eleven fixture tune files matched, structures changed
only from 13 to 14 and programs grew 60 bytes. Across 27 compatible kit
tunes, `ym/square-sync` and eleven fixtures, SNDH grew 60 bytes for plain,
`-lean`, `-abs` and `-perf -lean -abs`. Tables, tunes and images matched.
Core changes covered 79 to 139 bytes in an 80 to 134 byte init span and
words differing by 60 including `YMXR_FIXED`. With `-lazy`, all 124 links
of 31 effect tunes included lists. The other 8 tunes' 32 links matched
default output. Release branch suite ran 473 tests.

### 0.26.0, 2026-12-03

[v0.26.0](https://github.com/odipar/YMXR/releases/tag/v0.26.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L657-L682)

`-lazy` links the [lazy core](lazy.md) in `ymxs-to-sndh`, `ymxr-sndh` and
`ymxs-to-prg` (#435, flag bit 5). Claim before first use (at init for row
0), saving the host vector, control, enable and mask for stop. Timer C
continues the host's 200 Hz clock until claimed.

Tick, write and sync timing unchanged. After the last write, look ahead
for 100 cycles plus 26 per claimed effect or 82 per unclaimed effect (106
with lookup). Once all are claimed, pay 10 cycles. Each claim masks at
level 7 for 180 cycles.

Default cores, file version, eleven fixture structures, tune files and
programs matched 0.25.0. All four builds matched the previous links for
fixtures, 27 linkable kit tunes and `ym/square-sync`. All 156 lazy links
selected the new core. Release branch suite ran 456 tests.

### 0.25.0, 2026-12-01

[v0.25.0](https://github.com/odipar/YMXR/releases/tag/v0.25.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L684-L708)

**Five-write sync (#425, #433).** Write fine 2, coarse 0 after 28 cycles,
coarse 15 exactly 64n cycles from the first write, then the row's fine and
coarse. Period 2 produces n reversals at every ST phase and count. Recheck
restart levels for existing lengths (YMXS #132). Tune format unchanged.

On STE only initial count 0 can lose a step, previously about n × 0.13% at
every count. Hatari 2.6.1 at counts 140 to 150 and lengths 1 to 15 missed
0 of 20,000 against 0.25% to 2.0%.

| Tick cycles | Length 1 | Length 16 | Previous 1 | Previous 16 |
|---|---:|---:|---:|---:|
| Copy from frame (+64 per step) | 192 | 1,152 | 172 | 652 |
| Source row | 332 | 1,292 | 312 | 792 |

Eleven fixture files and links matched. The 28 kit tunes and
`ym/square-sync` checked as before. Links matched for 20 without sync. The
other 9 used five writes. Suite on #433 ran 407 tests.

### 0.24.2, 2026-11-30

[v0.24.2](https://github.com/odipar/YMXR/releases/tag/v0.24.2) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L710-L727)

`ym-to-ymxs` now omits retained fields through `Tunes.lean`, like
`ym-to-ymxr`. Across 555 dumps JSON shrank 2.4%, from 76,328,838 to
74,495,467 bytes. Of these, 550 tune files matched 0.24.1 and 5 changed
with identical `ymxr-trace` records. Direct and two-stage conversion
matched throughout.

Eleven fixture files and links, kit checks and links matched. On #431, `go
test` and 188 Java tests including ParityTest ran. Last full suite at
0.24.0.

### 0.24.1, 2026-11-30

[v0.24.1](https://github.com/odipar/YMXR/releases/tag/v0.24.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L729-L743)

YMXS 0.13.1 (#429) changed only its importer and docs, unused here. No
code change. Across 555 dumps and 33 JSON inputs each in versions 12 and
13, all 1,863 Go outputs matched 0.24.0. Eleven fixture files and links,
kit checks and links matched. Ran `go test` and 177 Java tests including
ParityTest. Last full suite at 0.24.0.

### 0.24.0, 2026-11-30

[v0.24.0](https://github.com/odipar/YMXR/releases/tag/v0.24.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L745-L865)

**`-pal`.** Both program writers select VBL for 50 Hz colour or Timer C
otherwise, checking each subtune start. At 50 Hz Timer C runs at 50.0000
Hz against VBL 50.0527 Hz and ends 16.2 ms later over 768 rows.

Set flag bit 2 only with bit 1 clear. `!V` or `FLAG` containing `c`
already sets bit 1. Test bit 1 at $FF8260 and $FF820A for low or medium
resolution and 50 Hz. Stubs grew 24 bytes to 1,808 and 1,806 (mixed).
Other paths changed only crossing displacements (+24). Descriptors remain
2 and 3. Older stubs ignore bit 2 and use Timer C.

- Exit 2 on `-vbl and -pal name two clocks` or `-tc and -pal name two
  clocks`. Both SNDH writers report `not a flag of the tool: -pal` (exit
  2).
- Exit 1 for any other rate, including mixed sets, with `-pal requires
  every subtune to play at 50 Hz`.
- `ymxr-prg` reports `it plays from` with `the VBL on a 50 Hz colour
  display, otherwise Timer C, 150 ticks a second and a row every 3`.

Hatari 2.6.1, 8 MHz ST, TOS 2.06, Turrican - world 4-3 via `ymxs-to-prg
-pal`, after call ten.

| Display | VBL Hz | Cycles/call | Timer C ticks/call | Calls/s |
|---|---:|---:|---:|---:|
| 50 Hz colour | 50.0527 | 160,256.0 | 0 | 50.0527 |
| High (`--monitor mono`) | 71.4753 | 160,425.0 | 3 | 50.0000 |
| 60 Hz colour (US TOS 2.06) | 60.0375 | 160,425.0 | 3 | 50.0000 |

Default Timer C and `-vbl` rates matched 0.23.0. Both nonrepeating
subtunes installed VBL on 50 Hz colour and Timer C in high resolution at
each start.

**Period alignment (#423).** Round columns up to the unit. Rings span 2 to
64 periods. Each refill decodes one column for one period. Previously the
first ring failed (e.g. `a ring of 66 has no period at unit 2`). Other
rings used longer periods. Unit 1 and unit 2 with 30, 34 or 38 columns are
unchanged.

| Unit | Columns | Old periods (rows) | New period | Old first ring (bytes) | New first ring |
|---|---:|---|---:|---:|---:|
| 2 | 33 | 44 | 34 | 66 | 68 |
| 2 | 37 | 74 | 38 | 74 | 76 |
| 2 | 41 | 82 | 42 | 82 | 2 periods |
| 4 | 30 | 32 or 40 | 32 | 60 | 64 |
| 4 | 34 | 64 or 68 | 36 | 68 | 72 |
| 4 | 38 | 64 or 76 | 40 | 76 | 80 |

Version 15 tunes with lengths above 1 benefit. At unit 2 `sync-even`,
`sync-heads`, `sync-copies` and `sync-starts` (33 columns) moved from 132
bytes at 44 rows to 68 at 34. `sync-start-copies` (37) moved from 148 at
74 to 76 at 38. Tables matched. State fell 1,088 to 2,160 bytes, from
3,180 to 6,000 down to 2,092 to 3,840. Same-player `-cycles` peaks fell 44
to 234 cycles. Mean changes ranged from 33 fewer to 148 more. `-m100` with
37 columns now rounds to 114 instead of `N is a multiple of k from 2 to
32512, not 111`.

Added A sync of length 2 for 8 rows per 64 to two fixtures (33 columns,
9,722 frames). Smaller, more frequent refills moved rings from 132 at
period 44 to 136 at 34.

| Tune | Old play | New play | Extra table plus state bytes |
|---|---:|---:|---:|
| Synergy Credits | 3,094/6,816 | 3,163/6,634 | 68 |
| DBA 2 | 2,496/5,884 | 2,553/5,202 | 60 |

**YMXS 0.13.0 (#127, #128).** Read 3 to 13, emit 13. YM2149 writes match
0.23.0. Use retained target, prescaler, count and parts after the row.
Idle changes defer rate writes until start. Control bit 6 reflects
`timerReset` (formerly required on stopped starts, with identical player
writes). Removed rule 5 idle change warning from `transformations.json`.

Reject `syncVoiceA` to `syncVoiceC` (28 to 30) and inherited start values,
sync lengths, changed rates or parts that differ across passes in a single
column (SPEC.md 6.5).

**Compatibility.** All 1,110 files from 555 dumps matched Go 0.23.0 by
both paths. Of 33 merged JSON files in versions 12 and 13, both releases
converted 31 and rejected 2. Of 62 files per format, 46 tunes and 46 SNDHs
matched. Only rings differed for 16 (8 tunes with lengths above 1). Old
traces matched frame for frame. All 62 programs differed by the 24 stub
bytes. Changed files matched pre-change main.

`-kit` matched 50 traces (22 from 11 fixtures, 28 single tunes from
version 13). The 29th mapped tune (80,048 bytes) exceeded lookup
displacement reach but tune and SNDH bytes matched. `-hatari` matched
every write over 2,000 frames per tune on 28 SNDH-to-program conversions.
Fixture files and links and kit checks and links matched. Suite 407 tests,
0 skipped.

### 0.23.0, 2026-11-29

[v0.23.0](https://github.com/odipar/YMXR/releases/tag/v0.23.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L867-L917)

**Sync at start (#418, #419).** On `syncToneA` to `syncToneC`, sync
immediately on an idle start or running timer reset by start or retune.
After select and place reset use the current source row or updated frame
values. Use the row length again at the first tick. Previously pitch
waited a full timer period. Deferred sync starts remain unsupported (rule
2(k)).

Hatari kit bus gaps were 32, 32n and 32 cycles. First write followed
select by 168 cycles (200 monitored), close to timeout latency. First
ticks came a median 4 cycles before a full period on `sync-starts` and
exactly on time on `sync-start-copies`. Other ticks and level 7 syncs
delayed some. Restarting `ym/square-sync` synced A after 168 cycles with
first ticks 52 to 80 cycles early and matching restart levels.

At lengths 1 to 16, starts cost 1,098 to 1,578 cycles on stored rows or
1,072 to 1,552 on frame copies, with 132 to 160 for voice reads. Other
selects cost 170 or 208 on sync tunes. Other tunes unchanged.
`sync-targets` rose from 5,859/7,328 to 6,296/8,460.

Player bytes rose from 11,716/30,778/16,590 to 12,336/31,398/17,210. SNDH
core 12,408 to 13,028. Tune files, eleven fixture links, kit checks and
nonsync-target links matched. The five 0.22.0 sync targets plus both new
version 15 cases grew 620 bytes. Omitting start sync failed both new cases
in Unicorn and Hatari. Suite 390 tests, 0 skipped.

### 0.22.0, 2026-11-29

[v0.22.0](https://github.com/odipar/YMXR/releases/tag/v0.22.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L919-L991)

**Register-free sync (#415).** Copy fine and coarse from two places into
immediates for writes 3 and 4 before write 1. Start, reset, step and loop
patch the coarse operand in the head. Each pad uses two RAM `tst.l`
instructions (32 cycles, 8 bytes). Frame copies patch the immediates when
publishing the row, leaving four writes and interrupt return. Level 7 with
one syncing effect grew from 64 to 88 cycles with copy and stayed 44
otherwise. Hatari kit and `ym/square-sync` frame and tick gaps stayed 32,
32n and 32.

| Tick cycles at lengths 1, 8, 16 | 0.21.0 | 0.22.0 | Saved |
|---|---|---|---:|
| Source | 394, 618, 874 | 312, 536, 792 | 82 |
| Pass end | 380, 604, 860 | 298, 522, 778 | 82 |
| Copy | 380, 604, 860 | 172, 396, 652 | 208 |

**Reach.** Init and lookup tools (field 26) now measure source and page
reach from the first sync handler instead of general handler 0. This
prevents displacement wrap for sources within 32,767 bytes of the latter
alone. Page area loses only retained handler bytes (zero without sync
targets).

| Sync handlers | Minimum bytes | Maximum bytes |
|---|---:|---:|
| `YMXR_sndh-map.bin` | 1,624 | 1,624 |
| Four, across 16 cores | 1,536 | 1,912 |
| Each in a linked core | 384 | 478 |

Version 15 `sync-copies` covers two copies replaced by a deferred start
and stored rows, restoring the second copy and resetting the third
target's place.

The rig reports a sync gap separately if the first write falls on line
310 at cycles 56 to 411 and the next at cycle 400 or later. When the
Hatari 2.6.1 video reset at 56 interrupts MFP access, timestamps
through 400 run late by the elapsed access cycles. Absolute
`sync-volume` showed 20 instead of 32 sound cycles (tools.md 17.1).

Player bytes 11,356/30,306/16,230 to 11,716/30,778/16,590. Sync handler
246 to 280, SNDH core 12,048 to 12,408. `sync-targets` rose from
5,750/7,178 to 5,859/7,328, both above R4.5's 6,656 peak limit. Tune
files, eleven fixture links, kit checks and other links matched except
`sync-copies`, `sync-even`, `sync-heads`, `sync-targets` and `sync-volume`
(+256 to 580 bytes). Suite 390 tests, 0 skipped.

### 0.21.0, 2026-11-28

[v0.21.0](https://github.com/odipar/YMXR/releases/tag/v0.21.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L993-L1062)

YMXS 0.12.0 required (#413). Lengths above 1 select version 15. Append
three voice columns after mappings and cuts, bits 3 to 0 = length minus 1.
Coarse bit 4 is free again. In version 14 set means length 2, clear means
1. `wrong-version` uses $0010.

Frames and ticks clear coarse, clear fine, set fine and set coarse at
fixed gaps even for zeros. Hold period 0 for n = 1 to 16 steps. One head
uses 15 pads of 32 cycles and a frame-patched `bra.w` displacement,
replacing multiple heads and special zero paths. Source ticks cost 394 at
1 plus 32 per extra step (618 at 8, 874 at 16), previously 232 to 406.
Hatari trace stamps plus instruction cycles confirmed bus gaps of 32, 32n
and 32 on kit tunes and `ym/square-sync`.

A tick sees a whole old or new row. The first uses the prior length unless
a start occurred or is pending. Prepare handler words and frame values at
frame level, then publish at level 7 (one syncing effect costs 64 cycles
with copy, 44 without). Sync tunes use counted R0 to R5 copy handlers
instead of immediate `move.l`. Hatari checks both possible rows. In #412's
`square-sync` (lengths 1 to 16, margin up to 5 steps), A changed restart
level only on timer restarts at rows 192 and 384 with 1, 2 and 4 MB.

VBL playback starts on the second VBL. The 68000 can acknowledge a pending
VBL mid-frame when leaving level 7. Player bytes fell from
12,406/31,842/17,272 to 11,356/30,306/16,230. All kit sync play costs
fell. `sync-targets` went from 7,694/10,618 to 5,750/7,178, both beyond
6,656 (R4.5).

Eleven fixture files matched. Links grew 4 bytes for column count reads.
Kit versions 9 to 13 checked identically. Old tools rejected version 15
`sync-even` and `sync-heads`. Nonsync links grew 4 bytes or 16 with lookup
for the version flag. `copy-from-frame` grew 52 including 36 for the sync
test in `copy`. Sync links shrank 668 to 1,456 bytes. Suite 387 tests, 0
skipped.

### 0.20.0, 2026-11-27

[v0.20.0](https://github.com/odipar/YMXR/releases/tag/v0.20.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1064-L1103)

Faster ticks with unchanged tune files.

- #405. Frame-patched `move.l` immediates reduced identity copy outside
  sync from 154, 218 and 282 to 56, 80 and 104 cycles for one, two and
  three columns.
- #407. Starts patch final place and loop immediates or `bra.s` to halt
  for one-shot sources. Marker to `RR` fell from 114 to 82 cycles.
  Three-column counted pass end fell from 282 to 214.
- #408. The general sync head uses start-patched registers, frame-patched
  parity and shift pads. Odd ticks fell from 410 to 342 cycles. Handler
  size fell from 560 to 384 bytes.

Hatari now times model syncs, excluding version 9 zero periods (#406).
Player bytes fell from 13,584/33,244/19,002 to 12,406/31,842/17,272. Copy
and cut calls met R4.5 (6,656 cycles). All eleven fixture files matched.
Four without effects linked identically and seven used the new player. Kit
checks and links without effects matched. Suite 386 tests, 0 skipped.

### 0.19.0, 2026-11-26

[v0.19.0](https://github.com/odipar/YMXR/releases/tag/v0.19.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1105-L1147)

YMXS 0.11.0 required. Even syncs select version 14. Read coarse bit 4 each
row. Hold period zero for an exact number of 32-cycle steps, even if set
and odd otherwise. Clear coarse first unless fine is already zero. Hatari
checks every sync (#400).

Frames patch a head before each sync slot (#403). Four `move.l` immediates
handle copy. Stored sources with nonzero fine use immediate registers. Use
the general head after start, for a zero fine or transition from zero, for
pending starts or any source containing fine zero.

| Tick cycles | Odd | Even | 0.18.0 |
|---|---:|---:|---:|
| Copy | 126 | 158 | 330 |
| Nonzero fine | 232 | 264 | 284 |

Added `sync-volume` with mapped volumes (#398) and version 14 `sync-even`
and `sync-heads`. All 25 tunes (19,141 entries) run under `-kit -cycles`
(#401).

Player bytes rose from 11,066/29,944/16,476 to 13,584/33,244/19,002 in
sync-only blocks. Nonsync output, eleven fixture files and links and kit
version 9 to 12 checks and links matched, as did version 13 checks. Suite
386 tests, 0 skipped.

### 0.18.0, 2026-11-26

[v0.18.0](https://github.com/odipar/YMXR/releases/tag/v0.18.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1149-L1192)

YMXS 0.10.0 required. Copy from frame (YMXS 0.9.0) selects version 12.
Voice sync selects 13. Other conversions and links match 0.17.0.

- Copy uses source S with index entry 0. Mask frame values to register
  width and play one counted row per pass through identity or lookup.
  Requires `YMXR_MAP=1` or init returns -1. After an effect column
  changes, reading register ownership costs 618 to 1,618 cycles, otherwise
  62. `copy-from-frame.ymxr` linked 9,346 bytes.
- All cores support coarse bit 5 for frame sync and targets 25 to 27
  (`syncToneA` to `syncToneC`) for ticks. Clear both period registers,
  wait at least 36 cycles and write the values. Reject transformed, cut or
  deferred sync starts (8.10). Plain `sync` and `synced` blocks total
  1,736 bytes. Hatari observed 276,768 syncs over 2,000 frames on
  `sync-targets.ymxr`, minimum wait 56 cycles.

Share transformations across subtune blocks with unchanged play and tick
costs. Rig compares exit/init switches with fresh playback. Hatari
measures each wait with lookup. Eleven fixture files and links and version
9 to 11 kit checks and links matched. Suite 384 tests, 0 skipped.

### 0.17.0, 2026-11-24

[v0.17.0](https://github.com/odipar/YMXR/releases/tag/v0.17.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1194-L1239)

**Issues #364 to #368 resolved.** Tune and bound formats unchanged. Link
effect init and stop only when used. Share register steps for R11, R12, R8
to R10 and R7. Effect-free player fell from 2,752 to 1,336 bytes. Across
544 dumps player bytes fell 45%, adding 24 to 40 mean cycles.
The eleven fixtures peaked at 5,074 on Synergy Credits, 1,582 below
budget.

Walk rows to keep only required counted kinds and `several`. Cuts without
mappings omit 2,672 lookup bytes. `cut.ymxr` linked 7,336 bytes.

| Identity cut cycles | Two columns | Three columns |
|---|---:|---:|
| Start | 1,534 to 1,540 | 1,752 |
| Previous start | 1,968 to 1,974 | 2,216 |
| Recut to counted | 1,842 | 2,086 |

Keep handlers for whole two-row squares and single rows on recut (426 and
314 cycles against about 1,050). Rig calls met 6,656 cycles, counting
starts and recuts separately like lookup (R4.5). Reject cuts or counted
sources above 65,535 rows and multicolumn sources above 65,534 (8.8).

Stop restores the pending start's hook word (+72 player bytes). Since
0.6.0 the old hook could install a stale source and rate at the last row
after restart or subtune change.

### 0.16.0, 2026-11-23

[v0.16.0](https://github.com/odipar/YMXR/releases/tag/v0.16.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1241-L1278)

YMXS 0.8.0 cuts select tune and bound version 11 ($000B). Other files
remain versions 9 or 10. Encode `Start` and `Recut` with indexed first and
last rows and columns 30 to 33 or 34 to 37 after mappings. Frame records
append retained cuts. Java and Go converters, readers and checks agree.
Added `cut.ymxr` and `cuts.ymxr`.

Requires `YMXR_MAP=1` or init returns -1. All cut shapes use counted
handlers with identity or transformation. End and switch deferred starts
at the last cut row. Link cut code only where used (`cut.ymxr` 11,302 of
25,592 bytes).

Compared with marked cut 0, add 20 cycles per written row and 40 at pass
end. Identity starts cost 824 to 900 on one column and 1,968 to 2,216 on
two or three. Counted recuts cost 1,106 to 1,790. Lookup player grew from
21,966 to 24,884 bytes including 2,674 for cuts. Issues #364 to #368 cover
open cases, including four simultaneous multicolumn starts exceeding 6,656
cycles (R4.5).

### 0.15.0, 2026-11-09

[v0.15.0](https://github.com/odipar/YMXR/releases/tag/v0.15.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1280-L1304)

Play first writes $DF to ISRB (+6 bytes per core, 16 cycles per call).
Software end-of-interrupt hosts such as SND Player 1.51 kept Timer C in
service, delaying D and causing crackle absent in programs. Eleven SNDHs
totalled 163,156 bytes (+72, 4 to 8 per file). Tune and bound formats
unchanged.

Hatari, Synergy Credits, Timer C host at level 3 with OS acknowledgment.

| Completed ticks | 0.14.0 | 0.15.0 |
|---|---:|---:|
| D during call | 0 | 22 |
| D within 400 cycles of clear | 126 | 12 |
| Higher-priority A during call | 41 | 42 |

`ymxr-sndh`, `ymxs-to-sndh`, `ymxs-to-prg` and `bin/ymxr-set` set CONV
from `-wWRITER`, then the first YMXS writer, then `YMXR (ym-to-ymxr)`,
previously unconditional in `ymxs-to-sndh`.

### 0.14.0, 2026-11-06

[v0.14.0](https://github.com/odipar/YMXR/releases/tag/v0.14.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1306-L1320)

SNDH and PRG sets share identical samples, wavetables and transformation
blocks with matching page lists. Check PC-relative reach after placement
and use absolute addressing on overflow. Loaded text for six subtunes fell
from 50,538 to 26,778 bytes. All 6,360 measured ticks retained their 68000
cycles. Five default export medians stayed within 5% in Go, Java and
Chrome WebAssembly.

### 0.13.0, 2026-11-06

[v0.13.0](https://github.com/odipar/YMXR/releases/tag/v0.13.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1322-L1334)

Large WebAssembly `ymxs-to-prg` exports use up to eight browser or Node
workers for plain live-column packing. DTX still selects rings and
assembles programs. The export worker handles `-copies`. Browser
cancellation stops packing workers. Chrome on Apple M2, Knucklebusters,
default rings, identical PRG with eight workers (13.68 seconds) and four
(16.88 seconds).

### 0.12.0, 2026-11-06

[v0.12.0](https://github.com/odipar/YMXR/releases/tag/v0.12.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1336-L1351)

Mixed rates up to 400 Hz share a Timer C callback. Programs count played
rows on stop and advance. Any non-50 Hz subtune requires Timer C and
excludes `-vbl` and `-perf`. At 50 Hz default to C unless claimed or
monitoring. Use `-vbl` or `-tc` when available.

### 0.11.0, 2026-11-05

[v0.11.0](https://github.com/odipar/YMXR/releases/tag/v0.11.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1353-L1377)

`ymxr-sndh`, `ymxs-to-sndh` and `ymxs-to-prg` now link used blocks once
per set, including remaps and deferred starts. `-link` still works.
`-carried` embeds the full selected core. Eleven SNDHs totalled 163,084
bytes against 224,592 previously and 238,892 carried. `mapped.ymxr`
produced 27,232 bytes. Binary kit adds five linked SNDHs and one derived
program.

Init patches retained pieces. Counted stops preserve the final row for
reselection. Three-column counted handlers support identity and both
lookup orders. Generated sets cover eight monitor, lean and addressing
combinations. Four jobs check 32 cores. All ten jobs of [the test run](https://github.com/odipar/YMXR/actions/runs/42084073498)
passed on `7920227`. Merge `62e9f6f` has the same tree.

### 0.10.1, 2026-11-04

[v0.10.1](https://github.com/odipar/YMXR/releases/tag/v0.10.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1379-L1439)

**Fixes.** One-column counted and lookup handlers now test before
stepping. Stop at R - 1 instead of R, so starts without `placeReset`
resume correctly. Row cost unchanged. Pass end saves 20 cycles or 28 with
absolute addressing. `ymxr_rem` stops at bit 31 to prevent 32-bit doubling
overflow and hangs at R ≥ 2^31.

**Ticks.** One long write for select and value saves 8 cycles on squares
and one-row sources (80 and 56 cycles, lean 48 and 24). Synergy Credits
squares fell from 2,585 to 2,350 cycles per frame.

| Lookup cycles | 0.10.0 | 0.10.1 |
|---|---:|---:|
| Row 0 start, one column | 442 to 526 | 414 to 494 |
| Square | 756 | 608 |
| One row | 636 | 494 |
| Remap from identity | 1,698 to 1,702 | 1,452 to 1,456 |
| Identity/lookup switch, one to three columns | 586 to 1,426 | 426 to 946 |
| Init copy, 16 entries | 346 | 214 |

Cores shrank 218 to 376 bytes including 188 to 292 in init.
`YMXR_sndh.bin` 8,836 (-240), `-map` 17,954 (-352), `-defer-map` 28,036
(-376). Eleven SNDHs totalled 224,592 (-2,640, 240 each). `mapped.ymxr`
produced 40,224 (-376). Stub, tune files, bound tunes and kits unchanged.

YMXS 0.7.1 checks starts at first remap and mapping lines once per timer
with unchanged results. For 16,384 rows, 18,432 remaps and four
transformations, `ymxs-to-ymxr` checked and converted in 1.73 s against
733 s for 0.7.0 checking alone. Other tool changes limited to 33 embedded
binaries. Go 1.26.2 `ymxr.wasm` 5,816,156 bytes (+7,949 from +18,342 check
and -10,393 player).

`68k/YMXR.S` includes twenty `68k/player` files. Assemble with `-i68k`.
Rig tolerance 5% for cycles, exact sizes, counts and words. Workflow
41886656211 on `5595fc7` passed the suite including 32-core RigCallsTest,
fixture `-refill`, `-cycles -abs`, `-cycles -map`, Hatari MFP and
`-xpatch`. On `cb983c5` (YMXS update) Go and 100 Java tests passed
(parity, conformance, writer, consistency and style). Both runs skipped
none.

### 0.10.0, 2026-11-04

[v0.10.0](https://github.com/odipar/YMXR/releases/tag/v0.10.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1441-L1528)

Move 256-byte lookup pages after the core. Init fills each listed page
once (308 to 2,228 cycles by form and length). Each effect/form table has
T bytes. Read byte n - 1 for transformation n. Beyond first-handler reach,
fill the first k pages. Zero selects fallback. Copy into the idle page of
two per handler bank for each remaining effect.

| Cycles | 0.9.0 | 0.10.0 |
|---|---|---|
| Volume remap, cached or copying 16 entries | 1,110 or 1,726 to 1,746 | 202 to 236 |
| Frame remapping four 256-entry sources | 14,042 | 2,930 |
| Peak over 32 transformed tunes | 17,734 | 8,182 |
| Calls above R4.5 (6,656) | Four | One, within limit excluding starts and remaps |

Remap checks the effect cache and timer and writes the new page byte.
Marked single-column starts use constant instance and vector, others index
descriptor, instance and page. Cache and table addresses occupy the last
28 bytes per effect (56 total, 100 deferred). `YMXR_FIXED` rises 112 to
2,284 or 2,460 deferred.

Bound version 10 appends `YP`, count N and N effect/form/transformation
triples (one byte per field) after transformations. Indexed reads skip the
list. Pass an even area in `a2` at or beyond the player end (0 for empty).
Init returns -1 before writing for missing list, invalid entry or
insufficient, misplaced or odd required area. SNDH passes the area from
descriptor bytes 12 to 39 (offset at 36, zero passes 0). Tools reserve the
largest reachable subtune area, reject tables and fallbacks beyond reach
(BINARIES.md 2.10) and patch that offset. `ymxr-layout` reports both.

Sixteen lookup cores shrink 264 to 2,424 bytes. Other sixteen and stub
unchanged.

| Build | Bytes | Change |
|---|---|---|
| map | 18,306 | -520 |
| defer-map | 28,412 | -2,128 |
| perf-abs-defer-map | 34,758 | -2,424 |
| `mapped.ymxr` as SNDH | 40,600 | +1,136 (11 pages with tables 3,116, workspace +112, list +36, core -2,128) |

Rig verified page addresses, remaps, 34 columns and build sizes.
`-onlyfallbacks` checked effects 0 and 1 against tick model and frame
record, plus absent or low area and missing list. Kits unchanged.

All 11 of 11 tune files and structures matched. SNDH 227,232 bytes. 33
binaries, Wasm 5,808,207 (+61,667). Suite 307 passed, 0 skipped.

### 0.9.0, 2026-11-03

[v0.9.0](https://github.com/odipar/YMXR/releases/tag/v0.9.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1530-L1571)

Combined cores support deferred mapped starts. Arming records the mapping
with interrupts enabled in the idle bank (page byte or immediates for
squares and single rows). The switch applies it. Remaps affect only the
running source. If a tick intervenes, repeat the fill once in the other
bank.

Eight combined cores grow 578 bytes (defer-map 30,540, perf-abs-defer-map
37,182). Other twenty-four unchanged. `ymxr-sndh` writes 39,464 bytes for
`mapped.ymxr` instead of exit 1 and init -1. Format and kits unchanged.

R4.5 counts mapped starts and remaps separately like ticks. Rig verified
transformed ticks, remaps, 34 columns, sizes, six combined tunes and
`-kit` mapped playback. Manual workflow adds `-cycles -map`. Hatari
`-xpatch` results suffice for release.

All 11 of 11 tune files and structures matched. SNDH 227,232 bytes. 33
binaries, Wasm 5,746,540 (+1,280). Suite 306 passed, 0 skipped.

### 0.8.0, 2026-11-03

[v0.8.0](https://github.com/odipar/YMXR/releases/tag/v0.8.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1573-L1637)

YMXS 0.7.0 transformations map a source key to the tick value. A row
selects a table for the last value. Identity uses version 9, mapping
version 10. Readers and lookup players accept 7 to 10, others 7 to 9.
`ymxr-trace` records each mapping per frame.

Version 10 has 34 columns, mapping 30 + i for effect i, effects used bit
5, transformation/source index longs at 16/20. Bound transformation block
and source index at 24/28. SNDH blocks follow images.

32 cores cover five switches. Any mapped subtune requires `-map` (sixteen
cores, 18,826 to 36,604 bytes). The extra tick write patches the next
read's displacement low byte with the key. High byte selects one of two
256-byte pages. PC reach starts at core + first handler offset (field 26).
Separate mapped and deferred subtunes share a combined core. Both in one
tune cause init -1 and exit 1 with subtune from `ymxr-sndh`,
`ymxs-to-sndh` and `ymxs-to-prg`.

Fixes cover repeat select/count/counting flag, `ymxr-bind` table and image
sizes (-140 bytes on four-timers), `ymxr-layout` counted offsets (bit 31),
late multi-column starts and premature general-handler ticks. Read the row
and set the vector inside the level 7 window. Ordinary cores shrink 24
bytes to 9,076, deferred 18 to 4,408 above plain. Play cost unchanged.

Two `XPATCH.TXT` runs under Hatari 2.6.1 and TOS 2.06 verified cases A and
I over 50,000 iterations each at levels 3 to 7. Rig compares mapped frames
with model and trace. `-onlyNAMES` selects checks. Kit adds `mapped.ymxr`
(17 tunes, 18,945 entries), `wrong-version` $000B. Binaries kit unchanged.

All 11 of 11 tunes matched. Structures add version 7, empty
transformations and mapping per timer. SNDH 227,232 bytes (-24 each). 33
binaries, Wasm 5,742,642 (+505,588). Suite 306 passed, 0 skipped.

### 0.7.0, 2026-10-30

[v0.7.0](https://github.com/odipar/YMXR/releases/tag/v0.7.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1639-L1682)

Version 9 (YMXS 0.6.0, structure 6) reads 7 to 9, treating 8 as 9.
Deferred starts with control bit 5 clear use R modulo R' (old and new
lengths), replacing (R - 1) modulo R'. Two successive two-row squares
restart at 0 instead of 1. Six pairs checked. Hatari Synergy Credits with
all starts deferred and place retained repeated zero halves over 1,000
frames against 262 previously.

One fewer instruction for arming. Timer C/D installer protects shared
control at level 7 against nested stops (+20 cycles, 202 ordinary, 232
with `timerReset`). Rig follows nested Hatari ticks and verifies four
switch costs. Deferred cores grow 6 bytes to 4,402 above plain. Eight
ordinary sizes and costs unchanged. Kit version 9, `wrong-version` $000A,
same rows and records. Includes unpublished 0.6.1 fix.

All 11 of 11 tunes and structures differ only in version. SNDH 227,496
bytes. 17 binaries, Wasm 5,234,451 (+416). Suite 231 passed, 0 skipped.

### 0.6.0, 2026-10-29

[v0.6.0](https://github.com/odipar/YMXR/releases/tag/v0.6.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1684-L1730)

Version 8 (YMXS 0.5.0, structure 5) also reads 7. With control bit 5
clear, reduce the current place modulo new length. Bit 3 defers a start
(effects used bit 4). Arm the idle bank and patch one running word.
Last-row tick installs rate, vector and select. Stop or immediate start
cancels, another deferred start replaces, retune preserves.

Of sixteen cores, tools select `YMXR_DEFER=1` (`-defer`, flags bit 3) for
bit 4 in any subtune. Others return -1 for that tune. Plain/deferred bytes
9,100/13,496. Switch 142 to 212 cycles replaces 88 or 98. Eleven plain
costs unchanged. Synergy Credits 1,995/5,086 plain, 2,005/5,118 deferred.

`ymxr-check` now flags only out-of-range start sources. Rig covered
fourteen tunes across builds and `-hatari` the sixteenth kit tune
`deferred` on the MFP. Other kit tunes change version word only. Binaries
kit stays at 7.

All 11 of 11 tune files and structures change version. Structures add
`deferred`. SNDH 227,496 vs 226,220 bytes (+116 each, 98 core, 16
workspace, 2 padding). 17 binaries, Wasm 5,234,035 (+106,838). Suite 230
passed, 0 skipped.

### 0.5.1, 2026-10-21

[v0.5.1](https://github.com/odipar/YMXR/releases/tag/v0.5.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1732-L1777)

Version 7 unchanged. Default unit 2 restores fifteen two-byte units per
refill. With `-k1` (thirty single bytes), five of Scavenger's eleven
exceeded 6,656 cycles (DBA 4 at 7,214). Across 25 including those eleven,
unit 2 peaks range from 5% below to 7% above 0.4.22 (maximum Synergy
Credits 5,086), means 2 to 27% lower. See the [fixture totals](#fixture-totals)
for both releases.

| 25 tunes | Memory bytes | ICE! bytes vs 0.4.22 |
|---|---|---|
| 0.4.22 | 1,463,170 | 407,435 |
| 0.4.22 best `-mN` (60 to 960) | 1,066,930 | |
| 0.5.0 | 867,494 | |
| 0.5.1 | 915,678 | 433,824 (+6.5%, larger on 24) |
| 0.5.1 `-m960` | 1,066,458 | 400,489 (-1.7%, smaller on all 25) |

Ring choice and constants each save 27.1% of memory, together 37.4%.
Smaller rings compress less. Go now rounds half up like Java (3,600 of
57,600 bytes, 6.3% vs `%.1f` half-even 6.2%).

Updated performance and plan at unit 2, rig comparison at 1. Rewrote kit
tunes (same rows and records) and nine binaries with records. Suite 217
passed, 0 skipped.

### 0.5.0, 2026-10-21

[v0.5.0](https://github.com/odipar/YMXR/releases/tag/v0.5.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1779-L1843)

Version 7 uses DTX3 (DTX 0.12.0). Readers reject DTX2 versions 3 to 6
including multis and suggest conversion with `ym-to-ymxr` or
`ymxs-to-ymxr`. Init patches constants as immediates. Each live column has
a separate ring of the size in its table payload.

Without `-m`, minimise table plus state over reachable sizes 60, 120, 240,
480, 960 and 1,920 bytes. Default unit 1, optional `-k2` and `-copies[S]`.
For sets minimise total with shared workspace, then each table within that
limit. `ymxr-multi` repacks with `-mN` and `-copies[S]` available. YMXS
conversions to YMXR, SNDH and PRG optimise sets. Go `ymxr.Written`
includes table and candidates. `Pack`, `ForSet` and `OfFiles` write sets.

Three games (53 tunes, three SNDHs) use 241,364 bytes vs 313,936 optimised
separately and 419,928 in 0.4.22. ICE! 130,603 vs 169,194 (-22.8%).

<a id="fixture-totals"></a>

**Corrected fixture totals for 0.5.0 and 0.5.1.** SNDH memory counts
zero-filled workspace once. ICE! compresses it away. Both releases
preserved all 11 of 11 YMXS structures.

| Release | Memory bytes | ICE! bytes |
|---|---|---|
| 0.4.22 | 525,428 | 88,261 |
| 0.5.0 | 223,880 (37 to 68% less each) | 92,516 (+4.8%) |
| 0.5.1 | 226,220 | 91,666 |

55 new conversion, bind, SNDH and program files. Six means fell, five
rose. All peaks rose (thirty units per refill), maximum capture 6,062 vs
Synergy Credits 5,094, limit 6,656 cycles. Plain/absolute player
8,318/7,962 bytes vs 8,160/7,804. Forty DTX images, wasm 5,113,030
(+138,456).

Kit version 7, same rows and records. Nine of eleven binaries replaced,
retaining `timers.prg` (0.4.10, stub descriptor 1) and `armed.prg`
(0.4.11, descriptor 2). Rig verified updated performance and plan defaults
for idle, three refills without operations, ring fits, bound tunes and
state. Suite 217 passed, 0 skipped.

### 0.4.22, 2026-10-18

[v0.4.22](https://github.com/odipar/YMXR/releases/tag/v0.4.22) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1845-L1872)

Added YMXS 0.4.9 `ymxs-check` to WebAssembly only. `ymxr.wasm` grew 5,836
bytes to 4,974,574. `WasmTest` compared output, reports and exits for
eleven structures, warnings and malformed input. Node `worker_threads`
tests cover parity, queue order, standard error, bad calls, `stop()` and
cancellation by signal. `ConsistencyTest` excludes published `dist/`.

For 0.4.18 through 0.4.22, 66 of 66 native outputs matched the preceding
release across eleven fixtures and six tools (`ym-to-ymxr`, `ym-to-ymxs`,
`ymxr-bind`, `ymxr-sndh`, `ymxr-prg`, `ymxs-to-prg`). Suite 206 passed, 0
skipped.

### 0.4.21, 2026-10-18

[v0.4.21](https://github.com/odipar/YMXR/releases/tag/v0.4.21) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1874-L1894)

`ymxr.js` adds `stop()` for clients without `AbortSignal`. It terminates
the current worker, rejects with `AbortError` and preserves the queue.
RhYMe stopped a pack with copies within a second and spawned a new worker
on the next run. The zip documents two .NET `[JSImport]` declarations. Use
an absolute `JSHost.ImportAsync` URL to avoid resolution under
`_framework/`. Go unchanged. Suite 204 passed, 0 skipped.

### 0.4.20, 2026-10-18

[v0.4.20](https://github.com/odipar/YMXR/releases/tag/v0.4.20) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1896-L1932)

Seventh zip `ymxr-tools-wasm-v0.4.20.zip` adds all twelve tools in one 4.9
MB WASI module. First argument selects the tool. Four scripts provide
`ymxr.js` with live standard error, a worker, 21 WASI imports and
`ymxr-node.mjs`. Node parity covers bytes, reports and exits. Browser
export matched `DBA 2.ym` SNDH and program without blocking.

`ymxr-check` recognises `YMXR` and scans directories for `.ymxr`. Report
each start with bit 5 clear outside rule 3(a), count the file as wrong and
include tune files in totals. Other input reports `neither a
YM3!/YM3b/YM5!/YM6! dump nor a tune file`.

Native and Wasm entry points share `go/internal/cli`. Public API
unchanged. Rig checked square phase across starts with bits 5 and 6 clear.
Suite and workflow require Node. 204 passed, 0 skipped.

### 0.4.19, 2026-09-30

[v0.4.19](https://github.com/odipar/YMXR/releases/tag/v0.4.19) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1934-L1967)

Force `placeReset` (control bit 5) outside rule 3(a) to avoid reading past
the new source until a bit 7 marker. Reset to row 0 on first use, changed
length or changed target. Compare across the wrap even where YMXS only
checks the first pass. The rig case changed from `$C4` to `$E4` and clears
the bit again to check other writers. Both kits, nine binaries and Go API
unchanged. Suite 197 passed, 0 skipped.

### 0.4.18, 2026-09-30

[v0.4.18](https://github.com/odipar/YMXR/releases/tag/v0.4.18) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L1969-L2006)

DTX 0.11.10 to 0.11.12, YMXS 0.4.4 to 0.4.9 and Go ST4 0.1.11. Go callers
replace `trace.Effect.Touched` with `trace.Effect.Set`. Added
`report.Count`.

Reports use singular for 1, raw dump names in Go and revised table,
source, tune and tag errors (including the 99-subtune limit). Updated
conversion verdict and three-minute lock error. Both kits reviewed, stale
listing removed. Assembly comments and one label changed, nine binaries
unchanged. Suite 195 passed, 0 skipped.

### 0.4.17, 2026-09-23

[v0.4.17](https://github.com/odipar/YMXR/releases/tag/v0.4.17) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2008-L2041)

Local and workflow `bin/suite` require Go, Python 3 with Unicorn, rmac
(`RMAC`) and the DTX packer (`DTX_WRITE`). Missing tool exits 2. Check
`gofmt -l go` and run Maven. Any skip exits 1. Local Maven alone skipped 1
of 178 (`RigCallsTest`), workflow 0 of 178. A skipped check had missed a
changed YMXS 0.4.6 error. Twelve executables unchanged.

ST4 refill without a new operation costs 334 or 378 cycles. A source
before the ring start requires wrap and a split at the crossing. At
`budget_fits`, eight instructions through `source_wrapped` cost 46 vs 2
branching to `copy`, a 44-cycle difference. Crossings determine the mode.
`capture` crossed on 900 of 1,700, Chambers of Shaolin on 71 of 914 and
three other fixtures on none.

### 0.4.16, 2026-09-23

[v0.4.16](https://github.com/odipar/YMXR/releases/tag/v0.4.16) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2043-L2075)

Added eleventh fixture `capture.ym` (YM3!, 921 rows, 50 Hz, without
effects). Over 1,844 frames, 1,414/3,422 cycles or 1,657/3,660 at unit 1.
Before rule 6, six of eleven pack at unit 1. Seven fit the ring.

`-refill` now compares the common image bytes used for ST4 labels. Source
tables in the packager input had excluded seven fixtures and reduced the
previous report to four of ten. All ten previous figures verified. Fixed
unsupported dump detection after the 0.4.14 wording change. Both
converters report `YM3! has 109 bytes of frames` for that length. Tool
output files unchanged.

### 0.4.15, 2026-09-23

[v0.4.15](https://github.com/odipar/YMXR/releases/tag/v0.4.15) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2077-L2112)

Added `TIME` before `HDNS` (+4 + 2N bytes per SNDH or program for N
subtunes). Store seconds rounded up, minimum 1 and maximum 65,535 for one
pass, 0 for repeats as in `FRMS`. `ymxr-layout` reports `seconds`. Older
layout and program tools reject the tag. A zero rate now exits 1 with the
subtune number and minimum 1 Hz instead of writing `TC0`.

Fixed truncated stub searches and Go layout panic (exit 2 to 1). Java and
Go agreed on 377,463 cuts of eleven files. 177 tests passed, 0 skipped.
Corpus unchanged since 544 of 544 in 0.4.14.

### 0.4.14, 2026-09-23

[v0.4.14](https://github.com/odipar/YMXR/releases/tag/v0.4.14) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2114-L2143)

YM3! and YM3b import and checking. Fourteen vectors, 50 Hz, clock
2,000,000, R14 and R15 zero, without effects. YM3b appends a repeat long.
Reject partial frames and loops past the end. Corpus 544 of 544 at 200
frames including `capture.ym`. 172 tests passed, 0 skipped.

Hatari clock handler including entry and `rte` cost 147 cycles without a
row, 283 before play on a row. At 50 Hz, 150 ticks/s cost 28,850 cycles/s
(0.36% CPU) vs 36,200 before 0.4.11 at 200 Hz. At 60 Hz, 240 ticks/s cost
43,440 vs 37,560 for even spacing.

### 0.4.13, 2026-09-22

[v0.4.13](https://github.com/odipar/YMXR/releases/tag/v0.4.13) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2145-L2178)

`ymxr-layout` renames tune `state` to `stateblock`, core `subtunes` to
`subtunetable` and tag `subtunes` to `count`. BINARIES.md 6.1 and 6.5
specify origins for `to`, `at`, `state`, `subtunetable`, `work`, `tunes`
and `image`. Clarified H, U, W, tag lengths, `!#SN`, `HDNS`, `##` digits
and clock rate.

Kit runs 6 and 7 (two readers each) matched 44 of 44 records. First of
nine readers with every note independent of output. Seven runs led to 26
edits. 168 tests passed, 0 skipped.

### 0.4.12, 2026-09-22

[v0.4.12](https://github.com/odipar/YMXR/releases/tag/v0.4.12) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2180-L2222)

`ymxr-layout` appends prescaler, count and ticks after `core` for stub
version 2 onwards. Java now escapes characters above $7E like Go,
including U+FFFD as `\ufffd` instead of `?`.

Five independent readers matched all records in runs 3 to 5. Twenty
clarifications include stub versions 1 and 2, entry numbering, shared
images and `FLAG`. Compared 52 report strings across both trees and
checked version numbers via tools. Kit includes eleven files and 153
lines, both descriptors and non-ASCII names.

`-stub` adds 60 Hz to 50 Hz (which divides 200). Hatari MFP in-service
clears were 4.164 to 4.166 ms apart vs 4.167 at 240 ticks/s. 168 tests
passed, 0 skipped.

From 0.4.12 through 0.4.17 the nine 68000 binaries match 0.4.11. For 0.4.12
through 0.4.15 the rig passed 10 default, 10 `-abs`, 10 `-lean`, 14
`-kit`, 10 `-stub` and 13 `-hatari` tunes.

### 0.4.11, 2026-09-21

[v0.4.11](https://github.com/odipar/YMXR/releases/tag/v0.4.11) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2224-L2273)

Stub 1,770 bytes, descriptor 2 adds Timer C prescaler, count and ticks/s.
Eight cores unchanged. Use the lowest exact rate multiple (MFP clock
2,457,600, rates 1 to 400), falling back to the 200 Hz accumulator without
a suitable multiple under 400. At 50 Hz play every third tick of 150/s. At
60 Hz play every fourth of 240/s. The old 3, 3, 4 sequence lasted 15 or 20
ms per frame vs 16.67.

`-tc` overrides `-perf` in the 0.4.10 clock tools and scripts. With `-vbl`
exit 2. Report sets claiming Timer C and retain VBL.

Twelfth tool `ymxr-layout` reads multi, bound tune, SNDH or program from
stdin and writes JSON per part (BINARIES.md 6). Binary kit 127 lines, nine
files. Two readers matched seven then nine. Two differences exposed
workspace counting the relocation table. 23 clarifications include `##` (4
bytes) and zero padding.

`-stub` compared the same SNDH under both clocks with identical writes.
`-hatari` uses VBL for the VBL model. 166 tests passed, 0 skipped. Rig
counts as in 0.4.12.

### 0.4.10, 2026-09-20

[v0.4.10](https://github.com/odipar/YMXR/releases/tag/v0.4.10) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2275-L2318)

Stub 1,760 bytes (-34), eight cores unchanged. SNDH v2.2 uses `!V` when
the set claims Timer C, otherwise `TC` (`!V60` for four-timers, `TC50` for
chambers). `FLAG` unchanged. Stub bit 1 selects VBL for a VBL tag, Timer C
claim or forced VBL. Otherwise use Timer C regardless of display.

`-vbl` precedes `-vN` in SNDH and program tools for YMXR and YMXS,
`bin/ymxr-set`, `ym/play.sh` and `ym/play-ymxs.sh`. `-perf` also selects
VBL. A missing clock is an error. For VBL outside 50 Hz use another host
or force `-vbl`. Set script accepts `-pcrel` and `-abs`.

156 tests passed, 0 skipped. Default, absolute, lean and kit runs passed.
Hatari played chambers for 300 frames per clock.

### 0.4.9, 2026-09-19

[v0.4.9](https://github.com/odipar/YMXR/releases/tag/v0.4.9) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2320-L2357)

Digidrum duration uses 256 for count 0. Previously the estimate ended one
frame after start. All 543 readable dumps used 1 to 255. Files, verdicts
and nine binaries unchanged.

Four independent readers (runs 5.6 to 5.9) matched all records. 22
clarifications include rule 2(e), select in 8,322 entries, `rows` shape
and error stream. Rig now identifies all seven handler shapes. Hatari
verified 70,239 counted and 9,722 envelope-counted ticks. Corpus 542 of
543 matched, excluding YM3. Fixed directory handling and four-tune set
selection.

Clause citations checked. Publishing requires all nine embedded binaries
instead of five. Release tags `v0.4.9` and `go/v0.4.9`.

### 0.4.8, 2026-09-19

[v0.4.8](https://github.com/odipar/YMXR/releases/tag/v0.4.8) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2359-L2404)

`YMXR_PCREL=1` by default. Keep source rows within 32,767 bytes or use
`-dYMXR_PCREL=0`. Tools fall back automatically. Four of eight cores add
`-abs` to plain, perf, lean and perf-lean names. Ordinary flags 4 to 7.

Player 8,160 vs 7,804 bytes. Row/loop/stop 96/114/124 cycles vs
108/130/132. Row including interrupt and `rte` 160. Three of ten fixtures
added one or two cycles per call for start displacements. Square and
single-row handlers save 343 to 500 cycles per frame, 445 on `retune`.

Fifth reader matched fifteen records. Seven clarifications cover long
alignment (multiple of 4), stride, marker reads, count 0 to 255, four kept
values, error output and RR above R.

Sixth `ym/whole-byte.py` section sweeps 512 two-column counted
`setEnvelope` rows from 64 to 65,535 over eight seconds. Hatari wrote 52
periods above 32,767. Last cycle 8.39 seconds.

### 0.4.7, 2026-09-19

[v0.4.7](https://github.com/odipar/YMXR/releases/tag/v0.4.7) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2406-L2436)

Version 6 extends counting to multi-column sources throughout tune, multi,
bound tune, descriptor and init. Version 5 assumed one counted column.
`setEnvelope` now spans 0 to 65,535 (8.39 seconds vs 4.19). Older marked
files retain bit 7 in R12 on the last row, adding 32,768 to a period
limited to 32,767 (`envelope` jumps from 800 to 33,696).

Sixth handler shape uses a word counter. Four instances of 138 bytes vs
122. Two kit tunes measured 196 vs 176 cycles per write and 246 vs 206 per
loop. Player 7,804 vs 6,934 bytes. Fifteenth tune `envelope-counted` has
two counted sources and high byte up to 255.

### 0.4.6, 2026-09-19

[v0.4.6](https://github.com/odipar/YMXR/releases/tag/v0.4.6) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2438-L2470)

Counted `setR7` sets bits 7 and 6 to 1 for both port directions. Mixer
values 0 to 63 remain valid in YMXS. Values 56 and 57 become `$F8` and
`$F9`. 68000 binaries unchanged.

`ym/whole-byte.py` exercises version 5 in five sections of 800 rows at 50
Hz with `setR0`, `setR4`, `setR11` and `setR7`. Over 900 Hatari Turrican
frames, both cores wrote 9,589 values. 9,583 matched in order, register
and value. Median shift 24 cycles later. Fixed `ym/hatari.sh` AVI
recording under relative `WORK`.

### 0.4.5, 2026-09-18

[v0.4.5](https://github.com/odipar/YMXR/releases/tag/v0.4.5) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2472-L2511)

Version 5 counted sources for `setR0`, `setR2`, `setR4`, `setR7`,
`setR11`, `setR12`. Index bit 31 selects the fifth handler (100 bytes per
instance). Patch a word counter at start to read R whole bytes including
bit 7. Kit tune fourteen `counted` mixes all six with a marked R8 square
over 80 frames and 154 ticks.

`YMXR_PCREL=1` uses signed word displacement. Write/loop/stop cost
96/114/124 cycles vs 108/130/132 (12 saved per ordinary write). Tools
choose PC-relative within 32,767 bytes from core start through last bound
tune, absolute beyond. `-pcrel` and `-abs` force selection. Eight cores
cover three switches. Bound DTX1 sources and SNDH subtunes precede images
for reach.

### 0.4.4, 2026-09-18

[v0.4.4](https://github.com/odipar/YMXR/releases/tag/v0.4.4) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2513-L2571)

Target 20 completes 14 to 24. `setEnvelope` marks bit 7 of R12, limiting
periods to 0 to 32,767. Frequency 2,000,000 / (256 × period). Maximum
cycle 4.19 seconds vs 8.39 for 65,535 via frame R11/R12. Filled existing
zero entry, same player size and version 3 cost.

Thirteenth kit tune `envelope` covers two columns, nonzero repeat, once
with 127 in the marked column, source change while running and shape
column 13. 128 frames, 201 ticks. `AB.PRG` compared two version 3 timers,
`setVoiceA` and `setToneA` at 1,536 rows and 50 Hz each. Same sound in
Hatari. 3,024 of 3,072 frames identical. On 48 starts R0 moves from frame
to first tick.

Report only six R7 bits (56 vs 248 with bits 7 and 6 set to 1). Kit task
now includes version 4 beyond targets 0 to 13. `bin/run` serialises Maven
with `target/.building` and rebuilds on missing `target/classpath`. Style
excludes wrapped code spans and fenced blocks. DTX 0.11.10 and YMXS 0.4.4.

### 0.4.3, 2026-09-18

[v0.4.3](https://github.com/odipar/YMXR/releases/tag/v0.4.3) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2573-L2594)

Shared DTX `org.ymxr.doc.Documents` across four repositories. Link checks
include line numbers, anchors, fenced code handling and document count.
Row parser returns all three cells. Two callers now use `row[2]` after a
minimum coverage check of over twenty rows exposed the mismatch. Build
inputs unchanged. DTX 0.11.9 and YMXS 0.4.3.

### 0.4.2, 2026-09-18

[v0.4.2](https://github.com/odipar/YMXR/releases/tag/v0.4.2) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2596-L2621)

DTX 0.11.8 and YMXS 0.4.2. Use public YMXS LHA methods, removing 351
duplicate Java lines. Four repositories share 370 lines of style checks
for documents and comments. `STRUCK.md` replaces 104 literal phrases.
Clefts accounted for 30 of 50 edits. Code spans exclude two quoted
messages. Player and ten fixture tune files unchanged.

### 0.4.1, 2026-09-17

[v0.4.1](https://github.com/odipar/YMXR/releases/tag/v0.4.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2623-L2657)

Multi-register ticks write columns in order with the marker last. Read
registers of the kept target. YMXS 0.4.1 leaves order to the player
subject to two sound constraints. Section 8 now reserves targets 25 to
127, `setEnvelope`, six full-byte single registers, over three columns,
wider values and RR above R.

Rig recognises both multi-register handlers. Previously effect 0 reported
0 ticks vs 20,483 expected. Default run adds `voices` (2,000 frames,
36,675 ticks on Hatari MFP). Player and thirty files from ten fixtures
unchanged.

### 0.4.0, 2026-09-17

[v0.4.0](https://github.com/odipar/YMXR/releases/tag/v0.4.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2659-L2702)

YMXS 0.4.0 structure 4 adds two- and three-column sources. Targets 14 to
24 except `setEnvelope`. Tone A/B/C writes R0/R1, R2/R3 or R4/R5. Voice
adds volume. Buzzer writes R11/R12/R13. Noise pairs period and volume.
Mark the coarse, shape or noise column so other bytes can use all bits.

Use the lowest sufficient version 3 or 4 for tune, multi and bound data.
Descriptor field 18 limits the binder. Ten fixture tune files unchanged.
Structures differ only in version. SNDH +3,260 bytes (core +2,212 from
4,736 to 6,948, workspace +1,048). Stub 1,794 bytes. Player 4,052 to
6,264, workspace 1,072 to 2,120.

Version 3 timings unchanged. One/two/three-register ticks including entry
and `rte` cost 176/244/328 cycles. `voices` varies marker columns (column
0 alone fails three of four effects). Kit 12 tunes, 18,444 entries, 11
played.

### 0.3.27, 2026-09-17

[v0.3.27](https://github.com/odipar/YMXR/releases/tag/v0.3.27) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2704-L2727)

SPEC.md 3.3.4 replaces 8.1. Java and Go stop at the first error in table
order before copying invalid ranges. Check table and source bounds, DTX2
and 30 one-byte columns. Previously accepted DTX1 or 29 columns. Follow
the actual name offset even when different from 16 + 4S. Section 8 retains
numbering, including the gap for 8.6. Player and forty files from ten
dumps unchanged.

### 0.3.26, 2026-09-17

[v0.3.26](https://github.com/odipar/YMXR/releases/tag/v0.3.26) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2729-L2760)

Initialise place to row 0 before first start. Retaining place previously
subtracted 0 from a parked marker. Rule 3(a) still excludes out-of-range
places. Rig adds a synthetic YMXS case. Init, SNDHs and programs +6 bytes.
Tune files and structures unchanged.

`-refill` shares the `-cycles` pass (2:30 together vs 2:26 alone).
`ym/cost.sh` with `VBLS=2300` measured means 1,990 and 1,651 vs 1,995 and
1,655, peaks 4,296 and 4,692 vs 4,464 and 5,056. Worst Turrican world 4-3
call was 10% above YMX vs 18% previously reported.

### 0.3.25, 2026-09-17

[v0.3.25](https://github.com/odipar/YMXR/releases/tag/v0.3.25) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2762-L2795)

SPEC.md 8.6 resolved. Ticks can interrupt between operations. Protect both
register bytes together, target/place/loop together at start, and select
writes. Rig checks each effect boundary. Before first start write 0 to
`$FFFF8800`, `$80` to `$FFFF8802` and stop. Init parks at R0 instead of
silencing R8. Init, SNDHs and programs +4 bytes. Tune files and structures
unchanged.

After three DTX releases, means fell 0 to 6 cycles and peaks up to 304.
Turrican world 4-3 refill fell from 4,130 to 3,826. `-refill` measured 450
outside decoder (412 for ring fit), 334 inside without a new operation and
estimated 199 to 271 per parse vs 285 to 342.

### 0.3.24, 2026-09-17

[v0.3.24](https://github.com/odipar/YMXR/releases/tag/v0.3.24) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2797-L2817)

`ym/keys.py` sends keys via Hatari FIFO and detects each of twelve
subtunes by its R0 write. Right/down advance, left/up reverse, both wrap.
Two quick digits reach 12. An unambiguous digit starts immediately.
`--fast-boot` and a VBL limit complete the check in eleven seconds. Tools,
player and forty outputs from ten dumps unchanged.

### 0.3.23, 2026-09-17

[v0.3.23](https://github.com/odipar/YMXR/releases/tag/v0.3.23) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2819-L2830)

YMXS 0.3.6 changes a check only. DTX 0.11.7, ST4 0.1.7.

In 0.3.14 through 0.3.17 and 0.3.20 through 0.3.23 all forty outputs from
ten dumps matched the preceding release (tune, structure, SNDH and
program). Dependency updates apply to Maven and Go.

### 0.3.22, 2026-09-17

[v0.3.22](https://github.com/odipar/YMXR/releases/tag/v0.3.22) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2832-L2849)

DTX 0.11.7, ST4 0.1.7 with the 0.1.6 packer. Clause checks now include
linked references such as tools.md 15. Coverage rose from 140 to 153
citations.

### 0.3.21, 2026-09-17

[v0.3.21](https://github.com/odipar/YMXR/releases/tag/v0.3.21) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2851-L2877)

DTX 0.11.6, ST4 0.1.6. Copies beyond offset reach now become literals.
After more than 32,512 literal bytes Go and C# could fail and Java could
emit an invalid file. Fixtures never reach that length. Play scripts
remove the warning about subtunes above 9. Use arrows or decimal digits.

### 0.3.20, 2026-09-16

[v0.3.20](https://github.com/odipar/YMXR/releases/tag/v0.3.20) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2879-L2916)

YMXS 0.3.5 retains 0.3.4 code. `bin/ymxr-set tune.ym [more.ym ...]`
converts dumps to a multi, wraps it in SNDH and writes the program to
standard output.

Corrected citations to nonexistent ymxs.md sections 1, 3, 3.4, 3.6 and 5,
stale DTX 0.10.1 and YMXS 0.3.2 references (build used 0.11.5 and 0.3.4),
frame cost 588 to 1,203 vs measured 510 to 1,092 cycles and an obsolete
25,600 ticks/s limit.

### 0.3.19, 2026-09-16

[v0.3.19](https://github.com/odipar/YMXR/releases/tag/v0.3.19) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2918-L2928)

DTX 0.11.5 pins released ST4 0.1.5. Same bytes as 0.11.4. Tunes, SNDHs and
programs unchanged.

### 0.3.18, 2026-09-16

[v0.3.18](https://github.com/odipar/YMXR/releases/tag/v0.3.18) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2930-L2947)

DTX 0.11.4 removes an ST4 entry branch. Tune and bound versions 3. Twenty
tune and structure files unchanged. Each bound tune shrank twelve bytes.
Ten SNDHs fell from 428,200 to 428,080 bytes, ten programs from 446,664 to
446,544. Three-column init at unit 1 fell from 7,844 to 7,700 cycles.
Advance within a few cycles either way.

### 0.3.17, 2026-09-16

[v0.3.17](https://github.com/odipar/YMXR/releases/tag/v0.3.17) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2949-L2964)

DTX 0.11.3. ST4 expands the copy dictionary and fills gaps between literal
runs. One- and three-second searches saved 1.20% and 2.77% per column.
Default conversions omit timed search.

### 0.3.16, 2026-09-16

[v0.3.16](https://github.com/odipar/YMXR/releases/tag/v0.3.16) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2966-L2983)

DTX 0.11.2, ST4 0.1.3. Weight search moves by savings. One- and
three-second searches saved 0.51% and 1.3% per column.

### 0.3.15, 2026-09-16

[v0.3.15](https://github.com/odipar/YMXR/releases/tag/v0.3.15) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L2985-L2999)

DTX 0.11.1, ST4 0.1.2. Constant-time minimum lookup for literals allows a
fifth more search steps per second with small rings.

### 0.3.14, 2026-09-15

[v0.3.14](https://github.com/odipar/YMXR/releases/tag/v0.3.14) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3001-L3018)

DTX 0.11.0 imports ST4 indirectly in Go. Both other implementations also
reclaim ST4 nodes. Packing with copies uses a fifth of the memory. Java
packed 48 KB with `-Xmx1g` vs 12 GB previously. YMXS 0.3.4 documentation
only. Kit and parity unchanged.

### 0.3.13, 2026-09-15

[v0.3.13](https://github.com/odipar/YMXR/releases/tag/v0.3.13) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3020-L3054)

Removed `ymx-to-ymxr` and `ymx-to-ymxs`, leaving eleven tools. Use 0.3.12
for `.ymx`. Removed tools.md section 7 and renumbered subsequent sections.
Revised documentation and licence identify the YMX family.

Reject rates above 65,535 (word at offset 6) with exit 1. YMXS permits
2,147,483,647. Previously 70,000 Hz became 4,464 with exit 0. Align
subtune 1 after odd-length images. Ten fixture conversions including bind
and both SNDH and program paths, eleven kit traces and sets of 2, 3, 5 and
10 matched 0.3.12 including reports.

### 0.3.12, 2026-09-13

[v0.3.12](https://github.com/odipar/YMXR/releases/tag/v0.3.12) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3056-L3088)

Repeat odd loops shorter than 64 rows twice for unit 2 instead of adding a
frame every pass. Longer loops and one-shot tunes retain end padding. Of
543 dumps, 137 had odd loops. Thirteen sustained one row and 121 spanned
at least 95 (under 1% padding). Masterblazer 7 (7-row slide), A
Prehistoric Tale 6 (9-row vibrato) and Crapman game over (17-row arpeggio)
slowed 14%, 11% and 6%. Sixteen files changed by 0 to 60 bytes as the
second pass packs as a match. Converter reports duplication. Updated
`turrican-2`, its record and manifest only. Player and format unchanged.

### 0.3.11, 2026-09-13

[v0.3.11](https://github.com/odipar/YMXR/releases/tag/v0.3.11) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3090-L3131)

Rule 6 pads an odd loop position there, then an odd count at the end.
Report each extra frame. It leaves registers unchanged and timers running.
`-k1` skips padding. 148 of 543 dumps had odd counts.

Five of ten fixtures changed. Means fell a seventh to a sixth, peaks a
tenth to over a third. Overall peak 6,358 to 5,144 cycles against 6,656.
Three of eleven kit tunes grew 0.9%, 2.4% and 5.3%. Updated `turrican-2`,
`synergy`, `fine-zero`, records and manifest. One shared unit 2 image
saves 1,492 bytes on twenty tunes. Both units reported. Two means were an
eighth and a seventh below YMX 0.10.1. Player and format unchanged.

### 0.3.10, 2026-09-13

[v0.3.10](https://github.com/odipar/YMXR/releases/tag/v0.3.10) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3133-L3162)

Rewrite three shared player patches on every subtune start. A
single-effect tune could disable nested interrupts in the next tune and
change SID timing. All ninety ordered pairs matched fresh starts on both
cores. Four cores grew 8 to 16 bytes (plain 4,726, monitor 5,216, lean
4,492, lean monitor 4,982). Tune files unchanged. `ym/convert.py pairs`
reads YMX 0.9 from files instead of printing 0.7. Releases 0.3.10 through
0.3.13 retain YMXS 0.3.2 and DTX 0.10.1.

### 0.3.9, 2026-09-13

[v0.3.9](https://github.com/odipar/YMXR/releases/tag/v0.3.9) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3164-L3182)

Stub grew from 1,674 to 1,794 bytes. Above eighteen subtunes, number down
columns of eighteen to avoid scrolling past the five-line header on a
25-row screen (25 tunes in two columns, 99 in six). Truncate names to
thirteen characters at 40 columns and show full names at 80. All remain
selectable. Cores and tune files unchanged.

### 0.3.8, 2026-09-13

[v0.3.8](https://github.com/odipar/YMXR/releases/tag/v0.3.8) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3184-L3225)

Stop resets all registers and disables every mixer channel. Previously
only volumes cleared. Turrican world 4-3 first sets envelope shape on row
161, DBA 5 on 774. Hatari verified identical Turrican playback after
Deeper and Synergy Credits. Timers unchanged.

Two unused header bytes point to a UTF-8 name up to 255 bytes. YM supplies
song name, YMXS its title and `.ymx` an empty name. `ymxr-multi` prefers
`-nNAME`, then stored name, then filename. Older readers skip the field.
Dump fixtures grew by their names, `four-timers` unchanged.

Stub clears screen on every start, flag bit 0 always zero. Size 1,682 to
1,674 bytes. A 120-byte ring with `-copies` saves 36 to 43% memory for one
tune. Above about six tunes the extra file bytes outweigh the shared
workspace saving. Defaults unchanged.

### 0.3.7, 2026-09-13

[v0.3.7](https://github.com/odipar/YMXR/releases/tag/v0.3.7) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3227-L3245)

YMXS 0.3.2 accepts duplicate source names again. Effects select by number.
DTX 0.10.1 includes 22 images and fixes rig tool access. These versions
continue through 0.3.13. Five binaries, version 3 tune and bound data and
dump conversions unchanged.

### 0.3.6, 2026-09-13

[v0.3.6](https://github.com/odipar/YMXR/releases/tag/v0.3.6) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3247-L3280)

Stub 836 to 1,682 bytes. Four cores and version 3 data unchanged. List
full titles from `!#SN` or `TITL` for one tune. `Getrez` allows 23 or 63
columns for the current name. Left/up go back, right/down advance, both
wrap. Collect digits for half a second unless unambiguous. State bit 1
advances after a one-shot, wrapping to the first. A lone one-shot falls
silent. Loops continue.

Hatari FIFO verified arrows (02, 03, 04, 03, 02, 01, 02), wrap, 1 then 3
or 0 selecting 13 or 10, immediate 4, delayed 1 and three automatic passes
through 01, 02, 03.

### 0.3.5, 2026-09-13

[v0.3.5](https://github.com/odipar/YMXR/releases/tag/v0.3.5) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3282-L3322)

Omit both rate writes on a running timer when select and count match and
resets are clear. A YMX `HOLD` volume change becomes such a start (58 to
92% of starts in files with matching dumps). `synergy.ymxr` shrank from
7,920 to 7,596 bytes with the same record. Version 3 remains compatible
through 0.3.0. Five binaries unchanged.

One minute each under Hatari. Previously MFP traffic was 1.4 to 3.0 times
YMX.

| Tune | Rate columns | Packed table | MFP writes before | After | YMX |
|---|---|---|---|---|---|
| Deeper | -6.7% | -2.6% | 6,536 | 3,634 | 4,778 |
| DitherDance | -35.3% | -14.3% | 5,352 | 1,472 | 1,800 |
| low | -12.4% | -4.7% | 7,118 | 2,792 | 3,760 |

### 0.3.4, 2026-09-12

[v0.3.4](https://github.com/odipar/YMXR/releases/tag/v0.3.4) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3324-L3359)

YMXS 0.3.1 applies `ymxs-check` to all structure readers. Rule 1 warns
once per run (one warning for 200 rows) and checks the wrap. Rule 2 warns
when another timer starts on a busy register. Rule 6 warns on stop before
start except at repeat.

Reject rates above 125,000 ticks/s (entry and return saturate an 8 MHz
68000), unstarted sources, duplicate source names and JSON integers
outside range. Clean results on YM fixtures, four YMX files and 543 corpus
tunes. Five binaries, version 3 formats and converted dump files
unchanged.

### 0.3.3, 2026-09-12

[v0.3.3](https://github.com/odipar/YMXR/releases/tag/v0.3.3) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3361-L3413)

SNDH init saves `$60` alongside four timer vectors and installs `rte`
until exit. Clearing pending or enable between request and acknowledge can
trigger exception 24 even with masking. Standalone hosts protect `$60`
themselves. Verified all three entries and vector changes in emulation.
The 0.3.1 fault disappeared on hardware. Four cores +38 bytes each, stub
-8. Play and tick timing, version 3 compatibility and dump conversions
unchanged.

After the final row, silence the tune and allow selection. Exit on SPACE,
ESC or requested row count (0 unlimited). Hatari traced zero ROM lines
after the last write vs 502,132. Write full column bytes to the chip.
`$AE` in R13 selects shape `$E`.

### 0.3.2, 2026-09-11

[v0.3.2](https://github.com/odipar/YMXR/releases/tag/v0.3.2) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3415-L3455)

Fixed `.ymx` import. Read header flag bit 0 to distinguish play once
(`FRMS` frame count) from repeat at 0 (`FRMS 0`). Both have L = 0.
Preserve reload 0 (256), previously 7% fast until next reload in one case.
Only five timer opcodes use select indices. `HOLD`, `RELEASE` and voiced
`RESUME` use flags, accounting for 2,016 of 2,017 previous notes. Report
and skip invalid select 0.

Four files cover 7,477 rate rows and repeat flags. Play-once parity 674 of
674 frames vs 35 differences on R10 and R11. Five binaries, version 3
compatibility and dump conversion unchanged. Hardware interrupt issue
remains.

### 0.3.1, 2026-09-11

[v0.3.1](https://github.com/odipar/YMXR/releases/tag/v0.3.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3457-L3484)

Replace five `bclr` pending clears with whole-byte writes (0 clears, 1
preserves). Two bus cycles could erase a tick latched between read and
write despite masking. Stop ticks fell from 136 to 132 cycles, lean 120 to
116 (`PERF_STOP` 116). Same size for five binaries. Updated play cost
after control bit 4 and plan ticks to 4,463 vs 2,585.

On hardware a timer change during acknowledge can still cause a spurious
interrupt. Install a dummy handler at `$60`.

### 0.3.0, 2026-09-11

[v0.3.0](https://github.com/odipar/YMXR/releases/tag/v0.3.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3486-L3513)

Tune and bound version 3, YMXS 0.3.0. Reject older formats including
structure 2. Earlier players reject version 3. Counts span 0 to 255.
Control bit 4 marks zero as 256 instead of unset. Count 1 means one tick.
Only select bits 2 to 0 reach the MFP. Two extra instructions per effect,
five binaries +48 bytes each. Kit updated, wrong version 4.

### 0.2.0, 2026-09-11

[v0.2.0](https://github.com/odipar/YMXR/releases/tag/v0.2.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3515-L3534)

YMXS 0.2.0 changes JSON and CSV to structure 2. Rename row count `frames`
to `rows` and register columns `rows` to `registers`. Incompatible with
structure 1. Tune and bound version 2, SNDH, programs and five binaries
unchanged.

### 0.1.2, 2026-09-11

[v0.1.2](https://github.com/odipar/YMXR/releases/tag/v0.1.2) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3536-L3561)

Native reports now match Java. `ymxr-sndh` adds core size, `!#SN`, image
sharing and layout. `ymxr-bind` expands one line to five for image
position and size, sources, workspace and binding overhead. `ymxr-prg`
adds stub size, clock and display. Parity compares reports without
`-silent` for one and two images. Files and five binaries unchanged.

### 0.1.1, 2026-09-11

[v0.1.1](https://github.com/odipar/YMXR/releases/tag/v0.1.1) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3563-L3585)

Go embeds the YMX reader for `ymx-to-ymxs` and `ymx-to-ymxr`. All thirteen
executables run independently. Java still uses `ymx-dump` via `YMX_DUMP`.
Parity covers four files, tune bytes, JSON and reports. Publishing checks
both input types with an empty environment. Five binaries unchanged.

### 0.1.0, 2026-09-11

[v0.1.0](https://github.com/odipar/YMXR/releases/tag/v0.1.0) · [Full notes](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md?plain=1#L3587-L3608)

First release. Four MC68901 timer effects and four cores (plain, monitor,
lean and both). Dump and YMX conversion through YMXS. Tune, bound tune,
SNDH and program stub layouts.

Thirteen standard input/output tools per platform. Two converters, five
structure filters, multi builder, binder, two combiners, trace and check.
Go output compared with Java. Includes conformance kit, 68000 emulator rig
and YMX parity rig.
